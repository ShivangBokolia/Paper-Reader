package app.paperreader.reader

import androidx.annotation.ColorInt
import app.paperreader.data.Highlight
import org.json.JSONObject
import org.readium.r2.navigator.Decoration
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator

/**
 * Maps a persisted [Highlight] to the Readium [Decoration] that renders it as a grey underlay.
 * [tint] is passed in rather than read from [app.paperreader.display.AppPalette] directly so this
 * mapping stays a plain function -- the caller (an `@Composable`, see `EpubNavigatorHost` in
 * `ReaderScreen.kt`) resolves `palette.highlightTint.toArgb()` once and hands it in here.
 *
 * [Decoration.Style.Highlight.isActive] is never set `true` -- this plan has no "selected
 * highlight" concept, every highlight renders identically.
 */
@OptIn(ExperimentalReadiumApi::class)
fun Highlight.toDecoration(@ColorInt tint: Int): Decoration = Decoration(
    id = id,
    locator = Locator.fromJSON(JSONObject(locatorJson)) ?: error("invalid stored locator"),
    style = Decoration.Style.Highlight(tint = tint),
)

@OptIn(ExperimentalReadiumApi::class)
fun List<Highlight>.toDecorations(@ColorInt tint: Int): List<Decoration> = map { it.toDecoration(tint) }
