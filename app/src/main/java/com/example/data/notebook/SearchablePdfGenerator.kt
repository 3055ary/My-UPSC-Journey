package com.example.data.notebook

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.importengine.MediaStorageAndBitmapUtils
import java.io.File
import java.io.FileOutputStream
import org.json.JSONArray

/**
 * Genuine searchable-PDF generator:
 *  - every original page image is preserved, in order, at its own size;
 *  - an invisible (alpha 0) but real Unicode text layer sits exactly over the
 *    image, positioned from the stored OCR word boxes when available and
 *    flowed top-down otherwise;
 *  - the layer never obscures the page because it draws fully transparent.
 *
 * Uses the framework PdfDocument (no extra dependencies) with the app's
 * bundled Noto Sans Gujarati / Devanagari fonts so Gujarati, Hindi and
 * English text is selectable and searchable.
 */
class SearchablePdfGenerator(private val context: Context) {

    data class ExportPage(
        val imagePath: String,
        val text: String,
        val wordBoxesJson: String = ""
    )

    private val gujaratiTypeface: Typeface? by lazy {
        ResourcesCompat.getFont(context, R.font.noto_sans_gujarati)
    }
    private val devanagariTypeface: Typeface? by lazy {
        ResourcesCompat.getFont(context, R.font.noto_sans_devanagari)
    }

    /**
     * Writes a PDF to [outFile].
     * @param withTextLayer false produces the plain image-only original PDF.
     * @throws IllegalStateException when a page image file is missing.
     */
    fun export(pages: List<ExportPage>, outFile: File, withTextLayer: Boolean = true) {
        require(pages.isNotEmpty()) { "No pages to export" }
        outFile.parentFile?.mkdirs()
        val document = PdfDocument()
        try {
            pages.forEachIndexed { index, exportPage ->
                val bitmap = MediaStorageAndBitmapUtils
                    .loadBitmapScaled(exportPage.imagePath, 2400)
                    ?: throw IllegalStateException("પૃષ્ઠ ${index + 1} ની છબી ફાઇલ મળી નથી")
                val pageInfo = PdfDocument.PageInfo
                    .Builder(bitmap.width, bitmap.height, index + 1)
                    .create()
                val pdfPage = document.startPage(pageInfo)
                val canvas: Canvas = pdfPage.canvas
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(bitmap, 0f, 0f, null)
                if (withTextLayer && exportPage.text.isNotBlank()) {
                    runCatching {
                        drawInvisibleTextLayer(canvas, exportPage, bitmap)
                    }
                }
                document.finishPage(pdfPage)
                bitmap.recycle()
            }
            FileOutputStream(outFile).use { out ->
                document.writeTo(out)
            }
        } finally {
            document.close()
        }
    }

    // ---------------------------------------------------------------- internals

    private fun drawInvisibleTextLayer(canvas: Canvas, page: ExportPage, bitmap: Bitmap) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            alpha = 0 // invisible in the rendered page, real text in the PDF
        }
        val boxes = parseWordBoxes(page.wordBoxesJson)
        if (boxes.isNotEmpty()) {
            drawWordsAtCoordinates(canvas, boxes, paint)
        } else {
            drawFlowedText(canvas, page.text, bitmap, paint)
        }
    }

    private fun drawWordsAtCoordinates(canvas: Canvas, boxes: List<WordBox>, paint: Paint) {
        for (box in boxes) {
            val height = (box.bottom - box.top).toFloat().coerceAtLeast(8f)
            paint.textSize = height * 0.92f
            paint.typeface = typefaceFor(box.text)
            val baseline = box.bottom - height * 0.18f
            canvas.drawText(box.text, box.left.toFloat(), baseline, paint)
        }
    }

    private fun drawFlowedText(canvas: Canvas, text: String, bitmap: Bitmap, paint: Paint) {
        val imgW = bitmap.width.toFloat()
        val imgH = bitmap.height.toFloat()
        val margin = imgW * 0.06f
        val usableWidth = imgW - margin * 2
        val usableHeight = imgH - margin * 2

        var textSize = (imgW / 46f).coerceIn(10f, 44f)
        var lines = listOf<String>()
        var lineHeight = 0f
        // Two passes: wrap at the base size, shrink if the text would overflow.
        repeat(4) {
            paint.textSize = textSize
            lines = wrapText(text, paint, usableWidth)
            lineHeight = textSize * 1.4f
            val totalHeight = lines.size * lineHeight
            if (totalHeight <= usableHeight || textSize <= 9f) return@repeat
            val shrink = usableHeight / totalHeight
            textSize = (textSize * shrink).coerceAtLeast(8f)
        }
        paint.textSize = textSize
        var y = margin + textSize
        for (line in lines) {
            if (y > imgH - margin) break
            drawMixedScriptLine(canvas, line, margin, y, paint)
            y += lineHeight
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val result = ArrayList<String>(64)
        for (paragraph in text.split(Regex("\n+"))) {
            if (paragraph.isBlank()) continue
            val words = paragraph.trim().split(Regex("\\s+"))
            var current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) > maxWidth && current.isNotEmpty()) {
                    result.add(current.toString())
                    current = StringBuilder(word)
                } else {
                    current = StringBuilder(candidate)
                }
            }
            if (current.isNotEmpty()) result.add(current.toString())
        }
        if (result.isEmpty()) result.add("")
        return result
    }

    /** Splits a line into script runs so each run draws with a covering font. */
    private fun drawMixedScriptLine(canvas: Canvas, line: String, startX: Float, y: Float, paint: Paint) {
        var x = startX
        var runStart = 0
        var currentScript = scriptOf(line.firstOrNull() ?: ' ')
        for (index in 1..line.length) {
            val script = if (index < line.length) scriptOf(line[index]) else null
            if (script != currentScript || index == line.length) {
                val run = line.substring(runStart, index)
                paint.typeface = when (currentScript) {
                    Script.DEVANAGARI -> devanagariTypeface ?: gujaratiTypeface
                    else -> gujaratiTypeface ?: devanagariTypeface
                }
                canvas.drawText(run, x, y, paint)
                x += paint.measureText(run)
                runStart = index
                currentScript = script ?: currentScript
            }
        }
    }

    private enum class Script { GUJARATI, DEVANAGARI, LATIN }

    private fun scriptOf(ch: Char): Script {
        val code = ch.code
        return when {
            code in 0x0A80..0x0AFF -> Script.GUJARATI
            code in 0x0900..0x097F -> Script.DEVANAGARI
            else -> Script.LATIN
        }
    }

    private fun typefaceFor(text: String): Typeface? = when (OcrLanguages.detectScript(text)) {
        OcrLanguages.HIN -> devanagariTypeface ?: gujaratiTypeface
        else -> gujaratiTypeface ?: devanagariTypeface
    }

    private data class WordBox(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int)

    private fun parseWordBoxes(json: String): List<WordBox> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            val boxes = ArrayList<WordBox>(array.length())
            for (i in 0 until array.length()) {
                val item = array.getJSONArray(i)
                if (item.length() < 5) continue
                boxes.add(
                    WordBox(
                        text = item.getString(0),
                        left = item.getInt(1),
                        top = item.getInt(2),
                        right = item.getInt(3),
                        bottom = item.getInt(4)
                    )
                )
            }
            boxes
        }.getOrDefault(emptyList())
    }
}
