package com.example.ui.components

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * One highlight over a character range of a block's rendered text.
 * Legacy records (pre range support) carry [sentence] >= 0 with start/end = -1
 * and are expanded to full-sentence ranges at render time.
 */
data class AnnotationHighlight(
    val block: String,
    val start: Int,
    val end: Int,
    val color: String,
    val alpha: Float = 0.55f,
    val sentence: Int = -1
) {
    val isLegacySentence: Boolean get() = start < 0 || end < 0
}

/** One freehand pen stroke: points normalized 0..1 against the block's layout. */
data class AnnotationStroke(
    val block: String,
    val color: String,
    val points: List<Float>,
    val alpha: Float = 1f
)

/** Shared palette: blue, કેસરી (saffron), yellow, red, green, black. */
val AnnotationPalette = listOf("#2196F3", "#FF9800", "#FDD835", "#E53935", "#43A047", "#212121")

/** JSON persistence for [com.example.data.db.QuestionAnnotationEntity] payloads. */
object QuestionAnnotationCodec {

    fun encodeHighlights(list: List<AnnotationHighlight>): String = JSONArray().also { arr ->
        list.forEach { h ->
            val o = JSONObject().put("b", h.block).put("c", h.color).put("a", h.alpha.toDouble())
            if (h.isLegacySentence) {
                // Preserve legacy shape (sentence index, no range) on re-encode.
                o.put("s", if (h.sentence >= 0) h.sentence else 0)
            } else {
                o.put("s", h.start).put("e", h.end)
            }
            arr.put(o)
        }
    }.toString()

    fun decodeHighlights(json: String): List<AnnotationHighlight> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val color = o.optString("c", "#FDD835")
            val alpha = if (o.has("a")) o.getDouble("a").toFloat() else 0.55f
            if (o.has("e")) {
                val s = o.getInt("s")
                val e = o.getInt("e")
                AnnotationHighlight(o.getString("b"), min(s, e), max(s, e), color, alpha)
            } else {
                AnnotationHighlight(
                    block = o.getString("b"),
                    start = -1,
                    end = -1,
                    color = color,
                    alpha = alpha,
                    sentence = o.getInt("s")
                )
            }
        }
    }.getOrDefault(emptyList())

    fun encodeStrokes(list: List<AnnotationStroke>): String = JSONArray().also { arr ->
        list.forEach { s ->
            val pts = JSONArray()
            s.points.forEach { pts.put(it.toDouble()) }
            arr.put(
                JSONObject()
                    .put("b", s.block)
                    .put("c", s.color)
                    .put("a", s.alpha.toDouble())
                    .put("p", pts)
            )
        }
    }.toString()

    fun decodeStrokes(json: String): List<AnnotationStroke> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val pts = o.getJSONArray("p")
            AnnotationStroke(
                block = o.getString("b"),
                color = o.optString("c", "#E53935"),
                points = (0 until pts.length()).map { pts.getDouble(it).toFloat() },
                alpha = if (o.has("a")) o.getDouble("a").toFloat() else 1f
            )
        }
    }.getOrDefault(emptyList())

    fun encodePhotos(list: List<String>): String = JSONArray().also { arr ->
        list.forEach { arr.put(it) }
    }.toString()

    fun decodePhotos(json: String): List<String> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).map { arr.getString(it) }
    }.getOrDefault(emptyList())
}

/** Copies an attached photo into app-private storage; returns the file path. */
fun copyAnnotationPhoto(context: Context, uri: Uri, questionId: Long): String? = runCatching {
    val dir = File(context.filesDir, "q_annotations").apply { mkdirs() }
    val out = File(dir, "q${questionId}_${System.currentTimeMillis()}.jpg")
    context.contentResolver.openInputStream(uri)?.use { input ->
        out.outputStream().use { output -> input.copyTo(output) }
    }
    out.absolutePath
}.getOrDefault(null)

/** Character ranges of each sentence inside the rendered (space-joined) text. */
internal fun sentenceRanges(sentences: List<String>): List<IntRange> {
    val out = ArrayList<IntRange>(sentences.size)
    var cursor = 0
    sentences.forEach { s ->
        out.add(cursor until (cursor + s.length))
        cursor += s.length + 1 // joined with single spaces
    }
    return out
}

private fun parseColor(hex: String, fallback: Color): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

/** Resolves a highlight to a char range in the rendered text, or null. */
internal fun resolveRange(
    h: AnnotationHighlight,
    ranges: List<IntRange>,
    textLength: Int
): IntRange? {
    if (!h.isLegacySentence) {
        // Exclusive end (selection semantics): a drag to the very end of the
        // text stores end == length; an inclusive end would make the renderer
        // style past the last character and crash text layout on recomposition.
        val s = h.start.coerceIn(0, textLength)
        val e = h.end.coerceIn(0, textLength)
        if (s >= e) return null
        return s until e
    }
    val r = ranges.getOrNull(h.sentence) ?: return null
    return if (r.isEmpty()) null else r
}

