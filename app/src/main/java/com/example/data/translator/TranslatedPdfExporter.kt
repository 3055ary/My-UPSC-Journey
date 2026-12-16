package com.example.data.translator

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.data.mains.MainsAnnotatedSheetRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Exports translated documents (Translated-Only or Bilingual + Glossary) as multi-page A4 PDFs
 * using bundled NotoSansGujarati / NotoSansDevanagari / Inter fonts via StaticLayout.
 */
object TranslatedPdfExporter {
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN_X = 40f
    private const val MARGIN_TOP = 46f
    private const val MARGIN_BOTTOM = 44f
    private const val CONTENT_W = (PAGE_W - 80)

    suspend fun exportTranslatedPdf(
        context: Context,
        record: DocumentTranslationRecord,
        bilingual: Boolean,
        targetUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val doc = PdfDocument()
            try {
                var pageIndex = 1
                var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageIndex).create())
                var canvas = page.canvas
                var y = MARGIN_TOP

                val accentColor = Color.parseColor("#142640") // Ashoka Navy
                val goldColor = Color.parseColor("#B8860B")   // Antique Brass
                val mutedColor = Color.parseColor("#5A6577")
                val inkColor = Color.parseColor("#182230")
                val bgRule = Color.parseColor("#E2D7BF")

                val headerTf = MainsAnnotatedSheetRenderer.resolveTypeface(context, record.title, record.targetLanguage)
                val bodyTf = MainsAnnotatedSheetRenderer.resolveTypeface(context, record.combinedTranslatedText, record.targetLanguage)

