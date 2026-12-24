@file:OptIn(ExperimentalReadiumApi::class)

package app.paperreader.reader

import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import app.paperreader.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.readium.r2.navigator.Selection
import org.readium.r2.navigator.util.BaseActionModeCallback
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator

/**
 * F29's popup acts on whatever text is currently selected (which can span many words after the
 * user drags the handles), but F34 is specifically "press and hold **a single word**" -- the
 * simplest selection gesture (a long-press with no drag) already yields exactly one word under
 * Android's own default word-selection behaviour. This is a pinned approximation: a multi-word
 * selection's "Dictionary" action looks up just its first word rather than failing or looking up
 * a whole phrase nothing in WordNet would match anyway.
 */
fun firstWord(selectedText: String): String = selectedText.trim().substringBefore(' ').trim()

/**
 * The [ActionMode.Callback] backing the EPUB navigator's native text-selection popup (see
 * [EpubNavigatorFragment.Configuration.selectionActionModeCallback][org.readium.r2.navigator.epub.EpubNavigatorFragment.Configuration]).
 * Inflates `R.menu.menu_action_mode`'s three items and dispatches each to the corresponding
 * callback with the real selection re-fetched from [getSelection] at click time (the [MenuItem]
 * itself carries no selection data).
 *
 * [getSelection] returning `null` -- the selection having already been cleared by the time the
 * user taps a menu item -- is a silent no-op: none of [onHighlight], [onCopy], or [onDictionary]
 * fire, and the action mode is simply left to finish itself.
 */
class SelectionActionModeCallback(
    private val getSelection: suspend () -> Selection?,
    private val onHighlight: (Locator) -> Unit,
    private val onCopy: (String) -> Unit,
    private val onDictionary: (String) -> Unit,
    private val scope: CoroutineScope,
) : BaseActionModeCallback() {

    override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean {
        mode?.menuInflater?.inflate(R.menu.menu_action_mode, menu)
        return true
    }

    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
        scope.launch {
            val selection = getSelection() ?: return@launch
            val text = selection.locator.text.highlight.orEmpty()
            when (item.itemId) {
                R.id.highlight -> onHighlight(selection.locator)
                R.id.copy -> onCopy(text)
                R.id.dictionary -> onDictionary(firstWord(text))
            }
            mode.finish()
        }
        return true
    }
}
