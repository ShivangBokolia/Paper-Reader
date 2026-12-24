package app.paperreader.reader

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import app.paperreader.data.Book
import app.paperreader.data.BookFormat
import app.paperreader.data.BookRepository
import app.paperreader.data.PaperDatabase
import app.paperreader.display.FlashMode
import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.publication.Publication
import org.robolectric.RobolectricTestRunner

/**
 * [opener] is the real [ReadiumPublicationOpener], i.e. the real Readium streamer running
 * against the `minimal.epub` fixture (see Task 3's `BookImporterTest` for the same approach) --
 * not a mock of Readium internals.
 */
@RunWith(RobolectricTestRunner::class)
class ReaderViewModelTest {

    private lateinit var context: Context
    private lateinit var db: PaperDatabase
    private lateinit var repo: BookRepository
    private lateinit var opener: suspend (File) -> Result<Publication>

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PaperDatabase::class.java).build()
        repo = BookRepository(db)
        val readiumOpener = ReadiumPublicationOpener(context)
        opener = readiumOpener::open
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun openBookWithSavedPosition_readyWithThatLocator() = runTest {
        val book = insertEpubBook("book-with-position")
        val publication = opener(File(book.filePath)).getOrThrow()
        val link = publication.readingOrder.first()
        val baseLocator = requireNotNull(publication.locatorFromLink(link))
        val savedLocator = baseLocator.copy(
            locations = baseLocator.locations.copy(totalProgression = 0.73),
        )
        repo.savePosition(book.id, savedLocator.toJSON().toString(), 0.73f)

        val viewModel = ReaderViewModel(book.id, repo, opener, scope = backgroundScope, flashMode = MutableStateFlow(FlashMode.OFF))

        viewModel.state.test {
            var item = awaitItem()
            while (item is ReaderState.Loading) item = awaitItem()
            val ready = item as ReaderState.Ready
            assertThat(ready.title).isEqualTo(book.title)
            assertThat(ready.initialLocator?.href).isEqualTo(savedLocator.href)
            assertThat(ready.initialLocator?.locations?.totalProgression).isEqualTo(0.73)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun openBookWithoutPosition_readyWithNullLocator() = runTest {
        val book = insertEpubBook("book-without-position")

        val viewModel = ReaderViewModel(book.id, repo, opener, scope = backgroundScope, flashMode = MutableStateFlow(FlashMode.OFF))

        viewModel.state.test {
            var item = awaitItem()
            while (item is ReaderState.Loading) item = awaitItem()
            val ready = item as ReaderState.Ready
            assertThat(ready.initialLocator).isNull()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun onLocatorChanged_savesPositionAndProgress() = runTest {
        val book = insertEpubBook("book-for-progress")
        val publication = opener(File(book.filePath)).getOrThrow()
        val link = publication.readingOrder.first()
        val baseLocator = requireNotNull(publication.locatorFromLink(link))
        val locator = baseLocator.copy(locations = baseLocator.locations.copy(totalProgression = 0.42))
        val viewModel = ReaderViewModel(book.id, repo, opener, scope = backgroundScope, flashMode = MutableStateFlow(FlashMode.OFF))

        viewModel.onLocatorChanged(locator)

        // repo.savePosition runs on a real Room executor, off the virtual test-dispatcher
        // timeline, so advanceUntilIdle() can't be relied on to wait for it. Awaiting the next
        // emission of the live book list (as other tests in this codebase do, e.g.
        // LibraryViewModelTest) is a real suspension that only resumes once the write actually
        // lands.
        repo.observeBooks().test {
            var books = awaitItem()
            while (books.none { it.id == book.id && it.progress > 0f }) {
                books = awaitItem()
            }
            val updated = books.single { it.id == book.id }
            assertThat(updated.progress).isWithin(1e-4f).of(0.42f)
            cancelAndIgnoreRemainingEvents()
        }
        val savedJson = requireNotNull(repo.position(book.id))
        assertThat(savedJson).isEqualTo(locator.toJSON().toString())
    }

    @Test
    fun load_withJumpLocatorJson_prefersItOverSavedPosition() = runTest {
        val book = insertEpubBook("book-with-jump-locator")
        val publication = opener(File(book.filePath)).getOrThrow()
        val link = publication.readingOrder.first()
        val baseLocator = requireNotNull(publication.locatorFromLink(link))
        val savedLocator = baseLocator.copy(locations = baseLocator.locations.copy(totalProgression = 0.2))
        repo.savePosition(book.id, savedLocator.toJSON().toString(), 0.2f)
        val jumpLocator = baseLocator.copy(locations = baseLocator.locations.copy(totalProgression = 0.9))

        val viewModel = ReaderViewModel(
            book.id,
            repo,
            opener,
            scope = backgroundScope,
            flashMode = MutableStateFlow(FlashMode.OFF),
            jumpLocatorJson = jumpLocator.toJSON().toString(),
        )

        viewModel.state.test {
            var item = awaitItem()
            while (item is ReaderState.Loading) item = awaitItem()
            val ready = item as ReaderState.Ready
            assertThat(ready.initialLocator?.locations?.totalProgression).isEqualTo(0.9)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun load_withNullJumpLocatorJson_fallsBackToSavedPosition() = runTest {
        val book = insertEpubBook("book-with-null-jump-locator")
        val publication = opener(File(book.filePath)).getOrThrow()
        val link = publication.readingOrder.first()
        val baseLocator = requireNotNull(publication.locatorFromLink(link))
        val savedLocator = baseLocator.copy(locations = baseLocator.locations.copy(totalProgression = 0.6))
        repo.savePosition(book.id, savedLocator.toJSON().toString(), 0.6f)

        val viewModel = ReaderViewModel(
            book.id,
            repo,
            opener,
            scope = backgroundScope,
            flashMode = MutableStateFlow(FlashMode.OFF),
            jumpLocatorJson = null,
        )

        viewModel.state.test {
            var item = awaitItem()
            while (item is ReaderState.Loading) item = awaitItem()
            val ready = item as ReaderState.Ready
            assertThat(ready.initialLocator?.locations?.totalProgression).isEqualTo(0.6)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun openMissingBook_emitsError() = runTest {
        val viewModel = ReaderViewModel("no-such-book", repo, opener, scope = backgroundScope, flashMode = MutableStateFlow(FlashMode.OFF))

        viewModel.state.test {
            var item = awaitItem()
            while (item is ReaderState.Loading) item = awaitItem()
            val error = item as ReaderState.Error
            assertThat(error.message).isEqualTo("This file couldn't be opened")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun openBookWhoseFileWasDeleted_emitsError() = runTest {
        val book = insertEpubBook("book-file-deleted")
        assertThat(File(book.filePath).delete()).isTrue()

        val viewModel = ReaderViewModel(book.id, repo, opener, scope = backgroundScope, flashMode = MutableStateFlow(FlashMode.OFF))

        viewModel.state.test {
            var item = awaitItem()
            while (item is ReaderState.Loading) item = awaitItem()
            val error = item as ReaderState.Error
            assertThat(error.message).isEqualTo("This file couldn't be opened")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun tapTopStrip_togglesMenu() = runTest {
        val viewModel = ReaderViewModel("irrelevant-book-id", repo, opener, scope = backgroundScope, flashMode = MutableStateFlow(FlashMode.OFF))

        assertThat(viewModel.menuVisible.value).isFalse()

        viewModel.onTap(TapAction.TOGGLE_MENU)
        assertThat(viewModel.menuVisible.value).isTrue()

        viewModel.onTap(TapAction.TOGGLE_MENU)
        assertThat(viewModel.menuVisible.value).isFalse()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun onTap_withEagerlyCollectedFlashMode_emitsFlashRequest() = runTest {
        // Mirrors how ReaderScreen.kt actually builds flashMode -- a real upstream
        // MutableStateFlow fed through stateIn(scope, SharingStarted.Eagerly, ...) -- rather than
        // a bare MutableStateFlow handed directly, as every other test in this file does.
        // ReaderViewModel.onTap only ever reads flashMode.value, never collects it, so this is the
        // one shape that actually exercises whether the upstream source stays collected by the
        // time onTap runs: with SharingStarted.WhileSubscribed() instead of Eagerly, the upstream
        // would never see a subscriber and flashMode.value would stay stuck at the initial
        // FlashMode.OFF forever, so no flash request would ever be emitted and this test would fail.
        val flashModeSource = MutableStateFlow(FlashMode.EVERY_PAGE)
        val flashMode = flashModeSource.stateIn(backgroundScope, SharingStarted.Eagerly, FlashMode.OFF)
        runCurrent() // lets the eager collector actually run before flashMode.value is read
        assertThat(flashMode.value).isEqualTo(FlashMode.EVERY_PAGE)

        val viewModel = ReaderViewModel("irrelevant-book-id", repo, opener, scope = backgroundScope, flashMode = flashMode)

        var flashRequestCount = 0
        backgroundScope.launch { viewModel.flashRequests.collect { flashRequestCount++ } }
        runCurrent() // lets the collector above actually subscribe before onTap emits

        viewModel.onTap(TapAction.NEXT)
        runCurrent() // lets the collector's resumed continuation actually run and increment the count

        assertThat(flashRequestCount).isEqualTo(1)
    }

    private suspend fun insertEpubBook(id: String, title: String = "Minimal Book"): Book {
        val file = File(context.filesDir, "$id.epub")
        file.writeBytes(fixtureBytes("minimal.epub"))
        val book = Book(
            id = id,
            title = title,
            author = "Ada Writer",
            format = BookFormat.EPUB,
            filePath = file.absolutePath,
            coverPath = null,
            addedAt = 0L,
            lastOpenedAt = null,
            progress = 0f,
            finished = false,
        )
        repo.insert(book)
        return book
    }

    private fun fixtureBytes(name: String): ByteArray {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/$name")) {
            "Missing fixture: $name"
        }
        return stream.use { it.readBytes() }
    }
}
