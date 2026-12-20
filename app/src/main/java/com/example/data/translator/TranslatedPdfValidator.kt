package com.example.data.translator

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File

/** Structured, actionable result of inspecting the PDF that was actually written to disk. */
data class TranslatedPdfQualityReport(
    val pageCount: Int = 0,
    val extractedCharacters: Int = 0,
    val missingSourcePages: List<Int> = emptyList(),
    val missingNumericMarkers: List<String> = emptyList(),
    val markupPages: List<Int> = emptyList(),
    val blankPages: List<Int> = emptyList(),
    val sparsePages: List<Int> = emptyList(),
    val fontWarnings: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val errors: List<String> = emptyList()
) {
    val isValid: Boolean get() = errors.isEmpty() && blankPages.isEmpty() && sparsePages.isEmpty()
    val hasWarnings: Boolean get() = warnings.isNotEmpty() || fontWarnings.isNotEmpty() || sparsePages.isNotEmpty()

    fun summary(): String = buildString {
        append("PDF check: $pageCount pages, $extractedCharacters extracted characters")
        if (missingSourcePages.isNotEmpty()) append("; missing source pages ${missingSourcePages.joinToString(",")}")
        if (missingNumericMarkers.isNotEmpty()) append("; missing numbers ${missingNumericMarkers.take(8).joinToString(",")}")
        if (blankPages.isNotEmpty()) append("; blank pages ${blankPages.joinToString(",")}")
        if (sparsePages.isNotEmpty()) append("; sparse pages ${sparsePages.joinToString(",")}")
        if (markupPages.isNotEmpty()) append("; visible markup on pages ${markupPages.joinToString(",")}")
        if (fontWarnings.isNotEmpty()) append("; ${fontWarnings.size} font/text warning(s)")
        if (errors.isNotEmpty()) append("; ${errors.size} error(s)")
    }
}

object TranslatedPdfValidator {

    fun validateGeneratedPdf(
        context: Context,
        file: File,
        record: DocumentTranslationRecord,
        requireVisualValidation: Boolean = false
    ): TranslatedPdfQualityReport {
        // Keep this validator safe when called directly, outside DocumentTranslatorService.
        PDFBoxResourceLoader.init(context.applicationContext)
        val missingSourcePages = mutableListOf<Int>()
        val missingNumericMarkers = mutableListOf<String>()
        val markupPages = mutableListOf<Int>()
        val fontWarnings = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val errors = mutableListOf<String>()
        var pageCount = 0
        var extractedCharacters = 0
        val extractedByPage = mutableListOf<String>()

        if (!file.exists() || file.length() == 0L) {
            return TranslatedPdfQualityReport(errors = listOf("Generated PDF is missing or empty."))
        }

        val expectedPages = record.expectedPageNumbers.ifEmpty { record.pages.map { it.pageNumber } }
        val actualSourcePages = record.pages.map { it.pageNumber }.toSet()
        missingSourcePages += expectedPages.filter { it !in actualSourcePages }.distinct()
        if (missingSourcePages.isNotEmpty()) {
            errors += "Translation record is missing source pages: ${missingSourcePages.joinToString(",")}"
        }

        val allExtracted = StringBuilder()
        runCatching {
            PDDocument.load(file).use { document ->
                pageCount = document.numberOfPages
                for (pageIndex in 1..pageCount) {
                    val text = PDFTextStripper().apply {
                        startPage = pageIndex
                        endPage = pageIndex
                        sortByPosition = true
                    }.getText(document).orEmpty().replace("\u000C", "").trimEnd()
                    extractedByPage += text
                    extractedCharacters += text.length
                    allExtracted.append('\n').append(text)
                    if (containsVisibleMarkup(text)) markupPages += pageIndex
                }
            }
        }.onFailure { error ->
            errors += "PDF text extraction failed: ${error.message ?: error.javaClass.simpleName}"
        }

        record.pages.forEach { block ->
            val translated = block.translatedText
            if (translated.isBlank()) {
                val message = "Source page ${block.pageNumber} has an empty translation."
                warnings += message
                if (block.sourceText.isNotBlank()) errors += message
            }
            if (translated.trimStart().startsWith("[⚠️")) {
                warnings += "Source page ${block.pageNumber} contains a translation error placeholder."
            }
            val missingInTranslation = DocumentTranslatorService.missingNumericMarkers(
                block.sourceText,
                translated
            )
            missingNumericMarkers += missingInTranslation.take(12).map { "p${block.pageNumber}:$it" }
            if (hasGujarati(translated) && !hasGujarati(allExtracted.toString())) {
                val message = "Gujarati text is present in the record but not recoverable from PDF extraction (page ${block.pageNumber}); inspect font embedding/ToUnicode."
                if (message !in fontWarnings) fontWarnings += message
            }
            if (hasDevanagari(translated) && !hasDevanagari(allExtracted.toString())) {
                val message = "Hindi text is present in the record but not recoverable from PDF extraction (page ${block.pageNumber}); inspect font embedding/ToUnicode."
                if (message !in fontWarnings) fontWarnings += message
            }
        }
        missingNumericMarkers += missingRenderedNumericMarkers(record, extractedByPage)
        if (missingNumericMarkers.isNotEmpty()) {
            errors += "Translation/PDF is missing numeric source markers: ${missingNumericMarkers.take(16).joinToString(",")}"
        }
        if (markupPages.isNotEmpty()) {
            errors += "Visible Markdown/HTML markup remains on PDF pages: ${markupPages.joinToString(",")}"
        }

        val blankPages = mutableListOf<Int>()
        val sparsePages = mutableListOf<Int>()
        var visualPagesInspected = 0
        var visualCheckFailed = false
        runCatching {
            visualPagesInspected = inspectRenderedPages(context, file, extractedByPage, blankPages, sparsePages)
        }.onFailure { error ->
            visualCheckFailed = true
            val message = "Visual render check could not run: ${error.message ?: error.javaClass.simpleName}"
            if (requireVisualValidation) errors += message else warnings += message
        }
        if (requireVisualValidation && visualPagesInspected != pageCount && !visualCheckFailed) {
            errors += "Visual render check inspected $visualPagesInspected of $pageCount pages."
        }

        if (pageCount == 0 && errors.isEmpty()) errors += "Generated PDF contains no pages."
        if (record.pages.isNotEmpty() && extractedCharacters == 0 && errors.isEmpty()) {
            errors += "Generated PDF contains no extractable text layer."
        }
        if (record.failedPages.isNotEmpty()) {
            warnings += "Translation has failed/partial pages: ${record.failedPages.joinToString(",")}"
        }
        record.validationWarnings.forEach { warnings += it }

        return TranslatedPdfQualityReport(
            pageCount = pageCount,
            extractedCharacters = extractedCharacters,
            missingSourcePages = missingSourcePages.distinct(),
            missingNumericMarkers = missingNumericMarkers.distinct(),
            markupPages = markupPages.distinct(),
            blankPages = blankPages.distinct(),
            sparsePages = sparsePages.distinct(),
            fontWarnings = fontWarnings.distinct(),
            warnings = warnings.distinct(),
            errors = errors.distinct()
        )
    }

