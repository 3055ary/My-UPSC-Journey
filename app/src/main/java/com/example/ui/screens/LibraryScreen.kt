package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.LibraryFileEntity
import com.example.data.db.LibraryFolderEntity
import com.example.ui.components.DarkCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.ModulesUiState

@Composable
fun LibraryScreen(
    state: ModulesUiState,
    onBack: () -> Unit,
    onSaveFolder: (LibraryFolderEntity) -> Unit,
    onDeleteFolder: (LibraryFolderEntity) -> Unit,
    onSaveFile: (LibraryFileEntity) -> Unit,
    onDeleteFile: (LibraryFileEntity) -> Unit
) {
    val ext = LocalUpscColors.current
    val context = LocalContext.current

    var currentFolderId by remember { mutableStateOf<Long?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var renamingFolder by remember { mutableStateOf<LibraryFolderEntity?>(null) }
    var showAddNoteDialog by remember { mutableStateOf(false) }
    var viewingNoteFile by remember { mutableStateOf<LibraryFileEntity?>(null) }
    var movingFile by remember { mutableStateOf<LibraryFileEntity?>(null) }

    val currentFolder = state.libraryFolders.find { it.id == currentFolderId }

    // Support back button inside nested subfolders
    BackHandler(enabled = currentFolderId != null) {
        currentFolderId = currentFolder?.parentFolderId
    }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && currentFolderId != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val title = uri.lastPathSegment?.substringAfterLast('/') ?: "દસ્તાવેજ.pdf"
            onSaveFile(
                LibraryFileEntity(
                    folderId = currentFolderId!!,
                    title = title,
                    fileType = "PDF",
                    uriString = uri.toString()
                )
            )
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && currentFolderId != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val title = uri.lastPathSegment?.substringAfterLast('/') ?: "નોંધ_છબી.jpg"
            onSaveFile(
                LibraryFileEntity(
                    folderId = currentFolderId!!,
                    title = title,
                    fileType = "IMAGE",
                    uriString = uri.toString()
                )
            )
        }
    }

    // Strict parent-child scoping: subfolders belong ONLY to their exact parentFolderId
    val visibleFolders = remember(state.libraryFolders, currentFolderId, searchQuery) {
        if (searchQuery.isNotBlank()) {
            state.libraryFolders.filter { it.name.contains(searchQuery, true) }
        } else {
            state.libraryFolders.filter { it.parentFolderId == currentFolderId }
        }
    }

    val visibleFiles = remember(state.libraryFiles, currentFolderId, searchQuery) {
        if (searchQuery.isNotBlank()) {
            state.libraryFiles.filter {
                it.title.contains(searchQuery, true) || it.noteContent.contains(searchQuery, true)
            }
        } else if (currentFolderId != null) {
            state.libraryFiles.filter { it.folderId == currentFolderId }
        } else {
            emptyList()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = currentFolder?.name ?: "માય સ્ટડી લાઇબ્રેરી",
                subtitle = if (currentFolder == null) "NCERT • Books • PYQs • Notes" else "સબફોલ્ડર્સ: ${visibleFolders.size} • ફાઇલો: ${visibleFiles.size}",
                onBack = {
                    if (currentFolderId != null) {
                        currentFolderId = currentFolder?.parentFolderId
                    } else {
                        onBack()
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showCreateFolderDialog = true },
                        modifier = Modifier.testTag("library_create_folder_btn")
                    ) {
                        Icon(Icons.Default.CreateNewFolder, contentDescription = "નવું ફોલ્ડર")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ફોલ્ડર, PDF કે નોંધ શોધો...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (currentFolderId != null) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("+ PDF")
                        }
                        OutlinedButton(
                            onClick = {
                                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("+ છબી")
                        }
                        OutlinedButton(
                            onClick = { showAddNoteDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("+ નોંધ")
                        }
                    }
                }
            }

            if (visibleFolders.isEmpty() && visibleFiles.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.Folder,
                        title = "આ ફોલ્ડર ખાલી છે",
                        subtitle = "નવું સબફોલ્ડર બનાવો અથવા PDF, છબી અને વ્યક્તિગત નોંધ ઉમેરો.",
                        actionLabel = "+ સબફોલ્ડર બનાવો",
                        onAction = { showCreateFolderDialog = true }
                    )
                }
            }

            items(visibleFolders, key = { "f_${it.id}" }) { folder ->
                val childCount = state.libraryFolders.count { it.parentFolderId == folder.id } +
                    state.libraryFiles.count { it.folderId == folder.id }
                DarkCard(
                    onClick = { currentFolderId = folder.id },
                    modifier = Modifier.testTag("library_folder_${folder.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Folder, contentDescription = null, tint = ext.gold, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(folder.name, style = MaterialTheme.typography.titleMedium)
                                Text("$childCount વસ્તુઓ", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                            }
                        }
                        if (!folder.isSystemDefault) {
                            Row {
                                IconButton(onClick = { renamingFolder = folder }) {
                                    Icon(Icons.Default.Edit, contentDescription = "નામ બદલો", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { onDeleteFolder(folder) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "કાઢી નાખો", tint = ext.coral)
                                }
                            }
                        }
                    }
                }
            }

            items(visibleFiles, key = { "file_${it.id}" }) { file ->
                DarkCard(onClick = {
                    if (file.fileType == "NOTE") {
                        viewingNoteFile = file
                    } else if (file.uriString.isNotBlank()) {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(
                                    Uri.parse(file.uriString),
                                    if (file.fileType == "PDF") "application/pdf" else "image/*"
                                )
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(intent)
                        }
                    }
                }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = when (file.fileType) {
                                    "PDF" -> Icons.Default.PictureAsPdf
                                    "IMAGE" -> Icons.Default.Image
                                    else -> Icons.Default.Description
                                },
                                contentDescription = null,
                                tint = when (file.fileType) {
                                    "PDF" -> ext.coral
                                    "IMAGE" -> ext.cyan
                                    else -> ext.emerald
                                }
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(file.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(file.fileType, style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                            }
                        }
                        Row {
                            IconButton(onClick = { movingFile = file }) {
                                Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "ખસેડો", tint = ext.cyan)
                            }
                            IconButton(onClick = { onDeleteFile(file) }) {
                                Icon(Icons.Default.Delete, contentDescription = "કાઢો", tint = ext.coral)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateFolderDialog || renamingFolder != null) {
        val initial = renamingFolder
        var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
        AlertDialog(
            onDismissRequest = {
                showCreateFolderDialog = false
                renamingFolder = null
            },
            containerColor = ext.cardElevated,
            title = { Text(if (initial == null) "નવું ફોલ્ડર / સબફોલ્ડર" else "ફોલ્ડરનું નામ બદલો") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("ફોલ્ડરનું નામ") }) },
            confirmButton = {
                Button(onClick = {
                    if (initial == null) {
                        onSaveFolder(LibraryFolderEntity(name = name.trim(), parentFolderId = currentFolderId))
                    } else {
                        onSaveFolder(initial.copy(name = name.trim()))
                    }
                    showCreateFolderDialog = false
                    renamingFolder = null
                }) { Text("સાચવો") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreateFolderDialog = false
                    renamingFolder = null
                }) { Text("રદ કરો") }
            }
        )
    }

    if (showAddNoteDialog && currentFolderId != null) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var subjId by remember { mutableStateOf<Long?>(null) }
        AlertDialog(
            onDismissRequest = { showAddNoteDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("નવી નોંધ ઉમેરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("શીર્ષક") })
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("નોંધ લખો") }, minLines = 4)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.subjects.forEach { s -> FilterPill(s.name, subjId == s.id, { subjId = s.id }) }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveFile(
                        LibraryFileEntity(
                            folderId = currentFolderId!!,
                            title = title.trim(),
                            fileType = "NOTE",
                            noteContent = body.trim(),
                            subjectId = subjId
                        )
                    )
                    showAddNoteDialog = false
                }) { Text("સાચવો") }
            },
            dismissButton = { TextButton(onClick = { showAddNoteDialog = false }) { Text("રદ કરો") } }
        )
    }

    viewingNoteFile?.let { file ->
        AlertDialog(
            onDismissRequest = { viewingNoteFile = null },
            containerColor = ext.cardElevated,
            title = { Text(file.title) },
            text = { Text(file.noteContent.ifBlank { "(ખાલી નોંધ)" }) },
            confirmButton = { TextButton(onClick = { viewingNoteFile = null }) { Text("બંધ કરો") } }
        )
    }

    movingFile?.let { file ->
        AlertDialog(
            onDismissRequest = { movingFile = null },
            containerColor = ext.cardElevated,
            title = { Text("'${file.title}' કયા ફોલ્ડરમાં ખસેડવું?") },
            text = {
                LazyColumn(modifier = Modifier.height(240.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.libraryFolders, key = { it.id }) { target ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = ext.cardSurface,
                            onClick = {
                                onSaveFile(file.copy(folderId = target.id))
                                movingFile = null
                            }
                        ) {
                            Text(target.name, modifier = Modifier.padding(10.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { movingFile = null }) { Text("રદ કરો") } }
        )
    }
}
