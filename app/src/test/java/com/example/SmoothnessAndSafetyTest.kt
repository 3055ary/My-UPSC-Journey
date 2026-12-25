package com.example

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.ui.launchSafe as uiLaunchSafe
import com.example.ui.viewmodel.launchSafe as viewModelLaunchSafe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Guards two things the app needs to stay smooth and alive:
 *
 * 1. A failing coroutine can never kill the process — neither in a ViewModel
 *    (`viewModelScope` has no exception handler, so an uncaught throw used to be fatal) nor
 *    in a screen's `rememberCoroutineScope`.
 * 2. The shared question-bank flow coalesces concurrent reads without ever showing stale
 *    data: several collectors at once all get the bank, and an insert is visible to the
 *    next collection (only overlapping reads are shared, so no invalidation is lost).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SmoothnessAndSafetyTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var repository: AppRepository
    private lateinit var prefsFile: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsFile = File(context.cacheDir, "smoothness_${UUID.randomUUID()}.preferences_pb")
        repository = AppRepository(context, db, UserPreferencesRepository.createForTesting(prefsFile))
    }

    @After
    fun tearDown() {
        db.close()
        prefsFile.delete()
    }

    @Test
    fun viewModelLaunchSafeKeepsTheAppAliveWhenTheBodyThrows() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        try {
            val viewModel = object : ViewModel() {}
            var laterWorkRan = false
            viewModel.viewModelLaunchSafe { throw IllegalStateException("database write failed") }
            viewModel.viewModelLaunchSafe { laterWorkRan = true }
            assertTrue(laterWorkRan)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun uiLaunchSafeKeepsTheScreenAliveWhenTheBodyThrows() {
        var laterWorkRan = false
        val scope = CoroutineScope(Dispatchers.Unconfined)
        scope.uiLaunchSafe { throw IOException("export failed") }
        scope.uiLaunchSafe { laterWorkRan = true }
        assertTrue(laterWorkRan)
    }

    @Test
    fun concurrentQuestionReadsAllSeeTheWholeBank() = runBlocking {
        db.pyqDao().insertQuestionsIgnore(sampleQuestions(6))

        val readers = List(3) {
            async(Dispatchers.Default) {
                withTimeout(20_000) { repository.pyqQuestionsFlow.first() }
            }
        }
        val results = readers.map { it.await() }
        results.forEach { assertEquals(6, it.size) }
    }

    @Test
    fun questionReadsAreNeverStaleAfterAnInsert() = runBlocking {
        db.pyqDao().insertQuestionsIgnore(sampleQuestions(2))
        assertEquals(2, withTimeout(20_000) { repository.pyqQuestionsFlow.first() }.size)

        db.pyqDao().insertQuestionsIgnore(sampleQuestions(1, startId = 90))
        assertEquals(3, withTimeout(20_000) { repository.pyqQuestionsFlow.first() }.size)
    }

    private fun sampleQuestions(count: Int, startId: Long = 1): List<PyqQuestionEntity> = List(count) { index ->
        val id = startId + index
        PyqQuestionEntity(
            questionText = "પ્રશ્ન $id",
            optionA = "A$id",
            optionB = "B$id",
            optionC = "C$id",
            optionD = "D$id",
            correctOption = "A",
            contentHash = "hash-$id-${UUID.randomUUID()}"
        )
    }
}
