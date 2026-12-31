package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.example.ui.components.DarkCard
import com.example.ui.components.TrickKeywordAccuracyCard
import com.example.data.tricks.TrickKeywordLogic
import com.example.data.tricks.TrickKeywordRegistry
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import com.example.ui.components.FilterPill
import com.example.ui.components.ExamEditorDialog
import com.example.ui.components.ExamDeleteDialog
import com.example.ui.components.SubjectEditorDialog
import com.example.ui.components.SubjectDeleteDialog
import com.example.ui.components.MicrothemeEditorDialog
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.MicrothemeDeleteDialog
import com.example.data.db.ExamEntity
import com.example.data.db.SubjectEntity
import com.example.data.db.MicrothemeEntity
import androidx.compose.material3.Checkbox
import androidx.compose.material3.IconButton
import com.example.data.db.isMainsSyllabusId
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Delete
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.PyqModuleUiState

@Composable
fun PyqMicrothemeAnalysisScreen(
    state: PyqModuleUiState,
    onBack: () -> Unit,
    onOpenPracticeForMicrotheme: (Long) -> Unit,
    onSelectStage: (String) -> Unit = {},
    /** પ્રશ્નોનું સ્થિર/મિક્સ સ્વરૂપ ઓટો-ચકાસીને પ્રશ્નમાં સાચવે. */
    onAutoClassifyNatures: (Boolean) -> Unit = {},
    // --- Catalog management (same actions as the Catalog manager; stage-aware in the VM) ---
    onSaveExam: (ExamEntity) -> Unit = {},
    onDeleteExam: (ExamEntity, Long?) -> Unit = { _, _ -> },
    onSaveSubject: (SubjectEntity) -> Unit = {},
    onDeleteSubject: (SubjectEntity, Long?) -> Unit = { _, _ -> },
    onAddMicrotheme: (Long, String, Int, String) -> Unit = { _, _, _, _ -> },
    onUpdateMicrotheme: (MicrothemeEntity) -> Unit = {},
    onDeleteMicrotheme: (MicrothemeEntity, Long?) -> Unit = { _, _ -> }
) {
    val ext = LocalUpscColors.current
    var selectedTopFilter by remember { mutableStateOf("ALL") } // ALL, TOP10, TOP20, TOP30, TOP80
    var selectedSubjectIds by remember { mutableStateOf(setOf<Long>()) } // empty = all subjects (multi-select)
    var selectedExamIds by remember { mutableStateOf(setOf<Long>()) } // empty = all exams (multi-select)
    var selectedYears by remember { mutableStateOf(setOf<Int>()) } // empty = all years (multi-select)
    var customTopN by remember { mutableStateOf("") } // top-N box; blank = preset chip / ALL
    var compareIds by remember { mutableStateOf(setOf<Long>()) } // pinned for comparison (max 3)
    var showCompareDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // Catalog management + bulk selection (microthemes of the current stage).
    var bulkMode by remember { mutableStateOf(false) }
    var bulkSelectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var showExamEditor by remember { mutableStateOf(false) }
    var editingExam by remember { mutableStateOf<ExamEntity?>(null) }
    var deletingExam by remember { mutableStateOf<ExamEntity?>(null) }
    var showSubjectEditor by remember { mutableStateOf(false) }
    var editingSubject by remember { mutableStateOf<SubjectEntity?>(null) }
    var deletingSubject by remember { mutableStateOf<SubjectEntity?>(null) }
    var showMicroEditor by remember { mutableStateOf(false) }
    var editingMicro by remember { mutableStateOf<MicrothemeEntity?>(null) }
    var deletingMicro by remember { mutableStateOf<MicrothemeEntity?>(null) }

    // Switching stages drops the stage-scoped subject multi-select (ids differ per stage).
    LaunchedEffect(state.stageFilter) { selectedSubjectIds = emptySet() }

    val subjectMap = remember(state.subjects) { state.subjects.associateBy { it.id } }

    // Questions of the selected stage only; the same cards show either.
    val prelimsQuestions = remember(state.questions, state.stageFilter) {
        state.questions.questionsForStage(state.stageFilter)
    }

    // Aggregated stats per microtheme — always the actual linked questions (never
    // the historical PDF metadata), narrowed to the multi-exam selection, so the
    // numbers stay accurate as the user adds their own questions.
    val allStatsList = remember(
        state.microthemes, state.subjects, state.exams, prelimsQuestions,
        state.questionMicrothemeLinks, state.latestAttemptMap, selectedExamIds, selectedYears
    ) {
        PyqAnalysisLogic.buildStats(
            microthemes = state.microthemes,
            subjects = state.subjects,
            exams = state.exams,
            links = state.questionMicrothemeLinks,
            questions = prelimsQuestions,
            attemptMap = state.latestAttemptMap,
            selectedExamIds = selectedExamIds,
            selectedYears = selectedYears
        )
    }

    // Filter by subject(s) if selected (multi-select: empty = all)
    val subjectFilteredList = remember(allStatsList, selectedSubjectIds) {
        if (selectedSubjectIds.isEmpty()) {
            allStatsList
        } else {
            allStatsList.filter { it.microtheme.subjectId in selectedSubjectIds }
        }
    }

    // Filter by search query (supports both Gujarati & English alias)
    val searchFilteredList = remember(subjectFilteredList, searchQuery, subjectMap) {
        if (searchQuery.isBlank()) {
            subjectFilteredList
        } else {
            subjectFilteredList.filter { item ->
                item.microtheme.matchesSearch(searchQuery) ||
                    (subjectMap[item.microtheme.subjectId]?.matchesSearch(searchQuery) == true)
            }
        }
    }

    // Effective Top-N: the box overrides the preset chips; blank box = chip / ALL.
    val chipTopN = when (selectedTopFilter) {
        "TOP10" -> 10
        "TOP20" -> 20
        "TOP30" -> 30
        "TOP80" -> 80
        else -> null
    }
    val effectiveTopN = customTopN.toIntOrNull()?.takeIf { it in 1..1000 } ?: chipTopN
    val displayList = remember(searchFilteredList, effectiveTopN) {
        effectiveTopN?.let { searchFilteredList.take(it) } ?: searchFilteredList
    }

    // Questions in the current exam + year + subject scope (top-N coverage denominator).
    val scopeQuestions = remember(prelimsQuestions, state.exams, selectedExamIds, selectedSubjectIds, selectedYears) {
        PyqAnalysisLogic.scopeQuestions(
            questions = prelimsQuestions,
            exams = state.exams,
            selectedExamIds = selectedExamIds,
            selectedSubjectIds = selectedSubjectIds,
            selectedYears = selectedYears
        )
    }
    // Top-N box summary: distinct questions inside the shown themes vs the scope.
    val (topQCount, scopeTotal, topCoverPct) = remember(displayList, scopeQuestions) {
        PyqAnalysisLogic.topCovered(displayList, scopeQuestions.size)
    }

    // Distributions for the extended analysis charts: exam + year + subject scope,
    // so the charts always match the pills currently selected.
    val chartScopeQuestions = remember(
        prelimsQuestions, state.exams, selectedExamIds, selectedSubjectIds, selectedYears
    ) {
        PyqAnalysisLogic.scopeQuestions(
            questions = prelimsQuestions,
            exams = state.exams,
            selectedExamIds = selectedExamIds,
            selectedSubjectIds = selectedSubjectIds,
            selectedYears = selectedYears
        )
    }
    val chartSubjectById = remember(state.subjects) { state.subjects.associateBy { it.id } }
    val chartSubjectCounts = remember(chartScopeQuestions, chartSubjectById) {
        PyqAnalysisLogic.countsBy(chartScopeQuestions) {
            it.subjectId?.let { id -> chartSubjectById[id]?.name } ?: "અન્ય"
        }
    }
    // Subject × selected-exam/year matrix. Columns:
    //  - several exams + picked years → one column per exam•year combo,
    //  - several exams → one column per exam (most questions first),
    //  - otherwise → one column per year, newest → oldest.
    // Every question lands in exactly one column ("અન્ય" for missing year),
    // so cell sums, row totals and the header count always agree.
    val subjectMatrixColumns = remember(
        chartScopeQuestions, chartSubjectById, selectedExamIds, selectedYears, state.exams
    ) {
        val examById = state.exams.associateBy { it.id }
        val useExamCols = selectedExamIds.size > 1
        val splitByYear = useExamCols && selectedYears.isNotEmpty()
        chartScopeQuestions
            .map { q ->
                val subject = q.subjectId?.let { id -> chartSubjectById[id]?.name } ?: "અન્ય"
                val col = when {
                    splitByYear ->
                        if (q.examYear > 0) "${PyqAnalysisLogic.examLabel(q, examById)} ${q.examYear}" else "અન્ય"
                    useExamCols -> PyqAnalysisLogic.examLabel(q, examById)
                    else -> if (q.examYear > 0) q.examYear.toString() else "અન્ય"
                }
                col to subject
            }
            .groupBy({ it.first }, { it.second })
            .map { (header, subjects) -> header to subjects.groupingBy { it }.eachCount() }
            .sortedWith(
                if (useExamCols) {
                    compareByDescending<Pair<String, Map<String, Int>>> { it.second.values.sum() }
                } else {
                    compareByDescending<Pair<String, Map<String, Int>>> { it.first.toIntOrNull() ?: Int.MIN_VALUE }
                }
            )
    }
    // Subject × year table (PDF-style કોષ્ટક): per-year counts, static/mix split and the
    // leftovers. Derived from the live question list, so moving a question to another
    // subject in the app changes these numbers on the next recomposition.
    // The subject list already follows the stage (the ViewModel gives the Mains catalogue for
    // MAINS), and every id is exact, so Prelims and Mains counts never mix.
    val subjectYearTable = remember(chartScopeQuestions, state.subjects) {
        PyqAnalysisLogic.subjectYearTable(
            questions = chartScopeQuestions,
            subjects = state.subjects
        )
    }
    // પહેલી વાર સ્ક્રીન ખુલે ત્યારે જે પ્રશ્નો હજી અનિશ્ચિત છે એમનું સ્વરૂપ ઓટો-ચકાસી લે.
    LaunchedEffect(Unit) { onAutoClassifyNatures(false) }
    // GPSC પ્રશ્ન-પ્રકાર અને સાચા વિકલ્પ વિશ્લેષણ: the reference PDF's DySO/STI chart,
    // recomputed live from the app's own Prelims questions in the current exam + year +
    // subject selection. Pure computation over the stored questions — change a
    // question's subject, options or solved answer in the app and this table changes
    // on the next recomposition, like the PDF but automatic.
    // Computed off the main thread: it runs a regex per question over the whole Prelims bank,
    // and it re-runs whenever the question list changes. Doing it in composition blocked the
    // UI thread (ANR). The card shows an empty table until the first result arrives.
    val gpscPatternAnalysis by produceState(
        initialValue = PyqAnalysisLogic.GpscPatternAnalysis(
            subjectGroups = emptyList(),
            examBuckets = emptyList(),
            groups = emptyList(),
            scopedCount = 0,
            classifiedCount = 0,
            missingAnswerCount = 0,
            unclassifiedCounts = emptyMap()
        ),
        state.questions, state.subjects, state.exams,
        selectedExamIds, selectedSubjectIds, selectedYears
    ) {
        value = withContext(Dispatchers.Default) {
            val prelimsScope = PyqAnalysisLogic.scopeQuestions(
                questions = state.questions.questionsForStage(PyqStage.PRELIMS),
                exams = state.exams,
                selectedExamIds = selectedExamIds,
                selectedSubjectIds = selectedSubjectIds,
                selectedYears = selectedYears
            )
            PyqAnalysisLogic.gpscQuestionPatternAnalysis(
                questions = prelimsScope,
                subjects = state.subjects,
                exams = state.exams
            )
        }
    }
    // [ટ્રીક] કી-વર્ડ સચોટતા: પ્રશ્નોમાંથી ઓટો ગણાય (ઍડિટ કરો એટલે આંકડા બદલાય).
    val trickContext = LocalContext.current
    remember(trickContext) { TrickKeywordRegistry.ensureLoaded(trickContext) }
    val userTrickKeywords by TrickKeywordRegistry.userKeywords.collectAsState()
    val trickKeywords = remember(userTrickKeywords) { TrickKeywordRegistry.all() }
    // Heavy keyword scan runs off the main thread (one pass) so the screen never ANRs.
    val trickAnalysis by produceState(
        initialValue = TrickKeywordLogic.Analysis(
            emptyList(), TrickKeywordLogic.Summary(0, 0, 0)
        ),
        chartScopeQuestions, trickKeywords
    ) {
        value = withContext(Dispatchers.Default) {
            TrickKeywordLogic.analyze(chartScopeQuestions, trickKeywords)
        }
    }
    val trickStats = trickAnalysis.stats
    val trickSummary = trickAnalysis.summary
    val chartTypeCounts = remember(chartScopeQuestions) {
        PyqAnalysisLogic.countsBy(chartScopeQuestions) { it.questionType.ifBlank { "MCQ" } }
    }
    val chartSourceCounts = remember(chartScopeQuestions) {
        PyqAnalysisLogic.countsBy(chartScopeQuestions) {
            com.example.data.db.paperSourceBucket(it)
        }
    }
    val chartTopThemeRows = remember(subjectFilteredList) {
        subjectFilteredList.take(10).map { it.microtheme.name to it.pyqCount }
    }
    // Full theme ranking for the bar card (it keeps the top 10 and adds a "બીજી થીમ્સ" row).
    val chartThemeRowsAll = remember(subjectFilteredList) {
        subjectFilteredList.map { it.microtheme.name to it.pyqCount }
    }
    val chartThemeQuestionTotal = remember(chartThemeRowsAll) { chartThemeRowsAll.sumOf { it.second } }

    // Syllabus coverage for the subject-filtered scope: themes that actually have
    // at least one question, against the 80% coverage target.
    val (coveredThemes, totalThemes, coveragePct) = remember(subjectFilteredList) {
        PyqAnalysisLogic.coverage(subjectFilteredList)
    }

    // Year-wise distribution for the exam selection (shows how years differ).
    val yearCounts = remember(prelimsQuestions, state.exams, selectedExamIds, selectedYears) {
        PyqAnalysisLogic.yearDistribution(prelimsQuestions, state.exams, selectedExamIds, selectedYears)
    }

    val chartScopedThemeIds = remember(chartScopeQuestions, state.questionMicrothemeLinks) {
        val ids = chartScopeQuestions.mapTo(mutableSetOf()) { it.id }
        state.questionMicrothemeLinks
            .filter { it.questionId in ids }
            .mapTo(mutableSetOf()) { it.microthemeId }
    }
    val attemptAccuracy = remember(state.latestAttemptMap) {
        val attempts = state.latestAttemptMap
        attempts.size to attempts.values.count { it.isCorrect }
    }
    val insightLines = remember(
        chartSubjectCounts, yearCounts, chartSourceCounts, chartTypeCounts,
        chartTopThemeRows, chartScopeQuestions, state.microthemes,
        chartScopedThemeIds, attemptAccuracy
    ) {
        PyqAnalysisLogic.coachingInsights(
            subjectCounts = chartSubjectCounts,
            yearCounts = yearCounts,
            sourceCounts = chartSourceCounts,
            typeCounts = chartTypeCounts,
            topThemeName = chartTopThemeRows.firstOrNull()?.first,
            topThemeCount = chartTopThemeRows.firstOrNull()?.second ?: 0,
            totalQuestions = chartScopeQuestions.size,
            totalMicrothemes = state.microthemes.size,
            coveredThemes = chartScopedThemeIds.size,
            attempted = attemptAccuracy.first,
            correct = attemptAccuracy.second
        )
    }

    val maxPyqs = allStatsList.firstOrNull()?.pyqCount?.coerceAtLeast(1) ?: 1
    val totalPyqsSum = allStatsList.sumOf { it.pyqCount }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "સંપૂર્ણ PYQ માઇક્રો થીમ એનાલિસિસ",
                subtitle = "સૌથી વધુ થી ઓછા પ્રશ્નો • Top Imp Microthemes",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("pyq_microtheme_analysis_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Hero Analytics Summary Card
            run {
            item {
                DarkCard(
                    elevated = true,
                    accentBorder = ext.gold.copy(alpha = 0.6f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.TrendingUp, contentDescription = null, tint = ext.gold, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "પ્રશ્નભારણ રેન્કિંગ (પસંદગી મુજબ)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = ext.gold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "કુલ ${allStatsList.size} માઇક્રો થીમ્સ • ${totalPyqsSum} પ્રશ્નોનું વિશ્લેષણ\nસૌથી વધુ પ્રશ્નો પૂછાયા હોય તેવા વિષયો અગ્રતા મુજબ ગોઠવાયેલા છે.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textMuted
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "સિલેબસ કવરેજ: $coveragePct% ($coveredThemes/$totalThemes થીમ્સ • 80% ટાર્ગેટ)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (coveragePct >= 80) ext.emerald else ext.gold
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = ext.gold.copy(alpha = 0.15f),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Analytics, contentDescription = null, tint = ext.gold, modifier = Modifier.size(24.dp))
                            }
                        }
                    }
                }
            }

            }

            // 1a. Prelims / Mains multi-select: same pill behaviour as exam and year.
            // Mains records are a separate section and never mixed into Prelims stats.
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "સ્ટેજ પસંદગી (પ્રિલિમ્સ / મેઇન્સ):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ext.textMuted
                    )
                    StageFilterSelector(state.stageFilter, onSelectStage, testTagPrefix = "filter_stage")
                }
            }

            // 1a. Overview ("બધું") + catalog add/edit/delete for the current stage.
            item {
                DarkCard(modifier = Modifier.testTag("ranking_overview_card")) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "બધું (${state.stageFilter})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ext.gold
                            )
                            TextButton(
                                onClick = {
                                    selectedExamIds = emptySet()
                                    selectedSubjectIds = emptySet()
                                    selectedYears = emptySet()
                                    selectedTopFilter = "ALL"
                                    customTopN = ""
                                    searchQuery = ""
                                    compareIds = emptySet()
                                    bulkSelectedIds = emptySet()
                                },
                                modifier = Modifier.testTag("ranking_show_all_btn")
                            ) { Text("બધું બતાવો") }
                        }
                        Text(
                            text = "પરીક્ષા ${state.exams.size} • વિષય ${state.subjects.size} • માઇક્રોથીમ ${state.microthemes.size} • પ્રશ્નો ${prelimsQuestions.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textMuted
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { editingExam = null; showExamEditor = true },
                                modifier = Modifier.testTag("ranking_add_exam_btn")
                            ) { Icon(Icons.Default.Add, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("પરીક્ષા") }
                            OutlinedButton(
                                onClick = { editingSubject = null; showSubjectEditor = true },
                                modifier = Modifier.testTag("ranking_add_subject_btn")
                            ) { Icon(Icons.Default.Add, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("વિષય") }
                            OutlinedButton(
                                onClick = { editingMicro = null; showMicroEditor = true },
                                modifier = Modifier.testTag("ranking_add_micro_btn")
                            ) { Icon(Icons.Default.Add, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("માઇક્રોથીમ") }
                        }
                        // Edit/delete the exam or subject that is selected in the filters (exactly one).
                        selectedExamIds.singleOrNull()?.let { id ->
                            state.exams.firstOrNull { it.id == id }?.let { ex ->
                                ManageRowLabel("પરીક્ષા: ${ex.name}")
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { editingExam = ex; showExamEditor = true }, modifier = Modifier.testTag("ranking_edit_exam_btn")) { Icon(Icons.Default.Edit, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("નામ બદલો") }
                                    OutlinedButton(onClick = { deletingExam = ex }, modifier = Modifier.testTag("ranking_delete_exam_btn")) { Icon(Icons.Default.Delete, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("કાઢો") }
                                }
                            }
                        }
                        selectedSubjectIds.singleOrNull()?.let { id ->
                            subjectMap[id]?.let { sub ->
                                ManageRowLabel("વિષય: ${sub.name}")
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { editingSubject = sub; showSubjectEditor = true }, modifier = Modifier.testTag("ranking_edit_subject_btn")) { Icon(Icons.Default.Edit, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("નામ બદલો") }
                                    OutlinedButton(onClick = { deletingSubject = sub }, modifier = Modifier.testTag("ranking_delete_subject_btn")) { Icon(Icons.Default.Delete, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("કાઢો") }
                                }
                            }
                        }
                    }
                }
            }

            // 1b. Exam multi-select: scopes stats, coverage and the year graph to one
            // or several exams at once; empty selection = all exams.
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "પરીક્ષા પસંદગી (એક થી વધુ):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ext.textMuted
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterPill(
                            label = "બધી પરીક્ષા",
                            selected = selectedExamIds.isEmpty(),
                            onClick = { selectedExamIds = emptySet() }
                        )
                        state.exams.forEach { exam ->
                            FilterPill(
                                label = exam.name,
                                selected = exam.id in selectedExamIds,
                                onClick = {
                                    selectedExamIds = if (exam.id in selectedExamIds) {
                                        selectedExamIds - exam.id
                                    } else {
                                        selectedExamIds + exam.id
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // 1b2. Year multi-select: narrows stats, the graph and coverage.
            item {
                val allYears = remember(prelimsQuestions, state.customYears) {
                    PyqAnalysisLogic.mergedYearOptions(
                        prelimsQuestions.mapNotNull { q -> q.examYear.takeIf { it > 0 } },
                        state.customYears
                    )
                }
                if (allYears.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "વર્ષ પસંદગી (એક થી વધુ):",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = ext.textMuted
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterPill(
                                label = "બધા વર્ષો",
                                selected = selectedYears.isEmpty(),
                                onClick = { selectedYears = emptySet() },
                                modifier = Modifier.testTag("filter_year_all")
                            )
                            allYears.forEach { y ->
                                FilterPill(
                                    label = "$y",
                                    selected = y in selectedYears,
                                    onClick = {
                                        selectedYears = if (y in selectedYears) selectedYears - y else selectedYears + y
                                    },
                                    modifier = Modifier.testTag("filter_year_$y")
                                )
                            }
                        }
                    }
                }
            }

            // 1b3. Subject multi-select — sits with the exam/year pills so the whole
            // selection (exam + year + subject) is picked in one place; empty = all.
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "વિષય પસંદગી (એક થી વધુ):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ext.textMuted
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterPill(
                            label = "બધા વિષયો",
                            selected = selectedSubjectIds.isEmpty(),
                            onClick = { selectedSubjectIds = emptySet() },
                            modifier = Modifier.testTag("filter_subject_all")
                        )
                        state.subjects.forEach { subject ->
                            FilterPill(
                                label = subject.name,
                                selected = subject.id in selectedSubjectIds,
                                onClick = {
                                    selectedSubjectIds =
                                        if (subject.id in selectedSubjectIds) selectedSubjectIds - subject.id
                                        else selectedSubjectIds + subject.id
                                },
                                modifier = Modifier.testTag("filter_subject_${subject.id}")
                            )
                        }
                    }
                }
            }

            run {
            // 1c. Extended analysis: charts, graphs and bars for the current selection.
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "વિસ્તૃત વિશ્લેષણ — ચાર્ટ • ગ્રાફ • બાર",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ext.gold
                    )
                    Text(
                        text = "પસંદ કરેલી પરીક્ષા, વર્ષ અને વિષય મુજબનું સંપૂર્ણ વિશ્લેષણ",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted
                    )
                }
            }

            item {
                AnalysisStatGrid(
                    totalQuestions = chartScopeQuestions.size,
                    totalMicrothemes = state.microthemes.size,
                    coveredThemes = chartScopedThemeIds.size,
                    topSubject = chartSubjectCounts.firstOrNull(),
                    peakYear = yearCounts.maxByOrNull { it.second },
                    topType = chartTypeCounts.firstOrNull(),
                    attempted = attemptAccuracy.first,
                    correct = attemptAccuracy.second
                )
            }

            // Year-wise bars: differences across all years for the selection.
            item {
                YearDistributionCard(yearCounts = yearCounts)
            }

            // Year trend line graph: the same yearly load as a readable trend.
            item {
                YearTrendLineCard(yearCounts = yearCounts)
            }

            // Subject-wise bars: every subject of the selection (exams + years
            // filtered) with count + share, each in its own colour.
            item {
                AnalysisBarsCard(
                    title = "વિષય પ્રમાણે પ્રશ્નો",
                    subtitle = "બધા વિષયો — સંખ્યા અને ટકાવારી (દરેક અલગ કલર)",
                    rows = chartSubjectCounts,
                    total = chartScopeQuestions.size,
                    testTag = "chart_subject_bars"
                )
            }

            // Subject × exam/year matrix: every subject against each selected
            // exam (multi-select) or each year of the scope, counts per cell.
            if (subjectMatrixColumns.isNotEmpty() && chartSubjectCounts.isNotEmpty()) {
                item {
                    SubjectMatrixCard(
                        rows = chartSubjectCounts,
                        columns = subjectMatrixColumns,
                        total = chartScopeQuestions.size,
                        testTag = "chart_subject_matrix"
                    )
                }
            }

            // Subject × year કોષ્ટક, exactly under the [વિષય × પરીક્ષા / વર્ષ] card: the
            // PDF-style table of every subject's questions year by year, with the
            // static/mix split and the questions still left over (no subject / no year).
            item {
                SubjectYearTableCard(
                    table = subjectYearTable,
                    onAutoClassify = { onAutoClassifyNatures(true) },
                    testTag = "chart_subject_year_table"
                )
            }

            // GPSC question-pattern ANALYSIS: the DySO/STI reference PDF's table —
            // subject group × exam series × question format × correct option — counted
            // live from the app's own Prelims questions (see gpscPatternAnalysis).
            item {
                GpscQuestionPatternCard(
                    analysis = gpscPatternAnalysis,
                    testTag = "chart_gpsc_question_pattern"
                )
            }

            // [ટ્રીક] કી-વર્ડ સચોટતા કાર્ડ (PDF ના શબ્દો/નિશાનીઓ, પ્રશ્ન-આધારિત આંકડા).
            item {
                TrickKeywordAccuracyCard(
                    stats = trickStats,
                    summary = trickSummary,
                    testTag = "chart_trick_keyword_accuracy"
                )
            }

            // Source-wise bars: which PDFs/books the questions come from.
            item {
                AnalysisBarsCard(
                    title = "સ્રોત પ્રમાણે પ્રશ્નો",
                    // Buckets are the source the question actually shows (written સોર્સ, else the
                    // પેપર label) — never the imported file name, which no question displays.
                    subtitle = "પ્રશ્નમાં દેખાતો સોર્સ / પેપર (ટોપ 6) • સોર્સ ખાલી હોય તે 'અન્ય' માં",
                    rows = chartSourceCounts,
                    total = chartScopeQuestions.size,
                    testTag = "chart_source_bars",
                    limit = 6,
                    remainderLabel = "બીજી PDF/બુક"
                )
            }

            // Top microtheme bars: visual ranking next to the list below.
            item {
                AnalysisBarsCard(
                    title = "ટોપ 10 માઇક્રો થીમ્સ",
                    subtitle = "સૌથી વધુ પ્રશ્નવાળી થીમ્સ — બાર લાંબાઈ = પ્રશ્નો",
                    rows = chartThemeRowsAll,
                    total = chartThemeQuestionTotal,
                    testTag = "chart_top_themes_bars",
                    limit = 10,
                    remainderLabel = "બીજી થીમ્સ"
                )
            }

            item {
                CoachingInsightsCard(lines = insightLines)
            }

            // 2. Top Important Filter Chips (All, Top 10, Top 20, Top 30, Top 80)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "ટોપ મહત્વપૂર્ણ થીમ ફિલ્ટર:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "ALL" to "બધી થીમ્સ (${searchFilteredList.size})",
                            "TOP10" to "Top 10 Imp ⭐",
                            "TOP20" to "Top 20 Imp 🔥",
                            "TOP30" to "Top 30 Imp 🎯",
                            "TOP80" to "Top 80 Imp 📈"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = selectedTopFilter == key,
                                onClick = { selectedTopFilter = key },
                                label = { Text(label, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ext.gold,
                                    selectedLabelColor = Color.Black
                                ),
                                modifier = Modifier.testTag("filter_chip_$key")
                            )
                        }
                    }
                }
            }

            // 2b. Top-N box: write the count of most-important themes to show;
            // summary = distinct questions inside those themes vs the selected scope.
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customTopN,
                        onValueChange = { input -> customTopN = input.filter { it.isDigit() }.take(4) },
                        label = { Text("Top N થીમ") },
                        placeholder = { Text("N") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.width(128.dp).testTag("top_n_input")
                    )
                    Text(
                        text = if (scopeTotal == 0) {
                            "પસંદ કરેલા વ્યાપમાં પ્રશ્નો નથી"
                        } else {
                            "${displayList.size} થીમ્સમાં $topQCount પ્રશ્નો • પસંદ કરેલામાંથી $topCoverPct% કવર"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (scopeTotal == 0) ext.textMuted else if (topCoverPct >= 80) ext.emerald else ext.gold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 4. Search Filter Box
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("માઇક્રો થીમ અથવા વિષય શોધો...") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("microtheme_search_input"),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            }

            // 5. Header count label
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val label = when {
                        effectiveTopN != null && chipTopN == null ->
                            "Top $effectiveTopN મોસ્ટ Important માઇક્રો થીમ્સ"
                        selectedTopFilter == "TOP10" -> "Top 10 મોસ્ટ Important માઇક્રો થીમ્સ"
                        selectedTopFilter == "TOP20" -> "Top 20 મોસ્ટ Important માઇક્રો થીમ્સ"
                        selectedTopFilter == "TOP30" -> "Top 30 મોસ્ટ Important માઇક્રો થીમ્સ"
                        selectedTopFilter == "TOP80" -> "Top 80 મોસ્ટ Important માઇક્રો થીમ્સ"
                        else -> "બધી માઇક્રો થીમ્સ (સૌથી વધુ -> ઓછા PYQ)"
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${displayList.size} થીમ્સ",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = ext.cyan
                    )
                }
            }

            // 5b. Compare bar: pin up to 3 microthemes and view them side by side.
            item {
                val pinned = allStatsList.filter { it.microtheme.id in compareIds }
                if (pinned.isNotEmpty()) {
                    DarkCard {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "સરખામણી માટે ${pinned.size} થીમ પસંદ (વધુમાં 3)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ext.textMuted,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = { showCompareDialog = true },
                                    enabled = pinned.size >= 2,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (pinned.size >= 2) ext.gold else ext.cardBorder,
                                        disabledContainerColor = ext.cardBorder
                                    ),
                                    modifier = Modifier.testTag("compare_open_btn")
                                ) {
                                    Text(
                                        text = "સરખાવો",
                                        color = if (pinned.size >= 2) Color.Black else ext.textMuted,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (pinned.size < 2) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "ઓછામાં ઓછી 2 થીમ પસંદ કરો",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textMuted
                                )
                            }
                        }
                    }
                }
            }

            // 5b. Bulk selection toolbar for microthemes.
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterPill(
                        label = if (bulkMode) "☑ બલ્ક પસંદગી ચાલુ" else "☐ બલ્ક પસંદગી",
                        selected = bulkMode,
                        onClick = {
                            bulkMode = !bulkMode
                            bulkSelectedIds = emptySet()
                        },
                        modifier = Modifier.testTag("ranking_bulk_toggle")
                    )
                    if (bulkMode) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${bulkSelectedIds.size} પસંદ", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                            OutlinedButton(
                                onClick = { displayList.forEach { if (it.microtheme.id !in bulkSelectedIds) bulkSelectedIds = bulkSelectedIds + it.microtheme.id } },
                                modifier = Modifier.testTag("ranking_bulk_select_all")
                            ) { Text("બધું પસંદ") }
                            Button(
                                onClick = { showBulkDeleteConfirm = true },
                                enabled = bulkSelectedIds.isNotEmpty(),
                                modifier = Modifier.testTag("ranking_bulk_delete_btn")
                            ) { Icon(Icons.Default.Delete, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("કાઢો") }
                        }
                    }
                }
            }

            // 6. Microtheme items list
            itemsIndexed(displayList) { index, itemStat ->
                val rank = index + 1
                val isTop10 = rank <= 10
                val isTop20 = rank <= 20
                val isTop30 = rank <= 30

                val rankBadgeColor = when {
                    rank == 1 -> ext.gold
                    rank == 2 -> Color(0xFFC0C0C0) // Silver
                    rank == 3 -> Color(0xFFCD7F32) // Bronze
                    isTop10 -> ext.gold
                    isTop20 -> ext.emerald
                    isTop30 -> ext.cyan
                    else -> ext.textMuted
                }

                DarkCard(
                    accentBorder = when {
                        bulkMode && itemStat.microtheme.id in bulkSelectedIds -> ext.coral.copy(alpha = 0.7f)
                        isTop10 -> ext.gold.copy(alpha = 0.6f)
                        isTop20 -> ext.emerald.copy(alpha = 0.5f)
                        else -> ext.cardBorder
                    },
                    modifier = Modifier.testTag("microtheme_rank_card_$rank"),
                    onClick = if (bulkMode) {
                        {
                            val mid = itemStat.microtheme.id
                            bulkSelectedIds = if (mid in bulkSelectedIds) bulkSelectedIds - mid else bulkSelectedIds + mid
                        }
                    } else null
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (bulkMode) {
                                Checkbox(
                                    checked = itemStat.microtheme.id in bulkSelectedIds,
                                    onCheckedChange = null,
                                    modifier = Modifier.testTag("bulk_check_${itemStat.microtheme.id}")
                                )
                            }
                            // Rank Number Badge
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = rankBadgeColor.copy(alpha = 0.2f),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "#$rank",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = rankBadgeColor
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))

                            // Name & Subject
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = itemStat.microtheme.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.weight(1f)
                                    )
                                    // Badge with PYQ count
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (isTop10) ext.gold.copy(alpha = 0.2f) else ext.cyan.copy(alpha = 0.15f)
                                    ) {
                                        Text(
                                            text = "${itemStat.pyqCount} PYQs",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isTop10) ext.gold else ext.cyan,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = itemStat.subjectName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.textMuted
                                    )
                                    if (itemStat.microtheme.isMastered) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = ext.emerald.copy(alpha = 0.2f)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ext.emerald, modifier = Modifier.size(12.dp))
                                                Spacer(Modifier.width(2.dp))
                                                Text("માસ્ટર્ડ", style = MaterialTheme.typography.labelSmall, color = ext.emerald)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        // Relative Weightage Progress Bar
                        val progress = (itemStat.pyqCount.toFloat() / maxPyqs).coerceIn(0.04f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = when {
                                isTop10 -> ext.gold
                                isTop20 -> ext.emerald
                                else -> ext.cyan
                            },
                            trackColor = ext.cardBorder
                        )

                        Spacer(Modifier.height(10.dp))

                        // Full breakdown: which years/exams/sources/types — comparable across cards.
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (itemStat.yearCounts.isNotEmpty()) {
                                if (selectedExamIds.size > 1) {
                                    // Multi-exam selection: every exam's years (newest → oldest)
                                    // in its own colour so the groups stay distinguishable.
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = "વર્ષો:",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = ext.gold,
                                            modifier = Modifier.width(64.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            itemStat.examYearCounts.forEachIndexed { index, (exam, years) ->
                                                Text(
                                                    text = "$exam: " + years.joinToString(" • ") { "${it.first}(${it.second})" },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = analysisChartPalette[index % analysisChartPalette.size]
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    // Every year of the selection, newest first — nothing hidden.
                                    BreakdownLine(
                                        "વર્ષો",
                                        itemStat.yearCounts
                                            .sortedByDescending { it.first }
                                            .joinToString(" • ") { "${it.first}(${it.second})" },
                                        ""
                                    )
                                }
                            }
                            if (itemStat.examCounts.isNotEmpty()) {
                                BreakdownLine(
                                    "પરીક્ષા",
                                    itemStat.examCounts.take(3).joinToString(" • ") { "${it.first}(${it.second})" },
                                    ""
                                )
                            }
                            if (itemStat.sourceCounts.isNotEmpty()) {
                                BreakdownLine(
                                    "ક્યાંથી",
                                    itemStat.sourceCounts.take(2).joinToString(" • ") { "${it.first}(${it.second})" },
                                    ""
                                )
                            }
                            if (itemStat.typeCounts.isNotEmpty()) {
                                BreakdownLine(
                                    "કેવા",
                                    itemStat.typeCounts.take(4).joinToString(" • ") { "${PyqAnalysisLogic.questionTypeLabel(it.first)}(${it.second})" },
                                    ""
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        if (!bulkMode) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = { editingMicro = itemStat.microtheme; showMicroEditor = true },
                                    modifier = Modifier.size(34.dp).testTag("ranking_edit_micro_${itemStat.microtheme.id}")
                                ) { Icon(Icons.Default.Edit, contentDescription = "નામ બદલો", tint = ext.cyan, modifier = Modifier.size(18.dp)) }
                                IconButton(
                                    onClick = { deletingMicro = itemStat.microtheme },
                                    modifier = Modifier.size(34.dp).testTag("ranking_delete_micro_${itemStat.microtheme.id}")
                                ) { Icon(Icons.Default.Delete, contentDescription = "કાઢો", tint = ext.coral, modifier = Modifier.size(18.dp)) }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterPill(
                                label = if (itemStat.microtheme.id in compareIds) "✓ સરખાવો (${compareIds.size})"
                                else "⇄ સરખાવો",
                                selected = itemStat.microtheme.id in compareIds,
                                onClick = {
                                    compareIds = when {
                                        itemStat.microtheme.id in compareIds -> compareIds - itemStat.microtheme.id
                                        compareIds.size < 3 -> compareIds + itemStat.microtheme.id
                                        else -> compareIds
                                    }
                                },
                                modifier = Modifier.testTag("compare_pill_${itemStat.microtheme.id}")
                            )
                            Text(
                                text = "મહત્તમ 3 સાથે સરખાવો",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        // Practice Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (itemStat.attemptedCount > 0) {
                                Text(
                                    text = "તમારો સ્કોર: ${itemStat.correctCount}/${itemStat.attemptedCount} સાચા",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (itemStat.correctCount == itemStat.attemptedCount) ext.emerald else ext.cyan
                                )
                            } else {
                                Text(
                                    text = "હજુ પ્રયાસ કર્યો નથી",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.textMuted
                                )
                            }

                            Button(
                                onClick = { onOpenPracticeForMicrotheme(itemStat.microtheme.id) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isTop10) ext.gold else MaterialTheme.colorScheme.primary
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("practice_microtheme_btn_${itemStat.microtheme.id}")
                            ) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = if (isTop10) Color.Black else Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "પ્રેક્ટિસ કરો",
                                    color = if (isTop10) Color.Black else Color.White,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }

    // --- Catalog management dialogs (same as the Catalog manager) ---
    if (showExamEditor) {
        ExamEditorDialog(initial = editingExam, onDismiss = { showExamEditor = false }, onSave = onSaveExam)
    }
    deletingExam?.let { ex ->
        ExamDeleteDialog(
            exam = ex,
            otherExams = state.exams.filter { it.id != ex.id },
            onDismiss = { deletingExam = null },
            onConfirmDelete = { moveTo -> onDeleteExam(ex, moveTo); selectedExamIds = emptySet() }
        )
    }
    if (showSubjectEditor) {
        SubjectEditorDialog(
            initial = editingSubject,
            exams = state.exams,
            defaultExamId = selectedExamIds.singleOrNull(),
            onDismiss = { showSubjectEditor = false },
            onSave = onSaveSubject
        )
    }
    deletingSubject?.let { sub ->
        SubjectDeleteDialog(
            subject = sub,
            otherSubjects = state.subjects.filter { it.id != sub.id },
            onDismiss = { deletingSubject = null },
            onConfirmDelete = { moveTo -> onDeleteSubject(sub, moveTo); selectedSubjectIds = emptySet() }
        )
    }
    if (showMicroEditor) {
        MicrothemeEditorDialog(
            initial = editingMicro,
            subjects = state.subjects,
            defaultSubjectId = selectedSubjectIds.singleOrNull() ?: state.subjects.firstOrNull()?.id ?: 1L,
            onDismiss = { showMicroEditor = false },
            onSave = { sId, name, hist, notes, existing ->
                if (existing == null) {
                    onAddMicrotheme(sId, name, hist, notes)
                } else {
                    onUpdateMicrotheme(existing.copy(subjectId = sId, name = name, historicalQuestionCount = hist, notes = notes))
                }
            }
        )
    }
    deletingMicro?.let { m ->
        MicrothemeDeleteDialog(
            microtheme = m,
            otherMicrothemes = state.allMicrothemes.filter { it.id != m.id && isMainsSyllabusId(it.subjectId) == isMainsSyllabusId(m.subjectId) },
            subjects = state.allSubjects.filter { isMainsSyllabusId(it.id) == isMainsSyllabusId(m.subjectId) },
            onDismiss = { deletingMicro = null },
            onConfirmDelete = { moveLinksTo -> onDeleteMicrotheme(m, moveLinksTo); deletingMicro = null }
        )
    }
    if (showBulkDeleteConfirm) {
        ConfirmDeleteDialog(
            title = "${bulkSelectedIds.size} માઇક્રોથીમ કાઢવી?",
            message = "પસંદ કરેલી માઇક્રોથીમ અને તેની સાથે જોડાયેલ લિંક દૂર થશે. પ્રશ્નો પોતે કાઢાશે નહીં.",
            onDismiss = { showBulkDeleteConfirm = false },
            onConfirm = {
                state.microthemes.filter { it.id in bulkSelectedIds }.forEach { onDeleteMicrotheme(it, null) }
                bulkSelectedIds = emptySet()
                showBulkDeleteConfirm = false
            }
        )
    }

    if (showCompareDialog) {
        val pinned = allStatsList.filter { it.microtheme.id in compareIds }
        AlertDialog(
            onDismissRequest = { showCompareDialog = false },
            containerColor = ext.cardElevated,
            title = {
                Text(
                    text = "માઇક્રોથીમ સરખામણી",
                    fontWeight = FontWeight.Bold,
                    color = ext.gold
                )
            },
            text = {
                val rows: List<Pair<String, (MicrothemePyqStat) -> String>> = listOf(
                    "પ્રશ્નો" to { s -> "${s.pyqCount}" },
                    "વિષય" to { s -> s.subjectName },
                    "વર્ષો" to { s ->
                        s.yearCounts.sortedByDescending { it.first }.joinToString(" • ") { "${it.first}(${it.second})" }
                            .ifBlank { "—" }
                    },
                    "પરીક્ષા" to { s ->
                        s.examCounts.joinToString(" • ") { "${it.first}(${it.second})" }.ifBlank { "—" }
                    },
                    "ક્યાંથી" to { s ->
                        s.sourceCounts.take(2).joinToString(" • ") { "${it.first}(${it.second})" }
                            .ifBlank { "—" }
                    },
                    "કેવા" to { s ->
                        s.typeCounts.joinToString(" • ") { "${PyqAnalysisLogic.questionTypeLabel(it.first)}(${it.second})" }
                            .ifBlank { "—" }
                    },
                    "પ્રયાસ" to { s ->
                        if (s.attemptedCount == 0) "—" else "${s.correctCount}/${s.attemptedCount} સાચા"
                    }
                )
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Column {
                        Spacer(Modifier.height(30.dp))
                        rows.forEach { (label, _) ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ext.gold,
                                modifier = Modifier.width(68.dp).padding(vertical = 6.dp)
                            )
                        }
                    }
                    pinned.forEach { stat ->
                        Column(modifier = Modifier.padding(start = 8.dp)) {
                            Text(
                                text = stat.microtheme.name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.width(132.dp).height(30.dp)
                            )
                            rows.forEach { (_, format) ->
                                Text(
                                    text = format(stat),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.width(132.dp).padding(vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showCompareDialog = false }) { Text("બંધ કરો") }
            },
            dismissButton = {
                TextButton(onClick = {
                    compareIds = emptySet()
                    showCompareDialog = false
                }) { Text("પસંદગી રદ") }
            }
        )
    }
}


/**
 * Year-wise question distribution so the differences across years are visible at
 * a glance. Bars scale to the busiest year of the current exam selection; count
 * labels appear when there is room, and year labels thin out on long ranges.
 */
@Composable
private fun YearDistributionCard(yearCounts: List<Pair<Int, Int>>) {
    val ext = LocalUpscColors.current
    val textMeasurer = rememberTextMeasurer()
    val total = yearCounts.sumOf { it.second }
    val maxYear = yearCounts.maxByOrNull { it.second }
    val avg = if (yearCounts.isEmpty()) 0 else (total + yearCounts.size / 2) / yearCounts.size

    DarkCard(elevated = true) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.TrendingUp,
                        contentDescription = null,
                        tint = ext.gold,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "વર્ષ મુજબ પ્રશ્નો — તફાવતો",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ext.gold
                    )
                }
                Text(
                    text = "$total પ્રશ્નો • ${yearCounts.size} વર્ષો",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = ext.cyan
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (yearCounts.isEmpty()) {
                    "વર્ષ મુજબનો ડેટા નથી — પ્રશ્નોમાં exam year ઉમેરો."
                } else {
                    "સરેરાશ $avg/વર્ષ • વધુમાં-વધુ ${maxYear?.second ?: 0} પ્રશ્નો (${maxYear?.first ?: 0})"
                },
                style = MaterialTheme.typography.bodySmall,
                color = ext.textMuted
            )
            if (yearCounts.isNotEmpty()) {
                val countColor = MaterialTheme.colorScheme.onBackground
                Spacer(Modifier.height(10.dp))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(182.dp)
                ) {
                    val n = yearCounts.size
                    val labelStep = maxOf(1, (n + 11) / 12)
                    val baseY = size.height - 18f
                    val slot = size.width / n
                    val barW = (slot * 0.62f).coerceAtLeast(4f)
                    val maxCount = yearCounts.maxOf { it.second }.coerceAtLeast(1)
                    val labelStyle = TextStyle(color = ext.textMuted, fontSize = 9.sp)
                    val countStyle = TextStyle(
                        color = countColor,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    )
                    // દરેક સ્તંભ પર એની સાચી સંખ્યા: પૂરતી જગ્યા હોય તો આડી, નહીં તો ઊભી લખાય
                    // (19 વર્ષ જેવા લાંબા ગાળામાં 460 જેવા આંકડા પણ બધા દેખાય).
                    val countLabels = yearCounts.map { (_, count) ->
                        val measured = textMeasurer.measure(
                            AnnotatedString(count.toString()),
                            style = countStyle
                        )
                        val rotate = measured.size.width > slot - 1f
                        val headroom = if (rotate) measured.size.width.toFloat() else measured.size.height.toFloat()
                        Triple(measured, rotate, headroom)
                    }
                    val topPad = countLabels.maxOf { it.third } + 8f
                    val barSpace = (baseY - topPad).coerceAtLeast(24f)

                    drawLine(
                        color = ext.textMuted.copy(alpha = 0.5f),
                        start = Offset(0f, baseY),
                        end = Offset(size.width, baseY),
                        strokeWidth = 2f
                    )
                    yearCounts.forEachIndexed { i, (year, count) ->
                        val barH = (count.toFloat() / maxCount) * barSpace
                        val left = i * slot + (slot - barW) / 2f
                        val barColor = if (count == maxCount) ext.cyan else ext.gold
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, baseY - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barW / 3f, barW / 3f)
                        )
                        val (label, rotate, _) = countLabels[i]
                        if (rotate) {
                            val pivot = Offset(left + barW / 2f, baseY - barH - 3f)
                            withTransform({ rotate(degrees = -90f, pivot = pivot) }) {
                                drawText(
                                    label,
                                    topLeft = Offset(pivot.x - label.size.width / 2f, pivot.y - label.size.height)
                                )
                            }
                        } else {
                            drawText(
                                label,
                                topLeft = Offset(
                                    left + (barW - label.size.width) / 2f,
                                    baseY - barH - label.size.height - 2f
                                )
                            )
                        }
                        if (i % labelStep == 0) {
                            val lm = textMeasurer.measure(
                                AnnotatedString(year.toString()),
                                style = labelStyle
                            )
                            drawText(
                                lm,
                                topLeft = Offset(i * slot + (slot - lm.size.width) / 2f, baseY + 4f)
                            )
                        }
                    }
                }
            }
        }
    }
}



