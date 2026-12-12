package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.db.ImportJobEntity
import com.example.data.importengine.ExtractionMode
import com.example.data.importengine.ImportProgressState
import com.example.data.importengine.ImportSourceDescriptor
import com.example.data.importengine.InputLanguage
import com.example.data.importengine.MediaStorageAndBitmapUtils
import com.example.ui.theme.LocalUpscColors
import com.example.ui.theme.PastelAmberBg
import com.example.ui.theme.PastelAmberIcon
import com.example.ui.theme.PastelBlueBg
import com.example.ui.theme.PastelBlueIcon
import com.example.ui.theme.PastelGreenBg
import com.example.ui.theme.PastelGreenIcon
import com.example.ui.theme.PastelRoseBg
import com.example.ui.theme.PastelRoseIcon
import com.example.data.importengine.OutputLanguage
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ImageEditorAndPreviewDialog(
    imagePath: String,
    onDismiss: () -> Unit,
    onImageUpdated: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = LocalUpscColors.current

    var activePath by remember(imagePath) { mutableStateOf(imagePath) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var cropMode by remember { mutableStateOf(false) }
    var cropLeft by remember { mutableFloatStateOf(0.05f) }
    var cropTop by remember { mutableFloatStateOf(0.05f) }
    var cropRight by remember { mutableFloatStateOf(0.95f) }
    var cropBottom by remember { mutableFloatStateOf(0.95f) }
    var isProcessing by remember { mutableStateOf(false) }

    val canEditLocalFile = !activePath.startsWith("content://") && File(activePath).exists()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ઇમેજ પ્રીવ્યુ • ઝૂમ / રોટેટ / ક્રોપ", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "બંધ કરો")
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(ext.cardSurface)
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 4.5f)
                                if (scale > 1f) {
                                    offsetX += pan.x
                                    offsetY += pan.y
                                } else {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val model: Any = if (activePath.startsWith("content://")) Uri.parse(activePath) else File(activePath)
                    AsyncImage(
                        model = model,
                        contentDescription = "પ્રીવ્યુ ઇમેજ",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offsetX,
                                translationY = offsetY
                            )
                    )
                    if (isProcessing) {
                        CircularProgressIndicator(color = ext.lavenderAccent)
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.ZoomIn, contentDescription = null, tint = ext.cyan, modifier = Modifier.size(18.dp))
                    Slider(
                        value = scale,
                        onValueChange = {
                            scale = it
                            if (it <= 1.02f) {
                                offsetX = 0f
                                offsetY = 0f
                            }
                        },
                        valueRange = 1f..4.5f,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { scale = 1f; offsetX = 0f; offsetY = 0f }) {
                        Text("1x")
                    }
                }

                if (canEditLocalFile && onImageUpdated != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    isProcessing = true
                                    val rotated = MediaStorageAndBitmapUtils.rotateImage90(context, activePath)
                                    isProcessing = false
                                    if (rotated != null) {
                                        activePath = rotated
                                        onImageUpdated(rotated)
                                    }
                                }
                            },
                            enabled = !isProcessing,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("90° રોટેટ")
                        }
                        OutlinedButton(
                            onClick = { cropMode = !cropMode },
                            enabled = !isProcessing,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (cropMode) "ક્રોપ છુપાવો" else "ક્રોપ કરો")
                        }
                    }

                    if (cropMode) {
                        Spacer(Modifier.height(6.dp))
                        DarkCard {
                            Text(
                                "ક્રોપ ફ્રેમ (${(cropLeft * 100).toInt()}%..${(cropRight * 100).toInt()}% X, ${(cropTop * 100).toInt()}%..${(cropBottom * 100).toInt()}% Y)",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.cyan
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("ડાબે", style = MaterialTheme.typography.labelSmall)
                                    Slider(value = cropLeft, onValueChange = { cropLeft = it.coerceAtMost(cropRight - 0.1f) }, valueRange = 0f..0.85f)
                                    Text("ઉપર", style = MaterialTheme.typography.labelSmall)
                                    Slider(value = cropTop, onValueChange = { cropTop = it.coerceAtMost(cropBottom - 0.1f) }, valueRange = 0f..0.85f)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("જમણે", style = MaterialTheme.typography.labelSmall)
                                    Slider(value = cropRight, onValueChange = { cropRight = it.coerceAtLeast(cropLeft + 0.1f) }, valueRange = 0.15f..1f)
                                    Text("નીચે", style = MaterialTheme.typography.labelSmall)
                                    Slider(value = cropBottom, onValueChange = { cropBottom = it.coerceAtLeast(cropTop + 0.1f) }, valueRange = 0.15f..1f)
                                }
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        isProcessing = true
                                        val cropped = MediaStorageAndBitmapUtils.cropImageNormalized(
                                            context, activePath, cropLeft, cropTop, cropRight, cropBottom
                                        )
                                        isProcessing = false
                                        if (cropped != null) {
                                            activePath = cropped
                                            cropMode = false
                                            onImageUpdated(cropped)
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("ક્રોપ લાગુ કરો (Apply Crop)")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MultiImageAttachmentStrip(
    imagePaths: List<String>,
    onAddImages: (List<Uri>) -> Unit,
    onCaptureCamera: (File, String) -> Unit,
    onReplaceImage: (Int, String) -> Unit,
    onRemoveImage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalUpscColors.current
    var previewIndex by remember { mutableStateOf<Int?>(null) }
    var pendingCamFile by remember { mutableStateOf<File?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(6)
    ) { uris ->
        if (uris.isNotEmpty()) onAddImages(uris)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCamFile
        if (success && file != null && file.exists()) {
            onCaptureCamera(file, file.name)
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("જોડેલી છબીઓ / નકશા / ડાયાગ્રામ (${imagePaths.size})", style = MaterialTheme.typography.labelLarge, color = ext.lavenderAccent)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ગેલેરી", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = {
                        val (file, uri) = MediaStorageAndBitmapUtils.createCameraCaptureFileAndUri(context)
                        pendingCamFile = file
                        cameraLauncher.launch(uri)
                    }
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("કેમેરા", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        if (imagePaths.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                imagePaths.forEachIndexed { idx, path ->
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, ext.cardBorder, RoundedCornerShape(12.dp))
                            .clickable { previewIndex = idx }
                    ) {
                        val model: Any = if (path.startsWith("content://")) Uri.parse(path) else File(path)
                        AsyncImage(
                            model = model,
                            contentDescription = "જોડેલી છબી ${idx + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp),
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.7f),
                            onClick = { onRemoveImage(idx) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Close, contentDescription = "દૂર કરો", tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    previewIndex?.let { idx ->
        val path = imagePaths.getOrNull(idx)
        if (path != null) {
            ImageEditorAndPreviewDialog(
                imagePath = path,
                onDismiss = { previewIndex = null },
                onImageUpdated = { updated -> onReplaceImage(idx, updated) }
            )
        }
    }
}

@Composable
fun ImportSetupConfigPanel(
    title: String,
    subtitle: String,
    stagedSources: List<ImportSourceDescriptor>,
    extractionMode: ExtractionMode,
    inputLanguage: InputLanguage,
    outputLanguage: OutputLanguage,
    fullPdf: Boolean,
    pageStart: Int,
    pageEnd: Int,
    progressState: ImportProgressState,
    recoverableJob: ImportJobEntity?,
    onAddSourceUris: (List<Uri>) -> Unit,
    onAddCameraCapture: (File, String) -> Unit,
    onRemoveSource: (String) -> Unit,
    onUpdateConfig: (ExtractionMode, InputLanguage, OutputLanguage, Boolean, Int, Int) -> Unit,
    onStartImport: () -> Unit,
    onPauseImport: () -> Unit,
    onResumeImport: () -> Unit,
    onCancelImport: () -> Unit,
    onDiscardRecoverable: () -> Unit,
    startButtonLabel: String,
    startButtonTestTag: String,
    extraConfigContent: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    val ext = LocalUpscColors.current
    var pendingCamFile by remember { mutableStateOf<File?>(null) }
    var startText by remember(pageStart) { mutableStateOf(pageStart.toString()) }
    var endText by remember(pageEnd) { mutableStateOf(pageEnd.toString()) }

    val multiPdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onAddSourceUris(uris)
    }
    val multiPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(12)) { uris ->
        if (uris.isNotEmpty()) onAddSourceUris(uris)
    }
    val fileManagerPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onAddSourceUris(uris)
    }
    val cameraPicker = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = pendingCamFile
        if (ok && f != null && f.exists()) {
            onAddCameraCapture(f, f.name)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (recoverableJob != null && !progressState.isRunning) {
            DarkCard(accentBorder = ext.gold, elevated = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = ext.gold)
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("અધૂરું ઇમ્પોર્ટ ઉપલબ્ધ છે", style = MaterialTheme.typography.titleSmall, color = ext.gold)
                        Text(
                            "${recoverableJob.sourceSummary} • ${recoverableJob.completedPages}/${recoverableJob.totalPages} પૃષ્ઠ",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textMuted
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onResumeImport, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ફરી શરૂ કરો")
                    }
                    OutlinedButton(onClick = onDiscardRecoverable, modifier = Modifier.weight(1f)) {
                        Text("દૂર કરો")
                    }
                }
            }
        }

        DarkCard(elevated = true) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
            Spacer(Modifier.height(12.dp))

            // Upload Options Grid (PDF, Multiple PDFs, Photos, Camera, File Manager)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PastelQuickTile(
                    title = "PDF(s)",
                    subtitle = "એક / અનેક PDF",
                    icon = Icons.Default.PictureAsPdf,
                    backgroundColor = PastelBlueBg,
                    iconTint = PastelBlueIcon,
                    onClick = { multiPdfPicker.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.weight(1f).testTag("pick_multi_pdf_tile")
                )
                PastelQuickTile(
                    title = "ફોટા (Photos)",
                    subtitle = "JPG / PNG / WEBP",
                    icon = Icons.Default.Image,
                    backgroundColor = PastelGreenBg,
                    iconTint = PastelGreenIcon,
                    onClick = { multiPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.weight(1f).testTag("pick_multi_photo_tile")
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PastelQuickTile(
                    title = "કેમેરા (Camera)",
                    subtitle = "સીધો ફોટો લો",
                    icon = Icons.Default.CameraAlt,
                    backgroundColor = PastelAmberBg,
                    iconTint = PastelAmberIcon,
                    onClick = {
                        val (file, uri) = MediaStorageAndBitmapUtils.createCameraCaptureFileAndUri(context)
                        pendingCamFile = file
                        cameraPicker.launch(uri)
                    },
                    modifier = Modifier.weight(1f).testTag("pick_camera_tile")
                )
                PastelQuickTile(
                    title = "ફાઇલ મેનેજર",
                    subtitle = "PDF + Photos મિક્સ",
                    icon = Icons.Default.FolderOpen,
                    backgroundColor = PastelRoseBg,
                    iconTint = PastelRoseIcon,
                    onClick = { fileManagerPicker.launch(arrayOf("application/pdf", "image/*")) },
                    modifier = Modifier.weight(1f).testTag("pick_file_manager_tile")
                )
            }

            if (stagedSources.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("પસંદ કરેલ ફાઇલો (${stagedSources.size}):", style = MaterialTheme.typography.labelLarge, color = ext.lavenderAccent)
                Spacer(Modifier.height(6.dp))
                stagedSources.forEach { src ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = ext.cardElevated,
                        border = BorderStroke(1.dp, ext.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(src.displayName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (src.isPdf) "PDF • ${src.pageCount} પૃષ્ઠો" else "ફોટો / સ્કેન ઇમેજ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.cyan
                                )
                            }
                            IconButton(onClick = { onRemoveSource(src.id) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "દૂર કરો", tint = ext.coral, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            if (stagedSources.any { it.isPdf }) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("સંપૂર્ણ PDF (Full PDF Import)", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = fullPdf,
                        onCheckedChange = { checked ->
                            onUpdateConfig(extractionMode, inputLanguage, outputLanguage, checked, pageStart, pageEnd)
                        }
                    )
                }
                if (!fullPdf) {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startText,
                            onValueChange = {
                                startText = it
                                val s = it.toIntOrNull()?.coerceAtLeast(1) ?: 1
                                onUpdateConfig(extractionMode, inputLanguage, outputLanguage, false, s, pageEnd)
                            },
                            label = { Text("શરૂઆતનું પૃષ્ઠ") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endText,
                            onValueChange = {
                                endText = it
                                val e = it.toIntOrNull()?.coerceAtLeast(1) ?: 10
                                onUpdateConfig(extractionMode, inputLanguage, outputLanguage, false, pageStart, e)
                            },
                            label = { Text("છેલ્લું પૃષ્ઠ") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("એક્સટ્રેક્શન મોડ (Extraction Mode):", style = MaterialTheme.typography.labelLarge, color = ext.lavenderAccent)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExtractionMode.entries.forEach { m ->
                    FilterPill(
                        label = m.labelGu,
                        selected = extractionMode == m,
                        onClick = { onUpdateConfig(m, inputLanguage, outputLanguage, fullPdf, pageStart, pageEnd) },
                        modifier = Modifier.testTag("mode_${m.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("ઇનપુટ ભાષા (Source Language):", style = MaterialTheme.typography.labelLarge, color = ext.lavenderAccent)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InputLanguage.entries.forEach { lang ->
                    FilterPill(
                        label = lang.label,
                        selected = inputLanguage == lang,
                        onClick = { onUpdateConfig(extractionMode, lang, outputLanguage, fullPdf, pageStart, pageEnd) }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("આઉટપુટ ભાષા (Output Language):", style = MaterialTheme.typography.labelLarge, color = ext.lavenderAccent)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutputLanguage.entries.forEach { lang ->
                    FilterPill(
                        label = lang.label,
                        selected = outputLanguage == lang,
                        onClick = { onUpdateConfig(extractionMode, inputLanguage, lang, fullPdf, pageStart, pageEnd) }
                    )
                }
            }

            extraConfigContent()

            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onStartImport,
                enabled = stagedSources.isNotEmpty() && !progressState.isRunning,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth().testTag(startButtonTestTag)
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(startButtonLabel, fontWeight = FontWeight.Bold)
            }
        }

        if (progressState.isRunning || progressState.isPaused || progressState.errorMessage != null) {
            DarkCard(accentBorder = if (progressState.errorMessage != null) ext.coral else ext.lavenderAccent) {
                Text(
                    text = when {
                        progressState.isPaused -> "અટકાવેલ (Paused) • ${progressState.completedPages}/${progressState.totalPages}"
                        progressState.isRunning -> "પ્રક્રિયા ચાલુ... ${progressState.completedPages}/${progressState.totalPages} (બાકી: ${progressState.remainingPages})"
                        else -> progressState.statusMessage
                    },
                    style = MaterialTheme.typography.titleSmall
                )
                if (progressState.currentFileName.isNotBlank()) {
                    Text(
                        "${progressState.currentFileName} • પૃષ્ઠ #${progressState.currentPageNumber}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.cyan
                    )
                }
                if (progressState.totalPages > 0) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progressState.progressFraction },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                progressState.errorMessage?.let { err ->
                    Spacer(Modifier.height(6.dp))
                    Text(err, style = MaterialTheme.typography.bodySmall, color = ext.coral)
                }
                if (progressState.failedPages.isNotEmpty()) {
                    Text(
                        "નિષ્ફળ પૃષ્ઠો: ${progressState.failedPages.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.gold
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (progressState.isRunning) {
                        OutlinedButton(onClick = onPauseImport, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("થોભાવો (Pause)")
                        }
                    } else if (progressState.isPaused) {
                        Button(onClick = onResumeImport, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ફરી શરૂ કરો")
                        }
                    }
                    OutlinedButton(onClick = onCancelImport, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp), tint = ext.coral)
                        Spacer(Modifier.width(4.dp))
                        Text("રદ કરો", color = ext.coral)
                    }
                }
            }
        }
    }
}

@Composable
fun SplitSourceAndExtractedCard(
    selected: Boolean,
    onToggleSelect: (Boolean) -> Unit,
    previewImagePath: String,
    sourceFileName: String,
    pageNumber: Int,
    detectedLanguage: String,
    outputLanguage: String,
    extractionMode: String,
    confidenceLevel: String,
    needsReview: Boolean,
    unclearNotice: String,
    onEdit: () -> Unit,
    onReject: () -> Unit,
    onRecheckOcr: () -> Unit,
    onRecheckVision: () -> Unit,
    onChangeLanguage: (OutputLanguage) -> Unit,
    onReplacePreviewImage: ((String) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalUpscColors.current
    var showImageModal by remember { mutableStateOf(false) }
    var showLangMenu by remember { mutableStateOf(false) }

    DarkCard(
        accentBorder = when {
            needsReview -> ext.gold
            selected -> ext.primaryPurple.copy(alpha = 0.7f)
            else -> ext.cardBorder
        }
    ) {
        // Header row: Selection Checkbox + Metadata Badges
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Checkbox(checked = selected, onCheckedChange = onToggleSelect)
                Column {
                    Text(
                        text = "$sourceFileName • પૃષ્ઠ #$pageNumber",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$detectedLanguage → $outputLanguage • $extractionMode • વિશ્વસનીયતા: $confidenceLevel",
                        style = MaterialTheme.typography.labelSmall,
                        color = when (confidenceLevel) {
                            "HIGH" -> ext.emerald
                            "LOW" -> ext.coral
                            else -> ext.gold
                        }
                    )
                }
            }
            if (needsReview) {
                Surface(shape = RoundedCornerShape(50), color = ext.gold.copy(alpha = 0.2f)) {
                    Text(
                        "ચકાસણી જરૂરી",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.gold
                    )
                }
            }
        }

        if (unclearNotice.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Surface(shape = RoundedCornerShape(10.dp), color = ext.coral.copy(alpha = 0.16f)) {
                Text(
                    text = "⚠ [અસ્પષ્ટ] $unclearNotice",
                    modifier = Modifier.padding(8.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.coral
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Side-by-side Split on wider screens, top-bottom on compact screens
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val sideBySide = maxWidth >= 520.dp && previewImagePath.isNotBlank()
            if (sideBySide) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SourcePreviewThumbnailBox(
                        previewImagePath = previewImagePath,
                        onOpenZoom = { showImageModal = true },
                        modifier = Modifier.width(170.dp).height(210.dp)
                    )
                    Column(modifier = Modifier.weight(1f), content = content)
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (previewImagePath.isNotBlank()) {
                        SourcePreviewThumbnailBox(
                            previewImagePath = previewImagePath,
                            onOpenZoom = { showImageModal = true },
                            modifier = Modifier.fillMaxWidth().heightIn(max = 150.dp)
                        )
                    }
                    content()
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        // Action Bar: Edit, Reject, Recheck OCR, Recheck AI Vision, Change Language
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterPill(
                label = "સંપાદિત (Edit)",
                selected = false,
                onClick = onEdit
            )
            FilterPill(
                label = "નકારો (Reject)",
                selected = false,
                onClick = onReject
            )
            FilterPill(
                label = "ફરી OCR",
                selected = false,
                onClick = onRecheckOcr
            )
            FilterPill(
                label = "ફરી AI Vision",
                selected = false,
                onClick = onRecheckVision
            )
            FilterPill(
                label = "ભાષા બદલો",
                selected = showLangMenu,
                onClick = { showLangMenu = !showLangMenu }
            )
        }

        if (showLangMenu) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutputLanguage.entries.forEach { lang ->
                    FilterPill(
                        label = lang.label,
                        selected = outputLanguage == lang.code,
                        onClick = {
                            onChangeLanguage(lang)
                            showLangMenu = false
                        }
                    )
                }
            }
        }
    }

    if (showImageModal && previewImagePath.isNotBlank()) {
        ImageEditorAndPreviewDialog(
            imagePath = previewImagePath,
            onDismiss = { showImageModal = false },
            onImageUpdated = onReplacePreviewImage
        )
    }
}

@Composable
private fun SourcePreviewThumbnailBox(
    previewImagePath: String,
    onOpenZoom: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalUpscColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ext.cardElevated)
            .border(1.dp, ext.cardBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenZoom)
    ) {
        val model: Any = if (previewImagePath.startsWith("content://")) Uri.parse(previewImagePath) else File(previewImagePath)
        AsyncImage(
            model = model,
            contentDescription = "મૂળ સ્રોત પૃષ્ઠ (ઝૂમ કરવા ટૅપ કરો)",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Surface(
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
            shape = RoundedCornerShape(50),
            color = Color.Black.copy(alpha = 0.65f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("મૂળ પૃષ્ઠ ઝૂમ", style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }
    }
}
