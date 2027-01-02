package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.OmrSheetEntity
import com.example.data.omr.OmrCodecAndScorer
import com.example.data.omr.OmrPdfAttachment
import com.example.data.omr.OmrPdfPractice
import com.example.data.omr.PdfInkStroke
import com.example.ui.components.AnnotationPalette
import com.example.ui.components.DarkCard
import com.example.ui.components.FilterPill
import com.example.ui.theme.LocalUpscColors
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * PDF practice mode for an OMR sheet: the question-paper page on top with the
 * app's pen / highlighter / eraser tools drawn over it, and a compact bubble
 * grid below. The timer, responses and ink all stay live together — the user
 * reads (and annotates) the paper while bubbling answers in the same view.
 * In [reviewMode] the grid shows user-vs-key colours instead of input.
 */
@Composable
fun OmrPdfPracticeView(
    sheet: OmrSheetEntity,
    responses: Map<Int, String>,
    answerKey: Map<Int, String>,
    flagged: Set<Int>,
    reviewMode: Boolean,
    strokes: List<PdfInkStroke>,
    onStrokesChange: (List<PdfInkStroke>) -> Unit,
    currentPage: Int,
    onPageChange: (Int) -> Unit,
    onSelectOption: (Int, String) -> Unit,
    onToggleFlag: (Int) -> Unit,
    onReplacePdf: (OmrPdfAttachment) -> Unit,
    onRemovePdf: () -> Unit,
    bubbleContent: (@Composable () -> Unit)? = null,
    // Landscape split layout: the screen's dark-green header carries the
    // title/page/fullscreen/pagers (compactHeader hides the internal header
    // row + slider), and the caller renders the bubble sheet in its own
    // sidebar (showBubblePanel hides the compact panel under the page).
    compactHeader: Boolean = false,
    showBubblePanel: Boolean = true,
    // Increment to ask this view to open its full-screen reader (used by the
    // landscape header's "⛶ ફુલસ્ક્રીન" label).
    externalFullscreenRequest: Int = 0,
    // Reader zoom persisted on the sheet (1f = fit page). Pinch/buttons update
    // it locally and report the settled value through [onZoomChange].
    zoomLevel: Float = 1f,
    onZoomChange: (Float) -> Unit = {},
    // Reference exam layout: the screen's dark-green top bar owns the tool
    // pills (and undo/redo), so the caller can hide this view's toolbar card
    // and drive the active tool externally. Null externalTool = internal.
    hideToolbar: Boolean = false,
    externalTool: String? = null,
    onToolChange: (String) -> Unit = {},
    undoRequest: Int = 0,
    redoRequest: Int = 0,
    onRedoAvailableChange: (Boolean) -> Unit = {},
    // Exam reading mode: all pages in one vertically scrolling column
    // (hand tool scrolls/pinch-zooms, ink tools lock the list to draw).
    continuousScroll: Boolean = false,
    modifier: Modifier = Modifier
) {
    val ext = LocalUpscColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tool by remember(sheet.id) { mutableStateOf("none") }
    var penColor by remember { mutableStateOf("#E53935") }
    var penAlpha by remember { mutableFloatStateOf(1f) }
    var highlightColor by remember { mutableStateOf("#FDD835") }
    var highlightAlpha by remember { mutableFloatStateOf(0.42f) }
    var replacing by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    // Collapsing the bubble panel hands its height to the PDF page, so the
    // paper stays readable while pen/highlighter remain usable.
    var bubblesExpanded by remember(sheet.id) { mutableStateOf(true) }
    var fullscreenPage by remember(sheet.id) { mutableStateOf(false) }
    // Reader zoom/pan (hand tool): scale is applied as a graphics layer over
    // the fitted page, so ink coordinates stay in unscaled page space.
    var pageScale by remember(sheet.id) { mutableFloatStateOf(zoomLevel.coerceIn(1f, 4f)) }
    var pageOffset by remember(sheet.id) { mutableStateOf(Offset.Zero) }
    var pageViewportSize by remember(sheet.id) { mutableStateOf(IntSize.Zero) }
    // Redo stack: strokes popped by undo, in the order they should return.
    var redoStrokes by remember(sheet.id) { mutableStateOf<List<PdfInkStroke>>(emptyList()) }

    fun clampPageOffset(value: Offset, scale: Float): Offset {
        if (pageViewportSize.width <= 0 || pageViewportSize.height <= 0 || scale <= 1f) return Offset.Zero
        val maxX = pageViewportSize.width * (scale - 1f) / 2f
        val maxY = pageViewportSize.height * (scale - 1f) / 2f
        return Offset(value.x.coerceIn(-maxX, maxX), value.y.coerceIn(-maxY, maxY))
    }

    fun updateZoom(newScale: Float, persist: Boolean = true) {
        val clamped = newScale.coerceIn(1f, 4f)
        pageScale = clamped
        pageOffset = if (clamped <= 1.01f) Offset.Zero else clampPageOffset(pageOffset, clamped)
        if (persist) onZoomChange(clamped)
    }

    fun undoLastStroke() {
        val popped = strokes.lastOrNull() ?: return
        redoStrokes = listOf(popped) + redoStrokes
        onStrokesChange(strokes.dropLast(1))
    }

    fun redoLastStroke() {
        val next = redoStrokes.firstOrNull() ?: return
        redoStrokes = redoStrokes.drop(1)
        onStrokesChange(strokes + next)
    }

    /** Any fresh edit (draw/erase/clear) invalidates the redo stack. */
    fun commitStrokes(newStrokes: List<PdfInkStroke>) {
        redoStrokes = emptyList()
        onStrokesChange(newStrokes)
    }

    fun setTool(newTool: String) {
        tool = newTool
        onToolChange(newTool)
    }

    val totalPages = sheet.pdfPageCount.coerceAtLeast(1)
    val page = currentPage.coerceIn(0, totalPages - 1)
    val pdfFile = remember(sheet.pdfFilePath) { File(sheet.pdfFilePath) }
    val fileExists = remember(sheet.pdfFilePath) { sheet.pdfFilePath.isNotBlank() && pdfFile.exists() }
    // derivedStateOf: in the exam the caller passes a live SnapshotStateList
    // (stable identity), so a plain remember(strokes, page) would freeze the
    // page's strokes at first composition — fresh ink vanished the moment the
    // finger lifted (pen seemed to "not work" during practice).
    val pageStrokes by remember(strokes, page) {
        derivedStateOf { OmrPdfPractice.strokesForPage(strokes, page) }
    }

    LaunchedEffect(externalFullscreenRequest) {
        if (externalFullscreenRequest > 0 && fileExists) fullscreenPage = true
    }

    // Top-bar driven tools (reference exam layout): adopt the caller's tool,
    // and honour one-shot undo/redo signals from the top-bar pills.
    LaunchedEffect(externalTool) {
        if (externalTool != null && externalTool != tool) tool = externalTool
    }
    LaunchedEffect(undoRequest) {
        if (undoRequest > 0) undoLastStroke()
    }
    LaunchedEffect(redoRequest) {
        if (redoRequest > 0) redoLastStroke()
    }
    LaunchedEffect(redoStrokes) {
        onRedoAvailableChange(redoStrokes.isNotEmpty())
    }

    // External zoom changes (sheet reload / draft restore) adopt the saved
    // value; a new PDF invalidates redo history from the previous paper.
    LaunchedEffect(sheet.id, zoomLevel) {
        val saved = zoomLevel.coerceIn(1f, 4f)
        if (kotlin.math.abs(saved - pageScale) > 0.001f) pageScale = saved
        if (saved <= 1.01f) pageOffset = Offset.Zero
    }
    LaunchedEffect(sheet.pdfFilePath) { redoStrokes = emptyList() }
    // Keep the pan predictable when the reader jumps to another page.
    LaunchedEffect(page) { pageOffset = Offset.Zero }

    // Continuous-scroll reading (exam): the LazyColumn position and the
    // shared current page stay in sync both ways — scrolling updates the
    // page label/pagers, external jumps (bubble tap, ‹ ›) scroll the list.
    val continuousListState = rememberLazyListState()
    val pageAspects = remember(sheet.id) { mutableStateMapOf<Int, Float>() }
    val currentPageState by rememberUpdatedState(page)
    val currentTotalPages by rememberUpdatedState(totalPages)
    val currentZoomLevel by rememberUpdatedState(zoomLevel)
    if (continuousScroll) {
        LaunchedEffect(continuousListState) {
            snapshotFlow { continuousListState.firstVisibleItemIndex }
                .collect { idx ->
                    if (idx in 0 until currentTotalPages && idx != currentPageState) onPageChange(idx)
                }
        }
        LaunchedEffect(page) {
            if (continuousListState.firstVisibleItemIndex != page) {
                continuousListState.scrollToItem(page)
            }
        }
    }

    val replaceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !replacing) {
            replacing = true
            scope.launch {
                val att = OmrPdfPractice.copyPdfFromUri(context, uri)
                replacing = false
                if (att != null) onReplacePdf(att)
            }
        }
    }

    Column(modifier = modifier) {
        // ── Header: file name + pager ──────────────────────────────────────
        // Hidden in the landscape split layout: the dark-green screen header
        // carries the title, page label, fullscreen and ‹ › pagers instead.
        if (!compactHeader) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = ext.coral, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sheet.pdfName.ifBlank { "પ્રશ્નપત્ર PDF" },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "પાનું ${page + 1} / $totalPages" + if (pageStrokes.isNotEmpty()) " • ✎${pageStrokes.size} નોંધ" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted,
                    modifier = Modifier.testTag("omr_pdf_page_label")
                )
            }
            IconButton(
                onClick = { if (page > 0) onPageChange(page - 1) },
                enabled = page > 0,
                modifier = Modifier.testTag("omr_pdf_prev_btn")
            ) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "અગાઉનું પાનું")
            }
            IconButton(
                onClick = { if (page < totalPages - 1) onPageChange(page + 1) },
                enabled = page < totalPages - 1,
                modifier = Modifier.testTag("omr_pdf_next_btn")
            ) {
                Icon(Icons.Default.ChevronRight, contentDescription = "પછીનું પાનું")
            }
            if (fileExists) {
                IconButton(
                    onClick = { fullscreenPage = true },
                    modifier = Modifier.testTag("omr_pdf_fullscreen_btn")
                ) {
                    Icon(Icons.Default.Fullscreen, contentDescription = "PDF ફુલસ્ક્રીન ખોલો", tint = ext.cyan)
                }
            }
        }
        }

        if (!compactHeader && totalPages > 3) {
            var sliderPage by remember(page, totalPages) { mutableFloatStateOf(page.toFloat()) }
            Slider(
                value = sliderPage,
                onValueChange = { sliderPage = it },
                onValueChangeFinished = {
                    onPageChange(sliderPage.roundToInt().coerceIn(0, totalPages - 1))
                },
                valueRange = 0f..(totalPages - 1).toFloat(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(28.dp)
                    .testTag("omr_pdf_page_slider")
            )
        }

        // ── Drawing toolbar ────────────────────────────────────────────────
        // Hidden in the reference exam layout: tools live in the screen's
        // dark-green top bar; only the slim colour row below remains.
        if (!hideToolbar) {
        DarkCard(
            elevated = true,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterPill("✋ હાથ", tool == "none", { setTool("none") }, Modifier.testTag("omr_pdf_tool_none"))
                    FilterPill(
                        if (tool == "pen") "✎ પેન ✓" else "✎ પેન",
                        tool == "pen",
                        { setTool("pen") },
                        Modifier.testTag("omr_pdf_tool_pen")
                    )
                    FilterPill(
                        if (tool == "highlighter") "🖍 હાઇલાઇટ ✓" else "🖍 હાઇલાઇટ",
                        tool == "highlighter",
                        { setTool("highlighter") },
                        Modifier.testTag("omr_pdf_tool_highlighter")
                    )
                    FilterPill(
                        if (tool == "eraser") "🧽 રબર ✓" else "🧽 રબર",
                        tool == "eraser",
                        { setTool("eraser") },
                        Modifier.testTag("omr_pdf_tool_eraser")
                    )
                    FilterPill("↩ પાછું", false, {
                        undoLastStroke()
                    }, Modifier.testTag("omr_pdf_undo_btn"))
                    FilterPill(
                        if (redoStrokes.isEmpty()) "↪ ફરી" else "↪ ફરી (${redoStrokes.size})",
                        false,
                        { redoLastStroke() },
                        Modifier.testTag("omr_pdf_redo_btn")
                    )
                    if (pageStrokes.isNotEmpty()) {
                        FilterPill("🗑 આ પાનું", false, { showClearConfirm = true }, Modifier.testTag("omr_pdf_clear_page_btn"))
                    }
                }
                // Reader zoom controls (the hand tool also supports pinch).
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("🔍", style = MaterialTheme.typography.labelLarge)
                    FilterPill("−", false, { updateZoom(pageScale - 0.25f) }, Modifier.testTag("omr_pdf_zoom_out_btn"))
                    Text(
                        text = "${(pageScale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("omr_pdf_zoom_label")
                    )
                    FilterPill("+", false, { updateZoom(pageScale + 0.25f) }, Modifier.testTag("omr_pdf_zoom_in_btn"))
                    FilterPill("1:1", pageScale <= 1.01f, { updateZoom(1f) }, Modifier.testTag("omr_pdf_zoom_reset_btn"))
                    if (tool == "none") {
                        Text(
                            text = "બે આંગળીથી pinch કરો • એક આંગળીથી pan",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                when (tool) {
                    "pen", "highlighter" -> {
                        val isHighlighter = tool == "highlighter"
                        val currentColor = if (isHighlighter) highlightColor else penColor
                        val currentAlpha = if (isHighlighter) highlightAlpha else penAlpha
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AnnotationPalette.forEach { c ->
                                PdfColorSwatch(
                                    colorHex = c,
                                    selected = currentColor.equals(c, ignoreCase = true),
                                    onClick = {
                                        if (isHighlighter) highlightColor = c else penColor = c
                                    },
                                    modifier = Modifier.testTag("omr_pdf_color_$c")
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("આછું–ઘાટું", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                            Slider(
                                value = currentAlpha,
                                onValueChange = {
                                    if (isHighlighter) highlightAlpha = it else penAlpha = it
                                },
                                valueRange = if (isHighlighter) 0.15f..0.65f else 0.2f..1f,
                                modifier = Modifier.width(110.dp).testTag("omr_pdf_alpha_slider")
                            )
                        }
                        Text(
                            text = if (isHighlighter) {
                                "ટેક્સ્ટ પર આંગળી ફેરવી હાઇલાઇટ કરો. બબલ્સ સાથે ચાલુ જ રહેશે."
                            } else {
                                "પાનું પર આંગળીથી લખો/દોરો. બબલ્સ સાથે ચાલુ જ રહેશે."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    "eraser" -> Text(
                        text = "ભૂંસવા માટે સ્ટ્રોક પર ટેપ કરો અથવા આંગળી ફેરવો.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted
                    )
                    else -> Text(
                        text = "હાથ મોડ: pinch-zoom અને pan કરો. પેન/હાઇલાઇટ પસંદ કરો — બંને સાથે ચાલશે.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        }

        // Slim colour/alpha row for the top-bar layout (no hint texts, no
        // zoom row — pinch still works in hand mode).
        if (hideToolbar && (tool == "pen" || tool == "highlighter")) {
            val slimIsHighlighter = tool == "highlighter"
            val slimColor = if (slimIsHighlighter) highlightColor else penColor
            val slimAlpha = if (slimIsHighlighter) highlightAlpha else penAlpha
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnnotationPalette.forEach { c ->
                    PdfColorSwatch(
                        colorHex = c,
                        selected = slimColor.equals(c, ignoreCase = true),
                        onClick = {
                            if (slimIsHighlighter) highlightColor = c else penColor = c
                        },
                        modifier = Modifier.testTag("omr_pdf_topbar_color_$c")
                    )
                }
                Spacer(Modifier.width(6.dp))
                Slider(
                    value = slimAlpha,
                    onValueChange = {
                        if (slimIsHighlighter) highlightAlpha = it else penAlpha = it
                    },
                    valueRange = if (slimIsHighlighter) 0.15f..0.65f else 0.2f..1f,
                    modifier = Modifier.width(110.dp).testTag("omr_pdf_topbar_alpha_slider")
                )
            }
        }

        // ── Page + ink ─────────────────────────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // Portrait split: the page takes ~70% of the shared column
                // height and the bubble sheet the rest (landscape gives the
                // page the whole left column height either way).
                .weight(2.3f)
                .heightIn(min = 150.dp)
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                .onSizeChanged { pageViewportSize = it },
            contentAlignment = Alignment.Center
        ) {
            if (!fileExists) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("⚠️ PDF ફાઇલ મળતી નથી", style = MaterialTheme.typography.titleMedium, color = ext.coral)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "બેકઅપ બીજા ફોન/ડિવાઇસ પર રિસ્ટોર થાય ત્યારે PDF ફાઇલ સાથે આવતી નથી. નવી PDF પસંદ કરો અથવા આ શીટમાંથી PDF હટાવી દો.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { replaceLauncher.launch(arrayOf("application/pdf")) },
                            enabled = !replacing,
                            modifier = Modifier.testTag("omr_pdf_replace_missing_btn")
                        ) { Text(if (replacing) "લોડ થાય છે…" else "📄 નવી PDF પસંદ કરો") }
                        TextButton(onClick = onRemovePdf, modifier = Modifier.testTag("omr_pdf_remove_btn2")) {
                            Text("PDF હટાવો", color = ext.coral)
                        }
                    }
                }
            } else if (continuousScroll) {
                // Continuous reading: every page in one scrolling column,
                // like a normal PDF viewer. The hand tool scrolls between
                // pages and pinch-zooms; choosing pen/highlighter/eraser
                // locks the list so strokes land on the page under the finger.
                LazyColumn(
                    state = continuousListState,
                    userScrollEnabled = tool == "none",
                    modifier = Modifier.fillMaxSize().testTag("omr_pdf_continuous_list"),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(totalPages, key = { it }) { pageNo ->
                        val itemStrokes by remember(strokes, pageNo) {
                            derivedStateOf { OmrPdfPractice.strokesForPage(strokes, pageNo) }
                        }
                        val aspect = pageAspects[pageNo] ?: 1.414f
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(aspect)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .graphicsLayer {
                                    scaleX = pageScale
                                    scaleY = pageScale
                                    translationX = pageOffset.x
                                    translationY = pageOffset.y
                                }
                                .then(
                                    if (tool == "none") {
                                        Modifier.pointerInput(sheet.id) {
                                            detectContinuousPinchZoom(
                                                getScale = { pageScale },
                                                getOffset = { pageOffset },
                                                clampOffset = { value, scale -> clampPageOffset(value, scale) },
                                                onTransform = { newScale, newOffset ->
                                                    pageScale = newScale
                                                    pageOffset = newOffset
                                                    if (kotlin.math.abs(newScale - currentZoomLevel) > 0.05f) {
                                                        onZoomChange(newScale)
                                                    }
                                                }
                                            )
                                        }
                                    } else Modifier
                                )
                        ) {
                            PdfPageWithInk(
                                sheet = sheet,
                                file = pdfFile,
                                page = pageNo,
                                pageStrokes = itemStrokes,
                                allStrokes = strokes,
                                tool = tool,
                                penColor = penColor,
                                penAlpha = penAlpha,
                                highlightColor = highlightColor,
                                highlightAlpha = highlightAlpha,
                                onStrokesChange = { commitStrokes(it) },
                                onReplacePdf = { replaceLauncher.launch(arrayOf("application/pdf")) },
                                replacing = replacing,
                                onRemovePdf = onRemovePdf,
                                renderScale = kotlin.math.ceil(pageScale).toInt().coerceIn(1, 4).toFloat(),
                                onBitmapAspect = { pageAspects[pageNo] = it },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            } else {
                // Zoom/pan layer (hand tool only for gestures; the scale also
                // applies while penning so notes track the visible page).
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                        .graphicsLayer {
                            scaleX = pageScale
                            scaleY = pageScale
                            translationX = pageOffset.x
                            translationY = pageOffset.y
                        }
                        .then(
                            if (tool == "none") {
                                Modifier.pointerInput(sheet.id) {
                                    detectTransformGestures { _, panChange, zoomChange, _ ->
                                        val newScale = (pageScale * zoomChange).coerceIn(1f, 4f)
                                        pageScale = newScale
                                        pageOffset = if (newScale <= 1.01f) {
                                            Offset.Zero
                                        } else {
                                            clampPageOffset(pageOffset + panChange, newScale)
                                        }
                                        if (kotlin.math.abs(newScale - zoomLevel) > 0.05f) {
                                            onZoomChange(newScale)
                                        }
                                    }
                                }
                            } else Modifier
                        )
                ) {
                    PdfPageWithInk(
                        sheet = sheet,
                        file = pdfFile,
                        page = page,
                        pageStrokes = pageStrokes,
                        allStrokes = strokes,
                        tool = tool,
                        penColor = penColor,
                        penAlpha = penAlpha,
                        highlightColor = highlightColor,
                        highlightAlpha = highlightAlpha,
                        onStrokesChange = { commitStrokes(it) },
                        onReplacePdf = { replaceLauncher.launch(arrayOf("application/pdf")) },
                        replacing = replacing,
                        onRemovePdf = onRemovePdf,
                        renderScale = kotlin.math.ceil(pageScale).toInt().coerceIn(1, 4).toFloat(),
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // ── Bubbles under the page: caller-provided full bubble sheet in
        // practice (split view — paper and bubbles together), else the
        // compact panel (review mode).
        if (bubbleContent != null) {
            bubbleContent()
        } else if (showBubblePanel) {
        OmrPdfBubblePanel(
            sheet = sheet,
            responses = responses,
            answerKey = answerKey,
            flagged = flagged,
            reviewMode = reviewMode,
            bubblesExpanded = bubblesExpanded,
            onToggleBubbles = { bubblesExpanded = !bubblesExpanded },
            onSelectOption = onSelectOption,
            onToggleFlag = onToggleFlag,
            modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)
        )
        }
    }

    // Full-screen reading mode: the same page, ink layer and tools, but the
    // paper fills the screen. Strokes drawn here go to the same saved list.
    if (fullscreenPage && fileExists) {
        Dialog(
            onDismissRequest = { fullscreenPage = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { fullscreenPage = false },
                        modifier = Modifier.testTag("omr_pdf_fullscreen_close_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "બંધ કરો")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = sheet.pdfName.ifBlank { "પ્રશ્નપત્ર PDF" },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "પાનું ${page + 1} / $totalPages • ⛶ ફુલસ્ક્રીન",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                    IconButton(
                        onClick = { if (page > 0) onPageChange(page - 1) },
                        enabled = page > 0,
                        modifier = Modifier.testTag("omr_pdf_fullscreen_prev_btn")
                    ) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "અગાઉનું પાનું")
                    }
                    IconButton(
                        onClick = { if (page < totalPages - 1) onPageChange(page + 1) },
                        enabled = page < totalPages - 1,
                        modifier = Modifier.testTag("omr_pdf_fullscreen_next_btn")
                    ) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "પછીનું પાનું")
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterPill("✋ હાથ", tool == "none", { setTool("none") }, Modifier.testTag("omr_pdf_fs_tool_none"))
                    FilterPill(
                        if (tool == "pen") "✎ પેન ✓" else "✎ પેન",
                        tool == "pen",
                        { setTool("pen") },
                        Modifier.testTag("omr_pdf_fs_tool_pen")
                    )
                    FilterPill(
                        if (tool == "highlighter") "🖍 હાઇલાઇટ ✓" else "🖍 હાઇલાઇટ",
                        tool == "highlighter",
                        { setTool("highlighter") },
                        Modifier.testTag("omr_pdf_fs_tool_highlighter")
                    )
                    FilterPill(
                        if (tool == "eraser") "🧽 રબર ✓" else "🧽 રબર",
                        tool == "eraser",
                        { setTool("eraser") },
                        Modifier.testTag("omr_pdf_fs_tool_eraser")
                    )
                    FilterPill("↩ પાછું", false, {
                        undoLastStroke()
                    }, Modifier.testTag("omr_pdf_fs_undo_btn"))
                    FilterPill(
                        if (redoStrokes.isEmpty()) "↪ ફરી" else "↪ ફરી (${redoStrokes.size})",
                        false,
                        { redoLastStroke() },
                        Modifier.testTag("omr_pdf_fs_redo_btn")
                    )
                }
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("🔍", style = MaterialTheme.typography.labelLarge)
                    FilterPill("−", false, { updateZoom(pageScale - 0.25f) }, Modifier.testTag("omr_pdf_fs_zoom_out_btn"))
                    Text(
                        text = "${(pageScale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("omr_pdf_fs_zoom_label")
                    )
                    FilterPill("+", false, { updateZoom(pageScale + 0.25f) }, Modifier.testTag("omr_pdf_fs_zoom_in_btn"))
                    FilterPill("1:1", pageScale <= 1.01f, { updateZoom(1f) }, Modifier.testTag("omr_pdf_fs_zoom_reset_btn"))
                }
                if (tool == "pen" || tool == "highlighter") {
                    val isHighlighter = tool == "highlighter"
                    val currentColor = if (isHighlighter) highlightColor else penColor
                    val currentAlpha = if (isHighlighter) highlightAlpha else penAlpha
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnnotationPalette.forEach { c ->
                            PdfColorSwatch(
                                colorHex = c,
                                selected = currentColor.equals(c, ignoreCase = true),
                                onClick = {
                                    if (isHighlighter) highlightColor = c else penColor = c
                                },
                                modifier = Modifier.testTag("omr_pdf_fs_color_$c")
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("આછું–ઘાટું", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        Slider(
                            value = currentAlpha,
                            onValueChange = {
                                if (isHighlighter) highlightAlpha = it else penAlpha = it
                            },
                            valueRange = if (isHighlighter) 0.15f..0.65f else 0.2f..1f,
                            modifier = Modifier.width(110.dp).testTag("omr_pdf_fs_alpha_slider")
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                        .onSizeChanged { pageViewportSize = it }
                        .graphicsLayer {
                            scaleX = pageScale
                            scaleY = pageScale
                            translationX = pageOffset.x
                            translationY = pageOffset.y
                        }
                        .then(
                            if (tool == "none") {
                                Modifier.pointerInput(sheet.id) {
                                    detectTransformGestures { _, panChange, zoomChange, _ ->
                                        val newScale = (pageScale * zoomChange).coerceIn(1f, 4f)
                                        pageScale = newScale
                                        pageOffset = if (newScale <= 1.01f) {
                                            Offset.Zero
                                        } else {
                                            clampPageOffset(pageOffset + panChange, newScale)
                                        }
                                        if (kotlin.math.abs(newScale - zoomLevel) > 0.05f) {
                                            onZoomChange(newScale)
                                        }
                                    }
                                }
                            } else Modifier
                        )
                ) {
                    PdfPageWithInk(
                        sheet = sheet,
                        file = pdfFile,
                        page = page,
                        pageStrokes = OmrPdfPractice.strokesForPage(strokes, page),
                        allStrokes = strokes,
                        tool = tool,
                        penColor = penColor,
                        penAlpha = penAlpha,
                        highlightColor = highlightColor,
                        highlightAlpha = highlightAlpha,
                        onStrokesChange = { commitStrokes(it) },
                        onReplacePdf = { replaceLauncher.launch(arrayOf("application/pdf")) },
                        replacing = replacing,
                        onRemovePdf = {
                            fullscreenPage = false
                            onRemovePdf()
                        },
                        renderScale = kotlin.math.ceil(pageScale).toInt().coerceIn(1, 4).toFloat(),
                        modifier = Modifier.fillMaxSize()
                            .testTag("omr_pdf_fullscreen_page")
                    )
                }
                Text(
                    text = "અહીંની પેન/હાઇલાઇટ નોંધો શીટમાં સેવ થાય છે • બબલ્સ બહારના વ્યૂમાં ભરો",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = ext.cardElevated,
            title = { Text("આ પાનાની નોંધો ભૂંસો?") },
            text = { Text("પાનું ${page + 1} પરની બધી પેન/હાઇલાઇટ નોંધો કાઢી નાખીશું. બીજા પાનાંની નોંધો રહેશે.") },
            confirmButton = {
                Button(onClick = {
                    showClearConfirm = false
                    commitStrokes(strokes.filterNot { it.page == page })
                }) { Text("ભૂંસો") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("રદ કરો") }
            }
        )
    }
}

/** Renders one PDF page bitmap and overlays the pen/highlighter ink layer. */
@Composable
private fun PdfPageWithInk(
    sheet: OmrSheetEntity,
    file: File,
    page: Int,
    pageStrokes: List<PdfInkStroke>,
    allStrokes: List<PdfInkStroke>,
    tool: String,
    penColor: String,
    penAlpha: Float,
    highlightColor: String,
    highlightAlpha: Float,
    onStrokesChange: (List<PdfInkStroke>) -> Unit,
    onReplacePdf: () -> Unit,
    replacing: Boolean,
    onRemovePdf: () -> Unit,
    // Crispness multiplier for the rendered bitmap when the reader is zoomed
    // (integer steps, so pinch gestures don't re-render every frame).
    renderScale: Float = 1f,
    // Reports the rendered bitmap's aspect ratio (the continuous-scroll
    // layout sizes page slots from it before/after the bitmap arrives).
    onBitmapAspect: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ext = LocalUpscColors.current
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    // Page the current bitmap belongs to (guards against showing the previous
    // page's bitmap while the new page renders in paged mode).
    var bitmapPage by remember { mutableIntStateOf(-1) }
    var renderFailed by remember { mutableStateOf(false) }
    var retryTick by remember { mutableIntStateOf(0) }
    var containerWidthPx by remember { mutableIntStateOf(0) }
    var livePoints by remember(page) { mutableStateOf<List<Float>>(emptyList()) }

    LaunchedEffect(bitmap) {
        bitmap?.let { onBitmapAspect(it.width.toFloat() / it.height.coerceAtLeast(1)) }
    }

    LaunchedEffect(sheet.pdfFilePath, page, containerWidthPx, renderScale, retryTick) {
        if (containerWidthPx <= 0) return@LaunchedEffect
        // Quantize the target width so small resizes (split drags, panel
        // show/hide changing the page width) don't re-render constantly.
        val rawTargetPx = (containerWidthPx * renderScale.coerceIn(1f, 4f)).roundToInt()
        val targetWidthPx = (rawTargetPx / 200 + 1) * 200
        // Keep the existing bitmap when it is already sharp enough for the
        // requested width — panel toggles and split drags otherwise made
        // every visible page visibly "reload". And never blank the page while
        // a sharper bitmap renders: the old one stays until the swap.
        val existing = bitmap
        if (existing != null && !renderFailed && bitmapPage == page &&
            existing.width >= targetWidthPx * 3 / 4
        ) {
            return@LaunchedEffect
        }
        renderFailed = false
        val bmp = OmrPdfPractice.renderPage(context, file, page, targetWidthPx)
        if (bmp != null) {
            bitmap = bmp
            bitmapPage = page
        } else if (bitmapPage != page) {
            renderFailed = true
        }
    }
    val currentBitmap = bitmap
    DisposableEffect(currentBitmap) {
        val bmp = currentBitmap
        onDispose {
            if (bmp != null && !bmp.isRecycled) bmp.recycle()
        }
    }

    Box(
        modifier = modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
            .background(Color.White)
            .onSizeChanged { containerWidthPx = it.width }
            .testTag("omr_pdf_page_box"),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap?.takeIf { bitmapPage == page }
        if (bmp != null) {
            val safeBmp: Bitmap = bmp
            val imageBitmap = remember(safeBmp) { safeBmp.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = "PDF પાનું ${page + 1}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
            val inkActive = tool == "pen" || tool == "highlighter" || tool == "eraser"
            // Latest strokes/colors for the gesture detector, read via
            // rememberUpdatedState. They must NOT be pointerInput keys: every
            // new list instance (commit/autosave landing) restarted the
            // detector and cancelled the stroke being drawn.
            val currentPageStrokes by rememberUpdatedState(pageStrokes)
            val currentAllStrokes by rememberUpdatedState(allStrokes)
            val currentPenColor by rememberUpdatedState(penColor)
            val currentPenAlpha by rememberUpdatedState(penAlpha)
            val currentHighlightColor by rememberUpdatedState(highlightColor)
            val currentHighlightAlpha by rememberUpdatedState(highlightAlpha)
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (inkActive) {
                            Modifier.pointerInput(tool, page, safeBmp.width, safeBmp.height) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    val rect = displayedImageRect(
                                        size.width.toFloat(), size.height.toFloat(), safeBmp.width, safeBmp.height
                                    )
                                    if (rect.width <= 0f || rect.height <= 0f) return@awaitEachGesture
                                    fun normalize(p: Offset): List<Float> = listOf(
                                        ((p.x - rect.left) / rect.width).coerceIn(0f, 1f),
                                        ((p.y - rect.top) / rect.height).coerceIn(0f, 1f)
                                    )
                                    val dragPx = mutableListOf(down.position)
                                    var dragged = false
                                    var lastPos = down.position
                                    val isEraser = tool == "eraser"
                                    val isHighlighter = tool == "highlighter"
                                    if (!isEraser) {
                                        livePoints = normalize(down.position)
                                    }
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                                        ch.consume()
                                        lastPos = ch.position
                                        dragPx.add(ch.position)
                                        if (!ch.pressed) break
                                        if ((ch.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                            dragged = true
                                        }
                                        if (!isEraser) {
                                            livePoints = livePoints + normalize(ch.position)
                                        }
                                    }
                                    if (isEraser) {
                                        val threshold = 20.dp.toPx()
                                        val hits = currentPageStrokes.filter { strokeHitByDrag(it, rect, dragPx, threshold) }
                                        if (hits.isNotEmpty()) {
                                            onStrokesChange(currentAllStrokes.filterNot { it in hits })
                                        }
                                    } else {
                                        val committed = if (livePoints.size >= 2) livePoints else normalize(lastPos)
                                        val stroke = PdfInkStroke(
                                            page = page,
                                            color = if (isHighlighter) currentHighlightColor else currentPenColor,
                                            alpha = if (isHighlighter) currentHighlightAlpha else currentPenAlpha,
                                            widthDp = if (isHighlighter) OmrPdfPractice.HIGHLIGHTER_WIDTH_DP else OmrPdfPractice.PEN_WIDTH_DP,
                                            highlighter = isHighlighter,
                                            points = committed
                                        )
                                        livePoints = emptyList()
                                        onStrokesChange(currentAllStrokes + stroke)
                                    }
                                }
                            }
                        } else Modifier
                    )
                    .testTag("omr_pdf_ink_canvas")
            ) {
                val rect = displayedImageRect(size.width, size.height, safeBmp.width, safeBmp.height)
                if (rect.width > 0f && rect.height > 0f) {
                    pageStrokes.forEach { drawInkStroke(it, rect) }
                    if (livePoints.size >= 2) {
                        val isHighlighter = tool == "highlighter"
                        drawInkStroke(
                            PdfInkStroke(
                                page = page,
                                color = if (isHighlighter) highlightColor else penColor,
                                alpha = if (isHighlighter) highlightAlpha else penAlpha,
                                widthDp = if (isHighlighter) OmrPdfPractice.HIGHLIGHTER_WIDTH_DP else OmrPdfPractice.PEN_WIDTH_DP,
                                highlighter = isHighlighter,
                                points = livePoints
                            ),
                            rect
                        )
                    }
                }
            }
        } else if (renderFailed) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("PDF પાનું ખોલી શકાયું નહીં", style = MaterialTheme.typography.titleMedium, color = ext.coral)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "આ PDF બગડેલ અથવા એનક્રિપ્ટેડ હોઈ શકે છે. ફરી પ્રયાસ કરો અથવા બીજી PDF પસંદ કરો.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { retryTick++ }, modifier = Modifier.testTag("omr_pdf_retry_btn")) { Text("🔁 ફરી પ્રયાસ") }
                    Button(onClick = onReplacePdf, enabled = !replacing, modifier = Modifier.testTag("omr_pdf_replace_btn")) {
                        Text(if (replacing) "લોડ થાય છે…" else "📄 બીજી PDF")
                    }
                    TextButton(onClick = onRemovePdf) { Text("PDF હટાવો", color = ext.coral) }
                }
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(8.dp))
                Text("પાનું લોડ થાય છે…", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
            }
        }
    }
}

/**
 * Pinch-zoom + free two-axis pan for the continuous-scroll reader (hand
 * tool). Single-finger drags are left unconsumed so the surrounding
 * LazyColumn scrolls between pages; once a second finger lands, this
 * detector takes over the gesture (zoom/pan both axes) and consumes the
 * rest of it. When already zoomed in, a single-finger drag pans the page
 * in both axes — and once the pan reaches the page edge, the drag is left
 * unconsumed again so the list scrolls on to the next/previous page.
 */
private suspend fun PointerInputScope.detectContinuousPinchZoom(
    getScale: () -> Float,
    getOffset: () -> Offset,
    clampOffset: (Offset, Float) -> Offset,
    onTransform: (Float, Offset) -> Unit
) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var pinchActive = false
        var lastCentroid = Offset.Zero
        var lastDistance = -1f
        var lastSinglePos = Offset.Zero
        var singleSeen = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) break
            if (pressed.size >= 2) {
                val centroid = pressed.fastCentroid()
                val distance = pressed.fastDistance()
                if (!pinchActive) {
                    pinchActive = true
                    lastCentroid = centroid
                    lastDistance = distance
                } else {
                    val zoomChange = if (lastDistance > 0f) {
                        (distance / lastDistance).coerceIn(0.9f, 1.1f)
                    } else {
                        1f
                    }
                    val newScale = (getScale() * zoomChange).coerceIn(1f, 4f)
                    val newOffset = if (newScale <= 1.01f) {
                        Offset.Zero
                    } else {
                        clampOffset(getOffset() + (centroid - lastCentroid), newScale)
                    }
                    onTransform(newScale, newOffset)
                    lastCentroid = centroid
                    lastDistance = distance
                }
                pressed.forEach { it.consume() }
            } else {
                val change = pressed.first()
                if (pinchActive) {
                    // Second finger lifted — swallow the tail of the gesture
                    // so the list doesn't jump-scroll with the remaining finger.
                    change.consume()
                } else if (getScale() > 1.01f) {
                    // Zoomed in: pan freely in BOTH axes so every part of the
                    // enlarged page can be reached. At the pan edge, leave
                    // the drag unconsumed — the list scrolls to the
                    // next/previous page instead.
                    if (singleSeen) {
                        val delta = change.position - lastSinglePos
                        val current = getOffset()
                        val clamped = clampOffset(current + delta, getScale())
                        if (clamped != current) {
                            onTransform(getScale(), clamped)
                            change.consume()
                        }
                    } else {
                        change.consume()
                    }
                }
                // else: leave unconsumed — the list scrolls to the next page.
                lastSinglePos = change.position
                singleSeen = true
            }
            if (event.changes.none { it.pressed }) break
        }
    }
}

