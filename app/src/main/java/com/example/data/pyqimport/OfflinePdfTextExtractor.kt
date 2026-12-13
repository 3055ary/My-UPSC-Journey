package com.example.data.pyqimport

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.SubjectEntity
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.util.UUID

class OfflinePdfTextExtractor(private val context: Context) {

    private class ColumnAwareTextStripper : PDFTextStripper() {
        private val items = mutableListOf<Triple<Float, Float, String>>()

        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            if (textPositions == null) return
            for (tp in textPositions) {
                items.add(Triple(tp.xDirAdj, tp.yDirAdj, tp.unicode))
            }
        }

        fun extractOrderedText(pageWidth: Float): String {
            if (items.isEmpty()) return ""
            val mid = pageWidth * 0.49f
            val leftItems = items.filter { it.first < mid }
            val rightItems = items.filter { it.first >= mid }

            // Heuristic: treat as 2-column only if both columns have substantial balanced text
            // and lines don't continuously span across the midline.
            val linesAcrossMid = items.groupBy { (it.second / 5f).toInt() }.values.count { lineChars ->
                val minX = lineChars.minOfOrNull { it.first } ?: 0f
                val maxX = lineChars.maxOfOrNull { it.first } ?: 0f
                minX < mid * 0.7f && maxX > mid * 1.25f
            }
            val totalLineCount = items.groupBy { (it.second / 5f).toInt() }.size.coerceAtLeast(1)
            val isTwoColumn = leftItems.size >= 40 && rightItems.size >= 40 &&
                (linesAcrossMid.toFloat() / totalLineCount.toFloat()) < 0.35f

            val columns = if (isTwoColumn) listOf(leftItems, rightItems) else listOf(items)
            val sb = StringBuilder()
            for (col in columns) {
                if (col.isEmpty()) continue
                val lines = col.groupBy { (it.second / 4f).toInt() }.toSortedMap()
                for ((_, chars) in lines) {
                    val lineText = chars.sortedBy { it.first }.joinToString("") { it.third }.trim()
                    if (lineText.isNotBlank()) {
                        sb.appendLine(lineText)
                    }
                }
            }
            return sb.toString()
        }
    }

    fun inspectPdfPageCount(uri: Uri): Pair<String, Int> {
        val name = resolveFileName(uri)
        val count = context.contentResolver.openInputStream(uri)?.use { stream ->
            PDDocument.load(stream).use { doc -> doc.numberOfPages }
        } ?: 1
        return name to count.coerceAtLeast(1)
    }

    suspend fun extractFromPdfUri(
        uri: Uri,
        startPage: Int = 1,
        endPage: Int = Int.MAX_VALUE,
        examCategory: String = OfflineExamCategory.UPSC.code,
        subjects: List<SubjectEntity> = emptyList(),
        microthemes: List<MicrothemeEntity> = emptyList(),
        existingQuestions: List<PyqQuestionEntity> = emptyList(),
        onProgress: suspend (Int, Int) -> Unit = { _, _ -> }
    ): PdfExtractionOutcome = withContext(Dispatchers.IO) {
        runCatching { PDFBoxResourceLoader.init(context.applicationContext) }
        val fileName = resolveFileName(uri)
        val pdfBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("PDF ફાઇલ ખોલી શકાઈ નહીં")
        extractFromBytes(
            pdfBytes = pdfBytes,
            sourceName = fileName,
            startPage = startPage,
            endPage = endPage,
            examCategory = examCategory,
            subjects = subjects,
            microthemes = microthemes,
            existingQuestions = existingQuestions,
            onProgress = onProgress
        )
    }

    suspend fun extractFromInputStream(
        inputStream: InputStream,
        sourceName: String,
        startPage: Int = 1,
        endPage: Int = Int.MAX_VALUE,
        examCategory: String = OfflineExamCategory.UPSC.code,
        subjects: List<SubjectEntity> = emptyList(),
        microthemes: List<MicrothemeEntity> = emptyList(),
        existingQuestions: List<PyqQuestionEntity> = emptyList(),
        onProgress: suspend (Int, Int) -> Unit = { _, _ -> }
    ): PdfExtractionOutcome = withContext(Dispatchers.IO) {
        val bytes = inputStream.use { it.readBytes() }
        extractFromBytes(
            pdfBytes = bytes,
            sourceName = sourceName,
            startPage = startPage,
            endPage = endPage,
            examCategory = examCategory,
            subjects = subjects,
            microthemes = microthemes,
            existingQuestions = existingQuestions,
            onProgress = onProgress
        )
    }

    private suspend fun extractFromBytes(
        pdfBytes: ByteArray,
        sourceName: String,
        startPage: Int,
        endPage: Int,
        examCategory: String,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>,
        existingQuestions: List<PyqQuestionEntity>,
        onProgress: suspend (Int, Int) -> Unit
    ): PdfExtractionOutcome = extractFromPdfBytes(
        pdfBytes = pdfBytes,
        sourceName = sourceName,
        startPage = startPage,
        endPage = endPage,
        examCategory = examCategory,
        subjects = subjects,
        microthemes = microthemes,
        existingQuestions = existingQuestions,
        onProgress = onProgress
    )

    companion object {
        suspend fun extractFromPdfBytes(
            pdfBytes: ByteArray,
            sourceName: String,
            startPage: Int = 1,
            endPage: Int = Int.MAX_VALUE,
            examCategory: String = OfflineExamCategory.UPSC.code,
            subjects: List<SubjectEntity> = emptyList(),
            microthemes: List<MicrothemeEntity> = emptyList(),
            existingQuestions: List<PyqQuestionEntity> = emptyList(),
            onProgress: suspend (Int, Int) -> Unit = { _, _ -> }
        ): PdfExtractionOutcome {
            val doc = PDDocument.load(pdfBytes)
        val scannedPages = mutableListOf<Int>()
        val garbledPages = mutableListOf<Int>()
        val pageTexts = mutableListOf<Pair<Int, String>>()

        try {
            val totalDocPages = doc.numberOfPages.coerceAtLeast(1)
            val first = startPage.coerceIn(1, totalDocPages)
            val last = endPage.coerceIn(first, totalDocPages)
            val totalToScan = (last - first + 1).coerceAtLeast(1)

            for (pageNum in first..last) {
                onProgress(pageNum - first + 1, totalToScan)
                val extracted = runCatching {
                    val pdPage = doc.getPage(pageNum - 1)
                    val pageWidth = pdPage.mediaBox?.width ?: 612f
                    val stripper = ColumnAwareTextStripper().apply {
                        this.startPage = pageNum
                        this.endPage = pageNum
                        sortByPosition = true
                    }
                    stripper.getText(doc)
                    stripper.extractOrderedText(pageWidth)
                }.getOrDefault("")

                val meaningfulChars = extracted.count { it.isLetterOrDigit() }
                when {
                    meaningfulChars < 20 -> scannedPages.add(pageNum)
                    looksGarbledEncoding(extracted) -> garbledPages.add(pageNum)
                    else -> pageTexts.add(pageNum to OfflineBulkTextCleaner.cleanBulkText(extracted))
                }
            }

            if (pageTexts.isEmpty()) {
                val msg = when {
                    scannedPages.isNotEmpty() ->
                        "આ PDF સ્કેન કરેલ અથવા Image-Only લાગે છે (${scannedPages.size} પૃષ્ઠોમાં પસંદ કરી શકાય તેવો ટેક્સ્ટ નથી). આ એપ સંપૂર્ણ ઑફલાઇન હોવાથી OCR નો ઉપયોગ કરતી નથી — કૃપા કરીને Normal Bulk Text Paste અથવા Structured Bulk Text Import નો ઉપયોગ કરો."
                    garbledPages.isNotEmpty() ->
                        "આ PDF માં અસુસંગત/જૂનું ફોન્ટ એન્કોડિંગ મળ્યું છે (${garbledPages.size} પૃષ્ઠો). કૃપા કરીને ટેક્સ્ટ કોપી કરીને Normal Bulk Text Paste અથવા Structured Bulk Text Import વાપરો."
                    else -> "PDF માંથી કોઈ વાંચી શકાય તેવો ટેક્સ્ટ મળ્યો નથી."
                }
                return PdfExtractionOutcome(
                    sourceName = sourceName,
                    totalPagesChecked = totalToScan,
                    drafts = emptyList(),
                    scannedOrEmptyPages = scannedPages,
                    garbledEncodingPages = garbledPages,
                    statusMessage = msg
                )
            }

                return combinePagesAndParse(
                    rawPageTexts = pageTexts,
                    sourceName = sourceName,
                    totalPagesChecked = totalToScan,
                    scannedPages = scannedPages,
                    garbledPages = garbledPages,
                    examCategory = examCategory,
                    subjects = subjects,
                    microthemes = microthemes,
                    existingQuestions = existingQuestions
                )
            } finally {
                runCatching { doc.close() }
            }
        }

        suspend fun combinePagesAndParse(
            rawPageTexts: List<Pair<Int, String>>,
            sourceName: String,
            totalPagesChecked: Int = rawPageTexts.size,
            scannedPages: List<Int> = emptyList(),
            garbledPages: List<Int> = emptyList(),
            examCategory: String = OfflineExamCategory.UPSC.code,
            subjects: List<SubjectEntity> = emptyList(),
            microthemes: List<MicrothemeEntity> = emptyList(),
            existingQuestions: List<PyqQuestionEntity> = emptyList()
        ): PdfExtractionOutcome {
            val pageTexts = rawPageTexts.map { (p, txt) -> p to OfflineBulkTextCleaner.cleanBulkText(txt) }
            val combinedBuilder = StringBuilder()
            val pageMarkers = linkedMapOf<IntRange, Int>()
            val crossPageOffsets = mutableSetOf<Int>()

            for ((idx, pair) in pageTexts.withIndex()) {
                val (pageNum, cleanPage) = pair
                val startOffset = combinedBuilder.length
                combinedBuilder.append(cleanPage)
                val endOffset = combinedBuilder.length
                pageMarkers[startOffset..endOffset] = pageNum

                if (idx < pageTexts.lastIndex) {
                    val lastLine = cleanPage.lines().lastOrNull().orEmpty().trim()
                    val nextFirstLine = pageTexts[idx + 1].second.lines().firstOrNull().orEmpty().trim()
                    val nextStartsNewQuestion = Regex("^(?:Q\\.?\\s*\\d+|Ques\\.?\\s*\\d+|Question\\s+\\d+|પ્રશ્ન\\s*[\\d૦-૯]+|प्रश्न\\s*[\\d०-९]+|\\d{1,3}[.)]\\s+)")
                        .containsMatchIn(nextFirstLine)
                    if (!nextStartsNewQuestion || lastLine.endsWith(",") || !lastLine.endsWith(".")) {
                        crossPageOffsets.add(endOffset)
                    }
                    combinedBuilder.append("\n")
                }
            }

            val drafts = OfflinePyqParsers.parseNormalBulkText(
                rawText = combinedBuilder.toString(),
                applyTextCleaner = false,
                defaultExamCategory = examCategory,
                defaultSourceLabel = sourceName,
                defaultPageNumber = pageTexts.first().first,
                pageMarkers = pageMarkers,
                crossPageBoundaryOffsets = crossPageOffsets,
                subjects = subjects,
                microthemes = microthemes,
                existingQuestions = existingQuestions,
                importMode = "PDF_TEXT"
            ).mapIndexed { i, d ->
                d.copy(tempId = "pdf_${d.pageNumber}_${i}_${UUID.randomUUID().toString().take(5)}")
            }

            val summaryMsg = buildString {
                append("${drafts.size} પ્રશ્નો પસંદ કરેલ ${pageTexts.size} પૃષ્ઠોમાંથી મળ્યા.")
                if (scannedPages.isNotEmpty()) {
                    append(" (${scannedPages.size} સ્કેન/ખાલી પૃષ્ઠો OCR વગર અવગણ્યા)")
                }
            }

            return PdfExtractionOutcome(
                sourceName = sourceName,
                totalPagesChecked = totalPagesChecked,
                drafts = drafts,
                scannedOrEmptyPages = scannedPages,
                garbledEncodingPages = garbledPages,
                statusMessage = summaryMsg
            )
        }

        private fun looksGarbledEncoding(text: String): Boolean {
            val badCombos = Regex("्[ािीुूेैोौ]|[क-ह]्\\s").findAll(text).count()
            val replacementChars = text.count { it == '\uFFFD' }
            return badCombos >= 6 || replacementChars >= 8
        }
    }

    private fun resolveFileName(uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && nameIndex >= 0) {
                return cursor.getString(nameIndex) ?: "imported_pyq.pdf"
            }
        }
        return uri.lastPathSegment ?: "imported_pyq.pdf"
    }
}