/**
 * Text whose words/sentences/lines can be highlighted by selecting them.
 *
 * With [tool] == "highlight": drag across text to highlight exactly the selected
 * range; tap removes the highlight under the finger, or adds a whole-sentence
 * highlight when tapping plain text. [highlights] should be empty unless the
 * answer is revealed — callers gate that.
 */
@Composable
fun AnnotatableText(
    block: String,
    text: String,
    highlights: List<AnnotationHighlight>,
    tool: String,
    activeColor: String,
    activeAlpha: Float,
    onHighlightRange: (start: Int, end: Int) -> Unit,
    onRemoveHighlight: (AnnotationHighlight) -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    /**
     * Tap-to-listen hook (used when no annotation tool is active): receives the tapped sentence
     * index and the tapped character offset inside that sentence, so reading starts at the exact
     * word that was touched.
     */
    onTapWord: ((sentenceIndex: Int, offsetInSentence: Int) -> Unit)? = null
) {
    // Rendered layout keeps the stored line structure — statements and the
    // ask-line stay on their own lines instead of one flattened paragraph.
    val layout = remember(text) { layoutSentences(text) }
    val ranges = layout.ranges
    val plain = layout.display
    val annotated = remember(plain, highlights, block, ranges) {
        buildAnnotatedString {
            append(plain)
            highlights.forEach { h ->
                if (h.block != block) return@forEach
                val r = resolveRange(h, ranges, plain.length) ?: return@forEach
                val start = r.first.coerceIn(0, plain.length)
                val end = (r.last + 1).coerceIn(start, plain.length)
                addStyle(
                    SpanStyle(background = parseColor(h.color, Color.Yellow).copy(alpha = h.alpha.coerceIn(0.1f, 1f))),
                    start,
                    end
                )
            }
        }
    }
    var layoutResult by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    Text(
        annotated,
        style = style,
        fontWeight = fontWeight,
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = { layoutResult = it },
        modifier = modifier.then(
            if (tool == "highlight" && plain.isNotEmpty()) {
                Modifier.pointerInput(plain, highlights, ranges) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // Annotation mode: taps/drags belong to highlighting, never
                        // to the option's select-clickable underneath.
                        down.consume()
                        val downPos = down.position
                        var lastPos = downPos
                        var dragged = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) {
                                lastPos = ch.position
                                break
                            }
                            if ((ch.position - downPos).getDistance() > viewConfiguration.touchSlop) {
                                dragged = true
                                ch.consume()
                            }
                            lastPos = ch.position
                        }
                        val lr = layoutResult ?: return@awaitEachGesture
                        val c1 = lr.getOffsetForPosition(downPos).coerceIn(0, plain.length)
                        val c2 = lr.getOffsetForPosition(lastPos).coerceIn(0, plain.length)
                        if (dragged) {
                            if (c1 != c2) onHighlightRange(min(c1, c2), max(c1, c2))
                        } else {
                            val hit = highlights.find { h ->
                                h.block == block && resolveRange(h, ranges, plain.length)
                                    ?.contains(c1) == true
                            }
                            if (hit != null) {
                                onRemoveHighlight(hit)
                            } else {
                                val idx = ranges.indexOfFirst { c1 in it }
                                if (idx >= 0) {
                                    val r = ranges[idx]
                                    onHighlightRange(r.first, r.last + 1)
                                }
                            }
                        }
                    }
                }
            } else if (onTapWord != null && plain.isNotEmpty()) {
                // No annotation tool: a tap reads the text aloud from the touched word.
                Modifier.pointerInput(plain, ranges, onTapWord) {
                    detectTapGestures { pos ->
                        val lr = layoutResult ?: return@detectTapGestures
                        val charOffset = lr.getOffsetForPosition(pos).coerceIn(0, plain.length)
                        val idx = ranges.indexOfFirst { charOffset in it }
                        if (idx >= 0) {
                            onTapWord(idx, (charOffset - ranges[idx].first).coerceAtLeast(0))
                        }
                    }
                }
            } else Modifier
        )
    )
}

/**
 * Wraps review content with a freehand pen overlay. Strokes are always drawn
 * (once revealed — callers gate [strokes]); with [tool] == "pen": dragging
 * draws a stroke in [activeColor]/[activeAlpha], tapping an existing stroke
 * removes it.
 */
