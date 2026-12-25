package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.ExamEntity
import com.example.data.db.SubjectEntity
import com.example.ui.theme.LocalUpscColors

/**
 * Shared multi-select bulk actions for PYQ lists (PYQ Bank + Catalog Manager).
 * Rows show a checkbox; once anything is selected this bar offers
 * delete / move / edit / bookmark on the whole selection at once.
 */
@Composable
fun BulkSelectionBar(
    count: Int,
    onClear: () -> Unit,
    onDelete: () -> Unit,
    onMove: () -> Unit,
    onEdit: () -> Unit,
    onBookmark: () -> Unit,
    onDuplicateIn: () -> Unit = {},
    onDuplicateOut: () -> Unit = {},
    /** Only the PYQ bank wires the "🔁 ડુપ્લિકેટ" overrides; other lists hide the buttons. */
    showDuplicateActions: Boolean = false
) {
    val ext = LocalUpscColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ext.primaryPurple.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, ext.primaryPurple.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "$count પ્રશ્ન પસંદ",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = ext.lavenderAccent
                )
                TextButton(onClick = onClear) {
                    Text("પસંદગી રદ કરો", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BulkActionButton("🗑 ડિલીટ", ext.coral, onDelete)
                BulkActionButton("⇄ ખસેડો", ext.cyan, onMove)
                BulkActionButton("✎ એડિટ", ext.lavenderAccent, onEdit)
                BulkActionButton("★ બુકમાર્ક", ext.gold, onBookmark)
                if (showDuplicateActions) {
                    BulkActionButton("🔁 ડુપ્લિકેટ નાખો", ext.pink, onDuplicateIn)
                    BulkActionButton("✓ ડુપ્લિકેટ કાઢો", ext.emerald, onDuplicateOut)
                }
            }
        }
    }
}

@Composable
private fun BulkActionButton(label: String, tint: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.15f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.6f)),
        modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick)
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = tint
        )
    }
}

/** Bulk move: pick a target exam and/or subject once for the whole selection. */
@Composable
fun BulkPyqMoveDialog(
    exams: List<ExamEntity>,
    subjects: List<SubjectEntity>,
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: (examId: Long?, subjectId: Long?) -> Unit
) {
    val ext = LocalUpscColors.current
    var examId by remember { mutableStateOf<Long?>(null) }
    var subjectId by remember { mutableStateOf<Long?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("$count પ્રશ્ન ખસેડો", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("પરીક્ષા (બદલવી હોય તો):", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterPill("રાખો", examId == null, { examId = null })
                    exams.forEach { ex -> FilterPill(ex.name, examId == ex.id, { examId = ex.id }) }
                }
                Text("વિષય (બદલવો હોય તો):", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterPill("રાખો", subjectId == null, { subjectId = null })
                    subjects.forEach { s -> FilterPill(s.gujaratiName.ifBlank { s.name }, subjectId == s.id, { subjectId = s.id }) }
                }
                Text(
                    "જે બદલાશે તે જ બધા પ્રશ્નોમાં લાગુ થશે; બાકીનું અકબંદ રહેશે.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted
                )
            }
        },
        confirmButton = {
            Button(
                enabled = examId != null || subjectId != null,
                onClick = {
                    onConfirm(examId, subjectId)
                    onDismiss()
                }
            ) { Text("ખસેડો") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("રદ કરો") } }
    )
}

/**
 * Bulk edit: apply common scalar fields to the whole selection.
 * null arguments mean "keep as-is".
 */
@Composable
fun BulkPyqEditDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: (year: Int?, verification: String?, bookmark: Boolean?) -> Unit
) {
    val ext = LocalUpscColors.current
    var yearText by remember { mutableStateOf("") }
    var verification by remember { mutableStateOf<String?>(null) } // null = keep
    var bookmark by remember { mutableStateOf<Boolean?>(null) }    // null = keep

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("$count પ્રશ્ન એડિટ", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = yearText,
                    onValueChange = { yearText = it.filter(Char::isDigit).take(4) },
                    label = { Text("નવું વર્ષ (ખાલી રાખો = નહીં બદલો)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("ચકાસણી:", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterPill("રાખો", verification == null, { verification = null })
                    FilterPill("VERIFIED", verification == "VERIFIED", { verification = "VERIFIED" })
                    FilterPill("NEEDS_REVIEW", verification == "NEEDS_REVIEW", { verification = "NEEDS_REVIEW" })
                }
                Text("બુકમાર્ક:", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterPill("રાખો", bookmark == null, { bookmark = null })
                    FilterPill("બધા ઉમેરો", bookmark == true, { bookmark = true })
                    FilterPill("બધા કાઢો", bookmark == false, { bookmark = false })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val y = yearText.toIntOrNull()?.takeIf { it in 1900..2100 }
                    onConfirm(y, verification, bookmark)
                    onDismiss()
                }
            ) { Text("લાગુ કરો") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("રદ કરો") } }
    )
}
