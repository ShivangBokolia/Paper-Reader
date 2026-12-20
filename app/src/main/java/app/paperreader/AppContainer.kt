package app.paperreader

import android.content.Context
import androidx.room.Room
import app.paperreader.data.BookRepository
import app.paperreader.data.PaperDatabase
import app.paperreader.importing.BookImporter
import app.paperreader.importing.CoverGenerator
import app.paperreader.importing.ReadiumMetadataExtractor

/**
 * Hand-rolled composition root: constructs and owns the app's singletons so
 * screens and activities can reach the database, repository, and importer
 * without a DI framework.
 */
class AppContainer(context: Context) {

    val db: PaperDatabase = Room.databaseBuilder(
        context,
        PaperDatabase::class.java,
        "paper-reader.db",
    ).build()

    val books: BookRepository = BookRepository(db)

    val importer: BookImporter = BookImporter(
        context = context,
        repo = books,
        extractor = ReadiumMetadataExtractor(context),
        covers = CoverGenerator(),
        clock = { System.currentTimeMillis() },
    )

    /**
     * Runs once on app start: clears any `.tmp` files left behind by an
     * import that never finished (e.g. the process was killed mid-copy).
     *
     * Once Task 5's `WatchedFolder` exists, this should also call
     * `watchedFolder.scanAndImport()` after the sweep.
     */
    suspend fun onAppStart() {
        importer.sweepTempFiles()
    }
}
