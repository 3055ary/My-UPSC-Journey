package com.example

import com.example.data.db.PyqQuestionEntity
import com.example.ui.screens.isOtherUnlinkedPyq
import com.example.ui.screens.pyqTopicOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Topic chips + "અન્ય" bucket used by the PYQ Bank filters. */
class PyqBankFilterTest {

    private fun q(
        id: Long,
        subjectId: Long? = null,
        topicId: Long? = null,
        topicName: String = ""
    ) = PyqQuestionEntity(
        id = id,
        questionText = "Q$id",
        optionA = "",
        optionB = "",
        optionC = "",
        optionD = "",
        contentHash = "hash_$id",
        subjectId = subjectId,
        topicId = topicId,
        topicName = topicName
    )

    @Test
    fun topicOptionsAreDistinctAndAlphabetical() {
        val pyqs = listOf(
            q(1, topicId = 10L, topicName = "Parliament"),
            q(2, topicId = 10L, topicName = "Parliament"),
            q(3, topicId = 20L, topicName = "Judiciary"),
            q(4, topicId = 30L, topicName = "Bodies")
        )
        assertEquals(
            listOf(30L to "Bodies", 20L to "Judiciary", 10L to "Parliament"),
            pyqTopicOptions(pyqs)
        )
    }

    @Test
    fun topicOptionsSkipBlankNamesAndNullIds() {
        val pyqs = listOf(
            q(1, topicId = null, topicName = "Ghost"),
            q(2, topicId = 0L, topicName = "Zero"),
            q(3, topicId = 40L, topicName = "   "),
            q(4, topicId = 50L, topicName = "Real")
        )
        assertEquals(listOf(50L to "Real"), pyqTopicOptions(pyqs))
    }

    @Test
    fun otherBucketIsOnlyFullyUnlinkedQuestions() {
        val noSubjectNoMicros = q(1, subjectId = null)
        val withSubject = q(2, subjectId = 5L)
        assertTrue(isOtherUnlinkedPyq(noSubjectNoMicros, emptyList()))
        // subject present → not "અન્ય" even without micro links
        assertFalse(isOtherUnlinkedPyq(withSubject, emptyList()))
        // no subject but has micro links → not "અન્ય"
        assertFalse(isOtherUnlinkedPyq(noSubjectNoMicros, listOf(9L)))
    }
}
