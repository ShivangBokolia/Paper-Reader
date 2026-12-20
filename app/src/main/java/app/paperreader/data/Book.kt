package app.paperreader.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Supported source formats for a book in the library. */
enum class BookFormat { EPUB, PDF }

/**
 * A book in the local library.
 *
 * [id] is the sha256 hex digest of the source file, used as a stable,
 * content-addressed identifier. [filePath] and [coverPath] point at files on
 * local storage; this entity never stores file bytes itself.
 */
@Entity
data class Book(
    @PrimaryKey val id: String,
    val title: String,
    val author: String,
    val format: BookFormat,
    val filePath: String,
    val coverPath: String?,
    val addedAt: Long,
    val lastOpenedAt: Long?,
    val progress: Float,
    val finished: Boolean,
)
