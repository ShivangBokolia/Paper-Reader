package app.paperreader.reader

import app.paperreader.data.BookRepository
import app.paperreader.display.FlashMode
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication

/** Everything [ReaderScreen] needs to render a frame: the loaded book, or why it couldn't load. */
sealed interface ReaderState {
    data object Loading : ReaderState
    data class Ready(val publication: Publication, val initialLocator: Locator?, val title: String) : ReaderState
    data class Error(val message: String) : ReaderState
}

/**
 * Backs [ReaderScreen]: opens [bookId]'s file as a Readium [Publication] via [opener], resuming
 * at its last saved position (if any), and persists the reading position on every page change.
 *
 * Tap zones are resolved by the caller (via [tapAction]) and reported here through [onTap] as a
 * [TapAction]: [TapAction.PREVIOUS]/[TapAction.NEXT] are forwarded onto [pageTurns] for
 * [ReaderScreen] to replay onto the navigator (`goBackward`/`goForward`), and
 * [TapAction.TOGGLE_MENU] flips [menuVisible]. A page-turn tap while the menu is visible hides
 * the menu instead of turning the page ("tapping outside the bar hides it").
 *
 * [scope] is where loading and every position save run; production code passes a scope tied to
 * the composable that owns this view model, tests pass the test's own
 * [kotlinx.coroutines.test.TestScope] (as `backgroundScope`) so actions can be awaited
 * deterministically.
 *
 * [flashMode] is the current "flash on page turn" display setting (see [FlashMode]); every
 * [onTap] that actually turns a page (menu not visible) increments [pageTurnCount] and -- via
 * [shouldFlash] -- may emit onto [flashRequests] for [FlashOverlay] to replay. [pageTurnCount]
 * is session-scoped: it resets to `0` every time a [ReaderViewModel] is constructed and is never
 * persisted, since it only ever needs to track pages turned within the current reading session.
 *
 * [onJumpRequested] is how Notes & Highlights' "tap to jump" (now hosted as an in-reader overlay,
 * see `ReaderScreen.kt`) lands the reader on a highlight's exact locator without leaving
 * composition: it emits onto [jumpRequests], which `EpubNavigatorHost` collects and replays onto
 * the navigator via `Navigator.go`.
 */
class ReaderViewModel(
    private val bookId: String,
    private val repo: BookRepository,
    private val opener: suspend (File) -> Result<Publication>,
    private val scope: CoroutineScope,
    private val flashMode: StateFlow<FlashMode>,
) {

    private val _state = MutableStateFlow<ReaderState>(ReaderState.Loading)
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    private val _menuVisible = MutableStateFlow(false)
    val menuVisible: StateFlow<Boolean> = _menuVisible.asStateFlow()

    private val _pageTurns = MutableSharedFlow<TapAction>(extraBufferCapacity = 1)
    val pageTurns: SharedFlow<TapAction> = _pageTurns.asSharedFlow()

    private val _flashRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val flashRequests: SharedFlow<Unit> = _flashRequests.asSharedFlow()

    private val _jumpRequests = MutableSharedFlow<Locator>(extraBufferCapacity = 1)
    val jumpRequests: SharedFlow<Locator> = _jumpRequests.asSharedFlow()

    private var pageTurnCount = 0

    init {
        scope.launch { load() }
    }

    private suspend fun load() {
        val book = repo.get(bookId)
        if (book == null) {
            _state.value = ReaderState.Error(COULD_NOT_OPEN_MESSAGE)
            return
        }

        val publication = opener(File(book.filePath)).getOrNull()
        if (publication == null) {
            _state.value = ReaderState.Error(COULD_NOT_OPEN_MESSAGE)
            return
        }

        val initialLocator = repo.position(bookId)?.let { json -> runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull() }

        _state.value = ReaderState.Ready(publication, initialLocator, book.title)
    }

    /**
     * Called with every locator the navigator reports (on initial load and on every page
     * change). Saves immediately on every call -- never batched or debounced -- so a killed
     * process never loses the current page.
     */
    fun onLocatorChanged(locator: Locator) {
        scope.launch {
            repo.savePosition(
                bookId = bookId,
                locatorJson = locator.toJSON().toString(),
                progress = (locator.locations.totalProgression ?: 0.0).toFloat(),
            )
        }
    }

    fun onJumpRequested(locator: Locator) {
        _jumpRequests.tryEmit(locator)
    }

    fun onTap(action: TapAction) {
        when (action) {
            TapAction.TOGGLE_MENU -> _menuVisible.update { !it }
            TapAction.PREVIOUS, TapAction.NEXT -> {
                if (_menuVisible.value) {
                    _menuVisible.value = false
                } else {
                    _pageTurns.tryEmit(action)
                    if (shouldFlash(flashMode.value, ++pageTurnCount)) {
                        _flashRequests.tryEmit(Unit)
                    }
                }
            }
        }
    }

    companion object {
        const val COULD_NOT_OPEN_MESSAGE = "This file couldn't be opened"
    }
}