/**
 * One comparable info row inside a microtheme card: fixed gold label plus the
 * values (with counts) — ellipsizes instead of stretching the card.
 */
@Composable
private fun BreakdownLine(label: String, value: String, suffix: String) {
    val ext = LocalUpscColors.current
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = ext.gold,
            modifier = Modifier.width(64.dp)
        )
        Text(
            text = value + suffix,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f)
        )
    }
}

// ---------------------------------------------------------------------------
// Extended analysis charts: horizontal bars, donut and year trend line.
// All data arrives pre-aggregated from PyqAnalysisLogic (pure, unit-tested).
// ---------------------------------------------------------------------------

private val analysisChartPalette = listOf(
    Color(0xFFD4A017), // gold
    Color(0xFF22B8CF), // cyan
    Color(0xFF10B981), // emerald
    Color(0xFF8B5CF6), // purple
    Color(0xFFF97316), // orange
    Color(0xFFEC4899), // pink
    Color(0xFF3B82F6), // blue
    Color(0xFF84CC16)  // lime
)

/** One horizontal bar row: label • track+fill (scaled to the biggest row) • count with share %. */
/**
 * Rows actually drawn by an analysis bar card: the top [limit] entries plus one
 * "[remainderLabel]" row carrying the count of everything that did not fit, so the drawn
 * numbers always add up to the card's scope total.
 */
