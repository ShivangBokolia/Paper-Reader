package app.paperreader.dictionary

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Runs against the real, committed `app/src/main/assets/dictionary.db` (built by
 * `scripts/build_dictionary.py`) - no mocking of the data layer.
 */
@RunWith(RobolectricTestRunner::class)
class DictionaryLookupTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    // Each test that opens a DictionaryLookup registers it here so tearDown can close it. The
    // unit test suite runs many Robolectric test classes in one JVM; leaving the 34MB
    // dictionary.db's native file mapping open across every test in this class (and never
    // releasing it) starves later, unrelated tests of native memory.
    private val openLookups = mutableListOf<DictionaryLookup>()

    private fun newLookup(): DictionaryLookup =
        DictionaryLookup(DictionaryAssetCopier.ensureCopied(context)).also { openLookups += it }

    @After
    fun tearDown() {
        openLookups.forEach { it.close() }
    }

    @Test
    fun DictionaryAssetCopier_copiesAssetToFilesDir_onlyOnce() {
        val first = DictionaryAssetCopier.ensureCopied(context)
        assertThat(first.exists()).isTrue()
        assertThat(first.length()).isGreaterThan(0L)

        // Tamper with the copied file so a second, non-idempotent copy would be detectable:
        // if ensureCopied naively re-copies every time, this sentinel content would be
        // overwritten and the length/content check below would fail.
        first.writeText("not the real dictionary")
        val tamperedLength = first.length()

        val second = DictionaryAssetCopier.ensureCopied(context)

        assertThat(second).isEqualTo(first)
        assertThat(second.length()).isEqualTo(tamperedLength)

        // Restore the real file so later tests in this class (and this class's own
        // @After, which may run after other tests reuse the same filesDir) see real data.
        second.delete()
    }

    @Test
    fun lookup_exactLemma_returnsNonEmptyWithVerbPos() {
        val lookup = newLookup()

        val entries = lookup.lookup("run")

        assertThat(entries).isNotEmpty()
        assertThat(entries.any { it.pos == "v" }).isTrue()
    }

    @Test
    fun lookup_regularInflection_resolvesToSameEntriesAsLemma() {
        val lookup = newLookup()

        val runningGlosses = lookup.lookup("running").flatMap { it.glosses }.toSet()
        val runGlosses = lookup.lookup("run").flatMap { it.glosses }.toSet()

        assertThat(runningGlosses).isNotEmpty()
        assertThat(runningGlosses.intersect(runGlosses)).isNotEmpty()
    }

    @Test
    fun lookup_irregularException_resolvesViaExceptionFile() {
        val lookup = newLookup()

        val miceGlosses = lookup.lookup("mice").flatMap { it.glosses }.toSet()
        val mouseGlosses = lookup.lookup("mouse").flatMap { it.glosses }.toSet()

        assertThat(miceGlosses).isNotEmpty()
        assertThat(miceGlosses.intersect(mouseGlosses)).isNotEmpty()
    }

    @Test
    fun lookup_unknownWord_returnsEmptyList() {
        val lookup = newLookup()

        val entries = lookup.lookup("zzzznotarealword")

        assertThat(entries).isEmpty()
    }

    @Test
    fun lookup_trimsAndLowercasesInput() {
        val lookup = newLookup()

        val mixedCase = lookup.lookup(" Running ").flatMap { it.glosses }.toSet()
        val lowercase = lookup.lookup("running").flatMap { it.glosses }.toSet()

        assertThat(mixedCase).isNotEmpty()
        assertThat(mixedCase).isEqualTo(lowercase)
    }
}
