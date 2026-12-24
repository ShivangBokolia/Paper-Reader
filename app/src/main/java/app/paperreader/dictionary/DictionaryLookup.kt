package app.paperreader.dictionary

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.File

/** One dictionary entry (a lemma + part of speech) with its ordered list of glosses. */
data class DictionaryEntry(val lemma: String, val pos: String, val glosses: List<String>)

/**
 * Expands the dictionary's single-letter part-of-speech codes into a word a reader would
 * recognize. Falls back to returning [pos] unchanged for anything else - real data in
 * `dictionary.db` only ever uses "n", "v", "a", "r", so this fallback is defensive, not expected
 * to trigger.
 */
fun posLabel(pos: String): String = when (pos) {
    "n" -> "noun"
    "v" -> "verb"
    "a" -> "adjective"
    "r" -> "adverb"
    else -> pos
}

private data class EntryRow(val id: Long, val lemma: String, val pos: String)

/**
 * Looks words up in the offline dictionary at [dbFile] (see [DictionaryAssetCopier]). Opens the
 * database lazily, read-only, via a plain [SQLiteDatabase.openDatabase] call rather than Room:
 * this schema is hand-written SQL from `scripts/build_dictionary.py`, not something Room's
 * annotation processor generated, so Room's `createFromAsset` checksum validation doesn't apply.
 */
class DictionaryLookup(private val dbFile: File) {

    private val dbDelegate: Lazy<SQLiteDatabase> = lazy {
        SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY)
    }
    private val db: SQLiteDatabase by dbDelegate

    /**
     * Closes the underlying [SQLiteDatabase], if [lookup] ever opened it. Safe to call even
     * when no lookup has happened yet (the lazy delegate is simply never forced). The app process
     * doesn't need to call this - [AppContainer][app.paperreader.AppContainer]'s copy lives for
     * the process's lifetime - but tests that create many short-lived [DictionaryLookup]s should,
     * so each one's open database (and the native file mapping behind it) is released promptly.
     */
    fun close() {
        if (dbDelegate.isInitialized()) {
            db.close()
        }
    }

    /**
     * Looks up [word] (trimmed and lowercased first). Tries an exact match against
     * `entries.lemma`; only if that finds nothing does it fall back to resolving [word] as an
     * inflected surface form via the `inflections` table. Returns one [DictionaryEntry] per
     * matched `entries` row, each with its `senses` gathered in `sense_order`. Empty if nothing
     * matched either way - callers decide what "no definition found" looks like in the UI.
     */
    fun lookup(word: String): List<DictionaryEntry> {
        val normalized = word.trim().lowercase()
        if (normalized.isEmpty()) return emptyList()

        val matches = queryByLemma(normalized).ifEmpty { queryByInflection(normalized) }
        if (matches.isEmpty()) return emptyList()

        return matches.map { row ->
            DictionaryEntry(lemma = row.lemma, pos = row.pos, glosses = glossesFor(row.id))
        }
    }

    private fun queryByLemma(lemma: String): List<EntryRow> =
        db.rawQuery(
            "SELECT id, lemma, pos FROM entries WHERE lemma = ?",
            arrayOf(lemma),
        ).use { it.toEntryRows() }

    private fun queryByInflection(surfaceForm: String): List<EntryRow> =
        db.rawQuery(
            """
            SELECT entries.id, entries.lemma, entries.pos
            FROM inflections
            JOIN entries ON entries.id = inflections.entry_id
            WHERE inflections.surface_form = ?
            """.trimIndent(),
            arrayOf(surfaceForm),
        ).use { it.toEntryRows() }

    private fun glossesFor(entryId: Long): List<String> =
        db.rawQuery(
            "SELECT gloss FROM senses WHERE entry_id = ? ORDER BY sense_order",
            arrayOf(entryId.toString()),
        ).use { cursor ->
            val glosses = mutableListOf<String>()
            while (cursor.moveToNext()) {
                glosses += cursor.getString(0)
            }
            glosses
        }

    private fun Cursor.toEntryRows(): List<EntryRow> {
        val rows = mutableListOf<EntryRow>()
        while (moveToNext()) {
            rows += EntryRow(id = getLong(0), lemma = getString(1), pos = getString(2))
        }
        return rows
    }
}
