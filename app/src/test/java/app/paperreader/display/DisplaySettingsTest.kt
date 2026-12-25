package app.paperreader.display

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import java.io.File
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DisplaySettingsTest {

    @Test
    fun defaults_areColourCoversOffDarkModeOffBrightnessMaxWarmthNoneFlashOff() {
        val defaults = DisplaySettings()

        assertThat(defaults.colourCovers).isFalse()
        assertThat(defaults.darkMode).isFalse()
        assertThat(defaults.brightnessStep).isEqualTo(24)
        assertThat(defaults.warmthStep).isEqualTo(0)
        assertThat(defaults.warmthSchedule).isFalse()
        assertThat(defaults.flashMode).isEqualTo(FlashMode.OFF)
        assertThat(defaults.showStatusBar).isTrue()
    }

    @Test
    fun effectiveWarmthStep_scheduleOff_returnsRawWarmthStep() {
        val settings = DisplaySettings(warmthSchedule = false, warmthStep = 10)
        val effective = settings.effectiveWarmthStep(now = LocalTime.of(20, 0))

        assertThat(effective).isEqualTo(10)
    }

    @Test
    fun effectiveWarmthStep_scheduleOn_isFullAtTwentyAndZeroAtNoon() {
        val settingsScheduleOn = DisplaySettings(warmthSchedule = true, warmthStep = 10)

        val at20 = settingsScheduleOn.effectiveWarmthStep(now = LocalTime.of(20, 0))
        val at12 = settingsScheduleOn.effectiveWarmthStep(now = LocalTime.of(12, 0))

        assertThat(at20).isEqualTo(24)
        assertThat(at12).isEqualTo(0)
    }

    @Test
    fun effectiveWarmthStep_scheduleOn_boundaryAtEighteenHundred() {
        val settingsScheduleOn = DisplaySettings(warmthSchedule = true, warmthStep = 10)

        val at18 = settingsScheduleOn.effectiveWarmthStep(now = LocalTime.of(18, 0))
        val at06 = settingsScheduleOn.effectiveWarmthStep(now = LocalTime.of(6, 0))

        assertThat(at18).isEqualTo(24)
        assertThat(at06).isEqualTo(0)
    }

    @Test
    fun brightnessFraction_zeroStepHasFloor() {
        val zero = 0.brightnessFraction()
        val max = 24.brightnessFraction()

        assertThat(zero).isEqualTo(0.02f)
        assertThat(max).isEqualTo(1f)
    }

    @Test
    fun warmthAlpha_maxStepIsPointFourFive() {
        val zero = 0.warmthAlpha()
        val max = 24.warmthAlpha()

        assertThat(zero).isEqualTo(0f)
        assertThat(max).isEqualTo(0.45f)
    }

    @Test
    fun store_roundTripsSettings() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dataStore = PreferenceDataStoreFactory.create(
            produceFile = { File(context.filesDir, "test-display-settings-${System.nanoTime()}.preferences_pb") },
        )
        val store = DisplaySettingsStore(dataStore)
        val updated = DisplaySettings(
            colourCovers = true,
            darkMode = true,
            brightnessStep = 5,
            warmthStep = 12,
            warmthSchedule = true,
            flashMode = FlashMode.EVERY_SIX_PAGES,
            showStatusBar = false,
        )

        store.update { updated }

        assertThat(store.settings.first()).isEqualTo(updated)
    }
}
