package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import com.example.data.db.MicrothemeEntity
import com.example.data.db.SubjectEntity
import com.example.data.pyqimport.OfflineQuestionType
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
    /** Optional copy action (e.g. copy the selected field detail); hidden when null. */
    onCopy: (() -> Unit)? = null,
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
                if (onCopy != null) {
                    BulkActionButton("⧉ કોપી", ext.emerald, onCopy)
                }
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
 * Bulk edit: change one or many details on the **whole selection at once**.
 *
 * Every control defaults to "રાખો" (keep), so only the fields the user touches change; the
 * dialog lists exactly which fields will be written before the button is pressed. Fields
 * that make no sense to bulk-copy (the question text, options, photos) are deliberately
 * absent — those stay per-question in the normal editor.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BulkPyqEditDialog(
    count: Int,
    exams: List<ExamEntity> = emptyList(),
    subjects: List<SubjectEntity> = emptyList(),
    microthemes: List<MicrothemeEntity> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (BulkPyqPatch) -> Unit
) {
    val ext = LocalUpscColors.current

    var examId by remember { mutableStateOf<Long?>(null) }
    var yearText by remember { mutableStateOf("") }
    var subjectId by remember { mutableStateOf<Long?>(null) }
    var paper by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }
    var explanation by remember { mutableStateOf("") }
    // Deliberate "blank this field on every selected question" toggles. A blank
    // text box alone means "keep", so clearing needs its own explicit switch.
    var clearYear by remember { mutableStateOf(false) }
    var clearPaper by remember { mutableStateOf(false) }
    var clearTopic by remember { mutableStateOf(false) }
    var clearSource by remember { mutableStateOf(false) }
    var clearExplanation by remember { mutableStateOf(false) }
    var correctOption by remember { mutableStateOf<String?>(null) }
    var questionType by remember { mutableStateOf<String?>(null) }
    var customType by remember { mutableStateOf("") }
    var solutionMethod by remember { mutableStateOf<String?>(null) }
    var customMethod by remember { mutableStateOf("") }
    var verification by remember { mutableStateOf<String?>(null) }
    var bookmark by remember { mutableStateOf<Boolean?>(null) }
    var microMode by remember { mutableStateOf(BulkMicrothemeMode.KEEP) }
    var pickedMicroIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    val pickedExam = exams.firstOrNull { it.id == examId }
    val patch = remember(
        examId, yearText, subjectId, paper, topic, source, explanation, correctOption,
        questionType, customType, solutionMethod, customMethod, verification, bookmark,
        microMode, pickedMicroIds, exams,
        clearYear, clearPaper, clearTopic, clearSource, clearExplanation
    ) {
        BulkPyqPatch(
            examName = pickedExam?.name,
            examCategory = pickedExam?.shortCode,
            examId = examId,
            examYear = if (clearYear) 0 else yearText.toIntOrNull()?.takeIf { it in 1900..2100 },
            subjectId = subjectId,
            paper = if (clearPaper) "" else paper.trim().takeIf { it.isNotBlank() },
            topicName = if (clearTopic) "" else topic.trim().takeIf { it.isNotBlank() },
            sourcePdfName = if (clearSource) "" else source.trim().takeIf { it.isNotBlank() },
            clearAllSource = clearSource,
            explanation = if (clearExplanation) "" else explanation.trim().takeIf { it.isNotBlank() },
            correctOption = correctOption,
            questionType = customType.trim().takeIf { it.isNotBlank() } ?: questionType,
            solutionMethod = customMethod.trim().takeIf { it.isNotBlank() } ?: solutionMethod,
            verificationStatus = verification,
            isBookmarked = bookmark,
            microthemeMode = microMode,
            microthemeIds = if (microMode == BulkMicrothemeMode.KEEP) emptyList() else pickedMicroIds.toList()
        )
    }
    val changedLabels = BulkPyqEditLogic.changedFieldLabels(patch)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("$count પ્રશ્ન એકસાથે એડિટ", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "ફક્ત જે બદલશો તે જ બધા પસંદ કરેલા પ્રશ્નોમાં લાગુ થશે; બાકીનું અકબંધ રહેશે. કોઈ field સાવ ખાલી કરવું હોય તો તેની નીચે ખાલી કરો પસંદ કરો.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted
                )

                BulkFieldLabel("પરીક્ષા")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterPill("રાખો", examId == null, { examId = null })
                    exams.forEach { ex ->
                        FilterPill(ex.name, examId == ex.id, { examId = if (examId == ex.id) null else ex.id })
                    }
                }

                OutlinedTextField(
                    value = yearText,
                    onValueChange = { yearText = it.filter(Char::isDigit).take(4) },
                    label = { Text("વર્ષ (ખાલી = રાખો)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    enabled = !clearYear,
                    modifier = Modifier.fillMaxWidth()
                )
                BulkClearPill(clearYear) {
                    clearYear = !clearYear
                    if (clearYear) yearText = ""
                }

                BulkFieldLabel("વિષય")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterPill("રાખો", subjectId == null, { subjectId = null })
                    subjects.forEach { sub ->
                        FilterPill(sub.gujaratiName.ifBlank { sub.name }, subjectId == sub.id, {
                            subjectId = if (subjectId == sub.id) null else sub.id
                        })
                    }
                }

                OutlinedTextField(
                    value = paper,
                    onValueChange = { paper = it },
                    label = { Text("પેપર (ખાલી = રાખો)") },
                    singleLine = true,
                    enabled = !clearPaper,
                    modifier = Modifier.fillMaxWidth()
                )
                BulkClearPill(clearPaper) {
                    clearPaper = !clearPaper
                    if (clearPaper) paper = ""
                }

                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text("ટોપિક (ખાલી = રાખો)") },
                    singleLine = true,
                    enabled = !clearTopic,
                    modifier = Modifier.fillMaxWidth()
                )
                BulkClearPill(clearTopic) {
                    clearTopic = !clearTopic
                    if (clearTopic) topic = ""
                }

                OutlinedTextField(
                    value = source,
                    onValueChange = { source = it },
                    label = { Text("સોર્સ / PDF (ખાલી = રાખો)") },
                    singleLine = true,
                    enabled = !clearSource,
                    modifier = Modifier.fillMaxWidth()
                )
                BulkClearPill(clearSource) {
                    clearSource = !clearSource
                    if (clearSource) source = ""
                }
                if (clearSource) {
                    Text(
                        "બધા પસંદ કરેલા પ્રશ્નોનો સોર્સ સાવ ખાલી થશે — પુસ્તક, પ્રકરણ, પાનું અને સોર્સ સંદર્ભ પણ ભૂંસાશે.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.cyan
                    )
                }

                BulkFieldLabel("જવાબ (સાચો વિકલ્પ)")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterPill("રાખો", correctOption == null, { correctOption = null })
                    listOf("A", "B", "C", "D").forEach { letter ->
                        FilterPill(letter, correctOption == letter, {
                            correctOption = if (correctOption == letter) null else letter
                        })
                    }
                }

                BulkFieldLabel("પ્રશ્નનો પ્રકાર")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterPill("રાખો", questionType == null, { questionType = null })
                    OfflineQuestionType.entries.forEach { type ->
                        FilterPill(
                            com.example.ui.screens.PyqAnalysisLogic.questionTypeLabel(type.code),
                            questionType == type.code,
                            { questionType = if (questionType == type.code) null else type.code }
                        )
                    }
                }
                OutlinedTextField(
                    value = customType,
                    onValueChange = { customType = it },
                    label = { Text("અથવા પ્રકાર જાતે લખો (ખાલી = રાખો)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                BulkFieldLabel("સોલ્વ કરવાની રીત")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterPill("રાખો", solutionMethod == null, { solutionMethod = null })
                    solutionMethodStarters.forEach { method ->
                        FilterPill(method, solutionMethod == method, {
                            solutionMethod = if (solutionMethod == method) null else method
                        })
                    }
                }
                OutlinedTextField(
                    value = customMethod,
                    onValueChange = { customMethod = it },
                    label = { Text("અથવા રીત જાતે લખો (ખાલી = રાખો)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = explanation,
                    onValueChange = { explanation = it },
                    label = { Text("સમજૂતી (ખાલી = રાખો)") },
                    minLines = 2,
                    enabled = !clearExplanation,
                    modifier = Modifier.fillMaxWidth()
                )
                BulkClearPill(clearExplanation) {
                    clearExplanation = !clearExplanation
                    if (clearExplanation) explanation = ""
                }

                BulkFieldLabel("માઇક્રોથીમ")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BulkMicrothemeMode.entries.forEach { mode ->
                        FilterPill(mode.label, microMode == mode, {
                            microMode = mode
                            if (mode == BulkMicrothemeMode.KEEP) pickedMicroIds = emptySet()
                        })
                    }
                }
                if (microMode != BulkMicrothemeMode.KEEP) {
                    val visibleMicros = remember(microthemes, subjectId) {
                        microthemes
                            .filter { subjectId == null || it.subjectId == subjectId }
                            .take(60)
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        visibleMicros.forEach { micro ->
                            FilterPill(
                                micro.name,
                                micro.id in pickedMicroIds,
                                {
                                    pickedMicroIds =
                                        if (micro.id in pickedMicroIds) pickedMicroIds - micro.id
                                        else pickedMicroIds + micro.id
                                },
                                accentColor = ext.cyan
                            )
                        }
                    }
                    Text(
                        "પસંદ કરેલી: ${pickedMicroIds.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted
                    )
                }

                BulkFieldLabel("ચકાસણી")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterPill("રાખો", verification == null, { verification = null })
                    FilterPill("VERIFIED", verification == "VERIFIED", { verification = "VERIFIED" })
                    FilterPill("NEEDS_REVIEW", verification == "NEEDS_REVIEW", { verification = "NEEDS_REVIEW" })
                    FilterPill("NOT_VERIFIED", verification == "NOT_VERIFIED", { verification = "NOT_VERIFIED" })
                }

                BulkFieldLabel("બુકમાર્ક")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterPill("રાખો", bookmark == null, { bookmark = null })
                    FilterPill("બધા ઉમેરો", bookmark == true, { bookmark = true })
                    FilterPill("બધા કાઢો", bookmark == false, { bookmark = false })
                }

                Text(
                    if (changedLabels.isEmpty()) {
                        "હજી કંઈ પસંદ કર્યું નથી — ઉપરથી જે બદલવું હોય તે પસંદ કરો."
                    } else {
                        "બદલાશે: ${changedLabels.joinToString(" • ")}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (changedLabels.isEmpty()) ext.textMuted else ext.cyan
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !BulkPyqEditLogic.isNoOp(patch),
                onClick = {
                    onConfirm(patch)
                    onDismiss()
                }
            ) { Text("બધામાં લાગુ કરો") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("રદ કરો") } }
    )
}

/** "ખાલી કરો" toggle under a bulk-edit text field: blanks the field on every selected question. */
@Composable
private fun BulkClearPill(checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        FilterPill(
            label = if (checked) "✓ ખાલી કરો" else "ખાલી કરો",
            selected = checked,
            onClick = onToggle
        )
    }
}

/** Small section heading inside the bulk dialog. */
@Composable
private fun BulkFieldLabel(text: String) {
    val ext = LocalUpscColors.current
    Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = ext.lavenderAccent)
}
