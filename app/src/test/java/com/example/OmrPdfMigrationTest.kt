package com.example

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.DatabaseMigrations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v20 → v21 adds the optional question-paper PDF columns to `omr_sheets`.
 * Existing sheets must keep their row and gain the no-PDF defaults instead
 * of being dropped or guessed at.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OmrPdfMigrationTest {

    private fun legacyDb(): Pair<SupportSQLiteOpenHelper, SupportSQLiteDatabase> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(20) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE omr_sheets (" +
                                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "title TEXT NOT NULL, " +
                                "questionCount INTEGER NOT NULL DEFAULT 100)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        return helper to helper.writableDatabase
    }

    @Test
    fun migration20To21AddsPdfColumnsWithNoPdfDefaultsAndKeepsRows() {
        val (helper, db) = legacyDb()
        try {
            db.execSQL("INSERT INTO omr_sheets (id, title, questionCount) VALUES (7, 'My OMR', 100)")

            DatabaseMigrations.MIGRATION_20_21.migrate(db)

            db.query(
                "SELECT title, questionCount, pdfFilePath, pdfName, pdfPageCount, pdfLastPage, pdfAnnotationsJson " +
                    "FROM omr_sheets WHERE id = 7"
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("My OMR", c.getString(0))
                assertEquals(100, c.getInt(1))
                assertEquals("", c.getString(2))
                assertEquals("", c.getString(3))
                assertEquals(0, c.getInt(4))
                assertEquals(0, c.getInt(5))
                assertEquals("[]", c.getString(6))
            }
        } finally {
            helper.close()
        }
    }

    @Test
    fun migration20To21IsIdempotent() {
        val (helper, db) = legacyDb()
        try {
            DatabaseMigrations.MIGRATION_20_21.migrate(db)
            // Second run (e.g. after a partial upgrade) must not throw or duplicate.
            DatabaseMigrations.MIGRATION_20_21.migrate(db)
            db.query("SELECT COUNT(*) FROM omr_sheets").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0, c.getInt(0))
            }
        } finally {
            helper.close()
        }
    }

    @Test
    fun migration24To25AddsPdfExamColumnsWithDefaultsAndKeepsRows() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(24) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE omr_sheets (" +
                                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "title TEXT NOT NULL, " +
                                "pdfFilePath TEXT NOT NULL DEFAULT '', " +
                                "pdfAnnotationsJson TEXT NOT NULL DEFAULT '[]')"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val db = helper.writableDatabase
        try {
            db.execSQL("INSERT INTO omr_sheets (id, title, pdfFilePath) VALUES (9, 'Universal PDF', '/data/omr_paper.pdf')")

            DatabaseMigrations.MIGRATION_24_25.migrate(db)
            // Idempotent: a second run must not throw or duplicate columns.
            DatabaseMigrations.MIGRATION_24_25.migrate(db)

            db.query(
                "SELECT title, pdfQuestionPageMapJson, pdfZoomLevel, pdfExamStartedAt " +
                    "FROM omr_sheets WHERE id = 9"
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Universal PDF", c.getString(0))
                assertEquals("{}", c.getString(1))
                assertEquals(1.0, c.getDouble(2), 0.0001)
                assertEquals(0L, c.getLong(3))
            }
        } finally {
            helper.close()
        }
    }

    @Test
    fun migration25To26AddsDroppedQuestionsWithEmptyDefaultAndKeepsRows() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(25) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE omr_sheets (" +
                                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "title TEXT NOT NULL, " +
                                "pdfExamStartedAt INTEGER NOT NULL DEFAULT 0)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val db = helper.writableDatabase
        try {
            db.execSQL("INSERT INTO omr_sheets (id, title, pdfExamStartedAt) VALUES (11, 'Dropped Test', 42)")

            DatabaseMigrations.MIGRATION_25_26.migrate(db)
            // Idempotent second run must not throw or duplicate the column.
            DatabaseMigrations.MIGRATION_25_26.migrate(db)

            db.query(
                "SELECT title, pdfExamStartedAt, droppedQuestionsJson FROM omr_sheets WHERE id = 11"
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Dropped Test", c.getString(0))
                assertEquals(42L, c.getLong(1))
                assertEquals("[]", c.getString(2))
            }
        } finally {
            helper.close()
        }
    }
}
