package app.paperreader.library

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.paperreader.data.Book
import app.paperreader.data.BookFormat
import app.paperreader.display.BrightnessWarmthPanel
import app.paperreader.display.DisplaySettings
import app.paperreader.display.DisplaySettingsStore
import app.paperreader.display.LocalAppPalette
import app.paperreader.ui.NoIndication
import kotlin.math.ceil
import kotlinx.coroutines.launch

/**
 * The library (home) screen: grid or list of the user's books, filter and
 * sort controls, add/remove, and the watched-folder prompt and notices.
 *
 * [onOpenBook] navigates to the reader for an EPUB. PDFs don't navigate yet
 * (PDF reading arrives in a later plan); tapping one just shows a notice.
 */
@Composable
fun LibraryScreen(viewModel: LibraryViewModel, onOpenBook: (String) -> Unit, displaySettings: DisplaySettingsStore, onOpenSettings: () -> Unit) {
    val palette = LocalAppPalette.current
    val state by viewModel.state.collectAsState()
    val folderUri by viewModel.folderUri.collectAsState()
    val currentDisplaySettings by displaySettings.settings.collectAsState(initial = DisplaySettings())
    StatusBarVisibility(visible = currentDisplaySettings.showStatusBar)
    val scope = rememberCoroutineScope()

    var pendingRemoveId by remember { mutableStateOf<String?>(null) }
    var dismissedNotice by remember { mutableStateOf<String?>(null) }
    var folderCardDismissed by remember { mutableStateOf(false) }
    var brightnessPanelVisible by remember { mutableStateOf(false) }

    val addBooksLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> viewModel.addBooks(uris) }

    val pickFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? -> uri?.let { viewModel.pickFolder(it) } }

    fun onBookTapped(book: Book) {
        if (book.format == BookFormat.PDF) {
            dismissedNotice = null // force the notice bar to re-show even if the same text was dismissed before
            viewModel.showPdfComingSoonNotice()
        } else {
            onOpenBook(book.id)
        }
    }

    // Provided around the whole screen body (including the AlertDialog below,
    // which is a sibling of the Column, not a descendant) so every control on
    // this screen -- not just the grid/list items -- picks up no ripple.
    CompositionLocalProvider(LocalIndication provides NoIndication) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                LibraryStatusLine()
                LibraryTopBar(
                    grid = state.grid,
                    onToggleGrid = viewModel::toggleGrid,
                    onPickFolder = { pickFolderLauncher.launch(null) },
                    onRefresh = viewModel::refresh,
                    onToggleBrightnessPanel = { brightnessPanelVisible = !brightnessPanelVisible },
                    onOpenSettings = onOpenSettings,
                )
                LibraryFilterRow(
                    filter = state.filter,
                    sort = state.sort,
                    onFilterChange = viewModel::setFilter,
                    onSortChange = viewModel::setSort,
                )

                if (folderUri == null && !folderCardDismissed) {
                    FirstLaunchFolderCard(
                        onChooseFolder = { pickFolderLauncher.launch(null) },
                        onNotNow = { folderCardDismissed = true },
                    )
                }

                val notice = state.notice
                if (notice != null && notice != dismissedNotice) {
                    NoticeBar(text = notice, onDismiss = { dismissedNotice = notice })
                }

                PullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (state.grid) {
                            LibraryGrid(
                                books = state.books,
                                onTap = ::onBookTapped,
                                onLongPress = { pendingRemoveId = it.id },
                                colourCovers = currentDisplaySettings.colourCovers,
                            )
                        } else {
                            LibraryList(
                                books = state.books,
                                onTap = ::onBookTapped,
                                onLongPress = { pendingRemoveId = it.id },
                                colourCovers = currentDisplaySettings.colourCovers,
                            )
                        }

                        OutlinedButton(
                            onClick = { addBooksLauncher.launch(arrayOf("application/epub+zip", "application/pdf")) },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(24.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.text),
                        ) {
                            Text("+ Add books")
                        }
                    }
                }
            }

            BrightnessWarmthPanel(
                visible = brightnessPanelVisible,
                settings = currentDisplaySettings,
                onSettingsChange = { next -> scope.launch { displaySettings.update { next } } },
                onDismiss = { brightnessPanelVisible = false },
                modifier = Modifier.fillMaxSize(),
            )
        }

        val removeId = pendingRemoveId
        if (removeId != null) {
            AlertDialog(
                onDismissRequest = { pendingRemoveId = null },
                title = { Text("Remove from library?") },
                text = { Text("Highlights and reading position will be deleted.") },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.remove(removeId)
                        pendingRemoveId = null
                    }) { Text("Remove", color = palette.text) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRemoveId = null }) { Text("Cancel", color = palette.text) }
                },
            )
        }
    }
}

