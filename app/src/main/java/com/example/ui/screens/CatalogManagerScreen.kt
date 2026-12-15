package com.example.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.ExamEntity
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.SubjectEntity
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DarkCard
import com.example.ui.components.DateTimeUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExamDeleteDialog
import com.example.ui.components.ExamEditorDialog
import com.example.ui.components.FilterPill
import com.example.ui.components.MicrothemeDeleteDialog
import com.example.ui.components.MicrothemeEditorDialog
import com.example.ui.components.MicrothemeMoveDialog
import com.example.ui.components.PyqEditorDialog
import com.example.ui.components.PyqMoveDialog
import com.example.ui.components.SubjectDeleteDialog
import com.example.ui.components.SubjectEditorDialog
import com.example.ui.components.UpscTopBar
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
    onDeleteAllPyqs: () -> Unit = {}
) {
    val ext = LocalUpscColors.current
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var searchQuery by remember { mutableStateOf("") }
    var filterSubjectId by remember { mutableStateOf<Long?>(null) }
    var filterExamId by remember { mutableStateOf<Long?>(null) }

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

    val subjectMap = remember(state.subjects) { state.subjects.associateBy { it.id } }
    val examMap = remember(state.exams) { state.exams.associateBy { it.id } }
    val linksByQuestion = remember(state.questionMicrothemeLinks) {
        state.questionMicrothemeLinks.groupBy { it.questionId }.mapValues { e -> e.value.map { it.microthemeId } }
    }
    val linksByMicro = remember(state.questionMicrothemeLinks) {
        state.questionMicrothemeLinks.groupingBy { it.microthemeId }.eachCount()
    }

    val tabTitles = listOf("પરીક્ષા", "વિષયો", "માઇક્રોથીમ", "PYQs")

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

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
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
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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

                    else -> {
                        val filteredQuestions = state.questions.filter { q ->
                            val matchesExam = filterExamId == null || q.examId == filterExamId ||
                                examMap[filterExamId]?.let { ex ->
                                    q.examName.equals(ex.name, true) || q.examCategory.equals(ex.shortCode, true)
                                } == true
                            val matchesSubj = filterSubjectId == null || q.subjectId == filterSubjectId
                            val matchesQuery = searchQuery.isBlank() ||
                                q.questionText.contains(searchQuery, true) ||
                                q.examYear.toString().contains(searchQuery)
                            matchesExam && matchesSubj && matchesQuery
                        }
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
                            items(filteredQuestions, key = { it.id }) { q ->
                                val subjName = q.subjectId?.let { subjectMap[it]?.gujaratiName } ?: "સામાન્ય"
                                val exLabel = q.examName.ifBlank { q.examCategory }
                                DarkCard(onClick = { onOpenPyqDetail(q.id) }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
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
                                        }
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
}
