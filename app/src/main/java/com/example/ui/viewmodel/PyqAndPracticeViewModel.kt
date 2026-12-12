package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.GeminiImportService
import com.example.data.db.ImportJobEntity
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
import com.example.data.export.ExportedResultSummary
import com.example.data.export.PyqResultExporter
import com.example.data.importengine.ExtractionMode
import com.example.data.importengine.ImportProgressState
import com.example.data.importengine.ImportSourceDescriptor
import com.example.data.importengine.InputLanguage
import com.example.data.importengine.MediaStorageAndBitmapUtils
import com.example.data.importengine.OutputLanguage
import com.example.data.importengine.UnifiedImportEngine
import com.example.data.importengine.UnifiedPyqDraft
import com.example.data.pdf.ExtractedPyqCandidate
import com.example.data.pdf.PdfExtractionPreviewResult
import com.example.data.pdf.PyqPdfImporter
import com.example.data.repository.AppRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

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
    val statusMessage: String? = null,
    // Unified Multilingual Import Engine State
    val stagedSources: List<ImportSourceDescriptor> = emptyList(),
    val extractionMode: ExtractionMode = ExtractionMode.AUTO,
    val inputLanguage: InputLanguage = InputLanguage.AUTO_DETECT,
    val outputLanguage: OutputLanguage = OutputLanguage.ORIGINAL,
    val fullPdf: Boolean = false,
    val pageStart: Int = 1,
    val pageEnd: Int = 10,
    val unifiedProgress: ImportProgressState = ImportProgressState(),
    val unifiedDrafts: List<UnifiedPyqDraft> = emptyList(),
    val recoverableJob: ImportJobEntity? = null
)

private data class PyqImportConfig(
    val mode: ExtractionMode = ExtractionMode.AUTO,
    val inputLang: InputLanguage = InputLanguage.AUTO_DETECT,
    val outputLang: OutputLanguage = OutputLanguage.ORIGINAL,
    val fullPdf: Boolean = false,
    val pageStart: Int = 1,
    val pageEnd: Int = 10
)

