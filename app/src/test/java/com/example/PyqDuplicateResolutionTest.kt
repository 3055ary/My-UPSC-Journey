package com.example

import com.example.data.pyqimport.DraftStatus
import com.example.data.pyqimport.DuplicateResolution
import com.example.data.pyqimport.OfflinePyqDraft
import com.example.data.pyqimport.OfflinePyqParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Duplicate-resolution policy for the preview screen: after the user confirms
 * a flagged question is NOT a duplicate, it must become a successful,
 * selectable draft that saves as a NEW bank row (force-separate on hash
 * collision) — while SKIP/REVIEW keep their existing blocking behavior.
 */
class PyqDuplicateResolutionTest {

    private fun dupDraft(resolution: DuplicateResolution, selected: Boolean) = OfflinePyqDraft(
        tempId = "dup-1",
        questionNumber = "1186",
        questionText = "Which constitutional amendment added Fundamental Duties to the Indian Constitution?",
        optionA = "42nd Amendment",
        optionB = "44th Amendment",
        optionC = "40th Amendment",
        optionD = "52nd Amendment",
        correctOption = "A",
        examYear = 2024,
        isDuplicate = true,
        duplicateMatchQuestionId = 42L,
        duplicateMatchPreview = "આ જ બેંકમાં પહેલેથી સમાન પ્રશ્ન (#1186) આવેલ છે",
        duplicateResolution = resolution,
        selected = selected
    )

    @Test
    fun confirmingNotDuplicateTurnsDraftIntoSuccessfulSelectableNewQuestion() {
        // Mirrors setDuplicateResolution(): any non-SKIP choice auto-selects.
        val out = OfflinePyqParsers.finalizeDraftStatus(
            dupDraft(DuplicateResolution.NOT_DUPLICATE, selected = true)
        )
        assertEquals(DraftStatus.SUCCESSFULLY_PARSED, out.status)
        assertTrue(out.selected)
        assertTrue(out.statusReasons.any { it.contains("નવા પ્રશ્ન તરીકે") })
        assertTrue(out.forceSaveAsSeparate)
    }

    @Test
    fun saveSeparateStillYieldsSuccessfulStatusAndForceSeparateSave() {
        val out = OfflinePyqParsers.finalizeDraftStatus(
            dupDraft(DuplicateResolution.SAVE_SEPARATE, selected = true)
        )
        assertEquals(DraftStatus.SUCCESSFULLY_PARSED, out.status)
        assertTrue(out.selected)
        assertTrue(out.forceSaveAsSeparate)
    }

    @Test
    fun skipKeepsDuplicateStatusAndStaysUnselected() {
        val out = OfflinePyqParsers.finalizeDraftStatus(
            dupDraft(DuplicateResolution.SKIP, selected = true)
        )
        assertEquals(DraftStatus.DUPLICATE_QUESTION, out.status)
        assertFalse(out.selected)
        assertFalse(out.forceSaveAsSeparate)
    }

    @Test
    fun reviewKeepsDuplicateStatusAndPreservesSelection() {
        val out = OfflinePyqParsers.finalizeDraftStatus(
            dupDraft(DuplicateResolution.REVIEW, selected = true)
        )
        assertEquals(DraftStatus.DUPLICATE_QUESTION, out.status)
        assertTrue(out.selected)
        assertFalse(out.forceSaveAsSeparate)
    }

    @Test
    fun finalizePreservesManualDeselectionAfterConfirmation() {
        // The checkbox stays authoritative after a confirmation: unselecting
        // must survive status re-computation (updateOfflineDraft re-finalizes).
        val out = OfflinePyqParsers.finalizeDraftStatus(
            dupDraft(DuplicateResolution.NOT_DUPLICATE, selected = false)
        )
        assertEquals(DraftStatus.SUCCESSFULLY_PARSED, out.status)
        assertFalse(out.selected)
        assertTrue(out.forceSaveAsSeparate)
    }

    @Test
    fun plainQuestionNeverForcesSeparateSave() {
        val plain = OfflinePyqDraft(
            tempId = "p1",
            questionText = "Pick the odd one out.",
            optionA = "Mercury",
            optionB = "Venus",
            correctOption = "A"
        )
        assertFalse(plain.forceSaveAsSeparate)
        // A cleared duplicate flag (re-match found nothing) also never forces.
        assertFalse(dupDraft(DuplicateResolution.NOT_DUPLICATE, selected = true).copy(isDuplicate = false).forceSaveAsSeparate)
    }
}
