package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.seed.CivilsDailyMicrothemeBank
import java.io.File
import kotlinx.coroutines.flow.first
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CivilsDailyMicrothemeBankTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: UpscDatabase
    private lateinit var prefsFile: File
    private lateinit var repository: AppRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java).allowMainThreadQueries().build()
        prefsFile = File(context.cacheDir, "civilsdaily_${System.nanoTime()}.preferences_pb")
        repository = AppRepository(context, db, UserPreferencesRepository.createForTesting(prefsFile))
    }

    @After
    fun tearDown() {
        db.close()
        prefsFile.delete()
    }

    /** Mirrors the startup order that matters here: catalogue subjects, then the topic seed. */
    private fun seedCatalogueAndImport() = runBlocking {
        repository.ensureSubjectCatalogSeeded()
        repository.applySyllabusTopicSeedIfNeeded()
        repository.ensureCivilsDailyMicrothemeBank()
    }

    @Test
    fun bundledAssetsAreComplete() {
        var total = 0
        CivilsDailyMicrothemeBank.BOOKS.forEach { spec ->
            val bank = CivilsDailyMicrothemeBank.parse(
                context.assets.open(spec.assetPath).bufferedReader().use { it.readText() }
            )
            assertEquals(spec.key, bank.key)
            assertTrue(bank.questions.isNotEmpty())
            assertTrue(bank.questions.all { it.microtheme.isNotBlank() })
            assertTrue(bank.questions.all { it.examYear > 0 })
            assertTrue(bank.questions.all { q ->
                q.stage == "PRELIMS" || q.stage == "MAINS"
            })
            assertTrue(bank.questions.filter { it.stage == "PRELIMS" }.all { q ->
                q.answer in setOf("A", "B", "C", "D") &&
                    listOf(q.optionA, q.optionB, q.optionC, q.optionD).all { it.isNotBlank() }
            })
            // Every question's microtheme is listed in its book, with a topic to file it under.
            val known = bank.microthemes.map { it.name }.toSet()
            assertTrue(bank.questions.all { it.microtheme in known })
            assertTrue(bank.microthemes.all { it.topic.isNotBlank() })
            total += bank.questions.size
        }
        // 4,026 questions across the 21 bundled PDFs plus 239 Mains questions
        // from the user-supplied pyq-156/pyq-114 PDFs, plus 4,301 questions
        // from the UPSC Mains Microthemes 2026 full book (20 per-subject assets).
        assertEquals(8566, total)
    }

    @Test
    fun importsEveryBookOnceFiledUnderTopicAndMicrotheme() = runBlocking {
        seedCatalogueAndImport()

        val rows = repository.getAllPyqQuestionsSync()
        // 8,210 rows: 4,023 PDF questions (the 4,026 bundled ones minus the 2 genuine
        // first-batch repeats that the bank's unique content hash keeps as one
        // row each) plus 239 Mains questions from the user-supplied PDFs, plus
        // 3,948 unique questions from the UPSC Mains Microthemes 2026 book
        // (4,301 questions minus 351 that collide with existing content and 2
        // within-book duplicates).
        assertEquals(8210, rows.size)
        assertEquals(3709, rows.count { it.stage == "PRELIMS" })
        assertEquals(4501, rows.count { it.stage == "MAINS" })
        assertTrue(rows.all { it.questionText.isNotBlank() && it.subjectId != null })
        assertTrue(rows.all { it.examName == "UPSC" || it.examName == "GPSC" })

        val prelims = rows.filter { it.stage == "PRELIMS" }
        assertTrue(prelims.all { it.correctOption in setOf("A", "B", "C", "D") })
        assertTrue(prelims.all { it.originalLanguage == "HI" && it.originalText.isNotBlank() })

        // Regression guard for the full-text hash: 239 distinct PYQs open with the same
        // generic Hindi sentence and differ only in their numbered statements (kept
        // inline in questionText) — they must survive as separate rows, not collapse.
        assertTrue(
            "generic-stem questions collapsed: ${rows.count { it.questionText.contains("निम्नलिखित कथनों पर विचार कीजिए") }}",
            rows.count { it.questionText.contains("निम्नलिखित कथनों पर विचार कीजिए") } >= 200
        )

        val topics = repository.topicsFlow.first().associateBy { it.id }
        val microthemes = db.syllabusDao().getAllMicrothemesAnyStageSync()
        val microById = microthemes.associateBy { it.id }
        val links = repository.questionMicrothemeLinksFlow.first()
        assertTrue(links.isNotEmpty())
        assertTrue(links.all { (qid, mid) ->
            rows.any { it.id == qid } && microById.containsKey(mid)
        })

        // Environment Prelims variant created by the importer sits under its topic,
        // and is not filed directly under the subject.
        val envSubject = repository.subjectsFlow.first().first { it.name == "પર્યાવરણ" }
        val pollutionSources = microthemes.firstOrNull {
            it.subjectId == envSubject.id && it.name == "પ્રદૂષણ × સ્ત્રોતો"
        }
        assertNotNull(pollutionSources)
        pollutionSources!!
        assertNotNull(pollutionSources.topicId)
        assertEquals(
            "પ્રદૂષણ (વાયુ, જળ, ઘન કચરો)",
            topics[pollutionSources.topicId]?.name
        )
        assertEquals(
            35,
            links.count { it.microthemeId == pollutionSources.id }
        )

        // A catalogue microtheme is reused, never duplicated.
        assertEquals(
            1,
            microthemes.count { it.subjectId == envSubject.id && it.name == "જૈવ વિવિધતા" }
        )

        // Mains keeps all three languages: Gujarati+Hindi as the question, English original.
        val cloudburst = rows.firstOrNull {
            it.stage == "MAINS" && it.examYear == 2022 && it.questionText.contains("વાદળ ફાટ")
        }
        assertNotNull(cloudburst)
        cloudburst!!
        assertTrue(cloudburst.originalText.contains("cloudburst", ignoreCase = true))
        assertTrue(cloudburst.questionText.contains("ભારતીય ઉપખંડ"))

        // Photos/diagrams travelled with their questions — and every Prelims question,
        // including the picture-based ones, was auto-classified into one of the 13
        // PDF-taxonomy MCQ types (the old MAP_BASED/DIAGRAM_BASED codes no longer exist).
        // (Mains questions are exempt from the Prelims taxonomy and keep their own type.)
        assertTrue(rows.any { it.richMediaJson.contains("microtheme_images") })
        val typeCodes = com.example.data.pyqimport.OfflineQuestionType.entries.map { it.code }.toSet()
        assertTrue(rows.filter { it.stage == "PRELIMS" }.all { it.questionType in typeCodes })

        // Second run is a no-op (preferences-gated per book).
        repository.ensureCivilsDailyMicrothemeBank()
        assertEquals(8210, repository.getAllPyqQuestionsSync().size)
    }
}
