package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AiConnectivityAndErrorUtils
import com.example.data.ai.GeminiGeneratorService
import com.example.data.ai.OfflineAiException
import com.example.data.db.ImportJobEntity
import com.example.data.db.TranslatedDocumentEntity
import com.example.data.db.TranslatedPageEntity
import com.example.data.db.UpscDatabase
import com.example.data.importengine.AiGeneratorEngine
import com.example.data.importengine.ExtractionMode
import com.example.data.importengine.GeneratedItemDraft
import com.example.data.importengine.GeneratorDifficulty
import com.example.data.importengine.GeneratorOutputLang
import com.example.data.importengine.GeneratorTier
import com.example.data.importengine.GeneratorType
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.translator.DocumentTranslatorEngine
import com.example.data.translator.LayoutPreservationMode
import com.example.data.translator.TranslatedPageBlock
import com.example.data.translator.TranslatorSourceDescriptor
import com.example.ui.viewmodel.AiGeneratorViewModel
import com.example.ui.viewmodel.TranslatorViewModel
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiModulesEndToEndTest {

    private lateinit var context: Context
    private lateinit var app: Application
    private lateinit var db: UpscDatabase
    private lateinit var repository: AppRepository
    private val jsonCodec = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        app = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = UserPreferencesRepository(context)
        repository = AppRepository(context, db, prefs)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun microthemesSeedExactCounts() = runBlocking {
        repository.ensureInitialSeedData()
        val subjects = repository.subjectsFlow.first()
        val microthemes = repository.microthemesFlow.first()
        assertEquals(12, subjects.size)
        assertEquals(225, microthemes.size)
    }

    @Test
    fun aiGeneratorParsesAllSevenTypesWithGroundingAndTags() = runBlocking {
        repository.ensureInitialSeedData()
        val subjects = repository.subjectsFlow.first()
        val microthemes = repository.microthemesFlow.first()
        val polity = subjects.first { it.name.contains("Polity", ignoreCase = true) }
        val micro = microthemes.first { it.subjectId == polity.id }
        val parser = GeminiGeneratorService()

        GeneratorType.entries.forEach { gType ->
            val rawJson = if (gType.isMcq) {
                """
                {
                  "items": [
                    {
                      "frontText": "બંધારણની કઈ કલમ?",
                      "backText": "કલમ 17",
                      "optionA": "કલમ 14",
                      "optionB": "કલમ 17",
                      "optionC": "કલમ 19",
                      "optionD": "કલમ 21",
                      "correctOption": "B",
                      "explanation": "સ્પષ્ટતા",
                      "shortRevisionText": "Article 17",
                      "originalExcerpt": "Article 17",
                      "subjectName": "Indian Polity",
                      "topicName": "Fundamental Rights",
                      "microthemeHint": "Fundamental Rights",
                      "confidenceLevel": "HIGH",
                      "unclearText": ""
                    }
                  ]
                }
                """.trimIndent()
            } else {
                """
                {
                  "items": [
                    {
                      "frontText": "${gType.labelEn}: કલમ 17",
                      "backText": "અસ્પૃશ્યતા નાબૂદી",
                      "explanation": "વિગત",
                      "shortRevisionText": "Article 17",
                      "originalExcerpt": "Article 17",
                      "subjectName": "Indian Polity",
                      "topicName": "Fundamental Rights",
                      "microthemeHint": "Fundamental Rights",
                      "confidenceLevel": "HIGH",
                      "unclearText": ""
                    }
                  ]
                }
                """.trimIndent()
            }

            val parsed = parser.parseGeneratedItems(
                rawJson = rawJson,
                type = gType,
                difficulty = GeneratorDifficulty.HARD,
                outputLang = GeneratorOutputLang.GUJARATI,
                tier = GeneratorTier.ADVANCED,
                extractionMode = ExtractionMode.AUTO,
                sourceName = "Direct Text",
                pageNumber = 1,
                selectedSubjectId = polity.id,
                selectedTopicName = "Fundamental Rights",
                selectedMicrothemeId = micro.id,
                subjects = subjects,
                microthemes = microthemes
            )
            assertEquals(1, parsed.size)
            assertEquals(gType.code, parsed.first().generatorType)
        }
    }

    @Test
    fun aiGeneratorFlagsUnclearSegmentsWithoutHallucinating() = runBlocking {
        repository.ensureInitialSeedData()
        val parser = GeminiGeneratorService()
        val raw = """
        {
          "items": [
            {
              "frontText": "[અસ્પષ્ટ] તારીખ",
              "backText": "[અસ્પષ્ટ] ઝાંખું",
              "confidenceLevel": "LOW",
              "unclearText": "Blurred"
            }
          ]
        }
        """.trimIndent()

        val items = parser.parseGeneratedItems(
            rawJson = raw,
            type = GeneratorType.IMPORTANT_FACTS,
            difficulty = GeneratorDifficulty.MEDIUM,
            outputLang = GeneratorOutputLang.GUJARATI,
            tier = GeneratorTier.STANDARD,
            extractionMode = ExtractionMode.OCR,
            sourceName = "scan.jpg",
            pageNumber = 1,
            selectedSubjectId = null,
            selectedTopicName = "",
            selectedMicrothemeId = null,
            subjects = repository.subjectsFlow.first(),
            microthemes = repository.microthemesFlow.first()
        )
        assertEquals(1, items.size)
        assertTrue(items.first().needsReview)
    }

    @Test
    fun honestConnectivityAndErrorDiagnosticsHaveZeroTokens() {
        val offlineMsg = AiConnectivityAndErrorUtils.formatFriendlyAiError(OfflineAiException("ઇન્ટરનેટ કનેક્શન ઉપલબ્ધ નથી (Offline)."))
        assertTrue(offlineMsg.contains("ઇન્ટરનેટ") || offlineMsg.contains("Offline"))
        assertFalse(offlineMsg.contains("token", ignoreCase = true))

        val quotaMsg = AiConnectivityAndErrorUtils.formatFriendlyAiError(IllegalStateException("429 RESOURCE_EXHAUSTED"))
        println("QUOTA_MSG: $quotaMsg")
        assertTrue(quotaMsg.contains("લિમિટ") || quotaMsg.contains("ટ્રાફિક"))
        assertFalse(quotaMsg.contains("buy", ignoreCase = true))
    }

    @Test
    fun aiGeneratorSavesFlashcardsAndMcqsToRoomPersistence() = runBlocking {
        repository.ensureInitialSeedData()
        val subjects = repository.subjectsFlow.first()
        val microthemes = repository.microthemesFlow.first()
        val polity = subjects.first { it.name.contains("Polity", ignoreCase = true) }
        val micro = microthemes.first { it.subjectId == polity.id }

        val deckId = repository.createOrGetDeckByTitle("Polity AI Deck", polity.id, micro.id)
        assertTrue(deckId > 0L)

        val mcqDraft = GeneratedItemDraft(
            tempId = "d1",
            generatorType = GeneratorType.MCQ.code,
            isMcq = true,
            frontText = "મિની બંધારણ કયો સુધારો?",
            backText = "42મો સુધારો",
            optionA = "24મો",
            optionB = "42મો",
            correctOption = "B",
            subjectId = polity.id,
            microthemeId = micro.id
        )

        val reportCards = repository.importValidatedFlashcards(
            cards = listOf(
                com.example.data.db.FlashcardEntity(
                    deckId = deckId,
                    subjectId = polity.id,
                    microthemeId = micro.id,
                    frontText = mcqDraft.frontText,
                    backText = mcqDraft.backText,
                    extractionMode = "AI_GEN"
                )
            ),
            sourceSummary = "Direct Text",
            extractionMode = "AUTO",
            totalDetected = 1,
            requiringReview = 0,
            failedPagesCsv = ""
        )
        assertEquals(1, reportCards.importedCount)

        val hash = repository.computeQuestionHash(mcqDraft.frontText, mcqDraft.optionA, mcqDraft.optionB)
        val reportMcqs = repository.importValidatedPyqs(
            questionsWithMicrothemes = listOf(
                com.example.data.db.PyqQuestionEntity(
                    questionText = mcqDraft.frontText,
                    optionA = mcqDraft.optionA,
                    optionB = mcqDraft.optionB,
                    optionC = "",
                    optionD = "",
                    correctOption = mcqDraft.correctOption,
                    subjectId = polity.id,
                    contentHash = hash
                ) to listOf(micro.id)
            ),
            sourcePdfName = "Direct Text",
            totalDetected = 1,
            requiringReview = 0,
            failedPagesCsv = ""
        )
        assertEquals(1, reportMcqs.importedCount)
        assertTrue(repository.cardsFlow.first().isNotEmpty())
        assertTrue(repository.pyqQuestionsFlow.first().isNotEmpty())
    }

    @Test
    fun translatorStagesMultiPageTxtAndExportsTextFormats() = runBlocking {
        repository.ensureInitialSeedData()
        val longText = "Paragraph 1: Parliament of India consists of President, Lok Sabha, and Rajya Sabha under Article 79."
        val txtFile = File(context.cacheDir, "test.txt").apply { writeText(longText, Charsets.UTF_8) }
        val engine = DocumentTranslatorEngine(context)
        val staged = engine.inspectAndStageSources(listOf(Uri.fromFile(txtFile)))
        assertEquals(1, staged.size)
        assertEquals("TXT", staged.first().fileType)

        val docId = repository.upsertTranslatedDocument(
            TranslatedDocumentEntity(
                title = "Test TXT",
                sourceFileName = "test.txt",
                sourceFileType = "TXT",
                originalFilePath = staged.first().localOriginalPath,
                inputLanguage = "EN",
                outputLanguage = "GU",
                totalPages = 1,
                aiConsentAccepted = true
            )
        )
        val blocks = listOf(TranslatedPageBlock(blockType = "PARAGRAPH", originalText = "Test", translatedText = "ટેસ્ટ"))
        repository.upsertTranslatedPage(
            TranslatedPageEntity(
                documentId = docId,
                pageNumber = 1,
                originalText = "Test",
                translatedText = "ટેસ્ટ",
                blocksJson = jsonCodec.encodeToString(blocks)
            )
        )

        val vm = TranslatorViewModel(app, repository)
        val doc = vm.regenerateExportsForDoc(docId, bothPageModeOverride = true)
        assertNotNull(doc)
        val guTxt = File(doc!!.translatedTextPath)
        assertTrue(guTxt.exists())
    }
}
