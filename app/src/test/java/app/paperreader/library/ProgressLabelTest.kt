package app.paperreader.library

import app.paperreader.data.Book
import app.paperreader.data.BookFormat
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ProgressLabelTest {

    @Test
    fun neverOpened_isNew() {
        val book = book(lastOpenedAt = null, progress = 0f, finished = false)

        assertThat(progressLabel(book)).isEqualTo("New")
    }

    @Test
    fun opened42Percent_is42() {
        val book = book(lastOpenedAt = 1_000L, progress = 0.42f, finished = false)

        assertThat(progressLabel(book)).isEqualTo("42%")
    }

    @Test
    fun finished_isFinished() {
        val book = book(lastOpenedAt = 1_000L, progress = 1f, finished = true)

        assertThat(progressLabel(book)).isEqualTo("Finished")
    }

    private fun book(lastOpenedAt: Long?, progress: Float, finished: Boolean) = Book(
        id = "id",
        title = "Title",
        author = "Author",
        format = BookFormat.EPUB,
        filePath = "/books/id.epub",
        coverPath = null,
        addedAt = 0L,
        lastOpenedAt = lastOpenedAt,
        progress = progress,
        finished = finished,
    )
}
