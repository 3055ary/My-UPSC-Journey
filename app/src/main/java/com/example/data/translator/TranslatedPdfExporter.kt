package com.example.data.translator

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.mains.MainsAnnotatedSheetRenderer
import java.io.File
import java.io.OutputStream

object TranslatedPdfExporter {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN_X = 36f
    private const val TOP_MARGIN = 24f
    private const val BOTTOM_MARGIN = 28f
    private const val CONTENT_W = (PAGE_W - MARGIN_X * 2).toInt()
    private const val PDF_DIR_NAME = "translated_pdfs"

    fun buildSafeFileName(title: String, targetCode: String, includeBilingual: Boolean): String {
        val base = title
            .replace(Regex("[^A-Za-z0-9_\\- ]"), "_")
            .trim()
            .replace(Regex("\\s+"), "_")
            .take(48)
            .ifBlank { "Translated_Doc" }
        val mode = if (includeBilingual) "Bilingual" else "Translated"
        return "${base}_${targetCode}_${mode}.pdf"
    }

    /**
     * Generates a clean, script-aware A4 PDF inside `filesDir/translated_pdfs/` so it can be
     * opened or shared immediately after translation completes — and reopened anytime from History.
     */
    fun exportTranslatedPdfToFile(
        context: Context,
        record: DocumentTranslationRecord,
        includeBilingual: Boolean = false,
        targetFile: File? = null
    ): Result<File> = runCatching {
        val dir = File(context.filesDir, PDF_DIR_NAME).apply { mkdirs() }
        val modeTag = if (includeBilingual) "bilingual" else "translated"
        val outFile = targetFile ?: File(
            dir,
            "${record.id}_${modeTag}.pdf"
        )
        outFile.outputStream().use { out ->
            renderPdfToStream(context, record, includeBilingual, out)
        }
        outFile
    }

