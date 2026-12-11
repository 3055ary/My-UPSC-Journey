package com.example.data.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.SubjectEntity
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class ExtractedPyqCandidate(
    val tempId: String,
    val questionText: String,
    val optionA: String,
    val optionB: String,
    val optionC: String,
    val optionD: String,
    val correctOption: String, // "A", "B", "C", "D", or ""
    val explanation: String,
    val examYear: Int,
    val suggestedSubjectId: Long?,
    val sourcePdfName: String,
    val sourcePageNumber: Int,
    val verificationStatus: String, // VERIFIED, NEEDS_REVIEW, UNVERIFIED
    val selected: Boolean = true
)

data class PdfExtractionPreviewResult(
    val sourcePdfName: String,
    val totalPagesScanned: Int,
    val candidates: List<ExtractedPyqCandidate>,
    val failedPages: List<Int>,
    val requiringReviewCount: Int,
    val usedOcrPages: List<Int>
)

class PyqPdfImporter(private val context: Context) {

    private class ColumnAwareTextStripper : PDFTextStripper() {
        private val items = mutableListOf<Triple<Float, Float, String>>() // x, y, char

        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            if (textPositions == null) return
            for (tp in textPositions) {
                items.add(Triple(tp.xDirAdj, tp.yDirAdj, tp.unicode))
            }
        }

        fun extractOrderedColumns(pageWidth: Float, twoColumn: Boolean): String {
            if (items.isEmpty()) return ""
            val mid = pageWidth * 0.49f
            val columns = if (twoColumn) {
                listOf(
                    items.filter { it.first < mid },
                    items.filter { it.first >= mid }
                )
            } else {
                listOf(items)
            }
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

    suspend fun extractFromPdfUri(
        uri: Uri,
        subjects: List<SubjectEntity>,
        startPage: Int = 1,
        maxPages: Int = 25,
        preferOcrFallback: Boolean = true,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): PdfExtractionPreviewResult = withContext(Dispatchers.IO) {
        val fileName = resolveFileName(uri)
        val candidates = mutableListOf<ExtractedPyqCandidate>()
        val failedPages = mutableListOf<Int>()
        val usedOcrPages = mutableListOf<Int>()

        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
        val renderer = pfd?.let { runCatching { PdfRenderer(it) }.getOrNull() }

        val pdfBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("PDF ફાઇલ ખોલી શકાઈ નહીં")

        val doc = PDDocument.load(pdfBytes)
        var currentYear = 0

        try {
            val totalDocPages = doc.numberOfPages
            val first = startPage.coerceIn(1, totalDocPages)
            val last = (first + maxPages - 1).coerceAtMost(totalDocPages)
            val totalToProcess = (last - first + 1).coerceAtLeast(1)

            for (pageNum in first..last) {
                onProgress(pageNum - first + 1, totalToProcess)
                var pageText = ""
                var pageOk = false

                runCatching {
                    val pdPage = doc.getPage(pageNum - 1)
                    val pageWidth = pdPage.mediaBox?.width ?: 612f
                    val stripper = ColumnAwareTextStripper().apply {
                        this.startPage = pageNum
                        this.endPage = pageNum
                        sortByPosition = true
                    }
                    stripper.getText(doc)
                    val extracted = stripper.extractOrderedColumns(pageWidth, twoColumn = true)
                    if (extracted.isNotBlank() && !looksGarbledDevanagari(extracted)) {
                        pageText = extracted
                        pageOk = true
                    }
                }

                if ((!pageOk || pageText.length < 40) && preferOcrFallback && renderer != null) {
                    val ocrText = runCatching { ocrPdfPageColumns(renderer, pageNum - 1) }.getOrNull().orEmpty()
                    if (ocrText.isNotBlank()) {
                        pageText = ocrText
                        pageOk = true
                        usedOcrPages.add(pageNum)
                    }
                }

                if (!pageOk || pageText.isBlank()) {
                    failedPages.add(pageNum)
                    continue
                }

                val detectedYear = detectYearHeader(pageText)
                if (detectedYear != 0) currentYear = detectedYear

                val parsedOnPage = parseQuestionsFromPageText(
                    pageText = pageText,
                    pageNumber = pageNum,
                    sourcePdfName = fileName,
                    defaultYear = currentYear,
                    subjects = subjects
                )
                if (parsedOnPage.isEmpty() && pageText.contains(Regex("\\([a-dA-D]\\)"))) {
                    failedPages.add(pageNum)
                } else {
                    candidates.addAll(parsedOnPage)
                }
            }

            PdfExtractionPreviewResult(
                sourcePdfName = fileName,
                totalPagesScanned = totalToProcess,
                candidates = candidates,
                failedPages = failedPages,
                requiringReviewCount = candidates.count { it.verificationStatus != "VERIFIED" },
                usedOcrPages = usedOcrPages
            )
        } finally {
            runCatching { doc.close() }
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
        }
    }

    private suspend fun ocrPdfPageColumns(renderer: PdfRenderer, pageIndex: Int): String {
        if (pageIndex < 0 || pageIndex >= renderer.pageCount) return ""
        val page = renderer.openPage(pageIndex)
        val scale = 2
        val fullW = page.width * scale
        val fullH = page.height * scale
        val bitmap = Bitmap.createBitmap(fullW, fullH, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        page.close()

        val recognizer = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
        val leftBmp = Bitmap.createBitmap(bitmap, 0, 0, fullW / 2, fullH)
        val rightBmp = Bitmap.createBitmap(bitmap, fullW / 2, 0, fullW - (fullW / 2), fullH)

        val leftText = recognizeBitmap(recognizer, leftBmp)
        val rightText = recognizeBitmap(recognizer, rightBmp)

        bitmap.recycle()
        leftBmp.recycle()
        rightBmp.recycle()
        recognizer.close()

        return "$leftText\n$rightText"
    }

    private suspend fun recognizeBitmap(
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
        bitmap: Bitmap
    ): String = suspendCancellableCoroutine { cont ->
        val img = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(img)
            .addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result.text)
            }
            .addOnFailureListener { err ->
                if (cont.isActive) cont.resumeWithException(err)
            }
    }

