package com.example

import com.example.data.mains.EvaluationScope
import com.example.data.mains.EvaluationSetupConfig
import com.example.data.mains.MainsPaperType
import com.example.data.mains.MainsScoringMath
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainsTopperBenchmarkTest {

    @Test
    fun topperBenchmarkBandFollowsRealisticUpscMarksAndTiming() {
        val (gs1Low10, gs1High10, t10) = MainsScoringMath.topperBenchmarkBand(10.0, MainsPaperType.GS1)
        assertTrue(gs1Low10 in 4.0..5.0)
        assertTrue(gs1High10 in 5.0..6.25)
        assertEquals(7, t10)

        val (gs2Low15, gs2High15, t15) = MainsScoringMath.topperBenchmarkBand(15.0, MainsPaperType.GS2)
        assertTrue(gs2Low15 in 6.75..7.75)
        assertTrue(gs2High15 in 8.5..9.5)
        assertEquals(11, t15)

        val (gs3Low15, gs3High15, _) = MainsScoringMath.topperBenchmarkBand(15.0, MainsPaperType.GS3)
        assertTrue("GS3 should have tighter realistic topper scaling than GS2", gs3High15 <= gs2High15)
        assertTrue(gs3Low15 < gs2Low15)

        val (gs4Low20, gs4High20, t20) = MainsScoringMath.topperBenchmarkBand(20.0, MainsPaperType.GS4)
        assertTrue(gs4Low20 in 9.5..10.5)
        assertTrue(gs4High20 in 11.5..13.0)
        assertEquals(14, t20)
    }

    @Test
    fun detectDirectiveWordRecognizesEnglishGujaratiAndHindiVerbs() {
        assertEquals(
            "Critically Examine",
            MainsScoringMath.detectDirectiveWord("Critically examine the role of NJAC in judicial independence.")
        )
        assertEquals(
            "Critically Examine",
            MainsScoringMath.detectDirectiveWord("ભારતીય સંઘવાદની ભૂમિકાનું વિવેચનાત્મક પરીક્ષણ કરો.")
        )
        assertEquals(
            "Evaluate",
            MainsScoringMath.detectDirectiveWord("Evaluate the performance of PLI scheme in manufacturing.")
        )
        assertEquals(
            "Compare",
            MainsScoringMath.detectDirectiveWord("Compare Loo, Chinook and Foehn winds across three criteria.")
        )
        assertEquals(
            "Comment",
            MainsScoringMath.detectDirectiveWord("Comment on the rising urban heat island effect.")
        )
        assertEquals(
            "Elucidate",
            MainsScoringMath.detectDirectiveWord("Elucidate the significance of Basic Structure doctrine.")
        )
        assertEquals(
            "Discuss",
            MainsScoringMath.detectDirectiveWord("Discuss the role of Inter-State Council.")
        )
    }

    @Test
    fun parseAnalysisSummaryRoundTripsTopperFieldsAndDefaultsLegacyJson() {
        val raw = JSONObject(
            """
            {
              "strengthsHighlights": ["Crisp Article 21 citation"],
              "weaknessesHighlights": ["No counter-argument or verdict"],
              "valueAdditions": ["Add Justice K.S. Puttaswamy (2017)"],
              "wordLimitStatus": "OPTIMAL",
              "presentationRating": 72,
              "relevanceRating": 68,
              "hasIntroduction": true,
              "hasSubheadings": true,
              "hasDataOrArticles": true,
              "hasExamplesOrDiagrams": false,
              "hasConclusion": true,
              "suggestions": ["Add balanced conclusion verdict"],
              "finalVerdict": "Good content foundation; needs sharper analytical closure.",
              "directiveWord": "Critically Examine",
              "directiveCompliance": "PARTIAL",
              "directiveFeedback": "Strengths covered well, but antithesis and final stand are weak.",
              "topperScoreLow": 4.75,
              "topperScoreHigh": 6.0,
              "topperGapNote": "Topper copies include a compact flowchart and explicit verdict.",
              "beforeAfterUpgrades": ["Weak: Privacy is important → Topper Upgrade: Puttaswamy (2017) anchored privacy in Art. 21."],
              "diagramSuggestion": "3-pillar box: Legality → Legitimate Aim → Proportionality",
              "recommendedTimeMinutes": 7
            }
            """.trimIndent()
        )
        val parsed = MainsScoringMath.parseAnalysisSummary(
            obj = raw,
            wordCount = 152,
            wordLimit = 150,
            strengths = emptyList(),
            gaps = emptyList(),
            topImprovements = emptyList(),
            summaryVerdict = "",
            structureScore = 70,
            contentScore = 68,
            maxMarks = 10.0,
            paperType = MainsPaperType.GS2,
            questionText = "Critically examine Right to Privacy."
        )
        assertEquals("Critically Examine", parsed.directiveWord)
        assertEquals("PARTIAL", parsed.directiveCompliance)
        assertEquals(4.75, parsed.topperScoreLow, 0.01)
        assertEquals(6.0, parsed.topperScoreHigh, 0.01)
        assertEquals(1, parsed.beforeAfterUpgrades.size)
        assertTrue(parsed.diagramSuggestion.contains("Proportionality"))
        assertEquals(7, parsed.recommendedTimeMinutes)

        val encoded = MainsScoringMath.encodeAnalysisSummary(parsed)
        val decoded = MainsScoringMath.decodeAnalysisSummary(encoded, parsed.copy(directiveWord = ""))
        assertEquals("Critically Examine", decoded.directiveWord)
        assertEquals("PARTIAL", decoded.directiveCompliance)

        // Legacy JSON missing new v3.0 keys must deserialize safely with defaults
        val legacyJson = """{"strengthsHighlights":["Good"],"wordLimitStatus":"OPTIMAL","presentationRating":60,"relevanceRating":60}"""
        val legacyDecoded = MainsScoringMath.decodeAnalysisSummary(legacyJson, MainsScoringMath.buildDefaultAnalysisSummary(
            com.example.data.mains.MainsEvaluationRecord(maxMarks = 10.0, paperType = "GS2", questionText = "Examine federalism.")
        ))
        assertEquals("Good", legacyDecoded.strengthsHighlights.first())
        assertEquals("", legacyDecoded.directiveCompliance)
    }

    @Test
    fun parseVisionEvaluationJsonPreservesModelAnswerAndTopperFields() {
        val raw = """
            {
              "questions": [
                {
                  "questionNumber": 1,
                  "detectedQuestion": "Critically examine the Collegium system. (10 marks)",
                  "detectedMaxMarks": 10,
                  "detectedWordLimit": 150,
                  "detectedWordCount": 148,
                  "extractedAnswerText": "Collegium system appoints judges.",
                  "isOffTopicOrBlank": false,
                  "breakdown4Part": {"introScore":0.5,"introMax":1.0,"bodyScore":3.25,"bodyMax":6.5,"structureScore":0.75,"structureMax":1.5,"conclusionScore":0.25,"conclusionMax":1.0},
                  "rubric": [{"criterion":"Demand","maxScore":25,"score":13,"reason":"Partial"}],
                  "analysisSummary": {
                    "directiveWord": "Critically Examine",
                    "directiveCompliance": "PARTIAL",
                    "topperScoreLow": 4.75,
                    "topperScoreHigh": 6.0,
                    "beforeAfterUpgrades": ["Weak: Judges pick judges → Upgrade: Cite Second Judges Case (1993) & Third Judges Case (1998)"],
                    "diagramSuggestion": "Timeline: First → Second → Third Judges Cases → NJAC (2015)",
                    "recommendedTimeMinutes": 7
                  },
                  "strengths": ["Clear historical origin"],
                  "gaps": ["Missing transparency critique and verdict"],
                  "topImprovements": ["Add NJAC balanced conclusion"],
                  "modelAnswer": "### Introduction\nThe Collegium system evolved through the Three Judges Cases...",
                  "summaryVerdict": "Good base; sharpen verdict."
                }
              ]
            }
        """.trimIndent()
        val cfg = EvaluationSetupConfig(scope = EvaluationScope.SINGLE, paperType = MainsPaperType.GS2, languageCode = "EN")
        val res = MainsScoringMath.parseVisionEvaluationJson(
            rawJson = raw,
            config = cfg,
            totalPages = 2,
            questionOverride = "",
            maxMarksOverride = null,
            wordLimitOverride = null,
            modelUsed = "gemini-4-hydrogen",
            promptTokens = 100,
            outputTokens = 400
        )
        assertTrue(res.isSuccess)
        val first = res.getOrThrow().first()
        assertTrue(first.modelAnswer.contains("Three Judges Cases"))
        assertEquals("Critically Examine", first.analysisSummary?.directiveWord)
        assertEquals("PARTIAL", first.analysisSummary?.directiveCompliance)
        assertEquals(4.75, first.analysisSummary?.topperScoreLow ?: 0.0, 0.01)
    }
}
