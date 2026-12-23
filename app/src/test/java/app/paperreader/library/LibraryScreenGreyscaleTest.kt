package app.paperreader.library

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * [greyscaleColorFilter] is a trivial `ColorMatrix`-backed [androidx.compose.ui.graphics.ColorFilter];
 * the only thing a unit test can check is that it constructs without throwing. Whether covers
 * actually render grey (vs colour, when [app.paperreader.display.DisplaySettings.colourCovers]
 * is true) is a visual check, out of reach here -- verified manually per Task 10.
 */
@RunWith(RobolectricTestRunner::class)
class LibraryScreenGreyscaleTest {

    @Test
    fun greyscaleColorFilter_isNotNull() {
        assertThat(greyscaleColorFilter()).isNotNull()
    }
}
