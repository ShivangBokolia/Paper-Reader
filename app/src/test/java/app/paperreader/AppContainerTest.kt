package app.paperreader

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppContainerTest {

    private var container: AppContainer? = null

    @After
    fun tearDown() {
        container?.db?.close()
    }

    @Test
    fun appStart_sweepsImportTempDir() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = File(context.filesDir, "books/.tmp").apply { mkdirs() }
        val leftover = File(tempDir, "x").apply { writeText("stale") }

        container = AppContainer(context)

        container!!.onAppStart()

        assertThat(leftover.exists()).isFalse()
    }
}
