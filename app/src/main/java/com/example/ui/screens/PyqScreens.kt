package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.GppMaybe
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.db.PyqDuplicateOverride
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.PyqRichMediaCodec
import com.example.data.pyqimport.QuestionSourceExtractor
import com.example.data.db.formatPyqCorrectAnswerDisplay
import com.example.data.db.isCorrectPyqOption
import com.example.data.db.isDeletedPyqQuestion
import com.example.data.db.resolvePyqImageModel
import com.example.ui.components.LinkCopyButton
import com.example.ui.components.screenLink
import com.example.ui.components.cardLink
import com.example.ui.components.BulkPyqEditDialog
import com.example.ui.components.BulkPyqEditLogic
import com.example.ui.components.BulkPyqMoveDialog
import com.example.ui.components.BulkSelectionBar
import com.example.ui.components.ExamDeleteDialog
import com.example.ui.components.ExamEditorDialog
import com.example.ui.components.MicrothemeDeleteDialog
import com.example.ui.components.MicrothemeEditorDialog
import com.example.ui.components.SubjectDeleteDialog
import com.example.ui.components.SubjectEditorDialog
import com.example.ui.components.YearMoveDialog
import com.example.data.db.ExamEntity
import com.example.data.db.SubjectEntity
import com.example.data.db.MicrothemeEntity
import com.example.data.db.isMainsSyllabusId
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DarkCard
import com.example.ui.components.EmptyStateCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.ui.components.FilterPill
import com.example.ui.components.ImageEditorAndPreviewDialog
import com.example.ui.components.LavenderFeatureCard
import com.example.ui.components.PyqEditorDialog
import com.example.ui.components.PyqMoveDialog
import com.example.ui.components.ScaledMediaSlotImage
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.PyqModuleUiState
import org.json.JSONArray
import java.io.File

/** Verified/unverified filter used by the PYQ bank status chips (unit-tested). */
internal fun matchesVerificationFilter(qStatus: String, filter: String): Boolean = when (filter) {
    "VERIFIED" -> qStatus == "VERIFIED"
    "UNVERIFIED" -> qStatus != "VERIFIED"
    else -> true
}

/** Normalized key for PYQ duplicate detection (case / punctuation / whitespace insensitive). */
private val PYQ_DUP_NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}]+")
private val PYQ_DUP_SPACE_REGEX = Regex("\\s+")

internal fun pyqDuplicateKey(questionText: String): String =
    questionText.lowercase()
        .replace(PYQ_DUP_NON_ALNUM_REGEX, " ")
        .trim()
        .replace(PYQ_DUP_SPACE_REGEX, " ")

/**
 * Ids of PYQ questions that are duplicates of each other — the same normalized text
 * appearing in a cluster of two or more (blank texts ignored), plus any question the
 * user forced in with [PyqDuplicateOverride.FORCE_IN]. Questions forced out with
 * [PyqDuplicateOverride.FORCE_OUT] are dropped before clustering, so removing one copy
 * re-clusters what remains instead of leaving a one-member "duplicate" behind.
 */
internal fun pyqDuplicateIds(questions: List<PyqQuestionEntity>): Set<Long> =
    pyqDuplicateIds(questions, pyqDuplicateKeyIndex(questions))

/**
 * Normalized duplicate key of every question, computed **once** per question list.
 *
 * The bank recomputes the duplicate set on every keystroke in the search box; re-running the
 * punctuation/whitespace regexes for thousands of questions each time made typing visibly lag, so
 * the keys are built once and only grouped afterwards.
 */
internal fun pyqDuplicateKeyIndex(questions: List<PyqQuestionEntity>): Map<Long, String> =
    questions.associate { it.id to pyqDuplicateKey(it.questionText) }

/** Same as [pyqDuplicateIds] but with keys already normalized by [pyqDuplicateKeyIndex]. */
internal fun pyqDuplicateIds(
    questions: List<PyqQuestionEntity>,
    keys: Map<Long, String>
): Set<Long> {
    val forcedOut = questions
        .filter { it.duplicateOverride == PyqDuplicateOverride.FORCE_OUT }
        .map { it.id }
        .toSet()
    val byKey = questions
        .filter { it.duplicateOverride != PyqDuplicateOverride.FORCE_OUT }
        .mapNotNull { q ->
            val key = keys[q.id]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            key to q.id
        }
        .groupBy({ it.first }, { it.second })
    val auto = byKey.filterValues { it.size > 1 }.values.flatten().toSet()
    val forcedIn = questions
        .filter { it.duplicateOverride == PyqDuplicateOverride.FORCE_IN }
        .map { it.id }
        .toSet()
    return (auto + forcedIn) - forcedOut
}

/**
 * One-line badge describing a question's duplicate state for the bank card — null when
 * the question is neither an automatic duplicate nor manually overridden.
 */
internal fun pyqDuplicateBadge(question: PyqQuestionEntity, duplicateIds: Set<Long>): String? = when {
    question.duplicateOverride == PyqDuplicateOverride.FORCE_IN ->
        "🔁 ડુપ્લિકેટમાં નાખેલ — ફક્ત ડુપ્લિકેટ વ્યૂમાં બતાવાય છે"
    question.duplicateOverride == PyqDuplicateOverride.FORCE_OUT ->
        "✓ ડુપ્લિકેટ યાદીમાંથી કાઢેલ"
    question.id in duplicateIds ->
        "🔁 ડુપ્લિકેટ (બે કોપી)"
    else -> null
}

/**
 * "ફક્ત ડુપ્લિકેટ" view: when [enabled] the list keeps ONLY the questions whose id is in
 * [duplicateIds] (the duplicates of the current filtered list) so they are shown on their
 * own, immediately visible at the top instead of being appended after every other question.
 */
internal fun pyqDuplicateOnly(
    questions: List<PyqQuestionEntity>,
    duplicateIds: Set<Long>,
    enabled: Boolean
): List<PyqQuestionEntity> = if (enabled) questions.filter { it.id in duplicateIds } else questions

internal fun parseExtraStatementsToDisplay(questionText: String, statementsJson: String): List<String> {
    if (statementsJson.isBlank() || statementsJson == "[]") return emptyList()
    return runCatching {
        val arr = JSONArray(statementsJson)
        (0 until arr.length()).mapNotNull { idx ->
            val st = arr.optString(idx).trim()
            if (st.isNotBlank() && !questionText.contains(st, ignoreCase = true)) st else null
        }
    }.getOrDefault(emptyList())
}

/**
 * "અન્ય" bucket: questions not attached to any subject and without
 * microtheme links — the misc/unlinked pile of the bank.
 */
fun isOtherUnlinkedPyq(q: PyqQuestionEntity, linkedMicroIds: Collection<Long>): Boolean =
    q.subjectId == null && linkedMicroIds.isEmpty()

