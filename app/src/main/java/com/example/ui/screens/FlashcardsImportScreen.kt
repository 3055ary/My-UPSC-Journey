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
import androidx.compose.material.icons.filled.AutoAwesome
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
import com.example.data.importengine.FlashcardCardType
import com.example.data.importengine.InputLanguage
import com.example.data.importengine.OutputLanguage
import com.example.data.importengine.UnifiedFlashcardDraft
import com.example.ui.components.DarkCard
import com.example.ui.components.FilterPill
import com.example.ui.components.ImportSetupConfigPanel
import com.example.ui.components.MultiImageAttachmentStrip
import com.example.ui.components.SplitSourceAndExtractedCard
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.FlashcardsUiState
import java.io.File

@Composable
fun FlashcardsImportScreen(
    state: FlashcardsUiState,
    onBack: () -> Unit,
    onAddSourceUris: (List<Uri>) -> Unit,
    onAddCameraCapture: (File, String) -> Unit,
    onRemoveSource: (String) -> Unit,
    onUpdateConfig: (ExtractionMode, InputLanguage, OutputLanguage, Boolean, Int, Int) -> Unit,
    onToggleCardType: (FlashcardCardType) -> Unit,
    onSelectAllCardTypes: (Boolean) -> Unit,
    onStartImport: () -> Unit,
    onPauseImport: () -> Unit,
    onResumeImport: () -> Unit,
    onCancelImport: () -> Unit,
    onDiscardRecoverable: () -> Unit,
    onUpdateDraft: (UnifiedFlashcardDraft) -> Unit,
    onRemoveDraft: (String) -> Unit,
    onRecheckDraft: (String, ExtractionMode, FlashcardCardType?) -> Unit,
    onChangeDraftLanguage: (String, OutputLanguage) -> Unit,
    onAddAttachmentImages: (String, List<Uri>) -> Unit,
    onAddAttachmentCamera: (String, File) -> Unit,
    onSaveCards: (Boolean, Long?, String) -> Unit,
    onDiscardDrafts: () -> Unit
) {
    val ext = LocalUpscColors.current
    var editingDraft by remember { mutableStateOf<UnifiedFlashcardDraft?>(null) }
    var createNewDeck by remember { mutableStateOf(true) }
    var selectedExistingDeckId by remember { mutableStateOf(state.decks.firstOrNull()?.id) }
    var newDeckTitle by remember { mutableStateOf("") }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "સ્માર્ટ ફ્લેશ કાર્ડ્સ ઇમ્પોર્ટ",
                subtitle = "18 પ્રકાર • PDF / ફોટા • OCR & Direct AI Vision",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("flashcards_import_screen_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ImportSetupConfigPanel(
                    title = "1. સ્રોત, ભાષા અને કાર્ડ પ્રકારો",
                    subtitle = "NCERT, પુસ્તકો, હસ્તલિખિત નોંધો, નકશા અને ડાયાગ્રામમાંથી સ્માર્ટ ફ્લેશ કાર્ડ્સ બનાવો.",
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
                    startButtonLabel = "સ્માર્ટ ફ્લેશ કાર્ડ્સ જનરેટ કરો",
                    startButtonTestTag = "start_unified_flashcard_import_btn",
                    extraConfigContent = {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "કાર્ડ પ્રકારો (${state.selectedCardTypes.size}/18 પસંદ):",
                                style = MaterialTheme.typography.labelLarge,
                                color = ext.lavenderAccent
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = { onSelectAllCardTypes(true) }) { Text("બધા (18)") }
                                TextButton(onClick = { onSelectAllCardTypes(false) }) { Text("મુખ્ય") }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FlashcardCardType.entries.forEach { t ->
                                FilterPill(
                                    label = t.labelGu,
                                    selected = t in state.selectedCardTypes,
                                    onClick = { onToggleCardType(t) },
                                    modifier = Modifier.testTag("card_type_${t.code.lowercase()}")
                                )
                            }
                        }
                    }
                )
            }

            state.lastImportReport?.let { rep ->
                item {
                    DarkCard(accentBorder = ext.emerald) {
                        Text("તાજેતરનો ફ્લેશ કાર્ડ ઇમ્પોર્ટ — ${rep.sourcePdfName}", style = MaterialTheme.typography.titleMedium, color = ext.emerald)
                        Text("સેવ થયેલ કાર્ડ્સ: ${rep.importedCount} • ડુપ્લિકેટ: ${rep.duplicateCount} • ચકાસણી જરૂરી: ${rep.requiringReview}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (state.unifiedDrafts.isNotEmpty()) {
                item {
                    val selectedCount = state.unifiedDrafts.count { it.selected }
                    DarkCard(accentBorder = ext.gold, elevated = true) {
                        Text("પૂર્વાવલોકન અને ડેક પસંદગી (${state.unifiedDrafts.size} કાર્ડ્સ)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "મંજૂરી વગર કોઈ કાર્ડ ડેટાબેઝમાં સેવ થશે નહીં. નકશા, ડાયાગ્રામ અને વ્યાખ્યા ચકાસીને સેવ કરો.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.gold
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterPill("નવો ડેક બનાવો", createNewDeck, { createNewDeck = true })
                            if (state.decks.isNotEmpty()) {
                                FilterPill("હાલના ડેકમાં ઉમેરો", !createNewDeck, {
                                    createNewDeck = false
                                    if (selectedExistingDeckId == null) selectedExistingDeckId = state.decks.firstOrNull()?.id
                                })
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        if (createNewDeck) {
                            OutlinedTextField(
                                value = newDeckTitle,
                                onValueChange = { newDeckTitle = it },
                                label = { Text("નવા ડેકનું નામ (દા.ત. Polity NCERT Ch.3)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("new_imported_deck_name_input")
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                state.decks.forEach { deck ->
                                    FilterPill(deck.title, selectedExistingDeckId == deck.id, { selectedExistingDeckId = deck.id })
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onSaveCards(
                                        true,
                                        if (createNewDeck) null else selectedExistingDeckId,
                                        newDeckTitle
                                    )
                                },
                                enabled = selectedCount > 0,
                                modifier = Modifier.weight(1f).testTag("save_selected_flashcards_btn")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("પસંદ કરેલ સેવ ($selectedCount)")
                            }
                            OutlinedButton(
                                onClick = {
                                    onSaveCards(
                                        false,
                                        if (createNewDeck) null else selectedExistingDeckId,
                                        newDeckTitle
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("બધા સેવ કરો")
                            }
                        }
                        TextButton(onClick = onDiscardDrafts, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = ext.coral)
                            Spacer(Modifier.width(4.dp))
                            Text("પૂર્વાવલોકન રદ કરો", color = ext.coral)
                        }
                    }
                }

                items(state.unifiedDrafts, key = { it.tempId }) { draft ->
                    val typeObj = FlashcardCardType.fromCode(draft.cardType)
                    val subjName = state.subjects.find { it.id == draft.subjectId }?.name ?: "General"
                    SplitSourceAndExtractedCard(
                        selected = draft.selected,
                        onToggleSelect = { onUpdateDraft(draft.copy(selected = it)) },
                        previewImagePath = draft.previewImagePath,
                        sourceFileName = draft.sourceFileName,
                        pageNumber = draft.sourcePageNumber,
                        detectedLanguage = draft.sourceLanguage,
                        outputLanguage = draft.outputLanguage,
                        extractionMode = draft.extractionMode,
                        confidenceLevel = draft.confidenceLevel,
                        needsReview = draft.needsReview || !draft.isVerifiedBySource,
                        unclearNotice = draft.unclearText,
                        onEdit = { editingDraft = draft },
                        onReject = { onRemoveDraft(draft.tempId) },
                        onRecheckOcr = { onRecheckDraft(draft.tempId, ExtractionMode.OCR, null) },
                        onRecheckVision = { onRecheckDraft(draft.tempId, ExtractionMode.WITHOUT_OCR, null) },
                        onChangeLanguage = { lang -> onChangeDraftLanguage(draft.tempId, lang) },
                        onReplacePreviewImage = { newPath ->
                            onUpdateDraft(draft.copy(previewImagePath = newPath))
                        }
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "${typeObj.labelGu} • $subjName",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.cyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (draft.isVerifiedBySource) "• સ્રોત-ચકાસાયેલ ✓" else "• AI સ્પષ્ટતા (Unverified)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (draft.isVerifiedBySource) ext.emerald else ext.gold
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("આગળ (Front): ${draft.frontText}", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(3.dp))
                        Text("પાછળ (Back): ${draft.backText}", style = MaterialTheme.typography.bodySmall)
                        if (draft.shortRevisionText.isNotBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text("ઝડપી રિવિઝન: ${draft.shortRevisionText}", style = MaterialTheme.typography.labelSmall, color = ext.lavenderAccent)
                        }
                        if (draft.originalText.isNotBlank() && draft.originalText != draft.frontText) {
                            Spacer(Modifier.height(3.dp))
                            Text("મૂળ લખાણ: ${draft.originalText.take(120)}", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        }
                        if (draft.aiExplanation.isNotBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text("AI સમજૂતી: ${draft.aiExplanation}", style = MaterialTheme.typography.labelSmall, color = ext.gold)
                        }
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = {
                                onRecheckDraft(
                                    draft.tempId,
                                    if (draft.extractionMode == ExtractionMode.OCR.name) ExtractionMode.OCR else ExtractionMode.WITHOUT_OCR,
                                    typeObj
                                )
                            }
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("કાર્ડ ફરી બનાવો (Regenerate)", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }

    editingDraft?.let { draft ->
        var frontText by remember(draft) { mutableStateOf(draft.frontText) }
        var backText by remember(draft) { mutableStateOf(draft.backText) }
        var shortRev by remember(draft) { mutableStateOf(draft.shortRevisionText) }
        var aiExp by remember(draft) { mutableStateOf(draft.aiExplanation) }
        var selectedType by remember(draft) { mutableStateOf(FlashcardCardType.fromCode(draft.cardType)) }
        var selectedSubjectId by remember(draft) { mutableStateOf(draft.subjectId) }
        var yearText by remember(draft) { mutableStateOf(if (draft.examYear > 0) draft.examYear.toString() else "") }
        val liveDraft = state.unifiedDrafts.find { it.tempId == draft.tempId } ?: draft

        AlertDialog(
            onDismissRequest = { editingDraft = null },
            containerColor = ext.cardElevated,
            title = { Text("ફ્લેશ કાર્ડ સંપાદિત કરો") },
            text = {
                LazyColumn(modifier = Modifier.height(420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Text("કાર્ડનો પ્રકાર:", style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FlashcardCardType.entries.forEach { t ->
                                FilterPill(t.labelGu, selectedType == t, { selectedType = t })
                            }
                        }
                    }
                    item {
                        Text("વિષય:", style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.subjects.forEach { s ->
                                FilterPill(s.name, selectedSubjectId == s.id, { selectedSubjectId = s.id })
                            }
                        }
                    }
                    item { OutlinedTextField(value = frontText, onValueChange = { frontText = it }, label = { Text("આગળ (Front)") }, minLines = 2, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = backText, onValueChange = { backText = it }, label = { Text("પાછળ (Back)") }, minLines = 3, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = shortRev, onValueChange = { shortRev = it }, label = { Text("ઝડપી રિવિઝન લાઇન") }, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = aiExp, onValueChange = { aiExp = it }, label = { Text("AI સમજૂતી (અલગ નોંધ)") }, minLines = 2, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = yearText, onValueChange = { yearText = it }, label = { Text("વર્ષ (વૈકલ્પિક)") }, modifier = Modifier.fillMaxWidth()) }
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
                    onUpdateDraft(
                        liveDraft.copy(
                            cardType = selectedType.code,
                            subjectId = selectedSubjectId,
                            frontText = frontText.trim(),
                            backText = backText.trim(),
                            shortRevisionText = shortRev.trim(),
                            aiExplanation = aiExp.trim(),
                            examYear = yearText.toIntOrNull() ?: liveDraft.examYear,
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
