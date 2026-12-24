package app.paperreader.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.mediatype.MediaType
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HighlightRepositoryTest {

    private lateinit var db: PaperDatabase
    private lateinit var bookRepository: BookRepository
    private lateinit var repository: HighlightRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, PaperDatabase::class.java).build()
        bookRepository = BookRepository(db)
        repository = HighlightRepository(db.highlightDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun add_thenObserveForBook_emitsHighlightOrderedByProgression() = runTest {
        val book = testBook()
        bookRepository.insert(book)

        // Added first, but further along in the book than the one added second.
        repository.add(book.id, locatorAt(progression = 0.9))
        // Added second, but earlier in the book - should still sort first.
        repository.add(book.id, locatorAt(progression = 0.1))

        repository.observeForBook(book.id).test {
            val emitted = awaitItem()
            assertThat(emitted).hasSize(2)
            assertThat(emitted.map { it.progression }).isEqualTo(listOf(0.1, 0.9))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun remove_deletesTheHighlight() = runTest {
        val book = testBook()
        bookRepository.insert(book)
        val highlight = repository.add(book.id, locatorAt(progression = 0.5))

        repository.remove(highlight.id)

        repository.observeForBook(book.id).test {
            assertThat(awaitItem()).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun removingBook_cascadeDeletesItsHighlights() = runTest {
        val book = testBook()
        bookRepository.insert(book)
        repository.add(book.id, locatorAt(progression = 0.5))

        bookRepository.remove(book.id)

        repository.observeForBook(book.id).test {
            assertThat(awaitItem()).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun testBook(id: String = "sha256-deadbeef") = Book(
        id = id,
        title = "Test Title",
        author = "Test Author",
        format = BookFormat.EPUB,
        filePath = "/storage/books/$id.epub",
        coverPath = null,
        addedAt = 1_000L,
        lastOpenedAt = null,
        progress = 0f,
        finished = false,
    )

    private fun locatorAt(progression: Double): Locator = Locator(
        href = requireNotNull(Url("chapter.xhtml")),
        mediaType = MediaType.XHTML,
        title = "Chapter 1",
        locations = Locator.Locations(totalProgression = progression),
        text = Locator.Text(highlight = "highlighted text"),
    )
}
