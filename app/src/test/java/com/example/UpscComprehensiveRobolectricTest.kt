package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
import com.example.data.db.LibraryFolderEntity
import com.example.data.db.MainsAnswerEntity
import com.example.data.db.OmrSheetEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.StudyTaskEntity
import com.example.data.db.TerminologyEntryEntity
import com.example.data.db.TopicEntity
import com.example.data.db.TranslatedDocumentEntity
import com.example.data.db.TranslatedPageEntity
import com.example.data.db.UpscDatabase
import com.example.data.export.PyqResultExporter
import com.example.data.importengine.ExtractionMode
import com.example.data.importengine.FlashcardCardType
import com.example.data.importengine.OutputLanguage
import com.example.data.importengine.UnifiedImportEngine
import com.example.data.omr.OmrCodecAndScorer
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.translator.DocumentTranslatorEngine
import com.example.data.translator.LayoutPreservationMode
import com.example.data.translator.TerminologySeedData
import com.example.data.translator.TranslatedPageBlock
import com.example.data.translator.TranslatedPdfAndTextExporter
import com.example.data.translator.TranslationQualityStatus
import com.example.data.translator.TranslatorVerificationEngine
import com.example.ui.components.DateTimeUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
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
@Config(sdk = [36])
class UpscComprehensiveRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var repository: AppRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = UserPreferencesRepository(context)
        repository = AppRepository(context, db, prefs)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun appLaunchesMainActivityAndNavigatesTopTabs() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_syllabus").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("open_all_microthemes_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_pyq").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("open_pyq_bank_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_analytics").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_more").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_item_flashcards").assertIsDisplayed()
    }

    @Test
    fun microthemesSeedExactCountsFromPdf() = runBlocking {
        repository.ensureInitialSeedData()

        val subjects = repository.subjectsFlow.first()
        val microthemes = repository.microthemesFlow.first()

        assertEquals(12, subjects.size)
        assertEquals(225, microthemes.size)
        assertEquals(1994, microthemes.sumOf { it.historicalQuestionCount })

        val expected = mapOf(
            "Polity" to (33 to 226),
            "Economics" to (28 to 273),
            "Geography" to (23 to 204),
            "Agriculture" to (9 to 83),
            "Modern History" to (16 to 153),
            "Environment" to (20 to 314),
            "International Relations" to (13 to 152),
            "Governance" to (15 to 115),
            "Art & Culture" to (34 to 179),
            "Science & Technology" to (23 to 231),
            "Off Topics" to (8 to 61),
            "Ethics" to (3 to 3)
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

        val questions = repository.pyqQuestionsFlow.first()
        assertTrue("Expected at least 1100 seeded PYQs, got ${questions.size}", questions.size >= 1100)
        val years = questions.map { it.examYear }.toSet()
        assertTrue("Expected all years 2013..2024, got $years", years.containsAll((2013..2024).toList()))
        val subjectIds = questions.map { it.subjectId }.toSet()
        assertTrue("Expected at least 8 subjects covered, got $subjectIds", subjectIds.size >= 8)

        // Verify re-running upgrade seed does not duplicate existing PYQs
        repository.preferencesRepository.updatePyqSeedVersion(1)
        repository.ensureInitialSeedData()
        assertEquals(questions.size, repository.pyqQuestionsFlow.first().size)

        val q1 = questions[0]
        val q2 = questions[1]
        val wrongOption = listOf("A", "B", "C", "D").first { !it.equals(q2.correctOption, true) }

        val sessionId = repository.savePracticeSession(
            title = "Test Session",
            mode = "PYQ_PRACTICE",
            subjectFilterId = q1.subjectId,
            microthemeFilterId = null,
            yearFilter = 2013,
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
    }

    @Test
    fun pyqLinkingPreventsDuplicatesAndUpdatesMicrothemeStats() = runBlocking {
        repository.ensureInitialSeedData()
        val questions = repository.pyqQuestionsFlow.first()
        val microthemes = repository.microthemesFlow.first()
        val existingLinks = repository.questionMicrothemeLinksFlow.first()
        val q1 = questions[0]
        val q2 = questions[1]
        val micro = microthemes.first { m -> existingLinks.none { it.questionId == q1.id && it.microthemeId == m.id } }
        val beforeStats = repository.microthemeStatsFlow.first().first { it.microthemeId == micro.id }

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
        assertEquals(beforeStats.linkedCount + 1, stats.linkedCount)
        assertEquals(beforeStats.attemptedCount + 1, stats.attemptedCount)
        assertEquals(beforeStats.correctCount + 1, stats.correctCount)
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
            createRevisionsIfTopic = true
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
        repository.addOrUpdateTopic(TopicEntity(subjectId = 1L, name = "Custom Federalism Topic"), scheduleRevisions = false)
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
        assertTrue(json.contains("Custom Federalism Topic"))
        assertTrue(json.contains("Cooperative Federalism"))
        assertTrue(json.contains("Finance Commission 16th"))

        repository.factoryResetAllData()
        assertTrue(repository.topicsFlow.first().isEmpty())
        assertTrue(repository.mainsAnswersFlow.first().isEmpty())

        val restoreResult = repository.restoreFromBackupJson(json)
        assertTrue(restoreResult.isSuccess)
        assertEquals(225, repository.microthemesFlow.first().size)
        assertTrue(repository.topicsFlow.first().any { it.name == "Custom Federalism Topic" })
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
        assertEquals("VERIFIED", parsed[0].verificationStatus)
        assertEquals("", parsed[1].correctOption)
        assertEquals("UNVERIFIED", parsed[1].verificationStatus)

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
        assertEquals(1, firstImport.requiringReview)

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
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_pyq").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Launch Year-wise mode directly from PYQ Hub chip
        composeRule.onNodeWithTag("hub_practice_year_chip").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Verify all 3 mode tabs are visible and switchable in Setup
        composeRule.onNodeWithTag("practice_mode_year").assertIsDisplayed()
        composeRule.onNodeWithTag("practice_mode_subject").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("practice_mode_mix").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Scroll setup list to reveal the start button and ensure seeded PYQs are loaded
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
    fun unifiedImportEngineMultilingualParsingAndAll18FlashcardTypes() = runBlocking {
        repository.ensureInitialSeedData()
        val subjects = repository.subjectsFlow.first()
        val microthemes = repository.microthemesFlow.first()

        assertEquals(18, FlashcardCardType.entries.size)
        assertEquals("GU", UnifiedImportEngine.detectScriptLanguage("ભારતીય બંધારણ અને મૂળભૂત અધિકારો"))
        assertEquals("HI", UnifiedImportEngine.detectScriptLanguage("भारत का संविधान और मौलिक अधिकार"))
        assertEquals("EN", UnifiedImportEngine.detectScriptLanguage("Indian Constitution and Fundamental Rights"))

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

        val drafts = UnifiedImportEngine.parsePyqsLocallyFromText(
            rawText = gujaratiSample,
            pageNumber = 4,
            sourceName = "gujarati_test_2022.pdf",
            mode = ExtractionMode.OCR,
            outputLang = OutputLanguage.ORIGINAL,
            subjects = subjects,
            microthemes = microthemes
        )
        assertEquals(2, drafts.size)
        assertEquals("GU", drafts[0].originalLanguage)
        assertEquals("B", drafts[0].officialAnswerOption)
        assertEquals("VERIFIED", drafts[0].verificationStatus)
        assertTrue(drafts[0].originalText.contains("ભારતીય બંધારણ"))

        // Q2 has no answer key in source -> must be NOT_VERIFIED and empty officialAnswerOption
        assertEquals("", drafts[1].officialAnswerOption)
        assertEquals("NOT_VERIFIED", drafts[1].verificationStatus)
        assertTrue(drafts[1].needsReview)

        val notesSample = """
            Article 21: Protection of Life and Personal Liberty under Part III of Indian Constitution
            1951 First Amendment: Added Ninth Schedule and land reform protections
        """.trimIndent()
        val fcDrafts = UnifiedImportEngine.parseStudyNotesToFlashcardsLocal(
            rawText = notesSample,
            pageNumber = 1,
            sourceName = "polity_notes.pdf",
            mode = ExtractionMode.AUTO,
            preferredType = FlashcardCardType.CONSTITUTIONAL_ARTICLES,
            outputLang = OutputLanguage.ORIGINAL,
            subjects = subjects,
            microthemes = microthemes
        )
        assertEquals(2, fcDrafts.size)
        assertEquals(FlashcardCardType.CONSTITUTIONAL_ARTICLES.code, fcDrafts[0].cardType)
        assertEquals("Article 21", fcDrafts[0].frontText)
        assertTrue(fcDrafts[0].originalText.contains("Article 21"))
    }

    @Test
    fun pyqMoveMicrothemeAndEditHistoryPreserveIdsNotesAndOriginals() = runBlocking {
        repository.ensureInitialSeedData()
        val micros = repository.microthemesFlow.first()
        val m1 = micros[0]
        val m2 = micros[1]
        val hash = repository.computeQuestionHash("Original Question Stem", "Opt A", "Opt B")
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
                ) to listOf(m1.id)
            ),
            sourcePdfName = "unit_test.pdf",
            totalDetected = 1,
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
                importTarget = "PYQ",
                extractionMode = ExtractionMode.WITHOUT_OCR.name,
                inputLanguage = "AUTO",
                outputLanguage = "GU",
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
        val loaded = repository.getLatestRecoverableImportJob("PYQ")
        assertNotNull(loaded)
        assertEquals(2, loaded?.completedPages)
        assertEquals("PAUSED", loaded?.status)

        repository.deleteImportJob(loaded!!)
        assertNull(repository.getLatestRecoverableImportJob("PYQ"))
    }

    @Test
    fun pyqResultExporterCreatesValidPdfAndPngFiles() = runBlocking {
        repository.ensureInitialSeedData()
        val subjects = repository.subjectsFlow.first()
        val questions = repository.pyqQuestionsFlow.first().take(4)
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
    fun unifiedPyqAndFlashcardsImportScreensLaunchCleanly() {
        composeRule.waitForIdle()
        // Navigate to PYQ Hub -> AI PYQ Import Screen
        composeRule.onNodeWithTag("nav_tab_pyq").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pyq_hub_list").performScrollToNode(hasTestTag("open_pyq_import_btn"))
        composeRule.onNodeWithTag("open_pyq_import_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pyq_import_screen_list").assertIsDisplayed()
        composeRule.onNodeWithTag("start_unified_pyq_import_btn").performScrollTo().assertIsDisplayed()

        // Return to top-level hub so bottom nav is visible, then navigate to More -> Flashcards -> Smart Flashcards Import Screen
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_more").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_item_flashcards").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("open_flashcards_import_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("flashcards_import_screen_list").assertIsDisplayed()
        composeRule.onNodeWithTag("start_unified_flashcard_import_btn").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun roomMigration3To4CreatesTranslatorAndDictionaryTables() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE subjects (id INTEGER PRIMARY KEY NOT NULL, name TEXT NOT NULL)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val v3Db = helper.writableDatabase
        v3Db.execSQL("INSERT INTO subjects (id, name) VALUES (1, 'Polity')")

        DatabaseMigrations.MIGRATION_3_4.migrate(v3Db)

        listOf("translated_documents", "translated_pages", "upsc_terminology_dictionary").forEach { table ->
            v3Db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$table'").use { c ->
                assertTrue("Missing table $table after migration 3->4", c.moveToFirst())
            }
        }
        v3Db.query("SELECT name FROM subjects WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Polity", c.getString(0))
        }
        helper.close()
    }

    @Test
    fun upscGujaratiDictionarySeedsAllSubjectsAndSupportsCustomCrud() = runBlocking {
        repository.ensureInitialSeedData()
        val seeded = repository.terminologyEntriesFlow.first()
        assertTrue("Expected >= 50 default UPSC terms, got ${seeded.size}", seeded.size >= 50)
        assertTrue(seeded.any { it.englishTerm == "Fundamental Rights" && it.gujaratiTerm.contains("મૂળભૂત અધિકારો") })
        assertTrue(seeded.any { it.englishTerm == "Judicial Review" && it.gujaratiTerm.contains("ન્યાયિક સમીક્ષા") })

        val id = repository.upsertTerminologyEntry(
            TerminologyEntryEntity(
                subjectCategory = "Indian Polity",
                englishTerm = "Doctrine of Severability",
                gujaratiTerm = "વિભાજ્યતાનો સિદ્ધાંત",
                includeEnglishInParentheses = true
            )
        )
        assertTrue(id > 0L)
        val updatedList = repository.terminologyEntriesFlow.first()
        val created = updatedList.first { it.id == id }
        assertEquals("વિભાજ્યતાનો સિદ્ધાંત", created.gujaratiTerm)

        repository.deleteTerminologyEntry(created)
        assertFalse(repository.terminologyEntriesFlow.first().any { it.id == id })
    }

    @Test
    fun translatorVerificationEngineValidatesNumbersGlossaryAndUnclearMarkers() = runBlocking {
        repository.ensureInitialSeedData()
        val dict = repository.getAllTerminologySync()

        val cleanResult = TranslatorVerificationEngine.verifyPage(
            originalText = "Fundamental Rights were adopted in 1950 with 6 categories.",
            translatedText = "મૂળભૂત અધિકારો (Fundamental Rights) ૧૯૫૦માં 6 શ્રેણીઓ સાથે અપનાવવામાં આવ્યા હતા.",
            blocks = listOf(
                TranslatedPageBlock(
                    blockType = "PARAGRAPH",
                    originalText = "Fundamental Rights...",
                    translatedText = "મૂળભૂત અધિકારો..."
                )
            ),
            unclearSegments = emptyList(),
            dictionary = dict,
            subjectCategory = "Constitution"
        )
        assertEquals(TranslationQualityStatus.VERIFIED_BY_CHECKS, cleanResult.status)

        val missingNumResult = TranslatorVerificationEngine.verifyPage(
            originalText = "The 42nd Amendment Act 1976 introduced Fundamental Duties.",
            translatedText = "સુધારા અધિનિયમ દ્વારા ફરજો ઉમેરવામાં આવી.",
            blocks = emptyList(),
            unclearSegments = emptyList(),
            dictionary = dict,
            subjectCategory = "Constitution"
        )
        assertEquals(TranslationQualityStatus.NEEDS_REVIEW, missingNumResult.status)

        val unclearResult = TranslatorVerificationEngine.verifyPage(
            originalText = "Article [અસ્પષ્ટ] provides protection.",
            translatedText = "કલમ [અસ્પષ્ટ] રક્ષણ આપે છે.",
            blocks = emptyList(),
            unclearSegments = listOf("blury number"),
            dictionary = dict,
            subjectCategory = "Constitution"
        )
        assertEquals(TranslationQualityStatus.UNCLEAR_SOURCE_TEXT, unclearResult.status)
    }

    @Test
    fun translatedPdfAndTextExporterGeneratesSearchableGujaratiPdfAndTextFiles() = runBlocking {
        val doc = TranslatedDocumentEntity(
            id = 99L,
            title = "Polity Chapter 3",
            sourceFileName = "laxmikanth_ch3.pdf",
            sourceFileType = "PDF",
            subjectCategory = "Indian Polity",
            layoutMode = LayoutPreservationMode.HIGH_FIDELITY.name,
            bothPageMode = true
        )
        val blocks = listOf(
            TranslatedPageBlock(
                blockType = "HEADING",
                originalText = "Salient Features of Constitution",
                translatedText = "બંધારણની મુખ્ય વિશેષતાઓ"
            ),
            TranslatedPageBlock(
                blockType = "PARAGRAPH",
                originalText = "Fundamental Rights are protected by Article 32.",
                translatedText = "મૂળભૂત અધિકારો (Fundamental Rights) કલમ 32 દ્વારા સુરક્ષિત છે."
            )
        )
        val page = TranslatedPageEntity(
            documentId = 99L,
            pageNumber = 1,
            originalText = "Salient Features of Constitution. Fundamental Rights are protected by Article 32.",
            translatedText = "બંધારણની મુખ્ય વિશેષતાઓ\nમૂળભૂત અધિકારો (Fundamental Rights) કલમ 32 દ્વારા સુરક્ષિત છે.",
            blocksJson = Json.encodeToString(blocks),
            qualityStatus = TranslationQualityStatus.VERIFIED_BY_CHECKS.name
        )

        val pdfResult = TranslatedPdfAndTextExporter.exportTranslatedPdf(
            context = context,
            document = doc,
            pages = listOf(page),
            layoutMode = LayoutPreservationMode.HIGH_FIDELITY,
            bothPageMode = true
        )
        assertTrue(pdfResult.file.exists() && pdfResult.file.length() > 200L)
        assertEquals(2, pdfResult.pageCountWritten) // Both Page: Original + Gujarati

        val pdfHeader = pdfResult.file.inputStream().use { ByteArray(4).also { b -> it.read(b) } }
        assertEquals("%PDF", String(pdfHeader))

        val (validFontsAndText, extracted) = TranslatedPdfAndTextExporter.verifyPdfTextAndFonts(pdfResult.file)
        assertTrue("Expected embedded font & extractable text in PDF", validFontsAndText)
        assertTrue("Expected Gujarati or heading text extracted from PDF, got: $extracted", extracted.contains("મૂળભૂત") || extracted.contains("Fundamental Rights"))

        val guTxt = TranslatedPdfAndTextExporter.exportGujaratiTextFile(context, doc, listOf(page))
        val biTxt = TranslatedPdfAndTextExporter.exportBilingualTextFile(context, doc, listOf(page))
        assertTrue(guTxt.exists() && guTxt.readText().contains("બંધારણની મુખ્ય વિશેષતાઓ"))
        assertTrue(biTxt.exists() && biTxt.readText().contains("Salient Features of Constitution"))
    }

    @Test
    fun translatorRangeParserAndCacheCleanupWorkProperly() {
        assertEquals(listOf(1, 2, 3, 4, 5), DocumentTranslatorEngine.parsePageRange("All", 5))
        assertEquals(listOf(2, 3, 4, 7, 9, 10), DocumentTranslatorEngine.parsePageRange("2-4, 7, 9-12", 10))

        val tmpDir = DocumentTranslatorEngine.tempProcessingDir(context)
        val tmpFile = File(tmpDir, "temp_page_test.jpg").apply { writeText("dummy") }
        assertTrue(tmpFile.exists())

        DocumentTranslatorEngine.cleanupTemporaryProcessingFiles(context)
        assertFalse(tmpFile.exists())
    }

    @Test
    fun granularDocumentDeletionRemovesOnlyRequestedTargetAndPreservesCompanion() = runBlocking {
        repository.ensureInitialSeedData()

        val origFile = File(DocumentTranslatorEngine.originalsDir(context), "orig_test.pdf").apply { writeText("pdf") }
        val guPdf = File(DocumentTranslatorEngine.outputsDir(context), "gu_test.pdf").apply { writeText("gu") }

        val docId = repository.upsertTranslatedDocument(
            TranslatedDocumentEntity(
                title = "Granular Delete Doc",
                sourceFileName = "orig_test.pdf",
                sourceFileType = "PDF",
                originalFilePath = origFile.absolutePath,
                translatedPdfPath = guPdf.absolutePath,
                hasOriginal = true,
                hasTranslated = true
            )
        )
        repository.upsertTranslatedPage(
            TranslatedPageEntity(
                documentId = docId,
                pageNumber = 1,
                originalText = "Original content",
                translatedText = "અનુવાદિત લખાણ"
            )
        )

        // Delete ONLY Original
        val doc1 = repository.getTranslatedDocumentSync(docId)!!
        repository.deleteTranslatedDocumentWithMode(doc1, "ORIGINAL_ONLY")
        assertFalse(origFile.exists())
        assertTrue(guPdf.exists())
        val afterOrigDelete = repository.getTranslatedDocumentSync(docId)!!
        assertFalse(afterOrigDelete.hasOriginal)
        assertTrue(afterOrigDelete.hasTranslated)

        // Send snippet to Flashcards & PYQs
        val fcId = repository.sendTranslatedSnippetToFlashcard("Preamble", "આમુખ (Preamble)", "Preamble", "Constitution", "orig_test.pdf", 1)
        assertTrue(fcId > 0L)
        assertTrue(repository.sendTranslatedSnippetToPyq("ભારતના બંધારણનું આમુખ કયા દેશે પ્રેરિત કર્યું?", "Preamble", "Constitution", "orig_test.pdf", 1))

        // Delete BOTH / remaining
        repository.deleteTranslatedDocumentWithMode(afterOrigDelete, "BOTH")
        assertFalse(guPdf.exists())
        assertNull(repository.getTranslatedDocumentSync(docId))
    }

    @Test
    fun documentTranslatorScreenAndTabsNavigateCleanly() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_more").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("more_item_translator").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("translator_upload_pdf_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("translator_upload_photo_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("translator_start_btn").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("translator_tab_library").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("translator_library_search").assertIsDisplayed()

        composeRule.onNodeWithTag("translator_tab_dictionary").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_dictionary_term_btn").assertIsDisplayed()
    }
}

