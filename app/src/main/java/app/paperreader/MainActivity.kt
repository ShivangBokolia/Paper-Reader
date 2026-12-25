package app.paperreader

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.paperreader.display.BrightnessWarmthOverlay
import app.paperreader.display.DisplaySettings
import app.paperreader.display.LightPalette
import app.paperreader.display.LocalAppPalette
import app.paperreader.display.forDarkMode
import app.paperreader.library.LibraryScreen
import app.paperreader.library.LibraryViewModel
import app.paperreader.reader.NotesHighlightsScreen
import app.paperreader.reader.ReaderScreen
import app.paperreader.reader.buildExportMarkdown
import app.paperreader.reader.exportIntentOrNull
import app.paperreader.settings.SettingsScreen
import kotlinx.coroutines.launch

/**
 * Hosts the Compose UI. This must be a [FragmentActivity] (not a plain `ComponentActivity`):
 * [ReaderScreen] hosts Readium's `EpubNavigatorFragment` via `androidx.fragment.compose`'s
 * `AndroidFragment`, which resolves its `FragmentManager` by walking up to the nearest
 * `FragmentActivity` and throws `IllegalStateException` if it doesn't find one.
 */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as PaperReaderApp).container
        setContent {
            PaperReaderNavHost(container)
        }
    }
}

@Composable
private fun PaperReaderNavHost(container: AppContainer) {
    val displaySettings by container.display.settings.collectAsState(initial = DisplaySettings())
    val palette = LightPalette.forDarkMode(displaySettings.darkMode)

    CompositionLocalProvider(LocalAppPalette provides palette) {
        MaterialTheme {
            Surface(modifier = Modifier.fillMaxSize(), color = palette.pageBackground) {
                BrightnessWarmthOverlay(settings = displaySettings) {
                    val navController = rememberNavController()
                    NavHost(navController = navController, startDestination = "library") {
                        composable("library") {
                            val scope = rememberCoroutineScope()
                            val viewModel = remember {
                                LibraryViewModel(
                                    repo = container.books,
                                    importer = container.importer,
                                    watchedFolder = container.watchedFolder,
                                    scope = scope,
                                )
                            }
                            LibraryScreen(
                                viewModel = viewModel,
                                onOpenBook = { bookId -> navController.navigate("reader/$bookId") },
                                displaySettings = container.display,
                                onOpenSettings = { navController.navigate("settings") },
                            )
                        }
                        composable(
                            route = "reader/{bookId}?locator={locatorJson}",
                            arguments = listOf(
                                navArgument("bookId") { type = NavType.StringType },
                                navArgument("locatorJson") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                },
                            ),
                        ) { backStackEntry ->
                            val bookId = backStackEntry.arguments?.getString("bookId").orEmpty()
                            val jumpLocatorJson = backStackEntry.arguments?.getString("locatorJson")
                                ?.let { android.net.Uri.decode(it) }
                            ReaderScreen(
                                bookId = bookId,
                                repo = container.books,
                                opener = container.publicationOpener::open,
                                settings = container.settings,
                                displaySettings = container.display,
                                highlights = container.highlights,
                                dictionary = container.dictionary,
                                jumpLocatorJson = jumpLocatorJson,
                                onHighlightsClick = { navController.navigate("highlights/$bookId") },
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable(
                            route = "highlights/{bookId}",
                            arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
                        ) { backStackEntry ->
                            val bookId = backStackEntry.arguments?.getString("bookId").orEmpty()
                            val scope = rememberCoroutineScope()
                            val highlightsList by container.highlights.observeForBook(bookId)
                                .collectAsState(initial = emptyList())
                            // container.books.get is a suspend Room query -- produceState re-runs it
                            // whenever bookId changes, same convention ReaderScreen's dictionary lookup
                            // uses for a one-shot suspend read backing a composable value.
                            val bookTitle by produceState(initialValue = "", key1 = bookId) {
                                value = container.books.get(bookId)?.title.orEmpty()
                            }
                            val context = LocalContext.current
                            var exportError by remember { mutableStateOf<String?>(null) }
                            NotesHighlightsScreen(
                                bookTitle = bookTitle,
                                highlights = highlightsList,
                                onJump = { highlight ->
                                    navController.navigate("reader/$bookId?locator=${android.net.Uri.encode(highlight.locatorJson)}")
                                },
                                onDelete = { highlight -> scope.launch { container.highlights.remove(highlight.id) } },
                                onExport = {
                                    val markdown = buildExportMarkdown(bookTitle, highlightsList)
                                    val intent = exportIntentOrNull(context, bookTitle, markdown)
                                    if (intent != null) {
                                        exportError = null
                                        context.startActivity(Intent.createChooser(intent, "Export highlights"))
                                    } else {
                                        exportError = "Couldn't export highlights"
                                    }
                                },
                                onBack = { navController.popBackStack() },
                                exportError = exportError,
                            )
                        }
                        composable("settings") {
                            SettingsScreen(
                                settings = container.display,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }
}
