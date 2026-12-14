package com.example.data.mains

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Play-Policy compliant image & PDF page loader for handwritten UPSC Mains answer OCR.
 * Uses only PickVisualMedia / SAF OpenDocument URIs and keeps inline payloads well below 20MB.
 */
object MainsVisionOcrService {
    private const val MAX_PAGE_DIMENSION_PX = 1600
    private const val MAX_PAGES_PER_UPLOAD = 10
    private const val MAX_TOTAL_BYTES = 14 * 1024 * 1024 // Stay safely below 20MB Gemini inline limit

    data class PreparedAnswerPages(
        val bitmaps: List<Bitmap>,
        val estimatedTotalBytes: Int,
        val truncatedCount: Int = 0
    )

    suspend fun loadBitmapsFromImageUris(
        context: Context,
        uris: List<Uri>
    ): Result<PreparedAnswerPages> = withContext(Dispatchers.IO) {
        runCatching {
            val limited = uris.take(MAX_PAGES_PER_UPLOAD)
            val truncated = (uris.size - limited.size).coerceAtLeast(0)
            val bitmaps = mutableListOf<Bitmap>()
            var totalBytes = 0

            for (uri in limited) {
                val bmp = decodeScaledBitmapFromUri(context, uri, MAX_PAGE_DIMENSION_PX) ?: continue
                val compressed = compressBitmapWithinBudget(bmp, maxBytesPerPage = 1_400_000)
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

                    for (index in 0 until toRender) {
                        renderer.openPage(index).use { page ->
                            val targetW = 1400
                            val ratio = targetW.toFloat() / max(1, page.width)
                            val targetH = (page.height * ratio).roundToInt().coerceIn(400, 2200)
                            val rawBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            Canvas(rawBitmap).drawColor(Color.WHITE)
                            val matrix = Matrix().apply { setScale(targetW.toFloat() / page.width, targetH.toFloat() / page.height) }
                            page.render(rawBitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                            val compressed = compressBitmapWithinBudget(rawBitmap, maxBytesPerPage = 1_400_000)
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
        } while (stream.size() > maxBytesPerPage && quality >= 40)

        val bytes = stream.toByteArray()
        val redecoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: bitmap
        if (redecoded != bitmap) bitmap.recycle()
        return redecoded to bytes.size
    }
}
