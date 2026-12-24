package app.paperreader.reader

import app.paperreader.data.Highlight
import com.google.common.truth.Truth.assertThat
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.navigator.Decoration
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.mediatype.MediaType
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalReadiumApi::class)
@RunWith(RobolectricTestRunner::class)
class HighlightDecorationsTest {

    private val locator = Locator(
        href = requireNotNull(Url("chapter.xhtml")),
        mediaType = MediaType.XHTML,
        title = "Chapter 1",
        locations = Locator.Locations(totalProgression = 0.5),
        text = Locator.Text(highlight = "highlighted text"),
    )

    private fun testHighlight(id: String = "highlight-1") = Highlight(
        id = id,
        bookId = "book-1",
        locatorJson = locator.toJSON().toString(),
        text = "highlighted text",
        chapterTitle = "Chapter 1",
        progression = 0.5,
        createdAt = 1_000L,
    )

    @Test
    fun toDecoration_mapsIdLocatorAndTint() {
        val highlight = testHighlight()
        val tint = 0x33000000.toInt()

        val decoration = highlight.toDecoration(tint)

        assertThat(decoration.id).isEqualTo(highlight.id)
        assertThat(decoration.locator).isEqualTo(Locator.fromJSON(JSONObject(highlight.locatorJson)))
        val style = decoration.style as Decoration.Style.Highlight
        assertThat(style.tint).isEqualTo(tint)
    }

    @Test
    fun toDecorations_mapsEveryHighlightInOrder() {
        val highlights = listOf(testHighlight(id = "highlight-1"), testHighlight(id = "highlight-2"))
        val tint = 0x33FFFFFF.toInt()

        val decorations = highlights.toDecorations(tint)

        assertThat(decorations.map { it.id }).isEqualTo(listOf("highlight-1", "highlight-2"))
        assertThat(decorations).hasSize(2)
        decorations.forEach { decoration ->
            val style = decoration.style as Decoration.Style.Highlight
            assertThat(style.tint).isEqualTo(tint)
        }
    }
}
