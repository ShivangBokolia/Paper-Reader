package app.paperreader.reader

import app.paperreader.display.FlashMode
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FlashOverlayTest {

    @Test
    fun shouldFlash_off_isAlwaysFalse() {
        for (count in 1..12) {
            assertThat(shouldFlash(FlashMode.OFF, count)).isFalse()
        }
    }

    @Test
    fun shouldFlash_everyPage_isTrueForEveryCount() {
        for (count in 1..12) {
            assertThat(shouldFlash(FlashMode.EVERY_PAGE, count)).isTrue()
        }
    }

    @Test
    fun shouldFlash_everySixPages_isTrueOnlyAtMultiplesOfSix() {
        for (count in 1..5) {
            assertThat(shouldFlash(FlashMode.EVERY_SIX_PAGES, count)).isFalse()
        }
        assertThat(shouldFlash(FlashMode.EVERY_SIX_PAGES, 6)).isTrue()
        for (count in 7..11) {
            assertThat(shouldFlash(FlashMode.EVERY_SIX_PAGES, count)).isFalse()
        }
        assertThat(shouldFlash(FlashMode.EVERY_SIX_PAGES, 12)).isTrue()
    }
}
