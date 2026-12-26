package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.UpscDatabase
import com.example.data.diagnostics.AppSelfRepair
import com.example.data.diagnostics.CrashLogStore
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
 * Pins the auto-repair bot: orphan rows and broken stages are cleaned by
 * the core SQL pass (idempotently), and a tombstoned bundled subject that
 * somehow reappeared is removed again through the full repair run.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppSelfRepairTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    // ---------- Part A: core SQL repairs on a bare SQLite database ----------

    @Test
    fun coreSqlRemovesOrphansAndFixesStages() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE subjects (id INTEGER PRIMARY KEY NOT NULL)")
                        db.execSQL("CREATE TABLE microthemes (id INTEGER PRIMARY KEY NOT NULL, subjectId INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE pyq_questions (id INTEGER PRIMARY KEY NOT NULL, stage TEXT NOT NULL)")
                        db.execSQL(
                            "CREATE TABLE question_microtheme_links (questionId INTEGER NOT NULL, microthemeId INTEGER NOT NULL, " +
                                "PRIMARY KEY(questionId, microthemeId))"
                        )
                        db.execSQL(
                            "CREATE TABLE pyq_links (id INTEGER PRIMARY KEY NOT NULL, " +
                                "sourceQuestionId INTEGER NOT NULL, targetQuestionId INTEGER NOT NULL)"
                        )
                        db.execSQL("INSERT INTO subjects VALUES (1)")
                        db.execSQL("INSERT INTO microthemes VALUES (10, 1)") // valid
                        db.execSQL("INSERT INTO microthemes VALUES (11, 999)") // orphan subject
                        db.execSQL("INSERT INTO pyq_questions VALUES (100, 'PRELIMS')")
                        db.execSQL("INSERT INTO pyq_questions VALUES (101, '')") // blank stage
                        db.execSQL("INSERT INTO pyq_questions VALUES (102, 'prelims')") // wrong case
                        db.execSQL("INSERT INTO pyq_questions VALUES (103, 'mains')") // wrong case
                        db.execSQL("INSERT INTO pyq_questions VALUES (104, 'MAINS')")
                        db.execSQL("INSERT INTO question_microtheme_links VALUES (100, 10)") // valid
                        db.execSQL("INSERT INTO question_microtheme_links VALUES (9999, 10)") // orphan question
                        db.execSQL("INSERT INTO question_microtheme_links VALUES (100, 8888)") // orphan microtheme
                        db.execSQL("INSERT INTO question_microtheme_links VALUES (100, 11)") // link to orphan microtheme
                        db.execSQL("INSERT INTO pyq_links VALUES (1, 100, 101)") // valid
                        db.execSQL("INSERT INTO pyq_links VALUES (2, 100, 9999)") // orphan target
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        try {
            val sqlite = helper.writableDatabase
            val lines = mutableListOf<String>()
            val fixes = AppSelfRepair.runCoreSql(sqlite, lines)

            // 2 orphan links + 1 orphan pyq_link + 1 orphan microtheme + 3 stage fixes.
            assertEquals(7, fixes)
            assertEquals(4, lines.size)

            assertEquals(listOf(100L to 10L), queryLinks(sqlite))
            assertEquals(listOf(10L), queryIds(sqlite, "SELECT id FROM microthemes ORDER BY id"))
            assertEquals(listOf(1L), queryIds(sqlite, "SELECT id FROM pyq_links ORDER BY id"))
            assertEquals("PRELIMS", queryStage(sqlite, 101))
            assertEquals("PRELIMS", queryStage(sqlite, 102))
            assertEquals("MAINS", queryStage(sqlite, 103))
            assertEquals("MAINS", queryStage(sqlite, 104))

            // Idempotent: a second pass on the healed database fixes nothing.
            val secondLines = mutableListOf<String>()
            assertEquals(0, AppSelfRepair.runCoreSql(sqlite, secondLines))
            assertTrue(secondLines.isEmpty())
        } finally {
            helper.close()
        }
    }

    private fun queryLinks(sqlite: SupportSQLiteDatabase): List<Pair<Long, Long>> =
        sqlite.query("SELECT questionId, microthemeId FROM question_microtheme_links ORDER BY questionId, microthemeId")
            .use { cursor ->
                val out = mutableListOf<Pair<Long, Long>>()
                while (cursor.moveToNext()) out += cursor.getLong(0) to cursor.getLong(1)
                out
            }

    private fun queryIds(sqlite: SupportSQLiteDatabase, sql: String): List<Long> =
        sqlite.query(sql).use { cursor ->
            val out = mutableListOf<Long>()
            while (cursor.moveToNext()) out += cursor.getLong(0)
            out
        }

    private fun queryStage(sqlite: SupportSQLiteDatabase, questionId: Long): String =
        sqlite.query("SELECT stage FROM pyq_questions WHERE id = $questionId").use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else "<missing>"
        }

    // ---------- Part B: full repair run removes resurrected tombstoned subject ----------

    private lateinit var db: UpscDatabase
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var repository: AppRepository
    private lateinit var testPrefsFile: File

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testPrefsFile = File(context.cacheDir, "self_repair_${UUID.randomUUID()}.preferences_pb")
        prefs = UserPreferencesRepository.createForTesting(testPrefsFile)
        repository = AppRepository(context, db, prefs)
        runBlocking { repository.ensureInitialSeedData() }
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    @Test
    fun fullRunRemovesTombstonedSubjectAndRecordsOutcome() = runBlocking {
        val victim = MicrothemeSeedData.subjects.first { it.id != MicrothemeSeedData.CSAT_SUBJECT_ID }
        assertTrue(repository.subjectsFlow.first().any { it.id == victim.id })

        // Simulate a resurrection: the tombstone exists but the row is back
        // (e.g. an older seed backfill re-inserted it before this fix).
        prefs.updateDeletedBundledSubjectIds(setOf(victim.id))

        val repair = AppSelfRepair(context, db, repository) {
            prefs.preferencesFlow.first().deletedBundledSubjectIdSet()
        }
        val result = repair.run()

        assertFalse(
            "tombstoned subject still present after auto-repair",
            repository.subjectsFlow.first().any { it.id == victim.id }
        )
        assertTrue("expected at least the tombstone fix, lines=${result.lines}", result.totalFixes >= 1)
        assertTrue(result.summary().contains("કુલ સુધારા"))

        // Outcome persisted for the diagnostics report/UI.
        assertTrue(CrashLogStore.lastRepairTimestamp(context) > 0)
        assertTrue(CrashLogStore.lastRepairSummary(context).orEmpty().contains("કુલ સુધારા"))

        // Healthy database: second run fixes nothing.
        val second = repair.run()
        assertEquals(0, second.totalFixes)
    }
}
