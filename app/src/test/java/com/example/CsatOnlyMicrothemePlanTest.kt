package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.MAINS_SYLLABUS_ID_BASE
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.seed.MicrothemeSeedData
import com.example.data.seed.SubjectCatalogSeed
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
 * The user's CSAT plan (2026-12-27):
 *
 * > "ફક્ત CSAT ની એપમાં રહેલા પ્રશ્નોને જે તે થીમ ની સુસંગત હોય તે પ્રમાણે ઉમેરી દો બાકી બધી
 * > માઈક્રોથીમ ને ડિલીટ કરી નાખો."
 *
 * — only the 52 CSAT themes stay (Prelims and Mains), the app's CSAT questions are filed under
 * the theme each one names, and every other microtheme goes. No question is ever lost or
 * resurrected by the pass.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CsatOnlyMicrothemePlanTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var prefsFile: File
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var repository: AppRepository

    /** ગણિત & રીજનીંગ (C-SAT): the 21st subject, Prelims row. */
    private val csatSubjectId = SubjectCatalogSeed.PRELIMS_FIRST_ID + 20L
    private val mainsCsatSubjectId = csatSubjectId + MAINS_SYLLABUS_ID_BASE

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsFile = File(context.cacheDir, "csat_plan_${UUID.randomUUID()}.preferences_pb")
        prefs = UserPreferencesRepository.createForTesting(prefsFile)
        repository = AppRepository(context, db, prefs)
    }

    @After
    fun tearDown() {
        db.close()
        prefsFile.delete()
    }

    private suspend fun prelimsMicrothemes() = repository.microthemesFlow.first()
    private suspend fun mainsMicrothemes() = repository.mainsMicrothemesFlow.first()

    @Test
    fun thePlanLeavesOnlyThe52CsatThemesInBothStages() = runBlocking {
        repository.ensureSubjectCatalogSeeded()
        // A microtheme of the old catalog, with a question filed under it.
        val strayId = repository.addCustomMicrotheme(SubjectCatalogSeed.PRELIMS_FIRST_ID, "જૂની માઇક્રોથીમ")
        assertTrue(strayId > 0L)
        val questionId = db.pyqDao().insertQuestionsIgnore(
            listOf(
                PyqQuestionEntity(
                    questionText = "જૂની માઇક્રોથીમનો પ્રશ્ન?",
                    optionA = "અ",
                    optionB = "બ",
                    optionC = "ક",
                    optionD = "ડ",
                    correctOption = "A",
                    contentHash = repository.computeQuestionHash("જૂની માઇક્રોથીમનો પ્રશ્ન?", "અ", "બ"),
                    topicName = "જૂની માઇક્રોથીમ"
                )
            )
        ).first()
        db.pyqDao().insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(questionId, strayId))

        assertTrue(repository.applyCsatOnlyMicrothemePlanIfNeeded())

        val prelims = prelimsMicrothemes().filter { it.subjectId == csatSubjectId }
        assertEquals("the 52 CSAT themes, no more", 52, prelims.size)
        assertEquals(
            MicrothemeSeedData.csatMicrothemes.map { it.name }.toSet(),
            prelims.map { it.name }.toSet()
        )
        val mains = mainsMicrothemes().filter { it.subjectId == mainsCsatSubjectId }
        assertEquals("the same 52 in the Mains copy", 52, mains.size)
        assertEquals(
            MicrothemeSeedData.csatMicrothemes.map { it.name }.toSet(),
            mains.map { it.name }.toSet()
        )

        assertEquals("nothing outside CSAT is left (Prelims)", 52, prelimsMicrothemes().size)
        assertEquals("nothing outside CSAT is left (Mains)", 52, mainsMicrothemes().size)
        assertTrue(
            "the old microtheme is gone from both stages",
            (prelimsMicrothemes() + mainsMicrothemes()).none { it.name == "જૂની માઇક્રોથીમ" }
        )

        // The question itself is never deleted — only its theme link goes with the theme.
        val question = repository.getAllQuestionsSync().first { it.id == questionId }
        assertEquals("જૂની માઇક્રોથીમનો પ્રશ્ન?", question.questionText)
        assertTrue(
            "the deleted theme must not keep a link",
            repository.questionMicrothemeLinksFlow.first().none { it.questionId == questionId }
        )
    }

    @Test
    fun everyCsatQuestionIsFiledUnderTheThemeItNames() = runBlocking {
        repository.ensureSubjectCatalogSeeded()
        repository.ensureUpscCsatPyqBank()
        val imported = repository.getAllQuestionsSync()
        assertEquals("the bundled bank, verbatim", 874, imported.size)

        // Exactly the state the one-time syllabus cleanup left on the user's device: the
        // questions are stored, but their subject, topic text and theme links are gone.
        db.pyqDao().deleteAllQuestionMicrothemeLinks()
        db.pyqDao().clearAllQuestionSubjectsAndTopics()

        assertTrue(repository.applyCsatOnlyMicrothemePlanIfNeeded())

        val keptIds = prelimsMicrothemes()
            .filter { it.subjectId == csatSubjectId }
            .map { it.id }
            .toSet()
        assertEquals(52, keptIds.size)

        val questions = repository.getAllQuestionsSync()
        assertEquals("no question was inserted or resurrected", 874, questions.size)
        questions.forEach { question ->
            assertEquals(
                "the CSAT subject is restored",
                csatSubjectId,
                question.subjectId ?: -1L
            )
            assertTrue("the written topic is restored", question.topicName.isNotBlank())
        }

        val links = repository.questionMicrothemeLinksFlow.first()
        val linkedQuestionIds = links.map { it.questionId }.toSet()
        assertEquals("every question of the bank is filed", 874, linkedQuestionIds.size)
        assertTrue(
            "every link points at one of the 52 CSAT themes",
            links.all { it.microthemeId in keptIds }
        )
    }

    @Test
    fun thePlanIsIdempotentAndRunsOnce() = runBlocking {
        repository.ensureSubjectCatalogSeeded()
        repository.ensureUpscCsatPyqBank()

        assertTrue(repository.applyCsatOnlyMicrothemePlanIfNeeded())
        val prelimsAfterFirst = prelimsMicrothemes().size
        val mainsAfterFirst = mainsMicrothemes().size
        val linksAfterFirst = repository.questionMicrothemeLinksFlow.first().size

        assertFalse("a second launch must not redo the plan", repository.applyCsatOnlyMicrothemePlanIfNeeded())
        assertEquals(prelimsAfterFirst, prelimsMicrothemes().size)
        assertEquals(mainsAfterFirst, mainsMicrothemes().size)
        assertEquals(linksAfterFirst, repository.questionMicrothemeLinksFlow.first().size)
        assertEquals(52, prelimsAfterFirst)
        assertEquals(52, mainsAfterFirst)
    }

    @Test
    fun aCsatThemeTheUserAlreadyMadeIsReusedInsteadOfDuplicated() = runBlocking {
        repository.ensureSubjectCatalogSeeded()
        val mine = repository.addCustomMicrotheme(csatSubjectId, "ટકાવારી (Percentage)")

        repository.applyCsatOnlyMicrothemePlanIfNeeded()

        val prelims = prelimsMicrothemes().filter { it.subjectId == csatSubjectId }
        assertEquals(52, prelims.size)
        assertNotNull("the user's own row survives the seed", prelims.firstOrNull { it.id == mine })
        assertEquals(
            "no second ટકાવારી theme",
            1,
            prelims.count { it.name.trim() == "ટકાવારી (Percentage)" }
        )
    }

    @Test
    fun aQuestionTheUserDeletedIsNeverResurrected() = runBlocking {
        repository.ensureSubjectCatalogSeeded()
        repository.ensureUpscCsatPyqBank()
        val victim = repository.getAllQuestionsSync().first()
        db.pyqDao().deleteQuestionsByContentHashes(listOf(victim.contentHash))
        val remaining = repository.getAllQuestionsSync().size
        assertEquals(873, remaining)

        repository.applyCsatOnlyMicrothemePlanIfNeeded()

        assertEquals("the deleted question stays deleted", 873, repository.getAllQuestionsSync().size)
    }
}
