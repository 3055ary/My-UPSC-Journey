package com.example.data.translator

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.db.TranslatedDocumentEntity
import com.example.data.db.TranslatedPageEntity
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

data class PdfExportResult(
    val file: File,
    val layoutAdjusted: Boolean,
    val pageCountWritten: Int
)

object TranslatedPdfAndTextExporter {

    private val jsonCodec = Json { ignoreUnknownKeys = true }

    fun decodeBlocks(blocksJson: String): List<TranslatedPageBlock> = runCatching {
        if (blocksJson.isBlank()) emptyList() else jsonCodec.decodeFromString<List<TranslatedPageBlock>>(blocksJson)
    }.getOrDefault(emptyList())

    fun decodeVisualLabels(visualLabelsJson: String): List<VisualLabelAnnotation> = runCatching {
        if (visualLabelsJson.isBlank()) emptyList() else jsonCodec.decodeFromString<List<VisualLabelAnnotation>>(visualLabelsJson)
    }.getOrDefault(emptyList())

    fun decodeUnclearSegments(unclearJson: String): List<String> = runCatching {
        if (unclearJson.isBlank()) emptyList() else jsonCodec.decodeFromString<List<String>>(unclearJson)
    }.getOrDefault(emptyList())

    fun exportTranslatedPdf(
        context: Context,
        document: TranslatedDocumentEntity,
        pages: List<TranslatedPageEntity>,
        layoutMode: LayoutPreservationMode,
        bothPageMode: Boolean
    ): PdfExportResult {
        val safeName = document.title.replace(Regex("[^A-Za-z0-9_-]"), "_").take(26).ifBlank { "translated" }
        val outFile = File(DocumentTranslatorEngine.outputsDir(context), "${safeName}_gujarati_${System.currentTimeMillis()}.pdf")
        val sortedPages = pages.sortedBy { it.pageNumber }
        var layoutAdjusted = false
        var writtenPages = 0

        val gujaratiTypeface = runCatching {
            ResourcesCompat.getFont(context, R.font.noto_sans_gujarati)
        }.getOrNull() ?: Typeface.DEFAULT

        val pdfDoc = PdfDocument()
        try {
            val pageW = 595 // A4 width @ 72dpi
            val pageH = 842 // A4 height @ 72dpi
            val margin = 36f
            val contentW = (pageW - margin * 2).toInt()

            val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#4B2889")
                textSize = 10f
                typeface = Typeface.create(gujaratiTypeface, Typeface.BOLD)
            }
            val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.DKGRAY
                textSize = 9.5f
                typeface = gujaratiTypeface
            }
            val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#271746")
                textSize = if (layoutMode == LayoutPreservationMode.HIGH_FIDELITY) 14.5f else 15.5f
                typeface = Typeface.create(gujaratiTypeface, Typeface.BOLD)
            }
            val subheadingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#38245F")
                textSize = 12.5f
                typeface = Typeface.create(gujaratiTypeface, Typeface.BOLD)
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = if (layoutMode == LayoutPreservationMode.HIGH_FIDELITY) 10.5f else 11.5f
                typeface = gujaratiTypeface
            }
            val notePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#5A3D8A")
                textSize = 9.5f
                typeface = gujaratiTypeface
            }
            val borderPaint = Paint().apply {
                color = Color.parseColor("#CFC3E8")
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            val headerFillPaint = Paint().apply {
                color = Color.parseColor("#EFEAFF")
                style = Paint.Style.FILL
            }

            fun startNewPage(label: String): Pair<PdfDocument.Page, Canvas> {
                writtenPages++
                val page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, writtenPages).create())
                val c = page.canvas
                c.drawColor(Color.WHITE)
                c.drawText("${document.title.take(44)}  |  $label", margin, 26f, headerPaint)
                c.drawLine(margin, 32f, pageW - margin, 32f, borderPaint)
                c.drawText("પૃષ્ઠ PDF #$writtenPages • AI Document Translator", margin, pageH - 18f, footerPaint)
                return page to c
            }

            fun drawStaticLayout(canvas: Canvas, text: String, paint: TextPaint, x: Float, y: Float, width: Int): StaticLayout {
                val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(2.5f, 1.12f)
                    .setIncludePad(false)
                    .build()
                canvas.save()
                canvas.translate(x, y)
                layout.draw(canvas)
                canvas.restore()
                return layout
            }

            for (pageEntity in sortedPages) {
                // Optional Original Page first in BOTH_PAGE mode
                if (bothPageMode) {
                    val (origPage, origCanvas) = startNewPage("મૂળ પૃષ્ઠ #${pageEntity.pageNumber} (Original)")
                    var origY = 46f
                    val imgFile = pageEntity.originalImagePath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
                    if (imgFile != null) {
                        val bmp = BitmapFactory.decodeFile(imgFile.absolutePath)
                        if (bmp != null) {
                            val availW = pageW - margin * 2
                            val availH = pageH - 96f
                            val scale = minOf(availW / bmp.width.coerceAtLeast(1), availH / bmp.height.coerceAtLeast(1))
                            val dstW = (bmp.width * scale)
                            val dstH = (bmp.height * scale)
                            val left = (pageW - dstW) / 2f
                            origCanvas.drawBitmap(bmp, null, RectF(left, origY, left + dstW, origY + dstH), null)
                            bmp.recycle()
                            origY += dstH + 8f
                        }
                    } else if (pageEntity.originalText.isNotBlank()) {
                        val l = StaticLayout.Builder.obtain(pageEntity.originalText.take(2800), 0, minOf(pageEntity.originalText.length, 2800), bodyPaint, contentW).build()
                        origCanvas.save()
                        origCanvas.translate(margin, origY)
                        l.draw(origCanvas)
                        origCanvas.restore()
                    }
                    pdfDoc.finishPage(origPage)
                }

                // Translated Gujarati Page (+ automatic continuation pages if long)
                var (transPage, transCanvas) = startNewPage("ગુજરાતી અનુવાદ • પૃષ્ઠ #${pageEntity.pageNumber}")
                var y = 46f
                val maxY = pageH - 40f

                fun ensureRoom(neededHeight: Float): Float {
                    if (y + neededHeight > maxY) {
                        layoutAdjusted = true
                        pdfDoc.finishPage(transPage)
                        val next = startNewPage("ગુજરાતી અનુવાદ (ચાલુ) • પૃષ્ઠ #${pageEntity.pageNumber}")
                        transPage = next.first
                        transCanvas = next.second
                        y = 46f
                    }
                    return y
                }

                val blocks = decodeBlocks(pageEntity.blocksJson)
                val labels = decodeVisualLabels(pageEntity.visualLabelsJson)

                if (blocks.isEmpty()) {
                    val text = pageEntity.translatedText.ifBlank { "[આ પૃષ્ઠ પર અનુવાદિત લખાણ ઉપલબ્ધ નથી]" }
                    val layout = StaticLayout.Builder.obtain(text, 0, text.length, bodyPaint, contentW)
                        .setLineSpacing(2.5f, 1.15f)
                        .build()
                    for (lineIdx in 0 until layout.lineCount) {
                        val lineH = (layout.getLineBottom(lineIdx) - layout.getLineTop(lineIdx)).toFloat()
                        ensureRoom(lineH + 4f)
                        val start = layout.getLineStart(lineIdx)
                        val end = layout.getLineEnd(lineIdx)
                        val lineStr = text.substring(start, end)
                        transCanvas.drawText(lineStr, margin, y + lineH * 0.85f, bodyPaint)
                        y += lineH + 2f
                    }
                } else {
                    for (block in blocks) {
                        if (block.blockType == "TABLE" && block.rowsTranslated.isNotEmpty()) {
                            val colCount = block.rowsTranslated.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
                            val colW = contentW.toFloat() / colCount
                            block.rowsTranslated.forEachIndexed { rIdx, row ->
                                val cellLayouts = row.map { cell ->
                                    val cText = cell.ifBlank { "-" }
                                    StaticLayout.Builder.obtain(cText, 0, cText.length, bodyPaint, (colW - 10f).toInt().coerceAtLeast(30)).build()
                                }
                                val rowH = (cellLayouts.maxOfOrNull { it.height } ?: 16) + 12f
                                ensureRoom(rowH)
                                if (rIdx == 0) {
                                    transCanvas.drawRect(margin, y, margin + contentW, y + rowH, headerFillPaint)
                                }
                                cellLayouts.forEachIndexed { cIdx, cl ->
                                    val cx = margin + cIdx * colW
                                    transCanvas.drawRect(cx, y, cx + colW, y + rowH, borderPaint)
                                    transCanvas.save()
                                    transCanvas.translate(cx + 5f, y + 6f)
                                    cl.draw(transCanvas)
                                    transCanvas.restore()
                                }
                                y += rowH
                            }
                            y += 8f
                        } else {
                            val txt = block.translatedText.ifBlank { block.originalText }
                            if (txt.isBlank()) continue
                            val paint = when (block.blockType) {
                                "HEADING" -> headingPaint
                                "SUBHEADING" -> subheadingPaint
                                "FOOTNOTE", "HEADER_FOOTER", "CAPTION" -> notePaint
                                else -> bodyPaint
                            }
                            val renderedText = if (block.blockType == "BULLET" && !txt.startsWith("•")) "• $txt" else txt
                            val measured = StaticLayout.Builder.obtain(renderedText, 0, renderedText.length, paint, contentW)
                                .setLineSpacing(2.5f, 1.14f)
                                .build()
                            if (y + measured.height <= maxY) {
                                drawStaticLayout(transCanvas, renderedText, paint, margin, y, contentW)
                                y += measured.height + if (block.blockType == "HEADING") 10f else 7f
                            } else {
                                // Split line-by-line cleanly across overflow pages without clipping
                                layoutAdjusted = true
                                for (lineIdx in 0 until measured.lineCount) {
                                    val lineH = (measured.getLineBottom(lineIdx) - measured.getLineTop(lineIdx)).toFloat()
                                    ensureRoom(lineH + 4f)
                                    val start = measured.getLineStart(lineIdx)
                                    val end = measured.getLineEnd(lineIdx)
                                    transCanvas.drawText(renderedText.substring(start, end), margin, y + lineH * 0.85f, paint)
                                    y += lineH + 2f
                                }
                                y += 6f
                            }
                        }
                    }
                }

                // Visual Labels (Maps / Charts / Diagrams non-destructive callouts)
                if (labels.isNotEmpty()) {
                    ensureRoom(48f)
                    y += 4f
                    val boxTop = y
                    val titleL = drawStaticLayout(transCanvas, "ચિત્ર / નકશા / ડાયાગ્રામ લેબલ્સ (ગુજરાતી):", subheadingPaint, margin + 8f, y + 6f, contentW - 16)
                    y += titleL.height + 10f
                    labels.forEach { lbl ->
                        val line = "• ${lbl.translatedLabel}" + if (lbl.originalLabel.isNotBlank()) " (${lbl.originalLabel})" else ""
                        val lLayout = StaticLayout.Builder.obtain(line, 0, line.length, notePaint, contentW - 20).build()
                        ensureRoom(lLayout.height + 6f)
                        drawStaticLayout(transCanvas, line, notePaint, margin + 10f, y, contentW - 20)
                        y += lLayout.height + 4f
                    }
                    if (y > boxTop) {
                        transCanvas.drawRoundRect(RectF(margin, boxTop, margin + contentW, y + 4f), 8f, 8f, borderPaint)
                        y += 10f
                    }
                }

                pdfDoc.finishPage(transPage)
            }

            FileOutputStream(outFile).use { fos -> pdfDoc.writeTo(fos) }
            return PdfExportResult(outFile, layoutAdjusted, writtenPages)
        } catch (_: Throwable) {
            // Headless/Robolectric fallback embedding the real Noto Sans Gujarati TTF font via PDFBox
            return exportWithPdfBoxTrueTypeFont(context, outFile, document, sortedPages, layoutMode, bothPageMode)
        } finally {
            runCatching { pdfDoc.close() }
        }
    }

    private fun exportWithPdfBoxTrueTypeFont(
        context: Context,
        outFile: File,
        document: TranslatedDocumentEntity,
        pages: List<TranslatedPageEntity>,
        layoutMode: LayoutPreservationMode,
        bothPageMode: Boolean
    ): PdfExportResult {
        var layoutAdjusted = false
        var writtenPages = 0

        PDDocument().use { pdf ->
            val font = runCatching {
                context.resources.openRawResource(R.font.noto_sans_gujarati).use { stream ->
                    PDType0Font.load(pdf, stream)
                }
            }.getOrNull() ?: PDType1Font.HELVETICA

            fun filterEncodable(text: String): String {
                val sb = StringBuilder(text.length)
                for (ch in text) {
                    if (ch == '\r') continue
                    if (ch == '\n' || ch == '\t') {
                        sb.append(' ')
                        continue
                    }
                    if (font is PDType0Font) {
                        val ok = runCatching { font.encode(ch.toString()); true }.getOrDefault(false)
                        if (ok) sb.append(ch)
                    } else if (ch.code in 32..126) {
                        sb.append(ch)
                    }
                }
                return sb.toString().trim()
            }

            fun wrapWords(text: String, maxCharsPerLine: Int): List<String> {
                val safe = filterEncodable(text)
                if (safe.isBlank()) return emptyList()
                val out = mutableListOf<String>()
                var current = StringBuilder()
                safe.split(" ").forEach { word ->
                    if (current.length + word.length + 1 > maxCharsPerLine) {
                        if (current.isNotEmpty()) {
                            out.add(current.toString())
                            current = StringBuilder(word)
                        } else {
                            out.add(word.take(maxCharsPerLine))
                        }
                    } else {
                        if (current.isNotEmpty()) current.append(' ')
                        current.append(word)
                    }
                }
                if (current.isNotEmpty()) out.add(current.toString())
                return out
            }

            pages.forEach { pageEntity ->
                if (bothPageMode) {
                    val origPdPage = PDPage(PDRectangle.A4)
                    pdf.addPage(origPdPage)
                    writtenPages++
                    PDPageContentStream(pdf, origPdPage).use { cs ->
                        cs.beginText()
                        cs.setFont(font, 11f)
                        cs.newLineAtOffset(40f, 790f)
                        cs.showText(filterEncodable("${document.title} - Original Page ${pageEntity.pageNumber}"))
                        var yOffset = 760f
                        wrapWords(pageEntity.originalText, 78).take(40).forEach { line ->
                            cs.newLineAtOffset(0f, -16f)
                            yOffset -= 16f
                            if (yOffset > 45f) cs.showText(line)
                        }
                        cs.endText()
                    }
                }

                var currentPdPage = PDPage(PDRectangle.A4)
                pdf.addPage(currentPdPage)
                writtenPages++
                var cs = PDPageContentStream(pdf, currentPdPage)
                var y = 790f
                cs.beginText()
                cs.setFont(font, if (layoutMode == LayoutPreservationMode.HIGH_FIDELITY) 11f else 11.5f)
                cs.newLineAtOffset(40f, y)
                cs.showText(filterEncodable("${document.title} - ગુજરાતી અનુવાદ (Page ${pageEntity.pageNumber})"))
                y -= 24f
                cs.newLineAtOffset(0f, -24f)

                val blocks = decodeBlocks(pageEntity.blocksJson)
                val labels = decodeVisualLabels(pageEntity.visualLabelsJson)
                val contentText = buildString {
                    if (blocks.isNotEmpty()) {
                        blocks.forEach { b ->
                            if (b.blockType == "TABLE" && b.rowsTranslated.isNotEmpty()) {
                                b.rowsTranslated.forEach { row ->
                                    appendLine("| " + row.joinToString(" | ") + " |")
                                }
                                appendLine()
                            } else {
                                val t = b.translatedText.ifBlank { b.originalText }
                                if (t.isNotBlank()) {
                                    if (b.blockType == "BULLET" && !t.startsWith("•")) appendLine("• $t")
                                    else appendLine(t)
                                    appendLine()
                                }
                            }
                        }
                    } else {
                        appendLine(pageEntity.translatedText.ifBlank { "[અનુવાદિત લખાણ ઉપલબ્ધ નથી]" })
                    }
                    if (labels.isNotEmpty()) {
                        appendLine()
                        appendLine("ચિત્ર / નકશા / ડાયાગ્રામ લેબલ્સ (ગુજરાતી):")
                        labels.forEach { appendLine("• ${it.translatedLabel} (${it.originalLabel})") }
                    }
                }

                val lines = contentText.lines().flatMap { wrapWords(it, 74) }
                lines.forEach { line ->
                    if (y < 52f) {
                        layoutAdjusted = true
                        cs.endText()
                        cs.close()
                        currentPdPage = PDPage(PDRectangle.A4)
                        pdf.addPage(currentPdPage)
                        writtenPages++
                        cs = PDPageContentStream(pdf, currentPdPage)
                        y = 790f
                        cs.beginText()
                        cs.setFont(font, 11f)
                        cs.newLineAtOffset(40f, y)
                    } else {
                        cs.newLineAtOffset(0f, -16f)
                    }
                    cs.showText(line)
                    y -= 16f
                }
                cs.endText()
                cs.close()
            }

            if (writtenPages == 0) {
                pdf.addPage(PDPage(PDRectangle.A4))
                writtenPages = 1
            }
            pdf.save(outFile)
        }

        return PdfExportResult(outFile, layoutAdjusted, writtenPages)
    }

    fun exportGujaratiTextFile(
        context: Context,
        document: TranslatedDocumentEntity,
        pages: List<TranslatedPageEntity>
    ): File {
        val safeName = document.title.replace(Regex("[^A-Za-z0-9_-]"), "_").take(26).ifBlank { "translated" }
        val outFile = File(DocumentTranslatorEngine.outputsDir(context), "${safeName}_gujarati_${System.currentTimeMillis()}.txt")
        val content = buildGujaratiPlainText(document, pages)
        outFile.writeText(content, Charsets.UTF_8)
        return outFile
    }

    fun exportBilingualTextFile(
        context: Context,
        document: TranslatedDocumentEntity,
        pages: List<TranslatedPageEntity>
    ): File {
        val safeName = document.title.replace(Regex("[^A-Za-z0-9_-]"), "_").take(26).ifBlank { "bilingual" }
        val outFile = File(DocumentTranslatorEngine.outputsDir(context), "${safeName}_bilingual_${System.currentTimeMillis()}.txt")
        val content = buildBilingualPlainText(document, pages)
        outFile.writeText(content, Charsets.UTF_8)
        return outFile
    }

    fun buildGujaratiPlainText(
        document: TranslatedDocumentEntity,
        pages: List<TranslatedPageEntity>
    ): String = buildString {
        appendLine("==========================================")
        appendLine("${document.title} — ગુજરાતી અનુવાદ")
        appendLine("વિષય: ${document.subjectCategory} • ફાઇલ: ${document.sourceFileName}")
        appendLine("==========================================")
        appendLine()
        pages.sortedBy { it.pageNumber }.forEach { p ->
            appendLine("--- પૃષ્ઠ ${p.pageNumber} (${p.qualityStatus}) ---")
            appendLine(p.translatedText.trim())
            val labels = decodeVisualLabels(p.visualLabelsJson)
            if (labels.isNotEmpty()) {
                appendLine()
                appendLine("[નકશા / ચિત્ર લેબલ્સ]")
                labels.forEach { appendLine("• ${it.translatedLabel} (${it.originalLabel})") }
            }
            if (p.personalNote.isNotBlank()) {
                appendLine()
                appendLine("[વ્યક્તિગત નોંધ]: ${p.personalNote}")
            }
            appendLine()
        }
    }

    fun buildBilingualPlainText(
        document: TranslatedDocumentEntity,
        pages: List<TranslatedPageEntity>
    ): String = buildString {
        appendLine("==========================================")
        appendLine("${document.title} — દ્વિભાષી (Original + Gujarati)")
        appendLine("==========================================")
        appendLine()
        pages.sortedBy { it.pageNumber }.forEach { p ->
            appendLine("=== પૃષ્ઠ ${p.pageNumber} ===")
            appendLine("[મૂળ લખાણ (Original)]")
            appendLine(p.originalText.trim())
            appendLine()
            appendLine("[ગુજરાતી અનુવાદ (Translated)]")
            appendLine(p.translatedText.trim())
            appendLine()
        }
    }

    /**
     * Verifies a generated PDF file opens cleanly with PDFBox, contains embedded/registered fonts,
     * and exposes selectable/searchable Unicode text.
     */
    fun verifyPdfTextAndFonts(file: File): Pair<Boolean, String> {
        if (!file.exists() || file.length() == 0L) return false to ""
        return runCatching {
            PDDocument.load(file).use { doc ->
                val extractor = PDFTextStripper()
                val text = extractor.getText(doc).orEmpty().trim()
                val hasFont = (0 until doc.numberOfPages).any { idx ->
                    val fonts = doc.getPage(idx).resources?.fontNames?.toList().orEmpty()
                    fonts.isNotEmpty()
                }
                (text.isNotBlank() && hasFont) to text
            }
        }.getOrDefault(false to "")
    }

    fun buildShareIntent(context: Context, file: File, mimeType: String, title: String): Intent {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
