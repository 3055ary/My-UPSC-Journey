package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.seed.BundledSeedHashes
import com.example.data.seed.Gpsc2026PyqBank
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Gpsc2026PyqBankTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: UpscDatabase
    private lateinit var prefsFile: File
    private lateinit var repository: AppRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java).allowMainThreadQueries().build()
        prefsFile = File(context.cacheDir, "gpsc2026_${System.nanoTime()}.preferences_pb")
        repository = AppRepository(context, db, UserPreferencesRepository.createForTesting(prefsFile))
    }

    @After
    fun tearDown() {
        db.close()
        prefsFile.delete()
    }

    private fun bank() = Gpsc2026PyqBank.parse(
        context.assets.open(Gpsc2026PyqBank.ASSET_PATH).bufferedReader().use { it.readText() }
    )

    /** The loader dedupes on question text plus the first two options. */
    private fun dedupeKey(question: String, a: String, b: String) =
        listOf(question, a, b).joinToString("|").filterNot { it.isWhitespace() }.lowercase()

    @Test
    fun assetIsCompleteAndSurvivesTheBundledSeedPurge() {
        val bank = bank()
        assertEquals("GPSC", bank.exam)
        assertEquals(2026, bank.examYear)
        // Exactly the source string the uploaded file declares, so the 2026 paper can
        // never be confused with the (separate, still pending) 2025 paper.
        assertEquals("GPSC 05-2026", bank.source)
        assertEquals(200, bank.questions.size)
        // Q1–Q200 complete, no gaps and no repeats.
        assertEquals(200, bank.questions.map { dedupeKey(it.question, it.optionA, it.optionB) }.toSet().size)
        assertEquals(200, bank.questions.map { it.question }.toSet().size)

        val known = bank.microthemes.map { it.subject to it.name }.toSet()
        assertTrue(bank.questions.all { (it.subject to it.microtheme) in known })
        assertTrue(bank.questions.all { q -> bank.subjects.any { it.englishAlias == q.subject } })
        // Every microtheme carries an English alias so in-app English search keeps working.
        assertTrue(bank.microthemes.all { it.englishAlias.isNotBlank() })
        assertTrue(bank.subjects.all { it.name.isNotBlank() })

        // 199 questions carry a real letter taken from the uploaded file; the file itself
        // marks Q40 as CANCELLED, so it is stored unanswered and flagged instead of guessed.
        assertEquals(199, bank.questions.count { it.answer in setOf("A", "B", "C", "D") })
        val cancelled = bank.questions.single { it.needsReview }
        assertEquals("", cancelled.answer)
        assertEquals(22, cancelled.page)
        assertTrue(cancelled.explanation.contains("CANCELLED"))

        // Every statement stem was re-flowed one statement per paragraph, the wording is
        // untouched, and no stem is left with "1. … 2. …" crammed onto a single line.
        val withStatements = bank.questions.filter { it.question.contains("\n") }
        assertEquals(145, withStatements.size)
        assertTrue(withStatements.all { it.question.contains("\n\n") })
        assertTrue(withStatements.any { it.question.contains("\n\n1. ") })
        val jammed = Regex("(?<!\\d)1\\. .+? 2\\. ")
        assertTrue(bank.questions.none { jammed.containsMatchIn(it.question) })

        val hashes = bank.questions.map { repository.computeQuestionHash(it.question, it.optionA, it.optionB) }
        assertEquals(200, hashes.toSet().size)
        assertTrue(hashes.none { it in BundledSeedHashes.ALL })
    }

    @Test
    fun addsEveryQuestionOnceUnderGpsc2026WithItsSubjectAndMicrotheme() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureGpsc2026PyqBank()

        val rows = repository.getAllPyqQuestionsSync()
        assertEquals(200, rows.size)
        assertTrue(rows.all { it.examName == "GPSC" && it.examYear == 2026 })
        assertTrue(rows.all { it.subjectId != null && it.examId != null })
        assertTrue(rows.all { it.topicName.isNotBlank() })
        assertTrue(rows.all { it.sourcePdfName.isBlank() && it.paper == "GPSC Prelims • GPSC 05-2026" && it.originalLanguage == "GU" })
        assertEquals(1, rows.count { it.needsReview && it.verificationStatus == "NEEDS_REVIEW" })

        // Subjects and microthemes resolve against the existing catalog instead of
        // duplicating it: one row per subject alias, one row per microtheme.
        val subjects = repository.subjectsFlow.first()
        assertEquals(1, subjects.count { it.englishAlias == "Polity" })
        assertEquals(1, subjects.count { it.englishAlias == "Geography" })
        val microthemes = repository.microthemesFlow.first()
        assertEquals(microthemes.size, microthemes.map { it.subjectId to it.name }.toSet().size)

        val bank = bank()
        val links = repository.questionMicrothemeLinksFlow.first()
        assertEquals(200, links.size)
        val microById = microthemes.associateBy { it.id }
        val byKey = rows.associateBy { dedupeKey(it.questionText, it.optionA, it.optionB) }
        assertEquals(200, byKey.size)
        bank.questions.forEach { q ->
            val row = byKey.getValue(dedupeKey(q.question, q.optionA, q.optionB))
            val linked = links.first { it.questionId == row.id }
            assertEquals(q.microtheme, microById.getValue(linked.microthemeId).name)
            assertEquals(
                q.subject,
                subjects.first { it.id == microById.getValue(linked.microthemeId).subjectId }.englishAlias
            )
        }
    }

    @Test
    fun isIdempotentAndDoesNotRestoreDeletions() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureGpsc2026PyqBank()
        repository.ensureGpsc2026PyqBank()
        assertEquals(200, repository.getAllPyqQuestionsSync().size)

        repository.deleteAllPyqs()
        repository.ensureGpsc2026PyqBank()
        assertEquals(0, repository.getAllPyqQuestionsSync().size)
    }

    @Test
    fun neverMixesTheGpsc2026PaperWithTheEarlierPapers() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureDysoPyqBank()
        repository.ensureStiPyqBank()
        repository.ensureSti2026PyqBank()
        repository.ensureGpsc2026PyqBank()

        // 200 (DY.SO. 2025) + 200 (STI 2024) + 200 (STI 2026) + 200 (GPSC 2026)
        val rows = repository.getAllPyqQuestionsSync()
        assertEquals(800, rows.size)

        // Every paper keeps its own paper name (with its label) and its own year, and the GPSC rows are
        // exactly the 200 of this paper — nothing of another year leaked into them.
        val gpsc = rows.filter { it.examName == "GPSC" }
        assertEquals(200, gpsc.size)
        assertTrue(gpsc.all { it.examYear == 2026 && it.paper == "GPSC Prelims • GPSC 05-2026" && it.sourcePdfName.isBlank() })
        assertEquals(1, gpsc.map { it.examId }.toSet().size)

        val sti = rows.filter { it.examName == "STI" }
        assertEquals(400, sti.size)
        assertTrue(sti.none { it.paper.contains("GPSC 05-2026") })
        val dyso = rows.filter { it.examName == "DY.SO." }
        assertEquals(200, dyso.size)
        assertTrue(dyso.none { it.paper.contains("GPSC 05-2026") })

        // No question text of this paper is filed under another exam or another year.
        val gpscTexts = gpsc.map { dedupeKey(it.questionText, it.optionA, it.optionB) }.toSet()
        val others = rows.filter { it.examName != "GPSC" }
            .map { dedupeKey(it.questionText, it.optionA, it.optionB) }.toSet()
        assertTrue(gpscTexts.intersect(others).isEmpty())

        // The catalog is shared, never duplicated.
        val subjects = repository.subjectsFlow.first()
        assertEquals(subjects.size, subjects.map { it.name }.toSet().size)
        assertEquals(1, subjects.count { it.englishAlias == "Ancient and Medieval History" })
        val microthemes = repository.microthemesFlow.first()
        assertEquals(microthemes.size, microthemes.map { it.subjectId to it.name }.toSet().size)
    }
}
