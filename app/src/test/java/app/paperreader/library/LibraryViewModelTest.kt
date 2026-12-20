package app.paperreader.library

import android.content.ContentResolver
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import app.paperreader.data.Book
import app.paperreader.data.BookFormat
import app.paperreader.data.BookRepository
import app.paperreader.data.PaperDatabase
import app.paperreader.importing.FolderLister
import app.paperreader.importing.ImportResult
import app.paperreader.importing.Importer
import app.paperreader.importing.WatchedFolder
import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LibraryViewModelTest {

    private lateinit var db: PaperDatabase
    private lateinit var repo: BookRepository
    private lateinit var contentResolver: ContentResolver

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, PaperDatabase::class.java).build()
        repo = BookRepository(db)
        contentResolver = context.contentResolver
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun newWatchedFolder(importer: Importer = StubImporter()): WatchedFolder {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = PreferenceDataStoreFactory.create(
            produceFile = { File(context.filesDir, "test-library-vm-${System.nanoTime()}.preferences_pb") },
        )
        return WatchedFolder(
            prefs = prefs,
            lister = FolderLister { null },
            importer = importer,
            contentResolver = contentResolver,
        )
    }

    private fun book(
        id: String,
        format: BookFormat,
        filePath: String = "/books/$id",
        coverPath: String? = null,
    ) = Book(
        id = id,
        title = "Title $id",
        author = "Author",
        format = format,
        filePath = filePath,
        coverPath = coverPath,
        addedAt = 0L,
        lastOpenedAt = null,
        progress = 0f,
        finished = false,
    )

    @Test
    fun filterDocuments_showsOnlyPdfs() = runTest {
        repo.insert(book("epub1", BookFormat.EPUB))
        repo.insert(book("pdf1", BookFormat.PDF))
        val viewModel = LibraryViewModel(repo, StubImporter(), newWatchedFolder(), scope = backgroundScope)

        viewModel.state.test {
            var item = awaitItem()
            while (item.books.size < 2) item = awaitItem()
            assertThat(item.books.map { it.id }).containsExactly("epub1", "pdf1")

            viewModel.setFilter(LibraryFilter.DOCUMENTS)

            item = awaitItem()
            assertThat(item.books.map { it.id }).containsExactly("pdf1")
            assertThat(item.filter).isEqualTo(LibraryFilter.DOCUMENTS)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun addBooks_mixedResults_buildsNotice() = runTest {
        val importedBook1 = book("imported1", BookFormat.EPUB)
        val importedBook2 = book("imported2", BookFormat.EPUB)
        val results = listOf(
            ImportResult.Imported(importedBook1),
            ImportResult.Imported(importedBook2),
            ImportResult.Duplicate("dup.epub"),
        )
        val importer = StubImporter(resultsToReturn = results)
        val viewModel = LibraryViewModel(repo, importer, newWatchedFolder(), scope = backgroundScope)
        val uris = listOf(Uri.parse("content://x/1"), Uri.parse("content://x/2"), Uri.parse("content://x/3"))

        viewModel.state.test {
            awaitItem() // initial state before anything happens

            viewModel.addBooks(uris)

            var item = awaitItem()
            while (item.notice == null) item = awaitItem()
            assertThat(item.notice).isEqualTo("Added 2 books; 1 already in your library")
            cancelAndIgnoreRemainingEvents()
        }
        assertThat(importer.receivedUris).isEqualTo(uris)
    }

    @Test
    fun remove_deletesFiles() = runTest {
        val folder = File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "remove-test")
        folder.mkdirs()
        val bookFile = File(folder, "book.epub").apply { writeText("epub bytes") }
        val coverFile = File(folder, "cover.png").apply { writeText("cover bytes") }
        val target = book("toRemove", BookFormat.EPUB, filePath = bookFile.absolutePath, coverPath = coverFile.absolutePath)
        repo.insert(target)
        val viewModel = LibraryViewModel(repo, StubImporter(), newWatchedFolder(), scope = backgroundScope)

        viewModel.state.test {
            var item = awaitItem()
            while (item.books.isEmpty()) item = awaitItem()

            viewModel.remove("toRemove")

            item = awaitItem()
            while (item.books.isNotEmpty()) item = awaitItem()
            cancelAndIgnoreRemainingEvents()
        }

        assertThat(bookFile.exists()).isFalse()
        assertThat(coverFile.exists()).isFalse()
        assertThat(repo.get("toRemove")).isNull()
    }

    @Test
    fun refresh_setsIsRefreshingThenClearsOnceScanCompletes() = runTest {
        val gate = CompletableDeferred<Unit>()
        val gatedImporter = GatedImporter(gate)
        val treeUri = Uri.parse("content://x/tree")
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = PreferenceDataStoreFactory.create(
            produceFile = { File(context.filesDir, "test-library-vm-refresh-${System.nanoTime()}.preferences_pb") },
        )
        val watchedFolder = WatchedFolder(
            prefs = prefs,
            lister = FolderLister { emptyList() },
            importer = gatedImporter,
            contentResolver = contentResolver,
        )
        watchedFolder.setFolder(treeUri)
        val viewModel = LibraryViewModel(repo, StubImporter(), watchedFolder, scope = backgroundScope)

        viewModel.state.test {
            var item = awaitItem()
            assertThat(item.isRefreshing).isFalse()

            viewModel.refresh()

            while (!item.isRefreshing) item = awaitItem()
            assertThat(item.isRefreshing).isTrue()

            gate.complete(Unit)

            while (item.isRefreshing) item = awaitItem()
            assertThat(item.isRefreshing).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun toggleGrid_flipsState() = runTest {
        val viewModel = LibraryViewModel(repo, StubImporter(), newWatchedFolder(), scope = backgroundScope)
        val initialGrid = viewModel.state.value.grid

        viewModel.toggleGrid()

        assertThat(viewModel.state.value.grid).isEqualTo(!initialGrid)
    }
}

private class StubImporter(private val resultsToReturn: List<ImportResult> = emptyList()) : Importer {
    var receivedUris: List<Uri> = emptyList()
        private set

    override suspend fun import(uris: List<Uri>): List<ImportResult> {
        receivedUris = uris
        return resultsToReturn
    }
}

/** Suspends on [gate] before returning, so a test can observe state while a scan is still in flight. */
private class GatedImporter(private val gate: CompletableDeferred<Unit>) : Importer {
    override suspend fun import(uris: List<Uri>): List<ImportResult> {
        gate.await()
        return emptyList()
    }
}

private fun FolderLister(list: (Uri) -> List<Pair<Uri, String>>?): FolderLister =
    object : FolderLister {
        override fun list(treeUri: Uri): List<Pair<Uri, String>>? = list.invoke(treeUri)
    }
