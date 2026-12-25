package app.paperreader.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.paperreader.display.LocalAppPalette

/**
 * The reader's top bar: shown only while [visible], with no appear/disappear animation (an
 * instant show/hide, matching the instant page turns elsewhere in the reader).
 *
 * "‹ Library" goes back to the library; the book title is centred; "☀" calls
 * [onBrightnessClick], which [ReaderScreen] wires to toggle [app.paperreader.display.BrightnessWarmthPanel]'s
 * visibility, "Aa" calls [onAaClick], which [ReaderScreen] wires to toggle [AaPanel]'s
 * visibility, and "Highlights" calls [onHighlightsClick], which [ReaderScreen] wires to navigate
 * to the Notes & Highlights screen -- the three sit together at the end of the bar.
 */
@Composable
fun ReaderMenu(
    visible: Boolean,
    title: String,
    onBack: () -> Unit,
    onBrightnessClick: () -> Unit,
    onAaClick: () -> Unit,
    onHighlightsClick: () -> Unit,
) {
    if (!visible) return

    val palette = LocalAppPalette.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(palette.pageBackground),
    ) {
        Text(
            text = "‹ Library",
            color = palette.text,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 16.dp)
                .clickable(onClick = onBack),
        )
        Text(
            text = title,
            color = palette.text,
            fontSize = 16.sp,
            modifier = Modifier.align(Alignment.Center),
        )
        Row(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            IconButton(onClick = onBrightnessClick) {
                Icon(
                    imageVector = Icons.Filled.WbSunny,
                    contentDescription = "Brightness and warmth",
                    tint = palette.text,
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(onClick = onAaClick) {
                Icon(
                    imageVector = Icons.Filled.TextFields,
                    contentDescription = "Text and display settings",
                    tint = palette.text,
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(onClick = onHighlightsClick) {
                Icon(
                    imageVector = Icons.Filled.Bookmark,
                    contentDescription = "Highlights",
                    tint = palette.text,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
