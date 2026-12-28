package com.example

import com.example.data.db.PyqQuestionEntity
import com.example.ui.screens.PyqDetailField
import com.example.ui.screens.PyqDetailViewLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Master Catalog Manager's PYQ tab prints exactly the details the user ticked, for every
 * question that survives the exam + year + subject filter. These tests pin that behaviour:
 * the tick-selection round-trips through saved state, every field formats the stored value
 * (including the empty case, which must be visible rather than silently dropped), and the
 * search reaches all the details the view can show.
 */
class PyqDetailViewLogicTest {

    private fun question(
        id: Long = 1,
        text: String = "ભારતના બંધારણમાં મૂળભૂત અધિકારો કયા ભાગમાં છે?",
        a: String = "ભાગ 3",
        b: String = "ભાગ 4",
        c: String = "",
        d: String = "",
        answer: String = "A",
        explanation: String = "અનુચ્છેદ 12 થી 35 સુધી ભાગ 3 માં.",
        year: Int = 2023,
        paper: String = "GPSC Prelims • GPSC 05-2026",
        topic: String = "મૂળભૂત અધિકારો",
        sourcePdf: String = "gpsc-2023.pdf",
        sourceBook: String = "",
        questionType: String = "TWO_STATEMENT_STANDARD",
        solutionMethod: String = "કાઢીનાખવાની રીત",
        examName: String = "GPSC",
        examCategory: String = "GPSC",
        status: String = "VERIFIED",
        bookmarked: Boolean = true
    ) = PyqQuestionEntity(
        id = id,
        questionText = text,
        optionA = a,
        optionB = b,
        optionC = c,
        optionD = d,
        correctOption = answer,
        explanation = explanation,
        examYear = year,
        paper = paper,
        topicName = topic,
        sourcePdfName = sourcePdf,
        sourceBook = sourceBook,
        questionType = questionType,
        solutionMethod = solutionMethod,
        examName = examName,
        examCategory = examCategory,
        verificationStatus = status,
        isBookmarked = bookmarked,
        contentHash = "hash-$id"
    )

    // ---------- selection plumbing ----------

    @Test
    fun defaultSelectionIsEverythingAndRoundTrips() {
        assertEquals(
            PyqDetailField.entries.size,
            PyqDetailViewLogic.DEFAULT_SELECTION.size
        )
        assertEquals(
            PyqDetailViewLogic.ALL_FIELDS,
            PyqDetailViewLogic.fieldsToRender(PyqDetailViewLogic.DEFAULT_SELECTION)
        )

        val encoded = PyqDetailViewLogic.encode(PyqDetailViewLogic.DEFAULT_SELECTION)
        assertEquals(PyqDetailViewLogic.DEFAULT_SELECTION, PyqDetailViewLogic.decode(encoded))

        // Empty selection (all chips off) must survive as empty, not as "everything".
        assertTrue(PyqDetailViewLogic.decode("").isEmpty())
        assertEquals("", PyqDetailViewLogic.encode(emptySet()))

        // Unknown names (an older saved CSV after a rename) are ignored, not fatal.
        assertEquals(
            setOf(PyqDetailField.QUESTION),
            PyqDetailViewLogic.decode("QUESTION,NOT_A_FIELD")
        )
    }

    @Test
    fun toggleAddsAndRemovesOnlyTheTappedField() {
        val all = PyqDetailViewLogic.DEFAULT_SELECTION
        val without = PyqDetailViewLogic.toggle(all, PyqDetailField.EXPLANATION)
        assertEquals(all.size - 1, without.size)
        assertFalse(PyqDetailField.EXPLANATION in without)

        val back = PyqDetailViewLogic.toggle(without, PyqDetailField.EXPLANATION)
        assertEquals(all, back)
    }

    // ---------- per-field values ----------

