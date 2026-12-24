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
        // The supplied text file carried Q1–Q200 except 127–129, which the source omitted.
        // Those three were recovered from the user's photo of the printed page, so the
        // paper is now complete: 200 questions, numbered 1–200 with no gap.
        assertEquals(200, bank.questions.size)

        val known = bank.microthemes.map { it.subject to it.name }.toSet()
        assertTrue(bank.questions.all { (it.subject to it.microtheme) in known })
        assertTrue(bank.questions.all { q -> bank.subjects.any { it.englishAlias == q.subject } })

        // Answers come from GPSC's official final key (Series M, 24-02-2025). Six of the
        // questions in this paper are cancelled in that key: they are kept, unanswered,
        // flagged for review — never given an invented answer.
        assertEquals(6, bank.questions.count { it.answer.isEmpty() })
        assertTrue(bank.questions.filter { it.answer.isEmpty() }.all { it.needsReview })
        assertTrue(bank.questions.all { it.answer in setOf("A", "B", "C", "D", "") })
        assertEquals(18, bank.questions.count { it.needsReview })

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

        // Q127, Q128 and Q129 were missing from the supplied text file and were recovered
        // from a photo of the printed page. Their answers are the official key's: 127 is C,
        // 128 is B, and 129 is keyed "A&B", which this app stores as A with a note saying
        // B is accepted too — the same handling as Q135 above.
        val q127 = byText.getValue("માજુલી ટાપુ વિશે શું સાચું છે?")
        assertEquals("C", q127.answer)
        assertEquals("તે આસામમાં આવેલું છે અને વિશ્વનો સૌથી મોટો નથી ટાપુ છે.", q127.optionC)
        assertEquals("Geography", q127.subject)
        val q128 = byText.getValue(
            "ગુજરાતમાં ISRO, PRL, ATIRA અને IIM-A ની સ્થાપના કરવામાં મહત્વની ભૂમિકા કોણે ભજવી હતી?"
        )
        assertEquals("B", q128.answer)
        assertEquals("વિક્રમ સારાભાઈ", q128.optionB)
        // The photo's left edge clipped the stem's opening word, so the question is kept
        // flagged for review rather than completed with a guess.
        assertTrue(q128.needsReview)
        assertTrue(q128.explanation.contains("ફોટોમાં"))
        assertEquals("સરદાર પટેલ", q128.optionC)
        assertEquals("જીવરાજ મહેતા, ગુજરાતના પ્રથમ મુખ્યમંત્રી", q128.optionD)
        val q129 = byText.getValue("‘સ્મૃતિવન’ વિશે શું સાચું છે?")
        assertEquals("A", q129.answer)
        assertTrue(q129.needsReview)
        assertTrue(q129.explanation.contains("A અને B બંને"))
        assertTrue(q129.explanation.contains("A&B"))
        assertEquals("Current Affairs", q129.subject)
        // The printed page reads "મિયાવાકી જંગલ" (Smritivan in Bhuj holds the world's largest
        // Miyawaki forest), so that is what option A says — the earlier "વિયાવાકી" was a
        // mis-transcription from the photo and must not come back.
        assertEquals("તે વિશ્વ સૌથી મોટી મિયાવાકી જંગલ ધરાવે છે.", q129.optionA)
        assertTrue(bank.questions.none { q ->
            listOf(q.question, q.optionA, q.optionB, q.optionC, q.optionD).any { it.contains("વિયાવાકી") }
        })
        // The three recovered questions sit exactly where the paper prints them: after
        // Q126 and immediately before Q130.
        val order = bank.questions.map { it.question }
        assertEquals(
            listOf(
                "માજુલી ટાપુ વિશે શું સાચું છે?",
                "ગુજરાતમાં ISRO, PRL, ATIRA અને IIM-A ની સ્થાપના કરવામાં મહત્વની ભૂમિકા કોણે ભજવી હતી?",
                "‘સ્મૃતિવન’ વિશે શું સાચું છે?",
                "ગુજરાતમાં ધાર્મિક પરંપરા મુજબ સ્ત્રીની પ્રથમ ગર્ભાવસ્થા પછી કયા દેવી/દેવતાનું આશ્રાન કરવામાં આવે છે?"
            ),
            order.subList(126, 130)
        )
        // All three are printed on the same page of the source PDF as Q130 and Q131.
        assertEquals(listOf(29, 29, 29, 29), bank.questions.subList(126, 130).map { it.page })

        // Every bundled-statement stem was split into separate paragraphs: no question
        // still carries "1. … 2. …" crammed into a single line.
        val withStatements = bank.questions.filter { it.question.contains("\n") }
        assertEquals(93, withStatements.size)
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
        repository.ensureStiPyqBank()

        val rows = repository.getAllPyqQuestionsSync()
        assertEquals(200, rows.size)
        assertTrue(rows.all { it.examName == "STI" && it.examYear == 2024 })
        assertTrue(rows.all { it.subjectId != null && it.examId != null })
        assertTrue(rows.all { it.topicName.isNotBlank() })
        assertTrue(rows.all { it.sourcePdfName.isBlank() && it.paper == "STI Prelims • STI ADV 28/2024-25" && it.originalLanguage == "GU" })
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
        assertEquals(200, links.size)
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
        assertEquals(200, repository.getAllPyqQuestionsSync().size)

        repository.deleteAllPyqs()
        repository.ensureStiPyqBank()
        assertEquals(0, repository.getAllPyqQuestionsSync().size)
    }

    @Test
    fun repairsTheQ129MisprintInPlaceInsteadOfDuplicatingTheQuestion() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureStiPyqBank()
        assertEquals(200, repository.getAllPyqQuestionsSync().size)

        // Put the device back in the state v1.0.140 left it in: Q129 stored with the
        // mis-transcribed option (A), and the bank version behind the current one.
        val stem = "‘સ્મૃતિવન’ વિશે શું સાચું છે?"
        val misprint = "તે વિશ્વ સૌથી મોટી વિયાવાકી જંગલ ધરાવે છે."
        val printed = "તે વિશ્વ સૌથી મોટી મિયાવાકી જંગલ ધરાવે છે."
        val stored = repository.getAllPyqQuestionsSync().first { it.questionText == stem }
        db.pyqDao().updateQuestion(stored.copy(optionA = misprint, contentHash = "stale-hash"))
        assertEquals(misprint, repository.getAllPyqQuestionsSync().first { it.questionText == stem }.optionA)
        repository.preferencesRepository.updateStiBankVersion(2)

        repository.ensureStiPyqBank()

        // Corrected, still exactly one row for that question, and the paper still 200.
        val rows = repository.getAllPyqQuestionsSync()
        assertEquals(200, rows.size)
        assertEquals(1, rows.count { it.questionText == stem })
        val repaired = rows.first { it.questionText == stem }
        assertEquals(printed, repaired.optionA)
        assertEquals("A", repaired.correctOption)
        assertTrue(repaired.needsReview)
        // The content hash follows the corrected text, so dedupe and the bundled-seed
        // purge both keep working on this row.
        assertEquals(
            repository.computeQuestionHash(stem, printed, repaired.optionB),
            repaired.contentHash
        )
        assertEquals(200, rows.map { it.contentHash }.toSet().size)

        // Running it again changes nothing.
        repository.ensureStiPyqBank()
        assertEquals(200, repository.getAllPyqQuestionsSync().size)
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
        assertEquals(400, repository.getAllPyqQuestionsSync().size)
    }
}
