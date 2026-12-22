package com.example

import com.example.data.pyqimport.OfflinePyqParsers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * .txt pack import regression coverage for option-line capture.
 *
 * Covers the marker styles seen in real packs — "(a)" / "A." / "A)" / "A:" /
 * "A -" / no-space "A)text" / numbered "1." — while proving that:
 *  - captured question/option/explanation text stays byte-identical to the
 *    file (verbatim import, only edge-trimmed);
 *  - numbered statement lists never get eaten as options.
 */
class PyqTxtOptionCaptureTest {

    private fun parseStructured(text: String) = runBlocking {
        OfflinePyqParsers.parseStructuredBulkText(rawText = text)
    }

    private fun parseBlock(text: String) = runBlocking {
        OfflinePyqParsers.parseNormalBulkText(
            rawText = text,
            applyTextCleaner = false,
            defaultSourceLabel = "Txt Pack",
            importMode = "BULK_TEXT",
            preserveVerbatim = true
        )
    }

    @Test
    fun structuredColonDashAndNoSpaceLetterMarkersAreCapturedVerbatim() {
        val drafts = parseStructured(
            """
            QUESTION: Which city hosts the summit?
            A: Ahmedabad
            B - Gandhinagar
            C)Surat
            D) Vadodara
            ANSWER: A
            EXPLANATION: Capital of Gujarat.
            """.trimIndent()
        )
        assertEquals(1, drafts.size)
        val d = drafts[0]
        assertEquals("Which city hosts the summit?", d.questionText)
        assertEquals("Ahmedabad", d.optionA)
        assertEquals("Gandhinagar", d.optionB)
        assertEquals("Surat", d.optionC)
        assertEquals("Vadodara", d.optionD)
        assertTrue(d.correctOption.equals("A", ignoreCase = true))
        assertEquals("Capital of Gujarat.", d.explanation)
    }

    @Test
    fun structuredNumberedOptionsAreCapturedWhenRecordHasNoLetterOptions() {
        val drafts = parseStructured(
            """
            QUESTION: How many tigers were recorded in the 2024 survey?
            1. Twelve
            2. Twenty
            3. Twenty-five
            4. Thirty
            ANSWER: B
            """.trimIndent()
        )
        assertEquals(1, drafts.size)
        val d = drafts[0]
        assertTrue(d.questionText.contains("How many tigers were recorded"))
        assertEquals("Twelve", d.optionA)
        assertEquals("Twenty", d.optionB)
        assertEquals("Twenty-five", d.optionC)
        assertEquals("Thirty", d.optionD)
        assertTrue(d.correctOption.equals("B", ignoreCase = true))
    }

    @Test
    fun structuredTaggedStatementsKeepNumberedLinesOutOfOptions() {
        val drafts = parseStructured(
            """
            QUESTION: Consider the following statements about rivers of Gujarat.
            STATEMENTS:
            1. Narmada flows westward.
            2. Tapi flows westward.
            OPTIONS:
            (a) Only 1
            (b) Only 2
            (c) Both
            (d) Neither
            ANSWER: C
            """.trimIndent()
        )
        assertEquals(1, drafts.size)
        val d = drafts[0]
        assertEquals(2, d.statements.size)
        assertTrue(d.statements[0].contains("Narmada flows westward"))
        assertTrue(d.statements[1].contains("Tapi flows westward"))
        assertEquals("Only 1", d.optionA)
        assertEquals("Only 2", d.optionB)
        assertEquals("Both", d.optionC)
        assertEquals("Neither", d.optionD)
    }

    @Test
    fun structuredTaglessStatementListsWithLetterOptionsKeepNumberedLinesInQuestion() {
        val drafts = parseStructured(
            """
            QUESTION: Which of the following rivers flow westward?
            1. Narmada
            2. Tapi
            (a) Only 1
            (b) Only 2
            (c) Both
            (d) Neither
            ANSWER: C
            """.trimIndent()
        )
        assertEquals(1, drafts.size)
        val d = drafts[0]
        // The numbered statement list must stay part of the question, not become options.
        assertTrue(d.questionText.contains("1. Narmada"))
        assertTrue(d.questionText.contains("2. Tapi"))
        assertEquals("Only 1", d.optionA)
        assertEquals("Only 2", d.optionB)
        assertEquals("Both", d.optionC)
        assertEquals("Neither", d.optionD)
    }

