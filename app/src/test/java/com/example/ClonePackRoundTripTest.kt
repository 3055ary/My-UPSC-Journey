package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupJsonCodec
import com.example.data.db.LibraryFileEntity
import com.example.data.db.NotebookEntity
import com.example.data.db.NotebookPageEntity
import com.example.data.db.QuestionAnnotationEntity
import com.example.data.db.UpscDatabase
import com.example.data.firebase.GeminiDirectFallbackClient
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

/**
 * Clone pack (APK + ZIP) round-trip: the ZIP must carry the snapshot with the
 * newer tables (annotations, notebooks), every filesDir blob, and rewrite the
 * exporting device's absolute paths to this device's filesDir so a friend's
 * fresh install becomes an exact copy.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ClonePackRoundTripTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var repository: AppRepository
    private lateinit var testPrefsFile: File

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testPrefsFile = File(context.cacheDir, "test_prefs_${java.util.UUID.randomUUID()}.preferences_pb")
        val prefs = UserPreferencesRepository.createForTesting(testPrefsFile)
        repository = AppRepository(context, db, prefs)
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    private fun zipEntryNames(bytes: ByteArray): List<String> {
        val names = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                names += entry.name
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return names
    }

    @Test
    fun cloneZipRoundTripKeepsAnnotationsNotebooksAndFiles() = runBlocking {
        repository.ensureInitialSeedData()

        val subjects = repository.subjectsFlow.first()
        val micros = repository.microthemesFlow.first()
        val s1 = subjects.first()
        val m1 = micros.first { it.subjectId == s1.id }

        // User content: a PYQ + its annotation
        repository.addManualPyq(
            com.example.data.db.PyqQuestionEntity(
                questionText = "Clone round-trip Q",
                optionA = "A",
                optionB = "B",
                optionC = "C",
                optionD = "D",
                correctOption = "A",
                examYear = 2024,
                subjectId = s1.id,
                contentHash = repository.computeQuestionHash("Clone round-trip Q", "A", "B")
            ),
            listOf(m1.id)
        )
        val qId = repository.pyqQuestionsFlow.first().first { it.questionText == "Clone round-trip Q" }.id
        db.questionAnnotationDao().upsert(
            QuestionAnnotationEntity(
                questionId = qId,
                highlightsJson = """[{"b":"Q","s":"note","c":"#FFD700"}]""",
                photosJson = """["${File(context.filesDir, "images/anno.jpg").absolutePath}"]"""
            )
        )

        // A notebook + page whose photo lives under filesDir
        val nbId = db.notebookDao().insertNotebook(NotebookEntity(title = "Clone Notebook"))
        File(context.filesDir, "images").mkdirs()
        val pagePhoto = File(context.filesDir, "images/nb_page1.jpg")
        pagePhoto.writeBytes(byteArrayOf(1, 2, 3, 4))
        db.notebookPageDao().insertPage(
            NotebookPageEntity(
                notebookId = nbId,
                pageNumber = 1,
                originalImagePath = pagePhoto.absolutePath,
                extractedText = "OCR text",
                searchableText = "ocr text",
                processingStatus = NotebookPageEntity.STATUS_DONE
            )
        )

        // A library PDF + thumbnail
        File(context.filesDir, "pdf").mkdirs()
        File(context.filesDir, "thumbs").mkdirs()
        val pdf = File(context.filesDir, "pdf/clone.pdf")
        pdf.writeBytes(byteArrayOf(9, 9, 9))
        val thumb = File(context.filesDir, "thumbs/clone.png")
        thumb.writeBytes(byteArrayOf(8, 8))
        db.libraryDao().upsertFile(
            LibraryFileEntity(
                folderId = 1L,
                title = "Clone PDF",
                fileType = "PDF",
                localFilePath = pdf.absolutePath,
                thumbnailPath = thumb.absolutePath
            )
        )

        // Export the clone pack
        val bos = ByteArrayOutputStream()
        repository.exportCloneZip(bos)
        val bytes = bos.toByteArray()
        val names = zipEntryNames(bytes)
        assertTrue("snapshot.json entry", "snapshot.json" in names)
        assertTrue("README.txt entry", "README.txt" in names)
        assertTrue("library pdf packed", "files/pdf/clone.pdf" in names)
        assertTrue("page photo packed", "files/images/nb_page1.jpg" in names)
        assertTrue("thumbnail packed", "files/thumbs/clone.png" in names)

        // Wipe the blobs (as on a friend's fresh device), then restore
        assertTrue(pdf.delete())
        assertTrue(pagePhoto.delete())
        assertTrue(thumb.delete())

        val restored = repository.restoreCloneZip(ByteArrayInputStream(bytes)).getOrThrow()
        assertTrue("restored record count", restored > 0)

        // DB rows back, including the newer tables
        val backQ = repository.pyqQuestionsFlow.first().first { it.questionText == "Clone round-trip Q" }
        val annotation = db.questionAnnotationDao().get(backQ.id)
        assertTrue("annotation restored", annotation != null && "FFD700" in annotation.highlightsJson)
        val notebooks = db.notebookDao().getAllSync()
        assertTrue("notebook restored", notebooks.any { it.title == "Clone Notebook" })
        val pages = db.notebookPageDao().getAllSync()
        assertTrue("page restored", pages.any { it.extractedText == "OCR text" })
        val libFile = db.libraryDao().getAllFilesSync().first { it.title == "Clone PDF" }
        assertEquals(pdf.absolutePath, libFile.localFilePath)

        // Files re-extracted
        assertTrue("pdf re-extracted", pdf.exists() && pdf.readBytes().contentEquals(byteArrayOf(9, 9, 9)))
        assertTrue("page photo re-extracted", pagePhoto.exists())
        assertTrue("thumbnail re-extracted", thumb.exists())
    }

    @Test
    fun foreignDevicePathsRemapToThisDeviceAndStayIdempotent() {
        val foreign = """{"libraryFiles":[{"localFilePath":"/data/user/99/com.other.app/files/pdf/a.pdf","thumbnailPath":"/data/data/com.other.app/files/thumbs/a.png"}],""" +
            """"pagePhoto":"/data/user/99/com.other.app/files/images/x.jpg"}"""
        val remapped = repository.remapCloneSnapshotPaths(foreign, context.filesDir)

        assertTrue(remapped.contains(context.filesDir.absolutePath + "/pdf/a.pdf"))
        assertTrue(remapped.contains(context.filesDir.absolutePath + "/thumbs/a.png"))
        assertTrue(remapped.contains(context.filesDir.absolutePath + "/images/x.jpg"))
        assertFalse("foreign package root gone", remapped.contains("com.other.app"))

        // Same-device restore is a no-op: old root == new root
        val again = repository.remapCloneSnapshotPaths(remapped, context.filesDir)
        assertEquals(remapped, again)
    }

    @Test
    fun olderJsonBackupsWithoutCloneFieldsStillDecode() {
        val oldJson = """{"backupVersion":1,"exams":[],"subjects":[],"pyqQuestions":[]}"""
        val backup = BackupJsonCodec.decode(oldJson)
        assertTrue(backup.questionAnnotations.isEmpty())
        assertTrue(backup.notebooks.isEmpty())
        assertTrue(backup.notebookPages.isEmpty())
    }
    @Test
    fun apiKeySurvivesCloneBackupRestore() = runBlocking {
        repository.ensureInitialSeedData()
        GeminiDirectFallbackClient.setUserApiKey(context, "TESTKEY_blue_123")
        val json = repository.exportBackupJson()
        assertTrue(json.contains("TESTKEY_blue_123"))
        GeminiDirectFallbackClient.setUserApiKey(context, "")
        assertEquals("", GeminiDirectFallbackClient.getUserApiKey(context))
        val result = repository.restoreFromBackupJson(json)
        assertTrue(result.isSuccess)
        assertEquals("TESTKEY_blue_123", GeminiDirectFallbackClient.getUserApiKey(context))
        Unit
    }

    @Test
    fun backupWithoutApiKeyLeavesCurrentKeyAlone() = runBlocking {
        repository.ensureInitialSeedData()
        GeminiDirectFallbackClient.setUserApiKey(context, "KEEP_ME")
        // Simulate an older backup that carries no key.
        val json = repository.exportBackupJson().replace("KEEP_ME", "")
        val result = repository.restoreFromBackupJson(json)
        assertTrue(result.isSuccess)
        assertEquals("KEEP_ME", GeminiDirectFallbackClient.getUserApiKey(context))
        GeminiDirectFallbackClient.setUserApiKey(context, "")
        Unit
    }

}
