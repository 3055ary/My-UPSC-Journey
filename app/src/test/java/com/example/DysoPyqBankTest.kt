package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.seed.BundledSeedHashes
import com.example.data.seed.DysoPyqBank
import java.io.File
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DysoPyqBankTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: UpscDatabase
    private lateinit var prefsFile: File
    private lateinit var repository: AppRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java).allowMainThreadQueries().build()
        prefsFile = File(context.cacheDir, "dyso_${System.nanoTime()}.preferences_pb")
        repository = AppRepository(context, db, UserPreferencesRepository.createForTesting(prefsFile))
    }

    @After
    fun tearDown() {
        db.close()
        prefsFile.delete()
    }

    private fun bank() = DysoPyqBank.parse(
        context.assets.open(DysoPyqBank.ASSET_PATH).bufferedReader().use { it.readText() }
    )

    @Test
    fun assetIsCompleteAndSurvivesTheBundledSeedPurge() {
        val bank = bank()
        assertEquals(200, bank.questions.size)
        val known = bank.microthemes.map { it.subject to it.name }.toSet()
        assertTrue(bank.questions.all { (it.subject to it.microtheme) in known })
        assertEquals(5, bank.questions.count { it.answer.isEmpty() })
        val hashes = bank.questions.map { repository.computeQuestionHash(it.question, it.optionA, it.optionB) }
        assertEquals(200, hashes.toSet().size)
        assertTrue(hashes.none { it in BundledSeedHashes.ALL })
    }

    @Test
    fun addsEveryQuestionOnceUnderDysoAndDoesNotRestoreDeletions() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureDysoPyqBank()

        val rows = repository.getAllPyqQuestionsSync()
        assertEquals(200, rows.size)
        assertTrue(rows.all { it.examName == "DY.SO." && it.examYear == 2025 })
        assertTrue(rows.all { it.subjectId != null && it.examId != null })
        val microthemes = repository.microthemesFlow.first()
        assertEquals(microthemes.size, microthemes.map { it.id }.toSet().size)
        assertEquals(1, repository.subjectsFlow.first().count { it.englishAlias == "Ancient and Medieval History" })

        repository.deleteAllPyqs()
        repository.ensureDysoPyqBank()
        assertEquals(0, repository.getAllPyqQuestionsSync().size)
    }
}
