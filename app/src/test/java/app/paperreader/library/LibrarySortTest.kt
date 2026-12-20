package app.paperreader.library

import app.paperreader.data.Book
import app.paperreader.data.BookFormat
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LibrarySortTest {

    @Test
    fun recent_putsNeverOpenedLast() {
        val openedOld = book(id = "openedOld", lastOpenedAt = 3_000L, addedAt = 100L)
        val openedRecent = book(id = "openedRecent", lastOpenedAt = 5_000L, addedAt = 200L)
        val neverOpenedNewer = book(id = "neverOpenedNewer", lastOpenedAt = null, addedAt = 400L)
        val neverOpenedOlder = book(id = "neverOpenedOlder", lastOpenedAt = null, addedAt = 300L)
        val books = listOf(openedOld, neverOpenedNewer, openedRecent, neverOpenedOlder)

        val sorted = books.sortedFor(LibrarySort.RECENT)

        assertThat(sorted.map { it.id }).containsExactly(
            "openedRecent",
            "openedOld",
            "neverOpenedNewer",
            "neverOpenedOlder",
        ).inOrder()
    }

    @Test
    fun title_ignoresCaseAndAccents() {
        val books = listOf(
            book(id = "emile", title = "émile"),
            book(id = "apple", title = "Apple"),
            book(id = "zebra", title = "zebra"),
        )

        val sorted = books.sortedFor(LibrarySort.TITLE)

        assertThat(sorted.map { it.title }).containsExactly("Apple", "émile", "zebra").inOrder()
    }

    private fun book(
        id: String,
        title: String = "Title $id",
        lastOpenedAt: Long? = null,
        addedAt: Long = 0L,
    ) = Book(
        id = id,
        title = title,
        author = "Author",
        format = BookFormat.EPUB,
        filePath = "/books/$id.epub",
        coverPath = null,
        addedAt = addedAt,
        lastOpenedAt = lastOpenedAt,
        progress = 0f,
        finished = false,
    )
}
