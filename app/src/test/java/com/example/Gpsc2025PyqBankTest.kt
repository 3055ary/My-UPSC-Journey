package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.seed.BundledSeedHashes
import com.example.data.seed.Gpsc2025PyqBank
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
class Gpsc2025PyqBankTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: UpscDatabase
    private lateinit var prefsFile: File
    private lateinit var repository: AppRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java).allowMainThreadQueries().build()
        prefsFile = File(context.cacheDir, "gpsc2025_${System.nanoTime()}.preferences_pb")
        repository = AppRepository(context, db, UserPreferencesRepository.createForTesting(prefsFile))
    }

    @After
    fun tearDown() {
        db.close()
        prefsFile.delete()
    }

    private fun bank() = Gpsc2025PyqBank.parse(
        context.assets.open(Gpsc2025PyqBank.ASSET_PATH).bufferedReader().use { it.readText() }
    )

    /** The loader dedupes on question text plus the first two options. */
    private fun dedupeKey(question: String, a: String, b: String) =
        listOf(question, a, b).joinToString("|").filterNot { it.isWhitespace() }.lowercase()

    @Test
    fun assetIsCompleteAndSurvivesTheBundledSeedPurge() {
        val bank = bank()
        assertEquals("GPSC", bank.exam)
        assertEquals(2025, bank.examYear)
        // The 2025 paper carries its own Advt number; the 2026 paper says "GPSC 05-2026".
        // The two strings must never collapse into one, or the years would get mixed up.
        assertEquals("GPSC 240/2024-25", bank.source)
        assertTrue(bank.source != Gpsc2026PyqBank.parse(
            context.assets.open(Gpsc2026PyqBank.ASSET_PATH).bufferedReader().use { it.readText() }
        ).source)
        assertEquals(200, bank.questions.size)
        // Q1–Q200 complete, no gaps and no repeats of the loader's dedupe key.
        assertEquals(200, bank.questions.map { dedupeKey(it.question, it.optionA, it.optionB) }.toSet().size)

        val known = bank.microthemes.map { it.subject to it.name }.toSet()
        assertTrue(bank.questions.all { (it.subject to it.microtheme) in known })
        assertTrue(bank.questions.all { q -> bank.subjects.any { it.englishAlias == q.subject } })
        assertTrue(bank.microthemes.all { it.englishAlias.isNotBlank() })
        assertTrue(bank.subjects.all { it.name.isNotBlank() })

        // Answers come from the Commission's own Series-M final key: 183 questions carry a
        // real letter, the 17 the key cancelled are stored unanswered, and the 4 the key
        // accepts two options for keep the first letter with a note naming both.
        assertEquals(183, bank.questions.count { it.answer in setOf("A", "B", "C", "D") })
        assertEquals(17, bank.questions.count { it.answer.isEmpty() })
        assertEquals(21, bank.questions.count { it.needsReview })
        assertTrue(bank.questions.filter { it.answer.isEmpty() }.all {
            it.needsReview && it.explanation.contains("રદ (CANCELLED)")
        })
        val dual = bank.questions.filter { it.explanation.contains("સત્તાવાર રીતે સ્વીકાર્ય") }
        assertEquals(4, dual.size)
        assertTrue(dual.all { it.needsReview && it.answer in setOf("A", "B", "C", "D") })

        // Statement questions are re-flowed one statement per paragraph; no stem is left
        // with "1. … 2. …" crammed onto a single line, and every question has four options.
        val withStatements = bank.questions.filter { it.question.contains("\n") }
        assertTrue(withStatements.isNotEmpty())
        assertTrue(withStatements.all { it.question.contains("\n\n") })
        assertTrue(withStatements.any { it.question.contains("\n\n1. ") || it.question.contains("\n\n(i) ") })
        val jammed = Regex("(?<!\\d)1\\. .+? 2\\. ")
        assertTrue(bank.questions.none { jammed.containsMatchIn(it.question) })
        assertTrue(bank.questions.all {
            it.question.isNotBlank() && it.optionA.isNotBlank() && it.optionB.isNotBlank() &&
                it.optionC.isNotBlank() && it.optionD.isNotBlank()
        })
        // Statements, questions and options must not leak into one another.
        assertTrue(bank.questions.none { Regex("\\(A\\)").containsMatchIn(it.question) })

        val hashes = bank.questions.map { repository.computeQuestionHash(it.question, it.optionA, it.optionB) }
        assertEquals(200, hashes.toSet().size)
        assertTrue(hashes.none { it in BundledSeedHashes.ALL })
    }

    @Test
    fun addsEveryQuestionOnceUnderGpsc2025WithItsSubjectAndMicrotheme() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureGpsc2025PyqBank()

        val rows = repository.getAllPyqQuestionsSync()
        assertEquals(200, rows.size)
        assertTrue(rows.all { it.examName == "GPSC" && it.examYear == 2025 })
        assertTrue(rows.all { it.subjectId != null && it.examId != null })
        assertTrue(rows.all { it.topicName.isNotBlank() })
        assertTrue(rows.all { it.sourcePdfName.isBlank() && it.paper == "GPSC Prelims • GPSC 240/2024-25" && it.originalLanguage == "GU" })
        assertEquals(21, rows.count { it.needsReview && it.verificationStatus == "NEEDS_REVIEW" })
        assertEquals(17, rows.count { it.correctOption.isEmpty() })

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
        repository.ensureGpsc2025PyqBank()
        repository.ensureGpsc2025PyqBank()
        assertEquals(200, repository.getAllPyqQuestionsSync().size)

        repository.deleteAllPyqs()
        repository.ensureGpsc2025PyqBank()
        assertEquals(0, repository.getAllPyqQuestionsSync().size)
    }

    @Test
    fun neverMixesTheGpsc2025PaperWithGpsc2026OrTheEarlierPapers() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureDysoPyqBank()
        repository.ensureStiPyqBank()
        repository.ensureSti2026PyqBank()
        repository.ensureGpsc2026PyqBank()
        repository.ensureGpsc2025PyqBank()

        // 200 (DY.SO. 2025) + 200 (STI 2024) + 200 (STI 2026) + 200 (GPSC 2026) + 200 (GPSC 2025)
        val rows = repository.getAllPyqQuestionsSync()
        assertEquals(1000, rows.size)

        val gpsc2025 = rows.filter { it.paper == "GPSC Prelims • GPSC 240/2024-25" }
        assertEquals(200, gpsc2025.size)
        assertTrue(gpsc2025.all { it.examName == "GPSC" && it.examYear == 2025 })

        // THE point of this test: the two GPSC years share the one "GPSC" exam row — the
        // app keys an exam by name, exactly as STI 2024 and STI 2026 share theirs — but
        // they never bleed into each other. Exactly 200 questions each, each with its own
        // examYear and its own paper name, never one pool of 400.
        val gpsc = rows.filter { it.examName == "GPSC" }
        assertEquals(400, gpsc.size)
        val y2025 = gpsc.filter { it.examYear == 2025 }
        val y2026 = gpsc.filter { it.examYear == 2026 }
        assertEquals(200, y2025.size)
        assertEquals(200, y2026.size)
        assertTrue(y2025.all { it.paper == "GPSC Prelims • GPSC 240/2024-25" && it.sourcePdfName.isBlank() })
        assertTrue(y2026.all { it.paper == "GPSC Prelims • GPSC 05-2026" && it.sourcePdfName.isBlank() })
        assertTrue(gpsc.none { it.examYear != 2025 && it.examYear != 2026 })
        assertEquals(1, gpsc.map { it.examId }.toSet().size)
        assertEquals(2, gpsc.map { it.examYear }.toSet().size)
        assertEquals(2, gpsc.map { it.paper }.toSet().size)

        // No question of either GPSC year shares a dedupe key with the other year,
        // nor with STI or DY.SO.
        val k2025 = y2025.map { dedupeKey(it.questionText, it.optionA, it.optionB) }.toSet()
        val k2026 = y2026.map { dedupeKey(it.questionText, it.optionA, it.optionB) }.toSet()
        assertEquals(200, k2025.size)
        assertEquals(200, k2026.size)
        assertTrue("2025 and 2026 must not share a single question", k2025.intersect(k2026).isEmpty())
        val rest = rows.filter { it.examName != "GPSC" }
        assertEquals(600, rest.size)
        val kRest = rest.map { dedupeKey(it.questionText, it.optionA, it.optionB) }.toSet()
        assertTrue(k2025.intersect(kRest).isEmpty())
        assertTrue(y2025.none { it.paper.contains("GPSC 05-2026") })
        assertTrue(rest.none { it.paper.contains("GPSC 05-2026") || it.paper.contains("GPSC 240/2024-25") })

        // The catalog is shared, never duplicated.
        val subjects = repository.subjectsFlow.first()
        assertEquals(subjects.size, subjects.map { it.name }.toSet().size)
        assertEquals(1, subjects.count { it.englishAlias == "Ancient and Medieval History" })
        val microthemes = repository.microthemesFlow.first()
        assertEquals(microthemes.size, microthemes.map { it.subjectId to it.name }.toSet().size)
    }
}
