package app.paperreader.reader

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * [ReadingPaceTracker] keeps only the earliest and latest recorded sample and derives a pace
 * (minutes needed per unit of `totalProgression`) from them -- it refuses to estimate from a
 * single sample or too short a window, since either would be too noisy for [footerText]'s
 * "N min left" modes to show as a real number.
 */
class ReadingPaceTrackerTest {

    @Test
    fun estimate_withOneSample_isNull() {
        val tracker = ReadingPaceTracker()

        tracker.record(totalProgression = 0.1, atMillis = 0L)

        assertThat(tracker.estimateMinutesPerUnitProgression()).isNull()
    }

    @Test
    fun estimate_withTwoSamplesUnderTenSeconds_isNull() {
        val tracker = ReadingPaceTracker()

        tracker.record(totalProgression = 0.1, atMillis = 0L)
        tracker.record(totalProgression = 0.2, atMillis = 9_999L)

        assertThat(tracker.estimateMinutesPerUnitProgression()).isNull()
    }

    @Test
    fun estimate_withTwoSamplesTenMinutesApart_returnsExpectedRate() {
        val tracker = ReadingPaceTracker()

        // 10 minutes (600_000ms) to advance 0.5 of totalProgression -> 20 minutes per whole book.
        tracker.record(totalProgression = 0.0, atMillis = 0L)
        tracker.record(totalProgression = 0.5, atMillis = 600_000L)

        assertThat(tracker.estimateMinutesPerUnitProgression()).isEqualTo(20.0)
    }
}
