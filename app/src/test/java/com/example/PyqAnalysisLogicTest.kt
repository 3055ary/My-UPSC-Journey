package com.example

import com.example.data.db.ExamEntity
import com.example.data.db.LatestQuestionAttemptRow
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.SubjectEntity
import com.example.ui.screens.PyqAnalysisLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the analysis-screen computation: counts must reflect the questions actually
 * linked in the bank (never the historical PDF metadata), the exam pills must
 * behave as a multi-select, Top-80 and coverage must be computed from real counts,
 * and the year graph must aggregate only the selected exams' dated questions.
 */
class PyqAnalysisLogicTest {

    private val upsc = ExamEntity(id = 1, name = "UPSC CSE", shortCode = "UPSC")
    private val gpsc = ExamEntity(id = 2, name = "GPSC", shortCode = "GPSC")
    private val exams = listOf(upsc, gpsc)

    private val subject = SubjectEntity(
        id = 10,
        name = "Polity",
        gujaratiName = "Polity",
        paperTag = "",
        colorHex = "#123456",
        sortOrder = 1
    )

    private fun micro(id: Long, historical: Int) = MicrothemeEntity(
        id = id,
        subjectId = 10,
        srNo = id.toInt(),
        name = "Theme $id",
        historicalQuestionCount = historical
    )

    private fun q(
        id: Long,
        year: Int,
        examId: Long? = 1L,
        examName: String = "UPSC CSE",
        examCategory: String = "UPSC"
    ) = PyqQuestionEntity(
        id = id,
        questionText = "Q$id",
        optionA = "A",
        optionB = "B",
        optionC = "C",
        optionD = "D",
        examYear = year,
        examId = examId,
        examName = examName,
        examCategory = examCategory,
        contentHash = "hash$id"
    )

    private fun stat(
        id: Long,
        count: Int
    ) = com.example.ui.screens.MicrothemePyqStat(
        microtheme = micro(id, historical = 999),
        subjectName = "Polity",
        subjectColor = "#123456",
        pyqCount = count,
        attemptedCount = 0,
        correctCount = 0
    )

    @Test
    fun statsCountActualLinkedQuestionsNeverHistoricalMetadata() {
        val themes = listOf(micro(1, historical = 999), micro(2, historical = 500))
        val questions = listOf(q(11, 2020), q(12, 2021))
        val links = listOf(
            QuestionMicrothemeCrossRef(questionId = 11, microthemeId = 1),
            QuestionMicrothemeCrossRef(questionId = 12, microthemeId = 1)
        )

        val stats = PyqAnalysisLogic.buildStats(
            microthemes = themes,
            subjects = listOf(subject),
            exams = exams,
            links = links,
            questions = questions,
            attemptMap = emptyMap(),
            selectedExamIds = emptySet()
        )

        val byId = stats.associateBy { it.microtheme.id }
        assertEquals("linked questions only", 2, byId.getValue(1).pyqCount)
        assertEquals(
            "unlinked theme must report 0, not the historical PDF metadata",
            0,
            byId.getValue(2).pyqCount
        )
    }

    @Test
    fun attemptStatsComeFromLinkedQuestions() {
        val themes = listOf(micro(1, historical = 0))
        val questions = listOf(q(11, 2020), q(12, 2021))
        val links = listOf(
            QuestionMicrothemeCrossRef(questionId = 11, microthemeId = 1),
            QuestionMicrothemeCrossRef(questionId = 12, microthemeId = 1)
        )
        val attempts = mapOf(
            11L to LatestQuestionAttemptRow(questionId = 11, isCorrect = true),
            12L to LatestQuestionAttemptRow(questionId = 12, isCorrect = false)
        )

        val stats = PyqAnalysisLogic.buildStats(
            microthemes = themes,
            subjects = listOf(subject),
            exams = exams,
            links = links,
            questions = questions,
            attemptMap = attempts,
            selectedExamIds = emptySet()
        ).single()

        assertEquals(2, stats.attemptedCount)
        assertEquals(1, stats.correctCount)
    }

