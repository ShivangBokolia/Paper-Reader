package app.paperreader.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.ForeignKey.Companion.CASCADE
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A user-created highlight anchored to a Readium locator within a book.
 * Deleted automatically when its [Book] is deleted.
 *
 * [locatorJson] is the full `Locator.toJSON().toString()` (same pattern
 * [ReadingPosition.locatorJson] already uses). [text], [chapterTitle], and
 * [progression] are denormalized from that locator at creation time so list
 * and export queries never need to re-parse JSON: [text] is the locator's
 * `text.highlight`, [chapterTitle] is the locator's `title`, and
 * [progression] is the locator's `locations.totalProgression` (defaulting to
 * `0.0`), kept purely so [HighlightDao] can `ORDER BY` it directly - a
 * highlight list in reading order, not insertion order.
 */
@Entity(
    foreignKeys = [
        ForeignKey(
            entity = Book::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = CASCADE,
        ),
    ],
    indices = [Index("bookId")],
)
data class Highlight(
    @PrimaryKey val id: String,
    val bookId: String,
    val locatorJson: String,
    val text: String,
    val chapterTitle: String?,
    val progression: Double,
    val createdAt: Long,
)
