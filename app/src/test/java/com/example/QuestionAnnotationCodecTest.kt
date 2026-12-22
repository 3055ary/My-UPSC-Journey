package com.example

import com.example.ui.components.AnnotationHighlight
import com.example.ui.components.AnnotationStroke
import com.example.ui.components.QuestionAnnotationCodec
import com.example.ui.components.resolveRange
import com.example.ui.components.sentenceRanges
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric supplies real org.json implementations (android.jar stubs throw).
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QuestionAnnotationCodecTest {

    @Test
    fun `range highlights roundtrip preserves block range color and alpha`() {
        val input = listOf(
            AnnotationHighlight("Q", 0, 12, "#2196F3", 0.4f),
            AnnotationHighlight("OPT_C", 5, 30, "#FF9800", 1f),
            AnnotationHighlight("EXP", 2, 9, "#43A047", 0.75f)
        )
        val decoded = QuestionAnnotationCodec.decodeHighlights(QuestionAnnotationCodec.encodeHighlights(input))
        assertEquals(input, decoded)
    }

    @Test
    fun `legacy sentence records decode with sentence index and no range`() {
        // Pre-range format: {"b","s","c"} — no "e" key.
        val legacy = """[{"b":"Q","s":2,"c":"#FDD835"}]"""
        val decoded = QuestionAnnotationCodec.decodeHighlights(legacy)
        assertEquals(1, decoded.size)
        val h = decoded.single()
        assertEquals("Q", h.block)
        assertEquals(2, h.sentence)
        assertTrue(h.isLegacySentence)
        assertEquals("#FDD835", h.color)
        // Re-encoding keeps the legacy shape (still decodable).
        val again = QuestionAnnotationCodec.decodeHighlights(QuestionAnnotationCodec.encodeHighlights(decoded))
        assertTrue(again.single().isLegacySentence)
        assertEquals(2, again.single().sentence)
    }

    @Test
    fun `out of order range endpoints are normalized on decode`() {
        val decoded = QuestionAnnotationCodec.decodeHighlights("""[{"b":"Q","s":30,"e":5,"c":"#E53935","a":0.5}]""")
        val h = decoded.single()
        assertEquals(5, h.start)
        assertEquals(30, h.end)
        assertEquals(0.5f, h.alpha, 0.0001f)
    }

    @Test
    fun `strokes roundtrip preserves block color alpha and normalized points`() {
        val input = listOf(
            AnnotationStroke("Q", "#E53935", listOf(0.1f, 0.2f, 0.3f, 0.4f, 0.5f, 0.6f), 0.6f),
            AnnotationStroke("OPT_A", "#212121", listOf(0.9f, 0.8f, 0.7f, 0.6f), 1f)
        )
        val decoded = QuestionAnnotationCodec.decodeStrokes(QuestionAnnotationCodec.encodeStrokes(input))
        assertEquals(input.size, decoded.size)
        assertEquals(input[0].block, decoded[0].block)
        assertEquals(input[0].color, decoded[0].color)
        assertEquals(input[0].alpha, decoded[0].alpha, 0.0001f)
        assertEquals(input[0].points[2], decoded[0].points[2], 0.0001f)
        assertEquals(input[1].points, decoded[1].points)
    }

    @Test
    fun `legacy stroke without alpha defaults to opaque`() {
        val legacy = """[{"b":"Q","c":"#43A047","p":[0.1,0.2,0.3,0.4]}]"""
        val st = QuestionAnnotationCodec.decodeStrokes(legacy).single()
        assertEquals(1f, st.alpha, 0.0001f)
        assertEquals(4, st.points.size)
    }

    @Test
    fun `range highlight at text end stays within bounds`() {
        val ranges = sentenceRanges(listOf("ab", "cd")) // 0 until2, 3 until5
        // Drag-to-end stores end == text length; rendering must style at most
        // up to the last character (out-of-bounds styling crashed layout).
        val r = resolveRange(AnnotationHighlight("Q", 3, 5, "#000000"), ranges, 5)
        assertEquals(3 until 5, r)
        assertTrue((r!!.last + 1) <= 5)
        // Degenerate range never renders.
        assertNull(resolveRange(AnnotationHighlight("Q", 5, 5, "#000000"), ranges, 5))
        // Out-of-bounds values are clamped (9..12 → 5..5 → degenerate → null).
        assertNull(resolveRange(AnnotationHighlight("Q", 9, 12, "#000000"), ranges, 5))
    }

    @Test
    fun `legacy sentence highlight resolves to its sentence range`() {
        val ranges = sentenceRanges(listOf("ab", "cd"))
        val legacy = AnnotationHighlight("Q", -1, -1, "#FDD835", 0.5f, sentence = 1)
        assertEquals(3 until 5, resolveRange(legacy, ranges, 5))
    }

    @Test
    fun `photos roundtrip preserves paths`() {
        val input = listOf("/data/q_annotations/q7_1.jpg", "/data/q_annotations/q7_2.jpg")
        assertEquals(input, QuestionAnnotationCodec.decodePhotos(QuestionAnnotationCodec.encodePhotos(input)))
    }

    @Test
    fun `corrupt json degrades to empty list`() {
        assertTrue(QuestionAnnotationCodec.decodeHighlights("not json").isEmpty())
        assertTrue(QuestionAnnotationCodec.decodeStrokes("").isEmpty())
        assertTrue(QuestionAnnotationCodec.decodePhotos("{oops").isEmpty())
    }

    @Test
    fun `empty list encodes to empty array`() {
        assertEquals("[]", QuestionAnnotationCodec.encodeHighlights(emptyList()))
        assertEquals("[]", QuestionAnnotationCodec.encodeStrokes(emptyList()))
        assertEquals("[]", QuestionAnnotationCodec.encodePhotos(emptyList()))
        assertTrue(QuestionAnnotationCodec.decodeHighlights("[]").isEmpty())
    }
}
