package com.example.data.translator

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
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
    val isValid: Boolean get() = errors.isEmpty() && blankPages.isEmpty()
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
        record: DocumentTranslationRecord
    ): TranslatedPdfQualityReport {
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
                    }.getText(document).orEmpty()
                    extractedByPage += text
                    extractedCharacters += text.length
                    allExtracted.append('\n').append(text)
                    if (containsVisibleMarkup(text)) markupPages += pageIndex
                }
            }
        }.onFailure { error ->
            errors += "PDF text extraction failed: ${error.message ?: error.javaClass.simpleName}"
        }

        val normalizedOutput = normalizeDigits(allExtracted.toString()).lowercase()
        record.pages.forEach { block ->
            val translated = block.translatedText
            if (translated.isBlank()) {
                warnings += "Source page ${block.pageNumber} has an empty translation."
            }
            if (translated.trimStart().startsWith("[⚠️")) {
                warnings += "Source page ${block.pageNumber} contains a translation error placeholder."
            }
            val sourceNumbers = numericMarkers(block.sourceText)
            val translatedNumbers = numericMarkers(translated).toSet()
            val missing = sourceNumbers.filter { marker ->
                marker !in translatedNumbers && !normalizedOutput.contains(marker)
            }.distinct().take(12)
            missingNumericMarkers += missing.map { "p${block.pageNumber}:$it" }
            if (hasGujarati(translated) && !hasGujarati(allExtracted.toString())) {
                val message = "Gujarati text is present in the record but not recoverable from PDF extraction (page ${block.pageNumber}); inspect font embedding/ToUnicode."
                if (message !in fontWarnings) fontWarnings += message
            }
        }
        if (missingNumericMarkers.isNotEmpty()) {
            errors += "Translation/PDF is missing numeric source markers: ${missingNumericMarkers.take(16).joinToString(",")}"
        }
        if (markupPages.isNotEmpty()) {
            errors += "Visible Markdown/HTML markup remains on PDF pages: ${markupPages.joinToString(",")}"
        }

        val blankPages = mutableListOf<Int>()
        val sparsePages = mutableListOf<Int>()
        runCatching { inspectRenderedPages(context, file, extractedByPage, blankPages, sparsePages) }
            .onFailure { error ->
                // PdfRenderer is unavailable in some host-side test environments. Text extraction
                // still validates the file; a device render check remains a warning, not a false
                // claim that the PDF was visually inspected.
                warnings += "Visual render check could not run: ${error.message ?: error.javaClass.simpleName}"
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
    ) {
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
                }
            }
        }
    }

    private fun containsVisibleMarkup(text: String): Boolean =
        Regex("(?i)<\\s*(?:br|b|strong|i|em|span|div|p|table|tr|td|th)\\b|\\*\\*|\\|\\s*-{3,}").containsMatchIn(text)

    private fun hasGujarati(text: String): Boolean = text.any { it.code in 0x0A80..0x0AFF }

    private fun numericMarkers(text: String): List<String> {
        val normalized = normalizeDigits(text)
        return Regex("\\d+(?:[.,]\\d+)*").findAll(normalized)
            .map { it.value.replace(',', '.') }
            .filter { it.isNotBlank() }
            .toList()
    }

    private fun normalizeDigits(text: String): String = buildString(text.length) {
        text.forEach { ch ->
            val code = ch.code
            append(
                when (code) {
                    in 0x0AE6..0x0AEF -> ('0'.code + code - 0x0AE6).toChar()
                    in 0x0966..0x096F -> ('0'.code + code - 0x0966).toChar()
                    else -> ch
                }
            )
        }
    }
}
