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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.PyqRichMediaCodec
import com.example.data.db.formatPyqCorrectAnswerDisplay
import com.example.data.db.isCorrectPyqOption
import com.example.data.db.isDeletedPyqQuestion
import com.example.data.db.resolvePyqImageModel
import com.example.ui.components.DarkCard
import com.example.ui.components.FilterPill
import com.example.ui.components.ImageEditorAndPreviewDialog
import com.example.ui.components.PyqEditorDialog
import com.example.ui.components.ScaledMediaSlotImage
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
        startedAt: Long,
        negativeMarkingEnabled: Boolean
    ) -> Unit,
    onSaveFullPyq: (PyqQuestionEntity, List<Long>) -> Unit = { _, _ -> },
    annotations: Map<Long, com.example.data.db.QuestionAnnotationEntity> = emptyMap(),
    onSaveAnnotation: (com.example.data.db.QuestionAnnotationEntity) -> Unit = {},
    onDeleteAnnotation: (Long) -> Unit = {},
    onSelectStage: (String) -> Unit = {}
) {
    val ext = LocalUpscColors.current
    val context = LocalContext.current
    // One reading session for the whole screen: tapping a question starts at the touched word.
    val tts = com.example.ui.components.rememberGlobalTts()
    var phase by remember { mutableStateOf("SETUP") } // SETUP, TEST, RESULT
    var testMode by remember { mutableStateOf("MIX") } // MIX, YEAR, SUBJECT
    var testTitle by remember { mutableStateOf("બધા મિક્સ PYQ ટેસ્ટ") }
    var selectedExamId by remember { mutableStateOf<Long?>(null) }
    var selectedYear by remember { mutableIntStateOf(-1) }
    var selectedSubjectId by remember { mutableLongStateOf(-1L) }
    var selectedMicroId by remember { mutableLongStateOf(-1L) }
    // Switching stages drops the stage-scoped selection (subject/microtheme are not shared).
    LaunchedEffect(state.stageFilter) {
        selectedSubjectId = -1L
        selectedMicroId = -1L
    }
    var questionLimitText by remember { mutableStateOf("10") }
    var shuffleQuestions by remember { mutableStateOf(true) }

    var presetMode by remember { mutableStateOf("UPSC") } // UPSC, GPSC, PRACTICE, SPEED, CUSTOM
    var totalTimerEnabled by remember { mutableStateOf(true) }
    var totalTestMinutes by remember { mutableIntStateOf(60) }
    var perQuestionTimerEnabled by remember { mutableStateOf(false) }
    var perQuestionSeconds by remember { mutableIntStateOf(60) }
    var autoNextEnabled by remember { mutableStateOf(true) }
    var autoNextDelaySecs by remember { mutableIntStateOf(1) }
    var showCorrectAnswer by remember { mutableStateOf(true) }
    var showExplanation by remember { mutableStateOf(true) }
    var autoNextAfterExplanation by remember { mutableStateOf(true) }
    var allowSkip by remember { mutableStateOf(true) }
    var allowPrevious by remember { mutableStateOf(true) }
    var shuffleOptions by remember { mutableStateOf(false) }
    var negativeMarkingEnabled by remember { mutableStateOf(true) }
    var allowPause by remember { mutableStateOf(true) }
    var timerAlertsEnabled by remember { mutableStateOf(true) }
    var isPaused by remember { mutableStateOf(false) }

    var activeQuestionIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    val activeQuestions = remember(activeQuestionIds, state.questions) {
        val byId = state.questions.associateBy { it.id }
        activeQuestionIds.mapNotNull { byId[it] }
    }
    var currentIndex by remember { mutableIntStateOf(0) }
    val selectedOptions = remember { mutableStateMapOf<Long, String>() }
    var markedForReview by remember { mutableStateOf(setOf<Long>()) }
    var startedAt by remember { mutableLongStateOf(0L) }
    var editingQuestion by remember { mutableStateOf<PyqQuestionEntity?>(null) }
    var zoomImagePath by remember { mutableStateOf<String?>(null) }

    val selectedExamObj = remember(selectedExamId, state.exams) { state.exams.find { it.id == selectedExamId } }
    val stageQuestions = remember(state.questions, state.stageFilter) {
        state.questions.questionsForStage(state.stageFilter)
    }
    val questionYears = remember(stageQuestions) {
        stageQuestions.map { it.examYear }.filter { it > 0 }.distinct().sortedDescending()
    }
    val availableYears = remember(questionYears, state.customYears) {
        PyqAnalysisLogic.mergedYearOptions(questionYears, state.customYears)
    }
    val subjectCounts = remember(stageQuestions) {
        stageQuestions.groupBy { it.subjectId }.mapValues { it.value.size }
    }
    val qMicroMap = remember(state.questionMicrothemeLinks) {
        state.questionMicrothemeLinks.groupBy({ it.questionId }, { it.microthemeId })
    }
    val candidatePool = remember(stageQuestions, selectedExamId, selectedExamObj, testMode, selectedYear, selectedSubjectId, selectedMicroId, qMicroMap) {
        stageQuestions.filter { q ->
            val mExam = selectedExamObj == null ||
                q.examId == selectedExamObj.id ||
                q.examName.equals(selectedExamObj.name, ignoreCase = true) ||
                q.examCategory.equals(selectedExamObj.shortCode, ignoreCase = true) ||
                q.examCategory.equals(selectedExamObj.name, ignoreCase = true)
            val mMode = when (testMode) {
                "YEAR" -> selectedYear == -1 || q.examYear == selectedYear
                "SUBJECT" -> (selectedSubjectId == -1L || q.subjectId == selectedSubjectId) &&
                    (selectedMicroId == -1L || (qMicroMap[q.id]?.contains(selectedMicroId) == true))
                else -> true
            }
            mExam && mMode
        }
    }

    var totalRemainingSecs by remember { mutableIntStateOf(totalTestMinutes * 60) }
    var questionRemainingSecs by remember { mutableIntStateOf(perQuestionSeconds) }

    fun submitMcqTest() {
        val dur = ((System.currentTimeMillis() - startedAt) / 1000L).coerceAtLeast(1L)
        onSubmitTest(
            testTitle.ifBlank { "MCQ ટેસ્ટ" },
            selectedSubjectId.takeIf { it != -1L },
            selectedMicroId.takeIf { it != -1L },
            activeQuestions,
            selectedOptions.toMap(),
            markedForReview,
            dur,
            startedAt,
            negativeMarkingEnabled
        )
        isPaused = false
        phase = "RESULT"
    }

    LaunchedEffect(phase, isPaused, totalTimerEnabled, activeQuestions.size) {
        if (phase == "TEST" && totalTimerEnabled && !isPaused && activeQuestions.isNotEmpty()) {
            while (totalRemainingSecs > 0 && phase == "TEST" && !isPaused && totalTimerEnabled) {
                delay(1000L)
                totalRemainingSecs--
            }
            if (totalRemainingSecs <= 0 && phase == "TEST" && totalTimerEnabled && !isPaused) {
                submitMcqTest()
            }
        }
    }

    LaunchedEffect(phase, isPaused, perQuestionTimerEnabled, currentIndex, activeQuestions.size) {
        if (phase == "TEST" && perQuestionTimerEnabled && activeQuestions.isNotEmpty()) {
            questionRemainingSecs = perQuestionSeconds
            while (questionRemainingSecs > 0 && phase == "TEST" && !isPaused && perQuestionTimerEnabled) {
                delay(1000L)
                questionRemainingSecs--
            }
            if (questionRemainingSecs <= 0 && phase == "TEST" && perQuestionTimerEnabled && !isPaused) {
                if (currentIndex < activeQuestions.lastIndex) currentIndex++ else submitMcqTest()
            }
        }
    }

    val currentMcqChoice = activeQuestions.getOrNull(currentIndex)?.let { selectedOptions[it.id] }.orEmpty()
    LaunchedEffect(phase, isPaused, autoNextEnabled, currentIndex, currentMcqChoice) {
        if (phase == "TEST" && autoNextEnabled && !isPaused && currentMcqChoice.isNotBlank() && currentIndex < activeQuestions.lastIndex) {
            delay((autoNextDelaySecs.coerceAtLeast(1) * 1000L))
            if (phase == "TEST" && !isPaused && autoNextEnabled && currentIndex < activeQuestions.lastIndex) {
                currentIndex++
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "MCQ ટેસ્ટ અને આન્સર શીટ",
                subtitle = "${state.practiceSessions.size} પૂર્ણ ટેસ્ટ",
                onBack = onBack,
                actions = {
                    if (phase == "TEST") {
                        if (allowPause) {
                            IconButton(onClick = { isPaused = !isPaused }) {
                                Icon(
                                    if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                    contentDescription = if (isPaused) "ફરી શરૂ કરો" else "પાઝ કરો",
                                    tint = if (isPaused) ext.emerald else ext.gold
                                )
                            }
                        }
                        activeQuestions.getOrNull(currentIndex)?.let { currentQ ->
                            IconButton(onClick = { editingQuestion = currentQ }) {
                                Icon(Icons.Default.Edit, contentDescription = "પ્રશ્ન/ફોટો સંપાદિત કરો", tint = ext.gold)
                            }
                        }
                    }
                }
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
                        StageFilterSelector(state.stageFilter, onSelectStage, testTagPrefix = "mcq_stage")
                    }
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
                                    label = "બધા મિક્સ (${stageQuestions.size})",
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
                                        if (selectedYear == -1 && questionYears.isNotEmpty()) {
                                            selectedYear = questionYears.first()
                                        }
                                        testTitle = if (selectedYear != -1) "${selectedExamObj?.shortCode?.ifBlank { selectedExamObj.name } ?: "PYQ"} $selectedYear વર્ષવાર ટેસ્ટ" else "વર્ષવાર PYQ ટેસ્ટ"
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

                            if (state.exams.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text("પરીક્ષા:", style = MaterialTheme.typography.labelMedium)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterPill("બધી (${stageQuestions.size})", selectedExamId == null, { selectedExamId = null })
                                    state.exams.forEach { ex ->
                                        val label = ex.shortCode.ifBlank { ex.name }
                                        FilterPill(label, selectedExamId == ex.id, {
                                            selectedExamId = ex.id
                                            if (testMode == "YEAR" && selectedYear != -1) {
                                                testTitle = "$label $selectedYear વર્ષવાર ટેસ્ટ"
                                            }
                                        })
                                    }
                                }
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
                                        val c = stageQuestions.count { it.examYear == yr }
                                        FilterPill("$yr ($c)", selectedYear == yr, {
                                            selectedYear = yr
                                            val prefix = selectedExamObj?.shortCode?.ifBlank { selectedExamObj.name } ?: "PYQ"
                                            testTitle = "$prefix $yr વર્ષવાર ટેસ્ટ"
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
                            Spacer(Modifier.height(8.dp))
                            Text("ટેસ્ટ મોડ (Preset Modes):", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("UPSC", "GPSC", "PRACTICE", "SPEED", "CUSTOM").forEach { mode ->
                                    FilterPill(
                                        label = when(mode) {
                                            "UPSC" -> "UPSC Exam"
                                            "GPSC" -> "GPSC Exam"
                                            "PRACTICE" -> "Practice"
                                            "SPEED" -> "Speed"
                                            else -> "Custom"
                                        },
                                        selected = presetMode == mode,
                                        onClick = {
                                            presetMode = mode
                                            when(mode) {
                                                "UPSC" -> {
                                                    totalTimerEnabled = true; totalTestMinutes = 120
                                                    perQuestionTimerEnabled = false
                                                    autoNextEnabled = false
                                                    showCorrectAnswer = true; showExplanation = true
                                                    allowSkip = true; allowPrevious = true
                                                    negativeMarkingEnabled = true
                                                }
                                                "GPSC" -> {
                                                    totalTimerEnabled = true; totalTestMinutes = 90
                                                    perQuestionTimerEnabled = false
                                                    autoNextEnabled = false
                                                    showCorrectAnswer = true; showExplanation = true
                                                    allowSkip = true; allowPrevious = true
                                                    negativeMarkingEnabled = true
                                                }
                                                "PRACTICE" -> {
                                                    totalTimerEnabled = false
                                                    perQuestionTimerEnabled = false
                                                    autoNextEnabled = false
                                                    showCorrectAnswer = true; showExplanation = true
                                                    allowSkip = true; allowPrevious = true
                                                    negativeMarkingEnabled = false
                                                }
                                                "SPEED" -> {
                                                    totalTimerEnabled = true; totalTestMinutes = 30
                                                    perQuestionTimerEnabled = true; perQuestionSeconds = 30
                                                    autoNextEnabled = true; autoNextDelaySecs = 1
                                                    showCorrectAnswer = true; showExplanation = false
                                                    negativeMarkingEnabled = true
                                                }
                                                else -> {}
                                            }
                                        }
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("કુલ ટેસ્ટ સમય (${totalTestMinutes} મિનિટ)", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = totalTimerEnabled, onCheckedChange = { totalTimerEnabled = it })
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("પ્રતિ પ્રશ્ન કાઉન્ટડાઉન (${perQuestionSeconds} સેકન્ડ)", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = perQuestionTimerEnabled, onCheckedChange = { perQuestionTimerEnabled = it })
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("ઓટો-નેક્સ્ટ પ્રશ્ન (${autoNextDelaySecs}s)", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = autoNextEnabled, onCheckedChange = { autoNextEnabled = it })
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("ત્વરિત સાચો જવાબ બતાવો", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = showCorrectAnswer, onCheckedChange = { showCorrectAnswer = it; presetMode = "CUSTOM" })
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("ત્વરિત સમજૂતી બતાવો", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = showExplanation, onCheckedChange = { showExplanation = it; presetMode = "CUSTOM" })
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("પ્રશ્ન છોડવાની છૂટ (Allow Skip)", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = allowSkip, onCheckedChange = { allowSkip = it; presetMode = "CUSTOM" })
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("પાછળ જવાની છૂટ (Allow Previous)", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = allowPrevious, onCheckedChange = { allowPrevious = it; presetMode = "CUSTOM" })
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("નેગેટિવ માર્કિંગ (-0.66 / +2.0)", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = negativeMarkingEnabled, onCheckedChange = { negativeMarkingEnabled = it })
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("ટેસ્ટ પાઝ અને રેઝ્યુમ", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = allowPause, onCheckedChange = { allowPause = it })
                            }
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    val count = (questionLimitText.toIntOrNull() ?: 10).coerceIn(1, candidatePool.size.coerceAtLeast(1))
                                    val ordered = if (shuffleQuestions) candidatePool.shuffled() else candidatePool
                                    activeQuestionIds = ordered.take(count).map { it.id }
                                    selectedOptions.clear()
                                    markedForReview = emptySet()
                                    currentIndex = 0
                                    isPaused = false
                                    totalRemainingSecs = totalTestMinutes * 60
                                    questionRemainingSecs = perQuestionSeconds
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
                // Defensive: never index an empty list (IllegalArgumentException
                // on coerceIn(0, -1) crashed when the bank emptied mid-session).
                val q = activeQuestions.getOrElse(
                    currentIndex.coerceIn(0, activeQuestions.lastIndex.coerceAtLeast(0))
                ) {
                    PyqQuestionEntity(
                        questionText = "", optionA = "", optionB = "",
                        optionC = "", optionD = "", contentHash = ""
                    )
                }
                val chosen = selectedOptions[q.id].orEmpty()
                val isMarked = q.id in markedForReview
                // Annotations active only once the answer + explanation are revealed.
                val annoRevealed = showCorrectAnswer && chosen.isNotBlank()
                val annotation = annotations[q.id]
                val annoHighlights = remember(annotation?.highlightsJson) {
                    com.example.ui.components.QuestionAnnotationCodec.decodeHighlights(annotation?.highlightsJson ?: "[]")
                }
                val annoStrokes = remember(annotation?.strokesJson) {
                    com.example.ui.components.QuestionAnnotationCodec.decodeStrokes(annotation?.strokesJson ?: "[]")
                }
                val annoPhotos = remember(annotation?.photosJson) {
                    com.example.ui.components.QuestionAnnotationCodec.decodePhotos(annotation?.photosJson ?: "[]")
                }
                var annoTool by remember(q.id) { mutableStateOf("none") }
                var annoHiColor by remember { mutableStateOf("#FDD835") }
                var annoPenColor by remember { mutableStateOf("#E53935") }
                var annoHiAlpha by remember { mutableStateOf(0.55f) }
                var annoPenAlpha by remember { mutableStateOf(1f) }
                fun persistAnnotation(
                    highlights: List<com.example.ui.components.AnnotationHighlight> = annoHighlights,
                    strokes: List<com.example.ui.components.AnnotationStroke> = annoStrokes,
                    photos: List<String> = annoPhotos,
                    record: Boolean = true
                ) {
                    if (record && (highlights != annoHighlights || strokes != annoStrokes)) {
                        com.example.ui.components.AnnotationUndo.push(
                            q.id, annotation?.highlightsJson ?: "[]", annotation?.strokesJson ?: "[]"
                        )
                    }
                    val base = annotation ?: com.example.data.db.QuestionAnnotationEntity(questionId = q.id)
                    onSaveAnnotation(
                        base.copy(
                            highlightsJson = com.example.ui.components.QuestionAnnotationCodec.encodeHighlights(highlights),
                            strokesJson = com.example.ui.components.QuestionAnnotationCodec.encodeStrokes(strokes),
                            photosJson = com.example.ui.components.QuestionAnnotationCodec.encodePhotos(photos),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                fun addAnnotationHighlight(block: String, start: Int, end: Int) {
                    val filtered = annoHighlights.filterNot { h ->
                        h.block == block && !h.isLegacySentence && start < h.end && h.start < end
                    }
                    persistAnnotation(
                        highlights = filtered + com.example.ui.components.AnnotationHighlight(
                            block = block, start = start, end = end, color = annoHiColor, alpha = annoHiAlpha
                        )
                    )
                }
                fun removeAnnotationHighlight(h: com.example.ui.components.AnnotationHighlight) {
                    persistAnnotation(highlights = annoHighlights - h)
                }
                fun removeAnnotationStroke(st: com.example.ui.components.AnnotationStroke) {
                    persistAnnotation(strokes = annoStrokes - st)
                }
                fun removeAnnotationStrokes(list: List<com.example.ui.components.AnnotationStroke>) {
                    val drop = list.toSet()
                    persistAnnotation(strokes = annoStrokes.filterNot { it in drop })
                }
                fun removeAnnotationHighlights(list: List<com.example.ui.components.AnnotationHighlight>) {
                    val drop = list.toSet()
                    persistAnnotation(highlights = annoHighlights.filterNot { it in drop })
                }
                fun undoAnno() {
                    val snap = com.example.ui.components.AnnotationUndo.pop(q.id) ?: return
                    persistAnnotation(
                        highlights = com.example.ui.components.QuestionAnnotationCodec.decodeHighlights(snap.first),
                        strokes = com.example.ui.components.QuestionAnnotationCodec.decodeStrokes(snap.second),
                        record = false
                    )
                }
                fun clearAnno() {
                    com.example.ui.components.AnnotationUndo.push(
                        q.id, annotation?.highlightsJson ?: "[]", annotation?.strokesJson ?: "[]"
                    )
                    onDeleteAnnotation(q.id)
                }
                val richMedia = remember(q.id, q.richMediaJson) { PyqRichMediaCodec.parse(q.richMediaJson) }
                val mcqOptions = remember(q.id, q.optionA, q.optionB, q.optionC, q.optionD, q.extraOptionsJson, richMedia) {
                    buildList {
                        if (q.optionA.isNotBlank() || richMedia.optionSlot("A").hasImage) add("A" to q.optionA)
                        if (q.optionB.isNotBlank() || richMedia.optionSlot("B").hasImage) add("B" to q.optionB)
                        if (q.optionC.isNotBlank() || richMedia.optionSlot("C").hasImage) add("C" to q.optionC)
                        if (q.optionD.isNotBlank() || richMedia.optionSlot("D").hasImage) add("D" to q.optionD)
                        val extraTextMap = mutableMapOf<String, String>()
                        runCatching {
                            val arr = JSONArray(q.extraOptionsJson)
                            (0 until arr.length()).forEach { idx ->
                                val obj = arr.optJSONObject(idx)
                                if (obj != null) {
                                    val lbl = obj.optString("label").trim().uppercase()
                                    val txt = obj.optString("text").trim()
                                    if (lbl.isNotBlank() && txt.isNotBlank()) extraTextMap[lbl] = txt
                                } else {
                                    val raw = arr.optString(idx).trim()
                                    if (raw.isNotBlank()) extraTextMap["E"] = raw.removePrefix("E.").trim()
                                }
                            }
                        }
                        val optEText = extraTextMap["E"].orEmpty()
                        if (optEText.isNotBlank() || richMedia.optionSlot("E").hasImage) {
                            add("E" to optEText)
                        }
                        extraTextMap.filterKeys { it !in setOf("A", "B", "C", "D", "E") }.forEach { (lbl, txt) ->
                            add(lbl to txt)
                        }
                    }
                }
                if (isPaused) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        DarkCard(elevated = true, accentBorder = ext.gold) {
                            Text("ટેસ્ટ પાઝ કરેલ છે", style = MaterialTheme.typography.titleLarge, color = ext.gold)
                            Spacer(Modifier.height(6.dp))
                            Text("ટાઇમર થોભી ગયો છે.", style = MaterialTheme.typography.bodyMedium, color = ext.textMuted)
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { isPaused = false }, modifier = Modifier.fillMaxWidth()) {
                                Text("ફરી શરૂ કરો (Resume)")
                            }
                        }
                    }
                    return@Scaffold
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (totalTimerEnabled || perQuestionTimerEnabled) {
                        item {
                            DarkCard(accentBorder = ext.cyan.copy(alpha = 0.5f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Icon(Icons.Default.Timer, contentDescription = null, tint = ext.cyan, modifier = Modifier.size(18.dp))
                                        if (totalTimerEnabled) {
                                            val h = totalRemainingSecs / 3600
                                            val m = (totalRemainingSecs % 3600) / 60
                                            val s = totalRemainingSecs % 60
                                            val fmt = if (h > 0) "%02d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
                                            Text("કુલ: $fmt", style = MaterialTheme.typography.labelLarge, color = if (totalRemainingSecs <= 60) ext.coral else ext.cyan)
                                        }
                                        if (perQuestionTimerEnabled) {
                                            Text("પ્રશ્ન: ${questionRemainingSecs}s", style = MaterialTheme.typography.labelLarge, color = if (questionRemainingSecs <= 10) ext.coral else ext.gold)
                                        }
                                    }
                                    if (allowPause) {
                                        TextButton(onClick = { isPaused = true }) { Text("પાઝ") }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "પ્રશ્ન ${currentIndex + 1} / ${activeQuestions.size} • ${q.examName.ifBlank { q.examCategory }} ${if (q.examYear > 0) q.examYear else ""}",
                                style = MaterialTheme.typography.labelLarge,
                                color = ext.cyan,
                                modifier = Modifier.weight(1f)
                            )
                            com.example.ui.components.VerificationBadge(q.verificationStatus)
                        }
                        Spacer(Modifier.height(4.dp))
                        DarkCard(elevated = true) {
                            val hideQText = richMedia.questionMedia.hasImage && richMedia.questionMedia.replaceText
                            if (!hideQText && q.questionText.isNotBlank()) {
                                com.example.ui.components.AnnotationPenBox(
                                    block = "Q",
                                    strokes = if (annoRevealed) annoStrokes.filter { it.block == "Q" } else emptyList(),
                                    tool = if (annoRevealed) annoTool else "none",
                                    activeColor = annoPenColor,
                                    activeAlpha = annoPenAlpha,
                                    onAddStroke = { persistAnnotation(strokes = annoStrokes + it) },
                                    onRemoveStroke = { removeAnnotationStroke(it) },
                                    onRemoveStrokes = { list -> removeAnnotationStrokes(list) }
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                        com.example.ui.components.AnnotatableText(
                                            block = "Q",
                                            text = q.questionText,
                                            highlights = if (annoRevealed) annoHighlights.filter { it.block == "Q" } else emptyList(),
                                            tool = if (annoRevealed) annoTool else "none",
                                            activeColor = annoHiColor,
                                            activeAlpha = annoHiAlpha,
                                            onHighlightRange = { st, en -> addAnnotationHighlight("Q", st, en) },
                                            onRemoveHighlight = { removeAnnotationHighlight(it) },
                                            onRemoveHighlights = { list -> removeAnnotationHighlights(list) },
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.weight(1f),
                                            onTapWord = { sentenceIndex, offsetInSentence ->
                                                tts.readFromWord(
                                                    "mcq_${q.id}",
                                                    q.questionText,
                                                    sentenceIndex,
                                                    offsetInSentence
                                                )
                                            }
                                        )
                                        com.example.ui.components.CompactSpeakerButton(
                                            contentKey = "mcq_${q.id}",
                                            text = q.questionText,
                                            tts = com.example.ui.components.rememberGlobalTts()
                                        )
                                    }
                                }
                            }
                            if (!hideQText) {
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
                            if (richMedia.questionMedia.hasImage) {
                                if (!hideQText && q.questionText.isNotBlank()) Spacer(Modifier.height(8.dp))
                                ScaledMediaSlotImage(
                                    slot = richMedia.questionMedia,
                                    onImageClick = { zoomImagePath = it }
                                )
                            }
                        }
                    }
                    items(mcqOptions) { (key, opt) ->
                        val sel = chosen == key
                        val optSlot = richMedia.optionSlot(key)
                        val hideOptText = optSlot.hasImage && optSlot.replaceText
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { selectedOptions[q.id] = key },
                            shape = RoundedCornerShape(14.dp),
                            color = if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else ext.cardSurface,
                            border = BorderStroke(1.5.dp, if (sel) MaterialTheme.colorScheme.primary else ext.cardBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    com.example.ui.components.AnnotationPenBox(
                                        block = "OPT_$key",
                                        strokes = if (annoRevealed) annoStrokes.filter { it.block == "OPT_$key" } else emptyList(),
                                        tool = if (annoRevealed) annoTool else "none",
                                        activeColor = annoPenColor,
                                        activeAlpha = annoPenAlpha,
                                        onAddStroke = { persistAnnotation(strokes = annoStrokes + it) },
                                        onRemoveStroke = { removeAnnotationStroke(it) },
                                        onRemoveStrokes = { list -> removeAnnotationStrokes(list) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        com.example.ui.components.AnnotatableText(
                                            block = "OPT_$key",
                                            text = if (!hideOptText && opt.isNotBlank()) "($key) $opt" else "($key)",
                                            highlights = if (annoRevealed) annoHighlights.filter { it.block == "OPT_$key" } else emptyList(),
                                            tool = if (annoRevealed) annoTool else "none",
                                            activeColor = annoHiColor,
                                            activeAlpha = annoHiAlpha,
                                            onHighlightRange = { st, en -> addAnnotationHighlight("OPT_$key", st, en) },
                                            onRemoveHighlight = { removeAnnotationHighlight(it) },
                                            onRemoveHighlights = { list -> removeAnnotationHighlights(list) },
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    }
                                    if (optSlot.hasImage) {
                                        IconButton(
                                            onClick = { zoomImagePath = optSlot.imagePath },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.ZoomIn, contentDescription = "ઝૂમ", tint = ext.cyan, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                if (optSlot.hasImage) {
                                    ScaledMediaSlotImage(slot = optSlot, onImageClick = null)
                                }
                            }
                        }
                    }
                    if (showCorrectAnswer && chosen.isNotBlank()) {
                        item {
                            DarkCard(accentBorder = ext.cyan) {
                                Text(
                                    "સાચો જવાબ: ${if (isDeletedPyqQuestion(q.correctOption, q.explanation)) "વિલોપિત" else q.correctOption.ifBlank { "Unverified" }.let { if (it.length > 1) formatPyqCorrectAnswerDisplay(it) else it }}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCorrectPyqOption(q.correctOption, chosen)) ext.emerald else ext.gold
                                )
                                Spacer(Modifier.height(6.dp))
                                com.example.ui.components.AnnotationToolbar(
                                    tool = annoTool,
                                    onToolChange = { annoTool = it },
                                    highlightColor = annoHiColor,
                                    onHighlightColor = { annoHiColor = it },
                                    highlightAlpha = annoHiAlpha,
                                    onHighlightAlpha = { annoHiAlpha = it },
                                    penColor = annoPenColor,
                                    onPenColor = { annoPenColor = it },
                                    penAlpha = annoPenAlpha,
                                    onPenAlpha = { annoPenAlpha = it },
                                    hasAnnotations = annoHighlights.isNotEmpty() || annoStrokes.isNotEmpty() || annoPhotos.isNotEmpty(),
                                    onAddPhoto = { uri ->
                                        com.example.ui.components.copyAnnotationPhoto(context, uri, q.id)?.let { path ->
                                            persistAnnotation(photos = annoPhotos + path)
                                        }
                                    },
                                    onClear = { clearAnno() },
                                    canUndo = com.example.ui.components.AnnotationUndo.canUndo(q.id),
                                    onUndo = { undoAnno() },
                                    onSave = { persistAnnotation(record = false) }
                                )
                                if (annoPhotos.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        annoPhotos.forEach { path ->
                                            androidx.compose.foundation.layout.Box {
                                                coil.compose.AsyncImage(
                                                    model = resolvePyqImageModel(path),
                                                    contentDescription = "નોંધ ફોટો",
                                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(72.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable { zoomImagePath = path }
                                                )
                                                Text(
                                                    "✕",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ext.coral,
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(2.dp)
                                                        .clickable { persistAnnotation(photos = annoPhotos - path) }
                                                )
                                            }
                                        }
                                    }
                                }
                                if (showExplanation && q.explanation.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    com.example.ui.components.AnnotationPenBox(
                                        block = "EXP",
                                        strokes = annoStrokes.filter { it.block == "EXP" },
                                        tool = annoTool,
                                        activeColor = annoPenColor,
                                        activeAlpha = annoPenAlpha,
                                        onAddStroke = { persistAnnotation(strokes = annoStrokes + it) },
                                        onRemoveStroke = { removeAnnotationStroke(it) },
                                        onRemoveStrokes = { list -> removeAnnotationStrokes(list) }
                                    ) {
                                        com.example.ui.components.AnnotatableText(
                                            block = "EXP",
                                            text = q.explanation,
                                            highlights = annoHighlights.filter { it.block == "EXP" },
                                            tool = annoTool,
                                            activeColor = annoHiColor,
                                            activeAlpha = annoHiAlpha,
                                            onHighlightRange = { st, en -> addAnnotationHighlight("EXP", st, en) },
                                            onRemoveHighlight = { removeAnnotationHighlight(it) },
                                            onRemoveHighlights = { list -> removeAnnotationHighlights(list) },
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                if (showExplanation && richMedia.explanationMedia.hasImage) {
                                    Spacer(Modifier.height(6.dp))
                                    ScaledMediaSlotImage(
                                        slot = richMedia.explanationMedia,
                                        contentDescription = "સમજૂતી ફોટો",
                                        onImageClick = { zoomImagePath = it }
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { markedForReview = if (isMarked) markedForReview - q.id else markedForReview + q.id },
                                modifier = Modifier.weight(1f)
                            ) { Text(if (isMarked) "અનમાર્ક" else "માર્ક ફોર રિવ્યુ") }
                            OutlinedButton(
                                onClick = { if (allowPrevious && currentIndex > 0) currentIndex-- },
                                enabled = allowPrevious && currentIndex > 0,
                                modifier = Modifier.weight(1f)
                            ) { Text("પાછલું") }
                            if (currentIndex < activeQuestions.lastIndex) {
                                Button(
                                    onClick = { currentIndex++ },
                                    enabled = allowSkip || chosen.isNotBlank(),
                                    modifier = Modifier.weight(1f)
                                ) { Text("આગળ") }
                            } else {
                                Button(
                                    onClick = { submitMcqTest() },
                                    enabled = allowSkip || chosen.isNotBlank(),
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
                    s.isNotBlank() && isCorrectPyqOption(it.correctOption, s)
                }
                val incorrect = activeQuestions.count {
                    val s = selectedOptions[it.id].orEmpty()
                    s.isNotBlank() && it.correctOption.isNotBlank() && !isCorrectPyqOption(it.correctOption, s)
                }
                val unanswered = activeQuestions.size - attempted
                val marks = if (negativeMarkingEnabled) (correct * 2.0) - (incorrect * (2.0 / 3.0)) else correct * 2.0
                val accuracy = if (attempted > 0) (correct * 100.0) / attempted else 0.0

                var resTool by remember { mutableStateOf("none") }
                var resHiColor by remember { mutableStateOf("#FDD835") }
                var resPenColor by remember { mutableStateOf("#E53935") }
                var resHiAlpha by remember { mutableStateOf(0.55f) }
                var resPenAlpha by remember { mutableStateOf(1f) }
                val subjMap = state.subjects.associateBy { it.id }
                val weakSubjects = activeQuestions.groupBy { it.subjectId }.mapNotNull { (sId, qs) ->
                    val sAtt = qs.count { !selectedOptions[it.id].isNullOrBlank() }
                    val sCor = qs.count { val s = selectedOptions[it.id].orEmpty(); s.isNotBlank() && isCorrectPyqOption(it.correctOption, s) }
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
                        val ann = annotations[q.id]
                        val aHi = remember(ann?.highlightsJson) {
                            com.example.ui.components.QuestionAnnotationCodec.decodeHighlights(ann?.highlightsJson ?: "[]")
                        }
                        val aSt = remember(ann?.strokesJson) {
                            com.example.ui.components.QuestionAnnotationCodec.decodeStrokes(ann?.strokesJson ?: "[]")
                        }
                        val aPh = remember(ann?.photosJson) {
                            com.example.ui.components.QuestionAnnotationCodec.decodePhotos(ann?.photosJson ?: "[]")
                        }
                        fun persistRes(
                            highlights: List<com.example.ui.components.AnnotationHighlight> = aHi,
                            strokes: List<com.example.ui.components.AnnotationStroke> = aSt,
                            photos: List<String> = aPh,
                            record: Boolean = true
                        ) {
                            if (record && (highlights != aHi || strokes != aSt)) {
                                com.example.ui.components.AnnotationUndo.push(
                                    q.id, ann?.highlightsJson ?: "[]", ann?.strokesJson ?: "[]"
                                )
                            }
                            val base = ann ?: com.example.data.db.QuestionAnnotationEntity(questionId = q.id)
                            onSaveAnnotation(
                                base.copy(
                                    highlightsJson = com.example.ui.components.QuestionAnnotationCodec.encodeHighlights(highlights),
                                    strokesJson = com.example.ui.components.QuestionAnnotationCodec.encodeStrokes(strokes),
                                    photosJson = com.example.ui.components.QuestionAnnotationCodec.encodePhotos(photos),
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                        DarkCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                com.example.ui.components.AnnotationPenBox(
                                    block = "Q",
                                    strokes = aSt.filter { it.block == "Q" },
                                    tool = resTool,
                                    activeColor = resPenColor,
                                    activeAlpha = resPenAlpha,
                                    onAddStroke = { persistRes(strokes = aSt + it) },
                                    onRemoveStroke = { persistRes(strokes = aSt - it) },
                                    onRemoveStrokes = { list -> persistRes(strokes = aSt.filterNot { it in list.toSet() }) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    com.example.ui.components.AnnotatableText(
                                        block = "Q",
                                        text = q.questionText,
                                        highlights = aHi.filter { it.block == "Q" },
                                        tool = resTool,
                                        activeColor = resHiColor,
                                        activeAlpha = resHiAlpha,
                                        onHighlightRange = { st, en ->
                                            val filtered = aHi.filterNot { h ->
                                                h.block == "Q" && !h.isLegacySentence && st < h.end && h.start < en
                                            }
                                            persistRes(
                                                highlights = filtered + com.example.ui.components.AnnotationHighlight(
                                                    "Q", st, en, resHiColor, resHiAlpha
                                                )
                                            )
                                        },
                                        onRemoveHighlight = { persistRes(highlights = aHi - it) },
                                        onRemoveHighlights = { list -> persistRes(highlights = aHi.filterNot { it in list.toSet() }) },
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                com.example.ui.components.VerificationBadge(q.verificationStatus)
                            }
                            Text("તમારો જવાબ: ${sel.ifBlank { "-" }} • સાચો: ${q.correctOption.ifBlank { "Unverified" }}", color = ext.gold)
                            Spacer(Modifier.height(4.dp))
                            fun undoRes() {
                                val snap = com.example.ui.components.AnnotationUndo.pop(q.id) ?: return
                                persistRes(
                                    highlights = com.example.ui.components.QuestionAnnotationCodec.decodeHighlights(snap.first),
                                    strokes = com.example.ui.components.QuestionAnnotationCodec.decodeStrokes(snap.second),
                                    record = false
                                )
                            }
                            fun clearRes() {
                                com.example.ui.components.AnnotationUndo.push(
                                    q.id, ann?.highlightsJson ?: "[]", ann?.strokesJson ?: "[]"
                                )
                                onDeleteAnnotation(q.id)
                            }
                            com.example.ui.components.AnnotationToolbar(
                                tool = resTool,
                                onToolChange = { resTool = it },
                                highlightColor = resHiColor,
                                onHighlightColor = { resHiColor = it },
                                highlightAlpha = resHiAlpha,
                                onHighlightAlpha = { resHiAlpha = it },
                                penColor = resPenColor,
                                onPenColor = { resPenColor = it },
                                penAlpha = resPenAlpha,
                                onPenAlpha = { resPenAlpha = it },
                                hasAnnotations = aHi.isNotEmpty() || aSt.isNotEmpty() || aPh.isNotEmpty(),
                                onAddPhoto = { uri ->
                                    com.example.ui.components.copyAnnotationPhoto(context, uri, q.id)?.let { path ->
                                        persistRes(photos = aPh + path)
                                    }
                                },
                                onClear = { clearRes() },
                                canUndo = com.example.ui.components.AnnotationUndo.canUndo(q.id),
                                onUndo = { undoRes() },
                                onSave = { persistRes(record = false) }
                            )
                            if (q.explanation.isNotBlank()) {
                                com.example.ui.components.AnnotationPenBox(
                                    block = "EXP",
                                    strokes = aSt.filter { it.block == "EXP" },
                                    tool = resTool,
                                    activeColor = resPenColor,
                                    activeAlpha = resPenAlpha,
                                    onAddStroke = { persistRes(strokes = aSt + it) },
                                    onRemoveStroke = { persistRes(strokes = aSt - it) },
                                    onRemoveStrokes = { list -> persistRes(strokes = aSt.filterNot { it in list.toSet() }) }
                                ) {
                                    com.example.ui.components.AnnotatableText(
                                        block = "EXP",
                                        text = q.explanation,
                                        highlights = aHi.filter { it.block == "EXP" },
                                        tool = resTool,
                                        activeColor = resHiColor,
                                        activeAlpha = resHiAlpha,
                                        onHighlightRange = { st, en ->
                                            val filtered = aHi.filterNot { h ->
                                                h.block == "EXP" && !h.isLegacySentence && st < h.end && h.start < en
                                            }
                                            persistRes(
                                                highlights = filtered + com.example.ui.components.AnnotationHighlight(
                                                    "EXP", st, en, resHiColor, resHiAlpha
                                                )
                                            )
                                        },
                                        onRemoveHighlight = { persistRes(highlights = aHi - it) },
                                        onRemoveHighlights = { list -> persistRes(highlights = aHi.filterNot { it in list.toSet() }) },
                                        style = MaterialTheme.typography.bodySmall.copy(color = ext.textMuted)
                                    )
                                }
                            }
                            val resRichMedia = remember(q.id, q.richMediaJson) { PyqRichMediaCodec.parse(q.richMediaJson) }
                            if (resRichMedia.explanationMedia.hasImage) {
                                Spacer(Modifier.height(6.dp))
                                ScaledMediaSlotImage(
                                    slot = resRichMedia.explanationMedia,
                                    contentDescription = "સમજૂતી ફોટો",
                                    onImageClick = { zoomImagePath = it }
                                )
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

    editingQuestion?.let { editQ ->
        PyqEditorDialog(
            initial = editQ,
            exams = state.exams,
            subjects = state.subjects,
            microthemes = state.microthemes,
            initialLinkedMicroIds = state.questionMicrothemeLinks.filter { it.questionId == editQ.id }.map { it.microthemeId },
            known = remember(state.questions) { com.example.ui.components.PyqEditorKnownOptions.from(state.questions) },
            onDismiss = { editingQuestion = null },
            onSave = onSaveFullPyq
        )
    }

    zoomImagePath?.let { path ->
        ImageEditorAndPreviewDialog(imagePath = path, onDismiss = { zoomImagePath = null })
    }
}
