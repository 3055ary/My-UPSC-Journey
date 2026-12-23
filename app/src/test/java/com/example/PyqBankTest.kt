package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.seed.BundledSeedHashes
import com.example.data.seed.PyqBank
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
class PyqBankTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: UpscDatabase
    private lateinit var prefsFile: File
    private lateinit var preferences: UserPreferencesRepository
    private lateinit var repository: AppRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java).allowMainThreadQueries().build()
        prefsFile = File(context.cacheDir, "dyso_${System.nanoTime()}.preferences_pb")
        preferences = UserPreferencesRepository.createForTesting(prefsFile)
        repository = AppRepository(context, db, preferences)
    }

    @After
    fun tearDown() {
        db.close()
        prefsFile.delete()
    }

    private fun bank(bundle: PyqBank.Bundle) = PyqBank.parse(
        context.assets.open(bundle.assetPath).bufferedReader().use { it.readText() }
    )

    @Test
    fun assetsAreCompleteAndSurviveTheBundledSeedPurge() {
        val hashes = mutableListOf<String>()
        listOf(Triple(PyqBank.DYSO_2025, 200, 5), Triple(PyqBank.STI_2024, 197, 4))
            .forEach { (bundle, total, cancelled) ->
                val bank = bank(bundle)
                assertEquals(total, bank.questions.size)
                val known = bank.microthemes.map { it.subject to it.name }.toSet()
                assertTrue(bank.questions.all { (it.subject to it.microtheme) in known })
                assertEquals(cancelled, bank.questions.count { it.answer.isEmpty() })
                hashes += bank.questions.map { repository.computeQuestionHash(it.question, it.optionA, it.optionB) }
            }
        assertEquals(397, hashes.toSet().size)
        assertTrue(hashes.none { it in BundledSeedHashes.ALL })
    }

    @Test
    fun addsEveryQuestionOnceUnderItsExamAndDoesNotRestoreDeletions() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureBundledPyqBanks()

        val rows = repository.getAllPyqQuestionsSync()
        assertEquals(397, rows.size)
        assertEquals(200, rows.count { it.examName == "DY.SO." && it.examYear == 2025 })
        assertEquals(197, rows.count { it.examName == "STI" && it.examYear == 2024 })
        assertTrue(rows.all { it.subjectId != null && it.examId != null })
        val microthemes = repository.microthemesFlow.first()
        assertEquals(microthemes.size, microthemes.map { it.id }.toSet().size)
        assertEquals(microthemes.size, microthemes.map { it.subjectId to it.name }.toSet().size)
        assertEquals(1, repository.subjectsFlow.first().count { it.englishAlias == "Ancient and Medieval History" })

        repository.deleteAllPyqs()
        repository.ensureBundledPyqBanks()
        assertEquals(0, repository.getAllPyqQuestionsSync().size)
    }

    @Test
    fun anInstallThatAlreadyHasDysoOnlyReceivesSti() = runBlocking {
        repository.ensureInitialSeedData()
        preferences.updatePyqBankVersion(PyqBank.DYSO_2025.versionKey, PyqBank.DYSO_2025.version)
        repository.ensureBundledPyqBanks()

        val rows = repository.getAllPyqQuestionsSync()
        assertEquals(197, rows.size)
        assertTrue(rows.all { it.examName == "STI" })
    }
}
