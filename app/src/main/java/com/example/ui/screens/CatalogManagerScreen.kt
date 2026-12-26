package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.CurrentAffairsEntity
import com.example.data.db.ExamEntity
import com.example.data.db.MainsAnswerEntity
import com.example.data.db.MicrothemeEntity
import com.example.data.db.OmrSheetEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.SubjectEntity
import com.example.data.db.TopicEntity
import com.example.data.mains.MainsPyqRecord
import com.example.ui.components.BulkPyqEditDialog
import com.example.ui.components.BulkPyqEditLogic
import com.example.ui.components.BulkPyqMoveDialog
import com.example.ui.components.BulkSelectionBar
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.CurrentAffairEditorDialog
import com.example.ui.components.DarkCard
import com.example.ui.components.DateTimeUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExamDeleteDialog
import com.example.ui.components.ExamEditorDialog
import com.example.ui.components.FilterPill
import com.example.ui.components.MainsAnswerEditorDialog
import com.example.ui.components.MainsPyqEditorDialog
import com.example.ui.components.MicrothemeDeleteDialog
import com.example.ui.components.MicrothemeEditorDialog
import com.example.ui.components.MicrothemeMoveDialog
import com.example.ui.components.PaperPickerDialog
import com.example.ui.components.PyqEditorDialog
import com.example.ui.components.PyqMoveDialog
import com.example.ui.components.SubjectDeleteDialog
import com.example.ui.components.SubjectEditorDialog
import com.example.ui.components.TopicEditorDialog
import com.example.ui.components.TopicMoveDialog
import com.example.ui.components.UpscTopBar
import com.example.ui.components.YearMoveDialog
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.PyqModuleUiState

