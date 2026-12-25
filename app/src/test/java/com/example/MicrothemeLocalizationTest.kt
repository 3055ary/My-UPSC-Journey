package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.pyqimport.OfflineSubjectMapper
import com.example.data.repository.AppRepository
import com.example.data.seed.MicrothemeSeedData
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MicrothemeLocalizationTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var repository: AppRepository
    private lateinit var testPrefsFile: java.io.File

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testPrefsFile = java.io.File(context.cacheDir, "test_loc_prefs_${java.util.UUID.randomUUID()}.preferences_pb")
        repository = AppRepository(context, db, UserPreferencesRepository.createForTesting(testPrefsFile))
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    @Test
    fun all15SubjectsAnd277MicrothemesAreLocalizedInGujarati() {
        val subjects = MicrothemeSeedData.subjects
        assertEquals(15, subjects.size)
        assertEquals((1L..15L).toList(), subjects.map { it.id })

        val expectedNames = mapOf(
            1L to "ભારતીય રાજવ્યવસ્થા",
            2L to "ભારતીય અર્થતંત્ર",
            3L to "ભૂગોળ",
            4L to "કૃષિ",
            5L to "આધુનિક ભારતનો ઇતિહાસ",
            6L to "પર્યાવરણ અને પરિસ્થિતિકી",
            7L to "આંતરરાષ્ટ્રીય સંબંધો",
            8L to "શાસન વ્યવસ્થા",
            9L to "કલા અને સંસ્કૃતિ",
            10L to "વિજ્ઞાન અને ટેક્નોલોજી",
            11L to "અન્ય વિષયો",
            12L to "નૈતિકતા",
            13L to "તર્ક",
            14L to "કરંટ અફેર્સ",
            15L to "CSAT"
        )
        subjects.forEach { subj ->
            assertEquals(expectedNames[subj.id], subj.name)
            assertTrue("Missing English alias for ${subj.id}", subj.englishAlias.isNotBlank())
        }

        val micros = MicrothemeSeedData.microthemes
        assertEquals(277, micros.size)
        assertEquals(277, micros.map { it.id }.distinct().size)
        micros.forEach { m ->
            assertTrue("Microtheme ${m.id} name blank", m.name.isNotBlank())
            assertTrue("Microtheme ${m.id} englishAlias blank", m.englishAlias.isNotBlank())
        }

        val byId = micros.associateBy { it.id }
        assertEquals("મૂળભૂત અધિકારો અને મૂળભૂત ફરજો", byId[101L]?.name)
        assertEquals("રાજકીય સિદ્ધાંતો", byId[102L]?.name)
        assertEquals("ન્યાયતંત્ર", byId[103L]?.name)
        assertEquals("રાજ્યનીતિના માર્ગદર્શક સિદ્ધાંતો (DPSP)", byId[104L]?.name)
    }

    @Test
    fun dualLanguageSearchMatchesBothGujaratiAndEnglishAliases() {
        val polity = MicrothemeSeedData.subjects.first { it.id == 1L }
        assertTrue(polity.matchesSearch("રાજવ્યવસ્થા"))
        assertTrue(polity.matchesSearch("Polity"))
        assertFalse(polity.matchesSearch("Chemistry"))

        val fr = MicrothemeSeedData.microthemes.first { it.id == 101L }
        assertTrue(fr.matchesSearch("મૂળભૂત અધિકારો"))
        assertTrue(fr.matchesSearch("Fundamental Rights"))
    }

    @Test
    fun offlineSubjectMapperResolvesEnglishTextToGujaratiSubjects() {
        val subjects = MicrothemeSeedData.subjects
        val micros = MicrothemeSeedData.microthemes
        val (subjId, subjName) = OfflineSubjectMapper.mapSubject(
            explicitSubject = "Polity",
            questionAndContext = "Which article deals with Fundamental Rights and Parliament procedures in Indian Polity?",
            subjects = subjects
        )
        assertEquals(1L, subjId)
        assertEquals("ભારતીય રાજવ્યવસ્થા", subjName)

        val (_, matchedMicroIds) = OfflineSubjectMapper.suggestTopicAndMicrothemes(
            explicitTopic = "Fundamental Rights",
            questionText = "Fundamental Rights and Duties under Part III",
            explanation = "",
            subjectId = 1L,
            microthemes = micros
        )
        assertTrue(matchedMicroIds.contains(101L))
    }

    @Test
    fun nonDestructiveSyncUpdatesBuiltInLabelsWithoutDroppingPyqsOrLinks() = runBlocking {
        repository.ensureInitialSeedData()

        // Simulate legacy English labels on built-in rows + add a PYQ linked to microtheme 101
        db.openHelper.writableDatabase.execSQL(
            "UPDATE subjects SET name = 'POLITY', gujaratiName = 'POLITY', englishAlias = '' WHERE id = 1"
        )
        db.openHelper.writableDatabase.execSQL(
            "UPDATE microthemes SET name = 'Fundamental Rights and Duties', englishAlias = '' WHERE id = 101"
        )
        val qId = db.pyqDao().insertQuestionIgnore(
            PyqQuestionEntity(
                examYear = 2023,
                subjectId = 1L,
                questionText = "Test Polity PYQ preserved across localization sync",
                optionA = "A",
                optionB = "B",
                optionC = "C",
                optionD = "D",
                correctOption = "A",
                contentHash = OfflineSubjectMapper.computeNormalizedHash("Test Polity PYQ preserved across localization sync", "A", "B")
            )
        )
        db.pyqDao().insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(qId, 101L))

        // Re-run seed/localization sync
        repository.ensureInitialSeedData()

        val subjects = db.syllabusDao().observeSubjects().first()
        val polity = subjects.first { it.id == 1L }
        assertEquals("ભારતીય રાજવ્યવસ્થા", polity.name)
        assertEquals("Polity", polity.englishAlias)

        val fr = db.syllabusDao().observeAllMicrothemes().first().first { it.id == 101L }
        assertEquals("મૂળભૂત અધિકારો અને મૂળભૂત ફરજો", fr.name)

        // Confirm PYQ and cross-ref survived intact
        val savedQ = db.pyqDao().getQuestionById(qId)
        assertEquals("Test Polity PYQ preserved across localization sync", savedQ?.questionText)
        val linkedIds = db.pyqDao().getAllQuestionMicrothemeLinksSync()
            .filter { it.questionId == qId }
            .map { it.microthemeId }
        assertTrue(linkedIds.contains(101L))
    }

    @Test
    fun legacyPyqTileSubtitleIsCorrectedWithoutOverridingCustomTitle() = runBlocking {
        repository.ensureInitialSeedData()
        val dao = db.analyticsAndDashboardDao()
        val tile = dao.getAllDashboardTilesSync().first { it.tileKey == "pyq_bank" }
        val legacySubtitle = "2013–24 પ્રશ્નો • PDF ઇમ્પોર્ટ"
        dao.upsertDashboardTile(tile.copy(title = "મારી PYQ ટાઇલ", subtitle = legacySubtitle))

        repository.ensureInitialSeedData()

        val updated = dao.getAllDashboardTilesSync().first { it.tileKey == "pyq_bank" }
        assertEquals("મારી PYQ ટાઇલ", updated.title)
        assertEquals(
            MicrothemeSeedData.defaultDashboardTiles.first { it.tileKey == "pyq_bank" }.subtitle,
            updated.subtitle
        )
        assertFalse(updated.subtitle.contains("2013–24"))
    }
}
