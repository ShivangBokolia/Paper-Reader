package app.paperreader.data

import java.util.UUID
import kotlinx.coroutines.flow.Flow
import org.readium.r2.shared.publication.Locator

/**
 * Single entry point for reading and writing a book's highlights.
 */
class HighlightRepository(private val dao: HighlightDao) {

    fun observeForBook(bookId: String): Flow<List<Highlight>> = dao.observeForBook(bookId)

    /** Builds a [Highlight] from [locator], inserts it, and returns it. */
    suspend fun add(bookId: String, locator: Locator): Highlight {
        val highlight = Highlight(
            id = UUID.randomUUID().toString(),
            bookId = bookId,
            locatorJson = locator.toJSON().toString(),
            text = locator.text.highlight ?: "",
            chapterTitle = locator.title,
            progression = locator.locations.totalProgression ?: 0.0,
            createdAt = System.currentTimeMillis(),
        )
        dao.insert(highlight)
        return highlight
    }

    suspend fun remove(id: String) = dao.deleteById(id)
}
