package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.mindmap.MindMapEdge
import com.example.ui.mindmap.MindMapLevel
import com.example.ui.mindmap.MindMapNode
import com.example.ui.mindmap.PositionedNode
import com.example.ui.mindmap.bezierPoint
import com.example.ui.mindmap.computeRadialLayout
import com.example.ui.mindmap.edgeControlPoint
import com.example.ui.mindmap.project3d
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.HomeSyllabusUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.hypot
import kotlin.math.min

private data class MindMapDestination(
    val id: String,
    val label: String,
    val glyph: String,
    val routeKey: String,
    val color: String
)

// Hub 1 — અભ્યાસ કેન્દ્ર (every study module in the app)
private val studyHubDestinations = listOf(
    MindMapDestination("pyq", "PYQ બેંક", "PYQ", "pyq_hub", "#22D3EE"),
    MindMapDestination("mains", "મેઇન્સ", "MA", "mains", "#FF7AE0"),
    MindMapDestination("mains_pyq", "મેઇન્સ PYQ", "MP", "mains_pyq", "#FF9AE8"),
    MindMapDestination("mock", "મોક ટેસ્ટ", "MK", "mains_mock_test", "#FFD166"),
    MindMapDestination("mains_eval", "AI મૂલ્યાંકન", "AI", "mains_ai_evaluator", "#38E1FF"),
    MindMapDestination("revisions", "રિવિઝન", "RV", "revisions", "#2DD4A7"),
    MindMapDestination("planner", "પ્લાનર", "PL", "planner", "#FFD166"),
    MindMapDestination("study_plan", "સ્ટડી પ્લાન", "SP", "study_plan", "#818CF8"),
    MindMapDestination("flash", "ફ્લેશકાર્ડ", "FC", "flashcards", "#FF6B8A"),
    MindMapDestination("micro", "માઇક્રોથીમ", "MC", "microthemes", "#2DD4A7"),
    MindMapDestination("mcq", "MCQ ટેસ્ટ", "MQ", "mcq_test", "#22D3EE"),
    MindMapDestination("omr", "OMR શીટ", "OM", "omr_sheet", "#FFD166"),
    MindMapDestination("linked", "લિંક્ડ PYQ", "LP", "linked_pyq", "#B58AFF"),
    MindMapDestination("practice", "પ્રેક્ટિસ", "PR", "pyq_practice", "#38E1FF"),
    MindMapDestination("pyq_import", "ઇમ્પોર્ટ", "IM", "pyq_import", "#FF7AE0")
)

// Hub 2 — સાધન કેન્દ્ર (tools, library, settings & analysis)
private val toolHubDestinations = listOf(
    MindMapDestination("notes", "સ્માર્ટ નોટ્સ", "NT", "smart_notes", "#818CF8"),
    MindMapDestination("translator", "ટ્રાન્સલેટર", "TR", "doc_translator", "#B58AFF"),
    MindMapDestination("library", "લાઇબ્રેરી", "LB", "library", "#22D3EE"),
    MindMapDestination("ca", "કરંટ અફેર્સ", "CA", "current_affairs", "#FFD166"),
    MindMapDestination("analytics", "પ્રગતિ", "AN", "analytics", "#38E1FF"),
    MindMapDestination("mains_history", "AI ઇતિહાસ", "AH", "mains_ai_history", "#FF7AE0"),
    MindMapDestination("catalog", "મેનેજર", "CM", "catalog_manager", "#2DD4A7"),
    MindMapDestination("settings", "સેટિંગ્સ", "ST", "settings", "#B58AFF")
)

private fun parseColor(hex: String, fallback: Color): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(fallback)

/**
 * Live 3D Mind-Map hub: Exam → Subjects → Microthemes + module destinations.
 * Drag to orbit, pinch to zoom, tap nodes to expand/navigate; animated neural
 * pulses travel along the links and the map auto-rotates on demand.
 */
