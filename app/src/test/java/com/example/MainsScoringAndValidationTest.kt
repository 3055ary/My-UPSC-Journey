package com.example

import com.example.data.mains.AnswerLanguage
import com.example.data.mains.InlineAnnotation
import com.example.data.mains.MAINS_SOURCE_REVIEW_PENDING
import com.example.data.mains.MAINS_SOURCE_REVIEW_PRACTICE
import com.example.data.mains.MAINS_SOURCE_REVIEW_VERIFIED
import com.example.data.mains.MainsPaperType
import com.example.data.mains.MainsPyqRecord
import com.example.data.mains.MainsPyqSeedBank
import com.example.data.mains.MainsScoringMath
import com.example.data.mains.RubricItem
import com.example.data.mains.hasLegacyOfficialFlag
import com.example.data.mains.hasVerifiedOfficialStatus
import com.example.data.mains.mergeMainsPyqRecords
import com.example.data.mains.normalizedForStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainsScoringAndValidationTest {

    @Test
    fun detectAnswerLanguageRecognizesGujaratiHindiEnglish() {
        assertEquals(
            AnswerLanguage.GU,
            MainsScoringMath.detectAnswerLanguage("ભારતીય બંધારણના મૂળભૂત અધિકારો લોકશાહીનો આધારસ્તંભ છે.")
        )
        assertEquals(
            AnswerLanguage.HI,
            MainsScoringMath.detectAnswerLanguage("भारतीय संविधान के मौलिक अधिकार लोकतंत्र की आधारशिला हैं।")
        )
        assertEquals(
            AnswerLanguage.EN,
            MainsScoringMath.detectAnswerLanguage("Fundamental Rights under Part III form the cornerstone of Indian democracy.")
        )
    }

    @Test
    fun rubricSpecificationsSumTo100AcrossPaperTypes() {
        val gs2 = MainsScoringMath.expectedRubricSpec(MainsPaperType.GS2, "Discuss judicial review.")
        assertEquals(100, gs2.sumOf { it.second })

        val gs4Case = MainsScoringMath.expectedRubricSpec(
            MainsPaperType.GS4,
            "You are a District Magistrate facing an ethical dilemma in a flood relief case study."
        )
        assertEquals(100, gs4Case.sumOf { it.second })

        val essay = MainsScoringMath.expectedRubricSpec(MainsPaperType.ESSAY, "Wisdom finds truth.")
        assertEquals(100, essay.sumOf { it.second })
    }

    @Test
    fun computeAndScaleScoresClampInvalidAiNumbers() {
        val items = listOf(
            RubricItem("Demand of the Question", 25, 30.0, "clamped to 25"),
            RubricItem("Content Accuracy & Depth", 30, 20.0, "ok"),
            RubricItem("Structure & Coherence", 15, -5.0, "clamped to 0"),
            RubricItem("Citations", 15, 10.0, "ok"),
            RubricItem("Presentation", 10, 8.0, "ok"),
            RubricItem("Word Limit", 5, 4.0, "ok")
        )
        // Clamped sum = 25 + 20 + 0 + 10 + 8 + 4 = 67.0
        val outOf100 = MainsScoringMath.computeScoreOutOf100(items)
        assertEquals(67.0, outOf100, 0.01)

        assertEquals(6.7, MainsScoringMath.scaleScore(outOf100, 10.0), 0.01)
        assertEquals(10.0, MainsScoringMath.scaleScore(outOf100, 15.0), 0.01)
        assertEquals(13.4, MainsScoringMath.scaleScore(outOf100, 20.0), 0.01)
        assertEquals(83.8, MainsScoringMath.scaleScore(outOf100, 125.0), 0.01)
    }

    @Test
    fun filterValidAnnotationsDropsFabricatedQuotes() {
        val answer = "Article 21 protects life and personal liberty.\n\nKesavananda Bharati established basic structure."
        val raw = listOf(
            InlineAnnotation("Article 21 protects life and personal liberty.", "STRENGTH", "Good citation"),
            InlineAnnotation("Kesavananda Bharati\nestablished basic structure.", "STRENGTH", "Whitespace normalized match"),
            InlineAnnotation("Article 999 creates unlimited powers", "WEAKNESS", "Hallucinated quote")
        )
        val filtered = MainsScoringMath.filterValidAnnotations(raw, answer)
        assertEquals(2, filtered.size)
        assertTrue(filtered.none { it.quote.contains("999") })
    }

    @Test
    fun parseAndValidateEvaluationJsonEnforcesBlankPenaltyAndTop3Cap() {
        val sampleAnswer = "Article 32 provides constitutional remedies. Dr. Ambedkar called it the heart and soul of the Constitution."
        val json = """
            {
              "isOffTopicOrBlank": false,
              "rubric": [
                {"criterion": "Demand of the Question", "maxScore": 25, "score": 20, "reason": "Direct"},
                {"criterion": "Content Accuracy & Depth", "maxScore": 30, "score": 22, "reason": "Accurate"},
                {"criterion": "Structure & Coherence", "maxScore": 15, "score": 11, "reason": "Clear"},
                {"criterion": "Examples, Data & Constitutional/Committee Citations", "maxScore": 15, "score": 12, "reason": "Art 32 cited"},
                {"criterion": "Presentation & Clarity", "maxScore": 10, "score": 8, "reason": "Concise"},
                {"criterion": "Word Limit Adherence", "maxScore": 5, "score": 4, "reason": "Within limit"}
              ],
              "demandAnswered": ["Constitutional remedies explained"],
              "demandMissed": ["Writ jurisdiction scope"],
              "intro": {"score": 12, "maxScore": 15, "reviewedText": "Article 32", "feedback": "Strong start", "suggestedRewrite": "Better hook"},
              "body": {"score": 52, "maxScore": 70, "reviewedText": "Ambedkar quote", "feedback": "Add writs", "suggestedRewrite": "Include Habeas Corpus"},
              "conclusion": {"score": 13, "maxScore": 15, "reviewedText": "Heart and soul", "feedback": "Good", "suggestedRewrite": "Link to rule of law"},
              "annotations": [
                {"quote": "Article 32 provides constitutional remedies.", "type": "STRENGTH", "comment": "Precise constitutional anchor"},
                {"quote": "This text does not exist in answer", "type": "WEAKNESS", "comment": "Should be filtered out"}
              ],
              "strengths": ["Clear constitutional framing"],
              "gaps": ["Missing 5 writs"],
              "topImprovements": ["1", "2", "3", "4"],
              "doubtfulClaims": [],
              "modelAnswer": "Model text",
              "summaryVerdict": "Well structured answer"
            }
        """.trimIndent()

        val validRes = MainsScoringMath.parseAndValidateEvaluationJson(
            rawJson = json,
            answerText = sampleAnswer,
            paperType = MainsPaperType.GS2,
            questionText = "Discuss significance of Article 32.",
            maxMarks = 15.0,
            expectedLang = AnswerLanguage.EN,
            modelUsed = "gemini-4-hydrogen",
            promptTokens = 100,
            outputTokens = 200
        )
        assertTrue(validRes.isSuccess)
        val evaluated = validRes.getOrThrow()
        assertFalse(evaluated.isOffTopicOrBlank)
        assertEquals(77.0, evaluated.scoreOutOf100, 0.01)
        assertEquals(11.6, evaluated.scaledMarks, 0.01)
        assertEquals(1, evaluated.annotations.size)
        assertEquals(3, evaluated.topImprovements.size)

        val blankRes = MainsScoringMath.parseAndValidateEvaluationJson(
            rawJson = json,
            answerText = "too short",
            paperType = MainsPaperType.GS2,
            questionText = "Discuss significance of Article 32.",
            maxMarks = 15.0,
            expectedLang = AnswerLanguage.EN,
            modelUsed = "gemini-4-hydrogen",
            promptTokens = 10,
            outputTokens = 10
        ).getOrThrow()
        assertTrue(blankRes.isOffTopicOrBlank)
        assertEquals(0.0, blankRes.scoreOutOf100, 0.01)
        assertEquals(0.0, blankRes.scaledMarks, 0.01)

        val malformed = MainsScoringMath.parseAndValidateEvaluationJson(
            rawJson = "{invalid json",
            answerText = sampleAnswer,
            paperType = MainsPaperType.GS2,
            questionText = "Discuss",
            maxMarks = 15.0,
            expectedLang = AnswerLanguage.EN,
            modelUsed = "gemini-4-hydrogen",
            promptTokens = 0,
            outputTokens = 0
        )
        assertTrue(malformed.isFailure)
    }

    @Test
    fun pyqSeedBankCovers2019To2024AcrossAllPapersWithUniqueIds() {
        val questions = com.example.data.mains.MainsPyqSeedBank.curatedQuestions
        assertEquals(20, questions.size)
        assertTrue(questions.none { it.isOfficial })
        assertEquals(questions.size, questions.map { it.id }.toSet().size)
        assertEquals(
            mapOf("GS1" to 5, "GS2" to 5, "GS3" to 5, "GS4" to 3, "ESSAY" to 2),
            questions.groupingBy { it.paperType }.eachCount()
        )
        assertEquals(
            mapOf(2019 to 2, 2020 to 1, 2021 to 1, 2022 to 1, 2023 to 7, 2024 to 8),
            questions.groupingBy { it.year }.eachCount()
        )
        assertTrue(questions.all {
            it.maxMarks > 0.0 && it.wordLimit >= 100 &&
                it.questionText.isNotBlank() && it.source.isNotBlank()
        })
        assertTrue(questions.all { !it.hasVerifiedOfficialStatus() })
        assertTrue(questions.filter { it.id != "upsc_2023_gs4_case_1" }.all {
            it.sourceReviewStatus == MAINS_SOURCE_REVIEW_PENDING &&
                it.source.contains("verification pending", ignoreCase = true)
        })
        val practiceCase = questions.single { it.id == "upsc_2023_gs4_case_1" }
        assertEquals(MAINS_SOURCE_REVIEW_PRACTICE, practiceCase.sourceReviewStatus)
        assertTrue(practiceCase.source.contains("not an official", ignoreCase = true))
    }

    @Test
    fun bundledMergeDoesNotOverwriteCloudVerification() {
        val bundled = MainsPyqSeedBank.curatedQuestions
        val verifiedCloud = MainsPyqRecord(
            id = bundled.first().id,
            isOfficial = true,
            sourceReviewStatus = MAINS_SOURCE_REVIEW_VERIFIED,
            source = "Admin-verified source"
        )
        val legacyCloud = MainsPyqRecord(id = "legacy-cloud", isOfficial = true)
        val bundledIds = bundled.map { it.id }.toSet()
        val merged = mergeMainsPyqRecords(listOf(verifiedCloud, legacyCloud), bundled)

        assertEquals(bundled.size + 1, merged.size)
        assertTrue(merged.single { it.id == verifiedCloud.id }.isOfficial)
        assertTrue(merged.single { it.id == legacyCloud.id }.isOfficial)
        assertTrue(merged.filter { it.id in bundledIds && it.id != verifiedCloud.id }.none { it.isOfficial })
    }

    @Test
    fun pendingProvenanceCannotBePromotedDuringStorageNormalization() {
        val pending = MainsPyqRecord(
            isOfficial = true,
            sourceReviewStatus = MAINS_SOURCE_REVIEW_PENDING
        ).normalizedForStorage()
        assertFalse(pending.isOfficial)
        assertEquals(MAINS_SOURCE_REVIEW_PENDING, pending.sourceReviewStatus)

        // Existing cloud documents without the new field retain their flag, but it is
        // not promoted to an explicit verified status.
        val legacy = MainsPyqRecord(isOfficial = true).normalizedForStorage()
        assertTrue(legacy.isOfficial)
        assertTrue(legacy.hasLegacyOfficialFlag())
        assertFalse(legacy.hasVerifiedOfficialStatus())
        assertEquals("", legacy.sourceReviewStatus)
    }

    @Test
    fun parseMarkdownAnnotatedStringStripsMarkdownAndPreservesContent() {
        val annotated = com.example.ui.components.parseMarkdownAnnotatedString(
            "# ભારતીય સંઘવાદ\n- **Article 246** કેન્દ્ર-રાજ્ય યાદી\n* સહકારી સંઘવાદ"
        )
        val plain = annotated.text
        assertFalse(plain.contains("**"))
        assertFalse(plain.contains("# "))
        assertTrue(plain.contains("ભારતીય સંઘવાદ"))
        assertTrue(plain.contains("• Article 246 કેન્દ્ર-રાજ્ય યાદી"))
        assertTrue(plain.contains("• સહકારી સંઘવાદ"))
    }

    @Test
    fun smartNotesPdfExporterFormatsMultilingualBodyAndSourcesCleanly() {
        val note = com.example.data.mains.SmartNoteRecord(
            id = "note_test_1",
            title = "Constitutional Remedies",
            topic = "ભારતીય રાજવ્યવસ્થા",
            language = "GU",
            contentMarkdown = "## પરિચય\nભારતીય બંધારણના **Article 32** મુજબ નાગરિકોને સુપ્રીમ કોર્ટમાં જવાની સુવિધા મળે છે.",
            sourcesJson = MainsScoringMath.encodeSmartNoteSources(
                listOf(com.example.data.mains.SmartNoteSource("Constitution of India", "https://legislative.gov.in"))
            ),
            tags = listOf("GS2", "Polity")
        )
        val formatted = com.example.data.mains.SmartNotesPdfExporter.buildFormattedExportText(note)
        assertTrue(formatted.contains("Constitutional Remedies"))
        assertTrue(formatted.contains("ભારતીય રાજવ્યવસ્થા"))
        assertTrue(formatted.contains("Tags: GS2, Polity"))
        assertFalse(formatted.contains("**"))
        assertFalse(formatted.contains("## "))
        assertTrue(formatted.contains("Verified Sources"))
        assertTrue(formatted.contains("https://legislative.gov.in"))
    }

    @Test
    fun parseAndValidateEvaluationJsonParsesStructureContentAndKeywordsTriad() {
        val sampleAnswer = "Article 21 guarantees the right to life and personal liberty. In Maneka Gandhi vs Union of India (1978), the Supreme Court established due process of law and golden triangle with Articles 14 and 19."
        val json = """
            {
              "isOffTopicOrBlank": false,
              "structureScore": 125,
              "structureFeedback": "Clear introduction with constitutional article, logical body headings, forward-looking conclusion.",
              "contentScore": 84,
              "contentFeedback": "Strong Supreme Court precedent coverage; add comparative global context.",
              "keywordsScore": -10,
              "keywordsFeedback": "Good constitutional terms; include Justice Puttaswamy judgment.",
              "keywordsUsed": ["Article 21", "Maneka Gandhi", "Article 21", "Due Process"],
              "keywordsMissing": ["Puttaswamy", "Procedure Established by Law"],
              "rubric": [
                {"criterion": "Demand of the Question", "maxScore": 25, "score": 21, "reason": "Direct"},
                {"criterion": "Content Accuracy & Depth", "maxScore": 30, "score": 25, "reason": "Accurate"},
                {"criterion": "Structure & Coherence", "maxScore": 15, "score": 13, "reason": "Clear"},
                {"criterion": "Examples, Data & Constitutional/Committee Citations", "maxScore": 15, "score": 13, "reason": "Cited"},
                {"criterion": "Presentation & Clarity", "maxScore": 10, "score": 8, "reason": "Crisp"},
                {"criterion": "Word Limit Adherence", "maxScore": 5, "score": 4, "reason": "Good"}
              ],
              "demandAnswered": ["Right to Life evolution"],
              "demandMissed": ["Privacy linkage"],
              "intro": {"score": 13, "maxScore": 15, "reviewedText": "Article 21", "feedback": "Crisp", "suggestedRewrite": ""},
              "body": {"score": 58, "maxScore": 70, "reviewedText": "Maneka Gandhi", "feedback": "Rich", "suggestedRewrite": ""},
              "conclusion": {"score": 13, "maxScore": 15, "reviewedText": "Golden triangle", "feedback": "Balanced", "suggestedRewrite": ""},
              "annotations": [],
              "strengths": ["Case law"],
              "gaps": ["Missing Puttaswamy"],
              "topImprovements": ["Add Puttaswamy case"],
              "doubtfulClaims": [],
              "modelAnswer": "Model answer text",
              "summaryVerdict": "Strong UPSC answer."
            }
        """.trimIndent()

        val result = MainsScoringMath.parseAndValidateEvaluationJson(
            rawJson = json,
            answerText = sampleAnswer,
            paperType = MainsPaperType.GS2,
            questionText = "Explain expansion of Article 21.",
            maxMarks = 15.0,
            expectedLang = AnswerLanguage.EN,
            modelUsed = "gemini-4-hydrogen",
            promptTokens = 120,
            outputTokens = 300
        ).getOrThrow()

        assertEquals(100, result.structureScore)
        assertEquals(84, result.contentScore)
        assertEquals(0, result.keywordsScore)
        assertEquals(listOf("Article 21", "Maneka Gandhi", "Due Process"), result.keywordsUsed)
        assertEquals(listOf("Puttaswamy", "Procedure Established by Law"), result.keywordsMissing)
        assertTrue(result.structureFeedback.contains("Clear introduction"))
        assertTrue(result.contentFeedback.contains("Strong Supreme Court"))
        assertTrue(result.keywordsFeedback.contains("Puttaswamy"))

        val record = MainsScoringMath.resultToRecord(
            evalId = "eval_123",
            userId = "",
            paperType = MainsPaperType.GS2,
            questionText = "Explain expansion of Article 21.",
            topicTag = "Polity",
            maxMarks = 15.0,
            wordLimit = 250,
            answerText = sampleAnswer,
            inputMode = "TYPED",
            ocrConfidenceNote = "",
            parentEvalId = "",
            pyqId = "",
            result = result
        )
        assertEquals(100, record.structureScore)
        assertEquals(84, record.contentScore)
        assertEquals(listOf("Article 21", "Maneka Gandhi", "Due Process"), record.keywordsUsed)

        // Blank answer zeros all triad scores and clears used keywords
        val blankResult = MainsScoringMath.parseAndValidateEvaluationJson(
            rawJson = json,
            answerText = "short",
            paperType = MainsPaperType.GS2,
            questionText = "Explain expansion of Article 21.",
            maxMarks = 15.0,
            expectedLang = AnswerLanguage.EN,
            modelUsed = "gemini-4-hydrogen",
            promptTokens = 10,
            outputTokens = 10
        ).getOrThrow()
        assertEquals(0, blankResult.structureScore)
        assertEquals(0, blankResult.contentScore)
        assertEquals(0, blankResult.keywordsScore)
        assertTrue(blankResult.keywordsUsed.isEmpty())
    }

    @Test
    fun roundToQuarterAndFormatMarkWorkLikeRealAnswerSheets() {
        assertEquals(11.75, MainsScoringMath.roundToQuarter(11.72), 0.001)
        assertEquals(8.5, MainsScoringMath.roundToQuarter(8.48), 0.001)
        assertEquals(0.75, MainsScoringMath.roundToQuarter(0.77), 0.001)
        assertEquals("11.75", MainsScoringMath.formatMark(11.75))
        assertEquals("8.5", MainsScoringMath.formatMark(8.5))
        assertEquals("20", MainsScoringMath.formatMark(20.0))
        assertEquals("1.25", MainsScoringMath.formatMark(1.25))
    }

    @Test
    fun compute4PartBreakdownSumsCleanlyToMaxMarks() {
        val intro = com.example.data.mains.SectionFeedback(10, 15, "", "", "")
        val body = com.example.data.mains.SectionFeedback(45, 70, "", "", "")
        val concl = com.example.data.mains.SectionFeedback(6, 15, "", "", "")
        val b = MainsScoringMath.compute4PartBreakdown(
            maxMarks = 20.0,
            intro = intro,
            body = body,
            conclusion = concl,
            structurePct = 45,
            scoreOutOf100 = 58.75
        )
        assertEquals(2.0, b.introMax, 0.01)
        assertEquals(13.0, b.bodyMax, 0.01)
        assertEquals(3.0, b.structureMax, 0.01)
        assertEquals(2.0, b.conclusionMax, 0.01)
        assertEquals(20.0, b.totalMax, 0.01)
        assertTrue(b.totalScore in 0.0..20.0)
    }

    @Test
    fun parsePageAnnotationsClampsBoundsAndDefaultsLabels() {
        val arr = org.json.JSONArray(
            """
            [
              {"pageNumber": 99, "side": "RIGHT", "yStartPct": 0.99, "yEndPct": 1.2, "type": "STRENGTH", "comment": "Good diagram"},
              {"pageNumber": -2, "side": "LEFT", "yStartPct": -0.5, "yEndPct": 0.0, "type": "UNKNOWN", "label": "", "comment": "Needs article citation"},
              {"pageNumber": 1, "side": "RIGHT", "yStartPct": 0.2, "yEndPct": 0.3, "type": "WEAKNESS", "comment": "   "}
            ]
            """.trimIndent()
        )
        val parsed = MainsScoringMath.parsePageAnnotations(arr, totalPages = 4)
        assertEquals(2, parsed.size)
        assertEquals(4, parsed[0].pageNumber)
        assertTrue(parsed[0].yStartPct <= 0.88f && parsed[0].yEndPct <= 0.96f)
        assertEquals(1, parsed[1].pageNumber)
        assertEquals("IMPROVE", parsed[1].type)
        assertEquals("Improve", parsed[1].label)
        assertTrue(parsed[1].yStartPct >= 0.05f && parsed[1].yEndPct > parsed[1].yStartPct)
    }

    @Test
    fun parseAnalysisSummaryDetectsWordLimitStatus() {
        val exceeded = MainsScoringMath.parseAnalysisSummary(
            obj = null,
            wordCount = 472,
            wordLimit = 300,
            strengths = listOf("Good historical flow"),
            gaps = listOf("Missing map"),
            topImprovements = listOf("Add town planning diagram"),
            summaryVerdict = "Solid attempt",
            structureScore = 62,
            contentScore = 68
        )
        assertEquals("EXCEEDED", exceeded.wordLimitStatus)
        assertTrue(exceeded.hasIntroduction)
        assertTrue(exceeded.hasSubheadings)

        val under = MainsScoringMath.parseAnalysisSummary(
            obj = null,
            wordCount = 120,
            wordLimit = 300,
            strengths = emptyList(),
            gaps = emptyList(),
            topImprovements = emptyList(),
            summaryVerdict = "",
            structureScore = 40,
            contentScore = 40
        )
        assertEquals("UNDER", under.wordLimitStatus)
    }

    @Test
    fun parseVisionEvaluationJsonHandlesMultiQuestionGpscAndQuarterMarks() {
        val config = com.example.data.mains.EvaluationSetupConfig(
            examType = com.example.data.mains.EvaluationExamType.GPSC,
            paperCategory = com.example.data.mains.PaperCategory.GS,
            paperType = MainsPaperType.GS1,
            scope = com.example.data.mains.EvaluationScope.MULTIPLE,
            languageCode = "GU"
        )
        val raw = """
            {
              "questions": [
                {
                  "questionNumber": 1,
                  "detectedQuestion": "સિંધુખીણ સભ્યતાનાં લક્ષણો. (GPSC / 30 / 21-22)",
                  "detectedMaxMarks": 20,
                  "detectedWordLimit": 300,
                  "extractedAnswerText": "સિંધુખીણ સભ્યતા એ વિશ્વની પ્રાચીન નગર સભ્યતા છે.",
                  "detectedWordCount": 472,
                  "isOffTopicOrBlank": false,
                  "rubric": [],
                  "breakdown4Part": {
                    "introScore": 1.25, "introMax": 2,
                    "bodyScore": 8.5, "bodyMax": 13,
                    "structureScore": 1.25, "structureMax": 3,
                    "conclusionScore": 0.75, "conclusionMax": 2
                  },
                  "pageAnnotations": [
                    {"pageNumber": 1, "side": "RIGHT", "yStartPct": 0.14, "yEndPct": 0.28, "type": "STRENGTH", "label": "Good Intro", "comment": "ઐતિહાસિક સંદર્ભ સ્પષ્ટ છે."}
                  ],
                  "analysisSummary": {
                    "strengthsHighlights": ["નગર આયોજન"],
                    "weaknessesHighlights": ["નકશો ખૂટે છે"],
                    "valueAdditions": ["ધોળાવીરા ઉદાહરણ"],
                    "wordLimitStatus": "EXCEEDED",
                    "presentationRating": 65,
                    "relevanceRating": 70,
                    "hasIntroduction": true,
                    "hasSubheadings": true,
                    "hasDataOrArticles": false,
                    "hasExamplesOrDiagrams": true,
                    "hasConclusion": true,
                    "suggestions": ["શબ્દ મર્યાદા જાળવો"],
                    "finalVerdict": "સારો પ્રયાસ"
                  },
                  "structureScore": 60,
                  "contentScore": 68,
                  "keywordsScore": 62,
                  "keywordsUsed": ["હડપ્પા", "ધોળાવીરા"],
                  "keywordsMissing": ["મોહેં-જો-દડો"],
                  "demandAnswered": ["નગર આયોજન"],
                  "demandMissed": ["પતનના કારણો"],
                  "intro": {"score": 10, "maxScore": 15, "reviewedText": "", "feedback": "Ok", "suggestedRewrite": ""},
                  "body": {"score": 45, "maxScore": 70, "reviewedText": "", "feedback": "Ok", "suggestedRewrite": ""},
                  "conclusion": {"score": 7, "maxScore": 15, "reviewedText": "", "feedback": "Ok", "suggestedRewrite": ""},
                  "strengths": ["નગર આયોજન"],
                  "gaps": ["નકશો"],
                  "topImprovements": ["સમય મર્યાદા"],
                  "doubtfulClaims": [],
                  "summaryVerdict": "સારો પ્રયાસ"
                }
              ]
            }
        """.trimIndent()

        val parsed = MainsScoringMath.parseVisionEvaluationJson(
            rawJson = raw,
            config = config,
            totalPages = 4,
            questionOverride = "",
            maxMarksOverride = null,
            wordLimitOverride = null,
            modelUsed = "gemini-4-hydrogen",
            promptTokens = 500,
            outputTokens = 700
        )
        assertTrue(parsed.isSuccess)
        val list = parsed.getOrThrow()
        assertEquals(1, list.size)
        val q1 = list.first()
        assertEquals(11.75, q1.scaledMarks, 0.01)
        assertEquals(472, q1.detectedWordCount)
        assertEquals("GU", q1.answerLanguageCode)
        assertEquals(1, q1.pageAnnotations.size)
        assertEquals("EXCEEDED", q1.analysisSummary?.wordLimitStatus)
        assertEquals("", q1.modelAnswer)
    }

    @Test
    fun firestoreRecordModelsDoNotUseDocumentIdOnStoredIdFields() {
        val modelClasses = listOf(
            com.example.data.mains.UserQuotaProfile::class.java,
            com.example.data.mains.MainsEvaluationRecord::class.java,
            com.example.data.mains.MainsMockSessionRecord::class.java,
            com.example.data.mains.SmartNoteRecord::class.java,
            com.example.data.mains.MainsPyqRecord::class.java,
            com.example.data.mains.PyqModelAnswerRecord::class.java,
            com.example.data.mains.AiUsageLogRecord::class.java
        )
        val docIdAnnotation = com.google.firebase.firestore.DocumentId::class.java
        for (cls in modelClasses) {
            val annotatedFields = cls.declaredFields.filter { it.isAnnotationPresent(docIdAnnotation) }
            val annotatedGetters = cls.declaredMethods.filter { it.isAnnotationPresent(docIdAnnotation) }
            assertTrue(
                "${cls.simpleName} must not use @DocumentId because firestore.rules requires stored id/uid/pyqId fields",
                annotatedFields.isEmpty() && annotatedGetters.isEmpty()
            )
        }
    }
    @Test
    fun parseAndValidateEvaluationJsonParsesMentorStyleAspectReviews() {
        val sampleAnswer = "Shola forests are unique montane forests of the Western Ghats forming a biodiversity hotspot with tropical evergreen and deciduous vegetation."
        val json = """
            {
              "isOffTopicOrBlank": false,
              "rubric": [
                {"criterion": "Demand of the Question", "maxScore": 25, "score": 18, "reason": "Direct"},
                {"criterion": "Content Accuracy & Depth", "maxScore": 30, "score": 20, "reason": "Partial depth"},
                {"criterion": "Structure & Coherence", "maxScore": 15, "score": 11, "reason": "Clear"},
                {"criterion": "Examples, Data & Constitutional/Committee Citations", "maxScore": 15, "score": 10, "reason": "Map used"},
                {"criterion": "Presentation & Clarity", "maxScore": 10, "score": 7, "reason": "Neat"},
                {"criterion": "Word Limit Adherence", "maxScore": 5, "score": 4, "reason": "Within"}
              ],
              "aspectReviews": [
                {
                  "aspect": "Introduction",
                  "verdict": "GOOD",
                  "points": [
                    {"kind": "CORRECT", "text": "પશ્ચિમ ઘાટને સાચી રીતે ઓળખ્યું"},
                    {"kind": "IMPROVE", "text": "Sholasને 1500 મીટરથી ઉપરના montane wet temperate forest તરીકે ચોક્કસ વ્યાખ્યા આપો"}
                  ]
                },
                {
                  "aspect": "Map of Western Ghats",
                  "verdict": "PARTIAL",
                  "points": [
                    {"kind": "CORRECT", "text": "નકશા પર પ્રદેશ સારી રીતે દર્શાવ્યો"},
                    {"kind": "IMPROVE", "text": "Nilgiris અને Anamalai Hills ઉમેરો અને proper north arrow દોરો"}
                  ]
                },
                {
                  "aspect": "Geographical conditions",
                  "verdict": "PARTIAL",
                  "points": [
                    {"kind": "IMPROVE", "text": "frost-pocket effect અને strong ridge winds સમજાવો"},
                    {"kind": "MISSING", "text": "1500 મીટરથી ઉપરની ઊંચાઈનો ઉલ્લેખ ઉમેરો"}
                  ]
                }
              ],
              "strengths": ["નકશો દર્શાવ્યો"],
              "gaps": ["frost pockets ખૂટે"],
              "topImprovements": ["ઉંચાઈ ઉમેરો"],
              "doubtfulClaims": [],
              "modelAnswer": "",
              "summaryVerdict": "મધ્યમ પ્રયાસ"
            }
        """.trimIndent()

        val result = MainsScoringMath.parseAndValidateEvaluationJson(
            rawJson = json,
            answerText = sampleAnswer,
            paperType = MainsPaperType.GS1,
            questionText = "પશ્ચિમ ઘાટમાં શોળા વનોના વિકાસ માટેની ભૌગોલિક પરિસ્થિતિઓ ચર્ચો.",
            maxMarks = 15.0,
            expectedLang = AnswerLanguage.GU,
            modelUsed = "gemini-4-hydrogen",
            promptTokens = 120,
            outputTokens = 260
        ).getOrThrow()

        assertEquals(3, result.aspectReviews.size)
        assertEquals("Introduction", result.aspectReviews[0].aspect)
        assertEquals("GOOD", result.aspectReviews[0].verdict)
        assertEquals(2, result.aspectReviews[0].points.size)
        assertEquals("CORRECT", result.aspectReviews[0].points[0].kind)
        assertEquals("IMPROVE", result.aspectReviews[0].points[1].kind)
        assertEquals("Map of Western Ghats", result.aspectReviews[1].aspect)
        assertEquals("PARTIAL", result.aspectReviews[1].verdict)
        assertEquals("Geographical conditions", result.aspectReviews[2].aspect)
        assertEquals("MISSING", result.aspectReviews[2].points[1].kind)

        val record = MainsScoringMath.resultToRecord(
            evalId = "eval_aspect",
            userId = "",
            paperType = MainsPaperType.GS1,
            questionText = "પશ્ચિમ ઘાટમાં શોળા વનોના વિકાસ માટેની ભૌગોલિક પરિસ્થિતિઓ ચર્ચો.",
            topicTag = "Geography",
            maxMarks = 15.0,
            wordLimit = 250,
            answerText = sampleAnswer,
            inputMode = "TYPED",
            ocrConfidenceNote = "",
            parentEvalId = "",
            pyqId = "",
            result = result
        )
        val decoded = MainsScoringMath.decodeAspectReviews(record.aspectReviewsJson)
        assertEquals(3, decoded.size)
        assertEquals("Introduction", decoded[0].aspect)
        assertEquals(2, decoded[0].points.size)
        assertEquals("frost-pocket effect અને strong ridge winds સમજાવો", decoded[2].points[0].text)

        // Legacy AI responses without aspectReviews must keep working (empty, no crash).
        val legacy = MainsScoringMath.parseAndValidateEvaluationJson(
            rawJson = """{"isOffTopicOrBlank":false,"rubric":[],"strengths":[],"gaps":[],"topImprovements":[],"summaryVerdict":"ok"}""",
            answerText = sampleAnswer,
            paperType = MainsPaperType.GS1,
            questionText = "Q",
            maxMarks = 15.0,
            expectedLang = AnswerLanguage.GU,
            modelUsed = "gemini-4-hydrogen",
            promptTokens = 1,
            outputTokens = 1
        ).getOrThrow()
        assertTrue(legacy.aspectReviews.isEmpty())
    }

    @Test
    fun parseVisionEvaluationJsonCapturesAspectReviewsPerQuestion() {
        val config = com.example.data.mains.EvaluationSetupConfig(
            examType = com.example.data.mains.EvaluationExamType.UPSC,
            paperCategory = com.example.data.mains.PaperCategory.GS,
            paperType = MainsPaperType.GS1,
            scope = com.example.data.mains.EvaluationScope.SINGLE,
            languageCode = "GU"
        )
        val raw = """
            {
              "questions": [
                {
                  "questionNumber": 1,
                  "detectedQuestion": "શોળા વનો અંગે ચર્ચો.",
                  "extractedAnswerText": "પશ્ચિમ ઘાટમાં આવેલા શોળા વનો જૈવ વિવિધતાના કેન્દ્ર છે.",
                  "detectedWordCount": 210,
                  "isOffTopicOrBlank": false,
                  "rubric": [],
                  "aspectReviews": [
                    {"aspect": "Introduction", "verdict": "GOOD", "points": [{"kind": "CORRECT", "text": "પશ્ચિમ ઘાટ ઓળખ્યું"}]},
                    {"aspect": "Geographical conditions", "verdict": "PARTIAL", "points": [{"kind": "IMPROVE", "text": "frost pockets ઉમેરો"}]}
                  ],
                  "summaryVerdict": "સારો પ્રયાસ"
                }
              ]
            }
        """.trimIndent()

        val parsed = MainsScoringMath.parseVisionEvaluationJson(
            rawJson = raw,
            config = config,
            totalPages = 1,
            questionOverride = "",
            maxMarksOverride = null,
            wordLimitOverride = null,
            modelUsed = "gemini-4-hydrogen",
            promptTokens = 100,
            outputTokens = 200
        ).getOrThrow()
        assertEquals(1, parsed.size)
        val aspects = parsed.first().aspectReviews
        assertEquals(2, aspects.size)
        assertEquals("Introduction", aspects[0].aspect)
        assertEquals("GOOD", aspects[0].verdict)
        assertEquals("Geographical conditions", aspects[1].aspect)
        assertEquals("frost pockets ઉમેરો", aspects[1].points[0].text)
    }

}