@Composable
fun AnnotationPenBox(
    block: String,
    strokes: List<AnnotationStroke>,
    tool: String,
    activeColor: String,
    activeAlpha: Float,
    onAddStroke: (AnnotationStroke) -> Unit,
    onRemoveStroke: (AnnotationStroke) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier) {
        content()
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (tool == "pen") {
                        Modifier.pointerInput(block, strokes) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val downPos = down.position
                                val w0 = size.width.toFloat().coerceAtLeast(1f)
                                val h0 = size.height.toFloat().coerceAtLeast(1f)
                                val threshold0 = 16.dp.toPx()
                                // Tapping an existing stroke removes it (and blocks the
                                // underlying click); misses fall through to normal taps.
                                val downHit = hitTestStroke(strokes, downPos, w0, h0, threshold0)
                                if (downHit != null) down.consume()
                                val pts = mutableListOf(downPos.x, downPos.y)
                                var dragged = false
                                var lastPos = downPos
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) {
                                        lastPos = ch.position
                                        break
                                    }
                                    if ((ch.position - downPos).getDistance() > viewConfiguration.touchSlop) {
                                        dragged = true
                                        ch.consume()
                                        pts += ch.position.x
                                        pts += ch.position.y
                                    }
                                    lastPos = ch.position
                                }
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                if (dragged) {
                                    if (pts.size >= 4) {
                                        val normalized = pts.chunked(2).flatMap { (x, y) ->
                                            listOf(x / w, y / h)
                                        }
                                        onAddStroke(
                                            AnnotationStroke(block, activeColor, normalized, activeAlpha)
                                        )
                                    }
                                } else if (downHit != null) {
                                    onRemoveStroke(downHit)
                                }
                            }
                        }
                    } else Modifier
                )
        ) {
            strokes.forEach { st ->
                if (st.points.size >= 4) {
                    val w = size.width
                    val h = size.height
                    val path = Path()
                    path.moveTo(st.points[0] * w, st.points[1] * h)
                    var i = 2
                    while (i + 1 < st.points.size) {
                        path.lineTo(st.points[i] * w, st.points[i + 1] * h)
                        i += 2
                    }
                    drawPath(
                        path = path,
                        color = parseColor(st.color, Color.Red)
                            .copy(alpha = st.alpha.coerceIn(0.1f, 1f)),
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }
    }
}

/** Finds the stroke within [threshold] px of [point], or null. */
private fun hitTestStroke(
    strokes: List<AnnotationStroke>,
    point: Offset,
    w: Float,
    h: Float,
    threshold: Float
): AnnotationStroke? {
    strokes.forEach { st ->
        var i = 0
        while (i + 3 < st.points.size) {
            val a = Offset(st.points[i] * w, st.points[i + 1] * h)
            val b = Offset(st.points[i + 2] * w, st.points[i + 3] * h)
            if (pointSegmentDistance(point, a, b) <= threshold) return st
            i += 2
        }
        // Single-point fallback: tap near the first vertex.
        if (st.points.size >= 2) {
            val a = Offset(st.points[0] * w, st.points[1] * h)
            if ((point - a).getDistance() <= threshold) return st
        }
    }
    return null
}

private fun pointSegmentDistance(p: Offset, a: Offset, b: Offset): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val lenSq = dx * dx + dy * dy
    if (lenSq <= 0f) return (p - a).getDistance()
    var t = ((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq
    t = t.coerceIn(0f, 1f)
    val proj = Offset(a.x + t * dx, a.y + t * dy)
    return (p - proj).getDistance()
}

/**
 * Review-only annotation toolbar: highlight/pen tools with a 6-color palette
 * (blue, કેસરી, yellow, red, green, black), light/dark (alpha) slider, photo
 * attach and clear-all. Rendered only after the answer is revealed.
 */
@Composable
fun AnnotationToolbar(
    tool: String,
    onToolChange: (String) -> Unit,
    highlightColor: String,
    onHighlightColor: (String) -> Unit,
    highlightAlpha: Float,
    onHighlightAlpha: (Float) -> Unit,
    penColor: String,
    onPenColor: (String) -> Unit,
    penAlpha: Float,
    onPenAlpha: (Float) -> Unit,
    hasAnnotations: Boolean,
    onAddPhoto: (Uri) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onAddPhoto(uri)
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterPill(
                if (tool == "highlight") "✎ હાઇલાઇટ ✓" else "✎ હાઇલાઇટ",
                tool == "highlight",
                { onToolChange(if (tool == "highlight") "none" else "highlight") }
            )
            FilterPill(
                if (tool == "pen") "✎ પેન ✓" else "✎ પેન",
                tool == "pen",
                { onToolChange(if (tool == "pen") "none" else "pen") }
            )
            FilterPill(
                "📷 ફોટો",
                false,
                {
                    photoLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            )
            if (hasAnnotations) {
                FilterPill("✕ કાઢો", false, onClear)
            }
        }
        if (tool == "highlight" || tool == "pen") {
            val isHighlight = tool == "highlight"
            val currentColor = if (isHighlight) highlightColor else penColor
            val currentAlpha = if (isHighlight) highlightAlpha else penAlpha
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnnotationPalette.forEach { c ->
                    Swatch(
                        colorHex = c,
                        selected = currentColor.equals(c, ignoreCase = true),
                        onClick = { if (isHighlight) onHighlightColor(c) else onPenColor(c) }
                    )
                }
                Text(
                    "આછું–ઘાટું",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = currentAlpha,
                    onValueChange = { if (isHighlight) onHighlightAlpha(it) else onPenAlpha(it) },
                    valueRange = 0.2f..1f,
                    modifier = Modifier.width(96.dp)
                )
            }
        }
    }
}

@Composable
private fun Swatch(colorHex: String, selected: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.IconButton(onClick = onClick, modifier = Modifier.size(24.dp)) {
        Canvas(modifier = Modifier.size(16.dp)) {
            drawCircle(color = parseColor(colorHex, Color.Gray))
            if (selected) {
                drawCircle(
                    color = Color.Black,
                    radius = size.minDimension / 2,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }
    }
}
