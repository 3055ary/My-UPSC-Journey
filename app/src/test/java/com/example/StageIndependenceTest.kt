package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

/**
 * Prelims and Mains must stay independent for the bulk year operations: moving or deleting
 * a year's PYQs in one stage must never touch the other stage's questions in that same year.
 * The stage of a question is its `stage` column, the same key the PYQ screens filter on.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StageIndependenceTest {

    private lateinit var db: UpscDatabase
    private lateinit var repository: AppRepository
    private lateinit var testPrefsFile: File

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testPrefsFile = File(context.cacheDir, "stage_indep_${UUID.randomUUID()}.preferences_pb")
        repository = AppRepository(context, db, UserPreferencesRepository.createForTesting(testPrefsFile))
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    private suspend fun addQuestion(text: String, stage: String, year: Int) {
        repository.addManualPyq(
            PyqQuestionEntity(
                questionText = text,
                optionA = "A", optionB = "B", optionC = "C", optionD = "D",
                correctOption = "A",
                examYear = year,
                stage = stage,
                contentHash = repository.computeQuestionHash(text, "A", "B")
            ),
            emptyList()
        )
    }

    private suspend fun stagesByText(): Map<String, String> =
        repository.pyqQuestionsFlow.first().associate { it.questionText to it.stage }

    @Test
    fun deletingPrelimsYearLeavesMainsQuestionsOfThatYear() = runBlocking {
        repository.deleteAllPyqs()
        addQuestion("prelims 2019", "PRELIMS", 2019)
        addQuestion("mains 2019", "MAINS", 2019)
        addQuestion("prelims 2020", "PRELIMS", 2020)

        repository.deletePyqsByExamYear(2019, mainsStage = false)

        assertEquals(mapOf("mains 2019" to "MAINS", "prelims 2020" to "PRELIMS"), stagesByText())
    }

    @Test
    fun deletingMainsYearLeavesPrelimsQuestionsOfThatYear() = runBlocking {
        repository.deleteAllPyqs()
        addQuestion("prelims 2019", "PRELIMS", 2019)
        addQuestion("mains 2019", "MAINS", 2019)

        repository.deletePyqsByExamYear(2019, mainsStage = true)

        assertEquals(mapOf("prelims 2019" to "PRELIMS"), stagesByText())
    }

    @Test
    fun movingPrelimsYearDoesNotMoveMainsQuestions() = runBlocking {
        repository.deleteAllPyqs()
        addQuestion("prelims 2019", "PRELIMS", 2019)
        addQuestion("mains 2019", "MAINS", 2019)

        repository.movePyqsExamYear(2019, 2021, mainsStage = false)

        val years = repository.pyqQuestionsFlow.first().associate { it.questionText to it.examYear }
        assertEquals(mapOf("prelims 2019" to 2021, "mains 2019" to 2019), years)
    }
}
