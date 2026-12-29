package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.MAINS_SYLLABUS_ID_BASE
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.SubjectEntity
import com.example.data.db.TopicEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
 * પ્રિલિમ્સ / મેઇન્સ isolation — the user's own rule: adding, editing or deleting
 * inside one stage (the પ્રિલિમ્સ / મેઇન્સ pills) must never change the other stage's
 * subjects, topics, microthemes or questions.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StageIsolationTest {

    private lateinit var context: Context
    private lateinit var db: com.example.data.db.UpscDatabase
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var repository: AppRepository
    private lateinit var testPrefsFile: File

    private val subjectId = 101L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, com.example.data.db.UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testPrefsFile = File(context.cacheDir, "stage_isolation_${UUID.randomUUID()}.preferences_pb")
        prefs = UserPreferencesRepository.createForTesting(testPrefsFile)
        repository = AppRepository(context, db, prefs)
        runBlocking { repository.ensureSubjectCatalogSeeded() }
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    @Test
    fun aNewPrelimsSubjectStaysPrelimsOnly() = runBlocking {
        val id = repository.addOrUpdateSubject(
            SubjectEntity(id = 0L, name = "Prelims Only", gujaratiName = "પ્રિલિમ્સ વિષય", paperTag = "GS", colorHex = "#FFFFFF", sortOrder = 0)
        )
        assertTrue(id in 1 until MAINS_SYLLABUS_ID_BASE)
        assertNotNull(repository.subjectsFlow.first().firstOrNull { it.id == id })
        assertTrue(
            "no Mains copy of a user-added subject",
            repository.mainsSubjectsFlow.first().none { it.name == "Prelims Only" }
        )
    }

    @Test
    fun aNewMainsSubjectStaysMainsOnly() = runBlocking {
        val prelimsCount = repository.subjectsFlow.first().size
        val id = repository.addOrUpdateSubject(
            SubjectEntity(id = 0L, name = "Mains Only", gujaratiName = "મેઇન્સ વિષય", paperTag = "GS", colorHex = "#FFFFFF", sortOrder = 0),
            mainsTarget = true
        )
        assertTrue(id >= MAINS_SYLLABUS_ID_BASE)
        assertNotNull(repository.mainsSubjectsFlow.first().firstOrNull { it.id == id })
        assertEquals(
            "Prelims untouched by a Mains add",
            prelimsCount,
            repository.subjectsFlow.first().size
        )
    }

    @Test
    fun deletingAPrelimsSubjectKeepsItsMainsTwinAndItsData() = runBlocking {
        val subject = repository.subjectsFlow.first().first { it.id == subjectId }
        val mainsSubjectId = subjectId + MAINS_SYLLABUS_ID_BASE
        assertTrue("the Mains twin exists from the catalog seed", db.syllabusDao().getSubjectById(mainsSubjectId) != null)

        // Mains-side content that must survive the Prelims delete.
        val mainsMicroId = repository.addCustomMicrotheme(mainsSubjectId, "મેઇન્સ થીમ")
        val mainsTopicId = repository.addOrUpdateTopic(TopicEntity(id = 0L, subjectId = mainsSubjectId, name = "મેઇન્સ ટોપિક", sortOrder = 0))

        repository.deleteSubject(subject)

        assertNull("the Prelims subject is gone", db.syllabusDao().getSubjectById(subjectId))
        assertNotNull("the Mains twin survives", db.syllabusDao().getSubjectById(mainsSubjectId))
        assertEquals(
            "Mains microthemes survive",
            "મેઇન્સ થીમ",
            db.syllabusDao().getMicrothemeById(mainsMicroId)?.name
        )
        assertNotNull("Mains topics survive", db.syllabusDao().getTopicById(mainsTopicId))
    }

    @Test
    fun deletingAMainsSubjectKeepsPrelimsData() = runBlocking {
        val mainsSubjectId = subjectId + MAINS_SYLLABUS_ID_BASE
        val mainsSubject = db.syllabusDao().getSubjectById(mainsSubjectId) ?: return@runBlocking

        val prelimsMicroId = repository.addCustomMicrotheme(subjectId, "પ્રિલિમ્સ થીમ")

        repository.deleteSubject(mainsSubject)

        assertNull("the Mains subject is gone", db.syllabusDao().getSubjectById(mainsSubjectId))
        assertNotNull("the Prelims subject survives", db.syllabusDao().getSubjectById(subjectId))
        assertEquals(
            "Prelims microthemes survive",
            "પ્રિલિમ્સ થીમ",
            db.syllabusDao().getMicrothemeById(prelimsMicroId)?.name
        )
    }

    @Test
    fun aMainsImportCreatesOnlyTheMissingMainsRowsItNeeds() = runBlocking {
        // A user-added Prelims microtheme with no Mains copy.
        val prelimsMicroId = repository.addCustomMicrotheme(subjectId, "યુઝર થીમ")
        val mainsMicroId = prelimsMicroId + MAINS_SYLLABUS_ID_BASE
        assertTrue(db.syllabusDao().getMicrothemeById(mainsMicroId) == null)
        val mainsMicrosBefore = repository.mainsMicrothemesFlow.first().size

        val question = PyqQuestionEntity(
            questionText = "મેઇન્સ પ્રશ્ન?",
            optionA = "", optionB = "", optionC = "", optionD = "",
            contentHash = "mains_isolation_hash",
            subjectId = subjectId + MAINS_SYLLABUS_ID_BASE,
            stage = "MAINS"
        )
        val report = repository.importValidatedPyqs(
            questionsWithMicrothemes = listOf(question to listOf(mainsMicroId)),
            sourcePdfName = "test.pdf",
            totalDetected = 1,
            requiringReview = 0,
            failedPagesCsv = ""
        )
        assertEquals(1, report.importedCount)

        // The import created exactly the missing Mains twin — nothing else moved.
        val twin = db.syllabusDao().getMicrothemeById(mainsMicroId)
        assertEquals("યુઝર થીમ", twin?.name)
        assertEquals(subjectId + MAINS_SYLLABUS_ID_BASE, twin?.subjectId)
        assertEquals(mainsMicrosBefore + 1, repository.mainsMicrothemesFlow.first().size)
        assertEquals(
            1,
            repository.questionMicrothemeLinksFlow.first().count { it.microthemeId == mainsMicroId }
        )
        // The Prelims side is untouched by the Mains import.
        assertEquals(
            "યુઝર થીમ",
            db.syllabusDao().getMicrothemeById(prelimsMicroId)?.name
        )
    }
}
