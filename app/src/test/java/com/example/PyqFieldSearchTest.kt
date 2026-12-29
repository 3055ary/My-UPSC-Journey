package com.example

import com.example.data.db.LatestQuestionAttemptRow
import com.example.data.db.PyqQuestionEntity
import com.example.ui.screens.PyqBankFilter
import com.example.ui.screens.PyqFieldOption
import com.example.ui.screens.PyqStage
import com.example.ui.screens.filterPyqBank
import com.example.ui.screens.pyqAnswerText
import com.example.ui.screens.pyqFieldGroups
import com.example.ui.screens.pyqFieldValue
import com.example.ui.screens.pyqMatchesSearch
import com.example.ui.screens.pyqSearchHaystack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * "ક્ષેત્ર" (show only one detail) and the full-detail search of the PYQ bank, plus the stage
 * filter bug: with મેઇન્સ selected and no Mains questions the list must be empty.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PyqFieldSearchTest {

    private fun q(
        id: Long = 1L,
        text: String = "ગુજરાતના પરંપરાગત ગ્રામ્ય જીવનમાં ઈંઢોણીનો ઉપયોગ ક્યા હેતુ માટે થાય છે?",
        optionA: String = "ખેતી માટે",
        optionB: String = "પાણી ખેંચવા માટે",
        optionC: String = "માછલી પકડવા માટે",
        optionD: String = "ઘર બનાવવા માટે",
        correct: String = "B",
        explanation: String = "ઈંઢોણી ખેતીના સિંચાઈ માટે વપરાય છે.",
        paper: String = "સામાન્ય",
        topic: String = "ગુજરાતનો લોકજીવન",
        type: String = "TWO_COLUMN_ELIMINATION",
        solution: String = "સ્મૃતિ યાદી બનાવો",
        stage: String = "PRELIMS",
        extraOptions: String = "[]",
        statements: String = "[]"
    ) = PyqQuestionEntity(
        id = id,
        questionText = text,
        optionA = optionA,
        optionB = optionB,
        optionC = optionC,
        optionD = optionD,
        correctOption = correct,
        explanation = explanation,
        examYear = 2026,
        sourcePdfName = "",
        contentHash = "hash_$id",
        examName = "STI",
        paper = paper,
        topicName = topic,
        questionType = type,
        solutionMethod = solution,
        stage = stage,
        extraOptionsJson = extraOptions,
        statementsJson = statements,
        sourceBook = "NCERT ભૂગોળ",
        sourcePageNumber = 2
    )

    // ---------------------------------------------------------------- field grouping

    @Test
    fun fieldGroupsOneGroupPerValueLargestFirstBlankLast() {
        val qs = listOf(
            q(id = 1, solution = "રીત A"),
            q(id = 2, solution = "રીત B"),
            q(id = 3, solution = "રીત A"),
            q(id = 4, solution = "")
        )
        val groups = pyqFieldGroups(qs, PyqFieldOption.SOLUTION, { emptyList() }) { "વિષય" }
        assertEquals(3, groups.size)
        assertEquals("રીત A", groups[0].first)
        assertEquals(2, groups[0].second.size)
        assertEquals("રીત B", groups[1].first)
        assertEquals("", groups[2].first)
        assertEquals(1, groups[2].second.size)
    }

    @Test
    fun fieldGroupsAllFieldReturnsEmpty() {
        assertTrue(pyqFieldGroups(listOf(q()), PyqFieldOption.ALL, { emptyList() }) { "વિષય" }.isEmpty())
    }

    // ---------------------------------------------------------------- search over every detail

    @Test
    fun searchLooksIntoOptions() {
        val hay = pyqSearchHaystack(q())
        assertTrue(pyqMatchesSearch(hay, "માછલી"))
        assertFalse(pyqMatchesSearch(hay, "એવો શબ્દ નથી"))
    }

    @Test
    fun searchLooksIntoAnswerExplanationPaperTypeSolutionAndSource() {
        val hay = pyqSearchHaystack(q())
        assertTrue(pyqMatchesSearch(hay, "પાણી ખેંચવા"))     // answer text (option B)
        assertTrue(pyqMatchesSearch(hay, "સિંચાઈ"))          // explanation
        assertTrue(pyqMatchesSearch(hay, "સામાન્ય"))         // paper
        assertTrue(pyqMatchesSearch(hay, "કોલમ"))           // question type label
        assertTrue(pyqMatchesSearch(hay, "સ્મૃતિ"))          // how to solve it
        assertTrue(pyqMatchesSearch(hay, "NCERT"))           // source
        assertTrue(pyqMatchesSearch(hay, "2026"))            // year
        assertTrue(pyqMatchesSearch(hay, "પૃષ્ઠ 2"))         // page metadata
    }

    @Test
    fun searchLooksIntoMicrothemeAndSubjectNames() {
        val hay = pyqSearchHaystack(q(), microNames = listOf("ગુજરાતનો લોકજીવન"), subjectName = "ગુજરાત સંસ્કૃતિ")
        assertTrue(pyqMatchesSearch(hay, "લોકજીવન"))
        assertTrue(pyqMatchesSearch(hay, "સંસ્કૃતિ"))
    }

    @Test
    fun everyTypedWordMustAppearSomewhere() {
        val hay = pyqSearchHaystack(q())
        // One word from the question, one from the explanation: both exist somewhere.
        assertTrue(pyqMatchesSearch(hay, "ઈંઢોણી સિંચાઈ"))
        assertFalse(pyqMatchesSearch(hay, "ઈંઢોણી ટ્રેન"))
    }

    @Test
    fun blankQueryMatchesEverything() {
        assertTrue(pyqMatchesSearch(pyqSearchHaystack(q()), ""))
        assertTrue(pyqMatchesSearch(pyqSearchHaystack(q()), "   "))
    }

    // ------------------------------------------------------------------- one field at a time

    @Test
    fun fieldValueShowsOnlyThatField() {
        val question = q()
        assertEquals(question.questionText, pyqFieldValue(question, PyqFieldOption.QUESTION))
        assertEquals(
            listOf("A) ખેતી માટે", "B) પાણી ખેંચવા માટે", "C) માછલી પકડવા માટે", "D) ઘર બનાવવા માટે"),
            pyqFieldValue(question, PyqFieldOption.OPTIONS).lines()
        )
        assertEquals("B) પાણી ખેંચવા માટે", pyqFieldValue(question, PyqFieldOption.ANSWER))
        assertEquals(question.explanation, pyqFieldValue(question, PyqFieldOption.EXPLANATION))
        assertTrue(pyqFieldValue(question, PyqFieldOption.PAPER).contains("સામાન્ય"))
        assertEquals("ગુજરાતનો લોકજીવન", pyqFieldValue(question, PyqFieldOption.MICROTHEME))
        assertEquals("NCERT ભૂગોળ", pyqFieldValue(question, PyqFieldOption.SOURCE))
        assertEquals("2 કોલમ જોડકા એલીમીનેશન", pyqFieldValue(question, PyqFieldOption.QUESTION_TYPE))
        assertEquals("સ્મૃતિ યાદી બનાવો", pyqFieldValue(question, PyqFieldOption.SOLUTION))
    }

    @Test
    fun allFieldMeansNormalCard() {
        assertTrue(pyqFieldValue(q(), PyqFieldOption.ALL).isEmpty())
        assertFalse(PyqFieldOption.ALL.isField)
        assertTrue(PyqFieldOption.EXPLANATION.isField)
    }

    @Test
    fun missingDetailIsBlankNotAnError() {
        val bare = q(correct = "", explanation = "", solution = "", topic = "")
        assertEquals("", pyqAnswerText(bare))
        assertEquals("", pyqFieldValue(bare, PyqFieldOption.EXPLANATION))
        assertEquals("", pyqFieldValue(bare, PyqFieldOption.SOLUTION))
    }

    @Test
    fun extraOptionsAndStatementsAreIncluded() {
        val withExtra = q(
            extraOptions = "[\"બીજો વિકલ્પ\"]",
            statements = "[\"નિવેદન 1: ઈંઢોણી લાકડાની બને છે.\"]"
        )
        assertTrue(pyqFieldValue(withExtra, PyqFieldOption.OPTIONS).contains("E) બીજો વિકલ્પ"))
        assertTrue(pyqFieldValue(withExtra, PyqFieldOption.QUESTION).contains("નિવેદન 1"))
        assertTrue(pyqMatchesSearch(pyqSearchHaystack(withExtra), "લાકડાની"))
    }

    // ------------------------------------------------------------------------ stage bug

    @Test
    fun mainsStageWithNoMainsQuestionsShowsNothing() {
        val prelimsOnly = listOf(q(1, stage = "PRELIMS"), q(2, stage = "PRELIMS"))
        val result = filterPyqBank(
            questions = prelimsOnly,
            filter = PyqBankFilter(stage = PyqStage.MAINS),
            examLabelsById = emptyMap(),
            microIdsByQuestion = emptyMap(),
            attemptByQuestion = emptyMap(),
            searchIndex = emptyMap()
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun mainsStageKeepsOnlyMainsQuestions() {
        val mixed = listOf(q(1, stage = "PRELIMS"), q(2, stage = "MAINS"), q(3, stage = ""))
        val result = filterPyqBank(
            questions = mixed,
            filter = PyqBankFilter(stage = PyqStage.MAINS),
            examLabelsById = emptyMap(),
            microIdsByQuestion = emptyMap(),
            attemptByQuestion = emptyMap(),
            searchIndex = emptyMap()
        )
        assertEquals(listOf(2L), result.map { it.id })
    }

    @Test
    fun searchAndStageAndStatusCombine() {
        val questions = listOf(
            q(1, stage = "MAINS", explanation = "જવાબાણું નોંધ"),
            q(2, stage = "MAINS", explanation = "બીજું કંઈ"),
            q(3, stage = "PRELIMS", explanation = "જવાબાણું નોંધ")
        )
        val index = questions.associate { it.id to pyqSearchHaystack(it) }
        val result = filterPyqBank(
            questions = questions,
            filter = PyqBankFilter(stage = PyqStage.MAINS, searchQuery = "જવાબાણું"),
            examLabelsById = emptyMap(),
            microIdsByQuestion = emptyMap(),
            attemptByQuestion = mapOf(1L to LatestQuestionAttemptRow(1L, isCorrect = false)),
            searchIndex = index
        )
        assertEquals(listOf(1L), result.map { it.id })

        val incorrect = filterPyqBank(
            questions = questions,
            filter = PyqBankFilter(stage = PyqStage.MAINS, searchQuery = "જવાબાણું", statusFilter = "CORRECT"),
            examLabelsById = emptyMap(),
            microIdsByQuestion = emptyMap(),
            attemptByQuestion = mapOf(1L to LatestQuestionAttemptRow(1L, isCorrect = false)),
            searchIndex = index
        )
        assertTrue(incorrect.isEmpty())
    }
}
