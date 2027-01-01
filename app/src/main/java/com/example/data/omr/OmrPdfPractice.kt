package com.example.data.omr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.data.library.PdfThumbnailAndFileManager
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.rendering.PDFRenderer as PdfBoxPageRenderer
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A question-paper PDF copied into app-private storage for OMR practice. */
data class OmrPdfAttachment(
    val filePath: String,
    val displayName: String,
    val pageCount: Int,
    // Best-effort text-layer detection (0 when the PDF is scanned/garbled or
    // no reliable question sequence was found). [questionPageMap] keys are the
    // printed question numbers; values are 0-based PDF page indices.
    val detectedStartQuestionNumber: Int = 1,
    val detectedQuestionCount: Int = 0,
    val questionPageMap: Map<Int, Int> = emptyMap()
)

/**
 * Result of scanning a PDF's text layer for a continuous printed question
 * sequence. Page indices are 0-based, matching `PdfRenderer`/`pdfPage` state.
 */
data class PdfQuestionDetection(
    val startQuestionNumber: Int,
    val questionCount: Int,
    val pageByQuestion: Map<Int, Int>
)

/**
 * One freehand ink stroke drawn over a PDF page: [points] are normalized
 * `0..1` x/y pairs against the displayed page box, so strokes stay aligned
 * across screen sizes and rotations. Highlighter strokes are simply thick,
 * translucent strokes (`highlighter = true`, larger [widthDp], lower [alpha]).
 */
data class PdfInkStroke(
    val page: Int,
    val color: String,
    val alpha: Float,
    val widthDp: Float,
    val highlighter: Boolean,
    val points: List<Float>
)

/**
 * Storage, page rendering and ink persistence for the PDF practice mode of
 * the OMR sheet. The PDF bytes are copied into `filesDir/omr_practice_pdfs`
 * at selection time (content URIs from the picker are not reliable later),
 * and ink strokes are persisted inside the sheet's `pdfAnnotationsJson`.
 */
object OmrPdfPractice {

    private const val PDF_DIR_NAME = "omr_practice_pdfs"
    const val PEN_WIDTH_DP = 3.5f
    const val HIGHLIGHTER_WIDTH_DP = 18f
    /** Upper bound for the one-off text-layer scan at attach time. */
    const val MAX_DETECTION_PAGES = 300
    /** A detected sequence shorter than this is treated as unreliable. */
    const val MIN_RELIABLE_DETECTED_QUESTIONS = 10

    // ── Ink codec ────────────────────────────────────────────────────────────

    fun encodeStrokes(strokes: List<PdfInkStroke>): String = JSONArray().also { arr ->
        strokes.filter { it.points.size >= 2 }.forEach { s ->
            val pts = JSONArray()
            s.points.forEach { pts.put(it.coerceIn(0f, 1f).toDouble()) }
            arr.put(
                JSONObject()
                    .put("p", s.page.coerceAtLeast(0))
                    .put("c", s.color)
                    .put("a", s.alpha.coerceIn(0.05f, 1f).toDouble())
                    .put("w", s.widthDp.coerceIn(0.5f, 64f).toDouble())
                    .put("h", if (s.highlighter) 1 else 0)
                    .put("pts", pts)
            )
        }
    }.toString()

