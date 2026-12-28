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
    fun blankAndLegacyRowsGetOneOfTheThirteenPdfTypes() {
        // Two numbered statements with standard 1-only/2-only options -> TWO_STATEMENT_STANDARD.
        val twoStmts = "Consider the following statements:\n1. India is large.\n2. Delhi is a city.\n" +
            "Which of the statements given above is/are correct?\n(a) 1 only\n(b) 2 only\n(c) Both 1 and 2\n(d) Neither"
        assertEquals(OfflineQuestionType.TWO_STATEMENT_STANDARD.code, infer("MCQ", twoStmts))

        // List-I / List-II matching -> 2-column elimination.
        assertEquals(
            OfflineQuestionType.TWO_COLUMN_ELIMINATION.code,
            infer("", "Match the following lists:\nList-I: City - List-II: State\n(a) A-1, B-2")
        )

        // List-I / List-II / List-III with "how many pairs are correct" -> 3-column how-many.
        assertEquals(
            OfflineQuestionType.THREE_COLUMN_HOW_MANY_CORRECT.code,
            infer("", "Match the following:\nList-I, List-II and List-III\n" +
                "How many of the pairs given above are correct?")
        )

        // Assertion-Reason with two statements -> 2-statement assertion-reason.
        assertEquals(
            OfflineQuestionType.TWO_STATEMENT_ASSERT_REASON.code,
            infer("MCQ", "Assertion (A): Rain falls. Reason (R): Clouds form.")
        )

        // Four numbered statements -> 4-statement elimination.
        assertEquals(
            OfflineQuestionType.FOUR_STATEMENT_ELIMINATION.code,
            infer("", "Consider the following statements:\n1. A\n2. B\n3. C\n4. D")
        )

        // Five or more numbered statements -> 5-or-more.
        assertEquals(
            OfflineQuestionType.FIVE_OR_MORE_STATEMENTS.code,
            infer("", "Consider the following:\n1. A\n2. B\n3. C\n4. D\n5. E\n6. F")
        )

        // Three statements with 1&2 / 2&3 / 1&3 pair options -> pair options.
        assertEquals(
            OfflineQuestionType.THREE_STATEMENT_PAIR_OPTIONS.code,
            infer("", "Consider the following statements:\n1. A\n2. B\n3. C\n" +
                "(a) 1 & 2 (b) 2 & 3 (c) 1 & 3 (d) All")
        )

        // Three statements with only-one/only-two counting options -> how many are correct.
        assertEquals(
            OfflineQuestionType.THREE_STATEMENT_HOW_MANY_CORRECT.code,
            infer("", "Consider the following statements:\n1. A\n2. B\n3. C\n" +
                "(a) Only one (b) Only two (c) All three (d) None")
        )

        // A plain one-liner is never left untyped — it becomes the direct single statement.
        assertEquals(
            OfflineQuestionType.DIRECT_SINGLE_STATEMENT.code,
            infer("MCQ", "Who was the first Governor-General of India?")
        )
        assertEquals(
            OfflineQuestionType.DIRECT_SINGLE_STATEMENT.code,
            infer("", "Who was the first Governor-General of India?")
        )
    }

    @Test
    fun rowsAlreadyTypedInTheThirteenTypeSystemAreLeftAlone() {
        // A stored value that is already one of the 13 PDF-taxonomy codes is kept as-is.
        assertNull(infer(OfflineQuestionType.TWO_STATEMENT_STANDARD.code, "Consider the following statements:\n1. A\n2. B"))
        assertNull(infer(OfflineQuestionType.DIRECT_SINGLE_STATEMENT.code, "Who was the first Governor-General of India?"))
        assertNull(infer(OfflineQuestionType.FIVE_OR_MORE_STATEMENTS.code, "1. A\n2. B\n3. C\n4. D\n5. E"))
        // …even when the text would read as a different type.
        assertNull(infer(OfflineQuestionType.TWO_COLUMN_ELIMINATION.code, "Who was the first Governor-General of India?"))
    }

    @Test
    fun multilingualLanguageIsNotAQuestionShape() {
        // Hindi text with no structural cue becomes the direct single-statement type,
        // never a language-based one.
        assertEquals(
            OfflineQuestionType.DIRECT_SINGLE_STATEMENT.code,
            infer("MCQ", "भारत की राजधानी कौन सी है?", "दिल्ली", "मुंबई", "कोलकाता", "चेन्नई")
        )
    }
}