internal fun analysisBarRows(
    rows: List<Pair<String, Int>>,
    limit: Int = Int.MAX_VALUE,
    remainderLabel: String = "બીજા"
): List<Pair<String, Int>> {
    if (rows.isEmpty()) return emptyList()
    if (limit >= rows.size) return rows
    val shown = rows.take(limit.coerceAtLeast(1))
    val hidden = rows.drop(limit.coerceAtLeast(1)).sumOf { it.second }
    return if (hidden > 0) shown + (remainderLabel to hidden) else shown
}

@Composable
private fun AnalysisBarRow(label: String, value: Int, maxValue: Int, total: Int, color: Color) {
    val ext = LocalUpscColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.width(100.dp)
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(ext.cardBorder.copy(alpha = 0.55f))
        ) {
            val fraction = if (maxValue <= 0 || value <= 0) {
                0f
            } else {
                (value.toFloat() / maxValue).coerceIn(0.03f, 1f)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(color)
            )
        }
        Spacer(Modifier.width(8.dp))
        val share = if (total > 0) (value * 100 + total / 2) / total else 0
        Text(
            text = if (total > 0) "$value ($share%)" else "$value",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(74.dp)
        )
    }
}

/** DarkCard wrapper around a distribution of horizontal bars (exam / subject / source / themes). */
@Composable
private fun AnalysisBarsCard(
    title: String,
    subtitle: String,
    rows: List<Pair<String, Int>>,
    total: Int,
    testTag: String,
    /** Rows drawn individually; the rest is summarised in one "બીજા" row so that the
     *  percentages always add up to the header total instead of silently disappearing. */
    limit: Int = Int.MAX_VALUE,
    remainderLabel: String = "બીજા"
) {
    val scopeTotal = if (total > 0) total else rows.sumOf { it.second }
    val visibleRows = analysisBarRows(rows, limit, remainderLabel)
    val ext = LocalUpscColors.current
    DarkCard(modifier = Modifier.testTag(testTag)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    // The header is the scope that the percentages are computed against —
                    // before, it showed only the sum of the drawn rows (2970) while the
                    // shares were taken from the whole 3940, so nothing added up.
                    text = "$scopeTotal પ્રશ્નો",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = ext.cyan
                )
            }
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
            if (rows.isEmpty()) {
                Text(
                    text = "પસંદગીમાં બતાવવા જેટલા પ્રશ્નો નથી.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted
                )
            }
            visibleRows.forEachIndexed { index, (label, value) ->
                AnalysisBarRow(
                    label = label,
                    value = value,
                    maxValue = visibleRows.first().second,
                    total = scopeTotal,
                    color = analysisChartPalette[index % analysisChartPalette.size]
                )
            }
        }
    }
}