    private fun inspectRenderedPages(
        context: Context,
        file: File,
        extractedByPage: List<String>,
        blankPages: MutableList<Int>,
        sparsePages: MutableList<Int>
    ): Int {
        var inspectedPages = 0
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                for (index in 0 until renderer.pageCount) {
                    val rendered = renderer.openPage(index)
                    val bitmap = try {
                        val scale = (520f / rendered.width.coerceAtLeast(1)).coerceIn(0.25f, 1.0f)
                        val width = (rendered.width * scale).toInt().coerceAtLeast(120)
                        val height = (rendered.height * scale).toInt().coerceAtLeast(160)
                        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { output ->
                            Canvas(output).drawColor(Color.WHITE)
                            rendered.render(output, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    } finally {
                        rendered.close()
                    }
                    try {
                        var contentPixels = 0
                        var nonWhite = 0
                        // Ignore the footer and outer paper border when detecting the old
                        // nearly-blank continuation-page defect.
                        val top = bitmap.height / 20
                        val bottom = bitmap.height - bitmap.height / 8
                        val left = bitmap.width / 20
                        val right = bitmap.width - bitmap.width / 20
                        for (y in top until bottom step 3) {
                            for (x in left until right step 3) {
                                val color = bitmap.getPixel(x, y)
                                contentPixels++
                                if (Color.red(color) < 242 || Color.green(color) < 242 || Color.blue(color) < 242) {
                                    nonWhite++
                                }
                            }
                        }
                        val ratio = if (contentPixels == 0) 0.0 else nonWhite.toDouble() / contentPixels
                        val textLength = extractedByPage.getOrNull(index).orEmpty().trim().length
                        val pageNumber = index + 1
                        if (ratio < 0.0005 && textLength < 80) blankPages += pageNumber
                        else if (ratio < 0.003 && textLength < 300) sparsePages += pageNumber
                    } finally {
                        if (!bitmap.isRecycled) bitmap.recycle()
                    }
                    inspectedPages++
                }
            }
        }
        return inspectedPages
    }

