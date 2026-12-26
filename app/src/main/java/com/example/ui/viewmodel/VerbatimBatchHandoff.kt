package com.example.ui.viewmodel

import com.example.data.db.ImportJobEntity

/**
 * Decides which AI-verbatim (PDF / photo) checkpoint should be restored into Preview & Save.
 *
 * A batch that finishes in the background is saved as a PAUSED `PYQ_OFFLINE` checkpoint. It is
 * restored only when nothing else is in progress and Preview is empty, and each checkpoint is
 * restored at most once per ViewModel. Saving or discarding deletes the checkpoint, so restored
 * drafts stay pending until the user saves them.
 */
internal object VerbatimBatchHandoff {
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
                    it.status == "PAUSED" &&
                    it.extractionMode.startsWith("AI_VERBATIM")
            }
            .maxByOrNull { it.updatedAt }
            ?: return null
        return if (job.id == lastRestoredJobId) null else job
    }
}
