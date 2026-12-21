package app.paperreader.importing

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import app.paperreader.data.Book
import app.paperreader.data.BookFormat
import app.paperreader.data.BookRepository
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * Copies files the user picked into the library's own storage and registers
 * them with [BookRepository].
 *
 * Per file: stream the source into a temp file while hashing it, bail out
 * early as a [ImportResult.Duplicate] if that content is already in the
 * library (or already seen earlier in this same batch), extract metadata
 * from the temp copy, and only then move the temp file to its final
 * content-addressed path and insert the DB row. This ordering means a
 * process killed mid-import leaves at most an orphaned `.tmp` file (cleaned
 * up by [sweepTempFiles]) and never a half-copied book or a DB row pointing
 * at a file that was never written.
 *
 * Files are processed sequentially, in the order given.
 */
class BookImporter(
    private val context: Context,
    private val repo: BookRepository,
    private val extractor: MetadataExtractor,
    private val covers: CoverGenerator,
    private val clock: () -> Long,
) : Importer {

    private val booksDir = File(context.filesDir, "books").apply { mkdirs() }
    private val tempDir = File(booksDir, ".tmp").apply { mkdirs() }
    private val coversDir = File(context.filesDir, "covers").apply { mkdirs() }

    override suspend fun import(uris: List<Uri>): List<ImportResult> {
        val seenHashes = mutableSetOf<String>()
        return uris.map { uri -> importOne(uri, seenHashes) }
    }

    /** Deletes any leftover `.tmp` files from a previous import that never finished. */
    fun sweepTempFiles() {
        tempDir.listFiles()?.forEach { it.delete() }
    }

    private suspend fun importOne(uri: Uri, seenHashes: MutableSet<String>): ImportResult {
        val fileName = resolveFileName(uri)
        val format = resolveFormat(fileName, uri)
            ?: return ImportResult.Rejected(fileName, UNREADABLE_MESSAGE)

        val tempFile = File(tempDir, UUID.randomUUID().toString())
        val hash = try {
            streamAndHash(uri, tempFile)
        } catch (e: Exception) {
            tempFile.delete()
            return ImportResult.Rejected(fileName, UNREADABLE_MESSAGE)
        }

        if (repo.exists(hash) || hash in seenHashes) {
            tempFile.delete()
            return ImportResult.Duplicate(fileName)
        }

        val metadata = extractor.extract(tempFile, format).getOrElse { error ->
            tempFile.delete()
            return ImportResult.Rejected(fileName, error.message ?: UNREADABLE_MESSAGE)
        }

        seenHashes += hash

        val finalFile = File(booksDir, "$hash.${format.extension}")
        moveToFinalLocation(tempFile, finalFile)

        val title = metadata.title ?: fileNameWithoutExtension(fileName)
        val author = metadata.author ?: UNKNOWN_AUTHOR
        val coverBitmap = metadata.coverBitmap ?: covers.generate(title = title, author = author)
        val coverFile = File(coversDir, "$hash.png")
        FileOutputStream(coverFile).use { out -> coverBitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }

        val book = Book(
            id = hash,
            title = title,
            author = author,
            format = format,
            filePath = finalFile.absolutePath,
            coverPath = coverFile.absolutePath,
            addedAt = clock(),
            lastOpenedAt = null,
            progress = 0f,
            finished = false,
        )
        repo.insert(book)

        return ImportResult.Imported(book)
    }

    /**
     * Moves [tempFile] to [finalFile]. `renameTo` is a single atomic filesystem operation on the
     * normal path -- `.tmp` and the books dir are both under [booksDir], so this is a rename
     * within one filesystem, not a cross-filesystem move -- which is what actually gives the
     * "process killed mid-import leaves no half-copied file" guarantee: there's no window where
     * [finalFile] exists but is incomplete, unlike copy-then-delete.
     *
     * Falls back to copy+delete only if `renameTo` returns `false`, which can happen across
     * filesystems or on some Android storage configurations; this path is not atomic, but by the
     * time it runs [tempFile] is already fully written and hashed, so the worst case is the same
     * as before this fix (an orphaned temp file if killed mid-copy), not a new regression.
     */
    private fun moveToFinalLocation(tempFile: File, finalFile: File) {
        if (finalFile.exists()) finalFile.delete()
        if (tempFile.renameTo(finalFile)) return
        tempFile.copyTo(finalFile, overwrite = true)
        tempFile.delete()
    }

    private fun resolveFileName(uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    cursor.getString(idx)?.let { return it }
                }
            }
        }
        return uri.lastPathSegment ?: uri.toString()
    }

    private fun resolveFormat(fileName: String, uri: Uri): BookFormat? {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        formatByExtension[extension]?.let { return it }
        val mimeType = context.contentResolver.getType(uri)
        return mimeType?.let { formatByMimeType[it] }
    }

    private fun streamAndHash(uri: Uri, destination: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = context.contentResolver.openInputStream(uri) ?: throw UnreadableBookException()
        input.use { source ->
            FileOutputStream(destination).use { out ->
                val buffer = ByteArray(8192)
                while (true) {
                    val read = source.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                    out.write(buffer, 0, read)
                }
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun fileNameWithoutExtension(fileName: String): String {
        val dot = fileName.lastIndexOf('.')
        return if (dot > 0) fileName.substring(0, dot) else fileName
    }

    companion object {
        private const val UNREADABLE_MESSAGE = "This file couldn't be opened"
        private const val UNKNOWN_AUTHOR = "Unknown author"

        private val formatByExtension = mapOf(
            "epub" to BookFormat.EPUB,
            "pdf" to BookFormat.PDF,
        )
        private val formatByMimeType = mapOf(
            "application/epub+zip" to BookFormat.EPUB,
            "application/pdf" to BookFormat.PDF,
        )
    }
}

private val BookFormat.extension: String
    get() = when (this) {
        BookFormat.EPUB -> "epub"
        BookFormat.PDF -> "pdf"
    }
