package app.paperreader.importing

import app.paperreader.data.Book

/**
 * The outcome of attempting to import a single file into the library.
 *
 * One [ImportResult] is produced per file passed to [BookImporter.import];
 * the message shown to the user for [Duplicate] is assembled later by the
 * library layer, so this type carries no message for it.
 */
sealed interface ImportResult {
    data class Imported(val book: Book) : ImportResult
    data class Duplicate(val fileName: String) : ImportResult
    data class Rejected(val fileName: String, val message: String) : ImportResult
}