    @Test
    fun multiExamSelectionNarrowsStats() {
        val themes = listOf(micro(1, historical = 0))
        val questions = listOf(
            q(11, 2020, examId = 1),
            q(12, 2021, examId = 2, examName = "GPSC", examCategory = "GPSC"),
            q(13, 2022, examId = 1)
        )
        val links = questions.map {
            QuestionMicrothemeCrossRef(questionId = it.id, microthemeId = 1)
        }

        fun countFor(sel: Set<Long>) = PyqAnalysisLogic.buildStats(
            microthemes = themes,
            subjects = listOf(subject),
            exams = exams,
            links = links,
            questions = questions,
            attemptMap = emptyMap(),
            selectedExamIds = sel
        ).single().pyqCount

        assertEquals("empty selection = all exams", 3, countFor(emptySet()))
        assertEquals(2, countFor(setOf(1L)))
        assertEquals(1, countFor(setOf(2L)))
        assertEquals("multi-select unions the exams", 3, countFor(setOf(1L, 2L)))
    }

    @Test
    fun legacyRowsWithoutExamIdMatchByLabel() {
        val legacyGpsc = q(21, 2019, examId = null, examName = "GPSC", examCategory = "GPSC")
        val legacyUpsc = q(22, 2019, examId = null, examName = "UPSC CSE", examCategory = "UPSC")

        assertTrue(PyqAnalysisLogic.matchesExam(legacyGpsc, exams, setOf(2L)))
        assertFalse(PyqAnalysisLogic.matchesExam(legacyGpsc, exams, setOf(1L)))
        assertTrue(PyqAnalysisLogic.matchesExam(legacyUpsc, exams, setOf(1L)))
        assertTrue("empty selection keeps everything", PyqAnalysisLogic.matchesExam(legacyGpsc, exams, emptySet()))
    }

    @Test
    fun topFilterSupportsTop80AndAll() {
        val stats = (1..100).map { stat(it.toLong(), count = 101 - it) }

        assertEquals(10, PyqAnalysisLogic.applyTopFilter(stats, "TOP10").size)
        assertEquals(20, PyqAnalysisLogic.applyTopFilter(stats, "TOP20").size)
        assertEquals(30, PyqAnalysisLogic.applyTopFilter(stats, "TOP30").size)
        assertEquals(80, PyqAnalysisLogic.applyTopFilter(stats, "TOP80").size)
        assertEquals(100, PyqAnalysisLogic.applyTopFilter(stats, "ALL").size)
        // Top-N keeps the highest-count themes first (stats arrive pre-sorted)
        assertEquals(100, PyqAnalysisLogic.applyTopFilter(stats, "TOP10").first().pyqCount)
    }

    @Test
    fun coverageReportsShareOfThemesWithRealQuestions() {
        val stats = listOf(stat(1, count = 5), stat(2, count = 0), stat(3, count = 2))

        val (covered, total, percent) = PyqAnalysisLogic.coverage(stats)
        assertEquals(2, covered)
        assertEquals(3, total)
        assertEquals(67, percent)

        val (c0, t0, p0) = PyqAnalysisLogic.coverage(emptyList())
        assertEquals(0, c0)
        assertEquals(0, t0)
        assertEquals(0, p0)

        val (c1, t1, p1) = PyqAnalysisLogic.coverage(listOf(stat(1, count = 1), stat(2, count = 1)))
        assertEquals(2, c1)
        assertEquals(2, t1)
        assertEquals(100, p1)
    }

    @Test
    fun yearDistributionGroupsSortedExcludesUndatedAndHonoursExamFilter() {
        val questions = listOf(
            q(11, 2020, examId = 1),
            q(12, 2020, examId = 1),
            q(13, 2019, examId = 1),
            q(14, 0, examId = 1),                 // no year -> excluded
            q(15, 2021, examId = 2, examName = "GPSC", examCategory = "GPSC")
        )

        val all = PyqAnalysisLogic.yearDistribution(questions, exams, emptySet())
        assertEquals(listOf(2019 to 1, 2020 to 2, 2021 to 1), all)

        val upscOnly = PyqAnalysisLogic.yearDistribution(questions, exams, setOf(1L))
        assertEquals(listOf(2019 to 1, 2020 to 2), upscOnly)

        val gpscOnly = PyqAnalysisLogic.yearDistribution(questions, exams, setOf(2L))
        assertEquals(listOf(2021 to 1), gpscOnly)
    }
}
