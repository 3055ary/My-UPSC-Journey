package com.example

import com.example.ui.mindmap.MindMapLevel
import com.example.ui.mindmap.MindMapNode
import com.example.ui.mindmap.bezierPoint
import com.example.ui.mindmap.computeRadialLayout
import com.example.ui.mindmap.edgeControlPoint
import com.example.ui.mindmap.project3d
import com.example.ui.mindmap.ringRadius
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

class MindMapLayoutTest {

    private fun root() = MindMapNode("exam", "UPSC CSE", MindMapLevel.EXAM, parentId = null)

    private fun child(id: String, parent: String) =
        MindMapNode(id, id, MindMapLevel.SUBJECT, parentId = parent)

    @Test
    fun rootSitsAtOriginAndIsNearestToViewer() {
        val layout = computeRadialLayout(listOf(root(), child("a", "exam"), child("b", "exam")))
        val rootNode = layout.positioned("exam")
        assertNotNull(rootNode)
        assertEquals(0f, rootNode!!.x, 0.001f)
        assertEquals(0f, rootNode.y, 0.001f)
        assertEquals(1f, rootNode.depth, 0.001f)
    }

    @Test
    fun everyNodeGetsAPositionAndEdgesFormATree() {
        val nodes = listOf(
            root(),
            child("a", "exam"),
            child("b", "exam"),
            child("c", "exam"),
            MindMapNode("m1", "m1", MindMapLevel.MICROTHEME, parentId = "a"),
            MindMapNode("m2", "m2", MindMapLevel.MICROTHEME, parentId = "a"),
            MindMapNode("m3", "m3", MindMapLevel.MICROTHEME, parentId = "b")
        )
        val layout = computeRadialLayout(nodes)
        assertEquals(nodes.size, layout.nodes.size)
        assertEquals(nodes.size - 1, layout.edges.size)
        layout.edges.forEach { edge ->
            assertNotNull("parent ${edge.fromId} must be positioned", layout.positioned(edge.fromId))
            assertNotNull("child ${edge.toId} must be positioned", layout.positioned(edge.toId))
        }
    }

    @Test
    fun firstRingChildrenShareTheSameRadius() {
        val layout = computeRadialLayout(
            listOf(root(), child("a", "exam"), child("b", "exam"), child("c", "exam"))
        )
        val expected = ringRadius(1)
        listOf("a", "b", "c").forEach { id ->
            val p = layout.positioned(id)!!
            assertEquals("ring radius for $id", expected, hypot(p.x, p.y), 0.5f)
        }
    }

    @Test
    fun sameRingNodesKeepAngularSeparation() {
        val children = (1..6).map { child("s$it", "exam") }
        val layout = computeRadialLayout(listOf(root()) + children)
        val angles = children.map {
            val p = layout.positioned(it.id)!!
            atan2(p.y, p.x)
        }
        val minSeparation = (2.0 * PI / angles.size).toFloat() * 0.4f
        for (i in angles.indices) {
            for (j in i + 1 until angles.size) {
                var diff = abs(angles[i] - angles[j])
                if (diff > PI) diff = (2.0 * PI).toFloat() - diff
                assertTrue(
                    "angles $i and $j too close: $diff",
                    diff >= minSeparation
                )
            }
        }
    }

    @Test
    fun grandChildrenSitOnTheOuterRingBeyondTheirParent() {
        val nodes = listOf(
            root(),
            child("a", "exam"),
            MindMapNode("m1", "m1", MindMapLevel.MICROTHEME, parentId = "a"),
            MindMapNode("m2", "m2", MindMapLevel.MICROTHEME, parentId = "a")
        )
        val layout = computeRadialLayout(nodes, ringGap = 230f)
        val ring1 = layout.positioned("a")!!
        val ring2 = layout.positioned("m1")!!
        assertTrue(hypot(ring2.x, ring2.y) > hypot(ring1.x, ring1.y))
        assertTrue(ring2.depth < ring1.depth)
    }

    @Test
    fun layoutIsDeterministic() {
        val nodes = listOf(root(), child("a", "exam"), child("b", "exam"))
        val first = computeRadialLayout(nodes)
        val second = computeRadialLayout(nodes)
        assertEquals(first, second)
    }

    @Test
    fun bezierPointMatchesAnchorsAtBothEnds() {
        val (x0, y0) = bezierPoint(0f, 0f, 50f, 50f, 100f, 0f, 0f)
        val (x1, y1) = bezierPoint(0f, 0f, 50f, 50f, 100f, 0f, 1f)
        assertEquals(0f, x0, 0.001f)
        assertEquals(0f, y0, 0.001f)
        assertEquals(100f, x1, 0.001f)
        assertEquals(0f, y1, 0.001f)
        val (xm, ym) = bezierPoint(0f, 0f, 50f, 50f, 100f, 0f, 0.5f)
        assertEquals(50f, xm, 0.001f)
        assertEquals(25f, ym, 0.001f)
    }

    @Test
    fun edgeControlPointBulgesOutwardFromOrigin() {
        val (cx, _) = edgeControlPoint(0f, 0f, 200f, 0f, bulge = 0.25f)
        assertTrue("control point must push outward", cx > 100f)
    }

    @Test
    fun project3dIdentityWhenNoOrbitAndUnitZoom() {
        val (x, y, scale) = project3d(120f, 60f, orbitX = 0f, orbitY = 0f, zoom = 1f)
        assertEquals(120f, x, 0.5f)
        assertEquals(60f, y, 0.5f)
        assertEquals(1f, scale, 0.01f)
    }

    @Test
    fun project3dYawCollapsesXAxisAndKeepsPerspectiveScale() {
        val (x, y, _) = project3d(
            200f, 0f,
            orbitX = (PI / 2.0).toFloat(),
            orbitY = 0f,
            zoom = 1f
        )
        assertEquals("x collapses when viewed edge-on", 0f, x, 0.5f)
        assertEquals(0f, y, 0.5f)
    }

    @Test
    fun project3dCloserPointsScaleUp() {
        // Positive z after pitch → bigger scale (nearer the camera).
        val (_, _, nearScale) = project3d(0f, 200f, 0f, 1.2f, zoom = 1f)
        val (_, _, farScale) = project3d(0f, -200f, 0f, 1.2f, zoom = 1f)
        assertTrue(nearScale > farScale)
    }
}
