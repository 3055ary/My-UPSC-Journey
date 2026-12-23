package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Merge
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.LibraryFileEntity
import com.example.data.db.LibraryFolderEntity
import com.example.data.library.PdfThumbnailAndFileManager
import com.example.data.repository.DuplicatePdfPolicy
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DarkCard
import com.example.ui.components.DuplicatePdfResolutionDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FileDetailsDialog
import com.example.ui.components.FilterPill
import com.example.ui.components.MoveFileToFolderDialog
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.UpscTopBar
import com.example.ui.components.adaptiveLibraryFilesGridItems
import com.example.ui.components.libraryGridColumnsForWidth
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.ModulesUiState

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    state: ModulesUiState,
    onBack: () -> Unit,
    onSaveFolder: (LibraryFolderEntity) -> Unit,
    onDeleteFolder: (LibraryFolderEntity, Long?) -> Unit,
    onMoveFolder: (Long, Long?) -> Unit = { _, _ -> },
    onMergeFolders: (Long, Long) -> Unit = { _, _ -> },
    onReorderFolder: (LibraryFolderEntity, Int) -> Unit = { _, _ -> },
    onToggleFolderHidden: (LibraryFolderEntity) -> Unit = {},
    onSyncSubjectFolders: () -> Unit = {},
    onImportPdf: (Long, Uri, Long?) -> Unit = { _, _, _ -> },
    onResolveDuplicatePdf: (DuplicatePdfPolicy) -> Unit = {},
    onDismissDuplicatePdf: () -> Unit = {},
    onImportImage: (Long, Uri, Long?) -> Unit = { _, _, _ -> },
    onBackfillThumbnail: (LibraryFileEntity) -> Unit = {},
    onRenameFile: (LibraryFileEntity, String) -> Unit = { _, _ -> },
    onToggleFavorite: (LibraryFileEntity) -> Unit = {},
    onMoveFile: (LibraryFileEntity, Long) -> Unit = { _, _ -> },
    onSaveFile: (LibraryFileEntity) -> Unit,
    onDeleteFile: (LibraryFileEntity) -> Unit
) {
    val ext = LocalUpscColors.current
    val context = LocalContext.current

    var currentFolderId by remember { mutableStateOf<Long?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf("ALL") } // ALL, PDF, NOTE, FAVORITES, SUBJECTS
    var showHiddenFolders by remember { mutableStateOf(false) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var renamingFolder by remember { mutableStateOf<LibraryFolderEntity?>(null) }
    var movingFolder by remember { mutableStateOf<LibraryFolderEntity?>(null) }
    var mergingFolder by remember { mutableStateOf<LibraryFolderEntity?>(null) }
    var deletingFolder by remember { mutableStateOf<LibraryFolderEntity?>(null) }

    var showAddNoteDialog by remember { mutableStateOf(false) }
    var viewingNoteFile by remember { mutableStateOf<LibraryFileEntity?>(null) }
    var renamingFile by remember { mutableStateOf<LibraryFileEntity?>(null) }
    var movingFile by remember { mutableStateOf<LibraryFileEntity?>(null) }
    var detailsFile by remember { mutableStateOf<LibraryFileEntity?>(null) }
    var deletingFile by remember { mutableStateOf<LibraryFileEntity?>(null) }

    val folderMap = remember(state.libraryFolders) { state.libraryFolders.associateBy { it.id } }
    val currentFolder = currentFolderId?.let { folderMap[it] }

    // Breadcrumbs chain from root -> currentFolder
    val breadcrumbs = remember(currentFolderId, folderMap) {
        val chain = mutableListOf<LibraryFolderEntity>()
        val visited = mutableSetOf<Long>()
        var cursor = currentFolder
        while (cursor != null && visited.add(cursor.id)) {
            chain.add(cursor)
            cursor = cursor.parentFolderId?.let { folderMap[it] }
        }
        chain.reversed()
    }

    // Back button navigates up folder tree first
    BackHandler(enabled = currentFolderId != null) {
        currentFolderId = currentFolder?.parentFolderId
    }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val targetFolderId = currentFolderId ?: state.libraryFolders.firstOrNull()?.id
            if (targetFolderId != null) {
                onImportPdf(targetFolderId, uri, currentFolder?.subjectId)
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val targetFolderId = currentFolderId ?: state.libraryFolders.firstOrNull()?.id
            if (targetFolderId != null) {
                onImportImage(targetFolderId, uri, currentFolder?.subjectId)
            }
        }
    }

    val visibleFolders = remember(state.libraryFolders, currentFolderId, searchQuery, activeFilter, showHiddenFolders) {
        val base = state.libraryFolders.filter { folder ->
            (showHiddenFolders || !folder.isHidden) &&
                (activeFilter != "SUBJECTS" || folder.subjectId != null || folder.categoryGroup == "SUBJECT")
        }
        when {
            searchQuery.isNotBlank() -> base.filter { it.name.contains(searchQuery, true) }
            activeFilter == "FAVORITES" -> emptyList()
            else -> base.filter { it.parentFolderId == currentFolderId }
        }
    }

    // Same-work folders gathered in one place: root folders are grouped by
    // their category (study material, notes, subject, general) with a header
    // per group; search results and sub-folders stay flat.
    val folderRows = remember(visibleFolders, currentFolderId, searchQuery) {
        if (currentFolderId != null || searchQuery.isNotBlank()) {
            visibleFolders.map { LibraryFolderRow.Folder(it) }
        } else {
            val order = listOf("STUDY", "NOTES", "SUBJECT", "GENERAL")
            val grouped = visibleFolders.groupBy { it.categoryGroup.ifBlank { "GENERAL" } }
            val keys = order.filter { grouped.containsKey(it) } + (grouped.keys - order.toSet()).sorted()
            keys.flatMap { key ->
                listOf(LibraryFolderRow.Header(key, libraryGroupLabel(key))) +
                    grouped.getValue(key).map { LibraryFolderRow.Folder(it) }
            }
        }
    }

    val visibleFiles = remember(state.libraryFiles, currentFolderId, searchQuery, activeFilter) {
        val scoped = when {
            searchQuery.isNotBlank() || activeFilter == "FAVORITES" || activeFilter == "PDF" || activeFilter == "NOTE" -> {
                if (currentFolderId != null && searchQuery.isBlank() && activeFilter != "FAVORITES") {
                    state.libraryFiles.filter { it.folderId == currentFolderId }
                } else {
                    state.libraryFiles
                }
            }
            currentFolderId != null -> state.libraryFiles.filter { it.folderId == currentFolderId }
            else -> emptyList()
        }
        scoped.filter { file ->
            val matchQuery = searchQuery.isBlank() ||
                file.title.contains(searchQuery, true) ||
                file.noteContent.contains(searchQuery, true)
            val matchFilter = when (activeFilter) {
                "PDF" -> file.fileType.equals("PDF", true)
                "NOTE" -> file.fileType.equals("NOTE", true) || file.fileType.equals("IMAGE", true)
                "FAVORITES" -> file.isFavorite
                else -> true
            }
            matchQuery && matchFilter
        }
    }

    val openFileAction: (LibraryFileEntity) -> Unit = { file ->
        if (file.fileType.equals("NOTE", true)) {
            viewingNoteFile = file
        } else {
            PdfThumbnailAndFileManager.openFileWithSystemViewer(context, file)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = currentFolder?.name ?: "માય સ્ટડી લાઇબ્રેરી",
                subtitle = if (currentFolder == null) {
                    "${state.libraryFolders.size} ફોલ્ડર્સ • ${state.libraryFiles.count { it.fileType == "PDF" }} PDFs"
                } else {
                    "સબફોલ્ડર્સ: ${visibleFolders.size} • ફાઇલો: ${visibleFiles.size}"
                },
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
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val gridColumns = libraryGridColumnsForWidth(maxWidth)
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("library_main_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Breadcrumbs
                if (breadcrumbs.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterPill(
                                label = "લાઇબ્રેરી",
                                selected = false,
                                onClick = { currentFolderId = null }
                            )
                            breadcrumbs.forEachIndexed { idx, crumb ->
                                Icon(
                                    Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = ext.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                                FilterPill(
                                    label = crumb.name,
                                    selected = idx == breadcrumbs.lastIndex,
                                    onClick = { currentFolderId = crumb.id }
                                )
                            }
                        }
                    }
                }

                // Search bar
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("ફોલ્ડર, મૂળ PDF નામ કે નોંધ શોધો...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_search_input")
                    )
                }

                // Filter Strip
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterPill("બધું", activeFilter == "ALL", { activeFilter = "ALL" })
                        FilterPill("PDFs", activeFilter == "PDF", { activeFilter = "PDF" })
                        FilterPill("Notes / Images", activeFilter == "NOTE", { activeFilter = "NOTE" })
                        FilterPill("પસંદીદા ★", activeFilter == "FAVORITES", { activeFilter = "FAVORITES" })
                        FilterPill("વિષયવાર", activeFilter == "SUBJECTS", { activeFilter = "SUBJECTS" })
                        FilterPill(
                            label = if (showHiddenFolders) "છુપાયેલા: ચાલુ" else "છુપાયેલા",
                            selected = showHiddenFolders,
                            onClick = { showHiddenFolders = !showHiddenFolders }
                        )
                    }
                }

                // Folder Actions Toolbar
                item {
                    if (currentFolderId != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("library_upload_pdf_btn")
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
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onSyncSubjectFolders,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("library_sync_subject_folders_btn")
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("વિષય ફોલ્ડર્સ સિંક કરો")
                            }
                            Button(
                                onClick = { showCreateFolderDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("+ નવું ફોલ્ડર")
                            }
                        }
                    }
                }

                if (visibleFolders.isEmpty() && visibleFiles.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Folder,
                            title = if (currentFolderId == null) "કોઈ ફોલ્ડર કે ફાઇલ મળી નથી" else "આ ફોલ્ડર ખાલી છે",
                            subtitle = "નવું સબફોલ્ડર બનાવો અથવા PDF, છબી અને વ્યક્તિગત નોંધ ઉમેરો. અપલોડ કરેલી દરેક PDF નો પ્રથમ પેજ આપોઆપ Cover Thumbnail બનશે.",
                            actionLabel = if (currentFolderId != null) "+ PDF ઉમેરો" else "+ સબફોલ્ડર બનાવો",
                            onAction = {
                                if (currentFolderId != null) {
                                    pdfPicker.launch(arrayOf("application/pdf"))
                                } else {
                                    showCreateFolderDialog = true
                                }
                            }
                        )
                    }
                }

                // Folders Section
                if (visibleFolders.isNotEmpty()) {
                    item {
                        Text(
                            text = "ફોલ્ડર્સ (${visibleFolders.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = ext.gold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(folderRows, key = { it.rowKey }) { row ->
                        if (row is LibraryFolderRow.Header) {
                            Text(
                                text = row.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = ext.gold,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                            return@items
                        }
                        val folder = (row as LibraryFolderRow.Folder).folder
                        val childFoldersCount = state.libraryFolders.count { it.parentFolderId == folder.id }
                        val directFilesCount = state.libraryFiles.count { it.folderId == folder.id }
                        var showFolderMenu by remember { mutableStateOf(false) }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .combinedClickable(
                                    onClick = { currentFolderId = folder.id },
                                    onLongClick = { showFolderMenu = true }
                                )
                                .testTag("library_folder_${folder.id}"),
                            shape = RoundedCornerShape(18.dp),
                            color = if (folder.isHidden) ext.cardSurface.copy(alpha = 0.6f) else ext.cardSurface,
                            border = BorderStroke(
                                1.dp,
                                if (folder.subjectId != null) ext.cyan.copy(alpha = 0.45f) else ext.cardBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = if (folder.subjectId != null) ext.cyan else ext.gold,
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = folder.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (folder.isHidden) {
                                                Spacer(Modifier.width(6.dp))
                                                Icon(Icons.Default.VisibilityOff, contentDescription = "છુપાયેલ", tint = ext.textMuted, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                        Text(
                                            text = "$childFoldersCount સબફોલ્ડર • $directFilesCount ફાઇલો",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.textMuted
                                        )
                                    }
                                }

                                Box {
                                    IconButton(
                                        onClick = { showFolderMenu = true },
                                        modifier = Modifier.testTag("folder_menu_${folder.id}")
                                    ) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "ફોલ્ડર મેનૂ")
                                    }
                                    DropdownMenu(
                                        expanded = showFolderMenu,
                                        onDismissRequest = { showFolderMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("નામ બદલો") },
                                            leadingIcon = { Icon(Icons.Default.Edit, null) },
                                            onClick = { showFolderMenu = false; renamingFolder = folder }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("ક્રમ ઉપર લો") },
                                            leadingIcon = { Icon(Icons.Default.ArrowUpward, null) },
                                            onClick = { showFolderMenu = false; onReorderFolder(folder, -1) }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("ક્રમ નીચે લો") },
                                            leadingIcon = { Icon(Icons.Default.ArrowDownward, null) },
                                            onClick = { showFolderMenu = false; onReorderFolder(folder, 1) }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("બીજા ફોલ્ડરમાં ખસેડો (Move)") },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, null, tint = ext.cyan) },
                                            onClick = { showFolderMenu = false; movingFolder = folder }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("ફોલ્ડર મર્જ કરો (Merge)") },
                                            leadingIcon = { Icon(Icons.Default.Merge, null, tint = ext.gold) },
                                            onClick = { showFolderMenu = false; mergingFolder = folder }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (folder.isHidden) "ફોલ્ડર બતાવો" else "ફોલ્ડર છુપાવો") },
                                            leadingIcon = { Icon(if (folder.isHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff, null) },
                                            onClick = { showFolderMenu = false; onToggleFolderHidden(folder) }
                                        )
                                        if (!folder.isSystemDefault) {
                                            HorizontalDivider()
                                            DropdownMenuItem(
                                                text = { Text("ફોલ્ડર ડિલીટ કરો", color = ext.coral) },
                                                leadingIcon = { Icon(Icons.Default.Delete, null, tint = ext.coral) },
                                                onClick = { showFolderMenu = false; deletingFolder = folder }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Files Grid Section (Android File Manager PDF Grid View)
                if (visibleFiles.isNotEmpty()) {
                    item {
                        Text(
                            text = "ફાઇલો અને PDFs (${visibleFiles.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = ext.cyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    adaptiveLibraryFilesGridItems(
                        files = visibleFiles,
                        columns = gridColumns,
                        onOpen = openFileAction,
                        onToggleFavorite = onToggleFavorite,
                        onRename = { renamingFile = it },
                        onMove = { movingFile = it },
                        onShare = { PdfThumbnailAndFileManager.shareFileWithChooser(context, it) },
                        onShowDetails = { detailsFile = it },
                        onDelete = { deletingFile = it },
                        onRequestBackfill = onBackfillThumbnail
                    )
                }
            }
        }
    }

    // Create / Rename Folder Dialog
    if (showCreateFolderDialog || renamingFolder != null) {
        val initial = renamingFolder
        var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
        var desc by remember(initial) { mutableStateOf(initial?.description.orEmpty()) }
        AlertDialog(
            onDismissRequest = {
                showCreateFolderDialog = false
                renamingFolder = null
            },
            containerColor = ext.cardElevated,
            title = { Text(if (initial == null) "નવું ફોલ્ડર / સબફોલ્ડર" else "ફોલ્ડરનું નામ બદલો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("ફોલ્ડરનું નામ") })
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("વિગત (વૈકલ્પિક)") })
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        if (initial == null) {
                            onSaveFolder(
                                LibraryFolderEntity(
                                    name = name.trim(),
                                    parentFolderId = currentFolderId,
                                    description = desc.trim()
                                )
                            )
                        } else {
                            onSaveFolder(initial.copy(name = name.trim(), description = desc.trim()))
                        }
                        showCreateFolderDialog = false
                        renamingFolder = null
                    }
                ) { Text("સાચવો") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreateFolderDialog = false
                    renamingFolder = null
                }) { Text("રદ કરો") }
            }
        )
    }

    // Move Folder Dialog
    movingFolder?.let { folder ->
        val candidates = state.libraryFolders.filter { it.id != folder.id && it.parentFolderId != folder.id }
        AlertDialog(
            onDismissRequest = { movingFolder = null },
            containerColor = ext.cardElevated,
            title = { Text("'${folder.name}' નું પેરન્ટ ફોલ્ડર પસંદ કરો") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = ext.cardSurface,
                            border = BorderStroke(1.dp, ext.cardBorder),
                            onClick = {
                                onMoveFolder(folder.id, null)
                                movingFolder = null
                            }
                        ) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Home, null, tint = ext.gold, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("મૂળ લાઇબ્રેરી (Root)")
                            }
                        }
                    }
                    items(candidates, key = { it.id }) { target ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = ext.cardSurface,
                            border = BorderStroke(1.dp, ext.cardBorder),
                            onClick = {
                                onMoveFolder(folder.id, target.id)
                                movingFolder = null
                            }
                        ) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Folder, null, tint = ext.cyan, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(target.name)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { movingFolder = null }) { Text("રદ કરો") } }
        )
    }

    // Merge Folders Dialog with Safety Warning & Confirmation
    mergingFolder?.let { src ->
        val targets = state.libraryFolders.filter { it.id != src.id }
        var selectedTargetId by remember(src) { mutableStateOf(targets.firstOrNull()?.id) }
        val fileCount = state.libraryFiles.count { it.folderId == src.id }
        val subCount = state.libraryFolders.count { it.parentFolderId == src.id }
        AlertDialog(
            onDismissRequest = { mergingFolder = null },
            containerColor = ext.cardElevated,
            title = { Text("ફોલ્ડર મર્જ કરો (Merge)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "'${src.name}' માંથી $fileCount ફાઇલો અને $subCount સબફોલ્ડર્સ નીચે પસંદ કરેલ ફોલ્ડરમાં સુરક્ષિત ખસેડવામાં આવશે. કોઈ ફાઇલ કે ડેટા ડિલીટ નહીં થાય.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted
                    )
                    LazyColumn(modifier = Modifier.heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(targets, key = { it.id }) { target ->
                            val isSel = selectedTargetId == target.id
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSel) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else ext.cardSurface,
                                border = BorderStroke(1.dp, if (isSel) MaterialTheme.colorScheme.primary else ext.cardBorder),
                                onClick = { selectedTargetId = target.id }
                            ) {
                                Text(target.name, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = selectedTargetId != null,
                    onClick = {
                        selectedTargetId?.let { targetId ->
                            onMergeFolders(src.id, targetId)
                            if (currentFolderId == src.id) currentFolderId = targetId
                        }
                        mergingFolder = null
                    }
                ) { Text("સુરક્ષિત મર્જ કરો") }
            },
            dismissButton = { TextButton(onClick = { mergingFolder = null }) { Text("રદ કરો") } }
        )
    }

    // Safe Delete Folder Dialog (option to move contents first)
    deletingFolder?.let { folder ->
        val otherFolders = state.libraryFolders.filter { it.id != folder.id }
        var moveFirst by remember(folder) { mutableStateOf(otherFolders.isNotEmpty()) }
        var moveTargetId by remember(folder) { mutableStateOf(otherFolders.firstOrNull()?.id) }
        AlertDialog(
            onDismissRequest = { deletingFolder = null },
            containerColor = ext.cardElevated,
            title = { Text("'${folder.name}' ડિલીટ કરો?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ફોલ્ડરની અંદરની ફાઇલો અને સબફોલ્ડર્સનું શું કરવું?", style = MaterialTheme.typography.bodySmall)
                    if (otherFolders.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = moveFirst, onClick = { moveFirst = true })
                            Text("ફાઇલો બીજા ફોલ્ડરમાં સુરક્ષિત ખસેડો")
                        }
                        if (moveFirst) {
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                otherFolders.forEach { target ->
                                    FilterPill(target.name, moveTargetId == target.id, { moveTargetId = target.id })
                                }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = !moveFirst, onClick = { moveFirst = false })
                        Text("ફોલ્ડર સાથે બધી ફાઇલો ડિલીટ કરો")
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = ext.coral),
                    onClick = {
                        onDeleteFolder(folder, if (moveFirst) moveTargetId else null)
                        if (currentFolderId == folder.id) currentFolderId = folder.parentFolderId
                        deletingFolder = null
                    }
                ) { Text("ડિલીટ કરો") }
            },
            dismissButton = { TextButton(onClick = { deletingFolder = null }) { Text("રદ કરો") } }
        )
    }

    // Add Note Dialog
    if (showAddNoteDialog && currentFolderId != null) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var subjId by remember { mutableStateOf<Long?>(currentFolder?.subjectId) }
        AlertDialog(
            onDismissRequest = { showAddNoteDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("નવી નોંધ ઉમેરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("શીર્ષક") })
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("નોંધ લખો") }, minLines = 4)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterPill("સામાન્ય", subjId == null, { subjId = null })
                        state.subjects.forEach { s -> FilterPill(s.name, subjId == s.id, { subjId = s.id }) }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = title.isNotBlank(),
                    onClick = {
                        val noteFolderId = currentFolderId
                        if (noteFolderId == null) {
                            showAddNoteDialog = false
                            return@Button
                        }
                        onSaveFile(
                            LibraryFileEntity(
                                folderId = noteFolderId,
                                title = title.trim(),
                                fileType = "NOTE",
                                noteContent = body.trim(),
                                subjectId = subjId
                            )
                        )
                        showAddNoteDialog = false
                    }
                ) { Text("સાચવો") }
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

    renamingFile?.let { file ->
        RenameFileDialog(
            file = file,
            onDismiss = { renamingFile = null },
            onConfirm = { newName -> onRenameFile(file, newName) }
        )
    }

    movingFile?.let { file ->
        MoveFileToFolderDialog(
            file = file,
            folders = state.libraryFolders,
            onDismiss = { movingFile = null },
            onSelectFolder = { targetId -> onMoveFile(file, targetId) }
        )
    }

    detailsFile?.let { file ->
        FileDetailsDialog(
            file = file,
            folderName = folderMap[file.folderId]?.name,
            onDismiss = { detailsFile = null }
        )
    }

    deletingFile?.let { file ->
        ConfirmDeleteDialog(
            title = "ફાઇલ ડિલીટ કરો?",
            message = "\"${file.title}\" લાઇબ્રેરીમાંથી કાયમી રીતે ડિલીટ થશે.",
            onDismiss = { deletingFile = null },
            onConfirm = { onDeleteFile(file) }
        )
    }

    state.pendingDuplicatePdf?.let { pending ->
        DuplicatePdfResolutionDialog(
            pending = pending,
            onResolve = onResolveDuplicatePdf,
            onDismiss = onDismissDuplicatePdf
        )
    }
}

private sealed class LibraryFolderRow(val rowKey: String) {
    class Header(key: String, val title: String) : LibraryFolderRow("gh_$key")
    class Folder(val folder: LibraryFolderEntity) : LibraryFolderRow("f_${folder.id}")
}

private fun libraryGroupLabel(group: String): String = when (group) {
    "STUDY" -> "અભ્યાસ સામગ્રી"
    "NOTES" -> "નોંટ્સ & લખાણ"
    "SUBJECT" -> "વિષયવાર"
    "GENERAL" -> "સામાન્ય"
    else -> "અન્ય"
}
