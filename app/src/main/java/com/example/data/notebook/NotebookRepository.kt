package com.example.data.notebook

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.db.NotebookDao
import com.example.data.db.NotebookEntity
import com.example.data.db.NotebookPageDao
import com.example.data.db.NotebookPageEntity
import com.example.data.db.UpscDatabase
import com.example.worker.NotebookOcrWorker
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Data layer for the Notebook Digitization feature (મારી ચોપડી).
 * Owns notebook/page CRUD, app-private page image files, import pipelines
 * (camera/gallery/PDF via SAF), offline FTS search and OCR work scheduling.
 */
class NotebookRepository(
    private val context: Context,
    private val db: UpscDatabase
) {
    /**
     * Resolved lazily at first use: some host environments (unit tests) have
     * no initialized WorkManager, and OCR is only ever started from the UI.
     */
    private val workManager: WorkManager
        get() = WorkManager.getInstance(context)

    val notebooks: NotebookDao get() = db.notebookDao()
    val pages: NotebookPageDao get() = db.notebookPageDao()

    fun observeNotebooks() = notebooks.observeNotebooksWithStats()
    fun observeNotebook(id: Long) = notebooks.observeNotebook(id)
    fun observePages(notebookId: Long) = pages.observePages(notebookId)
    fun observePage(pageId: Long) = pages.observePage(pageId)
    fun observeProgress(notebookId: Long) = pages.observeProgress(notebookId)

    fun observeProcessingWork(notebookId: Long): Flow<List<WorkInfo>> =
        workManager.getWorkInfosForUniqueWorkFlow(workName(notebookId))

    // ---------------------------------------------------------------- notebooks

    suspend fun createNotebook(
        title: String,
        subject: String,
        topic: String,
        language: String
    ): Long = notebooks.insertNotebook(
        NotebookEntity(
            title = title.trim().ifBlank { "મારી ચોપડી" },
            subject = subject.trim(),
            topic = topic.trim(),
            language = language
        )
    )

    suspend fun updateNotebookMeta(
        id: Long,
        title: String,
        subject: String,
        topic: String,
        language: String
    ) {
        val current = notebooks.getNotebook(id) ?: return
        notebooks.updateNotebook(
            current.copy(
                title = title.trim().ifBlank { current.title },
                subject = subject.trim(),
                topic = topic.trim(),
                language = language,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    /** Deletes the notebook, its pages (cascade) and every stored page image. */
    suspend fun deleteNotebook(id: Long) = withContext(Dispatchers.IO) {
        val pagePaths = pages.getPages(id).map { it.originalImagePath }
        notebooks.deleteNotebook(id)
        pagePaths.forEach { path -> runCatching { File(path).delete() } }
        runCatching { notebookDir(id).deleteRecursively() }
    }

    // ------------------------------------------------------------------- pages

    /** Saves [bitmap] as a new PENDING page and returns the new page id. */
    suspend fun addPageFromBitmap(notebookId: Long, bitmap: Bitmap): Long =
        withContext(Dispatchers.IO) {
            val path = saveBitmap(notebookId, bitmap, "page")
            val pageNumber = nextPageNumber(notebookId)
            pages.insertPage(
                NotebookPageEntity(
                    notebookId = notebookId,
                    pageNumber = pageNumber,
                    originalImagePath = path
                )
            )
        }

    /** Imports gallery images picked through the Storage Access Framework. */
    suspend fun importImageUris(notebookId: Long, uris: List<Uri>): Int =
        withContext(Dispatchers.IO) {
            var added = 0
            for (uri in uris) {
                runCatching {
                    val bmp = decodeScaledUri(uri) ?: return@runCatching
                    val path = saveBitmap(notebookId, bmp, "img")
                    bmp.recycle()
                    pages.insertPage(
                        NotebookPageEntity(
                            notebookId = notebookId,
                            pageNumber = nextPageNumber(notebookId),
                            originalImagePath = path
                        )
                    )
                    added++
                }
            }
            added
        }

    /** Renders a PDF picked through SAF into page images (up to [maxPages]). */
    suspend fun importPdf(
        notebookId: Long,
        uri: Uri,
        maxPages: Int = 300
    ): Int = withContext(Dispatchers.IO) {
        var added = 0
        val pfd: ParcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
            ?: return@withContext 0
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val count = renderer.pageCount.coerceAtMost(maxPages)
                for (index in 0 until count) {
                    runCatching {
                        // The page is closed as soon as it has been rendered; the bitmap is recycled in
                        // the finally below even if saving or inserting the page fails.
                        val bitmap = renderer.openPage(index).use { page ->
                            val scale = (1600f / page.width.toFloat()).coerceIn(1f, 2.4f)
                            val w = (page.width * scale).toInt().coerceAtLeast(800)
                            val h = (page.height * scale).toInt().coerceAtLeast(600)
                            val rendered = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            try {
                                android.graphics.Canvas(rendered).drawColor(android.graphics.Color.WHITE)
                                page.render(rendered, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            } catch (t: Throwable) {
                                rendered.recycle()
                                throw t
                            }
                            rendered
                        }
                        try {
                            val path = saveBitmap(notebookId, bitmap, "pdfp")
                            pages.insertPage(
                                NotebookPageEntity(
                                    notebookId = notebookId,
                                    pageNumber = nextPageNumber(notebookId),
                                    originalImagePath = path
                                )
                            )
                            added++
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
        }
        added
    }

    suspend fun rotatePage(page: NotebookPageEntity): String? = withContext(Dispatchers.IO) {
        val newPath = com.example.data.importengine.MediaStorageAndBitmapUtils
            .rotateImage90(context, page.originalImagePath) ?: return@withContext null
        if (newPath != page.originalImagePath) {
            runCatching { File(page.originalImagePath).delete() }
            pages.updatePage(page.copy(originalImagePath = newPath))
        }
        newPath
    }

    suspend fun cropPage(
        page: NotebookPageEntity,
        leftNorm: Float,
        topNorm: Float,
        rightNorm: Float,
        bottomNorm: Float
    ): String? = withContext(Dispatchers.IO) {
        val newPath = com.example.data.importengine.MediaStorageAndBitmapUtils
            .cropImageNormalized(context, page.originalImagePath, leftNorm, topNorm, rightNorm, bottomNorm)
            ?: return@withContext null
        if (newPath != page.originalImagePath) {
            runCatching { File(page.originalImagePath).delete() }
            pages.updatePage(page.copy(originalImagePath = newPath))
        }
        newPath
    }

    suspend fun deletePage(page: NotebookPageEntity) = withContext(Dispatchers.IO) {
        pages.deletePage(page.id)
        runCatching { File(page.originalImagePath).delete() }
        notebooks.touchNotebook(page.notebookId)
    }

    /** Reassigns page numbers so that page i sits at position i (1-based). */
    suspend fun reorderPages(notebookId: Long, orderedPageIds: List<Long>) {
        orderedPageIds.forEachIndexed { index, pageId ->
            pages.setPageNumber(pageId, index + 1)
        }
        notebooks.touchNotebook(notebookId)
    }

    suspend fun getPage(pageId: Long): NotebookPageEntity? = pages.getPage(pageId)

    /** Snapshot of all pages of a notebook for exports (TXT/DOCX/PDF). */
    suspend fun getPagesForExport(notebookId: Long): List<NotebookPageEntity> =
        pages.getPages(notebookId)

    // -------------------------------------------------------------------- text

    /**
     * Saves user corrections without ever touching [NotebookPageEntity.extractedText];
     * the FTS column is refreshed from the corrected text.
     */
    suspend fun saveCorrection(pageId: Long, corrected: String) {
        val page = pages.getPage(pageId) ?: return
        val display = corrected.ifBlank { page.extractedText }
        pages.updateCorrectedText(
            id = pageId,
            corrected = corrected,
            searchable = NotebookTextNormalizer.normalize(display),
            low = page.lowConfidence
        )
        notebooks.touchNotebook(page.notebookId)
    }

    suspend fun resetToOriginal(pageId: Long) {
        val page = pages.getPage(pageId) ?: return
        pages.updateCorrectedText(
            id = pageId,
            corrected = "",
            searchable = NotebookTextNormalizer.normalize(page.extractedText),
            low = page.lowConfidence
        )
    }

    // ------------------------------------------------------------------ search

    /** Offline FTS search with LIKE fallback; never throws for odd queries. */
    suspend fun search(query: String): List<com.example.data.db.NotebookSearchHit> {
        val matchQuery = NotebookTextNormalizer.toMatchQuery(query)
        if (matchQuery.isBlank()) return emptyList()
        val ftsResult = runCatching { pages.search(matchQuery) }.getOrNull()
        if (ftsResult != null && ftsResult.isNotEmpty()) return ftsResult
        // FTS can return nothing for tokenizer edge cases — substring fallback
        // guarantees Gujarati/Hindi searches always find something.
        val needle = NotebookTextNormalizer.toLikeNeedle(query)
        if (needle.isBlank()) return emptyList()
        return runCatching { pages.searchLike(needle) }.getOrDefault(emptyList())
    }

    // ------------------------------------------------------------------ worker

    /**
     * Resets failed/deferred pages and (re)starts background OCR for the
     * notebook. [useCloud] must come from an explicit user consent toggle.
     */
    fun startProcessing(notebookId: Long, useCloud: Boolean, language: String) {
        val request = OneTimeWorkRequestBuilder<NotebookOcrWorker>()
            .setInputData(
                workDataOf(
                    NotebookOcrWorker.EXTRA_NOTEBOOK_ID to notebookId,
                    NotebookOcrWorker.EXTRA_USE_CLOUD to useCloud,
                    NotebookOcrWorker.EXTRA_LANGUAGE to language
                )
            )
            .build()
        workManager.enqueueUniqueWork(workName(notebookId), ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelProcessing(notebookId: Long) {
        workManager.cancelUniqueWork(workName(notebookId))
    }

    private fun workName(notebookId: Long): String = "notebook_ocr_$notebookId"

    // ------------------------------------------------------------------ files

    private fun notebookDir(notebookId: Long): File =
        File(context.filesDir, "notebooks/nb_$notebookId").apply { mkdirs() }

    private suspend fun nextPageNumber(notebookId: Long): Int {
        val existing = pages.getPages(notebookId)
        return (existing.maxOfOrNull { it.pageNumber } ?: 0) + 1
    }

    private suspend fun saveBitmap(notebookId: Long, bitmap: Bitmap, tag: String): String {
        val dir = notebookDir(notebookId)
        val file = File(dir, "${tag}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        return file.absolutePath
    }

    private fun decodeScaledUri(uri: Uri): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            var w = bounds.outWidth
            var h = bounds.outHeight
            while (w / 2 >= 1200 || h / 2 >= 1200) {
                w /= 2
                h /= 2
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, opts)
            }
        }.getOrNull()
    }

}
