package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.seed.MicrothemeSeedData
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
import java.util.UUID

/**
 * Regression test for "I delete a subject, it works, but after updating the
 * app the subject is back". Root cause: `ensureBundledSubjects()` runs on
 * every startup and re-inserted any missing bundled subject — including ones
 * the user deliberately deleted. Deleting a bundled subject now records a
 * tombstone (preference, carried inside backups) that the seed backfill and
 * the CSAT backfill both respect.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DeletedSubjectStaysDeletedTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var repository: AppRepository
    private lateinit var testPrefsFile: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testPrefsFile = File(context.cacheDir, "deleted_subject_${UUID.randomUUID()}.preferences_pb")
        prefs = UserPreferencesRepository.createForTesting(testPrefsFile)
        repository = AppRepository(context, db, prefs)
        runBlocking { repository.ensureInitialSeedData() }
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    private suspend fun prelimsSubjectIds(): Set<Long> =
        repository.subjectsFlow.first().map { it.id }.toSet()

    @Test
    fun deletedBundledSubjectStaysDeletedAcrossReseed() = runBlocking {
        val victim = MicrothemeSeedData.subjects.first { it.id != MicrothemeSeedData.CSAT_SUBJECT_ID }
        val row = repository.subjectsFlow.first().first { it.id == victim.id }
        val beforeCount = prelimsSubjectIds().size

        repository.deleteSubject(row)
        assertFalse(victim.id in prelimsSubjectIds())

        // Simulate the next launch / app update: startup seeding runs again.
        repository.ensureInitialSeedData()
        assertFalse("deleted subject resurrected by seed backfill", victim.id in prelimsSubjectIds())
        assertEquals(beforeCount - 1, prelimsSubjectIds().size)
        assertTrue(victim.id in prefs.preferencesFlow.first().deletedBundledSubjectIdSet())
    }

    @Test
    fun deletedCsatSubjectStaysDeletedAcrossReseed() = runBlocking {
        val csatRow = repository.subjectsFlow.first().first { it.id == MicrothemeSeedData.CSAT_SUBJECT_ID }

        repository.deleteSubject(csatRow)
        assertFalse(MicrothemeSeedData.CSAT_SUBJECT_ID in prelimsSubjectIds())

        repository.ensureInitialSeedData()
        assertFalse(MicrothemeSeedData.CSAT_SUBJECT_ID in prelimsSubjectIds())
    }

    @Test
    fun tombstoneSurvivesBackupRestoreIntoFreshInstall() = runBlocking {
        val victim = MicrothemeSeedData.subjects.first { it.id != MicrothemeSeedData.CSAT_SUBJECT_ID }
        repository.deleteSubject(repository.subjectsFlow.first().first { it.id == victim.id })
        val backupJson = repository.exportBackupJson()
        assertTrue(backupJson.contains("deletedBundledSubjectIdsCsv"))

        // Fresh install: new empty DB + new prefs, restore the backup, then
        // run startup seeding like the first launch after reinstall would.
        val freshDb = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val freshPrefsFile = File(context.cacheDir, "deleted_subject_fresh_${UUID.randomUUID()}.preferences_pb")
        val freshPrefs = UserPreferencesRepository.createForTesting(freshPrefsFile)
        val freshRepository = AppRepository(context, freshDb, freshPrefs)
        try {
            assertTrue(freshRepository.restoreFromBackupJson(backupJson).isSuccess)
            assertTrue(
                victim.id in freshPrefs.preferencesFlow.first().deletedBundledSubjectIdSet()
            )
            freshRepository.ensureInitialSeedData()
            val ids = freshRepository.subjectsFlow.first().map { it.id }.toSet()
            assertFalse("deleted subject resurrected after restore + reseed", victim.id in ids)
        } finally {
            freshDb.close()
            freshPrefsFile.delete()
        }
    }
}
