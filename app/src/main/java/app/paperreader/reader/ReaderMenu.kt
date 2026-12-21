package app.paperreader.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val MenuBarBackground = Color(0xFFF7F5EF)
private val TextBlack = Color(0xFF000000)

/**
 * The reader's top bar: shown only while [visible], with no appear/disappear animation (an
 * instant show/hide, matching the instant page turns elsewhere in the reader).
 *
 * "‹ Library" goes back to the library; the book title is centred; "Aa" calls [onAaClick], which
 * [ReaderScreen] wires to toggle [AaPanel]'s visibility.
 */
@Composable
fun ReaderMenu(visible: Boolean, title: String, onBack: () -> Unit, onAaClick: () -> Unit) {
    if (!visible) return

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(MenuBarBackground),
    ) {
        Text(
            text = "‹ Library",
            color = TextBlack,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 16.dp)
                .clickable(onClick = onBack),
        )
        Text(
            text = title,
            color = TextBlack,
            fontSize = 16.sp,
            modifier = Modifier.align(Alignment.Center),
        )
        Text(
            text = "Aa",
            color = TextBlack,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp)
                .clickable(onClick = onAaClick),
        )
    }
}