private fun List<PointerInputChange>.fastCentroid(): Offset {
    var x = 0f
    var y = 0f
    forEach {
        x += it.position.x
        y += it.position.y
    }
    val n = size.coerceAtLeast(1)
    return Offset(x / n, y / n)
}

private fun List<PointerInputChange>.fastDistance(): Float {
    if (size < 2) return -1f
    val dx = this[0].position.x - this[1].position.x
    val dy = this[0].position.y - this[1].position.y
    return kotlin.math.sqrt(dx * dx + dy * dy)
}

/** Compact, always-visible bubble grid shown under the PDF page. */
@Composable
private fun OmrPdfBubblePanel(
    sheet: OmrSheetEntity,
    responses: Map<Int, String>,
    answerKey: Map<Int, String>,
    flagged: Set<Int>,
    reviewMode: Boolean,
    bubblesExpanded: Boolean,
    onToggleBubbles: () -> Unit,
    onSelectOption: (Int, String) -> Unit,
    onToggleFlag: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalUpscColors.current
    val options = remember(sheet.includeOptionE) { OmrCodecAndScorer.optionLabels(sheet.includeOptionE) }
    val allQNos = remember(sheet.startQuestionNumber, sheet.questionCount) {
        (sheet.startQuestionNumber until (sheet.startQuestionNumber + sheet.questionCount)).toList()
    }
    val filledCount = allQNos.count { !responses[it].isNullOrBlank() }

    // Live analysis in review — recomputes as the key/responses change
    // (the REVIEW autosave persists it; this strip displays it).
    val analysis = if (reviewMode) OmrCodecAndScorer.evaluate(sheet, responses, answerKey) else null

    DarkCard(elevated = true, modifier = modifier) {
        Column(modifier = if (bubblesExpanded) Modifier.height(132.dp) else Modifier) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (reviewMode) "તમારા જવાબોની ઝલક (🟩 સાચું • 🟥 ખોટું)" else "ઝડપી બબલ્સ — PDF વાંચીને અહીં ભરો ✎",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ext.cyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                if (analysis != null) {
                    Text(
                        text = if (answerKey.isEmpty()) {
                            "Key બાકી — યાદીમાં ટિક કરો"
                        } else {
                            "ગુણ: ${"%.2f".format(analysis.marksObtained)}/${"%.1f".format(analysis.maxMarks)} • ✓${analysis.correctCount} ✗${analysis.incorrectCount} • ખાલી ${analysis.unattemptedCount}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (answerKey.isEmpty()) ext.gold else ext.emerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("omr_pdf_review_analysis_text")
                    )
                } else {
                    Text(
                        text = "ભરેલા: $filledCount/${allQNos.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted,
                        modifier = Modifier.testTag("omr_pdf_filled_label")
                    )
                }
                TextButton(
                    onClick = onToggleBubbles,
                    modifier = Modifier.testTag("omr_pdf_bubbles_toggle_btn")
                ) {
                    Text(if (bubblesExpanded) "▾ છુપાવો" else "▸ બબલ્સ", style = MaterialTheme.typography.labelSmall)
                }
            }
            if (bubblesExpanded) {
            Spacer(Modifier.height(6.dp))
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 146.dp),
                modifier = Modifier.fillMaxSize().testTag("omr_pdf_bubble_grid"),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(allQNos, key = { it }) { qNo ->
                    val userOption = responses[qNo].orEmpty()
                    val officialKey = if (reviewMode) answerKey[qNo].orEmpty() else ""
                    Column(modifier = Modifier.padding(vertical = 2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = String.format(Locale.US, "%03d", qNo),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (userOption.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "⚑",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (qNo in flagged) ext.gold else ext.textMuted,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(enabled = !reviewMode) { onToggleFlag(qNo) }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                    .testTag("omr_pdf_flag_$qNo")
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            options.forEach { opt ->
                                val isUser = userOption.equals(opt, ignoreCase = true)
                                val isKey = reviewMode && officialKey.equals(opt, ignoreCase = true)
                                val isCancelled = reviewMode && officialKey == "*"
                                val fill: Color?
                                val border: Color?
                                val textColor: Color
                                when {
                                    isKey -> { fill = ext.emerald; border = ext.emerald; textColor = Color.Black }
                                    isCancelled && isUser -> { fill = ext.gold; border = ext.gold; textColor = Color.Black }
                                    isUser && reviewMode && officialKey.isNotBlank() -> { fill = ext.coral; border = ext.coral; textColor = Color.Black }
                                    isUser -> { fill = MaterialTheme.colorScheme.primary; border = MaterialTheme.colorScheme.primary; textColor = MaterialTheme.colorScheme.onPrimary }
                                    else -> { fill = null; border = null; textColor = MaterialTheme.colorScheme.onSurface }
                                }
                                val eSkipBorder = if (!reviewMode && opt == "E" && sheet.treatEAsUnattempted && !isUser) ext.cyan else null
                                PdfMiniBubble(
                                    label = opt,
                                    fill = fill,
                                    border = border ?: eSkipBorder,
                                    textColor = if (eSkipBorder != null && fill == null) ext.cyan else textColor,
                                    onClick = if (reviewMode) null else { { onSelectOption(qNo, opt) } },
                                    modifier = Modifier.testTag("omr_pdf_bubble_${qNo}_$opt")
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun PdfMiniBubble(
    label: String,
    fill: Color?,
    border: Color?,
    textColor: Color,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val ext = LocalUpscColors.current
    Box(
        modifier = modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(fill ?: ext.cardElevated)
            .border(1.5.dp, border ?: ext.cardBorder, CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1
        )
    }
}

@Composable
private fun PdfColorSwatch(
    colorHex: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val parsed = remember(colorHex) {
        runCatching { Color(android.graphics.Color.parseColor(colorHex)) }.getOrDefault(Color.Gray)
    }
    Box(
        modifier = modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(parsed)
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else Color(0x55000000),
                shape = CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                Icons.Default.Check,
                contentDescription = "પસંદ કરેલ રંગ",
                tint = if (parsed.luminance() > 0.55f) Color.Black else Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/** Rect actually occupied by a bitmap drawn with ContentScale.Fit in a box. */
private fun displayedImageRect(boxW: Float, boxH: Float, bmpW: Int, bmpH: Int): Rect {
    if (boxW <= 0f || boxH <= 0f || bmpW <= 0 || bmpH <= 0) return Rect.Zero
    val scale = min(boxW / bmpW, boxH / bmpH)
    val dw = bmpW * scale
    val dh = bmpH * scale
    val ox = (boxW - dw) / 2f
    val oy = (boxH - dh) / 2f
    return Rect(ox, oy, ox + dw, oy + dh)
}

private fun DrawScope.drawInkStroke(stroke: PdfInkStroke, rect: Rect) {
    if (stroke.points.size < 2 || rect.width <= 0f) return
    val color = runCatching { Color(android.graphics.Color.parseColor(stroke.color)) }
        .getOrDefault(Color.Red)
        .copy(alpha = stroke.alpha.coerceIn(0.08f, 1f))
    val widthPx = stroke.widthDp.dp.toPx()
    if (stroke.points.size == 2) {
        drawCircle(
            color = color,
            center = Offset(rect.left + stroke.points[0] * rect.width, rect.top + stroke.points[1] * rect.height),
            radius = widthPx / 2f
        )
        return
    }
    val path = Path()
    path.moveTo(rect.left + stroke.points[0] * rect.width, rect.top + stroke.points[1] * rect.height)
    var i = 2
    while (i + 1 < stroke.points.size) {
        path.lineTo(rect.left + stroke.points[i] * rect.width, rect.top + stroke.points[i + 1] * rect.height)
        i += 2
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

/** True when any part of [stroke] comes within [threshold] px of the drag path. */
private fun strokeHitByDrag(
    stroke: PdfInkStroke,
    rect: Rect,
    dragPx: List<Offset>,
    threshold: Float
): Boolean {
    if (stroke.points.size < 2 || dragPx.isEmpty()) return false
    val pts = mutableListOf<Offset>()
    var i = 0
    while (i + 1 < stroke.points.size) {
        pts.add(Offset(rect.left + stroke.points[i] * rect.width, rect.top + stroke.points[i + 1] * rect.height))
        i += 2
    }
    if (pts.size == 1) {
        return dragPx.any { (pts[0] - it).getDistance() <= threshold }
    }
    // Stroke vertices close to drag vertices or drag segments.
    for (p in pts) {
        for (d in dragPx) {
            if ((p - d).getDistance() <= threshold) return true
        }
    }
    for (s in 0 until pts.size - 1) {
        for (d in 0 until dragPx.size - 1) {
            if (pointSegmentDistance(pts[s], dragPx[d], dragPx[d + 1]) <= threshold) return true
            if (pointSegmentDistance(dragPx[d], pts[s], pts[s + 1]) <= threshold) return true
        }
    }
    return false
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
