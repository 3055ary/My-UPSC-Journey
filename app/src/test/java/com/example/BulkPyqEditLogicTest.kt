package com.example

import com.example.data.db.PyqQuestionEntity
import com.example.ui.components.BulkMicrothemeMode
import com.example.ui.components.BulkPyqEditLogic
import com.example.ui.components.BulkPyqPatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Select every question, change a detail once, and all of them change" — the contract the
 * Master Catalog Manager's bulk editor is built on. These tests pin it without a device:
 * untouched fields survive, microtheme links follow the KEEP / ADD / REPLACE mode, and the
 * dialog never claims to change something it will not.
 */
class BulkPyqEditLogicTest {

    private fun question(
        id: Long = 7,
        year: Int = 2023,
        paper: String = "GPSC Prelims • GPSC 05-2026",
        topic: String = "મૂળભૂત અધિકારો",
        source: String = "gpsc-2023.pdf",
        type: String = "MCQ",
        method: String = "",
        explanation: String = "જૂની સમજૂતી",
        answer: String = "B",
        examName: String = "GPSC",
        examCategory: String = "GPSC",
        examId: Long? = 2,
        subjectId: Long? = 10,
        status: String = "NOT_VERIFIED",
        bookmarked: Boolean = false
    ) = PyqQuestionEntity(
        id = id,
        questionText = "પ્રશ્ન $id",
        optionA = "A",
        optionB = "B",
        optionC = "C",
        optionD = "D",
        correctOption = answer,
        explanation = explanation,
        examYear = year,
        paper = paper,
        topicName = topic,
        sourcePdfName = source,
        questionType = type,
        solutionMethod = method,
        examName = examName,
        examCategory = examCategory,
        examId = examId,
        subjectId = subjectId,
        verificationStatus = status,
        isBookmarked = bookmarked,
        contentHash = "hash-$id",
        createdAt = 1_000L,
        personalNotes = "મારી નોંધ",
        imagePathsJson = "[\"a.png\"]"
    )

    // ---------- "change once, all change" ----------

    @Test
    fun onePatchTouchesEverySelectedQuestion() {
        val rows = listOf(question(id = 1), question(id = 2, year = 2019), question(id = 3))
        val patch = BulkPyqPatch(
            examYear = 2024,
            paper = "GPSC Prelims • GPSC 240/2024-25",
            questionType = "TWO_STATEMENT_STANDARD",
            solutionMethod = "કાઢીનાખવાની રીત",
            sourcePdfName = "my-import.pdf",
            explanation = "નવી સમજૂતી",
            correctOption = "C",
            verificationStatus = "VERIFIED",
            isBookmarked = true
        )

        val updated = rows.map { BulkPyqEditLogic.apply(it, patch) }

        updated.forEach { q ->
            assertEquals(2024, q.examYear)
            assertEquals("GPSC Prelims • GPSC 240/2024-25", q.paper)
            assertEquals("TWO_STATEMENT_STANDARD", q.questionType)
            assertEquals("કાઢીનાખવાની રીત", q.solutionMethod)
            assertEquals("my-import.pdf", q.sourcePdfName)
            assertEquals("નવી સમજૂતી", q.explanation)
            assertEquals("C", q.correctOption)
            assertEquals("VERIFIED", q.verificationStatus)
            assertFalse("verified rows never keep the review flag", q.needsReview)
            assertTrue(q.isBookmarked)
            // identity, media and history are never rebuilt by a bulk edit
            assertEquals("hash-${q.id}", q.contentHash)
            assertEquals("મારી નોંધ", q.personalNotes)
            assertEquals("[\"a.png\"]", q.imagePathsJson)
            assertEquals(1_000L, q.createdAt)
        }
    }

    @Test
    fun untouchedFieldsSurviveAndNullMeansKeep() {
        val original = question(year = 2019, paper = "જૂનું પેપર", topic = "જૂનો ટોપિક")
        val updated = BulkPyqEditLogic.apply(original, BulkPyqPatch(examYear = 2024))

        assertEquals(2024, updated.examYear)
        assertEquals("જૂનું પેપર", updated.paper)
        assertEquals("જૂનો ટોપિક", updated.topicName)
        assertEquals("gpsc-2023.pdf", updated.sourcePdfName)
        assertEquals("B", updated.correctOption)
        assertEquals("જૂની સમજૂતી", updated.explanation)
        assertEquals(original, updated.copy(examYear = 2019))
    }

