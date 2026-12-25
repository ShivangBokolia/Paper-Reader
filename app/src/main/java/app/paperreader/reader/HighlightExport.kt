package app.paperreader.reader

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import app.paperreader.data.Highlight
import java.io.File

/**
 * Renders [highlights] as a Markdown document under a `# $bookTitle` heading, one bullet per
 * highlight in the list's existing (reading) order -- see
 * [app.paperreader.data.HighlightRepository.observeForBook]. Reuses [highlightLocationLabel] for
 * the location column so the exported file's locations read identically to what Notes &
 * Highlights and the reader's own footer already show (same string, not re-derived).
 *
 * An empty [highlights] list produces just the title line -- a valid, near-empty file, never a
 * thrown exception or a refusal to export.
 */
fun buildExportMarkdown(bookTitle: String, highlights: List<Highlight>): String {
    val builder = StringBuilder("# $bookTitle\n\n")
    for (highlight in highlights) {
        val chapter = highlight.chapterTitle ?: "Untitled chapter"
        builder.append("- \"${highlight.text}\" — $chapter, ${highlightLocationLabel(highlight)}\n")
    }
    return builder.toString()
}

/**
 * Writes [markdown] to a file under the app's cache directory and wraps it in an
 * [Intent.ACTION_SEND] intent via [FileProvider] -- the caller (`NotesHighlightsScreen`'s
 * "Export" control, wired in `MainActivity`) wraps the result in
 * `Intent.createChooser(..., "Export highlights")` before calling `context.startActivity` so the
 * system share sheet (not a bare direct launch) is what the user sees; that share sheet is the
 * PRD's F33 "share/save dialog" -- this plan builds no custom save-dialog UI of its own.
 *
 * The destination directory ("exports" under [Context.cacheDir]) matches the `<cache-path>`
 * declared in `res/xml/file_paths.xml`, which the manifest's `FileProvider` `<provider>` entry
 * references; the authority string here (`"${context.packageName}.fileprovider"`) must match
 * that provider's `android:authorities` (`${applicationId}.fileprovider`) exactly.
 */
fun exportIntent(context: Context, bookTitle: String, markdown: String): Intent {
    val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val fileName = bookTitle.filter { it.isLetterOrDigit() || it == ' ' }
    val file = File(exportsDir, "$fileName.md")
    file.writeText(markdown)

    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    return Intent(Intent.ACTION_SEND).apply {
        type = "text/markdown"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
