package app.paperreader.reader

import org.junit.Test
import kotlin.test.assertEquals

class TapZonesTest {

    @Test
    fun topStrip_togglesMenu() {
        val x = 0.5f
        val y = 0.1f
        val width = 100f
        val height = 100f

        val action = tapAction(x * width, y * height, width, height)
        assertEquals(TapAction.TOGGLE_MENU, action)
    }

    @Test
    fun leftThird_previous() {
        val x = 0.2f
        val y = 0.5f
        val width = 100f
        val height = 100f

        val action = tapAction(x * width, y * height, width, height)
        assertEquals(TapAction.PREVIOUS, action)
    }

    @Test
    fun rightTwoThirds_next() {
        val x = 0.5f
        val y = 0.5f
        val width = 100f
        val height = 100f

        val action = tapAction(x * width, y * height, width, height)
        assertEquals(TapAction.NEXT, action)
    }

    @Test
    fun boundaryAtOneThird_isNext() {
        val x = 1.0f  // x = w/3, so at exactly the boundary
        val y = 0.5f
        val width = 300f
        val height = 100f

        val action = tapAction(x * width, y * height, width, height)
        assertEquals(TapAction.NEXT, action)
    }
}
