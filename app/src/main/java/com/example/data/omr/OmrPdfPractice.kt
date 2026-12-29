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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/** A question-paper PDF copied into app-private storage for OMR practice. */
data class OmrPdfAttachment(
    val filePath: String,
    val displayName: String,
    val pageCount: Int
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
                OmrPdfAttachment(
                    filePath = out.absolutePath,
                    displayName = displayName.ifBlank { "પ્રશ્નપત્ર.pdf" },
                    pageCount = countPages(out)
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
