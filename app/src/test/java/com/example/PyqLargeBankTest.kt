package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.PyqImportReportEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PyqLargeBankTest {

    @Test
    fun completeLargeBankIsLoadedThroughPagesAndFlowRefreshes() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefsFile = File(context.cacheDir, "large_pyq_test_${java.util.UUID.randomUUID()}.preferences_pb")
        val repository = AppRepository(
            context,
            db,
            UserPreferencesRepository.createForTesting(prefsFile)
        )
        try {
            // Enough complete Gujarati content to exceed a 2 MB Android cursor window.
            val filler = "ગુજરાતી પ્રશ્નનો સંપૂર્ણ ટેક્સ્ટ અને સમજૂતી ".repeat(40)
            val rows = (1..1185).map { index ->
                PyqQuestionEntity(
                    questionText = "Question $index $filler",
                    optionA = "Option A $index",
                    optionB = "Option B $index",
                    optionC = "Option C $index",
                    optionD = "Option D $index",
                    correctOption = "A",
                    examYear = 2024,
                    contentHash = "large-bank-hash-$index"
                )
            }
            db.pyqDao().insertQuestionsIgnore(rows)

            val loaded = repository.getAllPyqQuestionsSync()
            assertEquals(rows.size, loaded.size)
            assertTrue(loaded.any { it.questionText.startsWith("Question 1185 ") })

            val newQuestion = PyqQuestionEntity(
                questionText = "A newly added question that must remain visible",
                optionA = "A",
                optionB = "B",
                optionC = "C",
                optionD = "D",
                examYear = 2025,
                contentHash = "large-bank-new-question"
            )
            val emissions = mutableListOf<List<PyqQuestionEntity>>()
            var importReport: PyqImportReportEntity? = null
            withTimeout(10_000) {
                repository.pyqQuestionsFlow.take(2).collect { value ->
                    emissions += value
                    if (emissions.size == 1) {
                        // Import while this same subscriber is active; a fresh first()
                        // would not prove that the existing list refreshes after import.
                        importReport = repository.importOfflinePyqsBatch(
                            items = listOf(Triple(newQuestion, emptyList(), false)),
                            sourceSummary = "large bank regression",
                            totalDetected = 1,
                            requiringReview = 0,
                            skippedDuplicatesCount = 0,
                            failedPagesCsv = "",
                            extractionMode = "AUTO"
                        )
                    }
                }
            }

            assertEquals(2, emissions.size)
            assertEquals(rows.size, emissions[0].size)
            assertEquals(rows.size + 1, emissions[1].size)
            assertTrue(emissions[1].any { it.contentHash == "large-bank-new-question" })
            assertEquals(1, importReport?.importedCount ?: -1)
            assertEquals(0, importReport?.duplicateCount ?: -1)
            assertEquals(rows.size + 1, repository.getAllPyqQuestionsSync().size)
        } finally {
            db.close()
            prefsFile.delete()
        }
    }
}
