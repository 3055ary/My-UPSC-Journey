package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Tune
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.ExamEntity
import com.example.data.db.LibraryFileEntity
import com.example.data.db.LibraryFolderEntity
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.SubjectEntity
import com.example.data.db.isMainsSyllabusId
import com.example.data.library.PdfThumbnailAndFileManager
import com.example.data.mains.MainsPyqRecord
import com.example.data.repository.DuplicatePdfPolicy
import com.example.ui.components.screenLink
import com.example.ui.components.LinkCopyButton
import com.example.ui.components.cardLink
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DarkCard
import com.example.ui.components.DateTimeUtils
import com.example.ui.components.DuplicatePdfResolutionDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FileDetailsDialog
import com.example.ui.components.FilterPill
import com.example.ui.components.MicrothemeDeleteDialog
import com.example.ui.components.MicrothemeEditorDialog
import com.example.ui.components.MicrothemeMoveDialog
import com.example.ui.components.MoveFileToFolderDialog
import com.example.ui.components.PyqEditorDialog
import com.example.ui.components.PyqMoveDialog
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SubjectDeleteDialog
import com.example.ui.components.SubjectEditorDialog
import com.example.ui.components.UpscTopBar
import com.example.ui.components.adaptiveLibraryFilesGridItems
import com.example.ui.components.libraryGridColumnsForWidth
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.HomeSyllabusUiState
import com.example.ui.viewmodel.PendingDuplicatePdf

/**
 * Exam + year selection made on the Syllabus card. Empty sets = everything.
 * Held by HomeAndSyllabusViewModel so the syllabus card, subject detail,
 * microtheme list and microtheme detail all show the same selection's
 * questions and microthemes. Toggles are no-ops by default so screens can be
 * composed without a scope.
 */
/** Everything the syllabus card derives from a selection, computed off the UI thread. */
private data class SyllabusCardScope(
    val stageQuestionCount: Int,
    val scopedQuestions: List<PyqQuestionEntity>,
    val linkedCountBySubject: Map<Long, Int>,
    val scopedMicroIds: Set<Long>,
    val microCount: Int,
    val visibleSubjects: List<SubjectEntity>,
    val scopeYearsAvailable: List<Int>
)

private fun buildSyllabusCardScope(
    state: HomeSyllabusUiState,
    scope: SyllabusScopeUi,
    scopeActive: Boolean,
    catalogSubjects: List<SubjectEntity>,
    catalogMicrothemes: List<MicrothemeEntity>
): SyllabusCardScope {
    val stageQuestions = PyqStage.questionsFor(scope.stages, state.pyqQuestions)
    val allMicrothemes = state.microthemes + state.mainsMicrothemes
    val scopeData = PyqAnalysisLogic.syllabusScope(
        questions = stageQuestions,
        links = state.questionMicrothemeLinks,
        microthemes = allMicrothemes,
        exams = state.exams,
        selectedExamIds = scope.examIds,
        selectedYears = scope.years,
        selectedStages = scope.stages
    )
    val scopedQuestions = if (scopeActive) stageQuestions.filter { it.id in scopeData.questionIds } else stageQuestions
    return SyllabusCardScope(
        stageQuestionCount = stageQuestions.size,
        scopedQuestions = scopedQuestions,
        linkedCountBySubject = exactLinkedCounts(scopedQuestions, state.questionMicrothemeLinks, allMicrothemes),
        scopedMicroIds = if (scopeActive) scopeData.microthemeIds else emptySet(),
        microCount = if (scopeActive) catalogMicrothemes.count { it.id in scopeData.microthemeIds } else catalogMicrothemes.size,
        visibleSubjects = if (scopeActive) catalogSubjects.filter { it.id in scopeData.subjectIds } else catalogSubjects,
        scopeYearsAvailable = PyqAnalysisLogic.mergedYearOptions(
            stageQuestions.mapNotNull { q -> q.examYear.takeIf { it > 0 } },
            state.preferences.customExamYearList()
        )
    )
}

/**
 * Questions per subject by exact id: a question counts for its own subject and for the
 * subject of each linked microtheme. Never folds a Mains id onto its Prelims twin.
 */
private fun exactLinkedCounts(
    questions: List<PyqQuestionEntity>,
    links: List<com.example.data.db.QuestionMicrothemeCrossRef>,
    microthemes: List<MicrothemeEntity>
): Map<Long, Int> {
    if (questions.isEmpty()) return emptyMap()
    val subjectByMicrotheme = microthemes.associate { it.id to it.subjectId }
    val microsByQuestion = links.groupBy({ it.questionId }, { it.microthemeId })
    val counts = HashMap<Long, Int>()
    for (q in questions) {
        val owners = HashSet<Long>(2)
        q.subjectId?.let { owners.add(it) }
        microsByQuestion[q.id].orEmpty().forEach { m -> subjectByMicrotheme[m]?.let { owners.add(it) } }
        owners.forEach { counts[it] = (counts[it] ?: 0) + 1 }
    }
    return counts
}

data class SyllabusScopeUi(
    val examIds: Set<Long> = emptySet(),
    val years: Set<Int> = emptySet(),
    val stages: Set<String> = emptySet(),
    val toggleExam: (Long) -> Unit = {},
    val toggleYear: (Int) -> Unit = {},
    val clearExams: () -> Unit = {},
    val clearYears: () -> Unit = {},
    val toggleStage: (String) -> Unit = {},
    val clearStages: () -> Unit = {}
) {
    val active: Boolean get() = examIds.isNotEmpty() || years.isNotEmpty() || stages.isNotEmpty()
}

/**
 * Compact ↑ / ↓ / "#N" controls shown on subject and microtheme cards. Every tap is
 * written straight to the database (subjects.sortOrder / microthemes.srNo), so the
 * order the user arranges here is the order the app keeps — across restarts and
 * backups. Positions are counted within the list currently on screen.
 */
@Composable
private fun OrderMoveButtons(
    itemName: String,
    currentPosition: Int,
    total: Int,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onSetPosition: (Int) -> Unit,
    testTagPrefix: String
) {
    val ext = LocalUpscColors.current
    var showPositionDialog by remember(testTagPrefix) { mutableStateOf(false) }
    var positionText by remember(testTagPrefix, currentPosition, total) {
        mutableStateOf(currentPosition.toString())
    }
    val parsedPosition = positionText.toIntOrNull()
    val positionValid = parsedPosition != null && parsedPosition in 1..total
    if (total <= 1) return

    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = onMoveUp,
            enabled = currentPosition > 1,
            modifier = Modifier.size(32.dp).testTag("${testTagPrefix}_move_up")
        ) {
            Icon(
                Icons.Default.ArrowUpward,
                contentDescription = "ઉપર ખસેડો: $itemName",
                tint = if (currentPosition > 1) ext.cyan else ext.textMuted.copy(alpha = 0.35f),
                modifier = Modifier.size(18.dp)
            )
        }
        IconButton(
            onClick = onMoveDown,
            enabled = currentPosition < total,
            modifier = Modifier.size(32.dp).testTag("${testTagPrefix}_move_down")
        ) {
            Icon(
                Icons.Default.ArrowDownward,
                contentDescription = "નીચે ખસેડો: $itemName",
                tint = if (currentPosition < total) ext.cyan else ext.textMuted.copy(alpha = 0.35f),
                modifier = Modifier.size(18.dp)
            )
        }
        TextButton(
            onClick = {
                positionText = currentPosition.toString()
                showPositionDialog = true
            },
            modifier = Modifier.testTag("${testTagPrefix}_set_position"),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
        ) {
            Text("#$currentPosition", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
        }
    }

    if (showPositionDialog) {
        AlertDialog(
            onDismissRequest = { showPositionDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("ક્રમ નક્કી કરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "$itemName\nહાલ આ યાદીમાં #$currentPosition / $total સ્થાને છે. 1 થી $total વચ્ચેનો ક્રમ નાખો.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted
                    )
                    OutlinedTextField(
                        value = positionText,
                        onValueChange = { positionText = it.filter { ch -> ch.isDigit() }.take(5) },
                        label = { Text("નવો ક્રમ") },
                        singleLine = true,
                        isError = positionText.isNotBlank() && !positionValid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.testTag("${testTagPrefix}_position_input")
                    )
                    if (positionText.isNotBlank() && !positionValid) {
                        Text(
                            "ક્રમ 1 થી $total વચ્ચે હોવો જોઈએ.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.coral
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (parsedPosition != null && positionValid && parsedPosition != currentPosition) {
                            onSetPosition(parsedPosition)
                        }
                        showPositionDialog = false
                    },
                    enabled = positionValid
                ) { Text("ગોઠવો") }
            },
            dismissButton = {
                TextButton(onClick = { showPositionDialog = false }) { Text("રદ કરો") }
            }
        )
    }
}

