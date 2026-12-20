package app.paperreader

import android.app.Application

/**
 * Application entry point for Paper Reader.
 *
 * Paper Reader is fully offline: no analytics, no crash reporting, and no
 * network access of any kind. Nothing here should ever initialize a
 * networking, analytics, or crash-reporting SDK.
 */
class PaperReaderApp : Application()
