package com.example

import com.example.data.db.OmrSheetEntity
import com.example.data.omr.OmrCodecAndScorer
import com.example.data.omr.OmrPdfPractice
import com.example.data.omr.PdfInkStroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric supplies real org.json implementations (android.jar stubs throw).
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OmrPdfPracticeTest {

    @Test
    fun `ink strokes roundtrip preserves page color alpha width type and points`() {
        val input = listOf(
            PdfInkStroke(
                page = 0, color = "#E53935", alpha = 1f, widthDp = OmrPdfPractice.PEN_WIDTH_DP,
                highlighter = false, points = listOf(0.1f, 0.2f, 0.3f, 0.4f, 0.5f, 0.6f)
            ),
            PdfInkStroke(
                page = 2, color = "#FDD835", alpha = 0.42f, widthDp = OmrPdfPractice.HIGHLIGHTER_WIDTH_DP,
                highlighter = true, points = listOf(0.05f, 0.25f, 0.55f, 0.25f)
            ),
            PdfInkStroke(
                page = 2, color = "#2196F3", alpha = 0.7f, widthDp = 3.5f,
                highlighter = false, points = listOf(0.5f, 0.5f, 0.5f, 0.5f)
            )
        )
        val decoded = OmrPdfPractice.decodeStrokes(OmrPdfPractice.encodeStrokes(input))
        assertEquals(input.size, decoded.size)
        input.zip(decoded).forEach { (expected, actual) ->
            assertEquals(expected.page, actual.page)
            assertEquals(expected.color, actual.color)
            assertEquals(expected.alpha, actual.alpha, 0.0001f)
            assertEquals(expected.widthDp, actual.widthDp, 0.0001f)
            assertEquals(expected.highlighter, actual.highlighter)
            assertEquals(expected.points.size, actual.points.size)
            expected.points.zip(actual.points).forEach { (e, a) -> assertEquals(e, a, 0.0001f) }
        }
    }

    @Test
    fun `empty and malformed ink json decodes to no strokes`() {
        assertTrue(OmrPdfPractice.decodeStrokes("").isEmpty())
        assertTrue(OmrPdfPractice.decodeStrokes("[]").isEmpty())
        assertTrue(OmrPdfPractice.decodeStrokes("not json").isEmpty())
        assertTrue(OmrPdfPractice.decodeStrokes("""[{"p":3}]""").isEmpty())
        assertEquals("[]", OmrPdfPractice.encodeStrokes(emptyList()))
    }

    @Test
    fun `legacy ink records missing optional keys get sane defaults`() {
        val decoded = OmrPdfPractice.decodeStrokes("""[{"p":1,"c":"#43A047","pts":[0.1,0.2,0.3,0.4]}]""")
        val stroke = decoded.single()
        assertEquals(1, stroke.page)
        assertEquals("#43A047", stroke.color)
        assertEquals(1f, stroke.alpha, 0.0001f)
        assertEquals(OmrPdfPractice.PEN_WIDTH_DP, stroke.widthDp, 0.0001f)
        assertEquals(false, stroke.highlighter)
    }

    @Test
    fun `points are clamped into the unit box on encode`() {
        val stroke = PdfInkStroke(
            page = 0, color = "#E53935", alpha = 1f, widthDp = 3.5f,
            highlighter = false, points = listOf(-0.5f, 1.7f, 0.5f, 0.5f)
        )
        val decoded = OmrPdfPractice.decodeStrokes(OmrPdfPractice.encodeStrokes(listOf(stroke))).single()
        assertEquals(listOf(0f, 1f, 0.5f, 0.5f), decoded.points)
    }

    @Test
    fun `strokesForPage keeps only strokes of that page in order`() {
        val strokes = listOf(
            PdfInkStroke(0, "#E53935", 1f, 3.5f, false, listOf(0f, 0f, 1f, 1f)),
            PdfInkStroke(1, "#FDD835", 0.4f, 18f, true, listOf(0f, 0f, 1f, 1f)),
            PdfInkStroke(0, "#2196F3", 1f, 3.5f, false, listOf(0f, 0f, 1f, 1f))
        )
        val pageZero = OmrPdfPractice.strokesForPage(strokes, 0)
        assertEquals(listOf("#E53935", "#2196F3"), pageZero.map { it.color })
        assertEquals(1, OmrPdfPractice.strokesForPage(strokes, 1).size)
        assertTrue(OmrPdfPractice.strokesForPage(strokes, 9).isEmpty())
    }

    @Test
    fun `evaluation counts correct wrong and blank once the key is ticked`() {
        // The auto-analysis shown after the test: ticking the answer key in
        // REVIEW must immediately yield correct/wrong/blank + marks.
        val sheet = OmrSheetEntity(
            title = "PDF OMR",
            questionCount = 4,
            marksPerCorrect = 2.0,
            negativeMarksPerWrong = 0.67
        )
        val summary = OmrCodecAndScorer.evaluate(
            sheet,
            responses = mapOf(1 to "A", 2 to "B", 3 to "C"),
            answerKey = mapOf(1 to "A", 2 to "D", 3 to "C", 4 to "B")
        )
        assertEquals(3, summary.attemptedCount)
        assertEquals(2, summary.correctCount)
        assertEquals(1, summary.incorrectCount)
        assertEquals(1, summary.unattemptedCount)
        assertEquals(3.33, summary.marksObtained, 0.0001)
        assertEquals(8.0, summary.maxMarks, 0.0001)
    }
}