@Composable
fun SyllabusScreen(
    state: HomeSyllabusUiState,
    scope: SyllabusScopeUi = SyllabusScopeUi(),
    onOpenSubject: (Long) -> Unit,
    onOpenAllMicrothemes: () -> Unit,
    onSaveSubject: (SubjectEntity) -> Unit = {},
    onDeleteSubject: (SubjectEntity, Long?) -> Unit = { _, _ -> },
    onReorderSubject: (Long, Int, List<Long>) -> Unit = { _, _, _ -> },
    onSetSubjectPosition: (Long, Int, List<Long>) -> Unit = { _, _, _ -> },
    onOpenCatalogManager: (Int) -> Unit = {},
    onAddMicrotheme: (Long, String, Int, String) -> Unit = { _, _, _, _ -> },
    onSaveExam: (ExamEntity) -> Unit = {},
    onAddCustomYear: (Int) -> Unit = {},
    onRemoveCustomYear: (Int) -> Unit = {}
) {
    val ext = LocalUpscColors.current
    var showMicroEditor by remember { mutableStateOf(false) }
    var showSubjectEditor by remember { mutableStateOf(false) }
    var editingSubject by remember { mutableStateOf<SubjectEntity?>(null) }
    var showExamAdder by remember { mutableStateOf(false) }
    var showYearAdder by remember { mutableStateOf(false) }
    var deletingSubject by remember { mutableStateOf<SubjectEntity?>(null) }

    // Mains-only selection shows the Mains copies; every other case shows the Prelims rows.
    val mainsOnly = isMainsOnlyScope(scope.stages)
    val catalogSubjects = if (mainsOnly) state.mainsSubjects else state.subjects
    val catalogMicrothemes = if (mainsOnly) state.mainsMicrothemes else state.microthemes
    val totalMicrothemes = catalogMicrothemes.size
    val totalHistorical = remember(catalogMicrothemes) { catalogMicrothemes.sumOf { it.historicalQuestionCount } }
    val examMap = remember(state.exams) { state.exams.associateBy { it.id } }
    val microthemesBySubject = remember(catalogMicrothemes) { catalogMicrothemes.groupBy { it.subjectId } }
    // Prelims and Mains never share ids (see SyllabusStage.kt), so every lookup below is by
    // exact id within the selected stage. Exam/year narrow the lists; the stage narrows the
    // catalogue (Mains-only uses the Mains rows) and the questions.
    // Exam, year OR stage selection narrows the tree to the matching questions.
    val scopeActive = scope.active
    val stageLabel = when {
        PyqStage.PRELIMS in scope.stages && PyqStage.MAINS in scope.stages -> "પ્રિલિમ્સ + મેઇન્સ"
        PyqStage.MAINS in scope.stages -> "મેઇન્સ"
        PyqStage.PRELIMS in scope.stages -> "પ્રિલિમ્સ"
        else -> ""
    }
    // The scan over every question runs off the UI thread and is keyed by the selection.
    val cardScope by produceState<SyllabusCardScope?>(
        initialValue = null,
        state, scope.examIds, scope.years, scope.stages
    ) {
        value = withContext(Dispatchers.Default) {
            buildSyllabusCardScope(state, scope, scopeActive, catalogSubjects, catalogMicrothemes)
        }
    }
    val loaded = cardScope
    val stageQuestionsCount = loaded?.stageQuestionCount ?: 0
    val scopedQuestions = loaded?.scopedQuestions.orEmpty()
    val linkedCountBySubject = loaded?.linkedCountBySubject.orEmpty()
    val scopedMicroIds = loaded?.scopedMicroIds.orEmpty()
    val scopedMicroCount = loaded?.microCount ?: 0
    val scopeYearsAvailable = loaded?.scopeYearsAvailable.orEmpty()
    val visibleSubjectsList = loaded?.visibleSubjects.orEmpty()
    val visibleSubjectIds = remember(visibleSubjectsList) { visibleSubjectsList.map { it.id } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("syllabus_list")
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DarkCard(linkUrl = screenLink("syllabus"), elevated = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("સિલેબસ & માઇક્રોથીમ્સ", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = buildString {
                                append("${visibleSubjectsList.size} વિષયો")
                                append(" • $scopedMicroCount માઇક્રોથીમ્સ")
                                append(" • ${scopedQuestions.size} પ્રશ્નો")
                                if (stageLabel.isNotBlank()) {
                                    append(" • $stageLabel")
                                } else if (!scopeActive) {
                                    append(" • $totalHistorical ઐતિહાસિક")
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.cyan
                        )
                    }
                    IconButton(onClick = { onOpenCatalogManager(1) }, modifier = Modifier.testTag("syllabus_catalog_mgr_btn")) {
                        Icon(Icons.Default.Tune, contentDescription = "કેટલોગ મેનેજર", tint = ext.lavenderAccent)
                    }
                    IconButton(onClick = { editingSubject = null; showSubjectEditor = true }, modifier = Modifier.testTag("syllabus_add_subject_btn")) {
                        Icon(Icons.Default.Add, contentDescription = "નવો વિષય ઉમેરો", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(10.dp))

                // Exam + year scope: everything below (counts, subject cards, and the
                // screens opened from here) shows only this selection's content.
                Text(
                    text = "પરીક્ષા પસંદગી (એક થી વધુ):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ext.textMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterPill(
                        label = "બધી",
                        selected = scope.examIds.isEmpty(),
                        onClick = { scope.clearExams() },
                        modifier = Modifier.testTag("syllabus_scope_all_exams")
                    )
                    state.exams.forEach { exam ->
                        FilterPill(
                            label = exam.name,
                            selected = exam.id in scope.examIds,
                            onClick = { scope.toggleExam(exam.id) },
                            modifier = Modifier.testTag("syllabus_scope_exam_${exam.id}")
                        )
                    }
                    FilterPill(
                        label = "+ પરીક્ષા ઉમેરો",
                        selected = false,
                        onClick = { showExamAdder = true },
                        modifier = Modifier.testTag("syllabus_add_exam_btn")
                    )
                }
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
                        label = "બધા",
                        selected = scope.years.isEmpty(),
                        onClick = { scope.clearYears() },
                        modifier = Modifier.testTag("syllabus_scope_all_years")
                    )
                    scopeYearsAvailable.forEach { y ->
                        FilterPill(
                            label = "$y",
                            selected = y in scope.years,
                            onClick = { scope.toggleYear(y) },
                            modifier = Modifier.testTag("syllabus_scope_year_$y")
                        )
                    }
                    FilterPill(
                        label = "+ વર્ષ ઉમેરો",
                        selected = false,
                        onClick = { showYearAdder = true },
                        modifier = Modifier.testTag("syllabus_add_year_btn")
                    )
                }
                // Prelims / Mains: same pill behaviour as exam and year. The picked
                // stage scopes the WHOLE app — its subjects, topics, microthemes and
                // questions — and edits in one stage never touch the other stage.
                Text(
                    text = "સ્ટેજ પસંદગી (પ્રિલિમ્સ / મેઇન્સ):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ext.textMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterPill(
                        label = "બધા",
                        selected = scope.stages.isEmpty(),
                        onClick = { scope.clearStages() },
                        modifier = Modifier.testTag("syllabus_scope_all_stages")
                    )
                    FilterPill(
                        label = "પ્રિલિમ્સ",
                        selected = PyqStage.PRELIMS in scope.stages,
                        onClick = { scope.toggleStage(PyqStage.PRELIMS) },
                        modifier = Modifier.testTag("syllabus_scope_stage_prelims")
                    )
                    FilterPill(
                        label = "મેઇન્સ",
                        selected = PyqStage.MAINS in scope.stages,
                        onClick = { scope.toggleStage(PyqStage.MAINS) },
                        modifier = Modifier.testTag("syllabus_scope_stage_mains")
                    )
                }
                Text(
                    text = "પસંદ કરેલ સ્ટેજના વિષયો, ટોપિક, માઇક્રોથીમ અને પ્રશ્નો જ સમગ્ર એપમાં દેખાશે. એક સ્ટેજમાં કરેલ ડિલીટ/ફેરફાર બીજા સ્ટેજના ડેટાને અસર કરશે નહીં.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenAllMicrothemes,
                        modifier = Modifier.weight(1f).testTag("open_all_microthemes_btn")
                    ) {
                        Text("બધી $scopedMicroCount માઇક્રોથીમ્સ")
                    }
                    OutlinedButton(
                        onClick = { showMicroEditor = true },
                        modifier = Modifier.weight(1f).testTag("add_microtheme_btn")
                    ) {
                        Text("+ માઇક્રોથીમ ઉમેરો")
                    }
                }
            }
        }

        if (loaded == null) {
            item(key = "syllabus_loading") {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().testTag("syllabus_loading"))
            }
        }

        itemsIndexed(
            visibleSubjectsList,
            key = { _, subject -> subject.id }
        ) { subjectIndex, subject ->
            val subjectMicrosAll = microthemesBySubject[subject.id].orEmpty()
            val subjectMicros = if (scopeActive) {
                subjectMicrosAll.filter { it.id in scopedMicroIds }
            } else {
                subjectMicrosAll
            }
            // Progress tracks syllabus mastery — never distorted by the question scope.
            val masteredMicros = subjectMicrosAll.count { it.isMastered }
            val actualLinkedPyqs = linkedCountBySubject[subject.id] ?: 0
            val historicalTotal = subjectMicrosAll.sumOf { it.historicalQuestionCount }
            val progress = if (subjectMicrosAll.isNotEmpty()) {
                masteredMicros.toFloat() / subjectMicrosAll.size
            } else 0f
            val accent = DateTimeUtils.parseColorHex(subject.colorHex)
            val linkedExamName = subject.examId?.let { examMap[it]?.name }

            DarkCard(
                onClick = { onOpenSubject(subject.id) },
                accentBorder = accent.copy(alpha = 0.4f),
                modifier = Modifier.testTag("subject_card_${subject.id}")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(subject.gujaratiName.ifBlank { subject.name }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        val metaLine = listOfNotNull(
                            subject.paperTag.takeIf { it.isNotBlank() },
                            linkedExamName?.takeIf { it.isNotBlank() }
                        ).joinToString(" • ")
                        if (metaLine.isNotBlank()) {
                            Text(
                                metaLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { editingSubject = subject; showSubjectEditor = true }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = "વિષય સંપાદિત", tint = ext.lavenderAccent, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { deletingSubject = subject }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "વિષય ડિલીટ", tint = ext.coral, modifier = Modifier.size(18.dp))
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = accent)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("${subjectMicros.size} માઇક્રોથીમ", style = MaterialTheme.typography.labelMedium, color = accent)
                    Text("ઈતિહાસિક: $historicalTotal", style = MaterialTheme.typography.labelMedium, color = ext.gold)
                    Text("જોડાયેલ PYQs: $actualLinkedPyqs", style = MaterialTheme.typography.labelMedium, color = ext.emerald)
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ક્રમ બદલો", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                    OrderMoveButtons(
                        itemName = subject.gujaratiName.ifBlank { subject.name },
                        currentPosition = subjectIndex + 1,
                        total = visibleSubjectsList.size,
                        onMoveUp = { onReorderSubject(subject.id, -1, visibleSubjectIds) },
                        onMoveDown = { onReorderSubject(subject.id, 1, visibleSubjectIds) },
                        onSetPosition = { position -> onSetSubjectPosition(subject.id, position, visibleSubjectIds) },
                        testTagPrefix = "subject_order_${subject.id}"
                    )
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                    color = accent,
                    trackColor = ext.cardBorder.copy(alpha = 0.45f)
                )
            }
        }
    }

    if (showExamAdder) {
        var newExamName by remember { mutableStateOf("") }
        val trimmedExamName = newExamName.trim()
        val examNameDuplicate = trimmedExamName.isNotEmpty() &&
            state.exams.any { it.name.equals(trimmedExamName, ignoreCase = true) }
        AlertDialog(
            onDismissRequest = { showExamAdder = false },
            title = { Text("નવી પરીક્ષા ઉમેરો") },
            text = {
                Column {
                    OutlinedTextField(
                        value = newExamName,
                        onValueChange = { newExamName = it },
                        label = { Text("પરીક્ષાનું નામ") },
                        placeholder = { Text("દા.ત. STI, GPSC વર્ગ 1-2") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("syllabus_new_exam_name")
                    )
                    if (examNameDuplicate) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "આ નામની પરીક્ષા પહેલેથી છે",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "ઉમેરેલી પરીક્ષા બધા filters અને પ્રશ્ન-ઉમેરો screens માં દેખાશે.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = trimmedExamName.isNotEmpty() && !examNameDuplicate,
                    onClick = {
                        onSaveExam(
                            ExamEntity(
                                name = trimmedExamName,
                                sortOrder = (state.exams.maxOfOrNull { it.sortOrder } ?: -1) + 1
                            )
                        )
                        showExamAdder = false
                    },
                    modifier = Modifier.testTag("syllabus_new_exam_save")
                ) { Text("ઉમેરો") }
            },
            dismissButton = { TextButton(onClick = { showExamAdder = false }) { Text("રદ કરો") } }
        )
    }

    if (showYearAdder) {
        var newYearText by remember { mutableStateOf("") }
        val newYear = newYearText.trim().toIntOrNull()
        val newYearValid = newYear != null && newYear in 1900..2100
        val customYears = state.preferences.customExamYearList()
        AlertDialog(
            onDismissRequest = { showYearAdder = false },
            title = { Text("નવું વર્ષ ઉમેરો") },
            text = {
                Column {
                    OutlinedTextField(
                        value = newYearText,
                        onValueChange = { newYearText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("વર્ષ") },
                        placeholder = { Text("દા.ત. 2027") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().testTag("syllabus_new_year_value")
                    )
                    if (newYearText.isNotEmpty() && !newYearValid) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "1900 થી 2100 વચ્ચેનું વર્ષ નાખો",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "ઉમેરેલું વર્ષ બધા વર્ષ filters માં દેખાશે — પ્રશ્નો એ વર્ષના ઉમેરો એટલે ગણતરી પણ આવી જશે.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted
                    )
                    if (customYears.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "તમારા ઉમેરેલા વર્ષો:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        customYears.forEach { y ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("$y", modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = { onRemoveCustomYear(y) },
                                    modifier = Modifier.testTag("syllabus_remove_custom_year_$y")
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "વર્ષ દૂર કરો", tint = ext.coral)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newYearValid,
                    onClick = {
                        newYear?.let { onAddCustomYear(it) }
                        showYearAdder = false
                    },
                    modifier = Modifier.testTag("syllabus_new_year_save")
                ) { Text("ઉમેરો") }
            },
            dismissButton = { TextButton(onClick = { showYearAdder = false }) { Text("રદ કરો") } }
        )
    }

    if (showSubjectEditor) {
        SubjectEditorDialog(
            initial = editingSubject,
            exams = state.exams,
            onDismiss = { showSubjectEditor = false },
            onSave = onSaveSubject
        )
    }

    deletingSubject?.let { subj ->
        SubjectDeleteDialog(
            subject = subj,
            otherSubjects = catalogSubjects.filter { it.id != subj.id },
            onDismiss = { deletingSubject = null },
            onConfirmDelete = { moveTo -> onDeleteSubject(subj, moveTo) }
        )
    }

    if (showMicroEditor && catalogSubjects.isNotEmpty()) {
        MicrothemeEditorDialog(
            initial = null,
            subjects = catalogSubjects,
            defaultSubjectId = catalogSubjects.first().id,
            onDismiss = { showMicroEditor = false },
            onSave = { sId, name, hist, notes, _ ->
                onAddMicrotheme(sId, name, hist, notes)
                showMicroEditor = false
            }
        )
    }
}


