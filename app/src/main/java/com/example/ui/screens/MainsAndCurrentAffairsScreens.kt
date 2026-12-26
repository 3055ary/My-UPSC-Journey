package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.CurrentAffairsEntity
import com.example.data.db.MainsAnswerEntity
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DarkCard
import com.example.ui.components.DateTimeUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.ModulesUiState
import kotlinx.coroutines.delay
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val mainsPapers = listOf("GS1", "GS2", "GS3", "GS4", "ESSAY", "OPTIONAL")

@Composable
fun MainsScreen(
    state: ModulesUiState,
    onBack: () -> Unit,
    onSaveAnswer: (MainsAnswerEntity) -> Unit,
    onDeleteAnswer: (MainsAnswerEntity) -> Unit,
    onOpenAiEvaluator: () -> Unit = {},
    onEvaluateWithAi: (paperType: String, questionPrompt: String, answerBody: String) -> Unit = { _, _, _ -> },
    onOpenMainsPyq: () -> Unit = {},
    onOpenMainsMockTest: () -> Unit = {},
    onOpenSmartNotes: () -> Unit = {},
    onOpenAiHistory: () -> Unit = {}
) {
    val ext = LocalUpscColors.current
    var selectedPaper by remember { mutableStateOf("GS1") }
    var editingAnswer by remember { mutableStateOf<MainsAnswerEntity?>(null) }
    var confirmingDeleteAnswer by remember { mutableStateOf<MainsAnswerEntity?>(null) }

    val filteredAnswers = remember(state.mainsAnswers, selectedPaper) {
        state.mainsAnswers.filter { it.paperType == selectedPaper }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "મેઇન્સ જવાબ લેખન",
                subtitle = "${state.mainsAnswers.size} જવાબો (GS 1–4, Essay, Optional)",
                onBack = onBack
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingAnswer = MainsAnswerEntity(
                        paperType = selectedPaper,
                        questionPrompt = "",
                        answerBody = "",
                        wordCount = 0,
                        writingDateIso = DateTimeUtils.todayIso()
                    )
                },
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("new_mains_answer_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "નવો જવાબ લખો")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DarkCard(
                elevated = true,
                accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Mains AI Suite (GS 1–4 & Essay)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "ફોટો OCR • UPSC રુબ્રિક સ્કોરિંગ • PYQ • મોક ટેસ્ટ • સ્માર્ટ નોટ્સ",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                    Button(
                        onClick = onOpenAiEvaluator,
                        modifier = Modifier.testTag("mains_hub_open_ai_eval_btn")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("AI તપાસ")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onOpenMainsPyq, modifier = Modifier.testTag("mains_hub_open_pyq_btn")) {
                        Icon(Icons.Default.Quiz, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Mains પ્રેક્ટિસ")
                    }
                    OutlinedButton(onClick = onOpenMainsMockTest, modifier = Modifier.testTag("mains_hub_open_mock_btn")) {
                        Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Mock ટેસ્ટ")
                    }
                    OutlinedButton(onClick = onOpenSmartNotes, modifier = Modifier.testTag("mains_hub_open_notes_btn")) {
                        Icon(Icons.Default.NoteAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Smart નોટ્સ")
                    }
                    OutlinedButton(onClick = onOpenAiHistory, modifier = Modifier.testTag("mains_hub_open_history_btn")) {
                        Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("AI ઇતિહાસ")
                    }
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                mainsPapers.forEach { p ->
                    val count = state.mainsAnswers.count { it.paperType == p }
                    FilterPill("$p ($count)", selectedPaper == p, { selectedPaper = p })
                }
            }

            if (filteredAnswers.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Default.Book,
                    title = "$selectedPaper માં હજુ કોઈ જવાબ નથી",
                    subtitle = "ટાયમર, શબ્દ ગણતરી, PYQ લિંક અને કસ્ટમ Fatal5 સ્વ-મૂલ્યાંકન સાથે મેઇન્સ જવાબ લખો.",
                    actionLabel = "+ જવાબ લખો",
                    onAction = {
                        editingAnswer = MainsAnswerEntity(
                            paperType = selectedPaper,
                            questionPrompt = "",
                            answerBody = "",
                            wordCount = 0,
                            writingDateIso = DateTimeUtils.todayIso()
                        )
                    }
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 80.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredAnswers, key = { it.id }) { ans ->
                        DarkCard(onClick = { editingAnswer = ans }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${ans.paperType} • ${ans.writingDateIso} • ${ans.wordCount} શબ્દો • ${ans.timeSpentMinutes}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (ans.isDraft) ext.gold else ext.emerald
                                )
                                IconButton(onClick = { confirmingDeleteAnswer = ans }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "કાઢો", tint = ext.coral, modifier = Modifier.size(16.dp))
                                }
                            }
                            Text(ans.questionPrompt.ifBlank { "શીર્ષક વિનાનો પ્રશ્ન" }, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                            if (ans.answerBody.isNotBlank()) {
                                Text(ans.answerBody, style = MaterialTheme.typography.bodySmall, color = ext.textMuted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                            if (ans.selfScoreNote.isNotBlank()) {
                                Text("સ્વ-મૂલ્યાંકન: ${ans.selfScoreNote}", style = MaterialTheme.typography.labelSmall, color = ext.cyan)
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = {
                                        onEvaluateWithAi(ans.paperType, ans.questionPrompt, ans.answerBody)
                                    },
                                    modifier = Modifier.testTag("mains_card_ai_eval_${ans.id}")
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("AI ફીડબેક")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingAnswer?.let { initial ->
        var prompt by remember(initial) { mutableStateOf(initial.questionPrompt) }
        var body by remember(initial) { mutableStateOf(initial.answerBody) }
        var selfEval by remember(initial) { mutableStateOf(initial.selfScoreNote) }
        var notes by remember(initial) { mutableStateOf(initial.personalNotes) }
        var subjectId by remember(initial) { mutableStateOf(initial.subjectId) }
        var linkedPyqId by remember(initial) { mutableStateOf(initial.linkedPyqId) }
        var paper by remember(initial) { mutableStateOf(initial.paperType) }
        var secondsElapsed by remember(initial) { mutableIntStateOf(initial.timeSpentMinutes * 60) }
        var timerRunning by remember { mutableStateOf(false) }

        val criteriaList = remember(state.preferences) { state.preferences.parsedFatal5Criteria() }
        val fatalChecks = remember(initial) {
            mutableStateMapOf<String, Boolean>().apply {
                runCatching {
                    val map = Json.decodeFromString<Map<String, Boolean>>(initial.fatal5NotesJson)
                    putAll(map)
                }
            }
        }

        LaunchedEffect(timerRunning) {
            while (timerRunning) {
                delay(1000L)
                secondsElapsed++
            }
        }

        val words = body.trim().split(Regex("\\s+")).count { it.isNotEmpty() }

        AlertDialog(
            onDismissRequest = { editingAnswer = null },
            containerColor = ext.cardElevated,
            title = { Text("$paper જવાબ સંપાદક") },
            text = {
                LazyColumn(modifier = Modifier.height(420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("શબ્દો: $words • સમય: ${secondsElapsed / 60}m ${secondsElapsed % 60}s", style = MaterialTheme.typography.labelLarge, color = ext.cyan)
                            OutlinedButton(onClick = { timerRunning = !timerRunning }) {
                                Icon(if (timerRunning) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (timerRunning) "રોકો" else "ટાયમર")
                            }
                        }
                    }
                    item {
                        Text("પેપર (ખસેડવા/બદલવા માટે):", style = MaterialTheme.typography.labelMedium, color = ext.lavenderAccent)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("GS1", "GS2", "GS3", "GS4", "ESSAY", "OPTIONAL").forEach { p ->
                                FilterPill(p, paper == p, { paper = p })
                            }
                        }
                    }
                    item {
                        OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("પ્રશ્ન") }, modifier = Modifier.fillMaxWidth())
                    }
                    item {
                        OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("તમારો જવાબ") }, minLines = 5, modifier = Modifier.fillMaxWidth())
                    }
                    item {
                        Text("વિષય લિંક:", style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterPill("કોઈ નહીં", subjectId == null, { subjectId = null })
                            state.subjects.forEach { s -> FilterPill(s.name, subjectId == s.id, { subjectId = s.id }) }
                        }
                    }
                    if (state.pyqQuestions.isNotEmpty()) {
                        item {
                            Text("PYQ લિંક:", style = MaterialTheme.typography.labelMedium)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterPill("કોઈ નહીં", linkedPyqId == null, { linkedPyqId = null })
                                state.pyqQuestions.take(10).forEach { q ->
                                    FilterPill("(${q.examYear}) ${q.questionText.take(20)}", linkedPyqId == q.id, { linkedPyqId = q.id })
                                }
                            }
                        }
                    }
                    item {
                        Text("Fatal5 સ્વ-મૂલ્યાંકન માપદંડ:", style = MaterialTheme.typography.labelMedium, color = ext.gold)
                        criteriaList.forEach { criterion ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = fatalChecks[criterion] == true,
                                    onCheckedChange = { fatalChecks[criterion] = it }
                                )
                                Text(criterion, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    item {
                        OutlinedTextField(value = selfEval, onValueChange = { selfEval = it }, label = { Text("સ્વ-મૂલ્યાંકન નોંધ") }, modifier = Modifier.fillMaxWidth())
                    }
                    item {
                        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("વ્યક્તિગત સુધારા નોંધ") }, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = {
                        onSaveAnswer(
                            initial.copy(
                                paperType = paper,
                                questionPrompt = prompt.trim(),
                                answerBody = body,
                                wordCount = words,
                                timeSpentMinutes = (secondsElapsed / 60).coerceAtLeast(1),
                                subjectId = subjectId,
                                linkedPyqId = linkedPyqId,
                                selfScoreNote = selfEval.trim(),
                                fatal5NotesJson = Json.encodeToString(fatalChecks.toMap()),
                                personalNotes = notes.trim(),
                                isDraft = true
                            )
                        )
                        editingAnswer = null
                    }) { Text("ડ્રાફ્ટ") }
                    Button(onClick = {
                        onSaveAnswer(
                            initial.copy(
                                paperType = paper,
                                questionPrompt = prompt.trim(),
                                answerBody = body,
                                wordCount = words,
                                timeSpentMinutes = (secondsElapsed / 60).coerceAtLeast(1),
                                subjectId = subjectId,
                                linkedPyqId = linkedPyqId,
                                selfScoreNote = selfEval.trim(),
                                fatal5NotesJson = Json.encodeToString(fatalChecks.toMap()),
                                personalNotes = notes.trim(),
                                isDraft = false
                            )
                        )
                        editingAnswer = null
                    }) { Text("સેવ & પૂર્ણ") }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { editingAnswer = null }) { Text("રદ કરો") }
                    TextButton(
                        onClick = {
                            onSaveAnswer(
                                initial.copy(
                                    paperType = paper,
                                    questionPrompt = prompt.trim(),
                                    answerBody = body,
                                    wordCount = words,
                                    timeSpentMinutes = (secondsElapsed / 60).coerceAtLeast(1),
                                    subjectId = subjectId,
                                    linkedPyqId = linkedPyqId,
                                    selfScoreNote = selfEval.trim(),
                                    fatal5NotesJson = Json.encodeToString(fatalChecks.toMap()),
                                    personalNotes = notes.trim(),
                                    isDraft = true
                                )
                            )
                            val q = prompt.trim()
                            val a = body
                            editingAnswer = null
                            onEvaluateWithAi(paper, q, a)
                        },
                        enabled = prompt.isNotBlank() || body.isNotBlank(),
                        modifier = Modifier.testTag("mains_editor_ai_eval_btn")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("AI ફીડબેક")
                    }
                }
            }
        )
    }

    confirmingDeleteAnswer?.let { ans ->
        ConfirmDeleteDialog(
            title = "પ્રશ્ન/જવાબ ડિલીટ કરો?",
            message = "\"${ans.questionPrompt.take(70)}\" — આ કાયમી રીતે ડિલીટ થશે.",
            onDismiss = { confirmingDeleteAnswer = null },
            onConfirm = {
                onDeleteAnswer(ans)
                confirmingDeleteAnswer = null
            }
        )
    }
}

