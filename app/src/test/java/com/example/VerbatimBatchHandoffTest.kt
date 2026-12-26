package com.example

import com.example.data.db.ImportJobEntity
import com.example.ui.viewmodel.VerbatimBatchHandoff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A finished AI-verbatim batch must come back into Preview & Save exactly once, and never
 * while a batch is still running or while Preview already holds drafts.
 */
class VerbatimBatchHandoffTest {

    private fun job(
        id: Long,
        mode: String = "AI_VERBATIM_PDF",
        status: String = "PAUSED",
        target: String = "PYQ_OFFLINE",
        updatedAt: Long = id
    ) = ImportJobEntity(
        id = id,
        importTarget = target,
        extractionMode = mode,
        status = status,
        updatedAt = updatedAt
    )

    @Test
    fun pendingVerbatimCheckpointIsRestored() {
        val picked = VerbatimBatchHandoff.pendingJob(
            jobs = listOf(job(1)),
            lastRestoredJobId = -1L,
            batchRunning = false,
            hasPreviewDrafts = false
        )
        assertEquals(1L, picked?.id)
    }

    @Test
    fun checkpointRestoresOnlyOnce() {
        assertNull(
            VerbatimBatchHandoff.pendingJob(listOf(job(1)), lastRestoredJobId = 1L, batchRunning = false, hasPreviewDrafts = false)
        )
    }

    @Test
    fun runningBatchOrExistingPreviewBlocksRestore() {
        assertNull(VerbatimBatchHandoff.pendingJob(listOf(job(1)), -1L, batchRunning = true, hasPreviewDrafts = false))
        assertNull(VerbatimBatchHandoff.pendingJob(listOf(job(1)), -1L, batchRunning = false, hasPreviewDrafts = true))
    }

    @Test
    fun interruptedScanCheckpointStillComesBackToPreviewAndSave() {
        // The app was killed while the scan ran: the checkpoint is still "RUNNING" but no batch
        // is alive any more, so its questions must land in Preview & Save instead of vanishing.
        val picked = VerbatimBatchHandoff.pendingJob(
            jobs = listOf(job(7, status = VerbatimBatchHandoff.STATUS_RUNNING)),
            lastRestoredJobId = -1L,
            batchRunning = false,
            hasPreviewDrafts = false
        )
        assertEquals(7L, picked?.id)
        assertTrue(VerbatimBatchHandoff.isPartial(picked!!))
    }

    @Test
    fun liveImportTaskStillBlocksTheRestore() {
        // A scan running in this process (even from a recreated ViewModel) must never be
        // half-restored; the caller passes the live background-task state as `batchRunning`.
        assertNull(
            VerbatimBatchHandoff.pendingJob(
                jobs = listOf(job(7, status = VerbatimBatchHandoff.STATUS_RUNNING)),
                lastRestoredJobId = -1L,
                batchRunning = true,
                hasPreviewDrafts = false
            )
        )
    }

    @Test
    fun finishedCheckpointIsNotReportedAsPartial() {
        assertFalse(VerbatimBatchHandoff.isPartial(job(1, status = VerbatimBatchHandoff.STATUS_FINISHED)))
    }

    @Test
    fun otherModesTargetsAndStatusesAreIgnored() {
        val jobs = listOf(
            job(1, mode = "BULK_TEXT"),
            job(2, target = "PYQ"),
            job(3, status = "COMPLETED"),
            job(4, mode = "AI_VERBATIM_PHOTO", updatedAt = 10)
        )
        assertEquals(4L, VerbatimBatchHandoff.pendingJob(jobs, -1L, false, false)?.id)
    }
}
