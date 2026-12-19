package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.db.PyqDao
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.UpscDatabase
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.runBlocking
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
            db.pyqDao().insertQuestionIgnore(newQuestion)
            val afterInsert = readPaged(db.pyqDao())

            val report = JSONObject()
                .put("expectedRows", rows.size)
                .put("unboundedCount", unbounded.getOrNull()?.size ?: -1)
                .put("unboundedError", unbounded.exceptionOrNull()?.stackTraceToString().orEmpty())
                .put("pagedCount", paged.size)
                .put("afterInsertCount", afterInsert.size)
                .put("newQuestionVisible", afterInsert.any { it.contentHash == newQuestion.contentHash })
            File(outputDir, "report.json").writeText(report.toString(2))

            assertEquals(rows.size, paged.size)
            assertEquals(rows.size + 1, afterInsert.size)
            assertTrue(afterInsert.any { it.contentHash == newQuestion.contentHash })
        } finally {
            db.close()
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
