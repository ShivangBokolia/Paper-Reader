package app.paperreader.display

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * Verifies only the pure mapping [BrightnessWarmthOverlay] drives onto the host [Activity]'s
 * window -- `screenBrightness` tracking [DisplaySettings.brightnessStep] via
 * [Int.brightnessFraction]. The panel and the amber overlay box are UI, verified manually per
 * Task 10.
 */
@RunWith(RobolectricTestRunner::class)
class BrightnessWarmthOverlayTest {

    @Test
    fun windowBrightness_matchesStepFraction() {
        val minActivity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        minActivity.setContent {
            BrightnessWarmthOverlay(settings = DisplaySettings(brightnessStep = 0)) {}
        }
        shadowOf(Looper.getMainLooper()).idle()

        assertThat(minActivity.window.attributes.screenBrightness).isEqualTo(0.brightnessFraction())

        val maxActivity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        maxActivity.setContent {
            BrightnessWarmthOverlay(settings = DisplaySettings(brightnessStep = 24)) {}
        }
        shadowOf(Looper.getMainLooper()).idle()

        assertThat(maxActivity.window.attributes.screenBrightness).isEqualTo(24.brightnessFraction())
    }
}
