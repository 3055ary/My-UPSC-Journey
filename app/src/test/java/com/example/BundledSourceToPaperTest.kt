package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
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
 * The five bundled papers used to stamp their label ("STI ADV 28/2024-25", "GPSC 05-2026",
 * …) into sourcePdfName — the editor's "સોર્સ / PDF" box. The label now belongs to the
 * paper name ("STI Prelims • STI ADV 28/2024-25") and sourcePdfName stays empty, leaving
 * the source box for the user's own import file names. These tests pin the new shape for
 * fresh installs and prove that rows stored by older builds are migrated in place on the
 * next startup seed pass (and on a bank re-run), exactly once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BundledSourceToPaperTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var repository: AppRepository
    private lateinit var testPrefsFile: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testPrefsFile = File(context.cacheDir, "bundled_paper_${UUID.randomUUID()}.preferences_pb")
        repository = AppRepository(context, db, UserPreferencesRepository.createForTesting(testPrefsFile))
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    @Test
    fun bundledPapersCarryTheirLabelInPaperNotInSource() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureDysoPyqBank()
        repository.ensureStiPyqBank()
        repository.ensureSti2026PyqBank()
        repository.ensureGpsc2026PyqBank()
        repository.ensureGpsc2025PyqBank()

        val rows = repository.getAllPyqQuestionsSync()
        assertEquals(1000, rows.size)
        val expectedPapers = listOf(
            Triple("STI", 2024, "STI Prelims • STI ADV 28/2024-25"),
            Triple("STI", 2026, "STI Prelims • STI ADV 27/2025-26"),
            Triple("GPSC", 2025, "GPSC Prelims • GPSC 240/2024-25"),
            Triple("GPSC", 2026, "GPSC Prelims • GPSC 05-2026"),
            Triple("DY.SO.", 2025, "DY.SO. Prelims • DY.SO. ADV-08")
        )
        expectedPapers.forEach { (exam, year, paper) ->
            val paperRows = rows.filter { it.examName == exam && it.examYear == year }
            assertEquals("$exam $year row count", 200, paperRows.size)
            assertTrue("$exam $year all in paper", paperRows.all { it.paper == paper })
            assertTrue("$exam $year source empty", paperRows.all { it.sourcePdfName.isBlank() })
        }
    }

    @Test
    fun legacyRowsAreMigratedByTheSeedPassExactlyOnce() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureStiPyqBank()
        val stiRows = repository.getAllPyqQuestionsSync().filter { it.examYear == 2024 }
        assertEquals(200, stiRows.size)

        // Put three rows back in the pre-fix shape an updated install still holds, plus
        // one row with the user's own import source, which must never be touched.
        val legacyIds = stiRows.take(3).map { it.id }
        stiRows.take(3).forEach { row ->
            db.pyqDao().updateQuestion(
                row.copy(paper = "STI Prelims", sourcePdfName = "STI ADV 28/2024-25")
            )
        }
        val customId = stiRows[3].id
        db.pyqDao().updateQuestion(
            stiRows[3].copy(paper = "મારું પેપર", sourcePdfName = "my-import.pdf")
        )

        repository.ensureInitialSeedData()

        legacyIds.forEach { id ->
            val migrated = db.pyqDao().getQuestionById(id)!!
            assertEquals("STI Prelims • STI ADV 28/2024-25", migrated.paper)
            assertEquals("", migrated.sourcePdfName)
        }
        val custom = db.pyqDao().getQuestionById(customId)!!
        assertEquals("મારું પેપર", custom.paper)
        assertEquals("my-import.pdf", custom.sourcePdfName)

        // Running the seed pass again must not append the label a second time.
        repository.ensureInitialSeedData()
        legacyIds.forEach { id ->
            assertEquals("STI Prelims • STI ADV 28/2024-25", db.pyqDao().getQuestionById(id)!!.paper)
        }
        assertEquals(200, repository.getAllPyqQuestionsSync().size)
    }

    @Test
    fun legacyRowsAreMigratedWhenTheBankReruns() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureStiPyqBank()
        val stiRows = repository.getAllPyqQuestionsSync().filter { it.examYear == 2024 }
        val legacyIds = stiRows.take(2).map { it.id }
        stiRows.take(2).forEach { row ->
            db.pyqDao().updateQuestion(
                row.copy(paper = "STI Prelims", sourcePdfName = "STI ADV 28/2024-25")
            )
        }

        // Force the bank insert to run again (as a future VERSION bump would).
        repository.preferencesRepository.updateStiBankVersion(2)
        repository.ensureStiPyqBank()

        assertEquals(200, repository.getAllPyqQuestionsSync().size)
        legacyIds.forEach { id ->
            val migrated = db.pyqDao().getQuestionById(id)!!
            assertEquals("STI Prelims • STI ADV 28/2024-25", migrated.paper)
            assertEquals("", migrated.sourcePdfName)
        }
    }

    @Test
    fun legacyCsatRowsAlsoMoveUpscCsatLabelFromSourceToPaper() = runBlocking {
        repository.ensureInitialSeedData()
        repository.ensureUpscCsatPyqBank()
        val csatRows = repository.getAllPyqQuestionsSync()
        assertEquals(874, csatRows.size)

        val target = csatRows.first { it.examYear == 2024 && it.paper.endsWith("Q. 4") }
        val legacyLabel = "UPSC CSAT 2024 | UPSC CSAT 11 YEARS(2014-2024) SOLVED Hindi | Q. 4"
        db.pyqDao().updateQuestion(
            target.copy(
                paper = "Prelims CSAT",
                sourcePdfName = legacyLabel,
                sourceBook = legacyLabel
            )
        )

        repository.ensureInitialSeedData()

        val allAfter = repository.getAllPyqQuestionsSync()
        assertEquals(874, allAfter.size)
        assertTrue(allAfter.all { it.paper.startsWith("Prelims CSAT • UPSC CSAT ") })
        assertTrue(allAfter.all { it.sourcePdfName.isBlank() && it.sourceBook.isBlank() })
        val after = db.pyqDao().getQuestionById(target.id)!!
        assertEquals("Prelims CSAT • $legacyLabel", after.paper)
        assertEquals("", after.sourcePdfName)
        assertEquals("", after.sourceBook)
    }
}
