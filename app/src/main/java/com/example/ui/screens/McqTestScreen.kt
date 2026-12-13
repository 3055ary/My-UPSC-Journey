package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.PyqQuestionEntity
import com.example.ui.components.DarkCard
import com.example.ui.components.FilterPill
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.PyqModuleUiState
import org.json.JSONArray

@Composable
fun McqTestScreen(
    state: PyqModuleUiState,
    onBack: () -> Unit,
    onSubmitTest: (
        title: String,
        subjectId: Long?,
        microthemeId: Long?,
        questions: List<PyqQuestionEntity>,
        selectedOptions: Map<Long, String>,
        markedForReview: Set<Long>,
        durationSeconds: Long,
        startedAt: Long
    ) -> Unit
) {
    val ext = LocalUpscColors.current
    var phase by remember { mutableStateOf("SETUP") } // SETUP, TEST, RESULT
    var testMode by remember { mutableStateOf("MIX") } // MIX, YEAR, SUBJECT
    var testTitle by remember { mutableStateOf("બધા મિક્સ PYQ ટેસ્ટ") }
    var selectedYear by remember { mutableIntStateOf(-1) }
    var selectedSubjectId by remember { mutableLongStateOf(-1L) }
    var selectedMicroId by remember { mutableLongStateOf(-1L) }
    var questionLimitText by remember { mutableStateOf("10") }
    var shuffleQuestions by remember { mutableStateOf(true) }

    var activeQuestions by remember { mutableStateOf<List<PyqQuestionEntity>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    val selectedOptions = remember { mutableStateMapOf<Long, String>() }
    var markedForReview by remember { mutableStateOf(setOf<Long>()) }
    var startedAt by remember { mutableLongStateOf(0L) }

    val availableYears = remember(state.questions) {
        state.questions.map { it.examYear }.filter { it > 0 }.distinct().sortedDescending()
    }
    val subjectCounts = remember(state.questions) {
        state.questions.groupBy { it.subjectId }.mapValues { it.value.size }
    }
    val qMicroMap = remember(state.questionMicrothemeLinks) {
        state.questionMicrothemeLinks.groupBy({ it.questionId }, { it.microthemeId })
    }
    val candidatePool = remember(state.questions, testMode, selectedYear, selectedSubjectId, selectedMicroId, qMicroMap) {
        state.questions.filter { q ->
            when (testMode) {
                "YEAR" -> selectedYear == -1 || q.examYear == selectedYear
                "SUBJECT" -> (selectedSubjectId == -1L || q.subjectId == selectedSubjectId) &&
                    (selectedMicroId == -1L || (qMicroMap[q.id]?.contains(selectedMicroId) == true))
                else -> true
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "MCQ ટેસ્ટ અને આન્સર શીટ",
                subtitle = "${state.practiceSessions.size} પૂર્ણ ટેસ્ટ",
                onBack = onBack
            )
        }
    ) { padding ->
        when (phase) {
            "SETUP" -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        DarkCard(elevated = true) {
                            Text("નવો MCQ ટેસ્ટ બનાવો", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            Text("ટેસ્ટનો પ્રકાર પસંદ કરો:", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterPill(
                                    label = "બધા મિક્સ (${state.questions.size})",
                                    selected = testMode == "MIX",
                                    onClick = {
                                        testMode = "MIX"
                                        selectedYear = -1
                                        selectedSubjectId = -1L
                                        selectedMicroId = -1L
                                        testTitle = "બધા મિક્સ PYQ ટેસ્ટ"
                                    },
                                    modifier = Modifier.testTag("test_mode_mix")
                                )
                                FilterPill(
                                    label = "વર્ષ મુજબ",
                                    selected = testMode == "YEAR",
                                    onClick = {
                                        testMode = "YEAR"
                                        selectedSubjectId = -1L
                                        selectedMicroId = -1L
                                        if (selectedYear == -1 && availableYears.isNotEmpty()) {
                                            selectedYear = availableYears.first()
                                        }
                                        testTitle = if (selectedYear != -1) "UPSC $selectedYear વર્ષવાર ટેસ્ટ" else "વર્ષવાર PYQ ટેસ્ટ"
                                    },
                                    modifier = Modifier.testTag("test_mode_year")
                                )
                                FilterPill(
                                    label = "વિષય મુજબ",
                                    selected = testMode == "SUBJECT",
                                    onClick = {
                                        testMode = "SUBJECT"
                                        selectedYear = -1
                                        if (selectedSubjectId == -1L) {
                                            val first = state.subjects.firstOrNull { (subjectCounts[it.id] ?: 0) > 0 }
                                            if (first != null) {
                                                selectedSubjectId = first.id
                                                testTitle = "${first.name} વિષયવાર ટેસ્ટ"
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("test_mode_subject")
                                )
                            }

                            if (testMode == "YEAR") {
                                Spacer(Modifier.height(8.dp))
                                Text("વર્ષ પસંદ કરો:", style = MaterialTheme.typography.labelMedium)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterPill("બધા વર્ષ", selectedYear == -1, {
                                        selectedYear = -1
                                        testTitle = "બધા વર્ષ PYQ ટેસ્ટ"
                                    })
                                    availableYears.forEach { yr ->
                                        val c = state.questions.count { it.examYear == yr }
                                        FilterPill("$yr ($c)", selectedYear == yr, {
                                            selectedYear = yr
                                            testTitle = "UPSC $yr વર્ષવાર ટેસ્ટ"
                                        })
                                    }
                                }
                            }

                            if (testMode == "SUBJECT") {
                                Spacer(Modifier.height(8.dp))
                                Text("વિષય પસંદ કરો:", style = MaterialTheme.typography.labelMedium)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterPill("બધા વિષયો", selectedSubjectId == -1L, {
                                        selectedSubjectId = -1L
                                        selectedMicroId = -1L
                                        testTitle = "બધા વિષયો PYQ ટેસ્ટ"
                                    })
                                    state.subjects.forEach { s ->
                                        val count = subjectCounts[s.id] ?: 0
                                        if (count > 0) {
                                            FilterPill("${s.name} ($count)", selectedSubjectId == s.id, {
                                                selectedSubjectId = s.id
                                                selectedMicroId = -1L
                                                testTitle = "${s.name} વિષયવાર ટેસ્ટ"
                                            })
                                        }
                                    }
                                }
                                if (selectedSubjectId != -1L) {
                                    val linkedMicros = state.microthemes.filter { m ->
                                        m.subjectId == selectedSubjectId &&
                                            state.questionMicrothemeLinks.any { it.microthemeId == m.id }
                                    }
                                    if (linkedMicros.isNotEmpty()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text("માઇક્રોથીમ પસંદ કરો:", style = MaterialTheme.typography.labelMedium)
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            FilterPill("બધી", selectedMicroId == -1L, { selectedMicroId = -1L })
                                            linkedMicros.forEach { m ->
                                                FilterPill(m.name, selectedMicroId == m.id, { selectedMicroId = m.id })
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = testTitle,
                                onValueChange = { testTitle = it },
                                label = { Text("ટેસ્ટનું શીર્ષક") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(5, 10, 20).forEach { n ->
                                    FilterPill("$n Qs", questionLimitText == n.toString(), { questionLimitText = n.toString() })
                                }
                                FilterPill("બધા (${candidatePool.size})", questionLimitText == candidatePool.size.toString(), {
                                    questionLimitText = candidatePool.size.coerceAtLeast(1).toString()
                                })
                            }
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = questionLimitText,
                                onValueChange = { questionLimitText = it },
                                label = { Text("પ્રશ્નોની સંખ્યા (ઉપલબ્ધ: ${candidatePool.size})") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("પ્રશ્નો મિક્સ (Shuffle) કરો", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = shuffleQuestions, onCheckedChange = { shuffleQuestions = it })
                            }
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    val count = (questionLimitText.toIntOrNull() ?: 10).coerceIn(1, candidatePool.size.coerceAtLeast(1))
                                    val ordered = if (shuffleQuestions) candidatePool.shuffled() else candidatePool
                                    activeQuestions = ordered.take(count)
                                    selectedOptions.clear()
                                    markedForReview = emptySet()
                                    currentIndex = 0
                                    startedAt = System.currentTimeMillis()
                                    phase = "TEST"
                                },
                                enabled = candidatePool.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth().testTag("start_mcq_test_btn")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("ટેસ્ટ શરૂ કરો")
                            }
                        }
                    }

                    if (state.practiceSessions.isNotEmpty()) {
                        item {
                            Text("પાછલા ટેસ્ટ અને પરિણામો (${state.practiceSessions.size})", style = MaterialTheme.typography.titleMedium)
                        }
                        items(state.practiceSessions, key = { it.id }) { sess ->
                            DarkCard {
                                Text(sess.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "કુલ: ${sess.totalQuestions} • પ્રયાસિત: ${sess.attemptedCount} • સાચા: ${sess.correctCount} • ખોટા: ${sess.incorrectCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.textMuted
                                )
                                Text(
                                    "ગુણ: ${"%.2f".format(sess.marksObtained)} / ${sess.maxMarks} • ચોકસાઈ: ${"%.1f".format(sess.accuracyPercent)}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ext.emerald
                                )
                            }
                        }
                    }
                }
            }
            "TEST" -> {
                val q = activeQuestions[currentIndex.coerceIn(0, activeQuestions.lastIndex)]
                val chosen = selectedOptions[q.id].orEmpty()
                val isMarked = q.id in markedForReview
                val mcqOptions = remember(q.id, q.optionA, q.optionB, q.optionC, q.optionD, q.extraOptionsJson) {
                    buildList {
                        if (q.optionA.isNotBlank()) add("A" to q.optionA)
                        if (q.optionB.isNotBlank()) add("B" to q.optionB)
                        if (q.optionC.isNotBlank()) add("C" to q.optionC)
                        if (q.optionD.isNotBlank()) add("D" to q.optionD)
                        runCatching {
                            val arr = JSONArray(q.extraOptionsJson)
                            (0 until arr.length()).forEach { idx ->
                                val obj = arr.optJSONObject(idx)
                                val lbl = obj?.optString("label")?.trim().orEmpty()
                                val txt = obj?.optString("text")?.trim().orEmpty()
                                if (lbl.isNotBlank() && txt.isNotBlank()) add(lbl to txt)
                            }
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text(
                            "પ્રશ્ન ${currentIndex + 1} / ${activeQuestions.size} • ${q.examName.ifBlank { q.examCategory }} ${if (q.examYear > 0) q.examYear else ""}",
                            style = MaterialTheme.typography.labelLarge,
                            color = ext.cyan
                        )
                        Spacer(Modifier.height(4.dp))
                        DarkCard(elevated = true) {
                            Text(q.questionText, style = MaterialTheme.typography.titleMedium)
                            val extraStatements = remember(q.id, q.questionText, q.statementsJson) {
                                parseExtraStatementsToDisplay(q.questionText, q.statementsJson)
                            }
                            if (extraStatements.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                extraStatements.forEach { st ->
                                    Text(
                                        text = st,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                    items(mcqOptions) { (key, opt) ->
                        val sel = chosen == key
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { selectedOptions[q.id] = key },
                            shape = RoundedCornerShape(14.dp),
                            color = if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else ext.cardSurface,
                            border = BorderStroke(1.5.dp, if (sel) MaterialTheme.colorScheme.primary else ext.cardBorder)
                        ) {
                            Text("($key) $opt", modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { markedForReview = if (isMarked) markedForReview - q.id else markedForReview + q.id },
                                modifier = Modifier.weight(1f)
                            ) { Text(if (isMarked) "અનમાર્ક" else "માર્ક ફોર રિવ્યુ") }
                            OutlinedButton(
                                onClick = { if (currentIndex > 0) currentIndex-- },
                                enabled = currentIndex > 0,
                                modifier = Modifier.weight(1f)
                            ) { Text("પાછલું") }
                            if (currentIndex < activeQuestions.lastIndex) {
                                Button(onClick = { currentIndex++ }, modifier = Modifier.weight(1f)) { Text("આગળ") }
                            } else {
                                Button(
                                    onClick = {
                                        val dur = ((System.currentTimeMillis() - startedAt) / 1000L).coerceAtLeast(1L)
                                        onSubmitTest(
                                            testTitle.ifBlank { "MCQ ટેસ્ટ" },
                                            selectedSubjectId.takeIf { it != -1L },
                                            selectedMicroId.takeIf { it != -1L },
                                            activeQuestions,
                                            selectedOptions.toMap(),
                                            markedForReview,
                                            dur,
                                            startedAt
                                        )
                                        phase = "RESULT"
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("સબમિટ") }
                            }
                        }
                    }
                }
            }
            "RESULT" -> {
                val attempted = activeQuestions.count { !selectedOptions[it.id].isNullOrBlank() }
                val correct = activeQuestions.count {
                    val s = selectedOptions[it.id].orEmpty()
                    s.isNotBlank() && it.correctOption.equals(s, true)
                }
                val incorrect = activeQuestions.count {
                    val s = selectedOptions[it.id].orEmpty()
                    s.isNotBlank() && it.correctOption.isNotBlank() && !it.correctOption.equals(s, true)
                }
                val unanswered = activeQuestions.size - attempted
                val marks = (correct * 2.0) - (incorrect * (2.0 / 3.0))
                val accuracy = if (attempted > 0) (correct * 100.0) / attempted else 0.0

                val subjMap = state.subjects.associateBy { it.id }
                val weakSubjects = activeQuestions.groupBy { it.subjectId }.mapNotNull { (sId, qs) ->
                    val sAtt = qs.count { !selectedOptions[it.id].isNullOrBlank() }
                    val sCor = qs.count { val s = selectedOptions[it.id].orEmpty(); s.isNotBlank() && it.correctOption.equals(s, true) }
                    if (sAtt > 0) (subjMap[sId]?.name ?: "અન્ય") to ((sCor * 100) / sAtt) else null
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        DarkCard(elevated = true) {
                            Text(testTitle, style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(6.dp))
                            Text("કુલ: ${activeQuestions.size} • પ્રયાસિત: $attempted • ખાલી: $unanswered")
                            Text("સાચા: $correct • ખોટા: $incorrect", color = ext.emerald)
                            Text("ગુણ: ${"%.2f".format(marks)} • ચોકસાઈ: ${"%.1f".format(accuracy)}%", color = ext.gold, fontWeight = FontWeight.Bold)
                            if (weakSubjects.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text("વિષયવાર પ્રદર્શન: ${weakSubjects.joinToString { "${it.first}: ${it.second}%" }}", style = MaterialTheme.typography.bodySmall, color = ext.cyan)
                            }
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { phase = "SETUP" }, modifier = Modifier.fillMaxWidth()) {
                                Text("નવો ટેસ્ટ આપો")
                            }
                        }
                    }

                    items(activeQuestions, key = { it.id }) { q ->
                        val sel = selectedOptions[q.id].orEmpty()
                        DarkCard {
                            Text(q.questionText, style = MaterialTheme.typography.titleSmall)
                            Text("તમારો જવાબ: ${sel.ifBlank { "-" }} • સાચો: ${q.correctOption.ifBlank { "Unverified" }}", color = ext.gold)
                            if (q.explanation.isNotBlank()) {
                                Text(q.explanation, style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
                            }
                            if (q.additionalNotes.isNotBlank()) {
                                Text("વધારાની નોંધ: ${q.additionalNotes}", style = MaterialTheme.typography.labelSmall, color = ext.gold)
                            }
                        }
                    }
                }
            }
        }
    }
}
