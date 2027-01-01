package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.db.PyqLinkEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.PyqRichMediaCodec
import com.example.data.db.formatPyqCorrectAnswerDisplay
import com.example.data.db.isCorrectPyqOption
import com.example.data.db.isMainsSyllabusId
import com.example.data.db.resolvePyqImageModel
import com.example.data.export.ExportedResultSummary
import com.example.data.export.PyqResultExporter
import com.example.ui.components.CircularProgressRing
import com.example.ui.components.DarkCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.ImageEditorAndPreviewDialog
import com.example.ui.components.PyqEditorDialog
import com.example.ui.components.ScaledMediaSlotImage
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.PyqModuleUiState
import kotlinx.coroutines.delay
import org.json.JSONArray
import java.io.File

private fun formatTimerSeconds(totalSec: Int): String {
    val s = totalSec.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%02d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

@Composable
fun PyqPracticeScreen(
    initialSubjectId: Long,
    initialMicrothemeId: Long,
    initialMicrothemeIdsCsv: String = "",
    /** Topic name when this session was opened from a topic screen's PYQ પ્રેક્ટિસ button. */
    scopeLabel: String = "",
    initialYear: Int,
    initialFilterMode: String,
    initialPracticeTab: String = "MIX",
    initialPaper: String = "",
    initialExamId: Long = -1L,
    state: PyqModuleUiState,
    onBack: () -> Unit,
    onSubmitSession: (
        title: String,
        mode: String,
        subjectId: Long?,
        microthemeId: Long?,
        year: Int?,
        questions: List<PyqQuestionEntity>,
        selectedOptions: Map<Long, String>,
        markedForReview: Set<Long>,
        durationSeconds: Long,
        startedAt: Long,
        negativeMarkingEnabled: Boolean
    ) -> Unit,
    onExportResultPdf: (ExportedResultSummary, (File) -> Unit) -> Unit = { _, _ -> },
    onExportResultImage: (ExportedResultSummary, (File) -> Unit) -> Unit = { _, _ -> },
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
    val hasExplicitPreFilter = initialSubjectId != -1L ||
        initialMicrothemeId != -1L ||
        initialYear != -1 ||
        initialPaper.isNotBlank() ||
        initialExamId != -1L ||
        initialMicrothemeIdsCsv.isNotBlank() ||
        initialFilterMode != "ALL"

    // A topic screen passes all of its microthemes, so the pool is exactly that topic's questions.
    val initialMicrothemeIds = remember(initialMicrothemeIdsCsv) {
        initialMicrothemeIdsCsv.split(',').mapNotNull { it.trim().toLongOrNull() }
    }
    val qMicroMap = remember(state.questionMicrothemeLinks) {
        state.questionMicrothemeLinks.groupBy({ it.questionId }, { it.microthemeId })
    }
    val stageQuestions = remember(state.questions, state.stageFilter) { state.questions.questionsForStage(state.stageFilter) }
    val questionYears = remember(stageQuestions) {
        stageQuestions.map { it.examYear }.filter { it > 0 }.distinct().sortedDescending()
    }
    val availableYears = remember(questionYears, state.customYears) {
        PyqAnalysisLogic.mergedYearOptions(questionYears, state.customYears)
    }
    val subjectQuestionCounts = remember(stageQuestions) {
        stageQuestions.groupBy { it.subjectId }.mapValues { it.value.size }
    }

    val initialMicro = remember(initialMicrothemeId, state.microthemes) {
        state.microthemes.find { it.id == initialMicrothemeId }
    }
    var phase by remember { mutableStateOf(if (hasExplicitPreFilter) "PRACTICE" else "SETUP") }
    var practiceTab by remember(initialPracticeTab, initialMicrothemeId) {
        mutableStateOf(
            when {
                initialMicrothemeId != -1L -> "SUBJECT"
                initialMicrothemeIdsCsv.isNotBlank() -> "SUBJECT"
                initialYear != -1 || initialPaper.isNotBlank() -> "YEAR"
                initialSubjectId != -1L -> "SUBJECT"
                else -> initialPracticeTab
            }
        )
    }
    var selectedExamId by remember(initialExamId) {
        mutableStateOf(if (initialExamId != -1L) initialExamId else null)
    }
    var selectedPaper by remember(initialPaper) { mutableStateOf(initialPaper) }
    var selectedSubjectId by remember(initialSubjectId, initialMicro) {
        mutableLongStateOf(
            if (initialSubjectId != -1L) initialSubjectId
            else initialMicro?.subjectId ?: -1L
        )
    }
    var selectedMicrothemeId by remember(initialMicrothemeId) { mutableLongStateOf(initialMicrothemeId) }
    // Switching stages drops the subject/microtheme selection (they are stage-scoped).
    LaunchedEffect(state.stageFilter) {
        if (selectedSubjectId != -1L && selectedSubjectId !in state.subjects.map { it.id }.toSet()) selectedSubjectId = -1L
        if (selectedMicrothemeId != -1L && selectedMicrothemeId !in state.microthemes.map { it.id }.toSet()) selectedMicrothemeId = -1L
    }
    // When the user opens a stage-scoped practice from the syllabus (mains subject/microtheme),
    // the shared stage filter must follow the prefiltered selection so the practice pool matches.
    val desiredInitialStage = remember(initialSubjectId, initialMicrothemeId, state.allSubjects, state.allMicrothemes) {
        val sub = state.allSubjects.find { it.id == initialSubjectId }
        val micro = state.allMicrothemes.find { it.id == initialMicrothemeId }
        when {
            sub != null -> if (isMainsSyllabusId(sub.id)) PyqStage.MAINS else PyqStage.PRELIMS
            micro != null -> if (isMainsSyllabusId(micro.id)) PyqStage.MAINS else PyqStage.PRELIMS
            else -> null
        }
    }
    LaunchedEffect(desiredInitialStage) {
        if (desiredInitialStage != null && desiredInitialStage != state.stageFilter) onSelectStage(desiredInitialStage)
    }
    var selectedYear by remember(initialYear) { mutableIntStateOf(initialYear) }
    var statusFilter by remember(initialFilterMode) { mutableStateOf(initialFilterMode) }
    var questionCountLimit by remember { mutableIntStateOf(-1) } // -1 = All
    var shuffleQuestions by remember { mutableStateOf(true) }
    var instantCheckEnabled by remember { mutableStateOf(true) }
    // Instant check (MCQ test parity): show the correct answer and/or the explanation on reveal.
    var instantShowCorrect by remember { mutableStateOf(true) }
    var instantShowExplanation by remember { mutableStateOf(true) }
    // Optional test title (MCQ test parity); blank keeps the automatic title.
    var customSessionTitle by remember { mutableStateOf("") }
    var presetMode by remember { mutableStateOf("PRACTICE") } // PRACTICE, SPEED, CUSTOM, UPSC, GPSC
    var totalTimerEnabled by remember { mutableStateOf(false) }
    var totalTestMinutes by remember { mutableIntStateOf(60) }
    var perQuestionTimerEnabled by remember { mutableStateOf(false) }
    var perQuestionSeconds by remember { mutableIntStateOf(60) }
    var autoNextEnabled by remember { mutableStateOf(false) }
    var allowSkip by remember { mutableStateOf(true) }
    var allowPrevious by remember { mutableStateOf(true) }
    var negativeMarkingEnabled by remember { mutableStateOf(true) }
    var allowPause by remember { mutableStateOf(true) }
    var isPaused by remember { mutableStateOf(false) }

    val selectedExamObj = remember(selectedExamId, state.exams) { state.exams.find { it.id == selectedExamId } }

    val scopedQuestionIds = remember(initialMicrothemeIds, selectedMicrothemeId, state.questionMicrothemeLinks) {
        val scopeIds = if (selectedMicrothemeId != -1L) listOf(selectedMicrothemeId) else initialMicrothemeIds
        PyqAnalysisLogic.questionIdsLinkedTo(scopeIds, state.questionMicrothemeLinks)
    }
    // Subject practice follows the syllabus tree (વિષય → ટોપિક → માઇક્રોથીમ → પ્રશ્નો):
    // a question counts for a subject when it carries the subject OR is linked to
    // one of the subject's microthemes, so every topic's questions practice together.
    val microthemeIdsBySubject = remember(state.allMicrothemes) {
        state.allMicrothemes.groupBy({ it.subjectId }, { it.id }).mapValues { it.value.toSet() }
    }
    // The topic scope holds while the session stays inside the subject it came from.
    // An explicit microtheme scope (syllabus tree or setup picker) stays in
    // force even when it currently matches no questions — practice must never
    // silently widen to the whole subject's questions.
    val explicitMicroScope = selectedMicrothemeId != -1L || initialMicrothemeIds.isNotEmpty()
    val topicScopeActive = (scopedQuestionIds.isNotEmpty() || explicitMicroScope) &&
        (initialSubjectId == -1L || selectedSubjectId == initialSubjectId || selectedSubjectId == -1L)

    val candidatePool = remember(
        stageQuestions,
        scopedQuestionIds,
        selectedExamId,
        selectedExamObj,
        selectedPaper,
        practiceTab,
        selectedSubjectId,
        microthemeIdsBySubject,
        selectedMicrothemeId,
        selectedYear,
        statusFilter,
        state.latestAttemptMap,
        qMicroMap
    ) {
        val filtered = stageQuestions.filter { q ->
            val mExam = selectedExamObj == null ||
                q.examId == selectedExamObj.id ||
                q.examName.equals(selectedExamObj.name, ignoreCase = true) ||
                q.examCategory.equals(selectedExamObj.shortCode, ignoreCase = true) ||
                q.examCategory.equals(selectedExamObj.name, ignoreCase = true)
            val mPaper = selectedPaper.isBlank() || paperNameForQuestion(q) == selectedPaper
            val mSubj = when (practiceTab) {
                "SUBJECT" -> selectedSubjectId == -1L || PyqAnalysisLogic.questionBelongsToSubject(
                    q.subjectId,
                    qMicroMap[q.id].orEmpty(),
                    microthemeIdsBySubject[selectedSubjectId].orEmpty(),
                    selectedSubjectId
                )
                else -> initialSubjectId == -1L || PyqAnalysisLogic.questionBelongsToSubject(
                    q.subjectId,
                    qMicroMap[q.id].orEmpty(),
                    microthemeIdsBySubject[initialSubjectId].orEmpty(),
                    initialSubjectId
                )
            }
            val mMicro = when {
                topicScopeActive -> q.id in scopedQuestionIds
                else -> selectedMicrothemeId == -1L || (qMicroMap[q.id]?.contains(selectedMicrothemeId) == true)
            }
            val mYear = when (practiceTab) {
                "YEAR" -> selectedYear == -1 || q.examYear == selectedYear
                else -> initialYear == -1 || q.examYear == initialYear
            }
            val attempt = state.latestAttemptMap[q.id]
            val mMode = when (statusFilter) {
                "UNATTEMPTED" -> attempt == null
                "INCORRECT" -> attempt?.isCorrect == false
                "BOOKMARKED" -> q.isBookmarked
                "NEEDS_REVIEW" -> q.needsReview
                else -> true
            }
            mExam && mPaper && mSubj && mMicro && mYear && mMode
        }
        if (filtered.isNotEmpty() || explicitMicroScope || topicScopeActive || selectedMicrothemeId == -1L) {
            filtered
        } else {
            // Intelligent fallback: if a specific microtheme has no direct matches,
            // fallback to questions of that microtheme's subject so practice never fails!
            val targetMicro = state.microthemes.find { it.id == selectedMicrothemeId }
            val fallbackSubjId = targetMicro?.subjectId ?: (if (selectedSubjectId != -1L) selectedSubjectId else initialSubjectId)
            if (fallbackSubjId != -1L) {
                stageQuestions.filter {
                    PyqAnalysisLogic.questionBelongsToSubject(
                        it.subjectId,
                        qMicroMap[it.id].orEmpty(),
                        microthemeIdsBySubject[fallbackSubjId].orEmpty(),
                        fallbackSubjId
                    )
                }
            } else {
                stageQuestions
            }
        }
    }

    var activeQuestionIds by remember(hasExplicitPreFilter) {
        mutableStateOf(if (hasExplicitPreFilter) candidatePool.map { it.id } else emptyList())
    }

    LaunchedEffect(candidatePool, hasExplicitPreFilter) {
        if (hasExplicitPreFilter && activeQuestionIds.isEmpty() && candidatePool.isNotEmpty()) {
            val ordered = if (shuffleQuestions) candidatePool.shuffled() else candidatePool
            val picked = if (questionCountLimit > 0) ordered.take(questionCountLimit) else ordered
            activeQuestionIds = picked.map { it.id }
        }
    }

    val activeQuestions = remember(activeQuestionIds, stageQuestions) {
        val byId = stageQuestions.associateBy { it.id }
        activeQuestionIds.mapNotNull { byId[it] }
    }

    var currentIndex by remember { mutableIntStateOf(0) }
    val selectedOptions = remember { mutableStateMapOf<Long, String>() }
    var markedForReview by remember { mutableStateOf(setOf<Long>()) }
    var revealedQuestions by remember { mutableStateOf(setOf<Long>()) }
    var showPaletteDialog by remember { mutableStateOf(false) }
    var startedAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var lastDurationSec by remember { mutableLongStateOf(0L) }
    var zoomImagePath by remember { mutableStateOf<String?>(null) }
    var editingPracticeQuestion by remember { mutableStateOf<PyqQuestionEntity?>(null) }
    var totalRemainingSecs by remember { mutableIntStateOf(totalTestMinutes * 60) }
    var questionRemainingSecs by remember { mutableIntStateOf(perQuestionSeconds) }

    val subjectMap = remember(state.subjects) { state.subjects.associateBy { it.id } }

    fun buildSessionTitle(): String {
        customSessionTitle.trim().takeIf { it.isNotBlank() }?.let { return it }
        val targetMicro = state.microthemes.find { it.id == selectedMicrothemeId }
        val examPrefix = selectedExamObj?.let { "${it.shortCode.ifBlank { it.name }} " } ?: ""
        return when {
            targetMicro != null -> "$examPrefix${targetMicro.name} માઇક્રોથીમ પ્રેક્ટિસ"
            scopeLabel.isNotBlank() && practiceTab != "YEAR" -> "$examPrefix$scopeLabel ટોપિક પ્રેક્ટિસ"
            practiceTab == "YEAR" -> if (selectedYear != -1) "${examPrefix.ifBlank { "PYQ " }}$selectedYear ${selectedPaper.ifBlank { "" }} વર્ષવાર પ્રેક્ટિસ" else "${examPrefix}બધા વર્ષ ${selectedPaper.ifBlank { "PYQ" }} પ્રેક્ટિસ"
            practiceTab == "SUBJECT" -> {
                val sName = subjectMap[selectedSubjectId]?.name ?: "બધા વિષયો"
                "$examPrefix$sName વિષયવાર પ્રેક્ટિસ"
            }
            else -> "${examPrefix}બધા મિક્સ PYQ પ્રેક્ટિસ"
        }
    }

    fun submitCurrentPracticeSession() {
        val dur = ((System.currentTimeMillis() - startedAt) / 1000L).coerceAtLeast(1L)
        lastDurationSec = dur
        onSubmitSession(
            buildSessionTitle(),
            "PYQ_PRACTICE",
            selectedSubjectId.takeIf { it != -1L },
            selectedMicrothemeId.takeIf { it != -1L },
            selectedYear.takeIf { it != -1 },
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
        if (phase == "PRACTICE" && totalTimerEnabled && !isPaused && activeQuestions.isNotEmpty()) {
            while (totalRemainingSecs > 0 && phase == "PRACTICE" && !isPaused && totalTimerEnabled) {
                delay(1000L)
                totalRemainingSecs--
            }
            if (totalRemainingSecs <= 0 && phase == "PRACTICE" && totalTimerEnabled && !isPaused) {
                submitCurrentPracticeSession()
            }
        }
    }

    LaunchedEffect(phase, isPaused, perQuestionTimerEnabled, currentIndex, activeQuestions.size) {
        if (phase == "PRACTICE" && perQuestionTimerEnabled && activeQuestions.isNotEmpty()) {
            questionRemainingSecs = perQuestionSeconds
            while (questionRemainingSecs > 0 && phase == "PRACTICE" && !isPaused && perQuestionTimerEnabled) {
                delay(1000L)
                questionRemainingSecs--
            }
            if (questionRemainingSecs <= 0 && phase == "PRACTICE" && perQuestionTimerEnabled && !isPaused) {
                if (currentIndex < activeQuestions.lastIndex) {
                    currentIndex++
                } else {
                    submitCurrentPracticeSession()
                }
            }
        }
    }

    val currentPracticeQ = activeQuestions.getOrNull(currentIndex)
    val currentPracticeChoice = currentPracticeQ?.let { selectedOptions[it.id] }.orEmpty()
    LaunchedEffect(phase, isPaused, autoNextEnabled, currentIndex, currentPracticeChoice) {
        if (phase == "PRACTICE" && autoNextEnabled && !isPaused && currentPracticeChoice.isNotBlank() && currentIndex < activeQuestions.lastIndex) {
            delay(if (instantCheckEnabled) 1200L else 600L)
            if (phase == "PRACTICE" && !isPaused && autoNextEnabled && currentIndex < activeQuestions.lastIndex) {
                currentIndex++
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = when (phase) {
                    "SETUP" -> "PYQ પ્રેક્ટિસ સેટઅપ"
                    "PRACTICE" -> {
                        val base = if (scopeLabel.isNotBlank()) scopeLabel else "PYQ પ્રેક્ટિસ"
                        "$base (${activeQuestions.size})"
                    }
                    else -> "પ્રેક્ટિસ પરિણામ"
                },
                subtitle = when (phase) {
                    "SETUP" -> "વર્ષ મુજબ, વિષય મુજબ અથવા બધા મિક્સ પસંદ કરો"
                    "PRACTICE" -> if (activeQuestions.isNotEmpty()) {
                        val safeIdx = currentIndex.coerceIn(0, activeQuestions.lastIndex)
                        "પ્રશ્ન ${safeIdx + 1} / ${activeQuestions.size}"
                    } else "0 પ્રશ્નો"
                    else -> buildSessionTitle()
                },
                onBack = onBack,
                actions = {
                    if (phase == "PRACTICE") {
                        if (allowPause && activeQuestions.isNotEmpty()) {
                            IconButton(
                                onClick = { isPaused = !isPaused },
                                modifier = Modifier.testTag("practice_pause_resume_btn")
                            ) {
                                Icon(
                                    imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                    contentDescription = if (isPaused) "ફરી શરૂ કરો" else "પાઝ કરો",
                                    tint = if (isPaused) ext.emerald else ext.gold
                                )
                            }
                        }
                        val currentQ = activeQuestions.getOrNull(currentIndex)
                        if (currentQ != null) {
                            IconButton(
                                onClick = { editingPracticeQuestion = currentQ },
                                modifier = Modifier.testTag("practice_edit_pyq_btn")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "પ્રશ્ન/ફોટો સંપાદિત કરો", tint = ext.gold)
                            }
                        }
                        IconButton(onClick = { isPaused = false; phase = "SETUP" }) {
                            Icon(Icons.Default.Tune, contentDescription = "મોડ બદલો", tint = ext.cyan)
                        }
                        if (activeQuestions.isNotEmpty()) {
                            TextButton(onClick = { showPaletteDialog = true }) { Text("પેલેટ") }
                        }
                    }
                }
            )
        }
    ) { padding ->
        when (phase) {
            "SETUP" -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding).testTag("practice_setup_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        DarkCard(elevated = true) {
                            Text("1. પ્રેક્ટિસ / ટેસ્ટ મોડ પસંદ કરો", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            StageFilterSelector(state.stageFilter, onSelectStage, testTagPrefix = "practice_stage")
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterPill(
                                    label = "બધા મિક્સ (${stageQuestions.size})",
                                    selected = practiceTab == "MIX",
                                    onClick = {
                                        practiceTab = "MIX"
                                        selectedSubjectId = -1L
                                        selectedMicrothemeId = -1L
                                        selectedYear = -1
                                    },
                                    modifier = Modifier.testTag("practice_mode_mix")
                                )
                                FilterPill(
                                    label = "વર્ષ મુજબ (Year-wise)",
                                    selected = practiceTab == "YEAR",
                                    onClick = {
                                        practiceTab = "YEAR"
                                        selectedSubjectId = -1L
                                        selectedMicrothemeId = -1L
                                        if (selectedYear == -1 && questionYears.isNotEmpty()) {
                                            selectedYear = questionYears.first()
                                        }
                                    },
                                    modifier = Modifier.testTag("practice_mode_year")
                                )
                                FilterPill(
                                    label = "વિષય મુજબ (Subject-wise)",
                                    selected = practiceTab == "SUBJECT",
                                    onClick = {
                                        practiceTab = "SUBJECT"
                                        selectedYear = -1
                                        if (selectedSubjectId == -1L) {
                                            selectedSubjectId = state.subjects.firstOrNull { (subjectQuestionCounts[it.id] ?: 0) > 0 }?.id ?: -1L
                                        }
                                    },
                                    modifier = Modifier.testTag("practice_mode_subject")
                                )
                            }

                            if (state.exams.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Text("પરીક્ષા ફિલ્ટર:", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterPill("બધી પરીક્ષા (${stageQuestions.size})", selectedExamId == null, { selectedExamId = null })
                                    state.exams.forEach { exam ->
                                        val cnt = stageQuestions.count { q ->
                                            q.examId == exam.id ||
                                                q.examName.equals(exam.name, ignoreCase = true) ||
                                                q.examCategory.equals(exam.shortCode, ignoreCase = true) ||
                                                q.examCategory.equals(exam.name, ignoreCase = true)
                                        }
                                        FilterPill(
                                            label = "${exam.shortCode.ifBlank { exam.name }} ($cnt)",
                                            selected = selectedExamId == exam.id,
                                            onClick = { selectedExamId = exam.id }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (practiceTab == "YEAR") {
                        item {
                            DarkCard {
                                Text("પરીક્ષા વર્ષ પસંદ કરો:", style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(8.dp))
                                if (availableYears.isEmpty()) {
                                    Text("હજુ કોઈ વર્ષવાર PYQ ઉપલબ્ધ નથી.", style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
                                } else {
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilterPill("બધા વર્ષ (${stageQuestions.size})", selectedYear == -1, { selectedYear = -1 })
                                        availableYears.forEach { yr ->
                                            val yrCount = stageQuestions.count { q ->
                                                q.examYear == yr && (selectedExamObj == null ||
                                                    q.examId == selectedExamObj.id ||
                                                    q.examName.equals(selectedExamObj.name, ignoreCase = true) ||
                                                    q.examCategory.equals(selectedExamObj.shortCode, ignoreCase = true))
                                            }
                                            FilterPill("$yr ($yrCount)", selectedYear == yr, { selectedYear = yr })
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (practiceTab == "SUBJECT") {
                        item {
                            DarkCard {
                                Text("વિષય પસંદ કરો:", style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterPill("બધા વિષયો (${stageQuestions.size})", selectedSubjectId == -1L, {
                                        selectedSubjectId = -1L
                                        selectedMicrothemeId = -1L
                                    })
                                    state.subjects.forEach { subj ->
                                        val count = subjectQuestionCounts[subj.id] ?: 0
                                        if (count > 0) {
                                            FilterPill("${subj.name} ($count)", selectedSubjectId == subj.id, {
                                                selectedSubjectId = subj.id
                                                selectedMicrothemeId = -1L
                                            })
                                        }
                                    }
                                }
                                if (selectedSubjectId != -1L) {
                                    val subjMicros = state.microthemes.filter { m ->
                                        m.subjectId == selectedSubjectId &&
                                            state.questionMicrothemeLinks.any { it.microthemeId == m.id }
                                    }
                                    if (subjMicros.isNotEmpty()) {
                                        Spacer(Modifier.height(10.dp))
                                        Text("માઇક્રોથીમ ફિલ્ટર (વૈકલ્પિક):", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                                        Spacer(Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            FilterPill("બધી", selectedMicrothemeId == -1L, { selectedMicrothemeId = -1L })
                                            subjMicros.forEach { m ->
                                                FilterPill(m.name, selectedMicrothemeId == m.id, { selectedMicrothemeId = m.id })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        DarkCard {
                            Text("2. પ્રશ્નોની સ્થિતિ & સંખ્યા", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    "ALL" to "બધા",
                                    "UNATTEMPTED" to "બાકી",
                                    "INCORRECT" to "ખોટા",
                                    "BOOKMARKED" to "બુકમાર્ક"
                                ).forEach { (key, label) ->
                                    FilterPill(label, statusFilter == key, { statusFilter = key })
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("પ્રશ્નોની સંખ્યા (ઉપલબ્ધ: ${candidatePool.size}):", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterPill("બધા (${candidatePool.size})", questionCountLimit == -1, { questionCountLimit = -1 })
                                listOf(5, 10, 20, 50).forEach { limit ->
                                    FilterPill("$limit પ્રશ્નો", questionCountLimit == limit, { questionCountLimit = limit })
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("પ્રશ્નો મિક્સ (Shuffle) કરો", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = shuffleQuestions, onCheckedChange = { shuffleQuestions = it })
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("ત્વરિત જવાબ ચકાસણી (Practice Helper)", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = instantCheckEnabled,
                                    onCheckedChange = { instantCheckEnabled = it; presetMode = "CUSTOM" }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("ત્વરિત સાચો જવાબ બતાવો", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = instantShowCorrect, onCheckedChange = { instantShowCorrect = it })
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("ત્વરિત સમજૂતી બતાવો", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = instantShowExplanation, onCheckedChange = { instantShowExplanation = it })
                            }
                            OutlinedTextField(
                                value = customSessionTitle,
                                onValueChange = { customSessionTitle = it },
                                label = { Text("ટેસ્ટનું શીર્ષક (વૈકલ્પિક)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    item {
                        DarkCard {
                            Text("3. એડવાન્સ્ડ ટેસ્ટ અને ટાઇમર સેટિંગ્સ", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(8.dp))
                            Text("ટેસ્ટ મોડ પ્રીસેટ:", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    "PRACTICE" to "Practice",
                                    "SPEED" to "Speed",
                                    "UPSC" to "UPSC Exam",
                                    "GPSC" to "GPSC Exam",
                                    "CUSTOM" to "Custom"
                                ).forEach { (key, label) ->
                                    FilterPill(
                                        label = label,
                                        selected = presetMode == key,
                                        onClick = {
                                            presetMode = key
                                            when (key) {
                                                "PRACTICE" -> {
                                                    totalTimerEnabled = false
                                                    perQuestionTimerEnabled = false
                                                    autoNextEnabled = false
                                                    instantCheckEnabled = true
                                                    allowSkip = true
                                                    allowPrevious = true
                                                    negativeMarkingEnabled = false
                                                    allowPause = true
                                                }
                                                "SPEED" -> {
                                                    totalTimerEnabled = true; totalTestMinutes = 30
                                                    perQuestionTimerEnabled = true; perQuestionSeconds = 30
                                                    autoNextEnabled = true
                                                    instantCheckEnabled = false
                                                    allowSkip = true
                                                    allowPrevious = false
                                                    negativeMarkingEnabled = true
                                                    allowPause = true
                                                }
                                                "UPSC" -> {
                                                    totalTimerEnabled = true; totalTestMinutes = 120
                                                    perQuestionTimerEnabled = false
                                                    autoNextEnabled = false
                                                    instantCheckEnabled = false
                                                    allowSkip = true
                                                    allowPrevious = true
                                                    negativeMarkingEnabled = true
                                                    allowPause = true
                                                }
                                                "GPSC" -> {
                                                    totalTimerEnabled = true; totalTestMinutes = 90
                                                    perQuestionTimerEnabled = false
                                                    autoNextEnabled = false
                                                    instantCheckEnabled = false
                                                    allowSkip = true
                                                    allowPrevious = true
                                                    negativeMarkingEnabled = true
                                                    allowPause = true
                                                }
                                            }
                                        },
                                        modifier = Modifier.testTag("practice_preset_$key")
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("કુલ ટેસ્ટ ટાઇમર (${totalTestMinutes} મિનિટ)", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = totalTimerEnabled,
                                    onCheckedChange = { totalTimerEnabled = it; presetMode = "CUSTOM" },
                                    modifier = Modifier.testTag("practice_total_timer_switch")
                                )
                            }
                            if (totalTimerEnabled) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(15, 30, 45, 60, 90, 120).forEach { mins ->
                                        FilterPill("${mins}m", totalTestMinutes == mins, { totalTestMinutes = mins; presetMode = "CUSTOM" })
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("પ્રતિ પ્રશ્ન કાઉન્ટડાઉન (${perQuestionSeconds} સેકન્ડ)", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = perQuestionTimerEnabled,
                                    onCheckedChange = { perQuestionTimerEnabled = it; presetMode = "CUSTOM" },
                                    modifier = Modifier.testTag("practice_per_q_timer_switch")
                                )
                            }
                            if (perQuestionTimerEnabled) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(15, 30, 45, 60, 90).forEach { secs ->
                                        FilterPill("${secs}s", perQuestionSeconds == secs, { perQuestionSeconds = secs; presetMode = "CUSTOM" })
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("ઓટો-નેક્સ્ટ પ્રશ્ન (Auto-Next)", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = autoNextEnabled,
                                    onCheckedChange = { autoNextEnabled = it; presetMode = "CUSTOM" },
                                    modifier = Modifier.testTag("practice_auto_next_switch")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("પ્રશ્ન છોડવાની છૂટ (Allow Skip)", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = allowSkip,
                                    onCheckedChange = { allowSkip = it; presetMode = "CUSTOM" },
                                    modifier = Modifier.testTag("practice_allow_skip_switch")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("પાછળ જવાની છૂટ (Allow Previous)", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = allowPrevious,
                                    onCheckedChange = { allowPrevious = it; presetMode = "CUSTOM" },
                                    modifier = Modifier.testTag("practice_allow_prev_switch")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("નેગેટિવ માર્કિંગ (-0.66 / +2.0)", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = negativeMarkingEnabled,
                                    onCheckedChange = { negativeMarkingEnabled = it; presetMode = "CUSTOM" },
                                    modifier = Modifier.testTag("practice_negative_mark_switch")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("પાઝ અને રેઝ્યુમ (Pause & Resume)", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = allowPause,
                                    onCheckedChange = { allowPause = it; presetMode = "CUSTOM" },
                                    modifier = Modifier.testTag("practice_allow_pause_switch")
                                )
                            }
                        }
                    }

                    item {
                        val effectiveCount = if (questionCountLimit <= 0) candidatePool.size else questionCountLimit.coerceAtMost(candidatePool.size)
                        Button(
                            onClick = {
                                val ordered = if (shuffleQuestions) candidatePool.shuffled() else candidatePool
                                val picked = if (questionCountLimit > 0) ordered.take(questionCountLimit) else ordered
                                activeQuestionIds = picked.map { it.id }
                                selectedOptions.clear()
                                markedForReview = emptySet()
                                revealedQuestions = emptySet()
                                currentIndex = 0
                                isPaused = false
                                totalRemainingSecs = totalTestMinutes * 60
                                questionRemainingSecs = perQuestionSeconds
                                startedAt = System.currentTimeMillis()
                                phase = "PRACTICE"
                            },
                            enabled = candidatePool.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth().testTag("start_pyq_practice_btn")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("પ્રેક્ટિસ શરૂ કરો ($effectiveCount પ્રશ્નો)")
                        }
                    }
                }
            }
            "PRACTICE" -> {
                if (activeQuestions.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                        EmptyStateCard(
                            icon = Icons.Default.Quiz,
                            title = "પ્રેક્ટિસ માટે કોઈ પ્રશ્ન મળ્યો નથી",
                            subtitle = if (initialMicrothemeIds.isNotEmpty()) {
                                "આ ટોપિકની માઇક્રોથીમમાં આ પરીક્ષા/સ્ટેજ માટે કોઈ પ્રશ્ન જોડાયેલો નથી. સ્ટેજ કે ફિલ્ટર બદલીને ફરી પ્રયાસ કરો."
                            } else {
                                "પસંદ કરેલ મોડ કે ફિલ્ટર બદલીને ફરી પ્રયાસ કરો."
                            },
                            actionLabel = "મોડ બદલો",
                            onAction = { phase = "SETUP" }
                        )
                    }
                    return@Scaffold
                }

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
                val isRevealed = q.id in revealedQuestions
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
                    // Keep highlights in a block disjoint: drop ranges the new one covers.
                    val filtered = annoHighlights.filterNot { h ->
                        h.block == block && !h.isLegacySentence && start < h.end && h.start < end
                    }
                    persistAnnotation(
                        highlights = filtered + com.example.ui.components.AnnotationHighlight(
                            block = block,
                            start = start,
                            end = end,
                            color = annoHiColor,
                            alpha = annoHiAlpha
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
                val subjName = subjectMap[q.subjectId]?.name ?: ""
                val richMedia = remember(q.id, q.richMediaJson) { PyqRichMediaCodec.parse(q.richMediaJson) }
                val practiceOptions = remember(q.id, q.optionA, q.optionB, q.optionC, q.optionD, q.extraOptionsJson, richMedia) {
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

                Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                    if ((totalTimerEnabled || perQuestionTimerEnabled || isPaused) && activeQuestions.isNotEmpty()) {
                        DarkCard(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            accentBorder = if (isPaused) ext.gold else ext.cyan.copy(alpha = 0.5f)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Default.Timer, contentDescription = null, tint = ext.cyan, modifier = Modifier.size(18.dp))
                                    if (totalTimerEnabled) {
                                        Text(
                                            text = "કુલ: ${formatTimerSeconds(totalRemainingSecs)}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (totalRemainingSecs <= 60) ext.coral else ext.cyan,
                                            modifier = Modifier.testTag("practice_total_timer_text")
                                        )
                                    }
                                    if (perQuestionTimerEnabled) {
                                        Text(
                                            text = "પ્રશ્ન: ${questionRemainingSecs}s",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (questionRemainingSecs <= 10) ext.coral else ext.gold,
                                            modifier = Modifier.testTag("practice_per_q_timer_text")
                                        )
                                    }
                                }
                                if (allowPause) {
                                    TextButton(onClick = { isPaused = !isPaused }) {
                                        Text(if (isPaused) "રેઝ્યુમ કરો" else "પાઝ")
                                    }
                                }
                            }
                        }
                    }

                    if (isPaused) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            DarkCard(elevated = true, accentBorder = ext.gold) {
                                Text("ટેસ્ટ પાઝ કરેલ છે", style = MaterialTheme.typography.titleLarge, color = ext.gold)
                                Spacer(Modifier.height(6.dp))
                                Text("ટાઇમર થોભી ગયો છે. ચાલુ રાખવા માટે નીચેનું બટન દબાવો.", style = MaterialTheme.typography.bodyMedium, color = ext.textMuted)
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = { isPaused = false },
                                    modifier = Modifier.fillMaxWidth().testTag("practice_resume_btn")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("ફરી શરૂ કરો (Resume)")
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                    item {
                        val imgPaths = remember(q.imagePathsJson, richMedia.questionMedia.imagePath) {
                            runCatching {
                                val arr = JSONArray(q.imagePathsJson)
                                (0 until arr.length())
                                    .mapNotNull { arr.optString(it).takeIf { p -> p.isNotBlank() && p != richMedia.questionMedia.imagePath } }
                            }.getOrDefault(emptyList())
                        }
                        DarkCard(elevated = true) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${q.examName} ${if (q.examYear > 0) q.examYear else ""}${if (subjName.isNotBlank()) " • $subjName" else ""} • પૃ. ${q.sourcePageNumber}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.gold,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    com.example.ui.components.VerificationBadge(q.verificationStatus)
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { editingPracticeQuestion = q }
                                            .testTag("practice_card_edit_btn"),
                                        color = ext.lavenderAccent.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, ext.lavenderAccent.copy(alpha = 0.5f)),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = "ફેરફાર / ફોટો", tint = ext.lavenderAccent, modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("સુધારો / ફોટો", style = MaterialTheme.typography.labelSmall, color = ext.lavenderAccent)
                                        }
                                    }
                                    Text(
                                        text = if (isMarked) "★" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.gold
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            val hideQText = richMedia.questionMedia.hasImage && richMedia.questionMedia.replaceText
                            if (!hideQText && q.questionText.isNotBlank()) {
                                com.example.ui.components.AnnotationPenBox(
                                    block = "Q",
                                    strokes = if (isRevealed) annoStrokes.filter { it.block == "Q" } else emptyList(),
                                    tool = if (isRevealed) annoTool else "none",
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
                                            highlights = if (isRevealed) annoHighlights.filter { it.block == "Q" } else emptyList(),
                                            tool = if (isRevealed) annoTool else "none",
                                            activeColor = annoHiColor,
                                            activeAlpha = annoHiAlpha,
                                            onHighlightRange = { st, en -> addAnnotationHighlight("Q", st, en) },
                                            onRemoveHighlight = { removeAnnotationHighlight(it) },
                                            onRemoveHighlights = { list -> removeAnnotationHighlights(list) },
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.weight(1f),
                                            onTapWord = { sentenceIndex, offsetInSentence ->
                                                tts.readFromWord(
                                                    "practice_${q.id}",
                                                    q.questionText,
                                                    sentenceIndex,
                                                    offsetInSentence
                                                )
                                            }
                                        )
                                        com.example.ui.components.CompactSpeakerButton(
                                            contentKey = "practice_${q.id}",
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
                                    contentDescription = "પ્રશ્ન ફોટો (ઝૂમ કરો)",
                                    onImageClick = { zoomImagePath = it }
                                )
                            }
                            if (imgPaths.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    imgPaths.forEach { path ->
                                        val model: Any = resolvePyqImageModel(path)
                                        AsyncImage(
                                            model = model,
                                            contentDescription = "પ્રશ્ન છબી (ઝૂમ કરો)",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(96.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .border(1.dp, ext.cardBorder, RoundedCornerShape(10.dp))
                                                .clickable { zoomImagePath = path }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(practiceOptions) { (key, text) ->
                        val isSelected = chosen == key
                        val isRightOpt = isRevealed && instantShowCorrect && isCorrectPyqOption(q.correctOption, key)
                        val isWrongSelected = isRevealed && isSelected && q.correctOption.isNotBlank() && !isCorrectPyqOption(q.correctOption, key)
                        val optSlot = richMedia.optionSlot(key)
                        val hideOptText = optSlot.hasImage && optSlot.replaceText
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    selectedOptions[q.id] = key
                                    if (instantCheckEnabled) {
                                        revealedQuestions = revealedQuestions + q.id
                                    }
                                }
                                .testTag("practice_option_$key"),
                            shape = RoundedCornerShape(16.dp),
                            color = when {
                                isRightOpt -> ext.emerald.copy(alpha = 0.22f)
                                isWrongSelected -> ext.coral.copy(alpha = 0.22f)
                                isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                else -> ext.cardSurface
                            },
                            border = BorderStroke(
                                1.5.dp,
                                when {
                                    isRightOpt -> ext.emerald
                                    isWrongSelected -> ext.coral
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    else -> ext.cardBorder
                                }
                            )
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
                                        strokes = if (isRevealed) annoStrokes.filter { it.block == "OPT_$key" } else emptyList(),
                                        tool = if (isRevealed) annoTool else "none",
                                        activeColor = annoPenColor,
                                        activeAlpha = annoPenAlpha,
                                        onAddStroke = { persistAnnotation(strokes = annoStrokes + it) },
                                        onRemoveStroke = { removeAnnotationStroke(it) },
                                        onRemoveStrokes = { list -> removeAnnotationStrokes(list) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        com.example.ui.components.AnnotatableText(
                                            block = "OPT_$key",
                                            text = if (!hideOptText && text.isNotBlank()) "($key) $text" else "($key)",
                                            highlights = if (isRevealed) annoHighlights.filter { it.block == "OPT_$key" } else emptyList(),
                                            tool = if (isRevealed) annoTool else "none",
                                            activeColor = annoHiColor,
                                            activeAlpha = annoHiAlpha,
                                            onHighlightRange = { st, en -> addAnnotationHighlight("OPT_$key", st, en) },
                                            onRemoveHighlight = { removeAnnotationHighlight(it) },
                                            onRemoveHighlights = { list -> removeAnnotationHighlights(list) },
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (hideOptText) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                    if (optSlot.hasImage) {
                                        IconButton(
                                            onClick = { zoomImagePath = optSlot.imagePath },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.ZoomIn, contentDescription = "વિકલ્પ $key ફોટો ઝૂમ કરો", tint = ext.cyan, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                if (optSlot.hasImage) {
                                    ScaledMediaSlotImage(
                                        slot = optSlot,
                                        contentDescription = "વિકલ્પ $key ફોટો",
                                        onImageClick = null // Tapping anywhere on option selects it; zoom button above zooms!
                                    )
                                }
                            }
                        }
                    }

                    if (instantCheckEnabled && chosen.isNotBlank()) {
                        item {
                            if (!isRevealed) {
                                OutlinedButton(
                                    onClick = { revealedQuestions = revealedQuestions + q.id },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("જવાબ અને સમજૂતી જુઓ")
                                }
                            } else {
                                val expSlot = richMedia.explanationMedia
                                val hideExpText = expSlot.hasImage && expSlot.replaceText
                                DarkCard(accentBorder = ext.cyan) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "સાચો જવાબ: ${q.correctOption.ifBlank { "Unverified" }.let { if (it.length > 1) formatPyqCorrectAnswerDisplay(it) else it }}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = ext.emerald
                                        )
                                        TextButton(
                                            onClick = { editingPracticeQuestion = q },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("સુધારો / ફોટો", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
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
                                    if (!hideExpText && instantShowExplanation && q.explanation.isNotBlank()) {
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
                                    if (expSlot.hasImage) {
                                        Spacer(Modifier.height(6.dp))
                                        ScaledMediaSlotImage(
                                            slot = expSlot,
                                            contentDescription = "સમજૂતી ફોટો",
                                            onImageClick = { zoomImagePath = it }
                                        )
                                    }
                                    if (q.additionalNotes.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text("વધારાની નોંધ: ${q.additionalNotes}", style = MaterialTheme.typography.labelSmall, color = ext.gold)
                                    }
                                    if (annoPhotos.isNotEmpty()) {
                                        Spacer(Modifier.height(6.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            annoPhotos.forEach { path ->
                                                androidx.compose.foundation.layout.Box {
                                                    AsyncImage(
                                                        model = resolvePyqImageModel(path),
                                                        contentDescription = "નોંધ ફોટો",
                                                        contentScale = ContentScale.Crop,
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
                                }
                            }
                        }
                    }

                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    markedForReview = if (isMarked) markedForReview - q.id else markedForReview + q.id
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isMarked) "અનમાર્ક" else "રિવ્યુ માર્ક")
                            }
                            OutlinedButton(
                                onClick = { selectedOptions.remove(q.id) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("જવાબ સાફ કરો")
                            }
                        }
                    }

                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                    onClick = { submitCurrentPracticeSession() },
                                    enabled = allowSkip || chosen.isNotBlank(),
                                    modifier = Modifier.weight(1f).testTag("submit_practice_btn")
                                ) { Text("સબમિટ કરો") }
                            }
                        }
                        if (!allowSkip && chosen.isBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "આગળ વધવા માટે વિકલ્પ પસંદ કરો (Skip બંધ છે)",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.coral
                            )
                        }
                    }

                    if (currentIndex < activeQuestions.lastIndex) {
                        item {
                            TextButton(
                                onClick = { submitCurrentPracticeSession() },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("પ્રેક્ટિસ અહીં સબમિટ કરો")
                            }
                        }
                    }
                        }
                    }
                }
            }
            "RESULT" -> {
                val summary = remember(activeQuestions, selectedOptions.toMap(), lastDurationSec, state.subjects, negativeMarkingEnabled) {
                    PyqResultExporter.buildSummaryFromPractice(
                        title = buildSessionTitle(),
                        questions = activeQuestions,
                        selectedOptions = selectedOptions.toMap(),
                        durationSeconds = lastDurationSec.coerceAtLeast(1L),
                        subjects = state.subjects,
                        negativeMarkingEnabled = negativeMarkingEnabled
                    )
                }

                var resTool by remember { mutableStateOf("none") }
                var resHiColor by remember { mutableStateOf("#FDD835") }
                var resPenColor by remember { mutableStateOf("#E53935") }
                var resHiAlpha by remember { mutableStateOf(0.55f) }
                var resPenAlpha by remember { mutableStateOf(1f) }

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        DarkCard(elevated = true) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("પ્રેક્ટિસ પરિણામ સારાંશ", style = MaterialTheme.typography.titleLarge)
                                    Text("કુલ: ${summary.totalQuestions} • પ્રયાસિત: ${summary.attempted} • છોડેલ: ${summary.unattempted}", style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
                                    Text("સાચા: ${summary.correct} • ખોટા: ${summary.incorrect}", style = MaterialTheme.typography.titleSmall, color = ext.emerald)
                                    Text("ગુણ: ${"%.2f".format(summary.marksObtained)} / ${summary.maxMarks.toInt()} • ${summary.durationSeconds / 60}m ${summary.durationSeconds % 60}s", style = MaterialTheme.typography.titleSmall, color = ext.gold)
                                }
                                CircularProgressRing(
                                    progress = (summary.accuracyPercent / 100.0).toFloat(),
                                    centerLabel = "${summary.accuracyPercent.toInt()}%",
                                    subLabel = "ચોકસાઈ",
                                    ringColor = ext.emerald
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        onExportResultPdf(summary) { file ->
                                            val intent = PyqResultExporter.buildShareIntent(context, file, "application/pdf", summary.title)
                                            context.startActivity(Intent.createChooser(intent, "PYQ પરિણામ PDF શેર કરો"))
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("export_result_pdf_btn")
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Export PDF", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        onExportResultImage(summary) { file ->
                                            val intent = PyqResultExporter.buildShareIntent(context, file, "image/png", summary.title)
                                            context.startActivity(Intent.createChooser(intent, "PYQ પરિણામ ઇમેજ શેર કરો"))
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("export_result_image_btn")
                                ) {
                                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Export Image", maxLines = 1)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { phase = "SETUP" },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("નવી પ્રેક્ટિસ (વર્ષ / વિષય / મિક્સ) પસંદ કરો")
                            }
                        }
                    }

                    if (summary.subjectBreakdown.isNotEmpty()) {
                        item {
                            DarkCard {
                                Text("વિષયવાર વિશ્લેષણ (Subject-wise)", style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(6.dp))
                                summary.subjectBreakdown.forEach { (subj, corr, tot) ->
                                    val ratio = if (tot > 0) corr.toFloat() / tot else 0f
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(subj, style = MaterialTheme.typography.bodySmall)
                                        Text("$corr / $tot", style = MaterialTheme.typography.labelSmall, color = ext.cyan)
                                    }
                                    LinearProgressIndicator(
                                        progress = { ratio },
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
                                        color = if (ratio < 0.5f) ext.coral else ext.emerald
                                    )
                                    Spacer(Modifier.height(4.dp))
                                }
                            }
                        }
                    }

                    if (summary.weakAreas.isNotEmpty()) {
                        item {
                            DarkCard(accentBorder = ext.coral.copy(alpha = 0.6f)) {
                                Text("નબળા વિષયો (<50% ચોકસાઈ)", style = MaterialTheme.typography.titleSmall, color = ext.coral)
                                Text(summary.weakAreas.joinToString(" • "), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    if (state.practiceSessions.size > 1) {
                        item {
                            DarkCard {
                                Text("પાછલા સેશન સાથે સરખામણી", style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(4.dp))
                                state.practiceSessions.take(4).forEach { sess ->
                                    Text(
                                        "• ${sess.title}: ${sess.correctCount}/${sess.totalQuestions} (${sess.accuracyPercent.toInt()}%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textMuted
                                    )
                                }
                            }
                        }
                    }

                    items(activeQuestions, key = { it.id }) { q ->
                        val sel = selectedOptions[q.id].orEmpty()
                        val isRight = sel.isNotBlank() && isCorrectPyqOption(q.correctOption, sel)
                        val richMedia = remember(q.id, q.richMediaJson) { PyqRichMediaCodec.parse(q.richMediaJson) }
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
                        DarkCard(
                            accentBorder = when {
                                sel.isBlank() -> ext.cardBorder
                                isRight -> ext.emerald
                                else -> ext.coral
                            }
                        ) {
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
                                        text = q.questionText.ifBlank { "[ફોટો પ્રશ્ન]" },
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
                            if (richMedia.questionMedia.hasImage) {
                                Spacer(Modifier.height(6.dp))
                                ScaledMediaSlotImage(
                                    slot = richMedia.questionMedia,
                                    onImageClick = { zoomImagePath = it }
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "તમારો જવાબ: ${sel.ifBlank { "છોડેલ" }} • સાચો જવાબ: ${q.correctOption.ifBlank { "Unverified" }}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isRight) ext.emerald else ext.gold
                            )
                            Spacer(Modifier.height(6.dp))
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
                            if (q.explanation.isNotBlank() && !(richMedia.explanationMedia.hasImage && richMedia.explanationMedia.replaceText)) {
                                Spacer(Modifier.height(4.dp))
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
                            if (richMedia.explanationMedia.hasImage) {
                                Spacer(Modifier.height(6.dp))
                                ScaledMediaSlotImage(
                                    slot = richMedia.explanationMedia,
                                    onImageClick = { zoomImagePath = it }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPaletteDialog) {
        AlertDialog(
            onDismissRequest = { showPaletteDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("પ્રશ્ન પેલેટ (${activeQuestions.size})") },
            text = {
                LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(activeQuestions.indices.chunked(5)) { rowIndices ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowIndices.forEach { idx ->
                                val qId = activeQuestions[idx].id
                                val isSel = !selectedOptions[qId].isNullOrBlank()
                                val isRev = qId in markedForReview
                                Surface(
                                    modifier = Modifier.size(42.dp).clip(CircleShape).clickable {
                                        if (allowPrevious || idx >= currentIndex) {
                                            currentIndex = idx
                                            showPaletteDialog = false
                                        }
                                    },
                                    shape = CircleShape,
                                    color = when {
                                        isRev -> ext.gold
                                        isSel -> ext.emerald
                                        else -> ext.cardSurface
                                    }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("${idx + 1}", color = if (isRev || isSel) Color.Black else MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPaletteDialog = false }) { Text("બંધ કરો") } }
        )
    }

    editingPracticeQuestion?.let { editQ ->
        PyqEditorDialog(
            initial = editQ,
            exams = state.exams,
            subjects = state.subjects,
            microthemes = state.microthemes,
            initialLinkedMicroIds = qMicroMap[editQ.id].orEmpty(),
            known = remember(state.questions) { com.example.ui.components.PyqEditorKnownOptions.from(state.questions) },
            onDismiss = { editingPracticeQuestion = null },
            onSave = onSaveFullPyq
        )
    }

    zoomImagePath?.let { img ->
        ImageEditorAndPreviewDialog(imagePath = img, onDismiss = { zoomImagePath = null })
    }
}

@Composable
fun LinkedPyqsScreen(
    state: PyqModuleUiState,
    onBack: () -> Unit,
    onOpenQuestion: (Long) -> Unit,
    onCreateLink: (Long, Long, String, String) -> Unit,
    onUpdateLink: (PyqLinkEntity) -> Unit,
    onDeleteLink: (PyqLinkEntity) -> Unit
) {
    val ext = LocalUpscColors.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingLink by remember { mutableStateOf<PyqLinkEntity?>(null) }

    val qMap = remember(state.questions) { state.questions.associateBy { it.id } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "લિંક્ડ PYQs (${state.pyqLinks.size})",
                subtitle = "PYQ-to-PYQ & માઇક્રોથીમ સંબંધો",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "નવું જોડાણ બનાવો")
                    }
                }
            )
        }
    ) { padding ->
        if (state.pyqLinks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                EmptyStateCard(
                    icon = Icons.Default.Link,
                    title = "હજુ કોઈ PYQ લિંક બનાવેલ નથી",
                    subtitle = "બે સંબંધિત PYQ પ્રશ્નો વચ્ચે જોડાણ (Concept Repeat / Same Theme) અને નોંધ ઉમેરો.",
                    actionLabel = "+ નવી લિંક બનાવો",
                    onAction = { showCreateDialog = true }
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.pyqLinks, key = { it.id }) { link ->
                    val q1 = qMap[link.sourceQuestionId]
                    val q2 = qMap[link.targetQuestionId]
                    DarkCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(link.relationshipType, style = MaterialTheme.typography.labelLarge, color = ext.cyan)
                            Row {
                                TextButton(onClick = { editingLink = link }) { Text("સંપાદિત") }
                                IconButton(onClick = { onDeleteLink(link) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "કાઢો", tint = ext.coral)
                                }
                            }
                        }
                        q1?.let {
                            Surface(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                shape = RoundedCornerShape(10.dp),
                                color = ext.cardElevated,
                                onClick = { onOpenQuestion(it.id) }
                            ) {
                                Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("1) (${it.examYear}) ${it.questionText.ifBlank { "[ફોટો પ્રશ્ન]" }}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    com.example.ui.components.VerificationBadge(it.verificationStatus)
                                }
                            }
                        }
                        q2?.let {
                            Surface(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                shape = RoundedCornerShape(10.dp),
                                color = ext.cardElevated,
                                onClick = { onOpenQuestion(it.id) }
                            ) {
                                Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("2) (${it.examYear}) ${it.questionText.ifBlank { "[ફોટો પ્રશ્ન]" }}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    com.example.ui.components.VerificationBadge(it.verificationStatus)
                                }
                            }
                        }
                        if (link.note.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text("નોંધ: ${link.note}", style = MaterialTheme.typography.bodySmall, color = ext.gold)
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var sourceId by remember { mutableLongStateOf(state.questions.firstOrNull()?.id ?: -1L) }
        var targetId by remember { mutableLongStateOf(state.questions.getOrNull(1)?.id ?: -1L) }
        var relType by remember { mutableStateOf("Concept Repeat") }
        var note by remember { mutableStateOf("") }
        var linkSearch by remember { mutableStateOf("") }
        val filteredSourceQs = remember(state.questions, linkSearch) {
            val q = linkSearch.trim()
            if (q.isBlank()) state.questions
            else state.questions.filter {
                it.questionText.contains(q, ignoreCase = true) ||
                    it.examYear.toString().contains(q) ||
                    it.topicName.contains(q, ignoreCase = true)
            }
        }
        val filteredTargetQs = remember(filteredSourceQs, sourceId) {
            filteredSourceQs.filter { it.id != sourceId }
        }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("નવી PYQ લિંક બનાવો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = linkSearch,
                        onValueChange = { linkSearch = it },
                        label = { Text("પ્રશ્ન / વર્ષ / ટોપિક શોધો...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Concept Repeat", "Same Microtheme", "Evolution", "Fact Overlap").forEach { r ->
                            FilterPill(r, relType == r, { relType = r })
                        }
                    }
                    Text("પ્રશ્ન 1 પસંદ કરો (${filteredSourceQs.size}):", style = MaterialTheme.typography.labelMedium)
                    LazyColumn(modifier = Modifier.height(100.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(filteredSourceQs, key = { "s_${it.id}" }) { q ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = if (sourceId == q.id) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f) else ext.cardSurface,
                                onClick = { sourceId = q.id }
                            ) {
                                Text("(${q.examYear}) ${q.questionText.ifBlank { "[ફોટો પ્રશ્ન]" }.take(65)}", modifier = Modifier.padding(6.dp), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    Text("પ્રશ્ન 2 પસંદ કરો (${filteredTargetQs.size}):", style = MaterialTheme.typography.labelMedium)
                    LazyColumn(modifier = Modifier.height(100.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(filteredTargetQs, key = { "t_${it.id}" }) { q ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = if (targetId == q.id) ext.cyan.copy(alpha = 0.28f) else ext.cardSurface,
                                onClick = { targetId = q.id }
                            ) {
                                Text("(${q.examYear}) ${q.questionText.ifBlank { "[ફોટો પ્રશ્ન]" }.take(65)}", modifier = Modifier.padding(6.dp), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("જોડાણ નોંધ") })
                }
            },
            confirmButton = {
                Button(
                    enabled = sourceId != -1L && targetId != -1L && sourceId != targetId,
                    onClick = {
                        onCreateLink(sourceId, targetId, relType, note)
                        showCreateDialog = false
                    }
                ) { Text("લિંક કરો") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("રદ કરો") } }
        )
    }

    editingLink?.let { link ->
        var rel by remember(link) { mutableStateOf(link.relationshipType) }
        var note by remember(link) { mutableStateOf(link.note) }
        AlertDialog(
            onDismissRequest = { editingLink = null },
            containerColor = ext.cardElevated,
            title = { Text("લિંક સંપાદિત કરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = rel, onValueChange = { rel = it }, label = { Text("સંબંધનો પ્રકાર") })
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("નોંધ") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateLink(link.copy(relationshipType = rel.trim(), note = note.trim()))
                    editingLink = null
                }) { Text("સાચવો") }
            },
            dismissButton = { TextButton(onClick = { editingLink = null }) { Text("રદ કરો") } }
        )
    }
}
