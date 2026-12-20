package app.paperreader.library

import app.paperreader.data.Book
import kotlin.math.roundToInt

/**
 * The label shown under a book's cover (or beside it in list view):
 * "New" before it's ever been opened, "Finished" once it's past the
 * finished threshold ([Book.finished]), otherwise the rounded percent
 * complete.
 */
fun progressLabel(book: Book): String = when {
    book.lastOpenedAt == null -> "New"
    book.finished -> "Finished"
    else -> "${(book.progress * 100).roundToInt()}%"
}
