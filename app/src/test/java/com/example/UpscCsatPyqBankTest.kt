package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.ExamEntity
import com.example.data.db.MediaSlot
import com.example.data.db.PyqRichMediaCodec
import com.example.data.db.SubjectEntity
import com.example.data.db.UpscDatabase
import com.example.data.db.formatPyqCorrectAnswerDisplay
import com.example.data.db.isCorrectPyqOption
import com.example.data.db.isDeletedPyqQuestion
import com.example.data.db.isDualAnswerKey
import com.example.data.db.resolvePyqImageModel
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.seed.BundledSeedHashes
import com.example.data.seed.MicrothemeSeedData
import com.example.data.seed.UpscCsatPyqBank
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UpscCsatPyqBankTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var prefsFile: File
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var repository: AppRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsFile = File(context.cacheDir, "upsc_csat_bank_${UUID.randomUUID()}.preferences_pb")
        prefs = UserPreferencesRepository.createForTesting(prefsFile)
        repository = AppRepository(context, db, prefs)
    }

    @After
    fun tearDown() {
        db.close()
        prefsFile.delete()
    }

    private fun loadAssetBank(): UpscCsatPyqBank = UpscCsatPyqBank.parse(
        context.assets.open(UpscCsatPyqBank.ASSET_PATH).bufferedReader().use { it.readText() }
    )

    @Test
    fun bundledCsatAssetHasAll874VerbatimWatermarkFreeQuestionsAndValidDiagramAssets() {
        val bank = loadAssetBank()
        assertEquals("UPSC", bank.exam)
        assertEquals("Prelims CSAT", bank.paper)
        assertEquals("HI", bank.language)
        assertEquals(874, bank.questionCount)
        assertEquals(874, bank.questions.size)

        // Year-by-year counts: 2014 has 74 Qs, 2015–2024 have 80 Qs each.
        val byYear = bank.questions.groupingBy { it.year }.eachCount()
        val expectedYears = (2014..2024).associateWith { y -> if (y == 2014) 74 else 80 }
        assertEquals(expectedYears, byYear)

        // Zero watermark strings, zero broken Devanagari double halants, zero (a) option prefixes.
        bank.questions.forEach { q ->
            val combined = listOf(q.questionText, q.optionA, q.optionB, q.optionC, q.optionD, q.explanation, q.sourcePdfName)
                .joinToString("\n")
            assertFalse("Watermark leaked in ${q.year} Q${q.questionNumber}", combined.contains("Study IAS"))
            assertFalse("Watermark leaked in ${q.year} Q${q.questionNumber}", combined.contains("with DJ"))
            assertFalse("Broken halant in ${q.year} Q${q.questionNumber}", combined.contains("््"))
            assertEquals("Prelims CSAT", q.paper)
            assertEquals("HI", q.originalLanguage)
            assertTrue("Invalid page on ${q.year} Q${q.questionNumber}", q.page in 7..312)
            assertTrue("Source label mismatch", q.sourcePdfName.contains("UPSC CSAT ${q.year}"))
            assertTrue("Source label missing Q", q.sourcePdfName.endsWith("Q. ${q.questionNumber}"))
            listOf(q.optionA, q.optionB, q.optionC, q.optionD).forEach { opt ->
                assertFalse("Option prefix leaked: $opt", Regex("^\\s*\\([a-dA-D]\\)\\s*").containsMatchIn(opt))
            }
        }

        // Dual-answer (4) and deleted (2) preservation.
        val dualQs = bank.questions.filter { isDualAnswerKey(it.correctOption) }
        assertEquals(4, dualQs.size)
        assertEquals(
            setOf("A/D", "B/C", "B/D", "C/D"),
            dualQs.map { it.correctOption }.toSet()
        )
        val deletedQs = bank.questions.filter { it.correctOption.isBlank() }
        assertEquals(2, deletedQs.size)
        assertTrue(deletedQs.all { isDeletedPyqQuestion(it.correctOption, it.explanation) })

        // Content hashes must be unique and disjoint from BundledSeedHashes.ALL.
        val hashes = bank.questions.map {
            repository.computeQuestionHash(it.questionText, it.optionA, it.optionB)
        }
        assertEquals(874, hashes.toSet().size)
        assertTrue("CSAT hashes must not collide with BundledSeedHashes.ALL", hashes.none { it in BundledSeedHashes.ALL })

        // Every referenced asset:// PNG must exist in bundled Android assets and decode into PyqRichMediaConfig.
        val checkedAssets = HashSet<String>()
        var diagramOptionQs = 0
        var visualQs = 0
        bank.questions.forEach { q ->
            val cfg = PyqRichMediaCodec.parse(q.richMediaJson)
            if (!cfg.isEmpty()) visualQs++
            if (cfg.optionMedia.isNotEmpty()) {
                diagramOptionQs++
                assertEquals("Diagram option Q must have A/B/C/D visuals", setOf("A", "B", "C", "D"), cfg.optionMedia.keys)
            }
            val allPaths = buildList {
                addAll(cfg.questionMedia.imagePathsList)
                addAll(cfg.explanationMedia.imagePathsList)
                cfg.optionMedia.values.forEach { addAll(it.imagePathsList) }
            }
            allPaths.forEach { assetUri ->
                assertTrue("Expected asset:// URI, got $assetUri", assetUri.startsWith("asset://"))
                val assetPath = assetUri.removePrefix("asset://")
                if (checkedAssets.add(assetPath)) {
                    val bytes = context.assets.open(assetPath).use { it.readBytes() }
                    assertTrue("Empty/tiny asset $assetPath", bytes.size > 200)
                }
            }
        }
        assertTrue("Expected visual CSAT questions (198 visual Qs with 249 bundled PNGs)", visualQs >= 190)
        assertEquals(8, diagramOptionQs)

        // Every question maps to valid CSAT microtheme names from MicrothemeSeedData.
        val validCsatNames = MicrothemeSeedData.csatMicrothemes.map { it.name }.toSet()
        bank.questions.forEach { q ->
            assertTrue("Invalid topic ${q.topicName}", q.topicName in validCsatNames)
            assertTrue(q.microthemes.isNotEmpty())
            assertTrue(q.microthemes.all { it.name in validCsatNames })
        }
    }

    @Test
    fun ensureUpscCsatPyqBankSeeds874QuestionsLinksMicrothemesAndPreservesUserEdits() = runBlocking {
        // ensureInitialSeedData alone must still insert 0 PYQs (preserves existing test suite invariants).
        repository.ensureInitialSeedData()
        assertEquals(0, repository.getAllPyqQuestionsSync().size)

        repository.ensureUpscCsatPyqBank()
        val stored = repository.getAllPyqQuestionsSync()
        assertEquals(874, stored.size)
        assertEquals(UpscCsatPyqBank.VERSION, prefs.preferencesFlow.first().upscCsatBankVersion)

        // Every question is under CSAT (15L), exam UPSC, paper Prelims CSAT, language HI, sourcePdfName populated.
        assertTrue(stored.all { it.subjectId == MicrothemeSeedData.CSAT_SUBJECT_ID })
        assertTrue(stored.all { it.examName == "UPSC" && it.examCategory == "UPSC" && it.examYear in 2014..2024 })
        assertTrue(stored.all { it.paper == "Prelims CSAT" && it.sourcePdfName.isNotBlank() && it.sourceBook.isNotBlank() })
        assertTrue(stored.all { it.originalLanguage == "HI" && it.originalText == it.questionText })
        assertTrue(stored.all { it.verificationStatus == "NOT_VERIFIED" && it.needsReview })
        assertTrue(stored.all { it.sourcePageNumber in 7..312 })

        // Microtheme links created against CSAT's 52 built-in microthemes (1501..1552).
        val links = db.pyqDao().getAllQuestionMicrothemeLinksSync()
        assertTrue("Expected >= 874 microtheme links, got ${links.size}", links.size >= 874)
        val validIds = (1501L..1552L).toSet()
        assertTrue("All CSAT links must point to 1501..1552", links.all { it.microthemeId in validIds })

        // Dual-answer and deleted rows persisted verbatim.
        assertEquals(4, stored.count { isDualAnswerKey(it.correctOption) })
        assertEquals(2, stored.count { it.correctOption.isBlank() })

        // Spot-check diagram-option question (2018 Q66) and Screenshot-2 metadata format (2024 Q26).
        val q2024_26 = stored.first { it.examYear == 2024 && it.sourcePdfName.endsWith("Q. 26") }
        assertEquals("B", q2024_26.correctOption)
        assertEquals("ટકાવારી", q2024_26.topicName)
        assertTrue(q2024_26.sourcePdfName.startsWith("UPSC CSAT 2024 | UPSC CSAT 11 YEARS(2014-2024) SOLVED Hindi | Q. 26"))

        val q2018_66 = stored.first { it.examYear == 2018 && it.sourcePdfName.endsWith("Q. 66") }
        val rm66 = PyqRichMediaCodec.parse(q2018_66.richMediaJson)
        assertTrue(rm66.questionMedia.imagePath.startsWith("asset://pyq/csat_diagrams/"))
        assertEquals(setOf("A", "B", "C", "D"), rm66.optionMedia.keys)

        // Non-destructive & idempotent: bookmarking, verifying, deleting, and re-running must stick.
        val firstQ = stored.first()
        repository.updateQuestion(
            firstQ.copy(
                isBookmarked = true,
                verificationStatus = "VERIFIED",
                needsReview = false,
                personalNotes = "મારી નોંધ"
            )
        )
        val qToDelete = stored.last()
        repository.deletePyq(qToDelete)

        // Re-running ensureUpscCsatPyqBank is a no-op (deletion & edits preserved).
        repository.ensureUpscCsatPyqBank()
        assertEquals(873, repository.getAllPyqQuestionsSync().size)
        val edited = db.pyqDao().getQuestionById(firstQ.id)
        assertNotNull(edited)
        assertTrue(edited!!.isBookmarked)
        assertEquals("VERIFIED", edited.verificationStatus)
        assertEquals("મારી નોંધ", edited.personalNotes)
    }

    @Test
    fun ensureUpscCsatPyqBankAttachesCleanlyToReHomedCustomCsatSubject() = runBlocking {
        // Simulate a user who already has CSAT as a custom subject (id = 99L) and ID 15 occupied by Polity.
        db.syllabusDao().insertSubjectsIgnore(
            listOf(
                SubjectEntity(id = 15L, name = "રાજવ્યવસ્થા", gujaratiName = "રાજવ્યવસ્થા", paperTag = "GS • Prelims", colorHex = "#3B82F6", englishAlias = "Polity", sortOrder = 1, isCustom = true),
                SubjectEntity(id = 99L, name = "CSAT મારો", gujaratiName = "સીસેટ", paperTag = "CSAT • Prelims", colorHex = "#EC4899", englishAlias = "CSAT", sortOrder = 2, isCustom = true)
            )
        )
        db.syllabusDao().upsertExam(ExamEntity(name = "UPSC", shortCode = "UPSC", colorHex = "#0EA5E9", sortOrder = 1, isDefault = true))
        repository.ensureCsatCatalogIfNeeded()
        repository.ensureUpscCsatPyqBank()

        val stored = repository.getAllPyqQuestionsSync()
        assertEquals(874, stored.size)
        assertTrue("Must attach all 874 Qs to active CSAT subject 99L", stored.all { it.subjectId == 99L })
        assertFalse("Must never pollute Polity subject 15L", stored.any { it.subjectId == 15L })
    }

    @Test
    fun dualAnswerAndAssetUriHelpersHandleAllEdgeCases() {
        assertTrue(isCorrectPyqOption("A", "A"))
        assertFalse(isCorrectPyqOption("A", "B"))
        assertTrue(isCorrectPyqOption("A/D", "A"))
        assertTrue(isCorrectPyqOption("A/D", "D"))
        assertFalse(isCorrectPyqOption("A/D", "B"))
        assertTrue(isCorrectPyqOption("B/C", "C"))
        assertFalse(isCorrectPyqOption("", "A"))
        assertTrue(isDualAnswerKey("C/D"))
        assertFalse(isDualAnswerKey("C"))
        assertTrue(formatPyqCorrectAnswerDisplay("A/D").contains("A/D"))
        assertEquals("(B)", formatPyqCorrectAnswerDisplay("B"))

        assertEquals(
            "file:///android_asset/pyq/csat_diagrams/y2018_q66_sv1.png",
            resolvePyqImageModel("asset://pyq/csat_diagrams/y2018_q66_sv1.png")
        )
        val slot = MediaSlot(imagePath = "asset://a.png|asset://b.png", heightDp = 160)
        assertTrue(slot.hasImage)
        assertEquals(listOf("asset://a.png", "asset://b.png"), slot.imagePathsList)
    }
}
