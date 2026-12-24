package app.paperreader.reader

import app.paperreader.data.Highlight
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.mediatype.MediaType
import org.robolectric.RobolectricTestRunner

/**
 * [highlightLocationLabel] must reuse [footerText]'s [FooterMode.LOCATION] formula byte-for-byte
 * (see `ReaderFooterTest.location_matchesPlan1Format`) -- it just applies it to a persisted
 * [Highlight]'s stored locator instead of the navigator's live one.
 */
@RunWith(RobolectricTestRunner::class)
class NotesHighlightsScreenTest {

    @Test
    fun highlightLocationLabel_withValidLocatorJson_matchesFooterFormat() {
        val locator = Locator(
            href = requireNotNull(Url("chapter.xhtml")),
            mediaType = MediaType.XHTML,
            locations = Locator.Locations(position = 42, totalProgression = 0.337),
        )
        val highlight = testHighlight(locatorJson = locator.toJSON().toString(), progression = 0.337)

        assertThat(highlightLocationLabel(highlight)).isEqualTo("Loc 42 · 34%")
    }

    @Test
    fun highlightLocationLabel_withUnparseableLocatorJson_fallsBackToProgressionOnly() {
        val highlight = testHighlight(locatorJson = "not valid json", progression = 0.5)

        assertThat(highlightLocationLabel(highlight)).isEqualTo("Loc – · 50%")
    }

    private fun testHighlight(locatorJson: String, progression: Double) = Highlight(
        id = "highlight-1",
        bookId = "book-1",
        locatorJson = locatorJson,
        text = "highlighted text",
        chapterTitle = "Chapter 1",
        progression = progression,
        createdAt = 1_000L,
    )
}
