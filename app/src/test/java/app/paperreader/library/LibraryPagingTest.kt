package app.paperreader.library

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LibraryPagingTest {

    @Test
    fun pageCount_exactMultiple_hasNoEmptyTrailingPage() {
        assertThat(pageCount(bookCount = 12, columns = 4, rows = 3)).isEqualTo(1)
        assertThat(pageCount(bookCount = 13, columns = 4, rows = 3)).isEqualTo(2)
    }

    @Test
    fun pageCount_zeroBooks_isOnePage() {
        assertThat(pageCount(bookCount = 0, columns = 4, rows = 3)).isEqualTo(1)
    }

    @Test
    fun clampPage_pastEnd_clampsToLastPage() {
        assertThat(clampPage(currentPage = 3, pageCount = 2)).isEqualTo(1)
    }

    @Test
    fun clampPage_withinRange_isUnchanged() {
        assertThat(clampPage(currentPage = 1, pageCount = 3)).isEqualTo(1)
    }
}
