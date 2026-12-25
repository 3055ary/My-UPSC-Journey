package com.example

import com.example.data.db.PyqDuplicateOverride
import com.example.data.db.PyqQuestionEntity
import com.example.ui.screens.pyqDuplicateBadge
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

    @Test
    fun forcedInAddsAQuestionThatHasNoTextTwin() {
        val unique = q(5, "A question no other row repeats.").copy(duplicateOverride = PyqDuplicateOverride.FORCE_IN)
        val list = listOf(q(1, "First question"), q(2, "Second question"), unique)
        assertEquals(setOf(5L), pyqDuplicateIds(list))
    }

    @Test
    fun forcedOutRemovesOneCopyAndReClustersWhatRemains() {
        val twinA = q(1, "Shared question text")
        val twinB = q(2, "shared question text").copy(duplicateOverride = PyqDuplicateOverride.FORCE_OUT)
        val twinC = q(3, "SHARED QUESTION TEXT")
        // B is forced out, so only A and C remain in the cluster.
        assertEquals(setOf(1L, 3L), pyqDuplicateIds(listOf(twinA, twinB, twinC)))
    }

    @Test
    fun forcedOutOfEveryCopyLeavesNoDuplicates() {
        val a = q(1, "Same text").copy(duplicateOverride = PyqDuplicateOverride.FORCE_OUT)
        val b = q(2, "same text").copy(duplicateOverride = PyqDuplicateOverride.FORCE_OUT)
        assertTrue(pyqDuplicateIds(listOf(a, b)).isEmpty())
    }

    @Test
    fun forcedOutLeavesNothingWhenItWasTheOnlyTwin() {
        val a = q(1, "Same text").copy(duplicateOverride = PyqDuplicateOverride.FORCE_OUT)
        // With A out of the cluster only B remains, so there is no duplicate pair anymore.
        assertTrue(pyqDuplicateIds(listOf(a, q(2, "Same text"))).isEmpty())
    }

    @Test
    fun blankTextsAreStillIgnoredWhenForcedIn() {
        val blank = q(9, "   ").copy(duplicateOverride = PyqDuplicateOverride.FORCE_IN)
        assertEquals(setOf(9L), pyqDuplicateIds(listOf(blank)))
    }

    @Test
    fun badgeDescribesAutomaticForcedInAndForcedOutStates() {
        val auto = q(1, "Shared text")
        val other = q(2, "Shared text")
        val ids = pyqDuplicateIds(listOf(auto, other))

        assertEquals("🔁 ડુપ્લિકેટ (બે કોપી)", pyqDuplicateBadge(auto, ids))
        assertEquals(
            "🔁 ડુપ્લિકેટમાં નાખેલ — ફક્ત ડુપ્લિકેટ વ્યૂમાં બતાવાય છે",
            pyqDuplicateBadge(q(3, "Unique").copy(duplicateOverride = PyqDuplicateOverride.FORCE_IN), emptySet())
        )
        assertEquals(
            "✓ ડુપ્લિકેટ યાદીમાંથી કાઢેલ",
            pyqDuplicateBadge(q(4, "Unique").copy(duplicateOverride = PyqDuplicateOverride.FORCE_OUT), emptySet())
        )
        assertEquals(null, pyqDuplicateBadge(q(5, "Plain question"), emptySet()))
    }
}