    @Test
    fun questionOptionsAndAnswerArePrintedInFull() {
        val q = question()
        val fields = PyqDetailViewLogic

        assertEquals(
            q.questionText,
            fields.valueOf(PyqDetailField.QUESTION, q, "GPSC", "પોલિટી", emptyList())
        )
        // Only the first two options exist on this row, and the answer key is marked with ✅.
        assertEquals(
            "A. ભાગ 3  ✅\nB. ભાગ 4",
            fields.valueOf(PyqDetailField.OPTIONS, q, "GPSC", "પોલિટી", emptyList())
        )
        assertEquals("A", fields.valueOf(PyqDetailField.ANSWER, q, "GPSC", "પોલિટી", emptyList()))
        assertEquals(
            q.explanation,
            fields.valueOf(PyqDetailField.EXPLANATION, q, "GPSC", "પોલિટી", emptyList())
        )
        assertEquals(
            q.paper,
            fields.valueOf(PyqDetailField.PAPER, q, "GPSC", "પોલિટી", emptyList())
        )
        assertEquals(
            q.topicName,
            fields.valueOf(PyqDetailField.TOPIC, q, "GPSC", "પોલિટી", emptyList())
        )
        assertEquals(
            "કાઢીનાખવાની રીત",
            fields.valueOf(PyqDetailField.SOLUTION_METHOD, q, "GPSC", "પોલિટી", emptyList())
        )
    }

    @Test
    fun emptyDetailsAreShownAsDashInsteadOfDisappearing() {
        val q = question(
            a = "", b = "", c = "", d = "",
            answer = "", explanation = "", paper = "", topic = "", solutionMethod = "",
            sourcePdf = "", sourceBook = ""
        )
        val fields = PyqDetailViewLogic
        listOf(
            PyqDetailField.ANSWER,
            PyqDetailField.EXPLANATION,
            PyqDetailField.PAPER,
            PyqDetailField.TOPIC,
            PyqDetailField.SOLUTION_METHOD,
            PyqDetailField.SOURCE,
            PyqDetailField.OPTIONS
        ).forEach { field ->
            assertEquals(
                "$field must print the empty marker",
                PyqDetailField.EMPTY,
                fields.valueOf(field, q, "GPSC", "પોલિટી", emptyList())
            )
        }
    }

    @Test
    fun microthemeSourceTypeExamYearSubjectAndStatusAreLabelled() {
        val q = question(sourceBook = "NCERT 11")
        val fields = PyqDetailViewLogic

        assertEquals(
            "થીમ 1, થીમ 2",
            fields.valueOf(
                PyqDetailField.MICROTHEME, q, "GPSC", "પોલિટી",
                listOf("થીમ 1", "થીમ 2", "થીમ 1")
            )
        )
        assertEquals(
            "લિંક નથી",
            fields.valueOf(PyqDetailField.MICROTHEME, q, "GPSC", "પોલિટી", emptyList())
        )
        assertEquals(
            "gpsc-2023.pdf • NCERT 11",
            fields.valueOf(PyqDetailField.SOURCE, q, "GPSC", "પોલિટી", emptyList())
        )
        assertEquals(
            "સ્ટેન્ડર્ડ 2 વિધાન (ફક્ત 1, ફક્ત 2, બંને, એકપણ નહીં)",
            fields.valueOf(PyqDetailField.QUESTION_TYPE, q, "GPSC", "પોલિટી", emptyList())
        )
        assertEquals("2023", fields.valueOf(PyqDetailField.YEAR, q, "GPSC", "પોલિટી", emptyList()))
        assertEquals(
            "હું જાતે લખેલો પરીક્ષા નામ",
            fields.valueOf(PyqDetailField.EXAM, q, "હું જાતે લખેલો પરીક્ષા નામ", "પોલિટી", emptyList())
        )
        assertEquals(
            "પોલિટી",
            fields.valueOf(PyqDetailField.SUBJECT, q, "GPSC", "પોલિટી", emptyList())
        )
        assertEquals(
            "વેરિફાઈડ ✓ • બુકમાર્ક ★",
            fields.valueOf(PyqDetailField.STATUS, q, "GPSC", "પોલિટી", emptyList())
        )
    }

    @Test
    fun yearAndSubjectFallBackToDashWhenUnknown() {
        val q = question(year = 0)
        assertEquals(
            PyqDetailField.EMPTY,
            PyqDetailViewLogic.valueOf(PyqDetailField.YEAR, q, "GPSC", "", emptyList())
        )
        assertEquals(
            PyqDetailField.EMPTY,
            PyqDetailViewLogic.valueOf(PyqDetailField.SUBJECT, q, "GPSC", "", emptyList())
        )
    }

