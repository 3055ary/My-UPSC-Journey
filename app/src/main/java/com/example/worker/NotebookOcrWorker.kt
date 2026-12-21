package com.example.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.UpscApplication
import com.example.data.importengine.MediaStorageAndBitmapUtils
import com.example.data.notebook.CloudVisionOcrEngine
import com.example.data.notebook.NotebookRepository
import com.example.data.notebook.NotebookTextNormalizer
import com.example.data.notebook.OcrEngine
import com.example.data.notebook.OcrLanguages
import com.example.data.notebook.OcrWord
import com.example.data.notebook.TesseractOcrEngine
import com.example.data.db.NotebookPageEntity
import kotlinx.coroutines.CancellationException
import org.json.JSONArray

/**
 * Background batch OCR for one notebook: PENDING -> PROCESSING -> DONE/FAILED.
 *
 * Offline Tesseract is the baseline engine; when the user explicitly consents
 * to cloud processing the free-tier AI path is tried first and the offline
 * engine takes over automatically if the network or model is unavailable, so
 * imported pages are never lost when connectivity drops.
 */
class NotebookOcrWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val notebookId = inputData.getLong(EXTRA_NOTEBOOK_ID, -1L)
        if (notebookId <= 0L) return Result.failure()
        val useCloud = inputData.getBoolean(EXTRA_USE_CLOUD, false)
        val language = inputData.getString(EXTRA_LANGUAGE) ?: OcrLanguages.AUTO

        val app = applicationContext as? UpscApplication ?: return Result.failure()
        val repo: NotebookRepository = app.notebookRepository

        val offlineEngine = TesseractOcrEngine(applicationContext)
        val cloudEngine: OcrEngine? = if (useCloud) CloudVisionOcrEngine(app.mainsAiService) else null

        return try {
            if (!offlineEngine.isAvailable() && cloudEngine == null) {
                // No engine at all (assets missing): defer instead of failing.
                repo.pages.getProcessablePages(notebookId).forEach { page ->
                    repo.pages.setStatus(page.id, NotebookPageEntity.STATUS_DEFERRED)
                }
                return Result.success()
            }

            repo.pages.releaseStuckProcessing(notebookId)
            val queue = repo.pages.getProcessablePages(notebookId)
            if (queue.isEmpty()) return Result.success()

            var doneCount = 0
            var failedCount = 0
            val total = queue.size

            for (page in queue) {
                // Cancellation is observed at the suspend calls below (setStatus,
                // page flow reads) so WorkManager cancel/replace stays responsive.
                repo.pages.setStatus(page.id, NotebookPageEntity.STATUS_PROCESSING)
                try {
                    val source = MediaStorageAndBitmapUtils
                        .loadBitmapScaled(page.originalImagePath, 2400)
                        ?: throw IllegalStateException("પૃષ્ઠ છબી ફાઇલ મળી નથી")
                    val prepared = com.example.data.notebook.ImagePreprocessor.prepareForOcr(source)
                    if (prepared !== source) source.recycle()

                    val result = recognize(cloudEngine, offlineEngine, prepared, language)
                    prepared.recycle()

                    val searchable = NotebookTextNormalizer.normalize(result.text)
                    repo.pages.updateOcrResult(
                        id = page.id,
                        extracted = result.text,
                        searchable = searchable,
                        wordBoxesJson = encodeWordBoxes(result.words),
                        confidence = result.meanConfidence,
                        low = result.isLowConfidence,
                        status = NotebookPageEntity.STATUS_DONE
                    )
                    doneCount++
                } catch (cancellation: CancellationException) {
                    repo.pages.setStatus(page.id, NotebookPageEntity.STATUS_PENDING)
                    throw cancellation
                } catch (error: Exception) {
                    Log.w(TAG, "OCR failed for page ${page.id}", error)
                    repo.pages.setStatus(page.id, NotebookPageEntity.STATUS_FAILED)
                    failedCount++
                }
                setProgress(
                    workDataOf(
                        EXTRA_PROGRESS_TOTAL to total,
                        EXTRA_PROGRESS_DONE to doneCount,
                        EXTRA_PROGRESS_FAILED to failedCount
                    )
                )
            }
            Result.success()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            Log.e(TAG, "Notebook OCR run failed", error)
            Result.retry()
        } finally {
            offlineEngine.close()
            cloudEngine?.close()
        }
    }

    /**
     * Cloud (when consented) first, offline always as the safety net —
     * "continue with available offline OCR" from the product spec.
     */
    private fun recognize(
        cloudEngine: OcrEngine?,
        offlineEngine: OcrEngine,
        bitmap: android.graphics.Bitmap,
        language: String
    ): com.example.data.notebook.OcrResult {
        if (cloudEngine != null) {
            val cloudResult = runCatching { cloudEngine.recognize(bitmap, language) }.getOrNull()
            if (cloudResult != null && cloudResult.text.isNotBlank()) return cloudResult
        }
        return offlineEngine.recognize(bitmap, OcrLanguages.tessLanguage(language))
    }

    companion object {
        private const val TAG = "NotebookOcrWorker"
        const val EXTRA_NOTEBOOK_ID = "notebook_id"
        const val EXTRA_USE_CLOUD = "use_cloud"
        const val EXTRA_LANGUAGE = "language"
        const val EXTRA_PROGRESS_TOTAL = "total"
        const val EXTRA_PROGRESS_DONE = "done"
        const val EXTRA_PROGRESS_FAILED = "failed"

        /** Serializes word boxes as `[[text,l,t,r,b,conf],…]` (best effort). */
        fun encodeWordBoxes(words: List<OcrWord>): String {
            if (words.isEmpty()) return ""
            return runCatching {
                val array = JSONArray()
                for (word in words) {
                    val item = JSONArray()
                    item.put(word.text)
                    item.put(word.left)
                    item.put(word.top)
                    item.put(word.right)
                    item.put(word.bottom)
                    item.put(word.confidence)
                    array.put(item)
                }
                array.toString()
            }.getOrDefault("")
        }
    }
}
