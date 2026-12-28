package com.example.data.pyqimport

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.SubjectEntity
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import android.graphics.Bitmap
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.UUID

/**
 * A picture in a PYQ PDF worth keeping with its question: big enough to be a map, diagram, table
 * or photograph. Company logos, separators and bullet glyphs fall below these thresholds.
 */
internal fun isUsablePdfImage(width: Int, height: Int): Boolean =
    width >= 220 && height >= 140 && width.toLong() * height >= 45_000L

class OfflinePdfTextExtractor(private val context: Context) {

    private class ColumnAwareTextStripper : PDFTextStripper() {
        private data class GlyphItem(
            val x: Float,
            val endX: Float,
            val y: Float,
            val fontSize: Float,
            val text: String
        )

        private val items = mutableListOf<GlyphItem>()

        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            if (textPositions == null) return
            for (tp in textPositions) {
                items.add(
                    GlyphItem(
                        x = tp.xDirAdj,
                        endX = tp.xDirAdj + tp.widthDirAdj.coerceAtLeast(0f),
                        y = tp.yDirAdj,
                        fontSize = tp.fontSizeInPt.takeIf { it > 0f } ?: 10f,
                        text = tp.unicode
                    )
                )
            }
        }

        fun extractOrderedText(pageWidth: Float): String {
            if (items.isEmpty()) return ""
            val mid = pageWidth * 0.49f
            val leftItems = items.filter { it.x < mid }
            val rightItems = items.filter { it.x >= mid }

            // Heuristic: treat as 2-column only if both columns have substantial balanced text
            // and lines don't continuously span across the midline.
            val groupedAll = items.groupBy { (it.y / 5f).toInt() }
            val linesAcrossMid = groupedAll.values.count { lineChars ->
                val minX = lineChars.minOfOrNull { it.x } ?: 0f
                val maxX = lineChars.maxOfOrNull { it.x } ?: 0f
                minX < mid * 0.7f && maxX > mid * 1.25f
            }
            val totalLineCount = groupedAll.size.coerceAtLeast(1)
            val isTwoColumn = leftItems.size >= 40 && rightItems.size >= 40 &&
                (linesAcrossMid.toFloat() / totalLineCount.toFloat()) < 0.35f

            val columns = if (isTwoColumn) listOf(leftItems, rightItems) else listOf(items)
            val sb = StringBuilder()
            for (col in columns) {
                if (col.isEmpty()) continue
                val lines = col.groupBy { (it.y / 4f).toInt() }.toSortedMap()
                for ((_, chars) in lines) {
                    val sorted = chars.sortedBy { it.x }
                    val lineSb = StringBuilder()
                    var prev: GlyphItem? = null
                    for (g in sorted) {
                        val p = prev
                        if (p != null) {
                            val gap = g.x - p.endX
                            val gapThreshold = maxOf(minOf(p.fontSize, g.fontSize) * 0.25f, 1.5f)
                            val prevEndsWs = p.text.isNotEmpty() && p.text.last().isWhitespace()
                            val curStartsWs = g.text.isNotEmpty() && g.text.first().isWhitespace()
                            if (gap > gapThreshold && !prevEndsWs && !curStartsWs) {
                                lineSb.append(' ')
                            }
                        }
                        lineSb.append(g.text)
                        prev = g
                    }
                    val lineText = lineSb.toString().trim()
                    if (lineText.isNotBlank()) {
                        sb.appendLine(lineText)
                    }
                }
            }
            return sb.toString()
        }
    }

    /** Page → saved image files, produced by [extractImagesFromUri]. */
    data class PageImageScan(
        val fileName: String,
        val imagesByPage: Map<Int, List<String>>,
        val totalImages: Int
    )

    /**
     * Saves the meaningful pictures (maps, diagrams, tables-as-images, photos) of the requested
     * pages into app-private storage so they can travel with the questions printed on that page.
     */
    suspend fun extractImagesFromUri(
        uri: Uri,
        startPage: Int = 1,
        endPage: Int = Int.MAX_VALUE,
        onProgress: suspend (Int, Int) -> Unit = { _, _ -> }
    ): PageImageScan = withContext(Dispatchers.IO) {
        runCatching { PDFBoxResourceLoader.init(context.applicationContext) }
        val fileName = resolveFileName(uri)
        val pdfBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("PDF ફાઇલ ખોલી શકાઈ નહીં")
        extractImagesFromBytes(
            pdfBytes = pdfBytes,
            sourceName = fileName,
            startPage = startPage,
            endPage = endPage,
            onProgress = onProgress,
            outputDir = File(context.filesDir, "pyq_pdf_images")
        )
    }

    /** Raw per-page scan result, before any question parsing. */
    data class PageTextScan(
        val fileName: String,
        val pageTexts: List<Pair<Int, String>>,
        val scannedPages: List<Int>,
        val garbledPages: List<Int>,
        val totalPagesChecked: Int
    )

    /**
     * Extracts the text layer of every requested page without trying to understand it. Used by the
     * Microthemes-PDF importer, which has its own deterministic parser.
     */
    suspend fun extractPageTextsFromUri(
        uri: Uri,
        startPage: Int = 1,
        endPage: Int = Int.MAX_VALUE,
        onProgress: suspend (Int, Int) -> Unit = { _, _ -> }
    ): PageTextScan = withContext(Dispatchers.IO) {
        runCatching { PDFBoxResourceLoader.init(context.applicationContext) }
        val fileName = resolveFileName(uri)
        val pdfBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("PDF ફાઇલ ખોલી શકાઈ નહીં")
        extractPageTextsFromBytes(pdfBytes, fileName, startPage, endPage, onProgress)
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

            val rawPageTexts = mutableListOf<Pair<Int, String>>()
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
                    else -> {
                        val sanitized = extracted.replace('\uFFFD', ' ')
                        rawPageTexts.add(pageNum to sanitized)
                    }
                }
            }
            // Detect running headers/footers/watermarks across ALL pages (not just within 1 page!)
            val crossPageNoise = PyqOptionAndNoiseSanitizer.detectRepeatedNoiseLines(rawPageTexts.map { it.second })
            for ((pageNum, sanitized) in rawPageTexts) {
                pageTexts.add(pageNum to OfflineBulkTextCleaner.cleanBulkText(sanitized, crossPageNoise))
            }

            if (pageTexts.isEmpty()) {
                val msg = when {
                    scannedPages.isNotEmpty() && garbledPages.isEmpty() ->
                        "આ PDF સ્કેન કરેલ અથવા Image-Only લાગે છે (${scannedPages.size} પૃષ્ઠોમાં પસંદ કરી શકાય તેવો ટેક્સ્ટ નથી). આ ઑફલાઇન મોડ OCR વાપરતો નથી — નીચેથી 'AI Vision થી આ PDF કાઢો' દબાવો અથવા Bulk Text Paste વાપરો."
                    garbledPages.isNotEmpty() && scannedPages.isEmpty() ->
                        "આ PDF માં અસુસંગત/જૂનું ફોન્ટ એન્કોડિંગ મળ્યું છે (${garbledPages.size} પૃષ્ઠો). નીચેથી 'AI Vision થી આ PDF કાઢો (Mode 0)' દબાવો — AI અક્ષરેઅક્ષર સચોટ વાંચી લેશે! (અથવા Bulk Text Paste વાપરો.)"
                    garbledPages.isNotEmpty() && scannedPages.isNotEmpty() ->
                        "આ PDF માં ${scannedPages.size} સ્કેન/ખાલી અને ${garbledPages.size} જૂના ફોન્ટ એન્કોડિંગ પૃષ્ઠો મળ્યા છે. નીચેથી 'AI Vision થી આ PDF કાઢો (Mode 0)' દબાવો."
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

        suspend fun extractImagesFromBytes(
            pdfBytes: ByteArray,
            sourceName: String,
            startPage: Int = 1,
            endPage: Int = Int.MAX_VALUE,
            onProgress: suspend (Int, Int) -> Unit = { _, _ -> },
            outputDir: File? = null
        ): PageImageScan {
            val doc = PDDocument.load(pdfBytes)
            val byPage = linkedMapOf<Int, MutableList<String>>()
            val seen = HashSet<String>()
            var total = 0
            try {
                val totalDocPages = doc.numberOfPages.coerceAtLeast(1)
                val first = startPage.coerceIn(1, totalDocPages)
                val last = endPage.coerceIn(first, totalDocPages)
                val totalToScan = (last - first + 1).coerceAtLeast(1)
                val dir = outputDir ?: File(System.getProperty("java.io.tmpdir") ?: ".", "pyq_pdf_images")
                for (pageNum in first..last) {
                    onProgress(pageNum - first + 1, totalToScan)
                    val resources = runCatching { doc.getPage(pageNum - 1).resources }.getOrNull() ?: continue
                    val names = runCatching { resources.xObjectNames.toList() }.getOrDefault(emptyList())
                    var perPage = 0
                    for (name in names) {
                        if (perPage >= 4) break
                        val xobj = runCatching { resources.getXObject(name) as? PDImageXObject }.getOrNull() ?: continue
                        val w = runCatching { xobj.width }.getOrDefault(0)
                        val h = runCatching { xobj.height }.getOrDefault(0)
                        if (!isUsablePdfImage(w, h)) continue
                        if (!seen.add("${w}x$h")) continue
                        val bitmap = runCatching { xobj.image }.getOrNull() ?: continue
                        val targetDir = File(dir, "pdf_images").apply { mkdirs() }
                        val out = File(targetDir, "p${pageNum}_${total + 1}.jpg")
                        val ok = runCatching {
                            out.outputStream().use { stream ->
                                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, stream)
                            }
                        }.getOrDefault(false)
                        if (!bitmap.isRecycled) runCatching { bitmap.recycle() }
                        if (!ok) continue
                        byPage.getOrPut(pageNum) { mutableListOf() }.add(out.absolutePath)
                        perPage++
                        total++
                    }
                }
                return PageImageScan(
                    fileName = sourceName,
                    imagesByPage = byPage.mapValues { it.value.toList() },
                    totalImages = total
                )
            } finally {
                runCatching { doc.close() }
            }
        }

        suspend fun extractPageTextsFromBytes(
            pdfBytes: ByteArray,
            sourceName: String,
            startPage: Int = 1,
            endPage: Int = Int.MAX_VALUE,
            onProgress: suspend (Int, Int) -> Unit = { _, _ -> }
        ): PageTextScan {
            val doc = PDDocument.load(pdfBytes)
            val scannedPages = mutableListOf<Int>()
            val garbledPages = mutableListOf<Int>()
            val rawPageTexts = mutableListOf<Pair<Int, String>>()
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
                        else -> rawPageTexts.add(pageNum to extracted.replace('\uFFFD', ' '))
                    }
                }
                val crossPageNoise = PyqOptionAndNoiseSanitizer.detectRepeatedNoiseLines(rawPageTexts.map { it.second })
                val cleaned = rawPageTexts.map { (p, txt) ->
                    p to OfflineBulkTextCleaner.cleanBulkText(txt, crossPageNoise)
                }
                return PageTextScan(
                    fileName = sourceName,
                    pageTexts = cleaned,
                    scannedPages = scannedPages,
                    garbledPages = garbledPages,
                    totalPagesChecked = totalToScan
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
            val crossPageNoise = PyqOptionAndNoiseSanitizer.detectRepeatedNoiseLines(rawPageTexts.map { it.second })
            val pageTexts = rawPageTexts.map { (p, txt) ->
                p to OfflineBulkTextCleaner.cleanBulkText(txt.replace('\uFFFD', ' '), crossPageNoise)
            }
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
                    val nextStartsNewQuestion = Regex("^(?:Q\\.?\\s*\\d+|Ques\\.?\\s*\\d+|Question\\s+\\d+|પ્રશ્ન\\s*[\\d૦-૯]+|प्रश्न\\s*[\\d०-९]+|\\d+[.)]\\s+)")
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
                importMode = "PDF_TEXT",
                preserveVerbatim = true
            ).mapIndexed { i, d ->
                d.copy(tempId = "pdf_${d.pageNumber}_${i}_${UUID.randomUUID().toString().take(5)}")
            }

            val summaryMsg = buildString {
                append("${drafts.size} પ્રશ્નો પસંદ કરેલ ${pageTexts.size} પૃષ્ઠોમાંથી મળ્યા.")
                if (scannedPages.isNotEmpty()) {
                    append(" (${scannedPages.size} સ્કેન/ખાલી પૃષ્ઠો OCR વગર અવગણ્યા)")
                }
                if (garbledPages.isNotEmpty()) {
                    append(" (${garbledPages.size} જૂના ફોન્ટ એન્કોડિંગ પૃષ્ઠો માટે 'AI Vision' વાપરો)")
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

        internal fun looksGarbledEncoding(text: String): Boolean {
            val nonWs = text.count { !it.isWhitespace() }.coerceAtLeast(1)
            val meaningfulChars = text.count { it.isLetterOrDigit() }
            val replacementChars = text.count { it == '\uFFFD' }
            if (replacementChars >= 8 && replacementChars.toFloat() / nonWs > 0.05f) return true
            if (meaningfulChars < 40 && replacementChars >= 5) return true

            // Impossible virama+matra sequences from broken legacy CMap (avoid false-positives on valid word-final halant like संसद् / अर्थात्)
            val brokenViramaMatra = Regex("्[ािीुूेैोौ]|્[ાિીુૂેૈોૌ]").findAll(text).count()
            if (brokenViramaMatra >= 4) return true

            // KrutiDev/Shree-Lipi Latin-1 extended junk density inside letter text
            val totalLetters = text.count { it.isLetter() }.coerceAtLeast(1)
            val suspiciousSymbols = text.count {
                it in setOf(
                    'Æ', 'Ç', 'É', 'Í', 'Ñ', 'Õ', 'Ö', 'Ø', 'Ü', 'ß',
                    'å', 'ç', 'è', 'î', 'ï', 'ñ', 'ò', 'ô', 'ö', 'ù',
                    'û', 'ü', 'ÿ', '¤', '¥', '¦', '§', '¨', '©', 'ª',
                    '«', '¬', '®', '¯', '°', '±', '²', '³', '´', 'µ',
                    '¶', '·', '¸', '¹', 'º', '»'
                )
            }
            return suspiciousSymbols >= 8 && (suspiciousSymbols.toFloat() / totalLetters) > 0.05f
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
