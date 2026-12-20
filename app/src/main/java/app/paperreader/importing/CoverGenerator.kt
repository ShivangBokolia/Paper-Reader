package app.paperreader.importing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface

/**
 * Builds a placeholder cover for books that don't ship one (or whose cover
 * couldn't be extracted): a flat background, a hairline border, and the
 * title/author centred as text.
 *
 * Literata/Inter are not bundled as app font resources yet (that's a later,
 * UI-focused plan), so this draws with the closest system equivalents
 * (serif for the title, sans-serif for the author) until those are wired up.
 */
class CoverGenerator {

    fun generate(title: String, author: String, widthPx: Int = 600, heightPx: Int = 900): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val backgroundPaint = Paint().apply { color = Color.parseColor("#F7F5EF") }
        canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), backgroundPaint)

        val borderPaint = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        canvas.drawRect(0.5f, 0.5f, widthPx - 0.5f, heightPx - 0.5f, borderPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
            textSize = widthPx * 0.08f
            textAlign = Paint.Align.CENTER
        }
        val authorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textSize = widthPx * 0.05f
            textAlign = Paint.Align.CENTER
        }

        val centerX = widthPx / 2f
        val titleY = heightPx / 2f
        canvas.drawText(title, centerX, titleY, titlePaint)

        val authorY = titleY + titlePaint.textSize + authorPaint.textSize
        canvas.drawText(author, centerX, authorY, authorPaint)

        return bitmap
    }
}
