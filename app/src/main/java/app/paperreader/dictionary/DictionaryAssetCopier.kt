package app.paperreader.dictionary

import android.content.Context
import java.io.File

/**
 * Copies the bundled `dictionary.db` asset out of the (compressed) APK assets into
 * `context.filesDir`, where [android.database.sqlite.SQLiteDatabase.openDatabase] can actually
 * open it - SQLite needs random-access file I/O that an asset packed inside the APK's zip
 * doesn't support.
 */
object DictionaryAssetCopier {

    private const val ASSET_NAME = "dictionary.db"

    /**
     * Returns the on-disk copy of `dictionary.db`, copying it out of assets the first time this
     * is called. If a non-empty copy already exists (from a previous call, or a previous app
     * run), this is a no-op - the copy is immutable once written, so there's nothing to refresh.
     */
    fun ensureCopied(context: Context): File {
        val target = File(context.filesDir, ASSET_NAME)
        if (target.exists() && target.length() > 0L) {
            return target
        }

        context.assets.open(ASSET_NAME).use { input ->
            target.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        return target
    }
}
