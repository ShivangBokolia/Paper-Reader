package app.paperreader.reader

import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MarginsVerticalPaddingTest {

    @Test
    fun narrowAndNormal_haveNoVerticalPadding() {
        assertThat(Margins.NARROW.verticalPadding()).isEqualTo(0.dp)
        assertThat(Margins.NORMAL.verticalPadding()).isEqualTo(0.dp)
    }

    @Test
    fun wide_has32dpVerticalPadding() {
        assertThat(Margins.WIDE.verticalPadding()).isEqualTo(32.dp)
    }
}