/**
 * Shows or hides just the status bar while the Library screen is composed; restores it on exit.
 * Unlike the reader's ImmersiveMode, this never touches the navigation bar — Library has never
 * hidden it, and this setting is scoped to "time and battery" only, per the user's request.
 */
@Composable
private fun StatusBarVisibility(visible: Boolean) {
    val view = LocalView.current
    DisposableEffect(visible) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (visible) {
            controller?.show(WindowInsetsCompat.Type.statusBars())
        } else {
            controller?.hide(WindowInsetsCompat.Type.statusBars())
        }
        onDispose { controller?.show(WindowInsetsCompat.Type.statusBars()) }
    }
}

@Composable
private fun LibraryTopBar(
    grid: Boolean,
    onToggleGrid: () -> Unit,
    onPickFolder: () -> Unit,
    onRefresh: () -> Unit,
    onToggleBrightnessPanel: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val palette = LocalAppPalette.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Paper Reader",
            color = palette.text,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onToggleGrid) {
            Icon(
                imageVector = if (grid) Icons.Filled.List else Icons.Filled.GridView,
                contentDescription = if (grid) "Switch to list view" else "Switch to grid view",
                tint = palette.text,
                modifier = Modifier.size(24.dp),
            )
        }
        IconButton(onClick = onToggleBrightnessPanel) {
            Icon(
                imageVector = Icons.Filled.WbSunny,
                contentDescription = "Brightness and warmth",
                tint = palette.text,
                modifier = Modifier.size(24.dp),
            )
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "More options",
                    tint = palette.text,
                    modifier = Modifier.size(24.dp),
                )
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text("Books folder…") },
                    onClick = {
                        menuExpanded = false
                        onPickFolder()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Refresh") },
                    onClick = {
                        menuExpanded = false
                        onRefresh()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Settings") },
                    onClick = {
                        menuExpanded = false
                        onOpenSettings()
                    },
                )
            }
        }
    }
}

@Composable
private fun LibraryFilterRow(
    filter: LibraryFilter,
    sort: LibrarySort,
    onFilterChange: (LibraryFilter) -> Unit,
    onSortChange: (LibrarySort) -> Unit,
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val palette = LocalAppPalette.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterLabel(text = "All", selected = filter == LibraryFilter.ALL, onClick = { onFilterChange(LibraryFilter.ALL) })
        FilterLabel(text = "Books", selected = filter == LibraryFilter.BOOKS, onClick = { onFilterChange(LibraryFilter.BOOKS) })
        FilterLabel(
            text = "Documents",
            selected = filter == LibraryFilter.DOCUMENTS,
            onClick = { onFilterChange(LibraryFilter.DOCUMENTS) },
        )
        Spacer(modifier = Modifier.weight(1f))
        Box {
            TextButton(onClick = { sortMenuExpanded = true }) {
                Text(text = "${sortLabel(sort)} ▾", color = palette.text)
            }
            DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                LibrarySort.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(sortLabel(option)) },
                        onClick = {
                            sortMenuExpanded = false
                            onSortChange(option)
                        },
                    )
                }
            }
        }
    }
}

private fun sortLabel(sort: LibrarySort): String = when (sort) {
    LibrarySort.RECENT -> "Recent"
    LibrarySort.TITLE -> "Title"
    LibrarySort.AUTHOR -> "Author"
    LibrarySort.DATE_ADDED -> "Date added"
}

@Composable
private fun FilterLabel(text: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(
            text = text,
            color = LocalAppPalette.current.text,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun FirstLaunchFolderCard(onChooseFolder: () -> Unit, onNotNow: () -> Unit) {
    val palette = LocalAppPalette.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(palette.cardBackground),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Pick a folder to watch for new books", color = palette.text)
            Row(modifier = Modifier.padding(top = 12.dp)) {
                TextButton(onClick = onChooseFolder) { Text("Choose folder", color = palette.text) }
                TextButton(onClick = onNotNow) { Text("Not now", color = palette.text) }
            }
        }
    }
}

/** A plain one-line text bar, deliberately not styled as a Material Snackbar. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoticeBar(text: String, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .combinedClickable(onClick = onDismiss),
    ) {
        Text(text = text, color = LocalAppPalette.current.text)
    }
}

/**
 * How many pages [bookCount] books split into, given a [columns] x [rows] grid per page.
 * Always at least 1 -- an empty library still shows one, empty, page rather than "page 0 of 0".
 */
internal fun pageCount(bookCount: Int, columns: Int, rows: Int): Int =
    ceil(bookCount / (columns * rows).toDouble()).toInt().coerceAtLeast(1)

/**
 * Keeps [currentPage] valid for a (possibly just-shrunk) [pageCount]. A book removed from the
 * library can shrink [pageCount] out from under a pager sitting on a later page; clamping here
 * is what stops that from leaving [androidx.compose.foundation.pager.PagerState] pointed at an
 * index that no longer exists.
 */
