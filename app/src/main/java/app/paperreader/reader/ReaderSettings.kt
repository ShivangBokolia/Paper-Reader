package app.paperreader.reader

import androidx.compose.ui.graphics.toArgb
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.paperreader.display.AppPalette
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.Color
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.TextAlign
import org.readium.r2.shared.ExperimentalReadiumApi

/**
 * A font bundled under [app.paperreader.reader] -- `label` is what [AaPanel] shows on its chip,
 * `family` is the exact CSS font-family name registered on the EPUB navigator's font-face
 * declarations (see the navigator configuration in `ReaderScreen.kt`), which must match
 * character-for-character or the navigator silently falls back to the publication's own font.
 */
enum class ReaderFont(val label: String, val family: String) {
    LITERATA("Literata", "Literata"),
    SOURCE_SERIF("Source Serif", "Source Serif 4"),
    INTER("Inter", "Inter"),
    OPEN_DYSLEXIC("OpenDyslexic", "OpenDyslexic"),
}

enum class Spacing { TIGHT, NORMAL, LOOSE }
enum class Margins { NARROW, NORMAL, WIDE }
enum class Align { LEFT, JUSTIFIED }
enum class OrientationLock { AUTO, PORTRAIT, LANDSCAPE }

/** The reader's "Aa" display settings -- everything [AaPanel] lets the user change. */
data class ReaderSettings(
    val font: ReaderFont = ReaderFont.LITERATA,
    /** Index into [FONT_SIZE_STEPS], 0..7. Out-of-range values are clamped in [toEpubPreferences]. */
    val sizeStep: Int = 3,
    val spacing: Spacing = Spacing.NORMAL,
    val margins: Margins = Margins.NORMAL,
    val align: Align = Align.LEFT,
    val orientation: OrientationLock = OrientationLock.AUTO,
    val footerMode: FooterMode = FooterMode.LOCATION,
    val showStatusBar: Boolean = false,
)

/** Fixed font-size scale: index 3 (the default) is 1.15, i.e. 15% above the navigator's base size. */
val FONT_SIZE_STEPS = listOf(0.8, 0.9, 1.0, 1.15, 1.3, 1.5, 1.75, 2.0)

/**
 * Maps this app's [ReaderSettings] onto Readium's [EpubPreferences] using the fixed tables from
 * the plan: font size steps, line heights, page margins, and the two-case text alignment map.
 * [ReaderSettings.sizeStep] is clamped to a valid [FONT_SIZE_STEPS] index rather than throwing --
 * a value drifting out of range (e.g. from a future narrower table) should degrade to the nearest
 * valid step, not crash the reader.
 *
 * [palette] supplies the navigator's background/text colours (so the EPUB content matches the
 * app's current light/dark palette) instead of hardcoding light-mode values.
 */
@OptIn(ExperimentalReadiumApi::class)
fun ReaderSettings.toEpubPreferences(palette: AppPalette): EpubPreferences {
    val clampedStep = sizeStep.coerceIn(0, FONT_SIZE_STEPS.lastIndex)
    val lineHeight = when (spacing) {
        Spacing.TIGHT -> 1.2
        Spacing.NORMAL -> 1.4
        Spacing.LOOSE -> 1.7
    }
    val pageMargins = when (margins) {
        Margins.NARROW -> 0.5
        Margins.NORMAL -> 1.0
        Margins.WIDE -> 1.5
    }
    val textAlign = when (align) {
        Align.LEFT -> TextAlign.START
        Align.JUSTIFIED -> TextAlign.JUSTIFY
    }
    return EpubPreferences(
        fontFamily = FontFamily(font.family),
        fontSize = FONT_SIZE_STEPS[clampedStep],
        lineHeight = lineHeight,
        pageMargins = pageMargins,
        textAlign = textAlign,
        publisherStyles = false,
        scroll = false,
        backgroundColor = Color(palette.pageBackground.toArgb()),
        textColor = Color(palette.text.toArgb()),
    )
}

/**
 * Persists [ReaderSettings] across process death and app restarts via a Preferences [DataStore].
 * Unknown/missing keys fall back to [ReaderSettings]' own defaults (e.g. the first run, or a
 * store written by an older version missing a newer field), rather than failing to read.
 */
class ReaderSettingsStore(private val dataStore: DataStore<Preferences>) {

    val settings: Flow<ReaderSettings> = dataStore.data.map { prefs -> prefs.toReaderSettings() }

    suspend fun update(transform: (ReaderSettings) -> ReaderSettings) {
        dataStore.edit { prefs ->
            val next = transform(prefs.toReaderSettings())
            prefs[FONT_KEY] = next.font.name
            prefs[SIZE_STEP_KEY] = next.sizeStep
            prefs[SPACING_KEY] = next.spacing.name
            prefs[MARGINS_KEY] = next.margins.name
            prefs[ALIGN_KEY] = next.align.name
            prefs[ORIENTATION_KEY] = next.orientation.name
            prefs[FOOTER_MODE_KEY] = next.footerMode.name
            prefs[SHOW_STATUS_BAR_KEY] = next.showStatusBar
        }
    }

    private fun Preferences.toReaderSettings(): ReaderSettings {
        val defaults = ReaderSettings()
        return ReaderSettings(
            font = this[FONT_KEY]?.let { name -> enumOrNull<ReaderFont>(name) } ?: defaults.font,
            sizeStep = this[SIZE_STEP_KEY] ?: defaults.sizeStep,
            spacing = this[SPACING_KEY]?.let { name -> enumOrNull<Spacing>(name) } ?: defaults.spacing,
            margins = this[MARGINS_KEY]?.let { name -> enumOrNull<Margins>(name) } ?: defaults.margins,
            align = this[ALIGN_KEY]?.let { name -> enumOrNull<Align>(name) } ?: defaults.align,
            orientation = this[ORIENTATION_KEY]?.let { name -> enumOrNull<OrientationLock>(name) }
                ?: defaults.orientation,
            footerMode = this[FOOTER_MODE_KEY]?.let { name -> enumOrNull<FooterMode>(name) }
                ?: defaults.footerMode,
            showStatusBar = this[SHOW_STATUS_BAR_KEY] ?: defaults.showStatusBar,
        )
    }

    private inline fun <reified T : Enum<T>> enumOrNull(name: String): T? =
        enumValues<T>().firstOrNull { it.name == name }

    private companion object {
        val FONT_KEY = stringPreferencesKey("reader_font")
        val SIZE_STEP_KEY = intPreferencesKey("reader_size_step")
        val SPACING_KEY = stringPreferencesKey("reader_spacing")
        val MARGINS_KEY = stringPreferencesKey("reader_margins")
        val ALIGN_KEY = stringPreferencesKey("reader_align")
        val ORIENTATION_KEY = stringPreferencesKey("reader_orientation")
        val FOOTER_MODE_KEY = stringPreferencesKey("reader_footer_mode")
        val SHOW_STATUS_BAR_KEY = booleanPreferencesKey("reader_show_status_bar")
    }
}
