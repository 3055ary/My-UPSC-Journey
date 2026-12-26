package com.example

import com.example.data.pyqimport.OfflinePyqDraft
import com.example.data.pyqimport.OfflinePyqParsers
import com.example.data.pyqimport.VerbatimAnswerKeys
import com.example.data.pyqimport.VerbatimAutoClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VerbatimAnswerKeysTest {

    private fun draft(number: String, correct: String = "") = OfflinePyqDraft(
        tempId = "t$number",
        questionNumber = number,
        questionText = "Q$number",
        optionA = "a", optionB = "b", optionC = "c", optionD = "d",
        correctOption = correct
    )

    @Test
    fun packedAnswerKeyLineIsRead() {
        val keys = VerbatimAnswerKeys.scan("Some page\n1. (b)  2. (c)  3. (a)  4. (d)\n")
        assertEquals(mapOf("1" to "B", "2" to "C", "3" to "A", "4" to "D"), keys)
    }

    @Test
    fun keyLineWithKeywordAndSingleEntryIsRead() {
        assertEquals(mapOf("12" to "C"), VerbatimAnswerKeys.scan("Answer: 12. (c)"))
    }

    @Test
    fun conflictingLettersAreDropped() {
        val keys = VerbatimAnswerKeys.scan("5. (a)  6. (b)  7. (c)\n5. (d)  6. (b)  7. (c)")
        assertTrue("5" !in keys)
        assertEquals("B", keys["6"])
    }

    @Test
    fun optionLinesAreNotMistakenForKeys() {
        assertEquals(emptyMap<String, String>(), VerbatimAnswerKeys.scan("(a) first option (b) second option (c) third"))
    }

    @Test
    fun onlyBlankAnswersAreFilled() {
        val keys = mapOf("1" to "B", "2" to "C")
        val out = VerbatimAnswerKeys.applyTo(listOf(draft("1"), draft("2", correct = "D"), draft("3")), keys)
        assertEquals("B", out[0].correctOption)
        assertEquals("D", out[1].correctOption)
        assertEquals("", out[2].correctOption)
    }

    @Test
    fun classifierSetsQuestionTypeFromStructure() {
        val d = draft("1").copy(questionText = "Consider the following statements:\n1. A is true\n2. B is false")
        val out = VerbatimAutoClassifier.classify(d, subjects = emptyList(), microthemes = emptyList())
        assertEquals(
            OfflinePyqParsers.detectQuestionType(
                stem = d.questionText,
                statements = d.statements,
                options = linkedMapOf("A" to "a", "B" to "b", "C" to "c", "D" to "d"),
                detectedLanguage = "EN"
            ).code,
            out.questionType
        )
        assertEquals(null, out.subjectId)
    }
}
