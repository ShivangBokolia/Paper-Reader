package app.paperreader.reader

import app.paperreader.data.Highlight
import kotlin.math.roundToInt
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator

/**
 * The footer's display mode -- tapping the footer (see `ReaderScreen.kt`'s `EpubNavigatorHost`)
 * calls [next] to cycle to the next mode and persists the result via [ReaderSettings.footerMode].
 */
enum class FooterMode {
    LOCATION,
    PAGE_IN_BOOK,
    TIME_LEFT_CHAPTER,
    TIME_LEFT_BOOK,
    NONE,
}

/** Cycles [FooterMode] in declaration order, wrapping from [FooterMode.NONE] back to [FooterMode.LOCATION]. */
fun FooterMode.next(): FooterMode {
    val modes = FooterMode.entries
    return modes[(ordinal + 1) % modes.size]
}

/**
 * Formats the reader footer for [mode] against [locator], [pace], and [chapterCount] (the
 * publication's `readingOrder.size`, i.e. its number of spine items -- see `ReaderScreen.kt`'s
 * `EpubNavigatorHost`).
 *
 * [FooterMode.LOCATION] is unchanged from Plan 1's original hardcoded footer -- byte-identical,
 * pinned by `ReaderFooterTest.location_matchesPlan1Format`.
 *
 * [FooterMode.PAGE_IN_BOOK] and the two `TIME_LEFT_*` modes are explicitly pinned approximations,
 * not precise calculations, because Plan 1 doesn't expose a real pagination model or per-resource
 * lengths:
 * - [FooterMode.PAGE_IN_BOOK] uses [chapterCount] as a page-count stand-in -- the PRD's real
 *   "page in book" concept needs a page model this plan does not build.
 * - [FooterMode.TIME_LEFT_CHAPTER] treats every chapter as an equal fraction of the book (dividing
 *   the chapter-local remaining progression by [chapterCount]), rather than weighting by each
 *   resource's real length.
 *
 * Both `TIME_LEFT_*` modes fall back to `"Estimating…"` while [pace] doesn't yet have enough
 * samples to produce a rate (see [ReadingPaceTracker.estimateMinutesPerUnitProgression]).
 */
fun footerText(mode: FooterMode, locator: Locator, pace: ReadingPaceTracker, chapterCount: Int): String =
    when (mode) {
        FooterMode.LOCATION -> locationLabel(locator)

        FooterMode.PAGE_IN_BOOK -> {
            val page = ((locator.locations.totalProgression ?: 0.0) * chapterCount).roundToInt().coerceAtLeast(1)
            "Page $page of $chapterCount"
        }

        FooterMode.TIME_LEFT_CHAPTER -> {
            val minutesPerUnit = pace.estimateMinutesPerUnitProgression()
            if (minutesPerUnit == null) {
                ESTIMATING
            } else {
                val remainingInChapter = (1.0 - (locator.locations.progression ?: 0.0)) / chapterCount.coerceAtLeast(1)
                "${(remainingInChapter * minutesPerUnit).roundToInt()} min left in chapter"
            }
        }

        FooterMode.TIME_LEFT_BOOK -> {
            val minutesPerUnit = pace.estimateMinutesPerUnitProgression()
            if (minutesPerUnit == null) {
                ESTIMATING
            } else {
                val remainingInBook = 1.0 - (locator.locations.totalProgression ?: 0.0)
                "${(remainingInBook * minutesPerUnit).roundToInt()} min left in book"
            }
        }

        FooterMode.NONE -> ""
    }

/**
 * The "Loc N · P%" string shared by [footerText]'s [FooterMode.LOCATION] case and
 * [highlightLocationLabel] -- Plan 1's original hardcoded footer format, byte-identical, pinned
 * by `ReaderFooterTest.location_matchesPlan1Format`.
 */
private fun locationLabel(locator: Locator): String {
    val location = locator.locations.position?.toString() ?: "–"
    val percent = ((locator.locations.totalProgression ?: 0.0) * 100).roundToInt()
    return "Loc $location · $percent%"
}

/**
 * The same "Loc N · P%" string the reader's own footer shows (see [locationLabel]), computed for
 * a persisted [Highlight] rather than the navigator's live locator -- so Notes & Highlights'
 * location column reads identically to what the reader already shows elsewhere. Parses
 * [Highlight.locatorJson] back into a [Locator] (same pattern `HighlightDecorations.kt`'s
 * `toDecoration` already uses) to recover the `position` the footer's formula needs, which
 * [Highlight.progression] alone doesn't carry. Falls back to [Highlight.progression] with no
 * position ("Loc – · P%") if the stored JSON can't be parsed -- this should never actually
 * happen, since [Highlight.locatorJson] is always written from a real [Locator].
 */
fun highlightLocationLabel(highlight: Highlight): String {
    val locator = runCatching { Locator.fromJSON(JSONObject(highlight.locatorJson)) }.getOrNull()
    return if (locator != null) {
        locationLabel(locator)
    } else {
        "Loc – · ${(highlight.progression * 100).roundToInt()}%"
    }
}

private const val ESTIMATING = "Estimating…"