@Composable
fun CatalogManagerScreen(
    initialTab: Int = 0,
    state: PyqModuleUiState,
    onBack: () -> Unit,
    onOpenSubjectDetail: (Long) -> Unit,
    onOpenMicrothemeDetail: (Long) -> Unit,
    onOpenPyqDetail: (Long) -> Unit,
    onSaveExam: (ExamEntity) -> Unit,
    onMoveExamOrder: (ExamEntity, Int) -> Unit,
    onDeleteExam: (ExamEntity, Long?) -> Unit,
    onSaveSubject: (SubjectEntity) -> Unit,
    onMoveSubjectOrder: (SubjectEntity, Int) -> Unit,
    onDeleteSubject: (SubjectEntity, Long?) -> Unit,
    onAddMicrotheme: (Long, String, Int, String) -> Unit,
    onUpdateMicrotheme: (MicrothemeEntity) -> Unit,
    onMoveMicrotheme: (MicrothemeEntity, Long, Boolean) -> Unit,
    onDeleteMicrotheme: (MicrothemeEntity, Long?) -> Unit,
    onSaveFullPyq: (PyqQuestionEntity, List<Long>) -> Unit,
    onMovePyq: (Long, Long?, Long?, Pair<Long?, Long>?) -> Unit,
    onDeletePyq: (PyqQuestionEntity) -> Unit,
    onDeleteAllPyqs: () -> Unit = {},
    onDeletePyqsByIds: (List<Long>) -> Unit = {},
    onToggleBookmarkPyq: (PyqQuestionEntity) -> Unit = {},
    // --- Everything tab: all content across the app in one place ---
    topics: List<TopicEntity> = emptyList(),
    onSaveTopic: (TopicEntity) -> Unit = {},
    onMoveTopic: (TopicEntity, Long) -> Unit = { _, _ -> },
    onDeleteTopic: (TopicEntity) -> Unit = {},
    mainsAnswers: List<MainsAnswerEntity> = emptyList(),
    onSaveMainsAnswer: (MainsAnswerEntity) -> Unit = {},
    onDeleteMainsAnswer: (MainsAnswerEntity) -> Unit = {},
    cloudMainsPyqs: List<MainsPyqRecord> = emptyList(),
    isCloudAdmin: Boolean = false,
    onSaveCloudMainsPyq: (MainsPyqRecord) -> Unit = {},
    onDeleteCloudMainsPyq: (String) -> Unit = {},
    onMovePyqsExamYear: (Int, Int) -> Unit = { _, _ -> },
    onDeletePyqsByYear: (Int) -> Unit = {},
    onDeleteOmrSheet: (OmrSheetEntity) -> Unit = {},
    onOpenOmrSheet: (Long) -> Unit = {},
    currentAffairs: List<CurrentAffairsEntity> = emptyList(),
    onSaveCurrentAffair: (CurrentAffairsEntity) -> Unit = {},
    onDeleteCurrentAffair: (CurrentAffairsEntity) -> Unit = {}
) {
    val ext = LocalUpscColors.current
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    var searchQuery by remember { mutableStateOf("") }
    var filterSubjectId by remember { mutableStateOf<Long?>(null) }
    var filterExamId by remember { mutableStateOf<Long?>(null) }
    var filterYear by remember { mutableStateOf<Int?>(null) }
    // --- PYQ tab: which details of a question are printed for every filtered row ---
    // Stored as CSV so the choice survives navigation/rotation (Set is not Bundle-friendly).
    var pyqDetailFieldCsv by rememberSaveable {
        mutableStateOf(PyqDetailViewLogic.encode(PyqDetailViewLogic.DEFAULT_SELECTION))
    }
    val pyqDetailFields = remember(pyqDetailFieldCsv) { PyqDetailViewLogic.decode(pyqDetailFieldCsv) }
    // Collapsed by default: the header (search + 3 filter rows) must leave room for the list.
    // Every field is already ticked, so the detail cards are complete without opening this.
    var pyqFieldPickerOpen by rememberSaveable { mutableStateOf(false) }
    var collapsedSections by remember { mutableStateOf(setOf<String>()) }
    var everythingLimit by remember { mutableIntStateOf(30) }
    var pyqSource by remember { mutableStateOf("LOCAL") } // LOCAL | MAINS_CLOUD | MAINS_ANSWER

    // Multi-select bulk mode for local PYQ rows (tab3 + tab4 share it)
    var pyqSelectMode by remember { mutableStateOf(false) }
    var selectedPyqIds by remember { mutableStateOf(setOf<Long>()) }
    // "Show me the information of exactly the questions I ticked" — one, two or fifty.
    var pyqSelectionInfoOnly by rememberSaveable { mutableStateOf(false) }
    var showBulkPyqDelete by remember { mutableStateOf(false) }
    var showBulkPyqMove by remember { mutableStateOf(false) }
    var showBulkPyqEdit by remember { mutableStateOf(false) }

    // Dialog states
    var showExamEditor by remember { mutableStateOf(false) }
    var editingExam by remember { mutableStateOf<ExamEntity?>(null) }
    var deletingExam by remember { mutableStateOf<ExamEntity?>(null) }

    var showSubjectEditor by remember { mutableStateOf(false) }
    var editingSubject by remember { mutableStateOf<SubjectEntity?>(null) }
    var deletingSubject by remember { mutableStateOf<SubjectEntity?>(null) }

    var showMicroEditor by remember { mutableStateOf(false) }
    var editingMicro by remember { mutableStateOf<MicrothemeEntity?>(null) }
    var movingMicro by remember { mutableStateOf<MicrothemeEntity?>(null) }
    var deletingMicro by remember { mutableStateOf<MicrothemeEntity?>(null) }

    var showPyqEditor by remember { mutableStateOf(false) }
    var editingPyq by remember { mutableStateOf<PyqQuestionEntity?>(null) }
    var movingPyq by remember { mutableStateOf<PyqQuestionEntity?>(null) }
    var deletingPyq by remember { mutableStateOf<PyqQuestionEntity?>(null) }
    var showDeleteAllPyqsConfirm by remember { mutableStateOf(false) }

    // Everything-tab dialog states
    var showTopicEditor by remember { mutableStateOf(false) }
    var editingTopic by remember { mutableStateOf<TopicEntity?>(null) }
    var movingTopic by remember { mutableStateOf<TopicEntity?>(null) }
    var deletingTopic by remember { mutableStateOf<TopicEntity?>(null) }
    var editingMainsAns by remember { mutableStateOf<MainsAnswerEntity?>(null) }
    var movingMainsAns by remember { mutableStateOf<MainsAnswerEntity?>(null) }
    var deletingMainsAns by remember { mutableStateOf<MainsAnswerEntity?>(null) }
    var editingCloudPyq by remember { mutableStateOf<MainsPyqRecord?>(null) }
    var movingCloudPyq by remember { mutableStateOf<MainsPyqRecord?>(null) }
    var deletingCloudPyq by remember { mutableStateOf<MainsPyqRecord?>(null) }
    var movingYear by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var deletingYear by remember { mutableStateOf<Int?>(null) }
    var deletingOmr by remember { mutableStateOf<OmrSheetEntity?>(null) }
    var editingCa by remember { mutableStateOf<CurrentAffairsEntity?>(null) }
    var deletingCa by remember { mutableStateOf<CurrentAffairsEntity?>(null) }

    val subjectMap = remember(state.subjects) { state.subjects.associateBy { it.id } }
    val examMap = remember(state.exams) { state.exams.associateBy { it.id } }
    val linksByQuestion = remember(state.questionMicrothemeLinks) {
        state.questionMicrothemeLinks.groupBy { it.questionId }.mapValues { e -> e.value.map { it.microthemeId } }
    }
    val linksByMicro = remember(state.questionMicrothemeLinks) {
        state.questionMicrothemeLinks.groupingBy { it.microthemeId }.eachCount()
    }
    val microMap = remember(state.microthemes) { state.microthemes.associateBy { it.id } }

    /**
     * Exam filter shared by the PYQ list, the year pills and the search. A question matches
     * when it is linked to the exam, or when its stored exam name / category equals the
     * exam's name / short code (legacy rows carry only the text).
     */
    val matchesExamFilter: (PyqQuestionEntity) -> Boolean = remember(filterExamId, examMap) {
        val examId = filterExamId
        val exam = examId?.let { examMap[it] }
        val predicate: (PyqQuestionEntity) -> Boolean = { question ->
            examId == null || question.examId == examId ||
                (exam != null && (
                    question.examName.equals(exam.name, true) ||
                        question.examCategory.equals(exam.shortCode, true)
                    ))
        }
        predicate
    }

    /** Years that actually exist for the current exam + subject selection (newest first). */
    val pyqYearsForFilter: List<Int> = remember(state.questions, filterExamId, filterSubjectId, matchesExamFilter) {
        state.questions.asSequence()
            .filter { matchesExamFilter(it) }
            .filter { filterSubjectId == null || it.subjectId == filterSubjectId }
            .map { it.examYear }
            .filter { it > 0 }
            .distinct()
            .sortedDescending()
            .toList()
    }

    /**
     * What the PYQ tab is showing right now: exam + year + subject + search.
     *
     * Computed once and reused by the list, the "બધા પસંદ" pill and the bulk actions, so
     * "select all" always means "everything visible under the current filters" — that is what
     * makes "select all → edit once" predictable.
     */
    val pyqFilteredQuestions: List<PyqQuestionEntity> = remember(
        state.questions, filterExamId, filterSubjectId, filterYear, searchQuery,
        matchesExamFilter, subjectMap
    ) {
        state.questions.filter { q ->
            val matchesSubj = filterSubjectId == null || q.subjectId == filterSubjectId
            val matchesYear = filterYear == null || q.examYear == filterYear
            val matchesQuery = PyqDetailViewLogic.matchesSearch(
                question = q,
                query = searchQuery,
                examLabel = q.examName.ifBlank { q.examCategory },
                subjectLabel = q.subjectId?.let { subjectMap[it]?.gujaratiName }.orEmpty()
            )
            matchesExamFilter(q) && matchesSubj && matchesYear && matchesQuery
        }
    }

    fun togglePyqDetailField(field: PyqDetailField) {
        pyqDetailFieldCsv = PyqDetailViewLogic.encode(
            PyqDetailViewLogic.toggle(pyqDetailFields, field)
        )
    }

    val tabTitles = listOf("પરીક્ષા", "વિષયો", "માઇક્રોથીમ", "PYQs", "બધું")

    // One scroll state for every tab, reset on a tab switch so the filter block (which now
    // lives inside the list) is always visible right after switching tabs.
    val catalogListState = rememberLazyListState()
    LaunchedEffect(activeTab) { catalogListState.scrollToItem(0) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "માસ્ટર કેટલોગ મેનેજર",
                subtitle = "ઉમેરો • નામ બદલો • લિંક/ખસેડો • ડિલીટ",
                onBack = onBack,
                actions = {
                    if (activeTab == 3 && state.questions.isNotEmpty()) {
                        IconButton(onClick = { showDeleteAllPyqsConfirm = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "બધા PYQ ડિલીટ કરો", tint = ext.coral)
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (activeTab in 0..3) {
                FloatingActionButton(
                    onClick = {
                        when (activeTab) {
                            0 -> { editingExam = null; showExamEditor = true }
                            1 -> { editingSubject = null; showSubjectEditor = true }
                            2 -> { editingMicro = null; showMicroEditor = true }
                            3 -> { editingPyq = null; showPyqEditor = true }
                        }
                    },
                    containerColor = ext.primaryPurple,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("catalog_add_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "નવું ઉમેરો")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(
                selectedTabIndex = activeTab,
                containerColor = ext.cardSurface,
                contentColor = ext.lavenderAccent
            ) {
                tabTitles.forEachIndexed { idx, title ->
                    Tab(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("catalog_tab_$idx")
                    )
                }
            }

            // Bulk actions stay pinned while the list scrolls: they are the reason multi-select
            // exists, so they must never slide away with the filter block.
            if ((activeTab == 3 || (activeTab == 4 && pyqSource == "LOCAL")) &&
                pyqSelectMode && selectedPyqIds.isNotEmpty()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    BulkSelectionBar(
                        count = selectedPyqIds.size,
                        onClear = { selectedPyqIds = emptySet() },
                        onDelete = { showBulkPyqDelete = true },
                        onMove = { showBulkPyqMove = true },
                        onEdit = { showBulkPyqEdit = true },
                        onBookmark = {
                            state.questions
                                .filter { it.id in selectedPyqIds && !it.isBookmarked }
                                .forEach { q -> onToggleBookmarkPyq(q.copy(isBookmarked = true)) }
                        }
                    )
                }
            }

            // Search + exam/subject/year pills + "કઈ કઈ વિગતો દેખાય?" are the FIRST row of the
            // list, not a fixed header: dragging the list slides them up and out of the way
            // instead of leaving them pinned on half the screen.
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = catalogListState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "catalog_filters") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 2.dp)
                            .testTag("catalog_filters_block"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            label = { Text("${tabTitles[activeTab]} શોધો...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (activeTab == 1 || activeTab == 3) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterPill(
                                    label = "બધી પરીક્ષા",
                                    selected = filterExamId == null,
                                    onClick = { filterExamId = null }
                                )
                                state.exams.forEach { ex ->
                                    FilterPill(
                                        label = ex.name,
                                        selected = filterExamId == ex.id,
                                        onClick = { filterExamId = if (filterExamId == ex.id) null else ex.id }
                                    )
                                }
                            }
                        }
                        if (activeTab == 2 || activeTab == 3) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterPill(
                                    label = "બધા વિષયો",
                                    selected = filterSubjectId == null,
                                    onClick = { filterSubjectId = null }
                                )
                                state.subjects.forEach { subj ->
                                    FilterPill(
                                        label = subj.gujaratiName,
                                        selected = filterSubjectId == subj.id,
                                        onClick = { filterSubjectId = if (filterSubjectId == subj.id) null else subj.id }
                                    )
                                }
                            }
                        }
                        if (activeTab == 3) {
                            // Year pills: only the years that exist under the current exam + subject
                            // filter, newest first, so a wrong combination can never be picked.
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterPill(
                                    label = "બધા વર્ષ",
                                    selected = filterYear == null,
                                    onClick = { filterYear = null }
                                )
                                pyqYearsForFilter.forEach { year ->
                                    FilterPill(
                                        label = "$year",
                                        selected = filterYear == year,
                                        onClick = { filterYear = if (filterYear == year) null else year }
                                    )
                                }
                            }
                        }
                        if (activeTab == 3) {
                            // Which details to print for every filtered question.
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { pyqFieldPickerOpen = !pyqFieldPickerOpen },
                                color = ext.cardElevated,
                                border = BorderStroke(1.dp, ext.cardBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${if (pyqFieldPickerOpen) "▾" else "▸"} કઈ કઈ વિગતો દેખાય?",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = ext.cyan,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        "${pyqDetailFields.size}/${PyqDetailField.entries.size} પસંદ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textMuted
                                    )
                                }
                            }
                            if (pyqFieldPickerOpen) {
                                // 14 chips wrap onto several lines; the whole filter block scrolls
                                // with the list now, so they can simply flow instead of sitting in a
                                // nested scroll box that swallowed the drag gesture.
                                PyqDetailFieldPicker(
                                    selected = pyqDetailFields,
                                    onToggle = ::togglePyqDetailField,
                                    onSelectAll = {
                                        pyqDetailFieldCsv =
                                            PyqDetailViewLogic.encode(PyqDetailViewLogic.ALL_FIELDS)
                                    },
                                    onClearAll = { pyqDetailFieldCsv = "" }
                                )
                            }
                        }
                        // Multi-select bulk controls (tab3 PYQ list + tab4 local source)
                        if (activeTab == 3 || (activeTab == 4 && pyqSource == "LOCAL")) {
                            // "બધા પસંદ" selects exactly what is visible under the current filters.
                            val selectableQuestions = if (activeTab == 3) pyqFilteredQuestions else state.questions
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterPill(
                                    label = "☑ મલ્ટિ-સિલેક્ટ",
                                    selected = pyqSelectMode,
                                    onClick = {
                                        pyqSelectMode = !pyqSelectMode
                                        if (!pyqSelectMode) {
                                            selectedPyqIds = emptySet()
                                            pyqSelectionInfoOnly = false
                                        }
                                    }
                                )
                                if (pyqSelectMode && selectableQuestions.isNotEmpty()) {
                                    val visibleIds = BulkPyqEditLogic.idsOf(selectableQuestions)
                                    val allSelected = selectedPyqIds.containsAll(visibleIds)
                                    FilterPill(
                                        label = if (allSelected) {
                                            "કોઈ નહીં"
                                        } else {
                                            "બધા પસંદ (${visibleIds.size})"
                                        },
                                        selected = allSelected,
                                        onClick = {
                                            selectedPyqIds = if (allSelected) emptySet() else visibleIds
                                        }
                                    )
                                }
                                // Selection-driven information view: tick any one or more questions
                                // and their complete details are shown (tab 4 jumps here for it).
                                if (selectedPyqIds.isNotEmpty()) {
                                    FilterPill(
                                        label = "👁 પસંદ કરેલા (${selectedPyqIds.size}) ની માહિતી",
                                        selected = pyqSelectionInfoOnly,
                                        onClick = {
                                            pyqSelectionInfoOnly = !pyqSelectionInfoOnly
                                            if (pyqSelectionInfoOnly) activeTab = 3
                                        },
                                        accentColor = ext.cyan,
                                        modifier = Modifier.testTag("pyq_selection_info_pill")
                                    )
                                }
                            }
                        }
                    }
                }
                when (activeTab) {
                    0 -> {
                        val filteredExams = state.exams.filter {
                            searchQuery.isBlank() || it.name.contains(searchQuery, true) || it.shortCode.contains(searchQuery, true)
                        }
                        if (filteredExams.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Default.School,
                                    title = "કોઈ પરીક્ષા મળી નથી",
                                    subtitle = "ઉપર '+' બટનથી નવી પરીક્ષા ઉમેરો.",
                                    actionLabel = "નવી પરીક્ષા ઉમેરો",
                                    onAction = { editingExam = null; showExamEditor = true }
                                )
                            }
                        } else {
                            items(filteredExams, key = { it.id }) { exam ->
                                val subjCount = state.subjects.count { it.examId == exam.id }
                                val pyqCount = state.questions.count {
                                    it.examId == exam.id || it.examName.equals(exam.name, true) || it.examCategory.equals(exam.shortCode, true)
                                }
                                val accent = DateTimeUtils.parseColorHex(exam.colorHex)
                                DarkCard(accentBorder = accent.copy(alpha = 0.45f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(accent)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(exam.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text(
                                                "${exam.shortCode} • $subjCount વિષયો • $pyqCount PYQs" +
                                                    if (exam.examDateIso.isNotBlank()) " • ${exam.examDateIso}" else "",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = ext.textMuted
                                            )
                                            if (exam.description.isNotBlank()) {
                                                Text(exam.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        IconButton(onClick = { onMoveExamOrder(exam, -1) }) {
                                            Icon(Icons.Default.ArrowUpward, contentDescription = "ઉપર ખસેડો", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { onMoveExamOrder(exam, 1) }) {
                                            Icon(Icons.Default.ArrowDownward, contentDescription = "નીચે ખસેડો", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { editingExam = exam; showExamEditor = true }) {
                                            Icon(Icons.Default.Edit, contentDescription = "નામ/માહિતી બદલો", tint = ext.lavenderAccent)
                                        }
                                        IconButton(onClick = { deletingExam = exam }) {
                                            Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", tint = ext.coral)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        val filteredSubjects = state.subjects.filter { s ->
                            (filterExamId == null || s.examId == filterExamId) &&
                                s.matchesSearch(searchQuery)
                        }
                        if (filteredSubjects.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Default.MenuBook,
                                    title = "કોઈ વિષય મળ્યો નથી",
                                    subtitle = "નવો વિષય ઉમેરો અથવા ફિલ્ટર બદલો.",
                                    actionLabel = "નવો વિષય ઉમેરો",
                                    onAction = { editingSubject = null; showSubjectEditor = true }
                                )
                            }
                        } else {
                            items(filteredSubjects, key = { it.id }) { subject ->
                                val linkedExam = subject.examId?.let { examMap[it]?.name } ?: "સામાન્ય"
                                val mCount = state.microthemes.count { it.subjectId == subject.id }
                                val qCount = state.questions.count { it.subjectId == subject.id }
                                val accent = DateTimeUtils.parseColorHex(subject.colorHex)
                                DarkCard(onClick = { onOpenSubjectDetail(subject.id) }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(accent)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(subject.gujaratiName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text(
                                                "${subject.paperTag.ifBlank { linkedExam }} • $linkedExam • $mCount માઇક્રોથીમ • $qCount PYQs",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = ext.textMuted
                                            )
                                        }
                                        IconButton(onClick = { onMoveSubjectOrder(subject, -1) }) {
                                            Icon(Icons.Default.ArrowUpward, contentDescription = "ઉપર ખસેડો", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { onMoveSubjectOrder(subject, 1) }) {
                                            Icon(Icons.Default.ArrowDownward, contentDescription = "નીચે ખસેડો", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { editingSubject = subject; showSubjectEditor = true }) {
                                            Icon(Icons.Default.Edit, contentDescription = "નામ/પરીક્ષા બદલો", tint = ext.lavenderAccent)
                                        }
                                        IconButton(onClick = { deletingSubject = subject }) {
                                            Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", tint = ext.coral)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        val filteredMicros = state.microthemes.filter { m ->
                            (filterSubjectId == null || m.subjectId == filterSubjectId) &&
                                m.matchesSearch(searchQuery)
                        }
                        if (filteredMicros.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Default.Category,
                                    title = "કોઈ માઇક્રોથીમ મળી નથી",
                                    subtitle = "નવી માઇક્રોથીમ ઉમેરી શકો છો.",
                                    actionLabel = "માઇક્રોથીમ ઉમેરો",
                                    onAction = { editingMicro = null; showMicroEditor = true }
                                )
                            }
                        } else {
                            items(filteredMicros, key = { it.id }) { micro ->
                                val subj = subjectMap[micro.subjectId]
                                val linkedCount = linksByMicro[micro.id] ?: 0
                                DarkCard(onClick = { onOpenMicrothemeDetail(micro.id) }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(micro.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "${subj?.gujaratiName ?: "વિષય"} • $linkedCount PYQs • Historical: ${micro.historicalQuestionCount}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ext.textMuted
                                            )
                                        }
                                        IconButton(onClick = { editingMicro = micro; showMicroEditor = true }) {
                                            Icon(Icons.Default.Edit, contentDescription = "નામ બદલો", tint = ext.lavenderAccent)
                                        }
                                        IconButton(onClick = { movingMicro = micro }) {
                                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "વિષય બદલો", tint = ext.cyan)
                                        }
                                        IconButton(onClick = { deletingMicro = micro }) {
                                            Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", tint = ext.coral)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    3 -> {
                        // Exam + year + subject + search (computed once at the top of the
                        // screen) — unless the user asked to see exactly the questions they
                        // ticked, in which case only those are listed, whatever the filters say.
                        val selectionInfoActive = pyqSelectionInfoOnly && selectedPyqIds.isNotEmpty()
                        val filteredQuestions = if (selectionInfoActive) {
                            PyqDetailViewLogic.selectedQuestions(state.questions, selectedPyqIds, true)
                        } else {
                            pyqFilteredQuestions
                        }
                        // In the selection view an empty field picker still means "show it all":
                        // the whole point of ticking a question is to read its record.
                        val detailFields = PyqDetailViewLogic.effectiveFields(
                            selected = pyqDetailFields,
                            selectionInfoActive = selectionInfoActive
                        )
                        if (filteredQuestions.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Default.Quiz,
                                    title = "કોઈ PYQ પ્રશ્ન મળ્યો નથી",
                                    subtitle = "'+' બટનથી નવો PYQ ઉમેરો અથવા ફિલ્ટર બદલો.",
                                    actionLabel = "નવો PYQ ઉમેરો",
                                    onAction = { editingPyq = null; showPyqEditor = true }
                                )
                            }
                        } else {
                            // Summary of what the filters / selection + detail picker produced.
                            item {
                                DarkCard(elevated = true, accentBorder = ext.cyan.copy(alpha = 0.5f)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            if (selectionInfoActive) {
                                                "પસંદ કરેલા ${filteredQuestions.size} પ્રશ્નોની પૂરી માહિતી"
                                            } else {
                                                "${filteredQuestions.size} પ્રશ્નો • ${detailFields.size} વિગતો દેખાય છે"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = ext.cyan
                                        )
                                        Text(
                                            "પસંદ કરેલી વિગતો: " +
                                                PyqDetailViewLogic.fieldsToRender(detailFields)
                                                    .joinToString(" • ") { it.label },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.textMuted
                                        )
                                        Text(
                                            if (selectionInfoActive) {
                                                "આ યાદીમાં ફક્ત તમે ☑ થી પસંદ કરેલા પ્રશ્નો છે — ફિલ્ટર બદલો તો પણ."
                                            } else {
                                                "પરીક્ષા + વર્ષ + વિષય ફિલ્ટર બદલો તો આ યાદી તરત બદલાય છે."
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.textMuted
                                        )
                                        if (selectionInfoActive) {
                                            Row(
                                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                FilterPill(
                                                    label = "✕ માહિતી વ્યૂ બંધ કરો",
                                                    selected = false,
                                                    onClick = { pyqSelectionInfoOnly = false },
                                                    accentColor = ext.cyan
                                                )
                                                FilterPill(
                                                    label = "બધાની માહિતી (${pyqFilteredQuestions.size})",
                                                    selected = false,
                                                    onClick = {
                                                        pyqSelectionInfoOnly = false
                                                        selectedPyqIds = emptySet()
                                                    },
                                                    accentColor = ext.cyan
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            items(filteredQuestions, key = { it.id }) { q ->
                                val subjName = q.subjectId?.let { subjectMap[it]?.gujaratiName } ?: "સામાન્ય"
                                val exLabel = q.examName.ifBlank { q.examCategory }
                                val isSelectedRow = q.id in selectedPyqIds
                                val microNames = linksByQuestion[q.id].orEmpty()
                                    .mapNotNull { mId -> microMap[mId]?.name }
                                val onToggleRow: () -> Unit = {
                                    selectedPyqIds =
                                        if (isSelectedRow) selectedPyqIds - q.id else selectedPyqIds + q.id
                                }
                                val onRowClick: () -> Unit = {
                                    if (pyqSelectMode) onToggleRow() else onOpenPyqDetail(q.id)
                                }
                                if (detailFields.isNotEmpty()) {
                                    // Detail view: every ticked field is printed in full for
                                    // every question in this list (filtered, or the ticked set).
                                    PyqDetailCard(
                                        question = q,
                                        examLabel = exLabel,
                                        subjectLabel = subjName,
                                        microthemeNames = microNames,
                                        fields = detailFields,
                                        isSelected = isSelectedRow,
                                        selectMode = pyqSelectMode,
                                        onToggleSelect = onToggleRow,
                                        onClick = onRowClick,
                                        onEdit = { editingPyq = q; showPyqEditor = true },
                                        onMove = { movingPyq = q },
                                        onDelete = { deletingPyq = q }
                                    )
                                } else {
                                    // Nothing ticked: fall back to the compact two-line row.
                                    val metaExtras = listOfNotNull(
                                        q.topicName.takeIf { it.isNotBlank() },
                                        linksByQuestion[q.id].orEmpty()
                                            .mapNotNull { mId -> microMap[mId]?.name }
                                            .take(2)
                                            .joinToString(", ")
                                            .takeIf { it.isNotBlank() }
                                    ).joinToString(" • ")
                                    DarkCard(
                                        onClick = {
                                            if (pyqSelectMode) {
                                                selectedPyqIds =
                                                    if (isSelectedRow) selectedPyqIds - q.id else selectedPyqIds + q.id
                                            } else {
                                                onOpenPyqDetail(q.id)
                                            }
                                        },
                                        accentBorder = if (isSelectedRow) ext.cyan.copy(alpha = 0.7f) else null
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (pyqSelectMode) {
                                                Checkbox(
                                                    checked = isSelectedRow,
                                                    onCheckedChange = {
                                                        selectedPyqIds =
                                                            if (isSelectedRow) selectedPyqIds - q.id else selectedPyqIds + q.id
                                                    }
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    "$exLabel ${if (q.examYear > 0) q.examYear else ""} • $subjName",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = ext.lavenderAccent,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    q.questionText.ifBlank { "[ફોટો પ્રશ્ન]" },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (metaExtras.isNotBlank()) {
                                                    Text(
                                                        metaExtras,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = ext.textMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            if (!pyqSelectMode) {
                                                IconButton(onClick = { editingPyq = q; showPyqEditor = true }) {
                                                    Icon(Icons.Default.Edit, contentDescription = "સંપાદિત કરો", tint = ext.lavenderAccent)
                                                }
                                                IconButton(onClick = { movingPyq = q }) {
                                                    Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "ખસેડો/લિંક બદલો", tint = ext.cyan)
                                                }
                                                IconButton(onClick = { deletingPyq = q }) {
                                                    Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", tint = ext.coral)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    4 -> {
                        val matchesQ: (String) -> Boolean = { s ->
                            searchQuery.isBlank() || s.contains(searchQuery, true)
                        }

                        // ---- overview header ----
                        item {
                            DarkCard(elevated = true, accentBorder = ext.cyan.copy(alpha = 0.5f)) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("બધું — એક જગ્યાએ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ext.cyan)
                                    Text(
                                        "એપનાં કોઈપણ સ્થળના પ્રશ્નો અને કન્ટેન્ટ — એડિટ • ખસેડો • ડિલીટ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textMuted
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        EverythingStatPill("પરીક્ષા", state.exams.size, ext.gold)
                                        EverythingStatPill("વર્ષ", groupPyqsByExamYear(state.questions).size, ext.cyan)
                                        EverythingStatPill("વિષય", state.subjects.size, ext.emerald)
                                        EverythingStatPill("માઇક્રો", state.microthemes.size, ext.pink)
                                        EverythingStatPill("ટોપિક", topics.size, ext.lavenderAccent)
                                        EverythingStatPill("PYQ", state.questions.size + cloudMainsPyqs.size + mainsAnswers.size, ext.coral)
                                        EverythingStatPill("અન્ય", state.omrSheets.size + currentAffairs.size, ext.brightViolet)
                                    }
                                }
                            }
                        }

                        fun sectionHeader(id: String, title: String, count: Int) {
                            val collapsed = id in collapsedSections
                            item {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            collapsedSections =
                                                if (collapsed) collapsedSections - id else collapsedSections + id
                                        },
                                    color = ext.cardSurface
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "${if (collapsed) "▸" else "▾"} $title",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = ext.lavenderAccent
                                        )
                                        Text("$count", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = ext.cyan)
                                    }
                                }
                            }
                        }

                        fun loadMoreItem(shown: Int, total: Int) {
                            if (total > shown) {
                                item {
                                    TextButton(onClick = { everythingLimit += 50 }, modifier = Modifier.fillMaxWidth()) {
                                        Text("વધુ બતાવો (${total - shown} બાકી) →", color = ext.cyan, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        // ---- 1. Exams ----
                        sectionHeader("exams", "બધી પરીક્ષા", state.exams.size)
                        if ("exams" !in collapsedSections) {
                            val rows = state.exams.filter { matchesQ(it.name) || matchesQ(it.shortCode) }
                            items(rows, key = { "ex_${it.id}" }) { exam ->
                                val accent = DateTimeUtils.parseColorHex(exam.colorHex)
                                DarkCard(accentBorder = accent.copy(alpha = 0.45f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(accent))
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(exam.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${exam.shortCode} • ${state.subjects.count { it.examId == exam.id }} વિષય",
                                                style = MaterialTheme.typography.labelSmall, color = ext.textMuted
                                            )
                                        }
                                        IconButton(onClick = { onMoveExamOrder(exam, -1) }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.ArrowUpward, contentDescription = "ઉપર", modifier = Modifier.size(16.dp), tint = ext.textMuted)
                                        }
                                        IconButton(onClick = { onMoveExamOrder(exam, 1) }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.ArrowDownward, contentDescription = "નીચે", modifier = Modifier.size(16.dp), tint = ext.textMuted)
                                        }
                                        IconButton(onClick = { editingExam = exam; showExamEditor = true }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Edit, contentDescription = "એડિટ", modifier = Modifier.size(16.dp), tint = ext.lavenderAccent)
                                        }
                                        IconButton(onClick = { deletingExam = exam }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", modifier = Modifier.size(16.dp), tint = ext.coral)
                                        }
                                    }
                                }
                            }
                        }

                        // ---- 2. Years ----
                        val yearGroups = groupPyqsByExamYear(state.questions)
                        sectionHeader("years", "બધા વર્ષ", yearGroups.size)
                        if ("years" !in collapsedSections) {
                            if (yearGroups.isEmpty()) {
                                item { Text("કોઈ વર્ષવાર PYQ નથી", style = MaterialTheme.typography.bodySmall, color = ext.textMuted) }
                            }
                            items(yearGroups, key = { "yr_${it.first}" }) { (year, count) ->
                                DarkCard {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("$year", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = ext.gold)
                                            Text("$count સ્થાનિક PYQ", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                                        }
                                        IconButton(
                                            onClick = { filterYear = year; activeTab = 3 },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(Icons.Default.Search, contentDescription = "જુઓ", modifier = Modifier.size(16.dp), tint = ext.cyan)
                                        }
                                        IconButton(onClick = { movingYear = year to count }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "ખસેડો", modifier = Modifier.size(16.dp), tint = ext.lavenderAccent)
                                        }
                                        IconButton(onClick = { deletingYear = year }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", modifier = Modifier.size(16.dp), tint = ext.coral)
                                        }
                                    }
                                }
                            }
                        }

                        // ---- 3. Subjects ----
                        sectionHeader("subjects", "બધા વિષયો", state.subjects.size)
                        if ("subjects" !in collapsedSections) {
                            val rows = state.subjects.filter { it.matchesSearch(searchQuery) }
                            items(rows, key = { "sub_${it.id}" }) { subject ->
                                DarkCard(onClick = { onOpenSubjectDetail(subject.id) }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(DateTimeUtils.parseColorHex(subject.colorHex)))
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(subject.gujaratiName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${state.microthemes.count { it.subjectId == subject.id }} માઇક્રો • ${state.questions.count { it.subjectId == subject.id }} PYQ",
                                                style = MaterialTheme.typography.labelSmall, color = ext.textMuted
                                            )
                                        }
                                        IconButton(onClick = { onMoveSubjectOrder(subject, -1) }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.ArrowUpward, contentDescription = "ઉપર", modifier = Modifier.size(16.dp), tint = ext.textMuted)
                                        }
                                        IconButton(onClick = { onMoveSubjectOrder(subject, 1) }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.ArrowDownward, contentDescription = "નીચે", modifier = Modifier.size(16.dp), tint = ext.textMuted)
                                        }
                                        IconButton(onClick = { editingSubject = subject; showSubjectEditor = true }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Edit, contentDescription = "એડિટ", modifier = Modifier.size(16.dp), tint = ext.lavenderAccent)
                                        }
                                        IconButton(onClick = { deletingSubject = subject }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", modifier = Modifier.size(16.dp), tint = ext.coral)
                                        }
                                    }
                                }
                            }
                        }

                        // ---- 4. Microthemes ----
                        sectionHeader("micros", "બધી માઇક્રોથીમ", state.microthemes.size)
                        if ("micros" !in collapsedSections) {
                            val rows = state.microthemes.filter { it.matchesSearch(searchQuery) }
                            items(rows, key = { "mic_${it.id}" }) { micro ->
                                DarkCard(onClick = { onOpenMicrothemeDetail(micro.id) }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(micro.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${subjectMap[micro.subjectId]?.gujaratiName ?: "વિષય"} • ${linksByMicro[micro.id] ?: 0} લિંક",
                                                style = MaterialTheme.typography.labelSmall, color = ext.textMuted
                                            )
                                        }
                                        IconButton(onClick = { editingMicro = micro; showMicroEditor = true }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Edit, contentDescription = "એડિટ", modifier = Modifier.size(16.dp), tint = ext.lavenderAccent)
                                        }
                                        IconButton(onClick = { movingMicro = micro }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "ખસેડો", modifier = Modifier.size(16.dp), tint = ext.cyan)
                                        }
                                        IconButton(onClick = { deletingMicro = micro }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", modifier = Modifier.size(16.dp), tint = ext.coral)
                                        }
                                    }
                                }
                            }
                        }

                        // ---- 5. Topics ----
                        sectionHeader("topics", "બધા ટોપિક", topics.size)
                        if ("topics" !in collapsedSections) {
                            val rows = topics.filter { searchQuery.isBlank() || it.name.contains(searchQuery, true) }
                            if (rows.isEmpty()) {
                                item {
                                    TextButton(onClick = { editingTopic = null; showTopicEditor = true }) {
                                        Text("+ નવો ટોપિક ઉમેરો", color = ext.cyan)
                                    }
                                }
                            }
                            items(rows, key = { "top_${it.id}" }) { topic ->
                                DarkCard {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(topic.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                subjectMap[topic.subjectId]?.gujaratiName ?: subjectMap[topic.subjectId]?.name ?: "વિષય",
                                                style = MaterialTheme.typography.labelSmall, color = ext.textMuted
                                            )
                                        }
                                        IconButton(onClick = { editingTopic = topic; showTopicEditor = true }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Edit, contentDescription = "એડિટ", modifier = Modifier.size(16.dp), tint = ext.lavenderAccent)
                                        }
                                        IconButton(onClick = { movingTopic = topic }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "ખસેડો", modifier = Modifier.size(16.dp), tint = ext.cyan)
                                        }
                                        IconButton(onClick = { deletingTopic = topic }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", modifier = Modifier.size(16.dp), tint = ext.coral)
                                        }
                                    }
                                }
                            }
                        }

                        // ---- 6. All questions (anywhere in the app) ----
                        val totalQuestions = state.questions.size + cloudMainsPyqs.size + mainsAnswers.size
                        sectionHeader("questions", "બધા PYQ (એપમાંકોઈપણ જગ્યાએ)", totalQuestions)
                        if ("questions" !in collapsedSections) {
                            item {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterPill("સ્થાનિક (${state.questions.size})", pyqSource == "LOCAL", { pyqSource = "LOCAL" })
                                    FilterPill("મેઇન્સ PYQ (${cloudMainsPyqs.size})", pyqSource == "MAINS_CLOUD", { pyqSource = "MAINS_CLOUD" })
                                    FilterPill("મેઇન્સ જવાબ (${mainsAnswers.size})", pyqSource == "MAINS_ANSWER", { pyqSource = "MAINS_ANSWER" })
                                }
                            }
                            when (pyqSource) {
                                "LOCAL" -> {
                                    val rows = state.questions.filter { q ->
                                        (searchQuery.isBlank() || q.questionText.contains(searchQuery, true) ||
                                            q.examYear.toString().contains(searchQuery)) &&
                                            (filterYear == null || q.examYear == filterYear)
                                    }
                                    items(rows.take(everythingLimit), key = { "q_${it.id}" }) { q ->
                                        val metaExtras = listOfNotNull(
                                            q.topicName.takeIf { it.isNotBlank() },
                                            linksByQuestion[q.id].orEmpty()
                                                .mapNotNull { mId -> microMap[mId]?.name }
                                                .take(2)
                                                .joinToString(", ")
                                                .takeIf { it.isNotBlank() }
                                        ).joinToString(" • ")
                                        EverythingLocalPyqRow(
                                            q = q,
                                            subjectName = q.subjectId?.let { subjectMap[it]?.gujaratiName } ?: "સામાન્ય",
                                            ext = ext,
                                            selectionMode = pyqSelectMode,
                                            isSelected = q.id in selectedPyqIds,
                                            meta = metaExtras,
                                            onToggleSelect = {
                                                selectedPyqIds =
                                                    if (q.id in selectedPyqIds) selectedPyqIds - q.id
                                                    else selectedPyqIds + q.id
                                            },
                                            onOpen = { onOpenPyqDetail(q.id) },
                                            onEdit = { editingPyq = q; showPyqEditor = true },
                                            onMove = { movingPyq = q },
                                            onDelete = { deletingPyq = q }
                                        )
                                    }
                                    loadMoreItem(rows.size.coerceAtMost(everythingLimit), rows.size)
                                }
                                "MAINS_CLOUD" -> {
                                    val rows = cloudMainsPyqs.filter { p ->
                                        searchQuery.isBlank() || p.questionText.contains(searchQuery, true) ||
                                            p.topic.contains(searchQuery, true)
                                    }
                                    items(rows.take(everythingLimit), key = { "cq_${it.id}" }) { pyq ->
                                        DarkCard {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        "${pyq.paperType} • ${pyq.year} • ${pyq.topic}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = ext.cyan, fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        pyq.questionText,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        maxLines = 2, overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (isCloudAdmin) {
                                                    IconButton(onClick = { editingCloudPyq = pyq }, modifier = Modifier.size(30.dp)) {
                                                        Icon(Icons.Default.Edit, contentDescription = "એડિટ", modifier = Modifier.size(16.dp), tint = ext.lavenderAccent)
                                                    }
                                                    IconButton(onClick = { movingCloudPyq = pyq }, modifier = Modifier.size(30.dp)) {
                                                        Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "ખસેડો", modifier = Modifier.size(16.dp), tint = ext.cyan)
                                                    }
                                                    IconButton(onClick = { deletingCloudPyq = pyq }, modifier = Modifier.size(30.dp)) {
                                                        Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", modifier = Modifier.size(16.dp), tint = ext.coral)
                                                    }
                                                } else {
                                                    Text("વાંચો માત્ર", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                                                }
                                            }
                                        }
                                    }
                                    loadMoreItem(rows.size.coerceAtMost(everythingLimit), rows.size)
                                }
                                else -> {
                                    val rows = mainsAnswers.filter { a ->
                                        searchQuery.isBlank() || a.questionPrompt.contains(searchQuery, true)
                                    }
                                    items(rows.take(everythingLimit), key = { "ma_${it.id}" }) { ans ->
                                        DarkCard {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        "${ans.paperType} • ${ans.writingDateIso} • ${ans.wordCount} શબ્દો",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (ans.isDraft) ext.gold else ext.emerald,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        ans.questionPrompt.ifBlank { "શીર્ષક વિનાનો પ્રશ્ન" },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        maxLines = 2, overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                IconButton(onClick = { editingMainsAns = ans }, modifier = Modifier.size(30.dp)) {
                                                    Icon(Icons.Default.Edit, contentDescription = "એડિટ", modifier = Modifier.size(16.dp), tint = ext.lavenderAccent)
                                                }
                                                IconButton(onClick = { movingMainsAns = ans }, modifier = Modifier.size(30.dp)) {
                                                    Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "પેપર બદલો", modifier = Modifier.size(16.dp), tint = ext.cyan)
                                                }
                                                IconButton(onClick = { deletingMainsAns = ans }, modifier = Modifier.size(30.dp)) {
                                                    Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", modifier = Modifier.size(16.dp), tint = ext.coral)
                                                }
                                            }
                                        }
                                    }
                                    loadMoreItem(rows.size.coerceAtMost(everythingLimit), rows.size)
                                }
                            }
                        }

                        // ---- 7. Others ----
                        sectionHeader("others", "અન્ય", state.omrSheets.size + currentAffairs.size)
                        if ("others" !in collapsedSections) {
                            if (state.omrSheets.isEmpty() && currentAffairs.isEmpty()) {
                                item { Text("અન્ય કન્ટેન્ટ નથી", style = MaterialTheme.typography.bodySmall, color = ext.textMuted) }
                            }
                            items(state.omrSheets.filter { searchQuery.isBlank() || it.title.contains(searchQuery, true) }, key = { "omr_${it.id}" }) { sheet ->
                                DarkCard {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Quiz, contentDescription = null, tint = ext.gold, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(sheet.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("OMR શીટ • ${sheet.questionCount} પ્રશ્નો", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                                        }
                                        IconButton(onClick = { onOpenOmrSheet(sheet.id) }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Search, contentDescription = "ખોલો", modifier = Modifier.size(16.dp), tint = ext.cyan)
                                        }
                                        IconButton(onClick = { deletingOmr = sheet }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", modifier = Modifier.size(16.dp), tint = ext.coral)
                                        }
                                    }
                                }
                            }
                            items(currentAffairs.filter { searchQuery.isBlank() || it.title.contains(searchQuery, true) }, key = { "ca_${it.id}" }) { ca ->
                                DarkCard {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(ca.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("કરંટ અફેર્સ • ${ca.dateIso}", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                                        }
                                        IconButton(onClick = { editingCa = ca }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Edit, contentDescription = "એડિટ", modifier = Modifier.size(16.dp), tint = ext.lavenderAccent)
                                        }
                                        IconButton(onClick = { deletingCa = ca }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", modifier = Modifier.size(16.dp), tint = ext.coral)
                                        }
                                    }
                                }
                            }
                        }

                        item { Spacer(Modifier.height(24.dp)) }
                    }
                }
            }
        }
    }

    if (showExamEditor) {
        ExamEditorDialog(
            initial = editingExam,
            onDismiss = { showExamEditor = false },
            onSave = onSaveExam
        )
    }
    deletingExam?.let { ex ->
        ExamDeleteDialog(
            exam = ex,
            otherExams = state.exams.filter { it.id != ex.id },
            onDismiss = { deletingExam = null },
            onConfirmDelete = { moveTo -> onDeleteExam(ex, moveTo) }
        )
    }

    if (showSubjectEditor) {
        SubjectEditorDialog(
            initial = editingSubject,
            exams = state.exams,
            defaultExamId = filterExamId,
            onDismiss = { showSubjectEditor = false },
            onSave = onSaveSubject
        )
    }
    deletingSubject?.let { s ->
        SubjectDeleteDialog(
            subject = s,
            otherSubjects = state.subjects.filter { it.id != s.id },
            onDismiss = { deletingSubject = null },
            onConfirmDelete = { moveTo -> onDeleteSubject(s, moveTo) }
        )
    }

    if (showMicroEditor) {
        MicrothemeEditorDialog(
            initial = editingMicro,
            subjects = state.subjects,
            defaultSubjectId = filterSubjectId ?: state.subjects.firstOrNull()?.id ?: 1L,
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
    movingMicro?.let { m ->
        MicrothemeMoveDialog(
            microtheme = m,
            subjects = state.subjects,
            onDismiss = { movingMicro = null },
            onConfirmMove = { toSubj, alsoPyq -> onMoveMicrotheme(m, toSubj, alsoPyq) }
        )
    }
    deletingMicro?.let { m ->
        MicrothemeDeleteDialog(
            microtheme = m,
            otherMicrothemes = state.microthemes.filter { it.id != m.id },
            subjects = state.subjects,
            onDismiss = { deletingMicro = null },
            onConfirmDelete = { moveLinksTo -> onDeleteMicrotheme(m, moveLinksTo) }
        )
    }

    if (showPyqEditor) {
        PyqEditorDialog(
            initial = editingPyq,
            exams = state.exams,
            subjects = state.subjects,
            microthemes = state.microthemes,
            initialLinkedMicroIds = editingPyq?.let { linksByQuestion[it.id].orEmpty() }.orEmpty(),
            known = remember(state.questions) { com.example.ui.components.PyqEditorKnownOptions.from(state.questions) },
            defaultSubjectId = filterSubjectId,
            defaultExamId = filterExamId,
            onDismiss = { showPyqEditor = false },
            onSave = onSaveFullPyq
        )
    }
    movingPyq?.let { q ->
        PyqMoveDialog(
            question = q,
            exams = state.exams,
            subjects = state.subjects,
            microthemes = state.microthemes,
            linkedMicroIds = linksByQuestion[q.id].orEmpty(),
            onDismiss = { movingPyq = null },
            onConfirmMove = { exId, subId, pair -> onMovePyq(q.id, exId, subId, pair) }
        )
    }
    deletingPyq?.let { q ->
        ConfirmDeleteDialog(
            title = "PYQ પ્રશ્ન ડિલીટ કરો?",
            message = "શું તમે આ PYQ પ્રશ્ન અને તેની લિંક્સ કાયમી રીતે ડિલીટ કરવા માંગો છો?",
            onDismiss = { deletingPyq = null },
            onConfirm = { onDeletePyq(q) }
        )
    }
    if (showDeleteAllPyqsConfirm) {
        ConfirmDeleteDialog(
            title = "બધા PYQs ડિલીટ કરો?",
            message = "શું તમે એપમાંથી બધા ${state.questions.size} PYQ પ્રશ્નો કાયમી રીતે ડિલીટ કરવા માંગો છો?",
            onDismiss = { showDeleteAllPyqsConfirm = false },
            onConfirm = {
                onDeleteAllPyqs()
                showDeleteAllPyqsConfirm = false
            }
        )
    }

    // ---- Everything tab: Topics ----
    if (showTopicEditor) {
        TopicEditorDialog(
            initial = editingTopic,
            subjects = state.subjects,
            defaultSubjectId = filterSubjectId,
            onDismiss = { showTopicEditor = false },
            onSave = onSaveTopic
        )
    }
    movingTopic?.let { topic ->
        TopicMoveDialog(
            topic = topic,
            subjects = state.subjects,
            onDismiss = { movingTopic = null },
            onConfirmMove = { targetId -> onMoveTopic(topic, targetId) }
        )
    }
    deletingTopic?.let { topic ->
        ConfirmDeleteDialog(
            title = "ટોપિક ડિલીટ કરો?",
            message = "\"${topic.name}\" કાયમી રીતે ડિલીટ થશે.",
            onDismiss = { deletingTopic = null },
            onConfirm = { onDeleteTopic(topic) }
        )
    }

    // ---- Everything tab: Mains answers ----
    editingMainsAns?.let { ans ->
        MainsAnswerEditorDialog(
            initial = ans,
            papers = listOf("GS1", "GS2", "GS3", "GS4", "ESSAY", "OPTIONAL"),
            onDismiss = { editingMainsAns = null },
            onSave = onSaveMainsAnswer
        )
    }
    movingMainsAns?.let { ans ->
        PaperPickerDialog(
            title = "જવાબ બીજા પેપરમાં ખસેડો",
            papers = listOf("GS1", "GS2", "GS3", "GS4", "ESSAY", "OPTIONAL"),
            current = ans.paperType,
            onDismiss = { movingMainsAns = null },
            onConfirm = { newPaper -> onSaveMainsAnswer(ans.copy(paperType = newPaper)) }
        )
    }
    deletingMainsAns?.let { ans ->
        ConfirmDeleteDialog(
            title = "મેઇન્સ પ્રશ્ન/જવાબ ડિલીટ કરો?",
            message = "\"${ans.questionPrompt.take(60)}\" કાયમી રીતે ડિલીટ થશે.",
            onDismiss = { deletingMainsAns = null },
            onConfirm = { onDeleteMainsAnswer(ans) }
        )
    }

    // ---- Everything tab: Cloud (official) Mains PYQs ----
    editingCloudPyq?.let { pyq ->
        MainsPyqEditorDialog(
            initial = pyq,
            onDismiss = { editingCloudPyq = null },
            onSave = onSaveCloudMainsPyq
        )
    }
    movingCloudPyq?.let { pyq ->
        PaperPickerDialog(
            title = "Mains PYQ પેપર બદલો",
            papers = listOf("GS1", "GS2", "GS3", "GS4", "ESSAY"),
            current = pyq.paperType,
            onDismiss = { movingCloudPyq = null },
            onConfirm = { newPaper -> onSaveCloudMainsPyq(pyq.copy(paperType = newPaper)) }
        )
    }
    deletingCloudPyq?.let { pyq ->
        ConfirmDeleteDialog(
            title = "Mains PYQ ડિલીટ કરો?",
            message = "\"${pyq.questionText.take(70)}\" — હવે આ PYQ બીજીવાર દેખાશે નહીં.",
            onDismiss = { deletingCloudPyq = null },
            onConfirm = { onDeleteCloudMainsPyq(pyq.id) }
        )
    }

    // ---- Everything tab: Year bulk ops ----
    movingYear?.let { (year, count) ->
        YearMoveDialog(
            fromYear = year,
            questionCount = count,
            onDismiss = { movingYear = null },
            onConfirm = { newYear -> onMovePyqsExamYear(year, newYear) }
        )
    }
    deletingYear?.let { year ->
        ConfirmDeleteDialog(
            title = "વર્ષ $year ના બધા PYQ ડિલીટ?",
            message = "આ $year ના તમામ સ્થાનિક PYQ અને તેમની લિંક્સ કાયમી રીતે ડિલીટ થશે.",
            onDismiss = { deletingYear = null },
            onConfirm = { onDeletePyqsByYear(year) }
        )
    }

    // ---- Everything tab: OMR + Current Affairs ----
    deletingOmr?.let { sheet ->
        ConfirmDeleteDialog(
            title = "OMR શીટ ડિલીટ?",
            message = "\"${sheet.title}\" કાયમી રીતે ડિલીટ થશે.",
            onDismiss = { deletingOmr = null },
            onConfirm = { onDeleteOmrSheet(sheet) }
        )
    }
    editingCa?.let { ca ->
        CurrentAffairEditorDialog(
            initial = ca,
            onDismiss = { editingCa = null },
            onSave = onSaveCurrentAffair
        )
    }
    deletingCa?.let { ca ->
        ConfirmDeleteDialog(
            title = "કરંટ અફેર્સ નોંધ ડિલીટ?",
            message = "\"${ca.title}\" કાયમી રીતે ડિલીટ થશે.",
            onDismiss = { deletingCa = null },
            onConfirm = { onDeleteCurrentAffair(ca) }
        )
    }

    // ---- Multi-select bulk actions (local PYQs) ----
    if (showBulkPyqDelete) {
        ConfirmDeleteDialog(
            title = "${selectedPyqIds.size} પ્રશ્ન ડિલીટ?",
            message = "પસંદ કરેલા બધા ${selectedPyqIds.size} PYQ અને તેમની લિંક્સ કાયમી રીતે ડિલીટ થશે.",
            onDismiss = { showBulkPyqDelete = false },
            onConfirm = {
                onDeletePyqsByIds(selectedPyqIds.toList())
                selectedPyqIds = emptySet()
                pyqSelectMode = false
                showBulkPyqDelete = false
            }
        )
    }
    if (showBulkPyqMove) {
        BulkPyqMoveDialog(
            exams = state.exams,
            subjects = state.subjects,
            count = selectedPyqIds.size,
            onDismiss = { showBulkPyqMove = false },
            onConfirm = { exId, subId ->
                state.questions.filter { it.id in selectedPyqIds }.forEach { q ->
                    onMovePyq(q.id, exId, subId, null)
                }
            }
        )
    }
    if (showBulkPyqEdit) {
        BulkPyqEditDialog(
            count = selectedPyqIds.size,
            exams = state.exams,
            subjects = state.subjects,
            microthemes = state.microthemes,
            onDismiss = { showBulkPyqEdit = false },
            onConfirm = { patch ->
                // One patch, applied to every selected question: "select all → change once →
                // every selected record changes", including its microtheme links.
                state.questions.filter { it.id in selectedPyqIds }.forEach { q ->
                    val currentMicros = linksByQuestion[q.id].orEmpty()
                    val desiredMicros = BulkPyqEditLogic.microthemeIds(currentMicros, patch)
                    onSaveFullPyq(BulkPyqEditLogic.apply(q, patch), desiredMicros)
                }
            }
        )
    }
}

/** Pure helper: PYQ counts grouped by exam year, newest first (testable). */
fun groupPyqsByExamYear(pyqs: List<PyqQuestionEntity>): List<Pair<Int, Int>> =
    pyqs.filter { it.examYear > 0 }
        .groupBy { it.examYear }
        .map { (year, list) -> year to list.size }
        .sortedByDescending { it.first }

@Composable
private fun EverythingStatPill(label: String, count: Int, tint: Color) {
    val ext = LocalUpscColors.current
    Surface(
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.5f))
    ) {
        Text(
            "$label $count",
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = tint
        )
    }
}

