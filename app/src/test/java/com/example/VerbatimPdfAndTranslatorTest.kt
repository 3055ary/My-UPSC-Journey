package com.example

import com.example.data.db.SubjectEntity
import com.example.data.pyqimport.OfflineExamCategory
import com.example.data.pyqimport.OfflineQuestionType
import com.example.data.pyqimport.PyqJsonSalvage
import com.example.data.pyqimport.VerbatimPdfPyqService
import com.example.data.translator.DocumentTranslationRecord
import com.example.data.translator.DocumentTranslatorService
import com.example.data.translator.TranslatedPageBlock
import com.example.data.translator.TranslatedPdfValidator
import com.example.ui.theme.DarkThemeStyle
import com.example.ui.theme.isDarkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VerbatimPdfAndTranslatorTest {

    private val subjects = listOf(
        SubjectEntity(id = 1L, name = "Polity", gujaratiName = "રાજવ્યવસ્થા", paperTag = "GS-2", colorHex = "#142640", sortOrder = 1),
        SubjectEntity(id = 2L, name = "Modern History", gujaratiName = "આધુનિક ઇતિહાસ", paperTag = "GS-1", colorHex = "#B8860B", sortOrder = 2)
    )

    @Test
    fun looksGarbledLegacyFontDetectsReplacementCharsAndBrokenIndic() {
        assertFalse(VerbatimPdfPyqService.looksGarbledLegacyFont("Consider the following statements regarding Article 21 of the Constitution."))
        assertFalse(VerbatimPdfPyqService.looksGarbledLegacyFont("ભારતીય બંધારણના અનુચ્છેદ ૩૨ મુજબ બંધારણીય ઉપચારોનો અધિકાર."))
        assertTrue(VerbatimPdfPyqService.looksGarbledLegacyFont("bad text \uFFFD\uFFFD\uFFFD\uFFFD\uFFFD broken encoding"))
        assertTrue(VerbatimPdfPyqService.looksGarbledLegacyFont("शिल्ा ्ा ्ि ्ी ्ु ्े ्ै legacy"))
    }

    @Test
    fun computeVerbatimFidelityHighForExactAndLowForParaphrased() {
        val src = "Consider the following statements regarding the Fundamental Rights under Part III of the Indian Constitution."
        val exact = "Consider the following statements regarding the Fundamental Rights under Part III"
        val rewritten = "Analyze key constitutional provisions relating to citizen entitlements in democratic governance"

        assertTrue(VerbatimPdfPyqService.computeVerbatimFidelity(exact, src) >= 0.95)
        assertTrue(VerbatimPdfPyqService.computeVerbatimFidelity(rewritten, src) < 0.35)
    }

    @Test
    fun parseVerbatimQuestionsJsonHandlesStatementMcqAndMainsDescriptive() {
        val json = """
            {
              "detectedYearHeader": 2024,
              "detectedExamHeader": "UPSC",
              "questions": [
                {
                  "questionFormat": "MCQ",
                  "questionNumber": "12",
                  "questionText": "Consider the following statements about Article 32:",
                  "statements": [
                    "1. It is a Fundamental Right under Part III.",
                    "2. It allows citizens to move the Supreme Court directly."
                  ],
                  "optionA": "1 only",
                  "optionB": "2 only",
                  "optionC": "Both 1 and 2",
                  "optionD": "Neither 1 nor 2",
                  "optionE": "",
                  "correctOption": "C",
                  "explanation": "Article 32 guarantees constitutional remedies.",
                  "examName": "UPSC",
                  "examYear": 2024,
                  "paper": "Prelims GS",
                  "maxMarks": 2,
                  "wordLimit": 0,
                  "subjectHint": "Polity",
                  "language": "EN"
                },
                {
                  "questionFormat": "MAINS",
                  "questionNumber": "1",
                  "questionText": "સિંધુખીણ સભ્યતાનાં મુખ્ય નગર આયોજન લક્ષણો જણાવો.",
                  "statements": [],
                  "optionA": "",
                  "optionB": "",
                  "optionC": "",
                  "optionD": "",
                  "optionE": "",
                  "correctOption": "",
                  "explanation": "",
                  "examName": "GPSC",
                  "examYear": 2023,
                  "paper": "GS1",
                  "maxMarks": 20,
                  "wordLimit": 300,
                  "subjectHint": "Modern History",
                  "language": "GU"
                }
              ]
            }
        """.trimIndent()

        val batch = VerbatimPdfPyqService.parseVerbatimQuestionsJson(
            rawJson = json,
            sourceName = "UPSC_2024.pdf",
            pageNumber = 3,
            examFallback = OfflineExamCategory.UPSC.code,
            yearFallback = 0,
            digitalSourceText = "SUBJECT: Polity\nConsider the following statements about Article 32 It is a Fundamental Right under Part III It allows citizens to move the Supreme Court directly",
            importMode = "AI_VERBATIM_PDF_TEXT",
            subjects = subjects
        )

        assertEquals(2024, batch.detectedYear)
        assertEquals(1, batch.mcqDrafts.size)
        assertEquals(1, batch.mainsDrafts.size)

        val mcq = batch.mcqDrafts.first()
        assertEquals("12", mcq.questionNumber)
        assertEquals(OfflineQuestionType.TWO_STATEMENT_STANDARD.code, mcq.questionType)
        assertEquals("C", mcq.correctOption)
        assertEquals(2, mcq.statements.size)
        assertEquals("Polity", mcq.subjectName)

        val mains = batch.mainsDrafts.first()
        assertEquals("GPSC", mains.examName)
        assertEquals(20.0, mains.maxMarks, 0.01)
        assertEquals(300, mains.wordLimit)
    }

    @Test
    fun parseVerbatimQuestionsJsonNeverFabricatesMissingAnswer() {
        val json = """
            {
              "detectedYearHeader": 2022,
              "detectedExamHeader": "GPSC",
              "questions": [
                {
                  "questionFormat": "MCQ",
                  "questionNumber": "5",
                  "questionText": "Which Constitutional Amendment added Fundamental Duties?",
                  "statements": [],
                  "optionA": "40th Amendment",
                  "optionB": "42nd Amendment",
                  "optionC": "44th Amendment",
                  "optionD": "52nd Amendment",
                  "optionE": "",
                  "correctOption": "",
                  "explanation": "",
                  "examName": "GPSC",
                  "examYear": 2022,
                  "paper": "Prelims",
                  "subjectHint": "Polity",
                  "language": "EN"
                }
              ]
            }
        """.trimIndent()
        val batch = VerbatimPdfPyqService.parseVerbatimQuestionsJson(
            rawJson = json,
            sourceName = "GPSC_2022.pdf",
            pageNumber = 1,
            examFallback = "GPSC",
            yearFallback = 0,
            digitalSourceText = null,
            importMode = "AI_VERBATIM_PDF_VISION",
            subjects = subjects
        )
        assertEquals(1, batch.mcqDrafts.size)
        assertEquals("", batch.mcqDrafts.first().correctOption)
    }

    @Test
    fun verbatimPdfBatchRangesCoverPagesBeyondTheFirstBatch() {
        val ranges = VerbatimPdfPyqService.verbatimPageBatchRanges(first = 1, last = 1186)

        assertEquals(40, ranges.size)
        assertEquals(1..30, ranges.first())
        assertEquals(31..60, ranges[1])
        assertEquals(1171..1186, ranges.last())
        assertEquals((1..1186).toList(), ranges.flatMap { it.toList() })
    }

    @Test
    fun translatorSplitTextIntoChunksPreservesParagraphsAndBoundsSize() {
        val p1 = "Article 21 protects life and personal liberty. ".repeat(15)
        val p2 = "Basic Structure doctrine was laid down in Kesavananda Bharati (1973). ".repeat(15)
        val full = "$p1\n\n$p2"
        val chunks = DocumentTranslatorService.splitTextIntoChunks(full, maxChunkChars = 900)
        assertTrue(chunks.size >= 2)
        assertTrue(chunks.all { it.length <= 920 })
        assertTrue(chunks.first().contains("Article 21"))
    }

    @Test
    fun parseTranslationJsonExtractsTranslatedTextAndGlossary() {
        val json = """
            {
              "detectedSourceLanguage": "EN",
              "extractedSourceText": "Judicial Review protects the Basic Structure.",
              "translatedText": "ન્યાયિક સમીક્ષા (Judicial Review) મૂળભૂત માળખા (Basic Structure) નું રક્ષણ કરે છે.",
              "glossary": [
                {"term": "Judicial Review", "translation": "ન્યાયિક સમીક્ષા", "contextNote": "GS-2 બંધારણ"},
                {"term": "Basic Structure", "translation": "મૂળભૂત માળખું", "contextNote": "કેશવાનંદ ભારતી કેસ 1973"}
              ]
            }
        """.trimIndent()
        val parsed = DocumentTranslatorService.parseTranslationJson(json)
        assertEquals("EN", parsed.detectedSourceLanguage)
        assertTrue(parsed.translatedText.contains("ન્યાયિક સમીક્ષા"))
        assertEquals(2, parsed.glossary.size)
        assertEquals("Basic Structure", parsed.glossary[1].term)
    }

    @Test
    fun documentTranslationRecordCombinedTextFormatsMultipage() {
        val rec = DocumentTranslationRecord(
            id = "tr_1",
            title = "Polity Notes",
            sourceType = "PDF",
            sourceLanguage = "EN",
            targetLanguage = "GU",
            pages = listOf(
                TranslatedPageBlock(1, "Source 1", "ભાષાંતર 1"),
                TranslatedPageBlock(2, "Source 2", "ભાષાંતર 2")
            )
        )
        assertTrue(rec.combinedTranslatedText.contains("પૃષ્ઠ 1"))
        assertTrue(rec.combinedTranslatedText.contains("પૃષ્ઠ 2"))
        assertTrue(rec.combinedSourceText.contains("Page 1"))
    }

    @Test
    fun upscHeritageAndCivilNightThemeDetection() {
        assertFalse(DarkThemeStyle.UPSC_HERITAGE.isDarkTheme())
        assertTrue(DarkThemeStyle.CIVIL_NIGHT.isDarkTheme())
        assertTrue(DarkThemeStyle.INDIGO_NIGHT.isDarkTheme())
        assertFalse(DarkThemeStyle.SEPIA_READING.isDarkTheme())
        assertTrue(DarkThemeStyle.SCI_FI.isDarkTheme())
    }

    @Test
    fun translatorSourceModeLabelsAreShortAndUnclipped() {
        assertEquals("PDF", com.example.data.translator.TranslatorSourceMode.PDF.labelGu)
        assertEquals("ફોટા", com.example.data.translator.TranslatorSourceMode.IMAGE.labelGu)
        assertEquals("ટેક્સ્ટ", com.example.data.translator.TranslatorSourceMode.TEXT.labelGu)
    }

    @Test
    fun appCheckErrorDetectionMatchesDirectAndNestedCauses() {
        assertTrue(
            com.example.data.firebase.GeminiDirectFallbackClient.isAppCheckError(
                RuntimeException("Firebase App Check token is invalid.")
            )
        )
        assertTrue(
            com.example.data.firebase.GeminiDirectFallbackClient.isAppCheckError(
                IllegalStateException("Outer failure", RuntimeException("appcheck attestation rejected"))
            )
        )
        assertFalse(
            com.example.data.firebase.GeminiDirectFallbackClient.isAppCheckError(
                RuntimeException("Network timeout")
            )
        )
    }

    @Test
    fun chunkTextByParagraphsSplitsUnlimitedTextWithoutLosingWords() {
        val para = "UPSC Civil Services Preliminary examination covers polity economy geography environment history and science."
        val giant = (1..220).joinToString("\n\n") { "Paragraph $it: $para" }
        val chunks = VerbatimPdfPyqService.chunkTextByParagraphs(giant, maxChunkChars = 4000)
        assertTrue("Expected multiple chunks for >25k chars", chunks.size >= 6)
        assertTrue(chunks.all { it.length <= 4000 })
        assertTrue(chunks.first().contains("Paragraph 1:"))
        assertTrue(chunks.last().contains("Paragraph 220:"))
    }

    @Test
    fun structuredBulkTextAutoFallsBackToUntaggedNumberedLargeBatch() = kotlinx.coroutines.runBlocking {
        val raw = (1..260).joinToString("\n\n") { i ->
            """
            $i. Which constitutional provision relates to topic number $i in Indian polity?
            (a) Article ${100 + i}
            (b) Article ${200 + i}
            (c) Article ${300 + i}
            (d) Article ${400 + i}
            Answer: A
            """.trimIndent()
        }
        val drafts = com.example.data.pyqimport.OfflinePyqParsers.parseStructuredBulkText(
            rawText = raw,
            defaultExamCategory = "UPSC",
            defaultSourceLabel = "Unlimited Test"
        )
        assertEquals(260, drafts.size)
        assertEquals("A", drafts.first().correctOption)
        assertEquals("A", drafts.last().correctOption)
    }

    @Test
    fun structuredBulkTextDoesNotAutoPickWrongTopicOrSubjectWhenOmitted() = kotlinx.coroutines.runBlocking {
        val subjects = com.example.data.seed.MicrothemeSeedData.subjects
        val micros = com.example.data.seed.MicrothemeSeedData.microthemes

        val untaggedRaw = """
            1. Consider Fundamental Rights, Parliament, RBI inflation GDP, and river monsoon in Indian polity.
            (a) Option one
            (b) Option two
            (c) Option three
            (d) Option four
            Answer: B
        """.trimIndent()

        val drafts = com.example.data.pyqimport.OfflinePyqParsers.parseStructuredBulkText(
            rawText = untaggedRaw,
            defaultExamCategory = "UPSC",
            subjects = subjects,
            microthemes = micros
        )
        assertEquals(1, drafts.size)
        assertEquals("", drafts[0].topicName)
        assertTrue(drafts[0].suggestedMicrothemeIds.isEmpty())
        assertEquals("", drafts[0].subjectName)
        assertEquals(null, drafts[0].subjectId)
        assertEquals("B", drafts[0].correctOption)
    }

    @Test
    fun structuredBulkTextPreservesExactCustomTopicPaperBomAndHeaderDefaultsVerbatim() = kotlinx.coroutines.runBlocking {
        val subjects = com.example.data.seed.MicrothemeSeedData.subjects
        val micros = com.example.data.seed.MicrothemeSeedData.microthemes

        val taggedWithBom = "\uFEFF" + """
            YEAR: 2024
            EXAM: GPSC
            PAPER: GS-1 Special
            SUBJECT: Ancient History
            TOPIC: મારો પોતાનો કસ્ટમ ટોપિક
            QUESTION: In 2019 a question mentioned Article 19, Parliament, Fundamental Rights, and GDP for comparison.
            A. First
            B. Second
            C. Third
            D. Fourth
            ANSWER: C
            END QUESTION
        """.trimIndent()

        val drafts = com.example.data.pyqimport.OfflinePyqParsers.parseStructuredBulkText(
            rawText = taggedWithBom,
            defaultExamCategory = "UPSC",
            subjects = subjects,
            microthemes = micros
        )
        assertEquals(1, drafts.size)
        val d = drafts[0]
        assertEquals(2024, d.examYear)
        assertEquals("GPSC", d.examCategory)
        assertEquals("GS-1 Special", d.paper)
        assertEquals("મારો પોતાનો કસ્ટમ ટોપિક", d.topicName)
        assertTrue("Custom topic must not auto-attach unrelated microthemes", d.suggestedMicrothemeIds.isEmpty())
        assertFalse("Ancient History must not flip to Modern History on '2019' or 'Article 19'", d.subjectName.contains("Modern", ignoreCase = true))
        assertEquals("C", d.correctOption)

        val headerPlusNumbered = "\uFEFF" + """
            YEAR: 2025
            EXAM: GPSC
            SUBJECT: Indian Polity
            TOPIC: ખાસ ફાઇલ ટોપિક
            PAPER: Prelims Paper 1
            SOURCE: My Uploaded File

            1. Repeated line header test?
            (a) Alpha
            (b) Beta
            (c) Gamma
            (d) Delta
            Answer: A
        """.trimIndent()

        val fbDrafts = com.example.data.pyqimport.OfflinePyqParsers.parseStructuredBulkText(
            rawText = headerPlusNumbered,
            defaultExamCategory = "UPSC",
            subjects = subjects,
            microthemes = micros
        )
        assertEquals(1, fbDrafts.size)
        assertEquals(2025, fbDrafts[0].examYear)
        assertEquals("GPSC", fbDrafts[0].examCategory)
        assertEquals("ખાસ ફાઇલ ટોપિક", fbDrafts[0].topicName)
        assertEquals("Prelims Paper 1", fbDrafts[0].paper)
        assertEquals("My Uploaded File", fbDrafts[0].sourceLabel)
        assertTrue(fbDrafts[0].suggestedMicrothemeIds.isEmpty())
    }

    @Test
    fun parseVerbatimQuestionsJsonPreservesExplicitTopicAndSkipsAutoGuessInStrictMode() {
        val subjects = com.example.data.seed.MicrothemeSeedData.subjects
        val micros = com.example.data.seed.MicrothemeSeedData.microthemes
        val json = """
            {
              "detectedYearHeader": 2024,
              "detectedExamHeader": "GPSC",
              "questions": [
                {
                  "questionFormat": "MCQ",
                  "questionNumber": "1",
                  "questionText": "Question mentioning Fundamental Rights, Parliament, and RBI GDP.",
                  "statements": [],
                  "optionA": "A1",
                  "optionB": "B1",
                  "optionC": "C1",
                  "optionD": "D1",
                  "optionE": "",
                  "correctOption": "A",
                  "explanation": "",
                  "examName": "GPSC",
                  "examYear": 2024,
                  "paper": "Prelims GS",
                  "maxMarks": 0,
                  "wordLimit": 0,
                  "subjectHint": "",
                  "topicName": "Exact File Topic",
                  "language": "EN"
                }
              ]
            }
        """.trimIndent()

        val batch = VerbatimPdfPyqService.parseVerbatimQuestionsJson(
            rawJson = json,
            sourceName = "uploaded.txt",
            pageNumber = 1,
            examFallback = "UPSC",
            yearFallback = 0,
            digitalSourceText = null,
            importMode = "AI_STRUCTURED_UNLIMITED",
            subjects = subjects,
            microthemes = micros
        )
        assertEquals(1, batch.mcqDrafts.size)
        assertEquals("Exact File Topic", batch.mcqDrafts[0].topicName)
        assertTrue(batch.mcqDrafts[0].suggestedMicrothemeIds.isEmpty())
        assertEquals("", batch.mcqDrafts[0].subjectName)
        assertEquals(null, batch.mcqDrafts[0].subjectId)
    }

    @Test
    fun autoFallbackPreservesUploadedFileTextWithoutStrippingOrAlteringLines() = kotlinx.coroutines.runBlocking {
        val raw = (1..4).joinToString("\n\n") { i ->
            """
            $i. Custom exact line $i
            Note header preserved verbatim
            (a) Option A $i
            (b) Option B $i
            (c) Option C $i
            (d) Option D $i
            Answer: D
            """.trimIndent()
        }
        val drafts = com.example.data.pyqimport.OfflinePyqParsers.parseStructuredBulkText(
            rawText = raw,
            defaultExamCategory = "UPSC"
        )
        assertEquals(4, drafts.size)
        assertTrue(
            "Repeated line must NOT be stripped in uploaded .txt verbatim mode",
            drafts.all { it.questionText.contains("Note header preserved verbatim") }
        )
        assertTrue(drafts.all { it.correctOption == "D" })
    }

    @Test
    fun legacyFontDetectorIgnoresValidHindiHalantAndAppCheckMessageMentionsApiKeyCta() {
        val validHindi = "भारतीय संसद् और परिषद् अर्थात् जगत् महत् भगवत् तथा अन्य संवैधानिक प्रावधान।"
        assertFalse(VerbatimPdfPyqService.looksGarbledLegacyFont(validHindi))

        val msg = com.example.data.firebase.GeminiDirectFallbackClient.friendlyAppCheckMessage()
        assertTrue(msg.contains("App Check", ignoreCase = true))
        assertTrue(msg.contains("Gemini API Key ઉમેરો"))
    }

    @Test
    fun directFallbackModelPoolAndErrorClassificationHandle503And404Cleanly() = kotlinx.coroutines.runBlocking {
        val client = com.example.data.firebase.GeminiDirectFallbackClient
        val models = client.DEFAULT_FALLBACK_MODELS
        assertEquals(models.size, models.distinct().size)
        assertTrue(models.contains("gemini-4-hydrogen"))
        assertTrue(models.contains("gemini-3.5-flash-lite"))
        assertTrue(models.contains("gemini-3.8-flash"))
        assertTrue(models.contains("gemini-3.6-flash"))
        assertTrue(models.contains("gemini-3.1-flash-lite"))
        assertTrue(models.contains("gemini-2.5-flash-lite"))

        assertTrue(client.isTransientHttpStatus(503))
        assertTrue(client.isTransientHttpStatus(429))
        assertFalse(client.isTransientHttpStatus(404))
        assertFalse(client.isTransientHttpStatus(401))

        assertTrue(client.isFatalKeyHttpError(401, "API key not valid"))
        assertTrue(client.isFatalKeyHttpError(400, "API key expired"))
        assertFalse(client.isFatalKeyHttpError(400, "Unsupported parameter"))

        assertTrue(client.shouldOmitSamplingTemperature("gemini-4-hydrogen"))
        assertTrue(client.shouldOmitSamplingTemperature("gemini-3.6-flash"))
        assertTrue(client.shouldOmitSamplingTemperature("gemini-3.5-flash-lite"))
        assertFalse(client.shouldOmitSamplingTemperature("gemini-2.5-flash-lite"))

        // Failover past 503 and 404 -> succeeds on 3rd model
        client.resetModelHealthForTesting()
        val called = mutableListOf<String>()
        val okRes = client.executeModelFallback(
            models = listOf("m1", "m2", "m3"),
            retryDelayMs = 0L
        ) { m ->
            called.add(m)
            when (m) {
                "m1" -> Result.failure(com.example.data.firebase.GeminiApiHttpException(503, "high demand"))
                "m2" -> Result.failure(com.example.data.firebase.GeminiApiHttpException(404, "not found"))
                else -> Result.success("{\"ok\":true}")
            }
        }
        assertTrue(okRes.isSuccess)
        assertEquals("m3", okRes.getOrThrow().modelUsed)
        assertEquals(listOf("m1", "m2", "m3"), called)

        // Stops immediately on 401 invalid API key without trying remaining models
        client.resetModelHealthForTesting()
        val calledAuth = mutableListOf<String>()
        val authRes = client.executeModelFallback(
            models = listOf("m1", "m2", "m3"),
            retryDelayMs = 0L
        ) { m ->
            calledAuth.add(m)
            Result.failure(com.example.data.firebase.GeminiApiHttpException(401, "invalid api key"))
        }
        assertTrue(authRes.isFailure)
        assertEquals(listOf("m1"), calledAuth)

        // All models return 503 -> friendly Gujarati 503 error message
        val busyRes = client.executeModelFallback(
            models = listOf("m1", "m2"),
            retryDelayMs = 0L
        ) {
            Result.failure(com.example.data.firebase.GeminiApiHttpException(503, "This model is currently experiencing high demand."))
        }
        assertTrue(busyRes.isFailure)
        val busyMsg = busyRes.exceptionOrNull()?.message.orEmpty()
        assertTrue(busyMsg.contains("503"))
        assertTrue(busyMsg.contains("વ્યસ્ત"))
    }

    @Test
    fun parseTranslationJsonLenientHandlesFencesAndTruncatedJson() {
        val fenced = """
            ```json
            {"detectedSourceLanguage":"EN","translatedText":"અનુચ્છેદ 21 જીવન અને વ્યક્તિગત સ્વતંત્રતાનું રક્ષણ કરે છે.","glossary":[{"term":"Article 21","translation":"અનુચ્છેદ 21","contextNote":"GS-2"}]}
            ```
        """.trimIndent()
        val p1 = DocumentTranslatorService.parseTranslationJsonLenient(fenced)
        assertTrue(p1.translatedText.contains("અનુચ્છેદ 21"))
        assertEquals(1, p1.glossary.size)

        val truncated = """{"detectedSourceLanguage":"EN","translatedText":"બંધારણની પ્રસ્તાવના (Preamble) ભારતને સાર્વભૌમ"""
        val p2 = DocumentTranslatorService.parseTranslationJsonLenient(truncated)
        assertTrue(p2.translatedText.contains("બંધારણની પ્રસ્તાવના"))

        val plainText = "સંસદીય લોકશાહીમાં કારોબારી ધારાસભાને જવાબદાર હોય છે."
        val p3 = DocumentTranslatorService.parseTranslationJsonLenient(plainText)
        assertEquals(plainText, p3.translatedText)
    }

    @Test
    fun shouldStopAllPagesOnErrorOnlyStopsForFatalAuthOrAppCheck() {
        assertTrue(
            DocumentTranslatorService.shouldStopAllPagesOnError(
                com.example.data.firebase.AppCheckFailureException("App Check failed")
            )
        )
        assertTrue(
            DocumentTranslatorService.shouldStopAllPagesOnError(
                com.example.data.firebase.GeminiApiHttpException(401, "API_KEY_INVALID")
            )
        )
        assertTrue(
            DocumentTranslatorService.shouldStopAllPagesOnError(
                com.example.data.firebase.GeminiApiHttpException(403, "Forbidden")
            )
        )
        assertFalse(
            DocumentTranslatorService.shouldStopAllPagesOnError(
                com.example.data.firebase.GeminiApiHttpException(503, "High demand")
            )
        )
        assertFalse(
            DocumentTranslatorService.shouldStopAllPagesOnError(
                RuntimeException("Read timed out")
            )
        )
    }

    @Test
    fun splitTextIntoChunksHandlesHugeSingleParagraphWithoutDroppingText() {
        val hugeSentence = "Indian federalism balances strong union powers with state autonomy across legislative fiscal and administrative spheres. ".repeat(35)
        val chunks = DocumentTranslatorService.splitTextIntoChunks(hugeSentence, maxChunkChars = 1000)
        assertTrue(chunks.size >= 4)
        assertTrue(chunks.all { it.length <= 1050 })
        assertTrue(chunks.joinToString(" ").contains("administrative spheres"))
    }

    @Test
    fun translatedPdfExporterCleansMarkdownAndBuildsSafeFileName() {
        val cleaned = com.example.data.translator.TranslatedPdfExporter.cleanMarkdownForPdf(
            "### મુખ્ય મુદ્દાઓ\n- **અનુચ્છેદ 32**: *બંધારણીય ઉપચારો*\n#### નોંધ"
        )
        assertFalse(cleaned.contains("###"))
        assertFalse(cleaned.contains("####"))
        assertFalse(cleaned.contains("**"))
        assertTrue(cleaned.contains("• અનુચ્છેદ 32: બંધારણીય ઉપચારો"))

        val table = com.example.data.translator.TranslatedPdfExporter.cleanMarkdownForPdf(
            "| કારણ | સમજૂતી |\n| --- | --- |\n| સામ્રાજ્યવાદી હરીફાઈ | વસાહતો માટેની સ્પર્ધાએ તણાવ વધાર્યો. |"
        )
        assertTrue(table.contains("• સામ્રાજ્યવાદી હરીફાઈ"))
        assertTrue(table.contains("સમજૂતી: વસાહતો માટેની સ્પર્ધાએ તણાવ વધાર્યો."))
        assertFalse(table.contains("  |  "))
        assertFalse(table.contains("| --- |"))

        val fileName = com.example.data.translator.TranslatedPdfExporter.buildSafeFileName(
            "Laxmikanth Ch 7/8?",
            "GU",
            includeBilingual = false
        )
        assertEquals("Laxmikanth_Ch_7_8__GU_Translated.pdf", fileName)
        assertTrue(fileName.endsWith(".pdf"))
    }

    @Test
    fun parseVerbatimQuestionsJsonStripsHallucinatedAgricultureAndModernHistoryTagsWhenAbsentInFile() {
        val subjects = com.example.data.seed.MicrothemeSeedData.subjects
        val micros = com.example.data.seed.MicrothemeSeedData.microthemes
        val sourceTxt = """
            (1)
            1. भारतीय शिलावास्तु के इतिहास के सन्दर्भ में, निम्नलिखित कथनों पर विचार कीजिए:
            1. बादामी की गुफाएँ भारत की प्राचीनतम अवशिष्ट शैलकृत गुफाएँ हैं।
            2. बराबर की शैलकृत गुफाएँ सम्राट् चन्द्रगुप्त मौर्य द्वारा मूलतः आजीविकों के लिए बनवाई गई थीं।
            उपर्युक्त कथनों में से कौन-सा/से सही है/हैं?
            (a) केवल 1
            (b) केवल 2
            (c) 1 और 2 दोनों
            (d) न तो 1, न ही 2
        """.trimIndent()
        val hallucinatedJson = """
            {
              "detectedYearHeader": 2013,
              "detectedExamHeader": "UPSC",
              "questions": [
                {
                  "questionFormat": "MCQ",
                  "questionNumber": "1",
                  "questionText": "भारतीय शिलावास्तु के इतिहास के सन्दर्भ में, निम्नलिखित कथनों पर विचार कीजिए:",
                  "statements": [
                    "1. बादामी की गुफाएँ भारत की प्राचीनतम अवशिष्ट शैलकृत गुफाएँ हैं।",
                    "2. बराबर की शैलकृत गुफाएँ सम्राट् चन्द्रगुप्त मौर्य द्वारा मूलतः आजीविकों के लिए बनवाई गई थीं।"
                  ],
                  "optionA": "केवल 1",
                  "optionB": "केवल 2",
                  "optionC": "1 और 2 दोनों",
                  "optionD": "न तो 1, न ही 2",
                  "correctOption": "",
                  "explanation": "",
                  "examName": "UPSC",
                  "examYear": 2013,
                  "paper": "Prelims GS",
                  "subjectHint": "Agriculture",
                  "topicName": "Modern History",
                  "language": "HI"
                },
                {
                  "questionFormat": "MAINS",
                  "questionNumber": "2",
                  "questionText": "Discuss the evolution of Indian rock-cut architecture.",
                  "examName": "UPSC",
                  "examYear": 2013,
                  "paper": "GS1",
                  "subjectHint": "Agriculture",
                  "topicName": "Agriculture Reforms",
                  "language": "EN"
                }
              ]
            }
        """.trimIndent()

        val batch = VerbatimPdfPyqService.parseVerbatimQuestionsJson(
            rawJson = hallucinatedJson,
            sourceName = "pyq_2013.txt",
            pageNumber = 1,
            examFallback = "UPSC",
            yearFallback = 2013,
            digitalSourceText = sourceTxt,
            importMode = "AI_STRUCTURED_UNLIMITED",
            subjects = subjects,
            microthemes = micros
        )

        assertEquals(1, batch.mcqDrafts.size)
        val mcq = batch.mcqDrafts.first()
        assertEquals("", mcq.subjectName)
        assertEquals(null, mcq.subjectId)
        assertEquals("", mcq.topicName)
        assertTrue(mcq.suggestedMicrothemeIds.isEmpty())

        assertEquals(1, batch.mainsDrafts.size)
        assertEquals("", batch.mainsDrafts.first().subjectName)
    }

    @Test
    fun parseVerbatimQuestionsJsonKeepsExplicitHeaderTagWhenPresentInFile() {
        val subjects = com.example.data.seed.MicrothemeSeedData.subjects
        val sourceTxt = """
            SUBJECT: Polity
            TOPIC: Badami Caves
            1. Sample question text?
            (a) A
            (b) B
            (c) C
            (d) D
        """.trimIndent()
        val json = """
            {
              "questions": [
                {
                  "questionFormat": "MCQ",
                  "questionNumber": "1",
                  "questionText": "Sample question text?",
                  "optionA": "A",
                  "optionB": "B",
                  "optionC": "C",
                  "optionD": "D",
                  "subjectHint": "Polity",
                  "topicName": "Badami Caves",
                  "language": "EN"
                }
              ]
            }
        """.trimIndent()

        val batch = VerbatimPdfPyqService.parseVerbatimQuestionsJson(
            rawJson = json,
            sourceName = "tagged.txt",
            pageNumber = 1,
            examFallback = "UPSC",
            yearFallback = 2024,
            digitalSourceText = sourceTxt,
            importMode = "AI_STRUCTURED_UNLIMITED",
            subjects = subjects
        )
        assertEquals("Badami Caves", batch.mcqDrafts.first().topicName)
        assertEquals(1L, batch.mcqDrafts.first().subjectId)
        assertEquals("ભારતીય રાજવ્યવસ્થા", batch.mcqDrafts.first().subjectName)
    }

    @Test
    fun offlineSubjectMapperPreventsFuzzyStrictMatchAndSubstringKeywordFalsePositives() {
        val subjects = com.example.data.seed.MicrothemeSeedData.subjects

        // Strict mode must NOT fuzzy-match "GS-III" or "Agri" to કૃષિ
        val (strictId, strictName) = com.example.data.pyqimport.OfflineSubjectMapper.mapSubject(
            explicitSubject = "Agri",
            questionAndContext = "crop rabi soil irrigation msp",
            subjects = subjects,
            allowKeywordGuess = false
        )
        assertEquals(null, strictId)
        assertEquals("Agri", strictName)

        // Word-boundary check prevents "microprocessor" -> "crop" and "arabia" -> "rabi"
        val (wordBoundaryId, wordBoundaryName) = com.example.data.pyqimport.OfflineSubjectMapper.mapSubject(
            explicitSubject = "",
            questionAndContext = "A microprocessor chip shipped across Arabia had no agricultural data.",
            subjects = subjects,
            allowKeywordGuess = true
        )
        assertEquals(null, wordBoundaryId)
        assertEquals("", wordBoundaryName)

        // Unlimited AI evaluation flag must stay enabled
        assertTrue(com.example.data.mains.UNLIMITED_AI_EVALUATIONS)
    }

    @Test
    fun translatedPdfSanitizerRemovesMarkupInsideTableCellsAndPreservesContent() {
        val cleaned = com.example.data.translator.TranslatedPdfExporter.cleanMarkdownForPdf(
            "| Event | Description |\n" +
                "| --- | --- |\n" +
                "| **Bosnia Crisis**<br>*(1908)* | <span>First bullet</span><br>- Second bullet with 1914 |"
        )
        assertFalse(cleaned.contains("<br>", ignoreCase = true))
        assertFalse(cleaned.contains("<span>", ignoreCase = true))
        assertFalse(cleaned.contains("**"))
        assertTrue(cleaned.contains("Bosnia Crisis"))
        assertTrue(cleaned.contains("1908"))
        assertTrue(cleaned.contains("Second bullet with 1914"))
        assertFalse(cleaned.contains("• -"))

        val inline = com.example.data.translator.TranslatedPdfExporter.cleanMarkdownForPdf(
            "Text with `code`, [link](https://example.com), ~~old~~ and **bold**."
        )
        assertEquals("Text with code, link, old and bold.", inline)

        val escaped = com.example.data.translator.TranslatedPdfExporter.splitMarkdownTableRow(
            "| A \\| B | C |"
        )
        assertEquals(listOf("A | B", "C"), escaped)
    }

    @Test
    fun translationCompletenessDetectsMissingNumbersAcrossIndicDigitSystems() {
        val source = "46\nArticle 21 protects liberty in 1973; spending was 60% in 2024.\n46"
        assertTrue(
            com.example.data.translator.DocumentTranslatorService.missingNumericMarkers(
                source,
                "અનુચ્છેદ 21 રક્ષણ આપે છે; ૧૯૭૩ અને ૨૦૨૪ માં ૬૦% ખર્ચ."
            ).isEmpty()
        )
        val missing = com.example.data.translator.DocumentTranslatorService.missingNumericMarkers(
            source,
            "અનુચ્છેદ 21 રક્ષણ આપે છે; 1973 માં ખર્ચ થયો."
        )
        assertTrue(missing.contains("60"))
        assertTrue(missing.contains("2024"))
        assertFalse(missing.contains("46"))
    }

    @Test
    fun renderedNumericValidationDoesNotHideMissingMarkerBehindAnotherPage() {
        val record = DocumentTranslationRecord(
            id = "numeric-test",
            title = "Numeric test",
            sourceType = "PDF",
            pages = listOf(
                TranslatedPageBlock(
                    pageNumber = 1,
                    printedPageNumber = "46",
                    sourceText = "Article 2024",
                    translatedText = "અનુચ્છેદ 2024"
                ),
                TranslatedPageBlock(
                    pageNumber = 2,
                    printedPageNumber = "47",
                    sourceText = "Article 2024",
                    translatedText = "અનુચ્છેદ 2024"
                )
            )
        )
        val extractedPages = listOf(
            "પૃષ્ઠ 46\nઅનુચ્છેદ 2024\nPage 1",
            "પૃષ્ઠ 47\nPage 2"
        )
        val missing = TranslatedPdfValidator.missingRenderedNumericMarkers(record, extractedPages)
        assertTrue(missing.contains("p2:2024"))
        assertFalse(missing.contains("p1:2024"))

        val fallback = TranslatedPdfValidator.missingRenderedNumericMarkers(
            record,
            listOf("2024")
        )
        assertTrue(fallback.contains("rendered:2024"))
    }

    @Test
    fun translationCompletenessCountsRepeatedNumericMarkers() {
        val missing = DocumentTranslatorService.missingNumericMarkers(
            "Values 2024 and 2024",
            "મૂલ્ય 2024"
        )
        assertEquals(1, missing.count { it == "2024" })
    }

    @Test
    fun printedPageDetectionIgnoresYearsInsideBody() {
        assertEquals(
            46,
            com.example.data.translator.DocumentTranslatorService.detectPrintedPageNumber(
                "46\nWorld War I began in 1914\n"
            )
        )
        assertEquals(
            null,
            com.example.data.translator.DocumentTranslatorService.detectPrintedPageNumber(
                "World War I began in 1914\nAnother paragraph"
            )
        )
    }
    @Test
    fun parseVerbatimQuestionsJsonAcceptsBareTopLevelArrayFromFallbackModel() {
        // Real question from the attached 40-page answer-key PDF (Q4, Gujarati,
        // six statements, numeric options, no printed answer key on that page).
        // The fallback Gemini model returned responses as a bare JSON array like
        // this one, which used to throw
        // "Value [...] of type JSONArray cannot be converted to JSONObject"
        // and abort the whole file import before Preview & Save.
        val json = """
            [
              {
                "questionNumber": "4",
                "questionText": "નીચે આપેલા P, Q, R, S, T, U માંથી કેટલી બધી સંખ્યા સરખી છે? (Q1–4 માટે)",
                "statements": ["P = 25", "Q = 40", "R = 7 × P", "S = (U ÷ T) + (R – Q)", "T = 16", "U = 55"],
                "optionA": "7",
                "optionB": "14",
                "optionC": "0",
                "optionD": "42",
                "optionE": "",
                "correctOption": "",
                "explanation": "",
                "examName": "",
                "examYear": 0,
                "paper": "",
                "subjectHint": "",
                "topicName": "",
                "questionFormat": "MCQ",
                "language": "GU"
              }
            ]
        """.trimIndent()

        val batch = VerbatimPdfPyqService.parseVerbatimQuestionsJson(
            rawJson = json,
            sourceName = "ICT_Officer_BVB_Answer_Key.pdf",
            pageNumber = 4,
            examFallback = OfflineExamCategory.UPSC.code,
            yearFallback = 2026,
            digitalSourceText = null,
            importMode = "AI_VERBATIM_PDF_TEXT",
            subjects = subjects
        )

        assertEquals(1, batch.mcqDrafts.size)
        // Bare array carries no header fields → year/exam fall back to defaults.
        assertEquals(2026, batch.detectedYear)
        assertEquals(OfflineExamCategory.UPSC.code, batch.detectedExam)

        val mcq = batch.mcqDrafts.first()
        assertEquals("4", mcq.questionNumber)
        assertEquals("નીચે આપેલા P, Q, R, S, T, U માંથી કેટલી બધી સંખ્યા સરખી છે? (Q1–4 માટે)", mcq.questionText)
        assertEquals(6, mcq.statements.size)
        assertEquals("7", mcq.optionA)
        assertEquals("14", mcq.optionB)
        assertEquals("0", mcq.optionC)
        assertEquals("42", mcq.optionD)
        assertTrue(mcq.correctOption.isBlank())
        assertEquals(OfflineQuestionType.FIVE_OR_MORE_STATEMENTS.code, mcq.questionType)
    }

    @Test
    fun parseVerbatimQuestionsJsonAcceptsSingleQuestionObjectAndEmptyArray() {
        val single = """{"questionNumber":"1","questionText":"Which one of the following is the largest","optionA":"A option","optionB":"B option","optionC":"C option","optionD":"D option","questionFormat":"MCQ","language":"EN"}"""
        val singleBatch = VerbatimPdfPyqService.parseVerbatimQuestionsJson(
            rawJson = single,
            sourceName = "one.pdf",
            pageNumber = 1,
            examFallback = OfflineExamCategory.UPSC.code,
            yearFallback = 2025,
            digitalSourceText = null,
            importMode = "AI_VERBATIM_PDF_TEXT",
            subjects = subjects
        )
        assertEquals(1, singleBatch.mcqDrafts.size)
        assertEquals("1", singleBatch.mcqDrafts.first().questionNumber)

        // A bare empty array (instructions-only pages from the fallback model)
        // must parse to an empty batch instead of throwing.
        val emptyBatch = VerbatimPdfPyqService.parseVerbatimQuestionsJson(
            rawJson = "[]",
            sourceName = "instructions.pdf",
            pageNumber = 1,
            examFallback = OfflineExamCategory.UPSC.code,
            yearFallback = 2025,
            digitalSourceText = null,
            importMode = "AI_VERBATIM_PDF_TEXT",
            subjects = subjects
        )
        assertTrue(emptyBatch.mcqDrafts.isEmpty())
        assertTrue(emptyBatch.mainsDrafts.isEmpty())

        // questions given as a single object instead of an array.
        val wrapped = """{"questions":{"questionNumber":"9","questionText":"Match the following pair","statements":["I. First item","II. Second item"],"optionA":"a","optionB":"b","optionC":"c","optionD":"d","questionFormat":"MCQ","language":"EN"}}"""
        val wrappedBatch = VerbatimPdfPyqService.parseVerbatimQuestionsJson(
            rawJson = wrapped,
            sourceName = "wrapped.pdf",
            pageNumber = 2,
            examFallback = OfflineExamCategory.UPSC.code,
            yearFallback = 2025,
            digitalSourceText = null,
            importMode = "AI_VERBATIM_PDF_TEXT",
            subjects = subjects
        )
        assertEquals(1, wrappedBatch.mcqDrafts.size)
        assertEquals("9", wrappedBatch.mcqDrafts.first().questionNumber)
        assertEquals(2, wrappedBatch.mcqDrafts.first().statements.size)
    }


    // ---------------------------------------------------------------------------------
    // Force Vision OFF: a page whose text layer is a broken font mapping, and an AI answer
    // that arrives cut off. Both used to end with the raw JSON pasted into the warnings card
    // and nothing imported; both are now repaired / re-read instead of aborting the file.
    // ---------------------------------------------------------------------------------

    @Test
    fun pyqJsonSalvageKeepsCompleteQuestionsAndDropsTheTruncatedTail() {
        val truncated = """{"detectedYearHeader":2026,"detectedExamHeader":"GPSC","questions":[""" +
            """{"questionNumber":"1","questionText":"First question","optionA":"a","optionB":"b","optionC":"c","optionD":"d"},""" +
            """{"questionNumber":"2","questionText":"Second quest"""

        val salvaged = PyqJsonSalvage.repairTruncated(truncated)
        assertNotNull(salvaged)
        assertEquals(1, salvaged!!.keptObjectCount)

        // The rebuilt document is valid JSON and keeps the page header fields.
        val root = org.json.JSONObject(salvaged.json)
        assertEquals(2026, root.optInt("detectedYearHeader"))
        assertEquals("GPSC", root.optString("detectedExamHeader"))
        val questions = root.getJSONArray("questions")
        assertEquals(1, questions.length())
        assertEquals("First question", questions.getJSONObject(0).optString("questionText"))
    }

    @Test
    fun pyqJsonSalvageHandlesBareArrayAndBracketsInsideStrings() {
        val bareArray = """[{"questionText":"statement [a] {b} \"quoted\"","optionA":"a","optionB":"b","optionC":"c","optionD":"d"},{"questionTex"""
        val salvaged = PyqJsonSalvage.repairTruncated(bareArray)
        assertNotNull(salvaged)
        assertEquals(1, salvaged!!.keptObjectCount)
        val arr = org.json.JSONArray(salvaged.json)
        assertEquals(1, arr.length())
        assertEquals("statement [a] {b} \"quoted\"", arr.getJSONObject(0).optString("questionText"))

        // Nothing recognizable -> no repair, caller keeps its own error.
        assertNull(PyqJsonSalvage.repairTruncated("not json at all"))
    }

    @Test
    fun parseVerbatimQuestionsJsonSalvagesTruncatedAnswerInsteadOfThrowing() {
        val truncated = """{"questions":[{"questionNumber":"1","questionText":"નીચેનામાંથી કયું વિધાન બંધારણ વિશે સાચું છે?","optionA":"સર્વોચ્ચ ન્યાયાલય","optionB":"રાષ્ટ્રપતિ","optionC":"સંસદ","optionD":"મંત્રીમંડળ","questionFormat":"MCQ","language":"GU"},{"questionNumber":"2","questionText":"અધૂરો પ્રશ્ન"""

        val batch = VerbatimPdfPyqService.parseVerbatimQuestionsJson(
            rawJson = truncated,
            sourceName = "truncated.pdf",
            pageNumber = 3,
            examFallback = OfflineExamCategory.UPSC.code,
            yearFallback = 2026,
            digitalSourceText = null,
            importMode = "AI_VERBATIM_PDF_TEXT",
            subjects = subjects
        )

        assertEquals(1, batch.mcqDrafts.size)
        assertEquals("નીચેનામાંથી કયું વિધાન બંધારણ વિશે સાચું છે?", batch.mcqDrafts.first().questionText)
        assertTrue(batch.warnings.any { it.contains("અધૂરો") })
        // The raw payload must never be echoed into the warnings card.
        assertFalse(batch.warnings.any { it.contains("questionText") })
    }

    @Test
    fun parseVerbatimQuestionsJsonReturnsEmptyBatchAndNoteWhenNothingCanBeSalvaged() {
        val batch = VerbatimPdfPyqService.parseVerbatimQuestionsJson(
            rawJson = """{"questions":[{"questionNumber":"1","quest""",
            sourceName = "truncated.pdf",
            pageNumber = 4,
            examFallback = OfflineExamCategory.UPSC.code,
            yearFallback = 2026,
            digitalSourceText = null,
            importMode = "AI_VERBATIM_PDF_TEXT",
            subjects = subjects
        )
        assertTrue(batch.mcqDrafts.isEmpty())
        assertTrue(batch.mainsDrafts.isEmpty())
        assertTrue(batch.warnings.any { it.contains("કોઈ પ્રશ્ન ન મળ્યો") })
    }

    @Test
    fun parseVerbatimQuestionsJsonFlagsGarbledTextLayer() {
        val batch = VerbatimPdfPyqService.parseVerbatimQuestionsJson(
            rawJson = """{"detectedYearHeader":2026,"detectedExamHeader":"GPSC","textGarbled":true,"questions":[]}""",
            sourceName = "legacy-font.pdf",
            pageNumber = 1,
            examFallback = OfflineExamCategory.GPSC.code,
            yearFallback = 0,
            digitalSourceText = null,
            importMode = "AI_VERBATIM_PDF_TEXT",
            subjects = subjects
        )
        assertTrue(batch.textGarbled)
        assertTrue(batch.mcqDrafts.isEmpty())
        assertTrue(batch.warnings.any { it.contains("Vision OCR") })
    }

    @Test
    fun looksLikeBrokenGujaratiFontMappingDetectsLegacyFontTextLayer() {
        // Real Gujarati exam page: question numbers, (a)/(b) markers, punctuation.
        val realPage = """
            (1) ભારતીય બંધારણના અનુચ્છેદ ૩૨ મુજબ બંધારણીય ઉપચારોનો અધિકાર કોને છે?
            (a) સર્વોચ્ચ ન્યાયાલયને (b) રાષ્ટ્રપતિને (c) સંસદને (d) મંત્રીમંડળને
            (2) નીચેનામાંથી કયું વિધાન સાચું છે? 2026 પ્રશ્નપત્ર
        """.trimIndent()
        assertFalse(VerbatimPdfPyqService.looksLikeBrokenGujaratiFontMapping(realPage))

        // Broken legacy font: valid Gujarati codepoints, no numbers, no punctuation at all.
        val garbled = ("ઝોલો લોલોની લિલોચીમી લિલોખી ઝોલો કૉલો વિલ્લી કોલો લિલોચીમી સ્ટેટ્સ ").repeat(3)
        assertTrue(VerbatimPdfPyqService.looksLikeBrokenGujaratiFontMapping(garbled))

        // English pages and very short snippets are never touched.
        assertFalse(VerbatimPdfPyqService.looksLikeBrokenGujaratiFontMapping("Consider the following statements about the Constitution"))
        assertFalse(VerbatimPdfPyqService.looksLikeBrokenGujaratiFontMapping("ટૂંકું ટેક્સ્ટ"))
    }

    @Test
    fun friendlyImportErrorNeverEchoesTheRawJsonPayload() {
        val raw = """Unterminated object at character 1177 of {"questions": [ { "questionText": "ઝોલો લોલોની", "statements": ["""
        val message = VerbatimPdfPyqService.friendlyImportError(RuntimeException(raw))
        assertTrue(message.contains("અધૂરો"))
        assertFalse(message.contains("1177"))
        assertFalse(message.contains("questionText"))

        val long = VerbatimPdfPyqService.friendlyImportError(RuntimeException("x".repeat(400)))
        assertTrue(long.length <= 161)
        assertEquals("અજાણી ભૂલ આવી.", VerbatimPdfPyqService.friendlyImportError(RuntimeException()))
    }

    @Test
    fun pyqJsonSalvageStripsMarkdownCodeFences() {
        val fenced = "```json\n{\"questions\":[]}\n```"
        assertEquals("{\"questions\":[]}", PyqJsonSalvage.stripCodeFences(fenced))
    }
}
