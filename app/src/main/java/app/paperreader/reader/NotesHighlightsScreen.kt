package app.paperreader.reader

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.paperreader.data.Highlight
import app.paperreader.display.LocalAppPalette
import app.paperreader.ui.NoIndication

/**
 * Notes & Highlights: every saved [Highlight] for the current book, in [highlights]' own order
 * (reading order -- see [app.paperreader.data.HighlightRepository.observeForBook]).
 *
 * Shows **"No highlights yet"** rather than a blank screen when [highlights] is empty (Review
 * Focus's sibling concern to the dictionary's own empty state -- always an explicit string).
 *
 * Tapping a row calls [onJump]; long-pressing shows a delete confirmation [AlertDialog] (same
 * convention `LibraryScreen`'s book-removal flow already uses -- a real confirm step, never
 * delete-on-long-press) whose "Delete" calls [onDelete]. "‹ Back" matches `SettingsScreen`'s own
 * back control; "Export" is wired to real export logic in Task 8.
 *
 * [exportError], when non-null, shows a one-line [ExportErrorBar] -- the same plain-text-bar
 * convention `LibraryScreen`'s own `NoticeBar` uses for notices, deliberately not a Material
 * Snackbar -- for when `HighlightExport.kt`'s `exportIntentOrNull` fails (a full/unwritable
 * cache partition) rather than letting that crash the app. Tapping the bar dismisses it, same as
 * `NoticeBar`.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotesHighlightsScreen(
    bookTitle: String,
    highlights: List<Highlight>,
    onJump: (Highlight) -> Unit,
    onDelete: (Highlight) -> Unit,
    onExport: () -> Unit,
    onBack: () -> Unit,
    exportError: String? = null,
) {
    val palette = LocalAppPalette.current
    var pendingDelete by remember { mutableStateOf<Highlight?>(null) }
    var dismissedExportError by remember { mutableStateOf<String?>(null) }

    CompositionLocalProvider(LocalIndication provides NoIndication) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.pageBackground),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "‹ Back",
                    color = palette.text,
                    modifier = Modifier.clickable(onClick = onBack),
                )
                Text(
                    text = bookTitle,
                    color = palette.text,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                )
                Text(
                    text = "Export",
                    color = palette.text,
                    modifier = Modifier.clickable(onClick = {
                        // Same convention as LibraryScreen's onBookTapped: force the notice bar to
                        // re-show on this new attempt even if its text is identical to one already
                        // dismissed -- every export failure sets the exact same literal string, so
                        // without this reset the `exportError != dismissedExportError` guard below
                        // would silently suppress every failure after the first dismissal.
                        dismissedExportError = null
                        onExport()
                    }),
                )
            }

            if (exportError != null && exportError != dismissedExportError) {
                ExportErrorBar(text = exportError, onDismiss = { dismissedExportError = exportError })
            }

            if (highlights.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = "No highlights yet", color = palette.subtleText)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(highlights, key = { it.id }) { highlight ->
                        HighlightRow(
                            highlight = highlight,
                            onTap = { onJump(highlight) },
                            onLongPress = { pendingDelete = highlight },
                        )
                    }
                }
            }
        }

        val toDelete = pendingDelete
        if (toDelete != null) {
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text("Delete this highlight?") },
                confirmButton = {
                    TextButton(onClick = {
                        onDelete(toDelete)
                        pendingDelete = null
                    }) { Text("Delete", color = palette.text) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDelete = null }) { Text("Cancel", color = palette.text) }
                },
            )
        }
    }
}

/**
 * A plain one-line text bar, deliberately not styled as a Material Snackbar -- same convention
 * `LibraryScreen`'s own `NoticeBar` uses for notices.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExportErrorBar(text: String, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .combinedClickable(onClick = onDismiss),
    ) {
        Text(text = text, color = LocalAppPalette.current.text)
    }
}

/** One highlight row: chapter title, the highlighted text, and its location (see [highlightLocationLabel]). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HighlightRow(highlight: Highlight, onTap: () -> Unit, onLongPress: () -> Unit) {
    val palette = LocalAppPalette.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onTap, onLongClick = onLongPress)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(text = highlight.chapterTitle ?: "Untitled chapter", color = palette.subtleText)
        Text(
            text = highlight.text,
            color = palette.text,
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            text = highlightLocationLabel(highlight),
            color = palette.subtleText,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
