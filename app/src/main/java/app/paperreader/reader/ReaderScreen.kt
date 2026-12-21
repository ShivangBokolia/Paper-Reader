@file:OptIn(ExperimentalReadiumApi::class)

package app.paperreader.reader

import android.app.Activity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentManager
import androidx.fragment.compose.AndroidFragment
import app.paperreader.data.BookRepository
import java.io.File
import kotlin.math.roundToInt
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.AbsoluteUrl

private val PageBackground = Color(0xFFF7F5EF)
private val TextBlack = Color(0xFF000000)
private val FooterGrey = Color(0xFF999999)

/**
 * The reader screen: opens [bookId] via [viewModel] and, once loaded, hosts Readium's
 * [EpubNavigatorFragment]. Tap zones (see [tapAction]) drive instant page turns and the
 * top [ReaderMenu]; the current locator is saved on every change so a killed process resumes on
 * the same page.
 *
 * The host [Activity] must be an `androidx.fragment.app.FragmentActivity` -- `AndroidFragment`
 * resolves its `FragmentManager` by walking up from the composition's view to the nearest
 * `FragmentActivity`, and throws if it doesn't find one.
 */
@Composable
fun ReaderScreen(
    bookId: String,
    repo: BookRepository,
    opener: suspend (File) -> Result<Publication>,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val viewModel = remember(bookId) { ReaderViewModel(bookId, repo, opener, scope) }
    val state by viewModel.state.collectAsState()
    val menuVisible by viewModel.menuVisible.collectAsState()

    ImmersiveMode()

    Box(modifier = Modifier.fillMaxSize()) {
        when (val current = state) {
            is ReaderState.Loading -> Unit
            is ReaderState.Error -> Text(
                text = current.message,
                color = TextBlack,
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
            )
            is ReaderState.Ready -> EpubNavigatorHost(ready = current, viewModel = viewModel)
        }

        ReaderMenu(
            visible = menuVisible,
            title = (state as? ReaderState.Ready)?.title.orEmpty(),
            onBack = onBack,
        )
    }
}

/** Hides the system bars while reading; restores them when the reader screen is left. */
@Composable
private fun ImmersiveMode() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

/**
 * Hosts the [EpubNavigatorFragment] via `AndroidFragment`, replays [ReaderViewModel.pageTurns]
 * onto it as instant (non-animated) page turns, forwards every locator change back to the view
 * model, dispatches taps through [tapAction], and shows the "Loc X · N%" footer.
 *
 * [EpubNavigatorFragment] has no no-arg constructor, so the default `FragmentFactory` that
 * `AndroidFragment` would otherwise use can't create it. Compose's `remember` runs during
 * composition -- strictly before any effect, including `AndroidFragment`'s own `DisposableEffect`
 * that instantiates the fragment -- so setting the `FragmentManager`'s factory from a `remember`
 * block here is guaranteed to land before that instantiation happens.
 */
@Composable
private fun EpubNavigatorHost(ready: ReaderState.Ready, viewModel: ReaderViewModel) {
    val view = LocalView.current
    var fragment by remember { mutableStateOf<EpubNavigatorFragment?>(null) }
    var footerLocator by remember { mutableStateOf(ready.initialLocator) }

    val factory = remember(ready.publication) {
        EpubNavigatorFactory(ready.publication).createFragmentFactory(
            initialLocator = ready.initialLocator,
            initialPreferences = EpubPreferences(scroll = false),
            listener = object : EpubNavigatorFragment.Listener {
                override fun onExternalLinkActivated(url: AbsoluteUrl) = Unit
            },
            configuration = EpubNavigatorFragment.Configuration(),
        )
    }
    remember(factory) {
        FragmentManager.findFragmentManager(view).fragmentFactory = factory
        factory
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidFragment<EpubNavigatorFragment>(modifier = Modifier.fillMaxSize()) { createdFragment ->
            fragment = createdFragment
        }

        footerLocator?.let { locator ->
            Text(
                text = footerText(locator),
                color = FooterGrey,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 8.dp),
            )
        }
    }

    LaunchedEffect(fragment) {
        val navigator = fragment ?: return@LaunchedEffect
        navigator.currentLocator.collect { locator ->
            footerLocator = locator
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

/** "Loc X · N%": [Locator.Locations.position] and [Locator.Locations.totalProgression] as a percentage. */
private fun footerText(locator: Locator): String {
    val location = locator.locations.position?.toString() ?: "–"
    val percent = ((locator.locations.totalProgression ?: 0.0) * 100).roundToInt()
    return "Loc $location · $percent%"
}
