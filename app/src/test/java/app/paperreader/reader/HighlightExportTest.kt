package app.paperreader.reader

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import app.paperreader.data.Highlight
import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * [buildExportMarkdown] formats a book's highlights as Markdown, reusing
 * [highlightLocationLabel] for the location column (see `NotesHighlightsScreenTest`) rather than
 * re-deriving it. [exportIntent] wraps that Markdown in a share [Intent] via `FileProvider` --
 * the actual system share sheet is exercised manually (Task 9); this just checks the Intent is
 * shaped correctly (ACTION_SEND, a `content://` stream extra, read-permission grant).
 */
@RunWith(RobolectricTestRunner::class)
class HighlightExportTest {

    @Test
    fun buildExportMarkdown_withHighlights_matchesExpectedFormat() {
        val highlights = listOf(
            testHighlight(id = "h1", text = "first highlight", chapterTitle = "Chapter 1", progression = 0.1),
            testHighlight(id = "h2", text = "second highlight", chapterTitle = null, progression = 0.5),
        )

        val markdown = buildExportMarkdown("My Book", highlights)

        val expected = "# My Book\n\n" +
            "- \"first highlight\" — Chapter 1, ${highlightLocationLabel(highlights[0])}\n" +
            "- \"second highlight\" — Untitled chapter, ${highlightLocationLabel(highlights[1])}\n"
        assertThat(markdown).isEqualTo(expected)
    }

    @Test
    fun buildExportMarkdown_withNoHighlights_isJustTheTitleLine() {
        val markdown = buildExportMarkdown("My Book", emptyList())

        assertThat(markdown).isEqualTo("# My Book\n\n")
    }

    @Test
    fun exportIntent_buildsShareableSendIntent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val markdown = buildExportMarkdown("My Book", emptyList())

        val intent = exportIntent(context, "My Book", markdown)

        assertThat(intent.action).isEqualTo(Intent.ACTION_SEND)
        assertThat(intent.type).isEqualTo("text/markdown")
        assertThat(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION).isNotEqualTo(0)
        val uri = intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)
        assertThat(uri).isNotNull()
        assertThat(uri?.authority).isEqualTo("${context.packageName}.fileprovider")
    }

    @Test
    fun exportIntentOrNull_whenWriteFails_returnsNullInsteadOfThrowing() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bookTitle = "Crash Book"
        val fileName = bookTitle.filter { it.isLetterOrDigit() || it == ' ' }
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        // Pre-create a directory at the exact path exportIntent would try to write the export
        // file to, so File.writeText fails (you can't write file contents into a path that's
        // already a directory) -- a real filesystem failure, not a mock, exercising the same
        // IOException path a full/unwritable cache partition would hit.
        File(exportsDir, "$fileName.md").mkdirs()

        val intent = exportIntentOrNull(context, bookTitle, buildExportMarkdown(bookTitle, emptyList()))

        assertThat(intent).isNull()
    }

    private fun testHighlight(id: String, text: String, chapterTitle: String?, progression: Double) = Highlight(
        id = id,
        bookId = "book-1",
        locatorJson = "not valid json",
        text = text,
        chapterTitle = chapterTitle,
        progression = progression,
        createdAt = 1_000L,
    )
}
