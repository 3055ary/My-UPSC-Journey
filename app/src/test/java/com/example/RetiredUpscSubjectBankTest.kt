package com.example

import com.example.data.pyqimport.QuestionHashes
import com.example.data.seed.RetiredUpscSubjectBank
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * The bundled subject-wise UPSC PYQ bank (1,994 questions, 2008–2026) was removed from the app.
 * The only thing that survives is the list of content hashes its rows were stored with, and the
 * one-time syllabus cleanup deletes questions by exactly those hashes. A wrong, stale or
 * truncated list would either leave the bank's questions behind or delete nothing at all —
 * both silent. So this test recomputes every hash from the original bank file (kept in
 * `tools/pyq/`, outside the APK) with the real [QuestionHashes] and compares it to the asset.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RetiredUpscSubjectBankTest {

    /** The removed bank, kept in the repo for verification only (never packaged). */
    fun bankFile(): File {
        val candidates = listOf(
            File("../tools/pyq/upsc_subjects_2008_2026.json"),
            File("tools/pyq/upsc_subjects_2008_2026.json")
        )
        return candidates.first { it.exists() }
    }

    fun hashAssetText(): String {
        val candidates = listOf(
            File("src/main/assets/${RetiredUpscSubjectBank.ASSET_PATH}"),
            File("app/src/main/assets/${RetiredUpscSubjectBank.ASSET_PATH}")
        )
        return candidates.first { it.exists() }.readText(Charsets.UTF_8)
    }

    /** Same input the importer hashed: text, option A, then the rest joined with "|". */
    private fun hashOf(question: JSONObject): String = QuestionHashes.compute(
        question.getString("questionText"),
        question.getString("optionA"),
        listOf(
            question.getString("optionB"),
            question.getString("optionC"),
            question.getString("optionD"),
            question.getString("correctOption"),
            question.get("year").toString(),
            question.get("page").toString()
        ).joinToString("|")
    )

    private fun bankQuestionHashes(): List<String> {
        val root = JSONObject(bankFile().readText(Charsets.UTF_8))
        val questions = root.getJSONArray("questions")
        return (0 until questions.length()).map { hashOf(questions.getJSONObject(it)) }
    }

    @Test
    fun hashListIsExactlyTheBankThatWasRemoved() {
        val computed = bankQuestionHashes()
        assertEquals(
            "the kept bank file should still carry every removed question",
            RetiredUpscSubjectBank.QUESTION_COUNT,
            computed.size
        )
        assertEquals(
            "the removed bank had no duplicate questions",
            computed.size,
            computed.distinct().size
        )
        assertEquals(
            "the cleanup's hash list must match the hashes the importer stored",
            computed.distinct().sorted(),
            RetiredUpscSubjectBank.parse(hashAssetText())
        )
    }

    @Test
    fun hashListIsParsableAndWellFormed() {
        val hashes = RetiredUpscSubjectBank.parse(hashAssetText())
        assertEquals(RetiredUpscSubjectBank.QUESTION_COUNT, hashes.size)
        assertEquals(hashes.size, hashes.distinct().size)
        assertTrue(
            "every entry must be a 24-char lowercase hex hash",
            hashes.all { it.length == 24 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
        )
        // Blank lines and stray CR/LF from an editor must not turn into bogus matches.
        assertEquals(
            listOf("abc123", "def456"),
            RetiredUpscSubjectBank.parse("abc123\r\n\r\ndef456\n\n")
        )
    }
}
