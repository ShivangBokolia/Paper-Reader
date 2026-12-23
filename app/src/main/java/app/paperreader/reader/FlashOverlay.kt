package app.paperreader.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.paperreader.display.FlashMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow

/**
 * Pure page-turn-counting logic backing [ReaderViewModel.flashRequests]: whether the
 * [pageTurnCount]-th page turn (1-indexed, session-scoped -- see [ReaderViewModel]) should
 * trigger [FlashOverlay] under the given [flashMode].
 */
fun shouldFlash(flashMode: FlashMode, pageTurnCount: Int): Boolean = when (flashMode) {
    FlashMode.OFF -> false
    FlashMode.EVERY_PAGE -> true
    FlashMode.EVERY_SIX_PAGES -> pageTurnCount % 6 == 0
}

/**
 * A brief solid-black full-screen flash on every emission of [trigger] -- the "flash on page
 * turn" display option. Each emission shows the flash for ~100ms total (50ms on, 50ms off) as a
 * hard cut, matching the instant (non-animated) feel of page turns elsewhere in the reader.
 */
@Composable
fun FlashOverlay(trigger: SharedFlow<Unit>) {
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(trigger) {
        trigger.collect {
            visible = true
            delay(50)
            visible = false
        }
    }

    if (visible) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black))
    }
}
