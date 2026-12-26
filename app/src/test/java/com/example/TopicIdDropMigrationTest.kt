package com.example

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.DatabaseMigrations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression test for the startup crash on upgrade: the v16→v17 migration
 * merged topics into microthemes and cleared `topicId` values, but never
 * dropped the `topicId` columns themselves. Room validates the migrated
 * schema against the entities (which no longer have `topicId`) on open, so
 * every v15/v16 → v17 upgrade died on launch with "Migration didn't properly
 * handle …" while fresh installs worked. v18 must leave the eight tables
 * topicId-free with their data (and the merge itself) intact.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TopicIdDropMigrationTest {

    private fun columnsOf(db: SupportSQLiteDatabase, table: String): List<String> {
        val names = mutableListOf<String>()
        db.query("PRAGMA table_info(`$table`)", arrayOf<Any?>()).use { cursor ->
            val nameColumn = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) names.add(cursor.getString(nameColumn))
        }
        return names
    }

    private fun tableExists(db: SupportSQLiteDatabase, table: String): Boolean {
        db.query(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name = ?",
            arrayOf<Any?>(table)
        ).use { cursor -> return cursor.moveToFirst() }
    }

    /** A minimal v16-shaped database (columns the migrations actually touch). */
    private fun createV16Database(withTopicId: Boolean): Pair<SupportSQLiteOpenHelper, SupportSQLiteDatabase> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val topicIdCol = if (withTopicId) ", topicId INTEGER" else ""
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(16) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE subjects (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "name TEXT NOT NULL DEFAULT '', gujaratiName TEXT NOT NULL DEFAULT '', " +
                                "paperTag TEXT, colorHex TEXT, sortOrder INTEGER NOT NULL DEFAULT 0, " +
                                "isCustom INTEGER NOT NULL DEFAULT 0, expectedMicrothemesCount INTEGER NOT NULL DEFAULT 0, " +
                                "expectedHistoricalQsCount INTEGER NOT NULL DEFAULT 0, examId INTEGER, " +
                                "englishAlias TEXT NOT NULL DEFAULT '')"
                        )
                        db.execSQL(
                            "CREATE TABLE microthemes (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "subjectId INTEGER NOT NULL, srNo INTEGER NOT NULL, name TEXT NOT NULL DEFAULT '', " +
                                "historicalQuestionCount INTEGER NOT NULL DEFAULT 0, notes TEXT NOT NULL DEFAULT '', " +
                                "isBookmarked INTEGER NOT NULL DEFAULT 0, isMastered INTEGER NOT NULL DEFAULT 0, " +
                                "isCustom INTEGER NOT NULL DEFAULT 0, englishAlias TEXT NOT NULL DEFAULT '')"
                        )
                        db.execSQL(
                            "CREATE TABLE topics (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "subjectId INTEGER NOT NULL, name TEXT NOT NULL DEFAULT '', notes TEXT NOT NULL DEFAULT '')"
                        )
                        db.execSQL(
                            "CREATE TABLE subtopics (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "topicId INTEGER NOT NULL, name TEXT NOT NULL DEFAULT '', notes TEXT NOT NULL DEFAULT '')"
                        )
                        db.execSQL(
                            "CREATE TABLE pyq_questions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "questionText TEXT NOT NULL DEFAULT '', subjectId INTEGER, " +
                                "topicName TEXT NOT NULL DEFAULT ''$topicIdCol, stage TEXT NOT NULL DEFAULT 'PRELIMS')"
                        )
                        db.execSQL(
                            "CREATE TABLE question_microtheme_links (questionId INTEGER NOT NULL, " +
                                "microthemeId INTEGER NOT NULL, PRIMARY KEY(questionId, microthemeId))"
                        )
                        for (linked in listOf("study_tasks", "flashcard_decks", "flashcards", "current_affairs", "library_files")) {
                            db.execSQL(
                                "CREATE TABLE $linked (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                    "microthemeId INTEGER$topicIdCol)"
                            )
                        }
                        db.execSQL(
                            "CREATE TABLE mains_answers (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL$topicIdCol)"
                        )
                        db.execSQL(
                            "CREATE TABLE library_folders (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL$topicIdCol)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val db = helper.writableDatabase
        db.execSQL("INSERT INTO subjects (id, name, gujaratiName) VALUES (1, 'Polity', 'રાજ્યશાસ્ત્ર')")
        db.execSQL(
            "INSERT INTO microthemes (id, subjectId, srNo, name, englishAlias) " +
                "VALUES (10, 1, 1, 'Fundamental Rights', 'FR')"
        )
        db.execSQL("INSERT INTO topics (id, subjectId, name, notes) VALUES (5, 1, 'Fundamental Rights', 'merged note')")
        db.execSQL("INSERT INTO subtopics (topicId, name, notes) VALUES (5, 'Article 21', 'life')")
        db.execSQL(
            "INSERT INTO pyq_questions (id, questionText, subjectId, topicName${if (withTopicId) ", topicId" else ""}, stage) " +
                "VALUES (100, 'Q1', 1, 'OldTopic'${if (withTopicId) ", 5" else ""}, 'PRELIMS')"
        )
        db.execSQL(
            "INSERT INTO study_tasks (id, microthemeId${if (withTopicId) ", topicId" else ""}) " +
                "VALUES (1, NULL${if (withTopicId) ", 5" else ""})"
        )
        db.execSQL(
            "INSERT INTO mains_answers (id${if (withTopicId) ", topicId" else ""}) " +
                "VALUES (1${if (withTopicId) ", 5" else ""})"
        )
        return helper to db
    }

    private val topicIdTables = listOf(
        "pyq_questions", "study_tasks", "flashcard_decks", "flashcards",
        "current_affairs", "library_files", "mains_answers", "library_folders"
    )

    @Test
    fun migration16To17DropsTopicIdColumnsAndKeepsMergedData() {
        val (helper, db) = createV16Database(withTopicId = true)
        try {
            DatabaseMigrations.MIGRATION_16_17.migrate(db)

            // The crash fix: no topicId column survives on any of the eight tables.
            for (table in topicIdTables) {
                assertFalse("$table still has topicId", "topicId" in columnsOf(db, table))
            }
            assertFalse(tableExists(db, "topics"))
            assertFalse(tableExists(db, "subtopics"))

            // The merge itself still happened: PYQ linked + renamed, task pointed.
            db.query("SELECT topicName, stage, subjectId FROM pyq_questions WHERE id = 100").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Fundamental Rights", c.getString(0))
                assertEquals("PRELIMS", c.getString(1))
                assertEquals(1L, c.getLong(2))
            }
            db.query("SELECT microthemeId FROM question_microtheme_links WHERE questionId = 100").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(10L, c.getLong(0))
            }
            db.query("SELECT microthemeId FROM study_tasks WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(10L, c.getLong(0))
            }
            // Mains copies were made.
            db.query("SELECT subjectId FROM microthemes WHERE id = 1000010").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1000001L, c.getLong(0))
            }
        } finally {
            helper.close()
        }
    }

    @Test
    fun migration17To18IsIdempotentAndPreservesRows() {
        val (helperWith, dbWith) = createV16Database(withTopicId = true)
        try {
            DatabaseMigrations.MIGRATION_17_18.migrate(dbWith)
            for (table in topicIdTables) {
                assertFalse("$table still has topicId", "topicId" in columnsOf(dbWith, table))
            }
            dbWith.query("SELECT COUNT(*) FROM pyq_questions").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1L, c.getLong(0))
            }
            // Second run: nothing left to drop, must not throw.
            DatabaseMigrations.MIGRATION_17_18.migrate(dbWith)
        } finally {
            helperWith.close()
        }

        val (helperWithout, dbWithout) = createV16Database(withTopicId = false)
        try {
            DatabaseMigrations.MIGRATION_17_18.migrate(dbWithout)
            assertTrue("topicId" !in columnsOf(dbWithout, "pyq_questions"))
            dbWithout.query("SELECT questionText FROM pyq_questions WHERE id = 100").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Q1", c.getString(0))
            }
        } finally {
            helperWithout.close()
        }
    }

    @Test
    fun transformCreateTableDdlRemovesOnlyTheTopicIdColumn() {
        val ddl = "CREATE TABLE IF NOT EXISTS `pyq_questions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`subjectId` INTEGER, `topicName` TEXT NOT NULL DEFAULT '', `topicId` INTEGER, " +
            "FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)"
        val transformed = DatabaseMigrations.transformCreateTableDdl(
            ddl, "pyq_questions", "pyq_questions_new_v18", "topicId"
        )
        assertTrue(transformed.contains("`pyq_questions_new_v18`"))
        assertFalse(Regex("\\btopicId\\b").containsMatchIn(transformed))
        assertTrue(transformed.contains("`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL"))
        assertTrue(transformed.contains("`topicName` TEXT NOT NULL DEFAULT ''"))
        assertTrue(transformed.contains("FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`)"))
    }
}
