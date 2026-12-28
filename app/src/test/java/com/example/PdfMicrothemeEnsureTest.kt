package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.MAINS_SYLLABUS_ID_BASE
import com.example.data.db.MicrothemeEntity
import com.example.data.db.SubjectEntity
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.pyqimport.CivilsdailyMicrothemeImporter
import com.example.data.pyqimport.CivilsdailyMicrothemeParser
import com.example.data.repository.AppRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

/**
 * A PDF names its own microthemes. When the user's catalogue does not have that name yet the app must
 * add it under the subject the PDF files it under (the user's words: "દરેક પ્રશ્ન તેની માઇક્રોથીમમાં"),
 * and it must never duplicate a name the user already has.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PdfMicrothemeEnsureTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var prefsFile: File
    private lateinit var repository: AppRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsFile = File(context.cacheDir, "pdf_theme_${UUID.randomUUID()}.preferences_pb")
        repository = AppRepository(context, db, UserPreferencesRepository.createForTesting(prefsFile))
    }

    @After
    fun tearDown() {
        db.close()
        prefsFile.delete()
    }

    private fun subject(id: Long, name: String) = SubjectEntity(
        id = id, name = name, gujaratiName = name, paperTag = "GS",
        colorHex = "#123456", sortOrder = id.toInt()
    )

    @Test
    fun `creates a pdf microtheme under its own subject with a mains twin`() = runBlocking {
        db.syllabusDao().upsertSubject(subject(7, "રાજ્યવ્યવસ્થા"))
        db.syllabusDao().upsertSubject(subject(7 + MAINS_SYLLABUS_ID_BASE, "રાજ્યવ્યવસ્થા"))

        val created = repository.ensurePdfMicrothemes(
            listOf(
                AppRepository.PdfMicrothemeRequest(
                    subjectName = "રાજ્યવ્યવસ્થા",
                    name = "સંસદ : પ્રક્રિયાઓ",
                    hindiName = "संसद : प्रक्रियाएँ",
                    englishAlias = "Parliament X Procedures"
                )
            )
        )

        assertEquals(1, created.size)
        val row = created.single()
        assertEquals(7L, row.subjectId)
        assertEquals("સંસદ : પ્રક્રિયાઓ", row.name)
        assertEquals("Parliament X Procedures", row.englishAlias)
        assertTrue(row.id < MAINS_SYLLABUS_ID_BASE)

        val all = db.syllabusDao().getAllMicrothemesAnyStageSync()
        val twin = all.firstOrNull { it.id == row.id + MAINS_SYLLABUS_ID_BASE }
        assertNotNull(twin)
        assertEquals(7L + MAINS_SYLLABUS_ID_BASE, twin!!.subjectId)
        assertEquals(row.name, twin.name)
    }

    @Test
    fun `reuses an existing name instead of duplicating it`() = runBlocking {
        db.syllabusDao().upsertSubject(subject(7, "રાજ્યવ્યવસ્થા"))
        db.syllabusDao().upsertMicrotheme(
            MicrothemeEntity(
                id = 501, subjectId = 7, srNo = 1, name = "સંસદ : પ્રક્રિયાઓ",
                historicalQuestionCount = 0, englishAlias = "Parliament X Procedures"
            )
        )

        val rows = repository.ensurePdfMicrothemes(
            listOf(
                AppRepository.PdfMicrothemeRequest("રાજ્યવ્યવસ્થા", "સંસદ : પ્રક્રિયાઓ", englishAlias = "Parliament X Procedures"),
                AppRepository.PdfMicrothemeRequest("રાજ્યવ્યવસ્થા", "અલગ નામ", englishAlias = "Parliament X Procedures")
            )
        )
        // Both requests name the same catalogue row (second one matches by its English alias), so a
        // single row comes back and nothing is duplicated.
        assertEquals(1, rows.size)
        assertEquals(501L, rows.single().id)

        // running again creates nothing new
        val before = db.syllabusDao().getAllMicrothemesAnyStageSync().size
        repository.ensurePdfMicrothemes(
            listOf(AppRepository.PdfMicrothemeRequest("રાજ્યવ્યવસ્થા", "સંસદ : પ્રક્રિયાઓ", englishAlias = "Parliament X Procedures"))
        )
        assertEquals(before, db.syllabusDao().getAllMicrothemesAnyStageSync().size)
    }

    @Test
    fun `an unknown subject is skipped instead of guessing`() = runBlocking {
        db.syllabusDao().upsertSubject(subject(7, "રાજ્યવ્યવસ્થા"))
        val rows = repository.ensurePdfMicrothemes(
            listOf(AppRepository.PdfMicrothemeRequest("કોઈ અજાણ્યો વિષય", "નામ"))
        )
        assertTrue(rows.isEmpty())
        assertTrue(db.syllabusDao().getAllMicrothemesAnyStageSync().isEmpty())
    }

    @Test
    fun `theme requests use the pdf's own subject tag and skip year tags`() {
        val body = """
            [POLITY]
            [Prelims microthemes:- (Parliament X Procedures) / (संसद : प्रक्रियाएँ) / (સંસદ : પ્રક્રિયાઓ)]
            1. [2020] પ્રશ્ન?
            (a) એક
            (b) બે
            (c) ત્રણ
            (d) ચાર
            ઉત્તર: (c)
            • સમજૂતી
        """.trimIndent()
        val parsed = CivilsdailyMicrothemeParser.parse(listOf(1 to body))
        val requests = CivilsdailyMicrothemeImporter.themeRequests(parsed)
        assertEquals(1, requests.size)
        assertEquals("રાજ્યવ્યવસ્થા", requests.single().subjectName)
        assertEquals("સંસદ : પ્રક્રિયાઓ", requests.single().name)
        assertEquals("Parliament X Procedures", requests.single().englishAlias)

        // A `[2010]` year bracket is not a subject tag.
        val yearOnly = body.replace("[POLITY]", "[2010]")
        val none = CivilsdailyMicrothemeImporter.themeRequests(CivilsdailyMicrothemeParser.parse(listOf(1 to yearOnly)))
        assertTrue(none.isEmpty())
    }
}
