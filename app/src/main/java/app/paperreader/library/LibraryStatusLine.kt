package app.paperreader.library

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.paperreader.display.LocalAppPalette
import java.time.LocalTime
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** `"H:MM"` -- no leading zero on the hour, zero-padded minute (e.g. `9:05`, `10:42`). */
fun formatStatusTime(hour: Int, minute: Int): String = "$hour:${minute.toString().padStart(2, '0')}"

/**
 * Four [▮]/[▯] bars proportional to [percent] out of 100, followed by the percentage
 * (e.g. `76` -> `"▮▮▮▯ 76%"`, matching the PRD sketch).
 */
fun formatBatteryBars(percent: Int): String {
    val filled = (percent / 25.0).roundToInt().coerceIn(0, 4)
    val bars = "▮".repeat(filled) + "▯".repeat(4 - filled)
    return "$bars $percent%"
}

/** Reads the device's current battery percentage via the sticky [Intent.ACTION_BATTERY_CHANGED] broadcast. */
private fun readBatteryPercent(context: Context): Int {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    if (level < 0 || scale <= 0) return 0
    return (level * 100.0 / scale).roundToInt()
}

/**
 * Status line shown above [LibraryScreen]'s top bar: the current time (left) and battery level
 * (right), refreshed once per composition and every 30 seconds thereafter.
 */
@Composable
fun LibraryStatusLine(modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    val context = LocalContext.current

    var time by remember { mutableStateOf(LocalTime.now()) }
    var batteryPercent by remember { mutableStateOf(readBatteryPercent(context)) }

    LaunchedEffect(Unit) {
        while (true) {
            time = LocalTime.now()
            batteryPercent = readBatteryPercent(context)
            delay(30_000)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Text(
            text = "${formatStatusTime(time.hour, time.minute)}          ${formatBatteryBars(batteryPercent)}",
            color = palette.subtleText,
        )
    }
}