@Composable
fun SubjectDetailScreen(
    subjectId: Long,
    state: HomeSyllabusUiState,
    scope: SyllabusScopeUi = SyllabusScopeUi(),
    /**
     * The topic this screen is showing (વિષય → ટોપિક → માઇક્રોથીમ → પ્રશ્નો). -1 = the whole
     * subject (every topic's microthemes in one list, each row labelled with its topic).
     */
    topicId: Long = -1L,
    onBack: () -> Unit,
    onOpenMicrotheme: (Long) -> Unit,
    onOpenMicrothemesForSubject: (Long) -> Unit,
    onPracticeSubject: (Long) -> Unit,
    /** Practices exactly these microthemes (a topic's own three, not the whole subject). */
    onPracticeMicrothemes: (List<Long>) -> Unit = { onPracticeSubject(subjectId) },
    onSaveSubject: (SubjectEntity) -> Unit = {},
    onDeleteSubject: (SubjectEntity, Long?) -> Unit = { _, _ -> },
    onAddCustomMicrotheme: (Long, String, Int, String) -> Unit = { _, _, _, _ -> },
    /** Same as [onAddCustomMicrotheme] but files the new microtheme under a topic. */
    onAddCustomMicrothemeInTopic: (Long, String, Int, String, Long?) -> Unit =
        { subject, name, hist, notes, _ -> onAddCustomMicrotheme(subject, name, hist, notes) },
    onMoveMicrothemeToTopic: (MicrothemeEntity, Long?) -> Unit = { _, _ -> },
    onUpdateMicrotheme: (MicrothemeEntity) -> Unit = {},
    onMoveMicrotheme: (MicrothemeEntity, Long, Boolean, Long?) -> Unit = { _, _, _, _ -> },
    onDeleteMicrotheme: (MicrothemeEntity, Long?) -> Unit = { _, _ -> },
    onReorderMicrotheme: (Long, Int, List<Long>) -> Unit = { _, _, _ -> },
    onSetMicrothemePosition: (Long, Int, List<Long>) -> Unit = { _, _, _ -> },
    subjectFiles: List<LibraryFileEntity> = emptyList(),
    allLibraryFolders: List<LibraryFolderEntity> = emptyList(),
    pendingDuplicatePdf: PendingDuplicatePdf? = null,
    onUploadSubjectPdf: (Uri) -> Unit = {},
    onResolveDuplicatePdf: (DuplicatePdfPolicy) -> Unit = {},
    onDismissDuplicatePdf: () -> Unit = {},
    onBackfillThumbnail: (LibraryFileEntity) -> Unit = {},
    onRenameFile: (LibraryFileEntity, String) -> Unit = { _, _ -> },
    onToggleFavorite: (LibraryFileEntity) -> Unit = {},
    onMoveFile: (LibraryFileEntity, Long) -> Unit = { _, _ -> },
    onDeleteFile: (LibraryFileEntity) -> Unit = {}
) {
    val ext = LocalUpscColors.current
    val context = LocalContext.current
    val subject = remember(state.subjects, state.mainsSubjects, subjectId) { state.allSubjects().find { it.id == subjectId } }
    // પ્રિલિમ્સ / મેઇન્સ pill: this subject is already one stage's row, so it only has to
    // narrow the questions. Exam + year are what hide microthemes here.
    val stageQuestions = remember(state.pyqQuestions, scope.stages) {
        PyqStage.questionsFor(scope.stages, state.pyqQuestions)
    }
    val scopeData = remember(
        stageQuestions, state.questionMicrothemeLinks, state.microthemes, state.mainsMicrothemes, state.exams,
        scope.examIds, scope.years, scope.stages
    ) {
        PyqAnalysisLogic.syllabusScope(
            questions = stageQuestions,
            links = state.questionMicrothemeLinks,
            microthemes = state.allMicrothemes(),
            exams = state.exams,
            selectedExamIds = scope.examIds,
            selectedYears = scope.years,
            selectedStages = scope.stages
        )
    }
    // Exam, year OR stage selection narrows the tree to the matching questions.
    val scopeActive = scope.active
    val subjectTopics = remember(state.topics, state.mainsTopics, subjectId) {
        (state.topics + state.mainsTopics)
            .filter { it.subjectId == subjectId }
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
    }
    val currentTopic = remember(subjectTopics, topicId) { subjectTopics.find { it.id == topicId } }
    val allSubjectMicrothemes = remember(state.microthemes, state.mainsMicrothemes, subjectId) {
        state.allMicrothemes().filter { it.subjectId == subjectId }
    }
    val topicNamesById = remember(state.topics, state.mainsTopics) {
        (state.topics + state.mainsTopics).associate { it.id to it.name }
    }
    val microthemes = remember(state.microthemes, state.mainsMicrothemes, subjectId, scopeData, topicId) {
        allSubjectMicrothemes
            .let { if (scopeActive) it.filter { m -> m.id in scopeData.microthemeIds } else it }
            .let {
                when {
                    topicId > 0L -> it.filter { m -> m.topicId == topicId }
                    // -2 = the "ટોપિક વગરની માઇક્રોથીમ" bucket (topicId -1 = whole subject)
                    topicId == -2L -> it.filter { m -> m.topicId == null }
                    else -> it
                }
            }
    }
    val visibleMicrothemeIds = remember(microthemes) { microthemes.map { it.id } }
    // A subject owns a question when the question carries the subject or is filed under one of
    // its microthemes — the same rule subject practice uses, so the numbers agree.
    val subjectQuestionIds = remember(stageQuestions, state.questionMicrothemeLinks, allSubjectMicrothemes, subjectId) {
        PyqAnalysisLogic.subjectPracticeQuestionIds(
            questions = stageQuestions,
            links = state.questionMicrothemeLinks,
            subjectId = subjectId,
            subjectMicrothemeIds = allSubjectMicrothemes.map { it.id }.toSet()
        )
    }
    val linkedPyqs = remember(stageQuestions, subjectQuestionIds, scopeActive, scopeData, topicId, visibleMicrothemeIds) {
        stageQuestions.filter { it.id in subjectQuestionIds }
            .let { if (scopeActive) it.filter { q -> q.id in scopeData.questionIds } else it }
            .let { rows ->
                // A topic screen counts (and practises) only the questions of the microthemes it shows.
                if (topicId > 0L || topicId == -2L) {
                    val inTopic = PyqAnalysisLogic.questionIdsLinkedTo(visibleMicrothemeIds, state.questionMicrothemeLinks)
                    rows.filter { it.id in inTopic }
                } else {
                    rows
                }
            }
    }
    var showSubjectEditor by remember { mutableStateOf(false) }
    var showSubjectDelete by remember { mutableStateOf(false) }
    var showMicroEditor by remember { mutableStateOf(false) }
    var editingMicro by remember { mutableStateOf<MicrothemeEntity?>(null) }
    var movingMicro by remember { mutableStateOf<MicrothemeEntity?>(null) }
    var deletingMicro by remember { mutableStateOf<MicrothemeEntity?>(null) }
    var movingMicroTopic by remember { mutableStateOf<MicrothemeEntity?>(null) }

    var viewingNoteFile by remember { mutableStateOf<LibraryFileEntity?>(null) }
    var renamingFile by remember { mutableStateOf<LibraryFileEntity?>(null) }
    var movingFile by remember { mutableStateOf<LibraryFileEntity?>(null) }
    var detailsFile by remember { mutableStateOf<LibraryFileEntity?>(null) }
    var deletingFile by remember { mutableStateOf<LibraryFileEntity?>(null) }

    val subjectPdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            onUploadSubjectPdf(uri)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = currentTopic?.name ?: subject?.name ?: "વિષય વિગત",
                subtitle = buildString {
                    if (currentTopic != null) {
                        append(subject?.name ?: "")
                        append(" › ")
                        append(currentTopic.name)
                        append(" • ")
                    }
                    append("${microthemes.size} માઇક્રોથીમ્સ • ${linkedPyqs.size} ")
                    append(if (scopeActive) "પ્રશ્નો (પસંદગી મુજબ)" else "આયાત કરેલ PYQs")
                },
                onBack = onBack,
                actions = {
                    if (subject != null) {
                        IconButton(onClick = { showSubjectEditor = true }) {
                            Icon(Icons.Default.Edit, contentDescription = "વિષય સંપાદિત કરો", tint = ext.lavenderAccent)
                        }
                        IconButton(onClick = { showSubjectDelete = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "વિષય ડિલીટ કરો", tint = ext.coral)
                        }
                    }
                }
            )
        }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val gridColumns = libraryGridColumnsForWidth(maxWidth)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            item {
                DarkCard(elevated = true) {
                    Text(
                        subject?.paperTag?.ifBlank { subject.gujaratiName } ?: "",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (scopeActive) {
                            "પસંદગીના પ્રશ્નો: ${linkedPyqs.size} • માઇક્રોથીમ્સ: ${microthemes.size} (પરીક્ષા/વર્ષ પસંદગી)"
                        } else {
                            "PDF ઐતિહાસિક પ્રશ્નો: ${microthemes.sumOf { it.historicalQuestionCount }} | વાસ્તવિક આયાત કરેલ PYQs: ${linkedPyqs.size}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.cyan
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onOpenMicrothemesForSubject(subjectId) }, modifier = Modifier.weight(1f)) {
                            Text("માઇક્રોથીમ્સ (${microthemes.size})")
                        }
                        OutlinedButton(
                            onClick = {
                                if (topicId > 0L && visibleMicrothemeIds.isNotEmpty()) {
                                    onPracticeMicrothemes(visibleMicrothemeIds)
                                } else {
                                    onPracticeSubject(subjectId)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("PYQ પ્રેક્ટિસ")
                        }
                    }
                }
            }

            item {
                // ટોપિક/વિષયનું નામ ઉપરના ટોપ-બારમાં જ દેખાય છે, તેથી સૂચિના આગળનું પુનરાવર્તિત શીર્ષક દૂર કરેલું છે.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { editingMicro = null; showMicroEditor = true }) {
                        Text("+ માઇક્રોથીમ ઉમેરો")
                    }
                }
            }

            itemsIndexed(microthemes, key = { _, micro -> micro.id }) { microIndex, micro ->
                val stats = state.microthemeStats[micro.id]
                DarkCard(onClick = { onOpenMicrotheme(micro.id) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${micro.srNo}. ${micro.name}", style = MaterialTheme.typography.titleSmall)
                            // વિષય → ટોપિક → માઇક્રોથીમ: the row says which topic it is filed under.
                            topicNamesById[micro.topicId]?.let { topicName ->
                                Text(
                                    "ટોપિક: $topicName",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.cyan
                                )
                            }
                            Text(
                                text = "PDF પ્રશ્નો: ${stats?.pdfLinkedCount ?: 0} • લિંક્ડ PYQs: ${stats?.linkedCount ?: 0} • ઈતિહાસિક: ${micro.historicalQuestionCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                        IconButton(onClick = { editingMicro = micro; showMicroEditor = true }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = "નામ બદલો", tint = ext.lavenderAccent, modifier = Modifier.size(16.dp))
                        }
                        if (subjectTopics.isNotEmpty()) {
                            IconButton(onClick = { movingMicroTopic = micro }, modifier = Modifier.size(30.dp)) {
                                Icon(
                                    Icons.Default.AccountTree,
                                    contentDescription = "ટોપિક બદલો",
                                    tint = ext.lavenderAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        IconButton(onClick = { movingMicro = micro }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "ખસેડો", tint = ext.cyan, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { deletingMicro = micro }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", tint = ext.coral, modifier = Modifier.size(16.dp))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("ક્રમ બદલો", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        OrderMoveButtons(
                            itemName = micro.name,
                            currentPosition = microIndex + 1,
                            total = microthemes.size,
                            onMoveUp = { onReorderMicrotheme(micro.id, -1, visibleMicrothemeIds) },
                            onMoveDown = { onReorderMicrotheme(micro.id, 1, visibleMicrothemeIds) },
                            onSetPosition = { position -> onSetMicrothemePosition(micro.id, position, visibleMicrothemeIds) },
                            testTagPrefix = "microtheme_order_${micro.id}"
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("વિષય PDFs & પુસ્તકો (${subjectFiles.size})", style = MaterialTheme.typography.titleMedium)
                    TextButton(
                        onClick = { subjectPdfPicker.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.testTag("subject_upload_pdf_btn")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("+ Subject PDF")
                    }
                }
            }

            if (subjectFiles.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.PictureAsPdf,
                        title = "આ વિષયમાં કોઈ PDF અપલોડ નથી",
                        subtitle = "અહીં અપલોડ કરેલ PDFs માય સ્ટડી લાઇબ્રેરી સાથે સિંક થશે અને અસલી પ્રથમ પેજ Cover Thumbnail બતાવશે.",
                        actionLabel = "+ PDF અપલોડ કરો",
                        onAction = { subjectPdfPicker.launch(arrayOf("application/pdf")) }
                    )
                }
            } else {
                adaptiveLibraryFilesGridItems(
                    files = subjectFiles,
                    columns = gridColumns,
                    onOpen = { f ->
                        if (f.fileType.equals("NOTE", true)) {
                            viewingNoteFile = f
                        } else {
                            PdfThumbnailAndFileManager.openFileWithSystemViewer(context, f)
                        }
                    },
                    onToggleFavorite = onToggleFavorite,
                    onRename = { renamingFile = it },
                    onMove = { movingFile = it },
                    onShare = { PdfThumbnailAndFileManager.shareFileWithChooser(context, it) },
                    onShowDetails = { detailsFile = it },
                    onDelete = { deletingFile = it },
                    onRequestBackfill = onBackfillThumbnail
                )
            }
        }
        }
    }

    viewingNoteFile?.let { file ->
        AlertDialog(
            onDismissRequest = { viewingNoteFile = null },
            containerColor = ext.cardElevated,
            title = { Text(file.title) },
            text = { Text(file.noteContent.ifBlank { "(ખાલી નોંધ)" }) },
            confirmButton = { TextButton(onClick = { viewingNoteFile = null }) { Text("બંધ કરો") } }
        )
    }

    renamingFile?.let { file ->
        RenameFileDialog(
            file = file,
            onDismiss = { renamingFile = null },
            onConfirm = { newName -> onRenameFile(file, newName) }
        )
    }

    movingFile?.let { file ->
        MoveFileToFolderDialog(
            file = file,
            folders = allLibraryFolders,
            onDismiss = { movingFile = null },
            onSelectFolder = { targetId -> onMoveFile(file, targetId) }
        )
    }

    detailsFile?.let { file ->
        FileDetailsDialog(
            file = file,
            folderName = allLibraryFolders.find { it.id == file.folderId }?.name,
            onDismiss = { detailsFile = null }
        )
    }

    deletingFile?.let { file ->
        ConfirmDeleteDialog(
            title = "ફાઇલ ડિલીટ કરો?",
            message = "\"${file.title}\" કાયમી રીતે ડિલીટ થશે.",
            onDismiss = { deletingFile = null },
            onConfirm = { onDeleteFile(file) }
        )
    }

    pendingDuplicatePdf?.let { pending ->
        DuplicatePdfResolutionDialog(
            pending = pending,
            onResolve = onResolveDuplicatePdf,
            onDismiss = onDismissDuplicatePdf
        )
    }

    if (showSubjectEditor && subject != null) {
        SubjectEditorDialog(
            initial = subject,
            exams = state.exams,
            onDismiss = { showSubjectEditor = false },
            onSave = onSaveSubject
        )
    }

    if (showSubjectDelete && subject != null) {
        SubjectDeleteDialog(
            subject = subject,
            otherSubjects = state.subjectsLike(subject.id).filter { it.id != subject.id },
            onDismiss = { showSubjectDelete = false },
            onConfirmDelete = { moveTo ->
                onDeleteSubject(subject, moveTo)
                onBack()
            }
        )
    }


    if (showMicroEditor) {
        MicrothemeEditorDialog(
            initial = editingMicro,
            subjects = state.subjectsLike(subjectId),
            defaultSubjectId = subjectId,
            onDismiss = { showMicroEditor = false },
            onSave = { sId, name, hist, notes, existing ->
                if (existing == null) {
                    onAddCustomMicrothemeInTopic(sId, name, hist, notes, topicId.takeIf { it > 0L })
                } else {
                    onUpdateMicrotheme(existing.copy(subjectId = sId, name = name, historicalQuestionCount = hist, notes = notes))
                }
            }
        )
    }

    movingMicroTopic?.let { m ->
        MicrothemeTopicDialog(
            microtheme = m,
            topics = subjectTopics,
            microthemes = allSubjectMicrothemes,
            onDismiss = { movingMicroTopic = null },
            onConfirm = { toTopic ->
                onMoveMicrothemeToTopic(m, toTopic)
                movingMicroTopic = null
            }
        )
    }

    movingMicro?.let { m ->
        MicrothemeMoveDialog(
            microtheme = m,
            subjects = state.subjectsLike(subjectId),
            topics = state.topicsLike(subjectId),
            onDismiss = { movingMicro = null },
            onConfirmMove = { toSubj, alsoPyq, toTopic -> onMoveMicrotheme(m, toSubj, alsoPyq, toTopic) }
        )
    }

    deletingMicro?.let { m ->
        MicrothemeDeleteDialog(
            microtheme = m,
            otherMicrothemes = state.microthemesLike(m.id).filter { it.id != m.id },
            subjects = state.subjectsLike(subjectId),
            onDismiss = { deletingMicro = null },
            onConfirmDelete = { moveLinksTo -> onDeleteMicrotheme(m, moveLinksTo) }
        )
    }

}