    @Test
    fun examPickRewritesNameCategoryAndLink() {
        val updated = BulkPyqEditLogic.apply(
            question(),
            BulkPyqPatch(examName = "UPSC CSE", examCategory = "UPSC", examId = 1)
        )
        assertEquals("UPSC CSE", updated.examName)
        assertEquals("UPSC", updated.examCategory)
        assertEquals(1L, updated.examId)
    }

    @Test
    fun verificationModeAlsoClearsTheReviewFlag() {
        val verified = BulkPyqEditLogic.apply(
            question(status = "NEEDS_REVIEW"),
            BulkPyqPatch(verificationStatus = "VERIFIED")
        )
        assertEquals("VERIFIED", verified.verificationStatus)
        assertFalse(verified.needsReview)

        val needsReview = BulkPyqEditLogic.apply(
            question(status = "VERIFIED"),
            BulkPyqPatch(verificationStatus = "NEEDS_REVIEW")
        )
        assertEquals("NEEDS_REVIEW", needsReview.verificationStatus)
        assertTrue(needsReview.needsReview)
    }

    // ---------- microtheme links ----------

    @Test
    fun microthemeModesKeepAddAndReplace() {
        val current = listOf(1L, 2L)

        assertEquals(
            current,
            BulkPyqEditLogic.microthemeIds(current, BulkPyqPatch(microthemeMode = BulkMicrothemeMode.KEEP))
        )
        assertEquals(
            listOf(1L, 2L, 3L, 4L),
            BulkPyqEditLogic.microthemeIds(
                current,
                BulkPyqPatch(microthemeMode = BulkMicrothemeMode.ADD, microthemeIds = listOf(3, 4, 1))
            )
        )
        assertEquals(
            listOf(5L),
            BulkPyqEditLogic.microthemeIds(
                current,
                BulkPyqPatch(microthemeMode = BulkMicrothemeMode.REPLACE, microthemeIds = listOf(5, 5))
            )
        )
        // "replace with nothing picked" must not silently unlink everything
        assertEquals(
            current,
            BulkPyqEditLogic.microthemeIds(
                current,
                BulkPyqPatch(microthemeMode = BulkMicrothemeMode.REPLACE, microthemeIds = emptyList())
            )
        )
    }

    // ---------- dialog gating ----------

    @Test
    fun emptyPatchIsANoOpAndConfirmStaysDisabled() {
        assertTrue(BulkPyqEditLogic.isNoOp(BulkPyqPatch.EMPTY))
        assertTrue(BulkPyqEditLogic.changedFieldLabels(BulkPyqPatch.EMPTY).isEmpty())
        assertTrue(
            "a microtheme mode with nothing picked changes nothing",
            BulkPyqEditLogic.isNoOp(BulkPyqPatch(microthemeMode = BulkMicrothemeMode.REPLACE))
        )

        assertFalse(BulkPyqEditLogic.isNoOp(BulkPyqPatch(examYear = 2024)))
        assertFalse(BulkPyqEditLogic.isNoOp(BulkPyqPatch(isBookmarked = false)))
        assertFalse(
            BulkPyqEditLogic.isNoOp(
                BulkPyqPatch(microthemeMode = BulkMicrothemeMode.ADD, microthemeIds = listOf(9))
            )
        )
    }

    @Test
    fun changedFieldLabelsNameExactlyWhatWillChange() {
        val patch = BulkPyqPatch(
            examYear = 2024,
            subjectId = 10,
            paper = "પેપર",
            questionType = "MCQ",
            solutionMethod = "ગણતરી",
            explanation = "સમજ",
            correctOption = "A",
            verificationStatus = "VERIFIED",
            isBookmarked = true,
            microthemeMode = BulkMicrothemeMode.ADD,
            microthemeIds = listOf(3, 4)
        )
        assertEquals(
            listOf(
                "વર્ષ", "વિષય", "પેપર", "પ્રશ્નનો પ્રકાર", "સોલ્વ કરવાની રીત",
                "સમજૂતી", "જવાબ", "માઇક્રોથીમ (ઉમેરો)", "ચકાસણી", "બુકમાર્ક"
            ),
            BulkPyqEditLogic.changedFieldLabels(patch)
        )
    }

