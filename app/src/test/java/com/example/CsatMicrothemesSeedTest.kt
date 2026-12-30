package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.SubjectEntity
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CsatMicrothemesSeedTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var repository: AppRepository
    private lateinit var prefsRepository: UserPreferencesRepository
    private lateinit var testPrefsFile: File

    private val expected52CsatNames = listOf(
        "સંખ્યા પ્રણાલી (Number System)",
        "ઉંમર સંબંધિત (Age Related)",
        "લઘુત્તમ અને મહાનતમ ગુણાંક (Least and Greatest Coefficients)",
        "ટકાવારી (Percentage)",
        "સરેરાશ (Average)",
        "નફો અને નુકસાન (Profit and Loss)",
        "સમય અને કાર્ય (Time and Work)",
        "પાઇપ અને ટાંકી (Pipe and Tank)",
        "ગુણોત્તર અને પ્રમાણ (Ratio and Proportion)",
        "મિશ્રણ સંબંધિત (Related to Mixing)",
        "સમય અને અંતર (Time and Distance)",
        "ટ્રેન સંબંધિત (Train Related)",
        "હોડી અને પ્રવાહ (Boat and Stream)",
        "રેસ (Race)",
        "સાદું વ્યાજ (Simple Interest)",
        "ચક્રવૃદ્ધિ વ્યાજ (Compound Interest)",
        "ક્રમચયો અને સંયોજનો (Permutation and Combination)",
        "સંભાવના (Probability)",
        "વિસ્તાર (Area)",
        "વોલ્યુમ (Volume)",
        "ડેટા અર્થઘટન (Data Interpretation)",
        "ડેટા પર્યાપ્તતા (Data Sufficiency)",
        "ગદ્યાંશ (Reading Comprehension)",
        "કેલેન્ડર (Calendar)",
        "ઘડિયાળ (Watch)",
        "દિશા પરીક્ષણ (Direction Test)",
        "કોડિંગ-ડીકોડિંગ (Coding-Decoding)",
        "શ્રેણી (Series)",
        "કોયડો (Puzzle)",
        "મીટીંગની વ્યવસ્થા (Seating Arrangement)",
        "આલ્ફાબેટ ટેસ્ટ (Alphabet Test)",
        "સામ્યતા (Analogy)",
        "વર્ગીકરણ (Classification)",
        "લોહીના સંબંધો (Blood Relation)",
        "ક્રમ અને ક્રમાંકન (Sequence and Ranking)",
        "અંકગણિત તર્ક (Arithmetical Logic)",
        "ગુમ થયેલ શબ્દ (Missing Word)",
        "શબ્દોની ગોઠવણી (Arrangement of Words)",
        "સરળીકરણ (Simplification)",
        "શબ્દ રચના કસોટી (Word Formation Test)",
        "ડાઇસ (Dice)",
        "ઘન અને ઘનાકાર (Cubes and Cuboids)",
        "લોજિકલ વેન ડાયાગ્રામ (Logical Venn Diagram)",
        "આકારોની ગણતરી (Counting Shapes)",
        "ડાયાગ્રામ શ્રેણી (Diagram Series)",
        "અરીસો અને પાણીનું પ્રતિબિંબ (Mirror and Water Reflection)",
        "કાગળ કાપવા અને ફોલ્ડ કરવા (Cutting and Folding Paper)",
        "(વાજબી) સિલોજીઝમ (Justified Syllogism)",
        "વિધાન અને નિષ્કર્ષ (Statement and Conclusion)",
        "વિધાન અને તર્ક (Statement and Argument)",
        "વિધાન અને ધારણા (Statement and Assumption)",
        "નિવેદનો અને ક્રિયાઓ (Statements and Actions)"
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testPrefsFile = File(context.cacheDir, "csat_seed_${UUID.randomUUID()}.preferences_pb")
        prefsRepository = UserPreferencesRepository.createForTesting(testPrefsFile)
        repository = AppRepository(context, db, prefsRepository)
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    private suspend fun simulatePreCsatInstall() {
        val legacySubjects = MicrothemeSeedData.subjects.filter { it.id != MicrothemeSeedData.CSAT_SUBJECT_ID }
        val legacyMicrothemes = MicrothemeSeedData.microthemes.filter { it.subjectId != MicrothemeSeedData.CSAT_SUBJECT_ID }
        db.syllabusDao().insertExamsIgnore(MicrothemeSeedData.defaultExams)
        db.syllabusDao().insertSubjectsIgnore(legacySubjects)
        db.syllabusDao().insertMicrothemesIgnore(legacyMicrothemes)
        db.analyticsAndDashboardDao().insertDashboardTilesIgnore(MicrothemeSeedData.defaultDashboardTiles)
        db.analyticsAndDashboardDao().upsertDashboardTile(
            db.analyticsAndDashboardDao().getAllDashboardTilesSync()
                .first { it.tileKey == "microthemes" }
                .copy(title = "માઇક્રોથીમ્સ (225)", subtitle = "14 વિષયો • 2008–26", isCustom = false)
        )
        prefsRepository.updateInitialCatalogSeeded(true)
        prefsRepository.updateCsatCatalogVersion(0)
    }

    @Test
    fun csatSubjectAndAll52MicrothemesMatchExactUserList() {
        val csatSubject = MicrothemeSeedData.subjects.firstOrNull { it.id == MicrothemeSeedData.CSAT_SUBJECT_ID }
        assertNotNull("CSAT subject (id 15) must exist in MicrothemeSeedData.subjects", csatSubject)
        assertEquals("CSAT", csatSubject?.name)
        assertEquals("CSAT", csatSubject?.gujaratiName)
        assertEquals(52, csatSubject?.expectedMicrothemesCount)
        assertTrue("CSAT englishAlias must be non-blank", csatSubject?.englishAlias.orEmpty().isNotBlank())

        val csatMicros = MicrothemeSeedData.csatMicrothemes
        assertEquals(52, csatMicros.size)
        assertEquals(expected52CsatNames, csatMicros.map { it.name })
        assertEquals((1..52).toList(), csatMicros.map { it.srNo })
        assertEquals((1501L..1552L).toList(), csatMicros.map { it.id })
        assertTrue(csatMicros.all { it.subjectId == MicrothemeSeedData.CSAT_SUBJECT_ID && !it.isCustom && it.historicalQuestionCount == 0 })
        assertTrue(csatMicros.all { it.englishAlias.isNotBlank() })
        assertEquals(287, MicrothemeSeedData.microthemes.size)
        assertEquals(287, MicrothemeSeedData.microthemes.map { it.id }.distinct().size)
    }

    @Test
    fun freshInstallSeedsCsatSubjectAndAll52Microthemes() = runBlocking {
        repository.ensureInitialSeedData()

        val subjects = repository.subjectsFlow.first()
        val microthemes = repository.microthemesFlow.first()
        assertEquals(15, subjects.size)
        assertEquals(287, microthemes.size)

        val csat = subjects.first { it.id == MicrothemeSeedData.CSAT_SUBJECT_ID }
        assertEquals("CSAT", csat.name)
        assertEquals("CSAT", csat.gujaratiName)

        val csatMicros = microthemes
            .filter { it.subjectId == MicrothemeSeedData.CSAT_SUBJECT_ID }
            .sortedBy { it.srNo }
        assertEquals(52, csatMicros.size)
        assertEquals(expected52CsatNames, csatMicros.map { it.name })
        assertEquals((1..52).toList(), csatMicros.map { it.srNo })
        assertEquals(MicrothemeSeedData.CSAT_CATALOG_VERSION, prefsRepository.preferencesFlow.first().csatCatalogVersion)
    }

    @Test
    fun existingInstallUpgradeBackfillsCsatWithoutDisturbingUserData() = runBlocking {
        simulatePreCsatInstall()

        // Mutate existing user data before upgrade: rename Polity, reorder subjects, delete 1 microtheme, add 1 linked PYQ.
        val polity = db.syllabusDao().getSubjectById(1L)!!
        db.syllabusDao().updateSubject(polity.copy(name = "મારી રાજવ્યવસ્થા", gujaratiName = "મારી રાજવ્યવસ્થા", sortOrder = 1))
        val ca = db.syllabusDao().getSubjectById(14L)!!
        db.syllabusDao().updateSubject(ca.copy(sortOrder = 2))
        val maxSortOrderBefore = db.syllabusDao().getAllSubjectsSync().maxOf { it.sortOrder }
        val deletedPolityMicro = db.syllabusDao().getMicrothemeById(133L)!!
        db.syllabusDao().deleteMicrotheme(deletedPolityMicro)

        val pyqId = db.pyqDao().insertQuestionIgnore(
            PyqQuestionEntity(
                examYear = 2024,
                subjectId = 1L,
                questionText = "Existing user PYQ must survive CSAT upgrade",
                optionA = "A",
                optionB = "B",
                optionC = "C",
                optionD = "D",
                correctOption = "A",
                contentHash = repository.computeQuestionHash("Existing user PYQ must survive CSAT upgrade", "A", "B")
            )
        )
        db.pyqDao().insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(pyqId, 101L))

        // Run startup seed pass (simulates app launch after APK update).
        repository.ensureInitialSeedData()

        val subjects = repository.subjectsFlow.first().sortedWith(compareBy({ it.sortOrder }, { it.id }))
        assertEquals(15, subjects.size)
        assertEquals("મારી રાજવ્યવસ્થા", subjects.first { it.id == 1L }.name)
        assertEquals(1, subjects.first { it.id == 1L }.sortOrder)
        assertEquals(2, subjects.first { it.id == 14L }.sortOrder)

        val csat = subjects.first { it.name == "CSAT" }
        assertEquals(MicrothemeSeedData.CSAT_SUBJECT_ID, csat.id)
        assertEquals("CSAT should be appended after existing reordered subjects", maxSortOrderBefore + 1, csat.sortOrder)
        assertEquals(csat.id, subjects.last().id)

        val allMicros = repository.microthemesFlow.first()
        assertFalse("Previously deleted microtheme 133 must stay deleted", allMicros.any { it.id == 133L })
        val csatMicros = allMicros.filter { it.subjectId == csat.id }.sortedBy { it.srNo }
        assertEquals(52, csatMicros.size)
        assertEquals(expected52CsatNames, csatMicros.map { it.name })

        // Existing PYQ and link preserved
        assertNotNull(db.pyqDao().getQuestionById(pyqId))
        assertTrue(db.pyqDao().getAllQuestionMicrothemeLinksSync().any { it.questionId == pyqId && it.microthemeId == 101L })

        // Untouched built-in microthemes dashboard tile upgraded to 287 / 15 subjects
        val microTile = db.analyticsAndDashboardDao().getAllDashboardTilesSync().first { it.tileKey == "microthemes" }
        assertEquals("માઇક્રોથીમ્સ (287)", microTile.title)
        assertEquals("15 વિષયો • GS + CSAT", microTile.subtitle)
    }

    @Test
    fun existingInstallWithCustomCsatSubjectReusesItWithoutDuplicateOrOverwriting() = runBlocking {
        simulatePreCsatInstall()

        val customCsatId = 2050L
        db.syllabusDao().upsertSubject(
            SubjectEntity(
                id = customCsatId,
                name = "CSAT",
                gujaratiName = "CSAT",
                paperTag = "My Custom CSAT",
                colorHex = "#123456",
                sortOrder = 1,
                isCustom = true
            )
        )
        db.syllabusDao().insertMicrothemesIgnore(
            listOf(
                MicrothemeEntity(id = 2001L, subjectId = customCsatId, srNo = 1, name = "ટકાવારી", historicalQuestionCount = 0, isCustom = true),
                MicrothemeEntity(id = 2002L, subjectId = customCsatId, srNo = 2, name = "Average", historicalQuestionCount = 0, isCustom = true),
                MicrothemeEntity(id = 2003L, subjectId = 13L, srNo = 1, name = "ટકાવારી", historicalQuestionCount = 4, isCustom = true)
            )
        )

        repository.ensureInitialSeedData()

        val subjects = repository.subjectsFlow.first()
        val csatMatches = subjects.filter { repository.isCsatSubject(it) }
        assertEquals("Must reuse existing custom CSAT subject without creating a duplicate", 1, csatMatches.size)
        assertEquals(customCsatId, csatMatches.first().id)
        assertEquals("My Custom CSAT", csatMatches.first().paperTag)
        assertEquals("#123456", csatMatches.first().colorHex)
        assertTrue(csatMatches.first().isCustom)

        val csatMicros = repository.microthemesFlow.first()
            .filter { it.subjectId == customCsatId }
            .sortedBy { it.srNo }
        assertEquals(52, csatMicros.size)
        assertEquals(1, csatMicros.count { it.name == "ટકાવારી" })
        assertEquals(1, csatMicros.count { it.name == "Average" })
        assertTrue(csatMicros.any { it.name == "નિવેદનો અને ક્રિયાઓ (Statements and Actions)" })
        // Reasoning subject (13L) keeps its own microtheme untouched
        assertTrue(repository.microthemesFlow.first().any { it.subjectId == 13L && it.id == 2003L })
    }

    @Test
    fun existingInstallWithCustomSubjectAtId15RehomesCsatSafelyWithoutCollision() = runBlocking {
        simulatePreCsatInstall()

        db.syllabusDao().upsertSubject(
            SubjectEntity(
                id = MicrothemeSeedData.CSAT_SUBJECT_ID,
                name = "My Optional",
                gujaratiName = "My Optional",
                paperTag = "Optional",
                colorHex = "#334155",
                sortOrder = 15,
                isCustom = true
            )
        )
        db.syllabusDao().insertMicrothemesIgnore(
            listOf(
                MicrothemeEntity(id = 1501L, subjectId = MicrothemeSeedData.CSAT_SUBJECT_ID, srNo = 1, name = "Custom Optional Unit", historicalQuestionCount = 0, isCustom = true)
            )
        )

        repository.ensureInitialSeedData()

        val subjects = repository.subjectsFlow.first()
        assertEquals("My Optional", subjects.first { it.id == 15L }.name)
        val csat = subjects.first { it.name == "CSAT" }
        assertTrue("CSAT must be re-homed to a free ID > 15", csat.id > 15L)

        val allMicros = repository.microthemesFlow.first()
        assertEquals("Custom Optional Unit", allMicros.first { it.id == 1501L }.name)
        assertEquals(15L, allMicros.first { it.id == 1501L }.subjectId)

        val csatMicros = allMicros.filter { it.subjectId == csat.id }.sortedBy { it.srNo }
        assertEquals(52, csatMicros.size)
        assertEquals(expected52CsatNames, csatMicros.map { it.name })
        assertEquals(allMicros.size, allMicros.map { it.id }.distinct().size)
    }

    @Test
    fun reRunningSeedAfterCsatBackfillPreservesUserEditsDeletionsAndMoves() = runBlocking {
        simulatePreCsatInstall()
        repository.ensureInitialSeedData()

        val csatMicros = repository.microthemesFlow.first()
            .filter { it.subjectId == MicrothemeSeedData.CSAT_SUBJECT_ID }
            .sortedBy { it.srNo }
        val first = csatMicros.first { it.srNo == 1 }
        val deleted = csatMicros.first { it.srNo == 25 }
        val moved = csatMicros.first { it.srNo == 23 }

        repository.updateMicrotheme(first.copy(name = "સંખ્યા પ્રણાલી (સુધારેલ)"))
        repository.deleteMicrotheme(deleted)
        repository.moveMicrothemeToSubject(moved, targetSubjectId = 1L, alsoMoveLinkedPyqs = false)

        // Restart / seed pass must NOT undo user edits, deletions, or moves.
        repository.ensureInitialSeedData()

        val after = repository.microthemesFlow.first()
        assertEquals("સંખ્યા પ્રણાલી (સુધારેલ)", after.first { it.id == first.id }.name)
        assertFalse(after.any { it.id == deleted.id })
        assertEquals(1L, after.first { it.id == moved.id }.subjectId)
        assertEquals(50, after.count { it.subjectId == MicrothemeSeedData.CSAT_SUBJECT_ID })
    }

    @Test
    fun restoringLegacyPreCsatBackupAllowsCsatBackfillWhileCsatBackupPreservesDeletions() = runBlocking {
        simulatePreCsatInstall()
        val legacyBackupJson = repository.exportBackupJson()

        // Restore legacy backup -> no CSAT yet immediately after restore, but startup backfills CSAT + 52 microthemes.
        assertTrue(repository.restoreFromBackupJson(legacyBackupJson).isSuccess)
        assertEquals(0, prefsRepository.preferencesFlow.first().csatCatalogVersion)

        repository.ensureInitialSeedData()
        assertEquals(15, repository.subjectsFlow.first().size)
        assertEquals(52, repository.microthemesFlow.first().count { it.subjectId == MicrothemeSeedData.CSAT_SUBJECT_ID })

        // Now delete 2 CSAT microthemes, export a post-CSAT backup, factory reset, restore, and re-run seed.
        val toDelete = repository.microthemesFlow.first()
            .filter { it.subjectId == MicrothemeSeedData.CSAT_SUBJECT_ID }
            .take(2)
        toDelete.forEach { repository.deleteMicrotheme(it) }
        assertEquals(50, repository.microthemesFlow.first().count { it.subjectId == MicrothemeSeedData.CSAT_SUBJECT_ID })

        val postCsatBackupJson = repository.exportBackupJson()
        repository.factoryResetAllData()
        // A factory reset re-seeds, and then the one-time syllabus cleanup (the user asked for
        // an app without subjects/microthemes) removes the whole catalog again — so the CSAT
        // microthemes are gone here, and only the restore below brings them back.
        assertEquals(0, repository.microthemesFlow.first().count { it.subjectId == MicrothemeSeedData.CSAT_SUBJECT_ID })
        assertTrue(repository.microthemesFlow.first().isEmpty())

        assertTrue(repository.restoreFromBackupJson(postCsatBackupJson).isSuccess)
        repository.ensureInitialSeedData()
        assertEquals(50, repository.microthemesFlow.first().count { it.subjectId == MicrothemeSeedData.CSAT_SUBJECT_ID })
    }

    @Test
    fun version1PureGujaratiCsatNamesRenamedInPlaceWithoutDuplicationOnUpgrade() = runBlocking {
        // Simulate a catalog-v1 install: legacy subjects plus the CSAT subject whose 52
        // microthemes still carry their old pure-Gujarati names.
        simulatePreCsatInstall()
        val bareSuffix = Regex("\\s*\\([^()]*\\)$")
        val v1Micros = MicrothemeSeedData.csatMicrothemes.map { seed ->
            seed.copy(name = seed.name.replace(bareSuffix, "").trim())
        }
        db.syllabusDao().insertSubjectsIgnore(
            listOf(MicrothemeSeedData.subjects.first { it.id == MicrothemeSeedData.CSAT_SUBJECT_ID })
        )
        db.syllabusDao().insertMicrothemesIgnore(v1Micros)
        prefsRepository.updateCsatCatalogVersion(1)

        // A PYQ linked to ટકાવારી (1504) must stay linked after the in-place rename.
        val pyqId = db.pyqDao().insertQuestionIgnore(
            PyqQuestionEntity(
                examYear = 2024,
                subjectId = MicrothemeSeedData.CSAT_SUBJECT_ID,
                questionText = "CSAT rename upgrade PYQ",
                optionA = "A",
                optionB = "B",
                optionC = "C",
                optionD = "D",
                correctOption = "A",
                contentHash = repository.computeQuestionHash("CSAT rename upgrade PYQ", "A", "B")
            )
        )
        db.pyqDao().insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(pyqId, 1504L))
        // A user-renamed built-in keeps its edited name (no overwrite, no duplicate insert).
        repository.updateMicrotheme(
            db.syllabusDao().getMicrothemeById(1501L)!!.copy(name = "સંખ્યા પ્રણાલી (મારું નામ)")
        )
        // Simulate a v2-era row for 1525 still carrying the pre-rename "જુઓ (Watch)" name:
        // legacy bare-name matching must rename it in place to "ઘડિયાળ (Watch)".
        db.syllabusDao().updateMicrotheme(
            db.syllabusDao().getMicrothemeById(1525L)!!.copy(name = "જુઓ (Watch)")
        )

        repository.ensureInitialSeedData()

        val csatMicros = repository.microthemesFlow.first()
            .filter { it.subjectId == MicrothemeSeedData.CSAT_SUBJECT_ID }
            .sortedBy { it.srNo }
        assertEquals(52, csatMicros.size)
        assertEquals(52, csatMicros.map { it.id }.distinct().size)
        assertEquals(expected52CsatNames.drop(1), csatMicros.drop(1).map { it.name })
        assertEquals("સંખ્યા પ્રણાલી (મારું નામ)", csatMicros.first { it.id == 1501L }.name)
        assertEquals("ટકાવારી (Percentage)", csatMicros.first { it.id == 1504L }.name)
        assertEquals("ઘડિયાળ (Watch)", csatMicros.first { it.id == 1525L }.name)
        assertTrue(
            db.pyqDao().getAllQuestionMicrothemeLinksSync()
                .any { it.questionId == pyqId && it.microthemeId == 1504L }
        )
        assertEquals(
            MicrothemeSeedData.CSAT_CATALOG_VERSION,
            prefsRepository.preferencesFlow.first().csatCatalogVersion
        )
    }

    @Test
    fun offlineSubjectMapperMapsCsatAndGujaratiAliasesToCsatSubject() {
        val subjects = MicrothemeSeedData.subjects
        val micros = MicrothemeSeedData.microthemes

        val (idEn, nameEn) = OfflineSubjectMapper.mapSubject(
            explicitSubject = "CSAT",
            questionAndContext = "What is 20% of 150?",
            subjects = subjects
        )
        assertEquals(MicrothemeSeedData.CSAT_SUBJECT_ID, idEn)
        assertEquals("CSAT", nameEn)

        val (idGu, nameGu) = OfflineSubjectMapper.mapSubject(
            explicitSubject = "સીસેટ",
            questionAndContext = "ટકાવારી અને સરેરાશ",
            subjects = subjects
        )
        assertEquals(MicrothemeSeedData.CSAT_SUBJECT_ID, idGu)
        assertEquals("CSAT", nameGu)

        val (_, matchedMicroIds) = OfflineSubjectMapper.suggestTopicAndMicrothemes(
            explicitTopic = "ટકાવારી",
            questionText = "ટકાવારીનો પ્રશ્ન",
            explanation = "",
            subjectId = MicrothemeSeedData.CSAT_SUBJECT_ID,
            microthemes = micros,
            autoSuggestFromBody = false
        )
        assertTrue(matchedMicroIds.contains(1504L))
    }
}
