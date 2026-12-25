package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.SurvivalBackupPolicy
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.repository.SurvivalBackupOutcome
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

/**
 * Uninstall-proof survival backup: the decision policy, the fresh-install
 * detection, and the write-skip paths that must never touch MediaStore.
 * (The actual Downloads ZIP write/read is device MediaStore IO; the clone-ZIP
 * payload round-trip itself is covered by [ClonePackRoundTripTest].)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SurvivalBackupTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var prefsRepository: UserPreferencesRepository
    private lateinit var repository: AppRepository
    private lateinit var testPrefsFile: File

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testPrefsFile = File(context.cacheDir, "survival_prefs_${UUID.randomUUID()}.preferences_pb")
        prefsRepository = UserPreferencesRepository.createForTesting(testPrefsFile)
        repository = AppRepository(context, db, prefsRepository)
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    // ---------- Pure policy ----------

    @Test
    fun shouldWritePolicyMatrix() {
        val now = 100L * SurvivalBackupPolicy.REFRESH_INTERVAL_MS
        // Unchanged + recent + enabled -> skip
        assertFalse(
            SurvivalBackupPolicy.shouldWrite(
                fingerprintChanged = false,
                lastWriteAtMillis = now - 1000L,
                nowMillis = now,
                optOut = false,
                force = false
            )
        )
        // Changed data -> write
        assertTrue(
            SurvivalBackupPolicy.shouldWrite(
                fingerprintChanged = true,
                lastWriteAtMillis = now - 1000L,
                nowMillis = now,
                optOut = false,
                force = false
            )
        )
        // Opted out -> never write automatically, even when changed
        assertFalse(
            SurvivalBackupPolicy.shouldWrite(
                fingerprintChanged = true,
                lastWriteAtMillis = 0L,
                nowMillis = now,
                optOut = true,
                force = false
            )
        )
        // Manual force wins over opt-out
        assertTrue(
            SurvivalBackupPolicy.shouldWrite(
                fingerprintChanged = false,
                lastWriteAtMillis = now - 1000L,
                nowMillis = now,
                optOut = true,
                force = true
            )
        )
        // Daily refresh even without changes
        assertTrue(
            SurvivalBackupPolicy.shouldWrite(
                fingerprintChanged = false,
                lastWriteAtMillis = now - SurvivalBackupPolicy.REFRESH_INTERVAL_MS - 1L,
                nowMillis = now,
                optOut = false,
                force = false
            )
        )
    }

    @Test
    fun shouldRestorePolicyMatrix() {
        assertTrue(
            SurvivalBackupPolicy.shouldRestore(
                hasUserData = false,
                optOut = false,
                backupPresent = true
            )
        )
        assertFalse(
            SurvivalBackupPolicy.shouldRestore(
                hasUserData = true,
                optOut = false,
                backupPresent = true
            )
        )
        assertFalse(
            SurvivalBackupPolicy.shouldRestore(
                hasUserData = false,
                optOut = true,
                backupPresent = true
            )
        )
        assertFalse(
            SurvivalBackupPolicy.shouldRestore(
                hasUserData = false,
                optOut = false,
                backupPresent = false
            )
        )
    }

    // ---------- Repository behaviour (MediaStore-free paths) ----------

    @Test
    fun fingerprintAndUserDataDetectionTrackAddedQuestions() = runBlocking {
        repository.ensureInitialSeedData()

        assertFalse(
            "Seeded catalog alone must count as fresh (no user data)",
            repository.hasSurvivalUserData()
        )
        val before = repository.computeSurvivalFingerprint()

        val subjects = repository.subjectsFlow.first()
        val micros = repository.microthemesFlow.first()
        val s1 = subjects.first()
        val m1 = micros.first { it.subjectId == s1.id }
        repository.addManualPyq(
            PyqQuestionEntity(
                questionText = "Survival fingerprint Q",
                optionA = "A",
                optionB = "B",
                optionC = "C",
                optionD = "D",
                correctOption = "A",
                examYear = 2024,
                subjectId = s1.id,
                contentHash = repository.computeQuestionHash("Survival fingerprint Q", "A", "B")
            ),
            listOf(m1.id)
        )

        assertTrue(
            "A user-added question must flip the fresh-install detection",
            repository.hasSurvivalUserData()
        )
        assertNotEquals(before, repository.computeSurvivalFingerprint())
    }

    @Test
    fun optedOutWriteIsSkippedWithoutTouchingStorage() = runBlocking {
        repository.ensureInitialSeedData()
        prefsRepository.updateSurvivalBackupOptOut(true)

        val outcome = repository.writeSurvivalBackupIfNeeded().getOrThrow()
        assertEquals(SurvivalBackupOutcome.SkippedOptOut, outcome)
    }

    @Test
    fun unchangedDataWriteIsSkipped() = runBlocking {
        repository.ensureInitialSeedData()
        val fingerprint = repository.computeSurvivalFingerprint()
        prefsRepository.updateSurvivalBackupRecord(fingerprint, System.currentTimeMillis(), 123L)

        val outcome = repository.writeSurvivalBackupIfNeeded().getOrThrow()
        assertEquals(SurvivalBackupOutcome.SkippedUnchanged, outcome)
    }

    @Test
    fun freshRestoreRefusesWhenUserDataExistsOrOptedOut() = runBlocking {
        repository.ensureInitialSeedData()
        val subjects = repository.subjectsFlow.first()
        val micros = repository.microthemesFlow.first()
        val s1 = subjects.first()
        val m1 = micros.first { it.subjectId == s1.id }
        repository.addManualPyq(
            PyqQuestionEntity(
                questionText = "Existing user Q must block auto-restore",
                optionA = "A",
                optionB = "B",
                optionC = "C",
                optionD = "D",
                correctOption = "A",
                examYear = 2024,
                subjectId = s1.id,
                contentHash = repository.computeQuestionHash(
                    "Existing user Q must block auto-restore", "A", "B"
                )
            ),
            listOf(m1.id)
        )
        assertFalse(repository.restoreSurvivalBackupIfFreshInstall())

        // Opt-out (e.g. after factory reset on the same install) also blocks restore.
        val freshDb = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val freshPrefsFile =
                File(context.cacheDir, "survival_prefs_${UUID.randomUUID()}.preferences_pb")
            val freshPrefs = UserPreferencesRepository.createForTesting(freshPrefsFile)
            val freshRepo = AppRepository(context, freshDb, freshPrefs)
            freshRepo.ensureInitialSeedData()
            freshPrefs.updateSurvivalBackupOptOut(true)
            assertFalse(freshRepo.restoreSurvivalBackupIfFreshInstall())
            freshPrefsFile.delete()
        } finally {
            freshDb.close()
        }
        Unit
    }

    @Test
    fun sameLengthEditAndDeletionChangeFingerprint() = runBlocking {
        repository.ensureInitialSeedData()
        val subjects = repository.subjectsFlow.first()
        val micros = repository.microthemesFlow.first()
        val s1 = subjects.first()
        val m1 = micros.first { it.subjectId == s1.id }
        repository.addManualPyq(
            PyqQuestionEntity(
                questionText = "Edit/FingerprintAAAA",
                optionA = "A",
                optionB = "B",
                optionC = "C",
                optionD = "D",
                correctOption = "A",
                examYear = 2024,
                subjectId = s1.id,
                contentHash = repository.computeQuestionHash("Edit/FingerprintAAAA", "A", "B")
            ),
            listOf(m1.id)
        )
        val added = repository.pyqQuestionsFlow.first()
            .first { it.questionText == "Edit/FingerprintAAAA" }
        val afterAdd = repository.computeSurvivalFingerprint()

        // Same-length edit: row count and text lengths stay identical, only content changes.
        db.pyqDao().updateQuestion(added.copy(questionText = "Edit/FingerprintAAAB"))
        val afterEdit = repository.computeSurvivalFingerprint()
        assertNotEquals(
            "A same-length text edit must flip the fingerprint so the backup refreshes",
            afterAdd, afterEdit
        )

        // Deletion must flip it too, so a restore mirrors current state (no resurrected rows).
        db.pyqDao().deleteQuestion(added.copy(questionText = "Edit/FingerprintAAAB"))
        val afterDelete = repository.computeSurvivalFingerprint()
        assertNotEquals(afterEdit, afterDelete)
        assertFalse(repository.pyqQuestionsFlow.first().any { it.id == added.id })
    }
}
