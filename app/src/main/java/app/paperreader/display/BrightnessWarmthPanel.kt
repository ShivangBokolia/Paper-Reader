package app.paperreader.display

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
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.paperreader.ui.NoIndication
import kotlin.math.roundToInt

/**
 * The "☀" display-settings panel: shown only while [visible], bottom-anchored, with no
 * appear/disappear animation -- an instant show/hide, the same convention as
 * [app.paperreader.reader.AaPanel].
 *
 * A "Brightness" slider bound to [DisplaySettings.brightnessStep] (0..24, integer steps), a
 * "Warmth" slider bound to [DisplaySettings.warmthStep] (0..24, integer steps, disabled while
 * [DisplaySettings.warmthSchedule] is on -- the schedule drives the *effective* warmth then, so
 * letting the user drag a slider that has no effect would be misleading), and a
 * "Schedule warmth" switch bound to [DisplaySettings.warmthSchedule]. Every change computes the
 * next whole [DisplaySettings] and reports it via [onSettingsChange] -- this panel never persists
 * anything or reads the effective/scheduled warmth itself; the caller owns writing the change
 * back to [DisplaySettingsStore].
 *
 * Material3's default `Slider`/`Switch` carry no shadow/elevation at all in the version this app
 * depends on: inspecting the real `androidx.compose.material3:material3-android:1.5.0` bytecode
 * (`SliderKt`, `SwitchKt`, `SliderDefaults`, `SwitchDefaults`) turns up zero references to
 * `shadow`, `elevation`, or `tonalElevation` anywhere -- there is no separate
 * elevation/shadowElevation parameter to zero out, because neither composable draws one. The only
 * theme leakage *this panel can fix* is *colour*: both default to `ColorScheme`'s accent, which
 * [SliderDefaults.colors] and [SwitchDefaults.colors] pin to this screen's
 * black/grey/page-background [AppPalette] instead.
 *
 * [NoIndication] (via [LocalIndication]) is still provided here, same as every other screen, for
 * any future plain `clickable` added to this panel -- but it does **not** suppress
 * `Slider`'s/`Switch`'s own thumb-press ripple. Disassembling `SliderKt`/`SwitchKt` shows both
 * build their ripple by calling `androidx.compose.material3.RippleKt.ripple(...)` directly and
 * feeding it straight into `Modifier.indication(...)`, rather than reading `LocalIndication.current`
 * the way a plain `Modifier.clickable()` (e.g. `AaPanel.kt`'s `OptionChip`) does. That `ripple(...)`
 * factory, though, *does* read [LocalRippleConfiguration] -- a second, narrower composition local
 * Material3 exposes specifically for widgets (`Slider`, `Switch`, `Checkbox`, `RadioButton`, …)
 * that build their own ripple instead of consulting `LocalIndication` -- to resolve its colour and
 * [RippleAlpha] (the per-interaction alpha applied on top of that colour: dragged/focused/hovered/
 * pressed). Providing a [RippleConfiguration] with every [RippleAlpha] channel zeroed makes the
 * ripple draw at zero opacity, i.e. invisible, regardless of colour -- the actual fix for the "no
 * ripples" global constraint on these two controls.
 */
@Composable
fun BrightnessWarmthPanel(
    visible: Boolean,
    settings: DisplaySettings,
    onSettingsChange: (DisplaySettings) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return

    val palette = LocalAppPalette.current
    val noRipple = RippleConfiguration(
        color = palette.text,
        rippleAlpha = RippleAlpha(draggedAlpha = 0f, focusedAlpha = 0f, hoveredAlpha = 0f, pressedAlpha = 0f),
    )

    CompositionLocalProvider(
        LocalIndication provides NoIndication,
        LocalRippleConfiguration provides noRipple,
    ) {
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
                BrightnessWarmthSlider(
                    label = "Brightness",
                    value = settings.brightnessStep,
                    enabled = true,
                    onValueChange = { step -> onSettingsChange(settings.copy(brightnessStep = step)) },
                )

                BrightnessWarmthSlider(
                    label = "Warmth",
                    value = settings.warmthStep,
                    enabled = !settings.warmthSchedule,
                    onValueChange = { step -> onSettingsChange(settings.copy(warmthStep = step)) },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = "Schedule warmth", color = palette.text)
                    Switch(
                        checked = settings.warmthSchedule,
                        onCheckedChange = { checked -> onSettingsChange(settings.copy(warmthSchedule = checked)) },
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
                            disabledCheckedTrackColor = palette.cardBackground,
                            disabledCheckedBorderColor = palette.subtleText,
                            disabledCheckedIconColor = Color.Transparent,
                            disabledUncheckedThumbColor = palette.subtleText,
                            disabledUncheckedTrackColor = palette.cardBackground,
                            disabledUncheckedBorderColor = palette.subtleText,
                            disabledUncheckedIconColor = Color.Transparent,
                        ),
                    )
                }
            }
        }
    }
}

/** One "label above a 0..24 integer-step slider" row, shared by the brightness and warmth rows. */
@Composable
private fun BrightnessWarmthSlider(label: String, value: Int, enabled: Boolean, onValueChange: (Int) -> Unit) {
    val palette = LocalAppPalette.current

    Column {
        Text(text = label, color = palette.subtleText, fontSize = 12.sp)
        Slider(
            value = value.toFloat(),
            onValueChange = { next -> onValueChange(next.roundToInt()) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            enabled = enabled,
            valueRange = 0f..24f,
            steps = 23,
            colors = SliderDefaults.colors(
                thumbColor = palette.text,
                activeTrackColor = palette.text,
                activeTickColor = palette.pageBackground,
                inactiveTrackColor = palette.subtleText,
                inactiveTickColor = palette.pageBackground,
                disabledThumbColor = palette.subtleText,
                disabledActiveTrackColor = palette.subtleText,
                disabledActiveTickColor = palette.pageBackground,
                disabledInactiveTrackColor = palette.cardBackground,
                disabledInactiveTickColor = palette.pageBackground,
            ),
        )
    }
}
