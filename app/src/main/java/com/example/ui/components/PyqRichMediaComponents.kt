package com.example.ui.components

import com.example.ui.launchSafe
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.db.MediaSlot
import com.example.data.db.resolvePyqImageModel
import com.example.data.importengine.MediaStorageAndBitmapUtils
import com.example.ui.theme.LocalUpscColors
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@Composable
fun ScaledMediaSlotImage(
    slot: MediaSlot,
    contentDescription: String = "પ્રશ્ન/વિકલ્પ ફોટો",
    onImageClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val paths = slot.imagePathsList
    if (paths.isEmpty()) return
    val ext = LocalUpscColors.current
    val widthFraction = (slot.widthPercent.coerceIn(30, 100) / 100f)
    val perImageHeightDp = if (paths.size > 1) {
        slot.heightDp.coerceIn(60, 260).dp
    } else {
        slot.heightDp.coerceIn(60, 420).dp
    }
    val scaleMode = if (slot.fitMode.equals("CROP", ignoreCase = true)) {
        ContentScale.Crop
    } else {
        ContentScale.Fit
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        paths.forEach { singlePath ->
            val model: Any = remember(singlePath) { resolvePyqImageModel(singlePath) }
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(widthFraction)
                        .height(perImageHeightDp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ext.cardSurface)
                        .border(1.dp, ext.cardBorder, RoundedCornerShape(12.dp))
                        .then(
                            if (onImageClick != null) Modifier.clickable { onImageClick(singlePath) }
                            else Modifier
                        )
                ) {
                    AsyncImage(
                        model = model,
                        contentDescription = contentDescription,
                        contentScale = scaleMode,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (onImageClick != null) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp)
                                .size(28.dp),
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.65f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.ZoomIn,
                                    contentDescription = "ફોટો ઝૂમ કરો",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MediaSlotEditorBlock(
    title: String,
    slot: MediaSlot,
    onSlotChange: (MediaSlot) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = LocalUpscColors.current
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var showCropRotatePreview by remember { mutableStateOf(false) }
    var isCopying by remember { mutableStateOf(false) }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launchSafe {
                isCopying = true
                val localPath = MediaStorageAndBitmapUtils.copyImageUriToLocalFile(context, uri, "pyq_slot")
                isCopying = false
                if (!localPath.isNullOrBlank()) {
                    onSlotChange(slot.copy(imagePath = localPath))
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val f = pendingCameraFile
        if (success && f != null && f.exists()) {
            scope.launchSafe {
                isCopying = true
                val localPath = MediaStorageAndBitmapUtils.copyFileToLocalMedia(context, f, "pyq_cam")
                isCopying = false
                if (!localPath.isNullOrBlank()) {
                    onSlotChange(slot.copy(imagePath = localPath))
                }
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = ext.cardSurface,
        border = BorderStroke(1.dp, if (slot.hasImage) ext.cyan.copy(alpha = 0.6f) else ext.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (slot.hasImage) ext.cyan else MaterialTheme.colorScheme.onSurface
                )
                if (isCopying) {
                    Text("સેવ થાય છે...", style = MaterialTheme.typography.labelSmall, color = ext.gold)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (slot.hasImage) "બદલો" else "ગેલેરી", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        val (file, uri) = MediaStorageAndBitmapUtils.createCameraCaptureFileAndUri(context)
                        pendingCameraFile = file
                        cameraLauncher.launch(uri)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("કેમેરા", maxLines = 1)
                }
            }

            // Clearly labelled delete for the photo in this slot. The block is shared by the
            // question, every option and the explanation, so this works on every question.
            if (slot.hasImage) {
                OutlinedButton(
                    onClick = { onSlotChange(MediaSlot()) },
                    modifier = Modifier.fillMaxWidth().testTag("media_slot_delete_photo"),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.coral)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ફોટો ડિલીટ કરો", maxLines = 1)
                }
            }

            if (slot.hasImage) {
                ScaledMediaSlotImage(
                    slot = slot,
                    contentDescription = "$title પ્રીવ્યુ",
                    onImageClick = { showCropRotatePreview = true }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ટેક્સ્ટ જગ્યાએ માત્ર ફોટો બતાવો", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text(
                            if (slot.replaceText) "માત્ર ફોટો દેખાશે (ટેક્સ્ટ છુપાશે)" else "ટેક્સ્ટ + ફોટો બંને દેખાશે",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                    Switch(
                        checked = slot.replaceText,
                        onCheckedChange = { onSlotChange(slot.copy(replaceText = it)) }
                    )
                }

                Text("ફોટોની સાઇઝ (Presets & Custom):", style = MaterialTheme.typography.labelMedium, color = ext.lavenderAccent)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = listOf(
                        Triple("નાનું (S)", 100, 65),
                        Triple("મધ્યમ (M)", 170, 85),
                        Triple("મોટું (L)", 240, 100),
                        Triple("ફુલ (XL)", 320, 100)
                    )
                    presets.forEach { (label, h, w) ->
                        FilterPill(
                            label = label,
                            selected = slot.heightDp == h && slot.widthPercent == w,
                            onClick = { onSlotChange(slot.copy(heightDp = h, widthPercent = w)) }
                        )
                    }
                }

                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("ઊંચાઈ (Height): ${slot.heightDp} dp", style = MaterialTheme.typography.labelSmall)
                        Text("પહોળાઈ (Width): ${slot.widthPercent}%", style = MaterialTheme.typography.labelSmall, color = ext.cyan)
                    }
                    Slider(
                        value = slot.heightDp.toFloat().coerceIn(64f, 400f),
                        onValueChange = { v -> onSlotChange(slot.copy(heightDp = v.roundToInt())) },
                        valueRange = 64f..400f
                    )
                    Slider(
                        value = slot.widthPercent.toFloat().coerceIn(35f, 100f),
                        onValueChange = { v -> onSlotChange(slot.copy(widthPercent = v.roundToInt())) },
                        valueRange = 35f..100f
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterPill(
                            label = "સંપૂર્ણ (Fit)",
                            selected = !slot.fitMode.equals("CROP", true),
                            onClick = { onSlotChange(slot.copy(fitMode = "FIT")) }
                        )
                        FilterPill(
                            label = "ક્રોપ (Crop)",
                            selected = slot.fitMode.equals("CROP", true),
                            onClick = { onSlotChange(slot.copy(fitMode = "CROP")) }
                        )
                    }
                    Row {
                        TextButton(onClick = { showCropRotatePreview = true }) {
                            Icon(Icons.Default.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("ક્રોપ/રોટેટ")
                        }
                        TextButton(onClick = { onSlotChange(MediaSlot()) }) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = ext.coral, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }

    if (showCropRotatePreview && slot.hasImage) {
        ImageEditorAndPreviewDialog(
            imagePath = slot.imagePath,
            onDismiss = { showCropRotatePreview = false },
            onImageUpdated = { updatedPath -> onSlotChange(slot.copy(imagePath = updatedPath)) }
        )
    }
}
