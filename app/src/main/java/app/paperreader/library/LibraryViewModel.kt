package app.paperreader.library

import android.net.Uri
import app.paperreader.data.Book
import app.paperreader.data.BookFormat
import app.paperreader.data.BookRepository
import app.paperreader.importing.ImportResult
import app.paperreader.importing.Importer
import app.paperreader.importing.ScanResult
import app.paperreader.importing.WatchedFolder
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything [LibraryScreen] needs to draw a frame. */
data class LibraryUiState(
    val books: List<Book> = emptyList(),
    val filter: LibraryFilter = LibraryFilter.ALL,
    val sort: LibrarySort = LibrarySort.RECENT,
    val grid: Boolean = true,
    val notice: String? = null,
    val isRefreshing: Boolean = false,
)

/**
 * Backs [LibraryScreen]: holds the current filter/sort/view-mode, the
 * filtered+sorted book list, and drives add/remove/folder actions.
 *
 * [books] always reflects [repo]'s live table (so a book added or removed
 * anywhere shows up here too); [filter] and [sort] are applied to it
 * whenever either the raw list or those settings change.
 *
 * [scope] is where every suspend action (loading, import, remove, folder
 * scans) runs. Production code passes a scope tied to the composable that
 * owns this view model; tests pass the test's own [kotlinx.coroutines.test.TestScope]
 * so actions can be awaited deterministically.
 */
class LibraryViewModel(
    private val repo: BookRepository,
    private val importer: Importer,
    private val watchedFolder: WatchedFolder,
    private val scope: CoroutineScope,
) {

    private var allBooks: List<Book> = emptyList()

    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()

    /**
     * The currently watched folder, or null if none has been picked yet.
     * [LibraryScreen] uses this to decide whether to show the one-time
     * "pick a folder" card.
     */
    val folderUri: StateFlow<Uri?> = watchedFolder.folder().stateIn(scope, SharingStarted.Eagerly, null)

    init {
        repo.observeBooks()
            .onEach { books ->
                allBooks = books
                applyFilterAndSort()
            }
            .launchIn(scope)
    }

    fun setFilter(filter: LibraryFilter) {
        _state.update { it.copy(filter = filter, books = allBooks.filteredBy(filter).sortedFor(it.sort)) }
    }

    fun setSort(sort: LibrarySort) {
        _state.update { it.copy(sort = sort, books = allBooks.filteredBy(it.filter).sortedFor(sort)) }
    }

    fun toggleGrid() {
        _state.update { it.copy(grid = !it.grid) }
    }

    /** PDF reading arrives in a later plan; tapping a PDF for now just says so. */
    fun showPdfComingSoonNotice() {
        showNotice(PDF_COMING_SOON_MESSAGE)
    }

    /** Imports [uris] (from the "+ Add books" picker) and reports the outcome via [LibraryUiState.notice]. */
    fun addBooks(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            val results = importer.import(uris)
            buildImportNotice(results)?.let { showNotice(it) }
        }
    }

    /** Removes a book from the library: deletes its DB row, its stored file, and its cover file. */
    fun remove(bookId: String) {
        scope.launch {
            val book = repo.get(bookId) ?: return@launch
            File(book.filePath).delete()
            book.coverPath?.let { File(it).delete() }
            repo.remove(bookId)
        }
    }

    /** Persists [treeUri] as the watched folder, then scans it immediately. */
    fun pickFolder(treeUri: Uri) {
        scope.launch {
            watchedFolder.setFolder(treeUri)
            scanWithRefreshingState()
        }
    }

    /** Re-scans the watched folder for new books. Also the pull-to-refresh action. */
    fun refresh() {
        scope.launch { scanWithRefreshingState() }
    }

    /** Wraps [scanWatchedFolder] with [LibraryUiState.isRefreshing], set for the scan's duration. */
    private suspend fun scanWithRefreshingState() {
        _state.update { it.copy(isRefreshing = true) }
        try {
            scanWatchedFolder()
        } finally {
            _state.update { it.copy(isRefreshing = false) }
        }
    }

    private suspend fun scanWatchedFolder() {
        when (val result = watchedFolder.scanAndImport()) {
            is ScanResult.NoFolder -> Unit
            is ScanResult.FolderUnavailable -> showNotice(FOLDER_UNAVAILABLE_MESSAGE)
            is ScanResult.Scanned -> {
                // Duplicates are expected routine noise on every scan (files already
                // imported on a previous pass are still sitting in the watched
                // folder); only genuinely new outcomes are worth a notice here.
                val newOutcomes = result.results.filterNot { it is ImportResult.Duplicate }
                buildImportNotice(newOutcomes)?.let { showNotice(it) }
            }
        }
    }

    private fun showNotice(notice: String) {
        _state.update { it.copy(notice = notice) }
    }

    private fun applyFilterAndSort() {
        _state.update { current ->
            current.copy(books = allBooks.filteredBy(current.filter).sortedFor(current.sort))
        }
    }

    private fun List<Book>.filteredBy(filter: LibraryFilter): List<Book> = when (filter) {
        LibraryFilter.ALL -> this
        LibraryFilter.BOOKS -> filter { it.format == BookFormat.EPUB }
        LibraryFilter.DOCUMENTS -> filter { it.format == BookFormat.PDF }
    }

    companion object {
        const val FOLDER_UNAVAILABLE_MESSAGE = "Can't reach your books folder. Pick it again in ⋮ > Books folder."
        const val PDF_COMING_SOON_MESSAGE = "PDF reading arrives soon"
    }
}

/**
 * Assembles the one-line notice shown after an import batch.
 *
 * A batch of exactly one file shows that file's own outcome verbatim (so a
 * lone duplicate reads the exact copy "Already in your library" and a lone
 * rejection reads "<fileName>: <reason>"). A larger batch is summarized:
 * "Added N books", plus "; M already in your library" and/or "; K couldn't
 * be added" for whichever of those happened. An empty batch has nothing to
 * say.
 */
internal fun buildImportNotice(results: List<ImportResult>): String? {
    if (results.isEmpty()) return null

    if (results.size == 1) {
        return when (val only = results.single()) {
            is ImportResult.Imported -> "Added 1 books"
            is ImportResult.Duplicate -> "Already in your library"
            is ImportResult.Rejected -> "${only.fileName}: ${only.message}"
        }
    }

    val imported = results.count { it is ImportResult.Imported }
    val duplicates = results.count { it is ImportResult.Duplicate }
    val rejected = results.count { it is ImportResult.Rejected }

    val parts = mutableListOf("Added $imported books")
    if (duplicates > 0) parts += "$duplicates already in your library"
    if (rejected > 0) parts += "$rejected couldn't be added"
    return parts.joinToString("; ")
}
