package com.example.ui.screens.notebook

import com.example.ui.launchSafe
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.db.NotebookPageEntity
import com.example.data.importengine.MediaStorageAndBitmapUtils
import com.example.ui.components.SpeakerButton
import com.example.ui.components.TtsReadableText
import com.example.ui.components.UpscTopBar
import com.example.ui.viewmodel.NotebookUiState
import com.example.ui.viewmodel.NotebookViewModel
import java.io.File
import androidx.work.WorkInfo

// ------------------------------------------------------------- detail

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotebookDetailScreen(
    notebookId: Long,
    state: NotebookUiState,
    vm: NotebookViewModel,
    onOpenPage: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(notebookId) { vm.openNotebook(notebookId) }

    var showDelete by remember { mutableStateOf(false) }
    var cropTarget by remember { mutableStateOf<NotebookPageEntity?>(null) }
    val notebook = state.notebooks.firstOrNull { it.notebook.id == notebookId }
    val progress = state.progress
    val isRunning = state.workInfos.any { it.state == WorkInfo.State.RUNNING }

    // ---- import launchers
    var capturedUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        capturedUri?.let { uri -> vm.importCameraCapture(notebookId, uri) }
        capturedUri = null
    }
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) vm.importImages(notebookId, uris) }
    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launchSafe {
                val count = MediaStorageAndBitmapUtils.getPdfPageCount(context, uri)
                if (count > 0) vm.importPdf(notebookId, uri, count)
            }
        }
    }

    Scaffold(
        topBar = {
            UpscTopBar(
                title = notebook?.notebook?.title ?: "ચોપડી",
                subtitle = listOf(
                    notebook?.notebook?.subject,
                    notebook?.notebook?.topic
                ).filter { !it.isNullOrBlank() }.joinToString(" • ").ifBlank { null },
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showDelete = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "દૂર કરો")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(4.dp))

            // ---- import row
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val (_, uri) =
                            MediaStorageAndBitmapUtils.createCameraCaptureFileAndUri(context)
                        capturedUri = uri
                        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                            putExtra(MediaStore.EXTRA_OUTPUT, uri)
                            addFlags(
                                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        }
                        cameraLauncher.launch(intent)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.CameraAlt, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ફોટો")
                }
                OutlinedButton(
                    onClick = { galleryLauncher.launch(arrayOf("image/*")) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.PhotoLibrary, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ગેલેરી")
                }
                OutlinedButton(
                    onClick = { pdfLauncher.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.PictureAsPdf, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF")
                }
            }

            if (state.busy) {
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("ઉમેરી રહ્યા છીએ…")
                    }
                }
            }

            // ---- OCR processing card
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "AI વાંચન (OCR)",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        if (isRunning) {
                            IconButton(onClick = { vm.cancelProcessing() }) {
                                Icon(Icons.Filled.Stop, contentDescription = "અટકાવો")
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))

                    LanguageDropdown(
                        selected = state.processingLanguage,
                        onSelected = { vm.setProcessingLanguage(it) }
                    )
                    Spacer(Modifier.height(8.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "મફત AI ક્લાઉડ OCR",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "બંધ = 100% ઓફલાઇન",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.cloudConsent,
                            onCheckedChange = { vm.setCloudConsent(it) }
                        )
                    }

                    if (progress != null && progress.total > 0) {
                        Spacer(Modifier.height(10.dp))
                        val doneFrac = progress.done.toFloat() / progress.total
                        LinearProgressIndicator(
                            progress = { doneFrac },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "કુલ ${progress.total} • પૂર્ણ ${progress.done}",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                "બાકી ${progress.pending} • નિષ્ફળ ${progress.failed}" +
                                    (if (progress.deferredCount > 0) " • થંભાવેલા ${progress.deferredCount}" else ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (progress.failed > 0) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (isRunning) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "બેકગ્રાઉન્ડમાં ચાલુ — એપ બંધ કરો તોય પૂરું થશે.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.startProcessing() },
                            enabled = (progress?.pending ?: 0) > 0 ||
                                (progress?.failed ?: 0) > 0 ||
                                (progress?.deferredCount ?: 0) > 0 ||
                                (progress?.total == 0),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if ((progress?.failed ?: 0) > 0) "ફરી શરૂ (નિષ્ફળ સહિત)"
                                else "શરૂ કરો"
                            )
                        }
                    }
                }
            }

            // ---- pages grid
            Text(
                "પાનાં (${state.pages.size})",
                style = MaterialTheme.typography.titleMedium
            )
            if (state.pages.isEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Filled.Description,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "ઉપરના બટનથી ફોટો / ગેલેરી / PDF ઉમેરો",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 132.dp),
                    modifier = Modifier.height((((state.pages.size / 4) + 1) * 172).dp),
                    userScrollEnabled = false,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(state.pages, key = { it.id }) { page ->
                        PageThumbCard(
                            page = page,
                            onClick = { onOpenPage(page.id) },
                            onRotate = { vm.rotatePage(page) },
                            onMoveUp = { vm.movePage(page, -1) },
                            onMoveDown = { vm.movePage(page, 1) },
                            onCrop = { cropTarget = page },
                            onDelete = { vm.deletePage(page) }
                        )
                    }
                }
            }

            // ---- exports
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("એક્સપોર્ટ", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "મૂળ છબી + વાંચેલું લખાણ સાચવેલું • TXT / DOCX / PDF",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { vm.exportTxt(context, notebookId) },
                            enabled = state.pages.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) { Text("TXT") }
                        OutlinedButton(
                            onClick = { vm.exportDocx(context, notebookId) },
                            enabled = state.pages.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) { Text("DOCX") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.exportPdf(context, notebookId, originalOnly = false) },
                            enabled = state.pages.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) { Text("PDF (શોધી શકાય)") }
                        OutlinedButton(
                            onClick = { vm.exportPdf(context, notebookId, originalOnly = true) },
                            enabled = state.pages.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) { Text("PDF (મૂળ)") }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    cropTarget?.let { page ->
        CropDialog(
            page = page,
            onDismiss = { cropTarget = null },
            onCrop = { l, t, r, b ->
                cropTarget = null
                vm.cropPage(page, l, t, r, b)
            }
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("ચોપડી દૂર કરવી?") },
            text = { Text("બધા પાનાં, છબીઓ અને OCR ટેક્સ્ટ કાયમ માટે દૂર થશે.") },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    vm.deleteNotebook(notebookId)
                    onBack()
                }) { Text("દૂર કરો", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text("રહેવા દો") }
            }
        )
    }
}

