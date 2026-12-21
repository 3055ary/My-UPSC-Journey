package com.example.ui.screens.notebook

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.NotebookEntity
import com.example.data.db.NotebookWithStats
import com.example.data.notebook.OcrLanguages
import com.example.ui.components.UpscTopBar
import com.example.ui.viewmodel.NotebookUiState
import com.example.ui.viewmodel.NotebookViewModel

// ------------------------------------------------------------------- hub

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotebookHubScreen(
    state: NotebookUiState,
    vm: NotebookViewModel,
    onOpenNotebook: (Long) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<NotebookEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<NotebookEntity?>(null) }

    Scaffold(
        topBar = {
            UpscTopBar(
                title = "મારી ચોપડી",
                subtitle = "Notebook Digitization",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenSearch) {
                        Icon(Icons.Filled.Search, contentDescription = "સર્ચ")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "સેટિંગ્સ")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreate = true }) {
                Icon(Icons.Filled.Add, contentDescription = "નવી ચોપડી")
            }
        }
    ) { padding ->
        if (state.notebooks.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Filled.Description,
                    contentDescription = null,
                    modifier = Modifier.width(64.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "હજી કોઈ ચોપડી નથી",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "ફોટો, PDF અથવા ગેલેરીમાંથી પાનાં ઉમેરીને\n" +
                        "AI વાંચન (OCR) સાથે તમારી ચોપડી બનાવો",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(state.notebooks, key = { it.notebook.id }) { item ->
                    NotebookCard(
                        item = item,
                        onClick = { onOpenNotebook(item.notebook.id) },
                        onRename = { renameTarget = item.notebook },
                        onDelete = { deleteTarget = item.notebook }
                    )
                }
            }
        }
    }

    if (showCreate) {
        CreateNotebookDialog(
            onDismiss = { showCreate = false },
            onCreate = { title, subject, topic, language ->
                showCreate = false
                vm.createNotebook(title, subject, topic, language)
            }
        )
    }

    renameTarget?.let { notebook ->
        RenameNotebookDialog(
            notebook = notebook,
            onDismiss = { renameTarget = null },
            onSave = { title, subject, topic ->
                renameTarget = null
                vm.renameNotebook(notebook.id, title, subject, topic)
            }
        )
    }

    deleteTarget?.let { notebook ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("ચોપડી દૂર કરવી?") },
            text = {
                Text(
                    "\"${notebook.title}\" અને તેના બધા પાનાં, " +
                        "છબીઓ અને OCR ટેક્સ્ટ કાયમ માટે દૂર થશે."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    vm.deleteNotebook(notebook.id)
                }) { Text("દૂર કરો", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("રહેવા દો") }
            }
        )
    }
}

