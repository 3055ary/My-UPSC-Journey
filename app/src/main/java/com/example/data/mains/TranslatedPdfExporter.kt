package com.example.data.mains

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Writes translated content as a paginated A4 Gujarati PDF through the SAF destination URI. */
object TranslatedPdfExporter {
    private const val W = 595
    private const val H = 842
    private const val M = 44f
    private const val CW = (W - 88)

    suspend fun export(context: Context, title: String, translatedText: String, uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(translatedText.isNotBlank()) { "અનુવાદ ખાલી છે." }
            val fullText = "$title\n\n${translatedText.trim()}"
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(24, 30, 42); textSize = 12.5f
                typeface = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.noto_sans_gujarati)
            }
            val footer = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.GRAY; textSize = 9f }
            val layout = StaticLayout.Builder.obtain(fullText, 0, fullText.length, paint, CW)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(4f, 1.1f).build()
            val doc = PdfDocument()
            try {
                var line = 0; var pageNo = 1
                while (line < layout.lineCount) {
                    val page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
                    page.canvas.drawColor(Color.WHITE)
                    val top = layout.getLineTop(line)
                    var end = line
                    while (end < layout.lineCount && (layout.getLineBottom(end) - top <= H - M * 2 - 22 || end == line)) end++
                    page.canvas.save()
                    page.canvas.translate(M, M - top)
                    page.canvas.clipRect(0f, top.toFloat(), CW.toFloat(), layout.getLineBottom(end - 1).toFloat())
                    layout.draw(page.canvas)
                    page.canvas.restore()
                    page.canvas.drawText("My UPSC Journey  •  પૃષ્ઠ $pageNo", M, H - 22f, footer)
                    doc.finishPage(page); line = end; pageNo++
                }
                context.contentResolver.openOutputStream(uri)?.use(doc::writeTo)
                    ?: error("PDF ફાઇલ લખી શકાઈ નહીં.")
            } finally { doc.close() }
        }
    }
}