@Composable
fun MicrothemeListScreen(
    initialSubjectId: Long,
    state: HomeSyllabusUiState,
    scope: SyllabusScopeUi = SyllabusScopeUi(),
    onBack: () -> Unit,
    onOpenMicrotheme: (Long) -> Unit,
    onPracticeMicrotheme: (Long) -> Unit,
    onToggleBookmark: (MicrothemeEntity) -> Unit,
    onAddCustomMicrotheme: (Long, String, Int, String) -> Unit,
    onMoveMicrotheme: (MicrothemeEntity, Long, Boolean, Long?) -> Unit = { _, _, _, _ -> },
    onDeleteMicrotheme: (MicrothemeEntity, Long?) -> Unit = { _, _ -> },
    onReorderMicrotheme: (Long, Int, List<Long>) -> Unit = { _, _, _ -> },
    onSetMicrothemePosition: (Long, Int, List<Long>) -> Unit = { _, _, _ -> }
) {
    val ext = LocalUpscColors.current
    val mainsOnly = isMainsOnlyScope(scope.stages)
    val catalogSubjects = if (mainsOnly) state.mainsSubjects else state.subjects
    val catalogMicrothemes = if (mainsOnly) state.mainsMicrothemes else state.microthemes
    var selectedSubjectId by remember(initialSubjectId) { mutableStateOf(initialSubjectId) }
    var searchQuery by remember { mutableStateOf("") }
    var onlyLinkedOrBookmarked by remember { mutableStateOf("ALL") } // ALL, BOOKMARKED, HAS_PYQ
    var showMicroEditor by remember { mutableStateOf(false) }
    var editingMicro by remember { mutableStateOf<MicrothemeEntity?>(null) }
    var movingMicro by remember { mutableStateOf<MicrothemeEntity?>(null) }
    var deletingMicro by remember { mutableStateOf<MicrothemeEntity?>(null) }

    val subjectMap = remember(catalogSubjects, state.mainsSubjects) { state.allSubjects().associateBy { it.id } }

    // પ્રિલિમ્સ / મેઇન્સ pill picks the stage's questions; exam + year narrow the list itself.
    val stageQuestions = remember(state.pyqQuestions, scope.stages) {
        PyqStage.questionsFor(scope.stages, state.pyqQuestions)
    }
    val scopeData = remember(
        stageQuestions, state.questionMicrothemeLinks, state.microthemes, state.mainsMicrothemes, state.exams,
        scope.examIds, scope.years, scope.stages
    ) {
        PyqAnalysisLogic.syllabusScope(
            questions = stageQuestions,
            links = state.questionMicrothemeLinks,
            microthemes = state.allMicrothemes(),
            exams = state.exams,
            selectedExamIds = scope.examIds,
            selectedYears = scope.years,
            selectedStages = scope.stages
        )
    }
    // Exam, year OR stage selection narrows the tree to the matching questions.
    val scopeActive = scope.active
    val baseMicrothemes = remember(catalogMicrothemes, scopeData, scopeActive) {
        if (scopeActive) catalogMicrothemes.filter { it.id in scopeData.microthemeIds } else catalogMicrothemes
    }

    val filtered = remember(baseMicrothemes, selectedSubjectId, searchQuery, onlyLinkedOrBookmarked, state.microthemeStats) {
        baseMicrothemes.filter { m ->
            val matchSubject = selectedSubjectId == -1L || m.subjectId == selectedSubjectId
            val matchQuery = m.matchesSearch(searchQuery)
            val stats = state.microthemeStats[m.id]
            val matchExtra = when (onlyLinkedOrBookmarked) {
                "BOOKMARKED" -> m.isBookmarked
                "HAS_PYQ" -> (stats?.linkedCount ?: 0) > 0
                else -> true
            }
            matchSubject && matchQuery && matchExtra
        }
    }
    val visibleFilteredMicrothemeIds = remember(filtered) { filtered.map { it.id } }
    // Reordering is per subject, so the controls appear once one subject is selected:
    // in the "all subjects" view a card's neighbours belong to different subjects.
    val canReorderMicrothemes = selectedSubjectId != -1L

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "વિષયવાર માઇક્રોથીમ્સ",
                subtitle = if (scopeActive) {
                    "${filtered.size} / ${baseMicrothemes.size} માઇક્રોથીમ્સ (પસંદગી મુજબ)"
                } else {
                    "${filtered.size} / ${baseMicrothemes.size} માઇક્રોથીમ્સ"
                },
                onBack = onBack,
                actions = {
                    IconButton(onClick = { editingMicro = null; showMicroEditor = true }) {
                        Icon(Icons.Default.Add, contentDescription = "માઇક્રોથીમ ઉમેરો")
                    }
                }
            )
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
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("માઇક્રોથીમ શોધો...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterPill("બધા (${baseMicrothemes.size})", selectedSubjectId == -1L, { selectedSubjectId = -1L })
                catalogSubjects.forEach { subj ->
                    val count = baseMicrothemes.count { it.subjectId == subj.id }
                    FilterPill("${subj.name} ($count)", selectedSubjectId == subj.id, { selectedSubjectId = subj.id })
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterPill("બધી", onlyLinkedOrBookmarked == "ALL", { onlyLinkedOrBookmarked = "ALL" })
                FilterPill("બુકમાર્ક", onlyLinkedOrBookmarked == "BOOKMARKED", { onlyLinkedOrBookmarked = "BOOKMARKED" })
                FilterPill("લિંક્ડ PYQs", onlyLinkedOrBookmarked == "HAS_PYQ", { onlyLinkedOrBookmarked = "HAS_PYQ" })
            }

            if (!canReorderMicrothemes) {
                Text(
                    "માઇક્રોથીમોનો ક્રમ બદલવા ઉપરથી વિષય પસંદ કરો.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(filtered, key = { _, micro -> micro.id }) { microIndex, micro ->
                    val subj = subjectMap[micro.subjectId]
                    val stats = state.microthemeStats[micro.id]
                    val linkedCount = stats?.linkedCount ?: 0
                    val attempted = stats?.attemptedCount ?: 0
                    val correct = stats?.correctCount ?: 0
                    val accuracy = if (attempted > 0) (correct * 100) / attempted else 0
                    val accent = DateTimeUtils.parseColorHex(subj?.colorHex ?: "#8A6BFF")

                    DarkCard(
                        onClick = { onOpenMicrotheme(micro.id) },
                        modifier = Modifier.testTag("microtheme_card_${micro.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${subj?.name ?: ""} • #${micro.srNo}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent
                                )
                                Text(
                                    text = micro.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { editingMicro = micro; showMicroEditor = true }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Edit, contentDescription = "નામ બદલો", tint = ext.lavenderAccent, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { movingMicro = micro }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "વિષય બદલો", tint = ext.cyan, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { deletingMicro = micro }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", tint = ext.coral, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onToggleBookmark(micro.copy(isBookmarked = !micro.isBookmarked)) }, modifier = Modifier.size(32.dp)) {
                                    Icon(
                                        if (micro.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                        contentDescription = "બુકમાર્ક",
                                        tint = if (micro.isBookmarked) ext.gold else ext.textMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        val subjCount = state.pyqQuestions.count { it.subjectId == micro.subjectId }
                        val canPractice = linkedCount > 0 || subjCount > 0 || state.pyqQuestions.isNotEmpty()
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("PDF પ્રશ્નો: ${stats?.pdfLinkedCount ?: 0}", style = MaterialTheme.typography.labelMedium, color = ext.gold)
                            Text(
                                "લિંક્ડ PYQs: ${if (linkedCount > 0) "$linkedCount" else "$subjCount (વિષય)"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.emerald
                            )
                            Text("ચોકસાઈ: $accuracy%", style = MaterialTheme.typography.labelMedium, color = ext.cyan)
                        }
                        if (canReorderMicrothemes) {
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("ક્રમ બદલો", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                                OrderMoveButtons(
                                    itemName = micro.name,
                                    currentPosition = microIndex + 1,
                                    total = filtered.size,
                                    onMoveUp = { onReorderMicrotheme(micro.id, -1, visibleFilteredMicrothemeIds) },
                                    onMoveDown = { onReorderMicrotheme(micro.id, 1, visibleFilteredMicrothemeIds) },
                                    onSetPosition = { position -> onSetMicrothemePosition(micro.id, position, visibleFilteredMicrothemeIds) },
                                    testTagPrefix = "microtheme_list_order_${micro.id}"
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onOpenMicrotheme(micro.id) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("લિંક્ડ PYQs")
                            }
                            Button(
                                onClick = { onPracticeMicrotheme(micro.id) },
                                enabled = canPractice,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("પ્રેક્ટિસ")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMicroEditor && catalogSubjects.isNotEmpty()) {
        MicrothemeEditorDialog(
            initial = editingMicro,
            subjects = catalogSubjects,
            defaultSubjectId = if (selectedSubjectId != -1L) selectedSubjectId else catalogSubjects.first().id,
            onDismiss = { showMicroEditor = false },
            onSave = { sId, name, hist, notes, existing ->
                if (existing == null) {
                    onAddCustomMicrotheme(sId, name, hist, notes)
                } else {
                    onToggleBookmark(existing.copy(subjectId = sId, name = name, historicalQuestionCount = hist, notes = notes))
                }
            }
        )
    }
    movingMicro?.let { m ->
        MicrothemeMoveDialog(
            microtheme = m,
            subjects = catalogSubjects,
            topics = if (mainsOnly) state.mainsTopics else state.topics,
            onDismiss = { movingMicro = null },
            onConfirmMove = { toSubj, alsoPyq, toTopic -> onMoveMicrotheme(m, toSubj, alsoPyq, toTopic) }
        )
    }
    deletingMicro?.let { m ->
        MicrothemeDeleteDialog(
            microtheme = m,
            otherMicrothemes = catalogMicrothemes.filter { it.id != m.id },
            subjects = catalogSubjects,
            onDismiss = { deletingMicro = null },
            onConfirmDelete = { moveLinksTo -> onDeleteMicrotheme(m, moveLinksTo) }
        )
    }
}

@Composable
fun MicrothemeDetailScreen(
    microthemeId: Long,
    state: HomeSyllabusUiState,
    scope: SyllabusScopeUi = SyllabusScopeUi(),
    onBack: () -> Unit,
    onPracticeMicrotheme: (Long) -> Unit,
    onOpenPyqDetail: (Long) -> Unit,
    onUpdateMicrotheme: (MicrothemeEntity) -> Unit,
    onLinkPyq: (Long, Long) -> Unit,
    onLinkPyqs: (List<Long>, Long) -> Unit = { _, _ -> },
    onUnlinkPyq: (Long, Long) -> Unit,
    onMoveMicrotheme: (MicrothemeEntity, Long, Boolean, Long?) -> Unit = { _, _, _, _ -> },
    onDeleteMicrotheme: (MicrothemeEntity, Long?) -> Unit = { _, _ -> },
    onAddManualPyq: (PyqQuestionEntity, List<Long>) -> Unit = { _, _ -> },
    onMovePyq: (Long, Long?, Long?, Pair<Long?, Long>?) -> Unit = { _, _, _, _ -> },
    onDeletePyq: (PyqQuestionEntity) -> Unit = {},
    onCreateLeitnerCard: (Long, Long?, String, String, String) -> Unit = { _, _, _, _, _ -> }
) {
    val ext = LocalUpscColors.current
    val micro = remember(state.microthemes, state.mainsMicrothemes, microthemeId) { state.allMicrothemes().find { it.id == microthemeId } }
    val subject = remember(state.subjects, state.mainsSubjects, micro?.subjectId) { state.allSubjects().find { it.id == micro?.subjectId } }
    val stats = state.microthemeStats[microthemeId]
    val linkedQuestionIds = remember(state.questionMicrothemeLinks, microthemeId) {
        state.questionMicrothemeLinks.filter { it.microthemeId == microthemeId }.map { it.questionId }.toSet()
    }
    val stageQuestions = remember(state.pyqQuestions, scope.stages) {
        PyqStage.questionsFor(scope.stages, state.pyqQuestions)
    }
    // Exam + year scope from the syllabus card: only its questions are listed.
    val scopeData = remember(
        stageQuestions, state.questionMicrothemeLinks, state.microthemes, state.mainsMicrothemes, state.exams,
        scope.examIds, scope.years, scope.stages
    ) {
        PyqAnalysisLogic.syllabusScope(
            questions = stageQuestions,
            links = state.questionMicrothemeLinks,
            microthemes = state.allMicrothemes(),
            exams = state.exams,
            selectedExamIds = scope.examIds,
            selectedYears = scope.years,
            selectedStages = scope.stages
        )
    }
    // Exam, year OR stage selection narrows the tree to the matching questions.
    val scopeActive = scope.active
    val linkedQuestions = remember(stageQuestions, linkedQuestionIds, scopeActive, scopeData) {
        stageQuestions.filter { it.id in linkedQuestionIds }
            .let { if (scopeActive) it.filter { q -> q.id in scopeData.questionIds } else it }
    }
    val linksByQuestion = remember(state.questionMicrothemeLinks) {
        state.questionMicrothemeLinks.groupBy { it.questionId }.mapValues { e -> e.value.map { it.microthemeId } }
    }

    var notesText by remember(micro?.notes) { mutableStateOf(micro?.notes.orEmpty()) }
    var showLinkPicker by remember { mutableStateOf(false) }
    var showMicroEditor by remember { mutableStateOf(false) }
    var showMicroMove by remember { mutableStateOf(false) }
    var showMicroDelete by remember { mutableStateOf(false) }
    var showAddPyqDialog by remember { mutableStateOf(false) }
    var showAddLeitnerCardDialog by remember { mutableStateOf(false) }
    var movingPyq by remember { mutableStateOf<PyqQuestionEntity?>(null) }
    var deletingPyq by remember { mutableStateOf<PyqQuestionEntity?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = micro?.name ?: "માઇક્રોથીમ",
                subtitle = subject?.name,
                onBack = onBack,
                actions = {
                    if (micro != null) {
                        IconButton(onClick = { showMicroEditor = true }) {
                            Icon(Icons.Default.Edit, contentDescription = "નામ બદલો", tint = ext.lavenderAccent)
                        }
                        IconButton(onClick = { showMicroMove = true }) {
                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "વિષય બદલો", tint = ext.cyan)
                        }
                        IconButton(onClick = { showMicroDelete = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", tint = ext.coral)
                        }
                        IconButton(onClick = { onUpdateMicrotheme(micro.copy(isBookmarked = !micro.isBookmarked)) }) {
                            Icon(
                                if (micro.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = "બુકમાર્ક",
                                tint = if (micro.isBookmarked) ext.gold else ext.textMuted
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (micro == null) return@Scaffold
        val attempted = stats?.attemptedCount ?: 0
        val correct = stats?.correctCount ?: 0
        val incorrect = (attempted - correct).coerceAtLeast(0)
        val accuracy = if (attempted > 0) (correct * 100) / attempted else 0

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "સાંભળો",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted
                    )
                    com.example.ui.components.SpeakerButton(
                        contentKey = "microtheme_${micro.id}",
                        text = micro.name + (if (micro.notes.isNotBlank()) "\n" + micro.notes else ""),
                        tts = com.example.ui.components.rememberGlobalTts()
                    )
                }
            }

            item {
                DarkCard(elevated = true) {
                    com.example.ui.components.TtsReadableText(
                        contentKey = "microtheme_${micro.id}",
                        text = micro.name,
                        speechText = micro.name + (if (micro.notes.isNotBlank()) "\n" + micro.notes else ""),
                        tts = com.example.ui.components.rememberGlobalTts(),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(Modifier.height(8.dp))
                    // This screen is scoped to this microtheme only: counts and
                    // practice never widen to the whole subject's questions.
                    val canPractice = linkedQuestions.isNotEmpty()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("PDF ઐતિહાસિક પ્રશ્નો: ${micro.historicalQuestionCount}", color = ext.gold, style = MaterialTheme.typography.labelLarge)
                        Text(
                            "આયાત લિંક્ડ PYQs: ${linkedQuestions.size}",
                            color = ext.emerald,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "પ્રયાસ: $attempted • સાચા: $correct • ખોટા: $incorrect • ચોકસાઈ: $accuracy%",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.cyan
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onPracticeMicrotheme(micro.id) },
                            enabled = canPractice,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("પ્રેક્ટિસ કરો (${linkedQuestions.size})")
                        }
                        OutlinedButton(
                            onClick = { onUpdateMicrotheme(micro.copy(isMastered = !micro.isMastered)) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (micro.isMastered) "માસ્ટર્ડ ✓" else "માસ્ટર્ડ માર્ક કરો")
                        }
                    }
                }
            }

            item {
                DarkCard {
                    Text("માઇક્રોથીમ નોંધ", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        placeholder = { Text("મુખ્ય મુદ્દાઓ, કલમો, ટૂંકા નોંધ અહીં લખો...") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onUpdateMicrotheme(micro.copy(notes = notesText)) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("નોંધ સાચવો")
                        }
                        OutlinedButton(
                            onClick = { showAddLeitnerCardDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("microtheme_add_leitner_btn")
                        ) {
                            Icon(Icons.Default.Style, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("+ Leitner કાર્ડ")
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("લિંક્ડ PYQs (${linkedQuestions.size})", style = MaterialTheme.typography.titleMedium)
                    Row {
                        TextButton(onClick = { showAddPyqDialog = true }) {
                            Text("+ નવો PYQ")
                        }
                        TextButton(onClick = { showLinkPicker = true }) {
                            Text("+ લિંક કરો")
                        }
                    }
                }
            }

            if (linkedQuestions.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.Link,
                        title = if (scopeActive) {
                            "પસંદ કરેલા પરીક્ષા/વર્ષમાં કોઈ પ્રશ્નો નથી"
                        } else {
                            "આ માઇક્રોથીમ સાથે કોઈ PYQ લિંક નથી"
                        },
                        subtitle = if (scopeActive) {
                            "પસંદગી બદલો, અથવા સ્કોપમાં આવતા પ્રશ્નો જોડો."
                        } else {
                            "PYQ બેંકમાંથી આ માઇક્રોથીમ સાથે પ્રશ્ન જોડો અથવા નવો PYQ ઉમેરો."
                        },
                        actionLabel = "+ નવો PYQ ઉમેરો",
                        onAction = { showAddPyqDialog = true }
                    )
                }
            } else {
                items(linkedQuestions, key = { it.id }) { q ->
                    val exLabel = q.examName.ifBlank { q.examCategory }
                    DarkCard(onClick = { onOpenPyqDetail(q.id) }, linkUrl = cardLink("pyq", q.id)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "$exLabel ${if (q.examYear > 0) q.examYear else ""} • પૃષ્ઠ ${q.sourcePageNumber}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.gold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { movingPyq = q }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "ખસેડો", tint = ext.cyan, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { onUnlinkPyq(q.id, micro.id) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Link, contentDescription = "અનલિંક કરો", tint = ext.gold, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { deletingPyq = q }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", tint = ext.coral, modifier = Modifier.size(16.dp))
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(q.questionText.ifBlank { "[ફોટો પ્રશ્ન]" }, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            com.example.ui.components.VerificationBadge(q.verificationStatus)
                        }
                    }
                }
            }
        }
    }

    if (showMicroEditor && micro != null) {
        MicrothemeEditorDialog(
            initial = micro,
            subjects = state.subjectsLike(micro?.subjectId ?: 0L),
            defaultSubjectId = micro.subjectId,
            onDismiss = { showMicroEditor = false },
            onSave = { sId, name, hist, notes, existing ->
                existing?.let {
                    onUpdateMicrotheme(it.copy(subjectId = sId, name = name, historicalQuestionCount = hist, notes = notes))
                }
            }
        )
    }

    if (showMicroMove && micro != null) {
        MicrothemeMoveDialog(
            microtheme = micro,
            subjects = state.subjectsLike(micro?.subjectId ?: 0L),
            topics = state.topicsLike(micro?.subjectId ?: 0L),
            onDismiss = { showMicroMove = false },
            onConfirmMove = { toSubj, alsoPyq, toTopic -> onMoveMicrotheme(micro, toSubj, alsoPyq, toTopic) }
        )
    }

    if (showMicroDelete && micro != null) {
        MicrothemeDeleteDialog(
            microtheme = micro,
            otherMicrothemes = state.microthemesLike(micro.id).filter { it.id != micro.id },
            subjects = state.subjectsLike(micro?.subjectId ?: 0L),
            onDismiss = { showMicroDelete = false },
            onConfirmDelete = { moveLinksTo ->
                onDeleteMicrotheme(micro, moveLinksTo)
                onBack()
            }
        )
    }

    if (showAddPyqDialog && micro != null) {
        PyqEditorDialog(
            initial = null,
            exams = state.exams,
            subjects = state.subjectsLike(micro.subjectId),
            microthemes = state.microthemesLike(micro.subjectId),
            initialLinkedMicroIds = listOf(micro.id),
            known = remember(state.pyqQuestions) { com.example.ui.components.PyqEditorKnownOptions.from(state.pyqQuestions) },
            defaultSubjectId = micro.subjectId,
            defaultExamId = subject?.examId,
            defaultStage = if (isMainsSyllabusId(micro.subjectId)) "MAINS" else "PRELIMS",
            onDismiss = { showAddPyqDialog = false },
            onSave = { q, microIds -> onAddManualPyq(q, microIds) }
        )
    }

    movingPyq?.let { q ->
        PyqMoveDialog(
            question = q,
            exams = state.exams,
            subjects = state.subjectsLike(micro?.subjectId ?: q.subjectId ?: -1L),
            microthemes = state.microthemesLike(micro?.subjectId ?: q.subjectId ?: -1L),
            linkedMicroIds = linksByQuestion[q.id].orEmpty(),
            onDismiss = { movingPyq = null },
            onConfirmMove = { exId, subId, pair -> onMovePyq(q.id, exId, subId, pair) }
        )
    }

    deletingPyq?.let { q ->
        ConfirmDeleteDialog(
            title = "PYQ પ્રશ્ન ડિલીટ કરો?",
            message = "શું તમે આ PYQ પ્રશ્ન કાયમી રીતે ડિલીટ કરવા માંગો છો?",
            onDismiss = { deletingPyq = null },
            onConfirm = { onDeletePyq(q) }
        )
    }

    if (showLinkPicker) {
        // Multi-select restore: tick any number of questions (or "બધા") and link them in
        // one transaction — the fast path for re-linking a microtheme whose links were
        // wiped by the old REPLACE-on-edit bug.
        var sameSubjectOnly by remember { mutableStateOf(true) }
        var selectedIds by remember { mutableStateOf(setOf<Long>()) }
        // Stage lock: only questions of this microtheme's own stage can be linked
        // here — Prelims microthemes never take Mains questions (and vice versa).
        val microIsMains = micro != null && isMainsSyllabusId(micro.subjectId)
        val unlinkedAll = remember(state.pyqQuestions, linkedQuestionIds, microIsMains) {
            state.pyqQuestions.filter {
                it.id !in linkedQuestionIds &&
                    it.stage.equals(if (microIsMains) "MAINS" else "PRELIMS", ignoreCase = true)
            }
        }
        val unlinked = remember(unlinkedAll, sameSubjectOnly, micro) {
            if (sameSubjectOnly) unlinkedAll.filter { it.subjectId == micro?.subjectId } else unlinkedAll
        }
        AlertDialog(
            onDismissRequest = { showLinkPicker = false },
            containerColor = ext.cardElevated,
            title = { Text("PYQ જોડો") },
            text = {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterPill(
                            "આ વિષયના (${unlinkedAll.count { it.subjectId == micro?.subjectId }})",
                            sameSubjectOnly,
                            {
                                sameSubjectOnly = true
                                selectedIds = emptySet()
                            }
                        )
                        FilterPill(
                            "બધા (${unlinkedAll.size})",
                            !sameSubjectOnly,
                            {
                                sameSubjectOnly = false
                                selectedIds = emptySet()
                            }
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedIds = if (selectedIds.containsAll(unlinked.map { it.id })) {
                                    emptySet()
                                } else {
                                    unlinked.map { it.id }.toSet()
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = unlinked.isNotEmpty() && selectedIds.containsAll(unlinked.map { it.id }),
                            onCheckedChange = { checked ->
                                selectedIds = if (checked) unlinked.map { it.id }.toSet() else emptySet()
                            }
                        )
                        Text(
                            "બધા પસંદ કરો (${selectedIds.size}/${unlinked.size})",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    LazyColumn(modifier = Modifier.height(280.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(unlinked, key = { it.id }) { q ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = ext.cardSurface,
                                border = BorderStroke(1.dp, if (q.id in selectedIds) ext.primaryPurple else ext.cardBorder),
                                onClick = {
                                    selectedIds = if (q.id in selectedIds) selectedIds - q.id else selectedIds + q.id
                                }
                            ) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = q.id in selectedIds,
                                        onCheckedChange = { checked ->
                                            selectedIds = if (checked) selectedIds + q.id else selectedIds - q.id
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("${q.examName.ifBlank { q.examCategory }} ${q.examYear}", style = MaterialTheme.typography.labelSmall, color = ext.gold, modifier = Modifier.weight(1f))
                                            com.example.ui.components.VerificationBadge(q.verificationStatus)
                                        }
                                        Text(q.questionText.ifBlank { "[ફોટો પ્રશ્ન]" }, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { showLinkPicker = false }) { Text("બંધ કરો") }
                    Button(
                        enabled = selectedIds.isNotEmpty(),
                        onClick = {
                            onLinkPyqs(selectedIds.toList(), microthemeId)
                            showLinkPicker = false
                        }
                    ) { Text("જોડો (${selectedIds.size})") }
                }
            }
        )
    }

    if (showAddLeitnerCardDialog && micro != null) {
        var front by remember { mutableStateOf("") }
        var back by remember { mutableStateOf("") }
        var cardNotes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddLeitnerCardDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("Leitner Box I ફ્લેશકાર્ડ ઉમેરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${subject?.gujaratiName ?: ""} • ${micro.name}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.cyan
                    )
                    OutlinedTextField(
                        value = front,
                        onValueChange = { front = it },
                        label = { Text("આગળ / પ્રશ્ન / મુખ્ય શબ્દ") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = back,
                        onValueChange = { back = it },
                        label = { Text("પાછળ / જવાબ / સમજૂતી") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cardNotes,
                        onValueChange = { cardNotes = it },
                        label = { Text("વૈકલ્પિક નોંધ") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = front.isNotBlank() && back.isNotBlank(),
                    onClick = {
                        onCreateLeitnerCard(micro.subjectId, micro.id, front, back, cardNotes)
                        showAddLeitnerCardDialog = false
                    }
                ) { Text("Box I માં ઉમેરો") }
            },
            dismissButton = {
                TextButton(onClick = { showAddLeitnerCardDialog = false }) { Text("રદ કરો") }
            }
        )
    }
}