/**
 * Subject × exam/year matrix: all subjects of the scope down the side, each
 * selected exam (or each year, newest → oldest) as a coloured column, counts in
 * the cells and the subject's share of the selection in the golden total column.
 */
@Composable
private fun SubjectMatrixCard(
    rows: List<Pair<String, Int>>,
    columns: List<Pair<String, Map<String, Int>>>,
    total: Int,
    testTag: String
) {
    val ext = LocalUpscColors.current
    DarkCard(modifier = Modifier.testTag(testTag)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "વિષય × પરીક્ષા / વર્ષ",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$total પ્રશ્નો",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = ext.cyan
                )
            }
            Text(
                text = "પસંદ કરેલી પરીક્ષાઓ/વર્ષો મુજબ વિષયવાર સંખ્યા — દરેક કોલમ અલગ કલર",
                style = MaterialTheme.typography.labelSmall,
                color = ext.textMuted
            )
            if (total == 0) {
                Text(
                    text = "પસંદગીમાં બતાવવા જેટલા પ્રશ્નો નથી.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted
                )
            } else {
                Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    // Header row: subject column + one coloured header per exam/year + total.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "વિષય",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ext.textMuted,
                            modifier = Modifier.width(116.dp)
                        )
                        columns.forEachIndexed { index, (header, _) ->
                            Text(
                                text = header,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = analysisChartPalette[index % analysisChartPalette.size],
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(58.dp)
                            )
                        }
                        Text(
                            text = "કુલ",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ext.gold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(70.dp)
                        )
                    }
                    rows.forEach { (subject, subjectTotal) ->
                        Row(
                            modifier = Modifier.padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = subject,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(116.dp)
                            )
                            columns.forEachIndexed { index, (_, cells) ->
                                val count = cells[subject] ?: 0
                                Text(
                                    text = if (count > 0) "$count" else "–",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (count > 0) FontWeight.Bold else FontWeight.Normal,
                                    color = if (count > 0) {
                                        analysisChartPalette[index % analysisChartPalette.size]
                                    } else {
                                        ext.textMuted
                                    },
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(58.dp)
                                )
                            }
                            val share = if (total > 0) (subjectTotal * 100 + total / 2) / total else 0
                            Text(
                                text = "$subjectTotal ($share%)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ext.gold,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(70.dp)
                            )
                        }
                    }
                    // Footer: per-column total (+ share of the selection) in the
                    // column's own colour, and the grand total — cell sums always
                    // match these, so the table is exactly the app's data.
                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "કુલ સંખ્યા",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ext.gold,
                            modifier = Modifier.width(116.dp)
                        )
                        columns.forEachIndexed { index, (_, cells) ->
                            val colTotal = cells.values.sum()
                            val colShare = if (total > 0) (colTotal * 100 + total / 2) / total else 0
                            Text(
                                text = if (total > 0) "$colTotal\n$colShare%" else "$colTotal",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = analysisChartPalette[index % analysisChartPalette.size],
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(58.dp)
                            )
                        }
                        Text(
                            text = "$total",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ext.gold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(70.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * કોષ્ટક on the PDF's pattern: every subject of the app against each exam year, then the
 * subject's total with the user's own સ્થિર / મિક્સ split. Every number is counted from the
 * questions the screen holds (each question's stored [PyqQuestionEntity.questionNature]), so
 * moving a question to another subject updates the table immediately. Questions nobody has
 * checked yet stay "અનિશ્ચિત" and are never folded into સ્થિર/મિક્સ — the card also lists the
 * leftovers (no subject / no exam year) so nothing disappears from the totals.
 */
@Composable
private fun SubjectYearTableCard(
    table: SubjectYearTable,
    onAutoClassify: () -> Unit,
    testTag: String
) {
    val ext = LocalUpscColors.current
    DarkCard(modifier = Modifier.testTag(testTag)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "વિષય × વર્ષ — સ્થિર / મિક્સ કોષ્ટક",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${table.totalQuestions} પ્રશ્નો",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = ext.cyan
                )
            }
            // યુઝરની સમજ મુજબની વ્યાખ્યા — કોષ્ટકનો અર્થ સ્પષ્ટ રહે.
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "સ્થિર = વિષયના મૂળભૂત સિદ્ધાંત/તથ્ય પર આધારિત પ્રશ્ન, જે સમય સાથે બદલાતો નથી " +
                        "(NCERT અને સ્ટાન્ડર્ડ રેફરન્સ બુકનો ભાગ).",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.emerald
                )
                Text(
                    text = "મિક્સ = કરંટ અફેર્સની ઘટના/યોજના/કાયદા સાથે સ્થિર બેકગ્રાઉન્ડ જોડીને પૂછાયેલો પ્રશ્ન.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.coral
                )
                Text(
                    text = "અનિશ્ચિત = હજી ચકાસાયો નથી — સ્થિર કે મિક્સ કોઈ આંકડામાં ભેળવાયો નથી.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted
                )
            }
            OutlinedButton(
                onClick = onAutoClassify,
                modifier = Modifier.testTag("auto_classify_natures_btn")
            ) {
                Text("ઓટો-ચકાસણી ચલાવો (${table.unknownTotal} અનિશ્ચિત)")
            }
            if (table.totalQuestions == 0) {
                Text(
                    text = "પસંદગીમાં બતાવવા જેટલા પ્રશ્નો નથી.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted
                )
            } else {
                Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TableCell("વિષય", 138.dp, ext.textMuted, bold = true)
                        table.years.forEach { year ->
                            TableCell("$year", 46.dp, ext.textMuted, bold = true, alignEnd = true)
                        }
                        TableCell("કુલ", 58.dp, ext.gold, bold = true, alignEnd = true)
                        TableCell("સ્થિર", 54.dp, ext.emerald, bold = true, alignEnd = true)
                        TableCell("મિક્સ", 54.dp, ext.coral, bold = true, alignEnd = true)
                        TableCell("અનિશ્ચિત", 62.dp, ext.textMuted, bold = true, alignEnd = true)
                    }
                    table.rows.forEach { row ->
                        Row(
                            modifier = Modifier.padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = row.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(138.dp)
                            )
                            table.years.forEach { year ->
                                val count = row.byYear[year] ?: 0
                                TableCell(
                                    if (count > 0) "$count" else "–",
                                    46.dp,
                                    if (count > 0) MaterialTheme.colorScheme.onBackground else ext.textMuted,
                                    bold = count > 0,
                                    alignEnd = true
                                )
                            }
                            TableCell("${row.total}", 58.dp, ext.gold, bold = true, alignEnd = true)
                            TableCell("${row.staticCount}", 54.dp, ext.emerald, bold = true, alignEnd = true)
                            TableCell("${row.mixCount}", 54.dp, ext.coral, bold = true, alignEnd = true)
                            TableCell("${row.unknownCount}", 62.dp, ext.textMuted, bold = true, alignEnd = true)
                        }
                    }
                    // Footer: per-year totals + the grand total, so the table adds up exactly.
                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "કુલ",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ext.gold,
                            modifier = Modifier.width(138.dp)
                        )
                        val visibleRows = table.rows + listOfNotNull(table.unassigned)
                        table.years.forEach { year ->
                            val yearTotal = visibleRows.sumOf { it.byYear[year] ?: 0 }
                            TableCell("$yearTotal", 46.dp, ext.cyan, bold = true, alignEnd = true)
                        }
                        TableCell("${table.totalQuestions}", 58.dp, ext.gold, bold = true, alignEnd = true)
                        TableCell("${table.staticTotal}", 54.dp, ext.emerald, bold = true, alignEnd = true)
                        TableCell("${table.mixTotal}", 54.dp, ext.coral, bold = true, alignEnd = true)
                        TableCell("${table.unknownTotal}", 62.dp, ext.textMuted, bold = true, alignEnd = true)
                    }
                }

                // બાકી રહેલા પ્રશ્નો: વિષય પ્રમાણે અલગથી, જેથી કંઈ પણ છુપાય નહીં.
                val leftovers = buildList {
                    table.unassigned?.let { add(it.name to it.total) }
                    table.rows.filter { it.noYearCount > 0 }.forEach {
                        add("${it.name} (વર્ષ વગરના)" to it.noYearCount)
                    }
                    table.unassigned?.takeIf { it.noYearCount > 0 }?.let {
                        add("${it.name} (વર્ષ વગરના)" to it.noYearCount)
                    }
                }
                if (leftovers.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "બાકી રહેલા પ્રશ્નો (વિષય પ્રમાણે)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = ext.gold
                    )
                    leftovers.forEach { (label, count) ->
                        Text(
                            text = "• $label: $count પ્રશ્નો",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
        }
    }
}

