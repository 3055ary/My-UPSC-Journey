package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.UpscDatabase
import com.example.data.pdf.PyqPdfImporter
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.pyqimport.DraftStatus
import com.example.data.pyqimport.DuplicateResolution
import com.example.data.pyqimport.OfflineBulkTextCleaner
import com.example.data.pyqimport.OfflinePdfTextExtractor
import com.example.data.pyqimport.OfflinePyqParsers
import com.example.data.pyqimport.OfflineSubjectMapper
import com.example.data.repository.AppRepository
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
import java.io.File

/** Regression coverage for imports whose question numbers exceed three digits. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PyqLargeBankImportRegressionTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var repository: AppRepository
    private lateinit var preferencesFile: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        preferencesFile = File(context.cacheDir, "pyq_large_import_${java.util.UUID.randomUUID()}.preferences_pb")
        repository = AppRepository(
            context,
            db,
            UserPreferencesRepository.createForTesting(preferencesFile)
        )
    }

    @After
    fun tearDown() {
        db.close()
        preferencesFile.delete()
    }

    @Test
    fun legacyPdfQuestion1186IsImportedAfter1185ExistingRows() = runBlocking {
        val existingRows = (1..1185).map { index ->
            PyqQuestionEntity(
                questionText = "Existing question $index",
                optionA = "Existing A $index",
                optionB = "Existing B $index",
                optionC = "Existing C $index",
                optionD = "Existing D $index",
                correctOption = "A",
                examYear = 2024,
                contentHash = "existing-large-bank-hash-$index"
            )
        }
        existingRows.chunked(100).forEach { batch -> db.pyqDao().insertQuestionsIgnore(batch) }

        val parsed = PyqPdfImporter(context).parseQuestionsFromPageText(
            pageText = """
                1186. Which question was added after the existing bank?
                (a) First option
                (b) Second option
                (c) Third option
                (d) Fourth option
                Ans: (a)
            """.trimIndent(),
            pageNumber = 20,
            sourcePdfName = "additional_questions.pdf",
            defaultYear = 2025,
            subjects = emptyList()
        )
        val entities = parsed.map { candidate ->
            PyqQuestionEntity(
                questionText = candidate.questionText,
                optionA = candidate.optionA,
                optionB = candidate.optionB,
                optionC = candidate.optionC,
                optionD = candidate.optionD,
                correctOption = candidate.correctOption,
                explanation = candidate.explanation,
                examYear = candidate.examYear,
                subjectId = candidate.suggestedSubjectId,
                sourcePdfName = candidate.sourcePdfName,
                sourcePageNumber = candidate.sourcePageNumber,
                verificationStatus = candidate.verificationStatus,
                needsReview = candidate.verificationStatus != "VERIFIED",
                contentHash = repository.computeQuestionHash(
                    candidate.questionText,
                    candidate.optionA,
                    candidate.optionB
                )
            ) to emptyList<Long>()
        }

        val report = repository.importValidatedPyqs(
            questionsWithMicrothemes = entities,
            sourcePdfName = "additional_questions.pdf",
            totalDetected = parsed.size,
            requiringReview = parsed.count { it.verificationStatus != "VERIFIED" },
            failedPagesCsv = ""
        )

        // On the old parser this remains 1185 because question 1186 was never extracted.
        assertEquals(1186, repository.getAllPyqQuestionsSync().size)
        assertEquals(1, report.importedCount)
        assertEquals(1, parsed.size)
        assertEquals("Which question was added after the existing bank?", parsed.single().questionText)
        assertTrue(
            repository.pyqQuestionsFlow.first().any {
                it.questionText == "Which question was added after the existing bank?"
            }
        )
    }

    @Test
    fun offlineCleanerKeepsFourDigitQuestionBoundary() {
        val cleaned = OfflineBulkTextCleaner.cleanBulkText(
            """
                Previous question explanation
                1000) New question with a four-digit number
                (a) Option A
                (b) Option B
            """.trimIndent()
        )

        assertTrue(cleaned.contains("\n1000) New question with a four-digit number"))
    }

    @Test
    fun largeBatchKeepsDistinctSimilarQuestionSelectableButSkipsExactDuplicate() = runBlocking {
        val existingText = "Which of the following statements about the Indian Constitution is correct?"
        val existing = PyqQuestionEntity(
            id = 1L,
            questionText = existingText,
            optionA = "Existing A",
            optionB = "Existing B",
            optionC = "Existing C",
            optionD = "Existing D",
            correctOption = "A",
            examYear = 2024,
            contentHash = OfflineSubjectMapper.computeNormalizedHash(existingText, "Existing A", "Existing B")
        )
        val raw = buildString {
            for (index in 1..151) {
                val isExactDuplicate = index == 1
                val isDistinctSimilarQuestion = index == 151
                val questionText = when {
                    isExactDuplicate -> existingText
                    isDistinctSimilarQuestion ->
                        "Which of the following statements about the Indian Parliament is correct?"
                    else -> "Unique question $index about subject ${index * 17}?"
                }
                val optionA = if (isExactDuplicate) "Existing A" else "Option A $index"
                val optionB = if (isExactDuplicate) "Existing B" else "Option B $index"
                val optionC = if (isExactDuplicate) "Existing C" else "Option C $index"
                val optionD = if (isExactDuplicate) "Existing D" else "Option D $index"
                appendLine("Q$index. $questionText")
                appendLine("(a) $optionA")
                appendLine("(b) $optionB")
                appendLine("(c) $optionC")
                appendLine("(d) $optionD")
                appendLine("Ans: A")
                appendLine()
            }
        }

        val drafts = OfflinePyqParsers.parseNormalBulkText(
            rawText = raw,
            applyTextCleaner = false,
            defaultYear = 2024,
            existingQuestions = listOf(existing)
        )

        assertEquals(151, drafts.size)
        assertTrue(drafts.single { it.questionNumber == "1" }.isDuplicate)
        val distinct = drafts.single { it.questionNumber == "151" }
        assertFalse(distinct.isDuplicate)
        assertEquals(DraftStatus.SUCCESSFULLY_PARSED, distinct.status)
        assertTrue(distinct.selected)
    }

    @Test
    fun activeOfflinePdfRouteKeepsQuestion1186WhenBatchHasFastDuplicateIndex() = runBlocking {
        val firstExistingText =
            "Which of the following statements about the Indian Constitution is correct according to the latest official exam pattern?"
        val distinctText =
            "Which of the following statements about the Indian Parliament is correct according to the latest official exam pattern?"
        val existingRows = (1..1185).map { index ->
            val questionText = if (index == 1) {
                firstExistingText
            } else {
                "Existing question $index about subject ${index * 17}?"
            }
            val optionA = if (index == 1) "Existing A" else "Existing A $index"
            val optionB = if (index == 1) "Existing B" else "Existing B $index"
            PyqQuestionEntity(
                questionText = questionText,
                optionA = optionA,
                optionB = optionB,
                optionC = if (index == 1) "Existing C" else "Existing C $index",
                optionD = if (index == 1) "Existing D" else "Existing D $index",
                correctOption = "A",
                examYear = 2024,
                contentHash = OfflineSubjectMapper.computeNormalizedHash(questionText, optionA, optionB)
            )
        }
        existingRows.chunked(100).forEach { batch -> db.pyqDao().insertQuestionsIgnore(batch) }
        val existingSnapshot = repository.getAllPyqQuestionsSync()
        assertEquals(1185, existingSnapshot.size)

        val raw = buildString {
            for (index in 1..150) {
                val existing = existingRows[index - 1]
                appendLine("$index. ${existing.questionText}")
                appendLine("(a) ${existing.optionA}")
                appendLine("(b) ${existing.optionB}")
                appendLine("(c) ${existing.optionC}")
                appendLine("(d) ${existing.optionD}")
                appendLine("Ans: A")
                appendLine()
            }
            appendLine("1186. $distinctText")
            appendLine("(a) Existing A")
            appendLine("(b) New B")
            appendLine("(c) New C")
            appendLine("(d) New D")
            appendLine("Ans: A")
        }

        // This is the same PDF-text parser used by the offline import route. The
        // 151 blocks activate BatchDuplicateIndex; question 1186 is deliberately
        // similar to existing row 1 but is not an exact duplicate.
        val outcome = OfflinePdfTextExtractor(context).combinePagesAndParse(
            rawPageTexts = listOf(20 to raw),
            sourceName = "additional_questions.pdf",
            existingQuestions = existingSnapshot
        )

        assertEquals(151, outcome.drafts.size)
        val newDraft = outcome.drafts.single { it.questionNumber == "1186" }
        assertFalse(newDraft.isDuplicate)
        assertTrue(newDraft.selected)
        val fuzzyMatch = OfflineSubjectMapper.findDuplicateMatch(
            newDraft,
            existingSnapshot,
            emptyList()
        )
        assertTrue("Fixture must exercise the fuzzy duplicate path", fuzzyMatch != null)
        val skippedDuplicates = outcome.drafts.count {
            it.isDuplicate && it.duplicateResolution == DuplicateResolution.SKIP
        }
        assertEquals(150, skippedDuplicates)

        // Mirror saveSelectedOfflineDrafts(): only selected drafts are persisted.
        val items = outcome.drafts.filter { it.selected }.map { draft ->
            val verification = when {
                draft.status == DraftStatus.NEEDS_REVIEW || draft.status == DraftStatus.MISSING_OPTIONS ->
                    "NEEDS_REVIEW"
                draft.correctOption.isBlank() -> "NOT_VERIFIED"
                else -> "VERIFIED"
            }
            val entity = PyqQuestionEntity(
                questionText = draft.questionText.trim(),
                optionA = draft.optionA.trim(),
                optionB = draft.optionB.trim(),
                optionC = draft.optionC.trim(),
                optionD = draft.optionD.trim(),
                correctOption = draft.correctOption.trim(),
                explanation = draft.explanation.trim(),
                examYear = draft.examYear,
                subjectId = draft.subjectId,
                sourcePdfName = draft.sourceLabel.ifBlank { draft.importMode },
                sourcePageNumber = draft.pageNumber,
                verificationStatus = verification,
                needsReview = verification != "VERIFIED",
                contentHash = OfflineSubjectMapper.computeNormalizedHash(
                    draft.questionText,
                    draft.optionA,
                    draft.optionB
                ),
                examName = draft.examName.ifBlank { draft.examCategory },
                paper = draft.paper,
                topicName = draft.topicName.trim(),
                questionType = draft.questionType,
                originalLanguage = draft.detectedLanguage,
                originalText = draft.questionText.trim(),
                examCategory = draft.examCategory
            )
            Triple(
                entity,
                draft.suggestedMicrothemeIds,
                draft.isDuplicate && draft.duplicateResolution == DuplicateResolution.SAVE_SEPARATE
            )
        }
        assertEquals(1, items.size)

        val report = repository.importOfflinePyqsBatch(
            items = items,
            sourceSummary = "additional_questions.pdf",
            totalDetected = outcome.drafts.size,
            requiringReview = outcome.drafts.count { it.status != DraftStatus.SUCCESSFULLY_PARSED },
            skippedDuplicatesCount = skippedDuplicates,
            failedPagesCsv = "",
            extractionMode = "PDF_TEXT"
        )

        val finalRows = repository.getAllPyqQuestionsSync()
        assertEquals(1186, finalRows.size)
        assertEquals(1, report.importedCount)
        assertEquals(150, report.duplicateCount)
        val existingIds = existingSnapshot.mapTo(mutableSetOf()) { it.id }
        assertEquals(
            existingIds,
            finalRows.filter { it.id in existingIds }.mapTo(mutableSetOf()) { it.id }
        )
        assertTrue(finalRows.any { it.questionText == distinctText })
        val visibleRows = repository.pyqQuestionsFlow.first()
        assertEquals(1186, visibleRows.size)
        assertTrue(visibleRows.any { it.questionText == distinctText })
    }
}
