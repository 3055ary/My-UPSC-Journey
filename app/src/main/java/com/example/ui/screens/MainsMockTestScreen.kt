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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.mains.AnswerLanguage
import com.example.data.mains.EvaluationWorkStatus
import com.example.data.mains.MainsMockQuestionItem
import com.example.data.mains.MainsMockSessionRecord
import com.example.data.mains.MainsPaperType
import com.example.data.mains.MainsScoringMath
import com.example.ui.components.DarkCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.MainsCloudUiState
import kotlinx.coroutines.delay

@Composable
fun MainsMockTestScreen(
    state: MainsCloudUiState,
    onBack: () -> Unit,
    onCreateSession: (
        title: String,
        paperType: String,
        mode: String,
        questions: List<MainsMockQuestionItem>,
        durationMinutes: Int,
        onCreated: (String) -> Unit
    ) -> Unit,
    onAutosaveSession: (MainsMockSessionRecord, Map<String, String>, Int) -> Unit,
    onSubmitSession: (MainsMockSessionRecord, Map<String, String>, AnswerLanguage?) -> Unit,
    onDeleteSession: (String) -> Unit,
    onOpenEvaluationResult: (String) -> Unit
) {
    val ext = LocalUpscColors.current
    var activeTab by remember { mutableIntStateOf(0) } // 0: New Test, 1: Active/Results
    var activeSessionId by remember { mutableStateOf<String?>(null) }

    val activeSession = remember(activeSessionId, state.mockSessions) {
        state.mockSessions.find { it.id == activeSessionId }
    }

    if (activeSession != null && activeSession.status == "IN_PROGRESS") {
        LiveMainsMockRunnerScreen(
            session = activeSession,
            onExit = { activeSessionId = null },
            onAutosave = onAutosaveSession,
            onSubmit = { answers, lang ->
                onSubmitSession(activeSession, answers, lang)
                activeSessionId = null
                activeTab = 1
            }
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "Mains મોક ટેસ્ટ (AI Evaluation)",
                subtitle = "ફુલ પેપર અથવા ટોપિક મુજબ • ટાઇમર & ઓટોસેવ",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("mains_mock_test_screen")
        ) {
            TabRow(selectedTabIndex = activeTab, containerColor = ext.cardSurface) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("નવો મોક ટેસ્ટ") })
                Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("મારા ટેસ્ટ (${state.mockSessions.size})") })
            }

            if (activeTab == 0) {
                var selectedPaper by remember { mutableStateOf(MainsPaperType.GS2) }
                var mode by remember { mutableStateOf("TOPIC") } // TOPIC or FULL
                var questionCount by remember { mutableIntStateOf(3) }
                var customTitle by remember { mutableStateOf("") }

                val candidateQuestions = remember(state.mainsPyqs, selectedPaper, mode, questionCount) {
                    val pool = if (mode == "FULL") {
                        state.mainsPyqs.filter { it.paperType == selectedPaper.code }
                            .ifEmpty { state.mainsPyqs }
                    } else {
                        state.mainsPyqs.filter { it.paperType == selectedPaper.code }
                    }
                    pool.take(questionCount).map { pyq ->
                        MainsMockQuestionItem(
                            questionId = pyq.id,
                            paperType = pyq.paperType,
                            topic = pyq.topic,
                            questionText = pyq.questionText,
                            maxMarks = pyq.maxMarks,
                            wordLimit = pyq.wordLimit
                        )
                    }
                }
                val durationMinutes = (candidateQuestions.size * 9).coerceIn(15, 180)

                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        DarkCard(elevated = true) {
                            Text("મોક ટેસ્ટ સેટઅપ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = customTitle,
                                onValueChange = { customTitle = it },
                                label = { Text("ટેસ્ટનું શીર્ષક (વૈકલ્પિક)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            Text("પેપર પસંદ કરો:", style = MaterialTheme.typography.labelMedium)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MainsPaperType.entries.forEach { p ->
                                    FilterPill(p.code, selectedPaper == p, { selectedPaper = p })
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("મોડ અને પ્રશ્ન સંખ્યા:", style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterPill("ટોપિક મુજબ", mode == "TOPIC", { mode = "TOPIC" })
                                FilterPill("ફુલ પેટર્ન", mode == "FULL", { mode = "FULL" })
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(2, 3, 5, 10).forEach { cnt ->
                                    FilterPill("$cnt પ્રશ્નો", questionCount == cnt, { questionCount = cnt })
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "પસંદ થયેલ પ્રશ્નો: ${candidateQuestions.size} • કુલ ગુણ: ${candidateQuestions.sumOf { it.maxMarks }.toInt()} • સમય: $durationMinutes મિનિટ",
                                style = MaterialTheme.typography.labelLarge,
                                color = ext.cyan
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    val title = customTitle.trim().ifBlank {
                                        "${selectedPaper.code} ${if (mode == "FULL") "Full" else "Topic"} Mock (${candidateQuestions.size} Qs)"
                                    }
                                    onCreateSession(title, selectedPaper.code, mode, candidateQuestions, durationMinutes) { newId ->
                                        activeSessionId = newId
                                    }
                                },
                                enabled = candidateQuestions.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth().testTag("start_mains_mock_btn")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("મોક ટેસ્ટ શરૂ કરો")
                            }
                        }
                    }

                    item {
                        Text("ટેસ્ટમાં સામેલ પ્રશ્નો (${candidateQuestions.size}):", style = MaterialTheme.typography.titleSmall)
                    }
                    items(candidateQuestions) { q ->
                        DarkCard {
                            Text("${q.paperType} • ${q.topic} • ${q.maxMarks.toInt()} ગુણ", style = MaterialTheme.typography.labelSmall, color = ext.gold)
                            Spacer(Modifier.height(4.dp))
                            Text(q.questionText, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            } else {
                if (state.mockSessions.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.AutoMirrored.Filled.Assignment,
                        title = "હજુ કોઈ Mains મોક ટેસ્ટ નથી",
                        subtitle = "નવો મોક ટેસ્ટ બનાવો, ટાઇમર સાથે લખો અને AI વડે બધા જવાબો તપાવો.",
                        actionLabel = "નવો ટેસ્ટ બનાવો",
                        onAction = { activeTab = 0 }
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(state.mockSessions, key = { it.id }) { session ->
                            val evalIdsMap = remember(session.evaluationIdsJson) {
                                runCatching {
                                    MainsScoringMath.json.decodeFromString<Map<String, String>>(session.evaluationIdsJson)
                                }.getOrDefault(emptyMap())
                            }
                            val linkedEvals = remember(evalIdsMap, state.evaluations) {
                                evalIdsMap.values.mapNotNull { eid -> state.evaluations.find { it.id == eid } }
                            }
                            DarkCard(accentBorder = if (session.status == "EVALUATED") ext.emerald.copy(alpha = 0.5f) else ext.cyan.copy(alpha = 0.45f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(session.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            "${session.paperType} • ${session.totalQuestions} પ્રશ્નો • સ્થિતિ: ${session.status}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.cyan
                                        )
                                    }
                                    IconButton(onClick = { onDeleteSession(session.id) }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", tint = ext.coral, modifier = Modifier.size(18.dp))
                                    }
                                }

                                if (session.status == "IN_PROGRESS") {
                                    Spacer(Modifier.height(8.dp))
                                    Button(onClick = { activeSessionId = session.id }, modifier = Modifier.fillMaxWidth()) {
                                        Text("ચાલુ રાખો (${session.remainingSeconds / 60}m બાકી)")
                                    }
                                } else {
                                    val completed = linkedEvals.filter { it.workStatus == EvaluationWorkStatus.COMPLETED.code }
                                    val scaledSum = completed.sumOf { it.scaledMarks }
                                    val avg100 = if (completed.isNotEmpty()) completed.map { it.scoreOutOf100 }.average() else session.averageScoreOutOf100
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "સ્કોર: ${"%.1f".format(scaledSum)} / ${session.totalMaxMarks.toInt()} (સરેરાશ ${"%.1f".format(avg100)}%) • ${completed.size}/${linkedEvals.size} તપાસાયેલ",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ext.emerald,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (session.weakTopics.isNotEmpty()) {
                                        Text(
                                            "નબળા વિષયો: ${session.weakTopics.joinToString(", ")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.gold
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    linkedEvals.forEachIndexed { idx, ev ->
                                        Surface(
                                            onClick = { onOpenEvaluationResult(ev.id) },
                                            color = ext.cardSurface,
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, ext.cardBorder),
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text("Q${idx + 1}: ${ev.topicTag.ifBlank { ev.paperType }}", style = MaterialTheme.typography.bodySmall)
                                                Text(
                                                    if (ev.workStatus == EvaluationWorkStatus.COMPLETED.code) "${ev.scaledMarks}/${ev.maxMarks.toInt()}" else ev.workStatus,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (ev.workStatus == EvaluationWorkStatus.COMPLETED.code) ext.emerald else ext.gold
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
        }
    }
}

@Composable
private fun LiveMainsMockRunnerScreen(
    session: MainsMockSessionRecord,
    onExit: () -> Unit,
    onAutosave: (MainsMockSessionRecord, Map<String, String>, Int) -> Unit,
    onSubmit: (Map<String, String>, AnswerLanguage?) -> Unit
) {
    val ext = LocalUpscColors.current
    val questions = remember(session.questionsJson) {
        runCatching {
            MainsScoringMath.json.decodeFromString<List<MainsMockQuestionItem>>(session.questionsJson)
        }.getOrDefault(emptyList())
    }
    val answers = remember(session.id) {
        mutableStateMapOf<String, String>().apply {
            runCatching {
                putAll(MainsScoringMath.json.decodeFromString<Map<String, String>>(session.answersJson))
            }
        }
    }
    var currentIndex by remember { mutableIntStateOf(0) }
    var remainingSeconds by remember(session.id) { mutableIntStateOf(session.remainingSeconds) }
    var langOverride by remember { mutableStateOf<AnswerLanguage?>(null) }
    val startedWithTime = remember(session.id) { session.remainingSeconds > 0 }
    var autoSubmitted by remember(session.id) { mutableStateOf(false) }
    val latestOnSubmit by rememberUpdatedState(onSubmit)
    val latestOnAutosave by rememberUpdatedState(onAutosave)

    LaunchedEffect(session.id) {
        while (remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds--
            if (remainingSeconds > 0 && remainingSeconds % 20 == 0) {
                latestOnAutosave(session, answers.toMap(), remainingSeconds)
            }
        }
        if (startedWithTime && !autoSubmitted) {
            autoSubmitted = true
            latestOnAutosave(session, answers.toMap(), 0)
            latestOnSubmit(answers.toMap(), langOverride)
        }
    }

    val currentQ = questions.getOrNull(currentIndex)
    val currentText = currentQ?.let { answers[it.questionId].orEmpty() }.orEmpty()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = session.title,
                subtitle = "બાકી સમય: ${remainingSeconds / 60}m ${remainingSeconds % 60}s",
                onBack = {
                    onAutosave(session, answers.toMap(), remainingSeconds)
                    onExit()
                },
                actions = {
                    IconButton(onClick = { onAutosave(session, answers.toMap(), remainingSeconds) }) {
                        Icon(Icons.Default.Save, contentDescription = "ઓટોસેવ", tint = ext.emerald)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                questions.forEachIndexed { idx, q ->
                    val answered = answers[q.questionId].orEmpty().isNotBlank()
                    FilterPill(
                        label = "Q${idx + 1}${if (answered) " ✓" else ""}",
                        selected = currentIndex == idx,
                        onClick = { currentIndex = idx }
                    )
                }
            }

            if (currentQ != null) {
                DarkCard(elevated = true) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${currentQ.paperType} • ${currentQ.topic}", style = MaterialTheme.typography.labelSmall, color = ext.gold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            com.example.ui.components.CompactSpeakerButton(
                                contentKey = "mockq_${currentQ.questionId}",
                                text = currentQ.questionText,
                                tts = com.example.ui.components.rememberGlobalTts(),
                                tint = ext.cyan
                            )
                            Icon(Icons.Default.Timer, contentDescription = null, tint = ext.cyan, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("${currentQ.maxMarks.toInt()} ગુણ • ${currentQ.wordLimit} શબ્દો", style = MaterialTheme.typography.labelSmall, color = ext.cyan)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    com.example.ui.components.TtsReadableText(
                        contentKey = "mockq_${currentQ.questionId}",
                        text = currentQ.questionText,
                        tts = com.example.ui.components.rememberGlobalTts(),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                OutlinedTextField(
                    value = currentText,
                    onValueChange = { answers[currentQ.questionId] = it },
                    label = { Text("Q${currentIndex + 1} નો જવાબ લખો (શબ્દો: ${MainsScoringMath.countWords(currentText)})") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterPill("Auto ભાષા", langOverride == null, { langOverride = null })
                AnswerLanguage.entries.forEach { l -> FilterPill(l.displayLabel, langOverride == l, { langOverride = l }) }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { if (currentIndex > 0) currentIndex-- },
                    enabled = currentIndex > 0,
                    modifier = Modifier.weight(1f)
                ) { Text("પાછળ") }
                OutlinedButton(
                    onClick = { if (currentIndex < questions.lastIndex) currentIndex++ },
                    enabled = currentIndex < questions.lastIndex,
                    modifier = Modifier.weight(1f)
                ) { Text("આગળ") }
            }

            Button(
                onClick = { onSubmit(answers.toMap(), langOverride) },
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("submit_mock_test_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("ટેસ્ટ સબમિટ અને AI મૂલ્યાંકન કરો", fontWeight = FontWeight.Bold)
            }
        }
    }
}