/**
 * The GPSC question-pattern ANALYSIS card, mirroring the reference PDF
 * "GPSC પરીક્ષા પ્રશ્ન-પ્રકાર અને સાચા વિકલ્પ વિશ્લેષણ ચાર્ટ (DySO 1-8 & STI 1-27)":
 * subject groups across the top (DySO / STI per group), the nine question formats
 * as row groups with their correct-option sub-rows, a "કુલ" column per exam bucket
 * (with its share inside the group) and the "મહાકુલ" group totals — exactly the
 * PDF's layout. Every cell is coloured by the PDF's legend tiers (green ≥6, yellow
 * 3–5, orange 1–2, red 0) and computed live from the app's questions, so the table
 * is always accurate and changes by itself when a question changes. Questions the
 * table cannot place (no solved answer, unclear correct option) are listed under
 * the table instead of being silently dropped.
 */
@Composable
private fun GpscQuestionPatternCard(
    analysis: PyqAnalysisLogic.GpscPatternAnalysis,
    testTag: String
) {
    val ext = LocalUpscColors.current
    val labelWidth = 168.dp
    val subjectCellWidth = 48.dp
    val totalCellWidth = 62.dp
    DarkCard(modifier = Modifier.testTag(testTag)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "GPSC પ્રશ્ન-પ્રકાર અને સાચા વિકલ્પ વિશ્લેષણ",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${analysis.classifiedCount} પ્રશ્નો",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = ext.cyan
                )
            }
            Text(
                text = "DySO 1-8 અને STI 1-27 ના PDF ચાર્ટ મુજબ — વિષય × પરીક્ષા × પ્રશ્નસ્વરૂપ" +
                    " × સાચો વિકલ્પ • એપના પ્રશ્નોમાં ફેરફાર થાય ત્યારે અહીં સ્વયં બદલાય",
                style = MaterialTheme.typography.labelSmall,
                color = ext.textMuted
            )
            Text(
                text = "વિષય મેળવણી: કૃષિ → અર્થતંત્ર • શાસન + આંતરરાષ્ટ્રીય સંબંધો → બંધારણ • " +
                    "તર્ક + CSAT → ગણિત • બાકીના વિષયો → અન્ય વિષયો",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = ext.textMuted
            )
            if (analysis.scopedCount == 0) {
                Text(
                    text = "પસંદગીમાં બતાવવા જેટલા પ્રિલિમ્સ પ્રશ્નો નથી.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted
                )
            } else if (analysis.classifiedCount == 0) {
                Text(
                    text = "પસંદગીના પ્રશ્નોમાં કોષ્ટકમાં મૂકવા જેટલો સાચો વિકલ્પ નથી — નીચે બાકીની વિગત જુઓ.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted
                )
            } else {
                Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    // Header row 1: subject groups spanning their exam buckets, then કુલ / મહાકુલ.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GpscPatternHeaderText("વિષય →", labelWidth)
                        analysis.subjectGroups.forEach { subject ->
                            Box(
                                modifier = Modifier
                                    .width(subjectCellWidth * analysis.examBuckets.size)
                                    .height(34.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${subject.labelGu} (${subject.labelEn})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = ext.gold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .width(totalCellWidth * analysis.examBuckets.size)
                                .height(34.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "કુલ (Total)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ext.gold,
                                textAlign = TextAlign.Center
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(totalCellWidth * analysis.examBuckets.size)
                                .height(34.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "મહાકુલ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ext.cyan,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    // Header row 2: the exam bucket under every column.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GpscPatternHeaderText("GPSC પ્રશ્ન પ્રકાર અને વિકલ્પ", labelWidth)
                        analysis.subjectGroups.forEach {
                            analysis.examBuckets.forEach { bucket ->
                                GpscPatternHeaderText(bucket.shortLabel, subjectCellWidth, alignEnd = true)
                            }
                        }
                        analysis.examBuckets.forEach { bucket ->
                            GpscPatternHeaderText(bucket.shortLabel, totalCellWidth, alignEnd = true)
                        }
                        analysis.examBuckets.forEach { bucket ->
                            GpscPatternHeaderText(bucket.shortLabel, totalCellWidth, alignEnd = true)
                        }
                    }

                    analysis.groups.forEach { group ->
                        // Group header row: the format title + the PDF's મહાકુલ totals.
                        Row(
                            modifier = Modifier.padding(top = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = group.title,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ext.gold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(labelWidth)
                            )
                            analysis.subjectGroups.forEach {
                                analysis.examBuckets.forEach {
                                    Spacer(Modifier.width(subjectCellWidth).height(1.dp))
                                }
                            }
                            analysis.examBuckets.forEach {
                                Spacer(Modifier.width(totalCellWidth).height(1.dp))
                            }
                            analysis.examBuckets.forEach { bucket ->
                                GpscPatternTotalCell(group.total(bucket), null, totalCellWidth, strong = true)
                            }
                        }
                        group.rows.forEach { row ->
                            Row(
                                modifier = Modifier.padding(top = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = row.rowLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(labelWidth).padding(start = 10.dp)
                                )
                                analysis.subjectGroups.forEach { subject ->
                                    analysis.examBuckets.forEach { bucket ->
                                        GpscPatternCountCell(row.count(subject, bucket), subjectCellWidth)
                                    }
                                }
                                // કુલ: the sub-row across subjects, with its share of the group.
                                analysis.examBuckets.forEach { bucket ->
                                    val rowTotal = row.rowTotal(bucket)
                                    val groupTotal = group.total(bucket)
                                    val share = if (groupTotal > 0) {
                                        (rowTotal * 100 + groupTotal / 2) / groupTotal
                                    } else {
                                        null
                                    }
                                    GpscPatternTotalCell(rowTotal, share, totalCellWidth, strong = false)
                                }
                                analysis.examBuckets.forEach { bucket ->
                                    Spacer(Modifier.width(totalCellWidth).height(1.dp))
                                }
                            }
                        }
                    }

                    // Footer: TOTAL row, so every column adds up exactly like the PDF's.
                    Row(
                        modifier = Modifier.padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "TOTAL",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ext.gold,
                            modifier = Modifier.width(labelWidth)
                        )
                        analysis.subjectGroups.forEach { subject ->
                            analysis.examBuckets.forEach { bucket ->
                                GpscPatternCountCell(
                                    analysis.subjectExamTotal(subject, bucket),
                                    subjectCellWidth
                                )
                            }
                        }
                        analysis.examBuckets.forEach { bucket ->
                            GpscPatternTotalCell(analysis.examTotal(bucket), null, totalCellWidth, strong = true)
                        }
                        analysis.examBuckets.forEach { bucket ->
                            GpscPatternTotalCell(analysis.examTotal(bucket), null, totalCellWidth, strong = true)
                        }
                    }
                }

                GpscPatternLegend()
                Text(
                    text = "રંગ સંકેત (PDF મુજબ): લીલો = સૌથી વધુ સંભાવના • પીળો = વધુ આવૃત્તિ • " +
                        "કેસરી = ઓછી આવૃત્તિ • લાલ = એકપણ નહીં • ચિહ્ન: '–' = 0 પ્રશ્નો",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = ext.textMuted
                )
            }

            // Leftovers: questions the table could not place, by reason — never hidden.
            val leftoverLines = buildList {
                if (analysis.missingAnswerCount > 0) {
                    add(PyqAnalysisLogic.gpscPatternUnclassifiedLabel("MISSING_ANSWER") to
                        analysis.missingAnswerCount)
                }
                analysis.unclassifiedCounts.entries
                    .sortedByDescending { it.value }
                    .forEach { (reason, count) ->
                        add(PyqAnalysisLogic.gpscPatternUnclassifiedLabel(reason) to count)
                    }
            }
            if (leftoverLines.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "કોષ્ટક બહાર રહેલા પ્રશ્નો",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = ext.gold
                )
                leftoverLines.forEach { (label, count) ->
                    Text(
                        text = "• $label: $count પ્રશ્નો",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }
    }
}

/** Fixed-width header label of [GpscQuestionPatternCard]. */
@Composable
private fun GpscPatternHeaderText(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    alignEnd: Boolean = false,
    bold: Boolean = true
) {
    val ext = LocalUpscColors.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = ext.textMuted,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
        modifier = Modifier.width(width).padding(end = 4.dp)
    )
}