@Composable
fun PyqHubScreen(
    state: PyqModuleUiState,
    onOpenPyqBank: () -> Unit,
    onOpenPracticeMode: (String) -> Unit,
    onOpenPdfImport: () -> Unit,
    onOpenLinkedPyqs: () -> Unit,
    onOpenMcqTest: () -> Unit,
    onOpenOmrSheet: () -> Unit = {},
    onOpenMicrothemeAnalysis: () -> Unit = {},
    onOpenCatalogManager: (Int) -> Unit = {},
    onAddManualPyq: (PyqQuestionEntity, List<Long>) -> Unit = { _, _ -> },
    onDeleteAllPyqs: () -> Unit = {},
    onSelectStage: (String) -> Unit = {}
) {
    val ext = LocalUpscColors.current
    val attemptedCount = state.latestAttemptMap.size
    val correctCount = state.latestAttemptMap.values.count { it.isCorrect }
    var showAddPyqDialog by remember { mutableStateOf(false) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("pyq_hub_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DarkCard(linkUrl = screenLink("pyq_hub"), elevated = true) {
                Text("PYQ & પ્રેક્ટિસ સેન્ટર", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${state.exams.size} પરીક્ષાઓ • ${state.subjects.size} વિષયો • ${state.questions.questionsForStage(state.stageFilter).size} PYQs • $attemptedCount પ્રયાસિત • $correctCount સાચા",
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.cyan
                )
                Spacer(Modifier.height(10.dp))
                StageFilterSelector(state.stageFilter, onSelectStage, testTagPrefix = "hub_stage")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showAddPyqDialog = true },
                        modifier = Modifier.weight(1f).testTag("hub_add_pyq_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("+ નવો PYQ")
                    }
                    if (state.questions.isNotEmpty()) {
                        IconButton(
                            onClick = { showDeleteAllConfirm = true },
                            modifier = Modifier.testTag("hub_delete_all_pyqs_btn")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "બધા PYQ ડિલીટ કરો", tint = ext.coral)
                        }
                    }
                }
            }
        }

        item {
            HubActionCard(linkUrl = screenLink("pyq_bank"), 
                title = "PYQ બેંક (Question Bank)",
                subtitle = "વર્ષ, વિષય, માઇક્રોથીમ, સાચા/ખોટા, બુકમાર્ક અને અન્ય ફિલ્ટર્સ + મલ્ટિ-સિલેક્ટથી એકસાથે ડિલીટ/ખસેડો/એડિટ",
                icon = Icons.Default.Quiz,
                accent = MaterialTheme.colorScheme.primary,
                onClick = onOpenPyqBank,
                tag = "open_pyq_bank_btn"
            )
        }


        item {
            DarkCard(linkUrl = screenLink("pyq_practice"), 
                onClick = { onOpenPracticeMode("MIX") },
                accentBorder = ext.emerald.copy(alpha = 0.45f),
                modifier = Modifier.testTag("open_pyq_practice_btn")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = ext.emerald, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("PYQ પ્રેક્ટિસ (Practice Mode)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "વર્ષ મુજબ (Year-wise), વિષય મુજબ (Subject-wise) અથવા બધા મિક્સ (All Mix) મોડમાં પ્રેક્ટિસ",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textMuted
                            )
                        }
                    }
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = ext.emerald)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterPill("વર્ષ મુજબ", false, { onOpenPracticeMode("YEAR") }, Modifier.testTag("hub_practice_year_chip"))
                    FilterPill("વિષય મુજબ", false, { onOpenPracticeMode("SUBJECT") }, Modifier.testTag("hub_practice_subject_chip"))
                    FilterPill("બધા મિક્સ", false, { onOpenPracticeMode("MIX") }, Modifier.testTag("hub_practice_mix_chip"))
                }
            }
        }

        item {
            Box(modifier = Modifier.fillMaxWidth()) {
                LavenderFeatureCard(
                    title = "PYQ ઇમ્પોર્ટ સેન્ટર (100% Offline)",
                    subtitle = "PDF ટેક્સ્ટ, નોર્મલ બલ્ક ટેક્સ્ટ અને સ્ટ્રક્ચર્ડ બેચ દ્વારા UPSC/GPSC પ્રશ્નો ઉમેરો",
                    icon = Icons.Default.PictureAsPdf,
                    onClick = onOpenPdfImport,
                    modifier = Modifier.testTag("open_pyq_import_btn")
                )
                // 🔗 copies this feature card's in-app link.
                LinkCopyButton(
                    url = screenLink("pyq_import"),
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp)
                )
            }
        }


        item {
            HubActionCard(linkUrl = screenLink("omr_sheet"), 
                title = "OMR શીટ પ્રેક્ટિસ (${state.omrSheets.size})",
                subtitle = "પ્રશ્ન સંખ્યા, વિકલ્પ E સાથે/વિના, ટાઇમર અને આન્સર કી ચેકિંગ સાથે કસ્ટમ OMR",
                icon = Icons.Default.GridView,
                accent = ext.cyan,
                onClick = onOpenOmrSheet,
                tag = "open_omr_sheet_btn"
            )
        }
    }

    if (showAddPyqDialog) {
        PyqEditorDialog(
            initial = null,
            exams = state.exams,
            subjects = state.subjects,
            microthemes = state.microthemes,
            initialLinkedMicroIds = emptyList(),
            defaultStage = state.stageFilter,
            known = remember(state.questions) { com.example.ui.components.PyqEditorKnownOptions.from(state.questions) },
            onDismiss = { showAddPyqDialog = false },
            onSave = onAddManualPyq
        )
    }

    if (showDeleteAllConfirm) {
        ConfirmDeleteDialog(
            title = "બધા PYQs ડિલીટ કરો?",
            message = "શું તમે એપમાંથી બધા ${state.questions.size} PYQ પ્રશ્નો કાયમી રીતે ડિલીટ કરવા માંગો છો?",
            onDismiss = { showDeleteAllConfirm = false },
            onConfirm = {
                onDeleteAllPyqs()
                showDeleteAllConfirm = false
            }
        )
    }
}

@Composable
private fun HubActionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    tag: String,
    linkUrl: String? = null
) {
    DarkCard(
        onClick = onClick,
        linkUrl = linkUrl,
        accentBorder = accent.copy(alpha = 0.45f),
        modifier = Modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LocalUpscColors.current.textMuted)
                }
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = accent)
        }
    }
}

