package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.runtime.LaunchedEffect
import com.example.data.firebase.GeminiDirectFallbackClient
import com.example.data.translator.TranslatedPdfExporter
import com.example.ui.components.GeminiApiKeyDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.translator.DocumentTranslationRecord
import com.example.data.translator.TranslationTargetLanguage
import com.example.data.translator.TranslatorSourceMode
import com.example.ui.components.DarkCard
import com.example.ui.components.FilterPill
import com.example.ui.components.FormattedMarkdownText
import com.example.ui.components.GradientHeroCard
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.theme.fontFamilyForScript
import com.example.ui.viewmodel.DocumentTranslatorUiState

@Composable
fun DocumentTranslatorScreen(
    state: DocumentTranslatorUiState,
    onBack: () -> Unit,
    onSelectSourceMode: (TranslatorSourceMode) -> Unit,
    onSelectTargetLanguage: (TranslationTargetLanguage) -> Unit,
    onKeepEnglishTermsChange: (Boolean) -> Unit,
    onAutoCreatePdfChange: (Boolean) -> Unit,
    onForceVisionChange: (Boolean) -> Unit,
    onBilingualViewChange: (Boolean) -> Unit,
    onPageRangeChange: (Boolean, String, String) -> Unit,
    onRawTextChange: (String) -> Unit,
    onPickPdfUri: (android.net.Uri) -> Unit,
    onClearPdf: () -> Unit,
    onAddImageUris: (List<android.net.Uri>) -> Unit,
    onRemoveImageAt: (Int) -> Unit,
    onClearImages: () -> Unit,
    onStartTranslate: () -> Unit,
    onCancelTranslate: () -> Unit,
    onOpenHistoryRecord: (DocumentTranslationRecord) -> Unit,
    onClearActiveResult: () -> Unit,
    onDeleteHistoryRecord: (String) -> Unit,
    onAdjustFontSize: (Float) -> Unit,
    onExportPdf: (android.net.Uri, Boolean) -> Unit,
    onOpenOrSharePdf: (DocumentTranslationRecord, Boolean, Boolean) -> Unit,
    onClearMessages: () -> Unit,
    onSaveGlossaryToFlashcards: (DocumentTranslationRecord) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val ext = LocalUpscColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var pendingExportBilingual by remember { mutableStateOf<Boolean?>(null) }
    var historyQuery by remember { mutableStateOf("") }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var hasDirectApiKey by remember { mutableStateOf(GeminiDirectFallbackClient.hasUserApiKey(context)) }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (!msg.isNullOrBlank()) {
            onShowMessage(msg)
            onClearMessages()
        }
    }

    if (showApiKeyDialog) {
        GeminiApiKeyDialog(
            onDismiss = { showApiKeyDialog = false },
            onSaved = { saved ->
                hasDirectApiKey = saved
                onShowMessage(
                    if (saved) "Gemini API Key સેવ થઈ ગઈ! હવે ફરી ભાષાંતર કરો."
                    else "Gemini API Key દૂર કરી."
                )
            }
        )
    }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPickPdfUri(uri)
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30)
    ) { uris ->
        if (uris.isNotEmpty()) onAddImageUris(uris)
    }

    val pdfExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val mode = pendingExportBilingual
        if (uri != null && mode != null) {
            onExportPdf(uri, mode)
        }
        pendingExportBilingual = null
    }

    val filteredHistory = remember(state.history, historyQuery) {
        if (historyQuery.isBlank()) state.history
        else state.history.filter {
            it.title.contains(historyQuery, true) ||
                it.targetLanguage.contains(historyQuery, true) ||
                it.sourceType.contains(historyQuery, true)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = if (state.activeResult != null) "ભાષાંતર રિપોર્ટ" else "AI PDF & ફોટો ટ્રાન્સલેટર",
                subtitle = "English → ગુજરાતી / हिन्दी • Bilingual Reader • PDF Export",
                onBack = {
                    if (state.activeResult != null) onClearActiveResult() else onBack()
                },
                actions = {
                    IconButton(onClick = { showApiKeyDialog = true }) {
                        Icon(
                            Icons.Default.VpnKey,
                            contentDescription = "Gemini API Key",
                            tint = if (hasDirectApiKey) ext.emerald else ext.textMuted
                        )
                    }
                    if (state.activeResult != null) {
                        IconButton(onClick = onClearActiveResult) {
                            Icon(Icons.Default.Add, contentDescription = "નવું ભાષાંતર", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .testTag("document_translator_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val active = state.activeResult

            if (active == null) {
                // Hero Intro Banner
                item {
                    GradientHeroCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = ext.gold.copy(alpha = 0.2f),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Translate, contentDescription = null, tint = ext.gold, modifier = Modifier.size(24.dp))
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Civil Services Document Translator",
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    color = Color.White
                                )
                                Text(
                                    "English પુસ્તકો, Newspaper, Notes, PDF અને ફોટાને સચોટ ગુજરાતી અથવા હિન્દીમાં ભાષાંતર કરો — મહત્વના UPSC શબ્દો અને A4 PDF સાથે.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }

                // Target Language & Options
                item {
                    DarkCard(elevated = true) {
                        Text("૧. લક્ષ્ય ભાષા (Target Language)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TranslationTargetLanguage.entries.forEach { lang ->
                                FilterPill(
                                    label = lang.labelGu,
                                    selected = state.targetLanguage == lang,
                                    onClick = { onSelectTargetLanguage(lang) }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("UPSC અંગ્રેજી શબ્દો કૌંસમાં રાખો", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text("દા.ત. મૂળભૂત માળખું (Basic Structure)", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                            }
                            Switch(checked = state.keepEnglishTerms, onCheckedChange = onKeepEnglishTermsChange)
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("ભાષાંતર પછી તરત જ PDF બનાવો", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text("ખોલવા, શેર કરવા અને ઑફલાઇન સાચવવા માટે તૈયાર", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                            }
                            Switch(checked = state.autoCreatePdf, onCheckedChange = onAutoCreatePdfChange)
                        }
                    }
                }

                // Source Input Tabs
                item {
                    DarkCard {
                        Text("૨. શું ભાષાંતર કરવું છે? (Source Input)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TranslatorSourceMode.entries.forEach { mode ->
                                FilterPill(
                                    label = mode.labelGu,
                                    selected = state.sourceMode == mode,
                                    onClick = { onSelectSourceMode(mode) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))

                        when (state.sourceMode) {
                            TranslatorSourceMode.PDF -> {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { pdfPicker.launch(arrayOf("application/pdf")) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.2.dp, ext.gold.copy(alpha = 0.55f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = ext.gold, modifier = Modifier.size(34.dp))
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            if (state.selectedPdfName.isBlank()) "PDF ફાઇલ પસંદ કરો (Max 50 MB)" else state.selectedPdfName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (state.selectedPdfUri != null) {
                                            Text(
                                                "કુલ ${state.selectedPdfPageCount} પૃષ્ઠો • બદલવા ટેપ કરો",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ext.emerald
                                            )
                                        }
                                    }
                                }
                                if (state.selectedPdfUri != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = onClearPdf) {
                                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp), tint = ext.coral)
                                            Spacer(Modifier.width(4.dp))
                                            Text("PDF દૂર કરો", color = ext.coral)
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("બધા પૃષ્ઠો (સંપૂર્ણ PDF — Auto Save સાથે)", style = MaterialTheme.typography.bodySmall)
                                        Switch(
                                            checked = state.allPagesMode,
                                            onCheckedChange = { onPageRangeChange(it, state.startPageText, state.endPageText) }
                                        )
                                    }
                                    if (!state.allPagesMode) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = state.startPageText,
                                                onValueChange = { onPageRangeChange(false, it, state.endPageText) },
                                                label = { Text("શરૂ પૃષ્ઠ") },
                                                modifier = Modifier.weight(1f),
                                                singleLine = true
                                            )
                                            OutlinedTextField(
                                                value = state.endPageText,
                                                onValueChange = { onPageRangeChange(false, state.startPageText, it) },
                                                label = { Text("અંત પૃષ્ઠ") },
                                                modifier = Modifier.weight(1f),
                                                singleLine = true
                                            )
                                        }
                                    }
                                    Text(
                                        "સ્કેન કરેલા પાનાંમાં OCR આપમેળે વપરાશે. PDFમાં વાંચી શકાય તેવું લખાણ હોય તો વધુ ચોક્કસ પરિણામ માટે તેને પ્રાથમિકતા મળશે.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textMuted
                                    )
                                }
                            }

                            TranslatorSourceMode.IMAGE -> {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.2.dp, ext.emerald.copy(alpha = 0.55f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(Icons.Default.Image, contentDescription = null, tint = ext.emerald, modifier = Modifier.size(34.dp))
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            "પુસ્તક / અખબાર / નોટ્સના ફોટા પસંદ કરો (Max 30)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "પસંદ કરેલા ફોટા: ${state.selectedImageBitmaps.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.textMuted
                                        )
                                    }
                                }
                                if (state.selectedImageBitmaps.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        itemsIndexed(state.selectedImageBitmaps) { idx, bmp ->
                                            Box(
                                                modifier = Modifier
                                                    .size(86.dp, 110.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                            ) {
                                                Image(
                                                    bitmap = bmp.asImageBitmap(),
                                                    contentDescription = "Page ${idx + 1}",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                IconButton(
                                                    onClick = { onRemoveImageAt(idx) },
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .size(24.dp)
                                                        .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                                ) {
                                                    Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(14.dp))
                                                }
                                            }
                                        }
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        TextButton(onClick = onClearImages) {
                                            Text("બધા ફોટા દૂર કરો", color = ext.coral)
                                        }
                                    }
                                }
                            }

                            TranslatorSourceMode.TEXT -> {
                                OutlinedTextField(
                                    value = state.rawTextInput,
                                    onValueChange = onRawTextChange,
                                    label = { Text("The Hindu, PIB, NCERT અથવા કોઈપણ લખાણ અહીં પેસ્ટ કરો...") },
                                    minLines = 6,
                                    maxLines = 14,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        if (!state.errorMessage.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ext.coral.copy(alpha = 0.12f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, ext.coral.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(state.errorMessage, style = MaterialTheme.typography.bodySmall, color = ext.coral)
                                    if (state.errorMessage.contains("App Check", ignoreCase = true) ||
                                        state.errorMessage.contains("API Key", ignoreCase = true)
                                    ) {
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

                        Spacer(Modifier.height(12.dp))
                        if (state.isTranslating) {
                            val frac = if (state.progressTotal > 0) (state.progressCurrent.toFloat() / state.progressTotal).coerceIn(0f, 1f) else 0f
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(state.progressPhase, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    TextButton(onClick = onCancelTranslate) {
                                        Text("રદ કરો", color = ext.coral)
                                    }
                                }
                                LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                            }
                        } else {
                            Button(
                                onClick = onStartTranslate,
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("start_translate_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("${state.targetLanguage.nativeName} માં ભાષાંતર કરો", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Translation History
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.History, contentDescription = null, tint = ext.gold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("સાચવેલા ભાષાંતરો (${state.history.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        if (state.history.isNotEmpty()) {
                            OutlinedTextField(
                                value = historyQuery,
                                onValueChange = { historyQuery = it },
                                placeholder = { Text("જૂનું ભાષાંતર શોધો...") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                if (filteredHistory.isEmpty()) {
                    item {
                        DarkCard {
                            Text(
                                "હજુ કોઈ ભાષાંતર સાચવેલું નથી. PDF, ફોટો કે ટેક્સ્ટ ભાષાંતર કરતા જ અહીં ઑફલાઇન સેવ થઈ જશે.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textMuted
                            )
                        }
                    }
                } else {
                    items(filteredHistory, key = { it.id }) { item ->
                        DarkCard(onClick = { onOpenHistoryRecord(item) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = when (item.sourceType) {
                                        "PDF" -> Icons.Default.PictureAsPdf
                                        "IMAGE" -> Icons.Default.Image
                                        else -> Icons.Default.Description
                                    },
                                    contentDescription = null,
                                    tint = ext.emerald,
                                    modifier = Modifier.size(26.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val partialTag = if (item.failedPages.isNotEmpty()) " • ⚠️ ${item.failedPages.size} બાકી" else ""
                                    Text(
                                        "${item.sourceLanguage} → ${item.targetLanguage} • ${item.pages.size} પૃષ્ઠ • ${item.glossary.size} UPSC શબ્દો$partialTag",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.failedPages.isNotEmpty()) ext.gold else ext.textMuted
                                    )
                                }
                                IconButton(
                                    onClick = { onOpenOrSharePdf(item, false, false) },
                                    enabled = !state.isExportingPdf
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = "Open PDF", tint = ext.emerald, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { onDeleteHistoryRecord(item.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = ext.coral, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            } else {
                // =========================================================
                // ACTIVE TRANSLATION READER VIEW
                // =========================================================
                item {
                    DarkCard(elevated = true, accentBorder = ext.gold.copy(alpha = 0.5f)) {
                        Text(
                            active.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            fontFamily = fontFamilyForScript(active.title)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${active.sourceType} • ${active.sourceLanguage} → ${active.targetLanguage} • ${active.pages.size} પૃષ્ઠો • ${active.glossary.size} કીવર્ડ્સ",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.emerald,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (active.failedPages.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ext.gold.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, ext.gold.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = ext.gold, modifier = Modifier.size(18.dp))
                                    Text(
                                        "પૃષ્ઠ ${active.failedPages.joinToString(", ")} અસ્થાયી ભૂલથી બાકી રહ્યા છે. બાકી બધા પૃષ્ઠો સાચવેલા છે અને PDF માં સામેલ છે.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))

                        // Reader Mode + Font Controls
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterPill(
                                label = "ફક્ત ભાષાંતર",
                                selected = !state.bilingualView,
                                onClick = { onBilingualViewChange(false) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterPill(
                                label = "Bilingual સરખામણી",
                                selected = state.bilingualView,
                                onClick = { onBilingualViewChange(true) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("ફોન્ટ:", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                                TextButton(onClick = { onAdjustFontSize(state.readerFontSizeSp - 1.5f) }) { Text("A-") }
                                Text("${state.readerFontSizeSp.toInt()}sp", style = MaterialTheme.typography.labelSmall)
                                TextButton(onClick = { onAdjustFontSize(state.readerFontSizeSp + 1.5f) }) { Text("A+") }
                            }
                            Row {
                                IconButton(onClick = {
                                    clipboard.setText(AnnotatedString(active.combinedTranslatedText))
                                    onShowMessage("સંપૂર્ણ ભાષાંતર કોપી થયું!")
                                }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, active.title)
                                        putExtra(Intent.EXTRA_TEXT, active.combinedTranslatedText)
                                    }
                                    context.startActivity(Intent.createChooser(share, "Share Translation"))
                                }) {
                                    Icon(Icons.Default.Share, contentDescription = "Share", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }

                        // Instant PDF Open & Share + Save to Phone Storage
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ext.emerald.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, ext.emerald.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = ext.emerald, modifier = Modifier.size(18.dp))
                                    Text(
                                        if (active.savedPdfPath.isNotBlank()) "PDF તૈયાર છે — ખોલો, શેર કરો અથવા સેવ કરો"
                                        else "ભાષાંતરને PDF સ્વરૂપે મેળવો",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = ext.emerald
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { onOpenOrSharePdf(active, false, false) },
                                        enabled = !state.isExportingPdf,
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = ext.emerald)
                                    ) {
                                        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("PDF ખોલો", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = { onOpenOrSharePdf(active, false, true) },
                                        enabled = !state.isExportingPdf,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("PDF શેર કરો", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = {
                                            pendingExportBilingual = false
                                            pdfExporter.launch(
                                                TranslatedPdfExporter.buildSafeFileName(active.title, active.targetLanguage, false)
                                            )
                                        },
                                        enabled = !state.isExportingPdf,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("સેવ Translated", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            pendingExportBilingual = true
                                            pdfExporter.launch(
                                                TranslatedPdfExporter.buildSafeFileName(active.title, active.targetLanguage, true)
                                            )
                                        },
                                        enabled = !state.isExportingPdf,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Bilingual PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (state.isExportingPdf) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                }

                // Translated Pages
                items(active.pages, key = { "${active.id}_p${it.pageNumber}" }) { block ->
                    val isWarningBlock = block.translatedText.trimStart().startsWith("[⚠️")
                    DarkCard(accentBorder = if (isWarningBlock) ext.gold.copy(alpha = 0.6f) else null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "પૃષ્ઠ ${block.pageNumber}" + if (block.usedVisionOcr) " • Vision OCR" else "",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ext.gold
                            )
                            com.example.ui.components.CompactSpeakerButton(
                                contentKey = "tr_${active.id}_${block.pageNumber}",
                                text = block.translatedText,
                                tts = com.example.ui.components.rememberGlobalTts(),
                                tint = ext.gold
                            )
                            TextButton(onClick = {
                                clipboard.setText(AnnotatedString(block.translatedText))
                                onShowMessage("પૃષ્ઠ ${block.pageNumber} કોપી થયું!")
                            }) {
                                Text("કોપી")
                            }
                        }
                        if (state.bilingualView && block.sourceText.isNotBlank()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("મૂળ લખાણ (${active.sourceLanguage})", style = MaterialTheme.typography.labelSmall, color = ext.textMuted, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        block.sourceText,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = (state.readerFontSizeSp - 1.5f).sp,
                                            lineHeight = (state.readerFontSizeSp + 4.5f).sp
                                        ),
                                        color = ext.textMuted
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        FormattedMarkdownText(
                            markdown = block.translatedText,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = fontFamilyForScript(block.translatedText),
                                fontSize = state.readerFontSizeSp.sp,
                                lineHeight = (state.readerFontSizeSp * 1.48f).sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Key UPSC Terminology Glossary + 1-Tap Save to Flashcards
                if (active.glossary.isNotEmpty()) {
                    item {
                        DarkCard(accentBorder = ext.emerald.copy(alpha = 0.55f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "મહત્વની UPSC શબ્દાવલી (${active.glossary.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ext.emerald
                                )
                                TextButton(onClick = { onSaveGlossaryToFlashcards(active) }) {
                                    Icon(Icons.Default.Style, contentDescription = null, modifier = Modifier.size(16.dp), tint = ext.gold)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Flashcards માં ઉમેરો", color = ext.gold)
                                }
                            }
                            HorizontalDivider(color = ext.cardBorder, modifier = Modifier.padding(vertical = 6.dp))
                            active.glossary.forEach { g ->
                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                    Text(
                                        "${g.term}  →  ${g.translation}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = fontFamilyForScript(g.translation)
                                    )
                                    if (g.contextNote.isNotBlank()) {
                                        Text(g.contextNote, style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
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
