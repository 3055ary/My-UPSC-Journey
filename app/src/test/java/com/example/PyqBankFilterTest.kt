package com.example

import com.example.data.db.PyqQuestionEntity
import com.example.ui.screens.isOtherUnlinkedPyq
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "અન્ય" bucket used by the PYQ Bank filters. */
class PyqBankFilterTest {

    private fun q(
        id: Long,
        subjectId: Long? = null,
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
        topicName = topicName
    )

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
