package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.db.LibraryFileEntity
import com.example.data.db.LibraryFolderEntity
import com.example.data.library.PdfThumbnailAndFileManager
import com.example.data.repository.DuplicatePdfPolicy
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.PendingDuplicatePdf
import java.io.File

fun libraryGridColumnsForWidth(maxWidth: Dp): Int = when {
    maxWidth >= 840.dp -> 4
    maxWidth >= 600.dp -> 3
    else -> 2
}

fun LazyListScope.adaptiveLibraryFilesGridItems(
    files: List<LibraryFileEntity>,
    columns: Int,
    onOpen: (LibraryFileEntity) -> Unit,
    onToggleFavorite: (LibraryFileEntity) -> Unit,
    onRename: (LibraryFileEntity) -> Unit,
    onMove: (LibraryFileEntity) -> Unit,
    onShare: (LibraryFileEntity) -> Unit,
    onShowDetails: (LibraryFileEntity) -> Unit,
    onDelete: (LibraryFileEntity) -> Unit,
    onRequestBackfill: (LibraryFileEntity) -> Unit
) {
    val safeCols = columns.coerceAtLeast(1)
    val rows = files.chunked(safeCols)
    items(
        items = rows,
        key = { row -> "grid_row_" + row.joinToString("_") { it.id.toString() } }
    ) { rowFiles ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            rowFiles.forEach { file ->
                PdfCoverGridCard(
                    file = file,
                    onOpen = { onOpen(file) },
                    onToggleFavorite = { onToggleFavorite(file) },
                    onRename = { onRename(file) },
                    onMove = { onMove(file) },
                    onShare = { onShare(file) },
                    onShowDetails = { onShowDetails(file) },
                    onDelete = { onDelete(file) },
                    onRequestBackfill = { onRequestBackfill(file) },
                    modifier = Modifier.weight(1f)
                )
            }
            repeat(safeCols - rowFiles.size) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PdfCoverGridCard(
    file: LibraryFileEntity,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onShare: () -> Unit,
    onShowDetails: () -> Unit,
    onDelete: () -> Unit,
    onRequestBackfill: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalUpscColors.current
    var showMenu by remember { mutableStateOf(false) }
    var showLongPressActions by remember { mutableStateOf(false) }

    val thumbFile = remember(file.thumbnailPath) {
        file.thumbnailPath.takeIf { it.isNotBlank() }?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
    }
    val localImageFile = remember(file.localFilePath) {
        file.localFilePath.takeIf { it.isNotBlank() }?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
    }

    LaunchedEffect(file.id, file.thumbnailPath, file.localFilePath, file.uriString) {
        if (file.fileType.equals("PDF", ignoreCase = true) && thumbFile == null) {
            onRequestBackfill()
        }
    }

    val shape = RoundedCornerShape(18.dp)
    Surface(
        modifier = modifier
            .clip(shape)
            .combinedClickable(
                onClick = onOpen,
                onLongClick = { showLongPressActions = true }
            )
            .testTag("library_file_card_${file.id}"),
        shape = shape,
        color = ext.cardSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (file.isFavorite) ext.gold.copy(alpha = 0.6f) else ext.cardBorder
        ),
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Cover Preview Area (real page-1 thumbnail for PDFs, image for IMAGE, text snippet for NOTE)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.76f)
                    .background(
                        when {
                            file.fileType.equals("PDF", true) && thumbFile != null -> Color.White
                            file.fileType.equals("PDF", true) -> ext.cardElevated
                            file.fileType.equals("IMAGE", true) -> ext.cardElevated
                            else -> ext.cardElevated
                        }
                    )
            ) {
                when {
                    file.fileType.equals("PDF", true) && thumbFile != null -> {
                        AsyncImage(
                            model = thumbFile,
                            contentDescription = "${file.title} પ્રથમ પેજ પ્રિવ્યુ",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp)
                                .testTag("pdf_cover_thumb_${file.id}")
                        )
                    }
                    file.fileType.equals("PDF", true) -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PictureAsPdf,
                                contentDescription = "PDF દસ્તાવેજ",
                                tint = ext.coral,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "PDF",
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.textMuted,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    file.fileType.equals("IMAGE", true) -> {
                        val imgModel: Any? = localImageFile ?: file.uriString.takeIf { it.isNotBlank() }?.let(Uri::parse)
                        if (imgModel != null) {
                            AsyncImage(
                                model = imgModel,
                                contentDescription = file.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Image, contentDescription = null, tint = ext.cyan, modifier = Modifier.size(40.dp))
                            }
                        }
                    }
                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = "નોંધ",
                                tint = ext.emerald,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = file.noteContent.ifBlank { "વ્યક્તિગત અભ્યાસ નોંધ" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Page count badge bottom-left for PDFs
                if (file.fileType.equals("PDF", true) && file.pageCount > 0) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.72f)
                    ) {
                        Text(
                            text = "${file.pageCount} p.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                // Top-right favorite star & 3-dot overflow menu (48dp touch targets over compact 32dp pills)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("file_fav_btn_${file.id}")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.56f),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (file.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = if (file.isFavorite) "પસંદીદા દૂર કરો" else "પસંદીદામાં ઉમેરો",
                                    tint = if (file.isFavorite) ext.gold else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("file_menu_btn_${file.id}")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.56f),
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "ફાઇલ વિકલ્પો",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("ખોલો (Open)") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) },
                                onClick = { showMenu = false; onOpen() }
                            )
                            DropdownMenuItem(
                                text = { Text("નામ બદલો (Rename)") },
                                leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, null) },
                                onClick = { showMenu = false; onRename() }
                            )
                            DropdownMenuItem(
                                text = { Text(if (file.isFavorite) "પસંદીદા દૂર કરો" else "પસંદીદા ★") },
                                leadingIcon = { Icon(if (file.isFavorite) Icons.Default.Star else Icons.Default.StarBorder, null, tint = ext.gold) },
                                onClick = { showMenu = false; onToggleFavorite() }
                            )
                            DropdownMenuItem(
                                text = { Text("ફોલ્ડરમાં ખસેડો (Move)") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, null, tint = ext.cyan) },
                                onClick = { showMenu = false; onMove() }
                            )
                            DropdownMenuItem(
                                text = { Text("શેર કરો (Share)") },
                                leadingIcon = { Icon(Icons.Default.Share, null) },
                                onClick = { showMenu = false; onShare() }
                            )
                            DropdownMenuItem(
                                text = { Text("ફાઇલ વિગતો (Details)") },
                                leadingIcon = { Icon(Icons.Default.Info, null) },
                                onClick = { showMenu = false; onShowDetails() }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("ડિલીટ કરો", color = ext.coral) },
                                leadingIcon = { Icon(Icons.Default.Delete, null, tint = ext.coral) },
                                onClick = { showMenu = false; onDelete() }
                            )
                        }
                    }
                }
            }

            // Original File Name + Metadata Footer (never altered/translated)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = file.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("file_title_${file.id}")
                )
                val sizeStr = PdfThumbnailAndFileManager.formatFileSize(file.fileSizeBytes)
                val dateStr = PdfThumbnailAndFileManager.formatDateShort(file.createdAt)
                val metaText = listOfNotNull(
                    sizeStr.takeIf { it != "—" },
                    dateStr.takeIf { it.isNotBlank() }
                ).joinToString(" • ").ifBlank { file.fileType }
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (showLongPressActions) {
        AlertDialog(
            onDismissRequest = { showLongPressActions = false },
            containerColor = ext.cardElevated,
            title = {
                Text(
                    text = file.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ActionSheetRow(Icons.AutoMirrored.Filled.OpenInNew, "ખોલો (Open)") {
                        showLongPressActions = false; onOpen()
                    }
                    ActionSheetRow(Icons.Default.DriveFileRenameOutline, "નામ બદલો (Rename)") {
                        showLongPressActions = false; onRename()
                    }
                    ActionSheetRow(
                        icon = if (file.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        label = if (file.isFavorite) "પસંદીદા દૂર કરો" else "પસંદીદામાં ઉમેરો ★",
                        tint = ext.gold
                    ) {
                        showLongPressActions = false; onToggleFavorite()
                    }
                    ActionSheetRow(Icons.AutoMirrored.Filled.DriveFileMove, "ફોલ્ડરમાં ખસેડો", ext.cyan) {
                        showLongPressActions = false; onMove()
                    }
                    ActionSheetRow(Icons.Default.Share, "શેર કરો (Share)") {
                        showLongPressActions = false; onShare()
                    }
                    ActionSheetRow(Icons.Default.Info, "ફાઇલ વિગતો (Details)") {
                        showLongPressActions = false; onShowDetails()
                    }
                    ActionSheetRow(Icons.Default.Delete, "ડિલીટ કરો", ext.coral) {
                        showLongPressActions = false; onDelete()
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLongPressActions = false }) { Text("બંધ કરો") }
            }
        )
    }
}

