package app.paperreader.data

import kotlinx.coroutines.flow.Flow

/**
 * Single entry point for reading and writing the local library: books and
 * their saved reading positions.
 *
 * Positions are written immediately on every call to [savePosition] (no
 * batching) so that a killed process never loses more than the position it
 * never saved.
 */
class BookRepository(db: PaperDatabase) {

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
        positionDao.upsert(ReadingPosition(bookId = bookId, locatorJson = locatorJson, updatedAt = now))
        bookDao.updateProgress(
            id = bookId,
            progress = progress,
            lastOpenedAt = now,
            finished = progress >= 0.99f,
        )
    }

    suspend fun position(bookId: String): String? = positionDao.getLocator(bookId)
}
