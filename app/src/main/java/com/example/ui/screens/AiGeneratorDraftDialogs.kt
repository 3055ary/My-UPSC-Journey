package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.MicrothemeEntity
import com.example.data.db.SubjectEntity
import com.example.data.importengine.GeneratedItemDraft
import com.example.ui.components.FilterPill
import com.example.ui.theme.LocalUpscColors

@Composable
fun AiGeneratorDraftEditDialog(
    draft: GeneratedItemDraft,
    subjects: List<SubjectEntity>,
    microthemes: List<MicrothemeEntity>,
    onDismiss: () -> Unit,
    onSave: (GeneratedItemDraft) -> Unit
) {
    val ext = LocalUpscColors.current
    var front by remember(draft.tempId) { mutableStateOf(draft.frontText) }
    var back by remember(draft.tempId) { mutableStateOf(draft.backText) }
    var optA by remember(draft.tempId) { mutableStateOf(draft.optionA) }
    var optB by remember(draft.tempId) { mutableStateOf(draft.optionB) }
    var optC by remember(draft.tempId) { mutableStateOf(draft.optionC) }
    var optD by remember(draft.tempId) { mutableStateOf(draft.optionD) }
    var corr by remember(draft.tempId) { mutableStateOf(draft.correctOption) }
    var explanation by remember(draft.tempId) { mutableStateOf(draft.explanation) }
    var topicName by remember(draft.tempId) { mutableStateOf(draft.topicName) }
    var subjectId by remember(draft.tempId) { mutableStateOf(draft.subjectId) }
    var microthemeId by remember(draft.tempId) { mutableStateOf(draft.microthemeId) }
    var bookmarked by remember(draft.tempId) { mutableStateOf(draft.isBookmarked) }

    val subjectMicros = remember(subjectId, microthemes) {
        if (subjectId == null) microthemes.take(25)
        else microthemes.filter { it.subjectId == subjectId }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("જનરેટેડ આઇટમ સંપાદિત કરો") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = front,
                    onValueChange = { front = it },
                    label = { Text(if (draft.isMcq) "પ્રશ્ન (Question)" else "ફ્રન્ટ / શીર્ષક (Front)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("edit_draft_front_input")
                )

                if (draft.isMcq) {
                    OutlinedTextField(value = optA, onValueChange = { optA = it }, label = { Text("વિકલ્પ A") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optB, onValueChange = { optB = it }, label = { Text("વિકલ્પ B") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optC, onValueChange = { optC = it }, label = { Text("વિકલ્પ C") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optD, onValueChange = { optD = it }, label = { Text("વિકલ્પ D") }, modifier = Modifier.fillMaxWidth())
                    Text("સાચો વિકલ્પ:", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("A", "B", "C", "D").forEach { opt ->
                            FilterPill(opt, corr == opt, { corr = opt })
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = back,
                        onValueChange = { back = it },
                        label = { Text("બેક / જવાબ / નોંધ (Back)") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("edit_draft_back_input")
                    )
                }

                OutlinedTextField(
                    value = explanation,
                    onValueChange = { explanation = it },
                    label = { Text("સમજૂતી (Explanation)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = topicName,
                    onValueChange = { topicName = it },
                    label = { Text("ટોપિક") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("વિષય:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterPill("None", subjectId == null, { subjectId = null; microthemeId = null })
                    subjects.forEach { s ->
                        FilterPill(s.name, subjectId == s.id, { subjectId = s.id; microthemeId = null })
                    }
                }

                if (subjectMicros.isNotEmpty()) {
                    Text("માઇક્રોથીમ:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterPill("Auto/None", microthemeId == null, { microthemeId = null })
                        subjectMicros.take(20).forEach { m ->
                            FilterPill(m.name.take(24), microthemeId == m.id, { microthemeId = m.id })
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = bookmarked, onCheckedChange = { bookmarked = it })
                    Text("મહત્વપૂર્ણ / Bookmark તરીકે ચિહ્નિત કરો", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        draft.copy(
                            frontText = front.trim(),
                            backText = back.trim(),
                            optionA = optA.trim(),
                            optionB = optB.trim(),
                            optionC = optC.trim(),
                            optionD = optD.trim(),
                            correctOption = corr,
                            explanation = explanation.trim(),
                            topicName = topicName.trim(),
                            subjectId = subjectId,
                            microthemeId = microthemeId,
                            isBookmarked = bookmarked,
                            needsReview = draft.needsReview && (front.contains("[અસ્પષ્ટ]") || back.contains("[અસ્પષ્ટ]"))
                        )
                    )
                },
                modifier = Modifier.testTag("edit_draft_save_btn")
            ) { Text("સાચવો") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}
