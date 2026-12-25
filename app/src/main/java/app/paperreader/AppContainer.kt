package app.paperreader

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import app.paperreader.data.BookRepository
import app.paperreader.data.HighlightRepository
import app.paperreader.data.MIGRATION_1_2
import app.paperreader.data.PaperDatabase
import app.paperreader.dictionary.DictionaryAssetCopier
import app.paperreader.dictionary.DictionaryLookup
import app.paperreader.display.DisplaySettingsStore
import app.paperreader.importing.BookImporter
import app.paperreader.importing.CoverGenerator
import app.paperreader.importing.DocumentFileFolderLister
import app.paperreader.importing.ReadiumMetadataExtractor
import app.paperreader.importing.WatchedFolder
import app.paperreader.reader.ReaderSettingsStore
import app.paperreader.reader.ReadiumPublicationOpener

/**
 * The single `by preferencesDataStore(...)` delegate for the watched-folder
 * preference. DataStore requires this to be a top-level property so the
 * underlying file is only ever opened once per process; constructing a
 * second `DataStore` for the same file (e.g. from a second `AppContainer`)
 * throws.
 */
private val Context.watchedFolderPrefs by preferencesDataStore(name = "watched_folder")

/** Same one-per-process rule as [watchedFolderPrefs], for the reader's "Aa" display settings. */
private val Context.readerSettingsPrefs by preferencesDataStore(name = "reader_settings")

/** Same one-per-process rule as [watchedFolderPrefs], for the display settings (brightness, warmth, flash mode, etc.). */
private val Context.displaySettingsPrefs by preferencesDataStore(name = "display_settings")

/**
 * Hand-rolled composition root: constructs and owns the app's singletons so
 * screens and activities can reach the database, repository, and importer
 * without a DI framework.
 */
class AppContainer(private val context: Context) {

    val db: PaperDatabase = Room.databaseBuilder(
        context,
        PaperDatabase::class.java,
        "paper-reader.db",
    ).addMigrations(MIGRATION_1_2).build()

    val books: BookRepository = BookRepository(db)

    val highlights: HighlightRepository = HighlightRepository(db.highlightDao())

    val importer: BookImporter = BookImporter(
        context = context,
        repo = books,
        extractor = ReadiumMetadataExtractor(context),
        covers = CoverGenerator(),
        clock = { System.currentTimeMillis() },
    )

    val watchedFolder: WatchedFolder = WatchedFolder(
        prefs = context.watchedFolderPrefs,
        lister = DocumentFileFolderLister(context),
        importer = importer,
        contentResolver = context.contentResolver,
    )

    /** Opens a book's file as a Readium [org.readium.r2.shared.publication.Publication] for the reader screen. */
    val publicationOpener: ReadiumPublicationOpener = ReadiumPublicationOpener(context)

    /** Persists the reader's "Aa" display settings (font, size, spacing, margins, align, orientation). */
    val settings: ReaderSettingsStore = ReaderSettingsStore(context.readerSettingsPrefs)

    /** Persists display settings (brightness, warmth, flash mode, color covers, dark mode). */
    val display: DisplaySettingsStore = DisplaySettingsStore(context.displaySettingsPrefs)

    /**
     * Offline dictionary lookups, backed by the bundled `dictionary.db` asset. Deliberately
     * `by lazy` rather than the eager `val = ...` every other field here uses: unlike those,
     * constructing this one touches [DictionaryAssetCopier.ensureCopied], which is ~34MB of real
     * I/O (decompressing the asset and copying it to `filesDir`) the *first* time it ever runs for
     * this install. [onAppStart] already calls `ensureCopied` itself on the app's background
     * startup scope, so by the time anything forces this lazy, the copy is normally already on
     * disk and `ensureCopied`'s own exists-and-non-empty check makes this cheap - just opening a
     * file, not copying one. This stays `by lazy` (rather than moving the `DictionaryLookup`
     * construction into `onAppStart` too) so a reader can still be opened before `onAppStart`
     * finishes without blocking on it; worst case then is the same synchronous copy this was
     * meant to avoid, but only in that race, not on every first-ever reader open.
     */
    val dictionary: DictionaryLookup by lazy { DictionaryLookup(DictionaryAssetCopier.ensureCopied(context)) }

    /**
     * Runs once on app start: clears any `.tmp` files left behind by an
     * import that never finished (e.g. the process was killed mid-copy),
     * scans the watched folder (if any) for new books, and pre-warms the
     * offline dictionary's on-disk copy (see [dictionary]) so opening a
     * reader never has to do that ~34MB copy itself. Always called from a
     * background coroutine scope (see [PaperReaderApp]), never the UI
     * thread, which is exactly why the dictionary copy belongs here rather
     * than in [dictionary]'s own lazy initializer.
     */
    suspend fun onAppStart() {
        importer.sweepTempFiles()
        watchedFolder.scanAndImport()
        DictionaryAssetCopier.ensureCopied(context)
    }
}