    fun exportTranslatedPdf(
        context: Context,
        record: DocumentTranslationRecord,
        outputUri: Uri,
        includeBilingual: Boolean
    ): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(outputUri)?.use { out ->
            renderPdfToStream(context, record, includeBilingual, out)
        } ?: error("PDF ફાઇલ લખવા માટે આઉટપુટ સ્ટ્રીમ ખોલી શકાઈ નહીં.")
    }

    fun buildShareableUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun openPdfFile(context: Context, file: File): Result<Unit> = runCatching {
        require(file.exists() && file.length() > 0L) { "PDF ફાઇલ મળી નથી." }
        val uri = buildShareableUri(context, file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        // This utility can be called with the Application context from the ViewModel.
        // The NEW_TASK flag on the inner ACTION_VIEW intent is not reliably propagated to
        // Android's chooser, so it must also be set on the chooser itself.
        val chooser = Intent.createChooser(intent, "PDF ખોલો").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }

    fun sharePdfFile(context: Context, file: File, title: String): Result<Unit> = runCatching {
        require(file.exists() && file.length() > 0L) { "PDF ફાઇલ મળી નથી." }
        val uri = buildShareableUri(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, "$title — My UPSC Journey Translator PDF")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "PDF શેર કરો").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    /** Strips markdown headings/bold markers cleanly for PDF rendering. */
    fun cleanMarkdownForPdf(raw: String): String {
        val lines = raw.replace("\r\n", "\n").lines()
        val output = mutableListOf<String>()
        var index = 0
        while (index < lines.size) {
            val line = lines[index]
            val next = lines.getOrNull(index + 1).orEmpty()
            val isTableHeader = line.trim().startsWith("|") && next.trim().startsWith("|") &&
                next.contains(Regex("-{3,}"))
            if (isTableHeader) {
                val headers = splitMarkdownTableRow(line)
                index += 2 // skip header and markdown separator row
                while (index < lines.size && lines[index].trim().startsWith("|")) {
                    val cells = splitMarkdownTableRow(lines[index])
                    if (cells.isNotEmpty() && cells.any(String::isNotBlank)) {
                        val fields = cells.mapIndexedNotNull { cellIndex, value ->
                            value.trim().takeIf(String::isNotBlank)?.let { cell ->
                                if (cellIndex == 0) "• $cell" else {
                                    val label = headers.getOrNull(cellIndex).orEmpty().trim()
                                    if (label.isBlank()) cell else "$label: $cell"
                                }
                            }
                        }
                        output += fields.joinToString("  |  ")
                    }
                    index++
                }
                continue
            }

            val trimmed = line.trimStart()
            val cleaned = when {
                trimmed.startsWith("#### ") -> trimmed.removePrefix("#### ")
                trimmed.startsWith("### ") -> trimmed.removePrefix("### ")
                trimmed.startsWith("## ") -> trimmed.removePrefix("## ")
                trimmed.startsWith("# ") -> trimmed.removePrefix("# ")
                trimmed.startsWith("- ") -> "• " + trimmed.removePrefix("- ")
                trimmed.startsWith("* ") -> "• " + trimmed.removePrefix("* ")
                else -> line
            }
                .replace("**", "")
                .replace("`", "")
                .replace(Regex("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)"), "$1")
            output += cleaned
            index++
        }
        return output.joinToString("\n")
    }

    private fun splitMarkdownTableRow(row: String): List<String> =
        row.trim().removePrefix("|").removeSuffix("|").split('|').map(String::trim)

    private fun renderPdfToStream(
        context: Context,
        record: DocumentTranslationRecord,
        includeBilingual: Boolean,
        outputStream: OutputStream
    ) {
        val doc = PdfDocument()
        try {
            val langSample = record.pages.joinToString(" ") { it.translatedText.take(200) }
            val sourceSample = record.pages.joinToString(" ") { it.sourceText.take(200) }
            val bodyTf = MainsAnnotatedSheetRenderer.resolveTypeface(
                context = context,
                textSample = langSample,
                languageCode = record.targetLanguage
            )
            val sourceTf = MainsAnnotatedSheetRenderer.resolveTypeface(
                context = context,
                textSample = sourceSample,
                languageCode = record.sourceLanguage
            )
            val headerTf = Typeface.create(bodyTf, Typeface.BOLD)

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                strokeWidth = 1f
            }
            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 8.8f
                typeface = bodyTf
            }
            val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F766E")
                textSize = 9.5f
                typeface = headerTf
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 9.0f
                typeface = bodyTf
            }
            val warnPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#92400E")
                textSize = 9.4f
                typeface = bodyTf
            }
            val srcPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 9.0f
                typeface = sourceTf
            }
            val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 7.8f
                typeface = Typeface.DEFAULT
            }

            var pageIdx = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageIdx).create())
            var canvas = page.canvas
            var y = TOP_MARGIN

            fun finishCurrentPage() {
                canvas.drawText(
                    "My UPSC Journey • AI Study Translator (${record.sourceLanguage} → ${record.targetLanguage})",
                    MARGIN_X,
                    PAGE_H - 18f,
                    footerPaint
                )
                val pStr = "Page $pageIdx"
                val pw = footerPaint.measureText(pStr)
                canvas.drawText(pStr, PAGE_W - MARGIN_X - pw, PAGE_H - 18f, footerPaint)
                doc.finishPage(page)
            }

            fun newPage() {
                finishCurrentPage()
                pageIdx++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageIdx).create())
                canvas = page.canvas
                y = TOP_MARGIN
            }

            fun drawStaticLayout(text: String, paint: TextPaint, width: Int = CONTENT_W, indentX: Float = 0f, extraLineSpacing: Float = 1.28f) {
                if (text.isBlank()) return
                val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, extraLineSpacing)
                    .build()

                var startLine = 0
                while (startLine < layout.lineCount) {
                    if (y + 24f > PAGE_H - BOTTOM_MARGIN) newPage()
                    val availableH = (PAGE_H - BOTTOM_MARGIN - y).coerceAtLeast(24f)
                    var endLine = startLine
                    var blockH = 0f
                    while (endLine < layout.lineCount) {
                        val lh = (layout.getLineBottom(endLine) - layout.getLineTop(endLine)).toFloat()
                        if (endLine > startLine && blockH + lh > availableH) break
                        blockH += lh
                        endLine++
                    }
                    val startChar = layout.getLineStart(startLine)
                    val endChar = layout.getLineEnd(endLine - 1)
                    val subText = text.substring(startChar, endChar)
                    val subLayout = StaticLayout.Builder.obtain(subText, 0, subText.length, paint, width)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(0f, extraLineSpacing)
                        .build()
                    canvas.save()
                    canvas.translate(MARGIN_X + indentX, y)
                    subLayout.draw(canvas)
                    canvas.restore()
                    y += subLayout.height + 4f
                    startLine = endLine
                }
            }

            fun drawMarkdownTable(headers: List<String>, rows: List<List<String>>) {
                if (headers.size < 2) return
                val columnCount = headers.size
                val fractions = when (columnCount) {
                    2 -> listOf(0.30f, 0.70f)
                    3 -> listOf(0.22f, 0.25f, 0.53f)
                    else -> List(columnCount) { 1f / columnCount }
                }
                val columnWidths = fractions.map { CONTENT_W * it }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#D6C3A4")
                    style = Paint.Style.STROKE
                    strokeWidth = 0.7f
                }
                val fill = Paint(Paint.ANTI_ALIAS_FLAG)
                var rowIndex = 0

                fun drawRow(cells: List<String>, isHeader: Boolean, mayBreak: Boolean = true) {
                    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (isHeader) Color.WHITE else Color.parseColor("#1E293B")
                        textSize = if (isHeader) 8.5f else 8.4f
                        typeface = if (isHeader) headerTf else bodyTf
                    }
                    val layouts = headers.indices.map { column ->
                        val text = cells.getOrNull(column).orEmpty()
                        StaticLayout.Builder.obtain(text, 0, text.length, paint, (columnWidths[column] - 10f).toInt().coerceAtLeast(40))
                            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setLineSpacing(0f, 1.08f)
                            .build()
                    }
                    val rowHeight = maxOf(24f, (layouts.maxOfOrNull { it.height } ?: 0).toFloat() + 10f)
                    if (mayBreak && y + rowHeight > PAGE_H - BOTTOM_MARGIN) {
                        newPage()
                        if (!isHeader) drawRow(headers, isHeader = true, mayBreak = false)
                    }
                    var x = MARGIN_X
                    layouts.forEachIndexed { column, layout ->
                        fill.color = when {
                            isHeader -> Color.parseColor("#9A3F0C")
                            rowIndex % 2 == 0 -> Color.parseColor("#FFF9F0")
                            else -> Color.WHITE
                        }
                        val rect = RectF(x, y, x + columnWidths[column], y + rowHeight)
                        canvas.drawRect(rect, fill)
                        canvas.drawRect(rect, border)
                        canvas.save()
                        canvas.translate(x + 5f, y + 5f)
                        layout.draw(canvas)
                        canvas.restore()
                        x += columnWidths[column]
                    }
                    y += rowHeight
                    if (!isHeader) rowIndex++
                }

                drawRow(headers, isHeader = true)
                rows.forEach { drawRow(it, isHeader = false) }
                y += 5f
            }

            fun drawStructuredBody(raw: String) {
                val lines = raw.replace("\r\n", "\n").lines()
                val prose = mutableListOf<String>()
                fun flushProse() {
                    if (prose.isNotEmpty()) {
                        drawStaticLayout(cleanMarkdownForPdf(prose.joinToString("\n")), bodyPaint, extraLineSpacing = 1.16f)
                        prose.clear()
                    }
                }
                var lineIndex = 0
                while (lineIndex < lines.size) {
                    val current = lines[lineIndex]
                    val next = lines.getOrNull(lineIndex + 1).orEmpty()
                    val isTable = current.trim().startsWith("|") && next.trim().startsWith("|") && next.contains(Regex("-{3,}"))
                    if (!isTable) {
                        prose += current
                        lineIndex++
                        continue
                    }
                    flushProse()
                    val headers = splitMarkdownTableRow(current)
                    lineIndex += 2
                    val rows = mutableListOf<List<String>>()
                    while (lineIndex < lines.size && lines[lineIndex].trim().startsWith("|")) {
                        rows += splitMarkdownTableRow(lines[lineIndex])
                        lineIndex++
                    }
                    drawMarkdownTable(headers, rows)
                }
                flushProse()
            }

            // Warning note if some pages failed
            if (record.failedPages.isNotEmpty()) {
                val warnMsg = "નોંધ: પૃષ્ઠ ${record.failedPages.joinToString(", ")} નો અનુવાદ અસ્થાયી ભૂલને કારણે બાકી રહ્યો છે."
                val wl = StaticLayout.Builder.obtain(warnMsg, 0, warnMsg.length, warnPaint, CONTENT_W - 20).build()
                bgPaint.color = Color.parseColor("#FEF3C7")
                canvas.drawRoundRect(RectF(MARGIN_X, y, PAGE_W - MARGIN_X, y + wl.height + 14f), 6f, 6f, bgPaint)
                canvas.save()
                canvas.translate(MARGIN_X + 10f, y + 7f)
                wl.draw(canvas)
                canvas.restore()
                y += wl.height + 24f
            }

            // Translated Pages
            record.pages.forEachIndexed { idx, block ->
                // Keep each source PDF page together as a section instead of flowing the next
                // source page into the remaining space. This mirrors the original study-note layout.
                if (idx > 0) newPage()
                if (y + 54f > PAGE_H - BOTTOM_MARGIN) newPage()
                val printedPage = block.sourceText.lineSequence()
                    .map(String::trim)
                    .firstOrNull { it.matches(Regex("\\d{1,3}")) }
                val pageNumber = printedPage ?: block.pageNumber.toString()
                val label = if (record.sourceType == "TEXT") "ભાગ $pageNumber" else "પૃષ્ઠ $pageNumber"
                canvas.drawText(label, MARGIN_X, y + 11f, sectionPaint)
                y += 17f
                canvas.drawLine(MARGIN_X, y, PAGE_W - MARGIN_X, y, linePaint)
                y += 9f

                if (includeBilingual && block.sourceText.isNotBlank()) {
                    val srcHdr = "મૂળ ટેક્સ્ટ (${record.sourceLanguage}):"
                    canvas.drawText(srcHdr, MARGIN_X + 4f, y + 9f, metaPaint)
                    y += 14f
                    val srcClean = cleanMarkdownForPdf(block.sourceText)
                    drawStaticLayout(srcClean, srcPaint, width = CONTENT_W - 14, indentX = 10f, extraLineSpacing = 1.22f)
                    y += 5f
                    val trHdr = "અનુવાદ (${record.targetLanguage}):"
                    canvas.drawText(trHdr, MARGIN_X + 4f, y + 9f, metaPaint)
                    y += 14f
                }

                val isWarnBlock = block.translatedText.trimStart().startsWith("[⚠️")
                val cleanedBody = cleanMarkdownForPdf(block.translatedText)
                if (isWarnBlock) {
                    val wl = StaticLayout.Builder.obtain(cleanedBody, 0, cleanedBody.length, warnPaint, CONTENT_W - 20).build()
                    if (y + wl.height + 16f > PAGE_H - BOTTOM_MARGIN) newPage()
                    bgPaint.color = Color.parseColor("#FEF3C7")
                    canvas.drawRoundRect(RectF(MARGIN_X, y, PAGE_W - MARGIN_X, y + wl.height + 14f), 6f, 6f, bgPaint)
                    canvas.save()
                    canvas.translate(MARGIN_X + 10f, y + 7f)
                    wl.draw(canvas)
                    canvas.restore()
                    y += wl.height + 20f
                } else {
                    drawStructuredBody(block.translatedText)
                }

                // Preserve a prominent map/diagram from the source page instead of replacing it
                // with OCR-generated label bullets. Captions stay in the translated text above.
                val figurePath = record.pageVisualPaths[block.pageNumber]
                if (!figurePath.isNullOrBlank()) {
                    val figure = BitmapFactory.decodeFile(figurePath)
                    if (figure != null) {
                        try {
                            val scale = minOf(
                                CONTENT_W.toFloat() / figure.width,
                                350f / figure.height
                            )
                            val drawW = figure.width * scale
                            val drawH = figure.height * scale
                            if (y + drawH > PAGE_H - BOTTOM_MARGIN) newPage()
                            val left = MARGIN_X + (CONTENT_W - drawW) / 2f
                            canvas.drawBitmap(
                                figure,
                                null,
                                RectF(left, y, left + drawW, y + drawH),
                                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                            )
                            y += drawH + 10f
                        } finally {
                            figure.recycle()
                        }
                    }
                }
            }

            // Keep the glossary in the bilingual/reference export, not in a clean translated
            // PDF. The standalone Gujarati copy should remain close to the source document length.
            if (includeBilingual && record.glossary.isNotEmpty()) {
                y += 16f
                if (y + 60f > PAGE_H - BOTTOM_MARGIN) newPage()
                canvas.drawText("મહત્વપૂર્ણ શબ્દાવલિ (Key UPSC Terms Glossary)", MARGIN_X, y + 12f, sectionPaint)
                y += 19f
                canvas.drawLine(MARGIN_X, y, PAGE_W - MARGIN_X, y, linePaint)
                y += 9f
                record.glossary.forEach { item ->
                    val note = if (item.contextNote.isNotBlank()) " — ${item.contextNote}" else ""
                    drawStaticLayout("• ${item.term}  →  ${item.translation}$note", bodyPaint, extraLineSpacing = 1.24f)
                    y += 2f
                }
            }

            finishCurrentPage()
            doc.writeTo(outputStream)
        } finally {
            doc.close()
        }
    }
}
