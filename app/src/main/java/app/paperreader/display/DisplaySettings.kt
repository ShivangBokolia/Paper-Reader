package app.paperreader.display

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class FlashMode {
    OFF,
    EVERY_PAGE,
    EVERY_SIX_PAGES
}

/**
 * Display settings for the reader: color covers, dark mode, brightness, warmth,
 * warmth schedule, and flash mode.
 */
data class DisplaySettings(
    val colourCovers: Boolean = false,
    val darkMode: Boolean = false,
    val brightnessStep: Int = 24, // 0..24
    val warmthStep: Int = 0, // 0..24
    val warmthSchedule: Boolean = false,
    val flashMode: FlashMode = FlashMode.OFF,
    val showStatusBar: Boolean = true,
)

/**
 * Returns the effective warmth step based on the current time.
 * When warmthSchedule is false, returns warmthStep unchanged.
 * When warmthSchedule is true, returns 24 for 18:00-05:59 (inclusive), else 0.
 */
fun DisplaySettings.effectiveWarmthStep(now: LocalTime = LocalTime.now()): Int {
    if (!warmthSchedule) {
        return warmthStep
    }

    // Check if time is >= 18:00 or < 06:00
    return if (now >= LocalTime.of(18, 0) || now < LocalTime.of(6, 0)) {
        24
    } else {
        0
    }
}

/**
 * Converts a brightness step (0..24) to a fraction (0.02f..1f).
 * Step 0 maps to 0.02f (floor prevents fully black screen),
 * step 24 maps to 1f.
 */
fun Int.brightnessFraction(): Float {
    return (this / 24f).coerceIn(0.02f, 1f)
}

/**
 * Converts a warmth step (0..24) to an alpha value (0f..0.45f).
 * Step 0 maps to 0f, step 24 maps to 0.45f.
 */
fun Int.warmthAlpha(): Float {
    return (this / 24f).coerceIn(0f, 1f) * 0.45f
}

/**
 * Persists [DisplaySettings] across process death and app restarts via a Preferences [DataStore].
 * Unknown/missing keys fall back to [DisplaySettings]' own defaults (e.g. the first run, or a
 * store written by an older version missing a newer field), rather than failing to read.
 */
class DisplaySettingsStore(private val dataStore: DataStore<Preferences>) {

    val settings: Flow<DisplaySettings> = dataStore.data.map { prefs -> prefs.toDisplaySettings() }

    suspend fun update(transform: (DisplaySettings) -> DisplaySettings) {
        dataStore.edit { prefs ->
            val next = transform(prefs.toDisplaySettings())
            prefs[COLOUR_COVERS_KEY] = next.colourCovers
            prefs[DARK_MODE_KEY] = next.darkMode
            prefs[BRIGHTNESS_STEP_KEY] = next.brightnessStep
            prefs[WARMTH_STEP_KEY] = next.warmthStep
            prefs[WARMTH_SCHEDULE_KEY] = next.warmthSchedule
            prefs[FLASH_MODE_KEY] = next.flashMode.name
            prefs[SHOW_STATUS_BAR_KEY] = next.showStatusBar
        }
    }

    private fun Preferences.toDisplaySettings(): DisplaySettings {
        val defaults = DisplaySettings()
        return DisplaySettings(
            colourCovers = this[COLOUR_COVERS_KEY] ?: defaults.colourCovers,
            darkMode = this[DARK_MODE_KEY] ?: defaults.darkMode,
            brightnessStep = this[BRIGHTNESS_STEP_KEY] ?: defaults.brightnessStep,
            warmthStep = this[WARMTH_STEP_KEY] ?: defaults.warmthStep,
            warmthSchedule = this[WARMTH_SCHEDULE_KEY] ?: defaults.warmthSchedule,
            flashMode = this[FLASH_MODE_KEY]?.let { name -> enumOrNull<FlashMode>(name) } ?: defaults.flashMode,
            showStatusBar = this[SHOW_STATUS_BAR_KEY] ?: defaults.showStatusBar,
        )
    }

    private inline fun <reified T : Enum<T>> enumOrNull(name: String): T? =
        enumValues<T>().firstOrNull { it.name == name }

    private companion object {
        val COLOUR_COVERS_KEY = booleanPreferencesKey("display_colour_covers")
        val DARK_MODE_KEY = booleanPreferencesKey("display_dark_mode")
        val BRIGHTNESS_STEP_KEY = intPreferencesKey("display_brightness_step")
        val WARMTH_STEP_KEY = intPreferencesKey("display_warmth_step")
        val WARMTH_SCHEDULE_KEY = booleanPreferencesKey("display_warmth_schedule")
        val FLASH_MODE_KEY = stringPreferencesKey("display_flash_mode")
        val SHOW_STATUS_BAR_KEY = booleanPreferencesKey("display_show_status_bar")
    }
}