@Composable
private fun PageThumbCard(
    page: NotebookPageEntity,
    onClick: () -> Unit,
    onRotate: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onCrop: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(onClick = onClick) {
        Column {
            Box {
                AsyncImage(
                    model = File(page.originalImagePath),
                    contentDescription = "પૃષ્ઠ ${page.pageNumber}",
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
                if (page.processingStatus == NotebookPageEntity.STATUS_DONE) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(20.dp)
                    ) {
                        Icon(
                            Icons.Filled.Save,
                            contentDescription = "વાંચેલું",
                            tint = Color(0xFF4CAF50),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else if (page.processingStatus == NotebookPageEntity.STATUS_FAILED) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(20.dp)
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "નિષ્ફળ",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "વધુ",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                androidx.compose.material3.DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false }
                ) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("ઉપર ખસેડો") },
                        leadingIcon = { Icon(Icons.Filled.ArrowUpward, null) },
                        onClick = { menuOpen = false; onMoveUp() }
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("નીચે ખસેડો") },
                        leadingIcon = { Icon(Icons.Filled.ArrowDownward, null) },
                        onClick = { menuOpen = false; onMoveDown() }
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("90° ફેરવો") },
                        leadingIcon = { Icon(Icons.Filled.RotateRight, null) },
                        onClick = { menuOpen = false; onRotate() }
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("ક્રોપ કરો") },
                        leadingIcon = { Icon(Icons.Filled.Crop, null) },
                        onClick = { menuOpen = false; onCrop() }
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("દૂર કરો", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Delete,
                                null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = { menuOpen = false; onDelete() }
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "પૃષ્ઠ ${page.pageNumber}",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    when (page.processingStatus) {
                        NotebookPageEntity.STATUS_DONE ->
                            if (page.lowConfidence) "⚠ ${page.engineConfidence}%" else "✓"
                        NotebookPageEntity.STATUS_PROCESSING -> "…"
                        NotebookPageEntity.STATUS_FAILED -> "⚠"
                        else -> "•"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when (page.processingStatus) {
                        NotebookPageEntity.STATUS_DONE ->
                            if (page.lowConfidence) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary
                        NotebookPageEntity.STATUS_FAILED -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

// ------------------------------------------------------------ crop dialog

@Composable
private fun CropDialog(
    page: NotebookPageEntity,
    onDismiss: () -> Unit,
    onCrop: (left: Float, top: Float, right: Float, bottom: Float) -> Unit
) {
    var left by remember { mutableFloatStateOf(0f) }
    var top by remember { mutableFloatStateOf(0f) }
    var right by remember { mutableFloatStateOf(1f) }
    var bottom by remember { mutableFloatStateOf(1f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ક્રોપ — પૃષ્ઠ ${page.pageNumber}") },
        text = {
            Column {
                Text(
                    "ખિસ્સા સરકાવીને જરૂરી ભાગ પસંદ કરો",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Text("ડાબો કિનારો: ${(left * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = left,
                    onValueChange = { v -> left = v.coerceAtMost(right - 0.1f) },
                    valueRange = 0f..0.9f
                )
                Text("ઉપરનો કિનારો: ${(top * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = top,
                    onValueChange = { v -> top = v.coerceAtMost(bottom - 0.1f) },
                    valueRange = 0f..0.9f
                )
                Text("જમણો કિનારો: ${(right * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = right,
                    onValueChange = { v -> right = v.coerceAtLeast(left + 0.1f) },
                    valueRange = 0.1f..1f
                )
                Text("નીચેનો કિનારો: ${(bottom * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = bottom,
                    onValueChange = { v -> bottom = v.coerceAtLeast(top + 0.1f) },
                    valueRange = 0.1f..1f
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onCrop(left, top, right, bottom) }) { Text("ક્રોપ કરો") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}

// --------------------------------------------------------- page view/edit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotebookPageViewScreen(
    pageId: Long,
    state: NotebookUiState,
    vm: NotebookViewModel,
    onBack: () -> Unit
) {
    LaunchedEffect(pageId) { vm.openPage(pageId) }
    DisposableEffect(pageId) { onDispose { vm.closePage() } }

    val page = state.currentPage?.takeIf { it.id == pageId }
    // null until the user types/undoes — then the edited value wins over the flow.
    var editedText by remember(pageId) { mutableStateOf<String?>(null) }
    val text = editedText ?: page?.correctedText ?: page?.extractedText ?: ""
    var viewMode by remember(pageId) { mutableStateOf(true) }
    val tts = com.example.ui.components.rememberGlobalTts()

    Scaffold(
        topBar = {
            UpscTopBar(
                title = "પૃષ્ઠ ${page?.pageNumber ?: ""}",
                subtitle = page?.let {
                    when (it.processingStatus) {
                        NotebookPageEntity.STATUS_DONE -> "OCR પૂર્ણ"
                        NotebookPageEntity.STATUS_PROCESSING -> "OCR ચાલુ…"
                        NotebookPageEntity.STATUS_FAILED -> "OCR નિષ્ફળ"
                        else -> "OCR બાકી"
                    }
                },
                onBack = onBack,
                actions = {
                    IconButton(onClick = { viewMode = !viewMode }) {
                        Icon(
                            if (viewMode) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (viewMode) "સુધારવાની સ્થિતિ" else "વાંચવાની સ્થિતિ"
                        )
                    }
                }
            )
        }
    ) { padding ->
        if (page == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val wide = maxWidth >= 600.dp

            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    PageImagePanel(
                        page = page,
                        modifier = Modifier.weight(0.9f).fillMaxSize()
                    )
                    PageTextPanel(
                        page = page,
                        text = text,
                        viewMode = viewMode,
                        tts = tts,
                        vm = vm,
                        onTextChange = {
                            editedText = it
                            vm.cachePageText(pageId, it)
                        },
                        onSave = { vm.saveCorrection(pageId, text) },
                        onUndo = { vm.undoEdit(pageId)?.let { t -> editedText = t } },
                        onRedo = { vm.redoEdit(pageId)?.let { t -> editedText = t } },
                        onReset = {
                            editedText = null
                            vm.resetPage(pageId, text)
                        },
                        modifier = Modifier.weight(1.1f).fillMaxSize()
                    )
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    PageImagePanel(
                        page = page,
                        modifier = Modifier.fillMaxWidth().height(240.dp)
                    )
                    PageTextPanel(
                        page = page,
                        text = text,
                        viewMode = viewMode,
                        tts = tts,
                        vm = vm,
                        onTextChange = {
                            editedText = it
                            vm.cachePageText(pageId, it)
                        },
                        onSave = { vm.saveCorrection(pageId, text) },
                        onUndo = { vm.undoEdit(pageId)?.let { t -> editedText = t } },
                        onRedo = { vm.redoEdit(pageId)?.let { t -> editedText = t } },
                        onReset = {
                            editedText = null
                            vm.resetPage(pageId, text)
                        },
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PageImagePanel(page: NotebookPageEntity, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        ),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = File(page.originalImagePath),
            contentDescription = "મૂળ છબી",
            modifier = Modifier.fillMaxSize().padding(8.dp),
            contentScale = androidx.compose.ui.layout.ContentScale.Fit
        )
    }
}

@Composable
private fun PageTextPanel(
    page: NotebookPageEntity,
    text: String,
    viewMode: Boolean,
    tts: com.example.data.tts.GlobalTtsManager,
    vm: NotebookViewModel,
    onTextChange: (String) -> Unit,
    onSave: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(8.dp)
    ) {
        // status banner
        if (page.lowConfidence && page.processingStatus == NotebookPageEntity.STATUS_DONE) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                )
            ) {
                Text(
                    "⚠ OCR ખાતરી ઓછી (${page.engineConfidence}%) — લખાણ તપાસી " +
                        "સુધારો, પછી 'સાચવો' દબાવો.",
                    modifier = Modifier.padding(10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        // toolbar
        Row(verticalAlignment = Alignment.CenterVertically) {
            SpeakerButton(
                contentKey = "nb_page_${page.id}",
                text = text,
                tts = tts
            )
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onUndo, enabled = vm.canUndo(page.id)) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "પાછું")
            }
            IconButton(onClick = onRedo, enabled = vm.canRedo(page.id)) {
                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "આગળ")
            }
            IconButton(onClick = onReset) {
                Icon(Icons.Filled.Refresh, contentDescription = "મૂળ OCR પર")
            }
            Spacer(Modifier.weight(1f))
            if (!viewMode) {
                Button(onClick = onSave) {
                    Icon(Icons.Filled.Save, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("સાચવો")
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "સ્થિતિ: " + when (page.processingStatus) {
                    NotebookPageEntity.STATUS_DONE -> "OCR પૂર્ણ (${page.engineConfidence}%)"
                    NotebookPageEntity.STATUS_PROCESSING -> "OCR ચાલુ…"
                    NotebookPageEntity.STATUS_FAILED -> "નિષ્ફળ — ફરી પ્રયાસ કરો"
                    NotebookPageEntity.STATUS_DEFERRED -> "એન્જિન બાકી"
                    else -> "બાકી"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(8.dp))

        if (viewMode) {
            TtsReadableText(
                contentKey = "nb_page_${page.id}",
                text = text,
                tts = tts,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                modifier = Modifier.fillMaxWidth().height(320.dp),
                label = { Text("લખાણ સુધારો (મૂળ OCR અલગ સચવાય છે)") }
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}


