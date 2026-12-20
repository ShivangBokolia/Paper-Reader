package app.paperreader.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.ForeignKey.Companion.CASCADE
import androidx.room.PrimaryKey

/**
 * The last reading position saved for a book, as an opaque Readium locator
 * JSON blob. Deleted automatically when its [Book] is deleted.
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
)
data class ReadingPosition(
    @PrimaryKey val bookId: String,
    val locatorJson: String,
    val updatedAt: Long,
)
