package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.ExamEntity
import com.example.data.db.TopicEntity
import com.example.data.db.isMainsSyllabusId
import com.example.data.db.MicrothemeEntity
import com.example.data.db.SubjectEntity
import com.example.ui.theme.LocalUpscColors

private val paletteColorHexes = listOf(
    "#9255F5",
    "#159A72",
    "#3B82F6",
    "#E97B18",
    "#EC4899",
    "#0EA5E9",
    "#8A6BFF",
    "#E24C4B"
)

@Composable
fun ColorHexPickerRow(
    selectedHex: String,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        paletteColorHexes.forEach { hex ->
            val color = DateTimeUtils.parseColorHex(hex)
            val isSelected = selectedHex.equals(hex, ignoreCase = true)
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(color)
                    .clickable { onSelect(hex) },
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "પસંદ કરેલ રંગ",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ExamEditorDialog(
    initial: ExamEntity?,
    onDismiss: () -> Unit,
    onSave: (ExamEntity) -> Unit
) {
    val ext = LocalUpscColors.current
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var shortCode by remember(initial) { mutableStateOf(initial?.shortCode.orEmpty()) }
    var description by remember(initial) { mutableStateOf(initial?.description.orEmpty()) }
    var examDateIso by remember(initial) { mutableStateOf(initial?.examDateIso.orEmpty()) }
    var colorHex by remember(initial) { mutableStateOf(initial?.colorHex ?: "#9255F5") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = {
            Text(
                if (initial == null) "નવી પરીક્ષા ઉમેરો" else "પરીક્ષા સંપાદિત કરો / નામ બદલો",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (initial == null && shortCode.isBlank()) {
                            shortCode = it.take(10).uppercase()
                        }
                    },
                    label = { Text("પરીક્ષાનું નામ (દા.ત. UPSC, GPSC, PSI) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = shortCode,
                    onValueChange = { shortCode = it },
                    label = { Text("ટૂંકું નામ / કોડ (દા.ત. UPSC, GPSC)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = examDateIso,
                    onValueChange = { examDateIso = it },
                    label = { Text("લક્ષ્ય તારીખ YYYY-MM-DD (વૈકલ્પિક)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("વર્ણન / નોંધ") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("રંગ પસંદ કરો:", style = MaterialTheme.typography.labelLarge)
                ColorHexPickerRow(selectedHex = colorHex, onSelect = { colorHex = it })
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val base = initial ?: ExamEntity(name = name.trim())
                    onSave(
                        base.copy(
                            name = name.trim(),
                            shortCode = shortCode.trim().ifBlank { name.trim().take(12).uppercase() },
                            description = description.trim(),
                            examDateIso = examDateIso.trim(),
                            colorHex = colorHex
                        )
                    )
                    onDismiss()
                }
            ) { Text("સાચવો") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}

@Composable
fun ExamDeleteDialog(
    exam: ExamEntity,
    otherExams: List<ExamEntity>,
    onDismiss: () -> Unit,
    onConfirmDelete: (moveContentToExamId: Long?) -> Unit
) {
    val ext = LocalUpscColors.current
    var moveFirst by remember { mutableStateOf(otherExams.isNotEmpty()) }
    var targetExamId by remember { mutableStateOf(otherExams.firstOrNull()?.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("\"${exam.name}\" પરીક્ષા ડિલીટ કરો?", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "આ પરીક્ષા સાથે જોડાયેલા વિષયો અને PYQ પ્રશ્નોનું શું કરવું?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (otherExams.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { moveFirst = true },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = moveFirst, onClick = { moveFirst = true })
                        Text("બીજી પરીક્ષામાં ખસેડો (સુરક્ષિત)")
                    }
                    if (moveFirst) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            otherExams.forEach { other ->
                                FilterPill(
                                    label = other.name,
                                    selected = targetExamId == other.id,
                                    onClick = { targetExamId = other.id }
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { moveFirst = false },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = !moveFirst, onClick = { moveFirst = false })
                    Text("માત્ર પરીક્ષા દૂર કરો (વિષયો અને PYQ રહેશે)")
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = ext.coral),
                onClick = {
                    onConfirmDelete(if (moveFirst) targetExamId else null)
                    onDismiss()
                }
            ) { Text("ડિલીટ કરો") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}

@Composable
fun SubjectEditorDialog(
    initial: SubjectEntity?,
    exams: List<ExamEntity>,
    defaultExamId: Long? = null,
    onDismiss: () -> Unit,
    onSave: (SubjectEntity) -> Unit
) {
    val ext = LocalUpscColors.current
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var gujaratiName by remember(initial) { mutableStateOf(initial?.gujaratiName.orEmpty()) }
    var paperTag by remember(initial) { mutableStateOf(initial?.paperTag ?: "GS") }
    var examId by remember(initial) { mutableStateOf(initial?.examId ?: defaultExamId) }
    var colorHex by remember(initial) { mutableStateOf(initial?.colorHex ?: "#9255F5") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = {
            Text(
                if (initial == null) "નવો વિષય ઉમેરો" else "વિષય સંપાદિત કરો / નામ બદલો",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("વિષયનું નામ (English / મુખ્ય) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = gujaratiName,
                    onValueChange = { gujaratiName = it },
                    label = { Text("ગુજરાતી નામ (દા.ત. ભારતીય બંધારણ)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = paperTag,
                    onValueChange = { paperTag = it },
                    label = { Text("પેપર ટેગ (દા.ત. Prelims • GS-2)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (exams.isNotEmpty()) {
                    Text("પરીક્ષા સાથે લિંક કરો:", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterPill(
                            label = "સામાન્ય (બધી)",
                            selected = examId == null,
                            onClick = { examId = null }
                        )
                        exams.forEach { exam ->
                            FilterPill(
                                label = exam.name,
                                selected = examId == exam.id,
                                onClick = { examId = exam.id }
                            )
                        }
                    }
                }
                Text("વિષયનો રંગ:", style = MaterialTheme.typography.labelLarge)
                ColorHexPickerRow(selectedHex = colorHex, onSelect = { colorHex = it })
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val base = initial ?: SubjectEntity(
                        id = 0L,
                        name = name.trim(),
                        gujaratiName = gujaratiName.trim().ifBlank { name.trim() },
                        paperTag = paperTag.trim().ifBlank { "GS" },
                        colorHex = colorHex,
                        sortOrder = 0,
                        isCustom = true,
                        examId = examId
                    )
                    onSave(
                        base.copy(
                            name = name.trim(),
                            gujaratiName = gujaratiName.trim().ifBlank { name.trim() },
                            paperTag = paperTag.trim().ifBlank { "GS" },
                            colorHex = colorHex,
                            examId = examId
                        )
                    )
                    onDismiss()
                }
            ) { Text("સાચવો") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}

@Composable
fun SubjectDeleteDialog(
    subject: SubjectEntity,
    otherSubjects: List<SubjectEntity>,
    onDismiss: () -> Unit,
    onConfirmDelete: (moveContentToSubjectId: Long?) -> Unit
) {
    val ext = LocalUpscColors.current
    var moveContent by remember { mutableStateOf(otherSubjects.isNotEmpty()) }
    var targetSubjectId by remember { mutableStateOf(otherSubjects.firstOrNull()?.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("\"${subject.gujaratiName}\" ડિલીટ કરો?", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "આ વિષયના ટોપિક્સ, માઇક્રોથીમ્સ, PYQs, ફ્લેશકાર્ડ્સ અને પ્લાનર કાર્યોનું શું કરવું?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (otherSubjects.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { moveContent = true },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = moveContent, onClick = { moveContent = true })
                        Text("બીજા વિષયમાં તમામ સામગ્રી ખસેડીને ડિલીટ કરો")
                    }
                    if (moveContent) {
                        LazyColumn(modifier = Modifier.heightIn(max = 170.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(otherSubjects, key = { it.id }) { s ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { targetSubjectId = s.id },
                                    color = if (targetSubjectId == s.id) ext.primaryPurple.copy(alpha = 0.25f) else ext.cardSurface,
                                    border = BorderStroke(1.dp, if (targetSubjectId == s.id) ext.primaryPurple else ext.cardBorder)
                                ) {
                                    Text(
                                        "${s.gujaratiName} (${s.name})",
                                        modifier = Modifier.padding(10.dp),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { moveContent = false },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = !moveContent, onClick = { moveContent = false })
                    Text("વિષય અને તેના ટોપિક્સ/માઇક્રોથીમ ડિલીટ કરો (PYQs અનલિંક થશે)")
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = ext.coral),
                onClick = {
                    onConfirmDelete(if (moveContent) targetSubjectId else null)
                    onDismiss()
                }
            ) { Text("ડિલીટ કરો") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}

@Composable
fun MicrothemeEditorDialog(
    initial: MicrothemeEntity?,
    subjects: List<SubjectEntity>,
    defaultSubjectId: Long,
    onDismiss: () -> Unit,
    onSave: (subjectId: Long, name: String, historicalCount: Int, notes: String, existing: MicrothemeEntity?) -> Unit
) {
    val ext = LocalUpscColors.current
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var subjectId by remember(initial) { mutableStateOf(initial?.subjectId ?: defaultSubjectId) }
    var countText by remember(initial) { mutableStateOf((initial?.historicalQuestionCount ?: 0).toString()) }
    var notes by remember(initial) { mutableStateOf(initial?.notes.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = {
            Text(
                if (initial == null) "નવી માઇક્રોથીમ ઉમેરો" else "માઇક્રોથીમ સંપાદિત કરો / નામ બદલો",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (subjects.isNotEmpty()) {
                    Text("વિષય:", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        subjects.forEach { subj ->
                            FilterPill(
                                label = subj.gujaratiName,
                                selected = subjectId == subj.id,
                                onClick = { subjectId = subj.id }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("માઇક્રોથીમનું નામ *") },
                    singleLine = false,
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = countText,
                    onValueChange = { countText = it.filter(Char::isDigit) },
                    label = { Text("અગાઉ પૂછાયેલા પ્રશ્નોની સંખ્યા") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("નોંધ / વૈકલ્પિક ટિપ્પણી") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && subjectId > 0L,
                onClick = {
                    onSave(subjectId, name.trim(), countText.toIntOrNull() ?: 0, notes.trim(), initial)
                    onDismiss()
                }
            ) { Text("સાચવો") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}

@Composable
fun MicrothemeMoveDialog(
    microtheme: MicrothemeEntity,
    subjects: List<SubjectEntity>,
    topics: List<TopicEntity> = emptyList(),
    onDismiss: () -> Unit,
    onConfirmMove: (targetSubjectId: Long, alsoMoveLinkedPyqs: Boolean, targetTopicId: Long?) -> Unit
) {
    val ext = LocalUpscColors.current
    val candidates = subjects.filter { it.id != microtheme.subjectId }
    var targetSubjectId by remember { mutableStateOf(candidates.firstOrNull()?.id ?: microtheme.subjectId) }
    var alsoMovePyqs by remember { mutableStateOf(true) }
    // Filing topic inside the target subject (null = subject level). The selection
    // resets whenever the subject changes — topics belong to one subject only.
    var targetTopicId by remember { mutableStateOf<Long?>(null) }
    val targetTopics = topics.filter { it.subjectId == targetSubjectId }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("માઇક્રોથીમ બીજા વિષયમાં ખસેડો", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("\"${microtheme.name}\"", style = MaterialTheme.typography.titleSmall, color = ext.lavenderAccent)
                Text("નવો વિષય પસંદ કરો:", style = MaterialTheme.typography.labelLarge)
                LazyColumn(modifier = Modifier.heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(candidates, key = { it.id }) { s ->
                        val selected = targetSubjectId == s.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    targetSubjectId = s.id
                                    targetTopicId = null
                                },
                            color = if (selected) ext.primaryPurple.copy(alpha = 0.25f) else ext.cardSurface,
                            border = BorderStroke(1.dp, if (selected) ext.primaryPurple else ext.cardBorder)
                        ) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${s.gujaratiName} (${s.name})", modifier = Modifier.weight(1f))
                                if (selected) Icon(Icons.Default.Check, null, tint = ext.emerald)
                            }
                        }
                    }
                }
                Text("તે વિષયમાં કયા ટોપિકમાં મૂકવું?", style = MaterialTheme.typography.labelLarge)
                LazyColumn(modifier = Modifier.heightIn(max = 170.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        val selected = targetTopicId == null
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { targetTopicId = null },
                            color = if (selected) ext.primaryPurple.copy(alpha = 0.25f) else ext.cardSurface,
                            border = BorderStroke(1.dp, if (selected) ext.primaryPurple else ext.cardBorder)
                        ) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("વિષય સ્તર (કોઈ ટોપિક નહીં)", modifier = Modifier.weight(1f))
                                if (selected) Icon(Icons.Default.Check, null, tint = ext.emerald)
                            }
                        }
                    }
                    items(targetTopics, key = { it.id }) { t ->
                        val selected = targetTopicId == t.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { targetTopicId = t.id },
                            color = if (selected) ext.primaryPurple.copy(alpha = 0.25f) else ext.cardSurface,
                            border = BorderStroke(1.dp, if (selected) ext.primaryPurple else ext.cardBorder)
                        ) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(t.name, modifier = Modifier.weight(1f))
                                if (selected) Icon(Icons.Default.Check, null, tint = ext.emerald)
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { alsoMovePyqs = !alsoMovePyqs },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = alsoMovePyqs, onCheckedChange = { alsoMovePyqs = it })
                    Text("તેમાં જોડાયેલા PYQs નો વિષય પણ અપડેટ કરો", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = targetSubjectId != microtheme.subjectId && candidates.isNotEmpty(),
                onClick = {
                    onConfirmMove(targetSubjectId, alsoMovePyqs, targetTopicId)
                    onDismiss()
                }
            ) { Text("ખસેડો") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}

@Composable
fun TopicMoveDialog(
    topic: TopicEntity,
    subjects: List<SubjectEntity>,
    microthemeCount: Int,
    onDismiss: () -> Unit,
    onConfirmMove: (targetSubjectId: Long, moveMicrothemes: Boolean, alsoMoveLinkedPyqs: Boolean) -> Unit
) {
    val ext = LocalUpscColors.current
    // Stage lock (mirrors the repository guard): only subjects of the topic's own
    // stage are offered — Prelims topics into Prelims subjects, Mains into Mains.
    val candidates = subjects.filter {
        it.id != topic.subjectId && isMainsSyllabusId(it.id) == isMainsSyllabusId(topic.subjectId)
    }
    var targetSubjectId by remember { mutableStateOf(candidates.firstOrNull()?.id ?: topic.subjectId) }
    var moveMicrothemes by remember { mutableStateOf(true) }
    var alsoMovePyqs by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("ટોપિક બીજા વિષયમાં ખસેડો", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("\"${topic.name}\"", style = MaterialTheme.typography.titleSmall, color = ext.lavenderAccent)
                Text("નવો વિષય પસંદ કરો:", style = MaterialTheme.typography.labelLarge)
                if (candidates.isEmpty()) {
                    Text(
                        "આ stage માં ખસેડવા માટે બીજો વિષય નથી.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(candidates, key = { it.id }) { s ->
                            val selected = targetSubjectId == s.id
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { targetSubjectId = s.id },
                                color = if (selected) ext.primaryPurple.copy(alpha = 0.25f) else ext.cardSurface,
                                border = BorderStroke(1.dp, if (selected) ext.primaryPurple else ext.cardBorder)
                            ) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${s.gujaratiName} (${s.name})", modifier = Modifier.weight(1f))
                                    if (selected) Icon(Icons.Default.Check, null, tint = ext.emerald)
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = microthemeCount > 0) { moveMicrothemes = !moveMicrothemes },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = moveMicrothemes,
                        onCheckedChange = { moveMicrothemes = it },
                        enabled = microthemeCount > 0
                    )
                    Text(
                        if (microthemeCount > 0) "ટોપિક સાથે તેની $microthemeCount માઇક્રોથીમ પણ ખસેડો"
                        else "ટોપિકમાં માઇક્રોથીમ નથી",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = moveMicrothemes) { alsoMovePyqs = !alsoMovePyqs },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = alsoMovePyqs,
                        onCheckedChange = { alsoMovePyqs = it },
                        enabled = moveMicrothemes
                    )
                    Text("માઇક્રોથીમ સાથે જોડાયેલા PYQs નો વિષય પણ અપડેટ કરો", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = candidates.isNotEmpty() && targetSubjectId != topic.subjectId,
                onClick = {
                    onConfirmMove(targetSubjectId, moveMicrothemes, alsoMovePyqs)
                    onDismiss()
                }
            ) { Text("ખસેડો") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}

@Composable
fun MicrothemeDeleteDialog(
    microtheme: MicrothemeEntity,
    otherMicrothemes: List<MicrothemeEntity>,
    subjects: List<SubjectEntity>,
    onDismiss: () -> Unit,
    onConfirmDelete: (moveLinksToMicroId: Long?) -> Unit
) {
    val ext = LocalUpscColors.current
    val subjectMap = subjects.associateBy { it.id }
    val sameSubjectFirst = remember(otherMicrothemes, microtheme.subjectId) {
        otherMicrothemes.sortedByDescending { it.subjectId == microtheme.subjectId }
    }
    var moveLinks by remember { mutableStateOf(false) }
    var targetMicroId by remember { mutableStateOf(sameSubjectFirst.firstOrNull()?.id) }
    var query by remember { mutableStateOf("") }
    val filtered = sameSubjectFirst.filter {
        it.matchesSearch(query)
    }.take(40)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("\"${microtheme.name}\" ડિલીટ કરો?", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isMainsSyllabusId(microtheme.subjectId)) {
                        "આ મેન્સ વિભાગની માઇક્રોથીમ છે — ફક્ત મેન્સમાંથી જ ડિલીટ થશે. પ્રિલિમ્સ વિભાગની કોપી અને તેના પ્રશ્નો-લિંક્સ પર કોઈ અસર નહીં થાય."
                    } else {
                        "આ પ્રિલિમ્સ વિભાગની માઇક્રોથીમ છે — ફક્ત પ્રિલિમ્સમાંથી જ ડિલીટ થશે. મેન્સ વિભાગની કોપી અને તેના પ્રશ્નો-લિંક્સ પર કોઈ અસર નહીં થાય."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "આ માઇક્રોથીમ સાથે લિંક થયેલા PYQs નું શું કરવું?",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { moveLinks = false },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = !moveLinks, onClick = { moveLinks = false })
                    Text("માત્ર માઇક્રોથીમ ડિલીટ કરો (PYQs અનલિંક થશે)")
                }
                if (sameSubjectFirst.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { moveLinks = true },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = moveLinks, onClick = { moveLinks = true })
                        Text("PYQ લિંક્સ બીજી માઇક્રોથીમમાં ટ્રાન્સફર કરો")
                    }
                    if (moveLinks) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text("લક્ષ્ય માઇક્રોથીમ શોધો") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        LazyColumn(modifier = Modifier.heightIn(max = 150.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(filtered, key = { it.id }) { m ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { targetMicroId = m.id },
                                    color = if (targetMicroId == m.id) ext.primaryPurple.copy(alpha = 0.25f) else ext.cardSurface,
                                    border = BorderStroke(1.dp, if (targetMicroId == m.id) ext.primaryPurple else ext.cardBorder)
                                ) {
                                    Text(
                                        "${m.name} (${subjectMap[m.subjectId]?.name.orEmpty()})",
                                        modifier = Modifier.padding(8.dp),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = ext.coral),
                onClick = {
                    onConfirmDelete(if (moveLinks) targetMicroId else null)
                    onDismiss()
                }
            ) { Text("ડિલીટ કરો") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val ext = LocalUpscColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = ext.coral) },
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = ext.coral),
                onClick = {
                    onConfirm()
                    onDismiss()
                }
            ) { Text("ડિલીટ કરો") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}

// ---------------------------------------------------------------------------
// Everything-tab dialogs (Mains PYQs, Mains answers, Years, CA)
// ---------------------------------------------------------------------------

@Composable
fun MainsPyqEditorDialog(
    initial: com.example.data.mains.MainsPyqRecord?,
    onDismiss: () -> Unit,
    onSave: (com.example.data.mains.MainsPyqRecord) -> Unit
) {
    val ext = LocalUpscColors.current
    var paper by remember(initial) { mutableStateOf(initial?.paperType ?: "GS1") }
    var yearText by remember(initial) { mutableStateOf((initial?.year ?: 2024).toString()) }
    var topic by remember(initial) { mutableStateOf(initial?.topic ?: "") }
    var hint by remember(initial) { mutableStateOf(initial?.microthemeHint ?: "") }
    var question by remember(initial) { mutableStateOf(initial?.questionText ?: "") }
    var marksText by remember(initial) { mutableStateOf((initial?.maxMarks ?: 15.0).toInt().toString()) }
    var wordsText by remember(initial) { mutableStateOf((initial?.wordLimit ?: 250).toString()) }
    var source by remember(initial) { mutableStateOf(initial?.source ?: "UPSC CSE Mains") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text(if (initial == null) "નવો Mains PYQ" else "Mains PYQ એડિટ", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    com.example.data.mains.MainsPaperType.entries.forEach { p ->
                        FilterPill(p.code, paper == p.code, { paper = p.code })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = yearText,
                        onValueChange = { yearText = it.filter(Char::isDigit).take(4) },
                        label = { Text("વર્ષ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = marksText,
                        onValueChange = { marksText = it.filter(Char::isDigit).take(3) },
                        label = { Text("ગુણ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = wordsText,
                        onValueChange = { wordsText = it.filter(Char::isDigit).take(4) },
                        label = { Text("શબ્દો") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(value = topic, onValueChange = { topic = it }, label = { Text("વિષય / માઇક્રોથીમ *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = hint, onValueChange = { hint = it }, label = { Text("માઇક્રોથીમ હિન્ટ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = question, onValueChange = { question = it }, label = { Text("પ્રશ્ન *") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = source, onValueChange = { source = it }, label = { Text("સ્રોત *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = topic.isNotBlank() && question.isNotBlank() && source.isNotBlank(),
                onClick = {
                    val base = initial ?: com.example.data.mains.MainsPyqRecord()
                    onSave(
                        base.copy(
                            year = yearText.toIntOrNull() ?: base.year,
                            paperType = paper,
                            topic = topic.trim(),
                            microthemeHint = hint.trim(),
                            questionText = question.trim(),
                            maxMarks = (marksText.toDoubleOrNull() ?: 15.0).coerceIn(1.0, 250.0),
                            wordLimit = (wordsText.toIntOrNull() ?: 250).coerceIn(50, 2500),
                            source = source.trim()
                        )
                    )
                    onDismiss()
                }
            ) { Text("સેવ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("રદ કરો") } }
    )
}

@Composable
fun MainsAnswerEditorDialog(
    initial: com.example.data.db.MainsAnswerEntity,
    papers: List<String>,
    onDismiss: () -> Unit,
    onSave: (com.example.data.db.MainsAnswerEntity) -> Unit
) {
    val ext = LocalUpscColors.current
    var paper by remember(initial) { mutableStateOf(initial.paperType) }
    var prompt by remember(initial) { mutableStateOf(initial.questionPrompt) }
    var body by remember(initial) { mutableStateOf(initial.answerBody) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("મેઇન્સ પ્રશ્ન/જવાબ એડિટ", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    papers.forEach { p -> FilterPill(p, paper == p, { paper = p }) }
                }
                OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("પ્રશ્ન") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("જવાબ") }, minLines = 4, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(initial.copy(paperType = paper, questionPrompt = prompt, answerBody = body))
                    onDismiss()
                }
            ) { Text("સેવ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("રદ કરો") } }
    )
}

@Composable
fun PaperPickerDialog(
    title: String,
    papers: List<String>,
    current: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val ext = LocalUpscColors.current
    var selected by remember(current) { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                papers.forEach { p ->
                    val isSelected = selected == p
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selected = p },
                        color = if (isSelected) ext.primaryPurple.copy(alpha = 0.25f) else ext.cardSurface,
                        border = BorderStroke(1.dp, if (isSelected) ext.primaryPurple else ext.cardBorder)
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(p, modifier = Modifier.weight(1f), fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                            if (isSelected) Icon(Icons.Default.Check, null, tint = ext.emerald)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selected != current,
                onClick = {
                    onConfirm(selected)
                    onDismiss()
                }
            ) { Text("ખસેડો") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("રદ કરો") } }
    )
}

@Composable
fun YearMoveDialog(
    fromYear: Int,
    questionCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val ext = LocalUpscColors.current
    var yearText by remember { mutableStateOf("") }
    val target = yearText.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("વર્ષ ખસેડો", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "વર્ષ $fromYear ના $questionCount PYQ બીજા વર્ષમાં ખસેડો.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ext.textMuted
                )
                OutlinedTextField(
                    value = yearText,
                    onValueChange = { yearText = it.filter(Char::isDigit).take(4) },
                    label = { Text("નવું વર્ષ (1990–2100)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = target != null && target in 1990..2100 && target != fromYear,
                onClick = {
                    onConfirm(target!!)
                    onDismiss()
                }
            ) { Text("ખસેડો") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("રદ કરો") } }
    )
}

@Composable
fun CurrentAffairEditorDialog(
    initial: com.example.data.db.CurrentAffairsEntity?,
    onDismiss: () -> Unit,
    onSave: (com.example.data.db.CurrentAffairsEntity) -> Unit
) {
    val ext = LocalUpscColors.current
    var title by remember(initial) { mutableStateOf(initial?.title ?: "") }
    var description by remember(initial) { mutableStateOf(initial?.description ?: "") }
    var source by remember(initial) { mutableStateOf(initial?.source ?: "") }
    var dateIso by remember(initial) {
        mutableStateOf(initial?.dateIso ?: com.example.ui.components.DateTimeUtils.todayIso())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text(if (initial == null) "નવી નોંધ" else "નોંધ એડિટ", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("શીર્ષક *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("વિગત") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = source, onValueChange = { source = it }, label = { Text("સ્રોત") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = dateIso, onValueChange = { dateIso = it }, label = { Text("તારીખ yyyy-MM-dd") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    val base = initial ?: com.example.data.db.CurrentAffairsEntity(
                        id = 0L, title = title.trim(), description = description.trim(), dateIso = dateIso
                    )
                    onSave(base.copy(title = title.trim(), description = description.trim(), source = source.trim(), dateIso = dateIso))
                    onDismiss()
                }
            ) { Text("સેવ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("રદ કરો") } }
    )
}
