package app.paperreader.dictionary

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.paperreader.display.LocalAppPalette
import app.paperreader.ui.NoIndication

/**
 * A bottom-anchored dictionary card UI: shows either "No definition found", a collapsed
 * single-entry preview with expandable glosses, or an expanded multi-entry panel showing all
 * entries and all glosses per entry.
 *
 * Bottom-anchored via `Modifier.align(Alignment.BottomCenter)` at the call site, following the
 * convention of [AaPanel] and other bottom panels in the app. No ripple/elevation/animation;
 * instant show/hide; black-on-cream / white-on-black following the app's PRD.
 */
@Composable
fun DictionaryCard(
    word: String,
    entries: List<DictionaryEntry>,
    expanded: Boolean,
    onExpandToggle: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppPalette.current

    CompositionLocalProvider(LocalIndication provides NoIndication) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(palette.pageBackground)
                .border(width = 1.dp, color = palette.text)
                .padding(16.dp),
        ) {
            if (entries.isEmpty()) {
                // Empty result state: show word and "No definition found", still dismissable
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = word, color = palette.text, fontSize = 16.sp)
                        Text(
                            text = "No definition found",
                            color = palette.text,
                            fontSize = 14.sp,
                        )
                    }
                    Text(
                        text = "✕",
                        color = palette.text,
                        fontSize = 14.sp,
                        modifier = Modifier.clickable(onClick = onDismiss),
                    )
                }
            } else if (!expanded) {
                // Collapsed card state: headword + "(pos)" + first gloss + "More ›" + "✕"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${entries.first().lemma}  (${posLabel(entries.first().pos)})",
                            color = palette.text,
                            fontSize = 16.sp,
                        )
                        Text(
                            text = entries.first().glosses.firstOrNull() ?: "",
                            color = palette.text,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "More ›",
                            color = palette.text,
                            fontSize = 14.sp,
                            modifier = Modifier.clickable(onClick = onExpandToggle),
                        )
                        Text(
                            text = "✕",
                            color = palette.text,
                            fontSize = 14.sp,
                            modifier = Modifier.clickable(onClick = onDismiss),
                        )
                    }
                }
            } else {
                // Expanded panel state: all entries with all glosses, scrollable
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        entries.forEach { entry ->
                            Text(
                                text = "${entry.lemma}  (${posLabel(entry.pos)})",
                                color = palette.text,
                                fontSize = 16.sp,
                            )
                            entry.glosses.forEach { gloss ->
                                Text(
                                    text = gloss,
                                    color = palette.text,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = "✕",
                        color = palette.text,
                        fontSize = 14.sp,
                        modifier = Modifier.clickable(onClick = onDismiss),
                    )
                }
            }
        }
    }
}
