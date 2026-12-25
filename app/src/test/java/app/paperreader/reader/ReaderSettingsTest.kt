package app.paperreader.reader

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import app.paperreader.display.LightPalette
import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.TextAlign
import org.robolectric.RobolectricTestRunner

/**
 * [ReaderSettings.toEpubPreferences] is pure mapping logic -- no Readium navigator or publication
 * involved -- so these tests check the fixed tables from the brief directly, plus a round trip
 * through [ReaderSettingsStore] backed by a real (uniquely-named, per-test) DataStore file, same
 * approach as `WatchedFolderTest`.
 */
@RunWith(RobolectricTestRunner::class)
class ReaderSettingsTest {

    @Test
    fun defaults_mapToLiterataStep3Normal() {
        val prefs = ReaderSettings().toEpubPreferences(LightPalette)

        assertThat(prefs.fontSize).isEqualTo(1.15)
        assertThat(prefs.lineHeight).isEqualTo(1.4)
        assertThat(prefs.fontFamily).isEqualTo(FontFamily("Literata"))
        assertThat(prefs.publisherStyles).isFalse()
    }

    @Test
    fun sizeStepOutOfRange_isClamped() {
        val tooHigh = ReaderSettings(sizeStep = 9).toEpubPreferences(LightPalette)
        val tooLow = ReaderSettings(sizeStep = -1).toEpubPreferences(LightPalette)

        assertThat(tooHigh.fontSize).isEqualTo(2.0)
        assertThat(tooLow.fontSize).isEqualTo(0.8)
    }

    @Test
    fun justified_mapsToJustify() {
        val prefs = ReaderSettings(align = Align.JUSTIFIED).toEpubPreferences(LightPalette)

        assertThat(prefs.textAlign).isEqualTo(TextAlign.JUSTIFY)
    }

    @Test
    fun store_roundTripsSettings() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dataStore = PreferenceDataStoreFactory.create(
            produceFile = { File(context.filesDir, "test-reader-settings-${System.nanoTime()}.preferences_pb") },
        )
        val store = ReaderSettingsStore(dataStore)
        val updated = ReaderSettings(
            font = ReaderFont.INTER,
            sizeStep = 6,
            spacing = Spacing.LOOSE,
            margins = Margins.WIDE,
            align = Align.JUSTIFIED,
            orientation = OrientationLock.LANDSCAPE,
            showStatusBar = true,
        )

        store.update { updated }

        assertThat(store.settings.first()).isEqualTo(updated)
    }
}
