package com.example

import com.example.data.db.MAINS_SYLLABUS_ID_BASE
import com.example.data.db.MainsSyllabusCopySql
import com.example.data.db.isMainsSyllabusId
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.ui.screens.isMainsOnlyScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainsSyllabusCopyTest {

    @Test
    fun mainsIdsNeverCollideWithPrelimsIds() {
        assertFalse(isMainsSyllabusId(999_999L))
        assertTrue(isMainsSyllabusId(MAINS_SYLLABUS_ID_BASE))
        assertTrue(isMainsSyllabusId(MAINS_SYLLABUS_ID_BASE + 2_000L))
    }

    @Test
    fun copySqlUsesTheSameBaseAsTheIdHelpers() {
        assertTrue(MainsSyllabusCopySql.SUBJECTS.contains("+ ${MAINS_SYLLABUS_ID_BASE}"))
        assertTrue(MainsSyllabusCopySql.MICROTHEMES.contains("+ ${MAINS_SYLLABUS_ID_BASE}"))
    }

    @Test
    fun prelimsAndMainsCopiesOfTheSameSubjectAreSeparateRows() {
        val prelimsSubject = 5L
        val mainsSubject = prelimsSubject + MAINS_SYLLABUS_ID_BASE
        val microthemes = listOf(
            com.example.data.db.MicrothemeEntity(id = 50, subjectId = prelimsSubject, srNo = 0, name = "a", historicalQuestionCount = 0),
            com.example.data.db.MicrothemeEntity(id = 50 + MAINS_SYLLABUS_ID_BASE, subjectId = mainsSubject, srNo = 0, name = "a", historicalQuestionCount = 0)
        )
        val links = listOf(
            QuestionMicrothemeCrossRef(questionId = 1, microthemeId = 50),
            QuestionMicrothemeCrossRef(questionId = 2, microthemeId = 50 + MAINS_SYLLABUS_ID_BASE)
        )
        val questions = listOf(
            com.example.data.db.PyqQuestionEntity(id = 1, questionText = "q", optionA = "a", optionB = "b", optionC = "c", optionD = "d", examYear = 2024, subjectId = null, stage = "PRELIMS", contentHash = "h1"),
            com.example.data.db.PyqQuestionEntity(id = 2, questionText = "q", optionA = "a", optionB = "b", optionC = "c", optionD = "d", examYear = 2024, subjectId = null, stage = "MAINS", contentHash = "h2")
        )
        val counts = com.example.ui.screens.PyqAnalysisLogic.questionCountsBySubject(questions, links, microthemes)
        assertEquals(1, counts[prelimsSubject])
        assertEquals(1, counts[mainsSubject])
    }

    @Test
    fun mainsOnlyScopeIsOnlyTheMainsStage() {
        assertTrue(isMainsOnlyScope(setOf("MAINS")))
        assertFalse(isMainsOnlyScope(setOf("MAINS", "PRELIMS")))
        assertFalse(isMainsOnlyScope(setOf("PRELIMS")))
        assertFalse(isMainsOnlyScope(emptySet()))
    }
}
