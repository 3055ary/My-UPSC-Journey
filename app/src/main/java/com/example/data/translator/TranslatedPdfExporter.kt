package com.example.data.translator

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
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
import kotlin.math.max
import kotlin.math.min

object TranslatedPdfExporter {

    private const val DEFAULT_PAGE_W = 595
    private const val DEFAULT_PAGE_H = 842
    private const val PDF_DIR_NAME = "translated_pdfs"
    private const val SIDE_MARGIN = 42f
    private const val TOP_MARGIN = 30f
    private const val BOTTOM_MARGIN = 60f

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

    /** Generates a selectable-text PDF inside filesDir/translated_pdfs/. */
    fun exportTranslatedPdfToFile(
        context: Context,
        record: DocumentTranslationRecord,
        includeBilingual: Boolean = false,
        targetFile: File? = null,
        validateOutput: Boolean = true
    ): Result<File> = runCatching {
        val dir = File(context.filesDir, PDF_DIR_NAME).apply { mkdirs() }
        val modeTag = if (includeBilingual) "bilingual" else "translated"
        val outFile = targetFile ?: File(dir, "${record.id}_${modeTag}.pdf")
        outFile.outputStream().use { out ->
            renderPdfToStream(context, record, includeBilingual, out)
        }
        if (validateOutput) {
            val report = TranslatedPdfValidator.validateGeneratedPdf(
                context = context,
                file = outFile,
                record = record,
                requireVisualValidation = true
            )
            if (!report.isValid) {
                runCatching { outFile.delete() }
                error("PDF ચકાસણી નિષ્ફળ: ${report.summary()}")
            }
        }
        outFile
    }

