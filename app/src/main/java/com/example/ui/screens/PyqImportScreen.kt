package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.importengine.ExtractionMode
import com.example.data.importengine.InputLanguage
import com.example.data.importengine.OutputLanguage
import com.example.data.importengine.UnifiedPyqDraft
import com.example.ui.components.DarkCard
import com.example.ui.components.FilterPill
import com.example.ui.components.ImportSetupConfigPanel
import com.example.ui.components.MultiImageAttachmentStrip
import com.example.ui.components.SplitSourceAndExtractedCard
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.PyqModuleUiState
import java.io.File

@Composable
fun PyqImportScreen(
    state: PyqModuleUiState,
    onBack: () -> Unit,
    onAddSourceUris: (List<Uri>) -> Unit,
    onAddCameraCapture: (File, String) -> Unit,
    onRemoveSource: (String) -> Unit,
    onUpdateConfig: (ExtractionMode, InputLanguage, OutputLanguage, Boolean, Int, Int) -> Unit,
    onStartImport: () -> Unit,
    onPauseImport: () -> Unit,
    onResumeImport: () -> Unit,
    onCancelImport: () -> Unit,
    onDiscardRecoverable: () -> Unit,
    onUpdateDraft: (UnifiedPyqDraft) -> Unit,
    onRemoveDraft: (String) -> Unit,
    onRecheckDraft: (String, ExtractionMode) -> Unit,
    onChangeDraftLanguage: (String, OutputLanguage) -> Unit,
    onAddAttachmentImages: (String, List<Uri>) -> Unit,
    onAddAttachmentCamera: (String, File) -> Unit,
    onApproveAndSave: (Boolean) -> Unit,
    onDiscardDrafts: () -> Unit
) {
    val ext = LocalUpscColors.current
    var editingDraft by remember { mutableStateOf<UnifiedPyqDraft?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "AI PYQ ઇમ્પોર્ટ સિસ્ટમ",
                subtitle = "PDF / ફોટા • OCR & Direct AI Vision • બહુભાષી",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("pyq_import_screen_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ImportSetupConfigPanel(
                    title = "1. સ્રોત અને ભાષા સેટિંગ્સ (PDF + Photos)",
                    subtitle = "1-કોલમ, 2-કોલમ, મિક્સ્ડ, NCERT, UPSC/GPSC અને હસ્તલિખિત નોંધો સપોર્ટ.",
                    stagedSources = state.stagedSources,
                    extractionMode = state.extractionMode,
                    inputLanguage = state.inputLanguage,
                    outputLanguage = state.outputLanguage,
                    fullPdf = state.fullPdf,
                    pageStart = state.pageStart,
                    pageEnd = state.pageEnd,
                    progressState = state.unifiedProgress,
                    recoverableJob = state.recoverableJob,
                    onAddSourceUris = onAddSourceUris,
                    onAddCameraCapture = onAddCameraCapture,
                    onRemoveSource = onRemoveSource,
                    onUpdateConfig = onUpdateConfig,
                    onStartImport = onStartImport,
                    onPauseImport = onPauseImport,
                    onResumeImport = onResumeImport,
                    onCancelImport = onCancelImport,
                    onDiscardRecoverable = onDiscardRecoverable,
                    startButtonLabel = "PYQ નિષ્કર્ષણ અને વિશ્લેષણ શરૂ કરો",
                    startButtonTestTag = "start_unified_pyq_import_btn"
                )
            }

            state.lastReport?.let { rep ->
                item {
                    DarkCard(accentBorder = ext.emerald) {
                        Text(
                            "તાજેતરનો ઇમ્પોર્ટ રિપોર્ટ — ${rep.sourcePdfName}",
                            style = MaterialTheme.typography.titleMedium,
                            color = ext.emerald
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("કુલ શોધાયેલ: ${rep.totalDetected} • મોડ: ${rep.extractionMode}")
                        Text("ચકાસણી જરૂરી: ${rep.requiringReview} • નિષ્ફળ પૃષ્ઠો: ${rep.failedPagesCsv.ifBlank { "0" }}")
                        Text("ડુપ્લિકેટ અવગણેલા: ${rep.duplicateCount}")
                        Text("Room DB માં સેવ થયા: ${rep.importedCount}", fontWeight = FontWeight.Bold, color = ext.emerald)
                    }
                }
            }

            if (state.unifiedDrafts.isNotEmpty()) {
                item {
                    val selectedCount = state.unifiedDrafts.count { it.selected }
                    val dupCount = state.unifiedDrafts.count { it.isDuplicate }
                    val reviewCount = state.unifiedDrafts.count { it.needsReview }
                    DarkCard(accentBorder = ext.gold, elevated = true) {
                        Text(
                            "પૂર્વાવલોકન અને ચકાસણી (${state.unifiedDrafts.size} પ્રશ્નો)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            "પસંદ કરેલ: $selectedCount • ચકાસણી જરૂરી: $reviewCount • ડુપ્લિકેટ: $dupCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.cyan
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "તમારી મંજૂરી વગર કોઈ પ્રશ્ન ડેટાબેઝમાં સેવ થશે નહીં.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.gold
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onApproveAndSave(true) },
                                enabled = selectedCount > 0,
                                modifier = Modifier.weight(1f).testTag("save_selected_pyqs_btn")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("પસંદ કરેલ સેવ ($selectedCount)")
                            }
                            OutlinedButton(
                                onClick = { onApproveAndSave(false) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("બધા સેવ કરો")
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        TextButton(onClick = onDiscardDrafts, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = ext.coral)
                            Spacer(Modifier.width(4.dp))
                            Text("પૂર્વાવલોકન રદ કરો", color = ext.coral)
                        }
                    }
                }

                items(state.unifiedDrafts, key = { it.tempId }) { draft ->
                    val subjName = state.subjects.find { it.id == draft.subjectId }?.name ?: "General"
                    val unclearMsg = buildList {
                        addAll(draft.unclearSegments)
                        if (draft.isDuplicate) add(draft.duplicateReason.ifBlank { "ડુપ્લિકેટ પ્રશ્ન" })
                    }.joinToString(" • ")

                    SplitSourceAndExtractedCard(
                        selected = draft.selected,
                        onToggleSelect = { onUpdateDraft(draft.copy(selected = it)) },
                        previewImagePath = draft.previewImagePath,
                        sourceFileName = draft.sourcePdfName,
                        pageNumber = draft.sourcePageNumber,
                        detectedLanguage = draft.originalLanguage,
                        outputLanguage = draft.outputLanguage,
                        extractionMode = draft.extractionMode,
                        confidenceLevel = draft.confidenceLevel,
                        needsReview = draft.needsReview,
                        unclearNotice = unclearMsg,
                        onEdit = { editingDraft = draft },
                        onReject = { onRemoveDraft(draft.tempId) },
                        onRecheckOcr = { onRecheckDraft(draft.tempId, ExtractionMode.OCR) },
                        onRecheckVision = { onRecheckDraft(draft.tempId, ExtractionMode.WITHOUT_OCR) },
                        onChangeLanguage = { lang -> onChangeDraftLanguage(draft.tempId, lang) },
                        onReplacePreviewImage = { newPath ->
                            onUpdateDraft(draft.copy(previewImagePath = newPath))
                        }
                    ) {
                        Text(
                            text = "${draft.examName} ${if (draft.examYear > 0) draft.examYear else ""} • $subjName • ${draft.questionType}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.cyan
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(draft.questionText, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(4.dp))
                        if (draft.optionA.isNotBlank()) Text("(A) ${draft.optionA}", style = MaterialTheme.typography.bodySmall)
                        if (draft.optionB.isNotBlank()) Text("(B) ${draft.optionB}", style = MaterialTheme.typography.bodySmall)
                        if (draft.optionC.isNotBlank()) Text("(C) ${draft.optionC}", style = MaterialTheme.typography.bodySmall)
                        if (draft.optionD.isNotBlank()) Text("(D) ${draft.optionD}", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "સત્તાવાર જવાબ: ${draft.officialAnswerOption.ifBlank { "નથી (Not Verified)" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (draft.officialAnswerOption.isNotBlank()) ext.emerald else ext.gold
                            )
                            if (draft.aiSuggestedOption.isNotBlank()) {
                                Text(
                                    text = "AI સૂચન: ${draft.aiSuggestedOption}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.lavenderAccent
                                )
                            }
                        }
                        if (draft.originalText.isNotBlank() && draft.originalText != draft.questionText) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "મૂળ લખાણ: ${draft.originalText.take(140)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                        if (draft.attachedImagePaths.isNotEmpty()) {
                            Text(
                                text = "જોડેલી છબીઓ: ${draft.attachedImagePaths.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.cyan
                            )
                        }
                    }
                }
            }

            if (state.importReports.isNotEmpty()) {
                item {
                    Text("પાછલા ઇમ્પોર્ટ રિપોર્ટ્સ (${state.importReports.size})", style = MaterialTheme.typography.titleMedium)
                }
                items(state.importReports.take(8), key = { it.id }) { rep ->
                    DarkCard {
                        Text("${rep.sourcePdfName} [${rep.importTarget} • ${rep.extractionMode}]", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "આયાત: ${rep.importedCount} • ડુપ્લિકેટ: ${rep.duplicateCount} • ચકાસણી: ${rep.requiringReview}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                }
            }
        }
    }

    editingDraft?.let { draft ->
        var examName by remember(draft) { mutableStateOf(draft.examName) }
        var yearText by remember(draft) { mutableStateOf(if (draft.examYear > 0) draft.examYear.toString() else "") }
        var paper by remember(draft) { mutableStateOf(draft.paper) }
        var selectedSubjectId by remember(draft) { mutableStateOf(draft.subjectId) }
        var selectedMicroIds by remember(draft) { mutableStateOf(draft.suggestedMicrothemeIds.toSet()) }
        var qText by remember(draft) { mutableStateOf(draft.questionText) }
        var optA by remember(draft) { mutableStateOf(draft.optionA) }
        var optB by remember(draft) { mutableStateOf(draft.optionB) }
        var optC by remember(draft) { mutableStateOf(draft.optionC) }
        var optD by remember(draft) { mutableStateOf(draft.optionD) }
        var officialAns by remember(draft) { mutableStateOf(draft.officialAnswerOption) }
        var expText by remember(draft) { mutableStateOf(draft.explanation) }
        var sourceBook by remember(draft) { mutableStateOf(draft.sourceBook) }

        val liveDraft = state.unifiedDrafts.find { it.tempId == draft.tempId } ?: draft

        AlertDialog(
            onDismissRequest = { editingDraft = null },
            containerColor = ext.cardElevated,
            title = { Text("PYQ પૂર્વાવલોકન સંપાદિત કરો") },
            text = {
                LazyColumn(modifier = Modifier.height(420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(value = examName, onValueChange = { examName = it }, label = { Text("પરીક્ષા") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = yearText, onValueChange = { yearText = it }, label = { Text("વર્ષ") }, modifier = Modifier.weight(1f))
                        }
                    }
                    item { OutlinedTextField(value = paper, onValueChange = { paper = it }, label = { Text("પેપર") }, modifier = Modifier.fillMaxWidth()) }
                    item {
                        Text("વિષય:", style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.subjects.forEach { s ->
                                FilterPill(s.name, selectedSubjectId == s.id, { selectedSubjectId = s.id })
                            }
                        }
                    }
                    item {
                        val micros = if (selectedSubjectId != null) state.microthemes.filter { it.subjectId == selectedSubjectId } else state.microthemes.take(20)
                        Text("માઇક્રોથીમ્સ (${selectedMicroIds.size} પસંદ):", style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            micros.forEach { m ->
                                val isSel = m.id in selectedMicroIds
                                FilterPill(
                                    label = m.name.take(26),
                                    selected = isSel,
                                    onClick = {
                                        selectedMicroIds = if (isSel) selectedMicroIds - m.id else selectedMicroIds + m.id
                                    }
                                )
                            }
                        }
                    }
                    item { OutlinedTextField(value = qText, onValueChange = { qText = it }, label = { Text("પ્રશ્ન") }, minLines = 3, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = optA, onValueChange = { optA = it }, label = { Text("(A)") }, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = optB, onValueChange = { optB = it }, label = { Text("(B)") }, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = optC, onValueChange = { optC = it }, label = { Text("(C)") }, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = optD, onValueChange = { optD = it }, label = { Text("(D)") }, modifier = Modifier.fillMaxWidth()) }
                    item {
                        Text("સત્તાવાર જવાબ (Official Answer Key):", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterPill("નથી", officialAns.isBlank(), { officialAns = "" })
                            listOf("A", "B", "C", "D").forEach { o ->
                                FilterPill(o, officialAns.equals(o, true), { officialAns = o })
                            }
                        }
                    }
                    item { OutlinedTextField(value = expText, onValueChange = { expText = it }, label = { Text("સમજૂતી / NCERT સંદર્ભ") }, minLines = 2, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = sourceBook, onValueChange = { sourceBook = it }, label = { Text("સ્રોત પુસ્તક / પ્રકરણ") }, modifier = Modifier.fillMaxWidth()) }
                    item {
                        MultiImageAttachmentStrip(
                            imagePaths = liveDraft.attachedImagePaths,
                            onAddImages = { uris -> onAddAttachmentImages(draft.tempId, uris) },
                            onCaptureCamera = { file, _ -> onAddAttachmentCamera(draft.tempId, file) },
                            onReplaceImage = { idx, newPath ->
                                val list = liveDraft.attachedImagePaths.toMutableList()
                                if (idx in list.indices) list[idx] = newPath
                                onUpdateDraft(liveDraft.copy(attachedImagePaths = list))
                            },
                            onRemoveImage = { idx ->
                                val list = liveDraft.attachedImagePaths.toMutableList()
                                if (idx in list.indices) list.removeAt(idx)
                                onUpdateDraft(liveDraft.copy(attachedImagePaths = list))
                            }
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleanAns = officialAns.trim()
                    onUpdateDraft(
                        liveDraft.copy(
                            examName = examName.trim().ifBlank { "UPSC" },
                            examYear = yearText.toIntOrNull() ?: liveDraft.examYear,
                            paper = paper.trim(),
                            subjectId = selectedSubjectId,
                            suggestedMicrothemeIds = selectedMicroIds.toList(),
                            questionText = qText.trim(),
                            optionA = optA.trim(),
                            optionB = optB.trim(),
                            optionC = optC.trim(),
                            optionD = optD.trim(),
                            officialAnswerOption = cleanAns,
                            explanation = expText.trim(),
                            sourceBook = sourceBook.trim(),
                            verificationStatus = if (cleanAns.isNotBlank()) "VERIFIED" else "NOT_VERIFIED",
                            needsReview = false,
                            selected = true
                        )
                    )
                    editingDraft = null
                }) { Text("અપડેટ કરો") }
            },
            dismissButton = { TextButton(onClick = { editingDraft = null }) { Text("રદ કરો") } }
        )
    }
}