    private fun looksGarbledDevanagari(text: String): Boolean {
        // Legacy PageMaker/CorelDraw Mukta CMap produces patterns like "्ा", "रक", "शिलरावरास्ु"
        val badCombos = Regex("्[ािीुूेैोौ]|[क-ह]्\\s").findAll(text).count()
        return badCombos >= 4
    }

    private fun detectYearHeader(text: String): Int {
        val m = Regex("(?:^|\\n)\\s*(201[3-9]|202[0-6])\\s*(?:\\n|$)").find(text)
        return m?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }

    private fun guessSubjectId(text: String, subjects: List<SubjectEntity>): Long? {
        val lower = text.lowercase()
        val matchName = when {
            lower.contains("संविधान") || lower.contains("संसद") || lower.contains("राज्यपाल") || lower.contains("parliament") || lower.contains("constitution") -> "Polity"
            lower.contains("बैंक") || lower.contains("मुद्रा") || lower.contains("जीडीपी") || lower.contains("rbi") || lower.contains("fiscal") || lower.contains("inflation") -> "Economics"
            lower.contains("नदी") || lower.contains("पर्वत") || lower.contains("मानसून") || lower.contains("भूगोल") || lower.contains("river") || lower.contains("ocean") -> "Geography"
            lower.contains("जैव") || lower.contains("प्रदूषण") || lower.contains("राष्ट्रीय उद्यान") || lower.contains("पर्यावरण") || lower.contains("iucn") || lower.contains("species") -> "Environment"
            lower.contains("गुफा") || lower.contains("बौद्ध") || lower.contains("जैन") || lower.contains("मन्दिर") || lower.contains("चैत्य") -> "Art & Culture"
            lower.contains("कांग्रेस") || lower.contains("आन्दोलन") || lower.contains("गाँधी") || lower.contains("अधिनियम") || lower.contains("गवर्नर जनरल") -> "Modern History"
            lower.contains("डीएनए") || lower.contains("उपग्रह") || lower.contains("इसरो") || lower.contains("प्रौद्योगिकी") || lower.contains("vaccine") -> "Science & Technology"
            lower.contains("कृषि") || lower.contains("फसल") || lower.contains("मृदा") || lower.contains("सिंचाई") -> "Agriculture"
            else -> null
        } ?: return null
        return subjects.find { it.name.equals(matchName, ignoreCase = true) }?.id
    }