internal fun clampPage(currentPage: Int, pageCount: Int): Int = currentPage.coerceIn(0, pageCount - 1)

@Composable
private fun LibraryGrid(books: List<Book>, onTap: (Book) -> Unit, onLongPress: (Book) -> Unit, colourCovers: Boolean) {
    val scope = rememberCoroutineScope()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = (maxWidth / 140.dp).toInt().coerceAtLeast(1)
        val rows = (maxHeight / 220.dp).toInt().coerceAtLeast(1)
        val pages = remember(books, columns, rows) { books.chunked(columns * rows) }
        val count = pageCount(bookCount = books.size, columns = columns, rows = rows)

        val pagerState = rememberPagerState(pageCount = { pages.size.coerceAtLeast(1) })

        // A book removed from the current (or an earlier) page can shrink `count` below the
        // pager's current index the instant `books` changes. Clamp and jump the pager state to
        // the new last valid page before it's asked to lay out an out-of-range page.
        LaunchedEffect(count) {
            val clamped = clampPage(pagerState.currentPage, count)
            if (clamped != pagerState.currentPage) {
                pagerState.scrollToPage(clamped)
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
            ) { pageIndex ->
                val pageBooks = pages.getOrElse(pageIndex) { emptyList() }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(pageBooks, key = { it.id }) { book ->
                        BookGridItem(book = book, onTap = { onTap(book) }, onLongPress = { onLongPress(book) }, colourCovers = colourCovers)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                TextButton(
                    onClick = { scope.launch { pagerState.scrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) } },
                    enabled = pagerState.currentPage > 0,
                ) {
                    Text(text = "‹", color = LocalAppPalette.current.text)
                }
                Text(
                    text = "Page ${pagerState.currentPage + 1} of ${pages.size.coerceAtLeast(1)}",
                    color = LocalAppPalette.current.text,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                TextButton(
                    onClick = {
                        scope.launch { pagerState.scrollToPage((pagerState.currentPage + 1).coerceAtMost(pages.size.coerceAtLeast(1) - 1)) }
                    },
                    enabled = pagerState.currentPage < pages.size.coerceAtLeast(1) - 1,
                ) {
                    Text(text = "›", color = LocalAppPalette.current.text)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookGridItem(book: Book, onTap: () -> Unit, onLongPress: () -> Unit, colourCovers: Boolean) {
    Column(modifier = Modifier.combinedClickable(onClick = onTap, onLongClick = onLongPress)) {
        BookCover(book = book, modifier = Modifier.fillMaxWidth().aspectRatio(0.7f), colourCovers = colourCovers)
        Text(
            text = progressLabel(book),
            color = LocalAppPalette.current.subtleText,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
    }
}

@Composable
private fun LibraryList(books: List<Book>, onTap: (Book) -> Unit, onLongPress: (Book) -> Unit, colourCovers: Boolean) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(books, key = { it.id }) { book ->
            BookListRow(book = book, onTap = { onTap(book) }, onLongPress = { onLongPress(book) }, colourCovers = colourCovers)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookListRow(book: Book, onTap: () -> Unit, onLongPress: () -> Unit, colourCovers: Boolean) {
    val palette = LocalAppPalette.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onTap, onLongClick = onLongPress)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookCover(book = book, modifier = Modifier.width(48.dp).aspectRatio(0.7f), colourCovers = colourCovers)
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(text = book.title, color = palette.text)
            Text(text = book.author, color = palette.subtleText)
        }
        Text(text = progressLabel(book), color = palette.subtleText)
    }
}

/**
 * The book's generated or extracted cover, or a plain grey placeholder if it has none (or failed
 * to decode). [colourCovers] is [DisplaySettings.colourCovers] -- false (the default) renders the
 * decoded cover through [greyscaleColorFilter] instead of in its original colour; the placeholder
 * box is already a flat grey, so it's unaffected either way.
 */
@Composable
private fun BookCover(book: Book, modifier: Modifier = Modifier, colourCovers: Boolean) {
    val coverPath = book.coverPath
    val bitmap = remember(coverPath) { coverPath?.let { decodeBitmapOrNull(it) } }

    Box(modifier = modifier.clip(RoundedCornerShape(2.dp))) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = book.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                colorFilter = if (colourCovers) null else greyscaleColorFilter(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(LocalAppPalette.current.coverPlaceholder),
            )
        }
    }
}

private fun decodeBitmapOrNull(path: String): Bitmap? = runCatching { BitmapFactory.decodeFile(path) }.getOrNull()

/** A full-desaturation [ColorFilter], applied to covers when [DisplaySettings.colourCovers] is false. */
internal fun greyscaleColorFilter(): ColorFilter {
    val matrix = ColorMatrix().apply { setToSaturation(0f) }
    return ColorFilter.colorMatrix(matrix)
}
