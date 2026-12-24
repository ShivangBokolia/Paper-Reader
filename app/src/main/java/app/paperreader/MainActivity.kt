package app.paperreader

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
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
import app.paperreader.reader.ReaderScreen
import app.paperreader.settings.SettingsScreen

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
                            route = "reader/{bookId}",
                            arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
                        ) { backStackEntry ->
                            val bookId = backStackEntry.arguments?.getString("bookId").orEmpty()
                            ReaderScreen(
                                bookId = bookId,
                                repo = container.books,
                                opener = container.publicationOpener::open,
                                settings = container.settings,
                                displaySettings = container.display,
                                highlights = container.highlights,
                                dictionary = container.dictionary,
                                onBack = { navController.popBackStack() },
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
