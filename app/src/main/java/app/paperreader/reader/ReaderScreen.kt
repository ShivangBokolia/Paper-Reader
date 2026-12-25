@file:OptIn(ExperimentalReadiumApi::class)

package app.paperreader.reader

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentManager
import androidx.fragment.compose.AndroidFragment
import app.paperreader.data.BookRepository
import app.paperreader.data.HighlightRepository
import app.paperreader.dictionary.DictionaryCard
import app.paperreader.dictionary.DictionaryEntry
import app.paperreader.dictionary.DictionaryLookup
import app.paperreader.display.BrightnessWarmthPanel
import app.paperreader.display.DisplaySettings
import app.paperreader.display.DisplaySettingsStore
import app.paperreader.display.FlashMode
import app.paperreader.display.LocalAppPalette
import app.paperreader.reader.NotesHighlightsScreen
import app.paperreader.reader.buildExportMarkdown
import app.paperreader.reader.exportIntentOrNull
import app.paperreader.ui.NoIndication
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.readium.r2.navigator.DecorableNavigator
import org.readium.r2.navigator.SelectableNavigator
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.css.FontStyle
import org.readium.r2.navigator.epub.css.FontWeight
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.AbsoluteUrl

/**
 * The reader screen: opens [bookId] via [viewModel] and, once loaded, hosts Readium's
 * [EpubNavigatorFragment]. Tap zones (see [tapAction]) drive instant page turns and the
 * top [ReaderMenu]; the current locator is saved on every change so a killed process resumes on
 * the same page. [settings] backs the "Aa" panel: every change is persisted there and reactively
 * pushed onto the navigator (see [EpubNavigatorHost]'s `LaunchedEffect`) and, for
 * [ReaderSettings.orientation], onto the host [Activity] (see [OrientationLockEffect]).
 *
 * The host [Activity] must be an `androidx.fragment.app.FragmentActivity` -- `AndroidFragment`
 * resolves its `FragmentManager` by walking up from the composition's view to the nearest
 * `FragmentActivity`, and throws if it doesn't find one.
 *
 * Notes & Highlights is hosted here as a full-screen overlay (see `highlightsVisible` below), the
 * same convention [AaPanel]/[BrightnessWarmthPanel]/[DictionaryCard] already use -- tapping
 * "Highlights" never leaves this composable, so [viewModel] (and the [Publication] /
 * `EpubNavigatorFragment` it owns) is never torn down and re-created the way a separate nav
 * destination would. Tapping a highlight to jump to it calls [ReaderViewModel.onJumpRequested],
 * which [EpubNavigatorHost] collects and replays onto the navigator.
 */