@Composable
private fun EverythingLocalPyqRow(
    q: PyqQuestionEntity,
    subjectName: String,
    ext: com.example.ui.theme.UpscExtendedColors,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    meta: String = "",
    onToggleSelect: () -> Unit = {},
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    DarkCard(
        onClick = { if (selectionMode) onToggleSelect() else onOpen() },
        accentBorder = if (isSelected) ext.cyan.copy(alpha = 0.7f) else null
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selectionMode) {
                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "${q.examName.ifBlank { q.examCategory }} ${if (q.examYear > 0) q.examYear else ""} • $subjectName",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.lavenderAccent,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    q.questionText.ifBlank { "[ફોટોપ્રશ્ન]" },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (meta.isNotBlank()) {
                    Text(
                        meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!selectionMode) {
                IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "એડિટ", modifier = Modifier.size(16.dp), tint = ext.lavenderAccent)
                }
                IconButton(onClick = onMove, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "ખસેડો", modifier = Modifier.size(16.dp), tint = ext.cyan)
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", modifier = Modifier.size(16.dp), tint = ext.coral)
                }
            }
        }
    }
}

/**
 * Chip grid of every detail the PYQ tab can print.
 *
 * Kept separate from the filter row so it can wrap onto as many lines as it needs (14 fields)
 * without pushing the question list off screen, and so the "બધું / કોઈ નહીં" shortcuts sit
 * right above the field chips they act on.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PyqDetailFieldPicker(
    selected: Set<PyqDetailField>,
    onToggle: (PyqDetailField) -> Unit,
    onSelectAll: () -> Unit,
    onClearAll: () -> Unit
) {
    val ext = LocalUpscColors.current
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pyq_detail_field_picker"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterPill(
            label = "બધું પસંદ",
            selected = selected.size == PyqDetailField.entries.size,
            onClick = onSelectAll,
            accentColor = ext.cyan
        )
        FilterPill(
            label = "કોઈ નહીં",
            selected = selected.isEmpty(),
            onClick = onClearAll,
            accentColor = ext.cyan
        )
        PyqDetailField.entries.forEach { field ->
            FilterPill(
                label = field.label,
                selected = field in selected,
                onClick = { onToggle(field) },
                accentColor = ext.cyan,
                modifier = Modifier.testTag("pyq_detail_field_${field.name}")
            )
        }
    }
}

/**
 * One labelled, untruncated value inside [PyqDetailCard].
 *
 * Tapping it opens the normal editor for that question, so every detail shown here can be
 * changed directly from this view (the pencil in the card does the same thing).
 */
