package app.paperreader

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.paperreader.library.LibraryScreen
import app.paperreader.library.LibraryViewModel
import app.paperreader.reader.ReaderScreen

private val PageBackground = Color(0xFFF7F5EF)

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
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = PageBackground) {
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
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }
    }
}
