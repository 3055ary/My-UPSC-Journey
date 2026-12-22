package com.example

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.DatabaseMigrations
import com.example.data.db.NotebookEntity
import com.example.data.db.NotebookPageEntity
import com.example.data.notebook.NotebookExports
import com.example.data.notebook.NotebookTextNormalizer
import com.example.data.notebook.OcrLanguages
import com.example.data.tts.GlobalTtsManager
import com.example.worker.NotebookOcrWorker
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Notebook Digitization + Global TTS test coverage (Module 10):
 * Unicode normalization, sentence chunking, language detection, TXT/DOCX
 * exports, word-box serialization, and the additive v10→v11 migration with
 * its FTS triggers — all offline, no native OCR libraries loaded.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotebookDigitizationTest {

    // -------------------------------------------------------- normalization

    @Test
    fun `gujarati text is stable under unicode normalization`() {
        val nfc = java.text.Normalizer.normalize("કિ", java.text.Normalizer.Form.NFC)
        val nfd = java.text.Normalizer.normalize("કિ", java.text.Normalizer.Form.NFD)
        // Gujarati has no canonical decomposition, but normalize() must still
        // fold both forms identically so search hits regardless of input form.
        assertEquals(
            NotebookTextNormalizer.normalize(nfc),
            NotebookTextNormalizer.normalize(nfd)
        )
        assertTrue(NotebookTextNormalizer.normalize(nfc).isNotBlank())
        // Hindi nukta/matra forms must fold to the same searchable string.
        val hindiNfc = java.text.Normalizer.normalize("हिंदी", java.text.Normalizer.Form.NFC)
        val hindiNfd = java.text.Normalizer.normalize("हिंदी", java.text.Normalizer.Form.NFD)
        assertEquals(
            NotebookTextNormalizer.normalize(hindiNfc),
            NotebookTextNormalizer.normalize(hindiNfd)
        )
        // Zero-width chars are stripped from indexing.
        assertEquals(
            "ગુજરાતી",
            NotebookTextNormalizer.normalize("ગ\u200Bુજરાતી")
        )
    }

    @Test
    fun `match query wraps terms as quoted prefix phrases`() {
        val query = NotebookTextNormalizer.toMatchQuery("સંવિધાન \"ભારત\"")
        assertTrue(query.isNotBlank())
        // Terms are FTS-phrase-quoted; raw operator chars are stripped.
        assertTrue(query.startsWith("\""))
        assertFalse(query.contains("*") && !query.endsWith("*"))
        // Lowercase so FTS prefix matching works for case-insensitive search.
        assertEquals(query, query.lowercase())
        assertTrue(NotebookTextNormalizer.toMatchQuery("   ").isBlank())
        assertTrue(NotebookTextNormalizer.toMatchQuery("*()[]{}").isBlank())
    }

    @Test
    fun `like needle keeps unicode intact`() {
        val needle = NotebookTextNormalizer.toLikeNeedle("ગુજરાતી")
        assertEquals("ગુજરાતી", needle)
        assertTrue(NotebookTextNormalizer.toLikeNeedle("  ").isBlank())
    }

    // ------------------------------------------------------- TTS chunking

    @Test
    fun `sentence split keeps danda and drops empties`() {
        val text = "પ્રથમ વાક્ય છે. બીજું વાક્ય છે! ત્રીજું વાક્ય છે?\nનવી લીટી.\n\nછેલ્લું વાક્ય ।"
        val sentences = GlobalTtsManager.sentencesOf(text)
        assertTrue(sentences.size >= 4)
        assertTrue(sentences.none { it.isBlank() })
        assertTrue(sentences.any { it.endsWith(".") || it.endsWith("।") })
        assertEquals(emptyList<String>(), GlobalTtsManager.sentencesOf("   \n  "))
    }

    @Test
    fun `speed bounds are 0 5 to 2 0`() {
        assertEquals(0.5, GlobalTtsManager.MIN_SPEED.toDouble(), 0.001)
        assertEquals(2.0, GlobalTtsManager.MAX_SPEED.toDouble(), 0.001)
        assertEquals("gu", GlobalTtsManager.LANG_GU)
        assertEquals("hi", GlobalTtsManager.LANG_HI)
        assertEquals("en", GlobalTtsManager.LANG_EN)
    }

    // ------------------------------------------------------ language detect

    @Test
    fun `script detection and tess language mapping`() {
        assertEquals(OcrLanguages.GUJ, OcrLanguages.detectScript("ગુજરાતી"))
        assertEquals(OcrLanguages.HIN, OcrLanguages.detectScript("हिन्दी"))
        assertEquals(OcrLanguages.ENG, OcrLanguages.detectScript("English"))
        assertEquals("guj+hin+eng", OcrLanguages.tessLanguage(OcrLanguages.AUTO))
        assertEquals("guj", OcrLanguages.tessLanguage(OcrLanguages.GUJ))
        assertEquals("hin", OcrLanguages.tessLanguage(OcrLanguages.HIN))
        assertEquals("eng", OcrLanguages.tessLanguage(OcrLanguages.ENG))
        assertEquals("ગુજરાતી", OcrLanguages.displayName(OcrLanguages.GUJ))
    }

    // ------------------------------------------------------------- exports

    @Test
    fun `txt export contains metadata page markers and corrected text`() {
        val notebook = NotebookEntity(title = "મારી ચોપડી", subject = "ઇતિહાસ", topic = "અંગ્રેજો", language = OcrLanguages.GUJ)
        val pages = listOf(
            page(1, extracted = "મૂળ OCR", corrected = "સુધારેલું લખાણ"),
            page(2, extracted = "બીજું પાનું", corrected = null)
        )
        val txt = NotebookExports.buildTxt(notebook, pages)
        assertTrue(txt.contains("મારી ચોપડી"))
        assertTrue(txt.contains("ઇતિહાસ"))
        assertTrue(txt.contains("— પૃષ્ઠ 1 —"))
        assertTrue(txt.contains("— પૃષ્ઠ 2 —"))
        assertTrue(txt.contains("સુધારેલું લખાણ")) // corrected text preferred
        assertTrue(txt.contains("બીજું પાનું"))
        assertFalse(txt.contains("મૂળ OCR")) // original kept separately, not exported
    }

    @Test
    fun `docx export is a valid zip with required parts and escaped xml`() {
        val notebook = NotebookEntity(title = "A & B <Test>", subject = "", topic = "", language = OcrLanguages.ENG)
        val pages = listOf(page(1, extracted = "Hello & <World>", corrected = null))
        val bytes = NotebookExports.buildDocx(notebook, pages)

        val entries = mutableSetOf<String>()
        var documentXml = ""
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                entries.add(entry.name)
                if (entry.name == "word/document.xml") {
                    documentXml = zip.readBytes().toString(Charsets.UTF_8)
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        assertTrue(entries.contains("[Content_Types].xml"))
        assertTrue(entries.contains("_rels/.rels"))
        assertTrue(entries.contains("word/document.xml"))
        assertTrue(entries.contains("word/styles.xml"))
        assertTrue(entries.contains("word/_rels/document.xml.rels"))
        // XML must be escaped, raw ampersand/angle brackets must not appear as text.
        assertTrue(documentXml.contains("A &amp; B &lt;Test&gt;"))
        assertTrue(documentXml.contains("Hello &amp; &lt;World&gt;"))
        assertTrue(documentXml.contains("Heading1"))
        assertTrue(documentXml.contains("પૃષ્ઠ 1"))
    }

    // ------------------------------------------------------- word boxes

    @Test
    fun `word box serialization roundtrips`() {
        val json = NotebookOcrWorker.encodeWordBoxes(
            listOf(
                com.example.data.notebook.OcrWord("ગુજરાતી", 10, 20, 110, 60, 88),
                com.example.data.notebook.OcrWord("word", 120, 20, 220, 60, -1)
            )
        )
        val arr = JSONArray(json)
        assertEquals(2, arr.length())
        assertEquals("ગુજરાતી", arr.getJSONArray(0).getString(0))
        assertEquals(10, arr.getJSONArray(0).getInt(1))
        assertEquals(88.0, arr.getJSONArray(0).getDouble(5), 0.01)
        assertEquals("", NotebookOcrWorker.encodeWordBoxes(emptyList()))
    }

    // ------------------------------------------------- migration + FTS

    @Test
    fun `migration 10 to 11 creates notebook tables and fts syncs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(10) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val db = helper.writableDatabase

        DatabaseMigrations.MIGRATION_10_11.migrate(db)

        // Tables + indexes exist.
        assertTableExists(db, "notebooks")
        assertTableExists(db, "notebook_pages")
        assertTableExists(db, "notebook_search")
        assertObjectExists(db, "index_notebook_pages_notebookId_pageNumber")
        assertObjectExists(db, "notebook_search_ai")
        assertObjectExists(db, "notebook_search_bd")
        assertObjectExists(db, "notebook_search_bu")
        assertObjectExists(db, "notebook_search_au")

        // Insert flows into FTS through the AFTER INSERT trigger.
        db.execSQL(
            "INSERT INTO notebooks (id, title, subject, topic, language, createdAt, updatedAt) " +
                "VALUES (1, 'Test', '', '', 'guj', 0, 0)"
        )
        db.execSQL(
            "INSERT INTO notebook_pages (id, notebookId, pageNumber, originalImagePath, " +
                "extractedText, correctedText, searchableText, wordBoxesJson, engineConfidence, " +
                "lowConfidence, processingStatus, createdAt) " +
                "VALUES (5, 1, 1, '/tmp/x.jpg', 'Election Commission', '', " +
                "'election commission model code of conduct', '', 90, 0, 'DONE', 0)"
        )
        db.query(
            "SELECT COUNT(*) FROM notebook_search WHERE notebook_search MATCH 'election'"
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }

        // UPDATE trigger keeps the index in sync with corrections.
        db.execSQL(
            "UPDATE notebook_pages SET searchableText = 'panchayat raj amendment' WHERE id = 5"
        )
        db.query(
            "SELECT COUNT(*) FROM notebook_search WHERE notebook_search MATCH 'panchayat'"
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        db.query(
            "SELECT COUNT(*) FROM notebook_search WHERE notebook_search MATCH 'election'"
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }

        // DELETE trigger removes the row from the index (no orphan terms).
        db.execSQL("DELETE FROM notebook_pages WHERE id = 5")
        db.query(
            "SELECT COUNT(*) FROM notebook_search WHERE notebook_search MATCH 'panchayat'"
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }

        // unicode61 tokenizer must index Gujarati words (default simple
        // tokenizer would treat every Devanagari/Gujarati char as a separator).
        db.execSQL(
            "INSERT INTO notebook_pages (id, notebookId, pageNumber, originalImagePath, " +
                "extractedText, correctedText, searchableText, wordBoxesJson, engineConfidence, " +
                "lowConfidence, processingStatus, createdAt) " +
                "VALUES (6, 1, 2, '/tmp/y.jpg', 'ગુજરાતી', '', 'ગુજરાતી ભાષા', '', 90, 0, 'DONE', 0)"
        )
        db.query(
            "SELECT COUNT(*) FROM notebook_search WHERE notebook_search MATCH 'ગુજરાતી*'"
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }

        helper.close()
    }

    // ------------------------------------------------------------- helpers

    private fun page(number: Int, extracted: String, corrected: String?): NotebookPageEntity =
        NotebookPageEntity(
            id = number.toLong(),
            notebookId = 1L,
            pageNumber = number,
            originalImagePath = "/tmp/page_$number.jpg",
            extractedText = extracted,
            correctedText = corrected ?: extracted,
            searchableText = NotebookTextNormalizer.normalize(corrected ?: extracted),
            engineConfidence = 80,
            lowConfidence = false,
            processingStatus = NotebookPageEntity.STATUS_DONE,
            createdAt = 0L
        )

    @Test
    fun `migration 11 to 12 creates question_annotations table`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(11) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val db = helper.writableDatabase

        DatabaseMigrations.MIGRATION_11_12.migrate(db)

        assertTableExists(db, "question_annotations")
        assertObjectExists(db, "index_question_annotations_questionId")

        // Additive insert works; column defaults are NOT NULL as declared.
        db.execSQL(
            "INSERT INTO question_annotations (questionId, highlightsJson, strokesJson, photosJson, updatedAt) " +
                "VALUES (7, '[{\"b\":\"Q\",\"s\":0,\"c\":\"#FFF176\"}]', '[]', '[]', 123)"
        )
        db.query("SELECT highlightsJson FROM question_annotations WHERE questionId = 7").use {
            assertTrue("annotation row missing", it.moveToFirst())
            assertTrue(it.getString(0).contains("#FFF176"))
        }

        // Existing tables remain untouched (10→11 objects still present).
        assertTableExists(db, "notebooks")
    }

    @Test
    fun `migration 12 to 13 marks all existing questions unverified`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(12) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val db = helper.writableDatabase
        // Minimal pyq_questions shape (only the columns the migration touches).
        db.execSQL(
            "CREATE TABLE `pyq_questions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`verificationStatus` TEXT NOT NULL, `needsReview` INTEGER NOT NULL)"
        )
        db.execSQL("INSERT INTO pyq_questions (id, verificationStatus, needsReview) VALUES (1, 'VERIFIED', 0)")
        db.execSQL("INSERT INTO pyq_questions (id, verificationStatus, needsReview) VALUES (2, 'NEEDS_REVIEW', 1)")
        db.execSQL("INSERT INTO pyq_questions (id, verificationStatus, needsReview) VALUES (3, 'NOT_VERIFIED', 1)")

        DatabaseMigrations.MIGRATION_12_13.migrate(db)

        db.query("SELECT COUNT(*) FROM pyq_questions WHERE verificationStatus = 'NOT_VERIFIED' AND needsReview = 1").use {
            assertTrue("all rows must be unverified", it.moveToFirst())
            assertEquals(3, it.getInt(0))
        }
        db.query("SELECT COUNT(*) FROM pyq_questions WHERE verificationStatus != 'NOT_VERIFIED'").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
    }

    private fun assertTableExists(db: SupportSQLiteDatabase, name: String) {
        db.query("SELECT name FROM sqlite_master WHERE type='table' AND name=?", arrayOf(name)).use {
            assertTrue("table $name missing", it.moveToFirst())
        }
    }

    private fun assertObjectExists(db: SupportSQLiteDatabase, name: String) {
        db.query(
            "SELECT name FROM sqlite_master WHERE name=?",
            arrayOf(name)
        ).use {
            assertTrue("object $name missing", it.moveToFirst())
        }
    }
}