@Composable
private fun DetailFieldRow(label: String, value: String, onClick: () -> Unit = {}) {
    val ext = LocalUpscColors.current
    Column(modifier = Modifier.padding(vertical = 2.dp).clickable(onClick = onClick)) {
        Text(
            "$label:",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = ext.textMuted
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * A full PYQ record rendered with exactly the fields the user ticked.
 *
 * Unlike the compact row this prints every selected value in full — no `maxLines`, no
 * ellipsis — because the purpose of the view is to read and audit the stored record. Fields
 * the user ticked but that are empty show "—" instead of disappearing, so a missing જવાબ or
 * સમજૂતી is visible while browsing.
 */
@Composable
private fun PyqDetailCard(
    question: PyqQuestionEntity,
    examLabel: String,
    subjectLabel: String,
    microthemeNames: List<String>,
    fields: Set<PyqDetailField>,
    isSelected: Boolean,
    selectMode: Boolean,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    val ext = LocalUpscColors.current
    val header = buildList {
        add("#${question.id}")
        if (examLabel.isNotBlank()) add(examLabel)
        if (question.examYear > 0) add("${question.examYear}")
        add(subjectLabel)
    }.joinToString(" • ")

    DarkCard(
        onClick = onClick,
        accentBorder = if (isSelected) ext.cyan.copy(alpha = 0.7f) else null
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.testTag("pyq_detail_card_${question.id}")
        ) {
            if (selectMode) {
                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    header,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = ext.lavenderAccent
                )
                Text(
                    "એડિટ કરવા કોઈપણ વિગત કે ✏️ દબાવો",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted
                )
                Spacer(Modifier.height(6.dp))
                PyqDetailViewLogic.fieldsToRender(fields).forEach { field ->
                    DetailFieldRow(
                        label = field.label,
                        value = PyqDetailViewLogic.valueOf(
                            field = field,
                            question = question,
                            examLabel = examLabel,
                            subjectLabel = subjectLabel,
                            microthemeNames = microthemeNames
                        ),
                        onClick = onEdit
                    )
                }
            }
            if (!selectMode) {
                Column {
                    IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "સંપાદિત કરો",
                            modifier = Modifier.size(18.dp),
                            tint = ext.lavenderAccent
                        )
                    }
                    IconButton(onClick = onMove, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.AutoMirrored.Filled.DriveFileMove,
                            contentDescription = "ખસેડો/લિંક બદલો",
                            modifier = Modifier.size(18.dp),
                            tint = ext.cyan
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "ડિલીટ",
                            modifier = Modifier.size(18.dp),
                            tint = ext.coral
                        )
                    }
                }
            }
        }
    }
}
