package com.example

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.CurrentAffairsEntity
import com.example.data.db.DatabaseMigrations
import com.example.data.db.FlashcardDeckEntity
import com.example.data.db.FlashcardEntity
import com.example.data.db.ImportJobEntity
import com.example.data.db.LibraryFileEntity
import com.example.data.db.LibraryFolderEntity
import com.example.data.db.MainsAnswerEntity
import com.example.data.db.OmrSheetEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.StudyTaskEntity
import com.example.data.db.UpscDatabase
import com.example.data.export.PyqResultExporter
import com.example.data.omr.OmrCodecAndScorer
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.pyqimport.DraftStatus
import com.example.data.pyqimport.OfflinePyqParsers
import com.example.data.pyqimport.OfflineSubjectMapper
import com.example.data.repository.AppRepository
import com.example.data.repository.DuplicatePdfPolicy
import com.example.data.seed.BundledSeedHashes
import com.example.ui.components.DateTimeUtils
import com.example.ui.screens.FlashcardCardType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UpscComprehensiveRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var repository: AppRepository
    private lateinit var testPrefsFile: File

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testPrefsFile = File(context.cacheDir, "test_prefs_${java.util.UUID.randomUUID()}.preferences_pb")
        val prefs = UserPreferencesRepository.createForTesting(testPrefsFile)
        repository = AppRepository(context, db, prefs)
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    @Test
    fun appLaunchesMainActivityAndNavigatesTopTabs() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_syllabus").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        // The scope card grew with the Prelims/Mains stage selector, pushing
        // this button below the fold — scroll it into view before asserting.
        // (Single swipeUp / assertExists variants don't compile or don't
        // reach it in this compose version; performScrollTo is proven here.)
        composeRule.onNodeWithTag("open_all_microthemes_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_pyq").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pyq_hub_list").performScrollToNode(hasTestTag("open_pyq_bank_btn"))
        composeRule.onNodeWithTag("open_pyq_bank_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_analytics").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_more").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_item_mains_ai_evaluator").assertIsDisplayed()
        composeRule.onNodeWithTag("more_hub_list").performScrollToNode(hasTestTag("more_item_flashcards"))
        composeRule.onNodeWithTag("more_item_flashcards").assertIsDisplayed()
    }

    @Test
    fun offlineMainsPyqBankLaunchesWithoutSignIn() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_more").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_hub_list").performScrollToNode(
            hasTestTag("more_item_mains_pyq")
        )
        composeRule.onNodeWithTag("more_item_mains_pyq").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("mains_pyq_screen").assertIsDisplayed()
        // Mains practice comes from the PYQ bank's MAINS-stage rows only; a fresh bank has none.
        composeRule.onNodeWithText("0 Mains પ્રશ્નો (GS 1–4 & Essay)").assertIsDisplayed()
    }

    @Test
    fun microthemesSeedExactCountsFromPdf() = runBlocking {
        repository.ensureInitialSeedData()

        val subjects = repository.subjectsFlow.first()
        val microthemes = repository.microthemesFlow.first()

        assertEquals(15, subjects.size)
        assertEquals(287, microthemes.size)
        assertEquals(2006, microthemes.sumOf { it.historicalQuestionCount })

        val expected = mapOf(
            "ભારતીય રાજવ્યવસ્થા" to (34 to 231),
            "ભારતીય અર્થતંત્ર" to (28 to 273),
            "ભૂગોળ" to (23 to 204),
            "કૃષિ" to (9 to 83),
            "આધુનિક ભારતનો ઇતિહાસ" to (16 to 153),
            "પર્યાવરણ અને પરિસ્થિતિકી" to (20 to 314),
            "આંતરરાષ્ટ્રીય સંબંધો" to (13 to 152),
            "શાસન વ્યવસ્થા" to (16 to 118),
            "કલા અને સંસ્કૃતિ" to (34 to 179),
            "વિજ્ઞાન અને ટેક્નોલોજી" to (24 to 235),
            "અન્ય વિષયો" to (8 to 61),
            "નૈતિકતા" to (3 to 3),
            "તર્ક" to (7 to 0),
            "કરંટ અફેર્સ" to (0 to 0),
            "CSAT" to (52 to 0)
        )

        subjects.forEach { subj ->
            val list = microthemes.filter { it.subjectId == subj.id }
            val exp = expected.getValue(subj.name)
            assertEquals("Count mismatch for ${subj.name}", exp.first, list.size)
            assertEquals("Historical sum mismatch for ${subj.name}", exp.second, list.sumOf { it.historicalQuestionCount })
        }
    }

    @Test
    fun verifiedPyqSeedsAndPracticeSessionSavesResults() = runBlocking {
        repository.ensureInitialSeedData()

        // The bundled PYQ bank was removed from the APK: a fresh install starts empty
        val seededCount = repository.pyqQuestionsFlow.first().size
        assertEquals("fresh install must not bundle PYQs", 0, seededCount)

        val subjects = repository.subjectsFlow.first()
        val micros = repository.microthemesFlow.first()
        val s1 = subjects.first()
        val m1 = micros.first { it.subjectId == s1.id }

        // Add user PYQs after seed version 4 and verify re-running ensureInitialSeedData preserves them
        repository.importValidatedPyqs(
            questionsWithMicrothemes = listOf(
                PyqQuestionEntity(
                    questionText = "Test PYQ 1",
                    optionA = "Opt A",
                    optionB = "Opt B",
                    optionC = "Opt C",
                    optionD = "Opt D",
                    correctOption = "A",
                    examYear = 2023,
                    subjectId = s1.id,
                    contentHash = repository.computeQuestionHash("Test PYQ 1", "Opt A", "Opt B")
                ) to listOf(m1.id),
                PyqQuestionEntity(
                    questionText = "Test PYQ 2",
                    optionA = "Opt 1",
                    optionB = "Opt 2",
                    optionC = "Opt 3",
                    optionD = "Opt 4",
                    correctOption = "B",
                    examYear = 2024,
                    subjectId = s1.id,
                    contentHash = repository.computeQuestionHash("Test PYQ 2", "Opt 1", "Opt 2")
                ) to listOf(m1.id)
            ),
            sourcePdfName = "test.pdf",
            totalDetected = 2,
            requiringReview = 0,
            failedPagesCsv = ""
        )

        val questions = repository.pyqQuestionsFlow.first()
        assertEquals(seededCount + 2, questions.size)

        // Verify re-running ensureInitialSeedData preserves user-added PYQs (hash-deduped)
        repository.ensureInitialSeedData()
        assertEquals(seededCount + 2, repository.pyqQuestionsFlow.first().size)

        val q1 = questions.first { it.questionText == "Test PYQ 1" }
        val q2 = questions.first { it.questionText == "Test PYQ 2" }
        val wrongOption = listOf("A", "B", "C", "D").first { !it.equals(q2.correctOption, true) }

        val sessionId = repository.savePracticeSession(
            title = "Test Session",
            mode = "PYQ_PRACTICE",
            subjectFilterId = q1.subjectId,
            microthemeFilterId = null,
            yearFilter = 2023,
            questions = listOf(q1, q2),
            selectedOptions = mapOf(q1.id to q1.correctOption, q2.id to wrongOption),
            markedForReview = setOf(q2.id),
            durationSeconds = 95L,
            startedAt = 1000L
        )

        assertTrue(sessionId > 0L)
        val sessions = repository.practiceSessionsFlow.first()
        assertEquals(1, sessions.size)
        assertEquals(1, sessions.first().correctCount)
        assertEquals(1, sessions.first().incorrectCount)
        assertEquals(50.0, sessions.first().accuracyPercent, 0.01)

        val responses = repository.allResponsesFlow.first()
        assertEquals(2, responses.size)
        assertTrue(responses.first { it.questionId == q1.id }.isCorrect)
        assertFalse(responses.first { it.questionId == q2.id }.isCorrect)

        // Verify deleteAllPyqs deletes all PYQs cleanly when explicitly requested in-app
        repository.deleteAllPyqs()
        assertEquals(0, repository.pyqQuestionsFlow.first().size)

        // Verify newly added PYQs are NEVER auto-deleted across seed version / app upgrade checks
        repository.addManualPyq(
            PyqQuestionEntity(
                questionText = "User Added PYQ",
                optionA = "A",
                optionB = "B",
                optionC = "C",
                optionD = "D",
                correctOption = "A",
                examYear = 2024,
                subjectId = s1.id,
                contentHash = repository.computeQuestionHash("User Added PYQ", "A", "B")
            ),
            emptyList()
        )
        assertEquals(1, repository.pyqQuestionsFlow.first().size)
        // Forcing the one-time bundled-row purge to run again must spare user rows
        repository.preferencesRepository.updatePyqSeedVersion(3)
        repository.ensureInitialSeedData()
        val afterReSeed = repository.pyqQuestionsFlow.first()
        assertTrue(
            "user-added PYQ must survive the bundled purge",
            afterReSeed.any { it.questionText == "User Added PYQ" }
        )
        assertEquals("purge must never touch user rows", 1, afterReSeed.size)

        // A row carrying a bundled contentHash IS removed by the purge
        val bundledHash = BundledSeedHashes.ALL.first()
        repository.addManualPyq(
            PyqQuestionEntity(
                questionText = "Row carrying a bundled hash",
                optionA = "A",
                optionB = "B",
                optionC = "C",
                optionD = "D",
                correctOption = "A",
                examYear = 2020,
                subjectId = s1.id,
                contentHash = bundledHash
            ),
            listOf(m1.id)
        )
        assertEquals(2, repository.pyqQuestionsFlow.first().size)
        repository.preferencesRepository.updatePyqSeedVersion(3)
        repository.ensureInitialSeedData()
        val afterPurge = repository.pyqQuestionsFlow.first()
        assertFalse(
            "bundled-hash row must be purged",
            afterPurge.any { it.contentHash == bundledHash }
        )
        assertTrue(
            "user rows survive the purge",
            afterPurge.any { it.questionText == "User Added PYQ" }
        )

        // Verify user renames and deletions on built-in subjects/microthemes survive re-running seed/upgrade
        val renamedSubj = s1.copy(name = "Custom Renamed Polity", gujaratiName = "Custom Renamed Polity")
        repository.addOrUpdateSubject(renamedSubj)
        val deletedMicro = micros.last()
        repository.deleteMicrotheme(deletedMicro)
        repository.ensureInitialSeedData()

        val subjectsAfter = repository.subjectsFlow.first()
        val microsAfter = repository.microthemesFlow.first()
        assertEquals("Custom Renamed Polity", subjectsAfter.first { it.id == s1.id }.name)
        assertFalse(microsAfter.any { it.id == deletedMicro.id })
    }

    @Test
    fun pyqLinkingPreventsDuplicatesAndUpdatesMicrothemeStats() = runBlocking {
        repository.ensureInitialSeedData()
        val subjects = repository.subjectsFlow.first()
        val microthemes = repository.microthemesFlow.first()
        val s1 = subjects.first()
        repository.importValidatedPyqs(
            questionsWithMicrothemes = listOf(
                PyqQuestionEntity(
                    questionText = "Link Test Q1",
                    optionA = "A",
                    optionB = "B",
                    optionC = "C",
                    optionD = "D",
                    correctOption = "A",
                    examYear = 2022,
                    subjectId = s1.id,
                    contentHash = repository.computeQuestionHash("Link Test Q1", "A", "B")
                ) to emptyList(),
                PyqQuestionEntity(
                    questionText = "Link Test Q2",
                    optionA = "A",
                    optionB = "B",
                    optionC = "C",
                    optionD = "D",
                    correctOption = "C",
                    examYear = 2021,
                    subjectId = s1.id,
                    contentHash = repository.computeQuestionHash("Link Test Q2", "A", "B")
                ) to emptyList()
            ),
            sourcePdfName = "link_test.pdf",
            totalDetected = 2,
            requiringReview = 0,
            failedPagesCsv = ""
        )
        val questions = repository.pyqQuestionsFlow.first()
        val existingLinks = repository.questionMicrothemeLinksFlow.first()
        val q1 = questions.first { it.questionText == "Link Test Q1" }
        val q2 = questions.first { it.questionText == "Link Test Q2" }
        val micro = microthemes.first { m -> existingLinks.none { it.questionId == q1.id && it.microthemeId == m.id } }
        val beforeStats = repository.microthemeStatsFlow.first().find { it.microthemeId == micro.id }
        val beforeLinked = beforeStats?.linkedCount ?: 0
        val beforeAttempted = beforeStats?.attemptedCount ?: 0
        val beforeCorrect = beforeStats?.correctCount ?: 0

        assertTrue(repository.createPyqLink(q1.id, q2.id, "Concept Repeat", "Both test constitutional theme"))
        assertFalse(repository.createPyqLink(q2.id, q1.id, "Concept Repeat", "Duplicate reverse must fail"))
        assertFalse(repository.createPyqLink(q1.id, q1.id, "Self", "Self link must fail"))

        repository.linkQuestionToMicrotheme(q1.id, micro.id)
        repository.savePracticeSession(
            title = "Micro Practice",
            mode = "PYQ_PRACTICE",
            subjectFilterId = null,
            microthemeFilterId = micro.id,
            yearFilter = null,
            questions = listOf(q1),
            selectedOptions = mapOf(q1.id to q1.correctOption),
            markedForReview = emptySet(),
            durationSeconds = 30L,
            startedAt = 2000L
        )

        val stats = repository.microthemeStatsFlow.first().first { it.microthemeId == micro.id }
        assertEquals(beforeLinked + 1, stats.linkedCount)
        assertEquals(beforeAttempted + 1, stats.attemptedCount)
        assertEquals(beforeCorrect + 1, stats.correctCount)
    }

    @Test
    fun flashcardLeitnerReviewAndUndoPersistence() = runBlocking {
        repository.ensureInitialSeedData()
        val deckId = repository.upsertDeck(FlashcardDeckEntity(title = "Polity Articles"))
        val cardId = repository.upsertCard(
            FlashcardEntity(deckId = deckId, frontText = "Article 21", backText = "Protection of Life & Personal Liberty")
        )
        val initialCard = repository.cardsFlow.first().first { it.id == cardId }
        assertEquals(1, initialCard.leitnerBox)

        val (box2Card, _) = repository.reviewFlashcard(initialCard, "KNOWN")
        assertEquals(2, box2Card.leitnerBox)
        assertEquals(3, box2Card.intervalDays)
        assertEquals(1, box2Card.reviewCount)

        val (resetCard, _) = repository.reviewFlashcard(box2Card, "DIFFICULT")
        assertEquals(1, resetCard.leitnerBox)
        assertEquals(1, resetCard.intervalDays)

        repository.restoreCardState(box2Card)
        val restored = repository.cardsFlow.first().first { it.id == cardId }
        assertEquals(2, restored.leitnerBox)
    }

    @Test
    fun plannerOverlapAutomaticRevisionsAndMissedRollover() = runBlocking {
        repository.ensureInitialSeedData()
        val today = DateTimeUtils.todayIso()

        val taskId = repository.upsertTask(
            StudyTaskEntity(
                title = "Laxmikanth Fundamental Rights",
                dateIso = today,
                startTimeMinutes = 9 * 60,
                durationMinutes = 60
            ),
            createAutoRevisions = true
        )
        assertTrue(taskId > 0L)

        // Check overlap detection
        assertTrue(repository.hasTaskOverlap(today, 9 * 60 + 30, 30))
        assertFalse(repository.hasTaskOverlap(today, 10 * 60, 30))

        val tasks = repository.tasksFlow.first()
        val revisions = tasks.filter { it.isRevision && it.parentTopicOrTaskId == taskId }
        assertEquals(5, revisions.size)
        assertEquals(listOf(1, 3, 7, 15, 30), revisions.mapNotNull { it.revisionStageDay }.sorted())

        // Test missed revision rollover
        val missedId = repository.upsertTask(
            StudyTaskEntity(
                title = "Missed Past Revision",
                dateIso = "2020-01-01",
                startTimeMinutes = 9 * 60,
                isRevision = true,
                isCompleted = false
            )
        )
        repository.rolloverMissedRevisions()
        val rolledOver = repository.tasksFlow.first().first { it.id == missedId }
        assertEquals(today, rolledOver.dateIso)
    }

    @Test
    fun librarySubfoldersStrictlyScopedToParent() = runBlocking {
        repository.ensureInitialSeedData()
        val folders = repository.libraryFoldersFlow.first()
        val ncertFolder = folders.first { it.name.contains("NCERT") }
        val booksFolder = folders.first { it.name.contains("Standard") }

        val subId = repository.upsertLibraryFolder(
            LibraryFolderEntity(name = "Class 11 Polity NCERT", parentFolderId = ncertFolder.id)
        )
        assertTrue(subId > 0L)

        val updated = repository.libraryFoldersFlow.first()
        val ncertChildren = updated.filter { it.parentFolderId == ncertFolder.id }
        val booksChildren = updated.filter { it.parentFolderId == booksFolder.id }

        assertTrue(ncertChildren.any { it.name == "Class 11 Polity NCERT" })
        assertTrue(booksChildren.none { it.name == "Class 11 Polity NCERT" })
    }

    @Test
    fun jsonBackupExportAndRestoreRoundTrip() = runBlocking {
        repository.ensureInitialSeedData()
        repository.addCustomMicrotheme(1L, "Custom Federalism Microtheme")
        repository.upsertMainsAnswer(
            MainsAnswerEntity(
                paperType = "GS2",
                questionPrompt = "Discuss Cooperative Federalism",
                answerBody = "Introduction GST Council NITI Aayog Conclusion",
                wordCount = 6,
                writingDateIso = DateTimeUtils.todayIso(),
                isDraft = false
            )
        )
        repository.upsertCurrentAffair(
            CurrentAffairsEntity(
                title = "Finance Commission 16th",
                description = "Tax devolution discussion",
                dateIso = DateTimeUtils.todayIso(),
                source = "PIB"
            )
        )

        val json = repository.exportBackupJson()
        assertTrue(json.contains("Custom Federalism Microtheme"))
        assertTrue(json.contains("Cooperative Federalism"))
        assertTrue(json.contains("Finance Commission 16th"))

        repository.factoryResetAllData()
        assertFalse(
            "user-created microthemes must be wiped by factory reset",
            repository.microthemesFlow.first().any { it.name == "Custom Federalism Microtheme" }
        )
        assertTrue(repository.mainsAnswersFlow.first().isEmpty())

        val restoreResult = repository.restoreFromBackupJson(json)
        assertTrue(restoreResult.isSuccess)
        assertEquals(288, repository.microthemesFlow.first().size)
        assertTrue(repository.microthemesFlow.first().any { it.name == "Custom Federalism Microtheme" })
        assertTrue(repository.mainsAnswersFlow.first().any { it.questionPrompt.contains("Federalism") })
        assertTrue(repository.currentAffairsFlow.first().any { it.title == "Finance Commission 16th" })
    }

    @Test
    fun roomDatabaseUsesNonDestructiveVersionedMigration() {
        val migration = com.example.data.db.DatabaseMigrations.MIGRATION_1_2
        assertEquals(1, migration.startVersion)
        assertEquals(2, migration.endVersion)
        migration.migrate(db.openHelper.writableDatabase)
    }

    @Test
    fun pdfImporterParsesQuestionsDeduplicatesAndTracksVerificationStatus() = runBlocking {
        repository.ensureInitialSeedData()
        val subjects = repository.subjectsFlow.first()
        val importer = com.example.data.pdf.PyqPdfImporter(context)

        val samplePageText = """
            1. भारत के संविधान की किस अनुसूची में दल-बदल विरोधी कानून का प्रावधान है?
            (a) आठवीं अनुसूची
            (b) दसवीं अनुसूची
            (c) ग्यारहवीं अनुसूची
            (d) बारहवीं अनुसूची
            उत्तर. (b) दसवीं अनुसूची 52वें संविधान संशोधन 1985 द्वारा जोड़ी गई।

            2. निम्नलिखित में से कौन-सी नदी डेल्टा नहीं बनाती है?
            (a) गोदावरी
            (b) कृष्णा
            (c) नर्मदा
            (d) कावेरी
        """.trimIndent()

        val parsed = importer.parseQuestionsFromPageText(
            pageText = samplePageText,
            pageNumber = 12,
            sourcePdfName = "test_upsc_pyq.pdf",
            defaultYear = 2019,
            subjects = subjects
        )
        assertEquals(2, parsed.size)
        assertEquals("B", parsed[0].correctOption)
        assertEquals("NOT_VERIFIED", parsed[0].verificationStatus)
        assertEquals("", parsed[1].correctOption)
        assertEquals("NOT_VERIFIED", parsed[1].verificationStatus)

        val entities = parsed.map { c ->
            com.example.data.db.PyqQuestionEntity(
                questionText = c.questionText,
                optionA = c.optionA,
                optionB = c.optionB,
                optionC = c.optionC,
                optionD = c.optionD,
                correctOption = c.correctOption,
                explanation = c.explanation,
                examYear = c.examYear,
                subjectId = c.suggestedSubjectId,
                sourcePdfName = c.sourcePdfName,
                sourcePageNumber = c.sourcePageNumber,
                verificationStatus = c.verificationStatus,
                needsReview = c.verificationStatus != "VERIFIED",
                contentHash = repository.computeQuestionHash(c.questionText, c.optionA, c.optionB)
            ) to emptyList<Long>()
        }

        val firstImport = repository.importValidatedPyqs(
            questionsWithMicrothemes = entities,
            sourcePdfName = "test_upsc_pyq.pdf",
            totalDetected = parsed.size,
            requiringReview = parsed.count { it.verificationStatus != "VERIFIED" },
            failedPagesCsv = ""
        )
        assertEquals(2, firstImport.importedCount)
        assertEquals(0, firstImport.duplicateCount)
        assertEquals(parsed.size, firstImport.requiringReview)

        val secondImport = repository.importValidatedPyqs(
            questionsWithMicrothemes = entities,
            sourcePdfName = "test_upsc_pyq.pdf",
            totalDetected = parsed.size,
            requiringReview = parsed.count { it.verificationStatus != "VERIFIED" },
            failedPagesCsv = ""
        )
        assertEquals(0, secondImport.importedCount)
        assertEquals(2, secondImport.duplicateCount)
    }

    @Test
    fun pyqPracticeSupportsYearSubjectAndMixModes() {
        val appRepo = (composeRule.activity.application as UpscApplication).repository
        runBlocking {
            appRepo.ensureInitialSeedData()
            val sId = appRepo.subjectsFlow.first().first().id
            appRepo.addManualPyq(
                PyqQuestionEntity(
                    questionText = "Sample Practice PYQ",
                    optionA = "Option A",
                    optionB = "Option B",
                    optionC = "Option C",
                    optionD = "Option D",
                    correctOption = "A",
                    examYear = 2024,
                    subjectId = sId,
                    contentHash = appRepo.computeQuestionHash("Sample Practice PYQ", "Option A", "Option B")
                ),
                emptyList()
            )
        }
        try {
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("nav_tab_pyq").assertIsDisplayed().performClick()
            composeRule.waitForIdle()

            // Launch Year-wise mode directly from PYQ Hub chip
            // DIAG: report on-screen bounds when the chip cannot be reached.
            val diag = runCatching {
                composeRule.onNodeWithTag("hub_practice_year_chip").performScrollTo().assertIsDisplayed().performClick()
            }
            if (diag.isFailure) {
                fun b(tag: String) = runCatching {
                    composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.toString()
                }.getOrElse { "missing: ${it.message?.take(80)}" }
                throw AssertionError(
                    "DIAG list=${b("pyq_hub_list")} practiceCard=${b("open_pyq_practice_btn")} " +
                        "yearChip=${b("hub_practice_year_chip")} mixChip=${b("hub_practice_mix_chip")} " +
                        "bankCard=${b("open_pyq_bank_btn")} importCard=${b("open_pyq_import_btn")}",
                    diag.exceptionOrNull()
                )
            }
            composeRule.waitForIdle()

            // Verify all 3 mode tabs are visible and switchable in Setup
            composeRule.onNodeWithTag("practice_mode_year").assertIsDisplayed()
            composeRule.onNodeWithTag("practice_mode_subject").assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("practice_mode_mix").assertIsDisplayed().performClick()
            composeRule.waitForIdle()

            // Scroll setup list to reveal the start button and ensure PYQ is loaded
            composeRule.onNodeWithTag("practice_setup_list")
                .performScrollToNode(hasTestTag("start_pyq_practice_btn"))
            composeRule.waitUntil(timeoutMillis = 10_000) {
                runCatching {
                    composeRule.onNodeWithTag("start_pyq_practice_btn").assertIsEnabled()
                    true
                }.getOrDefault(false)
            }
            composeRule.onNodeWithTag("start_pyq_practice_btn").performClick()
            composeRule.waitForIdle()

            // Verify practice question options render
            composeRule.onNodeWithTag("practice_option_A").assertIsDisplayed()
        } finally {
            runBlocking { appRepo.deleteAllPyqs() }
        }
    }

    @Test
    fun omrScorerHandlesOptionESkipBulkKeysAndPersistence() = runBlocking {
        repository.ensureInitialSeedData()

        val sheet = OmrSheetEntity(
            title = "GPSC Mock OMR",
            startQuestionNumber = 1,
            questionCount = 5,
            includeOptionE = true,
            treatEAsUnattempted = true,
            timerEnabled = true,
            durationMinutes = 10,
            elapsedSeconds = 120L,
            marksPerCorrect = 2.0,
            negativeMarksPerWrong = 0.5
        )
        val responses = mapOf(1 to "A", 2 to "B", 3 to "E", 4 to "D")
        val parsedKey = OmrCodecAndScorer.parseBulkAnswerKey(
            rawInput = "1:A 2:C 3:B 4:*",
            startNo = 1,
            questionCount = 5,
            includeOptionE = true
        )
        assertEquals(mapOf(1 to "A", 2 to "C", 3 to "B", 4 to "*"), parsedKey)

        val evaluated = OmrCodecAndScorer.applyEvaluation(
            sheet = sheet,
            responses = responses,
            answerKey = parsedKey,
            flagged = setOf(2),
            markEvaluatedIfKeyPresent = true
        )
        assertEquals("EVALUATED", evaluated.status)
        assertEquals(1, evaluated.correctCount)
        assertEquals(1, evaluated.incorrectCount)
        // Q3 marked E (skip), Q5 blank, Q4 cancelled (*) -> 2 unattempted
        assertEquals(2, evaluated.unattemptedCount)
        // +2.0 - 0.5 = 1.5; max = (5 - 1) * 2.0 = 8.0
        assertEquals(1.5, evaluated.marksObtained, 0.01)
        assertEquals(8.0, evaluated.maxMarks, 0.01)

        val id = repository.upsertOmrSheet(evaluated, logStudyTime = true)
        assertTrue(id > 0L)
        assertTrue(repository.omrSheetsFlow.first().any { it.id == id && it.title == "GPSC Mock OMR" })

        val backupJson = repository.exportBackupJson()
        assertTrue(backupJson.contains("GPSC Mock OMR"))
        repository.factoryResetAllData()
        assertTrue(repository.restoreFromBackupJson(backupJson).isSuccess)
        assertTrue(repository.omrSheetsFlow.first().any { it.title == "GPSC Mock OMR" })
    }

    @Test
    fun omrSheetUiCreatesFillsWithOptionEAndEvaluatesScore() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_pyq").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pyq_hub_list").performScrollToNode(hasTestTag("open_omr_sheet_btn"))
        composeRule.onNodeWithTag("open_omr_sheet_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Configure 5 MCQs with Option E and custom timing
        composeRule.onNodeWithTag("omr_setup_list").performScrollToNode(hasTestTag("omr_question_count_input"))
        composeRule.onNodeWithTag("omr_question_count_input").performTextReplacement("5")
        composeRule.onNodeWithTag("omr_setup_list").performScrollToNode(hasTestTag("omr_option_e_switch"))
        composeRule.onNodeWithTag("omr_option_e_switch").performClick()
        composeRule.onNodeWithTag("omr_setup_list").performScrollToNode(hasTestTag("omr_duration_input"))
        composeRule.onNodeWithTag("omr_duration_input").performTextReplacement("15")
        composeRule.onNodeWithTag("omr_setup_list").performScrollToNode(hasTestTag("create_start_omr_btn"))
        composeRule.onNodeWithTag("create_start_omr_btn").performClick()
        composeRule.waitForIdle()

        // Verify live timer and 5th option E bubble appear
        composeRule.onNodeWithTag("omr_timer_text").assertIsDisplayed()
        composeRule.onNodeWithTag("omr_bubble_1_A").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("omr_bubble_2_B").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("omr_bubble_list").performScrollToNode(hasTestTag("omr_row_3"))
        composeRule.onNodeWithTag("omr_bubble_3_E").assertIsDisplayed().performClick()

        // Submit OMR sheet and apply bulk answer key
        composeRule.onNodeWithTag("submit_omr_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("omr_bulk_key_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("omr_bulk_key_input").performTextInput("1:A 2:C")
        composeRule.onNodeWithTag("omr_apply_bulk_key_btn").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("omr_score_summary_text").assertIsDisplayed()
    }

    @Test
    fun roomMigration2To3PreservesExistingDataAndCreatesImportJobsTable() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE pyq_questions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, questionText TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE flashcard_decks (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE flashcards (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, deckId INTEGER NOT NULL, frontText TEXT NOT NULL, backText TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE pyq_import_reports (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, sourcePdfName TEXT NOT NULL)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val v2Db = helper.writableDatabase
        v2Db.execSQL("INSERT INTO pyq_questions (id, questionText) VALUES (42, 'Existing Legacy PYQ')")
        v2Db.execSQL("INSERT INTO flashcards (id, deckId, frontText, backText) VALUES (7, 1, 'Legacy Front', 'Legacy Back')")

        DatabaseMigrations.MIGRATION_2_3.migrate(v2Db)

        v2Db.query("SELECT questionText, examName, editHistoryJson FROM pyq_questions WHERE id = 42").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Existing Legacy PYQ", c.getString(0))
            assertEquals("UPSC", c.getString(1))
            assertEquals("[]", c.getString(2))
        }
        v2Db.query("SELECT frontText, cardType, isForgotten FROM flashcards WHERE id = 7").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Legacy Front", c.getString(0))
            assertEquals("QA", c.getString(1))
            assertEquals(0, c.getInt(2))
        }
        v2Db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='import_jobs'").use { c ->
            assertTrue(c.moveToFirst())
        }
        helper.close()
    }

    @Test
    fun offlinePyqParsersSupportMultilingualTextAndNeverFabricateMissingAnswers() = runBlocking {
        repository.ensureInitialSeedData()
        val subjects = repository.subjectsFlow.first()
        val microthemes = repository.microthemesFlow.first()

        assertEquals(18, FlashcardCardType.entries.size)
        assertEquals("GU", OfflineSubjectMapper.detectScriptLanguage("ભારતીય બંધારણ અને મૂળભૂત અધિકારો"))
        assertEquals("HI", OfflineSubjectMapper.detectScriptLanguage("भारत का संविधान और मौलिक अधिकार"))
        assertEquals("EN", OfflineSubjectMapper.detectScriptLanguage("Indian Constitution and Fundamental Rights"))

        val gujaratiSample = """
            1. ભારતીય બંધારણની કઈ કલમ હેઠળ જીવન અને વ્યક્તિગત સ્વાતંત્ર્યનું રક્ષણ છે?
            (a) કલમ 19
            (b) કલમ 21
            (c) કલમ 14
            (d) કલમ 32
            જવાબ: (b) કલમ 21 હેઠળ રક્ષણ મળે છે.

            2. નીચેનામાંથી કઈ નદી પશ્ચિમ તરફ વહે છે?
            (a) ગોદાવરી
            (b) કૃષ્ણા
            (c) નર્મદા
            (d) કાવેરી
        """.trimIndent()

        val drafts = OfflinePyqParsers.parseNormalBulkText(
            rawText = gujaratiSample,
            applyTextCleaner = true,
            defaultSourceLabel = "gujarati_test_2022.pdf",
            subjects = subjects,
            microthemes = microthemes
        )
        assertEquals(2, drafts.size)
        assertEquals("GU", drafts[0].detectedLanguage)
        assertEquals("B", drafts[0].correctOption)
        assertEquals(DraftStatus.SUCCESSFULLY_PARSED, drafts[0].status)
        assertTrue(drafts[0].questionText.contains("ભારતીય બંધારણ"))

        // Q2 has no answer key in source -> must stay empty and be marked MISSING_ANSWER
        assertEquals("", drafts[1].correctOption)
        assertEquals(DraftStatus.MISSING_ANSWER, drafts[1].status)
    }

    @Test
    fun pyqMoveMicrothemeAndEditHistoryPreserveIdsNotesAndOriginals() = runBlocking {
        repository.ensureInitialSeedData()
        val micros = repository.microthemesFlow.first()
        val m1 = micros[0]
        val m2 = micros[1]
        val hash = repository.computeQuestionHash("Original Question Stem", "Opt A", "Opt B")
        val otherHash = repository.computeQuestionHash("Other Question Stem", "Opt A", "Opt B")
        repository.importValidatedPyqs(
            questionsWithMicrothemes = listOf(
                PyqQuestionEntity(
                    questionText = "Original Question Stem",
                    originalText = "Original Question Stem Unchanged",
                    optionA = "Opt A",
                    optionB = "Opt B",
                    optionC = "Opt C",
                    optionD = "Opt D",
                    correctOption = "A",
                    personalNotes = "Important UPSC Note",
                    isBookmarked = true,
                    examYear = 2023,
                    subjectId = m1.subjectId,
                    contentHash = hash
                ) to listOf(m1.id),
                PyqQuestionEntity(
                    questionText = "Other Question Stem",
                    optionA = "Opt A",
                    optionB = "Opt B",
                    optionC = "Opt C",
                    optionD = "Opt D",
                    correctOption = "B",
                    examYear = 2022,
                    subjectId = m2.subjectId,
                    contentHash = otherHash
                ) to listOf(m2.id)
            ),
            sourcePdfName = "unit_test.pdf",
            totalDetected = 2,
            requiringReview = 0,
            failedPagesCsv = ""
        )
        val qId = repository.pyqQuestionsFlow.first().first { it.contentHash == hash }.id
        val otherQ = repository.pyqQuestionsFlow.first().first { it.id != qId }
        assertTrue(repository.createPyqLink(qId, otherQ.id, "Same Theme", "Keep link"))

        repository.moveQuestionToMicrotheme(qId, m1.id, m2.id)
        val linksAfterMove = repository.questionMicrothemeLinksFlow.first().filter { it.questionId == qId }
        assertFalse(linksAfterMove.any { it.microthemeId == m1.id })
        assertTrue(linksAfterMove.any { it.microthemeId == m2.id })

        val qLoaded = repository.pyqQuestionsFlow.first().first { it.id == qId }
        assertEquals("Important UPSC Note", qLoaded.personalNotes)
        assertTrue(qLoaded.isBookmarked)
        assertTrue(repository.pyqLinksFlow.first().any { it.sourceQuestionId == qId })

        repository.updateQuestionPreservingHistory(qLoaded.copy(questionText = "Edited Question Stem"))
        val qAfterEdit = repository.pyqQuestionsFlow.first().first { it.id == qId }
        assertEquals("Edited Question Stem", qAfterEdit.questionText)
        assertEquals("Original Question Stem Unchanged", qAfterEdit.originalText)
        assertTrue(qAfterEdit.editHistoryJson.contains("Edited"))
    }

    @Test
    fun flashcardMultiDeckLinkingAndForgottenToggleWorkWithoutDuplicatingCards() = runBlocking {
        val deck1 = repository.upsertDeck(FlashcardDeckEntity(title = "Primary Deck"))
        val deck2 = repository.upsertDeck(FlashcardDeckEntity(title = "Revision Deck"))
        val cardId = repository.upsertCard(
            FlashcardEntity(
                deckId = deck1,
                cardType = FlashcardCardType.MAP_BASED.code,
                frontText = "Strait of Hormuz",
                backText = "Connects Persian Gulf with Gulf of Oman",
                shortRevisionText = "Persian Gulf <-> Oman",
                originalText = "Strait of Hormuz connects Persian Gulf and Gulf of Oman"
            )
        )
        val card = repository.cardsFlow.first().first { it.id == cardId }
        repository.toggleCardForgotten(card)
        val afterToggle = repository.cardsFlow.first().first { it.id == cardId }
        assertTrue(afterToggle.isForgotten)

        repository.linkCardToDeck(afterToggle, deck2)
        val allCards = repository.cardsFlow.first()
        assertEquals(1, allCards.size)
        assertTrue(allCards.first().linkedDeckIdsCsv.split(",").contains(deck2.toString()))

        repository.unlinkCardFromDeck(allCards.first(), deck2)
        val afterUnlink = repository.cardsFlow.first().first { it.id == cardId }
        assertFalse(afterUnlink.linkedDeckIdsCsv.contains(deck2.toString()))
    }

    @Test
    fun importJobCrashRecoveryStoresResumesAndDeletesJobs() = runBlocking {
        val jobId = repository.upsertImportJob(
            ImportJobEntity(
                importTarget = "PYQ_OFFLINE",
                extractionMode = "STRUCTURED_TEXT",
                inputLanguage = "AUTO",
                outputLanguage = "ORIGINAL",
                sourceSummary = "upsc_gs1.pdf",
                sourceDescriptorsJson = "[]",
                pageRangeStart = 1,
                pageRangeEnd = 5,
                totalPages = 5,
                completedPages = 2,
                status = "PAUSED",
                stagedPreviewJson = "[]"
            )
        )
        assertTrue(jobId > 0L)
        val loaded = repository.getLatestRecoverableImportJob("PYQ_OFFLINE")
        assertNotNull(loaded)
        assertEquals(2, loaded?.completedPages)
        assertEquals("PAUSED", loaded?.status)

        repository.deleteImportJob(loaded!!)
        assertNull(repository.getLatestRecoverableImportJob("PYQ_OFFLINE"))
    }

    @Test
    fun pyqResultExporterCreatesValidPdfAndPngFiles() = runBlocking {
        repository.ensureInitialSeedData()
        val subjects = repository.subjectsFlow.first()
        val sId = subjects.first().id
        val seedQuestions = (1..4).map { idx ->
            PyqQuestionEntity(
                questionText = "Export Test Q$idx",
                optionA = "A",
                optionB = "B",
                optionC = "C",
                optionD = "D",
                correctOption = "A",
                examYear = 2024,
                subjectId = sId,
                contentHash = repository.computeQuestionHash("Export Test Q$idx", "A", "B")
            ) to emptyList<Long>()
        }
        repository.importValidatedPyqs(seedQuestions, "export_test.pdf", 4, 0, "")
        val questions = repository.pyqQuestionsFlow.first()
            .filter { it.questionText.startsWith("Export Test") }
        assertEquals(4, questions.size)
        val selections = mapOf(
            questions[0].id to questions[0].correctOption,
            questions[1].id to listOf("A", "B", "C", "D").first { !it.equals(questions[1].correctOption, true) }
        )
        val summary = PyqResultExporter.buildSummaryFromPractice(
            title = "Robolectric PYQ Mock",
            questions = questions,
            selectedOptions = selections,
            durationSeconds = 125L,
            subjects = subjects
        )
        assertEquals(4, summary.totalQuestions)
        assertEquals(2, summary.attempted)
        assertEquals(1, summary.correct)
        assertEquals(1, summary.incorrect)

        val pdfFile = PyqResultExporter.exportResultPdf(context, summary)
        val pngFile = PyqResultExporter.exportResultImage(context, summary)
        assertTrue(pdfFile.exists() && pdfFile.length() > 100L)
        assertTrue(pngFile.exists() && pngFile.length() > 100L)
        val pdfHeader = pdfFile.inputStream().use { ByteArray(4).also { b -> it.read(b) } }
        assertEquals("%PDF", String(pdfHeader))
        val pngHeader = pngFile.inputStream().use { ByteArray(4).also { b -> it.read(b) } }
        assertEquals(0x89.toByte(), pngHeader[0])
        assertEquals('P'.code.toByte(), pngHeader[1])
        assertEquals('N'.code.toByte(), pngHeader[2])
        assertEquals('G'.code.toByte(), pngHeader[3])
    }

    @Test
    fun offlinePyqImportCenterAndTabsLaunchCleanly() {
        val appRepo = (composeRule.activity.application as UpscApplication).repository
        runBlocking {
            // Wait out the app-start bundled seed so uiState flows query a stable DB
            // before tab-switch assertions depend on state propagation.
            appRepo.ensureInitialSeedData()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_pyq").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pyq_hub_list").performScrollToNode(hasTestTag("open_pyq_import_btn"))
        composeRule.onNodeWithTag("open_pyq_import_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pyq_import_screen_list").assertIsDisplayed()
        composeRule.onNodeWithTag("offline_tab_pdf_upload").assertIsDisplayed()
        composeRule.onNodeWithTag("offline_tab_bulk_text").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        // Poll: uiState propagation from the tab click can lag a frame behind waitForIdle.
        composeRule.waitUntil(timeoutMillis = 10_000) {
            runCatching {
                composeRule.onNodeWithTag("bulk_text_input_field").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("offline_tab_structured_text").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            runCatching {
                composeRule.onNodeWithTag("load_structured_sample_btn").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
    }

    @Test
    fun roomMigration4To5DropsTranslationTablesAndPreservesUserPyqs() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE pyq_questions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, questionText TEXT NOT NULL, optionA TEXT NOT NULL, optionB TEXT NOT NULL, optionC TEXT NOT NULL, optionD TEXT NOT NULL, contentHash TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE translated_documents (id INTEGER PRIMARY KEY NOT NULL)")
                        db.execSQL("CREATE TABLE translated_pages (id INTEGER PRIMARY KEY NOT NULL)")
                        db.execSQL("CREATE TABLE upsc_terminology_dictionary (id INTEGER PRIMARY KEY NOT NULL)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val v4Db = helper.writableDatabase
        v4Db.execSQL("INSERT INTO pyq_questions (id, questionText, optionA, optionB, optionC, optionD, contentHash) VALUES (10, 'Existing User PYQ', 'A1', 'B1', 'C1', 'D1', 'h10')")

        DatabaseMigrations.MIGRATION_4_5.migrate(v4Db)

        listOf("translated_documents", "translated_pages", "upsc_terminology_dictionary").forEach { table ->
            v4Db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$table'").use { c ->
                assertFalse("Table $table should be dropped after migration 4->5", c.moveToFirst())
            }
        }
        v4Db.query("SELECT questionText, examCategory, statementsJson, extraOptionsJson, additionalNotes FROM pyq_questions WHERE id = 10").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Existing User PYQ", c.getString(0))
            assertEquals("UPSC", c.getString(1))
            assertEquals("[]", c.getString(2))
            assertEquals("[]", c.getString(3))
            assertEquals("", c.getString(4))
        }
        helper.close()
    }

    @Test
    fun advancedPyqPracticeConfigTimersPauseAndNegativeMarkingWork() {
        val appRepo = (composeRule.activity.application as UpscApplication).repository
        runBlocking {
            appRepo.ensureInitialSeedData()
            // Practice-UI assertions assume a single short question on screen
            appRepo.deleteAllPyqs()
            val sId = appRepo.subjectsFlow.first().first().id
            val qId = appRepo.addManualPyq(
                PyqQuestionEntity(
                    questionText = "Advanced Config PYQ",
                    optionA = "Opt A",
                    optionB = "Opt B",
                    optionC = "Opt C",
                    optionD = "Opt D",
                    correctOption = "A",
                    examYear = 2024,
                    subjectId = sId,
                    contentHash = appRepo.computeQuestionHash("Advanced Config PYQ", "Opt A", "Opt B")
                ),
                emptyList()
            )
            val savedQ = appRepo.pyqQuestionsFlow.first().first { it.id == qId }
            val noNegSessionId = appRepo.savePracticeSession(
                title = "No Negative Check",
                mode = "PYQ_PRACTICE",
                subjectFilterId = sId,
                microthemeFilterId = null,
                yearFilter = 2024,
                questions = listOf(savedQ),
                selectedOptions = mapOf(savedQ.id to "B"),
                markedForReview = emptySet(),
                durationSeconds = 10L,
                startedAt = 1000L,
                negativeMarkingEnabled = false
            )
            val session = appRepo.practiceSessionsFlow.first().first { it.id == noNegSessionId }
            assertEquals(0.0, session.marksObtained, 0.001)
        }
        try {
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("nav_tab_pyq").assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("pyq_hub_list").performScrollToNode(hasTestTag("hub_practice_mix_chip"))
            composeRule.onNodeWithTag("hub_practice_mix_chip").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("practice_setup_list").performScrollToNode(hasTestTag("practice_preset_SPEED"))
            composeRule.onNodeWithTag("practice_preset_SPEED").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("practice_setup_list").performScrollToNode(hasTestTag("start_pyq_practice_btn"))
            composeRule.waitUntil(timeoutMillis = 10_000) {
                runCatching {
                    composeRule.onNodeWithTag("start_pyq_practice_btn").assertIsEnabled()
                    true
                }.getOrDefault(false)
            }
            composeRule.onNodeWithTag("start_pyq_practice_btn").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("practice_total_timer_text").assertIsDisplayed()
            composeRule.onNodeWithTag("practice_per_q_timer_text").assertIsDisplayed()
            composeRule.onNodeWithTag("practice_pause_resume_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("practice_resume_btn").assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("practice_option_A").assertIsDisplayed()
        } finally {
            runBlocking { appRepo.deleteAllPyqs() }
        }
    }

    @Test
    fun roomMigration8To9PreservesFoldersAndFilesAndAddsPdfThumbnailColumns() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE library_folders (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, parentFolderId INTEGER, subjectId INTEGER, isSystemDefault INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE library_files (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, folderId INTEGER NOT NULL, title TEXT NOT NULL, fileType TEXT NOT NULL, uriString TEXT NOT NULL, noteContent TEXT NOT NULL, subjectId INTEGER, microthemeId INTEGER, createdAt INTEGER NOT NULL)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val v8Db = helper.writableDatabase
        v8Db.execSQL("INSERT INTO library_folders (id, name, parentFolderId, subjectId, isSystemDefault, createdAt) VALUES (5, 'My NCERT Notes', NULL, 1, 0, 1000)")
        v8Db.execSQL("INSERT INTO library_files (id, folderId, title, fileType, uriString, noteContent, subjectId, microthemeId, createdAt) VALUES (12, 5, 'Laxmikanth_7th_Ed.pdf', 'PDF', 'content://test/laxmi.pdf', '', 1, NULL, 2000)")

        DatabaseMigrations.MIGRATION_8_9.migrate(v8Db)

        v8Db.query("SELECT name, sortOrder, isHidden, categoryGroup FROM library_folders WHERE id = 5").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("My NCERT Notes", c.getString(0))
            assertEquals(5, c.getInt(1))
            assertEquals(0, c.getInt(2))
            assertEquals("STUDY", c.getString(3))
        }
        v8Db.query("SELECT title, localFilePath, thumbnailPath, fileSizeBytes, pageCount, isFavorite FROM library_files WHERE id = 12").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Laxmikanth_7th_Ed.pdf", c.getString(0))
            assertEquals("", c.getString(1))
            assertEquals("", c.getString(2))
            assertEquals(0L, c.getLong(3))
            assertEquals(0, c.getInt(4))
            assertEquals(0, c.getInt(5))
        }
        helper.close()
    }

    @Test
    fun roomMigration9To10CreatesOfflineCapsulesStorage() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(9) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val v9Db = helper.writableDatabase

        DatabaseMigrations.MIGRATION_9_10.migrate(v9Db)

        v9Db.query("SELECT title, content, isPremium, isRead FROM capsules").use { cursor ->
            assertEquals(0, cursor.count)
        }
        v9Db.query("PRAGMA index_list(capsules)").use { cursor ->
            assertTrue(cursor.count >= 3)
        }
        helper.close()
    }

    @Test
    fun pdfCoverThumbnailAndOriginalFileNameSystemWorks() = runBlocking {
        repository.ensureInitialSeedData()
        val folderId = repository.upsertLibraryFolder(LibraryFolderEntity(name = "Polity Books"))
        val originalName = "ભારતીય બંધારણ_Polity (2024) #1.pdf"
        val samplePdf = File(context.cacheDir, originalName)

        // Generate real 2-page PDF with portrait 400x600 dimensions (2:3 aspect ratio) via PdfBox
        PDFBoxResourceLoader.init(context)
        PDDocument().use { doc ->
            listOf(1, 2).forEach { _ ->
                val page = PDPage(PDRectangle(400f, 600f))
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.setNonStrokingColor(0.2f, 0.35f, 0.85f)
                    cs.addRect(40f, 400f, 320f, 120f)
                    cs.fill()
                }
            }
            doc.save(samplePdf)
        }

        try {
            val res = repository.importPdfIntoFolder(
                folderId = folderId,
                uri = Uri.fromFile(samplePdf),
                duplicatePolicy = DuplicatePdfPolicy.KEEP_BOTH
            )
            val saved = res.savedFile
            assertNotNull("PDF import must persist LibraryFileEntity", saved)
            saved!!
            assertEquals("Exact original filename must stay untouched", originalName, saved.title)
            assertEquals(2, saved.pageCount)
            assertTrue(saved.fileSizeBytes > 0L)
            assertTrue("Local offline PDF copy must exist", File(saved.localFilePath).exists())
            assertTrue("Page-1 thumbnail file must be generated", File(saved.thumbnailPath).exists() && File(saved.thumbnailPath).length() > 0L)

            val thumbBitmap = BitmapFactory.decodeFile(saved.thumbnailPath)
            assertNotNull(thumbBitmap)
            val ratio = thumbBitmap!!.height.toFloat() / thumbBitmap.width.toFloat()
            assertEquals(1.5f, ratio, 0.1f)
            thumbBitmap.recycle()

            // Duplicate SKIP check
            val skipRes = repository.importPdfIntoFolder(folderId, Uri.fromFile(samplePdf), duplicatePolicy = DuplicatePdfPolicy.SKIP)
            assertTrue(skipRes.wasDuplicate)
            assertNull(skipRes.savedFile)

            // Favorite, Rename, Move & Delete artifact cleanup
            repository.toggleLibraryFileFavorite(saved)
            repository.renameLibraryFile(saved, "Polity_Renamed_2025.pdf")
            val updated = repository.libraryFilesFlow.first().first { it.id == saved.id }
            assertTrue(updated.isFavorite)
            assertEquals("Polity_Renamed_2025.pdf", updated.title)

            val otherFolder = repository.upsertLibraryFolder(LibraryFolderEntity(name = "Archive"))
            repository.moveLibraryFile(updated, otherFolder)
            assertEquals(otherFolder, repository.libraryFilesFlow.first().first { it.id == saved.id }.folderId)

            val localCopyPath = updated.localFilePath
            val thumbCopyPath = updated.thumbnailPath
            repository.deleteLibraryFile(updated)
            assertFalse(File(localCopyPath).exists())
            assertFalse(File(thumbCopyPath).exists())
        } finally {
            samplePdf.delete()
        }
    }

    @Test
    fun libraryFolderAdminMergeCycleGuardAndSubjectSyncWork() = runBlocking {
        repository.ensureInitialSeedData()
        val createdCount = repository.syncAllSubjectLibraryFolders()
        assertEquals(15, createdCount)
        assertEquals(0, repository.syncAllSubjectLibraryFolders())

        val parentId = repository.upsertLibraryFolder(LibraryFolderEntity(name = "Parent Folder"))
        val childId = repository.upsertLibraryFolder(LibraryFolderEntity(name = "Child Subfolder", parentFolderId = parentId))
        val targetId = repository.upsertLibraryFolder(LibraryFolderEntity(name = "Merged Target"))

        // Prevent moving folder into its own descendant
        assertFalse(repository.moveLibraryFolder(parentId, childId))

        // Add file inside source folder, then merge parentId -> targetId
        repository.upsertLibraryFile(LibraryFileEntity(folderId = parentId, title = "Note1", fileType = "NOTE", noteContent = "Body"))
        assertTrue(repository.mergeLibraryFolders(parentId, targetId))

        val foldersAfter = repository.libraryFoldersFlow.first()
        assertFalse(foldersAfter.any { it.id == parentId })
        assertEquals(targetId, foldersAfter.first { it.id == childId }.parentFolderId)
        val filesAfter = repository.libraryFilesFlow.first()
        assertEquals(targetId, filesAfter.first { it.title == "Note1" }.folderId)

        val targetFolder = foldersAfter.first { it.id == targetId }
        repository.toggleLibraryFolderHidden(targetFolder)
        assertTrue(repository.libraryFoldersFlow.first().first { it.id == targetId }.isHidden)
    }

    @Test
    fun leitnerCoreSubjectsAndMicrothemeFlashcardsWork() = runBlocking {
        repository.ensureInitialSeedData()
        val created = repository.ensureCoreSubjectLeitnerDecks()
        assertEquals(15, created)
        assertEquals(0, repository.ensureCoreSubjectLeitnerDecks())

        val subject = repository.subjectsFlow.first().first()
        val micro = repository.microthemesFlow.first().first { it.subjectId == subject.id }

        val cardId = repository.createFlashcardForMicrotheme(
            subjectId = subject.id,
            microthemeId = micro.id,
            frontText = "Kesavananda Bharati Case (1973)",
            backText = "Established Basic Structure Doctrine of Indian Constitution",
            notes = "13-judge bench"
        )
        assertTrue(cardId > 0L)
        val card = repository.cardsFlow.first().first { it.id == cardId }
        assertEquals(1, card.leitnerBox)
        assertEquals(subject.id, card.subjectId)
        assertEquals(micro.id, card.microthemeId)

        val (promoted, _) = repository.reviewFlashcard(card, "KNOWN")
        assertEquals(2, promoted.leitnerBox)
    }

    @Test
    fun libraryScreenAndFlashcardsLeitnerUiRenderCleanly() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_more").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Categorized MoreHub keeps all existing testTags visible and navigable
        composeRule.onNodeWithTag("more_item_mains_ai_evaluator").assertIsDisplayed()
        composeRule.onNodeWithTag("more_hub_list").performScrollToNode(hasTestTag("more_item_library"))
        composeRule.onNodeWithTag("more_item_library").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("library_main_list").assertIsDisplayed()
        composeRule.onNodeWithTag("library_sync_subject_folders_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("library_create_folder_btn").assertIsDisplayed()

        // Go back to MoreHub and open Flashcards
        composeRule.onNodeWithContentDescription("પાછા જાઓ").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_hub_list").performScrollToNode(hasTestTag("more_item_flashcards"))
        composeRule.onNodeWithTag("more_item_flashcards").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ensure_core_subject_decks_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("leitner_box_filter_1").assertIsDisplayed()
    }
}



