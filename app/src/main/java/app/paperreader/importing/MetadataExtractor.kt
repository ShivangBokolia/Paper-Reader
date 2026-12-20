package app.paperreader.importing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import app.paperreader.data.BookFormat
import java.io.File
import org.readium.r2.shared.publication.services.cover
import org.readium.r2.shared.publication.services.isProtected
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.data.ReadError
import org.readium.r2.shared.util.format.FormatHints
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.pdf.PdfDocument
import org.readium.r2.shared.util.pdf.PdfDocumentFactory
import org.readium.r2.shared.util.resource.Resource
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser

/** Title, author and cover pulled out of a book file during import. */
data class ExtractedMetadata(
    val title: String?,
    val author: String?,
    val coverBitmap: Bitmap?,
)

/** The file is encrypted by a DRM scheme the library cannot read. */
class DrmProtectedException(message: String = "This book is copy-protected and can't be opened") :
    Exception(message)

/** The file isn't a book this library can parse (corrupt, wrong format, etc). */
class UnreadableBookException(message: String = "This file couldn't be opened") : Exception(message)

/** Pulls metadata out of a book file. Implementations must not mutate [file]. */
interface MetadataExtractor {
    suspend fun extract(file: File, format: BookFormat): Result<ExtractedMetadata>
}

/**
 * [MetadataExtractor] backed by Readium for EPUB, and a direct
 * [android.graphics.pdf.PdfRenderer] call for PDF.
 *
 * PDF files are not routed through Readium's publication parser: the
 * toolkit's PDF support requires a [PdfDocumentFactory] backed by a real PDF
 * engine (e.g. an adapter module this app doesn't depend on), which isn't
 * needed for import-time metadata anyway — per the plan, PDF title comes
 * from the file name (real PDF metadata extraction is a later plan) and the
 * cover is just a render of page 1.
 */
class ReadiumMetadataExtractor(private val context: Context) : MetadataExtractor {

    private val assetRetriever = AssetRetriever(context.contentResolver, DefaultHttpClient())

    private val publicationOpener = PublicationOpener(
        publicationParser = DefaultPublicationParser(
            context = context,
            httpClient = DefaultHttpClient(),
            assetRetriever = assetRetriever,
            pdfFactory = UnsupportedPdfDocumentFactory,
        ),
        contentProtections = emptyList(),
    )

    override suspend fun extract(file: File, format: BookFormat): Result<ExtractedMetadata> =
        when (format) {
            BookFormat.EPUB -> extractEpub(file)
            BookFormat.PDF -> extractPdf(file)
        }

    private suspend fun extractEpub(file: File): Result<ExtractedMetadata> {
        val asset = assetRetriever.retrieve(file, FormatHints()).getOrNull()
            ?: return Result.failure(UnreadableBookException())

        val publication = publicationOpener
            .open(asset, credentials = null, allowUserInteraction = false)
            .getOrNull()
        if (publication == null) {
            asset.close()
            return Result.failure(UnreadableBookException())
        }

        try {
            if (publication.isProtected) {
                return Result.failure(DrmProtectedException())
            }

            val title = publication.metadata.title?.takeIf { it.isNotBlank() }
            val author = publication.metadata.authors.firstOrNull()?.name?.takeIf { it.isNotBlank() }
            val cover = publication.cover()

            return Result.success(ExtractedMetadata(title = title, author = author, coverBitmap = cover))
        } finally {
            publication.close()
        }
    }

    private fun extractPdf(file: File): Result<ExtractedMetadata> {
        val descriptor = try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        } catch (e: Exception) {
            return Result.failure(UnreadableBookException())
        }

        return try {
            descriptor.use { fd ->
                PdfRenderer(fd).use { renderer ->
                    if (renderer.pageCount == 0) {
                        return Result.failure(UnreadableBookException())
                    }
                    val cover = renderer.openPage(0).use { page -> renderPage(page) }
                    Result.success(ExtractedMetadata(title = null, author = null, coverBitmap = cover))
                }
            }
        } catch (e: Exception) {
            Result.failure(UnreadableBookException())
        }
    }

    private fun renderPage(page: PdfRenderer.Page): Bitmap {
        val targetHeight = 600
        val width = (page.width.toFloat() / page.height.toFloat() * targetHeight).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, targetHeight, Bitmap.Config.ARGB_8888)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        return bitmap
    }

    /**
     * Never actually invoked: PDFs are handled directly via [PdfRenderer]
     * above, bypassing Readium's publication parser entirely. This stub only
     * exists because [DefaultPublicationParser] requires a non-null
     * [PdfDocumentFactory] to construct, even though its PDF path is unused.
     */
    private object UnsupportedPdfDocumentFactory : PdfDocumentFactory<PdfDocument> {
        override val documentType = PdfDocument::class

        override suspend fun open(resource: Resource, password: String?): Try<PdfDocument, ReadError> =
            Try.failure(ReadError.UnsupportedOperation("PDF parsing via Readium is not supported here."))
    }
}
