package com.example

import com.example.data.db.PyqQuestionEntity
import com.example.ui.screens.pyqDuplicateIds
import com.example.ui.screens.pyqDuplicateKey
import com.example.ui.screens.pyqDuplicateOnly
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PYQ bank duplicate detection backing the "🔁 ફક્ત ડુપ્લિકેટ" filter — duplicates are grouped by
 * normalized question text (case/punct/whitespace insensitive) so imports saved with
 * SAVE_SEPARATE can be extracted and shown on their own (all other questions hidden).
 */
class PyqDuplicateFilterTest {

    private fun q(id: Long, text: String) = PyqQuestionEntity(
        id = id,
        questionText = text,
        optionA = "Option A",
        optionB = "Option B",
        optionC = "Option C",
        optionD = "Option D",
        contentHash = "hash_$id"
    )

    @Test
    fun duplicateKeyNormalizesCasePunctuationAndWhitespace() {
        assertEquals(
            pyqDuplicateKey("What is Article 32?"),
            pyqDuplicateKey("  WHAT IS ARTICLE 32!!  ")
        )
        assertEquals(
            pyqDuplicateKey("Fundamental Duties — Part IV-A."),
            pyqDuplicateKey("fundamental duties part iv a")
        )
    }

    @Test
    fun distinctQuestionsAreNotDuplicates() {
        val ids = pyqDuplicateIds(
            listOf(
                q(1, "Which river is the longest in India?"),
                q(2, "Who wrote the Indian Constitution?")
            )
        )
        assertTrue(ids.isEmpty())
    }

    @Test
    fun sameNormalizedTextFormsDuplicateClusterOnly() {
        val ids = pyqDuplicateIds(
            listOf(
                q(1, "The Constitution of India was adopted on 26 November 1949."),
                q(2, "the constitution of india was adopted on 26 november 1949!"),
                q(3, "Fundamental Duties are enshrined in Part IV-A of the Constitution.")
            )
        )
        assertEquals(setOf(1L, 2L), ids)
    }

    @Test
    fun blankTextsAreNeverTreatedAsDuplicates() {
        assertTrue(pyqDuplicateIds(listOf(q(1, ""), q(2, ""), q(3, "   ")) ).isEmpty())
    }

    @Test
    fun clusterOfThreeIncludesEveryMember() {
        val text = "Consider the following statements about the Election Commission."
        val ids = pyqDuplicateIds(listOf(q(7, text), q(8, text), q(9, text)))
        assertEquals(setOf(7L, 8L, 9L), ids)
    }

    @Test
    fun duplicateOnlyViewKeepsJustTheDuplicateRows() {
        val list = listOf(
            q(1, "Which river is the longest in India?"),
            q(2, "The Constitution of India was adopted on 26 November 1949."),
            q(3, "the constitution of india was adopted on 26 november 1949!"),
            q(4, "Who wrote the Indian Constitution?")
        )
        val only = pyqDuplicateOnly(list, pyqDuplicateIds(list), enabled = true)
        assertEquals(listOf(2L, 3L), only.map { it.id })
    }

    @Test
    fun duplicateOnlyViewOffReturnsTheListUnchanged() {
        val list = listOf(q(1, "Same text"), q(2, "Same text"), q(3, "Different text"))
        assertEquals(list, pyqDuplicateOnly(list, pyqDuplicateIds(list), enabled = false))
    }

    @Test
    fun duplicateOnlyViewWithNoDuplicatesShowsNothing() {
        val list = listOf(q(1, "First question"), q(2, "Second question"))
        assertTrue(pyqDuplicateOnly(list, pyqDuplicateIds(list), enabled = true).isEmpty())
    }
}
