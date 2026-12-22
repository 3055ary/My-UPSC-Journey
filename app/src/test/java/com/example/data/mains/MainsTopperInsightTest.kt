package com.example.data.mains

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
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
class MainsTopperInsightTest {

    private fun sampleInsights() = TopperCopyInsights(
        id = "t1",
        paperType = "GS1",
        createdAt = 42L,
        summary = "Opens with Article 368 judgments; one-line definitions before points",
        styleTraits = listOf("SC judgment opener", "one-line definitions"),
        keywords = listOf("Article 368", "Basic Structure", "Kesavananda"),
        strengths = listOf("Precise data citations", "balanced verdicts"),
        weaknesses = listOf("Thin diagrams", "conclusion repeats intro"),
        structureNotes = "Intro → 3 subheads → way forward",
        presentationFeatures = listOf("box borders", "double underlines"),
        diagramUsage = "one flowchart per answer, usually body end"
    )

    @Test
    fun promptBlockFor_null_isEmpty() {
        assertEquals("", MainsTopperInsightStore.promptBlockFor(null))
    }

    @Test
    fun promptBlockFor_containsTraitsKeywordsAndShortcomings() {
        val block = MainsTopperInsightStore.promptBlockFor(sampleInsights())
        assertTrue(block.contains("Article 368"))
        assertTrue(block.contains("Basic Structure"))
        assertTrue(block.contains("SC judgment opener"))
        assertTrue(block.contains("BAR"))
        assertTrue(block.contains("Thin diagrams"))
        assertTrue(block.contains("one flowchart per answer"))
    }

    @Test
    fun parseTopperInsightsJson_parsesAllFields() {
        val json = JSONObject().apply {
            put("summary", "Structured, data-heavy topper copy")
            put("styleTraits", org.json.JSONArray(listOf("bold headings", "short paras")))
            put("keywords", org.json.JSONArray(listOf("DPSP", "Art 44")))
            put("strengths", org.json.JSONArray(listOf("maps")))
            put("weaknesses", org.json.JSONArray(listOf("skips examples")))
            put("structureNotes", "intro-body-conclusion")
            put("presentationFeatures", org.json.JSONArray(listOf("underlines")))
            put("diagramUsage", "2 flowcharts")
        }.toString()

        val parsed = parseTopperInsightsJson(json, "GS2").getOrThrow()
        assertEquals("GS2", parsed.paperType)
        assertEquals("Structured, data-heavy topper copy", parsed.summary)
        assertEquals(listOf("bold headings", "short paras"), parsed.styleTraits)
        assertEquals(listOf("DPSP", "Art 44"), parsed.keywords)
        assertEquals(listOf("maps"), parsed.strengths)
        assertEquals(listOf("skips examples"), parsed.weaknesses)
        assertEquals("intro-body-conclusion", parsed.structureNotes)
        assertEquals(listOf("underlines"), parsed.presentationFeatures)
        assertEquals("2 flowcharts", parsed.diagramUsage)
        assertTrue(parsed.createdAt > 0L)
        assertTrue(parsed.id.startsWith("topper_"))
    }

    @Test
    fun parseTopperInsightsJson_malformed_fails() {
        assertTrue(parseTopperInsightsJson("not json at all", "GS1").isFailure)
    }

    @Test
    fun store_saveAndLatestRoundtrip() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        MainsTopperInsightStore.save(app, sampleInsights())
        val loaded = MainsTopperInsightStore.latestFor(app, "GS1")
        assertNotNull(loaded)
        assertEquals(sampleInsights().summary, loaded!!.summary)
        assertNull(MainsTopperInsightStore.latestFor(app, "GS3"))
        val any = MainsTopperInsightStore.latestAny(app)
        assertNotNull(any)
        assertEquals("GS1", any!!.paperType)
    }

    @Test
    fun buildMainsModelAnswerPrompt_demandsDiagramFenceAndLearnsBenchmark() {
        val prompt = buildMainsModelAnswerPrompt(
            questionText = "Discuss basic structure doctrine",
            examType = "UPSC",
            paperDisplay = "GS2",
            maxMarks = 15.0,
            wordLimit = 250,
            directiveWord = "Discuss",
            languageName = "English",
            languageNative = "English",
            learnedTopperBlock = "Signature keywords: Kesavananda, Art 368"
        )
        assertTrue(prompt.contains("```text"))
        assertTrue(prompt.contains("📊"))
        assertTrue(prompt.contains("MANDATORY DIAGRAM"))
        assertTrue(prompt.contains("LEARNED TOPPER-COPY BENCHMARK"))
        assertTrue(prompt.contains("Kesavananda"))
        assertTrue(prompt.contains("Micro-Introduction"))
    }

    @Test
    fun buildMainsModelAnswerPrompt_withoutBenchmark_omitsLearnedSection() {
        val prompt = buildMainsModelAnswerPrompt(
            questionText = "Q",
            examType = "UPSC",
            paperDisplay = "GS1",
            maxMarks = 10.0,
            wordLimit = 150,
            directiveWord = "Examine",
            languageName = "Gujarati",
            languageNative = "ગુજરાતી",
            learnedTopperBlock = ""
        )
        assertFalse(prompt.contains("LEARNED TOPPER-COPY BENCHMARK"))
        assertTrue(prompt.contains("MANDATORY DIAGRAM"))
    }
}
