package com.example.ui.mindmap

import kotlin.math.cos
import kotlin.math.sin

/** Hierarchy level of a mind-map node (Exam → Subjects → Microthemes → Destinations). */
enum class MindMapLevel { EXAM, SUBJECT, MICROTHEME, DESTINATION }

data class MindMapNode(
    val id: String,
    val label: String,
    val level: MindMapLevel,
    val parentId: String?,
    val subjectId: Long? = null,
    val microthemeId: Long? = null,
    val routeKey: String? = null, // 1-tap navigation target
    val colorHex: String = "#7C6CFF",
    val count: Int = 0
)

data class MindMapEdge(val fromId: String, val toId: String, val depth: Int)

/**
 * A node placed on the un-rotated map plane.
 * (x, y) are layout units; [depth] 0..1 (1 = nearest to viewer, the root).
 */
data class PositionedNode(
    val node: MindMapNode,
    val x: Float,
    val y: Float,
    val depth: Float
)

data class MindMapLayout(
    val nodes: List<PositionedNode>,
    val edges: List<MindMapEdge>,
    val ringGap: Float
) {
    fun positioned(id: String): PositionedNode? = nodes.firstOrNull { it.node.id == id }
    val radius: Float get() = nodes.maxOfOrNull { kotlin.math.hypot(it.x, it.y) } ?: 0f
}

/** Ring radius for a given depth level (root = 0). */
fun ringRadius(depth: Int, ringGap: Float = 210f): Float =
    if (depth <= 0) 0f else 170f + (depth - 1) * ringGap

/**
 * Pure radial mind-map layout — children are distributed inside their parent's
 * angular sector so rings never overlap, producing a deterministic, testable map.
 *
 * Nodes must be ordered root-first; every non-root node's parentId must exist.
 * Returns an empty layout when the root node is missing.
 */
fun computeRadialLayout(
    nodes: List<MindMapNode>,
    ringGap: Float = 210f
): MindMapLayout {
    val root = nodes.firstOrNull { it.parentId == null } ?: return MindMapLayout(emptyList(), emptyList(), ringGap)
    val childrenByParent = nodes.filter { it.parentId != null }.groupBy { it.parentId }

    val positions = LinkedHashMap<String, PositionedNode>()
    positions[root.id] = PositionedNode(root, 0f, 0f, 1f)

    data class Frame(val parentId: String, val startAngle: Float, val sweep: Float)

    val twoPi = (2.0 * Math.PI).toFloat()
    var frontier = listOf(Frame(root.id, -twoPi / 4f, twoPi))
    var depth = 1
    while (frontier.isNotEmpty() && depth <= 4) {
        val next = ArrayList<Frame>()
        for (frame in frontier) {
            val children = childrenByParent[frame.parentId].orEmpty()
            if (children.isEmpty()) continue
            val sector = frame.sweep / children.size
            children.forEachIndexed { i, child ->
                val angle = frame.startAngle + sector * (i + 0.5f)
                val r = ringRadius(depth, ringGap)
                positions[child.id] = PositionedNode(
                    node = child,
                    x = (cos(angle) * r).toFloat(),
                    y = (sin(angle) * r).toFloat(),
                    depth = (1f - depth * 0.3f).coerceIn(0.1f, 1f)
                )
                next += Frame(child.id, angle - sector / 2f, sector)
            }
        }
        frontier = next
        depth++
    }

    // Edges only for nodes that received a position (parent must be placed).
    val edges = nodes.mapNotNull { n ->
        val p = n.parentId ?: return@mapNotNull null
        if (positions.containsKey(p) && positions.containsKey(n.id)) {
            MindMapEdge(p, n.id, depthOf(n.id, positions))
        } else null
    }

    return MindMapLayout(positions.values.toList(), edges, ringGap)
}

private fun depthOf(id: String, positions: Map<String, PositionedNode>): Int {
    // depth encoded via z: root 1.0, ring1 0.7, ring2 0.4 … → recover approximate level.
    val d = positions[id]?.depth ?: return 0
    return ((1f - d) / 0.3f).toInt().coerceIn(0, 4)
}

/**
 * Quadratic Bezier control point for an edge — arcs gently outward from the centre
 * so links look like organic neural connections rather than straight spokes.
 */
fun edgeControlPoint(
    ax: Float, ay: Float,
    bx: Float, by: Float,
    bulge: Float = 0.22f
): Pair<Float, Float> {
    val mx = (ax + bx) / 2f
    val my = (ay + by) / 2f
    // Push the midpoint away from the origin (outward arc).
    val len = kotlin.math.hypot(mx, my).takeIf { it > 0.001f } ?: 1f
    val ux = mx / len
    val uy = my / len
    val push = len * bulge
    return (mx + ux * push) to (my + uy * push)
}

/** Point on a quadratic Bezier at parameter t (0..1) — used for travelling pulses. */
fun bezierPoint(
    ax: Float, ay: Float,
    cx: Float, cy: Float,
    bx: Float, by: Float,
    t: Float
): Pair<Float, Float> {
    val u = 1f - t
    val x = u * u * ax + 2f * u * t * cx + t * t * bx
    val y = u * u * ay + 2f * u * t * cy + t * t * by
    return x to y
}

/**
 * Simple perspective projection of a plane point after yaw (orbitX) + pitch (orbitY).
 * Returns screen-space (sx, sy) plus the perspective scale factor — closer nodes
 * (positive z) render bigger, giving a real 3D feel.
 */
fun project3d(
    x: Float,
    y: Float,
    orbitX: Float,
    orbitY: Float,
    zoom: Float,
    cameraDistance: Float = 900f
): Triple<Float, Float, Float> {
    val cosA = kotlin.math.cos(orbitX)
    val sinA = kotlin.math.sin(orbitX)
    // Yaw around vertical axis (plane z = 0):
    val x1 = x * cosA
    val z1 = -x * sinA
    // Pitch around horizontal axis:
    val cosB = kotlin.math.cos(orbitY)
    val sinB = kotlin.math.sin(orbitY)
    val y2 = y * cosB - z1 * sinB
    val z2 = y * sinB + z1 * cosB
    val scale = cameraDistance / (cameraDistance - z2).coerceAtLeast(120f)
    return Triple(x1 * zoom * scale, y2 * zoom * scale, scale)
}
