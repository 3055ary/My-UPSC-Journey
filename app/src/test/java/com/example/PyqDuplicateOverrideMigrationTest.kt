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
 * v15 added `pyq_questions.duplicateOverride` for the manual "🔁 ફક્ત ડુપ્લિકેટ"
 * overrides. Existing rows must gain the column with the automatic default (0)
 * instead of losing their content.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PyqDuplicateOverrideMigrationTest {

    @Test
    fun migration14To15AddsDuplicateOverrideWithAutomaticDefault() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(14) {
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
        db.execSQL("INSERT INTO pyq_questions (id, questionText) VALUES (7, 'Legacy row')")

        DatabaseMigrations.MIGRATION_14_15.migrate(db)

        db.query("SELECT questionText, duplicateOverride FROM pyq_questions WHERE id = 7").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Legacy row", c.getString(0))
            assertEquals(0, c.getInt(1))
        }
        helper.close()
    }
}
