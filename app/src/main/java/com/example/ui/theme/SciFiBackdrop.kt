package com.example.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Sci-fi HUD backdrop: a deep-space gradient, soft plasma glows, a faint grid, a
 * perspective floor, scan-lines, a slow scanning beam and HUD corner brackets.
 * It sits behind the whole app. Only the Sci-fi theme shows it; the theme's background
 * colour is translucent so this layer shows through every screen.
 */
@Composable
fun SciFiAppBackground(content: @Composable () -> Unit) {
    if (LocalDarkThemeStyle.current != DarkThemeStyle.SCI_FI) {
        content()
        return
    }
    val transition = rememberInfiniteTransition(label = "sci-fi-scan")
    val scan by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 7000, easing = LinearEasing), RepeatMode.Restart),
        label = "scan"
    )
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.matchParentSize()) { drawSciFiBackdrop(scan) }
        content()
    }
}

private val SciVoidTop = Color(0xFF041426)
private val SciVoidBottom = Color(0xFF01030A)
private val SciTeal = Color(0xFF00F5C4)
private val SciAmber = Color(0xFFFFB020)
private val SciViolet = Color(0xFFB388FF)
private val SciCyan = Color(0xFF00E5FF)

private fun DrawScope.drawSciFiBackdrop(scan: Float) {
    val w = size.width
    val h = size.height

    // 1. Deep-space gradient.
    drawRect(Brush.verticalGradient(listOf(SciVoidTop, SciVoidBottom)))

    // 2. Plasma glows: teal top-right, amber mid-left, violet at the horizon.
    fun glow(color: Color, alpha: Float, cx: Float, cy: Float, radius: Float) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(color.copy(alpha = alpha), Color.Transparent),
                center = Offset(cx, cy),
                radius = radius
            ),
            radius = radius,
            center = Offset(cx, cy)
        )
    }
    glow(SciTeal, 0.24f, w * 0.88f, h * 0.06f, w * 0.75f)
    glow(SciAmber, 0.10f, w * 0.02f, h * 0.52f, w * 0.55f)
    glow(SciViolet, 0.14f, w * 0.50f, h * 0.78f, w * 0.80f)

    // 3. Fine square grid across the whole screen (one path, one draw call).
    val step = 48.dp.toPx()
    val grid = Path()
    var gx = 0f
    while (gx <= w) { grid.moveTo(gx, 0f); grid.lineTo(gx, h); gx += step }
    var gy = 0f
    while (gy <= h) { grid.moveTo(0f, gy); grid.lineTo(w, gy); gy += step }
    drawPath(grid, SciTeal.copy(alpha = 0.045f), style = Stroke(width = 1f))

    // 4. Perspective floor in the lower third: rays from a vanishing point, horizontal rungs.
    val horizon = h * 0.70f
    val vanish = Offset(w * 0.5f, horizon - h * 0.18f)
    val floor = Path()
    for (i in -9..9) {
        val bottomX = w * 0.5f + i * w * 0.16f
        floor.moveTo(vanish.x, vanish.y)
        floor.lineTo(bottomX, h)
    }
    var t = 0.08f
    while (t <= 1.0001f) {
        val y = horizon + (h - horizon) * t * t
        floor.moveTo(0f, y)
        floor.lineTo(w, y)
        t += 0.11f
    }
    drawPath(floor, SciTeal.copy(alpha = 0.10f), style = Stroke(width = 1.2f))
    drawLine(
        color = SciTeal.copy(alpha = 0.35f),
        start = Offset(0f, horizon),
        end = Offset(w, horizon),
        strokeWidth = 1.5f
    )

    // 5. Scan-lines: a very light horizontal texture like a CRT / HUD display.
    val scanStep = 6.dp.toPx()
    val scanLines = Path()
    var sy = 0f
    while (sy <= h) { scanLines.moveTo(0f, sy); scanLines.lineTo(w, sy); sy += scanStep }
    drawPath(scanLines, Color.White.copy(alpha = 0.025f), style = Stroke(width = 1f))

    // 6. Slow scanning beam that sweeps down the screen.
    val beamHalf = 46.dp.toPx()
    val beamY = -beamHalf + (h + 2 * beamHalf) * scan
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, SciCyan.copy(alpha = 0.10f), Color.Transparent),
            startY = beamY - beamHalf,
            endY = beamY + beamHalf
        ),
        topLeft = Offset(0f, beamY - beamHalf),
        size = Size(w, beamHalf * 2)
    )

    // 7. HUD corner brackets at the four corners.
    val inset = 12.dp.toPx()
    val arm = 24.dp.toPx()
    val bracket = Path()
    fun corner(x: Float, y: Float, dx: Float, dy: Float) {
        bracket.moveTo(x, y + dy * arm)
        bracket.lineTo(x, y)
        bracket.lineTo(x + dx * arm, y)
    }
    corner(inset, inset, 1f, 1f)
    corner(w - inset, inset, -1f, 1f)
    corner(inset, h - inset, 1f, -1f)
    corner(w - inset, h - inset, -1f, -1f)
    drawPath(bracket, SciCyan.copy(alpha = 0.45f), style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Square))
}
