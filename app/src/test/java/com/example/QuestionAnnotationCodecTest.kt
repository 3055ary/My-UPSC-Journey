package com.example

import com.example.ui.components.AnnotationHighlight
import com.example.ui.components.AnnotationStroke
import com.example.ui.components.QuestionAnnotationCodec
import org.junit.Assert.assertEquals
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
    fun `highlights roundtrip preserves block sentence and color`() {
        val input = listOf(
            AnnotationHighlight("Q", 0, "#FFF176"),
            AnnotationHighlight("OPT_C", 2, "#90CAF9"),
            AnnotationHighlight("EXP", 1, "#A5D6A7")
        )
        val decoded = QuestionAnnotationCodec.decodeHighlights(QuestionAnnotationCodec.encodeHighlights(input))
        assertEquals(input, decoded)
    }

    @Test
    fun `strokes roundtrip preserves block color and normalized points`() {
        val input = listOf(
            AnnotationStroke("Q", "#E53935", listOf(0.1f, 0.2f, 0.3f, 0.4f, 0.5f, 0.6f)),
            AnnotationStroke("OPT_A", "#212121", listOf(0.9f, 0.8f, 0.7f, 0.6f))
        )
        val decoded = QuestionAnnotationCodec.decodeStrokes(QuestionAnnotationCodec.encodeStrokes(input))
        assertEquals(input.size, decoded.size)
        assertEquals(input[0].block, decoded[0].block)
        assertEquals(input[0].color, decoded[0].color)
        assertEquals(input[0].points.size, decoded[0].points.size)
        assertEquals(input[0].points[2], decoded[0].points[2], 0.0001f)
        assertEquals(input[1].points, decoded[1].points)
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