    fun decodeStrokes(json: String): List<PdfInkStroke> {
        if (json.isBlank() || json == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val pts = o.optJSONArray("pts") ?: return@mapNotNull null
                if (pts.length() < 2) return@mapNotNull null
                val points = (0 until pts.length()).map { pts.optDouble(it, 0.0).toFloat() }
                PdfInkStroke(
                    page = o.optInt("p", 0).coerceAtLeast(0),
                    color = o.optString("c", "#E53935"),
                    alpha = if (o.has("a")) o.optDouble("a", 1.0).toFloat() else 1f,
                    widthDp = if (o.has("w")) o.optDouble("w", PEN_WIDTH_DP.toDouble()).toFloat() else PEN_WIDTH_DP,
                    highlighter = o.optInt("h", 0) == 1,
                    points = points
                )
            }
        }.getOrDefault(emptyList())
    }

    fun strokesForPage(strokes: List<PdfInkStroke>, page: Int): List<PdfInkStroke> =
        strokes.filter { it.page == page }

    // ── Question → page mapping ──────────────────────────────────────────────
    // Stored as a JSON object {"1":0,"26":2,...} (question number → 0-based
    // page). Manual edits may be sparse anchors (only where the page changes);
    // [pageForQuestion] resolves a question to the nearest anchor at or before
    // it, so both complete detected maps and sparse manual maps work.

    /** Normalises Gujarati/Devanagari/Bengali digits to ASCII 0-9. */
    fun normalizeIndicDigits(text: String): String {
        if (text.none { it.code > 127 }) return text
        val digitMap = HashMap<Char, Char>()
        listOf(
            "૦૧૨૩૪૫૬૭૮૯", // Gujarati
            "०१२३४५६७८९", // Devanagari
            "০১২৩৪৫৬৭৮৯" // Bengali
        ).forEach { digits ->
            digits.forEachIndexed { idx, ch -> digitMap[ch] = '0' + idx }
        }
        if (digitMap.isEmpty()) return text
        return buildString(text.length) {
            text.forEach { ch -> append(digitMap[ch] ?: ch) }
        }
    }

    fun encodeQuestionPageMap(map: Map<Int, Int>): String {
        if (map.isEmpty()) return "{}"
        val obj = JSONObject()
        map.entries.sortedBy { it.key }.forEach { (qNo, page) ->
            if (qNo > 0 && page >= 0) obj.put(qNo.toString(), page)
        }
        return obj.toString()
    }

    fun decodeQuestionPageMap(json: String): Map<Int, Int> {
        if (json.isBlank() || json == "{}") return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            buildMap {
                obj.keys().forEach { key ->
                    val qNo = key.toIntOrNull() ?: return@forEach
                    val page = obj.optInt(key, -1)
                    if (qNo > 0 && page >= 0) put(qNo, page)
                }
            }
        }.getOrDefault(emptyMap())
    }

    /**
     * Parses a manual mapping typed by the user in display (1-based) page
     * numbers, e.g. `1=1, 26=3, 51=5`. Stored values are converted to 0-based.
     */
    fun parseQuestionPageMapText(text: String, totalPages: Int): Map<Int, Int> {
        val normalized = normalizeIndicDigits(text)
        val result = linkedMapOf<Int, Int>()
        Regex("""(\d{1,3})\s*[:=]\s*(\d{1,4})""").findAll(normalized).forEach { match ->
            val qNo = match.groupValues[1].toIntOrNull() ?: return@forEach
            val displayPage = match.groupValues[2].toIntOrNull() ?: return@forEach
            if (qNo >= 1 && displayPage >= 1 && (totalPages <= 0 || displayPage <= totalPages)) {
                result[qNo] = displayPage - 1
            }
        }
        return result
    }

    /** Expands sparse anchors into a complete question → page map. */
    fun expandQuestionPageMap(
        anchors: Map<Int, Int>,
        questionNumbers: Collection<Int>
    ): Map<Int, Int> {
        if (anchors.isEmpty()) return emptyMap()
        val sortedAnchors = anchors.entries.sortedBy { it.key }
        return questionNumbers.sorted().mapNotNull { qNo ->
            val anchor = sortedAnchors.lastOrNull { it.key <= qNo } ?: return@mapNotNull null
            qNo to anchor.value
        }.toMap()
    }

    /** Compact editable anchor text for a map, e.g. `1=1, 24=2, 49=3` (1-based pages). */
    fun questionPageMapToAnchorText(map: Map<Int, Int>): String {
        val parts = mutableListOf<String>()
        var previousPage: Int? = null
        map.entries.sortedBy { it.key }.forEach { (qNo, page) ->
            if (previousPage == null || page != previousPage) {
                parts += "$qNo=${page + 1}"
                previousPage = page
            }
        }
        return parts.joinToString(", ")
    }

    /** Resolves [qNo] to a 0-based page via exact or nearest-earlier anchor. */
    fun pageForQuestion(map: Map<Int, Int>, qNo: Int, totalPages: Int): Int? {
        if (map.isEmpty() || totalPages <= 0) return null
        val page = map[qNo]
            ?: map.entries.filter { it.key < qNo }.maxByOrNull { it.key }?.value
            ?: return null
        return page.takeIf { it in 0 until totalPages }
    }

    private data class QuestionCandidate(val number: Int, val page: Int, val offset: Int)

    private val questionCandidateRegex = Regex(
        """(?m)(?:^|\n)\s*(?:Q(?:uestion)?\.?\s*(\d{1,3})\s*[\.\)]|(\d{1,3})\s*[\.\)]|(?:પ્રશ્ન|प्रश्न|Question)\s*(\d{1,3})(?:\s*[\.:\)])?)\s+\S""",
        RegexOption.MULTILINE
    )

    /**
     * Finds the longest continuous printed question sequence (e.g. 1…100) in
     * already-extracted per-page texts, together with each question's page.
     * Returns null when no sequence of at least [MIN_RELIABLE_DETECTED_QUESTIONS]
     * consecutive numbers exists — scanned PDFs and papers whose numbering
     * could not be read reliably simply yield no suggestion, never a guess.
     */
    fun detectQuestionSequence(
        pageTexts: List<String>,
        minimumReliableCount: Int = MIN_RELIABLE_DETECTED_QUESTIONS
    ): PdfQuestionDetection? {
        val candidates = mutableListOf<QuestionCandidate>()
        pageTexts.forEachIndexed { pageIndex, rawText ->
            val text = normalizeIndicDigits(rawText)
            questionCandidateRegex.findAll(text).forEach { match ->
                val numberText = match.groups[1]?.value
                    ?: match.groups[2]?.value
                    ?: match.groups[3]?.value
                    ?: return@forEach
                val number = numberText.toIntOrNull() ?: return@forEach
                if (number in 1..999) {
                    candidates += QuestionCandidate(number = number, page = pageIndex, offset = match.range.first)
                }
            }
        }
        if (candidates.isEmpty()) return null
        candidates.sortWith(compareBy<QuestionCandidate> { it.page }.thenBy { it.offset })

        val starts = (listOf(1) + candidates.map { it.number }.distinct().take(100))
            .distinct()
        var best: PdfQuestionDetection? = null
        for (start in starts) {
            val map = linkedMapOf<Int, Int>()
            var expected = start
            for (candidate in candidates) {
                if (map.size >= 250) break
                if (candidate.number < expected) continue
                if (candidate.number > expected) break
                map[expected] = candidate.page
                expected++
            }
            val currentBest = best
            if (map.size >= minimumReliableCount &&
                (currentBest == null || map.size > currentBest.questionCount)
            ) {
                best = PdfQuestionDetection(
                    startQuestionNumber = start,
                    questionCount = map.size,
                    pageByQuestion = map
                )
            }
        }
        // Reliability guard: a mid-paper sub-run (e.g. 8…20 when 7 could not be
        // read) must not be suggested as the paper's start. Only a run from 1,
        // or from the smallest number found anywhere (papers starting at 101,
        // or whose Q1/Q2 live only as images), is trustworthy.
        val minCandidate = candidates.minOf { it.number }
        val winner = best
        return winner?.takeIf { it.startQuestionNumber == 1 || it.startQuestionNumber == minCandidate }
    }

    /** Extracts each page's text layer (first [MAX_DETECTION_PAGES] pages) and detects questions. */
    suspend fun detectQuestionsFromPdf(context: Context, file: File): PdfQuestionDetection? =
        withContext(Dispatchers.IO) {
            if (!file.exists() || file.length() <= 0L) return@withContext null
            runCatching {
                PDFBoxResourceLoader.init(context.applicationContext)
                PDDocument.load(file).use { doc ->
                    val stripper = PDFTextStripper().apply { sortByPosition = true }
                    val lastPage = min(doc.numberOfPages, MAX_DETECTION_PAGES)
                    val texts = ArrayList<String>(lastPage)
                    for (page in 0 until lastPage) {
                        stripper.startPage = page + 1
                        stripper.endPage = page + 1
                        texts += stripper.getText(doc)
                    }
                    detectQuestionSequence(texts)
                }
            }.getOrNull()
        }

    // ── File handling ────────────────────────────────────────────────────────

    /** Copies the picked PDF into app-private storage and counts its pages. */
    suspend fun copyPdfFromUri(context: Context, uri: Uri): OmrPdfAttachment? =
        withContext(Dispatchers.IO) {
            runCatching {
                val (displayName, _) = PdfThumbnailAndFileManager.resolveOriginalFileNameAndSize(context, uri)
                val dir = File(context.filesDir, PDF_DIR_NAME).apply { mkdirs() }
                val out = File(dir, "omr_${UUID.randomUUID()}.pdf")
                val input = if (uri.scheme.equals("file", ignoreCase = true) && !uri.path.isNullOrBlank()) {
                    File(uri.path!!).takeIf { it.exists() }?.inputStream()
                } else {
                    context.contentResolver.openInputStream(uri)
                } ?: return@runCatching null
                input.use { ins -> out.outputStream().use { outs -> ins.copyTo(outs) } }
                if (!out.exists() || out.length() <= 0L) {
                    out.delete()
                    return@runCatching null
                }
                val detection = detectQuestionsFromPdf(context, out)
                OmrPdfAttachment(
                    filePath = out.absolutePath,
                    displayName = displayName.ifBlank { "પ્રશ્નપત્ર.pdf" },
                    pageCount = countPages(out),
                    detectedStartQuestionNumber = detection?.startQuestionNumber ?: 1,
                    detectedQuestionCount = detection?.questionCount ?: 0,
                    questionPageMap = detection?.pageByQuestion ?: emptyMap()
                )
            }.getOrNull()
        }

    /** Page count via the native renderer, falling back to PDFBox. */
    suspend fun countPages(file: File): Int = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 0L) return@withContext 0
        val native = runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { it.pageCount }
            }
        }.getOrNull()
        if (native != null && native > 0) return@withContext native
        runCatching {
            PDDocument.load(file).use { it.numberOfPages }
        }.getOrDefault(native ?: 0)
    }

    // ── Page rendering ───────────────────────────────────────────────────────

    /**
     * Renders one page at roughly [targetWidthPx] wide (white-backed, aspect
     * preserved). Caller owns the returned bitmap and must recycle it.
     * Native PdfRenderer first; PDFBox fallback mirrors the library thumbnails.
     */
    suspend fun renderPage(
        context: Context,
        file: File,
        pageIndex: Int,
        targetWidthPx: Int
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 0L || pageIndex < 0) return@withContext null
        val targetW = targetWidthPx.coerceIn(320, 1800)

        val native = runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndex >= renderer.pageCount) return@use null
                    renderer.openPage(pageIndex).use { page ->
                        val srcW = page.width.coerceAtLeast(1)
                        val srcH = page.height.coerceAtLeast(1)
                        val targetH = max(1, (targetW.toFloat() * srcH / srcW).roundToInt())
                        val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        try {
                            Canvas(bitmap).drawColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bitmap
                        } catch (t: Throwable) {
                            bitmap.recycle()
                            throw t
                        }
                    }
                }
            }
        }.getOrNull()
        if (native != null) return@withContext native

        runCatching {
            PDFBoxResourceLoader.init(context.applicationContext)
            PDDocument.load(file).use { doc ->
                if (pageIndex >= doc.numberOfPages) return@use null
                val rendered = PdfBoxPageRenderer(doc).renderImageWithDPI(pageIndex, 180f)
                val targetH = max(1, (targetW.toFloat() * rendered.height / rendered.width.coerceAtLeast(1)).roundToInt())
                val scaled = if (rendered.width == targetW && rendered.height == targetH) {
                    rendered
                } else {
                    Bitmap.createScaledBitmap(rendered, targetW, targetH, true).also {
                        if (it !== rendered) rendered.recycle()
                    }
                }
                val whiteBack = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
                try {
                    val canvas = Canvas(whiteBack)
                    canvas.drawColor(Color.WHITE)
                    canvas.drawBitmap(scaled, 0f, 0f, null)
                    whiteBack
                } finally {
                    scaled.recycle()
                }
            }
        }.getOrNull()
    }

    /** Deletes the copied file when no remaining sheet references [path]. */
    fun deletePdfFileIfUnreferenced(path: String, remainingRefCount: Int) {
        if (path.isNotBlank() && remainingRefCount <= 0) {
            runCatching { File(path).delete() }
        }
    }
}