@Composable
fun ReaderScreen(
    bookId: String,
    repo: BookRepository,
    opener: suspend (File) -> Result<Publication>,
    settings: ReaderSettingsStore,
    displaySettings: DisplaySettingsStore,
    highlights: HighlightRepository,
    dictionary: DictionaryLookup,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // Eagerly (not WhileSubscribed): ReaderViewModel.onTap reads flashMode.value synchronously --
    // it never collects this flow -- so WhileSubscribed's upstream map{} would never see a
    // subscriber and flashMode.value would stay stuck at the initial FlashMode.OFF forever. Eager
    // collection runs for as long as `scope` (this composable's own CoroutineScope) is alive,
    // which is exactly the lifetime flashMode.value needs to stay live for.
    val flashMode = remember {
        displaySettings.settings.map { it.flashMode }.stateIn(scope, SharingStarted.Eagerly, FlashMode.OFF)
    }
    val viewModel = remember(bookId) { ReaderViewModel(bookId, repo, opener, scope, flashMode) }
    val state by viewModel.state.collectAsState()
    val menuVisible by viewModel.menuVisible.collectAsState()
    val readerSettings by settings.settings.collectAsState(initial = ReaderSettings())
    val currentDisplaySettings by displaySettings.settings.collectAsState(initial = DisplaySettings())
    var aaPanelVisible by remember { mutableStateOf(false) }
    var brightnessPanelVisible by remember { mutableStateOf(false) }
    // Non-null whenever the selection popup's "Dictionary" action has been tapped -- see
    // SelectionActionModeCallback's onDictionary below. Dismissing the DictionaryCard (or
    // looking up a new word) resets dictionaryExpanded so a leftover "More" state from a
    // previous word's card doesn't carry over onto the next one.
    var dictionaryQuery by remember { mutableStateOf<String?>(null) }
    var dictionaryExpanded by remember { mutableStateOf(false) }
    var highlightsVisible by remember { mutableStateOf(false) }
    var exportError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val highlightsList by remember(bookId) { highlights.observeForBook(bookId) }.collectAsState(initial = emptyList())

    // Shared by both the AaPanel and the reader footer's click-to-cycle (see EpubNavigatorHost):
    // either one computes the next whole ReaderSettings and hands it here, and this is the only
    // place that persists it (via ReaderSettingsStore.update) -- neither caller touches the store
    // directly.
    val onSettingsChange: (ReaderSettings) -> Unit = { next -> scope.launch { settings.update { next } } }

    ImmersiveMode(showStatusBar = readerSettings.showStatusBar)
    OrientationLockEffect(readerSettings.orientation)

    // Same global constraint as LibraryScreen ("No accent colour, no ripples, no elevation"),
    // provided around the whole screen body so every clickable rendered inside the reader --
    // the "‹ Library"/"Aa" taps in ReaderMenu, the AaPanel's OptionChips, and anything added
    // to the reader later -- picks up no ripple instead of MaterialTheme's default.
    CompositionLocalProvider(LocalIndication provides NoIndication) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (val current = state) {
                is ReaderState.Loading -> Unit
                is ReaderState.Error -> Text(
                    text = current.message,
                    color = LocalAppPalette.current.text,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
                is ReaderState.Ready -> {
                    ClosePublicationOnDispose(current.publication)
                    EpubNavigatorHost(
                        ready = current,
                        viewModel = viewModel,
                        readerSettings = readerSettings,
                        onSettingsChange = onSettingsChange,
                        bookId = bookId,
                        highlights = highlights,
                        onDictionaryQuery = { word ->
                            dictionaryExpanded = false
                            dictionaryQuery = word
                            // Same bottom-slot mutual exclusion as onBrightnessClick/onAaClick
                            // below -- DictionaryCard shares Alignment.BottomCenter with both
                            // panels, so showing it must close whichever one is currently open.
                            aaPanelVisible = false
                            brightnessPanelVisible = false
                        },
                    )
                }
            }

            ReaderMenu(
                visible = menuVisible,
                title = (state as? ReaderState.Ready)?.title.orEmpty(),
                onBack = onBack,
                // Opening one bottom-anchored panel closes the other two -- all three (this pair
                // plus the DictionaryCard driven by dictionaryQuery) share the same
                // Alignment.BottomCenter slot below, so leaving a previous one's visible flag
                // true would just hide it behind whichever is now on top, and it would silently
                // reappear once that top one is dismissed.
                onBrightnessClick = {
                    brightnessPanelVisible = !brightnessPanelVisible
                    if (brightnessPanelVisible) {
                        aaPanelVisible = false
                        dictionaryQuery = null
                    }
                },
                onAaClick = {
                    aaPanelVisible = !aaPanelVisible
                    if (aaPanelVisible) {
                        brightnessPanelVisible = false
                        dictionaryQuery = null
                    }
                },
                onHighlightsClick = {
                    highlightsVisible = true
                    aaPanelVisible = false
                    brightnessPanelVisible = false
                    dictionaryQuery = null
                },
            )

            AaPanel(
                visible = aaPanelVisible,
                settings = readerSettings,
                onSettingsChange = onSettingsChange,
                onDismiss = { aaPanelVisible = false },
                modifier = Modifier.fillMaxSize(),
            )

            BrightnessWarmthPanel(
                visible = brightnessPanelVisible,
                settings = currentDisplaySettings,
                onSettingsChange = { next -> scope.launch { displaySettings.update { next } } },
                onDismiss = { brightnessPanelVisible = false },
                modifier = Modifier.fillMaxSize(),
            )

            FlashOverlay(trigger = viewModel.flashRequests)

            dictionaryQuery?.let { word ->
                // dictionary.lookup() is a blocking SQLite read (and, on the very first lookup
                // ever, a SQLiteDatabase.openDatabase file open) -- produceState hops it onto
                // Dispatchers.IO so composition itself never blocks on disk I/O, following this
                // file's existing LaunchedEffect/rememberCoroutineScope convention for anything
                // that needs a coroutine rather than a plain synchronous remember.
                val entries by produceState(initialValue = emptyList<DictionaryEntry>(), key1 = word) {
                    value = withContext(Dispatchers.IO) { dictionary.lookup(word) }
                }
                DictionaryCard(
                    word = word,
                    entries = entries,
                    expanded = dictionaryExpanded,
                    onExpandToggle = { dictionaryExpanded = !dictionaryExpanded },
                    onDismiss = {
                        dictionaryQuery = null
                        dictionaryExpanded = false
                    },
                    // F34's "A 'More' button expands it to a full panel" -- collapsed state sizes
                    // itself to its (short, fixed-line) content instead of claiming the full
                    // bottom third up front; expanding grows it to that bottom third, which is
                    // also what bounds DictionaryCard's own Modifier.verticalScroll (used in its
                    // expanded state) so there's an actual height to scroll within, per Task 4's
                    // integration note.
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .let { if (dictionaryExpanded) it.fillMaxHeight(0.33f) else it.wrapContentHeight() },
                )
            }

            if (highlightsVisible) {
                NotesHighlightsScreen(
                    bookTitle = (state as? ReaderState.Ready)?.title.orEmpty(),
                    highlights = highlightsList,
                    onJump = { highlight ->
                        val locator = runCatching { Locator.fromJSON(JSONObject(highlight.locatorJson)) }.getOrNull()
                        if (locator != null) {
                            viewModel.onJumpRequested(locator)
                        }
                        highlightsVisible = false
                    },
                    onDelete = { highlight -> scope.launch { highlights.remove(highlight.id) } },
                    onExport = {
                        val markdown = buildExportMarkdown((state as? ReaderState.Ready)?.title.orEmpty(), highlightsList)
                        val intent = exportIntentOrNull(context, (state as? ReaderState.Ready)?.title.orEmpty(), markdown)
                        if (intent != null) {
                            exportError = null
                            context.startActivity(Intent.createChooser(intent, "Export highlights"))
                        } else {
                            exportError = "Couldn't export highlights"
                        }
                    },
                    onBack = { highlightsVisible = false },
                    exportError = exportError,
                )
            }

            BackHandler(enabled = highlightsVisible) { highlightsVisible = false }
        }
    }
}

