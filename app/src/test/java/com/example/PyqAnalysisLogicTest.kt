package com.example

import com.example.data.db.ExamEntity
import com.example.data.db.LatestQuestionAttemptRow
import com.example.data.db.MAINS_SYLLABUS_ID_BASE
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.SubjectEntity
import com.example.ui.screens.PyqAnalysisLogic
import com.example.ui.screens.PyqNature
import com.example.ui.screens.PyqStage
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
        examCategory: String = "UPSC",
        subjectId: Long? = 10L,
        source: String = "Bank.pdf",
        qType: String = "MCQ",
        paperLabel: String = "",
        sourceBook: String = ""
    ) = PyqQuestionEntity(
        id = id,
        questionText = "Q$id",
        optionA = "A",
        optionB = "B",
        optionC = "C",
        optionD = "D",
        examYear = year,
        subjectId = subjectId,
        sourcePdfName = source,
        paper = paperLabel,
        sourceBook = sourceBook,
        examId = examId,
        examName = examName,
        examCategory = examCategory,
        questionType = qType,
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

    @Test
    fun yearSelectionNarrowsStatsAndBreakdowns() {
        val themes = listOf(micro(1, historical = 500))
        val links = listOf(
            QuestionMicrothemeCrossRef(microthemeId = 1, questionId = 1),
            QuestionMicrothemeCrossRef(microthemeId = 1, questionId = 2)
        )
        val questions = listOf(q(1, year = 2020), q(2, year = 2021))

        val all = PyqAnalysisLogic.buildStats(themes, listOf(subject), exams, links, questions, emptyMap())
        assertEquals(2, all.first().pyqCount)

        val y2020 = PyqAnalysisLogic.buildStats(
            themes, listOf(subject), exams, links, questions, emptyMap(), selectedYears = setOf(2020)
        )
        assertEquals(1, y2020.first().pyqCount)
        assertEquals(listOf(2020 to 1), y2020.first().yearCounts)
    }

    @Test
    fun breakdownsAggregateYearsExamsSourcesAndTypes() {
        val themes = listOf(micro(1, historical = 500))
        val links = (1L..4L).map { QuestionMicrothemeCrossRef(microthemeId = 1, questionId = it) }
        val questions = listOf(
            q(1, year = 2020, examId = 1L, source = "Polity.pdf", qType = "MCQ",
                sourceBook = "NCERT Polity"),
            q(2, year = 2020, examId = 2L, examName = "GPSC", examCategory = "GPSC",
                source = "Polity.pdf", qType = "STATEMENT",
                sourceBook = "NCERT Polity"),
            q(3, year = 2021, examId = 1L, source = "Laxmi.pdf", qType = "MCQ",
                paperLabel = "STI 2026 • Laxmi Publication"),
            q(4, year = 0, examId = 1L, source = "", qType = "")
        )
        val stat = PyqAnalysisLogic.buildStats(
            themes, listOf(subject), exams, links, questions, emptyMap()
        ).first()

        assertEquals(listOf(2020 to 2, 2021 to 1), stat.yearCounts) // year 0 excluded
        assertEquals(listOf("UPSC CSE" to 3, "GPSC" to 1), stat.examCounts)
        // Source buckets are what a question shows (written source / પેપર label), not the
        // imported file name; a question with nothing written lands in the explicit empty bucket.
        assertEquals(
            listOf(
                "NCERT Polity" to 2,
                "Laxmi Publication" to 1,
                com.example.data.db.NO_SOURCE_BUCKET to 1
            ),
            stat.sourceCounts
        )
        assertEquals(listOf("MCQ" to 3, "STATEMENT" to 1), stat.typeCounts) // blank -> MCQ
        assertEquals(setOf(1L, 2L, 3L, 4L), stat.distinctQuestionIds)
    }

    @Test
    fun scopeQuestionsHonoursExamYearAndSubject() {
        val questions = listOf(
            q(1, year = 2020, subjectId = 10L),
            q(2, year = 2021, subjectId = 10L),
            q(3, year = 2020, examId = 2L, examName = "GPSC", examCategory = "GPSC", subjectId = 20L),
            q(4, year = 0, subjectId = 10L)
        )

        assertEquals(4, PyqAnalysisLogic.scopeQuestions(questions, exams, emptySet()).size)

        val upsc2020 = PyqAnalysisLogic.scopeQuestions(
            questions, exams, setOf(1L), emptySet(), setOf(2020)
        )
        assertEquals(listOf(1L), upsc2020.map { it.id })

        val polityOnly = PyqAnalysisLogic.scopeQuestions(questions, exams, emptySet(), setOf(10L))
        assertEquals(listOf(1L, 2L, 4L), polityOnly.map { it.id })

        val gpsc2020Polity = PyqAnalysisLogic.scopeQuestions(
            questions, exams, setOf(2L), setOf(10L), setOf(2020)
        )
        assertTrue(gpsc2020Polity.isEmpty()) // GPSC row is subject 20

        val nullSubject = PyqAnalysisLogic.scopeQuestions(
            listOf(q(9, year = 2020, subjectId = null)), exams, emptySet(), setOf(10L)
        )
        assertTrue(nullSubject.isEmpty()) // null subject never matches a subject pill
    }

    @Test
    fun topCoveredUsesDistinctQuestionsAcrossThemes() {
        val t1 = stat(1, 3).copy(distinctQuestionIds = setOf(1L, 2L, 3L))
        val t2 = stat(2, 2).copy(distinctQuestionIds = setOf(3L, 4L))

        val (distinct, total, pct) = PyqAnalysisLogic.topCovered(listOf(t1, t2), scopeCount = 10)
        assertEquals(4, distinct) // question 3 counted once
        assertEquals(10, total)
        assertEquals(40, pct)

        val fiveOfSix = PyqAnalysisLogic.topCovered(
            listOf(t1.copy(distinctQuestionIds = setOf(1L, 2L, 3L, 4L, 5L))), scopeCount = 6
        )
        assertEquals(83, fiveOfSix.third) // (5*100 + 3) / 6 rounded

        assertEquals(0, PyqAnalysisLogic.topCovered(listOf(t1), scopeCount = 0).third)
        assertEquals(0, PyqAnalysisLogic.topCovered(emptyList(), scopeCount = 10).first)
    }

    @Test
    fun yearDistributionHonoursYearSelection() {
        val questions = listOf(q(1, year = 2020), q(2, year = 2020), q(3, year = 2021), q(4, year = 0))

        val only2020 = PyqAnalysisLogic.yearDistribution(questions, exams, emptySet(), setOf(2020))
        assertEquals(listOf(2020 to 2), only2020)

        val all = PyqAnalysisLogic.yearDistribution(questions, exams, emptySet())
        assertEquals(listOf(2020 to 2, 2021 to 1), all) // undated row excluded
    }

    @Test
    fun syllabusScopeInactiveWhenNothingSelected() {
        val scope = PyqAnalysisLogic.syllabusScope(
            questions = listOf(q(1, year = 2020)),
            links = emptyList(),
            microthemes = listOf(micro(1, historical = 5)),
            exams = exams,
            selectedExamIds = emptySet(),
            selectedYears = emptySet()
        )
        assertFalse(scope.active)
        assertTrue(scope.questionIds.isEmpty())
        assertTrue(scope.microthemeIds.isEmpty())
        assertTrue(scope.subjectIds.isEmpty())
    }

    @Test
    fun syllabusScopeNarrowsQuestionsMicrothemesAndSubjects() {
        val themes = listOf(micro(1, historical = 500)) // subject 10
        val links = listOf(
            QuestionMicrothemeCrossRef(microthemeId = 1, questionId = 1),
            QuestionMicrothemeCrossRef(microthemeId = 1, questionId = 3)
        )
        val questions = listOf(
            q(1, year = 2020, subjectId = 10L),
            q(2, year = 2021, subjectId = 10L),
            q(3, year = 2020, examId = 2L, examName = "GPSC", examCategory = "GPSC", subjectId = 30L)
        )

        // Year-only scope keeps both 2020 rows (any exam); 2021 drops out.
        val byYear = PyqAnalysisLogic.syllabusScope(
            questions, links, themes, exams,
            selectedExamIds = emptySet(), selectedYears = setOf(2020)
        )
        assertTrue(byYear.active)
        assertEquals(setOf(1L, 3L), byYear.questionIds)
        assertEquals(setOf(1L), byYear.microthemeIds)
        // Subject set = owners of scoped microthemes + subjects of scoped questions.
        assertEquals(setOf(10L, 30L), byYear.subjectIds)

        // Exam-only scope (no year filter) keeps every UPSC row: q1 and q2.
        val byExam = PyqAnalysisLogic.syllabusScope(
            questions, links, themes, exams,
            selectedExamIds = setOf(1L), selectedYears = emptySet()
        )
        assertEquals(setOf(1L, 2L), byExam.questionIds)
        assertEquals(setOf(1L), byExam.microthemeIds) // only q1 has a link
        assertEquals(setOf(10L), byExam.subjectIds)

        // A scoped question with no links still keeps its subject visible.
        val noLinks = PyqAnalysisLogic.syllabusScope(
            questions, emptyList(), themes, exams,
            selectedExamIds = setOf(1L), selectedYears = emptySet()
        )
        assertEquals(setOf(1L, 2L), noLinks.questionIds)
        assertTrue(noLinks.microthemeIds.isEmpty())
        assertEquals(setOf(10L), noLinks.subjectIds)
    }

    @Test
    fun countsBySortsByCountDescThenNameAsc() {
        val questions = listOf(
            q(1, year = 2020, source = "B.pdf"),
            q(2, year = 2020, source = "A.pdf"),
            q(3, year = 2020, source = "B.pdf"),
            q(4, year = 2020, source = "A.pdf"),
            q(5, year = 2020, source = "C.pdf")
        )
        val rows = PyqAnalysisLogic.countsBy(questions) { it.sourcePdfName }
        assertEquals(listOf("A.pdf" to 2, "B.pdf" to 2, "C.pdf" to 1), rows) // tie -> name asc

        val types = PyqAnalysisLogic.countsBy(questions) { it.questionType.ifBlank { "MCQ" } }
        assertEquals(listOf("MCQ" to 5), types) // helper defaults every row to MCQ
    }

    @Test
    fun examLabelPrefersLinkedExamNameWithFallbacks() {
        val byId = mapOf(1L to upsc)
        assertEquals("UPSC CSE", PyqAnalysisLogic.examLabel(q(1, year = 2020), byId))
        assertEquals(
            "Legacy Board",
            PyqAnalysisLogic.examLabel(q(2, year = 2020, examId = null, examName = "Legacy Board"), byId)
        )
        // Unknown examId + blank name -> generic UPSC label, never a crash.
        assertEquals(
            "UPSC",
            PyqAnalysisLogic.examLabel(q(3, year = 2020, examId = 99L, examName = ""), byId)
        )
    }


    @Test
    fun coachingInsightsEmptyWithoutQuestions() {
        val lines = PyqAnalysisLogic.coachingInsights(
            subjectCounts = emptyList(),
            yearCounts = emptyList(),
            sourceCounts = emptyList(),
            typeCounts = emptyList(),
            topThemeName = null,
            topThemeCount = 0,
            totalQuestions = 0,
            totalMicrothemes = 100,
            coveredThemes = 0,
            attempted = 0,
            correct = 0
        )
        assertTrue(lines.isEmpty())
    }

    @Test
    fun coachingInsightsCarryFigures() {
        val lines = PyqAnalysisLogic.coachingInsights(
            subjectCounts = listOf("ઇતિહાસ" to 40, "પોલિટી" to 30, "ભૂગોળ" to 30),
            yearCounts = listOf(2020 to 50, 2021 to 50),
            sourceCounts = listOf("A.pdf" to 60),
            typeCounts = listOf("MCQ" to 90),
            topThemeName = "Theme X",
            topThemeCount = 12,
            totalQuestions = 100,
            totalMicrothemes = 200,
            coveredThemes = 100,
            attempted = 10,
            correct = 9
        )
        assertEquals(7, lines.size)
        assertTrue(lines[0].contains("100%"))
        assertTrue(lines[1].contains("50"))
        assertTrue(lines[2].contains("60%"))
        assertTrue(lines[4].contains("12"))
        assertTrue(lines[5].contains("50%"))
        assertTrue(lines[6].contains("90%"))
    }


    @Test
    fun themeCountsScopedAndSortedMostToLeast() {
        val links = listOf(
            1L to 10L, 2L to 10L, 3L to 10L, // theme B: 3 (in scope)
            4L to 20L, 5L to 20L,             // theme A: 2 (in scope)
            6L to 30L                         // theme C: out of scope
        )
        val names = mapOf(10L to "B થીમ", 20L to "A થીમ", 30L to "C થીમ")
        val rows = PyqAnalysisLogic.themeCounts(setOf(1L, 2L, 3L, 4L, 5L), links, names)
        assertEquals(listOf("B થીમ" to 3, "A થીમ" to 2), rows)
    }

    @Test
    fun themeCountsTieByNameAndSkipsUnknownThemes() {
        val links = listOf(1L to 7L, 2L to 8L, 3L to 99L)
        val names = mapOf(7L to "M થીમ", 8L to "K થીમ") // 99 unknown -> skipped
        val rows = PyqAnalysisLogic.themeCounts(setOf(1L, 2L, 3L), links, names)
        assertEquals(listOf("K થીમ" to 1, "M થીમ" to 1), rows) // tie -> name asc
        assertTrue(PyqAnalysisLogic.themeCounts(emptySet(), emptyList(), emptyMap()).isEmpty())
    }

    @Test
    fun questionTypeLabelTranslatesKnownCodesAndPassesCustomOnes() {
        // The 13 "UPSC Prelims MCQ Types" codes -> the reference PDF's Gujarati labels.
        assertEquals("3 વિધાન દાવો-કારણ (વિધાન 1, 2, 3)", PyqAnalysisLogic.questionTypeLabel("THREE_STATEMENT_ASSERT_REASON"))
        assertEquals("5 અથવા તેનાથી વધારે વિધાન", PyqAnalysisLogic.questionTypeLabel("FIVE_OR_MORE_STATEMENTS"))
        assertEquals("3 જોડકા (કોલમ) — કેટલા સાચા છે?", PyqAnalysisLogic.questionTypeLabel("THREE_COLUMN_HOW_MANY_CORRECT"))
        assertEquals("3 જોડકા (કોલમ) — એલીમીનેશન", PyqAnalysisLogic.questionTypeLabel("THREE_COLUMN_ELIMINATION"))
        assertEquals("2 કોલમ જોડકા — કેટલા સાચા છે?", PyqAnalysisLogic.questionTypeLabel("TWO_COLUMN_HOW_MANY_CORRECT"))
        assertEquals("4 વિધાન એલીમીનેશન", PyqAnalysisLogic.questionTypeLabel("FOUR_STATEMENT_ELIMINATION"))
        assertEquals("3 વિધાન એલીમીનેશન", PyqAnalysisLogic.questionTypeLabel("THREE_STATEMENT_ELIMINATION"))
        assertEquals("કેટલા વિધાન સાચા — એક/બે/બધા/કોઈ નહીં", PyqAnalysisLogic.questionTypeLabel("THREE_STATEMENT_HOW_MANY_CORRECT"))
        assertEquals("3 વિધાન જોડકા વિકલ્પ (1&2, 2&3, 1&3, બધા)", PyqAnalysisLogic.questionTypeLabel("THREE_STATEMENT_PAIR_OPTIONS"))
        assertEquals("2 વિધાન દાવો-કારણ (વિધાન 1, 2)", PyqAnalysisLogic.questionTypeLabel("TWO_STATEMENT_ASSERT_REASON"))
        assertEquals("સ્ટેન્ડર્ડ 2 વિધાન (ફક્ત 1, ફક્ત 2, બંને, એકપણ નહીં)", PyqAnalysisLogic.questionTypeLabel("TWO_STATEMENT_STANDARD"))
        assertEquals("સીધો એકલું વિધાન (A, B, C, D)", PyqAnalysisLogic.questionTypeLabel("DIRECT_SINGLE_STATEMENT"))
        assertEquals("2 કોલમ જોડકા એલીમીનેશન", PyqAnalysisLogic.questionTypeLabel("TWO_COLUMN_ELIMINATION"))
        // English labels come from the same taxonomy.
        assertEquals("Direct / Single-Statement One-Liner (A, B, C, D)", PyqAnalysisLogic.questionTypeLabelEn("DIRECT_SINGLE_STATEMENT"))
        // A type the user added themselves must display exactly as typed.
        assertEquals("મારો નવો પ્રકાર", PyqAnalysisLogic.questionTypeLabel("મારો નવો પ્રકાર"))
    }

    // ---- GPSC question-pattern table (DySO/STI reference PDF) ----

    private fun patternSubject(id: Long, gujarati: String, englishAlias: String) = SubjectEntity(
        id = id,
        name = gujarati,
        gujaratiName = gujarati,
        paperTag = "",
        colorHex = "#123456",
        sortOrder = id.toInt(),
        englishAlias = englishAlias
    )

    private val patternSubjects = listOf(
        patternSubject(1, "ભારતીય રાજવ્યવસ્થા", "Polity"),
        patternSubject(2, "ભારતીય અર્થતંત્ર", "Economics"),
        patternSubject(3, "ભૂગોળ", "Geography"),
        patternSubject(9, "કલા અને સંસ્કૃતિ", "Art & Culture"),
        patternSubject(10, "વિજ્ઞાન અને ટેક્નોલોજી", "Science & Technology"),
        patternSubject(13, "તર્ક", "Reasoning"),
        patternSubject(14, "કરંટ અફેર્સ", "Current Affairs")
    )

    private val dysoExam = ExamEntity(id = 3, name = "DY.SO.", shortCode = "DY.SO.")
    private val stiExam = ExamEntity(id = 4, name = "STI", shortCode = "STI")
    private val patternExams = listOf(upsc, gpsc, dysoExam, stiExam)

    private fun patternQ(
        id: Long,
        subjectId: Long?,
        examId: Long? = 3L,
        examName: String = "DY.SO.",
        examCategory: String = "DYSO",
        type: String = "DIRECT_SINGLE_STATEMENT",
        text: String = "Q$id?",
        options: List<String> = listOf("one", "two", "three", "four"),
        answer: String = "A"
    ) = PyqQuestionEntity(
        id = id,
        questionText = text,
        optionA = options.getOrElse(0) { "" },
        optionB = options.getOrElse(1) { "" },
        optionC = options.getOrElse(2) { "" },
        optionD = options.getOrElse(3) { "" },
        correctOption = answer,
        examYear = 2025,
        subjectId = subjectId,
        examId = examId,
        examName = examName,
        examCategory = examCategory,
        questionType = type,
        contentHash = "pattern$id"
    )

    @Test
    fun gpscPatternCountsSubjectsExamsAndFormatsLikeThePdf() {
        val questions = listOf(
            // SciTech, DySO, direct — solved option B.
            patternQ(1, subjectId = 10, answer = "B"),
            // Polity, STI, standard 2-statement — "1 અને 2 બંને".
            patternQ(
                2, subjectId = 1, examId = 4, examName = "STI", examCategory = "STI",
                type = "TWO_STATEMENT_STANDARD", text = "વિધાનો:\n1. a\n2. b",
                options = listOf("ફક્ત 1", "ફક્ત 2", "1 અને 2 બંને", "એકપણ નહીં"),
                answer = "C"
            ),
            // Economics, DySO, 3-statement pair — "ફક્ત 1 અને 2" (two correct).
            patternQ(
                3, subjectId = 2, type = "THREE_STATEMENT_PAIR_OPTIONS",
                text = "1. a\n2. b\n3. c",
                options = listOf("ફક્ત 1 અને 2", "ફક્ત 1 અને 3", "ફક્ત 2 અને 3", "બધા"),
                answer = "A"
            ),
            // Geography, STI, 4-statement — "ફક્ત 1, 3 અને 4" (three correct).
            patternQ(
                4, subjectId = 3, examId = 4, examName = "STI", examCategory = "STI",
                type = "FOUR_STATEMENT_ELIMINATION",
                text = "1. a\n2. b\n3. c\n4. d",
                options = listOf("ફક્ત 1", "ફક્ત 1, 2 અને 3", "ફક્ત 1 અને 3", "ફક્ત 1, 3 અને 4"),
                answer = "D"
            ),
            // Reasoning folds into Maths; a plain GPSC paper is the GPSC-other bucket.
            patternQ(5, subjectId = 13, examId = 2, examName = "GPSC", examCategory = "GPSC", answer = "A"),
            // સાચું/ખોટું shape under UPSC — the "other exams" bucket.
            patternQ(
                6, subjectId = 10, examId = 1, examName = "UPSC CSE", examCategory = "UPSC",
                options = listOf("સાચું", "ખોટું", "", ""),
                answer = "B"
            ),
            // Art & Culture folds into History & Culture; match question solved C.
            patternQ(
                7, subjectId = 9, type = "TWO_COLUMN_ELIMINATION",
                text = "સૂચિ-I અને સૂચિ-II ના જોડકાં જોડો",
                options = listOf("a-1, b-2", "a-2, b-1", "a-3, b-4", "a-4, b-3"),
                answer = "C"
            ),
            // Reasoning → Maths, STI; assertion-reason, both true with explanation.
            patternQ(
                8, subjectId = 13, examId = 4, examName = "STI", examCategory = "STI",
                type = "TWO_STATEMENT_ASSERT_REASON",
                text = "અભિકથન (A): x\nકારણ (R): y",
                options = listOf(
                    "બંને સાચા અને કારણ એ વિધાનની સાચી સમજૂતી છે",
                    "બંને સાચા પરંતુ કારણ સમજૂતી નથી",
                    "1 સાચું, 2 ખોટું",
                    "1 ખોટું, 2 સાચું"
                ),
                answer = "A"
            ),
            // Current Affairs has no PDF group — the honest "અન્ય વિષયો" group.
            patternQ(9, subjectId = 14, examId = 4, examName = "STI", examCategory = "STI", answer = "A")
        )
        val analysis = PyqAnalysisLogic.gpscQuestionPatternAnalysis(
            questions, patternSubjects, patternExams
        )
        val sci = PyqAnalysisLogic.GpscPatternSubjectGroup.SCIENCE
        val eco = PyqAnalysisLogic.GpscPatternSubjectGroup.ECONOMY
        val geo = PyqAnalysisLogic.GpscPatternSubjectGroup.GEO_ENV
        val polity = PyqAnalysisLogic.GpscPatternSubjectGroup.POLITY
        val his = PyqAnalysisLogic.GpscPatternSubjectGroup.HISTORY_CULTURE
        val maths = PyqAnalysisLogic.GpscPatternSubjectGroup.MATHS
        val otherSubject = PyqAnalysisLogic.GpscPatternSubjectGroup.OTHER
        val dyso = PyqAnalysisLogic.GpscPatternExamBucket.DYSO
        val sti = PyqAnalysisLogic.GpscPatternExamBucket.STI
        val gpscOther = PyqAnalysisLogic.GpscPatternExamBucket.GPSC_OTHER
        val otherExam = PyqAnalysisLogic.GpscPatternExamBucket("UPSC", "UPSC")

        assertEquals(9, analysis.scopedCount)
        assertEquals(9, analysis.classifiedCount)
        assertEquals(0, analysis.missingAnswerCount)
        assertTrue(analysis.unclassifiedCounts.isEmpty())

        // Column order: DySO, STI, then every other exam in the scope (GPSC, UPSC).
        assertEquals(listOf(dyso, sti, gpscOther, otherExam), analysis.examBuckets)
        assertEquals(7, analysis.subjectGroups.size)
        assertEquals(otherSubject, analysis.subjectGroups.last())

        // Every format lands in its own cell, from the solved option itself.
        assertEquals(1, analysis.cellCount("SINGLE_GENERAL", "B", sci, dyso))
        assertEquals(1, analysis.cellCount("TWO_STANDARD", "BOTH", polity, sti))
        assertEquals(1, analysis.cellCount("THREE_STATEMENT", "TWO", eco, dyso))
        assertEquals(1, analysis.cellCount("FOUR_STATEMENT", "THREE", geo, sti))
        assertEquals(1, analysis.cellCount("SINGLE_GENERAL", "A", maths, gpscOther))
        assertEquals(1, analysis.cellCount("TRUE_FALSE", "FALSE", sci, otherExam))
        assertEquals(1, analysis.cellCount("MATCH", "C", his, dyso))
        assertEquals(1, analysis.cellCount("ASSERTION", "BOTH_EXPLAIN", maths, sti))
        assertEquals(1, analysis.cellCount("SINGLE_GENERAL", "A", otherSubject, sti))

        // PDF totals: row કુલ, group મહાકુલ and the bottom TOTAL row all agree.
        assertEquals(1, analysis.rowTotal("TWO_STANDARD", "BOTH", sti))
        assertEquals(1, analysis.groupTotal("MATCH", dyso))
        assertEquals(3, analysis.examTotal(dyso))
        assertEquals(4, analysis.examTotal(sti))
        assertEquals(1, analysis.subjectExamTotal(maths, sti))

        // The nine PDF groups in order, every sub-row present even at zero.
        assertEquals(
            listOf(
                "SINGLE_GENERAL", "MATCH", "TRUE_FALSE", "TWO_STANDARD", "ASSERTION",
                "THREE_STATEMENT", "HOW_MANY", "FOUR_STATEMENT", "FIVE_STATEMENT"
            ),
            analysis.groups.map { it.groupKey }
        )
        assertEquals(4, analysis.groups.first { it.groupKey == "MATCH" }.rows.size)
        assertEquals(0, analysis.cellCount("FIVE_STATEMENT", "ALL", sci, dyso))
    }

    @Test
    fun gpscPatternMovesCountsWhenQuestionEdited() {
        val original = patternQ(21, subjectId = 10, answer = "B") // SciTech, solved B
        val before = PyqAnalysisLogic.gpscQuestionPatternAnalysis(
            listOf(original), patternSubjects, patternExams
        )
        // The user re-files the question under Polity and re-solves it to C.
        val edited = original.copy(subjectId = 1, correctOption = "C")
        val after = PyqAnalysisLogic.gpscQuestionPatternAnalysis(
            listOf(edited), patternSubjects, patternExams
        )
        val sci = PyqAnalysisLogic.GpscPatternSubjectGroup.SCIENCE
        val polity = PyqAnalysisLogic.GpscPatternSubjectGroup.POLITY
        val dyso = PyqAnalysisLogic.GpscPatternExamBucket.DYSO

        assertEquals(1, before.cellCount("SINGLE_GENERAL", "B", sci, dyso))
        assertEquals(0, after.cellCount("SINGLE_GENERAL", "B", sci, dyso))
        assertEquals(1, after.cellCount("SINGLE_GENERAL", "C", polity, dyso))
        assertEquals(1, after.classifiedCount)
    }

    @Test
    fun gpscPatternKeepsUnplacedQuestionsAsHonestLeftovers() {
        val questions = listOf(
            // No solved answer stored.
            patternQ(31, subjectId = 1, answer = ""),
            // "ફક્ત એક" does not say which of the two statements — stays a leftover.
            patternQ(
                32, subjectId = 1, examId = 4, examName = "STI", examCategory = "STI",
                type = "TWO_STATEMENT_STANDARD", text = "1. a\n2. b",
                options = listOf("ફક્ત એક", "ફક્ત બે", "બંને", "એકપણ નહીં"),
                answer = "A"
            ),
            // "કેટલા સાચા" count shape — solved "બે" is the B row, not a subset.
            patternQ(
                33, subjectId = 2, type = "THREE_STATEMENT_HOW_MANY_CORRECT",
                text = "કેટલા વિધાન સાચા છે?\n1. a\n2. b\n3. c",
                options = listOf("એક", "બે", "ત્રણ", "એકપણ નહીં"),
                answer = "B"
            ),
            // Subset shape — solved "ફક્ત 1" is one-correct in the statement group.
            patternQ(
                34, subjectId = 2, type = "THREE_STATEMENT_PAIR_OPTIONS",
                text = "1. a\n2. b\n3. c",
                options = listOf("ફક્ત 1", "ફક્ત 2", "ફક્ત 1 અને 2", "બધા"),
                answer = "A"
            )
        )
        val analysis = PyqAnalysisLogic.gpscQuestionPatternAnalysis(
            questions, patternSubjects, patternExams
        )
        val eco = PyqAnalysisLogic.GpscPatternSubjectGroup.ECONOMY
        val dyso = PyqAnalysisLogic.GpscPatternExamBucket.DYSO

        assertEquals(4, analysis.scopedCount)
        assertEquals(2, analysis.classifiedCount)
        assertEquals(1, analysis.missingAnswerCount)
        assertEquals(mapOf("TWO_OPTION_UNCLEAR" to 1), analysis.unclassifiedCounts)
        // Classified + leftovers always add back up to the scoped questions.
        assertEquals(
            analysis.scopedCount,
            analysis.classifiedCount + analysis.missingAnswerCount +
                analysis.unclassifiedCounts.values.sum()
        )
        assertEquals(1, analysis.cellCount("HOW_MANY", "B_TWO", eco, dyso))
        assertEquals(1, analysis.cellCount("THREE_STATEMENT", "ONE", eco, dyso))
    }

    @Test
    fun importedFileNamesAreNotChartSources() {
        val themes = listOf(micro(1, historical = 500))
        val links = listOf(QuestionMicrothemeCrossRef(microthemeId = 1, questionId = 1))
        // The old shape: the importer wrote the file name(s) into sourcePdfName. File names are
        // never shown as a question's સોર્સ, so the chart must not invent them.
        val questions = listOf(q(1, year = 2020, source = "A.pdf, B.pdf"))
        val stat = PyqAnalysisLogic.buildStats(
            themes, listOf(subject), exams, links, questions, emptyMap()
        ).first()
        assertEquals(listOf(com.example.data.db.NO_SOURCE_BUCKET to 1), stat.sourceCounts)

        // A question that really does carry a visible source counts under that source only,
        // even when a file name is also stored.
        val withBook = PyqAnalysisLogic.buildStats(
            themes, listOf(subject), exams,
            listOf(QuestionMicrothemeCrossRef(microthemeId = 1, questionId = 2)),
            listOf(q(2, year = 2020, source = "Solo.pdf", sourceBook = "NCERT ભૂગોળ")),
            emptyMap()
        ).first()
        assertEquals(listOf("NCERT ભૂગોળ" to 1), withBook.sourceCounts)
    }

    @Test
    fun examYearCountsGroupPerExamNewestYearFirst() {
        val themes = listOf(micro(1, historical = 500))
        val links = (1L..4L).map { QuestionMicrothemeCrossRef(microthemeId = 1, questionId = it) }
        val questions = listOf(
            q(1, year = 2021, examId = 1L),
            q(2, year = 2019, examId = 1L),
            q(3, year = 2020, examId = 1L),
            q(4, year = 2022, examId = 2L, examName = "GPSC", examCategory = "GPSC")
        )
        val stat = PyqAnalysisLogic.buildStats(
            themes, listOf(subject), exams, links, questions, emptyMap()
        ).first()
        // Exams ordered by their question total (desc); each exam's years newest first.
        assertEquals(
            listOf(
                "UPSC CSE" to listOf(2021 to 1, 2020 to 1, 2019 to 1),
                "GPSC" to listOf(2022 to 1)
            ),
            stat.examYearCounts
        )
        // Undated questions never create a year row.
        val undated = PyqAnalysisLogic.buildStats(
            themes, listOf(subject), exams,
            listOf(QuestionMicrothemeCrossRef(microthemeId = 1, questionId = 9)),
            listOf(q(9, year = 0)), emptyMap()
        ).first()
        assertTrue(undated.examYearCounts.isEmpty())
    }

    @Test
    fun stageSelectionFiltersQuestionsAndSharesSubjectsAndMicrothemes() {
        val prelims = q(1, year = 2024)
        val mains = q(2, year = 2025).copy(stage = PyqStage.MAINS)
        val questions = listOf(prelims, mains)
        // Prelims only: Mains questions drop out of the scope.
        assertEquals(listOf(1L), PyqAnalysisLogic.scopeQuestions(questions, exams, emptySet(), selectedStages = setOf(PyqStage.PRELIMS)).map { it.id })
        // Mains only: only Mains questions, so subjects/microthemes come from Mains.
        assertEquals(listOf(2L), PyqAnalysisLogic.scopeQuestions(questions, exams, emptySet(), selectedStages = setOf(PyqStage.MAINS)).map { it.id })
        assertEquals(listOf(2L), PyqStage.questionsFor(setOf(PyqStage.MAINS), questions).map { it.id })
        // Both selected and empty selection give the same merged list.
        assertEquals(2, PyqAnalysisLogic.scopeQuestions(questions, exams, emptySet(), selectedStages = setOf(PyqStage.PRELIMS, PyqStage.MAINS)).size)
        assertEquals(2, PyqAnalysisLogic.scopeQuestions(questions, exams, emptySet(), selectedStages = emptySet()).size)
        // Mains-only scope is active and carries the Mains question id.
        val scope = PyqAnalysisLogic.syllabusScope(
            questions, emptyList(), emptyList(), exams, emptySet(), emptySet(), setOf(PyqStage.MAINS)
        )
        assertTrue(scope.active)
        assertEquals(setOf(2L), scope.questionIds)
    }

    @Test
    fun topicPracticeCoversOnlyThatTopicsMicrothemes() {
        // Topic "બજેટ, કર અને રાજકોષીય" owns microthemes 11 and 12; the subject has a third (13).
        val links = listOf(
            QuestionMicrothemeCrossRef(questionId = 1, microthemeId = 11),
            QuestionMicrothemeCrossRef(questionId = 2, microthemeId = 12),
            QuestionMicrothemeCrossRef(questionId = 3, microthemeId = 13),
            QuestionMicrothemeCrossRef(questionId = 4, microthemeId = 11),
            QuestionMicrothemeCrossRef(questionId = 5, microthemeId = 12)
        )
        assertEquals(setOf(1L, 2L, 4L, 5L), PyqAnalysisLogic.questionIdsLinkedTo(listOf(11L, 12L), links))
        // The third microtheme's question stays out — that is the whole point of the topic scope.
        assertFalse(PyqAnalysisLogic.questionIdsLinkedTo(listOf(11L, 12L), links).contains(3L))
        // A single microtheme still works, and no microtheme means no scope at all.
        assertEquals(setOf(3L), PyqAnalysisLogic.questionIdsLinkedTo(listOf(13L), links))
        assertTrue(PyqAnalysisLogic.questionIdsLinkedTo(emptyList(), links).isEmpty())
    }

    @Test
    fun subjectPracticeIncludesQuestionsLinkedToSubjectMicrothemes() {
        // q1 carries the subject directly; q2 only reaches it through a microtheme
        // link (as topic-filed questions do); q3 belongs to another subject.
        val questions = listOf(
            q(id = 1, year = 2024),
            q(id = 2, year = 2024, subjectId = 99L),
            q(id = 3, year = 2024, subjectId = 20L)
        )
        val links = listOf(
            QuestionMicrothemeCrossRef(questionId = 2, microthemeId = 5),
            QuestionMicrothemeCrossRef(questionId = 3, microthemeId = 6)
        )
        assertEquals(
            setOf(1L, 2L),
            PyqAnalysisLogic.subjectPracticeQuestionIds(
                questions, links, subjectId = 10L, subjectMicrothemeIds = setOf(5L)
            )
        )
        assertTrue(PyqAnalysisLogic.questionBelongsToSubject(99L, listOf(5L), setOf(5L), 10L))
        assertFalse(PyqAnalysisLogic.questionBelongsToSubject(20L, listOf(6L), setOf(5L), 10L))
        assertFalse(PyqAnalysisLogic.questionBelongsToSubject(null, emptyList(), setOf(5L), 10L))
    }


    @Test
    fun subjectCardsCountQuestionsFiledUnderTheSubjectsMicrothemes() {
        // A subject card must show the questions a subject really owns: the ones carrying the
        // subject id plus the ones filed under its microthemes (that is how PDF imports land).
        // Prelims and Mains copies are separate rows: nothing is folded between them.
        val microthemes = listOf(
            MicrothemeEntity(id = 11, subjectId = 10, srNo = 0, name = "બજેટ", historicalQuestionCount = 0),
            MicrothemeEntity(id = 12, subjectId = 10, srNo = 1, name = "કર", historicalQuestionCount = 0),
            MicrothemeEntity(
                id = 11 + MAINS_SYLLABUS_ID_BASE,
                subjectId = 10 + MAINS_SYLLABUS_ID_BASE,
                srNo = 0,
                name = "બજેટ",
                historicalQuestionCount = 0
            )
        )
        val questions = listOf(
            q(id = 1, year = 2024),                                  // carries subject 10
            q(id = 2, year = 2024, subjectId = 99L),                  // reaches subject 10 via microtheme 11
            // Mains copy of subject 10 — counts for the same subject, but only in મેઇન્સ.
            q(id = 3, year = 2025, subjectId = 10 + MAINS_SYLLABUS_ID_BASE).copy(stage = PyqStage.MAINS),
            q(id = 4, year = 2025, subjectId = 99L).copy(stage = PyqStage.MAINS) // Mains question under a Mains microtheme
        )
        val links = listOf(
            QuestionMicrothemeCrossRef(questionId = 2, microthemeId = 11),
            QuestionMicrothemeCrossRef(questionId = 4, microthemeId = 11 + MAINS_SYLLABUS_ID_BASE)
        )
        val counts = PyqAnalysisLogic.questionCountsBySubject(questions, links, microthemes)
        assertEquals(2, counts[10L])          // Prelims: q1 + q2
        assertEquals(2, counts[10L + MAINS_SYLLABUS_ID_BASE])   // Mains: q3 + q4
        // One question never counts twice for the same subject (subject id and link coincide).
        val bothRoutes = PyqAnalysisLogic.questionCountsBySubject(
            listOf(q(id = 5, year = 2024)),
            listOf(QuestionMicrothemeCrossRef(questionId = 5, microthemeId = 11)),
            microthemes
        )
        assertEquals(1, bothRoutes[10L])
        // A subject with no questions/links is simply absent, not zero-filled.
        assertEquals(null, counts[77L])
        // Stage filtering is what the પ્રિલિમ્સ / મેઇન્સ pills do before counting.
        val prelimsOnly = PyqStage.questionsFor(setOf(PyqStage.PRELIMS), questions)
        assertEquals(setOf(1L, 2L), prelimsOnly.map { it.id }.toSet())
        assertEquals(2, PyqAnalysisLogic.questionCountsBySubject(prelimsOnly, links, microthemes)[10L])
        val mainsOnly = PyqStage.questionsFor(setOf(PyqStage.MAINS), questions)
        assertEquals(setOf(3L, 4L), mainsOnly.map { it.id }.toSet())
        // The Mains-only count never lands on the Prelims row of the same subject.
        assertEquals(null, PyqAnalysisLogic.questionCountsBySubject(mainsOnly, links, microthemes)[10L])
        assertEquals(2, PyqAnalysisLogic.questionCountsBySubject(mainsOnly, links, microthemes)[10L + MAINS_SYLLABUS_ID_BASE])
    }

    @Test
    fun subjectYearTableCountsEverySubjectYearAndKeepsTheLeftoversVisible() {
        val subjects = listOf(
            SubjectEntity(id = 10, name = "રાજ્યવ્યવસ્થા", gujaratiName = "રાજ્યવ્યવસ્થા", paperTag = "GS-II", colorHex = "#38BDF8", sortOrder = 0),
            SubjectEntity(id = 20, name = "ઇતિહાસ", gujaratiName = "ઇતિહાસ", paperTag = "GS-I", colorHex = "#EF4444", sortOrder = 1),
            // No questions at all: the table must still list it (a real 0, not a hidden subject).
            SubjectEntity(id = 30, name = "ભૂગોળ", gujaratiName = "ભૂગોળ", paperTag = "GS-I", colorHex = "#D97706", sortOrder = 2)
        )
        // The card counts the nature stored on each question (સ્થિર / મિક્સ / અનિશ્ચિત).
        val questions = listOf(
            q(id = 1, year = 2024, subjectId = 10L).copy(questionNature = PyqNature.STATIC),
            q(id = 2, year = 2024, subjectId = 10L).copy(questionNature = PyqNature.MIX),
            q(id = 3, year = 2025, subjectId = 10L).copy(questionNature = PyqNature.STATIC),
            q(id = 4, year = 2025, subjectId = 20L).copy(questionNature = PyqNature.STATIC),
            q(id = 5, year = 0, subjectId = 20L).copy(questionNature = PyqNature.MIX),   // no year → leftover
            q(id = 6, year = 2024, subjectId = null).copy(questionNature = PyqNature.MIX), // no subject
            // A Mains copy of subject 10 is a separate row: it never counts for subject 10.
            q(id = 7, year = 2026, subjectId = 10L + MAINS_SYLLABUS_ID_BASE)
        )
        val table = PyqAnalysisLogic.subjectYearTable(questions, subjects)

        assertEquals(listOf(2026, 2025, 2024), table.years)
        assertEquals(7, table.totalQuestions)
        assertEquals(listOf("રાજ્યવ્યવસ્થા", "ઇતિહાસ", "ભૂગોળ"), table.rows.map { it.name })

        val polity = table.rows.first { it.subjectId == 10L }
        assertEquals(3, polity.total)
        assertEquals(mapOf(2025 to 1, 2024 to 2), polity.byYear)
        // q1 + q3 are સ્થિર, q2 છે મિક્સ; q7 (Mains copy) is not a Prelims question.
        assertEquals(2, polity.staticCount)
        assertEquals(1, polity.mixCount)
        assertEquals(0, polity.unknownCount)
        assertEquals(0, polity.noYearCount)

        val history = table.rows.first { it.subjectId == 20L }
        assertEquals(2, history.total)
        assertEquals(1, history.byYear[2025])
        assertEquals(1, history.noYearCount)

        val geography = table.rows.first { it.subjectId == 30L }
        assertEquals(0, geography.total)

        val unassigned = table.unassigned
        // q6 (no subject) and q7 (Mains copy, not in the Prelims list) are the leftovers.
        assertEquals(2, unassigned?.total)
        assertEquals(1, unassigned?.mixCount)
        assertEquals(0, unassigned?.staticCount)

        // Everything adds up: no question is lost between the rows and the leftovers.
        assertEquals(
            table.totalQuestions,
            table.rows.sumOf { it.total } + (table.unassigned?.total ?: 0)
        )
        assertEquals(3, table.staticTotal)   // q1, q3, q4
        assertEquals(3, table.mixTotal)      // q2, q5, q6
        assertEquals(1, table.unknownTotal)  // q7
        assertEquals(1, table.noYearTotal)
    }

    @Test
    fun movingAQuestionToAnotherSubjectMovesTheTableRow() {
        val subjects = listOf(
            SubjectEntity(id = 10, name = "રાજ્યવ્યવસ્થા", gujaratiName = "રાજ્યવ્યવસ્થા", paperTag = "GS-II", colorHex = "#38BDF8", sortOrder = 0),
            SubjectEntity(id = 20, name = "ઇતિહાસ", gujaratiName = "ઇતિહાસ", paperTag = "GS-I", colorHex = "#EF4444", sortOrder = 1)
        )
        val before = PyqAnalysisLogic.subjectYearTable(
            listOf(q(id = 1, year = 2024, subjectId = 10L)), subjects
        )
        assertEquals(1, before.rows.first { it.subjectId == 10L }.total)
        assertEquals(0, before.rows.first { it.subjectId == 20L }.total)
        // The user moves the question to ઇતિહાસ in the app; the card reads the live list.
        val after = PyqAnalysisLogic.subjectYearTable(
            listOf(q(id = 1, year = 2024, subjectId = 20L)), subjects
        )
        assertEquals(0, after.rows.first { it.subjectId == 10L }.total)
        assertEquals(1, after.rows.first { it.subjectId == 20L }.total)
        assertEquals(1, after.rows.first { it.subjectId == 20L }.byYear[2024])
    }

    @Test
    fun gpscPatternScansMixedExamsAndKeepsMainsAsLeftover() {
        val questions = listOf(
            patternQ(1, subjectId = 10, examId = 1, examName = "UPSC CSE", examCategory = "UPSC", answer = "B"),
            patternQ(2, subjectId = 10, examId = 2, examName = "GPSC", examCategory = "GPSC", answer = "A"),
            patternQ(3, subjectId = 10, examId = 3, examName = "DY.SO.", examCategory = "DYSO", answer = "C"),
            patternQ(4, subjectId = 10, examId = 1, examName = "UPSC CSE", examCategory = "UPSC", answer = "A")
                .copy(stage = PyqStage.MAINS)
        )
        val analysis = PyqAnalysisLogic.gpscQuestionPatternAnalysis(questions, patternSubjects, patternExams)
        val upscBucket = PyqAnalysisLogic.GpscPatternExamBucket("UPSC", "UPSC")

        assertEquals(4, analysis.scopedCount)
        assertEquals(3, analysis.classifiedCount)
        assertEquals(1, analysis.unclassifiedCounts[PyqAnalysisLogic.MAINS_NOT_MCQ])
        assertTrue(upscBucket in analysis.examBuckets)
        assertEquals(1, analysis.examTotal(upscBucket))
    }
}
