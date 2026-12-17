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

private val mindMapDestinations = listOf(
    MindMapDestination("pyq", "PYQ બેંક", "PYQ", "pyq_hub", "#22D3EE"),
    MindMapDestination("mains", "મેઇન્સ", "MA", "mains", "#FF7AE0"),
    MindMapDestination("planner", "પ્લાનર", "PL", "planner", "#FFD166"),
    MindMapDestination("revisions", "રિવિઝન", "RV", "revisions", "#2DD4A7"),
    MindMapDestination("notes", "સ્માર્ટ નોટ્સ", "NT", "smart_notes", "#818CF8"),
    MindMapDestination("flash", "ફ્લેશકાર્ડ", "FC", "flashcards", "#FF6B8A"),
    MindMapDestination("analytics", "પ્રગતિ", "AN", "analytics", "#38E1FF"),
    MindMapDestination("translator", "ટ્રાન્સલેટર", "TR", "doc_translator", "#B58AFF"),
    MindMapDestination("library", "લાઇબ્રેરી", "LB", "library", "#22D3EE"),
    MindMapDestination("ca", "કરંટ અફેર્સ", "CA", "current_affairs", "#FFD166")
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

    var selectedSubjectId by remember { mutableStateOf<Long?>(null) }
    var orbitX by remember { mutableFloatStateOf(-0.35f) }
    var orbitY by remember { mutableFloatStateOf(-0.55f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var autoRotate by remember { mutableStateOf(false) }
    // ------------------------------------------------------------ node model
    val nodes = remember(homeState.subjects, homeState.microthemes, homeState.exams, selectedSubjectId) {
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
            add(
                MindMapNode(
                    id = "hub",
                    label = "મોડ્યુલ્સ",
                    level = MindMapLevel.DESTINATION,
                    parentId = "exam",
                    colorHex = "#7C6CFF"
                )
            )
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
                if (subject.id == selectedSubjectId) {
                    homeState.microthemes
                        .filter { it.subjectId == subject.id }
                        .sortedBy { it.srNo }
                        .take(8)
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
            mindMapDestinations.forEach { d ->
                add(
                    MindMapNode(
                        id = "dst_${d.id}",
                        label = d.label,
                        level = MindMapLevel.DESTINATION,
                        parentId = "hub",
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

    val selectedSubject = homeState.subjects.firstOrNull { it.id == selectedSubjectId }
    val selectedMicrothemeCount = selectedSubjectId?.let { sid ->
        homeState.microthemes.count { it.subjectId == sid }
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
                        zoom = (zoom * gestureZoom).coerceIn(0.45f, 2.6f)
                        orbitX += pan.x * 0.004f
                        orbitY = (orbitY - pan.y * 0.003f).coerceIn(-1.2f, 0.4f)
                    }
                }
                .pointerInput(layout.nodes) {
                    detectTapGestures { offset ->
                        val hit = hitCache.entries.minByOrNull { (_, triple) ->
                            hypot(triple.first - offset.x, triple.second - offset.y) - triple.third
                        } ?: return@detectTapGestures
                        val (hx, hy, hr) = hit.value
                        if (hypot(hx - offset.x, hy - offset.y) > hr + 24f) return@detectTapGestures
                        val node = layout.nodes.firstOrNull { it.node.id == hit.key }?.node
                            ?: return@detectTapGestures
                        when (node.level) {
                            MindMapLevel.EXAM -> {
                                selectedSubjectId = null
                                orbitX = -0.35f
                                orbitY = -0.55f
                                zoom = 1f
                            }
                            MindMapLevel.SUBJECT -> {
                                selectedSubjectId =
                                    if (selectedSubjectId == node.subjectId) null else node.subjectId
                            }
                            MindMapLevel.MICROTHEME -> node.microthemeId?.let(onOpenMicrotheme)
                            MindMapLevel.DESTINATION -> node.routeKey?.let(onNavigateRoute)
                        }
                    }
                }
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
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
                    start = Offset(cx + a.first, cy + a.second),
                    end = Offset(cx + b.first, cy + b.second),
                    strokeWidth = 1f
                )
                drawLine(
                    color = gridColor,
                    start = Offset(cx + a2.first, cy + a2.second),
                    end = Offset(cx + b2.first, cy + b2.second),
                    strokeWidth = 1f
                )
                g += gridStep
            }

            // ---- project every node once
            data class ScreenNode(val p: PositionedNode, val sx: Float, val sy: Float, val scale: Float)

            val screenNodes = layout.nodes.map { p ->
                val proj = project3d(p.x, p.y, orbitX, orbitY, effectiveZoom * unitPx)
                ScreenNode(p, cx + proj.first, cy + proj.second, proj.third)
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
                val baseR = when (node.level) {
                    MindMapLevel.EXAM -> 46f
                    MindMapLevel.SUBJECT -> 30f
                    MindMapLevel.DESTINATION -> if (node.id == "hub") 26f else 22f
                    MindMapLevel.MICROTHEME -> 15f
                }
                val r = baseR * effectiveZoom * sn.scale
                val color = parseColor(node.colorHex, ext.primaryPurple)
                val isSelected = node.subjectId != null && node.subjectId == selectedSubjectId

                // depth shadow (3D lift)
                drawCircle(
                    color = Color.Black.copy(alpha = 0.35f * sn.p.depth),
                    radius = r * 1.05f,
                    center = Offset(sn.sx + 3f * effectiveZoom, sn.sy + 4f * effectiveZoom)
                )
                // glow halo
                if (node.level == MindMapLevel.EXAM || isSelected || node.level == MindMapLevel.MICROTHEME) {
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
                    node.id == "hub" -> "◆"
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
                    selectedSubjectId = null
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
                                "$selectedMicrothemeCount માઇક્રોથીમ • ${homeState.topics.count { it.subjectId == selectedSubject.id }} ટોપિક",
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
                    val active = subject.id == selectedSubjectId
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
                                selectedSubjectId = if (active) null else subject.id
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
            Text(
                "ખેંચો → 3D ફેરવો • પિંચ → ઝૂમ • ટેપ → ખોલો",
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
