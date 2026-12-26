package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.firebase.GeminiDirectFallbackClient
import com.example.ui.components.GeminiApiKeyDialog
import com.example.data.pyqimport.DraftStatus
import com.example.data.pyqimport.DuplicateResolution
import com.example.data.pyqimport.ExtraOptionItem
import com.example.data.pyqimport.ImportFieldDefaults
import com.example.data.pyqimport.OfflineExamCategory
import com.example.data.pyqimport.OfflineImportTab
import com.example.data.pyqimport.OfflinePyqDraft
import com.example.data.pyqimport.OfflineQuestionType
import com.example.ui.components.DarkCard
import com.example.ui.components.EditorChoiceChips
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.solutionMethodStarters
import com.example.ui.components.MultiImageAttachmentStrip
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.PyqModuleUiState
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PyqImportScreen(
    state: PyqModuleUiState,
    onBack: () -> Unit,
    onSelectTab: (OfflineImportTab) -> Unit,
    onSetStatusFilter: (DraftStatus?) -> Unit,
    onAddPdfUris: (List<Uri>) -> Unit,
    onRemovePdfSource: (String) -> Unit,
    onUpdatePdfConfig: (Boolean, Int, Int, String) -> Unit,
    onUpdatePdfDefaults: (ImportFieldDefaults) -> Unit = {},
    onExtractPdfs: () -> Unit,
    onUpdateBulkInputs: (String, Boolean, String, String, String) -> Unit,
    onCleanBulkText: () -> Unit,
    onParseBulkText: () -> Unit,
    onUpdateStructuredInputs: (String, String, String) -> Unit,
    onLoadStructuredSample: () -> Unit,
    onLoadStructuredTextFile: (Uri) -> Unit = {},
    onParseStructuredBulk: () -> Unit,
    onStructureWithAiUnlimited: () -> Unit = {},
    onUpdateDraft: (OfflinePyqDraft) -> Unit,
    onRemoveDraft: (String) -> Unit,
    onSelectAllDrafts: (Boolean) -> Unit,
    onSetDuplicateResolution: (String, DuplicateResolution) -> Unit,
    onAddAttachmentImages: (String, List<Uri>) -> Unit,
    onAddAttachmentCamera: (String, File) -> Unit,
    onSaveSelectedDrafts: () -> Unit,
    onDiscardDrafts: () -> Unit,
    onResumeRecoverableJob: () -> Unit,
    onDiscardRecoverableJob: () -> Unit,
    onExtractPdfsVerbatim: () -> Unit = {},
    onExtractImagesVerbatim: (List<Uri>) -> Unit = {},
    onSetVerbatimForceVision: (Boolean) -> Unit = {},
    onSetVerbatimAutoClassify: (Boolean) -> Unit = {},
    onCancelBatch: () -> Unit = {},
    onRestartPdfScan: (String) -> Unit = {},
    onOpenTranslator: () -> Unit = {},
    onOpenMainsEvaluator: (paper: String, question: String, topic: String, maxMarks: Double, wordLimit: Int) -> Unit = { _, _, _, _, _ -> },
    onSelectStage: (String) -> Unit = {}
) {
    val ext = LocalUpscColors.current
    val context = LocalContext.current
    val off = state.offlineImport
    var editingDraft by remember { mutableStateOf<OfflinePyqDraft?>(null) }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var hasDirectApiKey by remember { mutableStateOf(GeminiDirectFallbackClient.hasUserApiKey(context)) }

    if (showApiKeyDialog) {
        GeminiApiKeyDialog(
            onDismiss = { showApiKeyDialog = false },
            onSaved = { saved -> hasDirectApiKey = saved }
        )
    }

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onAddPdfUris(uris)
    }

    val textFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onLoadStructuredTextFile(uri)
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 15)
    ) { uris ->
        if (uris.isNotEmpty()) onExtractImagesVerbatim(uris)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "PYQ Import Center",
                subtitle = "AI સચોટ PDF/Photo → PYQ • ઓફલાઇન બલ્ક • સ્ટ્રક્ચર્ડ ઇમ્પોર્ટ",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showApiKeyDialog = true }) {
                        Icon(
                            Icons.Default.VpnKey,
                            contentDescription = "Gemini API Key",
                            tint = if (hasDirectApiKey) ext.emerald else ext.textMuted
                        )
                    }
                    IconButton(onClick = onOpenTranslator) {
                        Icon(Icons.Default.Translate, contentDescription = "Document Translator", tint = ext.emerald)
                    }
                }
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
                StageFilterSelector(state.stageFilter, onSelectStage, testTagPrefix = "import_stage")
            }

            // 5-Mode Tab Bar (FlowRow so all tabs stay immediately visible without scrolling)
            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OfflineImportTab.entries.forEach { tab ->
                        val countBadge = if (tab == OfflineImportTab.PREVIEW_EDIT && off.offlineDrafts.isNotEmpty()) {
                            " (${off.offlineDrafts.size})"
                        } else ""
                        FilterPill(
                            label = "${tab.labelGu}$countBadge",
                            selected = off.activeImportTab == tab,
                            onClick = { onSelectTab(tab) },
                            modifier = Modifier.testTag("offline_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }

            // Crash Recovery Card
            off.recoverableOfflineJob?.let { job ->
                item {
                    DarkCard(accentBorder = ext.gold) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Restore, contentDescription = null, tint = ext.gold)
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("અધૂરો ઇમ્પોર્ટ બેચ મળ્યો", style = MaterialTheme.typography.titleSmall, color = ext.gold)
                                Text(
                                    "${job.sourceSummary} • ${job.totalPages} પ્રશ્નો (${job.extractionMode})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textMuted
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onResumeRecoverableJob, modifier = Modifier.weight(1f)) {
                                Text("પુનઃસ્થાપિત કરો")
                            }
                            OutlinedButton(onClick = onDiscardRecoverableJob, modifier = Modifier.weight(1f)) {
                                Text("કાઢી નાખો")
                            }
                        }
                    }
                }
            }

            // Live Batch Progress Bar
            if (off.batchProgress.isRunning) {
                item {
                    DarkCard(accentBorder = ext.cyan) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                off.batchProgress.phaseLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = ext.cyan,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onCancelBatch) {
                                Text("રદ કરો", color = ext.coral)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { off.batchProgress.fraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${off.batchProgress.processed} / ${off.batchProgress.total}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                }
            }

            // Last Report Banner
            state.lastReport?.let { rep ->
                item {
                    DarkCard(accentBorder = ext.emerald) {
                        Text(
                            "તાજેતરનો ઇમ્પોર્ટ રિપોર્ટ — ${rep.sourcePdfName}",
                            style = MaterialTheme.typography.titleMedium,
                            color = ext.emerald
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("કુલ પાર્સ: ${rep.totalDetected} • મોડ: ${rep.extractionMode}")
                        Text("ડુપ્લિકેટ અવગણેલા: ${rep.duplicateCount} • ચકાસણી બાકી: ${rep.requiringReview}")
                        Text(
                            "Room DB માં સેવ થયા: ${rep.importedCount}",
                            fontWeight = FontWeight.Bold,
                            color = ext.emerald
                        )
                    }
                }
            }

            when (off.activeImportTab) {
                // =============================================================
                // MODE 0: AI VERBATIM EXACT PDF / PHOTO -> PYQ EXTRACTOR
                // =============================================================
                OfflineImportTab.AI_VERBATIM_PDF -> {
                    item {
                        DarkCard(elevated = true, accentBorder = ext.gold.copy(alpha = 0.6f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ext.gold, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "AI સચોટ (Exact Verbatim) PDF / Photo → PYQ",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "PDF કે ફોટામાંથી પ્રશ્નો, વિધાનો (1/2/3), જોડકાં અને વિકલ્પો (A–E) અક્ષરેઅક્ષર જેવું છે તેવું જ લખાણ કાઢીને PYQ બનાવે છે — કોઈ ભાષાંતર કે ફેરફાર વગર! સ્કેન કરેલી અને ગુજરાતી/હિન્દી PDF માટે Vision OCR આપોઆપ ચાલે છે.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textMuted
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                                    modifier = Modifier.weight(1f).testTag("pick_verbatim_pdf_btn")
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("PDF પસંદ કરો")
                                }
                                OutlinedButton(
                                    onClick = {
                                        imagePicker.launch(
                                            androidx.activity.result.PickVisualMediaRequest(
                                                ActivityResultContracts.PickVisualMedia.ImageOnly
                                            )
                                        )
                                    },
                                    enabled = !off.batchProgress.isRunning,
                                    modifier = Modifier.weight(1f).testTag("pick_verbatim_photo_btn")
                                ) {
                                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("ફોટો સ્કેન")
                                }
                            }

                            if (off.pdfSources.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                off.pdfSources.forEach { src ->
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        color = ext.cardSurface,
                                        border = BorderStroke(1.dp, ext.cardBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(src.displayName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${src.pageCount} પૃષ્ઠો • Max 50 MB", style = MaterialTheme.typography.labelSmall, color = ext.cyan)
                                                val resume = off.verbatimResume[src.id]
                                                if (resume != null && resume.hasProgress) {
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        "⏸ અધૂરું સ્કેન — પૃષ્ઠ ${resume.donePages}/${resume.totalPages} સાચવેલા, પૃષ્ઠ ${resume.nextPage} થી આગળ બાકી",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = ext.gold
                                                    )
                                                    TextButton(
                                                        onClick = { onRestartPdfScan(src.id) },
                                                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                                                        modifier = Modifier.heightIn(min = 24.dp).testTag("restart_pdf_scan_${src.id}")
                                                    ) {
                                                        Text("શરૂઆતથી સ્કેન કરો", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                                                    }
                                                }
                                            }
                                            IconButton(onClick = { onRemovePdfSource(src.id) }) {
                                                Icon(Icons.Default.Close, contentDescription = "દૂર કરો", tint = ext.coral)
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            Text("પરીક્ષા શ્રેણી:", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val examOpts = if (state.exams.isNotEmpty()) {
                                    state.exams.map { it.shortCode.ifBlank { it.name } to it.name }
                                } else {
                                    OfflineExamCategory.entries.map { it.code to it.label }
                                }
                                examOpts.forEach { (code, label) ->
                                    FilterPill(
                                        label = label,
                                        selected = off.pdfExamCategory.equals(code, ignoreCase = true) || off.pdfExamCategory.equals(label, ignoreCase = true),
                                        onClick = { onUpdatePdfConfig(off.pdfFullMode, off.pdfStartPage, off.pdfEndPage, code) }
                                    )
                                }
                            }

                            // Prefill metadata stamped onto EVERY question this PDF/photo
                            // extraction creates. Blank fields never auto-fill anything;
                            // the preview dialog still edits per question afterwards.
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "ડિફોલ્ટ માહિતી — બનાવાયેલા બધા પ્રશ્નોમાં આપોઆપ (ખાલી છોડો તો નહીં ઉમેરાય):",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ext.textMuted
                            )
                            Spacer(Modifier.height(6.dp))
                            val dflt = off.pdfDefaults
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = if (dflt.year > 0) dflt.year.toString() else "",
                                    onValueChange = {
                                        onUpdatePdfDefaults(
                                            dflt.copy(year = it.filter(Char::isDigit).take(4).toIntOrNull() ?: 0)
                                        )
                                    },
                                    label = { Text("વર્ષ") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = dflt.paper,
                                    onValueChange = { onUpdatePdfDefaults(dflt.copy(paper = it)) },
                                    label = { Text("પેપર") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.4f)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = dflt.source,
                                onValueChange = { onUpdatePdfDefaults(dflt.copy(source = it)) },
                                label = { Text("સોર્સ") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            Text("વિષય:", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterPill(
                                    label = "નહીં",
                                    selected = dflt.subjectId == null,
                                    onClick = { onUpdatePdfDefaults(dflt.copy(subjectId = null)) }
                                )
                                state.subjects.forEach { s ->
                                    FilterPill(
                                        label = s.name,
                                        selected = dflt.subjectId == s.id,
                                        onClick = {
                                            onUpdatePdfDefaults(
                                                dflt.copy(subjectId = if (dflt.subjectId == s.id) null else s.id)
                                            )
                                        }
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            if (dflt.subjectId != null) {
                                val micros = state.microthemes.filter { it.subjectId == dflt.subjectId }
                                Text(
                                    text = "માઇક્રોથીમ (${dflt.microthemeIds.size}):",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    micros.forEach { m ->
                                        val isSel = m.id in dflt.microthemeIds
                                        FilterPill(
                                            label = m.name.take(26),
                                            selected = isSel,
                                            onClick = {
                                                onUpdatePdfDefaults(
                                                    dflt.copy(
                                                        microthemeIds = if (isSel) dflt.microthemeIds - m.id
                                                        else dflt.microthemeIds + m.id
                                                    )
                                                )
                                            }
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "માઇક્રોથીમ માટે ઉપર વિષય પસંદ કરો",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textMuted
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            EditorChoiceChips(
                                label = "પ્રશ્ન પ્રકાર (બધામાં):",
                                options = (OfflineQuestionType.entries.map { it.code } + dflt.questionType)
                                    .filter { it.isNotBlank() }.distinct(),
                                selected = if (dflt.questionType.isBlank()) emptySet() else setOf(dflt.questionType),
                                multi = false,
                                display = PyqAnalysisLogic::questionTypeLabel,
                                onToggle = { code ->
                                    onUpdatePdfDefaults(
                                        dflt.copy(questionType = if (dflt.questionType == code) "" else code)
                                    )
                                },
                                onAdd = { text -> onUpdatePdfDefaults(dflt.copy(questionType = text)) },
                                addPlaceholder = "નવો પ્રકાર"
                            )
                            Spacer(Modifier.height(8.dp))
                            EditorChoiceChips(
                                label = "કેવી રીતે સોલ્વ કરવું (બધામાં):",
                                options = (solutionMethodStarters +
                                    state.questions.map { it.solutionMethod }.filter { it.isNotBlank() } +
                                    dflt.solutionMethod).filter { it.isNotBlank() }.distinct(),
                                selected = if (dflt.solutionMethod.isBlank()) emptySet() else setOf(dflt.solutionMethod),
                                multi = false,
                                display = { it },
                                onToggle = { method ->
                                    onUpdatePdfDefaults(
                                        dflt.copy(solutionMethod = if (dflt.solutionMethod == method) "" else method)
                                    )
                                },
                                onAdd = { text -> onUpdatePdfDefaults(dflt.copy(solutionMethod = text)) },
                                addPlaceholder = "નવી રીત"
                            )

                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("બધા પૃષ્ઠો (Max 30 / બેચ)", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = off.pdfFullMode,
                                    onCheckedChange = { onUpdatePdfConfig(it, off.pdfStartPage, off.pdfEndPage, off.pdfExamCategory) }
                                )
                            }
                            if (!off.pdfFullMode) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = off.pdfStartPage.toString(),
                                        onValueChange = { onUpdatePdfConfig(false, it.toIntOrNull() ?: 1, off.pdfEndPage, off.pdfExamCategory) },
                                        label = { Text("શરૂ પૃષ્ઠ") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = off.pdfEndPage.toString(),
                                        onValueChange = { onUpdatePdfConfig(false, off.pdfStartPage, it.toIntOrNull() ?: 10, off.pdfExamCategory) },
                                        label = { Text("અંત પૃષ્ઠ") },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Force Vision OCR (બધા પેજ)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "બંધ હોય તો PDF નું ટેક્સ્ટ વપરાય; ટેક્સ્ટ લેયર બગડેલું (જૂનું ફોન્ટ) હોય તો એ પેજ આપોઆપ Vision OCR થી વંચાય.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textMuted
                                    )
                                }
                                Switch(
                                    checked = off.verbatimForceVision,
                                    onCheckedChange = onSetVerbatimForceVision
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth().testTag("verbatim_auto_classify_row"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("AI ઓટો વિષય અને પ્રશ્ન પ્રકાર", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "ચાલુ કરો તો દરેક પ્રશ્નના વિષયવસ્તુ પ્રમાણે વિષય, માઈક્રોથીમ (topic) અને પ્રશ્નનો પ્રકાર આપોઆપ ભરાશે. બંધ હોય તો જેમ છે તેમ જ.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textMuted
                                    )
                                }
                                Switch(
                                    checked = off.verbatimAutoClassify,
                                    onCheckedChange = onSetVerbatimAutoClassify,
                                    modifier = Modifier.testTag("verbatim_auto_classify_switch")
                                )
                            }

                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = onExtractPdfsVerbatim,
                                enabled = off.pdfSources.isNotEmpty() && !off.batchProgress.isRunning,
                                modifier = Modifier.fillMaxWidth().testTag("extract_verbatim_pdf_btn")
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                val resumePoint = off.pdfSources
                                    .mapNotNull { off.verbatimResume[it.id] }
                                    .firstOrNull { it.hasProgress }
                                Text(
                                    if (resumePoint != null) {
                                        "પૃષ્ઠ ${resumePoint.nextPage} થી ચાલુ કરો (બાકી ${resumePoint.totalPages - resumePoint.donePages} પૃષ્ઠ)"
                                    } else {
                                        "જેવું છે તેવું સચોટ PYQ બનાવો (Exact Extract)"
                                    }
                                )
                            }
                            if (off.pdfSources.any { off.verbatimResume[it.id]?.hasProgress == true }) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "અગાઉના અધૂરા સ્કેનના પૃષ્ઠો ફરી AI ને મોકલાશે નહીં — તે જ પરિણામ વપરાઈને સીધું આગળથી ચાલશે.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.cyan
                                )
                            }

                            if (state.statusMessage?.contains("App Check", ignoreCase = true) == true) {
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { showApiKeyDialog = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Gemini API Key ઉમેરો (ત્વરિત ઉકેલ)")
                                }
                            }
                        }
                    }

                    if (off.verbatimStatusSummary.isNotBlank()) {
                        item {
                            DarkCard(accentBorder = ext.emerald) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ext.emerald)
                                    Spacer(Modifier.width(8.dp))
                                    Text(off.verbatimStatusSummary, style = MaterialTheme.typography.bodyMedium, color = ext.emerald, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    if (off.verbatimWarnings.isNotEmpty()) {
                        item {
                            DarkCard(accentBorder = ext.gold) {
                                Text("ચેતવણીઓ / નોંધ (${off.verbatimWarnings.size}):", style = MaterialTheme.typography.titleSmall, color = ext.gold)
                                Spacer(Modifier.height(4.dp))
                                off.verbatimWarnings.forEach { w ->
                                    Text("• $w", style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
                                }
                            }
                        }
                    }

                    if (off.verbatimMainsDrafts.isNotEmpty()) {
                        item {
                            Text(
                                "Mains વર્ણનાત્મક પ્રશ્નો (${off.verbatimMainsDrafts.size}) — AI Evaluation માટે તૈયાર:",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        items(off.verbatimMainsDrafts, key = { it.id }) { mDraft ->
                            DarkCard(accentBorder = ext.cyan.copy(alpha = 0.45f)) {
                                Text(
                                    "Q.${mDraft.questionNumber} • ${mDraft.examName} ${if (mDraft.examYear > 0) mDraft.examYear else ""} • ${mDraft.paper} • ${mDraft.maxMarks.toInt()}M / ${mDraft.wordLimit}w (P.${mDraft.pageNumber})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.cyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(mDraft.questionText, style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.height(8.dp))
                                Button(
                                    onClick = {
                                        onOpenMainsEvaluator(
                                            mDraft.paper,
                                            mDraft.questionText,
                                            mDraft.subjectName,
                                            mDraft.maxMarks,
                                            mDraft.wordLimit
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("AI Answer Evaluation માં ખોલો")
                                }
                            }
                        }
                    }
                }

                // =============================================================
                // MODE 1: SELECTABLE PDF TEXT UPLOAD
                // =============================================================
                OfflineImportTab.PDF_UPLOAD -> {
                    item {
                        DarkCard(elevated = true) {
                            Text("મોડ 1: PDF ફાઇલ અપલોડ (Selectable Text Only)", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "1-કોલમ અને 2-કોલમ PDF માંથી 100% ઑફલાઇન ટેક્સ્ટ નિષ્કર્ષણ (OCR વગર). પ્રશ્ન નંબર, વિધાનો, વિકલ્પો અને જવાબ કી આપમેળે જોડાશે.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textMuted
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                                modifier = Modifier.fillMaxWidth().testTag("pick_offline_pdf_btn")
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("PDF ફાઇલો પસંદ કરો")
                            }

                            if (off.pdfSources.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                off.pdfSources.forEach { src ->
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        color = ext.cardSurface,
                                        border = BorderStroke(1.dp, ext.cardBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(src.displayName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${src.pageCount} પૃષ્ઠો", style = MaterialTheme.typography.labelSmall, color = ext.cyan)
                                            }
                                            IconButton(onClick = { onRemovePdfSource(src.id) }) {
                                                Icon(Icons.Default.Close, contentDescription = "દૂર કરો", tint = ext.coral)
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            Text("પરીક્ષા શ્રેણી:", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val examOpts = if (state.exams.isNotEmpty()) {
                                    state.exams.map { it.shortCode.ifBlank { it.name } to it.name }
                                } else {
                                    OfflineExamCategory.entries.map { it.code to it.label }
                                }
                                examOpts.forEach { (code, label) ->
                                    FilterPill(
                                        label = label,
                                        selected = off.pdfExamCategory.equals(code, ignoreCase = true) || off.pdfExamCategory.equals(label, ignoreCase = true),
                                        onClick = { onUpdatePdfConfig(off.pdfFullMode, off.pdfStartPage, off.pdfEndPage, code) }
                                    )
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("બધા પૃષ્ઠો (Full PDF)", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = off.pdfFullMode,
                                    onCheckedChange = { onUpdatePdfConfig(it, off.pdfStartPage, off.pdfEndPage, off.pdfExamCategory) }
                                )
                            }

                            if (!off.pdfFullMode) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = off.pdfStartPage.toString(),
                                        onValueChange = {
                                            onUpdatePdfConfig(false, it.toIntOrNull() ?: 1, off.pdfEndPage, off.pdfExamCategory)
                                        },
                                        label = { Text("શરૂ પૃષ્ઠ") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = off.pdfEndPage.toString(),
                                        onValueChange = {
                                            onUpdatePdfConfig(false, off.pdfStartPage, it.toIntOrNull() ?: 10, off.pdfExamCategory)
                                        },
                                        label = { Text("અંત પૃષ્ઠ") },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = onExtractPdfs,
                                enabled = off.pdfSources.isNotEmpty() && !off.batchProgress.isRunning,
                                modifier = Modifier.fillMaxWidth().testTag("extract_offline_pdf_btn")
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("PDF માંથી પ્રશ્નો કાઢો (Offline)")
                            }
                        }
                    }

                    // Scanned / Image-Only or Garbled Font Warning Card
                    off.pdfOutcome?.let { out ->
                        if (out.scannedOrEmptyPages.isNotEmpty() || out.garbledEncodingPages.isNotEmpty()) {
                            val hasScanned = out.scannedOrEmptyPages.isNotEmpty()
                            val hasGarbled = out.garbledEncodingPages.isNotEmpty()
                            val warningTitle = when {
                                hasGarbled && !hasScanned -> "જૂનું ફોન્ટ એન્કોડિંગ / Legacy Font સૂચના"
                                hasScanned && hasGarbled -> "સ્કેન કરેલ / Legacy Font PDF સૂચના"
                                else -> "સ્કેન કરેલ / Image-Only PDF સૂચના"
                            }
                            val largePdf = off.pdfSources.any { it.pageCount > 30 }
                            item {
                                DarkCard(accentBorder = ext.gold, elevated = true) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Warning, contentDescription = null, tint = ext.gold)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            warningTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = ext.gold
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(out.statusMessage, style = MaterialTheme.typography.bodySmall)
                                    if (hasScanned) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "પસંદ ન કરી શકાય તેવા પૃષ્ઠો: ${out.scannedOrEmptyPages.take(20).joinToString(", ")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.coral
                                        )
                                    }
                                    if (hasGarbled) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "જૂના ફોન્ટ એન્કોડિંગ પૃષ્ઠો: ${out.garbledEncodingPages.take(20).joinToString(", ")}" +
                                                if (out.garbledEncodingPages.size > 20) " ..." else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.coral
                                        )
                                    }
                                    if (largePdf) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "નોંધ: AI Vision એક બેચમાં 30 પૃષ્ઠો કાઢે છે. બાકી પૃષ્ઠો માટે 'શરૂ પૃષ્ઠ' / 'અંત પૃષ્ઠ' (જેમ કે 31–60, 61–65) પસંદ કરો.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.textMuted
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Button(
                                        onClick = {
                                            onSelectTab(OfflineImportTab.AI_VERBATIM_PDF)
                                            onSetVerbatimForceVision(true)
                                            onExtractPdfsVerbatim()
                                        },
                                        enabled = off.pdfSources.isNotEmpty() && !off.batchProgress.isRunning,
                                        modifier = Modifier.fillMaxWidth().testTag("mode1_switch_ai_vision_btn")
                                    ) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("AI Vision થી આ PDF કાઢો (Mode 0)")
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { onSelectTab(OfflineImportTab.BULK_TEXT) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("નોર્મલ બલ્ક ટેક્સ્ટ")
                                        }
                                        OutlinedButton(
                                            onClick = { onSelectTab(OfflineImportTab.STRUCTURED_TEXT) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("સ્ટ્રક્ચર્ડ બલ્ક")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // =============================================================
                // MODE 2: NORMAL BULK TEXT PASTE + OFFLINE CLEANER
                // =============================================================
                OfflineImportTab.BULK_TEXT -> {
                    item {
                        DarkCard(elevated = true) {
                            Text("મોડ 2: નોર્મલ બલ્ક ટેક્સ્ટ પેસ્ટ", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "ગુજરાતી, હિન્દી કે અંગ્રેજીમાં કોઈપણ PYQ ટેક્સ્ટ (Statement, Match, Chronology, Assertion-Reason, Passage, Code-based) પેસ્ટ કરો.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textMuted
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = off.bulkTextInput,
                                onValueChange = {
                                    onUpdateBulkInputs(it, off.bulkCleanEnabled, off.bulkExamCategory, off.bulkDefaultYear, off.bulkSourceLabel)
                                },
                                label = { Text("અહીં PYQ ટેક્સ્ટ પેસ્ટ કરો...") },
                                minLines = 7,
                                maxLines = 14,
                                modifier = Modifier.fillMaxWidth().testTag("bulk_text_input_field")
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("ઓફલાઇન ટેક્સ્ટ ક્લીનર લાગુ કરો", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = off.bulkCleanEnabled,
                                    onCheckedChange = {
                                        onUpdateBulkInputs(off.bulkTextInput, it, off.bulkExamCategory, off.bulkDefaultYear, off.bulkSourceLabel)
                                    }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val examOpts = if (state.exams.isNotEmpty()) {
                                    state.exams.map { it.shortCode.ifBlank { it.name } to it.name }
                                } else {
                                    OfflineExamCategory.entries.map { it.code to it.label }
                                }
                                examOpts.forEach { (code, label) ->
                                    FilterPill(
                                        label = label,
                                        selected = off.bulkExamCategory.equals(code, ignoreCase = true) || off.bulkExamCategory.equals(label, ignoreCase = true),
                                        onClick = {
                                            onUpdateBulkInputs(off.bulkTextInput, off.bulkCleanEnabled, code, off.bulkDefaultYear, off.bulkSourceLabel)
                                        }
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = off.bulkDefaultYear,
                                    onValueChange = {
                                        onUpdateBulkInputs(off.bulkTextInput, off.bulkCleanEnabled, off.bulkExamCategory, it, off.bulkSourceLabel)
                                    },
                                    label = { Text("વર્ષ (દા.ત. 2023)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = off.bulkSourceLabel,
                                    onValueChange = {
                                        onUpdateBulkInputs(off.bulkTextInput, off.bulkCleanEnabled, off.bulkExamCategory, off.bulkDefaultYear, it)
                                    },
                                    label = { Text("સ્રોત નામ") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.4f)
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onCleanBulkText,
                                    enabled = off.bulkTextInput.isNotBlank(),
                                    modifier = Modifier.weight(1f).testTag("clean_bulk_text_btn")
                                ) {
                                    Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("ટેક્સ્ટ સાફ કરો")
                                }
                                Button(
                                    onClick = onParseBulkText,
                                    enabled = off.bulkTextInput.isNotBlank() && !off.batchProgress.isRunning,
                                    modifier = Modifier.weight(1.2f).testTag("parse_bulk_text_btn")
                                ) {
                                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("પ્રશ્નો અલગ કરો")
                                }
                            }
                        }
                    }
                }

                // =============================================================
                // MODE 3: STRUCTURED BULK TEXT IMPORT (10/50/100/500+ BATCH)
                // =============================================================
                OfflineImportTab.STRUCTURED_TEXT -> {
                    item {
                        val wordCount = remember(off.structuredTextInput) {
                            var count = 0
                            var inWord = false
                            for (ch in off.structuredTextInput) {
                                if (ch.isWhitespace()) {
                                    inWord = false
                                } else if (!inWord) {
                                    inWord = true
                                    count++
                                }
                            }
                            count
                        }
                        DarkCard(elevated = true) {
                            Text("મોડ 3: સ્ટ્રક્ચર્ડ બલ્ક ટેક્સ્ટ (કોઈ લિમિટ નથી)", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "ગમે તેટલા શબ્દો / પ્રશ્નો પેસ્ટ કરો અથવા .txt ફાઇલ લોડ કરો. ફાઇલમાં જે પ્રશ્ન, વિકલ્પો, જવાબ, વિષય અને ટોપિક હશે તે જ યથાવત્ (Exact) રહેશે — આપમેળે કોઈ બીજો ટોપિક પસંદ નહીં થાય.",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.cyan
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onLoadStructuredSample,
                                    modifier = Modifier.weight(1f).testTag("load_structured_sample_btn")
                                ) {
                                    Text("નમૂનો લોડ", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = { textFilePicker.launch(arrayOf("text/plain", "text/*")) },
                                    modifier = Modifier.weight(1f).testTag("load_structured_txt_btn")
                                ) {
                                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(".txt ફાઇલ", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "$wordCount શબ્દો • ${off.structuredTextInput.length} અક્ષરો • અનલિમિટેડ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.emerald,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (off.structuredTextInput.isNotEmpty()) {
                                    TextButton(onClick = {
                                        onUpdateStructuredInputs("", off.structuredExamCategory, off.structuredDefaultSource)
                                    }) {
                                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp), tint = ext.coral)
                                        Spacer(Modifier.width(2.dp))
                                        Text("સાફ કરો", color = ext.coral, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = off.structuredTextInput,
                                onValueChange = { onUpdateStructuredInputs(it, off.structuredExamCategory, off.structuredDefaultSource) },
                                label = { Text("અનલિમિટેડ ટેક્સ્ટ / પ્રશ્નો પેસ્ટ કરો...") },
                                minLines = 8,
                                maxLines = 18,
                                modifier = Modifier.fillMaxWidth().testTag("structured_text_input_field")
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val examOpts = if (state.exams.isNotEmpty()) {
                                    state.exams.map { it.shortCode.ifBlank { it.name } to it.name }
                                } else {
                                    OfflineExamCategory.entries.map { it.code to it.label }
                                }
                                examOpts.forEach { (code, label) ->
                                    FilterPill(
                                        label = label,
                                        selected = off.structuredExamCategory.equals(code, ignoreCase = true) || off.structuredExamCategory.equals(label, ignoreCase = true),
                                        onClick = { onUpdateStructuredInputs(off.structuredTextInput, code, off.structuredDefaultSource) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = off.structuredDefaultSource,
                                onValueChange = { onUpdateStructuredInputs(off.structuredTextInput, off.structuredExamCategory, it) },
                                label = { Text("ડિફોલ્ટ સ્રોત નામ") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = onParseStructuredBulk,
                                enabled = off.structuredTextInput.isNotBlank() && !off.batchProgress.isRunning,
                                modifier = Modifier.fillMaxWidth().testTag("parse_structured_bulk_btn")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("સ્ટ્રક્ચર્ડ બેચ પાર્સ કરો (ઓફલાઇન)")
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onStructureWithAiUnlimited,
                                enabled = off.structuredTextInput.isNotBlank() && !off.batchProgress.isRunning,
                                modifier = Modifier.fillMaxWidth().testTag("ai_structure_unlimited_btn")
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ext.gold)
                                Spacer(Modifier.width(8.dp))
                                Text("AI થી સ્ટ્રક્ચર્ડ પ્રશ્નો બનાવો (અનલિમિટેડ)")
                            }
                            if (state.statusMessage?.contains("App Check", ignoreCase = true) == true) {
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { showApiKeyDialog = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Gemini API Key ઉમેરો (ત્વરિત ઉકેલ)")
                                }
                            }
                        }
                    }
                }

                // =============================================================
                // MODE 4: PREVIEW, STATUS FILTERS, DUPLICATE CONTROL & SAVE
                // =============================================================
                OfflineImportTab.PREVIEW_EDIT -> {
                    if (off.offlineDrafts.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.UploadFile,
                                title = "હજુ કોઈ પ્રશ્ન પૂર્વાવલોકનમાં નથી",
                                subtitle = "PDF Upload, Normal Bulk Text અથવા Structured Bulk માંથી પ્રશ્નો પાર્સ કરો.",
                                actionLabel = "નોર્મલ બલ્ક ટેક્સ્ટ ખોલો",
                                onAction = { onSelectTab(OfflineImportTab.BULK_TEXT) }
                            )
                        }
                    } else {
                        val allDrafts = off.offlineDrafts
                        val filteredDrafts = if (off.previewStatusFilter == null) {
                            allDrafts
                        } else {
                            allDrafts.filter { it.status == off.previewStatusFilter }
                        }
                        val selectedCount = allDrafts.count { it.selected }
                        val incompleteSelectedCount = allDrafts.count { it.selected && it.status == DraftStatus.INCOMPLETE_QUESTION }

                        item {
                            DarkCard(accentBorder = ext.gold, elevated = true) {
                                Text(
                                    "પૂર્વાવલોકન અને ચકાસણી (${allDrafts.size} પ્રશ્નો)",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    "પસંદ: $selectedCount • સફળ: ${allDrafts.count { it.status == DraftStatus.SUCCESSFULLY_PARSED }} • જવાબ બાકી: ${allDrafts.count { it.status == DraftStatus.MISSING_ANSWER }} • ડુપ્લિકેટ: ${allDrafts.count { it.status == DraftStatus.DUPLICATE_QUESTION }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.cyan
                                )
                                Spacer(Modifier.height(8.dp))

                                // Status Filter Chips
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterPill("બધા (${allDrafts.size})", off.previewStatusFilter == null, { onSetStatusFilter(null) })
                                    DraftStatus.entries.forEach { st ->
                                        val cnt = allDrafts.count { it.status == st }
                                        if (cnt > 0) {
                                            FilterPill("${st.labelGu} ($cnt)", off.previewStatusFilter == st, { onSetStatusFilter(st) })
                                        }
                                    }
                                }

                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { onSelectAllDrafts(true) }, modifier = Modifier.weight(1f)) {
                                        Text("બધા પસંદ")
                                    }
                                    OutlinedButton(onClick = { onSelectAllDrafts(false) }, modifier = Modifier.weight(1f)) {
                                        Text("પસંદગી દૂર")
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Button(
                                    onClick = onSaveSelectedDrafts,
                                    enabled = selectedCount > 0 && incompleteSelectedCount == 0,
                                    modifier = Modifier.fillMaxWidth().testTag("save_selected_pyqs_btn")
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("પસંદ કરેલ સેવ કરો ($selectedCount)")
                                }
                                if (incompleteSelectedCount > 0) {
                                    Text(
                                        "અધૂરા (Incomplete) પ્રશ્નો સેવ થાય તે પહેલાં સંપાદિત કરો.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.coral
                                    )
                                }
                                TextButton(onClick = onDiscardDrafts, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = ext.coral)
                                    Spacer(Modifier.width(4.dp))
                                    Text("પૂર્વાવલોકન રદ કરો", color = ext.coral)
                                }
                            }
                        }

                        items(filteredDrafts, key = { it.tempId }) { draft ->
                            OfflineDraftPreviewCard(
                                draft = draft,
                                onToggleSelect = { onUpdateDraft(draft.copy(selected = it)) },
                                onEdit = { editingDraft = draft },
                                onRemove = { onRemoveDraft(draft.tempId) },
                                onDuplicateResolution = { res -> onSetDuplicateResolution(draft.tempId, res) }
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
        val liveDraft = off.offlineDrafts.find { it.tempId == draft.tempId } ?: draft
        OfflineDraftEditDialog(
            draft = liveDraft,
            state = state,
            onDismiss = { editingDraft = null },
            onAddAttachmentImages = onAddAttachmentImages,
            onAddAttachmentCamera = onAddAttachmentCamera,
            onUpdateDraft = onUpdateDraft
        )
    }
}

@Composable
private fun OfflineDraftPreviewCard(
    draft: OfflinePyqDraft,
    onToggleSelect: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onDuplicateResolution: (DuplicateResolution) -> Unit
) {
    val ext = LocalUpscColors.current
    val statusColor = when (draft.status) {
        DraftStatus.SUCCESSFULLY_PARSED -> ext.emerald
        DraftStatus.MISSING_ANSWER -> ext.gold
        DraftStatus.MISSING_OPTIONS -> ext.gold
        DraftStatus.INCOMPLETE_QUESTION -> ext.coral
        DraftStatus.DUPLICATE_QUESTION -> ext.pink
        DraftStatus.NEEDS_REVIEW -> ext.cyan
    }

    DarkCard(accentBorder = statusColor.copy(alpha = 0.6f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Checkbox(
                    checked = draft.selected,
                    enabled = draft.status != DraftStatus.INCOMPLETE_QUESTION,
                    onCheckedChange = onToggleSelect
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = draft.status.labelGu,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Row {
                IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "સંપાદિત કરો", tint = ext.cyan)
                }
                IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "દૂર કરો", tint = ext.coral)
                }
            }
        }

        Text(
            text = buildString {
                append(draft.examCategory)
                if (draft.examYear > 0) append(" ${draft.examYear}")
                if (draft.subjectName.isNotBlank()) append(" • ${draft.subjectName}")
                if (draft.topicName.isNotBlank()) append(" • ${draft.topicName}")
                append(" • ${draft.detectedLanguage}")
                if (draft.pageNumber > 0) append(" • પૃ.${draft.pageNumber}")
            },
            style = MaterialTheme.typography.labelSmall,
            color = ext.cyan
        )

        if (draft.statusReasons.isNotEmpty()) {
            Text(
                text = draft.statusReasons.joinToString(" • "),
                style = MaterialTheme.typography.labelSmall,
                color = statusColor
            )
        }

        if (draft.isDuplicate) {
            Spacer(Modifier.height(6.dp))
            Text("ડુપ્લિકેટ ક્રિયા પસંદ કરો:", style = MaterialTheme.typography.labelSmall, color = ext.pink)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DuplicateResolution.entries.forEach { res ->
                    FilterPill(
                        label = res.labelGu,
                        selected = draft.duplicateResolution == res,
                        onClick = { onDuplicateResolution(res) }
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(draft.questionText.ifBlank { "(ખાલી પ્રશ્ન)" }, style = MaterialTheme.typography.bodyMedium)

        val extraStatements = remember(draft.questionText, draft.statements) {
            draft.statements.filter { st -> st.isNotBlank() && !draft.questionText.contains(st, ignoreCase = true) }
        }
        if (extraStatements.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            extraStatements.forEach { st ->
                Text("• $st", style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
            }
        }

        Spacer(Modifier.height(6.dp))
        draft.allOptionPairs.forEach { (key, opt) ->
            val isAns = com.example.data.db.isCorrectPyqOption(draft.correctOption, key)
            Text(
                text = "($key) $opt",
                style = MaterialTheme.typography.bodySmall,
                color = if (isAns) ext.emerald else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isAns) FontWeight.Bold else FontWeight.Normal
            )
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = "સત્તાવાર જવાબ: ${draft.correctOption.ifBlank { "ઉપલબ્ધ નથી (ખાલી)" }}",
            style = MaterialTheme.typography.labelSmall,
            color = if (draft.correctOption.isNotBlank()) ext.emerald else ext.gold
        )
        if (draft.explanation.isNotBlank()) {
            Text(
                text = "સમજૂતી: ${draft.explanation.take(180)}",
                style = MaterialTheme.typography.labelSmall,
                color = ext.textMuted
            )
        }
        if (draft.additionalNotes.isNotBlank()) {
            Text(
                text = "વધારાની નોંધ: ${draft.additionalNotes.take(140)}",
                style = MaterialTheme.typography.labelSmall,
                color = ext.gold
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

@Composable
private fun OfflineDraftEditDialog(
    draft: OfflinePyqDraft,
    state: PyqModuleUiState,
    onDismiss: () -> Unit,
    onAddAttachmentImages: (String, List<Uri>) -> Unit,
    onAddAttachmentCamera: (String, File) -> Unit,
    onUpdateDraft: (OfflinePyqDraft) -> Unit
) {
    val ext = LocalUpscColors.current
    var examCategory by remember(draft.tempId) { mutableStateOf(draft.examCategory) }
    var yearText by remember(draft.tempId) { mutableStateOf(if (draft.examYear > 0) draft.examYear.toString() else "") }
    var paper by remember(draft.tempId) { mutableStateOf(draft.paper) }
    var sourceLabel by remember(draft.tempId) { mutableStateOf(draft.sourceLabel) }
    var selectedSubjectId by remember(draft.tempId) { mutableStateOf(draft.subjectId) }
    var topicName by remember(draft.tempId) { mutableStateOf(draft.topicName) }
    var selectedMicroIds by remember(draft.tempId) { mutableStateOf(draft.suggestedMicrothemeIds.toSet()) }
    var qText by remember(draft.tempId) { mutableStateOf(draft.questionText) }
    var statementsText by remember(draft.tempId) { mutableStateOf(draft.statements.joinToString("\n")) }
    var optA by remember(draft.tempId) { mutableStateOf(draft.optionA) }
    var optB by remember(draft.tempId) { mutableStateOf(draft.optionB) }
    var optC by remember(draft.tempId) { mutableStateOf(draft.optionC) }
    var optD by remember(draft.tempId) { mutableStateOf(draft.optionD) }
    var optE by remember(draft.tempId) { mutableStateOf(draft.extraOptions.find { it.label == "E" }?.text.orEmpty()) }
    var correctOpt by remember(draft.tempId) { mutableStateOf(draft.correctOption) }
    var expText by remember(draft.tempId) { mutableStateOf(draft.explanation) }
    var notesText by remember(draft.tempId) { mutableStateOf(draft.additionalNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("PYQ ડ્રાફ્ટ સંપાદિત કરો") },
        text = {
            LazyColumn(modifier = Modifier.height(440.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Text("પરીક્ષા શ્રેણી:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val examOpts = if (state.exams.isNotEmpty()) {
                            state.exams.map { it.shortCode.ifBlank { it.name } to it.name }
                        } else {
                            OfflineExamCategory.entries.map { it.code to it.label }
                        }
                        examOpts.forEach { (code, label) ->
                            FilterPill(
                                label = label,
                                selected = examCategory.equals(code, ignoreCase = true) || examCategory.equals(label, ignoreCase = true),
                                onClick = { examCategory = code }
                            )
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = yearText, onValueChange = { yearText = it }, label = { Text("વર્ષ") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = paper, onValueChange = { paper = it }, label = { Text("પેપર") }, modifier = Modifier.weight(1.4f))
                    }
                }
                item {
                    OutlinedTextField(value = sourceLabel, onValueChange = { sourceLabel = it }, label = { Text("સ્રોત") }, modifier = Modifier.fillMaxWidth())
                }
                item {
                    Text("વિષય:", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.subjects.forEach { s ->
                            FilterPill(s.name, selectedSubjectId == s.id, { selectedSubjectId = s.id })
                        }
                    }
                }
                item {
                    OutlinedTextField(value = topicName, onValueChange = { topicName = it }, label = { Text("વિષયાંગ (Topic)") }, modifier = Modifier.fillMaxWidth())
                }
                item {
                    val micros = if (selectedSubjectId != null) state.microthemes.filter { it.subjectId == selectedSubjectId } else state.microthemes.take(20)
                    Text("માઇક્રોથીમ્સ (${selectedMicroIds.size}):", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        micros.forEach { m ->
                            val isSel = m.id in selectedMicroIds
                            FilterPill(
                                label = m.name.take(26),
                                selected = isSel,
                                onClick = { selectedMicroIds = if (isSel) selectedMicroIds - m.id else selectedMicroIds + m.id }
                            )
                        }
                    }
                }
                item { OutlinedTextField(value = qText, onValueChange = { qText = it }, label = { Text("પ્રશ્ન") }, minLines = 3, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = statementsText, onValueChange = { statementsText = it }, label = { Text("વિધાનો (Statements — દરેક નવી લાઇનમાં)") }, minLines = 2, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = optA, onValueChange = { optA = it }, label = { Text("(A)") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = optB, onValueChange = { optB = it }, label = { Text("(B)") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = optC, onValueChange = { optC = it }, label = { Text("(C)") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = optD, onValueChange = { optD = it }, label = { Text("(D)") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = optE, onValueChange = { optE = it }, label = { Text("(E) વૈકલ્પિક") }, modifier = Modifier.fillMaxWidth()) }
                item {
                    Text("સત્તાવાર જવાબ:", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterPill("નથી", correctOpt.isBlank(), { correctOpt = "" })
                        val keys = if (optE.isNotBlank()) listOf("A", "B", "C", "D", "E") else listOf("A", "B", "C", "D")
                        keys.forEach { k ->
                            FilterPill(k, correctOpt.equals(k, true), { correctOpt = k })
                        }
                    }
                }
                item { OutlinedTextField(value = expText, onValueChange = { expText = it }, label = { Text("સમજૂતી (Explanation)") }, minLines = 2, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = notesText, onValueChange = { notesText = it }, label = { Text("વધારાની નોંધ (Additional Notes)") }, minLines = 2, modifier = Modifier.fillMaxWidth()) }
                item {
                    MultiImageAttachmentStrip(
                        imagePaths = draft.attachedImagePaths,
                        onAddImages = { uris -> onAddAttachmentImages(draft.tempId, uris) },
                        onCaptureCamera = { file, _ -> onAddAttachmentCamera(draft.tempId, file) },
                        onReplaceImage = { idx, newPath ->
                            val list = draft.attachedImagePaths.toMutableList()
                            if (idx in list.indices) list[idx] = newPath
                            onUpdateDraft(draft.copy(attachedImagePaths = list))
                        },
                        onRemoveImage = { idx ->
                            val list = draft.attachedImagePaths.toMutableList()
                            if (idx in list.indices) list.removeAt(idx)
                            onUpdateDraft(draft.copy(attachedImagePaths = list))
                        }
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val subjObj = state.subjects.find { it.id == selectedSubjectId }
                val extras = buildList {
                    if (optE.isNotBlank()) add(ExtraOptionItem("E", optE.trim()))
                    draft.extraOptions.filter { it.label != "E" }.forEach { add(it) }
                }
                val matchedExam = state.exams.find {
                    it.shortCode.equals(examCategory, ignoreCase = true) || it.name.equals(examCategory, ignoreCase = true)
                }
                val parsedStatements = statementsText.lines().map { it.trim() }.filter { it.isNotBlank() }
                onUpdateDraft(
                    draft.copy(
                        examCategory = matchedExam?.shortCode?.ifBlank { matchedExam.name } ?: examCategory,
                        examName = matchedExam?.name ?: examCategory,
                        examYear = yearText.toIntOrNull() ?: draft.examYear,
                        paper = paper.trim(),
                        sourceLabel = sourceLabel.trim(),
                        // Only a source the user actually wrote is saved; the imported
                        // PDF/photo name stays a report/preview label.
                        sourceFromFile = draft.sourceFromFile && sourceLabel.trim() == draft.sourceLabel.trim(),
                        subjectId = selectedSubjectId,
                        subjectName = subjObj?.name ?: draft.subjectName,
                        topicName = topicName.trim(),
                        suggestedMicrothemeIds = selectedMicroIds.toList(),
                        questionText = qText.trim(),
                        statements = parsedStatements,
                        optionA = optA.trim(),
                        optionB = optB.trim(),
                        optionC = optC.trim(),
                        optionD = optD.trim(),
                        extraOptions = extras,
                        correctOption = correctOpt.trim(),
                        explanation = expText.trim(),
                        additionalNotes = notesText.trim(),
                        reviewedByUser = true,
                        selected = true
                    )
                )
                onDismiss()
            }) { Text("અપડેટ કરો") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("રદ કરો") } }
    )
}
