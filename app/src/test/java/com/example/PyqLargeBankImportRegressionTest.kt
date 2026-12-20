package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.UpscDatabase
import com.example.data.pdf.PyqPdfImporter
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.pyqimport.OfflineBulkTextCleaner
import com.example.data.repository.AppRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
}
