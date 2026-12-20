package app.paperreader.importing

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Narrow seam over [BookImporter] so tests can inject a recording fake without
 * constructing a real [BookImporter] (which needs a real DB, metadata
 * extractor, and cover generator).
 */
interface Importer {
    suspend fun import(uris: List<Uri>): List<ImportResult>
}

/**
 * Lists the files directly inside a SAF tree URI, or returns null if the
 * folder is gone or the app's permission to read it was revoked.
 *
 * Returning null (rather than throwing) lets [WatchedFolder] distinguish "the
 * folder isn't readable right now" from "the folder is empty" without every
 * call site having to catch SAF's assorted exceptions.
 */
interface FolderLister {
    fun list(treeUri: Uri): List<Pair<Uri, String>>?
}

/**
 * Real [FolderLister] backed by the Storage Access Framework. Confirms the
 * app still holds a persisted read grant for the tree before touching it,
 * since [DocumentFile] calls against a revoked or gone tree throw rather than
 * returning an empty result.
 */
class DocumentFileFolderLister(private val context: Context) : FolderLister {

    override fun list(treeUri: Uri): List<Pair<Uri, String>>? {
        val hasReadPermission = context.contentResolver.persistedUriPermissions.any {
            it.uri == treeUri && it.isReadPermission
        }
        if (!hasReadPermission) return null

        val tree = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        if (!tree.isDirectory) return null

        return runCatching {
            tree.listFiles().mapNotNull { file ->
                val name = file.name ?: return@mapNotNull null
                file.uri to name
            }
        }.getOrNull()
    }
}

/** The result of a single [WatchedFolder.scanAndImport] call. */
sealed interface ScanResult {
    object NoFolder : ScanResult
    object FolderUnavailable : ScanResult
    data class Scanned(val results: List<ImportResult>) : ScanResult
}

/**
 * Persists which SAF folder the user picked to be auto-imported from, and
 * scans it on demand.
 *
 * Only `.epub`/`.pdf` files (by extension, case-insensitive) are ever passed
 * to [importer]; anything the importer reports back — including
 * [ImportResult.Duplicate] for files already in the library — is returned
 * as-is in [ScanResult.Scanned]. Filtering duplicates out of what's shown to
 * the user is the caller's job, not this class's.
 */
class WatchedFolder(
    private val prefs: DataStore<Preferences>,
    private val lister: FolderLister,
    private val importer: Importer,
    private val contentResolver: ContentResolver,
) {

    suspend fun setFolder(treeUri: Uri) {
        contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        prefs.edit { it[FOLDER_URI_KEY] = treeUri.toString() }
    }

    fun folder(): Flow<Uri?> = prefs.data.map { preferences ->
        preferences[FOLDER_URI_KEY]?.let(Uri::parse)
    }

    suspend fun scanAndImport(): ScanResult {
        val treeUri = folder().first() ?: return ScanResult.NoFolder
        val entries = lister.list(treeUri) ?: return ScanResult.FolderUnavailable

        val uris = entries
            .filter { (_, name) -> isSupportedBook(name) }
            .map { (uri, _) -> uri }

        return ScanResult.Scanned(importer.import(uris))
    }

    private fun isSupportedBook(name: String): Boolean {
        val extension = name.substringAfterLast('.', "").lowercase()
        return extension == "epub" || extension == "pdf"
    }

    private companion object {
        val FOLDER_URI_KEY = stringPreferencesKey("watched_folder_uri")
    }
}
