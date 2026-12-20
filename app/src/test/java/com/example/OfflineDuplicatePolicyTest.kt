package com.example

import com.example.data.db.PyqQuestionEntity
import com.example.data.pyqimport.DraftStatus
import com.example.data.pyqimport.DuplicateResolution
import com.example.data.pyqimport.OfflinePdfTextExtractor
import com.example.data.pyqimport.OfflinePyqDraft
import com.example.data.pyqimport.OfflinePyqParsers
import com.example.data.pyqimport.OfflineSubjectMapper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.junit.runner.RunWith

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OfflineDuplicatePolicyTest {

    private val existing = PyqQuestionEntity(
        id = 42L,
        questionText = "Which constitutional amendment added Fundamental Duties to the Indian Constitution?",
        optionA = "42nd Amendment",
        optionB = "44th Amendment",
        optionC = "40th Amendment",
        optionD = "52nd Amendment",
        examYear = 2024,
        contentHash = "existing-exact-hash"
    )

    private fun draft(text: String, optionA: String = "42nd Amendment") = OfflinePyqDraft(
        tempId = "new-question",
        questionNumber = "1186",
        questionText = text,
        optionA = optionA,
        optionB = "44th Amendment",
        optionC = "40th Amendment",
        optionD = "52nd Amendment",
        correctOption = "A",
        examYear = 2024
    )

    @Test
    fun exactDatabaseDuplicateKeepsSkipAndUnselected() {
        val candidate = draft(existing.questionText)
        val match = OfflineSubjectMapper.findDuplicateMatchDetailed(
            candidate,
            listOf(existing),
            emptyList()
        )
        val result = OfflinePyqParsers.finalizeDraftStatus(
            OfflinePyqParsers.applyDuplicateMatch(candidate, match)
        )

        assertTrue(match?.isExact == true)
        assertEquals(DuplicateResolution.SKIP, result.duplicateResolution)
        assertEquals(DraftStatus.DUPLICATE_QUESTION, result.status)
        assertFalse(result.selected)
    }

    @Test
    fun similarButDistinctQuestionStaysSelectedForReview() {
        val candidate = draft(
            "Which constitutional amendment added Fundamental Duties to the Indian Constitution in 1976?",
            optionA = "42nd Amendment, 1976"
        )
        val match = OfflineSubjectMapper.findDuplicateMatchDetailed(
            candidate,
            listOf(existing),
            emptyList()
        )
        val result = OfflinePyqParsers.finalizeDraftStatus(
            OfflinePyqParsers.applyDuplicateMatch(candidate, match)
        )

        assertTrue(match != null)
        assertFalse(match!!.isExact)
        assertEquals(DuplicateResolution.REVIEW, result.duplicateResolution)
        assertEquals(DraftStatus.DUPLICATE_QUESTION, result.status)
        assertTrue(result.selected)
    }

    @Test
    fun activeOfflinePdfSmallBatchKeepsDistinctSimilarQuestionSelectable() = runBlocking {
        val existingText =
            "Which of the following statements about the Indian Constitution is correct according to the latest official exam pattern?"
        val distinctText =
            "Which of the following statements about the Indian Parliament is correct according to the latest official exam pattern?"
        val existingRow = PyqQuestionEntity(
            id = 1L,
            questionText = existingText,
            optionA = "Existing A",
            optionB = "Existing B",
            optionC = "Existing C",
            optionD = "Existing D",
            correctOption = "A",
            examYear = 2024,
            contentHash = OfflineSubjectMapper.computeNormalizedHash(existingText, "Existing A", "Existing B")
        )
        val raw = """
            1. $existingText
            (a) Existing A
            (b) Existing B
            (c) Existing C
            (d) Existing D
            Ans: A

            1186. $distinctText
            (a) Existing A
            (b) New B
            (c) New C
            (d) New D
            Ans: A
        """.trimIndent()

        val outcome = OfflinePdfTextExtractor.combinePagesAndParse(
            rawPageTexts = listOf(20 to raw),
            sourceName = "additional_questions.pdf",
            existingQuestions = listOf(existingRow)
        )

        assertEquals(2, outcome.drafts.size)
        val exact = outcome.drafts.single { it.questionNumber == "1" }
        assertEquals(DuplicateResolution.SKIP, exact.duplicateResolution)
        assertFalse(exact.selected)
        val distinct = outcome.drafts.single { it.questionNumber == "1186" }
        assertTrue(distinct.isDuplicate)
        assertEquals(DuplicateResolution.REVIEW, distinct.duplicateResolution)
        assertEquals(DraftStatus.DUPLICATE_QUESTION, distinct.status)
        assertTrue(distinct.selected)
    }
}
