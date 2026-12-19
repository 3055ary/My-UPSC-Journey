package com.example

import com.example.data.firebase.GeminiDirectFallbackClient
import com.example.data.mains.MainsEvaluationRecord
import com.example.data.mains.MainsLocalEvaluationStore
import com.example.data.mains.SmartNoteRecord
import com.example.data.mains.SmartNotesPdfExporter
import com.google.firebase.Timestamp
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
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PerformanceAndFixesTest {

    @Before
    fun setUp() {
        GeminiDirectFallbackClient.resetModelHealthForTesting()
    }

    @After
    fun tearDown() {
        GeminiDirectFallbackClient.resetModelHealthForTesting()
    }

    @Test
    fun stickyModelHealthPromotesWinnerAndCoolsDownFailedModels() {
        val baseModels = listOf("model-a", "model-b", "model-c", "model-d")
        val t0 = 1_000_000L

        GeminiDirectFallbackClient.recordModelFailure("model-a", statusCode = 503, message = "High demand", nowMs = t0)
        GeminiDirectFallbackClient.recordModelFailure("model-b", statusCode = 404, message = "Not found", nowMs = t0)
        GeminiDirectFallbackClient.recordModelSuccess("model-c")

        val reordered = GeminiDirectFallbackClient.orderModelsWithHealth(baseModels, nowMs = t0 + 5_000L)
        assertEquals("model-c", reordered[0]) // Last healthy winner promoted to #1
        assertEquals("model-d", reordered[1]) // Healthy untouched model runs before cooling ones
        assertEquals("model-a", reordered[2]) // 45s transient cooldown expires before 10m 404 cooldown
        assertEquals("model-b", reordered[3]) // 10m 404 cooldown stays last

        // After transient 45s cooldown expires, model-a returns ahead of model-b
        val after45s = GeminiDirectFallbackClient.orderModelsWithHealth(baseModels, nowMs = t0 + 60_000L)
        assertEquals("model-c", after45s[0])
        assertTrue(after45s.indexOf("model-a") < after45s.indexOf("model-b"))
    }

    @Test
    fun extractJsonObjectStripsMarkdownFencesAndSurroundingText() {
        val fenced = """
            Here is your note:
            ```json
            {"title":"Federalism","contentMarkdown":"Body text","tags":["GS2"]}
            ```
            Hope this helps!
        """.trimIndent()
        val extracted = GeminiDirectFallbackClient.extractJsonObject(fenced)
        assertTrue(extracted.startsWith("{"))
        assertTrue(extracted.endsWith("}"))
        assertFalse(extracted.contains("```"))
        assertTrue(extracted.contains("\"Federalism\""))
    }

    @Test
    fun smartNotesPdfExporterCleansMarkdownSymbols() {
        val note = SmartNoteRecord(
            id = "n1",
            userId = "u1",
            topic = "RBI Monetary Policy",
            title = "RBI નોટ્સ",
            contentMarkdown = "#### મુખ્ય મુદ્દાઓ\n- **રેપો રેટ**: `6.5%`\n* ફુગાવા નિયંત્રણ",
            language = "GU",
            tags = listOf("GS3", "Economy")
        )
        val formatted = SmartNotesPdfExporter.buildFormattedExportText(note)
        assertFalse(formatted.contains("####"))
        assertFalse(formatted.contains("**"))
        assertFalse(formatted.contains("`"))
        assertTrue(formatted.contains("• રેપો રેટ: 6.5%"))
    }

    @Test
    fun mainsLocalEvaluationStorePreservesTimestampsAtomically() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val createdMillis = 1_765_000_000_000L
        val updatedMillis = 1_765_000_120_000L
        val record = MainsEvaluationRecord(
            id = "eval-ts-1",
            userId = "u1",
            paperType = "GS2",
            questionText = "Examine cooperative federalism.",
            maxMarks = 15.0,
            wordLimit = 250,
            language = "EN",
            scoreOutOf100 = 52.0,
            scaledMarks = 7.75,
            createdAt = Timestamp(Date(createdMillis)),
            updatedAt = Timestamp(Date(updatedMillis))
        )
        MainsLocalEvaluationStore.saveAll(ctx, listOf(record))
        val loaded = MainsLocalEvaluationStore.loadAll(ctx)
        assertEquals(1, loaded.size)
        val saved = loaded.first()
        assertNotNull(saved.createdAt)
        assertNotNull(saved.updatedAt)
        assertEquals(createdMillis, saved.createdAt!!.toDate().time)
        assertEquals(updatedMillis, saved.updatedAt!!.toDate().time)
    }
}
