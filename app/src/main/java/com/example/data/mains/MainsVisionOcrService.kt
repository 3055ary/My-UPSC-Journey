package com.example.data.mains

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Play-Policy compliant image & PDF page loader for handwritten UPSC/GPSC Mains answer sheets.
 * Uses only PickVisualMedia / SAF OpenDocument URIs, validates PDFs up to 50 MB,
 * keeps inline Gemini payloads well below 20 MB, and persists copies locally for PDF/zoom viewing.
 */
object MainsVisionOcrService {
    private const val MAX_PAGE_DIMENSION_PX = 1600
    const val MAX_PAGES_PER_UPLOAD = 12
    private const val MAX_TOTAL_BYTES = 14 * 1024 * 1024 // Safely below 20 MB Gemini inline limit
    private const val PERSISTED_DIR_NAME = "mains_eval_pages"

    data class PreparedAnswerPages(
        val bitmaps: List<Bitmap>,
        val estimatedTotalBytes: Int,
        val truncatedCount: Int = 0
    )

    private fun queryFileSizeBytes(context: Context, uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
            } else {
                null
            }
        }
    }.getOrNull()

    suspend fun loadBitmapsFromImageUris(
        context: Context,
        uris: List<Uri>
    ): Result<PreparedAnswerPages> = withContext(Dispatchers.IO) {
        runCatching {
            val limited = uris.take(MAX_PAGES_PER_UPLOAD)
            val truncated = (uris.size - limited.size).coerceAtLeast(0)
            val bitmaps = mutableListOf<Bitmap>()
            var totalBytes = 0
            val perPageBudget = (MAX_TOTAL_BYTES / max(1, limited.size)).coerceIn(600_000, 1_400_000)

            for (uri in limited) {
                val bmp = decodeScaledBitmapFromUri(context, uri, MAX_PAGE_DIMENSION_PX) ?: continue
                val compressed = compressBitmapWithinBudget(bmp, maxBytesPerPage = perPageBudget)
                if (totalBytes + compressed.second > MAX_TOTAL_BYTES) {
                    compressed.first.recycle()
                    break
                }
                bitmaps.add(compressed.first)
                totalBytes += compressed.second
            }
            require(bitmaps.isNotEmpty()) { "પસંદ કરેલી છબીઓ લોડ થઈ શકી નથી." }
            PreparedAnswerPages(bitmaps, totalBytes, truncated)
        }
    }

    suspend fun renderBitmapsFromPdfUri(
        context: Context,
        pdfUri: Uri
    ): Result<PreparedAnswerPages> = withContext(Dispatchers.IO) {
        runCatching {
            val fileSize = queryFileSizeBytes(context, pdfUri)
            if (fileSize != null && fileSize > MAX_EVAL_PDF_BYTES) {
                val sizeMb = String.format(java.util.Locale.US, "%.1f", fileSize / (1024.0 * 1024.0))
                throw IllegalArgumentException("PDF ફાઇલ $sizeMb MB છે. મહત્તમ 50 MB ની PDF અપલોડ કરી શકાય છે.")
            }

            val bitmaps = mutableListOf<Bitmap>()
            var totalBytes = 0
            var truncated = 0

            val pfd = context.contentResolver.openFileDescriptor(pdfUri, "r")
                ?: throw IllegalStateException("PDF ફાઇલ ખોલી શકાતી નથી.")
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val pageCount = renderer.pageCount
                    val toRender = minOf(pageCount, MAX_PAGES_PER_UPLOAD)
                    truncated = (pageCount - toRender).coerceAtLeast(0)
                    val perPageBudget = (MAX_TOTAL_BYTES / max(1, toRender)).coerceIn(600_000, 1_300_000)

                    for (index in 0 until toRender) {
                        renderer.openPage(index).use { page ->
                            val targetW = 1400
                            val ratio = targetW.toFloat() / max(1, page.width)
                            val targetH = (page.height * ratio).roundToInt().coerceIn(400, 2200)
                            val rawBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            Canvas(rawBitmap).drawColor(Color.WHITE)
                            val matrix = Matrix().apply {
                                setScale(targetW.toFloat() / page.width, targetH.toFloat() / page.height)
                            }
                            page.render(rawBitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                            val compressed = compressBitmapWithinBudget(rawBitmap, maxBytesPerPage = perPageBudget)
                            if (totalBytes + compressed.second > MAX_TOTAL_BYTES) {
                                compressed.first.recycle()
                                return@use
                            }
                            bitmaps.add(compressed.first)
                            totalBytes += compressed.second
                        }
                    }
                }
            }
            require(bitmaps.isNotEmpty()) { "PDF માંથી કોઈ પૃષ્ઠ રેન્ડર થઈ શક્યું નથી." }
            PreparedAnswerPages(bitmaps, totalBytes, truncated)
        }
    }

    /**
     * Saves uploaded handwritten pages inside app-internal storage so Evaluated Copy viewer,
     * full-screen zoom, Hard Refresh, and PDF export keep working even after app restart.
     */
    suspend fun persistPageBitmaps(
        context: Context,
        groupId: String,
        bitmaps: List<Bitmap>
    ): List<String> = withContext(Dispatchers.IO) {
        if (bitmaps.isEmpty()) return@withContext emptyList()
        val safeGroup = groupId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val dir = File(context.filesDir, "$PERSISTED_DIR_NAME/$safeGroup")
        if (!dir.exists()) dir.mkdirs()

        buildList {
            bitmaps.forEachIndexed { idx, bmp ->
                if (bmp.isRecycled) return@forEachIndexed
                val outFile = File(dir, "page_${idx + 1}.jpg")
                runCatching {
                    FileOutputStream(outFile).use { fos ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                    }
                    add(outFile.absolutePath)
                }
            }
        }
    }

    /**
     * Decodes the persisted pages one at a time: [transform] receives each page (the index
     * counts only pages that decoded) and the full-resolution page is recycled as soon as it
     * returns. Only one source page is alive at a time, instead of all of them together as
     * [loadPersistedPageBitmaps] does (that spike caused LowMemoryKill on long answer sheets).
     */
    suspend fun <T> mapPersistedPageBitmaps(paths: List<String>, transform: (Int, Bitmap) -> T): List<T> =
        withContext(Dispatchers.IO) {
            val out = ArrayList<T>(paths.size)
            for (path in paths) {
                val raw = runCatching {
                    val f = File(path)
                    if (!f.exists() || !f.canRead()) null else BitmapFactory.decodeFile(f.absolutePath)
                }.getOrNull() ?: continue
                try {
                    out.add(transform(out.size, raw))
                } finally {
                    raw.recycle()
                }
            }
            out
        }

    /**
     * Same pages as [loadPersistedPageBitmaps], decoded as RGB_565 for AI input (Hard Refresh).
     * Half the native memory per page; the saved JPEG files are not changed. PDF export keeps
     * using [loadPersistedPageBitmaps], so exported output is untouched.
     */
    suspend fun loadPersistedPageBitmapsForAi(paths: List<String>): List<Bitmap> = withContext(Dispatchers.IO) {
        paths.mapNotNull { path ->
            runCatching {
                val f = File(path)
                if (!f.exists() || !f.canRead()) null
                else BitmapFactory.decodeFile(f.absolutePath, rgb565Options())
            }.getOrNull()
        }
    }

    private fun rgb565Options(): BitmapFactory.Options =
        BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }

    suspend fun loadPersistedPageBitmaps(paths: List<String>): List<Bitmap> = withContext(Dispatchers.IO) {
        paths.mapNotNull { path ->
            runCatching {
                val f = File(path)
                if (!f.exists() || !f.canRead()) null
                else BitmapFactory.decodeFile(f.absolutePath)
            }.getOrNull()
        }
    }

    suspend fun deletePersistedPages(paths: List<String>) = withContext(Dispatchers.IO) {
        paths.forEach { path ->
            runCatching {
                val f = File(path)
                if (f.exists()) f.delete()
                val parent = f.parentFile
                if (parent != null && parent.isDirectory && parent.list().isNullOrEmpty()) {
                    parent.delete()
                }
            }
        }
    }

    private fun decodeScaledBitmapFromUri(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        val origW = bounds.outWidth
        val origH = bounds.outHeight
        if (origW <= 0 || origH <= 0) return null

        var sampleSize = 1
        while (origW / sampleSize > maxDim * 2 || origH / sampleSize > maxDim * 2) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val maxSide = max(decoded.width, decoded.height)
        return if (maxSide > maxDim) {
            val scale = maxDim.toFloat() / maxSide
            val w = (decoded.width * scale).roundToInt().coerceAtLeast(1)
            val h = (decoded.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(decoded, w, h, true)
            if (scaled != decoded) decoded.recycle()
            scaled
        } else {
            decoded
        }
    }

    private fun compressBitmapWithinBudget(bitmap: Bitmap, maxBytesPerPage: Int): Pair<Bitmap, Int> {
        var quality = 85
        val stream = ByteArrayOutputStream()
        do {
            stream.reset()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
            quality -= 15
        } while (stream.size() > maxBytesPerPage && quality >= 35)

        val bytes = stream.toByteArray()
        // RGB_565 halves the native memory of every kept page (JPEG has no alpha, and the pages
        // are white paper). Kept pages were ARGB_8888 and peaked near 180 MB on a 12-page PDF.
        val redecoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, rgb565Options()) ?: bitmap
        if (redecoded != bitmap) bitmap.recycle()
        return redecoded to bytes.size
    }
}
