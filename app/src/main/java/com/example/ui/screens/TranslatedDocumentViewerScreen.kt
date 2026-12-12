package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material.icons.filled.Description
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.TranslatedDocumentEntity
import com.example.data.db.TranslatedPageEntity
import com.example.data.translator.TranslatedPageBlock
import com.example.data.translator.TranslatedPdfAndTextExporter
import com.example.data.translator.TranslationQualityStatus
import com.example.ui.components.DarkCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.TranslatorUiState
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun TranslatedDocumentViewerScreen(
    documentId: Long,
    state: TranslatorUiState,
    onBack: () -> Unit,
    onToggleBookmark: (TranslatedDocumentEntity) -> Unit,
    onUpdatePageTranslation: (TranslatedPageEntity, String) -> Unit,
    onUpdatePageBlock: (TranslatedPageEntity, Int, TranslatedPageBlock) -> Unit,
    onRetranslateBlock: (TranslatedPageEntity, Int) -> Unit,
    onUpdatePageNote: (TranslatedPageEntity, String) -> Unit,
    onAcceptPageVerified: (TranslatedPageEntity) -> Unit,
    onSwapTechnicalTerm: (TranslatedPageEntity, String, String) -> Unit,
    onSendToFlashcard: (String, String, TranslatedPageEntity, String) -> Unit,
    onSendToPyq: (String, TranslatedPageEntity, String) -> Unit,
    onRegenerateExports: suspend (Long, Boolean?) -> TranslatedDocumentEntity?,
    onBuildShareIntent: (File, String, String) -> android.content.Intent
) {
    val ext = LocalUpscColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val doc = state.documents.find { it.id == documentId }
    val pages = remember(state.allPages, documentId) {
        state.allPages.filter { it.documentId == documentId }.sortedBy { it.pageNumber }
    }

    var pageIndex by remember(documentId, pages.size) { mutableIntStateOf(0) }
    val activePage = pages.getOrNull(pageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0)))

    var viewMode by remember { mutableStateOf("SIDE_BY_SIDE") } // SIDE_BY_SIDE, GUJARATI, ORIGINAL
    var showOriginalVisualLabels by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1f) }

    // Dialog states
    var showEditFullPageDialog by remember { mutableStateOf(false) }
    var editingBlockInfo by remember { mutableStateOf<Pair<Int, TranslatedPageBlock>?>(null) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var showTermSwapDialog by remember { mutableStateOf(false) }
    var showVerificationDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (!isFullscreen) {
                UpscTopBar(
                    title = doc?.title ?: "દસ્તાવેજ વ્યુઅર",
                    subtitle = if (pages.isNotEmpty()) {
                        "પૃષ્ઠ ${pageIndex + 1} / ${pages.size} • ${doc?.subjectCategory ?: ""}"
                    } else "ઓફલાઇન દ્વિભાષી વાચક",
                    onBack = onBack,
                    actions = {
                        if (doc != null) {
                            IconButton(onClick = { onToggleBookmark(doc) }) {
                                Icon(
                                    imageVector = if (doc.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = "બુકમાર્ક",
                                    tint = if (doc.isBookmarked) ext.gold else Color.White
                                )
                            }
                            IconButton(onClick = { showExportDialog = true }, modifier = Modifier.testTag("viewer_export_btn")) {
                                Icon(Icons.Default.Share, contentDescription = "Export & Share", tint = Color.White)
                            }
                        }
                    }
                )
            }
        }
    ) { padding ->
        if (doc == null || pages.isEmpty() || activePage == null) {
            Box(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), contentAlignment = Alignment.Center) {
                EmptyStateCard(
                    icon = Icons.Default.Description,
                    title = "પૃષ્ઠો ઉપલબ્ધ નથી",
                    subtitle = "આ દસ્તાવેજ માટે કોઈ અનુવાદિત પૃષ્ઠ મળ્યું નથી."
                )
            }
            return@Scaffold
        }

        val blocks = remember(activePage.blocksJson) {
            TranslatedPdfAndTextExporter.decodeBlocks(activePage.blocksJson)
        }
        val visualLabels = remember(activePage.visualLabelsJson) {
            TranslatedPdfAndTextExporter.decodeVisualLabels(activePage.visualLabelsJson)
        }
        val qualityStatus = TranslationQualityStatus.fromName(activePage.qualityStatus)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Controls Bar: View Mode Toggle + Fullscreen + Page Pager
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ext.cardSurface)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterPill("બંને (Both)", viewMode == "SIDE_BY_SIDE", { viewMode = "SIDE_BY_SIDE" })
                    FilterPill("ગુજરાતી", viewMode == "GUJARATI", { viewMode = "GUJARATI" })
                    FilterPill("મૂળ (Original)", viewMode == "ORIGINAL", { viewMode = "ORIGINAL" })
                }
                IconButton(onClick = { isFullscreen = !isFullscreen }) {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        contentDescription = "Fullscreen",
                        tint = ext.lavenderAccent
                    )
                }
            }

            // Page Pager & Verification Status Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { if (pageIndex > 0) pageIndex-- },
                        enabled = pageIndex > 0
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "પૂર્વ પૃષ્ઠ")
                    }
                    Text(
                        text = "પૃષ્ઠ ${activePage.pageNumber} / ${pages.size}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = { if (pageIndex < pages.lastIndex) pageIndex++ },
                        enabled = pageIndex < pages.lastIndex
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "આગળનું પૃષ્ઠ")
                    }
                }

                Surface(
                    onClick = { showVerificationDialog = true },
                    shape = RoundedCornerShape(50),
                    color = (if (qualityStatus.isWarning) ext.gold else ext.emerald).copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, (if (qualityStatus.isWarning) ext.gold else ext.emerald).copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Verified, contentDescription = null, tint = if (qualityStatus.isWarning) ext.gold else ext.emerald, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = qualityStatus.labelGu,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (qualityStatus.isWarning) ext.gold else ext.emerald
                        )
                    }
                }
            }

            // Main Split / Single Content Area
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                val isWide = maxWidth >= 600.dp

                val originalPane: @Composable (Modifier) -> Unit = { paneMod ->
                    LazyColumn(
                        modifier = paneMod,
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            DarkCard(accentBorder = ext.cyan) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("મૂળ પૃષ્ઠ (${activePage.detectedLanguage})", style = MaterialTheme.typography.titleSmall, color = ext.cyan)
                                    Text("Zoom: ${"%.1f".format(zoomScale)}x", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                                }
                                Spacer(Modifier.height(6.dp))
                                val imgFile = activePage.originalImagePath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
                                val bitmap = remember(imgFile?.absolutePath) {
                                    imgFile?.let { BitmapFactory.decodeFile(it.absolutePath) }
                                }
                                if (bitmap != null) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 320.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.White)
                                            .pointerInput(Unit) {
                                                detectTransformGestures { _, _, zoom, _ ->
                                                    zoomScale = (zoomScale * zoom).coerceIn(1f, 3.5f)
                                                }
                                            }
                                    ) {
                                        Image(
                                            bitmap = bitmap.asImageBitmap(),
                                            contentDescription = "Original page preview",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .graphicsLayer(scaleX = zoomScale, scaleY = zoomScale)
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                }
                                SelectionContainer {
                                    Text(
                                        text = activePage.originalText.ifBlank { "[મૂળ લખાણ ઉપલબ્ધ નથી]" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                val gujaratiPane: @Composable (Modifier) -> Unit = { paneMod ->
                    LazyColumn(
                        modifier = paneMod,
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Action Toolbar for Gujarati Page
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(onClick = { showEditFullPageDialog = true }) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("સંપૂર્ણ સુધારો")
                                }
                                OutlinedButton(onClick = { showTermSwapDialog = true }) {
                                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("શબ્દ બદલો")
                                }
                                OutlinedButton(onClick = { showNoteDialog = true }) {
                                    Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("નોંધ")
                                }
                                OutlinedButton(onClick = {
                                    clipboard.setText(AnnotatedString(activePage.translatedText))
                                }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("કોપી")
                                }
                                if (qualityStatus.isWarning) {
                                    Button(
                                        onClick = { onAcceptPageVerified(activePage) },
                                        colors = ButtonDefaults.buttonColors(containerColor = ext.emerald)
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("સ્વીકારો", color = Color.Black)
                                    }
                                }
                            }
                        }

                        // Visual Elements / Maps / Diagrams Annotation Card
                        if (visualLabels.isNotEmpty()) {
                            item {
                                DarkCard(accentBorder = ext.gold) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("નકશા / ચિત્ર / ડાયાગ્રામ લેબલ્સ", style = MaterialTheme.typography.titleSmall, color = ext.gold)
                                        FilterPill(
                                            label = if (showOriginalVisualLabels) "મૂળ લેબલ્સ" else "ગુજરાતી લેબલ્સ",
                                            selected = !showOriginalVisualLabels,
                                            onClick = { showOriginalVisualLabels = !showOriginalVisualLabels }
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    visualLabels.forEach { lbl ->
                                        Text(
                                            text = if (showOriginalVisualLabels) "• ${lbl.originalLabel}" else "• ${lbl.translatedLabel} (${lbl.originalLabel})",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }

                        // Personal Note Card
                        if (activePage.personalNote.isNotBlank()) {
                            item {
                                DarkCard(accentBorder = ext.lavenderAccent) {
                                    Text("વ્યક્તિગત નોંધ", style = MaterialTheme.typography.labelMedium, color = ext.lavenderAccent)
                                    Text(activePage.personalNote, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }

                        // Structured Blocks (or Plain Text if no blocks)
                        if (blocks.isEmpty()) {
                            item {
                                DarkCard {
                                    SelectionContainer {
                                        Text(
                                            text = activePage.translatedText.ifBlank { "[અનુવાદિત લખાણ ખાલી છે]" },
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    }
                                }
                            }
                        } else {
                            itemsIndexed(blocks) { idx, block ->
                                DarkCard(
                                    accentBorder = if (block.isUnclear) ext.coral else null,
                                    elevated = block.blockType == "HEADING"
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = block.blockType,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.lavenderAccent
                                        )
                                        Row {
                                            IconButton(onClick = { editingBlockInfo = idx to block }, modifier = Modifier.size(30.dp)) {
                                                Icon(Icons.Default.Edit, contentDescription = "સંપાદિત કરો", modifier = Modifier.size(16.dp), tint = ext.cyan)
                                            }
                                            IconButton(onClick = { onRetranslateBlock(activePage, idx) }, modifier = Modifier.size(30.dp)) {
                                                Icon(Icons.Default.Refresh, contentDescription = "ફરી અનુવાદ", modifier = Modifier.size(16.dp), tint = ext.emerald)
                                            }
                                            IconButton(
                                                onClick = {
                                                    onSendToFlashcard(
                                                        block.originalText.take(120).ifBlank { doc.title },
                                                        block.translatedText,
                                                        activePage,
                                                        doc.subjectCategory
                                                    )
                                                },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(Icons.Default.Style, contentDescription = "ફ્લેશકાર્ડમાં ઉમેરો", modifier = Modifier.size(16.dp), tint = ext.gold)
                                            }
                                            IconButton(
                                                onClick = {
                                                    onSendToPyq(block.translatedText, activePage, doc.subjectCategory)
                                                },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(Icons.Default.Quiz, contentDescription = "PYQ માં ઉમેરો", modifier = Modifier.size(16.dp), tint = ext.brightViolet)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    if (block.blockType == "TABLE" && block.rowsTranslated.isNotEmpty()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            block.rowsTranslated.forEachIndexed { rIdx, r ->
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = if (rIdx == 0) ext.primaryPurple.copy(alpha = 0.3f) else ext.cardSurface
                                                ) {
                                                    Text(
                                                        text = r.joinToString("  |  "),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = if (rIdx == 0) FontWeight.Bold else FontWeight.Normal,
                                                        modifier = Modifier.fillMaxWidth().padding(8.dp)
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        SelectionContainer {
                                            Text(
                                                text = block.translatedText.ifBlank { block.originalText },
                                                style = when (block.blockType) {
                                                    "HEADING" -> MaterialTheme.typography.titleMedium
                                                    "SUBHEADING" -> MaterialTheme.typography.titleSmall
                                                    else -> MaterialTheme.typography.bodyMedium
                                                },
                                                fontWeight = if (block.blockType in listOf("HEADING", "SUBHEADING")) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                when (viewMode) {
                    "ORIGINAL" -> originalPane(Modifier.fillMaxSize())
                    "GUJARATI" -> gujaratiPane(Modifier.fillMaxSize())
                    else -> {
                        if (isWide) {
                            Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                originalPane(Modifier.weight(1f).fillMaxSize())
                                gujaratiPane(Modifier.weight(1f).fillMaxSize())
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                originalPane(Modifier.weight(0.42f).fillMaxWidth())
                                gujaratiPane(Modifier.weight(0.58f).fillMaxWidth())
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialogs
    if (showEditFullPageDialog && activePage != null) {
        var editedText by remember(activePage.id) { mutableStateOf(activePage.translatedText) }
        AlertDialog(
            onDismissRequest = { showEditFullPageDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("પૃષ્ઠ #${activePage.pageNumber} અનુવાદ સુધારો") },
            text = {
                OutlinedTextField(
                    value = editedText,
                    onValueChange = { editedText = it },
                    minLines = 7,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onUpdatePageTranslation(activePage, editedText)
                    showEditFullPageDialog = false
                }) { Text("સાચવો") }
            },
            dismissButton = {
                TextButton(onClick = { showEditFullPageDialog = false }) { Text("રદ") }
            }
        )
    }

    editingBlockInfo?.let { (bIdx, block) ->
        if (activePage != null) {
            var blockTxt by remember(bIdx, block) { mutableStateOf(block.translatedText) }
            AlertDialog(
                onDismissRequest = { editingBlockInfo = null },
                containerColor = ext.cardElevated,
                title = { Text("ફકરો/બ્લોક સુધારો (${block.blockType})") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(block.originalText.take(220), style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        OutlinedTextField(value = blockTxt, onValueChange = { blockTxt = it }, minLines = 5, modifier = Modifier.fillMaxWidth())
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onUpdatePageBlock(activePage, bIdx, block.copy(translatedText = blockTxt.trim()))
                        editingBlockInfo = null
                    }) { Text("સાચવો") }
                },
                dismissButton = { TextButton(onClick = { editingBlockInfo = null }) { Text("રદ") } }
            )
        }
    }

    if (showNoteDialog && activePage != null) {
        var noteText by remember(activePage.id) { mutableStateOf(activePage.personalNote) }
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("વ્યક્તિગત UPSC નોંધ ઉમેરો") },
            text = {
                OutlinedTextField(value = noteText, onValueChange = { noteText = it }, minLines = 3, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(onClick = {
                    onUpdatePageNote(activePage, noteText)
                    showNoteDialog = false
                }) { Text("સાચવો") }
            },
            dismissButton = { TextButton(onClick = { showNoteDialog = false }) { Text("રદ") } }
        )
    }

    if (showTermSwapDialog && activePage != null) {
        var oldWord by remember { mutableStateOf("") }
        var newWord by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTermSwapDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("પારિભાષિક શબ્દ બદલો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = oldWord, onValueChange = { oldWord = it }, label = { Text("હાલનો શબ્દ") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = newWord, onValueChange = { newWord = it }, label = { Text("નવો ગુજરાતી શબ્દ") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSwapTechnicalTerm(activePage, oldWord, newWord)
                    showTermSwapDialog = false
                }) { Text("બદલો") }
            },
            dismissButton = { TextButton(onClick = { showTermSwapDialog = false }) { Text("રદ") } }
        )
    }

    if (showVerificationDialog && activePage != null) {
        AlertDialog(
            onDismissRequest = { showVerificationDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("અનુવાદ ચકાસણી રિપોર્ટ") },
            text = {
                Text(activePage.verificationNotes.ifBlank { "સ્વયંસંચાલિત ચકાસણી પૂર્ણ છે." })
            },
            confirmButton = {
                TextButton(onClick = { showVerificationDialog = false }) { Text("બંધ કરો") }
            }
        )
    }

    if (showExportDialog && doc != null) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("PDF & Text એક્સપોર્ટ / શેર") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            scope.launch {
                                val updated = onRegenerateExports(doc.id, false) ?: doc
                                val pdfFile = File(updated.translatedPdfPath)
                                if (pdfFile.exists()) {
                                    context.startActivity(
                                        android.content.Intent.createChooser(
                                            onBuildShareIntent(pdfFile, "application/pdf", "${doc.title} (Gujarati PDF)"),
                                            "ગુજરાતી-માત્ર PDF શેર કરો"
                                        )
                                    )
                                }
                                showExportDialog = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("export_gujarati_only_pdf_btn")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("1. ગુજરાતી-માત્ર PDF શેર કરો")
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                val updated = onRegenerateExports(doc.id, true) ?: doc
                                val pdfFile = File(updated.translatedPdfPath)
                                if (pdfFile.exists()) {
                                    context.startActivity(
                                        android.content.Intent.createChooser(
                                            onBuildShareIntent(pdfFile, "application/pdf", "${doc.title} (Combined PDF)"),
                                            "મૂળ + ગુજરાતી સંયુક્ત PDF શેર કરો"
                                        )
                                    )
                                }
                                showExportDialog = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ext.brightViolet),
                        modifier = Modifier.fillMaxWidth().testTag("export_combined_pdf_btn")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("2. મૂળ + ગુજરાતી સંયુક્ત PDF")
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val updated = onRegenerateExports(doc.id, null) ?: doc
                                val txtFile = File(updated.translatedTextPath)
                                if (txtFile.exists()) {
                                    context.startActivity(
                                        android.content.Intent.createChooser(
                                            onBuildShareIntent(txtFile, "text/plain", "${doc.title} (Gujarati Text)"),
                                            "ગુજરાતી Text શેર કરો"
                                        )
                                    )
                                }
                                showExportDialog = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("export_gujarati_txt_btn")
                    ) { Text("3. ગુજરાતી Text (.txt) શેર કરો") }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val updated = onRegenerateExports(doc.id, null) ?: doc
                                val biFile = File(updated.bilingualTextPath)
                                if (biFile.exists()) {
                                    context.startActivity(
                                        android.content.Intent.createChooser(
                                            onBuildShareIntent(biFile, "text/plain", "${doc.title} (Bilingual)"),
                                            "દ્વિભાષી Text શેર કરો"
                                        )
                                    )
                                }
                                showExportDialog = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("export_bilingual_txt_btn")
                    ) { Text("4. દ્વિભાષી (Original + Gujarati) .txt") }
                    OutlinedButton(
                        onClick = {
                            val allText = TranslatedPdfAndTextExporter.buildGujaratiPlainText(doc, pages)
                            clipboard.setText(AnnotatedString(allText))
                            showExportDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("બધા પૃષ્ઠનો ગુજરાતી ટેક્સ્ટ કોપી કરો")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("રદ") }
            }
        )
    }
}
