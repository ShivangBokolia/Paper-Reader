package app.paperreader.reader

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TapZonesTest {

    @Test
    fun topStrip_togglesMenu() {
        val x = 0.5f
        val y = 0.1f
        val width = 100f
        val height = 100f

        val action = tapAction(x * width, y * height, width, height)
        assertThat(action).isEqualTo(TapAction.TOGGLE_MENU)
    }

    @Test
    fun leftThird_previous() {
        val x = 0.2f
        val y = 0.5f
        val width = 100f
        val height = 100f

        val action = tapAction(x * width, y * height, width, height)
        assertThat(action).isEqualTo(TapAction.PREVIOUS)
    }

    @Test
    fun rightTwoThirds_next() {
        val x = 0.5f
        val y = 0.5f
        val width = 100f
        val height = 100f

        val action = tapAction(x * width, y * height, width, height)
        assertThat(action).isEqualTo(TapAction.NEXT)
    }

    @Test
    fun boundaryAtOneThird_isNext() {
        val x = 1f / 3f  // x = w/3, so at exactly the boundary
        val y = 0.5f
        val width = 300f
        val height = 100f

        val action = tapAction(x * width, y * height, width, height)
        assertThat(action).isEqualTo(TapAction.NEXT)
    }
}
