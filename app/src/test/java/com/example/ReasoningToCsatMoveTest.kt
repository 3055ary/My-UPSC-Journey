package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.ExamEntity
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PracticeSessionEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.QuestionAnnotationEntity
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.SubjectEntity
import com.example.data.db.UpscDatabase
import com.example.data.db.UserQuestionResponseEntity
import com.example.data.preferences.UserPreferencesRepository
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

/**
 * Robolectric Room integration tests for moving compatible `તર્ક` (Reasoning) questions
 * under `અભ્યાસ` into compatible `CSAT` microthemes:
 * - Fresh installs after loading all 5 bundled Gujarati banks + UPSC CSAT bank
 * - Existing install upgrades (bundled + user-imported Bakul Patel reasoning questions +
 *   bookmarks, personal notes, practice responses, annotations, metadata preserved)
 * - Non-reasoning GS/GK noise left untouched in `તર્ક` (never pollutes `CSAT`)
 * - Unrelated subjects (History, Polity, Geography) and existing CSAT rows untouched
 * - Custom / renamed `CSAT` and `તર્ક` subjects and renamed `CSAT` microthemes respected
 * - Legacy backup restores migrate compatible `તર્ક` questions into `CSAT`
 * - Idempotency on repeated runs
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReasoningToCsatMoveTest {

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
        prefsFile = File(context.cacheDir, "reasoning_to_csat_${UUID.randomUUID()}.preferences_pb")
        prefs = UserPreferencesRepository.createForTesting(prefsFile)
        repository = AppRepository(context, db, prefs)
    }

    @After
    fun tearDown() {
        db.close()
        prefsFile.delete()
    }

    private suspend fun loadAllBundledBanks() {
        repository.ensureInitialSeedData()
        repository.ensureDysoPyqBank()
        repository.ensureStiPyqBank()
        repository.ensureSti2026PyqBank()
        repository.ensureGpsc2026PyqBank()
        repository.ensureGpsc2025PyqBank()
        repository.ensureUpscCsatPyqBank()
    }

    @Test
    fun freshInstallWithAllBundledBanksMovesAll142ReasoningQuestionsIntoCsatMicrothemes() = runBlocking {
        loadAllBundledBanks()

        val reasoningId = MicrothemeSeedData.REASONING_SUBJECT_ID
        val csatId = MicrothemeSeedData.CSAT_SUBJECT_ID

        // Before migration: 874 CSAT + 142 Reasoning questions in તર્ક subject.
        val allBefore = repository.getAllPyqQuestionsSync()
        assertEquals(1874, allBefore.size)
        assertEquals(142, allBefore.count { it.subjectId == reasoningId })
        val csatIdsBefore = allBefore.filter { it.subjectId == csatId }.map { it.id to it.contentHash }.toSet()

        // Run the startup migration (mirrors UpscApplication.onCreate on a fresh install).
        val report = repository.ensureReasoningQuestionsMovedToCsat()
        assertEquals(142, report.scannedCount)
        assertEquals(142, report.movedCount)
        assertEquals(0, report.skippedIncompatibleCount)
        assertEquals(142, report.linksRemovedCount)
        assertTrue("Expected >= 142 CSAT links added", report.linksAddedCount >= 142)
        assertTrue("Expected version stamped", prefs.preferencesFlow.first().reasoningToCsatMoveVersion >= AppRepository.REASONING_TO_CSAT_MOVE_VERSION)

        // After migration:
        // 1) તર્ક subject & its topics still exist intact (user didn't ask to delete તર્ક).
        val subjects = repository.subjectsFlow.first()
        assertTrue("તર્ક subject must still exist", subjects.any { it.id == reasoningId })
        assertTrue("CSAT subject must still exist", subjects.any { it.id == csatId })
        assertTrue("Reasoning topics must remain intact", repository.topicsFlow.first().any { it.subjectId == reasoningId })

        // 2) All 142 compatible reasoning questions now belong to CSAT with valid CSAT topicName & links,
        //    keeping their original IDs, contentHashes, examName, examYear, and paper.
        val allAfter = repository.getAllPyqQuestionsSync()
        assertEquals("No questions duplicated or lost", 1874, allAfter.size)
        assertEquals("No compatible reasoning questions left in તર્ક", 0, allAfter.count { it.subjectId == reasoningId })
        val csatAfter = allAfter.filter { it.subjectId == csatId }
        assertEquals(874 + 142, csatAfter.size)

        val links = db.pyqDao().getAllQuestionMicrothemeLinksSync()
        val csatMicroById = repository.microthemesFlow.first()
            .filter { it.subjectId == csatId }
            .associateBy { it.id }
        val reasoningMicroIds = repository.microthemesFlow.first()
            .filter { it.subjectId == reasoningId }
            .map { it.id }
            .toSet()

        // Zero links pointing to તર્ક remain.
        assertFalse("All old તર્ક links must be removed", links.any { it.microthemeId in reasoningMicroIds })

        // All 874 pre-existing UPSC CSAT questions kept their exact IDs and hashes untouched.
        val csatIdsAfter = csatAfter.map { it.id to it.contentHash }.toSet()
        assertTrue("Original 874 CSAT questions must remain intact", csatIdsAfter.containsAll(csatIdsBefore))

        // Every single CSAT question (874 original + 142 moved) has valid CSAT links & paper metadata.
        // Bank-seeded questions keep the bare Gujarati topicName from the bank JSON while moved
        // questions carry the DB display name ("<Gujarati> (<English>)"), so validate bare names.
        // Pre-v3 legacy bare names from the bank JSON (જુઓ for 1525) are accepted too.
        val bareSuffix = Regex("\\s*\\([^()]*\\)$")
        val bareCsatNames = csatMicroById.values.map { it.name.replace(bareSuffix, "").trim() }.toSet() +
            MicrothemeSeedData.csatLegacyBareNames.values.flatten()
        val linksByQ = links.groupBy { it.questionId }
        csatAfter.forEach { q ->
            assertTrue("CSAT question ${q.id} missing CSAT microtheme link", linksByQ[q.id].orEmpty().any { it.microthemeId in csatMicroById })
            assertTrue("Invalid CSAT topicName '${q.topicName}'", q.topicName.replace(bareSuffix, "").trim() in bareCsatNames)
        }

        // 3) Idempotent: calling ensureReasoningQuestionsMovedToCsat() again is a no-op.
        val secondReport = repository.ensureReasoningQuestionsMovedToCsat()
        assertEquals(0, secondReport.movedCount)
        assertEquals(1874, repository.getAllPyqQuestionsSync().size)
    }

    @Test
    fun existingInstallUpgradeMovesBundledAndUserImportedReasoningQuestionsAndPreservesUserState() = runBlocking {
        loadAllBundledBanks()
        val reasoningId = MicrothemeSeedData.REASONING_SUBJECT_ID
        val csatId = MicrothemeSeedData.CSAT_SUBJECT_ID
        val reasoningMicro = repository.addCustomMicrotheme(reasoningId, "દિશા કસોટી")
        val polityMicro = repository.microthemesFlow.first().first { it.subjectId == 1L }

        // Simulate an existing v1.0.157 install where reasoningToCsatMoveVersion == 0:
        prefs.updateReasoningToCsatMoveVersion(0)

        // Pick one bundled reasoning question and enrich it with user state (bookmark, note, cancelled blank answer, response, annotation).
        val sampleBundled = repository.getAllPyqQuestionsSync().first { it.subjectId == reasoningId }
        val enrichedBundled = sampleBundled.copy(
            isBookmarked = true,
            personalNotes = "મારી મહત્વની તર્ક નોંધ",
            correctOption = "",
            verificationStatus = "NEEDS_REVIEW",
            needsReview = true
        )
        db.pyqDao().updateQuestion(enrichedBundled)
        val sessionId = db.practiceSessionDao().insertSession(
            PracticeSessionEntity(
                title = "તર્ક પ્રેક્ટિસ",
                mode = "PYQ_PRACTICE",
                subjectFilterId = reasoningId,
                microthemeFilterId = reasoningMicro,
                yearFilter = 2025,
                totalQuestions = 1,
                attemptedCount = 1,
                correctCount = 1,
                incorrectCount = 0,
                marksObtained = 2.0,
                maxMarks = 2.0,
                accuracyPercent = 100.0,
                durationSeconds = 45L,
                startedAt = 5000L
            )
        )
        db.practiceSessionDao().insertResponses(
            listOf(
                UserQuestionResponseEntity(
                    sessionId = sessionId,
                    questionId = enrichedBundled.id,
                    selectedOption = "B",
                    isCorrect = true,
                    markedForReview = true
                )
            )
        )
        repository.upsertQuestionAnnotation(
            QuestionAnnotationEntity(
                questionId = enrichedBundled.id,
                highlightsJson = """[{"b":"Q","s":"નોંધ","c":"#FFD700"}]""",
                strokesJson = """[{"b":"Q","c":"#FF0000","p":[[0.1,0.2]]}]""",
                photosJson = "[]"
            )
        )

        // Add a user-imported Bakul Patel style reasoning question inside તર્ક microtheme.
        val userReasoningId = repository.addManualPyq(
            PyqQuestionEntity(
                questionText = "રાહુલ ઉત્તર તરફ 5 કિમી ચાલે છે, પછી જમણી તરફ વળીને 3 કિમી ચાલે છે. હવે તે કઈ દિશામાં છે?",
                optionA = "ઉત્તર",
                optionB = "પૂર્વ",
                optionC = "દક્ષિણ",
                optionD = "પશ્ચિમ",
                correctOption = "B",
                examYear = 2024,
                examName = "GPSC",
                examCategory = "GPSC",
                subjectId = reasoningId,
                topicName = "દિશા કસોટી",
                isBookmarked = true,
                personalNotes = "બાકુલ પટેલનો પ્રશ્ન",
                contentHash = repository.computeQuestionHash("રાહુલ ઉત્તર તરફ 5 કિમી ચાલે છે, પછી જમણી તરફ વળીને 3 કિમી ચાલે છે. હવે તે કઈ દિશામાં છે?", "ઉત્તર", "પૂર્વ")
            ),
            listOf(reasoningMicro)
        )

        // Add a pure GS/GK noise question mistakenly placed in તર્ક microtheme -> MUST stay in તર્ક!
        val gsNoiseId = repository.addManualPyq(
            PyqQuestionEntity(
                questionText = "ભારતીય બંધારણની કઈ કલમ હેઠળ સમાનતાનો અધિકાર આપવામાં આવ્યો છે?",
                optionA = "કલમ 14",
                optionB = "કલમ 19",
                optionC = "કલમ 21",
                optionD = "કલમ 32",
                correctOption = "A",
                examYear = 2023,
                subjectId = reasoningId,
                topicName = "દિશા કસોટી",
                contentHash = repository.computeQuestionHash("ભારતીય બંધારણની કઈ કલમ હેઠળ સમાનતાનો અધિકાર આપવામાં આવ્યો છે?", "કલમ 14", "કલમ 19")
            ),
            listOf(reasoningMicro)
        )

        // Add a History/Polity question -> MUST stay untouched in subject 1L!
        val polityQId = repository.addManualPyq(
            PyqQuestionEntity(
                questionText = "ભારતીય બંધારણના ઘડતર સમિતિના અધ્યક્ષ કોણ હતા?",
                optionA = "ડૉ. બી. આર. આંબેડકર",
                optionB = "મહાત્મા ગાંધી",
                optionC = "જવાહરલાલ નેહરુ",
                optionD = "રાજેન્દ્ર પ્રસાદ",
                correctOption = "A",
                examYear = 2022,
                subjectId = 1L,
                topicName = polityMicro.name,
                contentHash = repository.computeQuestionHash("ભારતીય બંધારણના ઘડતર સમિતિના અધ્યક્ષ કોણ હતા?", "ડૉ. બી. આર. આંબેડકર", "મહાત્મા ગાંધી")
            ),
            listOf(polityMicro.id)
        )

        // Simulate startup upgrade path: ensureInitialSeedData() sees existing PYQs + reasoningToCsatMoveVersion == 0.
        repository.ensureInitialSeedData()

        // 1) All 142 bundled + 1 user-imported reasoning Q (143 total) moved to CSAT; 1 GS noise Q skipped.
        val movedBundled = db.pyqDao().getQuestionById(enrichedBundled.id)!!
        assertEquals(csatId, movedBundled.subjectId)
        assertTrue(movedBundled.topicName in MicrothemeSeedData.csatMicrothemes.map { it.name })
        assertTrue(movedBundled.isBookmarked)
        assertEquals("મારી મહત્વની તર્ક નોંધ", movedBundled.personalNotes)
        assertEquals("", movedBundled.correctOption)
        assertEquals("NEEDS_REVIEW", movedBundled.verificationStatus)
        assertTrue(movedBundled.needsReview)
        assertEquals(enrichedBundled.contentHash, movedBundled.contentHash)

        // Practice response & annotation preserved intact (same questionId).
        val responses = db.practiceSessionDao().getAllResponsesSync()
        assertTrue(responses.any { it.questionId == enrichedBundled.id && it.isCorrect })
        val annotations = db.questionAnnotationDao().getAllSync()
        assertTrue(annotations.any { it.questionId == enrichedBundled.id && "નોંધ" in it.highlightsJson })

        // 2) User-imported reasoning question moved to CSAT -> દિશા પરીક્ષણ and unlinked from તર્ક microtheme.
        val movedUserQ = db.pyqDao().getQuestionById(userReasoningId)!!
        assertEquals(csatId, movedUserQ.subjectId)
        assertEquals("દિશા પરીક્ષણ (Direction Test)", movedUserQ.topicName)
        assertTrue(movedUserQ.isBookmarked)
        assertEquals("બાકુલ પટેલનો પ્રશ્ન", movedUserQ.personalNotes)
        val userQLinks = db.pyqDao().getAllQuestionMicrothemeLinksSync().filter { it.questionId == userReasoningId }
        assertFalse(userQLinks.any { it.microthemeId == reasoningMicro })
        assertTrue(userQLinks.any { it.microthemeId == 1526L }) // દિશા પરીક્ષણ

        // 3) Pure GS/GK noise stayed in તર્ક (never polluted CSAT).
        val gsNoiseAfter = db.pyqDao().getQuestionById(gsNoiseId)!!
        assertEquals("GS noise must stay in તર્ક, got topic=${gsNoiseAfter.topicName}", reasoningId, gsNoiseAfter.subjectId)
        assertFalse(gsNoiseAfter.subjectId == csatId)

        // 4) Polity question untouched.
        val polityAfter = db.pyqDao().getQuestionById(polityQId)!!
        assertEquals(1L, polityAfter.subjectId)
        assertEquals(polityMicro.name, polityAfter.topicName)

        // 5) Calling ensureInitialSeedData() again + recoverLinksFromPracticeSessions() must NOT revert moved questions.
        prefs.updatePracticeLinkRecoveryDone(false)
        repository.recoverLinksFromPracticeSessions()
        val afterRecovery = db.pyqDao().getQuestionById(enrichedBundled.id)!!
        assertEquals("Practice link recovery must not pull moved CSAT questions back into તર્ક", csatId, afterRecovery.subjectId)
    }

    @Test
    fun movesCleanlyWithCustomReHomedCsatSubjectAndRenamedMicrothemes() = runBlocking {
        // Simulate user with CSAT at custom subject ID 99L, Polity occupying 15L,
        // and renamed CSAT microthemes (1501 renamed to "સંખ્યા પ્રણાલી (મારી નોંધ)", 1504 renamed to "My Percent").
        db.syllabusDao().insertSubjectsIgnore(
            listOf(
                SubjectEntity(id = 13L, name = "તર્ક", gujaratiName = "તર્ક", paperTag = "GS • Prelims", colorHex = "#8B5CF6", englishAlias = "Reasoning", sortOrder = 3, isCustom = false),
                SubjectEntity(id = 15L, name = "રાજવ્યવસ્થા", gujaratiName = "રાજવ્યવસ્થા", paperTag = "GS • Prelims", colorHex = "#3B82F6", englishAlias = "Polity", sortOrder = 1, isCustom = true),
                SubjectEntity(id = 99L, name = "મારું CSAT", gujaratiName = "સીસેટ", paperTag = "CSAT • Prelims", colorHex = "#EC4899", englishAlias = "CSAT", sortOrder = 2, isCustom = true)
            )
        )
        db.syllabusDao().upsertExam(ExamEntity(name = "GPSC", shortCode = "GPSC", colorHex = "#10B981", sortOrder = 1, isDefault = true))
        repository.ensureCsatCatalogIfNeeded()

        val csatMicros = db.syllabusDao().getAllMicrothemesSync().filter { it.subjectId == 99L }
        val numSys = csatMicros.first { it.id == 1501L }
        val pctMicro = csatMicros.first { it.id == 1504L }
        repository.updateMicrotheme(numSys.copy(name = "સંખ્યા પ્રણાલી (મારી નોંધ)"))
        repository.updateMicrotheme(pctMicro.copy(name = "My Percent"))

        val reasoningMicroId = repository.addCustomMicrotheme(13L, "તર્ક પ્રશ્નો")
        val qNumId = repository.addManualPyq(
            PyqQuestionEntity(
                questionText = "એક સંખ્યાને 5 ગણતાં 40 થાય છે. તે સંખ્યા કઈ છે?",
                optionA = "6", optionB = "8", optionC = "10", optionD = "12",
                correctOption = "B",
                examYear = 2025,
                subjectId = 13L,
                topicId = 42L,
                topicName = "તર્ક પ્રશ્નો",
                contentHash = repository.computeQuestionHash("એક સંખ્યાને 5 ગણતાં 40 થાય છે. તે સંખ્યા કઈ છે?", "6", "8")
            ),
            listOf(reasoningMicroId)
        )
        val qPctId = repository.addManualPyq(
            PyqQuestionEntity(
                questionText = "150 નો 20% કેટલો થાય?",
                optionA = "20", optionB = "25", optionC = "30", optionD = "35",
                correctOption = "C",
                examYear = 2025,
                subjectId = 13L,
                topicName = "તર્ક પ્રશ્નો",
                contentHash = repository.computeQuestionHash("150 નો 20% કેટલો થાય?", "20", "25")
            ),
            listOf(reasoningMicroId)
        )
        // Subject-less question linked to તર્ક microtheme must also move to CSAT!
        val qSubjectLessId = repository.addManualPyq(
            PyqQuestionEntity(
                questionText = "A, B, C, D, E માંથી કયો અલગ પડતો શબ્દ શોધો?",
                optionA = "A", optionB = "B", optionC = "C", optionD = "Z",
                correctOption = "D",
                examYear = 2025,
                subjectId = null,
                topicName = "તર્ક પ્રશ્નો",
                contentHash = repository.computeQuestionHash("A, B, C, D, E માંથી કયો અલગ પડતો શબ્દ શોધો?", "A", "B")
            ),
            listOf(reasoningMicroId)
        )

        val report = repository.moveReasoningQuestionsToCsat()
        assertEquals("Expected 3 moved in custom/rehomed test, got $report", 3, report.movedCount)
        assertEquals(99L, db.pyqDao().getQuestionById(qNumId)!!.subjectId)
        assertEquals("સંખ્યા પ્રણાલી (મારી નોંધ)", db.pyqDao().getQuestionById(qNumId)!!.topicName)
        assertEquals(null, db.pyqDao().getQuestionById(qNumId)!!.topicId)
        assertEquals(99L, db.pyqDao().getQuestionById(qPctId)!!.subjectId)
        assertEquals("My Percent", db.pyqDao().getQuestionById(qPctId)!!.topicName)
        assertEquals(99L, db.pyqDao().getQuestionById(qSubjectLessId)!!.subjectId)
        assertEquals("વર્ગીકરણ (Classification)", db.pyqDao().getQuestionById(qSubjectLessId)!!.topicName)
        assertFalse("Must never pollute Polity subject 15L", repository.getAllPyqQuestionsSync().any { it.subjectId == 15L })
    }

    @Test
    fun legacyBackupRestoreMigratesReasoningQuestionsToCsat() = runBlocking {
        repository.ensureInitialSeedData()
        val reasoningId = MicrothemeSeedData.REASONING_SUBJECT_ID
        val reasoningMicroId = repository.addCustomMicrotheme(reasoningId, "કોયડા")
        val legacyHash = repository.computeQuestionHash("પ્રશ્ન 1-3 માટેનો કોયડો: પાંચ મિત્રો A, B, C, D અને E એક વર્તુળમાં બેઠા છે.", "A", "B")

        val qId = repository.addManualPyq(
            PyqQuestionEntity(
                questionText = "પ્રશ્ન 1-3 માટેનો કોયડો: પાંચ મિત્રો A, B, C, D અને E એક વર્તુળમાં બેઠા છે.",
                optionA = "A", optionB = "B", optionC = "C", optionD = "D",
                correctOption = "A",
                examYear = 2024,
                subjectId = reasoningId,
                topicName = "કોયડા",
                isBookmarked = true,
                contentHash = legacyHash
            ),
            listOf(reasoningMicroId)
        )

        // Export a legacy backup where the question is still in તર્ક, then factory reset and restore.
        val legacyBackup = repository.exportBackupJson()
        repository.factoryResetAllData()
        val afterReset = repository.getAllPyqQuestionsSync()
        assertFalse("Expected no reasoning questions after factoryResetAllData", afterReset.any { it.subjectId == reasoningId })
        assertFalse("Expected user reasoning question wiped before restore", afterReset.any { it.contentHash == legacyHash })

        val restoreRes = repository.restoreFromBackupJson(legacyBackup)
        assertTrue("restoreFromBackupJson failed: ${restoreRes.exceptionOrNull()?.stackTraceToString()}", restoreRes.isSuccess)
        val restored = db.pyqDao().getQuestionById(qId)
        assertNotNull("Expected restored question id=$qId in DB", restored)
        assertEquals("Expected restored subjectId=CSAT, got topicName=${restored!!.topicName}", MicrothemeSeedData.CSAT_SUBJECT_ID, restored.subjectId)
        assertEquals("Expected restored topicName=કોયડો (Puzzle)", "કોયડો (Puzzle)", restored.topicName)
        assertTrue("Expected restored isBookmarked=true", restored.isBookmarked)
    }
}
