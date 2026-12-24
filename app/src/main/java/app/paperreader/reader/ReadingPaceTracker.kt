package app.paperreader.reader

/**
 * Tracks the reader's pace from [Locator.Locations.totalProgression] samples recorded as they
 * arrive from the navigator (see `ReaderScreen.kt`'s `EpubNavigatorHost`), and derives from them
 * the number of minutes needed per unit of total progression (i.e. per whole book, where
 * `totalProgression` runs 0.0..1.0) -- the shared rate [footerText]'s `TIME_LEFT_CHAPTER` and
 * `TIME_LEFT_BOOK` modes multiply against remaining progression to produce a "N min left" label.
 *
 * Only the earliest and latest sample are kept -- a running min/max, not a full history -- since
 * the rate only needs two points. [estimateMinutesPerUnitProgression] deliberately withholds an
 * estimate (returns `null`) until at least two samples exist *and* they span at least 10 seconds
 * of wall-clock time: a rate derived from a shorter window, or from a single sample, is too noisy
 * to show the user as a number -- the footer shows "Estimating…" instead (see [footerText]).
 * Likewise, if the reader has navigated backward since [earliest] was pinned, the raw progression
 * delta between the two samples is zero or negative -- that's withheld (returns `null`) too,
 * rather than being clamped up to a tiny positive delta that would produce an absurdly large rate.
 */
class ReadingPaceTracker {
    private var earliest: Sample? = null
    private var latest: Sample? = null
    private var sampleCount = 0

    fun record(totalProgression: Double, atMillis: Long = System.currentTimeMillis()) {
        sampleCount++
        val sample = Sample(totalProgression, atMillis)
        if (earliest == null) earliest = sample
        latest = sample
    }

    fun estimateMinutesPerUnitProgression(): Double? {
        val first = earliest
        val last = latest
        if (first == null || last == null || sampleCount < 2) return null
        if (last.atMillis - first.atMillis < MINIMUM_WINDOW_MILLIS) return null

        val rawProgressionDelta = last.totalProgression - first.totalProgression
        if (rawProgressionDelta <= 0.0) return null
        val progressionDelta = rawProgressionDelta.coerceAtLeast(MINIMUM_PROGRESSION_DELTA)
        return (last.atMillis - first.atMillis) / MILLIS_PER_MINUTE / progressionDelta
    }

    private data class Sample(val totalProgression: Double, val atMillis: Long)

    private companion object {
        const val MINIMUM_WINDOW_MILLIS = 10_000L
        const val MILLIS_PER_MINUTE = 60_000.0
        const val MINIMUM_PROGRESSION_DELTA = 1e-6
    }
}
