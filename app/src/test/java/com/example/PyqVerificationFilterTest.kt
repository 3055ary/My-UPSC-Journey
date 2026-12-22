package com.example

import com.example.data.db.PyqQuestionEntity
import com.example.ui.screens.matchesVerificationFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PYQ bank verified/unverified filter — the same status rule used by the
 * status chips and shown via VerificationBadge on every question surface.
 */
class PyqVerificationFilterTest {

    @Test
    fun verifiedFilterKeepsOnlyVerified() {
        assertTrue(matchesVerificationFilter("VERIFIED", "VERIFIED"))
        assertFalse(matchesVerificationFilter("NEEDS_REVIEW", "VERIFIED"))
        assertFalse(matchesVerificationFilter("NOT_VERIFIED", "VERIFIED"))
        assertFalse(matchesVerificationFilter("UNVERIFIED", "VERIFIED"))
    }

    @Test
    fun unverifiedFilterKeepsEverythingThatIsNotVerified() {
        assertTrue(matchesVerificationFilter("NOT_VERIFIED", "UNVERIFIED"))
        assertTrue(matchesVerificationFilter("UNVERIFIED", "UNVERIFIED"))
        assertTrue(matchesVerificationFilter("NEEDS_REVIEW", "UNVERIFIED"))
        assertFalse(matchesVerificationFilter("VERIFIED", "UNVERIFIED"))
    }

    @Test
    fun otherStatusFiltersPassThrough() {
        assertTrue(matchesVerificationFilter("VERIFIED", "ALL"))
        assertTrue(matchesVerificationFilter("NEEDS_REVIEW", "BOOKMARKED"))
    }

    @Test
    fun entityDefaultIsUnverifiedUntilUserMarksVerified() {
        val q = PyqQuestionEntity(
            questionText = "પ્રશ્ન",
            optionA = "",
            optionB = "",
            optionC = "",
            optionD = "",
            contentHash = "hash"
        )
        assertEquals("NOT_VERIFIED", q.verificationStatus)
    }
}
