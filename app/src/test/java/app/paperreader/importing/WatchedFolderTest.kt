package app.paperreader.importing

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WatchedFolderTest {

    private lateinit var context: Context
    private lateinit var contentResolver: ContentResolver

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        contentResolver = context.contentResolver
    }

    /** A fresh, uniquely-named DataStore per test so tests don't share persisted state. */
    private fun newPrefs() = PreferenceDataStoreFactory.create(
        produceFile = { File(context.filesDir, "test-watched-folder-${System.nanoTime()}.preferences_pb") },
    )

    @Test
    fun scanWithNoFolder_returnsNoFolder() = runTest {
        val watchedFolder = WatchedFolder(
            prefs = newPrefs(),
            lister = FakeFolderLister(entriesByTreeUri = emptyMap()),
            importer = RecordingImporter(),
            contentResolver = contentResolver,
        )

        val result = watchedFolder.scanAndImport()

        assertThat(result).isEqualTo(ScanResult.NoFolder)
    }

    @Test
    fun scanImportsOnlyEpubAndPdf() = runTest {
        val folderUri = Uri.parse("content://com.example.provider/tree/folder")
        val epubUri = Uri.parse("content://com.example.provider/tree/folder/a.epub")
        val pdfUri = Uri.parse("content://com.example.provider/tree/folder/b.PDF")
        val txtUri = Uri.parse("content://com.example.provider/tree/folder/c.txt")
        val recordingImporter = RecordingImporter()
        val watchedFolder = WatchedFolder(
            prefs = newPrefs(),
            lister = FakeFolderLister(
                entriesByTreeUri = mapOf(
                    folderUri to listOf(
                        epubUri to "a.epub",
                        pdfUri to "b.PDF",
                        txtUri to "c.txt",
                    ),
                ),
            ),
            importer = recordingImporter,
            contentResolver = contentResolver,
        )
        watchedFolder.setFolder(folderUri)

        val result = watchedFolder.scanAndImport()

        assertThat(recordingImporter.receivedUris).containsExactly(epubUri, pdfUri)
        val scanned = result as ScanResult.Scanned
        assertThat(scanned.results).isEqualTo(recordingImporter.resultToReturn)
    }

    @Test
    fun scanWithRevokedPermission_returnsFolderUnavailable() = runTest {
        val folderUri = Uri.parse("content://com.example.provider/tree/folder")
        val watchedFolder = WatchedFolder(
            // lister has no entry for folderUri, simulating a gone/revoked folder.
            prefs = newPrefs(),
            lister = FakeFolderLister(entriesByTreeUri = emptyMap()),
            importer = RecordingImporter(),
            contentResolver = contentResolver,
        )
        watchedFolder.setFolder(folderUri)

        val result = watchedFolder.scanAndImport()

        assertThat(result).isEqualTo(ScanResult.FolderUnavailable)
    }

    @Test
    fun setFolder_persistsUri() = runTest {
        val folderUri = Uri.parse("content://com.example.provider/tree/folder")
        val watchedFolder = WatchedFolder(
            prefs = newPrefs(),
            lister = FakeFolderLister(entriesByTreeUri = emptyMap()),
            importer = RecordingImporter(),
            contentResolver = contentResolver,
        )

        watchedFolder.setFolder(folderUri)

        assertThat(watchedFolder.folder().first()).isEqualTo(folderUri)
    }
}

/** Returns the preconfigured file list for a known tree URI, or null for any other (simulates a revoked/missing folder). */
private class FakeFolderLister(
    private val entriesByTreeUri: Map<Uri, List<Pair<Uri, String>>>,
) : FolderLister {
    override fun list(treeUri: Uri): List<Pair<Uri, String>>? = entriesByTreeUri[treeUri]
}

private class RecordingImporter : Importer {
    val receivedUris = mutableListOf<Uri>()
    val resultToReturn: List<ImportResult> = listOf(ImportResult.Duplicate("dummy"))

    override suspend fun import(uris: List<Uri>): List<ImportResult> {
        receivedUris += uris
        return resultToReturn
    }
}
