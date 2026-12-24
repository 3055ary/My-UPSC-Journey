package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.seed.BundledSeedHashes
import com.example.data.seed.Sti2026PyqBank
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
class Sti2026PyqBankTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: UpscDatabase
    private lateinit var prefsFile: File
    private lateinit var repository: AppRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java).allowMainThreadQueries().build()
        prefsFile = File(context.cacheDir, "sti2026_${System.nanoTime()}.preferences_pb")
        repository = AppRepository(context, db, UserPreferencesRepository.createForTesting(prefsFile))
    }

    @After
    fun tearDown() {
        db.close()
        prefsFile.delete()
    }

    private fun bank() = Sti2026PyqBank.parse(
        context.assets.open(Sti2026PyqBank.ASSET_PATH).bufferedReader().use { it.readText() }
    )

    @Test
    fun assetIsCompleteAndSurvivesTheBundledSeedPurge() {
        val bank = bank()
        assertEquals("STI", bank.exam)
        assertEquals(2026, bank.examYear)
        assertEquals("STI ADV 27/2025-26", bank.source)
        // Q1–Q200 with no gap: the source file carried 189 of them and the user supplied
        // the eleven (Q50–Q60) that the file had pasted from the 2024 paper instead.
        assertEquals(200, bank.questions.size)
        // Q18 and Q136 genuinely share the generic stem "નીચેનામાંથી કયું વિધાન ખોટું છે?"
        // and differ only in their options, so uniqueness is judged the way the loader
        // judges it — on question text together with the first two options.
        assertEquals(200, bank.questions.map { it.question to it.optionA to it.optionB }.toSet().size)

        val known = bank.microthemes.map { it.subject to it.name }.toSet()
        assertTrue(bank.questions.all { (it.subject to it.microtheme) in known })
        assertTrue(bank.questions.all { q -> bank.subjects.any { it.englishAlias == q.subject } })
        // Every microtheme carries an English alias, like the STI 2024 bank, so the
        // in-app English search keeps working for the new paper too.
        assertTrue(bank.microthemes.all { it.englishAlias.isNotBlank() })

        // Answers: 189 from the uploaded file, 11 from the grey-highlighted options of
        // the user's own scan. Nothing was invented, so every answer is a real letter.
        assertTrue(bank.questions.all { it.answer in setOf("A", "B", "C", "D") })
        assertEquals(200, bank.questions.count { it.answer.isNotEmpty() })

        // Two answers are kept as supplied but flagged: Q50 (the scanned answer looks
        // inconsistent with its own statements) and Q76 (keyed "A, B", and this app
        // grades against a single letter).
        assertEquals(2, bank.questions.count { it.needsReview })
        val flagged = bank.questions.filter { it.needsReview }
        assertEquals(setOf(19, 29), flagged.map { it.page }.toSet())
        assertTrue(flagged.all { it.explanation.startsWith("\u26a0") })

        // The ten answers that came from the user's scan each say so.
        assertEquals(10, bank.questions.count { it.explanation.startsWith("\u2139") })

        // Q76 must not be stored as "A, B" — grading is an exact single-letter match.
        // Four questions sit on page 29 (Q76–Q79), so it is found by its note, not its page.
        val q76 = bank.questions.first { it.explanation.contains("A, B") }
        assertEquals("A", q76.answer)
        assertTrue(q76.needsReview)

        // Every statement stem was re-flowed into separate paragraphs, and no stem is
        // left with "1. … 2. …" crammed onto one line.
        val withStatements = bank.questions.filter { it.question.contains("\n") }
        assertEquals(123, withStatements.size)
        assertTrue(withStatements.all { it.question.contains("\n\n1. ") })
        val jammed = Regex("(?<!\\d)1\\. .+? 2\\. ")
        assertTrue(bank.questions.none { jammed.containsMatchIn(it.question) })

        val hashes = bank.questions.map { repository.computeQuestionHash(it.question, it.optionA, it.optionB) }
        assertEquals(200, hashes.toSet().size)
        assertTrue(hashes.none { it in BundledSeedHashes.ALL })
    }

    @Test
    fun addsEveryQuestionOnceUnderStiWithItsSubjectAndMicrotheme() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureSti2026PyqBank()

        val rows = repository.getAllPyqQuestionsSync()
        assertEquals(200, rows.size)
        assertTrue(rows.all { it.examName == "STI" && it.examYear == 2026 })
        assertTrue(rows.all { it.subjectId != null && it.examId != null })
        assertTrue(rows.all { it.topicName.isNotBlank() })
        assertTrue(rows.all { it.sourcePdfName.isBlank() && it.paper == "STI Prelims • STI ADV 27/2025-26" && it.originalLanguage == "GU" })
        assertEquals(2, rows.count { it.needsReview && it.verificationStatus == "NEEDS_REVIEW" })

        // Subjects and microthemes resolve against the existing catalog instead of
        // duplicating it: one row per subject alias, one row per microtheme.
        val subjects = repository.subjectsFlow.first()
        assertEquals(1, subjects.count { it.englishAlias == "Polity" })
        assertEquals(1, subjects.count { it.englishAlias == "Economics" })
        val microthemes = repository.microthemesFlow.first()
        assertEquals(microthemes.size, microthemes.map { it.subjectId to it.name }.toSet().size)

        val bank = bank()
        val links = repository.questionMicrothemeLinksFlow.first()
        assertEquals(200, links.size)
        val microById = microthemes.associateBy { it.id }
        // Keyed the way the loader dedupes: Q18 and Q136 share their stem text.
        fun dedupeKey(question: String, a: String, b: String) =
            listOf(question, a, b).joinToString("|").filterNot { it.isWhitespace() }.lowercase()
        val byKey = rows.associateBy { dedupeKey(it.questionText, it.optionA, it.optionB) }
        assertEquals(200, byKey.size)
        bank.questions.forEach { q ->
            val row = byKey.getValue(dedupeKey(q.question, q.optionA, q.optionB))
            val linked = links.first { it.questionId == row.id }
            assertEquals(q.microtheme, microById.getValue(linked.microthemeId).name)
            assertEquals(q.subject, microById.getValue(linked.microthemeId).subjectId
                .let { id -> subjects.first { it.id == id }.englishAlias })
        }
    }

    @Test
    fun isIdempotentAndDoesNotRestoreDeletions() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureSti2026PyqBank()
        repository.ensureSti2026PyqBank()
        assertEquals(200, repository.getAllPyqQuestionsSync().size)

        repository.deleteAllPyqs()
        repository.ensureSti2026PyqBank()
        assertEquals(0, repository.getAllPyqQuestionsSync().size)
    }

    @Test
    fun sharesTheCatalogWithTheEarlierPapersWithoutDuplicatingSubjectsOrMicrothemes() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureDysoPyqBank()
        repository.ensureStiPyqBank()
        repository.ensureSti2026PyqBank()

        // The three papers share the STI exam row and one row per subject alias,
        // including "Ancient and Medieval History", which is not a bundled subject.
        val subjects = repository.subjectsFlow.first()
        assertEquals(1, subjects.count { it.englishAlias == "Ancient and Medieval History" })
        assertEquals(subjects.size, subjects.map { it.name }.toSet().size)

        val microthemes = repository.microthemesFlow.first()
        assertEquals(microthemes.size, microthemes.map { it.id }.toSet().size)
        assertEquals(
            microthemes.size,
            microthemes.map { it.subjectId to it.name }.toSet().size
        )
        // 200 (DY.SO. 2025) + 200 (STI 2024) + 200 (STI 2026)
        assertEquals(600, repository.getAllPyqQuestionsSync().size)
        // Both STI papers hang off the SAME exam row rather than creating a second one.
        val stiRows = repository.getAllPyqQuestionsSync().filter { it.examName == "STI" }
        assertEquals(400, stiRows.size)
        assertEquals(1, stiRows.map { it.examId }.toSet().size)
    }
}
