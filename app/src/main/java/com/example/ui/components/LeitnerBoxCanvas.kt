package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalUpscColors

/**
 * Custom 3D-style Isometric Leitner Box visualization inspired by the Flash Cards reference screenshots,
 * showing Boxes I through V with live card counts.
 */
@Composable
fun LeitnerBoxCanvas(
    boxCounts: List<Int>, // size 5 for Box I..V
    accentColor: Color,
    deckTitle: String,
    modifier: Modifier = Modifier
) {
    val ext = LocalUpscColors.current
    val textMeasurer = rememberTextMeasurer()
    val roman = listOf("I", "II", "III", "IV", "V")

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(155.dp)
    ) {
        val w = size.width
        val h = size.height

        // Isometric tray base
        val trayPath = Path().apply {
            moveTo(w * 0.10f, h * 0.42f)
            lineTo(w * 0.56f, h * 0.14f)
            lineTo(w * 0.90f, h * 0.44f)
            lineTo(w * 0.44f, h * 0.86f)
            close()
        }
        drawPath(trayPath, color = ext.cardSurface)
        drawPath(trayPath, color = ext.cardBorder, style = Stroke(width = 2f))

        // 5 receding Leitner divider cards from Box V (back) to Box I (front)
        for (idx in 4 downTo 0) {
            val count = boxCounts.getOrElse(idx) { 0 }
            val t = idx / 4f // 1f = back (V), 0f = front (I)
            val leftX = w * (0.17f + t * 0.24f)
            val topY = h * (0.52f - t * 0.30f)
            val cardW = w * 0.40f
            val cardH = h * 0.30f

            val cardColor = if (count > 0) {
                accentColor.copy(alpha = (0.94f - t * 0.32f).coerceIn(0.45f, 0.95f))
            } else {
                ext.cardElevated.copy(alpha = 0.85f)
            }

            drawRoundRect(
                color = cardColor,
                topLeft = Offset(leftX, topY),
                size = Size(cardW, cardH),
                cornerRadius = CornerRadius(12f, 12f)
            )
            drawRoundRect(
                color = ext.cardBorder.copy(alpha = 0.75f),
                topLeft = Offset(leftX, topY),
                size = Size(cardW, cardH),
                cornerRadius = CornerRadius(12f, 12f),
                style = Stroke(width = 1.5f)
            )

            // Tab badge on top of each box divider
            val label = "${roman[idx]} • $count"
            val measured = textMeasurer.measure(
                text = label,
                style = TextStyle(
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            val tabW = measured.size.width + 18f
            val tabH = measured.size.height + 8f
            val tabX = leftX + cardW * 0.14f
            val tabY = topY - tabH * 0.55f

            drawRoundRect(
                color = ext.primaryPurple,
                topLeft = Offset(tabX, tabY),
                size = Size(tabW, tabH),
                cornerRadius = CornerRadius(8f, 8f)
            )
            drawRoundRect(
                color = accentColor.copy(alpha = 0.8f),
                topLeft = Offset(tabX, tabY),
                size = Size(tabW, tabH),
                cornerRadius = CornerRadius(8f, 8f),
                style = Stroke(width = 1f)
            )
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(tabX + 9f, tabY + 4f)
            )
        }

        // Front tray rim with deck title
        val frontRim = Path().apply {
            moveTo(w * 0.10f, h * 0.62f)
            lineTo(w * 0.44f, h * 0.90f)
            lineTo(w * 0.90f, h * 0.54f)
            lineTo(w * 0.90f, h * 0.44f)
            lineTo(w * 0.44f, h * 0.80f)
            lineTo(w * 0.10f, h * 0.52f)
            close()
        }
        drawPath(frontRim, color = ext.cardSurface)
        drawPath(frontRim, color = ext.cardBorder, style = Stroke(width = 1.5f))
        val titleMeasured = textMeasurer.measure(
            text = deckTitle.take(22),
            style = TextStyle(color = ext.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
        )
        drawText(
            textLayoutResult = titleMeasured,
            topLeft = Offset(w * 0.48f, h * 0.72f)
        )
    }
}
