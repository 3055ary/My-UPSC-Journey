package com.example.ui.screens

import android.content.res.Configuration
import com.example.ui.launchSafe
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.OmrSheetEntity
import com.example.data.omr.OmrCodecAndScorer
import com.example.data.omr.OmrPdfAttachment
import com.example.data.omr.OmrPdfPractice
import com.example.data.omr.PdfInkStroke
import com.example.ui.components.DarkCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.GradientHeroCard
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.PyqModuleUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OmrSheetScreen(
    state: PyqModuleUiState,
    initialSheetId: Long = -1L,
    onBack: () -> Unit,
    onSaveOmrSheet: (
        sheet: OmrSheetEntity,
        logStudyTime: Boolean,
        statusNotice: String?,
        onSaved: (Long) -> Unit
    ) -> Unit,
    onDeleteOmrSheet: (OmrSheetEntity) -> Unit,
    onSelectStage: (String) -> Unit = {}
) {
    val ext = LocalUpscColors.current
    val scope = rememberCoroutineScope()
    // Landscape split layout (PDF left, bubbles right) — like the reference
    // screenshot — is used for PDF practice when the device is rotated.
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    // rememberSaveable: rotation/recreation must never dump the user from a
    // live exam back to SETUP (practice "ending" on rotate).
    var phase by rememberSaveable { mutableStateOf("SETUP") } // SETUP, FILLING, REVIEW
    var activeSheet by remember { mutableStateOf<OmrSheetEntity?>(null) }
    // Saveable open-sheet id: after recreation the sheet is reloaded from
    // the DB by the restore effect below (responses/ink were autosaved).
    var activeSheetId by rememberSaveable { mutableLongStateOf(-1L) }

    // Setup configuration states
    var titleInput by remember { mutableStateOf("UPSC Prelims OMR") }
    var selectedSubjectId by remember { mutableStateOf<Long?>(null) }
    // Switching stages drops the old subject selection (subjects are stage-scoped).
    LaunchedEffect(state.stageFilter) {
        if (selectedSubjectId != null && selectedSubjectId !in state.subjects.map { it.id }) selectedSubjectId = null
    }
    var questionCountText by remember { mutableStateOf("100") }
    var startQNoText by remember { mutableStateOf("1") }
    var includeOptionE by remember { mutableStateOf(false) }
    var treatEAsUnattempted by remember { mutableStateOf(true) }
    var timerEnabled by remember { mutableStateOf(true) }
    var durationMinutesText by remember { mutableStateOf("120") }
    var marksCorrectText by remember { mutableStateOf("2.0") }
    var negativeWrongText by remember { mutableStateOf("0.67") }
    var lockSelectionMode by remember { mutableStateOf(false) }

    // Live session states
    val responses = remember { mutableStateMapOf<Int, String>() }
    val answerKey = remember { mutableStateMapOf<Int, String>() }
    var flaggedQuestions by remember { mutableStateOf(setOf<Int>()) }
    // છોડેલ (dropped/skipped) questions — separate from bookmarks (flags).
    var droppedQuestions by remember { mutableStateOf(setOf<Int>()) }
    var showClearAllConfirm by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    var isTimerPaused by remember { mutableStateOf(false) }
    var showTimeUpDialog by remember { mutableStateOf(false) }
    var timeUpAlertShown by remember { mutableStateOf(false) }

    // Filling / Review filters
    var fillingFilter by remember { mutableStateOf("ALL") } // ALL, UNFILLED, FLAGGED
    var reviewFilter by remember { mutableStateOf("ALL") } // ALL, WRONG, CORRECT, BLANK, FLAGGED
    var editKeyMode by remember { mutableStateOf(false) }
    var showBulkKeyDialog by remember { mutableStateOf(false) }
    val fillingListState = rememberLazyListState()

    // PDF practice states: a question-paper PDF attached to the sheet, drawn
    // over with pen/highlighter while bubbling (and editable again in review).
    val pdfContext = LocalContext.current
    var pendingPdf by remember { mutableStateOf<OmrPdfAttachment?>(null) }
    var pdfCopyBusy by remember { mutableStateOf(false) }
    val pdfStrokes = remember { mutableStateListOf<PdfInkStroke>() }
    var pdfPage by rememberSaveable { mutableIntStateOf(0) }
    // Incremented by the landscape header's "⛶ ફુલસ્ક્રીન" label to ask the
    // PDF practice view to open its full-screen reader.
    var pdfFullscreenRequest by remember { mutableIntStateOf(0) }
    // Reference exam layout (top-bar tools): the dark-green top bar owns the
    // active tool plus one-shot undo/redo signals into the PDF view; the
    // right panel can be hidden for a full-width page.
    var pdfTool by remember { mutableStateOf("none") }
    var pdfUndoRequest by remember { mutableIntStateOf(0) }
    var pdfRedoRequest by remember { mutableIntStateOf(0) }
    var pdfCanRedo by remember { mutableStateOf(false) }
    var examPanelVisible by rememberSaveable { mutableStateOf(true) }
    var showExamOverflow by remember { mutableStateOf(false) }
    // Resizable practice split (drag the divider between page and panel):
    // landscape = panel share of width (default 20%, so 80% PDF+pen),
    // portrait = panel share of height. Saveable — survives rotation.
    var examLandscapePanelFraction by rememberSaveable { mutableStateOf(0.20f) }
    var examPortraitPanelFraction by rememberSaveable { mutableStateOf(0.42f) }
    var examLandscapeWidthPx by remember { mutableIntStateOf(0) }
    var examPortraitHeightPx by remember { mutableIntStateOf(0) }
    // Universal PDF exam state: reader zoom + printed question# → page map
    // (auto-detected at attach time, editable during practice), restored
    // from the sheet and written back by every save via sheetWithPdf().
    var pdfZoomLevel by remember { mutableFloatStateOf(1f) }
    var pdfQuestionPageMap by remember { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    var manualPageMapText by remember { mutableStateOf("") }
    var showSubmitConfirm by remember { mutableStateOf(false) }
    var showPageMapDialog by remember { mutableStateOf(false) }
    var pageMapDraftText by remember { mutableStateOf("") }
    var pageMapDetectBusy by remember { mutableStateOf(false) }
    var pageMapStatusText by remember { mutableStateOf("") }
    var pdfStrokeVersion by remember { mutableIntStateOf(0) }
    var pdfAutosaveArmed by remember { mutableStateOf(false) }
    var fillingView by rememberSaveable { mutableStateOf("BUBBLES") } // BUBBLES | PDF
    var reviewView by remember { mutableStateOf("LIST") } // LIST | PDF
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !pdfCopyBusy) {
            pdfCopyBusy = true
            scope.launch {
                val att = OmrPdfPractice.copyPdfFromUri(pdfContext, uri)
                pdfCopyBusy = false
                if (att != null) {
                    val previous = pendingPdf
                    pendingPdf = att
                    manualPageMapText = ""
                    // Reliable text-layer detection pre-fills the setup fields;
                    // the student can still edit them before creating the sheet.
                    if (att.detectedQuestionCount > 0) {
                        startQNoText = att.detectedStartQuestionNumber.toString()
                        questionCountText = att.detectedQuestionCount.coerceIn(1, 250).toString()
                    }
                    if (previous != null && previous.filePath != att.filePath) {
                        withContext(Dispatchers.IO) { runCatching { File(previous.filePath).delete() } }
                    }
                    if (titleInput == "UPSC Prelims OMR") {
                        titleInput = att.displayName
                            .removeSuffix(".pdf")
                            .removeSuffix(".PDF")
                            .trim()
                            .ifBlank { "UPSC Prelims OMR" }
                    }
                }
            }
        }
    }

    fun loadSheetIntoSession(sheet: OmrSheetEntity, targetPhase: String) {
        activeSheet = sheet
        activeSheetId = sheet.id
        responses.clear()
        responses.putAll(OmrCodecAndScorer.decodeOptionMap(sheet.responsesJson))
        answerKey.clear()
        answerKey.putAll(OmrCodecAndScorer.decodeOptionMap(sheet.answerKeyJson))
        flaggedQuestions = OmrCodecAndScorer.decodeFlaggedSet(sheet.flaggedQuestionsJson)
        droppedQuestions = OmrCodecAndScorer.decodeFlaggedSet(sheet.droppedQuestionsJson)
        elapsedSeconds = sheet.elapsedSeconds
        isTimerPaused = false
        timeUpAlertShown = sheet.timerEnabled && sheet.elapsedSeconds >= sheet.durationMinutes * 60L
        showTimeUpDialog = false
        fillingFilter = "ALL"
        reviewFilter = "ALL"
        editKeyMode = answerKey.isEmpty()
        // Restore the attached PDF ink + last page; sheets with a PDF open
        // straight into the PDF practice view (bubbles stay one tap away).
        pdfStrokes.clear()
        pdfStrokes.addAll(OmrPdfPractice.decodeStrokes(sheet.pdfAnnotationsJson))
        pdfPage = sheet.pdfLastPage.coerceIn(0, (sheet.pdfPageCount - 1).coerceAtLeast(0))
        pdfZoomLevel = sheet.pdfZoomLevel.takeIf { it > 0f }?.coerceIn(1f, 4f) ?: 1f
        pdfQuestionPageMap = OmrPdfPractice.decodeQuestionPageMap(sheet.pdfQuestionPageMapJson)
        pdfTool = "none"
        examPanelVisible = true
        pdfCanRedo = false
        showSubmitConfirm = false
        showClearAllConfirm = false
        showPageMapDialog = false
        pdfStrokeVersion = 0
        pdfAutosaveArmed = false
        pendingPdf = null
        fillingView = if (sheet.pdfFilePath.isNotBlank()) "PDF" else "BUBBLES"
        reviewView = if (sheet.pdfFilePath.isNotBlank()) "PDF" else "LIST"
        phase = targetPhase
    }

    /** Merges the live PDF page + ink + zoom + question map into a sheet copy before any save. */
    fun sheetWithPdf(base: OmrSheetEntity): OmrSheetEntity = base.copy(
        pdfLastPage = pdfPage.coerceAtLeast(0),
        pdfAnnotationsJson = OmrPdfPractice.encodeStrokes(pdfStrokes.toList()),
        pdfQuestionPageMapJson = OmrPdfPractice.encodeQuestionPageMap(pdfQuestionPageMap),
        droppedQuestionsJson = OmrCodecAndScorer.encodeFlaggedSet(droppedQuestions),
        pdfZoomLevel = pdfZoomLevel.coerceIn(1f, 4f),
        pdfExamStartedAt = if (base.pdfExamStartedAt > 0L) base.pdfExamStartedAt else System.currentTimeMillis()
    )

    fun deletePdfFileIfUnreferenced(path: String, excludeSheetId: Long = -1L) {
        if (path.isBlank()) return
        val remaining = state.omrSheets.count { it.pdfFilePath == path && it.id != excludeSheetId }
        scope.launch {
            withContext(Dispatchers.IO) { OmrPdfPractice.deletePdfFileIfUnreferenced(path, remaining) }
        }
    }

    /**
     * Debounced quiet autosave of ink/page (and the live bubbles) after each
     * drawing change, so a closed app mid-practice keeps the annotations.
     * Guarded to saved sheets (id > 0) to avoid inserting a duplicate row
     * while the create-save is still in flight.
     */
    fun persistPdfAutosave() {
        val sheet = activeSheet ?: return
        if (sheet.id <= 0L || sheet.pdfFilePath.isBlank()) return
        val merged = OmrCodecAndScorer.applyEvaluation(
            sheet = sheetWithPdf(sheet.copy(elapsedSeconds = elapsedSeconds)),
            responses = responses.toMap(),
            answerKey = answerKey.toMap(),
            flagged = flaggedQuestions,
            markEvaluatedIfKeyPresent = false
        )
        onSaveOmrSheet(merged, false, null) { savedId ->
            activeSheet = activeSheet?.copy(id = savedId)
        }
    }

    LaunchedEffect(pdfStrokeVersion, pdfPage, pdfZoomLevel) {
        if (!pdfAutosaveArmed) return@LaunchedEffect
        delay(1200L)
        persistPdfAutosave()
    }

    /**
     * Debounced autosave of bubble answers/flags/drops during FILLING (the
     * ink autosave above only fires on stroke/page/zoom changes), so a
     * recreation resumes with answers intact instead of the last exit-save.
     */
    fun persistFillingAutosave() {
        val sheet = activeSheet ?: return
        if (sheet.id <= 0L) return
        val merged = OmrCodecAndScorer.applyEvaluation(
            sheet = sheetWithPdf(sheet.copy(elapsedSeconds = elapsedSeconds)),
            responses = responses.toMap(),
            answerKey = answerKey.toMap(),
            flagged = flaggedQuestions,
            markEvaluatedIfKeyPresent = false
        )
        activeSheet = merged
        onSaveOmrSheet(merged, false, null) { savedId ->
            activeSheet = activeSheet?.copy(id = savedId)
        }
    }

    LaunchedEffect(phase) {
        if (phase != "FILLING") return@LaunchedEffect
        snapshotFlow { Triple(responses.toMap(), flaggedQuestions, droppedQuestions) }
            .drop(1)
            .debounce(1200L)
            .collect { persistFillingAutosave() }
    }

    /**
     * Auto-analysis save: ticking correct answers (the answer key) in REVIEW
     * immediately re-scores and persists — no manual પરિણામ સેવ tap needed.
     * Also carries the PDF ink along, so annotations stay saved after the
     * test is complete however the user leaves the review screen.
     */
    fun persistReviewAutosave() {
        val sheet = activeSheet ?: return
        if (sheet.id <= 0L) return
        val evaluated = OmrCodecAndScorer.applyEvaluation(
            sheet = sheetWithPdf(sheet.copy(elapsedSeconds = elapsedSeconds)),
            responses = responses.toMap(),
            answerKey = answerKey.toMap(),
            flagged = flaggedQuestions,
            markEvaluatedIfKeyPresent = true
        )
        activeSheet = evaluated
        onSaveOmrSheet(evaluated, false, null) { savedId ->
            activeSheet = activeSheet?.copy(id = savedId)
        }
    }

    LaunchedEffect(phase) {
        if (phase != "REVIEW") return@LaunchedEffect
        snapshotFlow { answerKey.toMap() to responses.toMap() }
            .drop(1)
            .debounce(700L)
            .collect { persistReviewAutosave() }
    }

    fun replaceSheetPdf(att: OmrPdfAttachment) {
        val sheet = activeSheet ?: return
        val oldPath = sheet.pdfFilePath
        pdfStrokes.clear()
        pdfPage = 0
        pdfStrokeVersion = 0
        pdfAutosaveArmed = false
        pdfZoomLevel = 1f
        // Keep only detected mappings that belong to this sheet's range.
        val endNo = sheet.startQuestionNumber + sheet.questionCount - 1
        pdfQuestionPageMap = att.questionPageMap.filterKeys { it in sheet.startQuestionNumber..endNo }
        val updated = sheet.copy(
            pdfFilePath = att.filePath,
            pdfName = att.displayName,
            pdfPageCount = att.pageCount,
            pdfLastPage = 0,
            pdfAnnotationsJson = "[]",
            pdfQuestionPageMapJson = OmrPdfPractice.encodeQuestionPageMap(pdfQuestionPageMap),
            droppedQuestionsJson = OmrCodecAndScorer.encodeFlaggedSet(droppedQuestions),
            pdfZoomLevel = 1f
        )
        activeSheet = updated
        val evaluated = OmrCodecAndScorer.applyEvaluation(
            sheet = updated.copy(elapsedSeconds = elapsedSeconds),
            responses = responses.toMap(),
            answerKey = answerKey.toMap(),
            flagged = flaggedQuestions,
            markEvaluatedIfKeyPresent = false
        )
        val notice = if (att.detectedQuestionCount > 0) {
            "નવી PDF જોડાઈ • ${att.detectedQuestionCount} પ્રશ્નો ઓળખાયા"
        } else {
            "નવી PDF જોડાઈ"
        }
        onSaveOmrSheet(evaluated, false, notice) { savedId ->
            activeSheet = activeSheet?.copy(id = savedId)
        }
        if (oldPath.isNotBlank() && oldPath != att.filePath) deletePdfFileIfUnreferenced(oldPath, sheet.id)
    }

    fun removeSheetPdf() {
        val sheet = activeSheet ?: return
        val oldPath = sheet.pdfFilePath
        pdfStrokes.clear()
        pdfPage = 0
        pdfStrokeVersion = 0
        pdfAutosaveArmed = false
        pdfZoomLevel = 1f
        pdfQuestionPageMap = emptyMap()
        fillingView = "BUBBLES"
        reviewView = "LIST"
        val updated = sheet.copy(
            pdfFilePath = "",
            pdfName = "",
            pdfPageCount = 0,
            pdfLastPage = 0,
            pdfAnnotationsJson = "[]",
            pdfQuestionPageMapJson = "{}",
            droppedQuestionsJson = OmrCodecAndScorer.encodeFlaggedSet(droppedQuestions),
            pdfZoomLevel = 1f
        )
        activeSheet = updated
        val evaluated = OmrCodecAndScorer.applyEvaluation(
            sheet = updated.copy(elapsedSeconds = elapsedSeconds),
            responses = responses.toMap(),
            answerKey = answerKey.toMap(),
            flagged = flaggedQuestions,
            markEvaluatedIfKeyPresent = false
        )
        onSaveOmrSheet(evaluated, false, "PDF હટાવી દીધી") { savedId ->
            activeSheet = activeSheet?.copy(id = savedId)
        }
        deletePdfFileIfUnreferenced(oldPath, sheet.id)
    }

    fun onPdfStrokesChanged(newStrokes: List<PdfInkStroke>) {
        pdfStrokes.clear()
        pdfStrokes.addAll(newStrokes)
        pdfAutosaveArmed = true
        pdfStrokeVersion++
    }

    fun onPdfPageChanged(newPage: Int) {
        pdfPage = newPage
        pdfAutosaveArmed = true
    }

    fun onPdfZoomChanged(newZoom: Float) {
        val clamped = newZoom.coerceIn(1f, 4f)
        if (kotlin.math.abs(clamped - pdfZoomLevel) > 0.001f) {
            pdfZoomLevel = clamped
            pdfAutosaveArmed = true
        }
    }

    /** Saves an edited (detected or manual) question→page mapping on the sheet. */
    fun applyPdfQuestionPageMap(map: Map<Int, Int>) {
        val sheet = activeSheet ?: return
        pdfQuestionPageMap = map
        val updated = sheetWithPdf(sheet.copy(elapsedSeconds = elapsedSeconds))
        activeSheet = updated
        val evaluated = OmrCodecAndScorer.applyEvaluation(
            sheet = updated,
            responses = responses.toMap(),
            answerKey = answerKey.toMap(),
            flagged = flaggedQuestions,
            markEvaluatedIfKeyPresent = false
        )
        onSaveOmrSheet(evaluated, false, "પ્રશ્ન→પાનું મેપિંગ સેવ થયું") { savedId ->
            activeSheet = activeSheet?.copy(id = savedId)
        }
    }

    LaunchedEffect(initialSheetId, state.omrSheets) {
        if (initialSheetId > 0L && activeSheet == null) {
            val found = state.omrSheets.firstOrNull { it.id == initialSheetId }
            if (found != null) {
                val target = if (found.status == "IN_PROGRESS") "FILLING" else "REVIEW"
                loadSheetIntoSession(found, target)
            }
        }
    }

    // Keep the saveable sheet id in sync (the create-sheet flow assigns the
    // real id via callback after loadSheetIntoSession ran with a transient
    // sheet whose id was still 0).
    LaunchedEffect(activeSheet?.id) {
        val id = activeSheet?.id ?: 0L
        if (id > 0L) activeSheetId = id
    }

    // Recreation insurance: if the activity was recreated mid-exam (process
    // death, "don't keep activities"), reload the open sheet's autosaved
    // draft and resume in the same phase instead of dropping to SETUP.
    LaunchedEffect(activeSheetId, phase, state.omrSheets) {
        if (activeSheet == null && activeSheetId > 0L && phase != "SETUP") {
            val found = state.omrSheets.firstOrNull { it.id == activeSheetId }
            if (found != null) loadSheetIntoSession(found, phase)
        }
    }

    // Live timer loop during FILLING
    LaunchedEffect(phase, isTimerPaused, activeSheet?.id) {
        if (phase == "FILLING" && !isTimerPaused) {
            while (true) {
                delay(1000L)
                elapsedSeconds += 1L
                val sheet = activeSheet
                if (sheet != null && sheet.timerEnabled && !timeUpAlertShown) {
                    val totalSecs = sheet.durationMinutes.coerceAtLeast(1) * 60L
                    if (elapsedSeconds >= totalSecs) {
                        timeUpAlertShown = true
                        isTimerPaused = true
                        showTimeUpDialog = true
                    }
                }
            }
        }
    }

    fun persistDraftAndExit() {
        val sheet = activeSheet
        if (sheet != null && phase == "FILLING") {
            val updated = OmrCodecAndScorer.applyEvaluation(
                sheet = sheetWithPdf(sheet.copy(elapsedSeconds = elapsedSeconds)),
                responses = responses.toMap(),
                answerKey = answerKey.toMap(),
                flagged = flaggedQuestions,
                markEvaluatedIfKeyPresent = false
            )
            onSaveOmrSheet(updated, false, "OMR ડ્રાફ્ટ સાચવાયો") { savedId ->
                activeSheet = updated.copy(id = savedId)
            }
        }
        phase = "SETUP"
    }

    fun submitFillingToReview() {
        showSubmitConfirm = false
        val sheet = activeSheet ?: return
        val base = sheetWithPdf(
            sheet.copy(
                elapsedSeconds = elapsedSeconds,
                status = if (answerKey.isNotEmpty()) "EVALUATED" else "SUBMITTED",
                completedAt = System.currentTimeMillis()
            )
        )
        val evaluated = OmrCodecAndScorer.applyEvaluation(
            sheet = base,
            responses = responses.toMap(),
            answerKey = answerKey.toMap(),
            flagged = flaggedQuestions,
            markEvaluatedIfKeyPresent = true
        )
        activeSheet = evaluated
        onSaveOmrSheet(evaluated, true, "OMR શીટ સબમિટ થઈ!") { savedId ->
            activeSheet = evaluated.copy(id = savedId)
        }
        editKeyMode = answerKey.isEmpty()
        phase = "REVIEW"
    }

    BackHandler(enabled = phase != "SETUP") {
        if (phase == "FILLING") {
            persistDraftAndExit()
        } else {
            phase = "SETUP"
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            val topTitle = when (phase) {
                "FILLING" -> activeSheet?.title ?: "OMR પ્રેક્ટિસ"
                "REVIEW" -> "OMR પરિણામ & આન્સર કી"
                else -> "OMR શીટ પ્રેક્ટિસ"
            }
            val topSub = when (phase) {
                "FILLING" -> {
                    val baseSub = "${activeSheet?.questionCount ?: 0} પ્રશ્નો • ${if (activeSheet?.includeOptionE == true) "A–E" else "A–D"}"
                    val pdfLabel = activeSheet?.pdfName.orEmpty()
                    if (pdfLabel.isNotBlank()) "$baseSub • 📄 $pdfLabel" else baseSub
                }
                "REVIEW" -> activeSheet?.title
                else -> "${state.omrSheets.size} સાચવેલ OMR શીટ્સ"
            }
            // PDF exam gets the reference layout's dark-green header in both
            // orientations: ✕ • title + page/fullscreen • ‹ › • 👁 • ⋮,
            // with the equal-width tool pills row underneath.
            val pdfExamHeader = phase == "FILLING" &&
                activeSheet?.pdfFilePath?.isNotBlank() == true
            if (pdfExamHeader) {
                val sheetNow = activeSheet!!
                val totalPages = sheetNow.pdfPageCount.coerceAtLeast(1)
                val pageNow = pdfPage.coerceIn(0, totalPages - 1)
                Surface(color = Color(0xFF06402F), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.statusBarsPadding()) {
                        // Row 1: ✕ • title + page/fullscreen • ‹ › • panel • overflow
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { persistDraftAndExit() }) {
                                Icon(Icons.Default.Close, contentDescription = "બંધ કરો", tint = Color.White)
                            }
                            Column(
                                modifier = Modifier.weight(1f).clickable { pdfFullscreenRequest++ }
                            ) {
                                Text(
                                    text = sheetNow.title.ifBlank { "OMR પ્રેક્ટિસ" },
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "પાનું ${pageNow + 1} / $totalPages • ⛶ ફુલસ્ક્રીન",
                                    color = Color.White.copy(alpha = 0.85f),
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.testTag("omr_landscape_page_label")
                                )
                            }
                            IconButton(
                                onClick = { if (pageNow > 0) pdfPage = pageNow - 1 },
                                enabled = pageNow > 0,
                                modifier = Modifier.testTag("omr_landscape_prev_btn")
                            ) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = "અગાઉનું પાનું", tint = Color.White)
                            }
                            IconButton(
                                onClick = { if (pageNow < totalPages - 1) pdfPage = pageNow + 1 },
                                enabled = pageNow < totalPages - 1,
                                modifier = Modifier.testTag("omr_landscape_next_btn")
                            ) {
                                Icon(Icons.Default.ChevronRight, contentDescription = "પછીનું પાનું", tint = Color.White)
                            }
                            IconButton(
                                onClick = { examPanelVisible = !examPanelVisible },
                                modifier = Modifier.testTag("omr_exam_toggle_panel_btn")
                            ) {
                                Icon(
                                    imageVector = if (examPanelVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (examPanelVisible) "પેનલ છુપાવો" else "પેનલ બતાવો",
                                    tint = Color.White
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { showExamOverflow = true },
                                    modifier = Modifier.testTag("omr_exam_overflow_btn")
                                ) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "વધુ વિકલ્પો", tint = Color.White)
                                }
                                DropdownMenu(
                                    expanded = showExamOverflow,
                                    onDismissRequest = { showExamOverflow = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("↪ ફરી કરો (Redo)") },
                                        enabled = pdfCanRedo,
                                        onClick = {
                                            pdfRedoRequest++
                                            showExamOverflow = false
                                        },
                                        modifier = Modifier.testTag("omr_exam_menu_redo_btn")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("ભરેલા પ્રશ્નો") },
                                        onClick = {
                                            fillingFilter = "FILLED"
                                            showExamOverflow = false
                                        },
                                        modifier = Modifier.testTag("omr_exam_menu_filled_btn")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("છોડેલ પ્રશ્નો") },
                                        onClick = {
                                            fillingFilter = "SKIPPED"
                                            showExamOverflow = false
                                        },
                                        modifier = Modifier.testTag("omr_exam_menu_skipped_btn")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("🔗 પાનું મેપ") },
                                        onClick = {
                                            pageMapDraftText = OmrPdfPractice.questionPageMapToAnchorText(pdfQuestionPageMap)
                                            pageMapStatusText = if (pdfQuestionPageMap.isEmpty()) {
                                                "હજી mapping નથી — Auto-detect ચલાવો અથવા anchors લખો."
                                            } else {
                                                ""
                                            }
                                            showPageMapDialog = true
                                            showExamOverflow = false
                                        },
                                        modifier = Modifier.testTag("omr_exam_menu_pagemap_btn")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("🧹 બધા જવાબ સાફ") },
                                        onClick = {
                                            showClearAllConfirm = true
                                            showExamOverflow = false
                                        },
                                        modifier = Modifier.testTag("omr_exam_menu_clearall_btn")
                                    )
                                }
                            }
                        }
                        // Row 2: equal-width tool pills on the green bar
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ExamTopPill("✋ હાથ", pdfTool == "none", Modifier.weight(1f).testTag("omr_exam_tool_none")) { pdfTool = "none" }
                            ExamTopPill("✎ પેન", pdfTool == "pen", Modifier.weight(1f).testTag("omr_exam_tool_pen")) { pdfTool = "pen" }
                            ExamTopPill("🖍 હાઇલાઇટ", pdfTool == "highlighter", Modifier.weight(1f).testTag("omr_exam_tool_highlighter")) { pdfTool = "highlighter" }
                            ExamTopPill("🧽 રબર", pdfTool == "eraser", Modifier.weight(1f).testTag("omr_exam_tool_eraser")) { pdfTool = "eraser" }
                            ExamTopPill("↩ પાછું", false, Modifier.weight(1f).testTag("omr_exam_undo_btn")) { pdfUndoRequest++ }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                }
            } else {
                UpscTopBar(
                    title = topTitle,
                    subtitle = topSub,
                    onBack = {
                        when (phase) {
                            "FILLING" -> persistDraftAndExit()
                            "REVIEW" -> phase = "SETUP"
                            else -> onBack()
                        }
                    }
                )
            }
        }
    ) { padding ->
        when (phase) {
            "SETUP" -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .testTag("omr_setup_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        GradientHeroCard {
                            Text("નવી OMR શીટ બનાવો", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "પ્રશ્ન સંખ્યા, વિકલ્પ E (સાથે/વિના), ટાઇમર અને નેગેટિવ માર્કિંગ સેટ કરીને અસલ પરીક્ષા જેવી OMR પ્રેક્ટિસ કરો. પ્રશ્નપત્ર PDF જોડશો તો પેન/હાઇલાઇટ સાથે વાંચીને બબલ ભરી શકાશે.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    item {
                        DarkCard(elevated = true) {
                            Text("ઝડપી ટેમ્પલેટ (Quick Presets)", style = MaterialTheme.typography.labelLarge, color = ext.cyan)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterPill("UPSC GS (100 • A-D)", false, {
                                    titleInput = "UPSC GS Prelims OMR"
                                    questionCountText = "100"
                                    startQNoText = "1"
                                    includeOptionE = false
                                    timerEnabled = true
                                    durationMinutesText = "120"
                                    marksCorrectText = "2.0"
                                    negativeWrongText = "0.67"
                                })
                                FilterPill("CSAT (80 • A-D)", false, {
                                    titleInput = "UPSC CSAT OMR"
                                    questionCountText = "80"
                                    startQNoText = "1"
                                    includeOptionE = false
                                    timerEnabled = true
                                    durationMinutesText = "120"
                                    marksCorrectText = "2.5"
                                    negativeWrongText = "0.83"
                                })
                                FilterPill("GPSC (150 • A-E)", false, {
                                    titleInput = "GPSC Practice OMR"
                                    questionCountText = "150"
                                    startQNoText = "1"
                                    includeOptionE = true
                                    treatEAsUnattempted = true
                                    timerEnabled = true
                                    durationMinutesText = "180"
                                    marksCorrectText = "1.0"
                                    negativeWrongText = "0.33"
                                })
                                FilterPill("Mini 25 (30m)", false, {
                                    titleInput = "Mini Practice OMR (25)"
                                    questionCountText = "25"
                                    startQNoText = "1"
                                    includeOptionE = false
                                    timerEnabled = true
                                    durationMinutesText = "30"
                                    marksCorrectText = "2.0"
                                    negativeWrongText = "0.67"
                                })
                            }

                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = titleInput,
                                onValueChange = { titleInput = it },
                                label = { Text("OMR શીટનું શીર્ષક") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("omr_title_input")
                            )

                            Spacer(Modifier.height(10.dp))
                            StageFilterSelector(state.stageFilter, onSelectStage, testTagPrefix = "omr_stage")
                            Spacer(Modifier.height(8.dp))
                            Text("વિષય (વૈકલ્પિક):", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterPill("જનરલ / બધા", selectedSubjectId == null, { selectedSubjectId = null })
                                state.subjects.forEach { s ->
                                    FilterPill(s.name, selectedSubjectId == s.id, { selectedSubjectId = s.id })
                                }
                            }
                        }
                    }

                    item {
                        DarkCard(elevated = true) {
                            Text("MCQ પ્રશ્નો અને વિકલ્પ E", style = MaterialTheme.typography.labelLarge, color = ext.cyan)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(25, 50, 80, 100, 150, 200).forEach { cnt ->
                                    FilterPill(
                                        label = "$cnt Qs",
                                        selected = questionCountText == cnt.toString(),
                                        onClick = { questionCountText = cnt.toString() },
                                        modifier = Modifier.testTag("omr_count_preset_$cnt")
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = questionCountText,
                                    onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) questionCountText = it },
                                    label = { Text("કુલ પ્રશ્નો (1–250)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1.2f).testTag("omr_question_count_input")
                                )
                                OutlinedTextField(
                                    value = startQNoText,
                                    onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) startQNoText = it },
                                    label = { Text("શરૂઆતનો ક્રમ (Q#)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("omr_start_qno_input")
                                )
                            }

                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("વિકલ્પ E સાથે (A, B, C, D, E)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = if (includeOptionE) "5 બબલ્સ (A–E) સક્રિય" else "4 બબલ્સ (A–D) સક્રિય",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (includeOptionE) ext.cyan else ext.textMuted
                                    )
                                }
                                Switch(
                                    checked = includeOptionE,
                                    onCheckedChange = { includeOptionE = it },
                                    modifier = Modifier.testTag("omr_option_e_switch")
                                )
                            }

                            if (includeOptionE) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("E = છોડેલ પ્રશ્ન (Skip / GPSC)", style = MaterialTheme.typography.bodySmall)
                                        Text(
                                            text = "E પસંદ કરવાથી નેગેટિવ માર્કિંગ નહીં લાગે",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.textMuted
                                        )
                                    }
                                    Switch(
                                        checked = treatEAsUnattempted,
                                        onCheckedChange = { treatEAsUnattempted = it },
                                        modifier = Modifier.testTag("omr_e_skip_switch")
                                    )
                                }
                            }
                        }
                    }

                    item {
                        DarkCard(elevated = true) {
                            Text("ટાઇમિંગ અને માર્કિંગ સ્કીમ", style = MaterialTheme.typography.labelLarge, color = ext.cyan)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("ટાઇમિંગ સેટ કરો (Countdown Timer)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = if (timerEnabled) "નિયત સમયમાં કાઉન્ટડાઉન ચાલશે" else "ફ્રી ટાઇમ (Stopwatch) મોડ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textMuted
                                    )
                                }
                                Switch(
                                    checked = timerEnabled,
                                    onCheckedChange = { timerEnabled = it },
                                    modifier = Modifier.testTag("omr_timer_switch")
                                )
                            }

                            if (timerEnabled) {
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(15, 30, 60, 90, 120, 180).forEach { mins ->
                                        FilterPill(
                                            label = "$mins મિનિટ",
                                            selected = durationMinutesText == mins.toString(),
                                            onClick = { durationMinutesText = mins.toString() }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = durationMinutesText,
                                    onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) durationMinutesText = it },
                                    label = { Text("ટાઇમર મિનિટ (1–360)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("omr_duration_input")
                                )
                            }

                            Spacer(Modifier.height(10.dp))
                            Text("માર્કિંગ સ્કીમ:", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterPill("+2 / -0.67 (UPSC)", marksCorrectText == "2.0" && negativeWrongText == "0.67", {
                                    marksCorrectText = "2.0"; negativeWrongText = "0.67"
                                })
                                FilterPill("+1 / -0.33 (GPSC)", marksCorrectText == "1.0" && negativeWrongText == "0.33", {
                                    marksCorrectText = "1.0"; negativeWrongText = "0.33"
                                })
                                FilterPill("+1 / -0.25", marksCorrectText == "1.0" && negativeWrongText == "0.25", {
                                    marksCorrectText = "1.0"; negativeWrongText = "0.25"
                                })
                                FilterPill("+1 / 0 (No Neg)", negativeWrongText == "0" || negativeWrongText == "0.0", {
                                    marksCorrectText = "1.0"; negativeWrongText = "0.0"
                                })
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = marksCorrectText,
                                    onValueChange = { marksCorrectText = it },
                                    label = { Text("સાચાના ગુણ (+)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = negativeWrongText,
                                    onValueChange = { negativeWrongText = it },
                                    label = { Text("ખોટાના કપાત (-)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("રિયલ OMR લોક મોડ (Pen Lock)", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = "ચાલુ રાખશો તો એકવાર ભરેલો બબલ બદલી શકાશે નહીં",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textMuted
                                    )
                                }
                                Switch(
                                    checked = lockSelectionMode,
                                    onCheckedChange = { lockSelectionMode = it },
                                    modifier = Modifier.testTag("omr_lock_mode_switch")
                                )
                            }
                        }
                    }

                    item {
                        DarkCard(elevated = true) {
                            Text("📄 પ્રશ્નપત્ર PDF જોડો (વૈકલ્પિક)", style = MaterialTheme.typography.labelLarge, color = ext.cyan)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "PDF પસંદ કરો — પ્રેક્ટિસ દરમિયાન પેજ પર પેન/હાઇલાઇટથી લખીને નીચેના બબલ્સ ભરી શકાશે. પ્રેક્ટિસ, ટાઇમર અને ડ્રોઇંગ બંને સાથે ચાલુ રહેશે.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            val att = pendingPdf
                            if (att == null) {
                                OutlinedButton(
                                    onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                                    enabled = !pdfCopyBusy,
                                    modifier = Modifier.fillMaxWidth().testTag("omr_pick_pdf_btn")
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = ext.coral, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (pdfCopyBusy) "PDF કૉપી અને પ્રશ્નો શોધાય છે…" else "📄 PDF પસંદ કરો")
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = ext.coral, modifier = Modifier.size(24.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = att.displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                modifier = Modifier.testTag("omr_pending_pdf_name")
                                            )
                                            Text(
                                                text = "${att.pageCount} પાનાં • જોડાયેલ છે ✓",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ext.emerald
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                                        enabled = !pdfCopyBusy,
                                        modifier = Modifier.testTag("omr_change_pdf_btn")
                                    ) { Text("બદલો") }
                                    TextButton(
                                        onClick = {
                                            val oldPath = att.filePath
                                            pendingPdf = null
                                            manualPageMapText = ""
                                            scope.launch {
                                                withContext(Dispatchers.IO) { runCatching { File(oldPath).delete() } }
                                            }
                                        },
                                        modifier = Modifier.testTag("omr_remove_pending_pdf_btn")
                                    ) { Text("હટાવો", color = ext.coral) }
                                }
                                if (att.detectedQuestionCount > 0) {
                                    Spacer(Modifier.height(8.dp))
                                    val detectedEnd = att.detectedStartQuestionNumber + att.detectedQuestionCount - 1
                                    Text(
                                        text = "✓ ${att.detectedStartQuestionNumber} થી $detectedEnd સુધી ${att.detectedQuestionCount} પ્રશ્નો ઓળખાયા • પ્રશ્ન નંબર પર tap કરવાથી તેનું પાનું ખુલશે",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ext.emerald,
                                        modifier = Modifier.testTag("omr_pdf_detected_info")
                                    )
                                    TextButton(
                                        onClick = {
                                            startQNoText = att.detectedStartQuestionNumber.toString()
                                            questionCountText = att.detectedQuestionCount.coerceIn(1, 250).toString()
                                        },
                                        modifier = Modifier.testTag("omr_pdf_apply_detection_btn")
                                    ) { Text("ઓળખાયેલા પ્રશ્નો વાપરો") }
                                } else {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = "આ PDF scanned હોય અથવા પ્રશ્ન નંબર ટેક્સ્ટમાંથી વિશ્વાસપૂર્વક ન મળ્યા — કુલ પ્રશ્નો ઉપર મેન્યુઅલી સેટ કરો.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textMuted
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                val parsedManualMap = remember(manualPageMapText, att.pageCount) {
                                    OmrPdfPractice.parseQuestionPageMapText(manualPageMapText, att.pageCount)
                                }
                                OutlinedTextField(
                                    value = manualPageMapText,
                                    onValueChange = { manualPageMapText = it },
                                    label = { Text("પ્રશ્ન→પાનું Mapping (વૈકલ્પિક) — ex. 1=1, 26=3") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("omr_manual_page_map_input")
                                )
                                Text(
                                    text = when {
                                        manualPageMapText.isBlank() -> "ખાલી રાખશો તો auto-detected mapping વપરાશે (જો મળ્યું હોય તો)."
                                        parsedManualMap.isEmpty() -> "⚠ Mapping સમજાયું નહીં — '1=1, 26=3' ફોર્મેટ વાપરો."
                                        else -> "✓ ${parsedManualMap.size} anchors મળ્યા"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (parsedManualMap.isNotEmpty()) ext.emerald else ext.textMuted
                                )
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                val count = (questionCountText.toIntOrNull() ?: 100).coerceIn(1, 250)
                                val startNo = (startQNoText.toIntOrNull() ?: 1).coerceIn(1, 500)
                                val durationMins = (durationMinutesText.toIntOrNull() ?: 120).coerceIn(1, 360)
                                val posMarks = (marksCorrectText.toDoubleOrNull() ?: 2.0).coerceAtLeast(0.25)
                                val negMarks = (negativeWrongText.toDoubleOrNull() ?: 0.67).coerceAtLeast(0.0)
                                val manualMap = OmrPdfPractice.parseQuestionPageMapText(
                                    manualPageMapText, pendingPdf?.pageCount ?: 0
                                )
                                val endNo = startNo + count - 1
                                val initialMap = (if (manualMap.isNotEmpty()) manualMap else pendingPdf?.questionPageMap.orEmpty())
                                    .filterKeys { it in startNo..endNo }
                                val newSheet = OmrSheetEntity(
                                    title = titleInput.trim().ifBlank { "OMR શીટ ($count Qs)" },
                                    subjectId = selectedSubjectId,
                                    startQuestionNumber = startNo,
                                    questionCount = count,
                                    includeOptionE = includeOptionE,
                                    treatEAsUnattempted = treatEAsUnattempted,
                                    timerEnabled = timerEnabled,
                                    durationMinutes = durationMins,
                                    marksPerCorrect = posMarks,
                                    negativeMarksPerWrong = negMarks,
                                    lockSelectionMode = lockSelectionMode,
                                    maxMarks = count * posMarks,
                                    unattemptedCount = count,
                                    status = "IN_PROGRESS",
                                    pdfFilePath = pendingPdf?.filePath ?: "",
                                    pdfName = pendingPdf?.displayName ?: "",
                                    pdfPageCount = pendingPdf?.pageCount ?: 0,
                                    pdfLastPage = 0,
                                    pdfAnnotationsJson = "[]",
                                    pdfQuestionPageMapJson = OmrPdfPractice.encodeQuestionPageMap(initialMap),
                                    pdfZoomLevel = 1f,
                                    pdfExamStartedAt = System.currentTimeMillis()
                                )
                                loadSheetIntoSession(newSheet, "FILLING")
                                onSaveOmrSheet(newSheet, false, null) { savedId ->
                                    activeSheet = activeSheet?.copy(id = savedId)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("create_start_omr_btn")
                        ) {
                            Icon(Icons.Default.GridView, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("OMR શીટ બનાવો અને શરૂ કરો")
                        }
                    }

                    item {
                        Text(
                            text = "સાચવેલી OMR શીટ્સ (${state.omrSheets.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    if (state.omrSheets.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.GridView,
                                title = "હજી કોઈ OMR શીટ બનાવી નથી",
                                subtitle = "ઉપરની સેટિંગ્સ પસંદ કરીને તમારી પહેલી પ્રેક્ટિસ OMR શીટ શરૂ કરો."
                            )
                        }
                    } else {
                        items(state.omrSheets, key = { it.id }) { sheet ->
                            SavedOmrSheetCard(
                                sheet = sheet,
                                onOpen = {
                                    val target = if (sheet.status == "IN_PROGRESS") "FILLING" else "REVIEW"
                                    loadSheetIntoSession(sheet, target)
                                },
                                onClonePractice = {
                                    val cloned = sheet.copy(
                                        id = 0L,
                                        title = "${sheet.title} (ફરી)",
                                        elapsedSeconds = 0L,
                                        responsesJson = "{}",
                                        answerKeyJson = "{}",
                                        flaggedQuestionsJson = "[]",
                                        status = "IN_PROGRESS",
                                        correctCount = 0,
                                        incorrectCount = 0,
                                        unattemptedCount = sheet.questionCount,
                                        marksObtained = 0.0,
                                        maxMarks = sheet.questionCount * sheet.marksPerCorrect,
                                        accuracyPercent = 0.0,
                                        createdAt = System.currentTimeMillis(),
                                        completedAt = null,
                                        // Same paper, fresh attempt: keep the PDF + mapping,
                                        // clear ink + page; zoom/start reset for the new try.
                                        pdfLastPage = 0,
                                        pdfAnnotationsJson = "[]",
                                        pdfZoomLevel = 1f,
                                        pdfExamStartedAt = 0L,
                                        droppedQuestionsJson = "[]"
                                    )
                                    loadSheetIntoSession(cloned, "FILLING")
                                    onSaveOmrSheet(cloned, false, null) { savedId ->
                                        activeSheet = activeSheet?.copy(id = savedId)
                                    }
                                },
                                onDelete = {
                                    val oldPath = sheet.pdfFilePath
                                    onDeleteOmrSheet(sheet)
                                    deletePdfFileIfUnreferenced(oldPath, sheet.id)
                                }
                            )
                        }
                    }
                }
            }

            "FILLING" -> {
                val sheet = activeSheet ?: return@Scaffold
                val options = remember(sheet.includeOptionE) { OmrCodecAndScorer.optionLabels(sheet.includeOptionE) }
                val allQNos = remember(sheet.startQuestionNumber, sheet.questionCount) {
                    (sheet.startQuestionNumber until (sheet.startQuestionNumber + sheet.questionCount)).toList()
                }
                val filledCount by remember(allQNos) {
                    derivedStateOf { allQNos.count { !responses[it].isNullOrBlank() } }
                }
                val droppedCount = allQNos.count { it in droppedQuestions }
                // HTML palette semantics: pending (બાકી) excludes both answered
                // and dropped questions.
                val blankCount = (allQNos.size - filledCount - droppedCount).coerceAtLeast(0)
                val totalSecs = sheet.durationMinutes.coerceAtLeast(1) * 60L
                val remainingSecs = (totalSecs - elapsedSeconds).coerceAtLeast(0L)
                val clockText = if (sheet.timerEnabled) {
                    OmrCodecAndScorer.formatDurationClock(remainingSecs)
                } else {
                    OmrCodecAndScorer.formatDurationClock(elapsedSeconds)
                }
                val timerColor = when {
                    sheet.timerEnabled && remainingSecs <= 60L -> ext.coral
                    sheet.timerEnabled && remainingSecs <= 300L -> ext.gold
                    else -> ext.cyan
                }
                val examStartTs = sheet.pdfExamStartedAt.takeIf { it > 0L } ?: sheet.createdAt
                val examStartText = remember(examStartTs) {
                    SimpleDateFormat("hh:mm a", Locale("gu", "IN")).format(Date(examStartTs))
                }

                val visibleQNos by remember(allQNos, fillingFilter, flaggedQuestions, droppedQuestions) {
                    derivedStateOf {
                        when (fillingFilter) {
                            "FILLED" -> allQNos.filter { !responses[it].isNullOrBlank() }
                            "UNFILLED" -> allQNos.filter {
                                responses[it].isNullOrBlank() && it !in droppedQuestions
                            }
                            "SKIPPED" -> allQNos.filter { it in droppedQuestions }
                            "FLAGGED" -> allQNos.filter { it in flaggedQuestions }
                            else -> allQNos
                        }
                    }
                }

                fun selectOption(qNo: Int, opt: String) {
                    val chosen = responses[qNo].orEmpty()
                    if (sheet.lockSelectionMode && chosen.isNotBlank()) return
                    if (chosen.equals(opt, ignoreCase = true)) {
                        responses.remove(qNo)
                    } else {
                        responses[qNo] = opt
                    }
                }
                fun toggleFlag(qNo: Int) {
                    flaggedQuestions = if (qNo in flaggedQuestions) flaggedQuestions - qNo else flaggedQuestions + qNo
                }
                fun toggleDropped(qNo: Int) {
                    droppedQuestions = if (qNo in droppedQuestions) droppedQuestions - qNo else droppedQuestions + qNo
                }
                fun jumpToQuestionPage(qNo: Int) {
                    val targetPage = OmrPdfPractice.pageForQuestion(
                        pdfQuestionPageMap, qNo, sheet.pdfPageCount
                    ) ?: return
                    onPdfPageChanged(targetPage)
                }

                // ── Shared FILLING pieces ────────────────────────────────────
                // Non-PDF sheets: timer panel, content and action row stack
                // in one column. PDF exam (any orientation): the reference
                // layout — PDF page plus a cream panel holding the timer
                // card, filter chips, mode toggle, scrolling bubble list and
                // the fixed draft/submit actions.
                val timerPanel: @Composable () -> Unit = {
                    // Sticky timer & progress panel. Landscape PDF exam uses
                    // the reference HTML prototype's cream card (navy accents);
                    // every other context keeps the app's standard DarkCard.
                    val examChrome = sheet.pdfFilePath.isNotBlank()
                    // Reference exam layout applies to PDF sheets in BOTH
                    // orientations (landscape: right sidebar; portrait:
                    // cream panel stacked below the PDF page).
                    val examLayout = examChrome
                    val effectiveTimerColor = if (examChrome && timerColor == ext.cyan) {
                        Color(0xFF123F33)
                    } else {
                        timerColor
                    }
                    val timerCardContent: @Composable ColumnScope.() -> Unit = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Timer, contentDescription = null, tint = effectiveTimerColor, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = if (sheet.timerEnabled) "બાકી સમય: $clockText" else "સમય: $clockText",
                                        style = if (examChrome) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = effectiveTimerColor,
                                        modifier = Modifier.testTag("omr_timer_text")
                                    )
                                    Text(
                                        text = if (examLayout) {
                                            "ભરેલા: $filledCount/${allQNos.size} • ખાલી: $blankCount • ડાઉટ: ${flaggedQuestions.size}"
                                        } else {
                                            "ભરેલા: $filledCount/${allQNos.size} • બાકી: $blankCount • છોડેલ: $droppedCount • ડાઉટ: ${flaggedQuestions.size}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textMuted
                                    )
                                    Text(
                                        text = "શરૂઆત: $examStartText",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textMuted,
                                        modifier = Modifier.testTag("omr_exam_start_time")
                                    )
                                }
                            }
                            IconButton(
                                onClick = { isTimerPaused = !isTimerPaused },
                                modifier = Modifier.testTag("omr_pause_timer_btn")
                            ) {
                                Icon(
                                    imageVector = if (isTimerPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                    contentDescription = if (isTimerPaused) "ટાઇમર ચાલુ કરો" else "ટાઇમર થોભાવો",
                                    tint = if (examChrome) Color(0xFF1E3A5F) else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { if (allQNos.isNotEmpty()) filledCount.toFloat() / allQNos.size else 0f },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = if (examChrome) Color(0xFF1E3A5F) else MaterialTheme.colorScheme.primary,
                            trackColor = if (examChrome) Color(0xFFE4DDC4) else ext.cardBorder
                        )
                        Spacer(Modifier.height(8.dp))
                        if (examLayout) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                val examChipAccent = Color(0xFF1E3A5F)
                                FilterPill("બધા (${allQNos.size})", fillingFilter == "ALL", { fillingFilter = "ALL" }, Modifier.weight(1f), accentColor = examChipAccent)
                                FilterPill("ખાલી ($blankCount)", fillingFilter == "UNFILLED", { fillingFilter = "UNFILLED" }, Modifier.weight(1f), accentColor = examChipAccent)
                                FilterPill("ડાઉટ (${flaggedQuestions.size})", fillingFilter == "FLAGGED", { fillingFilter = "FLAGGED" }, Modifier.weight(1f), accentColor = examChipAccent)
                            }
                        } else {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val chipAccent = if (examChrome) Color(0xFF1E3A5F) else MaterialTheme.colorScheme.primary
                            FilterPill("બધા (${allQNos.size})", fillingFilter == "ALL", { fillingFilter = "ALL" }, accentColor = chipAccent)
                            FilterPill("ભરેલા ($filledCount)", fillingFilter == "FILLED", { fillingFilter = "FILLED" }, accentColor = chipAccent)
                            FilterPill("બાકી ($blankCount)", fillingFilter == "UNFILLED", { fillingFilter = "UNFILLED" }, accentColor = chipAccent)
                            FilterPill("છોડેલ ($droppedCount)", fillingFilter == "SKIPPED", { fillingFilter = "SKIPPED" }, accentColor = chipAccent)
                            FilterPill("ડાઉટ (${flaggedQuestions.size})", fillingFilter == "FLAGGED", { fillingFilter = "FLAGGED" }, accentColor = chipAccent)

                            if (fillingFilter == "ALL" && allQNos.size > 25) {
                                val chunks = allQNos.chunked(25)
                                chunks.forEachIndexed { idx, chunk ->
                                    val label = "${chunk.first()}-${chunk.last()}"
                                    FilterPill(label, false, {
                                        scope.launchSafe { fillingListState.animateScrollToItem(idx * 25) }
                                    })
                                }
                            }
                        }
                        }

                        if (!examLayout) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterPill(
                                "🧹 બધા જવાબ સાફ",
                                false,
                                { showClearAllConfirm = true },
                                Modifier.testTag("omr_clear_all_answers_btn")
                            )
                            if (sheet.pdfFilePath.isNotBlank()) {
                                FilterPill(
                                    "🔗 પાનું મેપ",
                                    false,
                                    {
                                        pageMapDraftText = OmrPdfPractice.questionPageMapToAnchorText(pdfQuestionPageMap)
                                        pageMapStatusText = if (pdfQuestionPageMap.isEmpty()) {
                                            "હજી mapping નથી — Auto-detect ચલાવો અથવા anchors લખો."
                                        } else {
                                            ""
                                        }
                                        showPageMapDialog = true
                                    },
                                    Modifier.testTag("omr_page_map_btn")
                                )
                                if (pdfQuestionPageMap.isNotEmpty()) {
                                    Text(
                                        text = "✓ tap = પાનું • long-press = છોડેલ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.emerald
                                    )
                                }
                            }
                        }
                        }

                        // Mode toggle (PDF exam, both orientations): sits in
                        // the cream panel — 📄 PDF+પેન | ▦ બબલ શીટ.
                        if (examLayout) {
                            Spacer(Modifier.height(2.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                FilterPill(
                                    "📄 PDF+પેન",
                                    fillingView == "PDF",
                                    { fillingView = "PDF" },
                                    Modifier.weight(1f).testTag("omr_filling_pdf_view_btn"),
                                    accentColor = Color(0xFF1E3A5F)
                                )
                                FilterPill(
                                    "▦ બબલ શીટ",
                                    fillingView == "BUBBLES",
                                    { fillingView = "BUBBLES" },
                                    Modifier.weight(1f).testTag("omr_filling_bubbles_view_btn"),
                                    accentColor = Color(0xFF1E3A5F)
                                )
                            }
                        }
                    }
                    if (examChrome) {
                        Surface(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFFCF9EF),
                            border = BorderStroke(1.dp, Color(0xFFE3DDC6))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) { timerCardContent() }
                        }
                    } else {
                        DarkCard(
                            elevated = true,
                            modifier = Modifier.padding(
                                horizontal = if (isLandscape) 8.dp else 16.dp,
                                vertical = 8.dp
                            )
                        ) { timerCardContent() }
                    }
                }

                // Shared bubble sheet list: full-screen in BUBBLES view and
                    // under the PDF page in PDF view, so during practice the
                    // paper (with pen/highlighter) and the bubbles are visible
                    // together on one screen.
                    val bubbleList: @Composable (Modifier) -> Unit = { listModifier ->
                    LazyColumn(
                        state = fillingListState,
                        modifier = listModifier
                            .fillMaxWidth()
                            .testTag("omr_bubble_list"),
                        contentPadding = PaddingValues(
                            horizontal = if (isLandscape) 6.dp else 16.dp,
                            vertical = 6.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (visibleQNos.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Default.CheckCircle,
                                    title = "આ ફિલ્ટરમાં કોઈ પ્રશ્ન નથી",
                                    subtitle = "બધા પ્રશ્નો જોવા માટે 'બધા' ફિલ્ટર પસંદ કરો."
                                )
                            }
                        } else {
                            items(visibleQNos, key = { it }) { qNo ->
                                val chosen = responses[qNo].orEmpty()
                                val mappedPage = OmrPdfPractice.pageForQuestion(
                                    pdfQuestionPageMap, qNo, sheet.pdfPageCount
                                )
                                OmrFillingRowCard(
                                    qNo = qNo,
                                    options = options,
                                    selectedOption = chosen,
                                    isFlagged = qNo in flaggedQuestions,
                                    treatEAsUnattempted = sheet.treatEAsUnattempted,
                                    lockSelectionMode = sheet.lockSelectionMode,
                                    isEvenRow = qNo % 2 == 0,
                                    onSelectOption = { opt -> selectOption(qNo, opt) },
                                    onToggleFlag = { toggleFlag(qNo) },
                                    pageNumber = mappedPage?.plus(1),
                                    onQuestionClick = if (mappedPage != null) {
                                        { jumpToQuestionPage(qNo) }
                                    } else null,
                                    miniBubbles = isLandscape,
                                    examStyle = sheet.pdfFilePath.isNotBlank(),
                                    dropped = qNo in droppedQuestions,
                                    onToggleDropped = { toggleDropped(qNo) }
                                )
                            }
                        }
                    }
                    }

                val actionRow: @Composable () -> Unit = {
                    // Bottom Action Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { persistDraftAndExit() },
                            colors = if (sheet.pdfFilePath.isNotBlank()) {
                                ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color.White,
                                    contentColor = Color(0xFF333333)
                                )
                            } else {
                                ButtonDefaults.outlinedButtonColors()
                            },
                            modifier = Modifier.weight(1f).testTag("save_omr_draft_btn")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ડ્રાફ્ટ સાચવો")
                        }
                        Button(
                            onClick = { showSubmitConfirm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = ext.emerald),
                            modifier = Modifier.weight(1.3f).testTag("submit_omr_btn")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("સબમિટ & આન્સર કી", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                val hasPdf = sheet.pdfFilePath.isNotBlank()
                if (isLandscape && hasPdf) {
                    // Reference exam layout (single screen, no page scroll):
                    // dark-green top bar (title/page/pagers/tools) on top, then
                    // PDF left and the cream panel right (default 80/20,
                    // draggable divider, panel min 140dp) — timer card,
                    // 3 filter chips, mode toggle, scrolling bubble list
                    // (the only scroller) and fixed draft/submit at the
                    // bottom. The 👁 top-bar button hides the panel; the ⋮
                    // overflow holds redo/filled/skipped/page-map/clear-all.
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxSize().padding(padding)
                            .onSizeChanged { examLandscapeWidthPx = it.width }
                    ) {
                        val panelWidth = maxOf(maxWidth * examLandscapePanelFraction, 140.dp)
                            .coerceAtMost(maxWidth * 0.55f)
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (fillingView == "PDF") {
                                OmrPdfPracticeView(
                                    sheet = sheet,
                                    responses = responses,
                                    answerKey = emptyMap(),
                                    flagged = flaggedQuestions,
                                    reviewMode = false,
                                    strokes = pdfStrokes,
                                    onStrokesChange = { newStrokes -> onPdfStrokesChanged(newStrokes) },
                                    currentPage = pdfPage,
                                    onPageChange = { newPage -> onPdfPageChanged(newPage) },
                                    onSelectOption = { qNo, opt -> selectOption(qNo, opt) },
                                    onToggleFlag = { qNo -> toggleFlag(qNo) },
                                    onReplacePdf = { att -> replaceSheetPdf(att) },
                                    onRemovePdf = { removeSheetPdf() },
                                    compactHeader = true,
                                    hideToolbar = true,
                                    externalTool = pdfTool,
                                    onToolChange = { newTool -> pdfTool = newTool },
                                    undoRequest = pdfUndoRequest,
                                    redoRequest = pdfRedoRequest,
                                    onRedoAvailableChange = { canRedo -> pdfCanRedo = canRedo },
                                    showBubblePanel = false,
                                    externalFullscreenRequest = pdfFullscreenRequest,
                                    zoomLevel = pdfZoomLevel,
                                    onZoomChange = { newZoom -> onPdfZoomChanged(newZoom) },
                                    modifier = Modifier.weight(1f).fillMaxHeight().background(Color(0xFFEDEFE6))
                                )
                            }
                            if (fillingView == "PDF" && examPanelVisible) {
                                // Drag handle: resizes the PDF/panel split
                                // (drag right = wider PDF, narrower panel).
                                Box(
                                    modifier = Modifier
                                        .width(16.dp)
                                        .fillMaxHeight()
                                        .pointerInput(Unit) {
                                            detectHorizontalDragGestures { change, dragAmount ->
                                                change.consume()
                                                val containerPx = examLandscapeWidthPx
                                                if (containerPx > 0) {
                                                    examLandscapePanelFraction = (
                                                        examLandscapePanelFraction - dragAmount / containerPx
                                                        ).coerceIn(0.15f, 0.45f)
                                                }
                                            }
                                        }
                                        .testTag("omr_exam_split_handle"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(Modifier.width(3.dp).fillMaxHeight().background(Color(0xFFE6D9B8)))
                                    Box(
                                        Modifier
                                            .width(4.dp)
                                            .height(28.dp)
                                            .background(Color(0xFF5E9E7C), RoundedCornerShape(2.dp))
                                    )
                                }
                            }
                            if (examPanelVisible || fillingView == "BUBBLES") {
                                Column(
                                    modifier = Modifier
                                        .then(
                                            if (fillingView == "PDF") {
                                                Modifier.width(panelWidth)
                                            } else {
                                                Modifier.weight(1f)
                                            }
                                        )
                                        .fillMaxHeight()
                                        .background(Color(0xFFFCF7EA))
                                        .padding(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    timerPanel()
                                    bubbleList(Modifier.weight(1f).fillMaxWidth())
                                    actionRow()
                                }
                            }
                        }
                    }
                } else if (hasPdf) {
                    // Portrait PDF exam: the same reference layout stacked —
                    // PDF page on top (internal toolbar hidden; the green
                    // top bar owns the tools), cream panel below with the
                    // timer card, filter chips, mode toggle, scrolling
                    // bubble list and fixed draft/submit actions. The 👁
                    // top-bar button hides the panel (page goes full-area);
                    // બબલ શીટ mode shows the panel full-width. The divider
                    // between page and panel is draggable.
                    Column(
                        modifier = Modifier.fillMaxSize().padding(padding)
                            .onSizeChanged { examPortraitHeightPx = it.height }
                    ) {
                        if (fillingView == "PDF") {
                            OmrPdfPracticeView(
                                sheet = sheet,
                                responses = responses,
                                answerKey = emptyMap(),
                                flagged = flaggedQuestions,
                                reviewMode = false,
                                strokes = pdfStrokes,
                                onStrokesChange = { newStrokes -> onPdfStrokesChanged(newStrokes) },
                                currentPage = pdfPage,
                                onPageChange = { newPage -> onPdfPageChanged(newPage) },
                                onSelectOption = { qNo, opt -> selectOption(qNo, opt) },
                                onToggleFlag = { qNo -> toggleFlag(qNo) },
                                onReplacePdf = { att -> replaceSheetPdf(att) },
                                onRemovePdf = { removeSheetPdf() },
                                compactHeader = true,
                                hideToolbar = true,
                                externalTool = pdfTool,
                                onToolChange = { newTool -> pdfTool = newTool },
                                undoRequest = pdfUndoRequest,
                                redoRequest = pdfRedoRequest,
                                onRedoAvailableChange = { canRedo -> pdfCanRedo = canRedo },
                                showBubblePanel = false,
                                externalFullscreenRequest = pdfFullscreenRequest,
                                zoomLevel = pdfZoomLevel,
                                onZoomChange = { newZoom -> onPdfZoomChanged(newZoom) },
                                modifier = Modifier
                                    .weight(if (examPanelVisible) 1f - examPortraitPanelFraction else 1f)
                                    .fillMaxWidth()
                                    .background(Color(0xFFEDEFE6))
                            )
                        }
                        if (examPanelVisible || fillingView == "BUBBLES") {
                            if (fillingView == "PDF" && examPanelVisible) {
                                // Drag handle: resizes the page/panel split
                                // (drag down = taller panel, drag up = bigger page).
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(16.dp)
                                        .pointerInput(Unit) {
                                            detectVerticalDragGestures { change, dragAmount ->
                                                change.consume()
                                                val containerPx = examPortraitHeightPx
                                                if (containerPx > 0) {
                                                    examPortraitPanelFraction = (
                                                        examPortraitPanelFraction + dragAmount / containerPx
                                                        ).coerceIn(0.22f, 0.62f)
                                                }
                                            }
                                        }
                                        .testTag("omr_exam_split_handle"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFFE6D9B8)))
                                    Box(
                                        Modifier
                                            .width(28.dp)
                                            .height(4.dp)
                                            .background(Color(0xFF5E9E7C), RoundedCornerShape(2.dp))
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .weight(if (fillingView == "PDF") examPortraitPanelFraction else 1f)
                                    .fillMaxWidth()
                                    .background(Color(0xFFFCF7EA))
                                    .padding(5.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                timerPanel()
                                bubbleList(Modifier.weight(1f).fillMaxWidth())
                                actionRow()
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(padding)
                    ) {
                        timerPanel()
                        bubbleList(Modifier.weight(1f).fillMaxWidth())
                        actionRow()
                    }
                }
            }

            "REVIEW" -> {
                val sheet = activeSheet ?: return@Scaffold
                val options = remember(sheet.includeOptionE) { OmrCodecAndScorer.optionLabels(sheet.includeOptionE) }
                val allQNos = remember(sheet.startQuestionNumber, sheet.questionCount) {
                    (sheet.startQuestionNumber until (sheet.startQuestionNumber + sheet.questionCount)).toList()
                }
                val summary by remember(sheet) {
                    derivedStateOf {
                        OmrCodecAndScorer.evaluate(sheet, responses, answerKey)
                    }
                }
                val avgSecsPerQ = if (summary.attemptedCount > 0) elapsedSeconds / summary.attemptedCount else 0L
                val examTimesText = remember(sheet.pdfExamStartedAt, sheet.createdAt, sheet.completedAt) {
                    val fmt = SimpleDateFormat("hh:mm a", Locale("gu", "IN"))
                    val startTs = sheet.pdfExamStartedAt.takeIf { it > 0L } ?: sheet.createdAt
                    val startLabel = fmt.format(Date(startTs))
                    val endLabel = sheet.completedAt?.let { fmt.format(Date(it)) } ?: "—"
                    "શરૂઆત: $startLabel • પૂર્ણ: $endLabel"
                }

                val filteredReviewQNos by remember(allQNos, reviewFilter, flaggedQuestions) {
                    derivedStateOf {
                        allQNos.filter { qNo ->
                            val resp = responses[qNo].orEmpty()
                            val key = answerKey[qNo].orEmpty()
                            val isSkippedE = sheet.includeOptionE && sheet.treatEAsUnattempted && resp == "E"
                            val attempted = resp.isNotBlank() && !isSkippedE
                            when (reviewFilter) {
                                "WRONG" -> attempted && key.isNotBlank() && key != "*" && !resp.equals(key, true)
                                "CORRECT" -> attempted && key.isNotBlank() && key != "*" && resp.equals(key, true)
                                "BLANK" -> !attempted
                                "FLAGGED" -> qNo in flaggedQuestions
                                else -> true
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxSize().padding(padding)
                ) {
                    if (sheet.pdfFilePath.isNotBlank()) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterPill(
                                "📄 PDF + નોંધો",
                                reviewView == "PDF",
                                { reviewView = "PDF" },
                                Modifier.testTag("omr_review_pdf_view_btn")
                            )
                            FilterPill(
                                "▦ યાદી / Key",
                                reviewView == "LIST",
                                { reviewView = "LIST" },
                                Modifier.testTag("omr_review_list_view_btn")
                            )
                        }
                    }
                    if (reviewView == "PDF" && sheet.pdfFilePath.isNotBlank()) {
                        OmrPdfPracticeView(
                            sheet = sheet,
                            responses = responses,
                            answerKey = answerKey,
                            flagged = flaggedQuestions,
                            reviewMode = true,
                            strokes = pdfStrokes,
                            onStrokesChange = { newStrokes -> onPdfStrokesChanged(newStrokes) },
                            currentPage = pdfPage,
                            onPageChange = { newPage -> onPdfPageChanged(newPage) },
                            onSelectOption = { _, _ -> },
                            onToggleFlag = {},
                            onReplacePdf = { att -> replaceSheetPdf(att) },
                            onRemovePdf = { removeSheetPdf() },
                            zoomLevel = pdfZoomLevel,
                            onZoomChange = { newZoom -> onPdfZoomChanged(newZoom) },
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("omr_review_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        DarkCard(elevated = true, accentBorder = ext.emerald.copy(alpha = 0.45f)) {
                            Text("OMR સ્કોરકાર્ડ અને વિશ્લેષણ", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(6.dp))
                            if (answerKey.isEmpty()) {
                                Text(
                                    text = "ગુણ ગણવા માટે નીચે બલ્ક આન્સર કી પેસ્ટ કરો અથવા દરેક પ્રશ્ન સામે સાચો વિકલ્પ પસંદ કરો.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.gold
                                )
                            } else {
                                Text(
                                    text = "કુલ ગુણ: ${"%.2f".format(summary.marksObtained)} / ${"%.1f".format(summary.maxMarks)} • ચોકસાઈ: ${"%.1f".format(summary.accuracyPercent)}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ext.gold,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("omr_score_summary_text")
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "પ્રયાસિત: ${summary.attemptedCount}/${summary.totalQuestions} • સાચા: ${summary.correctCount} • ખોટા: ${summary.incorrectCount} • ખાલી/E: ${summary.unattemptedCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.emerald
                            )
                            Text(
                                text = "કુલ સમય: ${OmrCodecAndScorer.formatDurationClock(elapsedSeconds)} • સરેરાશ: ${avgSecsPerQ}s/પ્રશ્ન",
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.cyan
                            )
                            Text(
                                text = examTimesText,
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.textMuted,
                                modifier = Modifier.testTag("omr_exam_times_text")
                            )

                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { showBulkKeyDialog = true },
                                    modifier = Modifier.weight(1f).testTag("omr_bulk_key_btn")
                                ) {
                                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("બલ્ક Key")
                                }
                                OutlinedButton(
                                    onClick = { editKeyMode = !editKeyMode },
                                    modifier = Modifier.weight(1f).testTag("omr_edit_key_toggle")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (editKeyMode) "Key લૉક" else "Key એડિટ")
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val evaluated = OmrCodecAndScorer.applyEvaluation(
                                            sheet = sheetWithPdf(sheet.copy(elapsedSeconds = elapsedSeconds)),
                                            responses = responses.toMap(),
                                            answerKey = answerKey.toMap(),
                                            flagged = flaggedQuestions,
                                            markEvaluatedIfKeyPresent = true
                                        )
                                        activeSheet = evaluated
                                        onSaveOmrSheet(evaluated, false, "આન્સર કી અને પરિણામ સેવ થયા!") { savedId ->
                                            activeSheet = evaluated.copy(id = savedId)
                                        }
                                        editKeyMode = false
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ext.emerald),
                                    modifier = Modifier.weight(1f).testTag("omr_save_evaluation_btn")
                                ) {
                                    Icon(Icons.Default.Save, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("પરિણામ સેવ", color = Color.Black, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { phase = "SETUP" },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("નવી OMR")
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterPill("બધા (${allQNos.size})", reviewFilter == "ALL", { reviewFilter = "ALL" })
                            FilterPill("ખોટા (${summary.incorrectCount})", reviewFilter == "WRONG", { reviewFilter = "WRONG" }, accentColor = ext.coral)
                            FilterPill("સાચા (${summary.correctCount})", reviewFilter == "CORRECT", { reviewFilter = "CORRECT" }, accentColor = ext.emerald)
                            FilterPill("ખાલી (${summary.unattemptedCount})", reviewFilter == "BLANK", { reviewFilter = "BLANK" })
                            FilterPill("ડાઉટ (${flaggedQuestions.size})", reviewFilter == "FLAGGED", { reviewFilter = "FLAGGED" }, accentColor = ext.gold)
                        }
                    }

                    items(filteredReviewQNos, key = { it }) { qNo ->
                        OmrReviewRowCard(
                            qNo = qNo,
                            options = options,
                            userOption = responses[qNo].orEmpty(),
                            officialKey = answerKey[qNo].orEmpty(),
                            isFlagged = qNo in flaggedQuestions,
                            treatEAsUnattempted = sheet.treatEAsUnattempted,
                            marksPerCorrect = sheet.marksPerCorrect,
                            negativeMarks = sheet.negativeMarksPerWrong,
                            editKeyMode = editKeyMode,
                            onSetOfficialKey = { opt ->
                                if (answerKey[qNo] == opt) {
                                    answerKey.remove(qNo)
                                } else {
                                    answerKey[qNo] = opt
                                }
                            }
                        )
                    }
                }
                    }
                }
            }
        }
    }

    // Clear-all answers (reference prototype's "બધા સાફ" action): removes
    // bubbled answers and dropped marks; bookmarks/flags are kept.
    if (showClearAllConfirm && phase == "FILLING") {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            containerColor = ext.cardElevated,
            title = { Text("બધા જવાબ સાફ કરવા?") },
            text = {
                Text("ભરેલા જવાબો અને છોડેલ (dropped) માર્ક દૂર થશે. બુકમાર્ક/ડાઉટ અને PDF નોંધો રહેશે.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        responses.clear()
                        droppedQuestions = emptySet()
                        showClearAllConfirm = false
                    },
                    modifier = Modifier.testTag("omr_confirm_clear_all_btn")
                ) { Text("સાફ કરો") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearAllConfirm = false },
                    modifier = Modifier.testTag("omr_cancel_clear_all_btn")
                ) { Text("રદ કરો") }
            }
        )
    }

    // Submit confirmation: totals first, submit only on explicit confirm.
    // (The time-up dialog below still submits directly.)
    val confirmSheet = activeSheet
    if (showSubmitConfirm && phase == "FILLING" && confirmSheet != null) {
        val confirmSummary = OmrCodecAndScorer.evaluate(
            confirmSheet, responses.toMap(), answerKey.toMap()
        )
        val confirmFlagged = flaggedQuestions.count {
            it in (confirmSheet.startQuestionNumber until
                (confirmSheet.startQuestionNumber + confirmSheet.questionCount))
        }
        val confirmDropped = droppedQuestions.count {
            it in (confirmSheet.startQuestionNumber until
                (confirmSheet.startQuestionNumber + confirmSheet.questionCount))
        }
        AlertDialog(
            onDismissRequest = { showSubmitConfirm = false },
            containerColor = ext.cardElevated,
            title = { Text("ટેસ્ટ સબમિટ કરો?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "કુલ પ્રશ્નો: ${confirmSummary.totalQuestions}",
                        modifier = Modifier.testTag("omr_submit_confirm_summary")
                    )
                    Text("જવાબ આપેલા: ${confirmSummary.attemptedCount}")
                    Text("ખાલી: ${confirmSummary.unattemptedCount}")
                    Text("છોડેલ: $confirmDropped")
                    Text("Review (ડાઉટ): $confirmFlagged")
                    if (answerKey.isEmpty()) {
                        Text(
                            text = "Answer key હજી ઉપલબ્ધ નથી — સબમિટ પછી Key ઉમેરી શકાશે. સાચા/ખોટા પોતાની રીતે નક્કી થશે નહીં.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.gold
                        )
                    } else {
                        Text("સાચા: ${confirmSummary.correctCount} • ખોટા: ${confirmSummary.incorrectCount}")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSubmitConfirm = false
                        submitFillingToReview()
                    },
                    modifier = Modifier.testTag("omr_confirm_submit_btn")
                ) { Text("સબમિટ કરો") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSubmitConfirm = false },
                    modifier = Modifier.testTag("omr_cancel_submit_btn")
                ) { Text("પાછા જાઓ") }
            }
        )
    }

    // Question → page mapping editor: anchors like "1=1, 26=3" (question =
    // 1-based page), with one-tap auto-detect for text-layer PDFs.
    val mapSheet = activeSheet
    if (showPageMapDialog && mapSheet != null && mapSheet.pdfPageCount > 0) {
        val allMapQNos = (mapSheet.startQuestionNumber until
            (mapSheet.startQuestionNumber + mapSheet.questionCount)).toList()
        val parsedAnchors = remember(pageMapDraftText, mapSheet.pdfPageCount) {
            OmrPdfPractice.parseQuestionPageMapText(pageMapDraftText, mapSheet.pdfPageCount)
        }
        val expandedPreview = remember(parsedAnchors, allMapQNos) {
            OmrPdfPractice.expandQuestionPageMap(parsedAnchors, allMapQNos)
        }
        AlertDialog(
            onDismissRequest = { showPageMapDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("પ્રશ્ન → પાનું મેપિંગ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Format: 1=1, 26=3, 51=5 (પ્રશ્ન = પાનું નંબર). ખાલી રાખીને લાગુ કરશો તો mapping સાફ થશે.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted
                    )
                    OutlinedTextField(
                        value = pageMapDraftText,
                        onValueChange = {
                            pageMapDraftText = it
                            pageMapStatusText = ""
                        },
                        label = { Text("Anchors") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("omr_page_map_input")
                    )
                    Text(
                        text = when {
                            pageMapDraftText.isBlank() -> "Mapping નથી"
                            parsedAnchors.isEmpty() -> "⚠ Format સમજાયું નહીં"
                            else -> "✓ ${expandedPreview.size} પ્રશ્નો mapped"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (parsedAnchors.isNotEmpty()) ext.emerald else ext.textMuted,
                        modifier = Modifier.testTag("omr_page_map_preview")
                    )
                    if (pageMapStatusText.isNotBlank()) {
                        Text(
                            text = pageMapStatusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.gold
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            pageMapDetectBusy = true
                            pageMapStatusText = ""
                            scope.launch {
                                val det = OmrPdfPractice.detectQuestionsFromPdf(
                                    pdfContext, File(mapSheet.pdfFilePath)
                                )
                                pageMapDetectBusy = false
                                if (det != null) {
                                    pageMapDraftText = OmrPdfPractice.questionPageMapToAnchorText(det.pageByQuestion)
                                    val detEnd = det.startQuestionNumber + det.questionCount - 1
                                    pageMapStatusText =
                                        "✓ ${det.questionCount} પ્રશ્નો ઓળખાયા (${det.startQuestionNumber}–$detEnd)"
                                } else {
                                    pageMapStatusText =
                                        "⚠ આ PDF માંથી પ્રશ્નો વિશ્વાસપૂર્વક ન મળ્યા (scanned PDF?). Anchors મેન્યુઅલી લખો."
                                }
                            }
                        },
                        enabled = !pageMapDetectBusy,
                        modifier = Modifier.testTag("omr_page_map_auto_btn")
                    ) {
                        Text(if (pageMapDetectBusy) "શોધાય છે…" else "🔍 Auto-detect")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        applyPdfQuestionPageMap(expandedPreview)
                        showPageMapDialog = false
                    },
                    enabled = pageMapDraftText.isBlank() || parsedAnchors.isNotEmpty(),
                    modifier = Modifier.testTag("omr_page_map_apply_btn")
                ) { Text("લાગુ કરો") }
            },
            dismissButton = {
                TextButton(onClick = { showPageMapDialog = false }) { Text("રદ કરો") }
            }
        )
    }

    if (showTimeUpDialog) {
        AlertDialog(
            onDismissRequest = { showTimeUpDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("સમય પૂર્ણ થયો!") },
            text = { Text("સેટ કરેલો OMR સમય પૂર્ણ થયો છે. તમે હમણાં જ OMR સબમિટ કરી શકો છો અથવા વધારાનો સમય લઈ શકો છો.") },
            confirmButton = {
                Button(onClick = {
                    showTimeUpDialog = false
                    submitFillingToReview()
                }) { Text("હમણાં સબમિટ કરો") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showTimeUpDialog = false
                    isTimerPaused = false
                }) { Text("વધારાનો સમય લો") }
            }
        )
    }

    val currentSheet = activeSheet
    if (showBulkKeyDialog && currentSheet != null) {
        BulkAnswerKeyDialog(
            startNo = currentSheet.startQuestionNumber,
            questionCount = currentSheet.questionCount,
            includeOptionE = currentSheet.includeOptionE,
            onDismiss = { showBulkKeyDialog = false },
            onApplyKey = { parsed ->
                answerKey.putAll(parsed)
                val evaluated = OmrCodecAndScorer.applyEvaluation(
                    sheet = sheetWithPdf(currentSheet.copy(elapsedSeconds = elapsedSeconds)),
                    responses = responses.toMap(),
                    answerKey = answerKey.toMap(),
                    flagged = flaggedQuestions,
                    markEvaluatedIfKeyPresent = true
                )
                activeSheet = evaluated
                onSaveOmrSheet(evaluated, false, "${parsed.size} આન્સર કી લાગુ થઈ!") { savedId ->
                    activeSheet = evaluated.copy(id = savedId)
                }
                showBulkKeyDialog = false
                editKeyMode = false
            }
        )
    }
}

/** Equal-width tool pill on the dark-green exam top bar (reference layout). */
@Composable
private fun ExamTopPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .heightIn(min = 36.dp)
            .background(if (selected) Color(0xFF042A1F) else Color.Transparent, shape)
            .border(1.dp, Color(0xFF5E9E7C), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
