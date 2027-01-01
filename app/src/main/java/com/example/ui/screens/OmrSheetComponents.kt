package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.OmrSheetEntity
import com.example.data.omr.OmrCodecAndScorer
import com.example.ui.components.DarkCard
import com.example.ui.theme.LocalUpscColors
import java.util.Locale

@Composable
fun OmrBubbleCircle(
    label: String,
    selected: Boolean,
    isSkippedStyle: Boolean = false,
    isCompact: Boolean = false,
    isMini: Boolean = false,
    overrideFillColor: Color? = null,
    overrideBorderColor: Color? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalUpscColors.current
    val targetBg = when {
        overrideFillColor != null -> overrideFillColor
        selected && isSkippedStyle -> ext.cyan.copy(alpha = 0.85f)
        selected -> MaterialTheme.colorScheme.primary
        else -> ext.cardElevated
    }
    val targetBorder = when {
        overrideBorderColor != null -> overrideBorderColor
        selected && isSkippedStyle -> ext.cyan
        selected -> MaterialTheme.colorScheme.primary
        isSkippedStyle -> ext.cyan.copy(alpha = 0.45f)
        else -> ext.cardBorder
    }
    val bgColor by animateColorAsState(targetValue = targetBg, animationSpec = spring(), label = "omrBg")
    val borderColor by animateColorAsState(targetValue = targetBorder, animationSpec = spring(), label = "omrBorder")
    val contentColor = when {
        overrideFillColor != null -> Color.Black
        selected && isSkippedStyle -> Color.Black
        selected -> MaterialTheme.colorScheme.onPrimary
        isSkippedStyle -> ext.cyan
        else -> MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = modifier
            .size(when {
                isMini -> 30.dp
                isCompact -> 36.dp
                else -> 42.dp
            })
            .clip(CircleShape)
            .background(bgColor)
            .border(1.5.dp, borderColor, CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "વિકલ્પ $label" },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = if (isMini) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            fontWeight = if (selected || overrideFillColor != null) FontWeight.Bold else FontWeight.Medium,
            color = contentColor
        )
    }
}