                fun drawFooter(pNum: Int) {
                    val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = mutedColor
                        textSize = 8.5f
                        typeface = Typeface.DEFAULT
                    }
                    canvas.drawLine(MARGIN_X, PAGE_H - 30f, PAGE_W - MARGIN_X, PAGE_H - 30f, Paint().apply { color = bgRule; strokeWidth = 0.8f })
                    canvas.drawText("My UPSC Journey • AI Translator (${record.sourceLanguage} → ${record.targetLanguage})", MARGIN_X, PAGE_H - 18f, fp)
                    val label = "Page $pNum"
                    canvas.drawText(label, PAGE_W - MARGIN_X - fp.measureText(label), PAGE_H - 18f, fp)
                }

                fun newPage() {
                    drawFooter(pageIndex)
                    doc.finishPage(page)
                    pageIndex++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageIndex).create())
                    canvas = page.canvas
                    y = MARGIN_TOP
                }

                fun ensureSpace(needed: Float) {
                    if (y + needed > PAGE_H - MARGIN_BOTTOM) newPage()
                }

                fun drawWrapped(text: String, size: Float, color: Int, bold: Boolean, tf: Typeface, spacingAfter: Float = 8f) {
                    val clean = text.trim()
                    if (clean.isBlank()) return
                    val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = size
                        this.color = color
                        typeface = Typeface.create(tf, if (bold) Typeface.BOLD else Typeface.NORMAL)
                    }
                    val layout = StaticLayout.Builder.obtain(clean, 0, clean.length, tp, CONTENT_W)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(2.5f, 1.15f)
                        .build()

                    var line = 0
                    while (line < layout.lineCount) {
                        val availH = (PAGE_H - MARGIN_BOTTOM) - y
                        val lineH = (layout.getLineBottom(line) - layout.getLineTop(line)).coerceAtLeast(12)
                        if (availH < lineH + 4f) {
                            newPage()
                        }
                        val firstTop = layout.getLineTop(line)
                        var endLine = line
                        while (endLine < layout.lineCount &&
                            (layout.getLineBottom(endLine) - firstTop) <= ((PAGE_H - MARGIN_BOTTOM) - y)
                        ) {
                            endLine++
                        }
                        if (endLine == line) endLine = line + 1

                        canvas.save()
                        canvas.translate(MARGIN_X, y - firstTop)
                        canvas.clipRect(0f, firstTop.toFloat(), CONTENT_W.toFloat(), layout.getLineBottom(endLine - 1).toFloat())
                        layout.draw(canvas)
                        canvas.restore()

                        y += (layout.getLineBottom(endLine - 1) - firstTop).toFloat()
                        line = endLine
                    }
                    y += spacingAfter
                }

                // Cover Banner
                val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
                canvas.drawRect(MARGIN_X, y, PAGE_W - MARGIN_X, y + 66f, bannerPaint)
                canvas.drawRect(MARGIN_X, y, PAGE_W - MARGIN_X, y + 4f, Paint().apply { color = goldColor })

                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 14f
                    typeface = Typeface.create(headerTf, Typeface.BOLD)
                }
                canvas.drawText(record.title.take(52), MARGIN_X + 14f, y + 29f, titlePaint)
                val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#E5E7EB")
                    textSize = 9.5f
                }
                val modeLabel = if (bilingual) "Bilingual (Original + Translation)" else "Translated Edition"
                canvas.drawText("${record.sourceType} • ${record.sourceLanguage} → ${record.targetLanguage} • $modeLabel • ${record.pages.size} Pages", MARGIN_X + 14f, y + 50f, subPaint)
                y += 82f

                // Pages Content
                for (block in record.pages) {
                    ensureSpace(34f)
                    val pHeader = if (block.usedVisionOcr) "Page ${block.pageNumber} (Vision OCR)" else "Page ${block.pageNumber}"
                    drawWrapped(pHeader, 11f, goldColor, bold = true, tf = Typeface.DEFAULT, spacingAfter = 4f)
                    canvas.drawLine(MARGIN_X, y - 2f, PAGE_W - MARGIN_X, y - 2f, Paint().apply { color = bgRule; strokeWidth = 1f })
                    y += 4f

                    if (bilingual && block.sourceText.isNotBlank()) {
                        drawWrapped("ORIGINAL (${record.sourceLanguage}):", 8.5f, mutedColor, bold = true, tf = Typeface.DEFAULT, spacingAfter = 2f)
                        drawWrapped(block.sourceText, 9.2f, mutedColor, bold = false, tf = Typeface.DEFAULT, spacingAfter = 6f)
                        drawWrapped("TRANSLATION (${record.targetLanguage}):", 8.5f, accentColor, bold = true, tf = Typeface.DEFAULT, spacingAfter = 2f)
                    }

                    block.translatedText.lines().forEach { rawLine ->
                        val line = rawLine.trim()
                        when {
                            line.isBlank() -> y += 5f
                            line.startsWith("## ") || line.startsWith("# ") ->
                                drawWrapped(line.removePrefix("## ").removePrefix("# "), 11.5f, accentColor, bold = true, tf = bodyTf, spacingAfter = 4f)
                            line.startsWith("- ") || line.startsWith("* ") ->
                                drawWrapped("• ${line.drop(2)}", 10f, inkColor, bold = false, tf = bodyTf, spacingAfter = 3f)
                            else ->
                                drawWrapped(line.replace("**", ""), 10f, inkColor, bold = false, tf = bodyTf, spacingAfter = 4f)
                        }
                    }
                    y += 10f
                }

                // UPSC Key Terms Glossary
                if (record.glossary.isNotEmpty()) {
                    ensureSpace(60f)
                    canvas.drawLine(MARGIN_X, y, PAGE_W - MARGIN_X, y, Paint().apply { color = goldColor; strokeWidth = 1.4f })
                    y += 12f
                    drawWrapped("UPSC / GPSC Key Terminology Glossary (${record.glossary.size})", 12f, accentColor, bold = true, tf = Typeface.DEFAULT, spacingAfter = 6f)
                    record.glossary.forEach { g ->
                        val line = buildString {
                            append("• ${g.term}  —  ${g.translation}")
                            if (g.contextNote.isNotBlank()) append(" (${g.contextNote})")
                        }
                        drawWrapped(line, 9.6f, inkColor, bold = false, tf = bodyTf, spacingAfter = 4f)
                    }
                }

                drawFooter(pageIndex)
                doc.finishPage(page)

                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    doc.writeTo(out)
                } ?: error("PDF ફાઇલ લખી શકાઈ નહીં.")
            } finally {
                doc.close()
            }
        }
    }
}
