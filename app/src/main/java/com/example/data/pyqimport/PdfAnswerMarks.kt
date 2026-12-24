package com.example.data.pyqimport

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlin.math.abs

/**
 * The sheet's OWN answer marks: a highlight over the correct option and
 * hand-drawn ink ticks/circles (PDF /Highlight + /Ink annotations).
 *
 * These live in the annotation layer, so plain text extraction and
 * `PdfRenderer.render()` both miss them entirely — an answer-key PDF marked
 * this way used to import with every correctOption empty.
 *
 * pdfbox-android ships no Highlight/Ink annotation classes, so both kinds are
 * read straight from the raw COS dictionaries and either
 *  (a) mapped onto the page's own extracted text for the digital-text path
 *      (formatted as an [ANSWER MARKS ON THIS PAGE] block for the model), or
 *  (b) painted onto the rendered page bitmap for the vision path.
 *
 * Coordinate notes: `TextPosition.xDirAdj`/`yDirAdj` are in crop space with
 * y growing DOWNWARD (LegacyPDFStreamEngine passes `page.cropBox`, origin at
 * the crop lower-left); annotation /QuadPoints and /InkList are in default
 * user space with y growing UP. Everything below converts annotation points
 * into the glyph display space before comparing.
 */
object PdfAnswerMarks {

    /** One recognized mark mapped onto the page text it sits on. */
    data class AnswerMark(
        /** HIGHLIGHT or INK */
        val kind: String,
        val text: String
    )

    private data class Glyph(val x: Float, val endX: Float, val y: Float, val text: String)

    /** Raw mark geometry in default PDF user space (origin bottom-left, y up). */
    private data class Geom(
        val kind: String,                       // HIGHLIGHT | INK
        val rects: List<FloatArray>,            // highlight rects [l, b, r, t]
        val strokes: List<List<FloatArray>>     // ink strokes: each a list of [x, y] points
    )

