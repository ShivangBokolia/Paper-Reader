package app.paperreader.importing

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CoverGeneratorTest {

    @Test
    fun generate_returnsRequestedSize() {
        val bitmap = CoverGenerator().generate(title = "A Title", author = "An Author")

        assertThat(bitmap.width).isEqualTo(600)
        assertThat(bitmap.height).isEqualTo(900)
    }
}
