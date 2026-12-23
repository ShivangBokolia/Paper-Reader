package app.paperreader.library

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LibraryStatusLineTest {

    @Test
    fun formatStatusTime_noLeadingZeroOnHour_zeroPaddedMinute() {
        assertThat(formatStatusTime(hour = 10, minute = 42)).isEqualTo("10:42")
        assertThat(formatStatusTime(hour = 9, minute = 5)).isEqualTo("9:05")
    }

    @Test
    fun formatBatteryBars_fullAndEmpty() {
        assertThat(formatBatteryBars(100)).isEqualTo("▮▮▮▮ 100%")
        assertThat(formatBatteryBars(0)).isEqualTo("▯▯▯▯ 0%")
    }

    @Test
    fun formatBatteryBars_seventySixPercent_matchesPrdSketch() {
        assertThat(formatBatteryBars(76)).isEqualTo("▮▮▮▯ 76%")
    }
}
