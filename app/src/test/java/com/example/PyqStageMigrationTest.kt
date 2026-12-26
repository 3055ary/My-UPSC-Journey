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
 * v16 added `pyq_questions.stage` (Prelims / Mains). Existing rows are all
 * Prelims data and must keep their content.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PyqStageMigrationTest {

    @Test
    fun migration15To16AddsPrelimsStageToExistingRows() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(15) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE pyq_questions (" +
                                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "questionText TEXT NOT NULL)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val db = helper.writableDatabase
        db.execSQL("INSERT INTO pyq_questions (id, questionText) VALUES (3, 'Legacy prelims row')")

        DatabaseMigrations.MIGRATION_15_16.migrate(db)

        db.query("SELECT questionText, stage FROM pyq_questions WHERE id = 3").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Legacy prelims row", c.getString(0))
            assertEquals("PRELIMS", c.getString(1))
        }
        helper.close()
    }
}
