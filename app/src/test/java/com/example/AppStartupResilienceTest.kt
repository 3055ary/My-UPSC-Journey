package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.flow.first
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
@Config(sdk = [36])
class AppStartupResilienceTest {

    @Test
    fun corruptedPreferencesAreRecoveredWithoutCrashingStartup() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.cacheDir, "corrupt_prefs_${System.nanoTime()}.preferences_pb")
        // Truncated protobuf: DataStore must replace it instead of crashing MainActivity.
        file.writeBytes(byteArrayOf(0x0A, 0x7F, 0x01, 0x02))
        try {
            val repository = UserPreferencesRepository.createForTesting(file)
            val initial = withTimeout(10_000) { repository.preferencesFlow.first() }
            assertEquals("વિદ્યાર્થી", initial.userName)

            repository.updateUserName("રિકવરી ટેસ્ટ")
            val updated = withTimeout(10_000) { repository.preferencesFlow.first() }
            assertEquals("રિકવરી ટેસ્ટ", updated.userName)
        } finally {
            file.delete()
        }
    }

    @Test
    fun firestoreErrorReportingDoesNotCrashWhenAuthIsUnavailable() {
        val result = handleFirestoreError(
            IllegalStateException("test network failure"),
            OperationType.GET,
            "test/path"
        )
        assertTrue(result.contains("test network failure"))
        assertTrue(result.contains("test/path"))
    }
}