    // ---------- search ----------

    @Test
    fun searchReachesEveryDetailTheViewCanShow() {
        val q = question()
        val fields = PyqDetailViewLogic

        assertTrue(fields.matchesSearch(q, "", "GPSC", "પોલિટી"))
        assertTrue("question text", fields.matchesSearch(q, "બંધારણમાં", "GPSC", "પોલિટી"))
        assertTrue("option text", fields.matchesSearch(q, "ભાગ 4", "GPSC", "પોલિટી"))
        assertTrue("explanation", fields.matchesSearch(q, "અનુચ્છેદ", "GPSC", "પોલિટી"))
        assertTrue("explanation only", fields.matchesSearch(q, "12 થી 35", "GPSC", "પોલિટી"))
        assertTrue("paper", fields.matchesSearch(q, "05-2026", "GPSC", "પોલિટી"))
        assertTrue("topic", fields.matchesSearch(q, "મૂળભૂત", "GPSC", "પોલિટી"))
        assertTrue("source pdf", fields.matchesSearch(q, "gpsc-2023", "GPSC", "પોલિટી"))
        assertTrue("solution method", fields.matchesSearch(q, "કાઢીનાખવ", "GPSC", "પોલિટી"))
        assertTrue("question type label", fields.matchesSearch(q, "નિવેદન", "GPSC", "પોલિટી"))
        assertTrue("year", fields.matchesSearch(q, "2023", "GPSC", "પોલિટી"))
        assertTrue("exam label", fields.matchesSearch(q, "GPSC", "GPSC", "પોલિટી"))
        assertTrue("subject label", fields.matchesSearch(q, "પોલિટી", "GPSC", "પોલિટી"))
        assertFalse(fields.matchesSearch(q, "કૃષિ", "GPSC", "પોલિટી"))
    }

    // ---------- selection-driven information view ----------

    @Test
    fun pickingOneOrMoreQuestionsShowsExactlyThose() {
        val rows = listOf(question(id = 1), question(id = 2), question(id = 3), question(id = 4))

        // One question ticked
        assertEquals(
            listOf(3L),
            PyqDetailViewLogic.selectedQuestions(rows, setOf(3L), enabled = true).map { it.id }
        )
        // Several ticked — bank order is kept
        assertEquals(
            listOf(1L, 2L, 4L),
            PyqDetailViewLogic.selectedQuestions(rows, setOf(4L, 2L, 1L), enabled = true).map { it.id }
        )
        // All ticked
        assertEquals(4, PyqDetailViewLogic.selectedQuestions(rows, setOf(1L, 2L, 3L, 4L), true).size)
        // View off or nothing ticked -> caller falls back to the filtered list
        assertTrue(PyqDetailViewLogic.selectedQuestions(rows, setOf(2L), enabled = false).isEmpty())
        assertTrue(PyqDetailViewLogic.selectedQuestions(rows, emptySet(), enabled = true).isEmpty())
        // A ticked question that no longer matches the filters is still shown
        assertEquals(
            listOf(2L),
            PyqDetailViewLogic.selectedQuestions(
                rows.filter { it.id != 2L } + rows.first { it.id == 2L },
                setOf(2L),
                true
            ).map { it.id }
        )
    }

    @Test
    fun selectionViewShowsEverythingWhenNoFieldIsTicked() {
        assertEquals(
            PyqDetailViewLogic.DEFAULT_SELECTION,
            PyqDetailViewLogic.effectiveFields(emptySet(), selectionInfoActive = true)
        )
        // Outside the selection view an empty picker keeps the compact fallback
        assertTrue(
            PyqDetailViewLogic.effectiveFields(emptySet(), selectionInfoActive = false).isEmpty()
        )
        // An explicit tick is always respected
        assertEquals(
            setOf(PyqDetailField.ANSWER),
            PyqDetailViewLogic.effectiveFields(setOf(PyqDetailField.ANSWER), selectionInfoActive = true)
        )
    }
}
