package com.example.ui.components

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onTextLayout
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.data.tts.GlobalTtsManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One sentence highlight: [block] = "Q" | "EXP" | "OPT_A"…, [sentence] index within that block. */
data class AnnotationHighlight(val block: String, val sentence: Int, val color: String)

/** One freehand pen stroke: points are normalized 0..1 against the block's layout. */
data class AnnotationStroke(val block: String, val color: String, val points: List<Float>)

/** JSON persistence for [com.example.data.db.QuestionAnnotationEntity] payloads. */
object QuestionAnnotationCodec {

    fun encodeHighlights(list: List<AnnotationHighlight>): String = JSONArray().also { arr ->
        list.forEach { h ->
            arr.put(JSONObject().put("b", h.block).put("s", h.sentence).put("c", h.color))
        }
    }.toString()

    fun decodeHighlights(json: String): List<AnnotationHighlight> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            AnnotationHighlight(o.getString("b"), o.getInt("s"), o.getString("c"))
        }
    }.getOrDefault(emptyList())

    fun encodeStrokes(list: List<AnnotationStroke>): String = JSONArray().also { arr ->
        list.forEach { s ->
            val pts = JSONArray()
            s.points.forEach { pts.put(it.toDouble()) }
            arr.put(JSONObject().put("b", s.block).put("c", s.color).put("p", pts))
        }
    }.toString()

    fun decodeStrokes(json: String): List<AnnotationStroke> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val pts = o.getJSONArray("p")
            AnnotationStroke(
                block = o.getString("b"),
                color = o.getString("c"),
                points = (0 until pts.length()).map { pts.getDouble(it).toFloat() }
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

/**
 * Text whose sentences can be highlighted (tap with the highlight tool active).
 * [highlights] should be empty unless the answer is revealed — callers gate that.
 */
@Composable
fun AnnotatableText(
    block: String,
    text: String,
    highlights: List<AnnotationHighlight>,
    tool: String,
    activeColor: String,
    onToggleHighlight: (sentenceIndex: Int) -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    val sentences = remember(text) { GlobalTtsManager.sentencesOf(text) }
    val annotated = remember(sentences, highlights) {
        buildAnnotatedString {
            sentences.forEachIndexed { index, sentence ->
                val hit = highlights.find { it.block == block && it.sentence == index }
                if (hit != null) {
                    val bg = runCatching { Color(android.graphics.Color.parseColor(hit.color)) }
                        .getOrDefault(Color.Yellow)
                    withStyle(SpanStyle(bg.copy(alpha = 0.5f))) { append(sentence) }
                } else {
                    append(sentence)
                }
                append(" ")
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
            if (tool == "highlight") {
                Modifier.pointerInput(sentences) {
                    detectTapGestures { offset ->
                        val lr = layoutResult ?: return@detectTapGestures
                        if (sentences.isEmpty()) return@detectTapGestures
                        var charOffset = lr.getOffsetForPosition(offset)
                            .coerceIn(0, (annotated.length - 1).coerceAtLeast(0))
                        var index = sentenceIndexAt(sentences, charOffset)
                        if (index == null && charOffset > 0) {
                            index = sentenceIndexAt(sentences, charOffset - 1)
                        }
                        if (index != null) onToggleHighlight(index)
                    }
                }
            } else Modifier
        )
    )
}

/** Maps a character offset to the sentence index (sentences joined by single spaces). */
private fun sentenceIndexAt(sentences: List<String>, charOffset: Int): Int? {
    var cursor = 0
    sentences.forEachIndexed { index, s ->
        val end = cursor + s.length
        if (charOffset in cursor..end) return index
        cursor = end + 1
    }
    return null
}

/**
 * Wraps review content with a freehand pen overlay. Strokes are always drawn
 * (once revealed — callers gate [strokes]); drawing gestures are active only
 * while [tool] == "pen".
 */
@Composable
fun AnnotationPenBox(
    block: String,
    strokes: List<AnnotationStroke>,
    tool: String,
    activeColor: String,
    onAddStroke: (AnnotationStroke) -> Unit,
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
                        Modifier.pointerInput(block) {
                            var current: MutableList<Float>? = null
                            detectDragGestures(
                                onDragStart = { offset ->
                                    current = mutableListOf(offset.x, offset.y)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    current?.let {
                                        it += change.position.x
                                        it += change.position.y
                                    }
                                },
                                onDragEnd = {
                                    current?.let { pts ->
                                        if (pts.size >= 4) {
                                            val w = size.width.toFloat().coerceAtLeast(1f)
                                            val h = size.height.toFloat().coerceAtLeast(1f)
                                            val normalized = pts.chunked(2).flatMap { (x, y) ->
                                                listOf(x / w, y / h)
                                            }
                                            onAddStroke(AnnotationStroke(block, activeColor, normalized))
                                        }
                                    }
                                    current = null
                                },
                                onDragCancel = { current = null }
                            )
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
                    val strokeColor = runCatching { Color(android.graphics.Color.parseColor(st.color)) }
                        .getOrDefault(Color.Red)
                    drawPath(
                        path = path,
                        color = strokeColor,
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }
    }
}

/**
 * Review-only annotation toolbar: highlight/pen tool toggles with color
 * swatches, photo attach and clear. Rendered only after the answer is revealed.
 */
@Composable
fun AnnotationToolbar(
    tool: String,
    onToolChange: (String) -> Unit,
    highlightColor: String,
    onHighlightColor: (String) -> Unit,
    penColor: String,
    onPenColor: (String) -> Unit,
    hasAnnotations: Boolean,
    onAddPhoto: (Uri) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val highlightColors = listOf("#FFF176", "#A5D6A7", "#F8BBD0", "#90CAF9")
    val penColors = listOf("#E53935", "#1E88E5", "#43A047", "#212121")
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onAddPhoto(uri)
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterPill(
            if (tool == "highlight") "✎ હાઇલાઇટ ✓" else "✎ હાઇલાઇટ",
            tool == "highlight",
            { onToolChange(if (tool == "highlight") "none" else "highlight") }
        )
        if (tool == "highlight") {
            highlightColors.forEach { c ->
                Swatch(colorHex = c, selected = highlightColor == c, onClick = { onHighlightColor(c) })
            }
        }
        FilterPill(
            if (tool == "pen") "✎ પેન ✓" else "✎ પેન",
            tool == "pen",
            { onToolChange(if (tool == "pen") "none" else "pen") }
        )
        if (tool == "pen") {
            penColors.forEach { c ->
                Swatch(colorHex = c, selected = penColor == c, onClick = { onPenColor(c) })
            }
        }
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
}

@Composable
private fun Swatch(colorHex: String, selected: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.IconButton(onClick = onClick, modifier = Modifier.size(24.dp)) {
        Canvas(modifier = Modifier.size(16.dp)) {
            val parsed = runCatching { Color(android.graphics.Color.parseColor(colorHex)) }
                .getOrDefault(Color.Gray)
            drawCircle(color = parsed)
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
