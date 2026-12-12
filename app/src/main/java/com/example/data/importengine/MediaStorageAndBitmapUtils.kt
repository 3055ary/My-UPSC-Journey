package com.example.data.importengine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object MediaStorageAndBitmapUtils {
    private const val MEDIA_DIR = "imported_media"
    private const val CAMERA_DIR = "camera_captures"
    private const val MAX_AI_DIMENSION_PX = 1600
    private const val MAX_LOCAL_DIMENSION_PX = 2048

    fun ensureMediaDir(context: Context): File {
        val dir = File(context.filesDir, MEDIA_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun createCameraCaptureFileAndUri(context: Context): Pair<File, Uri> {
        val dir = File(context.cacheDir, CAMERA_DIR)
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, "cam_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    fun resolveDisplayName(context: Context, uri: Uri): String {
        if (uri.scheme == "file") return File(uri.path.orEmpty()).name
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "document_${System.currentTimeMillis()}"
    }

    fun isPdfUri(context: Context, uri: Uri, displayName: String): Boolean {
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        return mime.contains("pdf", ignoreCase = true) || displayName.lowercase().endsWith(".pdf")
    }

    fun isTextUri(context: Context, uri: Uri, displayName: String): Boolean {
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        return mime.startsWith("text/", ignoreCase = true) ||
            displayName.lowercase().endsWith(".txt") ||
            displayName.lowercase().endsWith(".md")
    }

    fun splitTextIntoLogicalPages(rawText: String, maxCharsPerPage: Int = 2600): List<String> {
        val cleaned = rawText.replace("\r\n", "\n").trim()
        if (cleaned.isBlank()) return emptyList()
        if (cleaned.length <= maxCharsPerPage) return listOf(cleaned)
        val pages = mutableListOf<String>()
        val paragraphs = cleaned.split(Regex("\n{2,}"))
        val current = StringBuilder()
        for (para in paragraphs) {
            val trimmed = para.trim()
            if (trimmed.isEmpty()) continue
            if (current.isNotEmpty() && current.length + trimmed.length + 2 > maxCharsPerPage) {
                pages.add(current.toString().trim())
                current.clear()
            }
            if (trimmed.length > maxCharsPerPage) {
                var idx = 0
                while (idx < trimmed.length) {
                    val end = (idx + maxCharsPerPage).coerceAtMost(trimmed.length)
                    if (current.isNotEmpty()) {
                        pages.add(current.toString().trim())
                        current.clear()
                    }
                    pages.add(trimmed.substring(idx, end).trim())
                    idx = end
                }
            } else {
                if (current.isNotEmpty()) current.append("\n\n")
                current.append(trimmed)
            }
        }
        if (current.isNotEmpty()) pages.add(current.toString().trim())
        return pages
    }

    suspend fun getPdfPageCount(context: Context, uri: Uri): Int = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer -> renderer.pageCount }
            }
        }.getOrNull() ?: runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                PDDocument.load(stream).use { it.numberOfPages }
            }
        }.getOrNull() ?: 1
    }

    suspend fun copyImageUriToLocalFile(context: Context, uri: Uri, prefix: String = "img"): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val bmp = decodeScaledBitmapFromUri(context, uri, MAX_LOCAL_DIMENSION_PX) ?: return@withContext null
                val outFile = File(ensureMediaDir(context), "${prefix}_${UUID.randomUUID().toString().take(8)}.jpg")
                FileOutputStream(outFile).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                }
                bmp.recycle()
                outFile.absolutePath
            }.getOrNull()
        }

    suspend fun copyFileToLocalMedia(context: Context, sourceFile: File, prefix: String = "cam"): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(sourceFile.absolutePath, opts)
                val sample = calculateInSampleSize(opts.outWidth, opts.outHeight, MAX_LOCAL_DIMENSION_PX, MAX_LOCAL_DIMENSION_PX)
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts) ?: return@withContext null
                val outFile = File(ensureMediaDir(context), "${prefix}_${UUID.randomUUID().toString().take(8)}.jpg")
                FileOutputStream(outFile).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                }
                bmp.recycle()
                outFile.absolutePath
            }.getOrNull()
        }

    suspend fun renderPdfPageToLocalFile(
        context: Context,
        renderer: PdfRenderer,
        pageIndex: Int,
        sourceNameTag: String
    ): String? = withContext(Dispatchers.IO) {
        if (pageIndex < 0 || pageIndex >= renderer.pageCount) return@withContext null
        runCatching {
            val page = renderer.openPage(pageIndex)
            val targetW = (page.width * 2).coerceIn(800, MAX_LOCAL_DIMENSION_PX)
            val ratio = targetW.toFloat() / page.width.coerceAtLeast(1).toFloat()
            val targetH = (page.height * ratio).toInt().coerceAtLeast(100)
            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            Canvas(bitmap).drawColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            page.close()

            val safeTag = sourceNameTag.replace(Regex("[^A-Za-z0-9]"), "_").take(24)
            val outFile = File(ensureMediaDir(context), "${safeTag}_p${pageIndex + 1}_${UUID.randomUUID().toString().take(6)}.jpg")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            bitmap.recycle()
            outFile.absolutePath
        }.getOrNull()
    }

    fun loadBitmapForAi(localPath: String): Bitmap? {
        if (localPath.isBlank()) return null
        val file = File(localPath)
        if (!file.exists()) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(localPath, opts)
        val sample = calculateInSampleSize(opts.outWidth, opts.outHeight, MAX_AI_DIMENSION_PX, MAX_AI_DIMENSION_PX)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(localPath, decodeOpts)
    }

    fun loadBitmapForPreview(localPath: String, maxDim: Int = 1400): Bitmap? {
        if (localPath.isBlank()) return null
        val file = File(localPath)
        if (!file.exists()) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(localPath, opts)
        val sample = calculateInSampleSize(opts.outWidth, opts.outHeight, maxDim, maxDim)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(localPath, decodeOpts)
    }

    suspend fun rotateImage90(context: Context, localPath: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = BitmapFactory.decodeFile(localPath) ?: return@withContext null
            val matrix = Matrix().apply { postRotate(90f) }
            val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
            bmp.recycle()
            val outFile = File(ensureMediaDir(context), "rot_${UUID.randomUUID().toString().take(8)}.jpg")
            FileOutputStream(outFile).use { fos ->
                rotated.compress(Bitmap.CompressFormat.JPEG, 92, fos)
            }
            rotated.recycle()
            outFile.absolutePath
        }.getOrNull()
    }

    suspend fun cropImageNormalized(
        context: Context,
        localPath: String,
        leftNorm: Float,
        topNorm: Float,
        rightNorm: Float,
        bottomNorm: Float
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = BitmapFactory.decodeFile(localPath) ?: return@withContext null
            val l = (leftNorm.coerceIn(0f, 0.9f) * bmp.width).toInt()
            val t = (topNorm.coerceIn(0f, 0.9f) * bmp.height).toInt()
            val r = (rightNorm.coerceIn(leftNorm + 0.08f, 1f) * bmp.width).toInt().coerceAtMost(bmp.width)
            val b = (bottomNorm.coerceIn(topNorm + 0.08f, 1f) * bmp.height).toInt().coerceAtMost(bmp.height)
            val w = (r - l).coerceAtLeast(24)
            val h = (b - t).coerceAtLeast(24)
            val cropped = Bitmap.createBitmap(bmp, l, t, w, h)
            bmp.recycle()
            val outFile = File(ensureMediaDir(context), "crop_${UUID.randomUUID().toString().take(8)}.jpg")
            FileOutputStream(outFile).use { fos ->
                cropped.compress(Bitmap.CompressFormat.JPEG, 92, fos)
            }
            cropped.recycle()
            outFile.absolutePath
        }.getOrNull()
    }

    private fun decodeScaledBitmapFromUri(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
        val sample = calculateInSampleSize(opts.outWidth, opts.outHeight, maxDim, maxDim)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (height > reqH || width > reqW) {
            val halfH = height / 2
            val halfW = width / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }
}
