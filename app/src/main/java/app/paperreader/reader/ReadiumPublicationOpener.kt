package app.paperreader.reader

import android.content.Context
import app.paperreader.importing.UnreadableBookException
import java.io.File
import org.readium.r2.shared.publication.Publication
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

/**
 * Opens a book file as a Readium [Publication] for [ReaderViewModel].
 *
 * Mirrors [app.paperreader.importing.ReadiumMetadataExtractor]'s EPUB path (asset retrieval
 * followed by [PublicationOpener]), but returns the opened [Publication] itself instead of
 * discarding it after pulling out metadata: the navigator needs it for the lifetime of the
 * reading session.
 *
 * [open] is exposed as a plain method (rather than a free function) so production code can wire
 * up its single [AssetRetriever]/[PublicationOpener] pair once in [app.paperreader.AppContainer]
 * and reuse it across every book opened, instead of re-parsing EPUB support tables per call.
 */
class ReadiumPublicationOpener(context: Context) {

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

    suspend fun open(file: File): Result<Publication> {
        val asset = assetRetriever.retrieve(file, FormatHints()).getOrNull()
            ?: return Result.failure(UnreadableBookException())

        val publication = publicationOpener
            .open(asset, credentials = null, allowUserInteraction = false)
            .getOrNull()
        if (publication == null) {
            asset.close()
            return Result.failure(UnreadableBookException())
        }

        return Result.success(publication)
    }

    /**
     * Never actually invoked: this app's PDF support (Task 8 covers EPUB only) bypasses
     * Readium's publication parser entirely. This stub only exists because
     * [DefaultPublicationParser] requires a non-null [PdfDocumentFactory] to construct, even
     * though its PDF path is unused here.
     */
    private object UnsupportedPdfDocumentFactory : PdfDocumentFactory<PdfDocument> {
        override val documentType = PdfDocument::class

        override suspend fun open(resource: Resource, password: String?): Try<PdfDocument, ReadError> =
            Try.failure(ReadError.UnsupportedOperation("PDF parsing via Readium is not supported here."))
    }
}
