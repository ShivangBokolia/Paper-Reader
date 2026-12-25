package app.paperreader.reader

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.paperreader.R
import app.paperreader.display.LocalAppPalette

/**
 * The "Aa" display-settings panel: shown only while [visible], anchored to the bottom of the
 * screen, with no slide/fade transition -- an instant appear/disappear, same convention as
 * [ReaderMenu]'s instant show/hide.
 *
 * One row per [ReaderSettings] field, each a set of outlined chips with the selected option
 * filled black with white (page-background-coloured) text. Every tap computes the next whole
 * [ReaderSettings] and reports it via [onSettingsChange] -- this panel never touches the
 * navigator or the settings store itself; [ReaderScreen] owns persisting the change (via
 * [ReaderSettingsStore.update]) and pushing it onto the navigator (`submitPreferences`).
 */
@Composable
fun AaPanel(
    visible: Boolean,
    settings: ReaderSettings,
    onSettingsChange: (ReaderSettings) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return

    val palette = LocalAppPalette.current

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onDismiss),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(palette.pageBackground)
                .border(width = 1.dp, color = palette.text)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SettingRow(label = "Font") {
                ReaderFont.entries.forEach { font ->
                    OptionChip(
                        text = font.label,
                        selected = settings.font == font,
                        fontFamily = font.previewFamily(),
                        onClick = { onSettingsChange(settings.copy(font = font)) },
                    )
                }
            }

            SettingRow(label = "Size") {
                FONT_SIZE_STEPS.indices.forEach { step ->
                    OptionChip(
                        text = "Aa",
                        selected = settings.sizeStep == step,
                        fontSize = (12 + step * 2).sp,
                        onClick = { onSettingsChange(settings.copy(sizeStep = step)) },
                    )
                }
            }

            SettingRow(label = "Spacing") {
                Spacing.entries.forEach { spacing ->
                    OptionChip(
                        text = spacing.label(),
                        selected = settings.spacing == spacing,
                        onClick = { onSettingsChange(settings.copy(spacing = spacing)) },
                    )
                }
            }

            SettingRow(label = "Margins") {
                Margins.entries.forEach { margins ->
                    OptionChip(
                        text = margins.label(),
                        selected = settings.margins == margins,
                        onClick = { onSettingsChange(settings.copy(margins = margins)) },
                    )
                }
            }

            SettingRow(label = "Align") {
                OptionChip(
                    text = "Left",
                    selected = settings.align == Align.LEFT,
                    onClick = { onSettingsChange(settings.copy(align = Align.LEFT)) },
                )
                OptionChip(
                    text = "Justified",
                    selected = settings.align == Align.JUSTIFIED,
                    onClick = { onSettingsChange(settings.copy(align = Align.JUSTIFIED)) },
                )
            }

            SettingRow(label = "Orientation") {
                OptionChip(
                    text = "Auto",
                    selected = settings.orientation == OrientationLock.AUTO,
                    onClick = { onSettingsChange(settings.copy(orientation = OrientationLock.AUTO)) },
                )
                OptionChip(
                    text = "Portrait",
                    selected = settings.orientation == OrientationLock.PORTRAIT,
                    onClick = { onSettingsChange(settings.copy(orientation = OrientationLock.PORTRAIT)) },
                )
                OptionChip(
                    text = "Landscape",
                    selected = settings.orientation == OrientationLock.LANDSCAPE,
                    onClick = { onSettingsChange(settings.copy(orientation = OrientationLock.LANDSCAPE)) },
                )
            }

            SettingRow(label = "Status bar") {
                OptionChip(
                    text = "Hidden",
                    selected = !settings.showStatusBar,
                    onClick = { onSettingsChange(settings.copy(showStatusBar = false)) },
                )
                OptionChip(
                    text = "Visible",
                    selected = settings.showStatusBar,
                    onClick = { onSettingsChange(settings.copy(showStatusBar = true)) },
                )
            }
        }
    }
}

/**
 * The Compose [FontFamily] used to preview this font's label on its own [OptionChip] (not the
 * EPUB-side `@font-face` declarations in `ReaderScreen.kt`'s `epubFontConfiguration`, which are a
 * separate, CSS-string-keyed registration backed by the same font files under `assets/fonts/` --
 * these `res/font/` resources are the native-Android-Typeface side of that same bundling).
 */
private fun ReaderFont.previewFamily(): FontFamily = when (this) {
    ReaderFont.LITERATA -> FontFamily(
        Font(R.font.literata_regular, FontWeight.Normal),
        Font(R.font.literata_bold, FontWeight.Bold),
        Font(R.font.literata_italic, FontWeight.Normal, FontStyle.Italic),
    )
    ReaderFont.SOURCE_SERIF -> FontFamily(
        Font(R.font.source_serif_regular, FontWeight.Normal),
        Font(R.font.source_serif_bold, FontWeight.Bold),
        Font(R.font.source_serif_italic, FontWeight.Normal, FontStyle.Italic),
    )
    ReaderFont.INTER -> FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_bold, FontWeight.Bold),
        Font(R.font.inter_italic, FontWeight.Normal, FontStyle.Italic),
    )
    ReaderFont.OPEN_DYSLEXIC -> FontFamily(
        Font(R.font.open_dyslexic_regular, FontWeight.Normal),
        Font(R.font.open_dyslexic_bold, FontWeight.Bold),
        Font(R.font.open_dyslexic_italic, FontWeight.Normal, FontStyle.Italic),
    )
}

private fun Spacing.label() = when (this) {
    Spacing.TIGHT -> "Tight"
    Spacing.NORMAL -> "Normal"
    Spacing.LOOSE -> "Loose"
}

private fun Margins.label() = when (this) {
    Margins.NARROW -> "Narrow"
    Margins.NORMAL -> "Normal"
    Margins.WIDE -> "Wide"
}

@Composable
private fun SettingRow(label: String, content: @Composable () -> Unit) {
    Column {
        Text(text = label, color = LocalAppPalette.current.subtleText, fontSize = 12.sp)
        Row(
            modifier = Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}

/** One outlined-chip option; filled black with page-background text when [selected]. */
@Composable
private fun OptionChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    fontSize: TextUnit = 14.sp,
    fontFamily: FontFamily? = null,
) {
    val palette = LocalAppPalette.current

    Box(
        modifier = Modifier
            .border(width = 1.dp, color = palette.text, shape = RoundedCornerShape(6.dp))
            .background(color = if (selected) palette.text else palette.pageBackground, shape = RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) palette.pageBackground else palette.text,
            fontSize = fontSize,
            fontFamily = fontFamily,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}