@Composable
fun CurrentAffairsScreen(
    state: ModulesUiState,
    onBack: () -> Unit,
    onSaveItem: (CurrentAffairsEntity) -> Unit,
    onDeleteItem: (CurrentAffairsEntity) -> Unit
) {
    val ext = LocalUpscColors.current
    var search by remember { mutableStateOf("") }
    var onlyBookmarked by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<CurrentAffairsEntity?>(null) }

    val subjectMap = remember(state.subjects) { state.subjects.associateBy { it.id } }
    val filtered = remember(state.currentAffairs, search, onlyBookmarked) {
        state.currentAffairs.filter { item ->
            val matchQ = search.isBlank() ||
                item.title.contains(search, true) ||
                item.description.contains(search, true) ||
                item.source.contains(search, true)
            val matchB = !onlyBookmarked || item.isBookmarked
            matchQ && matchB
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "કરંટ અફેર્સ (${state.currentAffairs.size})",
                subtitle = "ઓફલાઇન સમાચાર, વિશ્લેષણ & માઇક્રોથીમ લિંકિંગ",
                onBack = onBack
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingItem = CurrentAffairsEntity(
                        title = "",
                        description = "",
                        dateIso = DateTimeUtils.todayIso(),
                        source = ""
                    )
                },
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(Icons.Default.Add, contentDescription = "સમાચાર ઉમેરો")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("કરંટ અફેર્સ શોધો...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterPill("બધા (${state.currentAffairs.size})", !onlyBookmarked, { onlyBookmarked = false })
                FilterPill("બુકમાર્ક ★", onlyBookmarked, { onlyBookmarked = true })
            }

            if (filtered.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Default.Newspaper,
                    title = "કોઈ કરંટ અફેર્સ નોંધ નથી",
                    subtitle = "The Hindu, Indian Express, PIB વગેરેમાંથી મહત્વપૂર્ણ સમાચાર ઉમેરી માઇક્રોથીમ અને PYQ સાથે જોડો.",
                    actionLabel = "+ સમાચાર ઉમેરો",
                    onAction = {
                        editingItem = CurrentAffairsEntity(title = "", description = "", dateIso = DateTimeUtils.todayIso())
                    }
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 80.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { ca ->
                        val subj = subjectMap[ca.subjectId]?.name ?: ""
                        DarkCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${ca.dateIso} • ${ca.source.ifBlank { "નોંધ" }} ${if (subj.isNotBlank()) "• $subj" else ""}", style = MaterialTheme.typography.labelSmall, color = ext.cyan)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    com.example.ui.components.CompactSpeakerButton(
                                        contentKey = "ca_${ca.id}",
                                        text = "${ca.title}\n${ca.description}",
                                        tts = com.example.ui.components.rememberGlobalTts(),
                                        tint = ext.cyan,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    IconButton(onClick = { onSaveItem(ca.copy(isBookmarked = !ca.isBookmarked)) }, modifier = Modifier.size(28.dp)) {
                                        Icon(
                                            if (ca.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                            contentDescription = "બુકમાર્ક",
                                            tint = if (ca.isBookmarked) ext.gold else ext.textMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(onClick = { editingItem = ca }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.Edit, contentDescription = "સંપાદિત", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onDeleteItem(ca) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = "કાઢો", tint = ext.coral, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            Text(ca.title, style = MaterialTheme.typography.titleSmall)
                            com.example.ui.components.TtsReadableText(
                                contentKey = "ca_${ca.id}",
                                text = ca.description.ifBlank { ca.title },
                                speechText = "${ca.title}\n${ca.description}",
                                tts = com.example.ui.components.rememberGlobalTts(),
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textMuted
                            )
                        }
                    }
                }
            }
        }
    }

    editingItem?.let { initial ->
        var title by remember(initial) { mutableStateOf(initial.title) }
        var desc by remember(initial) { mutableStateOf(initial.description) }
        var dateIso by remember(initial) { mutableStateOf(initial.dateIso) }
        var source by remember(initial) { mutableStateOf(initial.source) }
        var subjId by remember(initial) { mutableStateOf(initial.subjectId) }
        var microId by remember(initial) { mutableStateOf(initial.microthemeId) }

        AlertDialog(
            onDismissRequest = { editingItem = null },
            containerColor = ext.cardElevated,
            title = { Text("કરંટ અફેર્સ એન્ટ્રી") },
            text = {
                LazyColumn(modifier = Modifier.height(380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("શીર્ષક") }, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("વિગત / વિશ્લેષણ") }, minLines = 3, modifier = Modifier.fillMaxWidth()) }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = dateIso, onValueChange = { dateIso = it }, label = { Text("તારીખ") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = source, onValueChange = { source = it }, label = { Text("સ્રોત (PIB/Hindu)") }, modifier = Modifier.weight(1f))
                        }
                    }
                    item {
                        Text("વિષય:", style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterPill("કોઈ નહીં", subjId == null, { subjId = null; microId = null })
                            state.subjects.forEach { s -> FilterPill(s.name, subjId == s.id, { subjId = s.id; microId = null }) }
                        }
                    }
                    if (subjId != null) {
                        item {
                            Text("માઇક્રોથીમ:", style = MaterialTheme.typography.labelMedium)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                state.microthemes.filter { it.subjectId == subjId }.forEach { m ->
                                    FilterPill(m.name, microId == m.id, { microId = m.id })
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (title.isNotBlank()) {
                        onSaveItem(
                            initial.copy(
                                title = title.trim(),
                                description = desc.trim(),
                                dateIso = dateIso.trim(),
                                source = source.trim(),
                                subjectId = subjId,
                                microthemeId = microId
                            )
                        )
                    }
                    editingItem = null
                }) { Text("સાચવો") }
            },
            dismissButton = { TextButton(onClick = { editingItem = null }) { Text("રદ કરો") } }
        )
    }
}