@Composable
private fun ActionSheetRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = Color.Transparent,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = tint)
        }
    }
}

@Composable
fun RenameFileDialog(
    file: LibraryFileEntity,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val ext = LocalUpscColors.current
    var name by remember(file) { mutableStateOf(file.title) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("ફાઇલનું નામ બદલો") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("ફાઇલનું નામ (મૂળ એક્સટેન્શન સાથે)") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    onConfirm(name.trim())
                    onDismiss()
                }
            ) { Text("સાચવો") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}

@Composable
fun MoveFileToFolderDialog(
    file: LibraryFileEntity,
    folders: List<LibraryFolderEntity>,
    onDismiss: () -> Unit,
    onSelectFolder: (Long) -> Unit
) {
    val ext = LocalUpscColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = {
            Text(
                "'${file.title}' કયા ફોલ્ડરમાં ખસેડવું?",
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(folders.filter { it.id != file.folderId }, key = { it.id }) { target ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = ext.cardSurface,
                        border = BorderStroke(1.dp, ext.cardBorder),
                        onClick = {
                            onSelectFolder(target.id)
                            onDismiss()
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Folder, contentDescription = null, tint = ext.gold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(target.name, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}

@Composable
fun FileDetailsDialog(
    file: LibraryFileEntity,
    folderName: String?,
    onDismiss: () -> Unit
) {
    val ext = LocalUpscColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("ફાઇલ વિગતો") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("નામ: ${file.title}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text("પ્રકાર: ${file.fileType}", style = MaterialTheme.typography.bodySmall)
                if (!folderName.isNullOrBlank()) {
                    Text("ફોલ્ડર: $folderName", style = MaterialTheme.typography.bodySmall)
                }
                Text("કદ: ${PdfThumbnailAndFileManager.formatFileSize(file.fileSizeBytes)}", style = MaterialTheme.typography.bodySmall)
                if (file.pageCount > 0) {
                    Text("કુલ પેજ: ${file.pageCount}", style = MaterialTheme.typography.bodySmall)
                }
                Text("ઉમેર્યાની તારીખ: ${PdfThumbnailAndFileManager.formatDateShort(file.createdAt)}", style = MaterialTheme.typography.bodySmall)
                Text(
                    "ઓફલાઇન કેશ: ${if (file.localFilePath.isNotBlank() && File(file.localFilePath).exists()) "ઉપલબ્ધ ✓" else "માત્ર URI"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.emerald
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("બંધ કરો") }
        }
    )
}

@Composable
fun DuplicatePdfResolutionDialog(
    pending: PendingDuplicatePdf,
    onResolve: (DuplicatePdfPolicy) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalUpscColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("આ જ નામની PDF પહેલેથી છે") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "\"${pending.originalFileName}\" આ ફોલ્ડરમાં પહેલેથી જ ઉપલબ્ધ છે. તમે શું કરવા માંગો છો?",
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(
                    onClick = { onResolve(DuplicatePdfPolicy.KEEP_BOTH) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("બંને રાખો (Keep Both)")
                }
                OutlinedButton(
                    onClick = { onResolve(DuplicatePdfPolicy.REPLACE) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("જૂની ફાઇલ બદલો (Replace)")
                }
                TextButton(
                    onClick = { onResolve(DuplicatePdfPolicy.SKIP) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColors(contentColor = ext.coral)
                ) {
                    Text("છોડી દો (Skip)")
                }
            }
        },
        confirmButton = {}
    )
}