/** PDF legend tiers: green ≥6, yellow 3–5, orange 1–2, red 0 (pastel fill, dark text). */
private fun gpscPatternTierColors(count: Int): Pair<Color, Color> = when {
    count <= 0 -> Color(0xFFFECACA) to Color(0xFF7F1D1D)
    count <= 2 -> Color(0xFFFED7AA) to Color(0xFF7C2D12)
    count <= 5 -> Color(0xFFFDE68A) to Color(0xFF713F12)
    else -> Color(0xFFBBF7D0) to Color(0xFF14532D)
}

/** One coloured count cell of [GpscQuestionPatternCard]; 0 shows the PDF's "–". */
@Composable
private fun GpscPatternCountCell(count: Int, width: androidx.compose.ui.unit.Dp) {
    val (background, foreground) = gpscPatternTierColors(count)
    Box(
        modifier = Modifier
            .width(width)
            .height(32.dp)
            .padding(end = 3.dp)
            .background(background, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (count > 0) "$count" else "–",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = foreground,
            textAlign = TextAlign.Center
        )
    }
}

/** One "કુલ" / "મહાકુલ" total cell: the count, plus its in-group share % when given. */
@Composable
private fun GpscPatternTotalCell(
    count: Int,
    sharePct: Int?,
    width: androidx.compose.ui.unit.Dp,
    strong: Boolean
) {
    val ext = LocalUpscColors.current
    Column(
        modifier = Modifier.width(width).height(34.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "$count",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (strong) ext.cyan else ext.gold,
            textAlign = TextAlign.Center
        )
        if (sharePct != null) {
            Text(
                text = "$sharePct%",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = ext.textMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** The PDF's colour legend with the app's count thresholds. */
@Composable
private fun GpscPatternLegend() {
    val items = listOf(
        Color(0xFF22C55E) to "≥6 લીલો",
        Color(0xFFEAB308) to "3–5 પીળો",
        Color(0xFFF97316) to "1–2 કેસરી",
        Color(0xFFEF4444) to "0 લાલ"
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (color, label) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(color)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** One fixed-width cell of [SubjectYearTableCard]. */
@Composable
private fun TableCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    color: Color,
    bold: Boolean = false,
    alignEnd: Boolean = false
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
        modifier = Modifier.width(width)
    )
}

/**
 * Line graph of the yearly load: polyline + points + value/year labels, so the
 * direction of the trend (up/down across years) reads at a glance next to the
 * bars. Rendered only when there are at least two dated years to connect.
 */
@Composable
private fun YearTrendLineCard(yearCounts: List<Pair<Int, Int>>) {
    if (yearCounts.size < 2) return
    val ext = LocalUpscColors.current
    val textMeasurer = rememberTextMeasurer()
    DarkCard(modifier = Modifier.testTag("chart_year_trend_line")) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "વર્ષ ટ્રેન્ડ — લાઇન ગ્રાફ",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${yearCounts.sumOf { it.second }} પ્રશ્નો",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = ext.cyan
                )
            }
            Text(
                text = "વર્ષોની સરખામણીમાં પ્રશ્નોનો ઘટાડો કે વધારો લાઇન પરથી તરત દેખાય.",
                style = MaterialTheme.typography.labelSmall,
                color = ext.textMuted
            )
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            ) {
                val maxCount = yearCounts.maxOf { it.second }.coerceAtLeast(1)
                val padStart = 36.dp.toPx()
                val padEnd = 12.dp.toPx()
                val padTop = 18.dp.toPx()
                val padBottom = 24.dp.toPx()
                val chartW = size.width - padStart - padEnd
                val chartH = size.height - padTop - padBottom
                val axisColor = Color.White.copy(alpha = 0.35f)
                val lineColor = ext.gold
                val labelStyle = TextStyle(fontSize = 10.sp, color = Color.White.copy(alpha = 0.75f))
                val valueStyle = TextStyle(fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)

                // Axes.
                drawLine(
                    color = axisColor,
                    start = Offset(padStart, padTop),
                    end = Offset(padStart, padTop + chartH),
                    strokeWidth = 1.5.dp.toPx()
                )
                drawLine(
                    color = axisColor,
                    start = Offset(padStart, padTop + chartH),
                    end = Offset(padStart + chartW, padTop + chartH),
                    strokeWidth = 1.5.dp.toPx()
                )

                val stepX = chartW / (yearCounts.size - 1)
                val points = yearCounts.mapIndexed { index, (_, count) ->
                    Offset(
                        x = padStart + index * stepX,
                        y = padTop + chartH - (count.toFloat() / maxCount) * chartH
                    )
                }

                // Polyline.
                for (i in 0 until points.size - 1) {
                    drawLine(
                        color = lineColor,
                        start = points[i],
                        end = points[i + 1],
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Points, value labels and thinned year labels.
                val labelStep = ((yearCounts.size - 1) / 7 + 1).coerceAtLeast(1)
                yearCounts.forEachIndexed { index, (year, count) ->
                    val p = points[index]
                    drawCircle(color = lineColor, radius = 5.dp.toPx(), center = p)
                    drawCircle(color = Color.White, radius = 2.dp.toPx(), center = p)

                    val valueText = textMeasurer.measure(AnnotatedString(count.toString()), style = valueStyle)
                    drawText(
                        valueText,
                        topLeft = Offset(p.x - valueText.size.width / 2f, p.y - valueText.size.height - 6.dp.toPx())
                    )
                    if (index % labelStep == 0) {
                        val yearText = textMeasurer.measure(AnnotatedString(year.toString()), style = labelStyle)
                        drawText(
                            yearText,
                            topLeft = Offset(p.x - yearText.size.width / 2f, padTop + chartH + 6.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}

private data class AnalysisStatBox(
    val value: String,
    val label: String,
    val sub: String,
    val color: Color
)

/**
 * Coaching-style stat boxes — the complete key figures in one grid so the
 * screen presents the analysis the way institutes do (every figure in its
 * own box; nothing truncated or overlapping).
 */
@Composable
private fun AnalysisStatGrid(
    totalQuestions: Int,
    totalMicrothemes: Int,
    coveredThemes: Int,
    topSubject: Pair<String, Int>?,
    peakYear: Pair<Int, Int>?,
    topType: Pair<String, Int>?,
    attempted: Int,
    correct: Int
) {
    val ext = LocalUpscColors.current
    if (totalQuestions == 0) return
    fun pctOf(n: Int): Int = (n * 100 + totalQuestions / 2) / totalQuestions
    val boxes = buildList {
        add(AnalysisStatBox("$totalQuestions", "કુલપ્રશ્નો", "પસંદગી મુજબ", ext.cyan))
        add(AnalysisStatBox("$coveredThemes", "થીમ્સ કવર", "${totalMicrothemes}માંથી", ext.emerald))
        if (topSubject != null)
            add(AnalysisStatBox("${pctOf(topSubject.second)}%", "ટોપ વિષય", "${topSubject.first} • ${topSubject.second} પ્રશ્નો", ext.gold))
        else
            add(AnalysisStatBox("—", "ટોપ વિષય", "ડેટા નથી", ext.textMuted))
        if (peakYear != null)
            add(AnalysisStatBox("${peakYear.first}", "ગરમ વર્ષ", "${peakYear.second} પ્રશ્નો", ext.coral))
        else
            add(AnalysisStatBox("—", "ગરમ વર્ષ", "ડેટા નથી", ext.textMuted))
        if (topType != null)
            add(AnalysisStatBox("${pctOf(topType.second)}%", "ટોપ પ્રકાર", "${topType.first} • ${topType.second}", ext.primaryPurple))
        else
            add(AnalysisStatBox("—", "ટોપ પ્રકાર", "ડેટા નથી", ext.textMuted))
        if (attempted > 0) {
            val acc = (correct * 100 + attempted / 2) / attempted
            add(AnalysisStatBox("$acc%", "ચોકસાઈ", "$correct/$attempted સાચા", if (acc >= 80) ext.emerald else ext.gold))
        } else {
            add(AnalysisStatBox("—", "ચોકસાઈ", "પ્રયાસ નથી", ext.textMuted))
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth().testTag("analysis_stat_grid"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "એક નજરમાં — આંકડાના ખાના",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = ext.gold
        )
        boxes.chunked(2).forEach { rowBoxes ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowBoxes.forEach { box ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = ext.cardSurface,
                        border = BorderStroke(1.dp, ext.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = box.value,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = box.color,
                            )
                            Text(
                                text = box.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = box.sub,
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted,
                            )
                        }
                    }
                }
                if (rowBoxes.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Coaching-style insight strip — the box figures turned into plain Gujarati
 * sentences (weightage, year trend, sources, type mix, repeatability,
 * coverage vs the 80% target, accuracy vs the 80% topper level).
 */
@Composable
private fun CoachingInsightsCard(lines: List<String>) {
    if (lines.isEmpty()) return
    val ext = LocalUpscColors.current
    DarkCard(
        elevated = true,
        accentBorder = ext.emerald.copy(alpha = 0.45f),
        modifier = Modifier.testTag("coaching_insights_card")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = ext.emerald,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "કોચિંગ-સ્ટાઇલ વિશ્લેષણ ચોકડી",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = ext.emerald
                )
            }
            Text(
                text = "આંકડાપરથી આપોઆપ બનેલી સમજૂતી — દરેક લીટીમાં પૂરા આંકડા",
                style = MaterialTheme.typography.labelSmall,
                color = ext.textMuted
            )
            lines.forEach { line ->
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier.padding(top = 6.dp).size(6.dp).background(ext.emerald, CircleShape)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ManageRowLabel(text: String) {
    val ext = LocalUpscColors.current
    Text(text = text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = ext.textMuted)
}