class PyqAndPracticeViewModel(
    private val app: Application,
    private val repository: AppRepository
) : ViewModel() {

    private val importer = PyqPdfImporter(app)
    private val geminiService = GeminiImportService()
    private val unifiedEngine = UnifiedImportEngine(app, geminiService)
    private val jsonCodec = Json { ignoreUnknownKeys = true }

    private val importProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    private val previewState = MutableStateFlow<PdfExtractionPreviewResult?>(null)
    private val lastReportState = MutableStateFlow<PyqImportReportEntity?>(null)
    private val statusMsg = MutableStateFlow<String?>(null)

    private val stagedSourcesFlow = MutableStateFlow<List<ImportSourceDescriptor>>(emptyList())
    private val importConfigFlow = MutableStateFlow(PyqImportConfig())
    private val unifiedProgressFlow = MutableStateFlow(ImportProgressState())
    private val unifiedDraftsFlow = MutableStateFlow<List<UnifiedPyqDraft>>(emptyList())
    private val recoverableJobFlow = MutableStateFlow<ImportJobEntity?>(null)

    private var activeImportJob: Job? = null
    @Volatile
    private var pauseRequested = false

    init {
        viewModelScope.launch {
            recoverableJobFlow.value = repository.getLatestRecoverableImportJob("PYQ")
        }
    }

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

    private val unifiedImportFlow = combine(
        stagedSourcesFlow,
        importConfigFlow,
        unifiedProgressFlow,
        unifiedDraftsFlow,
        recoverableJobFlow
    ) { srcs, cfg, prog, drafts, rec -> P5(srcs, cfg, prog, drafts, rec) }

    val uiState: StateFlow<PyqModuleUiState> = combine(dbFlowA, dbFlowB, localImportFlow, unifiedImportFlow) { a, b, l, u ->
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
            statusMessage = l.d,
            stagedSources = u.a,
            extractionMode = u.b.mode,
            inputLanguage = u.b.inputLang,
            outputLanguage = u.b.outputLang,
            fullPdf = u.b.fullPdf,
            pageStart = u.b.pageStart,
            pageEnd = u.b.pageEnd,
            unifiedProgress = u.c,
            unifiedDrafts = u.d,
            recoverableJob = u.e
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PyqModuleUiState()
    )

    fun clearStatus() { statusMsg.value = null }

    // --- Unified Multi-Source PYQ Import ---
    fun addSourceUris(uris: List<Uri>) = viewModelScope.launch {
        val descriptors = unifiedEngine.buildDescriptors(uris)
        if (descriptors.isEmpty()) {
            statusMsg.value = "પસંદ કરેલ ફાઇલો વાંચી શકાઈ નહીં"
            return@launch
        }
        stagedSourcesFlow.value = stagedSourcesFlow.value + descriptors
        val maxPdfPages = stagedSourcesFlow.value.filter { it.isPdf }.maxOfOrNull { it.pageCount }
        if (maxPdfPages != null && importConfigFlow.value.pageEnd > maxPdfPages) {
            importConfigFlow.value = importConfigFlow.value.copy(pageEnd = maxPdfPages.coerceAtLeast(1))
        }
    }

    fun addCameraCapture(file: File, displayName: String) = viewModelScope.launch {
        val localPath = MediaStorageAndBitmapUtils.copyFileToLocalMedia(app, file, "cam") ?: return@launch
        val descriptor = ImportSourceDescriptor(
            id = UUID.randomUUID().toString().take(8),
            uriString = Uri.fromFile(File(localPath)).toString(),
            displayName = displayName,
            isPdf = false,
            pageCount = 1,
            localMediaPath = localPath
        )
        stagedSourcesFlow.value = stagedSourcesFlow.value + descriptor
    }

    fun removeStagedSource(id: String) {
        stagedSourcesFlow.value = stagedSourcesFlow.value.filterNot { it.id == id }
    }

    fun updateImportConfig(
        mode: ExtractionMode,
        inputLang: InputLanguage,
        outputLang: OutputLanguage,
        fullPdf: Boolean,
        pageStart: Int,
        pageEnd: Int
    ) {
        importConfigFlow.value = PyqImportConfig(mode, inputLang, outputLang, fullPdf, pageStart, pageEnd)
    }

    fun startUnifiedPyqImport() {
        val sources = stagedSourcesFlow.value
        if (sources.isEmpty()) return
        val cfg = importConfigFlow.value
        unifiedDraftsFlow.value = emptyList()
        lastReportState.value = null
        launchPageWorker(sources, cfg, startFromIndex = 0, existingJobId = 0L, initialDrafts = emptyList())
    }

    fun pauseUnifiedImport() {
        pauseRequested = true
        statusMsg.value = "ચાલુ પૃષ્ઠ પૂર્ણ થયા પછી પ્રક્રિયા થોભાવવામાં આવશે..."
    }

    fun resumeUnifiedImport() {
        val jobEntity = recoverableJobFlow.value
        if (jobEntity != null && !unifiedProgressFlow.value.isPaused) {
            val sources = runCatching {
                jsonCodec.decodeFromString<List<ImportSourceDescriptor>>(jobEntity.sourceDescriptorsJson)
            }.getOrDefault(emptyList())
            if (sources.isEmpty()) {
                discardRecoverableJob()
                return
            }
            val restoredDrafts = runCatching {
                jsonCodec.decodeFromString<List<UnifiedPyqDraft>>(jobEntity.stagedPreviewJson)
            }.getOrDefault(emptyList())
            val cfg = PyqImportConfig(
                mode = runCatching { ExtractionMode.valueOf(jobEntity.extractionMode) }.getOrDefault(ExtractionMode.AUTO),
                inputLang = InputLanguage.entries.find { it.code == jobEntity.inputLanguage } ?: InputLanguage.AUTO_DETECT,
                outputLang = OutputLanguage.entries.find { it.code == jobEntity.outputLanguage } ?: OutputLanguage.ORIGINAL,
                fullPdf = jobEntity.pageRangeEnd == 0,
                pageStart = jobEntity.pageRangeStart,
                pageEnd = if (jobEntity.pageRangeEnd > 0) jobEntity.pageRangeEnd else 10
            )
            stagedSourcesFlow.value = sources
            importConfigFlow.value = cfg
            unifiedDraftsFlow.value = restoredDrafts
            launchPageWorker(
                sources = sources,
                cfg = cfg,
                startFromIndex = jobEntity.completedPages,
                existingJobId = jobEntity.id,
                initialDrafts = restoredDrafts
            )
        } else {
            // Resume from in-memory pause state
            val prog = unifiedProgressFlow.value
            val sources = stagedSourcesFlow.value
            val cfg = importConfigFlow.value
            if (sources.isNotEmpty()) {
                launchPageWorker(
                    sources = sources,
                    cfg = cfg,
                    startFromIndex = prog.completedPages,
                    existingJobId = prog.jobId,
                    initialDrafts = unifiedDraftsFlow.value
                )
            }
        }
    }

    fun cancelUnifiedImport() {
        pauseRequested = false
        activeImportJob?.cancel()
        activeImportJob = null
        viewModelScope.launch {
            recoverableJobFlow.value?.let { repository.deleteImportJob(it) }
            recoverableJobFlow.value = null
        }
        unifiedProgressFlow.value = ImportProgressState(isCancelled = true, statusMessage = "ઇમ્પોર્ટ રદ કર્યું")
    }

    fun discardRecoverableJob() = viewModelScope.launch {
        recoverableJobFlow.value?.let { repository.deleteImportJob(it) }
        recoverableJobFlow.value = null
    }

    private fun launchPageWorker(
        sources: List<ImportSourceDescriptor>,
        cfg: PyqImportConfig,
        startFromIndex: Int,
        existingJobId: Long,
        initialDrafts: List<UnifiedPyqDraft>
    ) {
        activeImportJob?.cancel()
        pauseRequested = false

        val pageTasks = mutableListOf<Pair<ImportSourceDescriptor, Int>>()
        sources.forEach { src ->
            if (src.isPdf) {
                val start = if (cfg.fullPdf) 1 else cfg.pageStart.coerceIn(1, src.pageCount)
                val end = if (cfg.fullPdf) src.pageCount else cfg.pageEnd.coerceIn(start, src.pageCount)
                for (p in start..end) pageTasks.add(src to p)
            } else {
                pageTasks.add(src to 1)
            }
        }

        if (pageTasks.isEmpty()) return

        activeImportJob = viewModelScope.launch {
            val summaryName = sources.joinToString(", ") { it.displayName }.take(120)
            var dbJobId = existingJobId
            if (dbJobId == 0L) {
                dbJobId = repository.upsertImportJob(
                    ImportJobEntity(
                        importTarget = "PYQ",
                        extractionMode = cfg.mode.name,
                        inputLanguage = cfg.inputLang.code,
                        outputLanguage = cfg.outputLang.code,
                        sourceSummary = summaryName,
                        sourceDescriptorsJson = jsonCodec.encodeToString(sources),
                        pageRangeStart = cfg.pageStart,
                        pageRangeEnd = if (cfg.fullPdf) 0 else cfg.pageEnd,
                        totalPages = pageTasks.size,
                        completedPages = startFromIndex,
                        status = "RUNNING",
                        stagedPreviewJson = jsonCodec.encodeToString(initialDrafts)
                    )
                )
            }

            val accumulated = initialDrafts.toMutableList()
            val failedPages = mutableListOf<String>()
            val subjects = uiState.value.subjects
            val microthemes = uiState.value.microthemes
            val existingHashes = uiState.value.questions.map { it.contentHash }.toSet()

            for (idx in startFromIndex until pageTasks.size) {
                if (pauseRequested) {
                    val pausedEntity = ImportJobEntity(
                        id = dbJobId,
                        importTarget = "PYQ",
                        extractionMode = cfg.mode.name,
                        inputLanguage = cfg.inputLang.code,
                        outputLanguage = cfg.outputLang.code,
                        sourceSummary = summaryName,
                        sourceDescriptorsJson = jsonCodec.encodeToString(sources),
                        pageRangeStart = cfg.pageStart,
                        pageRangeEnd = if (cfg.fullPdf) 0 else cfg.pageEnd,
                        totalPages = pageTasks.size,
                        completedPages = idx,
                        status = "PAUSED",
                        stagedPreviewJson = jsonCodec.encodeToString(accumulated.toList())
                    )
                    repository.upsertImportJob(pausedEntity)
                    recoverableJobFlow.value = pausedEntity
                    unifiedProgressFlow.value = ImportProgressState(
                        jobId = dbJobId,
                        isRunning = false,
                        isPaused = true,
                        totalPages = pageTasks.size,
                        completedPages = idx,
                        canResume = true,
                        failedPages = failedPages.toList(),
                        statusMessage = "પૃષ્ઠ $idx/${pageTasks.size} પર થોભાવેલ"
                    )
                    return@launch
                }

                val (src, pageNum) = pageTasks[idx]
                unifiedProgressFlow.value = ImportProgressState(
                    jobId = dbJobId,
                    isRunning = true,
                    totalPages = pageTasks.size,
                    completedPages = idx,
                    currentFileName = src.displayName,
                    currentPageNumber = pageNum,
                    failedPages = failedPages.toList(),
                    statusMessage = "વિશ્લેષણ ચાલુ છે..."
                )

                try {
                    val pageDrafts = unifiedEngine.processSingleSourcePageForPyq(
                        descriptor = src,
                        pageNumber = pageNum,
                        mode = cfg.mode,
                        inputLang = cfg.inputLang,
                        outputLang = cfg.outputLang,
                        subjects = subjects,
                        microthemes = microthemes,
                        existingHashes = existingHashes
                    )
                    accumulated.addAll(pageDrafts)
                    unifiedDraftsFlow.value = accumulated.toList()

                    val checkpoint = ImportJobEntity(
                        id = dbJobId,
                        importTarget = "PYQ",
                        extractionMode = cfg.mode.name,
                        inputLanguage = cfg.inputLang.code,
                        outputLanguage = cfg.outputLang.code,
                        sourceSummary = summaryName,
                        sourceDescriptorsJson = jsonCodec.encodeToString(sources),
                        pageRangeStart = cfg.pageStart,
                        pageRangeEnd = if (cfg.fullPdf) 0 else cfg.pageEnd,
                        totalPages = pageTasks.size,
                        completedPages = idx + 1,
                        status = "RUNNING",
                        stagedPreviewJson = jsonCodec.encodeToString(accumulated.toList())
                    )
                    repository.upsertImportJob(checkpoint)
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    failedPages.add("${src.displayName} p.$pageNum")
                    unifiedProgressFlow.value = unifiedProgressFlow.value.copy(
                        errorMessage = "${src.displayName} p.$pageNum: ${e.message}",
                        failedPages = failedPages.toList()
                    )
                }
            }

            val completedEntity = ImportJobEntity(
                id = dbJobId,
                importTarget = "PYQ",
                extractionMode = cfg.mode.name,
                inputLanguage = cfg.inputLang.code,
                outputLanguage = cfg.outputLang.code,
                sourceSummary = summaryName,
                sourceDescriptorsJson = jsonCodec.encodeToString(sources),
                pageRangeStart = cfg.pageStart,
                pageRangeEnd = if (cfg.fullPdf) 0 else cfg.pageEnd,
                totalPages = pageTasks.size,
                completedPages = pageTasks.size,
                status = "COMPLETED",
                stagedPreviewJson = jsonCodec.encodeToString(accumulated.toList())
            )
            repository.upsertImportJob(completedEntity)
            recoverableJobFlow.value = null

            val dupCount = accumulated.count { it.isDuplicate }
            unifiedProgressFlow.value = ImportProgressState(
                jobId = dbJobId,
                isRunning = false,
                totalPages = pageTasks.size,
                completedPages = pageTasks.size,
                failedPages = failedPages.toList(),
                duplicateCount = dupCount,
                statusMessage = "${accumulated.size} પ્રશ્નો પૂર્વાવલોકન માટે તૈયાર ($dupCount ડુપ્લિકેટ)"
            )
            statusMsg.value = "${accumulated.size} પ્રશ્નો પૂર્વાવલોકન માટે તૈયાર છે — ચકાસીને મંજૂર કરો."
        }
    }

    fun updateUnifiedDraft(updated: UnifiedPyqDraft) {
        unifiedDraftsFlow.value = unifiedDraftsFlow.value.map {
            if (it.tempId == updated.tempId) updated else it
        }
    }

    fun removeUnifiedDraft(tempId: String) {
        unifiedDraftsFlow.value = unifiedDraftsFlow.value.filterNot { it.tempId == tempId }
    }

    fun recheckDraftWithMode(tempId: String, mode: ExtractionMode) = viewModelScope.launch {
        val draft = unifiedDraftsFlow.value.find { it.tempId == tempId } ?: return@launch
        if (draft.previewImagePath.isBlank()) {
            statusMsg.value = "પુનઃચકાસણી માટે મૂળ પૃષ્ઠ છબી ઉપલબ્ધ નથી."
            return@launch
        }
        statusMsg.value = "ફરીથી ${mode.labelGu} દ્વારા ચકાસાઈ રહ્યું છે..."
        val subjects = uiState.value.subjects
        val microthemes = uiState.value.microthemes
        val inputLang = InputLanguage.entries.find { it.code == draft.originalLanguage } ?: InputLanguage.AUTO_DETECT
        val outputLang = OutputLanguage.entries.find { it.code == draft.outputLanguage } ?: OutputLanguage.ORIGINAL

        runCatching {
            withContext(Dispatchers.IO) {
                if (mode == ExtractionMode.WITHOUT_OCR) {
                    val bmp = MediaStorageAndBitmapUtils.loadBitmapForAi(draft.previewImagePath)
                        ?: error("ઇમેજ લોડ થઈ શકી નહીં")
                    try {
                        geminiService.extractPyqsFromPageImage(
                            bitmap = bmp,
                            pageNumber = draft.sourcePageNumber,
                            sourceName = draft.sourcePdfName,
                            mode = ExtractionMode.WITHOUT_OCR,
                            inputLang = inputLang,
                            outputLang = outputLang,
                            subjects = subjects,
                            microthemes = microthemes,
                            previewImagePath = draft.previewImagePath
                        )
                    } finally {
                        bmp.recycle()
                    }
                } else {
                    val ocrText = unifiedEngine.runMlKitOcrOnImagePath(draft.previewImagePath)
                    if (ocrText.isBlank()) {
                        emptyList()
                    } else {
                        val localFallback = UnifiedImportEngine.parsePyqsLocallyFromText(
                            rawText = ocrText,
                            pageNumber = draft.sourcePageNumber,
                            sourceName = draft.sourcePdfName,
                            mode = ExtractionMode.OCR,
                            outputLang = outputLang,
                            subjects = subjects,
                            microthemes = microthemes,
                            previewImagePath = draft.previewImagePath
                        )
                        runCatching {
                            geminiService.extractPyqsFromOcrText(
                                rawSourceText = ocrText,
                                pageNumber = draft.sourcePageNumber,
                                sourceName = draft.sourcePdfName,
                                mode = ExtractionMode.OCR,
                                inputLang = inputLang,
                                outputLang = outputLang,
                                subjects = subjects,
                                microthemes = microthemes,
                                previewImagePath = draft.previewImagePath
                            ).ifEmpty { localFallback }
                        }.getOrElse { localFallback }
                    }
                }
            }
        }.onSuccess { refreshed ->
            if (refreshed.isNotEmpty()) {
                val matched = refreshed.find {
                    draft.questionNumber.isNotBlank() && it.questionNumber == draft.questionNumber
                } ?: refreshed.first()
                val best = matched.copy(
                    tempId = draft.tempId,
                    attachedImagePaths = draft.attachedImagePaths.ifEmpty { matched.attachedImagePaths }
                )
                updateUnifiedDraft(best)
                statusMsg.value = "પૃષ્ઠ #${draft.sourcePageNumber} પુનઃચકાસાઈ ગયું!"
            } else {
                statusMsg.value = "પુનઃચકાસણીમાં નવો પ્રશ્ન મળ્યો નહીં."
            }
        }.onFailure { err ->
            statusMsg.value = "પુનઃચકાસણી નિષ્ફળ: ${err.message}"
        }
    }

    fun changeDraftLanguage(tempId: String, targetLang: OutputLanguage) = viewModelScope.launch {
        val draft = unifiedDraftsFlow.value.find { it.tempId == tempId } ?: return@launch
        if (targetLang == OutputLanguage.ORIGINAL) {
            updateUnifiedDraft(
                draft.copy(
                    outputLanguage = OutputLanguage.ORIGINAL.code,
                    questionText = draft.originalText.ifBlank { draft.questionText }
                )
            )
            return@launch
        }
        statusMsg.value = "${targetLang.label} માં ભાષાંતર થઈ રહ્યું છે..."
        val srcText = draft.originalText.ifBlank {
            "${draft.questionText}\n(A) ${draft.optionA}\n(B) ${draft.optionB}\n(C) ${draft.optionC}\n(D) ${draft.optionD}"
        }
        runCatching {
            withContext(Dispatchers.IO) {
                geminiService.extractPyqsFromOcrText(
                    rawSourceText = srcText,
                    pageNumber = draft.sourcePageNumber,
                    sourceName = draft.sourcePdfName,
                    mode = runCatching { ExtractionMode.valueOf(draft.extractionMode) }.getOrDefault(ExtractionMode.AUTO),
                    inputLang = InputLanguage.entries.find { it.code == draft.originalLanguage } ?: InputLanguage.AUTO_DETECT,
                    outputLang = targetLang,
                    subjects = uiState.value.subjects,
                    microthemes = uiState.value.microthemes,
                    previewImagePath = draft.previewImagePath
                )
            }
        }.onSuccess { list ->
            val translated = list.firstOrNull()
            if (translated != null) {
                updateUnifiedDraft(
                    draft.copy(
                        questionText = translated.questionText,
                        optionA = translated.optionA.ifBlank { draft.optionA },
                        optionB = translated.optionB.ifBlank { draft.optionB },
                        optionC = translated.optionC.ifBlank { draft.optionC },
                        optionD = translated.optionD.ifBlank { draft.optionD },
                        explanation = translated.explanation.ifBlank { draft.explanation },
                        outputLanguage = targetLang.code,
                        translatedText = translated.questionText
                    )
                )
            }
        }.onFailure { err ->
            statusMsg.value = "ભાષાંતર નિષ્ફળ: ${err.message}"
        }
    }

    fun addAttachmentImagesToDraft(tempId: String, uris: List<Uri>) = viewModelScope.launch {
        val draft = unifiedDraftsFlow.value.find { it.tempId == tempId } ?: return@launch
        val savedPaths = uris.mapNotNull { MediaStorageAndBitmapUtils.copyImageUriToLocalFile(app, it, "pyq_att") }
        if (savedPaths.isNotEmpty()) {
            updateUnifiedDraft(draft.copy(attachedImagePaths = draft.attachedImagePaths + savedPaths))
        }
    }

    fun addCameraImageToDraft(tempId: String, file: File) = viewModelScope.launch {
        val draft = unifiedDraftsFlow.value.find { it.tempId == tempId } ?: return@launch
        val savedPath = MediaStorageAndBitmapUtils.copyFileToLocalMedia(app, file, "pyq_cam") ?: return@launch
        updateUnifiedDraft(draft.copy(attachedImagePaths = draft.attachedImagePaths + savedPath))
    }

    fun approveAndSaveUnifiedPyqs(selectedOnly: Boolean = true) = viewModelScope.launch {
        val drafts = unifiedDraftsFlow.value
        val toImport = if (selectedOnly) drafts.filter { it.selected && it.questionText.isNotBlank() } else drafts.filter { it.questionText.isNotBlank() }
        if (toImport.isEmpty()) {
            statusMsg.value = "સેવ કરવા માટે ઓછામાં ઓછો એક પ્રશ્ન પસંદ કરો."
            return@launch
        }
        val mapped = toImport.map { d ->
            val effectiveCorrect = d.officialAnswerOption.ifBlank { "" }
            val status = when {
                d.needsReview || d.verificationStatus == "NEEDS_REVIEW" -> "NEEDS_REVIEW"
                effectiveCorrect.isBlank() -> "NOT_VERIFIED"
                else -> "VERIFIED"
            }
            val entity = PyqQuestionEntity(
                questionText = d.questionText.trim(),
                optionA = d.optionA.trim(),
                optionB = d.optionB.trim(),
                optionC = d.optionC.trim(),
                optionD = d.optionD.trim(),
                correctOption = effectiveCorrect,
                explanation = d.explanation.trim(),
                examYear = d.examYear,
                subjectId = d.subjectId,
                sourcePdfName = d.sourcePdfName,
                sourcePageNumber = d.sourcePageNumber,
                verificationStatus = status,
                needsReview = status != "VERIFIED",
                contentHash = repository.computeQuestionHash(d.questionText, d.optionA, d.optionB),
                examName = d.examName,
                paper = d.paper,
                topicName = d.topicName,
                questionType = d.questionType,
                originalLanguage = d.originalLanguage,
                originalText = d.originalText.ifBlank { d.questionText },
                translatedText = d.translatedText,
                aiSuggestedOption = d.aiSuggestedOption,
                officialKeyReference = if (d.officialAnswerOption.isNotBlank()) "Verified in source (${d.sourcePdfName})" else "",
                sourceBook = d.sourceBook,
                sourceChapter = d.sourceChapter,
                imagePathsJson = jsonCodec.encodeToString(d.attachedImagePaths)
            )
            entity to d.suggestedMicrothemeIds
        }

        val sourceName = stagedSourcesFlow.value.joinToString(", ") { it.displayName }.ifBlank {
            toImport.first().sourcePdfName
        }
        val report = repository.importValidatedPyqs(
            questionsWithMicrothemes = mapped,
            sourcePdfName = sourceName,
            totalDetected = drafts.size,
            requiringReview = drafts.count { it.needsReview },
            failedPagesCsv = unifiedProgressFlow.value.failedPages.joinToString(", "),
            extractionMode = importConfigFlow.value.mode.name
        )

        repository.getLatestRecoverableImportJob("PYQ")?.let { repository.deleteImportJob(it) }
        recoverableJobFlow.value = null
        lastReportState.value = report
        unifiedDraftsFlow.value = emptyList()
        stagedSourcesFlow.value = emptyList()
        unifiedProgressFlow.value = ImportProgressState()
        statusMsg.value = "${report.importedCount} પ્રશ્નો PYQ બેંકમાં સફળતાપૂર્વક સેવ થયા!"
    }

    fun discardUnifiedDrafts() {
        unifiedDraftsFlow.value = emptyList()
        unifiedProgressFlow.value = ImportProgressState()
    }

    // --- Legacy direct PDF importer preserved for compatibility ---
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
        repository.updateQuestionPreservingHistory(question)
    }

    fun moveQuestionToMicrotheme(questionId: Long, fromMicrothemeId: Long?, toMicrothemeId: Long) = viewModelScope.launch {
        repository.moveQuestionToMicrotheme(questionId, fromMicrothemeId, toMicrothemeId)
        statusMsg.value = "પ્રશ્ન સફળતાપૂર્વક નવી માઇક્રોથીમમાં ખસેડ્યો (ઇતિહાસ અને નોંધો સુરક્ષિત)!"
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

    fun exportPracticeResultPdf(summary: ExportedResultSummary, onReady: (File) -> Unit) = viewModelScope.launch {
        val file = withContext(Dispatchers.IO) { PyqResultExporter.exportResultPdf(app, summary) }
        onReady(file)
    }

    fun exportPracticeResultImage(summary: ExportedResultSummary, onReady: (File) -> Unit) = viewModelScope.launch {
        val file = withContext(Dispatchers.IO) { PyqResultExporter.exportResultImage(app, summary) }
        onReady(file)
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
