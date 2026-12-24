package app.paperreader.display

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import java.time.LocalTime
import kotlinx.coroutines.delay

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
 * [effectiveWarmthStep] evaluates the clock it's handed at composition time, so without something
 * forcing periodic recomposition, a schedule boundary (18:00/06:00) crossing while the app sits
 * open and idle would never be picked up -- nothing else here would trigger a re-read of the
 * clock. [now] exists purely to force that: the `LaunchedEffect` below refreshes it every 30
 * seconds -- same pattern as `library/LibraryStatusLine.kt`'s own `while (true) { ...; delay(...) }`
 * loop -- and it's passed explicitly into [effectiveWarmthStep] so the amber tint re-evaluates on
 * its own within that window of any boundary crossing, rather than only on unrelated recompositions.
 *
 * Mounted once, around the whole app's `NavHost`, by `MainActivity.kt`'s `PaperReaderNavHost`.
 */
@Composable
fun BrightnessWarmthOverlay(settings: DisplaySettings, content: @Composable () -> Unit) {
    val activity = LocalActivity.current
    var now by remember { mutableStateOf(LocalTime.now()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = LocalTime.now()
        }
    }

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
                .background(Color(0xFFFF9500).copy(alpha = settings.effectiveWarmthStep(now).warmthAlpha())),
        )
    }
}
