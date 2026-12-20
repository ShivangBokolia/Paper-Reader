package app.paperreader.importing

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow

/**
 * Test-only replacement for [PdfRenderer].
 *
 * Robolectric 4.19-beta-1's native-graphics support for [PdfRenderer] is
 * broken on this toolchain in both of the ways Android has implemented it:
 *
 *  - On the current default SDK (36 here), the constructor throws
 *    `NoSuchMethodError: long java.io.FileDescriptor.getOwnerId$()` from
 *    inside `ParcelFileDescriptor.detachFd()`, called by the new
 *    `PdfProcessor`-backed native path.
 *  - Pinning the test to `@Config(sdk = 29)` (the legacy pdfium-backed
 *    path) avoids that crash, but `nativeGetPageCount` then silently
 *    returns 0 for a real, independently-verified-valid 2-page PDF — the
 *    native library Robolectric bundles doesn't actually implement PDF
 *    parsing, it just stubs the native method to a default value.
 *
 * Neither path lets a JVM unit test exercise real PDF rendering under this
 * Robolectric version. This shadow fakes just enough of [PdfRenderer] and
 * [PdfRenderer.Page] for [ReadiumMetadataExtractor]'s PDF cover-rendering
 * code path to be exercised end-to-end (page count, page geometry,
 * rendering into the destination bitmap) without touching the broken
 * native implementation. See task-3-report.md for the full investigation.
 */
@Implements(PdfRenderer::class)
class ShadowFakePdfRenderer {

    @Implementation
    protected fun __constructor__(input: ParcelFileDescriptor) {
        // Deliberately skip the real constructor: it's the one that either
        // crashes or silently fails to parse, depending on SDK level.
    }

    @Implementation
    fun getPageCount(): Int = FAKE_PAGE_COUNT

    @Implementation
    fun openPage(index: Int): PdfRenderer.Page {
        require(index in 0 until FAKE_PAGE_COUNT) { "page index out of range: $index" }
        return Shadow.newInstanceOf(PdfRenderer.Page::class.java)
    }

    @Implementation
    fun close() {
        // no-op
    }

    companion object {
        const val FAKE_PAGE_COUNT = 2
    }
}

@Implements(PdfRenderer.Page::class)
class ShadowFakePdfRendererPage {

    @Implementation
    fun getWidth(): Int = FAKE_WIDTH

    @Implementation
    fun getHeight(): Int = FAKE_HEIGHT

    @Implementation
    fun render(destination: Bitmap, destClip: Rect?, transform: Matrix?, renderMode: Int) {
        destination.eraseColor(Color.WHITE)
    }

    @Implementation
    fun close() {
        // no-op
    }

    companion object {
        const val FAKE_WIDTH = 200
        const val FAKE_HEIGHT = 300
    }
}
