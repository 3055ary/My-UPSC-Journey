package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.seed.RetiredUpscSubjectBank
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

/**
 * The user (2026-12-27) asked for the app to carry **no** subjects and microthemes at all, for
 * the retired bundled UPSC subject-wise bank (2008–2026) to be deleted, and for every other
 * paper's questions to stay — with their subject and microtheme erased, nothing else touched.
 *
 * This is the destructive path, so it is pinned here: what is deleted (the retired bank's rows,
 * every subject, every microtheme, every link, every written topic name) and what survives
 * (question text, options, answer, explanation, paper, સોર્સ, and the CSAT / other papers).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyllabusResetTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var repository: AppRepository
    private lateinit var testPrefsFile: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testPrefsFile = File(context.cacheDir, "syllabus_reset_${UUID.randomUUID()}.preferences_pb")
        prefs = UserPreferencesRepository.createForTesting(testPrefsFile)
        repository = AppRepository(context, db, prefs)
        runBlocking {
            repository.ensureInitialSeedData()
            assertTrue(
                "the seeded catalog is the starting point of the test",
                repository.subjectsFlow.first().isNotEmpty()
            )
        }
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    private fun retiredHash(): String {
        val raw = context.assets.open(RetiredUpscSubjectBank.ASSET_PATH)
            .bufferedReader().use { it.readText() }
        return RetiredUpscSubjectBank.parse(raw).first()
    }

    @Test
    fun removesEverySubjectAndMicrothemeAndTheRetiredUpscBankQuestions() = runBlocking {
        val subject = repository.subjectsFlow.first().first()
        val microthemes = repository.microthemesFlow.first().filter { it.subjectId == subject.id }
        assertTrue("the seed should give this subject microthemes", microthemes.isNotEmpty())

        // 1) A question the removed UPSC subject-wise bank had inserted (matched by its hash).
        val bankQuestionId = db.pyqDao().insertQuestionIgnore(
            PyqQuestionEntity(
                questionText = "જૂની UPSC બેંકનો પ્રશ્ન",
                optionA = "A", optionB = "B", optionC = "C", optionD = "D", correctOption = "A",
                examYear = 2015,
                examName = "UPSC", examCategory = "UPSC",
                paper = "UPSC Prelims 2015",
                subjectId = subject.id,
                topicName = microthemes.first().name,
                contentHash = retiredHash()
            )
        )
        db.pyqDao().insertQuestionMicrothemeLink(
            QuestionMicrothemeCrossRef(bankQuestionId, microthemes.first().id)
        )

        // 2) A question from another paper (the CSAT bank / any paper the user keeps): must
        //    survive with its content intact and lose only subject + microtheme.
        val keptId = db.pyqDao().insertQuestionIgnore(
            PyqQuestionEntity(
                questionText = "રહેવાનો પ્રશ્ન",
                optionA = "1", optionB = "2", optionC = "3", optionD = "4", correctOption = "C",
                explanation = "સમજૂતી રહેવી જોઈએ",
                examYear = 2021,
                examName = "UPSC", examCategory = "UPSC",
                paper = "UPSC CSAT 2021",
                sourceBook = "NCERT ભૂગોળ",
                subjectId = subject.id,
                topicName = microthemes.last().name,
                contentHash = "0123456789abcdef01234567"
            )
        )
        db.pyqDao().insertQuestionMicrothemeLink(
            QuestionMicrothemeCrossRef(keptId, microthemes.last().id)
        )

        assertTrue("the cleanup must run on the first call", repository.applySyllabusResetIfNeeded())
        assertFalse("and never run again on this install", repository.applySyllabusResetIfNeeded())

        // Nothing syllabus-shaped survives — in either stage. The Prelims-only read used to
        // leave the Mains copies (ids >= MAINS_SYLLABUS_ID_BASE) behind.
        assertTrue(repository.subjectsFlow.first().isEmpty())
        assertTrue(repository.microthemesFlow.first().isEmpty())
        assertTrue(repository.mainsSubjectsFlow.first().isEmpty())
        assertTrue(repository.mainsMicrothemesFlow.first().isEmpty())
        assertTrue(db.pyqDao().getAllQuestionMicrothemeLinksSync().isEmpty())

        // The retired bank's question is gone; the other one is not.
        val remaining = repository.getAllPyqQuestionsSync()
        assertEquals(listOf(keptId), remaining.map { it.id })

        // What survives on the kept question, and what is erased.
        val kept = remaining.single()
        assertEquals("રહેવાનો પ્રશ્ન", kept.questionText)
        assertEquals("1", kept.optionA)
        assertEquals("C", kept.correctOption)
        assertEquals("સમજૂતી રહેવી જોઈએ", kept.explanation)
        assertEquals("UPSC CSAT 2021", kept.paper)
        assertEquals("NCERT ભૂગોળ", kept.sourceBook)
        assertEquals(2021, kept.examYear)
        assertNull("the subject is erased", kept.subjectId)
        assertEquals("the written microtheme name is erased", "", kept.topicName)

        // Later startups must not bring the catalog back (the bundled backfills are retired).
        repository.ensureInitialSeedData()
        assertTrue(
            "a relaunch must not re-seed the bundled subjects",
            repository.subjectsFlow.first().isEmpty()
        )
        assertTrue(repository.microthemesFlow.first().isEmpty())
    }

    @Test
    fun doesNotTouchQuestionsWithoutASubjectAndKeepsTheirTopicText() = runBlocking {
        // A question that never had a subject must be left exactly as it is — the cleanup is not
        // a question sweep, it only clears references that pointed at the deleted catalog.
        val id = db.pyqDao().insertQuestionIgnore(
            PyqQuestionEntity(
                questionText = "સ્વતંત્ર પ્રશ્ન",
                optionA = "A", optionB = "B", optionC = "C", optionD = "D", correctOption = "D",
                examYear = 2019,
                examName = "GPSC", examCategory = "GPSC",
                paper = "GPSC Prelims • GPSC 05-2026",
                subjectId = null,
                topicName = "",
                contentHash = "fedcba9876543210fedcba98"
            )
        )

        repository.applySyllabusResetIfNeeded()

        val kept = repository.getAllPyqQuestionsSync().single { it.id == id }
        assertEquals("સ્વતંત્ર પ્રશ્ન", kept.questionText)
        assertEquals("GPSC Prelims • GPSC 05-2026", kept.paper)
        assertNull(kept.subjectId)
        assertEquals("", kept.topicName)
    }
}
