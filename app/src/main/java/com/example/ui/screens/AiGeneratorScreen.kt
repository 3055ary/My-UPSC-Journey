package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.importengine.ExtractionMode
import com.example.data.importengine.GeneratedItemDraft
import com.example.data.importengine.GeneratorDifficulty
import com.example.data.importengine.GeneratorOutputLang
import com.example.data.importengine.GeneratorTier
import com.example.data.importengine.GeneratorType
import com.example.data.importengine.MediaStorageAndBitmapUtils
import com.example.ui.components.DarkCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.AiGeneratorConfig
import com.example.ui.viewmodel.AiGeneratorUiState
import java.io.File

@Composable
fun AiGeneratorScreen(
    state: AiGeneratorUiState,
    onBack: () -> Unit,
    onAddSourceUris: (List<Uri>) -> Unit,
    onAddCameraCapture: (File) -> Unit,
    onRemoveStagedSource: (String) -> Unit,
    onClearSources: () -> Unit,
    onUpdateConfig: ((AiGeneratorConfig) -> AiGeneratorConfig) -> Unit,
    onStartGeneration: () -> Unit,
    onPauseGeneration: () -> Unit,
    onResumeGeneration: () -> Unit,
    onRetryFailed: () -> Unit,
    onCancelGeneration: () -> Unit,
    onDiscardRecoverable: () -> Unit,
    onUpdateDraft: (GeneratedItemDraft) -> Unit,
    onDeleteDraft: (String) -> Unit,
    onToggleBookmark: (String) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onRegenerateSingle: (String) -> Unit,
    onRegenerateAll: () -> Unit,
    onSaveToFlashcards: (Long?, String) -> Unit,
    onSaveToMcqBank: () -> Unit,
    onOpenFlashcards: () -> Unit,
    onOpenMcqBank: () -> Unit
) {
    val ext = LocalUpscColors.current
    val context = LocalContext.current
    val cfg = state.config

    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var editingDraft by remember { mutableStateOf<GeneratedItemDraft?>(null) }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onAddSourceUris(uris)
    }
    val txtPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onAddSourceUris(uris)
    }
    val fileManagerPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onAddSourceUris(uris)
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) onAddSourceUris(uris)
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val file = pendingCameraFile
        if (saved && file != null && file.exists()) {
            onAddCameraCapture(file)
        }
    }

    val filteredMicros = remember(cfg.selectedSubjectId, state.microthemes) {
        if (cfg.selectedSubjectId == null) emptyList()
        else state.microthemes.filter { it.subjectId == cfg.selectedSubjectId }
    }
    val subjectTopics = remember(cfg.selectedSubjectId, state.topics) {
        if (cfg.selectedSubjectId == null) state.topics.take(10)
        else state.topics.filter { it.subjectId == cfg.selectedSubjectId }
    }

    val selectedCount = state.drafts.count { it.selected }
    val selectedMcqCount = state.drafts.count { it.selected && (it.isMcq || (it.optionA.isNotBlank() && it.optionB.isNotBlank())) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "AI Flashcard & MCQ Generator",
                subtitle = "PDF • ફોટા • કેમેરા • ટેક્સ્ટ • Standard & Advanced (ટોકન-મુક્ત)",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Token-Free Transparency Banner
            item {
                DarkCard(accentBorder = ext.emerald, elevated = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ext.emerald, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Standard & Advanced બંને મોડ સંપૂર્ણપણે ફ્રી • કોઈ In-App Token નથી",
                                style = MaterialTheme.typography.titleSmall,
                                color = ext.emerald,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "7 જનરેશન પ્રકારો, OCR + Direct AI Vision + Auto મોડ અને સીધું Flashcards / MCQ Bank સેવિંગ.",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                    }
                }
            }

            // Crash / Pause Recovery Banner
            state.recoverableJob?.let { job ->
                item {
                    DarkCard(accentBorder = ext.gold, elevated = true) {
                        Text("અધૂરો AI Generator સત્ર મળ્યો", style = MaterialTheme.typography.titleSmall, color = ext.gold)
                        Text(
                            "${job.sourceSummary} (${job.completedPages}/${job.totalPages} ભાગ પૂર્ણ)",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onResumeGeneration,
                                modifier = Modifier.weight(1f).testTag("generator_resume_recoverable_btn")
                            ) { Text("ચાલુ રાખો") }
                            OutlinedButton(
                                onClick = onDiscardRecoverable,
                                modifier = Modifier.weight(1f)
                            ) { Text("રદ કરો") }
                        }
                    }
                }
            }

            // Section 1: Inputs (Direct Text + Files)
            item {
                DarkCard(elevated = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("1. અભ્યાસ સામગ્રી ઇનપુટ કરો", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (cfg.directInputText.isNotBlank() || state.stagedSources.isNotEmpty()) {
                            TextButton(onClick = onClearSources) { Text("સાફ કરો", color = ext.coral) }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = cfg.directInputText,
                        onValueChange = { txt -> onUpdateConfig { it.copy(directInputText = txt) } },
                        label = { Text("નોંધ, લેખ, NCERT ફકરો અથવા વિષય અહીં ટાઇપ/પેસ્ટ કરો") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("generator_direct_text_input")
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                            modifier = Modifier.weight(1f).testTag("generator_upload_pdf_btn")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDFs")
                        }
                        Button(
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ext.brightViolet),
                            modifier = Modifier.weight(1f).testTag("generator_upload_photo_btn")
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ફોટા")
                        }
                        Button(
                            onClick = { txtPicker.launch(arrayOf("text/plain")) },
                            colors = ButtonDefaults.buttonColors(containerColor = ext.primaryPurple),
                            modifier = Modifier.weight(1f).testTag("generator_upload_txt_btn")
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
                            modifier = Modifier.weight(1f).testTag("generator_upload_camera_btn")
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("કેમેરા")
                        }
                        OutlinedButton(
                            onClick = { fileManagerPicker.launch(arrayOf("application/pdf", "image/*", "text/plain")) },
                            modifier = Modifier.weight(1f).testTag("generator_upload_file_btn")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ફાઇલ મેનેજર")
                        }
                    }

                    if (state.isPreparingFiles) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    if (state.stagedSources.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        state.stagedSources.forEach { src ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ext.cardSurface)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(src.fileName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${src.fileType} • ${src.totalPages} પૃષ્ઠ • ${src.formattedSize}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textMuted
                                    )
                                }
                                IconButton(onClick = { onRemoveStagedSource(src.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "ફાઇલ દૂર કરો", tint = ext.coral, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        if (state.stagedSources.size == 1 && (state.stagedSources.first().fileType == "PDF" || state.stagedSources.first().fileType == "TXT")) {
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = cfg.pageRangeSpec,
                                onValueChange = { rng -> onUpdateConfig { it.copy(pageRangeSpec = rng) } },
                                label = { Text("પેજ રેન્જ (દા.ત. All અથવા 1-3, 5)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // Section 2: 7 Generation Types & Tier Settings
            item {
                DarkCard {
                    Text("2. શું જનરેટ કરવું છે? (7 પ્રકાર)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GeneratorType.entries.forEach { gType ->
                            FilterPill(
                                label = gType.labelGu,
                                selected = cfg.generatorType == gType,
                                onClick = { onUpdateConfig { it.copy(generatorType = gType) } },
                                modifier = Modifier.testTag("generator_type_${gType.code}")
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("AI જનરેશન મોડ (કોઈ Token નહીં):", style = MaterialTheme.typography.labelLarge, color = ext.lavenderAccent)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GeneratorTier.entries.forEach { tier ->
                            val selected = cfg.generationTier == tier
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onUpdateConfig { it.copy(generationTier = tier) } }
                                    .testTag("generator_tier_${tier.code}"),
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) ext.primaryPurple.copy(alpha = 0.25f) else ext.cardSurface,
                                border = BorderStroke(1.dp, if (selected) ext.brightViolet else ext.cardBorder)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(tier.labelGu, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                                    Text(tier.descGu, style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text("Extraction મોડ (PDF/ફોટા માટે):", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExtractionMode.entries.forEach { mode ->
                            FilterPill(
                                label = mode.labelGu,
                                selected = cfg.extractionMode == mode,
                                onClick = { onUpdateConfig { it.copy(extractionMode = mode) } },
                                modifier = Modifier.testTag("generator_extraction_${mode.name}")
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text("આઉટપુટ ભાષા અને કઠિનતા:", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GeneratorOutputLang.entries.forEach { lang ->
                            FilterPill(
                                label = lang.label,
                                selected = cfg.outputLang == lang,
                                onClick = { onUpdateConfig { it.copy(outputLang = lang) } },
                                modifier = Modifier.testTag("generator_lang_${lang.code}")
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GeneratorDifficulty.entries.forEach { diff ->
                            FilterPill(
                                label = diff.labelGu,
                                selected = cfg.difficulty == diff,
                                onClick = { onUpdateConfig { it.copy(difficulty = diff) } },
                                modifier = Modifier.testTag("generator_diff_${diff.code}")
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("આઇટમ્સની સંખ્યા: ${cfg.count}", style = MaterialTheme.typography.titleSmall)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(5, 10, 15, 20).forEach { preset ->
                                FilterPill("$preset", cfg.count == preset, { onUpdateConfig { it.copy(count = preset) } })
                            }
                            IconButton(
                                onClick = { onUpdateConfig { it.copy(count = (it.count - 1).coerceAtLeast(1)) } },
                                modifier = Modifier.testTag("generator_count_minus")
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "ઘટાડો")
                            }
                            IconButton(
                                onClick = { onUpdateConfig { it.copy(count = (it.count + 1).coerceAtMost(30)) } },
                                modifier = Modifier.testTag("generator_count_plus")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "વધારો")
                            }
                        }
                    }
                }
            }

            // Section 3: Subject, Topic & Microtheme Mapping + Generate CTA
            item {
                DarkCard {
                    Text("3. વિષય, ટોપિક & માઇક્રોથીમ ટેગિંગ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterPill("Auto-Detect", cfg.selectedSubjectId == null, {
                            onUpdateConfig { it.copy(selectedSubjectId = null, selectedMicrothemeId = null) }
                        })
                        state.subjects.forEach { s ->
                            FilterPill(
                                label = s.name,
                                selected = cfg.selectedSubjectId == s.id,
                                onClick = { onUpdateConfig { it.copy(selectedSubjectId = s.id, selectedMicrothemeId = null) } }
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = cfg.selectedTopicName,
                        onValueChange = { t -> onUpdateConfig { it.copy(selectedTopicName = t) } },
                        label = { Text("ટોપિક નામ (વૈકલ્પિક)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("generator_topic_input")
                    )

                    if (subjectTopics.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            subjectTopics.take(12).forEach { topic ->
                                FilterPill(
                                    label = topic.name,
                                    selected = cfg.selectedTopicName.equals(topic.name, ignoreCase = true),
                                    onClick = { onUpdateConfig { it.copy(selectedTopicName = topic.name) } }
                                )
                            }
                        }
                    }

                    if (filteredMicros.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("માઇક્રોથીમ પસંદ કરો:", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterPill("Auto", cfg.selectedMicrothemeId == null, { onUpdateConfig { it.copy(selectedMicrothemeId = null) } })
                            filteredMicros.take(20).forEach { m ->
                                FilterPill(
                                    label = m.name.take(26),
                                    selected = cfg.selectedMicrothemeId == m.id,
                                    onClick = { onUpdateConfig { it.copy(selectedMicrothemeId = m.id) } }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    if (!state.progress.isRunning) {
                        Button(
                            onClick = onStartGeneration,
                            colors = ButtonDefaults.buttonColors(containerColor = ext.brightViolet),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("generator_start_btn")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "AI Generate કરો (${cfg.count} ${cfg.generatorType.labelEn})",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LinearProgressIndicator(
                                progress = { state.progress.progressFraction },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50))
                            )
                            Text(
                                "${state.progress.statusMessage} (${state.progress.completedUnits}/${state.progress.totalUnits})",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.cyan
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onPauseGeneration,
                                    modifier = Modifier.weight(1f).testTag("generator_pause_btn")
                                ) {
                                    Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Pause")
                                }
                                OutlinedButton(
                                    onClick = onCancelGeneration,
                                    modifier = Modifier.weight(1f).testTag("generator_cancel_btn")
                                ) {
                                    Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Cancel")
                                }
                            }
                        }
                    }

                    if (!state.progress.isRunning && state.progress.canResume) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onResumeGeneration,
                                modifier = Modifier.weight(1f).testTag("generator_resume_btn")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Resume")
                            }
                            if (state.progress.failedUnits.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = onRetryFailed,
                                    modifier = Modifier.weight(1f).testTag("generator_retry_btn")
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Retry નિષ્ફળ (${state.progress.failedUnits.size})")
                                }
                            }
                        }
                    }

                    state.progress.errorMessage?.let { err ->
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ext.coral.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, ext.coral.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth().testTag("generator_error_banner")
                        ) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = ext.coral, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(err, style = MaterialTheme.typography.bodySmall, color = ext.coral)
                            }
                        }
                    }
                }
            }

            // Section 4: Generated Drafts Management & Save Controls
            if (state.drafts.isEmpty() && !state.progress.isRunning) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.Style,
                        title = "AI Generator તૈયાર છે",
                        subtitle = "ઉપર લખાણ પેસ્ટ કરો અથવા PDF/TXT/ફોટો પસંદ કરી 7 માંથી કોઈપણ પ્રકારના ફ્લેશકાર્ડ્સ કે MCQ જનરેટ કરો."
                    )
                }
            } else if (state.drafts.isNotEmpty()) {
                item {
                    DarkCard(accentBorder = ext.brightViolet, elevated = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "જનરેટ થયેલ આઇટમ્સ (${state.drafts.size}) • પસંદ: $selectedCount",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(
                                onClick = { onSelectAll(selectedCount < state.drafts.size) }
                            ) {
                                Text(if (selectedCount < state.drafts.size) "બધા પસંદ" else "પસંદ હટાવો")
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Text("ફ્લેશકાર્ડ ડેક પસંદ કરો:", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterPill("નવો ડેક બનાવો", cfg.selectedDeckId == null, { onUpdateConfig { it.copy(selectedDeckId = null) } })
                            state.decks.forEach { d ->
                                FilterPill(d.title, cfg.selectedDeckId == d.id, { onUpdateConfig { it.copy(selectedDeckId = d.id) } })
                            }
                        }

                        if (cfg.selectedDeckId == null) {
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = cfg.customDeckTitle,
                                onValueChange = { t -> onUpdateConfig { it.copy(customDeckTitle = t) } },
                                label = { Text("નવા ડેકનું નામ") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onSaveToFlashcards(cfg.selectedDeckId, cfg.customDeckTitle) },
                                colors = ButtonDefaults.buttonColors(containerColor = ext.emerald),
                                modifier = Modifier.weight(1f).testTag("generator_save_flashcards_btn")
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Flashcards (${selectedCount})", color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = onSaveToMcqBank,
                                enabled = selectedMcqCount > 0,
                                modifier = Modifier.weight(1f).testTag("generator_save_mcqs_btn")
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("MCQ Bank ($selectedMcqCount)", fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = onRegenerateAll,
                            enabled = !state.progress.isRunning,
                            modifier = Modifier.fillMaxWidth().testTag("generator_regenerate_all_btn")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("બધા ફરી જનરેટ કરો (Regenerate All)")
                        }

                        state.lastSavedSummary?.let { savedMsg ->
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ext.emerald, modifier = Modifier.size(16.dp))
                                Text(savedMsg, style = MaterialTheme.typography.labelMedium, color = ext.emerald, modifier = Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = onOpenFlashcards) {
                                    Text("Flashcards ખોલો")
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(14.dp))
                                }
                                TextButton(onClick = onOpenMcqBank) {
                                    Text("MCQ Bank ખોલો")
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }

                items(state.drafts, key = { it.tempId }) { draft ->
                    GeneratedItemDraftCard(
                        draft = draft,
                        isRegenerating = state.regeneratingItemId == draft.tempId,
                        onToggleSelect = { onToggleSelect(draft.tempId) },
                        onToggleBookmark = { onToggleBookmark(draft.tempId) },
                        onEdit = { editingDraft = draft },
                        onRegenerate = { onRegenerateSingle(draft.tempId) },
                        onDelete = { onDeleteDraft(draft.tempId) }
                    )
                }
            }
        }
    }

    editingDraft?.let { draft ->
        AiGeneratorDraftEditDialog(
            draft = draft,
            subjects = state.subjects,
            microthemes = state.microthemes,
            onDismiss = { editingDraft = null },
            onSave = { updated ->
                onUpdateDraft(updated)
                editingDraft = null
            }
        )
    }
}

@Composable
private fun GeneratedItemDraftCard(
    draft: GeneratedItemDraft,
    isRegenerating: Boolean,
    onToggleSelect: () -> Unit,
    onToggleBookmark: () -> Unit,
    onEdit: () -> Unit,
    onRegenerate: () -> Unit,
    onDelete: () -> Unit
) {
    val ext = LocalUpscColors.current
    val genType = GeneratorType.fromCode(draft.generatorType)

    DarkCard(
        accentBorder = when {
            draft.needsReview -> ext.gold
            draft.isSaved -> ext.emerald
            else -> null
        },
        modifier = Modifier.testTag("generator_draft_card_${draft.tempId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Checkbox(checked = draft.selected, onCheckedChange = { onToggleSelect() })
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(6.dp), color = ext.primaryPurple.copy(alpha = 0.25f)) {
                            Text(
                                genType.labelEn,
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.lavenderAccent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(draft.difficulty, style = MaterialTheme.typography.labelSmall, color = ext.cyan)
                        if (draft.needsReview) {
                            Surface(shape = RoundedCornerShape(6.dp), color = ext.gold.copy(alpha = 0.2f)) {
                                Text(
                                    "[અસ્પષ્ટ] Review",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.gold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (draft.isSaved) {
                            Text("સેવ ✓", style = MaterialTheme.typography.labelSmall, color = ext.emerald)
                        }
                    }
                    Text(
                        "${draft.sourceFileName} • પૃષ્ઠ ${draft.sourcePageNumber}" +
                            if (draft.topicName.isNotBlank()) " • ${draft.topicName}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted
                    )
                }
            }
            IconButton(onClick = onToggleBookmark, modifier = Modifier.testTag("draft_bookmark_${draft.tempId}")) {
                Icon(
                    imageVector = if (draft.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = "Bookmark",
                    tint = if (draft.isBookmarked) ext.gold else ext.textMuted
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(draft.frontText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(6.dp))

        if (draft.isMcq && draft.optionA.isNotBlank()) {
            listOf(
                "A" to draft.optionA,
                "B" to draft.optionB,
                "C" to draft.optionC,
                "D" to draft.optionD
            ).filter { it.second.isNotBlank() }.forEach { (letter, text) ->
                val isCorrect = letter.equals(draft.correctOption, ignoreCase = true)
                Text(
                    text = "($letter) $text" + if (isCorrect) " ✓" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isCorrect) ext.emerald else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (isCorrect) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
            if (draft.explanation.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text("સમજૂતી: ${draft.explanation}", style = MaterialTheme.typography.bodySmall, color = ext.lavenderAccent)
            }
        } else {
            Text(draft.backText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            if (draft.explanation.isNotBlank() && draft.explanation != draft.backText) {
                Spacer(Modifier.height(4.dp))
                Text("સમજૂતી: ${draft.explanation}", style = MaterialTheme.typography.labelSmall, color = ext.lavenderAccent)
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onEdit,
                modifier = Modifier.weight(1f).testTag("draft_edit_${draft.tempId}")
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Edit")
            }
            OutlinedButton(
                onClick = onRegenerate,
                enabled = !isRegenerating,
                modifier = Modifier.weight(1f).testTag("draft_regen_${draft.tempId}")
            ) {
                if (isRegenerating) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                }
                Spacer(Modifier.width(4.dp))
                Text("Regenerate")
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("draft_delete_${draft.tempId}")
            ) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = ext.coral)
            }
        }
    }
}
