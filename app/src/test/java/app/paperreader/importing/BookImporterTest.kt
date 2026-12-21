package app.paperreader.importing

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import app.paperreader.data.BookFormat
import app.paperreader.data.BookRepository
import app.paperreader.data.PaperDatabase
import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class BookImporterTest {

    @get:Rule
    val sourceFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: PaperDatabase
    private lateinit var repo: BookRepository
    private lateinit var importer: BookImporter
    private var now = 1_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PaperDatabase::class.java).build()
        repo = BookRepository(db)
        importer = BookImporter(
            context = context,
            repo = repo,
            extractor = ReadiumMetadataExtractor(context),
            covers = CoverGenerator(),
            clock = { now },
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun importMinimalEpub_storesCopyAndMetadata() = runTest {
        val uri = sourceUri("minimal.epub")

        val results = importer.import(listOf(uri))

        assertThat(results).hasSize(1)
        val imported = results.single() as ImportResult.Imported
        assertThat(imported.book.title).isEqualTo("Minimal Book")
        assertThat(imported.book.author).isEqualTo("Ada Writer")
        assertThat(imported.book.format).isEqualTo(BookFormat.EPUB)

        val filePath = File(imported.book.filePath)
        assertThat(filePath.exists()).isTrue()
        assertThat(filePath.parentFile).isEqualTo(booksDir())
        assertThat(filePath.name).isEqualTo("${imported.book.id}.epub")

        val coverFile = File(requireNotNull(imported.book.coverPath))
        assertThat(coverFile.exists()).isTrue()
    }

    @Test
    fun importNoMetadataEpub_fallsBackToFileNameAndGeneratedCover() = runTest {
        val uri = sourceUri("no-metadata.epub")

        val results = importer.import(listOf(uri))

        val imported = results.single() as ImportResult.Imported
        assertThat(imported.book.title).isEqualTo("no-metadata")
        assertThat(imported.book.author).isEqualTo("Unknown author")
        assertThat(imported.book.coverPath).isNotNull()
        assertThat(File(requireNotNull(imported.book.coverPath)).exists()).isTrue()
    }

    @Test
    fun importUnicodeEpub_keepsTitle() = runTest {
        val uri = sourceUri("unicode.epub")

        val results = importer.import(listOf(uri))

        val imported = results.single() as ImportResult.Imported
        assertThat(imported.book.title).isEqualTo("Émile et les Garçons")
    }

    @Test
    fun importDrmEpub_rejectedWithCopyProtectedMessage() = runTest {
        val uri = sourceUri("drm.epub")

        val results = importer.import(listOf(uri))

        val rejected = results.single() as ImportResult.Rejected
        assertThat(rejected.message).isEqualTo("This book is copy-protected and can't be opened")
        repo.observeBooks().test {
            assertThat(awaitItem()).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
        assertThat(booksDir().listFiles().orEmpty().filter { it.isFile }).isEmpty()
    }

    @Test
    fun importCorruptEpub_rejectedAsUnreadable() = runTest {
        val uri = sourceUri("corrupt.epub")

        val results = importer.import(listOf(uri))

        val rejected = results.single() as ImportResult.Rejected
        assertThat(rejected.message).isEqualTo("This file couldn't be opened")
        repo.observeBooks().test {
            assertThat(awaitItem()).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun importTxtFile_rejectedAsUnreadable() = runTest {
        val file = sourceFolder.newFile("notes.txt")
        file.writeText("just some text, not a book")
        val uri = Uri.fromFile(file)

        val results = importer.import(listOf(uri))

        val rejected = results.single() as ImportResult.Rejected
        assertThat(rejected.message).isEqualTo("This file couldn't be opened")
    }

    @Test
    fun importSameFileTwice_secondIsDuplicate() = runTest {
        val uri = sourceUri("minimal.epub")

        val first = importer.import(listOf(uri)).single()
        val second = importer.import(listOf(uri)).single()

        assertThat(first).isInstanceOf(ImportResult.Imported::class.java)
        assertThat(second).isInstanceOf(ImportResult.Duplicate::class.java)
        assertThat((second as ImportResult.Duplicate).fileName).isEqualTo("minimal.epub")
    }

    @Test
    fun importSameContentTwiceInOneBatch_importsOnce() = runTest {
        val bytes = fixtureBytes("minimal.epub")
        val firstUri = Uri.fromFile(sourceFolder.newFile("copy-one.epub").also { it.writeBytes(bytes) })
        val secondUri = Uri.fromFile(File(sourceFolder.root, "copy-two.epub").also { it.writeBytes(bytes) })

        val results = importer.import(listOf(firstUri, secondUri))

        assertThat(results).hasSize(2)
        assertThat(results[0]).isInstanceOf(ImportResult.Imported::class.java)
        assertThat(results[1]).isInstanceOf(ImportResult.Duplicate::class.java)
        assertThat((results[1] as ImportResult.Duplicate).fileName).isEqualTo("copy-two.epub")
    }

    @Config(shadows = [ShadowFakePdfRenderer::class, ShadowFakePdfRendererPage::class])
    @Test
    fun importTinyPdf_usesFileNameAndRendersCover() = runTest {
        val uri = sourceUri("tiny.pdf")

        val results = importer.import(listOf(uri))

        val imported = results.single() as ImportResult.Imported
        assertThat(imported.book.format).isEqualTo(BookFormat.PDF)
        assertThat(imported.book.title).isEqualTo("tiny")
        assertThat(File(requireNotNull(imported.book.coverPath)).exists()).isTrue()
    }

    @Test
    fun importMinimalEpub_tempFileIsGoneAfterImport() = runTest {
        // The import pipeline renames the temp file to its final content-addressed path (a
        // single atomic filesystem operation, not a copy-then-delete), so once import returns,
        // the temp file must no longer exist anywhere under `.tmp/` -- there's never a window
        // where both the temp copy and the final copy exist at once.
        val uri = sourceUri("minimal.epub")

        importer.import(listOf(uri)).single() as ImportResult.Imported

        val tempDir = File(booksDir(), ".tmp")
        assertThat(tempDir.listFiles().orEmpty().toList()).isEmpty()
    }

    @Test
    fun importWhenOrphanedFinalFileAlreadyExists_overwritesIt() = runTest {
        // Simulates the exact failure mode this fix targets: a file already sitting at the
        // final content-addressed path with no corresponding DB row -- e.g. left behind by the
        // old copy-then-delete code if the process was killed between the copy and the delete,
        // or by a renameTo that lands on a pre-existing stale file. Re-importing the same
        // content must still succeed and end up with exactly the right bytes at that path.
        val uri = sourceUri("minimal.epub")

        val first = importer.import(listOf(uri)).single() as ImportResult.Imported
        val finalFile = File(first.book.filePath)
        val hash = first.book.id
        repo.remove(hash)
        finalFile.writeText("corrupt leftover bytes from a killed process")

        val second = importer.import(listOf(uri)).single() as ImportResult.Imported

        assertThat(second.book.id).isEqualTo(hash)
        assertThat(File(second.book.filePath).readBytes()).isEqualTo(fixtureBytes("minimal.epub"))
    }

    @Test
    fun sweepTempFiles_deletesLeftovers() {
        val tempDir = File(File(context.filesDir, "books"), ".tmp")
        tempDir.mkdirs()
        val leftover = File(tempDir, "orphan-from-killed-process")
        leftover.writeText("partial")
        assertThat(leftover.exists()).isTrue()

        importer.sweepTempFiles()

        assertThat(leftover.exists()).isFalse()
    }

    private fun sourceUri(fixtureName: String): Uri {
        val file = File(sourceFolder.root, fixtureName)
        file.writeBytes(fixtureBytes(fixtureName))
        return Uri.fromFile(file)
    }

    private fun booksDir(): File = File(context.filesDir, "books")

    private fun fixtureBytes(name: String): ByteArray {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/$name")) {
            "Missing fixture: $name"
        }
        return stream.use { it.readBytes() }
    }
}
