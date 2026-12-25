package com.example.ui.components

import com.example.ui.launchSafe
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.db.resolvePyqImageModel
import com.example.data.importengine.MediaStorageAndBitmapUtils
import com.example.ui.theme.LocalUpscColors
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

    val canEditLocalFile = !activePath.startsWith("content://") &&
        !activePath.startsWith("asset://") &&
        !activePath.startsWith("file://") &&
        File(activePath).exists()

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
                    val model: Any = resolvePyqImageModel(activePath)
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
                                scope.launchSafe {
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
                                    scope.launchSafe {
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