    /**
     * Checks numbers in the rendered text belonging to each source block. The exporter writes a
     * source label before every block, which lets a continuation span several output pages without
     * mixing numbers from the next block. If labels cannot be recovered, a count-aware whole-file
     * check is used instead of the former lossy global set.
     */
    internal fun missingRenderedNumericMarkers(
        record: DocumentTranslationRecord,
        extractedByPage: List<String>
    ): List<String> {
        if (record.pages.isEmpty() || extractedByPage.isEmpty()) return emptyList()
        val sections = renderedSectionsForNumericValidation(record, extractedByPage)
        if (sections != null) {
            return record.pages.mapIndexed { index, block ->
                val expected = DocumentTranslatorService.missingNumericMarkers(block.sourceText, "")
                val actual = DocumentTranslatorService.numericMarkers(
                    stripGeneratedPdfDecorations(sections[index])
                )
                DocumentTranslatorService.missingNumericTokens(expected, actual)
                    .map { "p${block.pageNumber}:$it" }
            }.flatten()
        }

        val expected = record.pages.flatMap {
            DocumentTranslatorService.missingNumericMarkers(it.sourceText, "")
        }
        val actual = DocumentTranslatorService.numericMarkers(
            stripGeneratedPdfDecorations(extractedByPage.joinToString("\n"))
        )
        return DocumentTranslatorService.missingNumericTokens(expected, actual)
            .map { "rendered:$it" }
    }

    private fun renderedSectionsForNumericValidation(
        record: DocumentTranslationRecord,
        extractedByPage: List<String>
    ): List<String>? {
        val backgroundFolios = record.pages.filter { block ->
            record.pageVisualAssets.any {
                it.pageNumber == block.pageNumber && it.backgroundCandidate && !it.decorative
            }
        }.map { it.printedPageNumber.ifBlank { it.pageNumber.toString() } }.toSet()
        val cleanedPages = extractedByPage.map { page -> cleanExtractedPdfPage(page, backgroundFolios) }
        val combined = cleanedPages.joinToString("\n")
        val label = if (record.sourceType == "TEXT") "ભાગ" else "પૃષ્ઠ"
        val events = mutableListOf<Pair<Int, Int>>()
        var searchFrom = 0
        for (block in record.pages) {
            val printed = block.printedPageNumber.ifBlank { block.pageNumber.toString() }
            val labelPattern = Regex(
                "(?m)^[\\t \\u00A0]*${Regex.escape(label)}[\\t \\u00A0]+" +
                    "${Regex.escape(printed)}[\\t \\u00A0]*$"
            )
            val match = labelPattern.find(combined, searchFrom) ?: return null
            events += match.range.first to (match.range.last + 1)
            searchFrom = match.range.last + 1
        }
        return record.pages.indices.map { index ->
            val start = events[index].second
            val end = if (index + 1 < events.size) events[index + 1].first else combined.length
            var section = combined.substring(start, end)
            // Glossary and export diagnostics are generated after all source blocks and may contain
            // unrelated numbers. They are not evidence that a source block was rendered.
            val generatedSuffix = listOf("મહત્વપૂર્ણ શબ્દાવલિ", "PDF ચકાસણી નોંધ:")
                .mapNotNull { section.indexOf(it).takeIf { at -> at >= 0 } }
                .minOrNull()
            if (generatedSuffix != null) section = section.substring(0, generatedSuffix)
            section
        }
    }

    private fun cleanExtractedPdfPage(page: String, backgroundFolios: Set<String>): String {
        val lines = page.replace("\r\n", "\n").replace('\r', '\n').lines().toMutableList()
        val last = lines.indexOfLast { it.isNotBlank() }
        if (last >= 0) {
            val footer = lines[last].trim()
            if (footer.matches(Regex("Page\\s+\\d+")) || footer in backgroundFolios) {
                lines.removeAt(last)
            }
        }
        return lines.filterNot {
            it.trim().startsWith("My UPSC Journey • AI Study Translator")
        }.joinToString("\n")
    }

    private fun stripGeneratedPdfDecorations(text: String): String = text.lines().filterNot { line ->
        val trimmed = line.trim()
        trimmed.matches(Regex("(?:પૃષ્ઠ|ભાગ)\\s+\\d+")) ||
            trimmed.matches(Regex("Page\\s+\\d+")) ||
            trimmed.startsWith("My UPSC Journey • AI Study Translator")
    }.joinToString("\n")

    private fun containsVisibleMarkup(text: String): Boolean {
        val normalized = text.replace(Regex("\\s+"), " ")
        val markup = Regex(
            "(?i)<\\s*(?:br|b|strong|i|em|u|span|div|p|table|thead|tbody|tr|td|th|ul|ol|li|code|h[1-6])\\b" +
                "|\\*\\*|__|~~|`|\\[[^]]+\\]\\([^)]*\\)|\\|\\s*-{3,}"
        )
        val heading = Regex("(?m)^\\s{0,3}#{1,6}\\s+")
        return markup.containsMatchIn(normalized) || heading.containsMatchIn(text)
    }

    private fun hasGujarati(text: String): Boolean = text.any { it.code in 0x0A80..0x0AFF }
    private fun hasDevanagari(text: String): Boolean = text.any { it.code in 0x0900..0x097F }
}
