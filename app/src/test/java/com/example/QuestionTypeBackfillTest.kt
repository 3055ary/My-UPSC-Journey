package com.example

import com.example.data.pyqimport.OfflineQuestionType
import com.example.data.pyqimport.QuestionTypeBackfill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuestionTypeBackfillTest {

    private fun infer(stored: String, text: String, a: String = "A", b: String = "B", c: String = "C", d: String = "D") =
        QuestionTypeBackfill.inferCode(stored, text, a, b, c, d)

    @Test
    fun blankAndLegacyMcqRowsGetTheTypeTheirTextReadsAs() {
        // Two numbered statements and no "correct"/"incorrect" cue -> MULTIPLE_STATEMENTS.
        val statements = "Consider the following:\n1. India is large.\n2. Delhi is a city.\nHow many are given?"
        assertEquals(OfflineQuestionType.MULTIPLE_STATEMENTS.code, infer("MCQ", statements))
        assertEquals(
            OfflineQuestionType.MATCH_FOLLOWING.code,
            infer("", "Match the following lists:\nList-I ...\nList-II ...")
        )
        assertEquals(
            OfflineQuestionType.ASSERTION_REASON.code,
            infer("MCQ", "Assertion (A): Rain falls. Reason (R): Clouds form.")
        )
        assertEquals(
            OfflineQuestionType.PASSAGE_BASED.code,
            infer("MCQ", "Read the passage below and answer the question.")
        )
    }

    @Test
    fun plainQuestionsAndAlreadyTypedRowsAreLeftAlone() {
        // Reads as a standard MCQ -> keep the stored value (null = no write).
        assertNull(infer("MCQ", "Who was the first Governor-General of India?"))
        assertNull(infer("", "Who was the first Governor-General of India?"))
        // A type already chosen (or detected at import) is never overwritten.
        assertNull(infer("DIAGRAM_BASED", "Consider the following statements: 1. A 2. B"))
        assertNull(infer("MATCH_FOLLOWING", "Who was the first Governor-General of India?"))
        assertNull(infer("My custom type", "Match the following lists"))
    }

    @Test
    fun multilingualLanguageIsNotAQuestionShape() {
        // Hindi text with no structural cue must not become MULTILINGUAL_PYQ.
        assertNull(infer("MCQ", "भारत की राजधानी कौन सी है?", "दिल्ली", "मुंबई", "कोलकाता", "चेन्नई"))
    }
}
