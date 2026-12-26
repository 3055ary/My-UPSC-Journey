package com.example

import com.example.data.db.MAINS_SYLLABUS_ID_BASE
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.SubjectEntity
import com.example.ui.screens.PyqStage
import com.example.ui.screens.microthemesForStage
import com.example.ui.screens.questionsForStage
import com.example.ui.screens.subjectsForStage
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The Prelims/Mains selection drives what subjects and microthemes the app shows.
 * Mains copies live in the same tables with ids >= MAINS_SYLLABUS_ID_BASE.
 */
class StageFilterSheetTest {

    private fun subject(id: Long) = SubjectEntity(
        id = id,
        name = "Subj $id",
        gujaratiName = "SubjGu $id",
        paperTag = "",
        colorHex = "#FFFFFF",
        sortOrder = 1
    )

    private fun micro(id: Long, subjectId: Long) = MicrothemeEntity(
        id = id,
        subjectId = subjectId,
        srNo = 1,
        name = "Micro $id",
        historicalQuestionCount = 0
    )

    private fun q(id: Long, stage: String) = PyqQuestionEntity(
        id = id, questionText = "Q$id", optionA = "", optionB = "", optionC = "", optionD = "",
        contentHash = "hash_$id", stage = stage
    )

    @Test
    fun subjectsFilterByStageIdRange() {
        val prelims = subject(1)
        val mainsCopy = subject(MAINS_SYLLABUS_ID_BASE + 1)
        val combined = listOf(prelims, mainsCopy)
        assertEquals(listOf(1L), combined.subjectsForStage(PyqStage.PRELIMS).map { it.id })
        assertEquals(listOf(MAINS_SYLLABUS_ID_BASE + 1), combined.subjectsForStage(PyqStage.MAINS).map { it.id })
    }

    @Test
    fun microthemesFilterByStageIdRange() {
        val prelims = micro(1, 1)
        val mainsCopy = micro(MAINS_SYLLABUS_ID_BASE + 1, 1)
        val combined = listOf(prelims, mainsCopy)
        assertEquals(listOf(1L), combined.microthemesForStage(PyqStage.PRELIMS).map { it.id })
        assertEquals(listOf(MAINS_SYLLABUS_ID_BASE + 1), combined.microthemesForStage(PyqStage.MAINS).map { it.id })
    }

    @Test
    fun questionsFilterByStageValue() {
        val bank = listOf(q(1, PyqStage.PRELIMS), q(2, PyqStage.MAINS), q(3, PyqStage.PRELIMS))
        assertEquals(listOf(1L, 3L), bank.questionsForStage(PyqStage.PRELIMS).map { it.id })
        assertEquals(listOf(2L), bank.questionsForStage(PyqStage.MAINS).map { it.id })
        // Unknown stage values fall back to the Prelims list (same rule as PyqStage.matches)
        assertEquals(listOf(1L, 3L), bank.questionsForStage("UNKNOWN").map { it.id })
    }
}
