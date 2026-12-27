package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.MAINS_SYLLABUS_ID_BASE
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.seed.SyllabusTopicSeed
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
 * The catalogue the user sent (2026-12-27):
 *
 * > "આ બધી માઇક્રોથીમ્સ ને જે ટોપિક સાથે સુસંગત હોય તેમાં ઉમેરો."
 *
 * Every line of their list becomes one microtheme, filed under the topic it fits, in Prelims and
 * Mains both — nothing invented beyond the topics they asked the lines to be filed under.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyllabusTopicSeedTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var prefsFile: File
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var repository: AppRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsFile = File(context.cacheDir, "topic_seed_${UUID.randomUUID()}.preferences_pb")
        prefs = UserPreferencesRepository.createForTesting(prefsFile)
        repository = AppRepository(context, db, prefs)
    }

    @After
    fun tearDown() {
        db.close()
        prefsFile.delete()
    }

    private suspend fun prelimsMicros() = repository.microthemesFlow.first()
    private suspend fun mainsMicros() = repository.mainsMicrothemesFlow.first()
    private suspend fun prelimsTopics() = repository.topicsFlow.first()
    private suspend fun mainsTopics() = repository.mainsTopicsFlow.first()

    @Test
    fun theCatalogueKeepsOneEntryPerUsersLineInBothStages() = runBlocking {
        repository.ensureSubjectCatalogSeeded()
        val report = repository.applySyllabusTopicSeedIfNeeded()

        assertEquals("the list's own new subject, Prelims + Mains", 2, report.subjectsAdded)
        assertEquals(SyllabusTopicSeed.topicCount * 2, report.topicsAdded)
        assertEquals(SyllabusTopicSeed.microthemeCount * 2, report.microthemesAdded)

        val prelims = prelimsMicros()
        val mains = mainsMicros()
        assertEquals(SyllabusTopicSeed.microthemeCount, prelims.size)
        assertEquals(SyllabusTopicSeed.microthemeCount, mains.size)
        assertEquals(
            "every microtheme sits inside a topic",
            prelims.size,
            prelims.count { it.topicId != null }
        )
        assertEquals(mains.size, mains.count { it.topicId != null })
        assertTrue("every Mains topic belongs to a Mains subject", mains.all { it.topicId!! > MAINS_SYLLABUS_ID_BASE })

        // The 22nd subject of the list, in both stages.
        val postIndependence = repository.subjectsFlow.first()
            .first { it.name == "સ્વતંત્રતા પછીનું ભારત" }
        val postIndependenceMains = repository.mainsSubjectsFlow.first()
            .first { it.id == postIndependence.id + MAINS_SYLLABUS_ID_BASE }
        val seed = SyllabusTopicSeed.subjects.first { it.subjectName == "સ્વતંત્રતા પછીનું ભારત" }
        assertEquals(3, seed.topics.size)
        assertEquals(8, seed.topics.sumOf { it.microthemes.size })
        assertEquals(
            seed.topics.sumOf { it.microthemes.size },
            prelims.count { it.subjectId == postIndependence.id }
        )
        assertEquals(
            seed.topics.sumOf { it.microthemes.size },
            mains.count { it.subjectId == postIndependenceMains.id }
        )

        // The 52 CSAT themes keep their place: this seed only adds.
        assertEquals(SyllabusTopicSeed.topicCount, prelimsTopics().size)
        assertEquals(SyllabusTopicSeed.topicCount, mainsTopics().size)
    }

    @Test
    fun runningTwiceChangesNothing() = runBlocking {
        repository.ensureSubjectCatalogSeeded()
        repository.applySyllabusTopicSeedIfNeeded()
        val micros = prelimsMicros().size
        val topics = prelimsTopics().size

        val second = repository.applySyllabusTopicSeedIfNeeded()

        assertEquals(0, second.microthemesAdded)
        assertEquals(0, second.topicsAdded)
        assertEquals(0, second.subjectsAdded)
        assertEquals(micros, prelimsMicros().size)
        assertEquals(topics, prelimsTopics().size)
    }

    @Test
    fun aMicrothemeTheUserAlreadyHasIsReusedAndFiledInsteadOfDuplicated() = runBlocking {
        repository.ensureSubjectCatalogSeeded()
        val artSubject = repository.subjectsFlow.first().first { it.name == "કલા અને સંસ્કૃતિ" }
        val mine = repository.addCustomMicrotheme(artSubject.id, "સિંધુ ખીણ સંસ્કૃતિ")
        assertNotNull(prelimsMicros().firstOrNull { it.id == mine })

        repository.applySyllabusTopicSeedIfNeeded()

        val rows = prelimsMicros().filter { it.name.trim() == "સિંધુ ખીણ સંસ્કૃતિ" }
        assertEquals("no duplicate row", 1, rows.size)
        val row = rows.first()
        val topics = prelimsTopics().filter { it.subjectId == artSubject.id }
        val topic = topics.first { it.id == row.topicId }
        assertEquals("પ્રાચીન સંસ્કૃતિ, વેદ અને સિંધુ ખીણ", topic.name)
    }

    @Test
    fun aSubjectTheUserDeletedIsNotResurrected() = runBlocking {
        repository.ensureSubjectCatalogSeeded()
        val worldHistory = repository.subjectsFlow.first().first { it.name == "વિશ્વ ઇતિહાસ" }
        repository.deleteSubject(worldHistory)

        repository.applySyllabusTopicSeedIfNeeded()

        assertTrue(
            "the deleted subject stays deleted",
            repository.subjectsFlow.first().none { it.name == "વિશ્વ ઇતિહાસ" }
        )
        assertTrue(
            "and nothing of it is seeded",
            prelimsTopics().none { it.subjectId == worldHistory.id }
        )
    }

    @Test
    fun theCsatCatalogueIsLeftAlone() = runBlocking {
        repository.ensureSubjectCatalogSeeded()
        val csat = repository.subjectsFlow.first().first { it.name.contains("C-SAT") }
        val mine = repository.addCustomMicrotheme(csat.id, "મારી પોતાની થીમ")

        repository.applySyllabusTopicSeedIfNeeded()

        val row = prelimsMicros().first { it.id == mine }
        assertEquals("મારી પોતાની થીમ", row.name)
        assertNull(row.topicId)
        assertFalse(
            "no topic was invented in the CSAT subject",
            prelimsTopics().any { it.subjectId == csat.id }
        )
    }
}
