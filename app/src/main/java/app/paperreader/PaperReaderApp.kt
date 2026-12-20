package app.paperreader

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Application entry point for Paper Reader.
 *
 * Paper Reader is fully offline: no analytics, no crash reporting, and no
 * network access of any kind. Nothing here should ever initialize a
 * networking, analytics, or crash-reporting SDK.
 */
class PaperReaderApp : Application() {

    val container: AppContainer by lazy { AppContainer(this) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        appScope.launch { container.onAppStart() }
    }
}
