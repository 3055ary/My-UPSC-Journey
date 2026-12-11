package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.LatestQuestionAttemptRow
import com.example.data.db.MicrothemeEntity
import com.example.data.db.OmrSheetEntity
import com.example.data.db.PracticeSessionEntity
import com.example.data.db.PyqImportReportEntity
import com.example.data.db.PyqLinkEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.SubjectEntity
import com.example.data.db.UserQuestionResponseEntity
import com.example.data.pdf.ExtractedPyqCandidate
import com.example.data.pdf.PdfExtractionPreviewResult
import com.example.data.pdf.PyqPdfImporter
import com.example.data.repository.AppRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PyqModuleUiState(
    val subjects: List<SubjectEntity> = emptyList(),
    val microthemes: List<MicrothemeEntity> = emptyList(),
    val questions: List<PyqQuestionEntity> = emptyList(),
    val questionMicrothemeLinks: List<QuestionMicrothemeCrossRef> = emptyList(),
    val pyqLinks: List<PyqLinkEntity> = emptyList(),
    val importReports: List<PyqImportReportEntity> = emptyList(),
    val practiceSessions: List<PracticeSessionEntity> = emptyList(),
    val allResponses: List<UserQuestionResponseEntity> = emptyList(),
    val latestAttemptMap: Map<Long, LatestQuestionAttemptRow> = emptyMap(),
    val omrSheets: List<OmrSheetEntity> = emptyList(),
    val pdfImportProgress: Pair<Int, Int>? = null,
    val pdfPreview: PdfExtractionPreviewResult? = null,
    val lastReport: PyqImportReportEntity? = null,
    val statusMessage: String? = null
)

