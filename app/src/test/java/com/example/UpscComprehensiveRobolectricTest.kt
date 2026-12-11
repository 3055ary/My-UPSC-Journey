package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.CurrentAffairsEntity
import com.example.data.db.FlashcardDeckEntity
import com.example.data.db.FlashcardEntity
import com.example.data.db.LibraryFolderEntity
import com.example.data.db.MainsAnswerEntity
import com.example.data.db.OmrSheetEntity
import com.example.data.db.StudyTaskEntity
import com.example.data.db.TopicEntity
import com.example.data.db.UpscDatabase
import com.example.data.omr.OmrCodecAndScorer
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.ui.components.DateTimeUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