@Composable
fun OmrFillingRowCard(
    qNo: Int,
    options: List<String>,
    selectedOption: String,
    isFlagged: Boolean,
    treatEAsUnattempted: Boolean,
    lockSelectionMode: Boolean,
    isEvenRow: Boolean,
    onSelectOption: (String) -> Unit,
    onToggleFlag: () -> Unit,
    // When a question→page mapping is known, the printed page (1-based) is
    // shown under the number and tapping the number jumps the PDF there.
    pageNumber: Int? = null,
    onQuestionClick: (() -> Unit)? = null,
    // Narrow sidebar (landscape 25% panel): render mini 30dp bubbles.
    miniBubbles: Boolean = false
) {
    val ext = LocalUpscColors.current
    val rowBg = if (isEvenRow) ext.cardSurface else ext.cardElevated.copy(alpha = 0.72f)
    val rowBorder = when {
        isFlagged -> ext.gold.copy(alpha = 0.65f)
        selectedOption.isNotBlank() -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        else -> ext.cardBorder
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("omr_row_$qNo"),
        shape = RoundedCornerShape(16.dp),
        color = rowBg,
        border = BorderStroke(1.dp, rowBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (miniBubbles) 4.dp else 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.width(62.dp)
            ) {
                Column {
                    Text(
                        text = String.format(Locale.US, "%03d", qNo),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (selectedOption.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .then(
                                if (onQuestionClick != null) {
                                    Modifier.clickable(onClick = onQuestionClick)
                                        .testTag("omr_question_page_$qNo")
                                } else Modifier
                            )
                            .semantics {
                                contentDescription = if (pageNumber != null) {
                                    "પ્રશ્ન $qNo • પાનું $pageNumber પર જાઓ"
                                } else {
                                    "પ્રશ્ન $qNo"
                                }
                            }
                    )
                    if (pageNumber != null) {
                        Text(
                            text = "પાનું $pageNumber",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.cyan,
                            modifier = Modifier.testTag("omr_question_page_label_$qNo")
                        )
                    }
                }
                IconButton(
                    onClick = onToggleFlag,
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("omr_flag_$qNo")
                ) {
                    Icon(
                        imageVector = if (isFlagged) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = "ડાઉટ માર્ક",
                        tint = if (isFlagged) ext.gold else ext.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                options.forEach { opt ->
                    val isSel = selectedOption.equals(opt, ignoreCase = true)
                    OmrBubbleCircle(
                        label = opt,
                        selected = isSel,
                        isSkippedStyle = opt == "E" && treatEAsUnattempted,
                        isCompact = options.size > 4 || miniBubbles,
                        isMini = miniBubbles,
                        onClick = { onSelectOption(opt) },
                        modifier = Modifier.testTag("omr_bubble_${qNo}_$opt")
                    )
                }
                if (lockSelectionMode && selectedOption.isNotBlank()) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "લોક્ડ",
                        tint = ext.textMuted,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun OmrReviewRowCard(
    qNo: Int,
    options: List<String>,
    userOption: String,
    officialKey: String,
    isFlagged: Boolean,
    treatEAsUnattempted: Boolean,
    marksPerCorrect: Double,
    negativeMarks: Double,
    editKeyMode: Boolean,
    onSetOfficialKey: (String) -> Unit
) {
    val ext = LocalUpscColors.current
    val isCancelled = officialKey == "*"
    val isSkippedByE = treatEAsUnattempted && userOption == "E"
    val isAttempted = userOption.isNotBlank() && !isSkippedByE

    val statusText: String
    val statusColor: Color
    when {
        isCancelled -> {
            statusText = "રદ (*)"
            statusColor = ext.gold
        }
        officialKey.isBlank() -> {
            statusText = if (isAttempted) "તમારો: $userOption" else "Key બાકી"
            statusColor = ext.textMuted
        }
        !isAttempted -> {
            statusText = "ખાલી (0)"
            statusColor = ext.textMuted
        }
        userOption.equals(officialKey, ignoreCase = true) -> {
            statusText = "+${"%.2f".format(marksPerCorrect)}"
            statusColor = ext.emerald
        }
        else -> {
            statusText = "-${"%.2f".format(negativeMarks)}"
            statusColor = ext.coral
        }
    }

    DarkCard(
        accentBorder = when {
            isCancelled -> ext.gold.copy(alpha = 0.5f)
            officialKey.isNotBlank() && isAttempted && userOption.equals(officialKey, true) -> ext.emerald.copy(alpha = 0.5f)
            officialKey.isNotBlank() && isAttempted -> ext.coral.copy(alpha = 0.5f)
            else -> ext.cardBorder
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Q.$qNo",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (isFlagged) {
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Default.Bookmark, contentDescription = null, tint = ext.gold, modifier = Modifier.size(15.dp))
                }
            }
            Text(
                text = "તમારો: ${userOption.ifBlank { "-" }} • Key: ${officialKey.ifBlank { "-" }}",
                style = MaterialTheme.typography.labelMedium,
                color = ext.textMuted
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = statusColor
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val compactRow = options.size > 4 || editKeyMode
            options.forEach { opt ->
                val isUser = userOption.equals(opt, true)
                val isKey = officialKey.equals(opt, true)
                val fillColor: Color? = when {
                    isKey -> ext.emerald
                    isUser && officialKey.isNotBlank() && !isCancelled -> ext.coral
                    isUser -> MaterialTheme.colorScheme.primary
                    else -> null
                }
                val borderColor: Color? = when {
                    isKey -> ext.emerald
                    isUser -> MaterialTheme.colorScheme.primary
                    else -> null
                }
                OmrBubbleCircle(
                    label = opt,
                    selected = isUser || isKey,
                    isSkippedStyle = opt == "E" && treatEAsUnattempted,
                    isCompact = compactRow,
                    overrideFillColor = fillColor,
                    overrideBorderColor = borderColor,
                    onClick = { if (editKeyMode) onSetOfficialKey(opt) },
                    modifier = Modifier.testTag("omr_review_bubble_${qNo}_$opt")
                )
            }
            if (editKeyMode) {
                OmrBubbleCircle(
                    label = "*",
                    selected = isCancelled,
                    isCompact = compactRow,
                    overrideFillColor = if (isCancelled) ext.gold else null,
                    overrideBorderColor = ext.gold.copy(alpha = 0.6f),
                    onClick = { onSetOfficialKey("*") },
                    modifier = Modifier.testTag("omr_review_cancel_$qNo")
                )
            }
        }
    }
}

@Composable
fun SavedOmrSheetCard(
    sheet: OmrSheetEntity,
    onOpen: () -> Unit,
    onClonePractice: () -> Unit,
    onDelete: () -> Unit
) {
    val ext = LocalUpscColors.current
    val statusBadge = when (sheet.status) {
        "EVALUATED" -> "મૂલ્યાંકિત" to ext.emerald
        "SUBMITTED" -> "Key બાકી" to ext.gold
        else -> "ચાલુ" to ext.cyan
    }
    val optionLabel = if (sheet.includeOptionE) "A–E" else "A–D"
    val timeLabel = if (sheet.timerEnabled) {
        "${OmrCodecAndScorer.formatDurationClock(sheet.elapsedSeconds)} / ${sheet.durationMinutes}m"
    } else {
        OmrCodecAndScorer.formatDurationClock(sheet.elapsedSeconds)
    }

    DarkCard(
        onClick = onOpen,
        accentBorder = statusBadge.second.copy(alpha = 0.4f),
        modifier = Modifier.testTag("saved_omr_card_${sheet.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sheet.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${sheet.questionCount} પ્રશ્નો ($optionLabel) • સમય: $timeLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted
                )
                if (sheet.pdfName.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "📄 ${sheet.pdfName} • ${sheet.pdfPageCount} પાનાં (પેન/હાઇલાઇટ સાથે)",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.cyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = statusBadge.second.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, statusBadge.second.copy(alpha = 0.5f))
            ) {
                Text(
                    text = statusBadge.first,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusBadge.second,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        if (sheet.status == "EVALUATED") {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "ગુણ: ${"%.2f".format(sheet.marksObtained)} / ${"%.1f".format(sheet.maxMarks)} • ચોકસાઈ: ${"%.1f".format(sheet.accuracyPercent)}% (✓${sheet.correctCount} ✗${sheet.incorrectCount})",
                style = MaterialTheme.typography.labelMedium,
                color = ext.emerald,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onClonePractice) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("નવી કૉપિ")
            }
            TextButton(onClick = onOpen) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (sheet.status == "IN_PROGRESS") "ચાલુ રાખો" else "પરિણામ / Key")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "કાઢી નાખો", tint = ext.coral)
            }
        }
    }
}

