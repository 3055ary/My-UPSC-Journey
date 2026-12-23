package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.seed.BundledSeedHashes
import com.example.data.seed.StiPyqBank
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
class StiPyqBankTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: UpscDatabase
    private lateinit var prefsFile: File
    private lateinit var repository: AppRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java).allowMainThreadQueries().build()
        prefsFile = File(context.cacheDir, "sti_${System.nanoTime()}.preferences_pb")
        repository = AppRepository(context, db, UserPreferencesRepository.createForTesting(prefsFile))
    }

    @After
    fun tearDown() {
        db.close()
        prefsFile.delete()
    }

    private fun bank() = StiPyqBank.parse(
        context.assets.open(StiPyqBank.ASSET_PATH).bufferedReader().use { it.readText() }
    )

    @Test
    fun assetIsCompleteAndSurvivesTheBundledSeedPurge() {
        val bank = bank()
        assertEquals("STI", bank.exam)
        assertEquals(2024, bank.examYear)
        assertEquals("STI ADV 28/2024-25", bank.source)
        // The supplied file carries Q1–Q200 except 127–129, which the source omits.
        assertEquals(197, bank.questions.size)

        val known = bank.microthemes.map { it.subject to it.name }.toSet()
        assertTrue(bank.questions.all { (it.subject to it.microtheme) in known })
        assertTrue(bank.questions.all { q -> bank.subjects.any { it.englishAlias == q.subject } })

        // Answers come from GPSC's official final key (Series M, 24-02-2025). Six of the
        // questions in this paper are cancelled in that key: they are kept, unanswered,
        // flagged for review — never given an invented answer.
        assertEquals(6, bank.questions.count { it.answer.isEmpty() })
        assertTrue(bank.questions.filter { it.answer.isEmpty() }.all { it.needsReview })
        assertTrue(bank.questions.all { it.answer in setOf("A", "B", "C", "D", "") })
        assertEquals(16, bank.questions.count { it.needsReview })

        // 26 answers were corrected to the final key. Each one says so in its
        // explanation, and names the answer the supplied file had.
        val corrected = bank.questions.filter { it.explanation.startsWith("\u2139\ufe0f") }
        assertEquals(23, corrected.size)
        assertTrue(corrected.all { it.answer.isNotEmpty() && it.explanation.contains("ફાઇલમાં") })

        // Spot checks against the final key: Q3 was D in the file and is C in the key;
        // Q72 was B in the file but the key cancels it; Q135 is keyed "A&B", which this
        // app stores as A with a note saying B is accepted too.
        val byText = bank.questions.associateBy { it.question }
        val q3 = byText.getValue(
            "બે વ્યક્તિઓ A અને B એક જ સ્થળોથી અનુક્રમે સવારે 6:00 વાગે અને બપોરે 2:00 વાગે પ્રવાસ શરૂ કરે છે જો તેઓ એક જ દિશામાં અનુક્રમે 5 કિમી પ્રતિ કલાક અને 12 કિમી પ્રતિ કલાકની ઝડપે પ્રસ્થાન કરે તો એકબીજાને કેટલા વાગ્યે મળશે?"
        )
        assertEquals("C", q3.answer)
        val q72 = byText.getValue(
            "આજે પણ કૃષિ એ ભારતમાં રોજગારી આપતું સૌથી મોટું ક્ષેત્ર છે, 2020 માં કૃષિ અને સંલગ્ન પ્રવૃત્તિઓમાં સંકળાયેલી વસતીની ટકાવારી કેટલી હતી?"
        )
        assertEquals("", q72.answer)
        assertTrue(q72.needsReview)
        assertTrue(q72.explanation.contains("B"))
        val q135 = byText.getValue("યાત્રાધામ સબરીમાલા વિશે શું સાચું છે?")
        assertEquals("A", q135.answer)
        assertTrue(q135.needsReview)
        assertTrue(q135.explanation.contains("A અને B બંને"))

        // Every bundled-statement stem was split into separate paragraphs: no question
        // still carries "1. … 2. …" crammed into a single line.
        val withStatements = bank.questions.filter { it.question.contains("\n") }
        assertEquals(93, withStatements.size)
        assertTrue(withStatements.all { it.question.contains("\n\n1. ") })
        val jammed = Regex("(?<!\\d)1\\. .+? 2\\. ")
        assertTrue(bank.questions.none { jammed.containsMatchIn(it.question) })

        val hashes = bank.questions.map { repository.computeQuestionHash(it.question, it.optionA, it.optionB) }
        assertEquals(197, hashes.toSet().size)
        assertTrue(hashes.none { it in BundledSeedHashes.ALL })
    }

    @Test
    fun addsEveryQuestionOnceUnderStiWithItsSubjectAndMicrotheme() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureStiPyqBank()

        val rows = repository.getAllPyqQuestionsSync()
        assertEquals(197, rows.size)
        assertTrue(rows.all { it.examName == "STI" && it.examYear == 2024 })
        assertTrue(rows.all { it.subjectId != null && it.examId != null })
        assertTrue(rows.all { it.topicName.isNotBlank() })
        assertTrue(rows.all { it.sourcePdfName == "STI ADV 28/2024-25" && it.originalLanguage == "GU" })
        assertEquals(6, rows.count { it.correctOption.isBlank() && it.needsReview })

        // Subjects and microthemes resolve against the existing catalog instead of
        // duplicating it: the 14 bundled subjects stay 14.
        val subjects = repository.subjectsFlow.first()
        assertEquals(1, subjects.count { it.englishAlias == "Polity" })
        assertEquals(1, subjects.count { it.englishAlias == "Geography" })
        val microthemes = repository.microthemesFlow.first()
        assertEquals(microthemes.size, microthemes.map { it.id }.toSet().size)

        // Every question is linked to exactly its microtheme.
        val bank = bank()
        val links = repository.questionMicrothemeLinksFlow.first()
        assertEquals(197, links.size)
        val microById = microthemes.associateBy { it.id }
        val byText = rows.associateBy { it.questionText }
        bank.questions.forEach { q ->
            val row = byText.getValue(q.question)
            val linked = links.first { it.questionId == row.id }
            assertEquals(q.microtheme, microById.getValue(linked.microthemeId).name)
            assertEquals(q.subject, microById.getValue(linked.microthemeId).subjectId
                .let { id -> subjects.first { it.id == id }.englishAlias })
        }
    }

    @Test
    fun isIdempotentAndDoesNotRestoreDeletions() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureStiPyqBank()
        repository.ensureStiPyqBank()
        assertEquals(197, repository.getAllPyqQuestionsSync().size)

        repository.deleteAllPyqs()
        repository.ensureStiPyqBank()
        assertEquals(0, repository.getAllPyqQuestionsSync().size)
    }

    @Test
    fun sharesTheCatalogWithTheDysoPaperWithoutDuplicatingSubjectsOrMicrothemes() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureDysoPyqBank()
        repository.ensureStiPyqBank()

        // "Ancient and Medieval History" is not one of the 14 bundled subjects: the two
        // papers must share one row for it, not create a second one each.
        val subjects = repository.subjectsFlow.first()
        assertEquals(1, subjects.count { it.englishAlias == "Ancient and Medieval History" })
        assertEquals(subjects.size, subjects.map { it.name }.toSet().size)

        val microthemes = repository.microthemesFlow.first()
        assertEquals(microthemes.size, microthemes.map { it.id }.toSet().size)
        assertEquals(
            microthemes.size,
            microthemes.map { it.subjectId to it.name }.toSet().size
        )
        assertEquals(397, repository.getAllPyqQuestionsSync().size)
    }
}