@Composable
private fun NotebookCard(
    item: NotebookWithStats,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        )
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.notebook.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = listOf(item.notebook.subject, item.notebook.topic)
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                    if (subtitle.isNotBlank()) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onRename) {
                    Icon(Icons.Filled.Edit, contentDescription = "નામ બદલો")
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "દૂર કરો",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${item.pageCount} પાનાં",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "✓ ${item.doneCount} વાંચેલા",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (item.failedCount > 0) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "⚠ ${item.failedCount} નિષ્ફળ",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (item.pageCount > 0) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = {
                        if (item.pageCount == 0) 0f
                        else item.doneCount.toFloat() / item.pageCount
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

// ----------------------------------------------------------- create/rename

@Composable
private fun CreateNotebookDialog(
    onDismiss: () -> Unit,
    onCreate: (title: String, subject: String, topic: String, language: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var language by remember { mutableStateOf(OcrLanguages.GUJ) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("નવી ચોપડી") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("ચોપડીનું નામ *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("વિષય (જેમ કે ઇતિહાસ)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text("ટોપિક / નોંધ") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LanguageDropdown(
                    selected = language,
                    onSelected = { language = it }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(title, subject, topic, language) },
                enabled = title.isNotBlank()
            ) { Text("બનાવો") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}

@Composable
private fun RenameNotebookDialog(
    notebook: NotebookEntity,
    onDismiss: () -> Unit,
    onSave: (title: String, subject: String, topic: String) -> Unit
) {
    var title by remember { mutableStateOf(notebook.title) }
    var subject by remember { mutableStateOf(notebook.subject) }
    var topic by remember { mutableStateOf(notebook.topic) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ચોપડી બદલો") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("નામ") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("વિષય") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text("ટોપિક") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(title, subject, topic) },
                enabled = title.isNotBlank()
            ) { Text("સાચવો") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}

/** Chip-row language picker (mobile friendly, no dropdown API risk). */
@Composable
fun LanguageDropdown(
    selected: String,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "OCR ભાષા"
) {
    Column(modifier) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                OcrLanguages.AUTO to "આપોઆપ",
                OcrLanguages.GUJ to "ગુજરાતી",
                OcrLanguages.HIN to "हिन्दી",
                OcrLanguages.ENG to "English"
            ).forEach { (code, name) ->
                androidx.compose.material3.FilterChip(
                    selected = selected == code,
                    onClick = { onSelected(code) },
                    label = { Text(name) }
                )
            }
        }
    }
}


// ----------------------------------------------------------------- search

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotebookSearchScreen(
    state: NotebookUiState,
    vm: NotebookViewModel,
    onOpenPage: (pageId: Long, notebookId: Long) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            UpscTopBar(
                title = "ચોપડી સર્ચ",
                subtitle = "Offline FTS • ઇન્ટરનેટ વગર",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { vm.search(it) },
                label = { Text("લખાણ, વિષય, નોંધ શોધો…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { vm.clearSearch() }) {
                            Icon(Icons.Filled.Delete, contentDescription = "સાફ કરો")
                        }
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            if (state.searchQuery.isBlank()) {
                Text(
                    "ગુજરાતી/हिन्दી/English — બધું તમારા ફોનમાં જ શોધાય છે.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (state.searchResults.isEmpty()) {
                Text(
                    "કંઈ મળ્યું નહીં",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        top = 4.dp, bottom = 24.dp
                    )
                ) {
                    items(state.searchResults, key = { it.pageId }) { hit ->
                        Card(
                            onClick = { onOpenPage(hit.pageId, hit.notebookId) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(
                                    "${hit.notebookTitle} • પૃષ્ઠ ${hit.pageNumber}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (hit.subject.isNotBlank()) {
                                    Text(
                                        hit.subject,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    hit.snippetText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// --------------------------------------------------------------- settings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotebookSettingsScreen(
    state: NotebookUiState,
    vm: NotebookViewModel,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            UpscTopBar(
                title = "ચોપડી સેટિંગ્સ & ગોપનીયતા",
                subtitle = "Privacy & OCR",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Storage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "OCR એન્જિન",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "• મુખ્ય: Tesseract OCR (મુક્ત, ઓપન-સોર્સ, સંપૂર્ણ ઓફલાઇન)\n" +
                                "• ભાષા: ગુજરાતી / हिन्दી / English\n" +
                                "• કોઈ ચૂકવણીવાળી API જરૂરી નથી, કોઈ API key એપમાં નથી",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "મફત AI ક્લાઉડ OCR (વૈકલ્પિક)",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = state.cloudConsent,
                                onCheckedChange = { vm.setCloudConsent(it) }
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "ચાલુ કરો તો પહેલાં AI (મફત ટીયર) ટ્રાય થાય — તમારી છબીઓ " +
                                "પ્રક્રિયા માટે ઇન્ટરનેટથી મોકલાય. નેટવર્ક ન હોય તો સ્વયં " +
                                "ઓફલાઇન OCR પર પાછું આવે — પાનાં ક્યારેય ખોતાં નથી.\n\n" +
                                "બંધ (ડિફૉલ્ટ) = બધું ફક્ત તમારા ફોનમાં જ પ્રક્રિયા થાય.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "ગોપનીયતા",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "• બધી ચોપડી, છબીઓ, OCR ટેક્સ્ટ ફક્ત તમારા ફોનમાં (Room DB + files)\n" +
                                "• કોઈ તૃતીય પક્ષને મોકલાતું નથી — ફક્ત ઉપર આપેલી ક્લાઉડ " +
                                "સ્વીકૃતિ ચાલુ હોય ત્યારે જ AI મોડેલ\n" +
                                "• ચોપડી દૂર કરો → તેની બધી ફાઇલો પણ તરત દૂર\n" +
                                "• વાંચવાનો અવાજ (TTS) ફોનની બિલ્ટ-ઇન સુવિધા — " +
                                "કોઈ ઓડિયો અપલોડ થતું નથી",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "વાંચવાનો અવાજ (Global TTS)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "ગુજરાતી / हिन्दી / English • ગતિ 0.5x–2.0x • " +
                                "સ્પીકર બટન ફક્ત વાંચવાય એવા લખાણ પર જ દેખાય. " +
                                "અવાજ ઇન્સ્ટોલ ન હોય તો એપ સ્વયં ઇન્સ્ટોલ પૂછે.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
