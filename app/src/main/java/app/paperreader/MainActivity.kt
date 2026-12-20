package app.paperreader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

private val PageBackground = Color(0xFFF7F5EF)
private val TextBlack = Color(0xFF000000)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PaperReaderNavHost()
        }
    }
}

@Composable
private fun PaperReaderNavHost() {
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = PageBackground) {
            val navController = rememberNavController()
            NavHost(navController = navController, startDestination = "library") {
                composable("library") {
                    LibraryScreenPlaceholder()
                }
                composable(
                    route = "reader/{bookId}",
                    arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
                ) { backStackEntry ->
                    val bookId = backStackEntry.arguments?.getString("bookId").orEmpty()
                    ReaderScreenPlaceholder(bookId)
                }
            }
        }
    }
}

/** Placeholder for Task 6's real library screen. */
@Composable
private fun LibraryScreenPlaceholder() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text = "Library", color = TextBlack)
    }
}

/** Placeholder for Task 8's real reader screen. */
@Composable
private fun ReaderScreenPlaceholder(bookId: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text = "Reader: $bookId", color = TextBlack)
    }
}
