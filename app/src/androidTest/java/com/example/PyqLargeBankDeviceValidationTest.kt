package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.db.PyqDao
import com.example.data.db.PyqImportReportEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File

/**
 * Records the old unbounded read beside the bounded read on Android itself.
 * Robolectric cannot establish Android CursorWindow behavior.
 */
@RunWith(AndroidJUnit4::class)
class PyqLargeBankDeviceValidationTest {

    @Test
    fun largeBankReadComparisonIsRecordedOnAndroid() = runBlocking {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        val outputDir = File(context.filesDir, "pdf_device_validation/pyq").apply {
            deleteRecursively()
            mkdirs()
        }
        val db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefsFile = File(context.cacheDir, "large_bank_device_${java.util.UUID.randomUUID()}.preferences_pb")
        val repository = AppRepository(
            context,
            db,
            UserPreferencesRepository.createForTesting(prefsFile)
        )
        try {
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
                    contentHash = "device-large-bank-hash-$index"
                )
            }
            rows.chunked(50).forEach { batch -> db.pyqDao().insertQuestionsIgnore(batch) }

            val unbounded = runCatching { db.pyqDao().getAllQuestionsSync() }
            val paged = readPaged(db.pyqDao())
            val newQuestion = PyqQuestionEntity(
                questionText = "A newly added question that must remain visible",
                optionA = "A",
                optionB = "B",
                optionC = "C",
                optionD = "D",
                examYear = 2025,
                contentHash = "device-large-bank-new-question"
            )
            val emissions = mutableListOf<List<PyqQuestionEntity>>()
            var importReport: PyqImportReportEntity? = null
            withTimeout(30_000) {
                repository.pyqQuestionsFlow.take(2).collect { value ->
                    emissions += value
                    if (emissions.size == 1) {
                        importReport = repository.importOfflinePyqsBatch(
                            items = listOf(Triple(newQuestion, emptyList(), false)),
                            sourceSummary = "device large bank regression",
                            totalDetected = 1,
                            requiringReview = 0,
                            skippedDuplicatesCount = 0,
                            failedPagesCsv = "",
                            extractionMode = "AUTO"
                        )
                    }
                }
            }
            val afterInsert = repository.getAllQuestionsSync()
            val unboundedAfterInsert = runCatching { db.pyqDao().getAllQuestionsSync() }
            val databaseCount = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM pyq_questions").use { cursor ->
                cursor.moveToFirst()
                cursor.getInt(0)
            }

            val report = JSONObject()
                .put("expectedRows", rows.size)
                .put("unboundedCount", unbounded.getOrNull()?.size ?: -1)
                .put("unboundedError", unbounded.exceptionOrNull()?.stackTraceToString().orEmpty())
                .put("pagedCount", paged.size)
                .put("afterInsertCount", afterInsert.size)
                .put("databaseCount", databaseCount)
                .put("unboundedAfterInsertCount", unboundedAfterInsert.getOrNull()?.size ?: -1)
                .put("unboundedAfterInsertError", unboundedAfterInsert.exceptionOrNull()?.stackTraceToString().orEmpty())
                .put("unboundedAfterInsertNewQuestionVisible", unboundedAfterInsert.getOrNull()?.any { it.contentHash == newQuestion.contentHash } == true)
                .put("newQuestionVisible", afterInsert.any { it.contentHash == newQuestion.contentHash })
                .put("flowEmissionCounts", JSONArray(emissions.map { it.size }))
                .put("flowNewQuestionVisible", emissions.lastOrNull()?.any { it.contentHash == newQuestion.contentHash } == true)
                .put("importedCount", importReport?.importedCount ?: -1)
                .put("duplicateCount", importReport?.duplicateCount ?: -1)
            File(outputDir, "report.json").writeText(report.toString(2))

            assertEquals(rows.size, paged.size)
            assertEquals(2, emissions.size)
            assertEquals(rows.size, emissions[0].size)
            assertEquals(rows.size + 1, emissions[1].size)
            assertEquals(rows.size + 1, afterInsert.size)
            assertEquals(rows.size + 1, databaseCount)
            assertTrue(afterInsert.any { it.contentHash == newQuestion.contentHash })
            assertEquals(1, importReport?.importedCount ?: -1)
            assertEquals(0, importReport?.duplicateCount ?: -1)
        } finally {
            db.close()
            prefsFile.delete()
        }
    }

    private suspend fun readPaged(dao: PyqDao): List<PyqQuestionEntity> {
        val result = mutableListOf<PyqQuestionEntity>()
        var offset = 0
        while (true) {
            val page = dao.getQuestionPageSync(limit = 50, offset = offset)
            result.addAll(page)
            if (page.size < 50) return result
            offset += page.size
        }
    }
}