@Composable
fun BulkAnswerKeyDialog(
    startNo: Int,
    questionCount: Int,
    includeOptionE: Boolean,
    onDismiss: () -> Unit,
    onApplyKey: (Map<Int, String>) -> Unit
) {
    val ext = LocalUpscColors.current
    var rawText by remember { mutableStateOf("") }
    val previewParsed = remember(rawText, startNo, questionCount, includeOptionE) {
        OmrCodecAndScorer.parseBulkAnswerKey(rawText, startNo, questionCount, includeOptionE)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("બલ્ક આન્સર કી પેસ્ટ કરો") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "ઉદાહરણ: 1:A 2:C 3:B અથવા સીધું ABCDABCD... (રદ થયેલ પ્રશ્ન માટે * લખો).",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted
                )
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("આન્સર કી ટેક્સ્ટ") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("omr_bulk_key_input")
                )
                Text(
                    text = "ઓળખાયેલા જવાબો: ${previewParsed.size} / $questionCount",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (previewParsed.isNotEmpty()) ext.emerald else ext.textMuted
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onApplyKey(previewParsed) },
                enabled = previewParsed.isNotEmpty(),
                modifier = Modifier.testTag("omr_apply_bulk_key_btn")
            ) {
                Text("લાગુ કરો")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}
