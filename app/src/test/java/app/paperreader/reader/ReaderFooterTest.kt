package app.paperreader.reader

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.mediatype.MediaType
import org.robolectric.RobolectricTestRunner

/** [FooterMode.next] cycles declaration order and wraps from [FooterMode.NONE] back to [FooterMode.LOCATION]. */
@RunWith(RobolectricTestRunner::class)
class FooterModeTest {

    @Test
    fun next_cyclesInOrderAndWraps() {
        assertThat(FooterMode.LOCATION.next()).isEqualTo(FooterMode.PAGE_IN_BOOK)
        assertThat(FooterMode.PAGE_IN_BOOK.next()).isEqualTo(FooterMode.TIME_LEFT_CHAPTER)
        assertThat(FooterMode.TIME_LEFT_CHAPTER.next()).isEqualTo(FooterMode.TIME_LEFT_BOOK)
        assertThat(FooterMode.TIME_LEFT_BOOK.next()).isEqualTo(FooterMode.NONE)
        assertThat(FooterMode.NONE.next()).isEqualTo(FooterMode.LOCATION)
    }
}

/**
 * [footerText] formats each [FooterMode]. [Url]'s decoded-string constructor goes through
 * `android.net.Uri.parse` internally, so this needs [RobolectricTestRunner] (same as
 * `ReaderViewModelTest`) even though [footerText] itself is pure logic.
 */
@RunWith(RobolectricTestRunner::class)
class ReaderFooterTest {

    @Test
    fun location_matchesPlan1Format() {
        val locator = locatorAt(position = 42, progression = 0.1, totalProgression = 0.337)

        val text = footerText(FooterMode.LOCATION, locator, ReadingPaceTracker(), chapterCount = 10)

        assertThat(text).isEqualTo("Loc 42 · 34%")
    }

    @Test
    fun timeLeftBook_withNoEstimate_showsEstimating() {
        val locator = locatorAt(position = 1, progression = 0.0, totalProgression = 0.5)
        val pace = ReadingPaceTracker()
        pace.record(totalProgression = 0.5, atMillis = 0L) // single sample -> no estimate yet

        val text = footerText(FooterMode.TIME_LEFT_BOOK, locator, pace, chapterCount = 10)

        assertThat(text).isEqualTo("Estimating…")
    }

    @Test
    fun timeLeftBook_withEstimate_computesExpectedMinutes() {
        val locator = locatorAt(position = 1, progression = 0.0, totalProgression = 0.5)
        val pace = ReadingPaceTracker()
        // 10 minutes to advance 0.5 of totalProgression -> 20 minutes per whole book.
        pace.record(totalProgression = 0.0, atMillis = 0L)
        pace.record(totalProgression = 0.5, atMillis = 600_000L)

        val text = footerText(FooterMode.TIME_LEFT_BOOK, locator, pace, chapterCount = 10)

        // (1.0 - 0.5) totalProgression remaining * 20 minutes/unit = 10 minutes left.
        assertThat(text).isEqualTo("10 min left in book")
    }

    @Test
    fun none_isBlank() {
        val locator = locatorAt(position = 1, progression = 0.0, totalProgression = 0.5)

        val text = footerText(FooterMode.NONE, locator, ReadingPaceTracker(), chapterCount = 10)

        assertThat(text).isEqualTo("")
    }

    private fun locatorAt(position: Int, progression: Double, totalProgression: Double): Locator =
        Locator(
            href = requireNotNull(Url("chapter.xhtml")),
            mediaType = MediaType.XHTML,
            locations = Locator.Locations(
                position = position,
                progression = progression,
                totalProgression = totalProgression,
            ),
        )
}