    private class PositionStripper : PDFTextStripper() {
        val glyphs = mutableListOf<Glyph>()

        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            if (textPositions == null) return
            for (tp in textPositions) {
                val unicode = tp.unicode ?: continue
                glyphs += Glyph(
                    x = tp.xDirAdj,
                    endX = tp.xDirAdj + tp.widthDirAdj.coerceAtLeast(0f),
                    y = tp.yDirAdj,
                    text = unicode
                )
            }
        }
    }

    /**
     * Reads every highlight/ink mark on [pageNumber] and maps it onto the
     * covered (highlight) or nearest (ink tick) line of the page's own text.
     * Never throws: an unreadable annotation layer yields an empty list.
     */
    fun readMarks(document: PDDocument, pageNumber: Int): List<AnswerMark> =
        runCatching { readMarksInner(document, pageNumber) }.getOrDefault(emptyList())

    /**
     * Prompt block appended to the raw page text of the digital-text path so
     * the extraction model can turn a marked option into `correctOption`.
     * Returns "" when the page carries no marks.
     */
    fun formatForPrompt(document: PDDocument, pageNumber: Int): String {
        val marks = readMarks(document, pageNumber)
        if (marks.isEmpty()) return ""
        return buildString {
            append(
                "\n\n[ANSWER MARKS ON THIS PAGE — this is an answer-key sheet: " +
                    "the correct option is MARKED, not printed as text]\n"
            )
            for (mark in marks) {
                append("- ")
                append(if (mark.kind == "HIGHLIGHT") "Highlighted answer: " else "Hand-drawn tick/circle on: ")
                append(mark.text)
                append('\n')
            }
            append(
                "A mark on an option IS that question's correct answer: " +
                    "set correctOption to that option's letter for the question the mark belongs to.\n"
            )
        }
    }

    /**
     * Paints the page's own highlight rects (translucent yellow) and ink
     * strokes (red) onto the already-rendered [bitmap]. `PdfRenderer` never
     * draws annotations, so without this the vision path cannot see the marks
     * either. Silently no-ops when the page has no marks.
     */
    fun overlayOnBitmap(document: PDDocument, pageNumber: Int, bitmap: Bitmap) {
        runCatching {
            val geoms = readGeometries(document, pageNumber)
            if (geoms.isEmpty() || bitmap.width <= 0 || bitmap.height <= 0) return@runCatching
            val page = document.getPage(pageNumber - 1)
            val crop = page.cropBox
            val cropW = crop.width
            val cropH = crop.height
            if (cropW <= 0f || cropH <= 0f) return@runCatching
            val sx = bitmap.width / cropW
            val sy = bitmap.height / cropH
            val canvas = Canvas(bitmap)
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(90, 255, 235, 59) // translucent yellow
                style = Paint.Style.FILL
            }
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(211, 47, 47) // red ink
                style = Paint.Style.STROKE
                strokeWidth = (bitmap.height / 300f).coerceAtLeast(3f)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            fun dx(ax: Float): Float = (ax - crop.lowerLeftX) * sx
            fun dy(ay: Float): Float = (crop.lowerLeftY + cropH - ay) * sy
            for (geom in geoms) {
                when (geom.kind) {
                    "HIGHLIGHT" -> for (rect in geom.rects) {
                        canvas.drawRect(dx(rect[0]), dy(rect[3]), dx(rect[2]), dy(rect[1]), fill)
                    }
                    "INK" -> for (points in geom.strokes) {
                        val path = Path()
                        points.forEachIndexed { i, p ->
                            if (i == 0) path.moveTo(dx(p[0]), dy(p[1])) else path.lineTo(dx(p[0]), dy(p[1]))
                        }
                        if (points.size == 1) path.lineTo(dx(points[0][0]) + 1f, dy(points[0][1]) + 1f)
                        canvas.drawPath(path, stroke)
                    }
                }
            }
        }
    }

    private fun readMarksInner(document: PDDocument, pageNumber: Int): List<AnswerMark> {
        val geoms = readGeometries(document, pageNumber)
        if (geoms.isEmpty()) return emptyList()

        val stripper = PositionStripper().apply {
            startPage = pageNumber
            endPage = pageNumber
            sortByPosition = true
        }
        stripper.getText(document)
        val glyphs = stripper.glyphs.filter { it.text.isNotBlank() }
        if (glyphs.isEmpty()) return emptyList()

        val page = document.getPage(pageNumber - 1)
        val crop = page.cropBox
        val cropH = crop.height
        val cropLLX = crop.lowerLeftX
        val cropLLY = crop.lowerLeftY

        // Annotation point (user space) -> glyph display space (crop origin, y down).
        fun dx(ax: Float): Float = ax - cropLLX
        fun dy(ay: Float): Float = cropH - (ay - cropLLY)

        val marks = mutableListOf<AnswerMark>()
        for (geom in geoms) {
            when (geom.kind) {
                "HIGHLIGHT" -> for (rect in geom.rects) {
                    val left = dx(rect[0]) - 2f
                    val right = dx(rect[2]) + 2f
                    val top = dy(rect[3]) - 2f
                    val bottom = dy(rect[1]) + 2f
                    val covered = glyphs.filter { g ->
                        val cx = (g.x + g.endX) / 2f
                        cx >= left && cx <= right && g.y >= top && g.y <= bottom
                    }
                    if (covered.isNotEmpty()) {
                        val lineText = joinGlyphs(covered)
                        if (lineText.isNotEmpty()) marks += AnswerMark("HIGHLIGHT", lineText.take(240))
                    }
                }
                "INK" -> for (points in geom.strokes) {
                    if (points.isEmpty()) continue
                    val cx = points.map { dx(it[0]) }.average().toFloat()
                    val cy = points.map { dy(it[1]) }.average().toFloat()
                    val line = nearestLine(glyphs, cx, cy) ?: continue
                    marks += AnswerMark("INK", line.take(240))
                }
            }
        }
        return marks.distinctBy { it.kind to it.text }.take(16)
    }

    /** Groups glyphs into baselines (4pt buckets, same trick as ColumnAwareTextStripper) and picks the line closest to (cx, cy). */
    private fun nearestLine(glyphs: List<Glyph>, cx: Float, cy: Float): String? {
        val lines = glyphs.groupBy { Math.round(it.y / 4f) }
        if (lines.isEmpty()) return null
        val bestKey = lines.keys.minByOrNull { key ->
            val lineY = key * 4f + 2f
            val line = lines.getValue(key)
            val lineCenterX = line.map { (it.x + it.endX) / 2f }.average().toFloat()
            // Vertical distance first (the tick sits ON the line's row), x as tiebreak.
            abs(lineY - cy) * 10f + abs(lineCenterX - cx) * 0.01f
        } ?: return null
        return joinGlyphs(lines.getValue(bestKey))
    }

    /**
     * Rebuilds a line from glyphs. `PDFTextStripper` emits each word as its own
     * `writeString(word, positions)` call and writes the inter-word space via
     * `writeWordSeparator()` — never through our override — so spaces must be
     * reinserted from the x-gaps between consecutive glyphs.
     */
    private fun joinGlyphs(glyphs: List<Glyph>): String {
        val sorted = glyphs.sortedWith(compareBy({ it.y }, { it.x }))
        val out = StringBuilder()
        var prev: Glyph? = null
        for (g in sorted) {
            if (prev != null && g.x - prev.endX > 1.5f) out.append(' ')
            out.append(g.text)
            prev = g
        }
        return out.toString().trim()
    }

    private fun readGeometries(document: PDDocument, pageNumber: Int): List<Geom> {
        if (pageNumber < 1 || pageNumber > document.numberOfPages) return emptyList()
        val page = document.getPage(pageNumber - 1)
        val annots = page.annotations ?: return emptyList()
        val geoms = mutableListOf<Geom>()
        for (annot in annots) {
            val subtype = runCatching { annot.subtype }.getOrNull() ?: continue
            val cos = annot.cosObject
            when (subtype) {
                "Highlight", "Underline", "Squiggly", "StrikeOut" -> {
                    val quads = runCatching {
                        cos.getDictionaryObject(COSName.QUADPOINTS) as? COSArray
                    }.getOrNull()
                    if (quads != null) {
                        val rects = quadPointRects(quads)
                        if (rects.isNotEmpty()) geoms += Geom("HIGHLIGHT", rects, emptyList())
                    }
                }
                "Ink" -> {
                    val inkList = runCatching {
                        cos.getDictionaryObject(COSName.INKLIST) as? COSArray
                    }.getOrNull()
                    if (inkList != null) {
                        val strokes = inkStrokes(inkList)
                        if (strokes.isNotEmpty()) geoms += Geom("INK", emptyList(), strokes)
                    }
                }
            }
        }
        return geoms
    }

    /** /QuadPoints = groups of 8 numbers: the 4 corners of one quadrilateral. */
    private fun quadPointRects(quads: COSArray): List<FloatArray> {
        val rects = mutableListOf<FloatArray>()
        var i = 0
        while (i + 7 < quads.size()) {
            val xs = floatArrayOf(numAt(quads, i), numAt(quads, i + 2), numAt(quads, i + 4), numAt(quads, i + 6))
            val ys = floatArrayOf(numAt(quads, i + 1), numAt(quads, i + 3), numAt(quads, i + 5), numAt(quads, i + 7))
            rects += floatArrayOf(
                xs.minOrNull() ?: 0f,
                ys.minOrNull() ?: 0f,
                xs.maxOrNull() ?: 0f,
                ys.maxOrNull() ?: 0f
            )
            i += 8
        }
        return rects
    }

    /** /InkList = array of strokes; each stroke = flat [x1, y1, x2, y2, ...]. */
    private fun inkStrokes(inkList: COSArray): List<List<FloatArray>> {
        val strokes = mutableListOf<List<FloatArray>>()
        for (s in 0 until inkList.size()) {
            val stroke = inkList.getObject(s) as? COSArray ?: continue
            val points = mutableListOf<FloatArray>()
            var i = 0
            while (i + 1 < stroke.size()) {
                points += floatArrayOf(numAt(stroke, i), numAt(stroke, i + 1))
                i += 2
            }
            if (points.isNotEmpty()) strokes += points
        }
        return strokes
    }

    private fun numAt(array: COSArray, index: Int): Float =
        (array.getObject(index) as? COSNumber)?.floatValue() ?: 0f
}