    @Test
    fun structuredGujaratiParenLettersMapToOptionSlots() {
        val drafts = parseStructured(
            """
            QUESTION: યોગ્ય વિકલ્પ પસંદ કરો.
            (ક) અમદાવાદ
            (ખ) સુરત
            (ગ) વડોદરા
            (ઘ) રાજકોટ
            """.trimIndent()
        )
        assertEquals(1, drafts.size)
        val d = drafts[0]
        assertEquals("યોગ્ય વિકલ્પ પસંદ કરો.", d.questionText)
        assertEquals("અમદાવાદ", d.optionA)
        assertEquals("સુરત", d.optionB)
        assertEquals("વડોદરા", d.optionC)
        assertEquals("રાજકોટ", d.optionD)
    }

    @Test
    fun structuredVerbatimSymbolsAndCaseSurviveUnchanged() {
        val drafts = parseStructured(
            """
            QUESTION: What is the application fee for the form?
            A: ₹500 (plus GST)
            B - ₹750 (plus GST)
            ANSWER: B
            """.trimIndent()
        )
        assertEquals(1, drafts.size)
        val d = drafts[0]
        assertEquals("What is the application fee for the form?", d.questionText)
        assertEquals("₹500 (plus GST)", d.optionA)
        assertEquals("₹750 (plus GST)", d.optionB)
    }

    @Test
    fun blockParserCapturesNoSpaceLetterMarkers() {
        val drafts = parseBlock(
            """
            Q7) Which planet is known as the Red Planet?
            A)Mars
            B) Jupiter
            C) Saturn
            D) Neptune
            Answer: A
            """.trimIndent()
        )
        assertEquals(1, drafts.size)
        val d = drafts[0]
        assertTrue(d.questionText.contains("Red Planet"))
        assertEquals("Mars", d.optionA)
        assertEquals("Jupiter", d.optionB)
        assertEquals("Saturn", d.optionC)
        assertEquals("Neptune", d.optionD)
        assertTrue(d.correctOption.equals("A", ignoreCase = true))
    }

    @Test
    fun blockParserCapturesNumberedOptionsWithoutSwallowingThemAsStatements() {
        val drafts = parseBlock(
            """
            Q3) Which planet is called the Red Planet?
            1. Mars
            2. Jupiter
            3. Saturn
            4. Neptune
            Ans. A
            """.trimIndent()
        )
        assertEquals(1, drafts.size)
        val d = drafts[0]
        assertTrue(d.questionText.contains("Red Planet"))
        assertEquals("Mars", d.optionA)
        assertEquals("Jupiter", d.optionB)
        assertEquals("Saturn", d.optionC)
        assertEquals("Neptune", d.optionD)
    }

    @Test
    fun structuredUserSampleWithBareNumberOptionsIsNotEatenByPageNoiseHeuristic() {
        // Exact user report: counting question whose options are bare digits —
        // the standalone page-noise pattern (\d{1,4} only) used to erase them.
        val drafts = parseStructured(
            """
            QUESTION: 60. કેટલા સભ્યો શિક્ષકથી ઓછી આવક ધરાવે છે?

            OPTIONS:

            A. 1

            B. 3

            C. 5

            D. 4

            ANSWER: B

            END QUESTION
            """.trimIndent()
        )
        assertEquals(1, drafts.size)
        val d = drafts[0]
        assertTrue(d.questionText.contains("કેટલા સભ્યો"))
        assertEquals("1", d.optionA)
        assertEquals("3", d.optionB)
        assertEquals("5", d.optionC)
        assertEquals("4", d.optionD)
        assertTrue(d.correctOption.equals("B", ignoreCase = true))
    }

    @Test
    fun classicLetterFormatsStillParseAfterRegexRefactor() {
        val drafts = parseStructured(
            """
            QUESTION: Pick the odd one out.
            (a) Mercury
            (b) Venus
            (c) Earth
            (d) Mars
            ANSWER: D
            """.trimIndent()
        )
        assertEquals(1, drafts.size)
        val d = drafts[0]
        assertEquals("Mercury", d.optionA)
        assertEquals("Venus", d.optionB)
        assertEquals("Earth", d.optionC)
        assertEquals("Mars", d.optionD)
        assertTrue(d.correctOption.equals("D", ignoreCase = true))
    }
}
