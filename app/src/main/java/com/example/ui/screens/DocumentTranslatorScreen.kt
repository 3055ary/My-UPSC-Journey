package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.TerminologyEntryEntity
import com.example.data.db.TranslatedDocumentEntity
import com.example.data.importengine.MediaStorageAndBitmapUtils
import com.example.data.translator.DocumentTranslatorEngine
import com.example.data.translator.LayoutPreservationMode
import com.example.data.translator.TerminologySeedData
import com.example.data.translator.TranslationQualityStatus
import com.example.data.translator.TranslatorExtractionMode
import com.example.data.translator.TranslatorInputLang
import com.example.data.translator.TranslatorOutputLang
import com.example.ui.components.DarkCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.TranslatorSetupConfig
import com.example.ui.viewmodel.TranslatorUiState
import java.io.File

@Composable
fun DocumentTranslatorScreen(
    state: TranslatorUiState,
    onBack: () -> Unit,
    onOpenDocumentViewer: (Long) -> Unit,
    onAddSourceUris: (List<Uri>) -> Unit,
    onAddCameraCapture: (File) -> Unit,
    onRemoveStagedSource: (String) -> Unit,
    onUpdateConfig: ((TranslatorSetupConfig) -> TranslatorSetupConfig) -> Unit,
    onRequestStartTranslation: () -> Unit,
    onConfirmAiConsent: () -> Unit,
    onDismissConsentDialog: () -> Unit,
    onPauseTranslation: () -> Unit,
    onResumeTranslation: () -> Unit,
    onRetryFailedPages: () -> Unit,
    onCancelTranslation: () -> Unit,
    onDiscardRecoverable: () -> Unit,
    onRenameDocument: (TranslatedDocumentEntity, String) -> Unit,
    onMoveDocument: (TranslatedDocumentEntity, String, String) -> Unit,
    onToggleBookmark: (TranslatedDocumentEntity) -> Unit,
    onDeleteDocumentWithMode: (TranslatedDocumentEntity, String) -> Unit,
    onUpsertDictionaryEntry: (Long, String, String, String, Boolean) -> Unit,
    onDeleteDictionaryEntry: (TerminologyEntryEntity) -> Unit
) {
    val ext = LocalUpscColors.current
    val context = LocalContext.current

    var selectedTab by remember { mutableStateOf("TRANSLATE") } // TRANSLATE, LIBRARY, DICTIONARY
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    // Library filters & dialogs
    var libraryQuery by remember { mutableStateOf("") }
    var libraryFilterSubject by remember { mutableStateOf("ALL") }
    var libraryBookmarkedOnly by remember { mutableStateOf(false) }
    var docToRename by remember { mutableStateOf<TranslatedDocumentEntity?>(null) }
    var docToMove by remember { mutableStateOf<TranslatedDocumentEntity?>(null) }
    var docToDelete by remember { mutableStateOf<TranslatedDocumentEntity?>(null) }

    // Dictionary filters & dialogs
    var dictQuery by remember { mutableStateOf("") }
    var dictSubjectFilter by remember { mutableStateOf("ALL") }
    var editingTerm by remember { mutableStateOf<TerminologyEntryEntity?>(null) }
    var showTermDialog by remember { mutableStateOf(false) }

    // Launchers
    val multiPdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onAddSourceUris(uris)
    }
    val txtFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onAddSourceUris(uris)
    }
    val fileManagerPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onAddSourceUris(uris)
    }
    val photoGalleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) onAddSourceUris(uris)
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val f = pendingCameraFile
        if (saved && f != null && f.exists()) {
            onAddCameraCapture(f)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "AI Document Translator",
                subtitle = "Smart Gujarati Translation • OCR / Vision / Auto",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Top navigation tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterPill(
                    label = "અનુવાદ",
                    selected = selectedTab == "TRANSLATE",
                    onClick = { selectedTab = "TRANSLATE" },
                    modifier = Modifier.weight(1f).testTag("translator_tab_translate")
                )
                FilterPill(
                    label = "દસ્તાવેજો (${state.documents.size})",
                    selected = selectedTab == "LIBRARY",
                    onClick = { selectedTab = "LIBRARY" },
                    modifier = Modifier.weight(1f).testTag("translator_tab_library")
                )
                FilterPill(
                    label = "શબ્દકોશ (${state.terminology.size})",
                    selected = selectedTab == "DICTIONARY",
                    onClick = { selectedTab = "DICTIONARY" },
                    modifier = Modifier.weight(1f).testTag("translator_tab_dictionary")
                )
            }

            when (selectedTab) {
                "TRANSLATE" -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Crash-recovery banner
                        state.recoverableJob?.let { job ->
                            item {
                                DarkCard(accentBorder = ext.gold, elevated = true) {
                                    Text("અધૂરો અનુવાદ સત્ર મળ્યું", style = MaterialTheme.typography.titleSmall, color = ext.gold)
                                    Text(
                                        text = "${job.sourceSummary} (${job.completedPages}/${job.totalPages} પૃષ્ઠ પૂર્ણ)",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = onResumeTranslation, modifier = Modifier.weight(1f)) {
                                            Text("ચાલુ રાખો")
                                        }
                                        OutlinedButton(onClick = onDiscardRecoverable, modifier = Modifier.weight(1f)) {
                                            Text("રદ કરો")
                                        }
                                    }
                                }
                            }
                        }

                        // Upload Options Card
                        item {
                            DarkCard(elevated = true) {
                                Text("1. દસ્તાવેજ અપલોડ કરો (PDF / TXT / ફોટા / કેમેરા)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "1-કોલમ, 2-કોલમ, ટેબલ, .txt ટેક્સ્ટ ફાઇલ, NCERT, UPSC/GPSC પેપર & સ્કેન કરેલી PDF સપોર્ટેડ",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.textMuted
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { multiPdfPicker.launch(arrayOf("application/pdf")) },
                                        modifier = Modifier.weight(1f).testTag("translator_upload_pdf_btn")
                                    ) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("PDFs")
                                    }
                                    Button(
                                        onClick = {
                                            photoGalleryPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = ext.brightViolet),
                                        modifier = Modifier.weight(1f).testTag("translator_upload_photo_btn")
                                    ) {
                                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("ફોટા")
                                    }
                                    Button(
                                        onClick = { txtFilePicker.launch(arrayOf("text/plain")) },
                                        colors = ButtonDefaults.buttonColors(containerColor = ext.primaryPurple),
                                        modifier = Modifier.weight(1f).testTag("translator_upload_txt_btn")
                                    ) {
                                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(".TXT")
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val (file, uri) = MediaStorageAndBitmapUtils.createCameraCaptureFileAndUri(context)
                                            pendingCameraFile = file
                                            cameraLauncher.launch(uri)
                                        },
                                        modifier = Modifier.weight(1f).testTag("translator_upload_camera_btn")
                                    ) {
                                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("કેમેરા")
                                    }
                                    OutlinedButton(
                                        onClick = { fileManagerPicker.launch(arrayOf("application/pdf", "image/*", "text/plain")) },
                                        modifier = Modifier.weight(1f).testTag("translator_upload_files_btn")
                                    ) {
                                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("ફાઇલ મેનેજર")
                                    }
                                }
                            }
                        }

                        // Staged File Preview Card
                        if (state.stagedSources.isNotEmpty()) {
                            item {
                                val totalRawPages = state.stagedSources.sumOf { it.totalPages }
                                val selectedPageCount = if (state.stagedSources.size == 1 && state.stagedSources.first().fileType == "PDF") {
                                    DocumentTranslatorEngine.parsePageRange(state.config.pageRangeSpec, totalRawPages).size
                                } else totalRawPages

                                DarkCard(accentBorder = ext.cyan) {
                                    Text("2. અપલોડ પૂર્વાવલોકન (Document Preview)", style = MaterialTheme.typography.titleSmall, color = ext.cyan)
                                    Spacer(Modifier.height(6.dp))
                                    state.stagedSources.forEach { src ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(src.fileName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "${src.fileType} • ${src.totalPages} પેજ • ${src.formattedSize} • ભાષા: ${src.detectedLanguageHint}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ext.textMuted
                                                )
                                            }
                                            IconButton(onClick = { onRemoveStagedSource(src.id) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "દૂર કરો", tint = ext.coral, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "અંદાજિત પ્રક્રિયા: $selectedPageCount પૃષ્ઠ • મોડ: ${state.config.extractionMode.labelEn} • Gemini Cloud AI (સંમતિ જરૂરી)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.lavenderAccent
                                    )
                                }
                            }
                        }

                        // Translation Settings & Mode Configuration
                        item {
                            DarkCard {
                                Text("3. અનુવાદ મોડ, ભાષા & લેઆઉટ સેટિંગ્સ", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))

                                Text("એક્સ્ટ્રેક્શન મોડ:", style = MaterialTheme.typography.labelMedium, color = ext.lavenderAccent)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TranslatorExtractionMode.entries.forEach { m ->
                                        FilterPill(
                                            label = m.labelGu,
                                            selected = state.config.extractionMode == m,
                                            onClick = { onUpdateConfig { it.copy(extractionMode = m) } }
                                        )
                                    }
                                }

                                Spacer(Modifier.height(6.dp))
                                Text("ઇનપુટ ભાષા (મૂળ):", style = MaterialTheme.typography.labelMedium, color = ext.lavenderAccent)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TranslatorInputLang.entries.forEach { l ->
                                        FilterPill(
                                            label = l.label,
                                            selected = state.config.inputLang == l,
                                            onClick = { onUpdateConfig { it.copy(inputLang = l) } }
                                        )
                                    }
                                }

                                Spacer(Modifier.height(6.dp))
                                Text("આઉટપુટ ભાષા (અનુવાદ):", style = MaterialTheme.typography.labelMedium, color = ext.lavenderAccent)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TranslatorOutputLang.entries.forEach { l ->
                                        FilterPill(
                                            label = l.label,
                                            selected = state.config.outputLang == l,
                                            onClick = { onUpdateConfig { it.copy(outputLang = l) } }
                                        )
                                    }
                                }

                                Spacer(Modifier.height(6.dp))
                                Text("UPSC વિષય (પરિભાષા શબ્દકોશ માટે):", style = MaterialTheme.typography.labelMedium, color = ext.lavenderAccent)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TerminologySeedData.allSubjectCategories.forEach { subj ->
                                        FilterPill(
                                            label = subj,
                                            selected = state.config.subjectCategory == subj,
                                            onClick = { onUpdateConfig { it.copy(subjectCategory = subj) } }
                                        )
                                    }
                                }

                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = state.config.pageRangeSpec,
                                    onValueChange = { txt -> onUpdateConfig { it.copy(pageRangeSpec = txt) } },
                                    label = { Text("પેજ રેન્જ (દા.ત. All અથવા 1-5, 8)") },
                                    modifier = Modifier.fillMaxWidth().testTag("translator_page_range_input"),
                                    singleLine = true
                                )

                                Spacer(Modifier.height(8.dp))
                                Text("પેજ લેઆઉટ જાળવણી:", style = MaterialTheme.typography.labelMedium, color = ext.lavenderAccent)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LayoutPreservationMode.entries.forEach { lm ->
                                        FilterPill(
                                            label = lm.labelGu,
                                            selected = state.config.layoutMode == lm,
                                            onClick = { onUpdateConfig { it.copy(layoutMode = lm) } }
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("BOTH PAGE – Original + Gujarati", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text("મૂળ પેજ અને ગુજરાતી પેજ બંને સાથે બતાવો & સાચવો", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                                    }
                                    Switch(
                                        checked = state.config.bothPageMode,
                                        onCheckedChange = { checked -> onUpdateConfig { it.copy(bothPageMode = checked) } }
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("કૌંસમાં અંગ્રેજી પારિભાષિક શબ્દ", style = MaterialTheme.typography.bodyMedium)
                                        Text("દા.ત. મૂળભૂત અધિકારો (Fundamental Rights)", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                                    }
                                    Switch(
                                        checked = state.config.keepEnglishParentheses,
                                        onCheckedChange = { checked -> onUpdateConfig { it.copy(keepEnglishParentheses = checked) } }
                                    )
                                }

                                Spacer(Modifier.height(10.dp))
                                Button(
                                    onClick = onRequestStartTranslation,
                                    enabled = !state.progress.isRunning && !state.isPreparingFiles,
                                    modifier = Modifier.fillMaxWidth().testTag("translator_start_btn")
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (state.isPreparingFiles) "ફાઇલો તૈયાર થઈ રહી છે..." else "ગુજરાતી અનુવાદ શરૂ કરો")
                                }
                            }
                        }

                        // Progress / Active Translation Status Card
                        if (state.progress.totalPages > 0 || state.progress.statusMessage.isNotBlank()) {
                            item {
                                val p = state.progress
                                DarkCard(accentBorder = if (p.errorMessage != null) ext.coral else ext.emerald, elevated = true) {
                                    Text("પ્રગતિ (Page-by-Page Translation)", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(6.dp))
                                    LinearProgressIndicator(
                                        progress = { p.progressFraction },
                                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                                        color = ext.emerald
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "પૂર્ણ: ${p.completedPages}/${p.totalPages} • બાકી: ${p.remainingPages} • મોડ: ${p.currentModeUsed}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ext.cyan
                                    )
                                    if (p.statusMessage.isNotBlank()) {
                                        Text(p.statusMessage, style = MaterialTheme.typography.bodySmall)
                                    }
                                    p.errorMessage?.let { err ->
                                        Text(err, style = MaterialTheme.typography.bodySmall, color = ext.coral)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (p.isRunning) {
                                            OutlinedButton(onClick = onPauseTranslation, modifier = Modifier.weight(1f)) {
                                                Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("રોકો")
                                            }
                                            OutlinedButton(onClick = onCancelTranslation, modifier = Modifier.weight(1f)) {
                                                Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("રદ")
                                            }
                                        } else {
                                            if (p.canResume) {
                                                Button(onClick = onResumeTranslation, modifier = Modifier.weight(1f)) {
                                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("ફરી શરૂ")
                                                }
                                            }
                                            if (p.failedPages.isNotEmpty()) {
                                                Button(onClick = onRetryFailedPages, modifier = Modifier.weight(1f)) {
                                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("નિષ્ફળ (${p.failedPages.size})")
                                                }
                                            }
                                        }
                                        if (p.documentId > 0L) {
                                            Button(
                                                onClick = { onOpenDocumentViewer(p.documentId) },
                                                colors = ButtonDefaults.buttonColors(containerColor = ext.emerald),
                                                modifier = Modifier.weight(1f).testTag("translator_open_viewer_btn")
                                            ) {
                                                Text("દસ્તાવેજ ખોલો", color = Color.Black)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                "LIBRARY" -> {
                    val filteredDocs = remember(state.documents, libraryQuery, libraryFilterSubject, libraryBookmarkedOnly) {
                        state.documents.filter { doc ->
                            val matchesQ = libraryQuery.isBlank() ||
                                doc.title.contains(libraryQuery, ignoreCase = true) ||
                                doc.sourceFileName.contains(libraryQuery, ignoreCase = true) ||
                                doc.subjectCategory.contains(libraryQuery, ignoreCase = true)
                            val matchesSubj = libraryFilterSubject == "ALL" || doc.subjectCategory == libraryFilterSubject
                            val matchesBm = !libraryBookmarkedOnly || doc.isBookmarked
                            matchesQ && matchesSubj && matchesBm
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            OutlinedTextField(
                                value = libraryQuery,
                                onValueChange = { libraryQuery = it },
                                label = { Text("દસ્તાવેજ અથવા વિષય શોધો") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                modifier = Modifier.fillMaxWidth().testTag("translator_library_search")
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterPill("બધા", libraryFilterSubject == "ALL" && !libraryBookmarkedOnly, {
                                    libraryFilterSubject = "ALL"
                                    libraryBookmarkedOnly = false
                                })
                                FilterPill("બુકમાર્ક ⭐", libraryBookmarkedOnly, { libraryBookmarkedOnly = !libraryBookmarkedOnly })
                                state.documents.map { it.subjectCategory }.distinct().forEach { subj ->
                                    FilterPill(subj, libraryFilterSubject == subj, {
                                        libraryFilterSubject = if (libraryFilterSubject == subj) "ALL" else subj
                                    })
                                }
                            }
                        }

                        if (filteredDocs.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Default.Translate,
                                    title = "હજુ કોઈ અનુવાદિત દસ્તાવેજ નથી",
                                    subtitle = "'અનુવાદ' ટેબમાં જઈ PDF અથવા ફોટો અપલોડ કરો — તે અહીં ઓફલાઇન વાંચન માટે સેવ થશે."
                                )
                            }
                        } else {
                            items(filteredDocs, key = { it.id }) { doc ->
                                val quality = TranslationQualityStatus.fromName(doc.qualitySummary)
                                DarkCard(
                                    onClick = { onOpenDocumentViewer(doc.id) },
                                    elevated = true,
                                    modifier = Modifier.testTag("translated_doc_card_${doc.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(doc.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text(
                                                "${doc.subjectCategory} • ${doc.folderName} • ${doc.translatedPageCount}/${doc.totalPages} પૃષ્ઠ",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ext.textMuted
                                            )
                                        }
                                        IconButton(onClick = { onToggleBookmark(doc) }) {
                                            Icon(
                                                imageVector = if (doc.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                                contentDescription = "બુકમાર્ક",
                                                tint = if (doc.isBookmarked) ext.gold else ext.textMuted
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        StatusBadgeChip(
                                            text = quality.labelGu,
                                            color = if (quality.isWarning) ext.gold else ext.emerald
                                        )
                                        if (doc.hasOriginal) StatusBadgeChip("Original ✓", ext.cyan)
                                        if (doc.hasTranslated) StatusBadgeChip("Gujarati PDF/Text ✓", ext.brightViolet)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(onClick = { onOpenDocumentViewer(doc.id) }, modifier = Modifier.weight(1f)) {
                                            Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("ખોલો")
                                        }
                                        IconButton(onClick = { docToRename = doc }) {
                                            Icon(Icons.Default.Edit, contentDescription = "નામ બદલો", tint = ext.lavenderAccent)
                                        }
                                        IconButton(onClick = { docToMove = doc }) {
                                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "ફોલ્ડર બદલો", tint = ext.cyan)
                                        }
                                        IconButton(onClick = { docToDelete = doc }) {
                                            Icon(Icons.Default.Delete, contentDescription = "કાઢી નાખો", tint = ext.coral)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                "DICTIONARY" -> {
                    val filteredTerms = remember(state.terminology, dictQuery, dictSubjectFilter) {
                        state.terminology.filter { entry ->
                            val matchesQ = dictQuery.isBlank() ||
                                entry.englishTerm.contains(dictQuery, ignoreCase = true) ||
                                entry.gujaratiTerm.contains(dictQuery, ignoreCase = true)
                            val matchesS = dictSubjectFilter == "ALL" || entry.subjectCategory == dictSubjectFilter
                            matchesQ && matchesS
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("UPSC / GPSC ગુજરાતી પરિભાષા શબ્દકોશ", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Button(
                                    onClick = {
                                        editingTerm = null
                                        showTermDialog = true
                                    },
                                    modifier = Modifier.testTag("add_dictionary_term_btn")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("ઉમેરો")
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = dictQuery,
                                onValueChange = { dictQuery = it },
                                label = { Text("અંગ્રેજી કે ગુજરાતી શબ્દ શોધો") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterPill("બધા વિષયો", dictSubjectFilter == "ALL", { dictSubjectFilter = "ALL" })
                                TerminologySeedData.allSubjectCategories.forEach { subj ->
                                    FilterPill(subj, dictSubjectFilter == subj, {
                                        dictSubjectFilter = if (dictSubjectFilter == subj) "ALL" else subj
                                    })
                                }
                            }
                        }

                        items(filteredTerms, key = { it.id }) { entry ->
                            DarkCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.englishTerm, style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                                        Text(entry.gujaratiTerm, style = MaterialTheme.typography.bodyMedium, color = ext.emerald)
                                        Text(
                                            "${entry.subjectCategory} • કૌંસમાં English: ${if (entry.includeEnglishInParentheses) "હા" else "ના"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.textMuted
                                        )
                                    }
                                    Row {
                                        IconButton(onClick = {
                                            editingTerm = entry
                                            showTermDialog = true
                                        }) {
                                            Icon(Icons.Default.Edit, contentDescription = "સંપાદિત કરો", tint = ext.lavenderAccent)
                                        }
                                        IconButton(onClick = { onDeleteDictionaryEntry(entry) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "કાઢી નાખો", tint = ext.coral)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Explicit AI Consent Dialog
    if (state.showConsentDialog) {
        AlertDialog(
            onDismissRequest = onDismissConsentDialog,
            containerColor = ext.cardElevated,
            title = { Text("AI અનુવાદ ગોપનીયતા અને સંમતિ") },
            text = {
                Text(
                    "તમે પસંદ કરેલ PDF/ફોટો પૃષ્ઠો ઉચ્ચ-ગુણવત્તાવાળા ગુજરાતી અનુવાદ માટે સુરક્ષિત Firebase Gemini AI પર મોકલવામાં આવશે.\n\n" +
                        "• કોઈ API કી એપમાં સંગ્રહિત નથી\n" +
                        "• પ્રોસેસિંગ બાદ કામચલાઉ કેશ ફાઇલો આપોઆપ ભૂંસી નાખવામાં આવશે\n" +
                        "• તમે ગમે ત્યારે રોકી કે રદ કરી શકો છો"
                )
            },
            confirmButton = {
                Button(onClick = onConfirmAiConsent, modifier = Modifier.testTag("translator_consent_accept_btn")) {
                    Text("સંમતિ આપો & શરૂ કરો")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissConsentDialog) { Text("રદ કરો") }
            }
        )
    }

    // Rename Document Dialog
    docToRename?.let { doc ->
        var newName by remember(doc.id) { mutableStateOf(doc.title) }
        AlertDialog(
            onDismissRequest = { docToRename = null },
            containerColor = ext.cardElevated,
            title = { Text("દસ્તાવેજનું નામ બદલો") },
            text = {
                OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("નવું નામ") }, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(onClick = {
                    onRenameDocument(doc, newName)
                    docToRename = null
                }) { Text("સાચવો") }
            },
            dismissButton = { TextButton(onClick = { docToRename = null }) { Text("રદ") } }
        )
    }

    // Move Folder Dialog
    docToMove?.let { doc ->
        var folderInput by remember(doc.id) { mutableStateOf(doc.folderName) }
        var subjInput by remember(doc.id) { mutableStateOf(doc.subjectCategory) }
        AlertDialog(
            onDismissRequest = { docToMove = null },
            containerColor = ext.cardElevated,
            title = { Text("ફોલ્ડર અને વિષયમાં ખસેડો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = folderInput, onValueChange = { folderInput = it }, label = { Text("ફોલ્ડર નામ") }, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TerminologySeedData.allSubjectCategories.forEach { s ->
                            FilterPill(s, subjInput == s, { subjInput = s })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onMoveDocument(doc, folderInput, subjInput)
                    docToMove = null
                }) { Text("ખસેડો") }
            },
            dismissButton = { TextButton(onClick = { docToMove = null }) { Text("રદ") } }
        )
    }

    // Granular Delete Dialog (Original vs Translated vs Both)
    docToDelete?.let { doc ->
        AlertDialog(
            onDismissRequest = { docToDelete = null },
            containerColor = ext.cardElevated,
            title = { Text("શું કાઢી નાખવું છે?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("\"${doc.title}\" માટે કાઢી નાખવાનો વિકલ્પ પસંદ કરો:")
                    OutlinedButton(
                        onClick = {
                            onDeleteDocumentWithMode(doc, "ORIGINAL_ONLY")
                            docToDelete = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("1. માત્ર મૂળ ફાઇલ (Original Only)") }
                    OutlinedButton(
                        onClick = {
                            onDeleteDocumentWithMode(doc, "TRANSLATED_ONLY")
                            docToDelete = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("2. માત્ર અનુવાદિત ફાઇલો (Translated Only)") }
                    Button(
                        onClick = {
                            onDeleteDocumentWithMode(doc, "BOTH")
                            docToDelete = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ext.coral),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("3. મૂળ અને અનુવાદિત બંને (Both)") }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { docToDelete = null }) { Text("રદ કરો") } }
        )
    }

    // Add / Edit Dictionary Entry Dialog
    if (showTermDialog) {
        val current = editingTerm
        var subj by remember(current) { mutableStateOf(current?.subjectCategory ?: state.config.subjectCategory) }
        var en by remember(current) { mutableStateOf(current?.englishTerm.orEmpty()) }
        var gu by remember(current) { mutableStateOf(current?.gujaratiTerm.orEmpty()) }
        var paren by remember(current) { mutableStateOf(current?.includeEnglishInParentheses ?: true) }
        AlertDialog(
            onDismissRequest = { showTermDialog = false },
            containerColor = ext.cardElevated,
            title = { Text(if (current == null) "નવો પરિભાષા શબ્દ ઉમેરો" else "શબ્દ સુધારો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TerminologySeedData.allSubjectCategories.forEach { s ->
                            FilterPill(s, subj == s, { subj = s })
                        }
                    }
                    OutlinedTextField(value = en, onValueChange = { en = it }, label = { Text("English Term") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = gu, onValueChange = { gu = it }, label = { Text("ગુજરાતી અર્થ") }, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("કૌંસમાં English રાખો")
                        Switch(checked = paren, onCheckedChange = { paren = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpsertDictionaryEntry(current?.id ?: 0L, subj, en, gu, paren)
                    showTermDialog = false
                }) { Text("સાચવો") }
            },
            dismissButton = { TextButton(onClick = { showTermDialog = false }) { Text("રદ કરો") } }
        )
    }
}

@Composable
private fun StatusBadgeChip(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