@Composable
fun PyqBankScreen(
    state: PyqModuleUiState,
    onBack: () -> Unit,
    onOpenQuestionDetail: (Long) -> Unit,
    onStartFilteredPractice: (Long, Long, Int, String) -> Unit,
    onToggleBookmark: (PyqQuestionEntity) -> Unit,
    onToggleVerify: (PyqQuestionEntity) -> Unit = { onToggleBookmark(it) },
    onSaveFullPyq: (PyqQuestionEntity, List<Long>) -> Unit = { _, _ -> },
    onMovePyq: (Long, Long?, Long?, Pair<Long?, Long>?) -> Unit = { _, _, _, _ -> },
    onDeletePyq: (PyqQuestionEntity) -> Unit = {},
    onDeleteAllPyqs: () -> Unit = {},
    onDeletePyqsByIds: (List<Long>) -> Unit = {},
    onRepairPyqs: (List<String>) -> Unit = {},
    onSetDuplicateOverride: (PyqQuestionEntity, Int) -> Unit = { _, _ -> },
    onSetDuplicateOverrideForIds: (List<Long>, Int) -> Unit = { _, _ -> },
    onSelectStage: (String) -> Unit = {},
    // --- Catalog management (moved here from the Catalog manager) ---
    onSaveExam: (ExamEntity) -> Unit = {},
    onDeleteExam: (ExamEntity, Long?) -> Unit = { _, _ -> },
    onSaveSubject: (SubjectEntity) -> Unit = {},
    onDeleteSubject: (SubjectEntity, Long?) -> Unit = { _, _ -> },
    onAddMicrotheme: (Long, String, Int, String) -> Unit = { _, _, _, _ -> },
    onUpdateMicrotheme: (MicrothemeEntity) -> Unit = {},
    onDeleteMicrotheme: (MicrothemeEntity, Long?) -> Unit = { _, _ -> },
    onMovePyqsExamYear: (Int, Int) -> Unit = { _, _ -> },
    onDeletePyqsByYear: (Int) -> Unit = {}
) {
    val ext = LocalUpscColors.current
    var searchQuery by remember { mutableStateOf("") }
    // Typing stays instant: the list is filtered a moment after the last keystroke instead of on
    // every character (thousands of questions × all their details).
    var appliedQuery by remember { mutableStateOf("") }
    LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank()) {
            appliedQuery = ""
        } else {
            kotlinx.coroutines.delay(220)
            appliedQuery = searchQuery
        }
    }
    var selectedExamId by remember { mutableStateOf<Long?>(null) }
    var selectedSubjectId by remember { mutableStateOf(-1L) }
    var selectedMicrothemeId by remember { mutableStateOf(-1L) }
    var selectedYear by remember { mutableStateOf(-1) }
    // Switching stages drops the old subject/microtheme selection (they are stage-scoped).
    LaunchedEffect(state.stageFilter) {
        selectedSubjectId = -1L
        selectedMicrothemeId = -1L
    }
    var statusFilter by remember { mutableStateOf("ALL") } // ALL, ATTEMPTED, UNATTEMPTED, CORRECT, INCORRECT, BOOKMARKED, NEEDS_REVIEW, OTHERS
    var showDuplicatesSeparately by remember { mutableStateOf(false) }
    var sortAscending by remember { mutableStateOf(false) }
    // "ક્ષેત્ર": show only ONE detail of every filtered question (બધું = the normal card).
    var selectedField by remember { mutableStateOf(PyqFieldOption.ALL) }
    // Field mode groups: values whose questions are expanded (tap a value to open it;
    // in select mode tapping a value selects all its questions at once).
    var expandedFieldGroups by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(selectedField) { expandedFieldGroups = emptySet() }
    val clipboard = LocalClipboardManager.current
    var fieldCopyMessage by remember { mutableStateOf("") }
    LaunchedEffect(fieldCopyMessage) {
        if (fieldCopyMessage.isNotBlank()) {
            kotlinx.coroutines.delay(3000)
            fieldCopyMessage = ""
        }
    }

    // Multi-select bulk mode
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showBulkDelete by remember { mutableStateOf(false) }
    var showBulkMove by remember { mutableStateOf(false) }
    var showBulkEdit by remember { mutableStateOf(false) }

    // Catalog management state (exam / subject / microtheme editors and deletes, year actions).
    var catShowExamEditor by remember { mutableStateOf(false) }
    var catEditingExam by remember { mutableStateOf<ExamEntity?>(null) }
    var catDeletingExam by remember { mutableStateOf<ExamEntity?>(null) }
    var catShowSubjectEditor by remember { mutableStateOf(false) }
    var catEditingSubject by remember { mutableStateOf<SubjectEntity?>(null) }
    var catDeletingSubject by remember { mutableStateOf<SubjectEntity?>(null) }
    var catShowMicroEditor by remember { mutableStateOf(false) }
    var catEditingMicro by remember { mutableStateOf<MicrothemeEntity?>(null) }
    var catMovingYear by remember { mutableStateOf<Int?>(null) }
    var catDeletingMicro by remember { mutableStateOf<MicrothemeEntity?>(null) }
    var catDeletingYear by remember { mutableStateOf<Int?>(null) }

    var showPyqEditor by remember { mutableStateOf(false) }
    var editingPyq by remember { mutableStateOf<PyqQuestionEntity?>(null) }
    var movingPyq by remember { mutableStateOf<PyqQuestionEntity?>(null) }
    var deletingPyq by remember { mutableStateOf<PyqQuestionEntity?>(null) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }
    var showRepairDialog by remember { mutableStateOf(false) }
    var customNoiseInput by remember { mutableStateOf("") }

    val examMap = remember(state.exams) { state.exams.associateBy { it.id } }
    val subjectMap = remember(state.subjects) { state.subjects.associateBy { it.id } }
    val years = remember(state.questions, state.customYears) { PyqAnalysisLogic.mergedYearOptions(state.questions.map { it.examYear }, state.customYears) }
    val qMicroMap = remember(state.questionMicrothemeLinks) {
        state.questionMicrothemeLinks.groupBy({ it.questionId }, { it.microthemeId })
    }
    val microNameMap = remember(state.microthemes) { state.microthemes.associateBy { it.id } }
    // Every detail of a question (question/options/answer/explanation/paper/microtheme/source/
    // type/solution/notes) in one lowercased string, built once per question list: typing in the
    // search box then only compares strings instead of re-reading thousands of entities.
    // Built only while a query is being typed (blank query needs no index), so opening the bank
    // with thousands of questions costs nothing extra — and the memory is released again when the
    // search box is cleared.
    var searchIndex by remember { mutableStateOf(emptyMap<Long, String>()) }
    LaunchedEffect(state.questions, qMicroMap, microNameMap, subjectMap, appliedQuery.isNotBlank()) {
        searchIndex = if (appliedQuery.isBlank()) {
            emptyMap()
        } else {
            withContext(Dispatchers.Default) {
                state.questions.associate { q ->
                    q.id to pyqSearchHaystack(
                        q = q,
                        microNames = qMicroMap[q.id].orEmpty().mapNotNull { microNameMap[it]?.name },
                        subjectName = q.subjectId?.let { subjectMap[it]?.name }.orEmpty()
                    )
                }
            }
        }
    }
    // Exam id -> the labels a question may carry for it (name + short code), so the exam
    // chip also matches rows imported before the exam relation existed.
    val examLabelsById = remember(examMap) {
        examMap.mapValues { (_, exam) -> listOf(exam.name, exam.shortCode) }
    }
    // Everything except the duplicate view: stage + search + exam/subject/microtheme/year + status.
    val baseFiltered = remember(
        state.questions, appliedQuery, selectedExamId, selectedSubjectId, selectedMicrothemeId,
        selectedYear, statusFilter, sortAscending, state.latestAttemptMap, qMicroMap, examLabelsById,
        state.stageFilter, searchIndex
    ) {
        filterPyqBank(
            questions = state.questions,
            filter = PyqBankFilter(
                stage = state.stageFilter,
                searchQuery = appliedQuery,
                examId = selectedExamId,
                subjectId = selectedSubjectId,
                microthemeId = selectedMicrothemeId,
                year = selectedYear,
                statusFilter = statusFilter,
                sortAscending = sortAscending
            ),
            examLabelsById = examLabelsById,
            microIdsByQuestion = qMicroMap,
            attemptByQuestion = state.latestAttemptMap,
            searchIndex = searchIndex
        )
    }
    // Duplicates are detected inside the current filtered list, then the "🔁 ફક્ત ડુપ્લિકેટ"
    // toggle keeps only those rows — so pressing the button always shows the duplicates.
    var duplicateKeys by remember { mutableStateOf(emptyMap<Long, String>()) }
    LaunchedEffect(state.questions) {
        duplicateKeys = withContext(Dispatchers.Default) { pyqDuplicateKeyIndex(state.questions) }
    }
    val duplicateIds = remember(baseFiltered, duplicateKeys) { pyqDuplicateIds(baseFiltered, duplicateKeys) }
    val showDupSection = showDuplicatesSeparately && duplicateIds.isNotEmpty()
    val filtered = pyqDuplicateOnly(baseFiltered, duplicateIds, showDuplicatesSeparately)
    // Field mode: one group per distinct detail value (blank last), so tapping a value
    // shows every filtered question carrying it — ready to select / bulk-edit / copy.
    val fieldGroups = remember(filtered, selectedField, qMicroMap, microNameMap, subjectMap) {
        if (selectedField.isField) {
            pyqFieldGroups(
                questions = filtered,
                field = selectedField,
                microNamesByQuestion = { q ->
                    qMicroMap[q.id].orEmpty().mapNotNull { microNameMap[it]?.name }
                },
                subjectNameByQuestion = { q -> subjectMap[q.subjectId]?.name ?: "સામાન્ય" }
            )
        } else {
            emptyList()
        }
    }
    val stageQuestionCount = remember(state.questions, state.stageFilter) {
        state.questions.questionsForStage(state.stageFilter).size
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = if (selectionMode) "સિલેક્ટ (${selectedIds.size})" else "PYQ બેંક (${filtered.size})",
                subtitle = if (selectionMode) "પ્રશ્નો પસંદ કરી બલ્ક એક્શન લો" else "કુલ $stageQuestionCount વાસ્તવિક પ્રશ્નો",
                onBack = onBack,
                actions = {
                    if (selectionMode) {
                        TextButton(
                            onClick = {
                                val ids = filtered.map { it.id }.toSet()
                                selectedIds = if (selectedIds == ids) emptySet() else ids
                            },
                            modifier = Modifier.testTag("select_all_pyqs_btn")
                        ) {
                            Text(if (selectedIds.size == filtered.size && filtered.isNotEmpty()) "કોઈ નહીં" else "બધા")
                        }
                        TextButton(onClick = { selectionMode = false; selectedIds = emptySet() }) {
                            Text("રદ")
                        }
                    } else {
                        if (state.questions.isNotEmpty()) {
                            IconButton(
                                onClick = { showRepairDialog = true },
                                modifier = Modifier.testTag("repair_pyqs_btn")
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = "4-ઓપ્શન & વોટરમાર્ક સાફ કરો", tint = ext.cyan)
                            }
                            IconButton(
                                onClick = { showDeleteAllConfirm = true },
                                modifier = Modifier.testTag("delete_all_pyqs_btn")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "બધા PYQ ડિલીટ કરો", tint = ext.coral)
                            }
                        }
                        IconButton(onClick = { editingPyq = null; showPyqEditor = true }) {
                            Icon(Icons.Default.Add, contentDescription = "નવો PYQ ઉમેરો", tint = ext.lavenderAccent)
                        }
                        TextButton(
                            onClick = { selectionMode = true; selectedIds = emptySet() },
                            modifier = Modifier.testTag("toggle_pyq_select_mode")
                        ) {
                            Text("સિલેક્ટ")
                        }
                        TextButton(onClick = { sortAscending = !sortAscending }) {
                            Text(if (sortAscending) "વર્ષ ↑" else "વર્ષ ↓")
                        }
                    }
                }
            )
        }
    ) { padding ->
        // One scrolling list: the search/filter header scrolls away with the questions.
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
        item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Overview ("બધું") and catalog add/edit/delete for the current stage.
            val stageQuestionCount = remember(state.questions, state.stageFilter) {
                state.questions.questionsForStage(state.stageFilter).size
            }
            DarkCard(modifier = Modifier.testTag("bank_overview_card")) {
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
                                selectedExamId = null
                                selectedSubjectId = -1L
                                selectedMicrothemeId = -1L
                                selectedYear = -1
                                searchQuery = ""
                            },
                            modifier = Modifier.testTag("bank_show_all_btn")
                        ) { Text("બધું બતાવો") }
                    }
                    Text(
                        text = "પરીક્ષા ${state.exams.size} • વિષય ${state.subjects.size} • માઇક્રોથીમ ${state.microthemes.size} • પ્રશ્નો $stageQuestionCount",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { catEditingExam = null; catShowExamEditor = true },
                            modifier = Modifier.testTag("bank_add_exam_btn")
                        ) { Icon(Icons.Default.Add, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("પરીક્ષા") }
                        OutlinedButton(
                            onClick = { catEditingSubject = null; catShowSubjectEditor = true },
                            modifier = Modifier.testTag("bank_add_subject_btn")
                        ) { Icon(Icons.Default.Add, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("વિષય") }
                        OutlinedButton(
                            onClick = { catEditingMicro = null; catShowMicroEditor = true },
                            modifier = Modifier.testTag("bank_add_micro_btn")
                        ) { Icon(Icons.Default.Add, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("માઇક્રોથીમ") }
                    }
                    // Edit/delete the exam or subject selected in the filters (exactly one).
                    selectedExamId?.let { id ->
                        state.exams.firstOrNull { it.id == id }?.let { ex ->
                            Text("પરીક્ષા: ${ex.name}", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { catEditingExam = ex; catShowExamEditor = true }, modifier = Modifier.testTag("bank_edit_exam_btn")) { Icon(Icons.Default.Edit, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("નામ બદલો") }
                                OutlinedButton(onClick = { catDeletingExam = ex }, modifier = Modifier.testTag("bank_delete_exam_btn")) { Icon(Icons.Default.Delete, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("કાઢો") }
                            }
                        }
                    }
                    selectedSubjectId.takeIf { it != -1L }?.let { id ->
                        state.subjects.firstOrNull { it.id == id }?.let { sub ->
                            Text("વિષય: ${sub.name}", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { catEditingSubject = sub; catShowSubjectEditor = true }, modifier = Modifier.testTag("bank_edit_subject_btn")) { Icon(Icons.Default.Edit, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("નામ બદલો") }
                                OutlinedButton(onClick = { catDeletingSubject = sub }, modifier = Modifier.testTag("bank_delete_subject_btn")) { Icon(Icons.Default.Delete, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("કાઢો") }
                            }
                        }
                    }
                    selectedMicrothemeId.takeIf { it != -1L }?.let { id ->
                        state.microthemes.firstOrNull { it.id == id }?.let { mt ->
                            Text("માઇક્રોથીમ: ${mt.name}", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { catEditingMicro = mt; catShowMicroEditor = true }, modifier = Modifier.testTag("bank_edit_micro_btn")) { Icon(Icons.Default.Edit, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("નામ બદલો") }
                                OutlinedButton(onClick = { catDeletingMicro = mt }, modifier = Modifier.testTag("bank_delete_micro_btn")) { Icon(Icons.Default.Delete, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("કાઢો") }
                            }
                        }
                    }
                    // Year actions for the year selected in the filters (move or delete all its PYQs).
                    selectedYear.takeIf { it != -1 }?.let { year ->
                        Text("વર્ષ: $year", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { catMovingYear = year }, modifier = Modifier.testTag("bank_move_year_btn")) { Text("વર્ષ ખસેડો") }
                            OutlinedButton(onClick = { catDeletingYear = year }, modifier = Modifier.testTag("bank_delete_year_btn")) { Icon(Icons.Default.Delete, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("વર્ષ કાઢો") }
                        }
                    }
                }
            }
            state.statusMessage?.takeIf {
                it.contains("રિપેર") || it.contains("4-ઓપ્શન") || it.contains("વોટરમાર્ક") ||
                    it.contains("ડુપ્લિકેટ")
            }?.let { msg ->
                DarkCard(accentBorder = ext.emerald) {
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = ext.emerald)
                }
            }
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("બધું શોધો — પ્રશ્ન, વિકલ્પો, જવાબ, સમજૂતી, પેપર, માઇક્રોથીમ, સોર્સ, પ્રકાર, સોલ્વ રીત...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "ALL" to "બધા",
                    "VERIFIED" to "✓ વેરિફાઇડ",
                    "UNVERIFIED" to "✕ અનવેરિફાઇડ",
                    "NEEDS_REVIEW" to "… ચકાસણી"
                ).forEach { (key, label) ->
                    FilterPill(label, statusFilter == key, { statusFilter = key })
                }
                // Stays visible while the duplicate-only view is on so it can always be switched off again.
                if (duplicateIds.isNotEmpty() || showDuplicatesSeparately) {
                    FilterPill(
                        "🔁 ફક્ત ડુપ્લિકેટ (${duplicateIds.size})",
                        showDuplicatesSeparately,
                        { showDuplicatesSeparately = !showDuplicatesSeparately },
                        Modifier.testTag("dup_separate_toggle")
                    )
                }
            }

            StageFilterSelector(state.stageFilter, onSelectStage, testTagPrefix = "pyq_bank_stage")
            if (state.exams.isNotEmpty()) {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterPill("બધી પરીક્ષા", selectedExamId == null, { selectedExamId = null })
                    state.exams.forEach { ex ->
                        FilterPill(ex.name, selectedExamId == ex.id, { selectedExamId = if (selectedExamId == ex.id) null else ex.id })
                    }
                }
            }

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterPill("બધા વિષયો", selectedSubjectId == -1L, { selectedSubjectId = -1L; selectedMicrothemeId = -1L })
                state.subjects.forEach { s ->
                    FilterPill(s.name, selectedSubjectId == s.id, { selectedSubjectId = s.id; selectedMicrothemeId = -1L })
                }
            }

            if (selectedSubjectId != -1L) {
                val subjMicros = state.microthemes.filter { it.subjectId == selectedSubjectId }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterPill("બધી માઇક્રોથીમ", selectedMicrothemeId == -1L, { selectedMicrothemeId = -1L })
                    subjMicros.forEach { m ->
                        FilterPill(m.name, selectedMicrothemeId == m.id, { selectedMicrothemeId = m.id })
                    }
                }
            }

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterPill("બધા વર્ષ", selectedYear == -1, { selectedYear = -1 })
                years.forEach { y ->
                    FilterPill("$y", selectedYear == y, { selectedYear = y })
                }
            }

            Spacer(Modifier.height(2.dp))
            Text(
                text = "ક્ષેત્ર (એક પસંદ કરો — નીચે તે વિગતના પ્રશ્નો જૂથમાં દેખાશે)",
                style = MaterialTheme.typography.labelSmall,
                color = ext.textMuted
            )
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PyqFieldOption.entries.forEach { field ->
                    FilterPill(
                        label = field.label,
                        selected = selectedField == field,
                        onClick = { selectedField = field },
                        modifier = Modifier.testTag("pyq_field_${field.name.lowercase()}")
                    )
                }
            }

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "ALL" to "બધા",
                    "UNATTEMPTED" to "બાકી",
                    "ATTEMPTED" to "પ્રયાસિત",
                    "CORRECT" to "સાચા",
                    "INCORRECT" to "ખોટા",
                    "BOOKMARKED" to "બુકમાર્ક",
                    "NEEDS_REVIEW" to "ચકાસણી",
                    "VERIFIED" to "✓ વેરિફાઇડ",
                    "UNVERIFIED" to "✕ અનવેરિફાઇડ",
                    "OTHERS" to "અન્ય"
                ).forEach { (key, label) ->
                    FilterPill(label, statusFilter == key, { statusFilter = key })
                }
            }

            if (selectionMode) {
                BulkSelectionBar(
                    count = selectedIds.size,
                    onClear = { selectedIds = emptySet() },
                    onDelete = { if (selectedIds.isNotEmpty()) showBulkDelete = true },
                    onMove = { if (selectedIds.isNotEmpty()) showBulkMove = true },
                    onEdit = { if (selectedIds.isNotEmpty()) showBulkEdit = true },
                    onBookmark = {
                        val targets = state.questions.filter { it.id in selectedIds && !it.isBookmarked }
                        targets.forEach { q -> onToggleBookmark(q.copy(isBookmarked = true)) }
                    },
                    onDuplicateIn = { onSetDuplicateOverrideForIds(selectedIds.toList(), PyqDuplicateOverride.FORCE_IN) },
                    onDuplicateOut = { onSetDuplicateOverrideForIds(selectedIds.toList(), PyqDuplicateOverride.FORCE_OUT) },
                    showDuplicateActions = true,
                    // Field mode: copy the selected questions' detail values (distinct, one per line).
                    onCopy = if (selectedField.isField) {
                        {
                            val values = state.questions.filter { it.id in selectedIds }
                                .map { q ->
                                    pyqFieldValue(
                                        q = q,
                                        field = selectedField,
                                        microNames = qMicroMap[q.id].orEmpty().mapNotNull { microNameMap[it]?.name },
                                        subjectName = subjectMap[q.subjectId]?.name ?: "સામાન્ય"
                                    ).trim()
                                }
                                .filter { it.isNotBlank() }
                                .distinct()
                            if (values.isEmpty()) {
                                fieldCopyMessage = "પસંદ કરેલા પ્રશ્નોમાં આ વિગત નથી"
                            } else {
                                clipboard.setText(AnnotatedString(values.joinToString("\n")))
                                fieldCopyMessage = "✓ ${values.size} વિગત કોપી થઈ"
                            }
                        }
                    } else null
                )
            }
            if (fieldCopyMessage.isNotBlank()) {
                Text(
                    fieldCopyMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.emerald
                )
            }

            // While the duplicate-only view is on, the list on screen is not the set the practice
            // route would rebuild from these filters, so the practice entry is hidden instead of
            // promising a run that would include the hidden questions.
            if (!showDuplicatesSeparately) {
                Button(
                    onClick = {
                        val mains = state.stageFilter == PyqStage.MAINS
                        onStartFilteredPractice(
                            syllabusIdForStage(selectedSubjectId, mains),
                            syllabusIdForStage(selectedMicrothemeId, mains),
                            selectedYear,
                            statusFilter
                        )
                    },
                    enabled = filtered.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().testTag("practice_filtered_pyqs_btn")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("ફિલ્ટર કરેલ ${filtered.size} PYQs ની પ્રેક્ટિસ કરો")
                }
            }

            }
        }
            if (!state.loaded) {
                // Cold start: the question bank is still loading. Don't claim there are no PYQs.
                item {
                    Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            androidx.compose.material3.CircularProgressIndicator()
                            Spacer(Modifier.height(12.dp))
                            Text("PYQ લોડ થઈ રહ્યા છે…")
                        }
                    }
                }
            } else if (filtered.isEmpty()) {
                item { EmptyStateCard(
                    icon = Icons.Default.Quiz,
                    title = if (showDuplicatesSeparately) "આ ફિલ્ટરમાં કોઈ ડુપ્લિકેટ PYQ નથી"
                            else "આ ફિલ્ટરમાં કોઈ PYQ નથી",
                    subtitle = if (showDuplicatesSeparately) "ડુપ્લિકેટ એ ટેકાયેલા પ્રશ્નોમાં નથી — ફિલ્ટર બદલો અથવા 🔁 ફક્ત ડુપ્લિકેટ બંધ કરો."
                              else "ફિલ્ટર બદલો, PDF ઇમ્પોર્ટ કરો અથવા નવો PYQ ઉમેરો.",
                    actionLabel = "+ નવો PYQ ઉમેરો",
                    onAction = { editingPyq = null; showPyqEditor = true }
                ) }
            } else if (selectedField.isField) {
                // Field mode: one card per distinct detail value. Tapping a value opens all
                // its questions; in select mode tapping it (or its checkbox) selects the
                // whole group at once — then એડિટ / કોપી apply to the entire selection.
                items(
                    fieldGroups,
                    key = { "fgrp_${selectedField.name}_${it.first.hashCode()}" },
                    contentType = { "pyq_field_group" }
                ) { (value, groupQs) ->
                    val groupKey = "${selectedField.name}|${value.hashCode()}"
                    val expanded = groupKey in expandedFieldGroups
                    val groupIds = remember(groupQs) { groupQs.map { it.id }.toSet() }
                    val selectedInGroup = groupIds.intersect(selectedIds).size
                    val allInGroup = groupIds.isNotEmpty() && selectedInGroup == groupIds.size
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DarkCard(
                            onClick = {
                                if (selectionMode) {
                                    selectedIds = if (allInGroup) selectedIds - groupIds else selectedIds + groupIds
                                    if (!allInGroup) expandedFieldGroups = expandedFieldGroups + groupKey
                                } else {
                                    expandedFieldGroups = if (expanded) expandedFieldGroups - groupKey else expandedFieldGroups + groupKey
                                }
                            },
                            accentBorder = if (selectionMode && selectedInGroup > 0) ext.cyan.copy(alpha = 0.7f) else null,
                            modifier = Modifier.testTag("pyq_field_group_${value.hashCode()}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (selectionMode) {
                                    Checkbox(
                                        checked = allInGroup,
                                        onCheckedChange = {
                                            selectedIds = if (allInGroup) selectedIds - groupIds else selectedIds + groupIds
                                            if (!allInGroup) expandedFieldGroups = expandedFieldGroups + groupKey
                                        }
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedField.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.cyan
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = value.ifBlank { "— (આ પ્રશ્નોમાં આ માહિતી નથી)" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (value.isBlank()) ext.textMuted else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 3
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "${groupQs.size} પ્રશ્નો" +
                                            if (selectionMode && selectedInGroup > 0) " • $selectedInGroup પસંદ" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.gold
                                    )
                                }
                                if (value.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(value))
                                            fieldCopyMessage = "✓ આ વિગત કોપી થઈ"
                                        },
                                        modifier = Modifier.testTag("pyq_field_copy_${value.hashCode()}")
                                    ) {
                                        Icon(
                                            Icons.Default.ContentCopy,
                                            contentDescription = "આ વિગત કોપી કરો",
                                            tint = ext.cyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Icon(
                                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = if (expanded) "બંધ કરો" else "ખોલો",
                                    tint = ext.textMuted
                                )
                            }
                        }
                        if (expanded) {
                            groupQs.forEach { q ->
                                val isSelectedRow = q.id in selectedIds
                                val subjName = subjectMap[q.subjectId]?.name ?: "સામાન્ય"
                                DarkCard(
                                    onClick = {
                                        if (selectionMode) {
                                            selectedIds = if (isSelectedRow) selectedIds - q.id else selectedIds + q.id
                                        } else {
                                            onOpenQuestionDetail(q.id)
                                        }
                                    },
                                    accentBorder = if (isSelectedRow) ext.cyan.copy(alpha = 0.7f) else null,
                                    modifier = Modifier.padding(start = 12.dp).testTag("pyq_field_item_${q.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (selectionMode) {
                                            Checkbox(
                                                checked = isSelectedRow,
                                                onCheckedChange = {
                                                    selectedIds = if (isSelectedRow) selectedIds - q.id else selectedIds + q.id
                                                }
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = q.questionText.trim(),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = "${q.examName.ifBlank { q.examCategory }} ${if (q.examYear > 0) q.examYear else "N/A"} • $subjName • પૃ. ${q.sourcePageNumber}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ext.gold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }, contentType = { "pyq_question" }) { q ->
                        val subjName = remember(q.subjectId, subjectMap) { subjectMap[q.subjectId]?.name ?: "સામાન્ય" }
                        val attempt = state.latestAttemptMap[q.id]
                        val isSelectedRow = q.id in selectedIds
                        val linkedMicroNames = remember(q.id, qMicroMap, microNameMap) {
                            qMicroMap[q.id].orEmpty()
                                .mapNotNull { mId -> microNameMap[mId]?.name }
                                .take(2)
                                .joinToString(", ")
                        }
                        val topicLabel = q.topicName.takeIf { it.isNotBlank() }
                        val metaExtras = remember(q.id, linkedMicroNames, topicLabel) {
                            listOfNotNull(topicLabel, linkedMicroNames.takeIf { it.isNotBlank() }).joinToString(" • ")
                        }
                        var showOptionsMenu by remember { mutableStateOf(false) }
                        val duplicateBadge = pyqDuplicateBadge(q, duplicateIds)
                        DarkCard(
                            onClick = {
                                if (selectionMode) {
                                    selectedIds = if (isSelectedRow) selectedIds - q.id else selectedIds + q.id
                                } else {
                                    onOpenQuestionDetail(q.id)
                                }
                            },
                            accentBorder = if (isSelectedRow) ext.cyan.copy(alpha = 0.7f) else null,
                            modifier = Modifier.testTag("pyq_item_${q.id}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (selectionMode) {
                                    Checkbox(
                                        checked = isSelectedRow,
                                        onCheckedChange = {
                                            selectedIds = if (isSelectedRow) selectedIds - q.id else selectedIds + q.id
                                        }
                                    )
                                }
                                Text(
                                    text = "${q.examName.ifBlank { q.examCategory }} ${if (q.examYear > 0) q.examYear else "N/A"} • $subjName • પૃ. ${q.sourcePageNumber}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.gold,
                                    modifier = Modifier.weight(1f)
                                )
                                if (!selectionMode) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (attempt != null) {
                                            Text(
                                                text = if (attempt.isCorrect) "સાચો ✓" else "ખોટો ✗",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (attempt.isCorrect) ext.emerald else ext.coral
                                            )
                                            Spacer(Modifier.width(4.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                val newStatus = if (q.verificationStatus == "VERIFIED") "NOT_VERIFIED" else "VERIFIED"
                                                onToggleVerify(q.copy(verificationStatus = newStatus, needsReview = newStatus != "VERIFIED"))
                                            },
                                            modifier = Modifier.size(28.dp).testTag("verify_toggle_${q.id}")
                                        ) {
                                            Icon(
                                                if (q.verificationStatus == "VERIFIED") Icons.Default.Verified else Icons.Default.GppMaybe,
                                                contentDescription = "વેરિફાઇડ/અનવેરિફાઇડ બદલો",
                                                tint = if (q.verificationStatus == "VERIFIED") ext.emerald else ext.textMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(onClick = { editingPyq = q; showPyqEditor = true }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Default.Edit, contentDescription = "સંપાદિત", tint = ext.lavenderAccent, modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(onClick = { movingPyq = q }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "ખસેડો", tint = ext.cyan, modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(onClick = { deletingPyq = q }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", tint = ext.coral, modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(onClick = { onToggleBookmark(q.copy(isBookmarked = !q.isBookmarked)) }, modifier = Modifier.size(28.dp)) {
                                            Icon(
                                                if (q.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                                contentDescription = "બુકમાર્ક",
                                                tint = if (q.isBookmarked) ext.gold else ext.textMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        // Per-question options: select it, and put it into / out of
                                        // the "🔁 ફક્ત ડુપ્લિકેટ" set.
                                        Box {
                                            IconButton(
                                                onClick = { showOptionsMenu = true },
                                                modifier = Modifier.size(24.dp).testTag("pyq_options_${q.id}")
                                            ) {
                                                Icon(
                                                    Icons.Default.MoreVert,
                                                    contentDescription = "વધુ વિકલ્પો",
                                                    tint = ext.textMuted,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = showOptionsMenu,
                                                onDismissRequest = { showOptionsMenu = false }
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("✓ સિલેક્ટ") },
                                                    onClick = {
                                                        showOptionsMenu = false
                                                        if (!selectionMode) selectionMode = true
                                                        selectedIds = if (isSelectedRow) selectedIds - q.id else selectedIds + q.id
                                                    }
                                                )
                                                if (q.duplicateOverride != PyqDuplicateOverride.FORCE_IN) {
                                                    DropdownMenuItem(
                                                        text = { Text("🔁 ડુપ્લિકેટમાં નાખો") },
                                                        onClick = {
                                                            showOptionsMenu = false
                                                            onSetDuplicateOverride(q, PyqDuplicateOverride.FORCE_IN)
                                                        }
                                                    )
                                                }
                                                if (q.duplicateOverride != PyqDuplicateOverride.FORCE_OUT) {
                                                    DropdownMenuItem(
                                                        text = { Text("✓ ડુપ્લિકેટમાંથી કાઢો") },
                                                        onClick = {
                                                            showOptionsMenu = false
                                                            onSetDuplicateOverride(q, PyqDuplicateOverride.FORCE_OUT)
                                                        }
                                                    )
                                                }
                                                if (q.duplicateOverride != PyqDuplicateOverride.AUTO) {
                                                    DropdownMenuItem(
                                                        text = { Text("↺ યથાવત (ઓટોમેટિક)") },
                                                        onClick = {
                                                            showOptionsMenu = false
                                                            onSetDuplicateOverride(q, PyqDuplicateOverride.AUTO)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            Text(
                                q.questionText.ifBlank { "[ફોટો પ્રશ્ન]" },
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            com.example.ui.components.VerificationBadge(q.verificationStatus)
                            if (duplicateBadge != null) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    duplicateBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (q.duplicateOverride == PyqDuplicateOverride.FORCE_OUT) ext.emerald else ext.pink
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            val qWrittenSource = remember(q.id, q.questionText, q.explanation) {
                                QuestionSourceExtractor.extractSource(q.questionText, q.explanation)
                            }
                            Text(
                                text = buildString {
                                    if (metaExtras.isNotBlank()) append("$metaExtras • ")
                                    if (qWrittenSource.isNotBlank()) append("સોર્સ: $qWrittenSource")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                    }
            }
        }
    }

    // --- Catalog management dialogs (same behaviour as the Catalog manager) ---
    if (catShowExamEditor) {
        ExamEditorDialog(initial = catEditingExam, onDismiss = { catShowExamEditor = false }, onSave = onSaveExam)
    }
    catDeletingExam?.let { ex ->
        ExamDeleteDialog(
            exam = ex,
            otherExams = state.exams.filter { it.id != ex.id },
            onDismiss = { catDeletingExam = null },
            onConfirmDelete = { moveTo -> onDeleteExam(ex, moveTo); catDeletingExam = null; selectedExamId = null }
        )
    }
    if (catShowSubjectEditor) {
        SubjectEditorDialog(
            initial = catEditingSubject,
            exams = state.exams,
            defaultExamId = selectedExamId,
            onDismiss = { catShowSubjectEditor = false },
            onSave = onSaveSubject
        )
    }
    catDeletingSubject?.let { sub ->
        SubjectDeleteDialog(
            subject = sub,
            otherSubjects = state.subjects.filter { it.id != sub.id },
            onDismiss = { catDeletingSubject = null },
            onConfirmDelete = { moveTo -> onDeleteSubject(sub, moveTo); catDeletingSubject = null; selectedSubjectId = -1L }
        )
    }
    if (catShowMicroEditor) {
        MicrothemeEditorDialog(
            initial = catEditingMicro,
            subjects = state.subjects,
            defaultSubjectId = selectedSubjectId.takeIf { it != -1L } ?: state.subjects.firstOrNull()?.id ?: 1L,
            onDismiss = { catShowMicroEditor = false },
            onSave = { sId, name, hist, notes, existing ->
                if (existing == null) {
                    onAddMicrotheme(sId, name, hist, notes)
                } else {
                    onUpdateMicrotheme(existing.copy(subjectId = sId, name = name, historicalQuestionCount = hist, notes = notes))
                }
            }
        )
    }
    catDeletingMicro?.let { mt ->
        MicrothemeDeleteDialog(
            microtheme = mt,
            // Only the same stage is a valid target: Prelims and Mains stay separate.
            otherMicrothemes = state.allMicrothemes.filter {
                it.id != mt.id && isMainsSyllabusId(it.subjectId) == isMainsSyllabusId(mt.subjectId)
            },
            subjects = state.allSubjects.filter { isMainsSyllabusId(it.id) == isMainsSyllabusId(mt.subjectId) },
            onDismiss = { catDeletingMicro = null },
            onConfirmDelete = { moveLinksTo -> onDeleteMicrotheme(mt, moveLinksTo); catDeletingMicro = null; selectedMicrothemeId = -1L }
        )
    }
    catMovingYear?.let { year ->
        YearMoveDialog(
            fromYear = year,
            questionCount = state.questions.questionsForStage(state.stageFilter).count { it.examYear == year },
            onDismiss = { catMovingYear = null },
            onConfirm = { target -> onMovePyqsExamYear(year, target); catMovingYear = null; selectedYear = -1 }
        )
    }
    catDeletingYear?.let { year ->
        ConfirmDeleteDialog(
            title = "$year નાં બધા PYQs ડિલીટ કરો?",
            message = "આ વર્ષના પ્રશ્નો કાયમ માટે દૂર થશે. આ ક્રિયા પાછી લઈ શકાશે નહીં.",
            onDismiss = { catDeletingYear = null },
            onConfirm = { onDeletePyqsByYear(year); catDeletingYear = null; selectedYear = -1 }
        )
    }
    if (showPyqEditor) {
        PyqEditorDialog(
            initial = editingPyq,
            exams = state.exams,
            subjects = state.subjects,
            microthemes = state.microthemes,
            initialLinkedMicroIds = editingPyq?.let { qMicroMap[it.id].orEmpty() }.orEmpty(),
            known = remember(state.questions) { com.example.ui.components.PyqEditorKnownOptions.from(state.questions) },
            defaultSubjectId = selectedSubjectId.takeIf { it != -1L }?.let {
                syllabusIdForStage(it, state.stageFilter == PyqStage.MAINS)
            },
            defaultExamId = selectedExamId,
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
            linkedMicroIds = qMicroMap[q.id].orEmpty(),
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

    if (showDeleteAllConfirm) {
        ConfirmDeleteDialog(
            title = "બધા PYQs ડિલીટ કરો?",
            message = "શું તમે એપમાંથી બધા ${state.questions.size} PYQ પ્રશ્નો અને તેની લિંક્સ કાયમી રીતે ડિલીટ કરવા માંગો છો?",
            onDismiss = { showDeleteAllConfirm = false },
            onConfirm = {
                onDeleteAllPyqs()
                showDeleteAllConfirm = false
            }
        )
    }

    // -------- multi-select bulk actions --------
    if (showBulkDelete) {
        ConfirmDeleteDialog(
            title = "${selectedIds.size} પ્રશ્ન ડિલીટ?",
            message = "પસંદ કરેલા બધા ${selectedIds.size} PYQ અને તેમની લિંક્સ કાયમી રીતે ડિલીટ થશે.",
            onDismiss = { showBulkDelete = false },
            onConfirm = {
                onDeletePyqsByIds(selectedIds.toList())
                selectedIds = emptySet()
                selectionMode = false
                showBulkDelete = false
            }
        )
    }
    if (showBulkMove) {
        BulkPyqMoveDialog(
            exams = state.exams,
            subjects = state.subjects,
            count = selectedIds.size,
            onDismiss = { showBulkMove = false },
            onConfirm = { exId, subId ->
                state.questions.filter { it.id in selectedIds }.forEach { q ->
                    onMovePyq(q.id, exId, subId, null)
                }
            }
        )
    }
    if (showBulkEdit) {
        BulkPyqEditDialog(
            count = selectedIds.size,
            exams = state.exams,
            subjects = state.subjects,
            microthemes = state.microthemes,
            onDismiss = { showBulkEdit = false },
            onConfirm = { patch ->
                // Same patch engine as the Master Catalog Manager: every selected question
                // gets exactly the fields the user changed, links included.
                state.questions.filter { it.id in selectedIds }.forEach { q ->
                    val desiredMicros = BulkPyqEditLogic.microthemeIds(qMicroMap[q.id].orEmpty(), patch)
                    onSaveFullPyq(BulkPyqEditLogic.apply(q, patch), desiredMicros)
                }
            }
        )
    }

    if (showRepairDialog) {
        val detectedRepeated = remember(state.questions) {
            com.example.data.pyqimport.PyqOptionAndNoiseSanitizer.detectDbWatermarkLines(state.questions)
        }
        val previewStats = remember(state.questions, detectedRepeated) {
            var splits = 0
            var noises = 0
            for (q in state.questions) {
                val (_, res) = com.example.data.pyqimport.PyqOptionAndNoiseSanitizer.repairEntity(q, detectedRepeated)
                if (res.optionsSplit) splits++
                if (res.watermarkCleaned) noises++
            }
            splits to noises
        }
        AlertDialog(
            onDismissRequest = { showRepairDialog = false },
            title = { Text("4-ઓપ્શન & વોટરમાર્ક સાફ કરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "કુલ ${state.questions.size} પ્રશ્નો સ્કેન કરાશે:\n• ${previewStats.first} પ્રશ્નોમાં ભેગા થયેલા ઓપ્શન (2 → 4) અલગ કરી શકાય છે\n• ${previewStats.second} પ્રશ્નોમાં વોટરમાર્ક / પેજ નંબર સાફ કરી શકાય છે",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (detectedRepeated.isNotEmpty()) {
                        Text(
                            "ઓટો-ડિટેક્ટેડ લાઇનો: ${detectedRepeated.take(4).joinToString(" • ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.cyan
                        )
                    }
                    OutlinedTextField(
                        value = customNoiseInput,
                        onValueChange = { customNoiseInput = it },
                        label = { Text("વધારાનું વોટરમાર્ક / લખાણ હટાવો (વૈકલ્પિક)") },
                        placeholder = { Text("દર લાઇને એક શબ્દ/વાક્ય...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "નોંધ: પ્રશ્ન ID, સાચો જવાબ, ઇતિહાસ, બુકમાર્ક અને લિંક્સ સુરક્ષિત રહેશે.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val phrases = customNoiseInput.lines().map { it.trim() }.filter { it.length >= 3 }
                    onRepairPyqs(phrases)
                    customNoiseInput = ""
                    showRepairDialog = false
                }) {
                    Text("હવે રિપેર કરો")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRepairDialog = false }) { Text("રદ કરો") }
            }
        )
    }
}

@Composable
fun PyqDetailScreen(
    questionId: Long,
    state: PyqModuleUiState,
    onBack: () -> Unit,
    onOpenQuestion: (Long) -> Unit,
    onUpdateQuestion: (PyqQuestionEntity) -> Unit,
    onLinkMicrotheme: (Long, Long) -> Unit,
    onUnlinkMicrotheme: (Long, Long) -> Unit,
    onMoveToMicrotheme: (Long, Long?, Long) -> Unit = { _, _, _ -> },
    onCreatePyqLink: (Long, Long, String, String) -> Unit,
    onSaveFullPyq: (PyqQuestionEntity, List<Long>) -> Unit = { q, _ -> onUpdateQuestion(q) },
    onMovePyq: (Long, Long?, Long?, Pair<Long?, Long>?) -> Unit = { _, _, _, _ -> },
    onDeletePyq: (PyqQuestionEntity) -> Unit = {}
) {
    val ext = LocalUpscColors.current
    val question = state.questions.find { it.id == questionId }
    val subject = state.allSubjects.find { it.id == question?.subjectId }
    val linkedMicroIds = state.questionMicrothemeLinks.filter { it.questionId == questionId }.map { it.microthemeId }.toSet()
    val linkedMicros = state.allMicrothemes.filter { it.id in linkedMicroIds }
    val relatedLinks = state.pyqLinks.filter { it.sourceQuestionId == questionId || it.targetQuestionId == questionId }

    var notes by remember(question?.personalNotes) { mutableStateOf(question?.personalNotes.orEmpty()) }
    var showMicroPicker by remember { mutableStateOf(false) }
    var showMoveMicroDialog by remember { mutableStateOf(false) }
    var showPyqLinkDialog by remember { mutableStateOf(false) }
    var showEditQuestionDialog by remember { mutableStateOf(false) }
    var showFullMoveDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showOriginalLanguage by remember { mutableStateOf(false) }
    var zoomImagePath by remember { mutableStateOf<String?>(null) }

    val imagePaths = remember(question?.imagePathsJson) {
        runCatching {
            val arr = JSONArray(question?.imagePathsJson ?: "[]")
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { p -> p.isNotBlank() } }
        }.getOrDefault(emptyList())
    }
    val editHistory = remember(question?.editHistoryJson) {
        runCatching {
            val arr = JSONArray(question?.editHistoryJson ?: "[]")
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { h -> h.isNotBlank() } }
        }.getOrDefault(emptyList())
    }
    val richMedia = remember(question?.id, question?.richMediaJson) {
        PyqRichMediaCodec.parse(question?.richMediaJson)
    }
    val extraOptions = remember(question?.extraOptionsJson) {
        runCatching {
            val arr = JSONArray(question?.extraOptionsJson ?: "[]")
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx)
                if (obj != null) {
                    val lbl = obj.optString("label").trim().uppercase()
                    val txt = obj.optString("text").trim()
                    if (lbl.isNotBlank() && txt.isNotBlank()) lbl to txt else null
                } else {
                    val raw = arr.optString(idx).trim()
                    if (raw.isNotBlank()) "E" to raw.removePrefix("E.").trim() else null
                }
            }
        }.getOrDefault(emptyList())
    }
    val extraStatements = remember(question?.questionText, question?.statementsJson) {
        if (question == null) emptyList()
        else parseExtraStatementsToDisplay(question.questionText, question.statementsJson)
    }
    val allQuestionOptions = remember(question, extraOptions, richMedia) {
        if (question == null) emptyList()
        else buildList {
            if (question.optionA.isNotBlank() || richMedia.optionSlot("A").hasImage) add("A" to question.optionA)
            if (question.optionB.isNotBlank() || richMedia.optionSlot("B").hasImage) add("B" to question.optionB)
            if (question.optionC.isNotBlank() || richMedia.optionSlot("C").hasImage) add("C" to question.optionC)
            if (question.optionD.isNotBlank() || richMedia.optionSlot("D").hasImage) add("D" to question.optionD)
            val optEFromExtra = extraOptions.find { it.first.equals("E", true) }?.second.orEmpty()
            if (optEFromExtra.isNotBlank() || richMedia.optionSlot("E").hasImage) {
                add("E" to optEFromExtra)
            }
            extraOptions.filterNot { it.first.equals("E", true) }.forEach { add(it) }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "PYQ વિગત",
                subtitle = "${question?.examName ?: "UPSC"} ${if ((question?.examYear ?: 0) > 0) question?.examYear else ""} • ${subject?.name ?: ""}",
                onBack = onBack,
                actions = {
                    if (question != null) {
                        IconButton(
                            onClick = { showEditQuestionDialog = true },
                            modifier = Modifier.testTag("edit_verify_pyq_btn")
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "સંપાદિત / ચકાસો",
                                tint = ext.cyan
                            )
                        }
                        IconButton(onClick = { showFullMoveDialog = true }) {
                            Icon(
                                Icons.AutoMirrored.Filled.DriveFileMove,
                                contentDescription = "પરીક્ષા/વિષય ખસેડો",
                                tint = ext.lavenderAccent
                            )
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "PYQ ડિલીટ કરો",
                                tint = ext.coral
                            )
                        }
                        IconButton(onClick = { onUpdateQuestion(question.copy(isBookmarked = !question.isBookmarked)) }) {
                            Icon(
                                if (question.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = "બુકમાર્ક",
                                tint = if (question.isBookmarked) ext.gold else ext.textMuted
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (question == null) return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                DarkCard(elevated = true) {
                    // The generic PDF/source label is removed from the card. A source is
                    // shown only for questions that actually mention one (NCERT/BOOK/
                    // other) in their text or explanation — preferring the stored
                    // source field, falling back to on-the-fly extraction.
                    val writtenSource = question.sourceBook.ifBlank {
                        QuestionSourceExtractor.extractSource(
                            question.questionText,
                            question.explanation
                        )
                    }
                    Text(
                        "• ${question.examCategory} • ${question.originalLanguage}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.cyan
                    )
                    if (writtenSource.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "સોર્સ: $writtenSource",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.cyan
                        )
                    }
                    if (question.solutionMethod.isNotBlank()) {
                        Text(
                            "સોધવાની રીત: ${question.solutionMethod}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.gold
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.example.ui.components.VerificationBadge(question.verificationStatus)
                        Text(
                            if (question.verificationStatus == "VERIFIED") "બદલવા અહીં દબાવો (→ અનવેરિફાઇડ)"
                            else "બદલવા અહીં દબાવો (→ વેરિફાઇડ)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted,
                            modifier = Modifier.clickable {
                                val newStatus = if (question.verificationStatus == "VERIFIED") "NOT_VERIFIED" else "VERIFIED"
                                onUpdateQuestion(
                                    question.copy(
                                        verificationStatus = newStatus,
                                        needsReview = newStatus != "VERIFIED"
                                    )
                                )
                            }
                        )
                    }
                    if (question.paper.isNotBlank() || question.topicName.isNotBlank()) {
                        Text(
                            listOf(question.paper, question.topicName).filter { it.isNotBlank() }.joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                    // પ્રશ્નનું સ્વરૂપ: સ્થિર / મિક્સ — ઓટો-ચકાસણી ખોટી લાગે તો અહીંથી જાતે બદલો.
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "પ્રશ્નનું સ્વરૂપ (સ્થિર / મિક્સ):",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = ext.textMuted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            com.example.ui.screens.PyqNature.STATIC,
                            com.example.ui.screens.PyqNature.MIX,
                            com.example.ui.screens.PyqNature.UNKNOWN
                        ).forEach { nature ->
                            FilterPill(
                                label = com.example.ui.screens.PyqNature.label(nature),
                                selected = question.questionNature == nature,
                                onClick = { onUpdateQuestion(question.copy(questionNature = nature)) }
                            )
                        }
                    }
                    if (question.originalText.isNotBlank() && question.originalText != question.questionText) {
                        Spacer(Modifier.height(6.dp))
                        FilterPill(
                            label = if (showOriginalLanguage) "મૂળ લખાણ બતાવેલ છે (અન્ય જુઓ)" else "મૂળ સ્રોત લખાણ જુઓ (${question.originalLanguage})",
                            selected = showOriginalLanguage,
                            onClick = { showOriginalLanguage = !showOriginalLanguage }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    val hideQText = richMedia.questionMedia.hasImage && richMedia.questionMedia.replaceText
                    if (!hideQText) {
                        val displayQText = if (showOriginalLanguage && question.originalText.isNotBlank()) question.originalText else question.questionText
                        if (displayQText.isNotBlank()) {
                            com.example.ui.components.TtsReadableText(
                                contentKey = "pyq_${question.id}",
                                text = displayQText,
                                tts = com.example.ui.components.rememberGlobalTts(),
                                style = MaterialTheme.typography.titleMedium
                            )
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
                        Spacer(Modifier.height(8.dp))
                        ScaledMediaSlotImage(
                            slot = richMedia.questionMedia,
                            contentDescription = "પ્રશ્ન ફોટો",
                            onImageClick = { zoomImagePath = it }
                        )
                    }
                    if (imagePaths.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            imagePaths.forEach { path ->
                                val model: Any = resolvePyqImageModel(path)
                                AsyncImage(
                                    model = model,
                                    contentDescription = "પ્રશ્ન છબી (ઝૂમ કરો)",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(110.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, ext.cardBorder, RoundedCornerShape(12.dp))
                                        .clickable { zoomImagePath = path }
                                )
                            }
                        }
                    }
                    // Global read-aloud for the whole question (q + options +
                    // answer + explanation) — Module 6 speaker on reading content.
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "સાંભળો",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                        com.example.ui.components.SpeakerButton(
                            contentKey = "pyq_${question.id}",
                            text = remember(question, allQuestionOptions, showOriginalLanguage) {
                                buildString {
                                    val qText = if (showOriginalLanguage &&
                                        question.originalText.isNotBlank()
                                    ) question.originalText else question.questionText
                                    append(qText)
                                    allQuestionOptions.forEach { (key, opt) ->
                                        append("\n")
                                        append(key)
                                        append(". ")
                                        append(opt)
                                    }
                                    if (question.correctOption.isNotBlank()) {
                                        append("\nસાચો જવાબ: ")
                                        append(question.correctOption)
                                    }
                                    if (question.explanation.isNotBlank()) {
                                        append("\n")
                                        append(question.explanation)
                                    }
                                }
                            },
                            tts = com.example.ui.components.rememberGlobalTts()
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Spacer(Modifier.height(10.dp))
                    allQuestionOptions.forEach { (key, opt) ->
                        val isAns = isCorrectPyqOption(question.correctOption, key)
                        val optSlot = richMedia.optionSlot(key)
                        val hideOptText = optSlot.hasImage && optSlot.replaceText
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isAns) ext.emerald.copy(alpha = 0.2f) else ext.cardSurface,
                            border = BorderStroke(1.dp, if (isAns) ext.emerald else ext.cardBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                com.example.ui.components.TtsReadableText(
                                    contentKey = "pyq_opt_${question.id}_$key",
                                    text = if (!hideOptText && opt.isNotBlank()) "($key) $opt" else "($key)",
                                    tts = com.example.ui.components.rememberGlobalTts(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isAns) FontWeight.Bold else FontWeight.Normal
                                )
                                if (optSlot.hasImage) {
                                    ScaledMediaSlotImage(
                                        slot = optSlot,
                                        contentDescription = "વિકલ્પ $key ફોટો",
                                        onImageClick = { zoomImagePath = it }
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (question.correctOption.isNotBlank()) {
                        Text("સત્તાવાર જવાબ: ${formatPyqCorrectAnswerDisplay(question.correctOption)}", style = MaterialTheme.typography.titleSmall, color = ext.emerald)
                    } else if (isDeletedPyqQuestion(question.correctOption, question.explanation)) {
                        Text("પ્રશ્ન વિલોપિત (UPSC દ્વારા રદ — Question Deleted)", style = MaterialTheme.typography.labelMedium, color = ext.gold)
                    } else {
                        Text("સત્તાવાર જવાબ ઉપલબ્ધ નથી (Not Verified)", style = MaterialTheme.typography.labelMedium, color = ext.gold)
                    }
                    val expSlot = richMedia.explanationMedia
                    val hideExpText = expSlot.hasImage && expSlot.replaceText
                    if ((!hideExpText && question.explanation.isNotBlank()) || expSlot.hasImage) {
                        Spacer(Modifier.height(8.dp))
                        Text("સ્પષ્ટીકરણ:", style = MaterialTheme.typography.labelLarge, color = ext.gold)
                        if (!hideExpText && question.explanation.isNotBlank()) {
                            com.example.ui.components.TtsReadableText(
                                contentKey = "pyq_${question.id}",
                                text = question.explanation,
                                tts = com.example.ui.components.rememberGlobalTts(),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (expSlot.hasImage) {
                            Spacer(Modifier.height(6.dp))
                            ScaledMediaSlotImage(
                                slot = expSlot,
                                contentDescription = "સમજૂતી ફોટો",
                                onImageClick = { zoomImagePath = it }
                            )
                        }
                    }
                    if (question.additionalNotes.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("વધારાની નોંધ:", style = MaterialTheme.typography.labelLarge, color = ext.cyan)
                        Text(question.additionalNotes, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            item {
                DarkCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("લિંક્ડ માઇક્રોથીમ્સ (${linkedMicros.size})", style = MaterialTheme.typography.titleSmall)
                        Row {
                            TextButton(onClick = { showMoveMicroDialog = true }, modifier = Modifier.testTag("move_pyq_microtheme_btn")) {
                                Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ખસેડો")
                            }
                            TextButton(onClick = { showMicroPicker = true }) { Text("+ જોડો") }
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        linkedMicros.forEach { m ->
                            FilterPill("${m.name} ✕", true, { onUnlinkMicrotheme(question.id, m.id) })
                        }
                    }
                }
            }

            item {
                DarkCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("લિંક્ડ PYQs (${relatedLinks.size})", style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { showPyqLinkDialog = true }) { Text("+ PYQ જોડો") }
                    }
                    if (relatedLinks.isEmpty()) {
                        Text("હજુ કોઈ PYQ જોડાયેલ નથી.", style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
                    } else {
                        relatedLinks.forEach { link ->
                            val otherId = if (link.sourceQuestionId == questionId) link.targetQuestionId else link.sourceQuestionId
                            val otherQ = state.questions.find { it.id == otherId }
                            if (otherQ != null) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = ext.cardElevated,
                                    onClick = { onOpenQuestion(otherQ.id) }
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("${link.relationshipType} • ${otherQ.examName.ifBlank { otherQ.examCategory }} ${otherQ.examYear}", style = MaterialTheme.typography.labelSmall, color = ext.cyan, modifier = Modifier.weight(1f))
                                            com.example.ui.components.VerificationBadge(otherQ.verificationStatus)
                                        }
                                        Text(otherQ.questionText, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        if (link.note.isNotBlank()) {
                                            Text("નોંધ: ${link.note}", style = MaterialTheme.typography.labelSmall, color = ext.gold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (editHistory.isNotEmpty()) {
                item {
                    DarkCard {
                        Text("સંપાદન ઇતિહાસ (${editHistory.size})", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        editHistory.takeLast(5).forEach { entry ->
                            Text("• $entry", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        }
                    }
                }
            }

            item {
                DarkCard {
                    Text("વ્યક્તિગત નોંધ / ગુજરાતી સમજૂતી", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        placeholder = { Text("અહીં વ્યક્તિગત નોંધ કે ગુજરાતી સમજૂતી ઉમેરો...") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { onUpdateQuestion(question.copy(personalNotes = notes)) }) {
                        Text("નોંધ સાચવો")
                    }
                }
            }
        }
    }

    zoomImagePath?.let { img ->
        ImageEditorAndPreviewDialog(imagePath = img, onDismiss = { zoomImagePath = null })
    }

    if (showMoveMicroDialog && question != null) {
        var fromMicroId by remember { mutableStateOf(linkedMicroIds.firstOrNull()) }
        AlertDialog(
            onDismissRequest = { showMoveMicroDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("પ્રશ્ન અન્ય માઇક્રોથીમમાં ખસેડો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("પ્રશ્ન ID, નોંધ, લિંક્સ અને પ્રેક્ટિસ ઇતિહાસ સુરક્ષિત રહેશે.", style = MaterialTheme.typography.labelSmall, color = ext.emerald)
                    if (linkedMicros.isNotEmpty()) {
                        Text("કઈ માઇક્રોથીમમાંથી ખસેડવું:", style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterPill("બધી જાળવી રાખો (Copy)", fromMicroId == null, { fromMicroId = null })
                            linkedMicros.forEach { m ->
                                FilterPill(m.name.take(24), fromMicroId == m.id, { fromMicroId = m.id })
                            }
                        }
                    }
                    Text("નવી માઇક્રોથીમ પસંદ કરો:", style = MaterialTheme.typography.labelMedium)
                    LazyColumn(modifier = Modifier.height(240.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(state.microthemes, key = { it.id }) { m ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = ext.cardSurface,
                                onClick = {
                                    onMoveToMicrotheme(question.id, fromMicroId, m.id)
                                    showMoveMicroDialog = false
                                }
                            ) {
                                Text(m.name, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMoveMicroDialog = false }) { Text("બંધ કરો") } }
        )
    }

    if (showMicroPicker) {
        AlertDialog(
            onDismissRequest = { showMicroPicker = false },
            containerColor = ext.cardElevated,
            title = { Text("માઇક્રોથીમ લિંક કરો") },
            text = {
                LazyColumn(modifier = Modifier.height(300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val candidates = state.microthemes.filter { it.id !in linkedMicroIds }
                    items(candidates, key = { it.id }) { m ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = ext.cardSurface,
                            onClick = {
                                onLinkMicrotheme(questionId, m.id)
                                showMicroPicker = false
                            }
                        ) {
                            Text(m.name, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMicroPicker = false }) { Text("બંધ કરો") } }
        )
    }

    if (showPyqLinkDialog) {
        var targetId by remember { mutableStateOf<Long?>(null) }
        var relType by remember { mutableStateOf("Concept Repeat") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPyqLinkDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("અન્ય PYQ સાથે લિંક કરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Concept Repeat", "Same Theme", "Static + Current", "Follow-up").forEach { t ->
                            FilterPill(t, relType == t, { relType = t })
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("જોડાણ નોંધ") })
                    LazyColumn(modifier = Modifier.height(200.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(state.questions.filter { it.id != questionId }, key = { it.id }) { cand ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = if (targetId == cand.id) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else ext.cardSurface,
                                border = BorderStroke(1.dp, if (targetId == cand.id) MaterialTheme.colorScheme.primary else ext.cardBorder),
                                onClick = { targetId = cand.id }
                            ) {
                                Text("(${cand.examYear}) ${cand.questionText.take(90)}", modifier = Modifier.padding(8.dp), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = targetId != null,
                    onClick = {
                        targetId?.let { onCreatePyqLink(questionId, it, relType, note) }
                        showPyqLinkDialog = false
                    }
                ) { Text("લિંક સાચવો") }
            },
            dismissButton = { TextButton(onClick = { showPyqLinkDialog = false }) { Text("રદ કરો") } }
        )
    }

    if (showEditQuestionDialog && question != null) {
        PyqEditorDialog(
            initial = question,
            exams = state.exams,
            subjects = state.subjects,
            microthemes = state.microthemes,
            initialLinkedMicroIds = linkedMicroIds.toList(),
            known = remember(state.questions) { com.example.ui.components.PyqEditorKnownOptions.from(state.questions) },
            onDismiss = { showEditQuestionDialog = false },
            onSave = onSaveFullPyq
        )
    }

    if (showFullMoveDialog && question != null) {
        PyqMoveDialog(
            question = question,
            exams = state.exams,
            subjects = state.subjects,
            microthemes = state.microthemes,
            linkedMicroIds = linkedMicroIds.toList(),
            onDismiss = { showFullMoveDialog = false },
            onConfirmMove = { exId, subId, pair -> onMovePyq(question.id, exId, subId, pair) }
        )
    }

    if (showDeleteConfirm && question != null) {
        ConfirmDeleteDialog(
            title = "PYQ પ્રશ્ન ડિલીટ કરો?",
            message = "શું તમે આ PYQ પ્રશ્ન અને તેની તમામ લિંક્સ કાયમી રીતે ડિલીટ કરવા માંગો છો?",
            onDismiss = { showDeleteConfirm = false },
            onConfirm = {
                onDeletePyq(question)
                onBack()
            }
        )
    }
}