    fun exportTranslatedPdf(
        context: Context,
        record: DocumentTranslationRecord,
        outputUri: Uri,
        includeBilingual: Boolean
    ): Result<Unit> = runCatching {
        val temp = File.createTempFile("translated_export_", ".pdf", context.cacheDir)
        try {
            val file = exportTranslatedPdfToFile(
                context = context,
                record = record,
                includeBilingual = includeBilingual,
                targetFile = temp,
                validateOutput = false
            ).getOrThrow()
            val report = TranslatedPdfValidator.validateGeneratedPdf(
                context = context,
                file = file,
                record = record,
                requireVisualValidation = true
            )
            if (!report.isValid) error("PDF ચકાસણી નિષ્ફળ: ${report.summary()}")
            context.contentResolver.openOutputStream(outputUri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: error("PDF ફાઇલ લખવા માટે આઉટપુટ સ્ટ્રીમ ખોલી શકાઈ નહીં.")
        } finally {
            runCatching { temp.delete() }
        }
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

    /** Strips Markdown/HTML without discarding any textual content. */
    fun cleanMarkdownForPdf(raw: String): String {
        // Keep <br> inside a Markdown row as a cell separator; outside a table it is a line break.
        val tableSafe = raw.replace("\r\n", "\n").replace('\r', '\n').lines().joinToString("\n") { line ->
            if (isTableRowStart(line) && !isTableSeparator(line)) {
                line.replace(Regex("(?i)<br\\s*/?>"), " • ")
            } else line
        }
        val normalized = normalizeHtml(tableSafe)
        val lines = normalized.replace("\r\n", "\n").lines()
        val output = mutableListOf<String>()
        var index = 0
        while (index < lines.size) {
            val line = lines[index]
            val next = lines.getOrNull(index + 1).orEmpty()
            if (isTableHeader(line, next)) {
                val headers = splitMarkdownTableRow(line).map(::cleanTableCell)
                index += 2
                while (index < lines.size && isTableRowStart(lines[index])) {
                    val cells = splitMarkdownTableRow(lines[index]).map(::cleanTableCell)
                    if (cells.any(String::isNotBlank)) {
                        val fields = cells.mapIndexedNotNull { cellIndex, value ->
                            value.trim().takeIf(String::isNotBlank)?.let { cell ->
                                if (cellIndex == 0) "• $cell" else {
                                    val label = headers.getOrNull(cellIndex).orEmpty().trim()
                                    if (label.isBlank()) cell else "$label: $cell"
                                }
                            }
                        }
                        // Keep the labeled fields as prose when this cleaner is used outside
                        // the table renderer; do not leak Markdown pipe syntax into the PDF.
                        output += fields.joinToString("\n")
                    }
                    index++
                }
                continue
            }
            if (isTableSeparator(line) || line.trim().matches(Regex("(-{3,}|\\*{3,}|_{3,})"))) {
                index++
                continue
            }
            output += cleanInlineMarkdown(line, tableCell = false)
            index++
        }
        return output.joinToString("\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private fun normalizeHtml(raw: String): String {
        var value = raw.replace("\r\n", "\n").replace('\r', '\n')
        value = value.replace(Regex("(?s)<!--.*?-->"), "")
        value = value.replace(Regex("(?i)<br\\s*/?>"), "\n")
        value = value.replace(Regex("(?i)</?(?:p|div|section|article|ul|ol|table|thead|tbody|tr)\\s*/?>"), "\n")
        value = value.replace(Regex("(?i)<li\\s*/?>"), "\n- ")
        value = value.replace(Regex("(?i)</(?:li|h[1-6]|p|div|tr|td|th)>"), "\n")
        value = value.replace(Regex("(?i)<(?:b|strong|i|em|u|span|code|small|sub|sup)\\s*/?>"), "")
        value = value.replace(Regex("(?i)</(?:b|strong|i|em|u|span|code|small|sub|sup)>"), "")
        value = decodeHtmlEntities(value)
        // Remove residual HTML-like tags rather than painting a visible tag in the PDF.
        // Decode entities first so an encoded <br> cannot survive as visible markup.
        value = value.replace(Regex("(?i)</?[a-z][a-z0-9]*(?:\\s+[^<>]*)?\\s*/?>"), "")
        return value
    }

    private fun decodeHtmlEntities(raw: String): String =
        raw.replace(Regex("(?i)&(?:#x([0-9a-f]+)|#([0-9]+)|(amp|lt|gt|quot|apos|nbsp));")) { match ->
            val hex = match.groupValues[1]
            val decimal = match.groupValues[2]
            val named = match.groupValues[3].lowercase()
            when {
                hex.isNotEmpty() -> hex.toIntOrNull(16)?.let(::codePointToString).orEmpty()
                decimal.isNotEmpty() -> decimal.toIntOrNull()?.let(::codePointToString).orEmpty()
                named == "amp" -> "&"
                named == "lt" -> "<"
                named == "gt" -> ">"
                named == "quot" -> "\""
                named == "apos" -> "'"
                else -> " "
            }
        }

    private fun codePointToString(codePoint: Int): String =
        if (codePoint in 0..0x10FFFF && codePoint !in 0xD800..0xDFFF) {
            String(Character.toChars(codePoint))
        } else ""


    private fun cleanInlineMarkdown(raw: String, tableCell: Boolean): String {
        var value = normalizeHtml(raw)
        if (tableCell) value = value.replace(Regex("\\n+"), " • ")
        // Keep link/image labels but never paint Markdown destination syntax into the PDF.
        value = value
            .replace(Regex("!\\[([^]]*)]\\([^)]*\\)"), "$1")
            .replace(Regex("\\[([^]]+)]\\([^)]*\\)"), "$1")
            .replace(Regex("\\[([^]]+)]\\[[^]]*]]"), "$1")
            .replace("```", "")
            .replace("`", "")
            .replace(Regex("(?s)\\*\\*(.+?)\\*\\*"), "$1")
            .replace(Regex("(?s)__(.+?)__"), "$1")
            .replace(Regex("(?s)~~(.+?)~~"), "$1")
            .replace(Regex("(?s)(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)"), "$1")
            .replace(Regex("(?s)(?<!\\w)_([^_\\n]+)_(?!\\w)"), "$1")
            // Malformed markers should not become visible either; underscores inside identifiers
            // and single multiplication asterisks are left untouched.
            .replace("**", "")
            .replace("__", "")
            .replace(Regex("\\\\([\\\\`*_\\[\\]{}()#+\\-.!|>])"), "$1")
        value = value.replace(Regex("(•\\s*)[-+*]\\s+"), "$1")
        value = value.replaceFirst(Regex("^(\\s*)#{1,6}\\s+"), "$1")
        value = value.replace(Regex("(?m)^(\\s*)[-+*]\\s+"), "$1• ")
        return value
            .replace(Regex("[\\t\\u00A0]+"), " ")
            .replace(Regex(" *\\n *"), if (tableCell) " • " else "\n")
            .trim()
    }

    private fun cleanTableCell(raw: String): String = cleanInlineMarkdown(raw, tableCell = true)
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun isTableRowStart(line: String): Boolean {
        val trimmed = line.trim()
        return trimmed.startsWith("|") || trimmed.contains(Regex("\\s\\|\\s"))
    }

    private fun isTableSeparator(line: String): Boolean {
        val trimmed = line.trim().removePrefix("|").removeSuffix("|").trim()
        return trimmed.isNotEmpty() && trimmed.split('|').all { cell ->
            cell.trim().matches(Regex(":?-{3,}:?"))
        }
    }

    private fun isTableHeader(line: String, next: String): Boolean =
        isTableRowStart(line) && isTableSeparator(next)

    /** Splits on unescaped pipes; escaped pipes remain literal cell content. */
    internal fun splitMarkdownTableRow(row: String): List<String> {
        val trimmed = row.trim()
        val body = if (trimmed.startsWith("|") && trimmed.endsWith("|") && trimmed.length > 1) {
            trimmed.substring(1, trimmed.length - 1)
        } else {
            trimmed.removePrefix("|").removeSuffix("|")
        }
        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var escaped = false
        var code = false
        for (ch in body) {
            when {
                escaped -> {
                    current.append(if (ch == '|') "|" else "\\$ch")
                    escaped = false
                }
                ch == '\\' -> escaped = true
                ch == '`' -> {
                    code = !code
                    current.append(ch)
                }
                ch == '|' && !code -> {
                    cells += current.toString().trim()
                    current.setLength(0)
                }
                else -> current.append(ch)
            }
        }
        if (escaped) current.append('\\')
        cells += current.toString().trim()
        return cells
    }

    private fun renderPdfToStream(
        context: Context,
        record: DocumentTranslationRecord,
        includeBilingual: Boolean,
        outputStream: OutputStream
    ) {
        require(record.pages.isNotEmpty()) { "PDFમાં કોઈ પૃષ્ઠ/ભાગ નથી." }
        val renderer = FlowRenderer(context, record, includeBilingual)
        try {
            renderer.render(outputStream)
        } finally {
            renderer.close()
        }
    }

    private data class PageGeometry(val width: Int, val height: Int, val rotation: Int = 0)

    /** Android Canvas/StaticLayout flow. It deliberately owns page breaks instead of the caller. */
    private class FlowRenderer(
        private val context: Context,
        private val record: DocumentTranslationRecord,
        private val includeBilingual: Boolean
    ) : AutoCloseable {
        private val doc = PdfDocument()
        private var page: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var pageNumber = 0
        private var geometry = PageGeometry(DEFAULT_PAGE_W, DEFAULT_PAGE_H)
        private var y = TOP_MARGIN
        private var pageHasContent = false
        private var currentBackground: String? = null
        private var currentSourcePage = -1
        val issues = mutableListOf<String>()

        private val langSample = record.pages.joinToString(" ") { it.translatedText.take(300) }
        private val sourceSample = record.pages.joinToString(" ") { it.sourceText.take(300) }
        private val bodyTf = MainsAnnotatedSheetRenderer.resolveTypeface(
            context, langSample, record.targetLanguage
        )
        private val headerTf = MainsAnnotatedSheetRenderer.resolveTypeface(
            context, langSample, record.targetLanguage, bold = true
        )
        private val sourceTf = MainsAnnotatedSheetRenderer.resolveTypeface(
            context, sourceSample, record.sourceLanguage
        )

        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }
        private val metaPaint = textPaint(Color.parseColor("#475569"), 8.8f, bodyTf)
        private val sectionPaint = textPaint(Color.parseColor("#0F766E"), 9.5f, headerTf)
        private val bodyPaint = textPaint(Color.parseColor("#1E293B"), 9.0f, bodyTf)
        private val warnPaint = textPaint(Color.parseColor("#92400E"), 9.4f, bodyTf)
        private val srcPaint = textPaint(Color.parseColor("#475569"), 9.0f, sourceTf)
        private val footerPaint = textPaint(Color.parseColor("#64748B"), 7.8f, Typeface.DEFAULT)
        private val backgroundFooterPaint = textPaint(Color.WHITE, 8.2f, headerTf)
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D6C3A4")
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        private fun textPaint(color: Int, size: Float, typeface: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            this.typeface = typeface
        }

        private fun contentLeft() = SIDE_MARGIN
        private fun contentRight() = geometry.width - SIDE_MARGIN
        private fun contentWidth() = (contentRight() - contentLeft()).toInt().coerceAtLeast(80)
        private fun bottom() = geometry.height - BOTTOM_MARGIN
        private fun fullContentHeight() = (bottom() - TOP_MARGIN).coerceAtLeast(100f)

        fun render(outputStream: OutputStream) {
            record.pages.forEach { block ->
                val cleaned = cleanMarkdownForPdf(block.translatedText)
                val hasBilingualSource = includeBilingual && block.sourceText.isNotBlank()
                val hasVisuals = record.pageVisualAssets.any {
                    it.pageNumber == block.pageNumber && !it.backgroundCandidate && !it.decorative
                } || !record.pageVisualPaths[block.pageNumber].isNullOrBlank()
                // Do not create a page containing only a source label and footer for an empty
                // block. The validator still reports the missing translation in the record.
                if (cleaned.isBlank() && !hasBilingualSource && !hasVisuals) return@forEach

                val blockGeometry = geometryFor(block)
                if (page == null || geometry.width != blockGeometry.width || geometry.height != blockGeometry.height) {
                    startPage(blockGeometry, backgroundFor(block), block.pageNumber)
                } else if (currentSourcePage != block.pageNumber && pageHasContent && y > geometry.height * 0.72f) {
                    // A new source page gets its own paper background when the current page is
                    // nearly full; otherwise it flows inline and avoids a nearly blank page.
                    startPage(blockGeometry, backgroundFor(block), block.pageNumber)
                }
                currentSourcePage = block.pageNumber
                drawPageLabel(block)
                if (hasBilingualSource) {
                    drawTextBlock("મૂળ ટેક્સ્ટ (${record.sourceLanguage}):", metaPaint, spacingAfter = 2f)
                    drawTextBlock(cleanMarkdownForPdf(block.sourceText), srcPaint, indent = 10f, spacingAfter = 7f)
                    drawTextBlock("અનુવાદ (${record.targetLanguage}):", metaPaint, spacingAfter = 2f)
                }
                if (block.translatedText.trimStart().startsWith("[⚠️")) {
                    drawWarning(cleaned)
                } else {
                    drawStructuredBody(block.translatedText)
                }
                drawVisuals(block)
            }

            if (record.failedPages.isNotEmpty()) {
                drawWarning("નોંધ: પૃષ્ઠ ${record.failedPages.joinToString(", ")} નો અનુવાદ અસ્થાયી ભૂલને કારણે બાકી રહ્યો છે.")
            }
            if (includeBilingual && record.glossary.isNotEmpty()) {
                drawTextBlock("મહત્વપૂર્ણ શબ્દાવલિ (Key UPSC Terms Glossary)", sectionPaint, spacingAfter = 5f)
                record.glossary.forEach { item ->
                    val note = if (item.contextNote.isNotBlank()) " — ${item.contextNote}" else ""
                    drawTextBlock("• ${item.term}  →  ${item.translation}$note", bodyPaint, spacingAfter = 2f)
                }
            }
            if (issues.isNotEmpty()) {
                drawWarning("PDF ચકાસણી નોંધ: ${issues.joinToString("; ")}")
            }
            finishPage()
            doc.writeTo(outputStream)
        }

        private fun geometryFor(block: TranslatedPageBlock): PageGeometry {
            if (block.sourceWidth <= 0f || block.sourceHeight <= 0f) {
                return PageGeometry(DEFAULT_PAGE_W, DEFAULT_PAGE_H)
            }
            val rotated = block.sourceRotation % 180 != 0
            val width = if (rotated) block.sourceHeight else block.sourceWidth
            val height = if (rotated) block.sourceWidth else block.sourceHeight
            return PageGeometry(width.roundToInt().coerceIn(200, 3000), height.roundToInt().coerceIn(200, 3000), block.sourceRotation)
        }

        private fun Float.roundToInt() = kotlin.math.round(this).toInt()

        private fun backgroundFor(block: TranslatedPageBlock): String? =
            record.pageVisualAssets.firstOrNull {
                it.pageNumber == block.pageNumber && it.backgroundCandidate && !it.decorative
            }?.path

        private fun startPage(newGeometry: PageGeometry, background: String?, sourcePage: Int) {
            finishPage()
            geometry = newGeometry
            pageNumber++
            currentBackground = background
            currentSourcePage = sourcePage
            val newPage = doc.startPage(
                PdfDocument.PageInfo.Builder(geometry.width, geometry.height, pageNumber).create()
            )
            page = newPage
            canvas = newPage.canvas
            newPage.canvas.drawColor(Color.WHITE)
            background?.let { path -> drawBackground(path) }
            y = TOP_MARGIN
            pageHasContent = false
        }

        private fun drawBackground(path: String) {
            val bitmap = runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
            if (bitmap == null) {
                issues += "Background image could not be decoded: ${File(path).name}"
                return
            }
            try {
                canvas?.drawBitmap(bitmap, null, RectF(0f, 0f, geometry.width.toFloat(), geometry.height.toFloat()), null)
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }

        private fun finishPage() {
            val current = page ?: return
            val c = canvas ?: return
            if (currentBackground != null) {
                val printed = record.pages.firstOrNull { it.pageNumber == currentSourcePage }?.printedPageNumber
                    ?.ifBlank { null } ?: currentSourcePage.takeIf { it > 0 }?.toString().orEmpty()
                if (printed.isNotEmpty()) {
                    val text = printed
                    val width = backgroundFooterPaint.measureText(text)
                    c.drawText(text, (geometry.width - width) / 2f, geometry.height - 17f, backgroundFooterPaint)
                }
            } else {
                c.drawText(
                    "My UPSC Journey • AI Study Translator (${record.sourceLanguage} → ${record.targetLanguage})",
                    contentLeft(), geometry.height - 18f, footerPaint
                )
                val pStr = "Page $pageNumber"
                val pw = footerPaint.measureText(pStr)
                c.drawText(pStr, contentRight() - pw, geometry.height - 18f, footerPaint)
            }
            doc.finishPage(current)
            page = null
            canvas = null
            pageHasContent = false
        }

        private fun ensureSpace(height: Float, newBackground: String? = currentBackground) {
            if (page == null) {
                startPage(geometry, newBackground, currentSourcePage)
            } else if (y + height > bottom() && pageHasContent) {
                startPage(geometry, newBackground, currentSourcePage)
            }
        }

        private fun markContent() {
            pageHasContent = true
        }

        private fun drawPageLabel(block: TranslatedPageBlock) {
            val printedPage = block.printedPageNumber.ifBlank { block.pageNumber.toString() }
            val label = if (record.sourceType == "TEXT") "ભાગ $printedPage" else "પૃષ્ઠ $printedPage"
            ensureSpace(52f)
            if (pageHasContent) {
                y += 8f
                canvas?.drawLine(contentLeft(), y, contentRight(), y, linePaint)
                y += 7f
            }
            canvas?.drawText(label, contentLeft(), y + 10f, sectionPaint)
            y += 17f
            canvas?.drawLine(contentLeft(), y, contentRight(), y, linePaint)
            y += 8f
            markContent()
        }

        private fun drawWarning(text: String) {
            val clean = cleanMarkdownForPdf(text)
            val layout = makeLayout(clean, warnPaint, contentWidth() - 20)
            val height = layout.height + 14f
            if (height > fullContentHeight()) {
                drawTextBlock(clean, warnPaint, spacingAfter = 6f)
                return
            }
            ensureSpace(height + 6f)
            if (y + height > bottom()) {
                if (pageHasContent) startPage(geometry, currentBackground, currentSourcePage)
                else {
                    drawTextBlock(clean, warnPaint, spacingAfter = 6f)
                    return
                }
            }
            val c = canvas ?: return
            fillPaint.color = Color.parseColor("#FEF3C7")
            c.drawRoundRect(
                RectF(contentLeft(), y, contentRight(), y + height), 6f, 6f, fillPaint
            )
            c.save()
            c.translate(contentLeft() + 10f, y + 7f)
            layout.draw(c)
            c.restore()
            y += height + 7f
            markContent()
        }

        private fun makeLayout(text: String, paint: TextPaint, width: Int, lineSpacing: Float = 1.20f): StaticLayout {
            val safeText = text.ifEmpty { " " }
            return StaticLayout.Builder.obtain(safeText, 0, safeText.length, paint, width.coerceAtLeast(8))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, lineSpacing)
                .build()
        }

        /** Draws a paragraph whole when possible; only genuinely overlong paragraphs are split. */
        private fun drawTextBlock(
            rawText: String,
            paint: TextPaint,
            indent: Float = 0f,
            spacingAfter: Float = 4f,
            lineSpacing: Float = 1.20f
        ) {
            val text = cleanMarkdownForPdf(rawText)
            if (text.isBlank()) return
            val paragraphs = text.split(Regex("\\n{2,}"))
            paragraphs.forEachIndexed { index, paragraph ->
                if (paragraph.isBlank()) {
                    y += 4f
                    return@forEachIndexed
                }
                val layout = makeLayout(paragraph, paint, contentWidth() - indent.toInt(), lineSpacing)
                val left = contentLeft() + indent
                val width = contentWidth() - indent.toInt()
                if (layout.height <= fullContentHeight() && y + layout.height > bottom() && pageHasContent) {
                    startPage(geometry, currentBackground, currentSourcePage)
                }
                if (layout.height <= fullContentHeight()) {
                    if (y + layout.height > bottom()) startPage(geometry, currentBackground, currentSourcePage)
                    drawLayout(layout, left, y, width)
                    y += layout.height + spacingAfter
                    markContent()
                } else {
                    drawLongLayout(layout, left, y, width, spacingAfter)
                }
                if (index < paragraphs.lastIndex) y += 3f
            }
        }

        private fun drawLayout(layout: StaticLayout, left: Float, top: Float, width: Int) {
            val c = canvas ?: return
            c.save()
            c.translate(left, top)
            layout.draw(c)
            c.restore()
        }

        private fun drawLongLayout(layout: StaticLayout, left: Float, initialTop: Float, width: Int, spacingAfter: Float) {
            var startLine = 0
            var top = initialTop
            while (startLine < layout.lineCount) {
                if (page == null || top + 24f > bottom()) {
                    startPage(geometry, currentBackground, currentSourcePage)
                    top = y
                }
                val available = (bottom() - top).coerceAtLeast(24f)
                var endLine = startLine
                while (endLine < layout.lineCount) {
                    val lineHeight = layout.getLineBottom(endLine) - layout.getLineTop(startLine)
                    if (endLine > startLine && lineHeight > available) break
                    endLine++
                }
                if (endLine <= startLine) endLine = startLine + 1
                val lineTop = layout.getLineTop(startLine)
                val lineBottom = layout.getLineBottom(endLine - 1)
                val drawHeight = max(1, lineBottom - lineTop).toFloat()
                val c = canvas ?: return
                c.save()
                c.clipRect(left, top, left + width, top + drawHeight + 1f)
                c.translate(left, top - lineTop)
                layout.draw(c)
                c.restore()
                top += drawHeight
                startLine = endLine
                markContent()
                if (startLine < layout.lineCount) {
                    startPage(geometry, currentBackground, currentSourcePage)
                    top = y
                }
            }
            y = top + spacingAfter
        }

        private fun drawStructuredBody(raw: String) {
            val lines = raw.replace("\r\n", "\n").replace('\r', '\n').lines()
            val prose = mutableListOf<String>()
            fun flushProse() {
                if (prose.isNotEmpty()) {
                    drawTextBlock(prose.joinToString("\n"), bodyPaint, spacingAfter = 5f, lineSpacing = 1.16f)
                    prose.clear()
                }
            }
            var index = 0
            while (index < lines.size) {
                val current = lines[index]
                val next = lines.getOrNull(index + 1).orEmpty()
                if (!isTableHeader(current, next)) {
                    prose += current
                    index++
                    continue
                }
                flushProse()
                val rawHeaders = splitMarkdownTableRow(current)
                index += 2
                val rows = mutableListOf<List<String>>()
                while (index < lines.size) {
                    val line = lines[index]
                    if (isTableSeparator(line)) {
                        index++
                        continue
                    }
                    if (isTableRowStart(line)) {
                        val cells = splitMarkdownTableRow(line)
                        if (cells.map(::cleanTableCell) == rawHeaders.map(::cleanTableCell)) {
                            index++
                            continue
                        }
                        rows += cells
                        index++
                        // Vision models sometimes put <br>-separated cell continuations on
                        // following physical lines. Keep those lines in the same cell.
                        while (index < lines.size) {
                            val continuation = lines[index].trim()
                            val previous = rows.last().lastOrNull().orEmpty()
                            val looksLikeContinuation = continuation.startsWith("-") ||
                                continuation.startsWith("*") || continuation.startsWith("•") ||
                                (previous.contains(Regex("(?i)<br\\s*/?>")) && continuation.isNotBlank() &&
                                    !isTableHeader(continuation, lines.getOrNull(index + 1).orEmpty()))
                            if (!looksLikeContinuation || continuation.isEmpty()) break
                            val at = rows.lastIndex
                            rows[at] = rows[at].toMutableList().also { mutable ->
                                if (mutable.isEmpty()) mutable += "" else mutable[mutable.lastIndex] = mutable.last() + " " + continuation
                            }
                            index++
                        }
                        continue
                    }
                    if (line.isBlank() || isTableHeader(line, lines.getOrNull(index + 1).orEmpty()) ||
                        line.trimStart().startsWith("#") || line.trim().matches(Regex("\\d+\\.\\d+.*"))
                    ) break
                    // A non-table line ends the table. It will be handled as prose next.
                    break
                }
                drawMarkdownTable(rawHeaders, rows)
            }
            flushProse()
        }

        private fun drawMarkdownTable(rawHeaders: List<String>, rawRows: List<List<String>>) {
            if (rawHeaders.isEmpty() && rawRows.isEmpty()) return
            val headers = rawHeaders.map(::cleanTableCell)
            val rows = rawRows.map { row -> row.map(::cleanTableCell) }
            val columnCount = max(headers.size, rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
            if (columnCount < 2 || columnCount > 10 || contentWidth() / columnCount < 28) {
                rows.forEach { row ->
                    row.forEachIndexed { column, cell ->
                        if (cell.isNotBlank()) {
                            val label = headers.getOrNull(column).orEmpty()
                            drawTextBlock(if (label.isBlank()) cell else "$label: $cell", bodyPaint, spacingAfter = 3f)
                        }
                    }
                }
                return
            }
            val normalizedHeaders = List(columnCount) { headers.getOrNull(it).orEmpty() }
            val fractions = when (columnCount) {
                2 -> listOf(0.30f, 0.70f)
                3 -> listOf(0.22f, 0.25f, 0.53f)
                else -> List(columnCount) { 1f / columnCount }
            }
            val widths = fractions.map { (contentWidth() * it).toInt().coerceAtLeast(12) }.toMutableList()
            val widthCorrection = contentWidth() - widths.sum()
            if (widthCorrection != 0) widths[widths.lastIndex] = (widths.last() + widthCorrection).coerceAtLeast(1)

            fun makeRowLayouts(cells: List<String>, isHeader: Boolean): List<StaticLayout> {
                val paint = textPaint(
                    if (isHeader) Color.WHITE else Color.parseColor("#1E293B"),
                    if (isHeader) 8.4f else 8.2f,
                    if (isHeader) headerTf else bodyTf
                )
                return List(columnCount) { column ->
                    val text = cells.getOrNull(column).orEmpty()
                    makeLayout(text, paint, (widths[column] - 10).coerceAtLeast(8), lineSpacing = 1.08f)
                }
            }

            fun rowHeight(layouts: List<StaticLayout>) =
                max(22f, (layouts.maxOfOrNull { it.height } ?: 0).toFloat() + 10f)

            fun drawRow(cells: List<String>, isHeader: Boolean, allowBreak: Boolean = true) {
                val layouts = makeRowLayouts(cells, isHeader)
                val height = rowHeight(layouts)

                fun fallbackRow() {
                    // Preserve every character even for a pathological oversized row. A labeled
                    // prose fallback is safer than clipping a table cell at the page edge.
                    cells.forEachIndexed { column, cell ->
                        if (cell.isNotBlank()) {
                            val label = normalizedHeaders.getOrNull(column).orEmpty()
                            drawTextBlock(if (label.isBlank()) cell else "$label: $cell", bodyPaint, spacingAfter = 3f)
                        }
                    }
                    y += 5f
                }

                if (height > fullContentHeight()) {
                    fallbackRow()
                    return
                }
                var startedNewPage = false
                if (allowBreak && y + height > bottom() && pageHasContent) {
                    startPage(geometry, currentBackground, currentSourcePage)
                    startedNewPage = true
                }
                if (y + height > bottom() && pageHasContent) {
                    startPage(geometry, currentBackground, currentSourcePage)
                    startedNewPage = true
                }
                if (y + height > bottom()) {
                    fallbackRow()
                    return
                }
                if (!isHeader && startedNewPage) {
                    val headerHeight = rowHeight(makeRowLayouts(normalizedHeaders, isHeader = true))
                    if (y + headerHeight + height > bottom()) {
                        fallbackRow()
                        return
                    }
                    drawRow(normalizedHeaders, isHeader = true, allowBreak = false)
                }
                if (y + height > bottom()) {
                    fallbackRow()
                    return
                }
                val c = canvas ?: return
                var x = contentLeft()
                layouts.forEachIndexed { column, layout ->
                    fillPaint.color = when {
                        isHeader -> Color.parseColor("#9A3F0C")
                        (pageNumber + column) % 2 == 0 -> Color.parseColor("#FFF9F0")
                        else -> Color.WHITE
                    }
                    val rect = RectF(x, y, x + widths[column], y + height)
                    c.drawRect(rect, fillPaint)
                    c.drawRect(rect, borderPaint)
                    c.save()
                    c.clipRect(rect)
                    c.translate(x + 5f, y + 5f)
                    layout.draw(c)
                    c.restore()
                    x += widths[column]
                }
                y += height
                markContent()
            }

            val headerHeight = rowHeight(makeRowLayouts(normalizedHeaders, isHeader = true))
            val firstRowHeight = rows.firstOrNull()?.let {
                rowHeight(makeRowLayouts(it, isHeader = false))
            } ?: 0f
            if (rows.isNotEmpty() && headerHeight + firstRowHeight > fullContentHeight()) {
                // The header and first row cannot share even a fresh page. Use labeled prose
                // rather than leaving a header-only page or clipping the row.
                rows.forEach { row ->
                    row.forEachIndexed { column, cell ->
                        if (cell.isNotBlank()) {
                            val label = normalizedHeaders.getOrNull(column).orEmpty()
                            drawTextBlock(if (label.isBlank()) cell else "$label: $cell", bodyPaint, spacingAfter = 3f)
                        }
                    }
                }
                y += 6f
                return
            }
            if (rows.isNotEmpty() && y + headerHeight + firstRowHeight > bottom() && pageHasContent) {
                // Keep the initial header with the first row instead of creating a header-only
                // page before the row's continuation logic runs.
                startPage(geometry, currentBackground, currentSourcePage)
            }
            drawRow(normalizedHeaders, isHeader = true)
            rows.forEach { drawRow(it, isHeader = false) }
            y += 6f
        }

        private fun drawVisuals(block: TranslatedPageBlock) {
            val assets = record.pageVisualAssets.filter {
                it.pageNumber == block.pageNumber && !it.backgroundCandidate && !it.decorative
            }.sortedWith(compareBy<TranslatedVisualAsset> { it.y }.thenBy { it.x })
            if (assets.isEmpty()) {
                // Backward compatibility for records saved before complete occurrence extraction.
                record.pageVisualPaths[block.pageNumber]?.let { path ->
                    drawImageFile(path, maxHeight = geometry.height * 0.42f, sourceBlock = block)
                }
                return
            }
            assets.forEach { asset ->
                drawImageFile(asset.path, maxHeight = geometry.height * 0.42f, sourceBlock = block)
            }
        }

        private fun drawImageFile(path: String, maxHeight: Float, sourceBlock: TranslatedPageBlock? = null) {
            val bitmap = runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
            if (bitmap == null) {
                issues += "Figure image could not be decoded: ${File(path).name}"
                return
            }
            try {
                val availableWidth = contentWidth().toFloat()
                val availableHeight = min(maxHeight, (fullContentHeight() - 8f).coerceAtLeast(40f))
                var scale = min(availableWidth / bitmap.width, availableHeight / bitmap.height)
                scale = scale.coerceAtMost(1.5f)
                var drawW = (bitmap.width * scale).coerceAtMost(availableWidth)
                var drawH = (bitmap.height * scale).coerceAtMost(availableHeight)
                if (y + drawH > bottom() && pageHasContent) {
                    startPage(geometry, currentBackground, currentSourcePage)
                    if (sourceBlock != null) drawPageLabel(sourceBlock)
                }
                if (y + drawH > bottom()) {
                    // Fit to the real remaining space after any source label. Never use a
                    // coerced 40f remainder that would paint beyond the page bottom.
                    val available = (bottom() - y - 4f).coerceAtLeast(1f)
                    val fit = available / drawH.coerceAtLeast(1f)
                    drawW *= fit
                    drawH = available
                }
                if (drawW <= 0f || drawH <= 0f || canvas == null) return
                val left = contentLeft() + (contentWidth() - drawW) / 2f
                canvas?.drawBitmap(
                    bitmap, null, RectF(left, y, left + drawW, y + drawH),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                )
                y += drawH + 9f
                markContent()
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }

        override fun close() {
            runCatching { if (page != null) finishPage() }
            runCatching { doc.close() }
        }
    }
}
