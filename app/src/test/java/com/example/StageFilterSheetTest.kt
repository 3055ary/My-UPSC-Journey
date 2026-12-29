package com.example

import com.example.data.db.MAINS_SYLLABUS_ID_BASE
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.SubjectEntity
import com.example.ui.screens.PyqStage
import com.example.ui.screens.STAGE_FILTER_ALL
import com.example.ui.screens.STAGE_FILTER_MAINS
import com.example.ui.screens.STAGE_FILTER_PRELIMS
import com.example.ui.screens.allMicrothemes
import com.example.ui.screens.allSubjects
import com.example.ui.screens.microthemesForStage
import com.example.ui.screens.questionsForStage
import com.example.ui.screens.stageFilterForStages
import com.example.ui.screens.stagesForStageFilter
import com.example.ui.screens.subjectsForStage
import com.example.ui.screens.questionMatchesStageFilter
import com.example.ui.viewmodel.HomeSyllabusUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
        // An unknown stage matches nothing (same rule as PyqStage.matches).
        assertEquals(emptyList<Long>(), bank.questionsForStage("UNKNOWN").map { it.id })
    }

    @Test
    fun stageFilterHelpersRoundTrip() {
        // The persisted app-wide switch (syllabusStageFilter) and the pill selection
        // (PyqStage set) map to each other in both directions.
        assertEquals(emptySet<String>(), stagesForStageFilter(STAGE_FILTER_ALL))
        assertEquals(setOf(PyqStage.PRELIMS), stagesForStageFilter(STAGE_FILTER_PRELIMS))
        assertEquals(setOf(PyqStage.MAINS), stagesForStageFilter(STAGE_FILTER_MAINS))

        assertEquals(STAGE_FILTER_ALL, stageFilterForStages(emptySet()))
        assertEquals(STAGE_FILTER_ALL, stageFilterForStages(setOf(PyqStage.PRELIMS, PyqStage.MAINS)))
        assertEquals(STAGE_FILTER_PRELIMS, stageFilterForStages(setOf(PyqStage.PRELIMS)))
        assertEquals(STAGE_FILTER_MAINS, stageFilterForStages(setOf(PyqStage.MAINS)))
    }

    @Test
    fun questionMatchesStageFilterScopesEachStage() {
        // "ALL" keeps both stages; a picked stage keeps only its own questions —
        // so the whole app can gate the question bank on one switch.
        assertTrue(questionMatchesStageFilter(PyqStage.PRELIMS, STAGE_FILTER_ALL))
        assertTrue(questionMatchesStageFilter(PyqStage.MAINS, STAGE_FILTER_ALL))
        assertTrue(questionMatchesStageFilter(PyqStage.PRELIMS, STAGE_FILTER_PRELIMS))
        assertFalse(questionMatchesStageFilter(PyqStage.MAINS, STAGE_FILTER_PRELIMS))
        assertTrue(questionMatchesStageFilter(PyqStage.MAINS, STAGE_FILTER_MAINS))
        assertFalse(questionMatchesStageFilter(PyqStage.PRELIMS, STAGE_FILTER_MAINS))
    }

    @Test
    fun allSubjectHelpersDeduplicateTheGatedCatalog() {
        // When the stage filter is MAINS, the ViewModel puts the Mains rows in
        // `subjects` too — the combined helpers must not list a row twice.
        val state = HomeSyllabusUiState(
            subjects = listOf(subject(MAINS_SYLLABUS_ID_BASE + 1)),
            mainsSubjects = listOf(subject(MAINS_SYLLABUS_ID_BASE + 1)),
            microthemes = listOf(micro(MAINS_SYLLABUS_ID_BASE + 1, MAINS_SYLLABUS_ID_BASE + 1)),
            mainsMicrothemes = listOf(micro(MAINS_SYLLABUS_ID_BASE + 1, MAINS_SYLLABUS_ID_BASE + 1))
        )
        assertEquals(listOf(MAINS_SYLLABUS_ID_BASE + 1L), state.allSubjects().map { it.id })
        assertEquals(listOf(MAINS_SYLLABUS_ID_BASE + 1L), state.allMicrothemes().map { it.id })
    }
}
