package com.example.ui.viewmodel

import com.example.data.db.ImportJobEntity

/**
 * Decides which AI-verbatim (PDF / photo) checkpoint should be restored into Preview & Save.
 *
 * Checkpoints are written **while the scan runs** (one per finished PDF, status [STATUS_RUNNING])
 * and once more when it finishes (status [STATUS_FINISHED]). A long AI scan keeps the app in the
 * background for minutes; if Android stops the process at 90 % or right at the end, the drafts
 * parsed so far must still land in Preview & Save instead of looking "cancelled", so BOTH statuses
 * are restorable.
 *
 * A checkpoint is restored only when nothing else is in progress and Preview is empty, and each
 * checkpoint is restored at most once per ViewModel. Saving or discarding deletes the checkpoint,
 * so restored drafts stay pending until the user saves them.
 */
internal object VerbatimBatchHandoff {

    /** The scan reached its end — every requested page was processed. */
    const val STATUS_FINISHED = "PAUSED"

    /** The scan is in flight (or was killed before it could finish). */
    const val STATUS_RUNNING = "RUNNING"

    fun pendingJob(
        jobs: List<ImportJobEntity>,
        lastRestoredJobId: Long,
        batchRunning: Boolean,
        hasPreviewDrafts: Boolean
    ): ImportJobEntity? {
        if (batchRunning || hasPreviewDrafts) return null
        val job = jobs
            .filter {
                it.importTarget == "PYQ_OFFLINE" &&
                    (it.status == STATUS_FINISHED || it.status == STATUS_RUNNING) &&
                    it.extractionMode.startsWith("AI_VERBATIM")
            }
            .maxByOrNull { it.updatedAt }
            ?: return null
        return if (job.id == lastRestoredJobId) null else job
    }

    /**
     * True when the checkpoint came from a scan that never reported completion — the app was
     * killed / stopped while it ran, so the drafts in it are a partial batch.
     */
    fun isPartial(job: ImportJobEntity): Boolean = job.status != STATUS_FINISHED
}
