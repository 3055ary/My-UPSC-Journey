package com.example.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalUpscColors

/**
 * The single verified/unused status pill used on EVERY question surface
 * (bank, detail, practice, MCQ tests, mistake notebook, previous papers,
 * linked PYQs) so the same state is visible everywhere.
 *
 * VERIFIED → green, NEEDS_REVIEW → amber, anything else
 * (NOT_VERIFIED / UNVERIFIED) → red.
 */
@Composable
fun VerificationBadge(status: String, modifier: Modifier = Modifier) {
    val ext = LocalUpscColors.current
    val (label, color) = when (status) {
        "VERIFIED" -> "✓ વેરિફાઇડ" to ext.emerald
        "NEEDS_REVIEW" -> "… ચકાસણી" to ext.gold
        else -> "✕ અનવેરિફાઇડ" to ext.coral
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.14f)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}
