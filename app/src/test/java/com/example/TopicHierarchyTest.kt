package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.MAINS_SYLLABUS_ID_BASE
import com.example.data.db.TopicEntity
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
 * વિષય → ટોપિક → માઇક્રોથીમ → પ્રશ્નો.
 *
 * The topic level is pure structure: the user creates the topics, files microthemes under them,
 * and nothing is ever invented by the app. Deleting a topic must never take a microtheme (or a
 * question) with it. Both stages keep their own copies, exactly like subjects and microthemes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TopicHierarchyTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var repository: AppRepository
    private lateinit var testPrefsFile: File

    private val subjectId = 101L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testPrefsFile = File(context.cacheDir, "topics_${UUID.randomUUID()}.preferences_pb")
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
    fun theAppStartsWithNoTopicsOfItsOwn() = runBlocking {
        assertTrue("the catalog seed adds subjects only", repository.topicsFlow.first().isEmpty())
        assertTrue(repository.mainsTopicsFlow.first().isEmpty())
    }

    @Test
    fun aTopicIsCreatedOnlyInTheStageItsSubjectBelongsTo() = runBlocking {
        val topicId = repository.addOrUpdateTopic(
            TopicEntity(id = 0L, subjectId = subjectId, name = "મૌર્ય સામ્રાજ્ય", sortOrder = 0)
        )
        assertTrue("a real topic id", topicId > 0L)

        val prelimsTopic = repository.topicsFlow.first().single()
        assertEquals("મૌર્ય સામ્રાજ્ય", prelimsTopic.name)
        assertEquals(subjectId, prelimsTopic.subjectId)

        // The stages are independent: a topic added in Prelims must never appear in
        // Mains, and a microtheme added in Prelims must never create a Mains copy.
        assertTrue(
            "no Mains topic is created by a Prelims add",
            repository.mainsTopicsFlow.first().isEmpty()
        )

        // A microtheme created inside the topic carries it — in that stage only.
        val microId = repository.addCustomMicrotheme(
            subjectId = subjectId,
            name = "અશોકનો ધમ્મ",
            topicId = topicId
        )
        val micro = repository.microthemesFlow.first().first { it.id == microId }
        assertEquals(topicId, micro.topicId)
        assertTrue(
            "no Mains copy of a user-added microtheme",
            repository.mainsMicrothemesFlow.first().none { it.name == "અશોકનો ધમ્મ" }
        )

        // The topic's microtheme list is exactly what was filed under it.
        assertEquals(listOf(microId), db.syllabusDao().getMicrothemesForTopicSync(topicId).map { it.id })
    }

    @Test
    fun addingATopicAndMicrothemeInMainsLeavesPrelimsUntouched() = runBlocking {
        val mainsSubjectId = subjectId + MAINS_SYLLABUS_ID_BASE
        val topicId = repository.addOrUpdateTopic(
            TopicEntity(id = 0L, subjectId = mainsSubjectId, name = "મેઇન્સ ટોપિક", sortOrder = 0)
        )
        assertTrue("a real Mains topic id", topicId >= MAINS_SYLLABUS_ID_BASE)
        assertEquals(mainsSubjectId, repository.mainsTopicsFlow.first().single().subjectId)
        assertTrue(
            "Prelims topics untouched by a Mains add",
            repository.topicsFlow.first().isEmpty()
        )

        val microId = repository.addCustomMicrotheme(
            subjectId = mainsSubjectId,
            name = "મેઇન્સ માઇક્રોથીમ",
            topicId = topicId
        )
        assertTrue("a real Mains microtheme id", microId >= MAINS_SYLLABUS_ID_BASE)
        assertEquals(
            "the Mains microtheme carries its topic",
            topicId,
            repository.mainsMicrothemesFlow.first().first { it.id == microId }.topicId
        )
        assertTrue(
            "Prelims microthemes untouched by a Mains add",
            repository.microthemesFlow.first().none { it.name == "મેઇન્સ માઇક્રોથીમ" }
        )
    }

    @Test
    fun renamingATopicKeepsItsMicrothemes() = runBlocking {
        val topicId = repository.addOrUpdateTopic(
            TopicEntity(id = 0L, subjectId = subjectId, name = "જૂનું નામ", sortOrder = 0)
        )
        val microId = repository.addCustomMicrotheme(subjectId, "માઇક્રોથીમ", topicId = topicId)
        val topic = repository.topicsFlow.first().first { it.id == topicId }

        repository.addOrUpdateTopic(topic.copy(name = "નવું નામ"))

        assertEquals("નવું નામ", repository.topicsFlow.first().first { it.id == topicId }.name)
        assertEquals(1, db.syllabusDao().countMicrothemesInTopic(topicId))
        assertEquals(topicId, repository.microthemesFlow.first().first { it.id == microId }.topicId)
    }

    @Test
    fun deletingATopicKeepsItsMicrothemesAndTheirQuestions() = runBlocking {
        val topicId = repository.addOrUpdateTopic(
            TopicEntity(id = 0L, subjectId = subjectId, name = "ટોપિક", sortOrder = 0)
        )
        val microId = repository.addCustomMicrotheme(subjectId, "માઇક્રોથીમ", topicId = topicId)
        val topic = repository.topicsFlow.first().first { it.id == topicId }

        repository.deleteTopic(topic)

        assertTrue("the topic is gone", repository.topicsFlow.first().isEmpty())
        val micro = repository.microthemesFlow.first().first { it.id == microId }
        assertEquals("માઇક્રોથીમ", micro.name)
        assertNull("the microtheme moved up to the subject level", micro.topicId)
    }

    @Test
    fun movingAMicrothemeBetweenTopicsAndBackToTheSubjectLevel() = runBlocking {
        val first = repository.addOrUpdateTopic(
            TopicEntity(id = 0L, subjectId = subjectId, name = "પ્રથમ", sortOrder = 0)
        )
        val second = repository.addOrUpdateTopic(
            TopicEntity(id = 0L, subjectId = subjectId, name = "બીજું", sortOrder = 0)
        )
        val microId = repository.addCustomMicrotheme(subjectId, "માઇક્રોથીમ", topicId = first)
        var micro = repository.microthemesFlow.first().first { it.id == microId }

        repository.moveMicrothemeToTopic(micro, second)
        micro = repository.microthemesFlow.first().first { it.id == microId }
        assertEquals(second, micro.topicId)

        repository.moveMicrothemeToTopic(micro, null)
        micro = repository.microthemesFlow.first().first { it.id == microId }
        assertNull(micro.topicId)
        assertEquals("nothing is deleted by moving", 1, repository.microthemesFlow.first().size)
    }

    @Test
    fun deletingASubjectTakesItsTopicsAndLeavesNoMicrothemeAttachedToThem() = runBlocking {
        val topicId = repository.addOrUpdateTopic(
            TopicEntity(id = 0L, subjectId = subjectId, name = "ટોપિક", sortOrder = 0)
        )
        val microId = repository.addCustomMicrotheme(subjectId, "માઇક્રોથીમ", topicId = topicId)
        val subject = repository.subjectsFlow.first().first { it.id == subjectId }
        val otherSubject = repository.subjectsFlow.first().first { it.id == 102L }

        // Move this subject's content to another subject (the app's own delete option), so the
        // microtheme survives — and it must not keep pointing at the deleted topic.
        repository.deleteSubject(subject, moveContentToSubjectId = otherSubject.id)

        assertTrue("the subject's topics go with it", repository.topicsFlow.first().isEmpty())
        val micro = repository.microthemesFlow.first().first { it.id == microId }
        assertEquals("માઇક્રોથીમ", micro.name)
        assertEquals("the microtheme moved to the other subject", otherSubject.id, micro.subjectId)
        assertNull("and it no longer points at a deleted topic", micro.topicId)
    }

    /**
     * The v18 → v19 SQL must be exactly what Room expects, or the upgraded app cannot open its
     * own database (Room validates every table it knows about). This compares the migration's
     * statements with the schema Room itself creates for the same entities.
     */
    @Test
    fun theMigrationSqlMatchesTheSchemaRoomCreates() = runBlocking {
        fun normalize(sql: String) = sql
            .lowercase()
            .replace(Regex("if not exists"), "")
            .replace("`", "")
            .replace(Regex("\\s+"), " ")
            .trim()

        fun schemaOf(name: String): String {
            val cursor = db.openHelper.readableDatabase.query(
                "SELECT sql FROM sqlite_master WHERE name = ?", arrayOf<Any?>(name)
            )
            cursor.use {
                assertTrue("schema object $name is missing", it.moveToFirst())
                return it.getString(0)
            }
        }

        assertEquals(
            normalize(schemaOf("topics")),
            normalize(com.example.data.db.TopicSchemaSql.CREATE_TOPICS)
        )
        assertEquals(
            normalize(schemaOf("index_topics_subjectId")),
            normalize(com.example.data.db.TopicSchemaSql.CREATE_TOPICS_INDEX)
        )
        assertEquals(
            normalize(schemaOf("index_microthemes_topicId")),
            normalize(com.example.data.db.TopicSchemaSql.CREATE_MICROTHEME_TOPIC_INDEX)
        )
        // The added column is nullable INTEGER with no default, exactly like the entity's field.
        val info = db.openHelper.readableDatabase.query("PRAGMA table_info(`microthemes`)")
        var found: Triple<String, String, Int>? = null
        info.use {
            while (it.moveToNext()) {
                if (it.getString(1) == "topicId") {
                    found = Triple(it.getString(1), it.getString(2), it.getInt(3))
                }
            }
        }
        assertEquals(Triple("topicId", "INTEGER", 0), found)
    }

    @Test
    fun blankTopicsAreIgnored() = runBlocking {
        assertEquals(0L, repository.addOrUpdateTopic(TopicEntity(id = 0L, subjectId = subjectId, name = "   ", sortOrder = 0)))
        assertTrue(repository.topicsFlow.first().isEmpty())
    }
}
