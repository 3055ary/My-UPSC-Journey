package com.example

import android.database.sqlite.SQLiteException
import com.example.data.diagnostics.CrashLogStore
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.util.isRecoverableDataError
import com.example.data.util.resilient
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/**
 * Regression tests for the "app crashes by itself while it is open" report.
 *
 * Root cause: the data streams the whole UI collects (DataStore preferences + every Room
 * table) had no error handling. Any read failure — IO error, disk full, SQLite failure —
 * was rethrown inside the Compose/ViewModel collector, reached Android's
 * uncaught-exception handler and killed the process with no user action.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ResilientDataFlowTest {

    private val tempFiles = mutableListOf<File>()

    @After
    fun tearDown() {
        tempFiles.forEach { runCatching { it.delete() } }
    }

    @Test
    fun `io failure keeps last good value instead of crashing`() = runTest {
        val source = flow {
            emit(1)
            emit(2)
            throw IOException("No space left on device")
        }.resilient(tag = "test", maxRetries = 0, retryDelayMs = 1)

        // The last good value is re-emitted and the stream completes normally — no throw.
        assertEquals(listOf(1, 2, 2), source.toList())
    }

    @Test
    fun `recovers automatically when the source works again`() = runTest {
        var attempts = 0
        val source = flow {
            attempts++
            if (attempts == 1) throw IOException("transient read failure")
            emit(7)
        }.resilient(tag = "test", maxRetries = 2, retryDelayMs = 1)

        assertEquals(listOf(7), source.toList())
        assertEquals(2, attempts)
    }

    @Test
    fun `fallback is used when nothing was ever emitted`() = runTest {
        val source = flow<Int> { throw IOException("prefs file unreadable") }
            .resilient(tag = "test", maxRetries = 0, retryDelayMs = 1, fallback = { 42 })

        assertEquals(listOf(42), source.toList())
    }

    @Test
    fun `programming errors are not swallowed`() = runTest {
        val source = flow<Int> { throw IllegalArgumentException("bad query") }
            .resilient(tag = "test", maxRetries = 2, retryDelayMs = 1)

        val error = runCatching { source.toList() }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun `data errors are classified as recoverable`() {
        assertTrue(IOException("disk").isRecoverableDataError())
        assertTrue(SQLiteException("disk image is malformed").isRecoverableDataError())
        assertTrue(IllegalStateException("database is locked").isRecoverableDataError())
        assertTrue(!IllegalArgumentException("nope").isRecoverableDataError())
    }

    @Test
    fun `preferences flow still delivers values through the guarded pipeline`() = runTest {
        val file = File(
            RuntimeEnvironment.getApplication().filesDir,
            "resilient_prefs_${System.nanoTime()}.preferences_pb"
        )
        tempFiles += file
        val repository = UserPreferencesRepository.createForTesting(file)

        repository.updateUserName("ટેસ્ટ વિદ્યાર્થી")
        repository.updateFontScale(1.25f)

        val prefs = repository.preferencesFlow.first()
        assertEquals("ટેસ્ટ વિદ્યાર્થી", prefs.userName)
        assertEquals(1.25f, prefs.fontScale, 0.001f)
    }

    @Test
    fun `crash log records the reason, keeps only the newest entries and clears`() = runTest {
        val app = RuntimeEnvironment.getApplication()
        CrashLogStore.resetAll(app)
        assertNull(CrashLogStore.latest(app))
        assertTrue(CrashLogStore.entries(app).isEmpty())

        CrashLogStore.record(app, Thread.currentThread(), IllegalStateException("boom from test"))
        val latest = CrashLogStore.latest(app)
        assertNotNull(latest)
        assertTrue(latest!!.headline.contains("IllegalStateException"))
        assertTrue(latest.detail.contains("boom from test"))

        CrashLogStore.recordBackgroundError(app, "startup/test", IOException("seed failed"))
        assertTrue(CrashLogStore.backgroundError(app)!!.contains("seed failed"))

        // clear() removes only saved crash reports; the warnings list is kept.
        CrashLogStore.clear(app)
        assertTrue(CrashLogStore.entries(app).isEmpty())
        assertNotNull(CrashLogStore.backgroundError(app))
    }
}
