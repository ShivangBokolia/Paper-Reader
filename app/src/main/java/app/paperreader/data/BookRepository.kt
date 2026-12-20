package app.paperreader.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow

/**
 * Single entry point for reading and writing the local library: books and
 * their saved reading positions.
 *
 * Positions are written immediately on every call to [savePosition] (no
 * batching), and the position row plus the book's denormalized
 * progress/lastOpenedAt/finished fields are written in a single database
 * transaction so that a killed process never leaves them inconsistent with
 * each other: either both writes land, or neither does.
 */
class BookRepository(private val db: PaperDatabase) {

    private val bookDao = db.bookDao()
    private val positionDao = db.positionDao()

    fun observeBooks(): Flow<List<Book>> = bookDao.observeBooks()

    suspend fun get(id: String): Book? = bookDao.get(id)

    suspend fun exists(id: String): Boolean = bookDao.exists(id)

    suspend fun insert(book: Book) = bookDao.insert(book)

    /** Deletes the book row (and, via cascade, its saved position). Caller deletes any files. */
    suspend fun remove(id: String) = bookDao.deleteById(id)

    suspend fun savePosition(bookId: String, locatorJson: String, progress: Float) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            positionDao.upsert(ReadingPosition(bookId = bookId, locatorJson = locatorJson, updatedAt = now))
            bookDao.updateProgress(
                id = bookId,
                progress = progress,
                lastOpenedAt = now,
                finished = progress >= 0.99f,
            )
        }
    }

    suspend fun position(bookId: String): String? = positionDao.getLocator(bookId)
}
