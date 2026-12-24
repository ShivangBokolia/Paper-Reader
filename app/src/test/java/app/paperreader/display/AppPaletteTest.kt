package app.paperreader.display

import androidx.compose.ui.graphics.Color
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AppPaletteTest {

    @Test
    fun forDarkMode_false_returnsLightPalette() {
        assertThat(LightPalette.forDarkMode(false)).isEqualTo(LightPalette)
    }

    @Test
    fun forDarkMode_true_returnsDarkPalette() {
        assertThat(LightPalette.forDarkMode(true)).isEqualTo(DarkPalette)
    }

    @Test
    fun lightPalette_matchesPlan1Colours() {
        assertThat(LightPalette.pageBackground).isEqualTo(Color(0xFFF7F5EF))
        assertThat(LightPalette.text).isEqualTo(Color(0xFF000000))
    }

    @Test
    fun lightPalette_highlightTint_isTranslucentBlack() {
        assertThat(LightPalette.highlightTint).isEqualTo(Color(0x33000000))
    }

    @Test
    fun darkPalette_highlightTint_isTranslucentWhite() {
        assertThat(DarkPalette.highlightTint).isEqualTo(Color(0x33FFFFFF))
    }
}
