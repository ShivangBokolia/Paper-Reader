package app.paperreader.display

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The app's shared colour palette: every screen reads its colours from [LocalAppPalette] instead
 * of hardcoding its own `Color(0xFF...)` constants, so dark mode (driven by
 * [DisplaySettings.darkMode]) is a single switch between [LightPalette] and [DarkPalette] rather
 * than a per-screen one.
 */
data class AppPalette(
    val pageBackground: Color,
    val text: Color,
    val subtleText: Color,
    val cardBackground: Color,
    val footerText: Color,
    val coverPlaceholder: Color,
    val highlightTint: Color,
)

val LightPalette = AppPalette(
    pageBackground = Color(0xFFF7F5EF),
    text = Color(0xFF000000),
    subtleText = Color(0xFF777777),
    cardBackground = Color(0xFFEDEAE0),
    footerText = Color(0xFF999999),
    coverPlaceholder = Color(0xFFCCCCCC),
    // A single pinned translucent black -- visible against the cream pageBackground, and not a
    // colour the user can choose (see the plan's Global Constraints: no per-highlight colour).
    highlightTint = Color(0x33000000),
)

val DarkPalette = AppPalette(
    pageBackground = Color(0xFF000000),
    text = Color(0xFFFFFFFF),
    subtleText = Color(0xFFAAAAAA),
    cardBackground = Color(0xFF1A1A1A),
    footerText = Color(0xFF888888),
    coverPlaceholder = Color(0xFF333333),
    // Translucent white counterpart of LightPalette.highlightTint -- visible against the black
    // pageBackground in dark mode.
    highlightTint = Color(0x33FFFFFF),
)

/** Defaults to [LightPalette] for any composable that, by mistake, reads it without a provider above. */
val LocalAppPalette = staticCompositionLocalOf { LightPalette }

/** Trivial helper so callers don't repeat the `if (darkMode) DarkPalette else LightPalette` check. */
fun AppPalette.forDarkMode(darkMode: Boolean): AppPalette = if (darkMode) DarkPalette else LightPalette