    fun parseQuestionsFromPageText(
        pageText: String,
        pageNumber: Int,
        sourcePdfName: String,
        defaultYear: Int,
        subjects: List<SubjectEntity>
    ): List<ExtractedPyqCandidate> {
        val cleaned = pageText.replace("\r", "")
        // Split on numbered question headers like "1.  " or "12. " when followed by text and options
        val qStartRegex = Regex("(?m)^\\s*(\\d{1,3})\\.\\s+(?=[^\\d])")
        val matches = qStartRegex.findAll(cleaned).toList()
        val results = mutableListOf<ExtractedPyqCandidate>()

        for (i in matches.indices) {
            val start = matches[i].range.first
            val end = if (i + 1 < matches.size) matches[i + 1].range.first else cleaned.length
            val block = cleaned.substring(start, end).trim()
            if (!block.contains(Regex("\\([aA]\\)|\\([bB]\\)"))) continue

            val optARegex = Regex("\\([aA]\\)\\s*([^\\n]+(?:\\n(?!\\([bBcCdD]\\)|उत्तर\\.|Ans\\.).*)*)")
            val optBRegex = Regex("\\([bB]\\)\\s*([^\\n]+(?:\\n(?!\\([cCdD]\\)|उत्तर\\.|Ans\\.).*)*)")
            val optCRegex = Regex("\\([cC]\\)\\s*([^\\n]+(?:\\n(?!\\([dD]\\)|उत्तर\\.|Ans\\.).*)*)")
            val optDRegex = Regex("\\([dD]\\)\\s*([^\\n]+(?:\\n(?!उत्तर\\.|Ans\\.|Answer).*)?)")

            val firstOptIdx = optARegex.find(block)?.range?.first ?: continue
            val stem = block.substring(0, firstOptIdx)
                .replace(Regex("^\\d{1,3}\\.\\s*"), "")
                .trim()

            val optA = optARegex.find(block)?.groupValues?.get(1)?.replace("\n", " ")?.trim().orEmpty()
            val optB = optBRegex.find(block)?.groupValues?.get(1)?.replace("\n", " ")?.trim().orEmpty()
            val optC = optCRegex.find(block)?.groupValues?.get(1)?.replace("\n", " ")?.trim().orEmpty()
            val optD = optDRegex.find(block)?.groupValues?.get(1)?.replace("\n", " ")?.trim().orEmpty()

            val ansMatch = Regex("(?:उत्तर\\.?|Ans\\.?|Answer)\\s*[:\\.]?\\s*\\(?([a-dA-D])\\)?").find(block)
            val correctOpt = ansMatch?.groupValues?.get(1)?.uppercase().orEmpty()

            val explanation = if (ansMatch != null) {
                block.substring(ansMatch.range.last + 1).trim().take(1200)
            } else ""

            val status = when {
                optA.isBlank() || optB.isBlank() || optC.isBlank() || optD.isBlank() -> "NEEDS_REVIEW"
                correctOpt.isBlank() -> "UNVERIFIED"
                else -> "VERIFIED"
            }

            results.add(
                ExtractedPyqCandidate(
                    tempId = "${pageNumber}_$i",
                    questionText = stem,
                    optionA = optA,
                    optionB = optB,
                    optionC = optC,
                    optionD = optD,
                    correctOption = correctOpt,
                    explanation = explanation,
                    examYear = defaultYear,
                    suggestedSubjectId = guessSubjectId(stem, subjects),
                    sourcePdfName = sourcePdfName,
                    sourcePageNumber = pageNumber,
                    verificationStatus = status
                )
            )
        }
        return results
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
