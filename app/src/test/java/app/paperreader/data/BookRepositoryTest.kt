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
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BookRepositoryTest {

    private lateinit var db: PaperDatabase
    private lateinit var repository: BookRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, PaperDatabase::class.java).build()
        repository = BookRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun insertThenObserve_emitsBook() = runTest {
        val book = testBook()

        repository.insert(book)

        repository.observeBooks().test {
            assertThat(awaitItem()).containsExactly(book)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun savePosition_updatesProgressAndLastOpened() = runTest {
        val book = testBook()
        repository.insert(book)

        repository.savePosition(book.id, """{"href":"/chapter1.xhtml"}""", 0.42f)

        val updated = repository.get(book.id)
        assertThat(updated).isNotNull()
        assertThat(updated!!.progress).isEqualTo(0.42f)
        assertThat(updated.lastOpenedAt).isNotNull()
        assertThat(repository.position(book.id)).isEqualTo("""{"href":"/chapter1.xhtml"}""")
    }

    @Test
    fun savePositionAt99Percent_marksFinished() = runTest {
        val book = testBook()
        repository.insert(book)

        repository.savePosition(book.id, "{}", 0.99f)

        val updated = repository.get(book.id)
        assertThat(updated).isNotNull()
        assertThat(updated!!.finished).isTrue()
    }

    @Test
    fun savePositionBelow99Percent_doesNotMarkFinished() = runTest {
        val book = testBook()
        repository.insert(book)

        repository.savePosition(book.id, "{}", 0.98f)

        val updated = repository.get(book.id)
        assertThat(updated).isNotNull()
        assertThat(updated!!.finished).isFalse()
    }

    @Test
    fun removeBook_cascadesPosition() = runTest {
        val book = testBook()
        repository.insert(book)
        repository.savePosition(book.id, "{}", 0.5f)
        assertThat(repository.position(book.id)).isNotNull()

        repository.remove(book.id)

        assertThat(repository.exists(book.id)).isFalse()
        assertThat(repository.position(book.id)).isNull()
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
}