    @Test
    fun selectAllHelperReturnsEveryVisibleId() {
        val ids = BulkPyqEditLogic.idsOf(listOf(question(id = 3), question(id = 9), question(id = 3)))
        assertEquals(setOf(3L, 9L), ids)
        assertTrue(BulkPyqEditLogic.idsOf(emptyList()).isEmpty())
    }
    @Test
    fun clearingSourceBlanksItAndKeepsEverythingElse() {
        val updated = BulkPyqEditLogic.apply(
            question(source = "gpsc-2023.pdf"),
            BulkPyqPatch(sourcePdfName = "")
        )
        assertEquals("", updated.sourcePdfName)
        assertEquals("GPSC Prelims • GPSC 05-2026", updated.paper)
        assertEquals("મૂળભૂત અધિકારો", updated.topicName)
        assertEquals(2023, updated.examYear)
    }

    @Test
    fun clearingPaperTopicAndExplanationBlanksEach() {
        val updated = BulkPyqEditLogic.apply(
            question(),
            BulkPyqPatch(paper = "", topicName = "", explanation = "")
        )
        assertEquals("", updated.paper)
        assertEquals("", updated.topicName)
        assertEquals("", updated.explanation)
        assertEquals("gpsc-2023.pdf", updated.sourcePdfName)
    }

    @Test
    fun clearOnlyPatchIsAChangeAndLabelsSayItBlanks() {
        val patch = BulkPyqPatch(sourcePdfName = "", examYear = 0)
        assertFalse(BulkPyqEditLogic.isNoOp(patch))
        val labels = BulkPyqEditLogic.changedFieldLabels(patch)
        assertTrue(labels.contains("સોર્સ / PDF ખાલી થશે"))
        assertTrue(labels.contains("વર્ષ ખાલી થશે"))
        val updated = BulkPyqEditLogic.apply(question(), patch)
        assertEquals("", updated.sourcePdfName)
        assertEquals(0, updated.examYear)
    }


    // ---------- "સોર્સ સાવ ખાલી કરો" (user report) ----------

    @Test
    fun clearSourceWipesEverySourceColumn() {
        // A question imported from a PDF keeps its source in five different columns; the card
        // prints them together, so clearing only sourcePdfName looked like it did nothing.
        val row = question(id = 5).copy(
            sourcePdfName = "gpsc-2023.pdf",
            sourceBook = "NCERT ભારતીય રાજવ્યવસ્થા",
            sourceChapter = "પ્રકરણ 5",
            sourcePageNumber = 42,
            officialKeyReference = "Source: gpsc-2023.pdf"
        )

        val cleared = BulkPyqEditLogic.apply(row, BulkPyqPatch(clearAllSource = true))

        assertEquals("", cleared.sourcePdfName)
        assertEquals("", cleared.sourceBook)
        assertEquals("", cleared.sourceChapter)
        assertEquals(0, cleared.sourcePageNumber)
        assertEquals("", cleared.officialKeyReference)
        // Everything else is untouched.
        assertEquals(row.questionText, cleared.questionText)
        assertEquals(row.topicName, cleared.topicName)
        assertEquals(row.paper, cleared.paper)
        assertEquals(row.contentHash, cleared.contentHash)
        assertEquals(row.personalNotes, cleared.personalNotes)
        assertEquals(row.imagePathsJson, cleared.imagePathsJson)
        assertEquals(row.id, cleared.id)
    }

    @Test
    fun clearSourceKeepsARealAnswerKeyReference() {
        val row = question(id = 6).copy(officialKeyReference = "અધિકૃત જવાબ કી: GPSC 2023 પ્રશ્ન 14")
        val cleared = BulkPyqEditLogic.apply(row, BulkPyqPatch(clearAllSource = true))
        assertEquals("અધિકૃત જવાબ કી: GPSC 2023 પ્રશ્ન 14", cleared.officialKeyReference)
        assertEquals("", cleared.sourcePdfName)
    }

    @Test
    fun clearSourceCanBeCombinedWithANewSourceText() {
        val cleared = BulkPyqEditLogic.apply(
            question(id = 7),
            BulkPyqPatch(sourcePdfName = "new-import.pdf", clearAllSource = true)
        )
        assertEquals("new-import.pdf", cleared.sourcePdfName)
        assertEquals("", cleared.sourceBook)
        assertEquals(0, cleared.sourcePageNumber)
    }

    @Test
    fun clearSourceIsAnnouncedAndNeverANoOp() {
        assertFalse(BulkPyqEditLogic.isNoOp(BulkPyqPatch(clearAllSource = true)))
        val labels = BulkPyqEditLogic.changedFieldLabels(BulkPyqPatch(clearAllSource = true))
        assertTrue(labels.any { it.contains("સોર્સ સાવ ખાલી") })
        // A clear-only patch must still be announced as one changed field.
        assertEquals(1, labels.size)
    }
}
