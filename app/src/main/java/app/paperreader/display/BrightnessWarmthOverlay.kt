package app.paperreader.display

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/**
 * Wraps [content] with the two effects [DisplaySettings] drives app-wide:
 *
 * - Sets the host [Activity]'s window brightness to [DisplaySettings.brightnessStep]'s
 *   [Int.brightnessFraction] as a [SideEffect] -- cheap and idempotent (re-running it on every
 *   recomposition, not just when brightness actually changed, is harmless), the same pattern
 *   `ReaderScreen.kt`'s `OrientationLockEffect` uses for applying the orientation lock to the
 *   host `Activity`.
 * - Draws a full-size amber [Box] on top of [content] whose alpha is
 *   [DisplaySettings.effectiveWarmthStep]'s [Int.warmthAlpha]. A plain, non-`clickable` `Box`
 *   already lets touch input fall through to whatever is beneath it in Compose, so no pointer
 *   input handling is needed to keep [content] tappable underneath the tint.
 *
 * Mounted once, around the whole app's `NavHost`, by `MainActivity.kt`'s `PaperReaderNavHost`.
 */
@Composable
fun BrightnessWarmthOverlay(settings: DisplaySettings, content: @Composable () -> Unit) {
    val activity = LocalContext.current as? Activity

    SideEffect {
        val window = activity?.window ?: return@SideEffect
        val attributes = window.attributes
        attributes.screenBrightness = settings.brightnessStep.brightnessFraction()
        window.attributes = attributes
    }

    Box(modifier = Modifier.fillMaxSize()) {
        content()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFFF9500).copy(alpha = settings.effectiveWarmthStep().warmthAlpha())),
        )
    }
}
