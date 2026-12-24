package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.SubjectEntity
import com.example.data.db.SubtopicEntity
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

/**
 * Editing a microtheme (rename / change subject / move) or its subject must never
 * make its questions disappear.
 *
 * Root cause this pins down: `question_microtheme_links` declares
 * ON DELETE CASCADE on microthemeId, and Room's `@Insert(REPLACE)` upsert deletes
 * the old parent row first — so every edit through the old REPLACE path cascaded
 * the microtheme's links away, and a subject change also left the linked questions
 * under the old subject (invisible on every subject-scoped screen).
 * Edits now go through UPDATE-by-PK, and a subject change reassigns the linked
 * content's subject so the change applies across the whole app.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MicrothemeEditLinksTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var repository: AppRepository
    private lateinit var testPrefsFile: File

    private val oldSubjectId = 101L
    private val newSubjectId = 102L
    private val microthemeId = 2001L
    private val questionId = 3001L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testPrefsFile = File(context.cacheDir, "micro_edit_${UUID.randomUUID()}.preferences_pb")
        repository = AppRepository(context, db, UserPreferencesRepository.createForTesting(testPrefsFile))
        runBlocking {
            db.syllabusDao().upsertSubject(
                SubjectEntity(
                    id = oldSubjectId, name = "Old Subject", gujaratiName = "જૂનો વિષય",
                    paperTag = "General", colorHex = "#FF0000", sortOrder = 1
                )
            )
            db.syllabusDao().upsertSubject(
                SubjectEntity(
                    id = newSubjectId, name = "New Subject", gujaratiName = "નવો વિષય",
                    paperTag = "General", colorHex = "#00FF00", sortOrder = 2
                )
            )
            db.syllabusDao().upsertMicrotheme(
                MicrothemeEntity(
                    id = microthemeId, subjectId = oldSubjectId, srNo = 1,
                    name = "જૂનું નામ", historicalQuestionCount = 0
                )
            )
            db.pyqDao().insertQuestionsIgnore(
                listOf(
                    PyqQuestionEntity(
                        id = questionId,
                        questionText = "ચોંટાવેલોપ્રશ્ન",
                        optionA = "A", optionB = "B", optionC = "C", optionD = "D",
                        subjectId = oldSubjectId,
                        contentHash = "micro-edit-hash-1"
                    )
                )
            )
            db.pyqDao().insertQuestionMicrothemeLink(
                QuestionMicrothemeCrossRef(questionId, microthemeId)
            )
        }
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    private fun linkedQuestionIds(): Set<Long> = runBlocking {
        db.pyqDao().getLinksForMicrothemeSync(microthemeId).map { it.questionId }.toSet()
    }

    @Test
    fun renameKeepsLinkedQuestions() = runBlocking {
        repository.updateMicrotheme(
            db.syllabusDao().getMicrothemeById(microthemeId)!!.copy(name = "નવું નામ")
        )
        assertEquals("link must survive a rename", setOf(questionId), linkedQuestionIds())
        assertEquals("નવું નામ", db.syllabusDao().getMicrothemeById(microthemeId)?.name)
        assertNotNull(db.pyqDao().getQuestionById(questionId))
    }

    @Test
    fun subjectChangeInEditDialogCarriesLinkedQuestions() = runBlocking {
        repository.updateMicrotheme(
            db.syllabusDao().getMicrothemeById(microthemeId)!!.copy(subjectId = newSubjectId)
        )
        assertEquals("link must survive the subject change", setOf(questionId), linkedQuestionIds())
        assertEquals(
            "question's own subject must follow the microtheme",
            newSubjectId,
            db.pyqDao().getQuestionById(questionId)?.subjectId
        )
        assertEquals(newSubjectId, db.syllabusDao().getMicrothemeById(microthemeId)?.subjectId)
    }

    @Test
    fun moveDialogKeepsLinksAndReassignsQuestionSubject() = runBlocking {
        repository.moveMicrothemeToSubject(
            db.syllabusDao().getMicrothemeById(microthemeId)!!,
            targetSubjectId = newSubjectId,
            alsoMoveLinkedPyqs = true
        )
        assertEquals(setOf(questionId), linkedQuestionIds())
        assertEquals(newSubjectId, db.pyqDao().getQuestionById(questionId)?.subjectId)

        // Even with linked-PYQ reassignment declined, the links themselves must survive.
        repository.moveMicrothemeToSubject(
            db.syllabusDao().getMicrothemeById(microthemeId)!!,
            targetSubjectId = oldSubjectId,
            alsoMoveLinkedPyqs = false
        )
        assertEquals(setOf(questionId), linkedQuestionIds())
    }

    @Test
    fun subjectEditKeepsItsMicrothemesAndLinks() = runBlocking {
        // The ↑/↓ subject reorder renumbers every sibling through the subject edit path.
        repository.reorderSubject(oldSubjectId, delta = 1, visibleIds = listOf(oldSubjectId, newSubjectId))
        assertEquals(
            "microtheme must survive its subject's edit",
            1,
            db.syllabusDao().getAllMicrothemesSync().count { it.id == microthemeId }
        )
        assertEquals(setOf(questionId), linkedQuestionIds())
    }

    @Test
    fun topicMoveKeepsItsSubtopics() = runBlocking {
        val topicId = repository.addOrUpdateTopic(
            com.example.data.db.TopicEntity(subjectId = oldSubjectId, name = "ટોપિક"),
            scheduleRevisions = false
        )
        repository.addOrUpdateSubtopic(SubtopicEntity(topicId = topicId, name = "સબટોપિક"))
        val topic = db.syllabusDao().getAllTopicsSync().first { it.id == topicId }
        repository.moveTopicToSubject(topic, targetSubjectId = newSubjectId)
        assertEquals(
            "subtopic must survive its topic's move",
            1,
            db.syllabusDao().getAllSubtopicsSync().count { it.name == "સબટોપિક" }
        )
        assertEquals(newSubjectId, db.syllabusDao().getAllTopicsSync().first { it.id == topicId }.subjectId)
    }
}