@Composable
fun MindMapScreen(
    homeState: HomeSyllabusUiState,
    onBack: () -> Unit,
    onNavigateRoute: (String) -> Unit,
    onOpenSubject: (Long) -> Unit,
    onOpenMicrotheme: (Long) -> Unit
) {
    val ext = LocalUpscColors.current
    val density = LocalDensity.current
    val unitPx = remember(density) { with(density) { 1.dp.toPx() } }
    val textMeasurer = rememberTextMeasurer()

    // Multi-expand: several subjects can be open at once (capped at build time).
    var selectedSubjectIds by remember { mutableStateOf(setOf<Long>()) }
    var orbitX by remember { mutableFloatStateOf(-0.35f) }
    var orbitY by remember { mutableFloatStateOf(-0.55f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var autoRotate by remember { mutableStateOf(false) }
    // Screen-space pan (single-finger drag by default; toggle to orbit instead).
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var orbitDrag by remember { mutableStateOf(false) }
    // ------------------------------------------------------------ node model
    val nodes = remember(homeState.subjects, homeState.microthemes, homeState.exams, homeState.topics, selectedSubjectIds) {
        buildList {
            val examName = homeState.exams.firstOrNull()?.name ?: "UPSC CSE"
            add(
                MindMapNode(
                    id = "exam",
                    label = examName,
                    level = MindMapLevel.EXAM,
                    parentId = null,
                    colorHex = "#22D3EE"
                )
            )
            // Two hubs in ring 1: every app item hangs under one of them.
            add(
                MindMapNode(
                    id = "hub_study",
                    label = "અભ્યાસ કેન્દ્ર",
                    level = MindMapLevel.DESTINATION,
                    parentId = "exam",
                    colorHex = "#7C6CFF"
                )
            )
            add(
                MindMapNode(
                    id = "hub_tools",
                    label = "સાધન કેન્દ્ર",
                    level = MindMapLevel.DESTINATION,
                    parentId = "exam",
                    colorHex = "#22D3EE"
                )
            )
            // Multi-expand: at most 4 subjects × 6 microthemes at a time.
            var expandedCount = 0
            homeState.subjects.forEach { subject ->
                val topicCount = homeState.topics.count { it.subjectId == subject.id }
                add(
                    MindMapNode(
                        id = "sub_${subject.id}",
                        label = subject.gujaratiName.ifBlank { subject.name },
                        level = MindMapLevel.SUBJECT,
                        parentId = "exam",
                        subjectId = subject.id,
                        colorHex = subject.colorHex.ifBlank { "#7C6CFF" },
                        count = topicCount
                    )
                )
                val expandThis = subject.id in selectedSubjectIds && expandedCount < 4
                if (expandThis) {
                    expandedCount++
                    homeState.microthemes
                        .filter { it.subjectId == subject.id }
                        .sortedBy { it.srNo }
                        .take(6)
                        .forEach { mt ->
                            add(
                                MindMapNode(
                                    id = "mt_${mt.id}",
                                    label = mt.name,
                                    level = MindMapLevel.MICROTHEME,
                                    parentId = "sub_${subject.id}",
                                    subjectId = subject.id,
                                    microthemeId = mt.id,
                                    colorHex = subject.colorHex.ifBlank { "#2DD4A7" },
                                    count = mt.historicalQuestionCount
                                )
                            )
                        }
                }
            }
            studyHubDestinations.forEach { d ->
                add(
                    MindMapNode(
                        id = "dst_${d.id}",
                        label = d.label,
                        level = MindMapLevel.DESTINATION,
                        parentId = "hub_study",
                        routeKey = d.routeKey,
                        colorHex = d.color
                    )
                )
            }
            toolHubDestinations.forEach { d ->
                add(
                    MindMapNode(
                        id = "dst_${d.id}",
                        label = d.label,
                        level = MindMapLevel.DESTINATION,
                        parentId = "hub_tools",
                        routeKey = d.routeKey,
                        colorHex = d.color
                    )
                )
            }
        }
    }

    val layout = remember(nodes) { computeRadialLayout(nodes, ringGap = 230f) }

    // Travelling pulse phase (0..1) — "live" flow along every link.
    val pulse = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        while (isActive) {
            pulse.snapTo(0f)
            pulse.animateTo(
                targetValue = 1f,
                animationSpec = androidx.compose.animation.core.tween(
                    durationMillis = 1600,
                    easing = androidx.compose.animation.core.LinearEasing
                )
            )
        }
    }

    // Auto-rotate orbit.
    LaunchedEffect(autoRotate) {
        while (isActive && autoRotate) {
            orbitX += 0.007f
            delay(16)
        }
    }

    // Screen-space cache for hit testing (plain map — no recomposition).
    val hitCache = remember { mutableMapOf<String, Triple<Float, Float, Float>>() }

    val selectedSubject = homeState.subjects.firstOrNull { it.id in selectedSubjectIds }
    val expandedSubjectCount = homeState.subjects.count { it.id in selectedSubjectIds }
    val selectedMicrothemeCount = selectedSubject?.let { sel ->
        homeState.microthemes.count { it.subjectId == sel.id }
    } ?: 0

    // Colors used inside the draw loop (draw scope is not a composable context).
    val onBackgroundColor = MaterialTheme.colorScheme.onBackground
    val surfaceColor = MaterialTheme.colorScheme.surface

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        zoom = (zoom * gestureZoom).coerceIn(0.25f, 4f)
                        if (orbitDrag) {
                            orbitX += pan.x * 0.004f
                            orbitY = (orbitY - pan.y * 0.003f).coerceIn(-1.2f, 0.4f)
                        } else {
                            panX = (panX + pan.x).coerceIn(-1600f, 1600f)
                            panY = (panY + pan.y).coerceIn(-1600f, 1600f)
                        }
                    }
                }
                .pointerInput(layout.nodes) {
                    detectTapGestures(
                        onDoubleTap = {
                            val next = zoom * 1.35f
                            zoom = if (next > 4f) 0.25f else next.coerceIn(0.25f, 4f)
                        }
                    ) { offset ->
                        val hit = hitCache.entries.minByOrNull { (_, triple) ->
                            hypot(triple.first - offset.x, triple.second - offset.y) - triple.third
                        } ?: return@detectTapGestures
                        val (hx, hy, hr) = hit.value
                        if (hypot(hx - offset.x, hy - offset.y) > hr + 24f) return@detectTapGestures
                        val node = layout.nodes.firstOrNull { it.node.id == hit.key }?.node
                            ?: return@detectTapGestures
                        when (node.level) {
                            MindMapLevel.EXAM -> {
                                selectedSubjectIds = emptySet()
                                orbitX = -0.35f
                                orbitY = -0.55f
                                zoom = 1f
                                panX = 0f
                                panY = 0f
                            }
                            MindMapLevel.SUBJECT -> {
                                val sid = node.subjectId ?: return@detectTapGestures
                                selectedSubjectIds =
                                    if (sid in selectedSubjectIds) selectedSubjectIds - sid
                                    else if (selectedSubjectIds.size >= 4) selectedSubjectIds
                                    else selectedSubjectIds + sid
                            }
                            MindMapLevel.MICROTHEME -> node.microthemeId?.let(onOpenMicrotheme)
                            MindMapLevel.DESTINATION -> node.routeKey?.let(onNavigateRoute)
                        }
                    }
                }
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            // Pan offset: everything in the map (grid, edges, nodes) follows it.
            val ox = cx + panX
            val oy = cy + panY
            val effectiveZoom = zoom

            // ---- background depth glow
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ext.primaryPurple.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = size.minDimension * 0.65f
                )
            )

            // ---- holographic ground grid (perspective plane)
            val gridColor = ext.cyan.copy(alpha = 0.07f)
            val gridRange = 600f
            val gridStep = 150f
            var g = -gridRange
            while (g <= gridRange) {
                val a = project3d(g, -gridRange, orbitX, orbitY, effectiveZoom * unitPx)
                val b = project3d(g, gridRange, orbitX, orbitY, effectiveZoom * unitPx)
                val a2 = project3d(-gridRange, g, orbitX, orbitY, effectiveZoom * unitPx)
                val b2 = project3d(gridRange, g, orbitX, orbitY, effectiveZoom * unitPx)
                drawLine(
                    color = gridColor,
                    start = Offset(ox + a.first, oy + a.second),
                    end = Offset(ox + b.first, oy + b.second),
                    strokeWidth = 1f
                )
                drawLine(
                    color = gridColor,
                    start = Offset(ox + a2.first, oy + a2.second),
                    end = Offset(ox + b2.first, oy + b2.second),
                    strokeWidth = 1f
                )
                g += gridStep
            }

            // ---- project every node once
            data class ScreenNode(val p: PositionedNode, val sx: Float, val sy: Float, val scale: Float)

            val screenNodes = layout.nodes.map { p ->
                val proj = project3d(p.x, p.y, orbitX, orbitY, effectiveZoom * unitPx)
                ScreenNode(p, ox + proj.first, oy + proj.second, proj.third)
            }
            val byId = screenNodes.associateBy { it.p.node.id }

            // ---- edges (far → near) with travelling pulses
            val orderedEdges = layout.edges.sortedBy { edge ->
                minOf(
                    byId[edge.fromId]?.p?.depth ?: 0f,
                    byId[edge.toId]?.p?.depth ?: 0f
                )
            }

            orderedEdges.forEachIndexed { index, edge ->
                val from = byId[edge.fromId] ?: return@forEachIndexed
                val to = byId[edge.toId] ?: return@forEachIndexed
                val (ax, ay) = from.sx to from.sy
                val (bx, by) = to.sx to to.sy
                val (ccx, ccy) = edgeControlPoint(ax, ay, bx, by, bulge = 0.18f)
                val path = Path().apply {
                    moveTo(ax, ay)
                    quadraticBezierTo(ccx, ccy, bx, by)
                }
                val depthAlpha = 0.22f + 0.30f * min(from.p.depth, to.p.depth)
                drawPath(
                    path = path,
                    color = ext.cyan.copy(alpha = depthAlpha),
                    style = Stroke(width = (1.6f + 1.4f * min(from.p.depth, to.p.depth)) * effectiveZoom)
                )

                // live pulse dot travelling along the link
                val t = ((pulse.value + index * 0.11f) % 1f)
                val (px, py) = bezierPoint(ax, ay, ccx, ccy, bx, by, t)
                val pulseAlpha = (0.9f * (1f - kotlin.math.abs(t - 0.5f) * 0.6f)).coerceIn(0.25f, 0.95f)
                drawCircle(
                    color = ext.gold.copy(alpha = pulseAlpha),
                    radius = 3.4f * effectiveZoom,
                    center = Offset(px, py)
                )
                drawCircle(
                    color = Color.White.copy(alpha = pulseAlpha * 0.7f),
                    radius = 1.4f * effectiveZoom,
                    center = Offset(px, py)
                )
            }

            // ---- nodes: far first, root last (depth = 1 nearest)
            hitCache.clear()
            screenNodes.sortedBy { it.p.depth }.forEach { sn ->
                val node = sn.p.node
                val isHub = node.id.startsWith("hub")
                val baseR = when {
                    node.level == MindMapLevel.EXAM -> 46f
                    node.level == MindMapLevel.SUBJECT -> 30f
                    isHub -> 30f
                    node.level == MindMapLevel.DESTINATION -> 17f
                    else -> 15f
                }
                val r = baseR * effectiveZoom * sn.scale
                val color = parseColor(node.colorHex, ext.primaryPurple)
                val isSelected = node.subjectId != null && node.subjectId in selectedSubjectIds

                // depth shadow (3D lift)
                drawCircle(
                    color = Color.Black.copy(alpha = 0.35f * sn.p.depth),
                    radius = r * 1.05f,
                    center = Offset(sn.sx + 3f * effectiveZoom, sn.sy + 4f * effectiveZoom)
                )
                // glow halo
                if (node.level == MindMapLevel.EXAM || isSelected || node.level == MindMapLevel.MICROTHEME || isHub) {
                    val halo = r + (7f + 3f * kotlin.math.sin(pulse.value * 6.283f)) * effectiveZoom
                    drawCircle(
                        color = color.copy(alpha = if (isSelected) 0.45f else 0.22f),
                        radius = halo,
                        center = Offset(sn.sx, sn.sy)
                    )
                }
                // sphere body — radial gradient for a real 3D ball look
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.85f),
                            color,
                            color.copy(alpha = 0.65f).darken(0.25f)
                        ),
                        center = Offset(sn.sx - r * 0.35f, sn.sy - r * 0.4f),
                        radius = r * 1.6f
                    ),
                    radius = r,
                    center = Offset(sn.sx, sn.sy)
                )
                // rim light
                drawCircle(
                    color = Color.White.copy(alpha = 0.55f),
                    radius = r,
                    center = Offset(sn.sx, sn.sy),
                    style = Stroke(width = 1.4f * effectiveZoom)
                )
                // selected ring
                if (isSelected) {
                    drawCircle(
                        color = ext.gold,
                        radius = r + 5f * effectiveZoom,
                        center = Offset(sn.sx, sn.sy),
                        style = Stroke(width = 2.2f * effectiveZoom)
                    )
                }

                // glyph / count inside node
                val inner = when {
                    node.level == MindMapLevel.EXAM -> "🎯"
                    isHub -> "◆"
                    node.level == MindMapLevel.DESTINATION -> node.label.take(2)
                    node.count > 0 && node.level == MindMapLevel.SUBJECT -> "${node.count}"
                    else -> ""
                }
                if (inner.isNotEmpty()) {
                    val innerStyle = TextStyle(
                        color = if (node.level == MindMapLevel.EXAM) Color(0xFF04121A) else Color.White,
                        fontSize = if (node.level == MindMapLevel.SUBJECT && node.count > 0) {
                            (12f * effectiveZoom).sp
                        } else (13f * effectiveZoom).sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    val measured = textMeasurer.measure(AnnotatedString(inner), style = innerStyle)
                    drawText(
                        measured,
                        topLeft = Offset(sn.sx - measured.size.width / 2f, sn.sy - measured.size.height / 2f)
                    )
                }

                // label chip under the node
                val label = if (node.label.length > 16) node.label.take(15) + "…" else node.label
                val labelStyle = TextStyle(
                    color = onBackgroundColor,
                    fontSize = (10.5f * effectiveZoom.coerceIn(0.7f, 1.3f)).sp,
                    fontWeight = if (node.level == MindMapLevel.EXAM) FontWeight.Bold else FontWeight.Medium
                )
                val labelLayout = textMeasurer.measure(AnnotatedString(label), style = labelStyle)
                val lx = sn.sx - labelLayout.size.width / 2f
                val ly = sn.sy + r + 5f * effectiveZoom
                drawRoundRect(
                    color = surfaceColor.copy(alpha = 0.72f),
                    topLeft = Offset(lx - 5f, ly - 2f),
                    size = androidx.compose.ui.geometry.Size(
                        labelLayout.size.width + 10f,
                        labelLayout.size.height + 4f
                    ),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f)
                )
                drawText(labelLayout, topLeft = Offset(lx, ly))

                hitCache[node.id] = Triple(sn.sx, sn.sy, r)
            }
        }

        // ---------------------------------------------------------- top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "પાછળ")
            }
            Text(
                "3D માઇન્ડ મેપ",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (orbitDrag) ext.gold.copy(alpha = 0.20f) else ext.cardSurface,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (orbitDrag) ext.gold else ext.cardBorder
                    ),
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { orbitDrag = !orbitDrag }
                ) {
                    Text(
                        if (orbitDrag) "🔄 ફેરવો" else "🖐 ખસેડો",
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (orbitDrag) ext.gold else ext.textMuted
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (autoRotate) ext.cyan.copy(alpha = 0.22f) else ext.cardSurface,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (autoRotate) ext.cyan else ext.cardBorder
                    ),
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { autoRotate = !autoRotate }
                ) {
                    Text(
                        if (autoRotate) "⟳ ચાલુ" else "⟳ ઓટો",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (autoRotate) ext.cyan else ext.textMuted
                    )
                }
                IconButton(onClick = {
                    orbitX = -0.35f
                    orbitY = -0.55f
                    zoom = 1f
                    panX = 0f
                    panY = 0f
                    selectedSubjectIds = emptySet()
                }) {
                    Icon(Icons.Default.Refresh, contentDescription = "રીસેટ", tint = ext.textMuted)
                }
            }
        }

        // ------------------------------------------------- subject quick chips
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
        ) {
            if (selectedSubject != null) {
                Surface(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = ext.cardElevated,
                    border = androidx.compose.foundation.BorderStroke(1.dp, ext.cyan.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                selectedSubject.gujaratiName.ifBlank { selectedSubject.name },
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                buildString {
                                    append("$selectedMicrothemeCount માઇક્રોથીમ • ${homeState.topics.count { it.subjectId == selectedSubject.id }} ટોપિક")
                                    if (expandedSubjectCount > 1) append(" • $expandedSubjectCount વિષય ખુલ્લા")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = ext.cyan.copy(alpha = 0.20f),
                            modifier = Modifier.clip(RoundedCornerShape(50))
                                .clickable { onOpenSubject(selectedSubject.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.OpenInFull,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = ext.cyan
                                )
                                Text(
                                    "વિષય ખોલો",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ext.cyan
                                )
                            }
                        }
                    }
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(homeState.subjects, key = { it.id }) { subject ->
                    val active = subject.id in selectedSubjectIds
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (active) ext.cyan.copy(alpha = 0.18f) else ext.cardSurface
                            )
                            .border(
                                1.dp,
                                if (active) ext.cyan else ext.cardBorder,
                                RoundedCornerShape(50)
                            )
                            .clickable {
                                selectedSubjectIds =
                                    if (active) selectedSubjectIds - subject.id
                                    else if (selectedSubjectIds.size >= 4) selectedSubjectIds
                                    else selectedSubjectIds + subject.id
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            subject.gujaratiName.ifBlank { subject.name },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) ext.cyan else ext.textMuted,
                            maxLines = 1
                        )
                    }
                }
            }

            // -------- zoom slider (full zoom control) --------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ext.cardSurface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, ext.cardBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { zoom = (zoom / 1.35f).coerceIn(0.25f, 4f) }
                ) {
                    Text(
                        "−",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ext.cyan
                    )
                }
                androidx.compose.material3.Slider(
                    value = zoom,
                    onValueChange = { zoom = it.coerceIn(0.25f, 4f) },
                    valueRange = 0.25f..4f,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ext.cardSurface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, ext.cardBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { zoom = (zoom * 1.35f).coerceIn(0.25f, 4f) }
                ) {
                    Text(
                        "+",
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ext.cyan
                    )
                }
                Text(
                    "${(zoom * 100).toInt()}%",
                    modifier = Modifier.width(48.dp),
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = ext.textMuted
                )
            }
            Text(
                "ખસેડો → પેન • 🔄 → 3D ફેરવો • પિંચ/સ્લાઇડર → ઝૂમ (0.25–4x) • ડબલ-ટેપ → ઝૂમ • ટેપ → ખોલો (એકથી વધારે વિષય ખુલ્લા)",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
                color = ext.textMuted.copy(alpha = 0.8f)
            )
        }
    }
}

private fun Color.darken(factor: Float): Color =
    Color(red * (1f - factor), green * (1f - factor), blue * (1f - factor), alpha)
