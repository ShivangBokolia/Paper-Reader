package app.paperreader.settings

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.paperreader.display.DisplaySettings
import app.paperreader.display.DisplaySettingsStore
import app.paperreader.display.FlashMode
import app.paperreader.display.LocalAppPalette
import app.paperreader.ui.NoIndication
import kotlinx.coroutines.launch

/**
 * The settings screen: display settings for the reader, including colour covers,
 * dark mode, and flash mode on page turn.
 *
 * Every change calls [settings.update] directly (this screen is simple enough that
 * it does not need its own ViewModel — it reads and writes [DisplaySettingsStore]
 * straight from the composable).
 */
@Composable
fun SettingsScreen(settings: DisplaySettingsStore, onBack: () -> Unit) {
    val palette = LocalAppPalette.current
    val displaySettings by settings.settings.collectAsState(initial = DisplaySettings())
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.pageBackground)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // Header with back button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Settings",
                color = palette.text,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
        }

        // Colour covers switch
        CompositionLocalProvider(LocalIndication provides NoIndication) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "Colour covers", color = palette.text)
                Switch(
                    checked = displaySettings.colourCovers,
                    onCheckedChange = { checked ->
                        scope.launch { settings.update { it.copy(colourCovers = checked) } }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.pageBackground,
                        checkedTrackColor = palette.text,
                        checkedBorderColor = palette.text,
                        checkedIconColor = Color.Transparent,
                        uncheckedThumbColor = palette.text,
                        uncheckedTrackColor = palette.pageBackground,
                        uncheckedBorderColor = palette.text,
                        uncheckedIconColor = Color.Transparent,
                        disabledCheckedThumbColor = palette.subtleText,
                        disabledCheckedTrackColor = palette.pageBackground,
                        disabledCheckedBorderColor = palette.subtleText,
                        disabledCheckedIconColor = Color.Transparent,
                        disabledUncheckedThumbColor = palette.subtleText,
                        disabledUncheckedTrackColor = palette.pageBackground,
                        disabledUncheckedBorderColor = palette.subtleText,
                        disabledUncheckedIconColor = Color.Transparent,
                    ),
                )
            }

            // Dark mode switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "Dark mode", color = palette.text)
                Switch(
                    checked = displaySettings.darkMode,
                    onCheckedChange = { checked ->
                        scope.launch { settings.update { it.copy(darkMode = checked) } }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.pageBackground,
                        checkedTrackColor = palette.text,
                        checkedBorderColor = palette.text,
                        checkedIconColor = Color.Transparent,
                        uncheckedThumbColor = palette.text,
                        uncheckedTrackColor = palette.pageBackground,
                        uncheckedBorderColor = palette.text,
                        uncheckedIconColor = Color.Transparent,
                        disabledCheckedThumbColor = palette.subtleText,
                        disabledCheckedTrackColor = palette.pageBackground,
                        disabledCheckedBorderColor = palette.subtleText,
                        disabledCheckedIconColor = Color.Transparent,
                        disabledUncheckedThumbColor = palette.subtleText,
                        disabledUncheckedTrackColor = palette.pageBackground,
                        disabledUncheckedBorderColor = palette.subtleText,
                        disabledUncheckedIconColor = Color.Transparent,
                    ),
                )
            }

            // Flash on page turn three-way control
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(text = "Flash on page turn", color = palette.text)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OptionChip(
                        text = "Off",
                        selected = displaySettings.flashMode == FlashMode.OFF,
                        onClick = {
                            scope.launch { settings.update { it.copy(flashMode = FlashMode.OFF) } }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    OptionChip(
                        text = "Every page",
                        selected = displaySettings.flashMode == FlashMode.EVERY_PAGE,
                        onClick = {
                            scope.launch { settings.update { it.copy(flashMode = FlashMode.EVERY_PAGE) } }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    OptionChip(
                        text = "Every 6 pages",
                        selected = displaySettings.flashMode == FlashMode.EVERY_SIX_PAGES,
                        onClick = {
                            scope.launch { settings.update { it.copy(flashMode = FlashMode.EVERY_SIX_PAGES) } }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** One outlined-chip option; filled text with page-background background when [selected]. */
@Composable
private fun OptionChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppPalette.current

    Box(
        modifier = modifier
            .border(width = 1.dp, color = palette.text, shape = RoundedCornerShape(6.dp))
            .background(color = if (selected) palette.text else palette.pageBackground, shape = RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) palette.pageBackground else palette.text,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}