class PyqAndPracticeViewModel(
    private val app: Application,
    private val repository: AppRepository
) : ViewModel() {

    private val importer = PyqPdfImporter(app)
    private val importProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    private val previewState = MutableStateFlow<PdfExtractionPreviewResult?>(null)
    private val lastReportState = MutableStateFlow<PyqImportReportEntity?>(null)
    private val statusMsg = MutableStateFlow<String?>(null)

    private val dbFlowA = combine(
        repository.subjectsFlow,
        repository.microthemesFlow,
        repository.pyqQuestionsFlow,
        repository.questionMicrothemeLinksFlow,
        repository.pyqLinksFlow
    ) { s, m, q, qm, links -> P5(s, m, q, qm, links) }

    private val dbFlowB = combine(
        repository.pyqImportReportsFlow,
        repository.practiceSessionsFlow,
        repository.allResponsesFlow,
        repository.latestAttemptStatusFlow,
        repository.omrSheetsFlow
    ) { rep, sess, resp, latest, omrs -> P5(rep, sess, resp, latest, omrs) }

    private val localImportFlow = combine(
        importProgress,
        previewState,
        lastReportState,
        statusMsg
    ) { prog, prev, rep, msg -> P4(prog, prev, rep, msg) }

    val uiState: StateFlow<PyqModuleUiState> = combine(dbFlowA, dbFlowB, localImportFlow) { a, b, l ->
        PyqModuleUiState(
            subjects = a.a,
            microthemes = a.b,
            questions = a.c,
            questionMicrothemeLinks = a.d,
            pyqLinks = a.e,
            importReports = b.a,
            practiceSessions = b.b,
            allResponses = b.c,
            latestAttemptMap = b.d.associateBy { it.questionId },
            omrSheets = b.e,
            pdfImportProgress = l.a,
            pdfPreview = l.b,
            lastReport = l.c,
            statusMessage = l.d
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PyqModuleUiState()
    )

    fun clearStatus() { statusMsg.value = null }

    fun extractPdfForPreview(uri: Uri, startPage: Int, maxPages: Int, useOcrFallback: Boolean) = viewModelScope.launch {
        lastReportState.value = null
        importProgress.value = 0 to maxPages
        runCatching {
            importer.extractFromPdfUri(
                uri = uri,
                subjects = uiState.value.subjects,
                startPage = startPage,
                maxPages = maxPages,
                preferOcrFallback = useOcrFallback,
                onProgress = { cur, tot -> importProgress.value = cur to tot }
            )
        }.onSuccess { result ->
            previewState.value = result
            importProgress.value = null
            statusMsg.value = "${result.candidates.size} પ્રશ્નો મળ્યા (${result.totalPagesScanned} પૃષ્ઠો)"
        }.onFailure { err ->
            importProgress.value = null
            statusMsg.value = "PDF નિષ્કર્ષણ નિષ્ફળ: ${err.message}"
        }
    }

    fun updateCandidate(updated: ExtractedPyqCandidate) {
        val current = previewState.value ?: return
        previewState.value = current.copy(
            candidates = current.candidates.map { if (it.tempId == updated.tempId) updated else it }
        )
    }

    fun approveAndImportPreview() = viewModelScope.launch {
        val preview = previewState.value ?: return@launch
        val approved = preview.candidates.filter { it.selected && it.questionText.isNotBlank() }
        val toSave = approved.map { c ->
            val entity = PyqQuestionEntity(
                questionText = c.questionText.trim(),
                optionA = c.optionA.trim(),
                optionB = c.optionB.trim(),
                optionC = c.optionC.trim(),
                optionD = c.optionD.trim(),
                correctOption = c.correctOption.trim(),
                explanation = c.explanation.trim(),
                examYear = c.examYear,
                subjectId = c.suggestedSubjectId,
                sourcePdfName = c.sourcePdfName,
                sourcePageNumber = c.sourcePageNumber,
                verificationStatus = c.verificationStatus,
                needsReview = c.verificationStatus != "VERIFIED",
                contentHash = repository.computeQuestionHash(c.questionText, c.optionA, c.optionB)
            )
            entity to emptyList<Long>()
        }

        val report = repository.importValidatedPyqs(
            questionsWithMicrothemes = toSave,
            sourcePdfName = preview.sourcePdfName,
            totalDetected = preview.candidates.size,
            requiringReview = preview.requiringReviewCount,
            failedPagesCsv = preview.failedPages.joinToString(",")
        )
        lastReportState.value = report
        previewState.value = null
        statusMsg.value = "${report.importedCount} પ્રશ્નો PYQ બેંકમાં સફળતાપૂર્વક ઉમેરાયા!"
    }

    fun discardPreview() {
        previewState.value = null
    }

    fun updateQuestion(question: PyqQuestionEntity) = viewModelScope.launch {
        repository.updateQuestion(question)
    }

    fun linkQuestionToMicrotheme(questionId: Long, microthemeId: Long) = viewModelScope.launch {
        repository.linkQuestionToMicrotheme(questionId, microthemeId)
    }

    fun unlinkQuestionFromMicrotheme(questionId: Long, microthemeId: Long) = viewModelScope.launch {
        repository.unlinkQuestionFromMicrotheme(questionId, microthemeId)
    }

    fun createPyqLink(sourceId: Long, targetId: Long, type: String, note: String) = viewModelScope.launch {
        val ok = repository.createPyqLink(sourceId, targetId, type, note)
        statusMsg.value = if (ok) "PYQ જોડાણ સફળતાપૂર્વક સાચવાયું!" else "આ જોડાણ પહેલેથી જ મોજૂદ છે અથવા માન્ય નથી."
    }

    fun updatePyqLink(link: PyqLinkEntity) = viewModelScope.launch {
        repository.updatePyqLink(link)
    }

    fun deletePyqLink(link: PyqLinkEntity) = viewModelScope.launch {
        repository.deletePyqLink(link)
    }

    fun submitPracticeSession(
        title: String,
        mode: String,
        subjectFilterId: Long?,
        microthemeFilterId: Long?,
        yearFilter: Int?,
        questions: List<PyqQuestionEntity>,
        selectedOptions: Map<Long, String>,
        markedForReview: Set<Long>,
        durationSeconds: Long,
        startedAt: Long,
        onSaved: (Long) -> Unit
    ) = viewModelScope.launch {
        val id = repository.savePracticeSession(
            title = title,
            mode = mode,
            subjectFilterId = subjectFilterId,
            microthemeFilterId = microthemeFilterId,
            yearFilter = yearFilter,
            questions = questions,
            selectedOptions = selectedOptions,
            markedForReview = markedForReview,
            durationSeconds = durationSeconds,
            startedAt = startedAt
        )
        onSaved(id)
    }

    fun saveOmrSheet(
        sheet: OmrSheetEntity,
        logStudyTime: Boolean = false,
        statusNotice: String? = null,
        onSaved: (Long) -> Unit = {}
    ) = viewModelScope.launch {
        val savedId = repository.upsertOmrSheet(sheet, logStudyTime)
        if (!statusNotice.isNullOrBlank()) {
            statusMsg.value = statusNotice
        }
        onSaved(savedId)
    }

    fun deleteOmrSheet(sheet: OmrSheetEntity) = viewModelScope.launch {
        repository.deleteOmrSheet(sheet)
        statusMsg.value = "OMR શીટ કાઢી નાખી"
    }
}

private data class P5<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
private data class P4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
