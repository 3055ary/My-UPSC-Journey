package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.mains.AnswerLanguage
import com.example.data.mains.MainsPaperType
import com.example.data.mains.MainsPyqRecord
import com.example.ui.components.DarkCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.FormattedMarkdownText
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.MainsCloudUiState

@Composable
fun MainsPyqScreen(
    state: MainsCloudUiState,
    onBack: () -> Unit,
    onAttemptPyq: (MainsPyqRecord) -> Unit,
    onGenerateAiModelAnswer: (MainsPyqRecord, AnswerLanguage) -> Unit,
    onSaveAdminPyq: (MainsPyqRecord) -> Unit,
    onSeedOfficialPyqs: () -> Unit,
    onDeleteAdminPyq: (String) -> Unit
) {
    val ext = LocalUpscColors.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedPaper by remember { mutableStateOf("ALL") }
    var selectedYear by remember { mutableStateOf(-1) }
    var modelAnsLang by remember { mutableStateOf(AnswerLanguage.GU) }
    var expandedModelIds by remember { mutableStateOf(setOf<String>()) }
    var showAdminAddDialog by remember { mutableStateOf(false) }

    val years = remember(state.mainsPyqs) {
        state.mainsPyqs.map { it.year }.distinct().sortedDescending()
    }

    val filtered = remember(state.mainsPyqs, searchQuery, selectedPaper, selectedYear) {
        state.mainsPyqs.filter { q ->
            val mPaper = selectedPaper == "ALL" || q.paperType.equals(selectedPaper, true)
            val mYear = selectedYear == -1 || q.year == selectedYear
            val mSearch = searchQuery.isBlank() ||
                q.questionText.contains(searchQuery, true) ||
                q.topic.contains(searchQuery, true) ||
                q.microthemeHint.contains(searchQuery, true)
            mPaper && mYear && mSearch
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "UPSC Mains PYQ બેંક",
                subtitle = "${filtered.size} સત્તાવાર પ્રશ્નો (GS 1–4 & Essay)",
                onBack = onBack,
                actions = {
                    if (state.isAdmin) {
                        IconButton(onClick = onSeedOfficialPyqs) {
                            Icon(Icons.Default.CloudUpload, contentDescription = "ક્યુરેટેડ PYQs અપલોડ કરો", tint = ext.emerald)
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (state.isAdmin) {
                FloatingActionButton(
                    onClick = { showAdminAddDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("admin_add_mains_pyq_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Admin: નવો PYQ ઉમેરો")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .testTag("mains_pyq_screen"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("પ્રશ્ન કે ટોપિક શોધો...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterPill("બધા પેપર", selectedPaper == "ALL", { selectedPaper = "ALL" })
                MainsPaperType.entries.forEach { p ->
                    FilterPill(p.code, selectedPaper == p.code, { selectedPaper = p.code })
                }
            }

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterPill("બધા વર્ષ", selectedYear == -1, { selectedYear = -1 })
                years.forEach { y ->
                    FilterPill("$y", selectedYear == y, { selectedYear = y })
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("AI મોડેલ ભાષા:", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                AnswerLanguage.entries.forEach { lang ->
                    FilterPill(lang.displayLabel, modelAnsLang == lang, { modelAnsLang = lang })
                }
            }

            if (state.userId.isBlank()) {
                Text(
                    "ઓફલાઇન બેંક: ${state.mainsPyqs.size} પસંદ કરેલા પ્રશ્નો • AI મોડેલ જવાબ માટે sign-in જરૂરી",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted
                )
            }

            if (filtered.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Default.Quiz,
                    title = "કોઈ Mains PYQ મળ્યો નથી",
                    subtitle = "ફિલ્ટર બદલો અથવા શોધ શબ્દ સુધારો."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.testTag("mains_pyq_list"),
                    contentPadding = PaddingValues(bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { pyq ->
                        val cachedModel = state.pyqModelAnswers[pyq.id]
                        val isGeneratingThis = state.isGeneratingModelAnswerForId == pyq.id
                        val showModel = pyq.id in expandedModelIds || cachedModel != null

                        DarkCard(
                            accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                            modifier = Modifier.testTag("mains_pyq_item_${pyq.id}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${pyq.paperType} • ${pyq.year} • ${pyq.maxMarks.toInt()} ગુણ • ${pyq.wordLimit} શબ્દો",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ext.cyan,
                                    fontWeight = FontWeight.Bold
                                )
                                if (state.isAdmin) {
                                    IconButton(onClick = { onDeleteAdminPyq(pyq.id) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = "Admin ડિલીટ", tint = ext.coral, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            Text(
                                "${pyq.topic}${if (pyq.microthemeHint.isNotBlank()) " • ${pyq.microthemeHint}" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.gold
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(pyq.questionText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(4.dp))
                            Text("સ્રોત: ${pyq.source}", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                            Spacer(Modifier.height(10.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onAttemptPyq(pyq) },
                                    modifier = Modifier.weight(1f).testTag("attempt_pyq_${pyq.id}")
                                ) {
                                    Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("જવાબ લખો")
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (cachedModel == null && !isGeneratingThis) {
                                            expandedModelIds = expandedModelIds + pyq.id
                                            onGenerateAiModelAnswer(pyq, modelAnsLang)
                                        } else {
                                            expandedModelIds = if (pyq.id in expandedModelIds) {
                                                expandedModelIds - pyq.id
                                            } else {
                                                expandedModelIds + pyq.id
                                            }
                                        }
                                    },
                                    enabled = !isGeneratingThis,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (isGeneratingThis) {
                                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(6.dp))
                                        Text("બની રહ્યો...")
                                    } else {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (cachedModel != null) "AI જવાબ જુઓ" else "AI મોડેલ જવાબ")
                                    }
                                }
                            }

                            if (showModel && cachedModel != null && pyq.id in expandedModelIds) {
                                Spacer(Modifier.height(10.dp))
                                Surface(
                                    color = ext.emerald.copy(alpha = 0.09f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, ext.emerald.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(
                                                "AI-generated મોડેલ જવાબ (${cachedModel.language})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ext.emerald,
                                                fontWeight = FontWeight.Bold
                                            )
                                            TextButton(
                                                onClick = { onGenerateAiModelAnswer(pyq, modelAnsLang) },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                            ) {
                                                Text("નવી ભાષામાં", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                        FormattedMarkdownText(
                                            markdown = cachedModel.answerText,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdminAddDialog) {
        var paper by remember { mutableStateOf("GS2") }
        var yearText by remember { mutableStateOf("2024") }
        var topic by remember { mutableStateOf("") }
        var question by remember { mutableStateOf("") }
        var marksText by remember { mutableStateOf("15") }
        var wordsText by remember { mutableStateOf("250") }
        var source by remember { mutableStateOf("UPSC CSE Mains 2024") }

        AlertDialog(
            onDismissRequest = { showAdminAddDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("Admin: સત્તાવાર Mains PYQ ઉમેરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MainsPaperType.entries.forEach { p ->
                            FilterPill(p.code, paper == p.code, { paper = p.code })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = yearText,
                            onValueChange = { yearText = it.filter(Char::isDigit).take(4) },
                            label = { Text("વર્ષ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = marksText,
                            onValueChange = { marksText = it.filter(Char::isDigit).take(3) },
                            label = { Text("ગુણ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = wordsText,
                            onValueChange = { wordsText = it.filter(Char::isDigit).take(4) },
                            label = { Text("શબ્દો") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(value = topic, onValueChange = { topic = it }, label = { Text("વિષય / ટોપિક *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = question, onValueChange = { question = it }, label = { Text("સત્તાવાર પ્રશ્ન *") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = source, onValueChange = { source = it }, label = { Text("સત્તાવાર સ્રોત *") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = topic.isNotBlank() && question.isNotBlank() && source.isNotBlank(),
                    onClick = {
                        onSaveAdminPyq(
                            MainsPyqRecord(
                                year = yearText.toIntOrNull() ?: 2024,
                                paperType = paper,
                                topic = topic.trim(),
                                questionText = question.trim(),
                                maxMarks = (marksText.toDoubleOrNull() ?: 15.0).coerceIn(1.0, 250.0),
                                wordLimit = (wordsText.toIntOrNull() ?: 250).coerceIn(50, 2500),
                                source = source.trim(),
                                isOfficial = true
                            )
                        )
                        showAdminAddDialog = false
                    }
                ) { Text("સાચવો") }
            },
            dismissButton = {
                TextButton(onClick = { showAdminAddDialog = false }) { Text("રદ કરો") }
            }
        )
    }
}
