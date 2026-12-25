package com.example

import com.example.data.seed.MicrothemeSeedData
import com.example.data.seed.UpscSubjectsPyqBank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Checks the bundled subject-wise UPSC PYQ bank (1,994 verbatim questions, 2008–2026)
 * against the built-in subjects and microthemes it must file into.
 */
class UpscSubjectsPyqBankTest {

    private fun bankText(): String {
        val candidates = listOf(
            File("src/main/assets/${UpscSubjectsPyqBank.ASSET_PATH}"),
            File("app/src/main/assets/${UpscSubjectsPyqBank.ASSET_PATH}")
        )
        return candidates.first { it.exists() }.readText(Charsets.UTF_8)
    }

    @Test
    fun bankHasAllQuestionsAndEveryQuestionResolvesToASeedMicrotheme() {
        val bank = UpscSubjectsPyqBank.parse(bankText())
        assertEquals(1994, bank.questions.size)
        assertEquals(bank.questions.size, bank.questionCount)

        val subjectsByName = MicrothemeSeedData.subjects.associateBy { it.gujaratiName }
        val microByKey = MicrothemeSeedData.microthemes.associateBy { it.subjectId to it.name }
        val unresolved = bank.questions.filterNot { q ->
            val subject = subjectsByName[q.subject] ?: return@filterNot false
            microByKey.containsKey(subject.id to q.microtheme)
        }
        assertTrue("Unresolved subject/microtheme: ${unresolved.take(5).map { it.subject + " / " + it.microtheme }}", unresolved.isEmpty())
    }

    @Test
    fun everyQuestionHasTextFourOptionsAndAKeyFromABtoD() {
        val bank = UpscSubjectsPyqBank.parse(bankText())
        bank.questions.forEachIndexed { idx, q ->
            val label = "question #${idx + 1} (${q.year}, p.${q.page})"
            assertTrue("$label has empty question text", q.questionText.isNotBlank())
            listOf(q.optionA, q.optionB, q.optionC, q.optionD).forEach {
                assertTrue("$label has an empty option", it.isNotBlank())
            }
            assertTrue("$label has answer '${q.correctOption}'", q.correctOption in setOf("A", "B", "C", "D"))
        }
    }
}
