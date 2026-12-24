package app.paperreader.reader

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SelectionActionModeTest {

    @Test
    fun firstWord_singleWord_returnsItUnchanged() {
        assertThat(firstWord("hello")).isEqualTo("hello")
    }

    @Test
    fun firstWord_multipleWords_returnsOnlyTheFirst() {
        assertThat(firstWord("hello world")).isEqualTo("hello")
    }

    @Test
    fun firstWord_leadingWhitespace_isTrimmed() {
        assertThat(firstWord("  hello world  ")).isEqualTo("hello")
    }
}