/**
 * Closes [publication] (releasing whatever file handles/streams the Readium streamer opened for
 * it) when this leaves composition -- i.e. when the reader screen is left, or a new [Publication]
 * replaces this one. Without this, every Library -> Reader navigation opens a fresh
 * [Publication] that's never released.
 */
@Composable
private fun ClosePublicationOnDispose(publication: Publication) {
    DisposableEffect(publication) {
        onDispose { publication.close() }
    }
}

/**
 * Hides the navigation bar unconditionally (always-hidden; not user-controlled) and the status
 * bar according to [showStatusBar]; restores both when the reader screen is left.
 *
 * Keyed on [showStatusBar] (not `Unit`) so toggling it mid-session tears down and re-runs this
 * effect immediately -- each run's unconditional `onDispose` restores both system bars before the
 * next run's hide/show calls apply the new choice.
 */
@Composable
private fun ImmersiveMode(showStatusBar: Boolean) {
    val view = LocalView.current
    DisposableEffect(showStatusBar) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.navigationBars())
        if (showStatusBar) {
            controller?.show(WindowInsetsCompat.Type.statusBars())
        } else {
            controller?.hide(WindowInsetsCompat.Type.statusBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

/**
 * Applies [orientation] to the host [Activity] while the reader screen is open, and restores
 * whatever the activity's orientation was *before* the reader ever touched it when the reader
 * screen leaves composition.
 *
 * These are deliberately two separate effects: the restore-on-exit [DisposableEffect] is keyed on
 * [Unit] so it captures the true original exactly once and only ever runs its `onDispose` on
 * final exit; a lock change (e.g. Auto -> Portrait -> Landscape) must not re-capture "original" as
 * whatever the previous lock was, or exiting would restore the second-to-last lock instead of the
 * activity's real starting orientation. [SideEffect] (not keyed, runs after every recomposition)
 * applies the current lock -- cheap and idempotent, so re-running it on unrelated recompositions
 * is harmless.
 */
@Composable
private fun OrientationLockEffect(orientation: OrientationLock) {
    val activity = LocalView.current.context as? Activity

    DisposableEffect(Unit) {
        val original = activity?.requestedOrientation
        onDispose {
            activity?.requestedOrientation = original ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    SideEffect {
        activity?.requestedOrientation = when (orientation) {
            OrientationLock.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            OrientationLock.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            OrientationLock.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
    }
}

internal fun Margins.verticalPadding(): Dp = when (this) {
    Margins.NARROW -> 0.dp
    Margins.NORMAL -> 0.dp
    Margins.WIDE -> 32.dp
}

/**
 * Hosts the [EpubNavigatorFragment] via `AndroidFragment`, replays [ReaderViewModel.pageTurns]
 * onto it as instant (non-animated) page turns, forwards every locator change back to the view
 * model, dispatches taps through [tapAction], shows the cycling [FooterMode] footer (tapping it
 * calls [onSettingsChange] with [ReaderSettings.footerMode] advanced via [FooterMode.next]), and
 * reactively pushes [readerSettings] onto the navigator (`submitPreferences`) -- both the first
 * time it's ready (applying whatever was persisted) and on every later change (e.g. an [AaPanel]
 * tap, once that change round-trips through [ReaderSettingsStore] and the settings flow
 * re-emits).
 *
 * [EpubNavigatorFragment] has no no-arg constructor, so the default `FragmentFactory` that
 * `AndroidFragment` would otherwise use can't create it. Compose's `remember` runs during
 * composition -- strictly before any effect, including `AndroidFragment`'s own `DisposableEffect`
 * that instantiates the fragment -- so setting the `FragmentManager`'s factory from a `remember`
 * block here is guaranteed to land before that instantiation happens.
 */
@Composable
private fun EpubNavigatorHost(
    ready: ReaderState.Ready,
    viewModel: ReaderViewModel,
    readerSettings: ReaderSettings,
    onSettingsChange: (ReaderSettings) -> Unit,
    bookId: String,
    highlights: HighlightRepository,
    onDictionaryQuery: (String) -> Unit,
) {
    val view = LocalView.current
    val palette = LocalAppPalette.current
    val context = LocalContext.current
    val selectionScope = rememberCoroutineScope()
    var fragment by remember { mutableStateOf<EpubNavigatorFragment?>(null) }
    var footerLocator by remember { mutableStateOf(ready.initialLocator) }
    val pace = remember { ReadingPaceTracker() }
    val chapterCount = remember(ready.publication) { ready.publication.readingOrder.size }

    // Captures `fragment` (declared above) by reference -- SelectableNavigator.currentSelection()
    // always re-fetches whatever `fragment` currently holds at the moment a menu item is tapped,
    // not the value at construction time (which is still null here, before AndroidFragment below
    // has even created it).
    val selectionCallback = remember(bookId) {
        SelectionActionModeCallback(
            getSelection = { (fragment as? SelectableNavigator)?.currentSelection() },
            onHighlight = { locator -> selectionScope.launch { highlights.add(bookId, locator) } },
            onCopy = { text ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Paper Reader highlight", text))
            },
            onDictionary = onDictionaryQuery,
            scope = selectionScope,
        )
    }

    val factory = remember(ready.publication) {
        EpubNavigatorFactory(ready.publication).createFragmentFactory(
            initialLocator = ready.initialLocator,
            initialPreferences = readerSettings.toEpubPreferences(palette),
            listener = object : EpubNavigatorFragment.Listener {
                override fun onExternalLinkActivated(url: AbsoluteUrl) = Unit
            },
            configuration = epubFontConfiguration(selectionCallback),
        )
    }
    remember(factory) {
        FragmentManager.findFragmentManager(view).fragmentFactory = factory
        factory
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidFragment<EpubNavigatorFragment>(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = readerSettings.margins.verticalPadding()),
        ) { createdFragment ->
            fragment = createdFragment
        }

        footerLocator?.let { locator ->
            Text(
                text = footerText(readerSettings.footerMode, locator, pace, chapterCount),
                color = palette.footerText,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 8.dp)
                    // Only FooterMode.NONE renders an empty string, whose measured size
                    // collapses to ~nothing, leaving no real touch target to tap back to another
                    // mode. Scoped to that one mode so the other four modes -- already confirmed
                    // on-device to sit flush against bottom = 8.dp -- keep their exact original
                    // layout; an unconditional minHeight here would grow a top-aligned Text's box
                    // upward from this bottom anchor and could shift their glyphs visibly.
                    .then(
                        if (readerSettings.footerMode == FooterMode.NONE) {
                            Modifier.defaultMinSize(minWidth = 24.dp, minHeight = 24.dp)
                        } else {
                            Modifier
                        },
                    )
                    .clickable(onClick = { onSettingsChange(readerSettings.copy(footerMode = readerSettings.footerMode.next())) }),
            )
        }
    }

    LaunchedEffect(fragment, readerSettings, palette) {
        fragment?.submitPreferences(readerSettings.toEpubPreferences(palette))
    }

    // Re-tints/re-applies every highlight as a grey underlay decoration whenever the persisted
    // list changes (add/delete, via highlights.observeForBook) or the palette changes (dark-mode
    // toggle) -- the very first composition already has a highlightList value (initially empty,
    // then the real list once the Flow emits), so no separate "initial load" case is needed.
    val highlightsFlow = remember(bookId) { highlights.observeForBook(bookId) }
    val highlightList by highlightsFlow.collectAsState(initial = emptyList())
    LaunchedEffect(fragment, highlightList, palette) {
        (fragment as? DecorableNavigator)?.applyDecorations(
            highlightList.toDecorations(palette.highlightTint.toArgb()),
            "highlights",
        )
    }

    LaunchedEffect(fragment) {
        val navigator = fragment ?: return@LaunchedEffect
        navigator.currentLocator.collect { locator ->
            footerLocator = locator
            pace.record(locator.locations.totalProgression ?: 0.0)
            viewModel.onLocatorChanged(locator)
        }
    }

    LaunchedEffect(fragment) {
        val navigator = fragment ?: return@LaunchedEffect
        viewModel.pageTurns.collect { action ->
            when (action) {
                TapAction.NEXT -> navigator.goForward(animated = false)
                TapAction.PREVIOUS -> navigator.goBackward(animated = false)
                TapAction.TOGGLE_MENU -> Unit
            }
        }
    }

    LaunchedEffect(fragment) {
        val navigator = fragment ?: return@LaunchedEffect
        viewModel.jumpRequests.collect { locator ->
            navigator.go(locator, animated = false)
        }
    }

    DisposableEffect(fragment) {
        val navigator = fragment
        if (navigator == null) {
            onDispose {}
        } else {
            val inputListener = object : InputListener {
                override fun onTap(event: TapEvent): Boolean {
                    val target = navigator.publicationView
                    viewModel.onTap(
                        tapAction(event.point.x, event.point.y, target.width.toFloat(), target.height.toFloat()),
                    )
                    return true
                }
            }
            navigator.addInputListener(inputListener)
            onDispose { navigator.removeInputListener(inputListener) }
        }
    }
}

/**
 * Serves the four bundled font families (see `app/src/main/assets/fonts`) to EPUB resources --
 * `servedAssets` opts every asset under `fonts/` into being reachable from the navigator's
 * WebView, and each [org.readium.r2.navigator.epub.css.MutableFontFamilyDeclaration] registers
 * that family's regular/italic/bold faces as `@font-face` rules. The CSS family name passed to
 * [FontFamily] here must match [ReaderFont.family] exactly, since that's the string
 * [ReaderSettings.toEpubPreferences] puts into `EpubPreferences.fontFamily` -- a mismatch would
 * have the navigator silently fall back to the publication's own font instead of ours.
 *
 * Also wires [selectionActionModeCallback] onto the resulting `Configuration` -- this is the only
 * way to reach the EPUB navigator's native text-selection `ActionMode`, since it's read once at
 * fragment creation rather than exposed as something `submitPreferences` can update later.
 */
private fun epubFontConfiguration(selectionActionModeCallback: SelectionActionModeCallback): EpubNavigatorFragment.Configuration =
    EpubNavigatorFragment.Configuration(servedAssets = listOf("fonts/.*")).apply {
        this.selectionActionModeCallback = selectionActionModeCallback
        declareFont(cssFamily = "Literata", regular = "Literata-Regular.ttf", italic = "Literata-Italic.ttf", bold = "Literata-Bold.ttf")
        declareFont(
            cssFamily = "Source Serif 4",
            regular = "SourceSerif4-Regular.ttf",
            italic = "SourceSerif4-Italic.ttf",
            bold = "SourceSerif4-Bold.ttf",
        )
        declareFont(cssFamily = "Inter", regular = "Inter-Regular.ttf", italic = "Inter-Italic.ttf", bold = "Inter-Bold.ttf")
        declareFont(
            cssFamily = "OpenDyslexic",
            regular = "OpenDyslexic-Regular.otf",
            italic = "OpenDyslexic-Italic.otf",
            bold = "OpenDyslexic-Bold.otf",
        )
    }

private fun EpubNavigatorFragment.Configuration.declareFont(cssFamily: String, regular: String, italic: String, bold: String) {
    addFontFamilyDeclaration(FontFamily(cssFamily)) {
        addFontFace { addSource("fonts/$regular") }
        addFontFace {
            setFontStyle(FontStyle.ITALIC)
            addSource("fonts/$italic")
        }
        addFontFace {
            setFontWeight(FontWeight.BOLD)
            addSource("fonts/$bold")
        }
    }
}
