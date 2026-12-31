package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import com.example.ui.components.LinkCopyButton
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.mains.AnswerLanguage
import com.example.data.mains.MainsScoringMath
import com.example.data.mains.SmartNoteRecord
import com.example.ui.components.DarkCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.FormattedMarkdownText
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.MainsCloudUiState

@Composable
fun SmartNotesScreen(
    state: MainsCloudUiState,
    onBack: () -> Unit,
    onGenerateNote: (topic: String, language: AnswerLanguage, useSearchGrounding: Boolean) -> Unit,
    onSaveNote: (SmartNoteRecord) -> Unit,
    onDeleteNote: (String) -> Unit,
    onExportPdf: (SmartNoteRecord, android.net.Uri) -> Unit
) {
    val ext = LocalUpscColors.current
    val uriHandler = LocalUriHandler.current
    var topicInput by remember { mutableStateOf("") }
    var selectedLang by remember { mutableStateOf(AnswerLanguage.GU) }
    var useSearchGrounding by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var viewingNote by remember { mutableStateOf<SmartNoteRecord?>(null) }
    var editingNote by remember { mutableStateOf<SmartNoteRecord?>(null) }
    var pendingExportNote by remember { mutableStateOf<SmartNoteRecord?>(null) }

    val pdfSaverLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val note = pendingExportNote
        if (uri != null && note != null) {
            onExportPdf(note, uri)
        }
        pendingExportNote = null
    }

    val filteredNotes = remember(state.smartNotes, searchQuery) {
        if (searchQuery.isBlank()) state.smartNotes
        else state.smartNotes.filter { n ->
            n.title.contains(searchQuery, true) ||
                n.topic.contains(searchQuery, true) ||
                n.contentMarkdown.contains(searchQuery, true)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "AI સ્માર્ટ નોટ્સ",
                subtitle = "ગૂગલ સર્ચ સ્રોતો & PDF એક્સપોર્ટ (${state.smartNotes.size})",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("smart_notes_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                DarkCard(elevated = true, accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) {
                    Text("નવી UPSC સ્માર્ટ નોટ્સ બનાવો", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = topicInput,
                        onValueChange = { topicInput = it },
                        label = { Text("ટોપિક લખો (દા.ત. One Nation One Election, 16th Finance Commission)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("smart_note_topic_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("નોટ્સની ભાષા:", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AnswerLanguage.entries.forEach { lang ->
                            FilterPill(lang.displayLabel, selectedLang == lang, { selectedLang = lang })
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("તાજી માહિતી & સ્રોત લિંક્સ (Web Grounding)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text("સત્તાવાર સંદર્ભ URLs સાથે કરંટ અપડેટ ઉમેરે છે", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        }
                        Switch(checked = useSearchGrounding, onCheckedChange = { useSearchGrounding = it })
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { onGenerateNote(topicInput, selectedLang, useSearchGrounding) },
                        enabled = !state.isGeneratingSmartNote && topicInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().testTag("generate_smart_note_btn")
                    ) {
                        if (state.isGeneratingSmartNote) {
                            CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("સ્માર્ટ નોટ્સ બની રહી છે...")
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("AI સ્માર્ટ નોટ્સ બનાવો")
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text("સાચવેલી નોટ્સમાં શોધો...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (filteredNotes.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.NoteAlt,
                        title = "હજુ કોઈ સ્માર્ટ નોટ નથી",
                        subtitle = "ઉપર કોઈપણ UPSC ટોપિક લખીને ગુજરાતી, હિન્દી કે અંગ્રેજીમાં નોટ્સ બનાવો."
                    )
                }
            } else {
                items(filteredNotes, key = { it.id }) { note ->
                    val sources = remember(note.sourcesJson) { MainsScoringMath.decodeSmartNoteSources(note.sourcesJson) }
                    DarkCard(onClick = { viewingNote = note }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${note.language} • ${note.topic}${if (note.isAiGenerated) " • AI" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.cyan
                                )
                                Text(note.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                            Row {
                                IconButton(
                                    onClick = {
                                        pendingExportNote = note
                                        val safeName = note.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "smart_note" }
                                        pdfSaverLauncher.launch("$safeName.pdf")
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = "PDF સેવ કરો", tint = ext.gold, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { editingNote = note }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Edit, contentDescription = "સંપાદિત કરો", tint = ext.lavenderAccent, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteNote(note.id) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", tint = ext.coral, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        FormattedMarkdownText(
                            markdown = note.contentMarkdown,
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textMuted,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (sources.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text("${sources.size} સ્રોત લિંક્સ ઉપલબ્ધ", style = MaterialTheme.typography.labelSmall, color = ext.emerald)
                        }
                    }
                }
            }
        }
    }

    viewingNote?.let { note ->
        val sources = remember(note.sourcesJson) { MainsScoringMath.decodeSmartNoteSources(note.sourcesJson) }
        AlertDialog(
            onDismissRequest = { viewingNote = null },
            containerColor = ext.cardElevated,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        note.title,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    com.example.ui.components.SpeakerButton(
                        contentKey = "smart_note_${note.id}",
                        text = note.title + "\n" + note.contentMarkdown,
                        tts = com.example.ui.components.rememberGlobalTts()
                    )
                }
            },
            text = {
                LazyColumn(modifier = Modifier.height(420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FormattedMarkdownText(
                            markdown = note.contentMarkdown,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (sources.isNotEmpty()) {
                        item {
                            Text("સ્રોત લિંક્સ (Sources):", style = MaterialTheme.typography.labelLarge, color = ext.emerald, fontWeight = FontWeight.Bold)
                        }
                        items(sources) { src ->
                            Surface(
                                onClick = { runCatching { uriHandler.openUri(src.url) } },
                                color = ext.cardSurface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, ext.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(src.title, style = MaterialTheme.typography.labelSmall, color = ext.cyan, modifier = Modifier.weight(1f))
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = ext.cyan, modifier = Modifier.size(16.dp))
                                    LinkCopyButton(url = src.url)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                OutlinedButton(onClick = {
                    pendingExportNote = note
                    val safeName = note.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "smart_note" }
                    pdfSaverLauncher.launch("$safeName.pdf")
                }) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF સેવ")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewingNote = null }) { Text("બંધ કરો") }
            }
        )
    }

    editingNote?.let { note ->
        var title by remember(note.id) { mutableStateOf(note.title) }
        var body by remember(note.id) { mutableStateOf(note.contentMarkdown) }
        AlertDialog(
            onDismissRequest = { editingNote = null },
            containerColor = ext.cardElevated,
            title = { Text("નોટ સંપાદિત કરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("શીર્ષક") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("સામગ્રી") }, minLines = 6, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveNote(note.copy(title = title.trim(), contentMarkdown = body.trim()))
                    editingNote = null
                }) { Text("સાચવો") }
            },
            dismissButton = {
                TextButton(onClick = { editingNote = null }) { Text("રદ કરો") }
            }
        )
    }
}
