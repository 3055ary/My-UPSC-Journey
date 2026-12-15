package com.example.data.library

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.data.db.LibraryFileEntity
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.rendering.PDFRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

data class PdfStoredMetadata(
    val originalFileName: String,
    val localFilePath: String,
    val thumbnailPath: String,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val contentHash: String
)

data class ImageStoredMetadata(
    val originalFileName: String,
    val localFilePath: String,
    val fileSizeBytes: Long,
    val contentHash: String
)

object PdfThumbnailAndFileManager {

    private const val PDF_DIR_NAME = "library_pdfs"
    private const val IMAGE_DIR_NAME = "library_images"
    private const val THUMB_DIR_NAME = "pdf_thumbnails"
    private const val SHARE_CACHE_DIR = "shared_exports"
    private const val MAX_THUMB_DIM_PX = 560

    fun resolveOriginalFileNameAndSize(context: Context, uri: Uri, fallbackName: String = "Document.pdf"): Pair<String, Long> {
        var displayName: String? = null
        var sizeBytes = 0L

        if ("content".equals(uri.scheme, ignoreCase = true)) {
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) {
                            displayName = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                        }
                    }
                }
            }
        } else if ("file".equals(uri.scheme, ignoreCase = true)) {
            val filePath = uri.path
            if (!filePath.isNullOrBlank()) {
                val f = File(filePath)
                if (f.name.isNotBlank()) displayName = f.name
                if (f.exists()) sizeBytes = f.length()
            }
        }

        val resolvedName = displayName?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.substringAfterLast(':')
                ?.takeIf { it.isNotBlank() }
            ?: fallbackName

        return resolvedName to sizeBytes
    }

    suspend fun importPdfFromUri(context: Context, uri: Uri): PdfStoredMetadata = withContext(Dispatchers.IO) {
        val (originalName, queriedSize) = resolveOriginalFileNameAndSize(context, uri, "Document.pdf")
        val pdfDir = File(context.filesDir, PDF_DIR_NAME).apply { mkdirs() }
        val storageKey = UUID.randomUUID().toString().replace("-", "")
        val localFile = File(pdfDir, "$storageKey.pdf")

        val digest = MessageDigest.getInstance("SHA-256")
        var copiedBytes = 0L

        val input = openStreamForUri(context, uri) ?: error("PDF ફાઇલ વાંચી શકાઈ નહીં")
        input.use { stream ->
            FileOutputStream(localFile).use { out ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    digest.update(buffer, 0, read)
                    copiedBytes += read
                }
                out.flush()
            }
        }

        val finalSize = if (copiedBytes > 0L) copiedBytes else queriedSize.coerceAtLeast(localFile.length())
        val contentHash = digest.digest().joinToString("") { "%02x".format(it) }.take(32)
        val thumbKey = "${contentHash.take(16)}_${storageKey.take(8)}"
        val (thumbPath, pageCount) = renderFirstPageThumbnail(context, localFile, thumbKey)

        PdfStoredMetadata(
            originalFileName = originalName,
            localFilePath = localFile.absolutePath,
            thumbnailPath = thumbPath,
            fileSizeBytes = finalSize,
            pageCount = pageCount,
            contentHash = contentHash
        )
    }

    suspend fun importImageFromUri(context: Context, uri: Uri): ImageStoredMetadata = withContext(Dispatchers.IO) {
        val (originalName, queriedSize) = resolveOriginalFileNameAndSize(context, uri, "Image.jpg")
        val ext = originalName.substringAfterLast('.', "jpg").lowercase(Locale.US).take(6).ifBlank { "jpg" }
        val imageDir = File(context.filesDir, IMAGE_DIR_NAME).apply { mkdirs() }
        val storageKey = UUID.randomUUID().toString().replace("-", "")
        val localFile = File(imageDir, "$storageKey.$ext")

        val digest = MessageDigest.getInstance("SHA-256")
        var copiedBytes = 0L
        val input = openStreamForUri(context, uri) ?: error("છબી ફાઇલ વાંચી શકાઈ નહીં")
        input.use { stream ->
            FileOutputStream(localFile).use { out ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    digest.update(buffer, 0, read)
                    copiedBytes += read
                }
                out.flush()
            }
        }
        val finalSize = if (copiedBytes > 0L) copiedBytes else queriedSize.coerceAtLeast(localFile.length())
        val contentHash = digest.digest().joinToString("") { "%02x".format(it) }.take(32)

        ImageStoredMetadata(
            originalFileName = originalName,
            localFilePath = localFile.absolutePath,
            fileSizeBytes = finalSize,
            contentHash = contentHash
        )
    }

    /**
     * Generates or repairs first-page cover thumbnail + metadata for pre-existing or newly copied PDFs.
     */
    suspend fun ensureThumbnailAndMetadata(context: Context, file: LibraryFileEntity): LibraryFileEntity = withContext(Dispatchers.IO) {
        if (!file.fileType.equals("PDF", ignoreCase = true)) return@withContext file

        val existingThumb = file.thumbnailPath.takeIf { it.isNotBlank() }?.let(::File)
        val hasValidThumb = existingThumb != null && existingThumb.exists() && existingThumb.length() > 0L
        val existingLocal = file.localFilePath.takeIf { it.isNotBlank() }?.let(::File)
        val hasLocalPdf = existingLocal != null && existingLocal.exists() && existingLocal.length() > 0L

        if (hasValidThumb && hasLocalPdf && file.fileSizeBytes > 0L && file.pageCount > 0) {
            return@withContext file
        }

        // Resolve or copy PDF locally if needed
        var resolvedLocal = existingLocal?.takeIf { it.exists() && it.length() > 0L }
        var resolvedSize = file.fileSizeBytes
        var resolvedHash = file.contentHash

        if (resolvedLocal == null && file.uriString.isNotBlank()) {
            val uri = Uri.parse(file.uriString)
            runCatching {
                val pdfDir = File(context.filesDir, PDF_DIR_NAME).apply { mkdirs() }
                val targetFile = File(pdfDir, "file_${file.id}_${UUID.randomUUID().toString().take(8)}.pdf")
                val digest = MessageDigest.getInstance("SHA-256")
                var bytes = 0L
                openStreamForUri(context, uri)?.use { input ->
                    FileOutputStream(targetFile).use { out ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            out.write(buf, 0, r)
                            digest.update(buf, 0, r)
                            bytes += r
                        }
                        out.flush()
                    }
                }
                if (targetFile.exists() && targetFile.length() > 0L) {
                    resolvedLocal = targetFile
                    if (resolvedSize <= 0L) resolvedSize = bytes.coerceAtLeast(targetFile.length())
                    if (resolvedHash.isBlank()) {
                        resolvedHash = digest.digest().joinToString("") { "%02x".format(it) }.take(32)
                    }
                } else {
                    targetFile.delete()
                }
            }
        }

        if (resolvedLocal == null) return@withContext file

        if (resolvedSize <= 0L) resolvedSize = resolvedLocal!!.length()

        val thumbKey = "${resolvedHash.ifBlank { "id_${file.id}" }.take(16)}_${file.id}"
        val (renderedPath, renderedPages) = if (hasValidThumb && file.pageCount > 0) {
            file.thumbnailPath to file.pageCount
        } else {
            renderFirstPageThumbnail(context, resolvedLocal!!, thumbKey)
        }

        file.copy(
            localFilePath = resolvedLocal!!.absolutePath,
            thumbnailPath = renderedPath.ifBlank { file.thumbnailPath },
            fileSizeBytes = resolvedSize,
            pageCount = if (renderedPages > 0) renderedPages else file.pageCount,
            contentHash = resolvedHash
        )
    }

    /**
     * Renders actual PDF page 0 (cover page) using Android PdfRenderer (primary) or PdfBox PDFRenderer (fallback),
     * preserving the exact original page aspect ratio. Never creates fake/synthetic covers.
     */
    fun renderFirstPageThumbnail(context: Context, pdfFile: File, thumbKey: String): Pair<String, Int> {
        if (!pdfFile.exists() || pdfFile.length() <= 0L) return "" to 0
        val thumbDir = File(context.filesDir, THUMB_DIR_NAME).apply { mkdirs() }
        val outFile = File(thumbDir, "$thumbKey.jpg")

        // 1. Primary: Android native PdfRenderer (fast PDFium page 0 rasterizer)
        val nativeResult = runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = renderer.pageCount
                    if (count <= 0) return@use "" to 0
                    renderer.openPage(0).use { page ->
                        val srcW = page.width.coerceAtLeast(1)
                        val srcH = page.height.coerceAtLeast(1)
                        val (targetW, targetH) = computeAspectPreservingSize(srcW, srcH, MAX_THUMB_DIM_PX)
                        val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        try {
                            Canvas(bitmap).drawColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            FileOutputStream(outFile).use { fos ->
                                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                                fos.flush()
                            }
                        } finally {
                            bitmap.recycle()
                        }
                        if (outFile.exists() && outFile.length() > 0L) outFile.absolutePath to count else "" to count
                    }
                }
            }
        }.getOrNull()

        if (nativeResult != null && nativeResult.first.isNotBlank()) {
            return nativeResult
        }

        // 2. Fallback: PdfBox PDFRenderer (for PDFs where Android PdfRenderer throws or on JVM test runners)
        val pdfBoxResult = runCatching {
            PDFBoxResourceLoader.init(context.applicationContext)
            PDDocument.load(pdfFile).use { doc ->
                val count = doc.numberOfPages
                if (count <= 0) return@use "" to 0
                val boxRenderer = PDFRenderer(doc)
                val rendered = boxRenderer.renderImageWithDPI(0, 120f)
                val (targetW, targetH) = computeAspectPreservingSize(rendered.width, rendered.height, MAX_THUMB_DIM_PX)
                val scaled = if (rendered.width != targetW || rendered.height != targetH) {
                    Bitmap.createScaledBitmap(rendered, targetW, targetH, true).also {
                        if (it !== rendered) rendered.recycle()
                    }
                } else {
                    rendered
                }
                try {
                    val whiteBack = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
                    try {
                        val canvas = Canvas(whiteBack)
                        canvas.drawColor(Color.WHITE)
                        canvas.drawBitmap(scaled, 0f, 0f, null)
                        FileOutputStream(outFile).use { fos ->
                            whiteBack.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                            fos.flush()
                        }
                    } finally {
                        whiteBack.recycle()
                    }
                } finally {
                    scaled.recycle()
                }
                if (outFile.exists() && outFile.length() > 0L) outFile.absolutePath to count else "" to count
            }
        }.getOrNull()

        return pdfBoxResult ?: ((nativeResult?.first ?: "") to (nativeResult?.second ?: 0))
    }

    internal fun computeAspectPreservingSize(srcW: Int, srcH: Int, maxDim: Int): Pair<Int, Int> {
        val safeW = srcW.coerceAtLeast(1)
        val safeH = srcH.coerceAtLeast(1)
        return if (safeW >= safeH) {
            val w = maxDim
            val h = (maxDim.toFloat() * safeH / safeW).roundToInt().coerceAtLeast(100)
            w to h
        } else {
            val h = maxDim
            val w = (maxDim.toFloat() * safeW / safeH).roundToInt().coerceAtLeast(100)
            w to h
        }
    }

    private fun openStreamForUri(context: Context, uri: Uri) =
        if ("file".equals(uri.scheme, ignoreCase = true) && !uri.path.isNullOrBlank()) {
            File(uri.path!!).takeIf { it.exists() }?.inputStream()
        } else {
            context.contentResolver.openInputStream(uri)
        }

    fun deleteFileArtifactsIfOrphaned(
        localPath: String,
        thumbnailPath: String,
        remainingLocalRefCount: Int,
        remainingThumbRefCount: Int
    ) {
        if (localPath.isNotBlank() && remainingLocalRefCount <= 0) {
            runCatching { File(localPath).delete() }
        }
        if (thumbnailPath.isNotBlank() && remainingThumbRefCount <= 0) {
            runCatching { File(thumbnailPath).delete() }
        }
    }

    fun resolveViewableUri(context: Context, file: LibraryFileEntity): Uri? {
        val local = file.localFilePath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
        if (local != null) {
            return runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", local)
            }.getOrElse { Uri.fromFile(local) }
        }
        return file.uriString.takeIf { it.isNotBlank() }?.let(Uri::parse)
    }

    fun openFileWithSystemViewer(context: Context, file: LibraryFileEntity): Boolean {
        val uri = resolveViewableUri(context, file) ?: return false
        val mime = when (file.fileType.uppercase(Locale.US)) {
            "PDF" -> "application/pdf"
            "IMAGE" -> "image/*"
            else -> "text/plain"
        }
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, file.title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        }.getOrDefault(false)
    }

    fun shareFileWithChooser(context: Context, file: LibraryFileEntity): Boolean {
        if (file.fileType.equals("NOTE", ignoreCase = true)) {
            return runCatching {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, file.title)
                    putExtra(Intent.EXTRA_TEXT, "${file.title}\n\n${file.noteContent}")
                }
                context.startActivity(Intent.createChooser(intent, "નોંધ શેર કરો").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                true
            }.getOrDefault(false)
        }

        val shareUri: Uri = run {
            val local = file.localFilePath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
            if (local != null) {
                val safeFileName = file.title.replace(Regex("[/\\\\\\u0000]"), "_").ifBlank { "document.pdf" }
                val shareDir = File(context.cacheDir, SHARE_CACHE_DIR).apply { mkdirs() }
                val namedShareFile = File(shareDir, safeFileName)
                runCatching {
                    local.copyTo(namedShareFile, overwrite = true)
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", namedShareFile)
                }.getOrElse {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", local)
                }
            } else {
                file.uriString.takeIf { it.isNotBlank() }?.let(Uri::parse) ?: return false
            }
        }

        val mime = if (file.fileType.equals("PDF", ignoreCase = true)) "application/pdf" else "image/*"
        return runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, shareUri)
                putExtra(Intent.EXTRA_SUBJECT, file.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "ફાઇલ શેર કરો: ${file.title}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        }.getOrDefault(false)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "—"
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun formatDateShort(epochMillis: Long): String {
        if (epochMillis <= 0L) return ""
        return SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(epochMillis))
    }
}
