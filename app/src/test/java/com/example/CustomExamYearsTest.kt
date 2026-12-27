package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.ui.screens.PyqAnalysisLogic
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
import java.util.UUID

/**
 * User-added exam years (added from the Syllabus screen's "+ વર્ષ ઉમેરો" pill):
 * they must show up in every year filter even before any question uses the
 * year, survive a backup + restore on a fresh install, and merging them
 * into the question-derived years must never change the question years'
 * own order or drop invalid entries.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CustomExamYearsTest {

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
        testPrefsFile = File(context.cacheDir, "custom_years_${UUID.randomUUID()}.preferences_pb")
        prefs = UserPreferencesRepository.createForTesting(testPrefsFile)
        repository = AppRepository(context, db, prefs)
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    @Test
    fun addedYearsAreRememberedDedupedAndRemovable() = runBlocking {
        prefs.addCustomExamYear(2027)
        prefs.addCustomExamYear(2026)
        prefs.addCustomExamYear(2027) // duplicate add is a no-op
        assertEquals(listOf(2027, 2026), prefs.preferencesFlow.first().customExamYearList())

        prefs.removeCustomExamYear(2026)
        assertEquals(listOf(2027), prefs.preferencesFlow.first().customExamYearList())

        prefs.removeCustomExamYear(2027)
        assertEquals(emptyList<Int>(), prefs.preferencesFlow.first().customExamYearList())
    }

    @Test
    fun mergedOptionsUnionQuestionAndCustomYears() {
        val merged = PyqAnalysisLogic.mergedYearOptions(
            questionYears = listOf(2025, 2024, 2024, 0, -1),
            customYears = listOf(2027, 2025)
        )
        assertEquals(listOf(2027, 2025, 2024), merged)
        assertEquals(
            listOf(2025, 2024),
            PyqAnalysisLogic.mergedYearOptions(listOf(2025, 2024), emptyList())
        )
        assertEquals(
            listOf(2027),
            PyqAnalysisLogic.mergedYearOptions(emptyList(), listOf(2027))
        )
    }

    @Test
    fun customYearsSurviveBackupRestoreAndMergeWithExisting() = runBlocking {
        prefs.addCustomExamYear(2027)
        val backupJson = repository.exportBackupJson()
        assertTrue(backupJson.contains("customExamYearsCsv"))

        // Fresh install that already has its own custom year: the restore must
        // bring back the backup's years without dropping the local one.
        val freshDb = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val freshPrefsFile = File(context.cacheDir, "custom_years_fresh_${UUID.randomUUID()}.preferences_pb")
        val freshPrefs = UserPreferencesRepository.createForTesting(freshPrefsFile)
        val freshRepository = AppRepository(context, freshDb, freshPrefs)
        try {
            freshPrefs.addCustomExamYear(2030)
            assertTrue(freshRepository.restoreFromBackupJson(backupJson).isSuccess)
            assertEquals(
                listOf(2030, 2027),
                freshPrefs.preferencesFlow.first().customExamYearList()
            )
        } finally {
            freshDb.close()
            freshPrefsFile.delete()
        }
    }
}
