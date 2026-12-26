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
 * The reporter's device is Android 11 (API 30), whose SQLite (3.31) predates
 * ALTER TABLE … DROP COLUMN (3.35+). The topicId cleanup must therefore take
 * the table-recreation fallback there — this test runs the very same
 * migration on API 30's SQLite and pins the outcome: column gone, rows and
 * linked rows intact (dropping the backup copy must not cascade-delete
 * children), indices recreated.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class TopicIdDropMigrationApi30Test {

    @Test
    fun migration17To18RecreatesTableWithoutTopicIdOnOldSQLite() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(17) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `subjects` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "`name` TEXT NOT NULL DEFAULT '')"
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `pyq_questions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "`questionText` TEXT NOT NULL, `subjectId` INTEGER, " +
                                "`topicName` TEXT NOT NULL DEFAULT '', `topicId` INTEGER, " +
                                "`stage` TEXT NOT NULL DEFAULT 'PRELIMS', " +
                                "FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)"
                        )
                        db.execSQL(
                            "CREATE INDEX `index_pyq_questions_subjectId` ON `pyq_questions` (`subjectId`)"
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `question_microtheme_links` (`questionId` INTEGER NOT NULL, " +
                                "`microthemeId` INTEGER NOT NULL, PRIMARY KEY(`questionId`, `microthemeId`), " +
                                "FOREIGN KEY(`questionId`) REFERENCES `pyq_questions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val db = helper.writableDatabase
        try {
            db.execSQL("INSERT INTO subjects (id, name) VALUES (1, 'Polity')")
            db.execSQL(
                "INSERT INTO pyq_questions (id, questionText, subjectId, topicName, topicId, stage) " +
                    "VALUES (100, 'Q1', 1, 'Fundamental Rights', 5, 'PRELIMS')"
            )
            db.execSQL("INSERT INTO question_microtheme_links (questionId, microthemeId) VALUES (100, 10)")

            DatabaseMigrations.MIGRATION_17_18.migrate(db)

            // topicId column is gone, everything else about the row survived.
            db.query("SELECT questionText, subjectId, topicName, stage FROM pyq_questions WHERE id = 100").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Q1", c.getString(0))
                assertEquals(1L, c.getLong(1))
                assertEquals("Fundamental Rights", c.getString(2))
                assertEquals("PRELIMS", c.getString(3))
            }
            db.query("PRAGMA table_info(`pyq_questions`)").use { c ->
                val names = mutableListOf<String>()
                val nameColumn = c.getColumnIndex("name")
                while (c.moveToNext()) names.add(c.getString(nameColumn))
                assertFalse("topicId still present on API 30 SQLite", "topicId" in names)
            }
            // Linked rows were NOT cascade-deleted by the table swap.
            db.query("SELECT microthemeId FROM question_microtheme_links WHERE questionId = 100").use { c ->
                assertTrue("link row lost during recreation", c.moveToFirst())
                assertEquals(10L, c.getLong(0))
            }
            // The pre-existing index was recreated on the rebuilt table.
            db.query(
                "SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'index_pyq_questions_subjectId'"
            ).use { c ->
                assertTrue("index not recreated", c.moveToFirst())
            }
            // And the migration is safely re-runnable.
            DatabaseMigrations.MIGRATION_17_18.migrate(db)
        } finally {
            helper.close()
        }
    }
}
