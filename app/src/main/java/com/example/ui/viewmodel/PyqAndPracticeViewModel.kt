package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.UpscApplication
import com.example.data.background.AppBackgroundTaskType
import com.example.data.db.ExamEntity
import com.example.data.db.TopicEntity
import com.example.data.db.ImportJobEntity
import com.example.data.db.LatestQuestionAttemptRow
import com.example.data.db.MicrothemeEntity
import com.example.data.db.OmrSheetEntity
import com.example.data.db.PracticeSessionEntity
import com.example.data.db.PyqDuplicateOverride
import com.example.data.db.PyqImportReportEntity
import com.example.data.db.PyqLinkEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.QuestionAnnotationEntity
import com.example.data.db.hasQuestionMediaOrText
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.SubjectEntity
import com.example.data.db.UserQuestionResponseEntity
import com.example.data.export.ExportedResultSummary
import com.example.data.export.PyqResultExporter
import com.example.data.importengine.MediaStorageAndBitmapUtils
import com.example.data.pdf.ExtractedPyqCandidate
import com.example.data.pdf.PdfExtractionPreviewResult
import com.example.data.pdf.PyqPdfImporter
import com.example.data.pyqimport.BatchImportProgress
import com.example.data.pyqimport.VerbatimAutoClassifier
import com.example.data.pyqimport.DraftStatus
import com.example.data.pyqimport.DuplicateResolution
import com.example.data.pyqimport.ImportFieldDefaults
import com.example.data.pyqimport.OfflineBulkTextCleaner
import com.example.data.pyqimport.OfflineExamCategory
import com.example.data.pyqimport.OfflineImportSavePolicy
import com.example.data.pyqimport.OfflineImportTab
import com.example.data.pyqimport.OfflinePdfTextExtractor
import com.example.data.pyqimport.CivilsdailyMicrothemeImporter
import com.example.data.pyqimport.CivilsdailyMicrothemeParser
import com.example.data.pyqimport.OfflinePyqDraft
import com.example.data.pyqimport.OfflinePyqParsers
import com.example.data.pyqimport.OfflineSubjectMapper
import com.example.data.pyqimport.PdfExtractionOutcome
import com.example.data.pyqimport.PdfSourceItem
import com.example.data.pyqimport.QuestionSourceExtractor
import com.example.data.pyqimport.VerbatimMainsQuestionDraft
import com.example.data.pyqimport.VerbatimPageCache
import com.example.data.pyqimport.VerbatimPdfPyqService
import com.example.data.repository.AppRepository
import com.example.ui.screens.PyqNature
import com.example.ui.screens.PyqStage
import com.example.ui.screens.microthemesForStage
import com.example.ui.screens.questionsForStage
import com.example.ui.screens.subjectsForStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

data class OfflineImportUiSlice(
    val activeImportTab: OfflineImportTab = OfflineImportTab.AI_VERBATIM_PDF,
    val pdfSources: List<PdfSourceItem> = emptyList(),
    val pdfFullMode: Boolean = true,
    val pdfStartPage: Int = 1,
    val pdfEndPage: Int = 20,
    val pdfExamCategory: String = OfflineExamCategory.UPSC.code,
    val pdfDefaults: ImportFieldDefaults = ImportFieldDefaults(),
    val pdfOutcome: PdfExtractionOutcome? = null,
    val verbatimForceVision: Boolean = false,
    /** Opt-in: AI verbatim extraction also fills subject, topic and question type automatically. */
    val verbatimAutoClassify: Boolean = false,
    val verbatimMainsDrafts: List<VerbatimMainsQuestionDraft> = emptyList(),
    val verbatimWarnings: List<String> = emptyList(),
    val verbatimStatusSummary: String = "",
    val bulkTextInput: String = "",
    val bulkCleanEnabled: Boolean = true,
    val bulkExamCategory: String = OfflineExamCategory.UPSC.code,
    val bulkDefaultYear: String = "",
    val bulkSourceLabel: String = "Bulk Text Paste",
    val structuredTextInput: String = "",
    val structuredExamCategory: String = OfflineExamCategory.UPSC.code,
    val structuredDefaultSource: String = "Structured Bulk Import",
    val previewStatusFilter: DraftStatus? = null,
    val batchProgress: BatchImportProgress = BatchImportProgress(),
    val offlineDrafts: List<OfflinePyqDraft> = emptyList(),
    val recoverableOfflineJob: ImportJobEntity? = null,
    /**
     * How far a previous scan of each selected PDF got. A cancelled 40-page scan resumes at the
     * first unfinished page instead of starting over (key = [PdfSourceItem.id]).
     */
    val verbatimResume: Map<String, VerbatimPageCache.PdfScanProgress> = emptyMap()
)

data class PyqModuleUiState(
    val exams: List<ExamEntity> = emptyList(),
    /**
     * False until the first database snapshot arrives (cold start after the app process was
     * killed in the background). Lets the screen show a loading state instead of "no PYQ".
     */
    val loaded: Boolean = false,
    /** Years the user added on the Syllabus screen; merged into every year filter. */
    val customYears: List<Int> = emptyList(),
    /** Stage selected in the UI — subjects/microthemes below are filtered to it. */
    val stageFilter: String = PyqStage.PRELIMS,
    val subjects: List<SubjectEntity> = emptyList(),
    val microthemes: List<MicrothemeEntity> = emptyList(),
    /** Topics of the active stage (the move dialog files microthemes under these). */
    val topics: List<TopicEntity> = emptyList(),
    /** Unfiltered lists for name resolution (lookups, editor dialogs, detail screens). */
    val allSubjects: List<SubjectEntity> = emptyList(),
    val allMicrothemes: List<MicrothemeEntity> = emptyList(),
    val allTopics: List<TopicEntity> = emptyList(),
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
    val offlineImport: OfflineImportUiSlice = OfflineImportUiSlice()
)

class PyqAndPracticeViewModel(
    private val app: Application,
    private val repository: AppRepository
) : ViewModel() {

    private companion object {
        /**
         * Delay before the once-per-version question repair touches the bank. Repairs are not
         * urgent, and the full-bank regex pass right as this screen opens made the first list
         * look stuck after every update.
         */
        const val PYQ_AUTO_REPAIR_DELAY_MS = 8_000L
    }

    private val importer = PyqPdfImporter(app)
    private val pdfExtractor = OfflinePdfTextExtractor(app)
    private val verbatimPyqService = VerbatimPdfPyqService(app)
    private val jsonCodec = Json { ignoreUnknownKeys = true }

    private val importProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    private val previewState = MutableStateFlow<PdfExtractionPreviewResult?>(null)
    private val lastReportState = MutableStateFlow<PyqImportReportEntity?>(null)
    private val statusMsg = MutableStateFlow<String?>(null)
    private val offlineSlice = MutableStateFlow(OfflineImportUiSlice())

    private val _stageFilter = MutableStateFlow(PyqStage.PRELIMS)

    /** The Prelims / Mains selection that drives the subjects/microthemes everywhere. */
    val stageFilter: StateFlow<String> = _stageFilter.asStateFlow()

    fun setStageFilter(stage: String) {
        _stageFilter.value = if (stage == PyqStage.MAINS) PyqStage.MAINS else PyqStage.PRELIMS
    }

    private val appScope get() = (app as? UpscApplication)?.applicationScope ?: viewModelScope
    private val taskManager get() = (app as? UpscApplication)?.backgroundTaskManager

    /** Per-question practice annotations keyed by questionId (highlights/pen/photos). */
    val questionAnnotations: StateFlow<Map<Long, QuestionAnnotationEntity>> =
        repository.questionAnnotationsFlow
            .map { list -> list.associateBy { it.questionId } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    fun saveQuestionAnnotation(annotation: QuestionAnnotationEntity) = launchSafe {
        repository.upsertQuestionAnnotation(annotation)
    }

    fun clearQuestionAnnotation(questionId: Long) = launchSafe {
        repository.clearQuestionAnnotation(questionId)
    }

    private var activeBatchJob: Job? = null

    /** Checkpoint id of the last AI-verbatim batch restored into Preview & Save (avoids repeat restores). */
    private var verbatimRestoredJobId: Long = -1L

    /** How many drafts the last recovery checkpoint held, so a snapshot can never shrink it. */
    private var lastCheckpointDraftCount: Int = 0

    init {
        // An AI verbatim batch that finishes (or is killed) while this screen is gone is kept as a
        // checkpoint; bring it back into Preview & Save as pending drafts instead of losing it.
        // The live background-task list is watched too, so a checkpoint is never restored while a
        // scan is still running (even in a recreated ViewModel) and is picked up the instant the
        // scan's task disappears.
        viewModelScope.launch {
            val importTaskFlow = taskManager?.activeTasks
            if (importTaskFlow == null) {
                repository.importJobsFlow.collect { jobs ->
                    restoreFinishedVerbatimBatch(jobs, importTaskActive = false)
                }
            } else {
                combine(repository.importJobsFlow, importTaskFlow) { jobs, active ->
                    jobs to active.any { task -> task.type == AppBackgroundTaskType.PYQ_IMPORT }
                }.collect { (jobs, importTaskActive) ->
                    restoreFinishedVerbatimBatch(jobs, importTaskActive)
                }
            }
        }
        launchSafe {
            val job = repository.getLatestRecoverableImportJob("PYQ_OFFLINE")
            // Only offer the "અધૂરો ઇમ્પોર્ટ" card when Preview & Save is still empty — an
            // auto-restored batch already sits there and does not need a second prompt.
            if (job != null && offlineSlice.value.offlineDrafts.isEmpty()) {
                offlineSlice.value = offlineSlice.value.copy(recoverableOfflineJob = job)
            }
        }
        // Automatically & idempotently repair legacy merged 2-option questions and watermark
        // noise — once per installed app version instead of on every launch (the full-table
        // regex scan used to run at startup on every open and made loading feel slow).
        appScope.launch(Dispatchers.IO) {
            // The repair itself reads the whole bank and re-runs regexes over every question.
            // Right after an update that is exactly when this screen is opening, so give the
            // first frame, the question list and the small tables a clear runway first.
            delay(PYQ_AUTO_REPAIR_DELAY_MS)
            runCatching {
                val report = repository.repairExistingPyqsOncePerVersion(
                    appVersionCode = BuildConfig.VERSION_CODE
                ) ?: return@runCatching
                if (report.repairedCount > 0) {
                    statusMsg.value =
                        "${report.repairedCount} પ્રશ્નો ઓટો-રિપેર થયા (${report.optionsSplitCount} માં 4 ઓપ્શન અલગ, ${report.watermarkCleanedCount} માંથી વોટરમાર્ક/નંબર સાફ)"
                }
            }
        }
    }

    private val dbFlowA = combine(
        repository.allSubjectsFlow,
        repository.allMicrothemesFlow,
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

    private val customYearsFlow = repository.preferencesFlow.map { it.customExamYearList() }

    private val baseState: Flow<PyqModuleUiState> = combine(
        dbFlowA,
        dbFlowB,
        localImportFlow,
        offlineSlice,
        combine(repository.examsFlow, customYearsFlow) { examList, customYears -> examList to customYears }
    ) { a, b, l, off, examAndYears ->
        PyqModuleUiState(
            loaded = true,
            exams = examAndYears.first,
            customYears = examAndYears.second,
            subjects = a.a,
            microthemes = a.b,
            allSubjects = a.a,
            allMicrothemes = a.b,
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
            offlineImport = off
        )
    }

    private val topicsPairFlow = combine(
        repository.topicsFlow,
        repository.mainsTopicsFlow
    ) { prelimsTopics, mainsTopics -> prelimsTopics to mainsTopics }

    val uiState: StateFlow<PyqModuleUiState> = combine(
        baseState,
        _stageFilter,
        topicsPairFlow
    ) { base, selectedStage, topicsPair ->
        base.copy(
            stageFilter = selectedStage,
            subjects = base.allSubjects.subjectsForStage(selectedStage),
            microthemes = base.allMicrothemes.microthemesForStage(selectedStage),
            topics = if (selectedStage == PyqStage.MAINS) topicsPair.second else topicsPair.first,
            allTopics = topicsPair.first + topicsPair.second
        )
    }
        // The whole database snapshot (questions, links, sessions) is mapped here; keep it
        // off the main thread so the first frame is not blocked by tens of thousands of rows.
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = PyqModuleUiState()
        )

    fun clearStatus() { statusMsg.value = null }

    // =========================================================================
    // OFFLINE PYQ IMPORT CENTER (4 MODES — ZERO AI / ZERO OCR / ZERO TRANSLATION)
    // =========================================================================

    fun setImportTab(tab: OfflineImportTab) {
        offlineSlice.value = offlineSlice.value.copy(activeImportTab = tab)
        if (tab == OfflineImportTab.AI_VERBATIM_PDF) refreshVerbatimResume()
    }

    fun setPreviewStatusFilter(status: DraftStatus?) {
        offlineSlice.value = offlineSlice.value.copy(previewStatusFilter = status)
    }

    // --- Mode 1: Selectable PDF Text Extraction ---
    fun addPdfUris(uris: List<Uri>) = launchSafe {
        if (uris.isEmpty()) return@launchSafe
        val items = withContext(Dispatchers.IO) {
            uris.mapNotNull { uri ->
                runCatching {
                    val (name, pages) = pdfExtractor.inspectPdfPageCount(uri)
                    PdfSourceItem(
                        id = UUID.randomUUID().toString().take(8),
                        uriString = uri.toString(),
                        displayName = name,
                        pageCount = pages,
                        sizeBytes = VerbatimPageCache.resolveSizeBytes(app, uri)
                    )
                }.getOrNull()
            }
        }
        if (items.isEmpty()) {
            statusMsg.value = "પસંદ કરેલ PDF ફાઇલ વાંચી શકાઈ નહીં"
            return@launchSafe
        }
        val merged = (offlineSlice.value.pdfSources + items).distinctBy { it.uriString }
        val maxPages = merged.maxOfOrNull { it.pageCount } ?: 20
        offlineSlice.value = offlineSlice.value.copy(
            pdfSources = merged,
            pdfEndPage = if (offlineSlice.value.pdfEndPage > maxPages) maxPages else offlineSlice.value.pdfEndPage
        )
        val resume = readVerbatimResume(offlineSlice.value)
        offlineSlice.value = offlineSlice.value.copy(verbatimResume = resume)
        items.forEach { added ->
            val progress = resume[added.id]
            if (progress?.hasProgress == true) {
                statusMsg.value = "${added.displayName}: અધૂરું સ્કેન મળ્યું — પૃષ્ઠ ${progress.donePages}/${progress.totalPages} પહેલેથી તૈયાર છે. ફરી ચાલુ કરો તો પૃષ્ઠ ${progress.nextPage} થી આગળ વધશે."
            }
        }
    }

    fun removePdfSource(id: String) {
        offlineSlice.value = offlineSlice.value.copy(
            pdfSources = offlineSlice.value.pdfSources.filterNot { it.id == id }
        )
        refreshVerbatimResume()
    }

    fun updatePdfConfig(fullMode: Boolean, startPage: Int, endPage: Int, examCategory: String) {
        offlineSlice.value = offlineSlice.value.copy(
            pdfFullMode = fullMode,
            pdfStartPage = startPage.coerceAtLeast(1),
            pdfEndPage = endPage.coerceAtLeast(startPage.coerceAtLeast(1)),
            pdfExamCategory = examCategory
        )
        refreshVerbatimResume()
    }

    /**
     * Reads how many pages of every selected PDF are already extracted, so a cancelled scan shows
     * exactly where it stopped and continues from there instead of restarting at page 1.
     */
    fun refreshVerbatimResume() = launchSafe {
        val slice = offlineSlice.value
        val resume = readVerbatimResume(slice)
        if (resume != slice.verbatimResume) {
            offlineSlice.value = offlineSlice.value.copy(verbatimResume = resume)
        }
    }

    /** Reads the saved page progress of every selected PDF (IO thread). */
    private suspend fun readVerbatimResume(
        slice: OfflineImportUiSlice
    ): Map<String, VerbatimPageCache.PdfScanProgress> {
        if (slice.pdfSources.isEmpty()) return emptyMap()
        val cache = runCatching { VerbatimPageCache.forContext(app) }.getOrNull() ?: return emptyMap()
        val first = if (slice.pdfFullMode) 1 else slice.pdfStartPage
        val last = if (slice.pdfFullMode) Int.MAX_VALUE else slice.pdfEndPage
        return withContext(Dispatchers.IO) {
            slice.pdfSources.associate { src ->
                src.id to runCatching {
                    cache.progress(src.displayName, src.sizeBytes, src.pageCount, first, last)
                }.getOrDefault(VerbatimPageCache.PdfScanProgress(0, src.pageCount.coerceAtLeast(1)))
            }
        }
    }

    /** "શરૂઆતથી": throws away a half-finished scan of this PDF and starts again at page 1. */
    fun restartPdfScan(sourceId: String) = launchSafe {
        val src = offlineSlice.value.pdfSources.firstOrNull { it.id == sourceId } ?: return@launchSafe
        withContext(Dispatchers.IO) {
            runCatching {
                VerbatimPageCache.forContext(app)
                    .clear(src.displayName, src.sizeBytes, src.pageCount)
            }
        }
        statusMsg.value = "${src.displayName}: સાચવેલું અધૂરું સ્કેન ભૂંસી નાખ્યું — હવે પૃષ્ઠ 1 થી શરૂ થશે."
        refreshVerbatimResume()
    }

    /** Prefill metadata applied to every question of the next PDF/photo extraction. */
    fun updatePdfDefaults(defaults: ImportFieldDefaults) {
        offlineSlice.value = offlineSlice.value.copy(pdfDefaults = defaults)
    }

    fun extractSelectedPdfsOffline() {
        val slice = offlineSlice.value
        if (slice.pdfSources.isEmpty()) {
            statusMsg.value = "કૃપા કરીને ઓછામાં ઓછી એક PDF ફાઇલ પસંદ કરો."
            return
        }
        val taskId = "pyq_import_batch"
        activeBatchJob?.cancel()
        activeBatchJob = appScope.launch {
            lastReportState.value = null
            val subjects = uiState.value.subjects
            val microthemes = uiState.value.microthemes
            val existing = withContext(Dispatchers.IO) { repository.getAllPyqQuestionsSync() }
            val allTopics = withContext(Dispatchers.IO) {
                runCatching { repository.getAllTopicsAnyStage() }.getOrDefault(emptyList())
            }

            val allDrafts = mutableListOf<OfflinePyqDraft>()
            val allMainsEntities = mutableListOf<Pair<com.example.data.db.PyqQuestionEntity, List<Long>>>()
            val allScannedPages = mutableListOf<Int>()
            val allGarbledPages = mutableListOf<Int>()
            var totalPagesChecked = 0
            val messages = mutableListOf<String>()
            val totalHint = slice.pdfSources.sumOf { it.pageCount }.coerceAtLeast(1)

            offlineSlice.value = offlineSlice.value.copy(
                batchProgress = BatchImportProgress(
                    isRunning = true,
                    processed = 0,
                    total = totalHint,
                    phaseLabel = "PDF ટેક્સ્ટ નિષ્કર્ષણ ચાલુ છે (100% Offline)..."
                )
            )
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.PYQ_IMPORT,
                title = "PDF → PYQ Import",
                detail = "PDF ટેક્સ્ટ નિષ્કર્ષણ ચાલુ છે...",
                routeKey = "pyq_import",
                progressCurrent = 0,
                progressTotal = totalHint
            )

            try {
                for (pdfItem in slice.pdfSources) {
                    val uri = Uri.parse(pdfItem.uriString)
                    val sPage = if (slice.pdfFullMode) 1 else slice.pdfStartPage
                    val ePage = if (slice.pdfFullMode) Int.MAX_VALUE else slice.pdfEndPage
                    // The user's own "Microthemes PYQs Analysis" PDFs carry an explicit microtheme
                    // header above each question, so they are read by a deterministic parser that
                    // keeps the PDF's own wording (see CivilsdailyMicrothemeParser).
                    val probe = runCatching {
                        pdfExtractor.extractPageTextsFromUri(
                            uri = uri,
                            startPage = sPage,
                            endPage = if (ePage == Int.MAX_VALUE) sPage + 2 else minOf(ePage, sPage + 2)
                        )
                    }.getOrNull()
                    val isMicrothemePdf = probe != null &&
                        CivilsdailyMicrothemeImporter.looksLikeMicrothemeDocument(probe.pageTexts)

                    val outcome = if (isMicrothemePdf) {
                        val full = runCatching {
                            pdfExtractor.extractPageTextsFromUri(uri = uri, startPage = sPage, endPage = ePage)
                        }.getOrNull()
                        // Maps / diagrams / photos printed on a page travel with that page's questions.
                        val pageImages = runCatching {
                            pdfExtractor.extractImagesFromUri(uri = uri, startPage = sPage, endPage = ePage)
                        }.getOrNull()?.imagesByPage.orEmpty()
                        val report = full?.let { scan ->
                            // The PDF labels every question with its own microtheme. Use the catalogue
                            // row when the user already has it, otherwise create it under the subject
                            // the PDF itself files it under — nothing is filed under a guessed theme.
                            val parsedThemes = runCatching {
                                CivilsdailyMicrothemeImporter.themeRequests(
                                    CivilsdailyMicrothemeParser.parse(scan.pageTexts)
                                )
                            }.getOrDefault(emptyList())
                            val ensured = if (parsedThemes.isEmpty()) emptyList() else runCatching {
                                repository.ensurePdfMicrothemes(parsedThemes)
                            }.getOrDefault(emptyList())
                            val mergedMicros = if (ensured.isEmpty()) microthemes
                            else (microthemes + ensured).distinctBy { it.id }
                            if (ensured.isNotEmpty()) {
                                messages.add("${pdfItem.displayName}: ${ensured.size} નવી માઇક્રોથીમ ઉમેરાઈ")
                            }
                            CivilsdailyMicrothemeImporter.build(
                                pageTexts = scan.pageTexts,
                                sourceName = pdfItem.displayName,
                                examCategory = slice.pdfExamCategory,
                                subjects = subjects,
                                microthemes = mergedMicros,
                                topics = allTopics,
                                existingQuestions = existing + allDrafts.map { draftToStubEntity(it) },
                                imagesByPage = pageImages
                            )
                        }
                        if (report != null && full != null) {
                            if (report.unmatchedMicrothemes.isNotEmpty()) {
                                messages.add(
                                    "${pdfItem.displayName}: ${report.unmatchedMicrothemes.size} માઇક્રોથીમ કેટલોગમાં મળી નહીં — " +
                                        report.unmatchedMicrothemes.take(4).joinToString(", ")
                                )
                            }
                            allMainsEntities.addAll(report.mainsEntities)
                            report.outcome.copy(
                                scannedOrEmptyPages = full.scannedPages,
                                garbledEncodingPages = full.garbledPages
                            )
                        } else {
                        pdfExtractor.extractFromPdfUri(
                            uri = uri,
                            startPage = sPage,
                            endPage = ePage,
                            examCategory = slice.pdfExamCategory,
                            subjects = subjects,
                            microthemes = microthemes,
                            existingQuestions = existing + allDrafts.map { draftToStubEntity(it) },
                            onProgress = { cur, tot ->
                                val label = "${pdfItem.displayName}: પૃષ્ઠ $cur/$tot"
                                offlineSlice.value = offlineSlice.value.copy(
                                    batchProgress = BatchImportProgress(
                                        isRunning = true,
                                        processed = cur,
                                        total = tot,
                                        phaseLabel = label
                                    )
                                )
                                taskManager?.updateTask(taskId, label, cur, tot)
                            }
                        )
                        }
                    } else {
                        pdfExtractor.extractFromPdfUri(
                            uri = uri,
                            startPage = sPage,
                            endPage = ePage,
                            examCategory = slice.pdfExamCategory,
                            subjects = subjects,
                            microthemes = microthemes,
                            existingQuestions = existing + allDrafts.map { draftToStubEntity(it) },
                            onProgress = { cur, tot ->
                                val label = "${pdfItem.displayName}: પૃષ્ઠ $cur/$tot"
                                offlineSlice.value = offlineSlice.value.copy(
                                    batchProgress = BatchImportProgress(
                                        isRunning = true,
                                        processed = cur,
                                        total = tot,
                                        phaseLabel = label
                                    )
                                )
                                taskManager?.updateTask(taskId, label, cur, tot)
                            }
                        )
                    }
                    totalPagesChecked += outcome.totalPagesChecked
                    allDrafts.addAll(outcome.drafts)
                    allScannedPages.addAll(outcome.scannedOrEmptyPages)
                    allGarbledPages.addAll(outcome.garbledEncodingPages)
                    if (outcome.statusMessage.isNotBlank()) messages.add(outcome.statusMessage)
                }

                if (allMainsEntities.isNotEmpty()) {
                    runCatching {
                        val mainsReport = repository.importValidatedPyqs(
                            questionsWithMicrothemes = allMainsEntities,
                            sourcePdfName = slice.pdfSources.joinToString(", ") { it.displayName }.take(120),
                            totalDetected = allMainsEntities.size,
                            requiringReview = 0,
                            failedPagesCsv = "",
                            extractionMode = "PDF_MICROTHEME_MAINS"
                        )
                        messages.add(
                            "Mains બેંક: ${mainsReport.importedCount} પ્રશ્નો ઉમેરાયા, " +
                                "${mainsReport.duplicateCount} પહેલેથી હતા"
                        )
                    }.onFailure { messages.add("Mains પ્રશ્નો સેવ કરવામાં ભૂલ: ${it.message}") }
                }

                val combinedOutcome = PdfExtractionOutcome(
                    sourceName = slice.pdfSources.joinToString(", ") { it.displayName },
                    totalPagesChecked = totalPagesChecked,
                    drafts = allDrafts,
                    scannedOrEmptyPages = allScannedPages.distinct(),
                    garbledEncodingPages = allGarbledPages.distinct(),
                    statusMessage = messages.joinToString(" | ")
                )

                val defaultedDrafts = offlineSlice.value.pdfDefaults.applyToAll(allDrafts)
                persistOfflineCheckpoint(
                    mode = "PDF_TEXT",
                    summary = combinedOutcome.sourceName.take(120),
                    drafts = defaultedDrafts
                )

                offlineSlice.value = offlineSlice.value.copy(
                    pdfOutcome = combinedOutcome,
                    offlineDrafts = defaultedDrafts,
                    batchProgress = BatchImportProgress(),
                    activeImportTab = if (allDrafts.isNotEmpty()) OfflineImportTab.PREVIEW_EDIT else OfflineImportTab.PDF_UPLOAD
                )
                val msg = if (allDrafts.isNotEmpty()) {
                    "${allDrafts.size} પ્રશ્નો PDF માંથી મળ્યા — Preview & Save માં ચકાસો."
                } else {
                    combinedOutcome.statusMessage.ifBlank { "PDF માંથી પસંદ કરી શકાય તેવો ટેક્સ્ટ મળ્યો નથી." }
                }
                statusMsg.value = msg
                taskManager?.finishTask(taskId, "PDF → PYQ Import પૂર્ણ", msg)
            } catch (c: CancellationException) {
                taskManager?.finishTask(taskId)
                throw c
            } catch (e: Exception) {
                val errMsg = "PDF નિષ્કર્ષણ નિષ્ફળ: ${e.message}"
                offlineSlice.value = offlineSlice.value.copy(batchProgress = BatchImportProgress())
                statusMsg.value = errMsg
                taskManager?.finishTask(taskId, "PDF Import નિષ્ફળ", errMsg, isError = true)
            }
        }
    }

    fun setVerbatimAutoClassify(enabled: Boolean) {
        offlineSlice.value = offlineSlice.value.copy(verbatimAutoClassify = enabled)
    }

    /** Catalog rows for the auto-classification pass (database first, UI state only as a fallback). */
    private suspend fun importSubjectsCatalog(): List<SubjectEntity> {
        val fromDb = runCatching { repository.getAllSubjectsSync() }.getOrDefault(emptyList())
        return fromDb.ifEmpty { uiState.value.subjects }
    }

    private suspend fun importMicrothemesCatalog(): List<MicrothemeEntity> {
        val fromDb = runCatching { repository.getAllMicrothemesSync() }.getOrDefault(emptyList())
        return fromDb.ifEmpty { uiState.value.microthemes }
    }

    /**
     * "AI ઓટો વિષય અને પ્રશ્ન પ્રકાર": tags each extracted question with its subject, microthemes,
     * topic and question type from its own content. The AI reads the app's real catalog; whatever
     * it cannot place (or a failed request) is filled by the local keyword pass, so switching the
     * toggle on always adds something per question. Never throws — the extracted questions matter
     * more than their tags.
     */
    private suspend fun autoClassifyForImport(
        drafts: List<OfflinePyqDraft>,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>,
        taskId: String
    ): List<OfflinePyqDraft> {
        if (drafts.isEmpty()) return drafts
        if (subjects.isEmpty() && microthemes.isEmpty()) return drafts
        return try {
            verbatimPyqService.autoClassifyDrafts(
                drafts = drafts,
                subjects = subjects,
                microthemes = microthemes,
                onProgress = { done, total ->
                    val label = "વિષય • માઈક્રોથીમ • પ્રશ્ન પ્રકાર આપોઆપ ભરાઈ રહ્યાં છે ($done/$total)..."
                    offlineSlice.value = offlineSlice.value.copy(
                        batchProgress = BatchImportProgress(
                            isRunning = true,
                            processed = done,
                            total = total,
                            phaseLabel = label
                        )
                    )
                    taskManager?.updateTask(taskId, label, done, total)
                }
            )
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            VerbatimAutoClassifier.apply(drafts, subjects, microthemes)
        }
    }

    fun setVerbatimForceVision(forceVision: Boolean) {
        offlineSlice.value = offlineSlice.value.copy(verbatimForceVision = forceVision)
    }

    fun cancelActiveImportBatch() {
        activeBatchJob?.cancel()
        activeBatchJob = null
        taskManager?.finishTask("pyq_import_batch")
        offlineSlice.value = offlineSlice.value.copy(batchProgress = BatchImportProgress())
        statusMsg.value = "પ્રોસેસિંગ રદ કરવામાં આવ્યું."
        // Whatever was already extracted stays recoverable — but only as a card the user can
        // accept, never silently pushed into Preview & Save after an explicit cancel.
        viewModelScope.launch {
            // Read how far every selected PDF got before this cancel, so the screen can show
            // "પૃષ્ઠ 7/40 સુધી થયું" and the next run can continue from page 8.
            val slice = offlineSlice.value
            val progress = readVerbatimResume(slice)
            offlineSlice.value = offlineSlice.value.copy(verbatimResume = progress)
            val stopped = offlineSlice.value.pdfSources
                .mapNotNull { src ->
                    offlineSlice.value.verbatimResume[src.id]
                        ?.takeIf { it.donePages > 0 }
                        ?.let { src to it }
                }
                .maxByOrNull { it.second.donePages }
            val job = repository.getLatestRecoverableImportJob("PYQ_OFFLINE")
            if (job != null) {
                verbatimRestoredJobId = job.id
                offlineSlice.value = offlineSlice.value.copy(recoverableOfflineJob = job)
            }
            statusMsg.value = when {
                stopped != null ->
                    "રદ થયું — ${stopped.first.displayName}: પૃષ્ઠ ${stopped.second.donePages}/${stopped.second.totalPages} સાચવેલા છે. " +
                        "તે જ PDF ફરી ચલાવો તો પૃષ્ઠ ${stopped.second.nextPage} થી આગળ ચાલશે (શરૂઆતથી નહીં)."
                job != null ->
                    "પ્રોસેસિંગ રદ થયું — અહીં સુધીના પ્રશ્નો સાચવેલા છે, 'પુનઃસ્થાપિત કરો' દબાવો."
                else -> "પ્રોસેસિંગ રદ કરવામાં આવ્યું."
            }
        }
    }

    fun extractSelectedPdfsVerbatim() {
        val slice = offlineSlice.value
        if (slice.pdfSources.isEmpty()) {
            statusMsg.value = "કૃપા કરીને ઓછામાં ઓછી એક PDF ફાઇલ પસંદ કરો."
            return
        }
        val taskId = "pyq_import_batch"
        activeBatchJob?.cancel()
        activeBatchJob = appScope.launch {
            lastReportState.value = null
            val subjects = importSubjectsCatalog()
            val microthemes = importMicrothemesCatalog()
            val existing = withContext(Dispatchers.IO) { repository.getAllPyqQuestionsSync() }

            val allMcqs = mutableListOf<OfflinePyqDraft>()
            val allMains = mutableListOf<VerbatimMainsQuestionDraft>()
            val allWarnings = mutableListOf<String>()
            lastCheckpointDraftCount = 0
            val summaries = mutableListOf<String>()
            val totalHint = slice.pdfSources.sumOf { it.pageCount }.coerceAtLeast(1)

            offlineSlice.value = offlineSlice.value.copy(
                verbatimWarnings = emptyList(),
                verbatimStatusSummary = "",
                batchProgress = BatchImportProgress(
                    isRunning = true,
                    processed = 0,
                    total = totalHint,
                    phaseLabel = "AI સચોટ (Verbatim) PDF → PYQ સ્કેન શરૂ થઈ રહ્યું છે..."
                )
            )
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.PYQ_IMPORT,
                title = "AI PDF → PYQ સ્કેન",
                detail = "AI સચોટ (Verbatim) PDF સ્કેન શરૂ...",
                routeKey = "pyq_import",
                progressCurrent = 0,
                progressTotal = totalHint
            )

            try {
                for ((fileIndex, pdfItem) in slice.pdfSources.withIndex()) {
                    val uri = Uri.parse(pdfItem.uriString)
                    val sPage = if (slice.pdfFullMode) 1 else slice.pdfStartPage
                    val ePage = if (slice.pdfFullMode) Int.MAX_VALUE else slice.pdfEndPage
                    val res = verbatimPyqService.extractVerbatimFromPdfUri(
                        uri = uri,
                        startPage = sPage,
                        endPage = ePage,
                        examCategory = slice.pdfExamCategory,
                        subjects = subjects,
                        microthemes = microthemes,
                        existingQuestions = existing + allMcqs.map { draftToStubEntity(it) },
                        forceVisionMode = slice.verbatimForceVision,
                        onProgress = { cur, tot, phase ->
                            val safeTot = tot.coerceAtLeast(1)
                            val label = "${pdfItem.displayName}: $phase"
                            offlineSlice.value = offlineSlice.value.copy(
                                batchProgress = BatchImportProgress(
                                    isRunning = true,
                                    processed = cur,
                                    total = safeTot,
                                    phaseLabel = label
                                )
                            )
                            taskManager?.updateTask(taskId, label, cur, safeTot)
                        },
                        // Recovery snapshot after every single page: a 40-page scan can be stopped
                        // by Android while the app sits in the background, and the questions read
                        // so far must still reach Preview & Save instead of looking "cancelled".
                        onPartialDrafts = { partial ->
                            val combined = allMcqs + partial
                            if (combined.size > lastCheckpointDraftCount) {
                                lastCheckpointDraftCount = combined.size
                                persistOfflineCheckpoint(
                                    mode = "AI_VERBATIM_PDF",
                                    summary = "${pdfItem.displayName} (અધૂરું સ્કેન, અહીં સુધી)".take(120),
                                    drafts = offlineSlice.value.pdfDefaults.applyToAll(combined),
                                    status = VerbatimBatchHandoff.STATUS_RUNNING
                                )
                            }
                        }
                    )
                    res.onSuccess { out ->
                        allMcqs.addAll(out.mcqDrafts)
                        allMains.addAll(out.mainsDrafts)
                        allWarnings.addAll(out.warnings)
                        summaries.add(out.statusMessage)
                    }.onFailure { err ->
                        val errMsg = "${pdfItem.displayName}: ${VerbatimPdfPyqService.friendlyImportError(err)}"
                        allWarnings.add(errMsg)
                    }

                    // Durability while the app is in the background: a 40-page AI scan keeps the
                    // process busy for minutes and Android may stop it at any moment (that used to
                    // look like "100 % પછી રદ થઈ ગયું"). Check-point after every finished file so
                    // everything parsed so far always comes back into Preview & Save.
                    if (allMcqs.isNotEmpty()) {
                        persistOfflineCheckpoint(
                            mode = "AI_VERBATIM_PDF",
                            summary = slice.pdfSources.take(fileIndex + 1)
                                .joinToString(", ") { it.displayName }
                                .take(120),
                            drafts = offlineSlice.value.pdfDefaults.applyToAll(allMcqs),
                            status = VerbatimBatchHandoff.STATUS_RUNNING
                        )
                    }
                }

                // Auto classification (opt-in) runs before the defaults; defaults only fill blanks.
                val classifiedMcqs = if (slice.verbatimAutoClassify) {
                    autoClassifyForImport(allMcqs, subjects, microthemes, taskId)
                } else {
                    allMcqs
                }
                val defaultedMcqs = offlineSlice.value.pdfDefaults.applyToAll(classifiedMcqs)
                if (defaultedMcqs.isNotEmpty()) {
                    persistOfflineCheckpoint(
                        mode = "AI_VERBATIM_PDF",
                        summary = slice.pdfSources.joinToString(", ") { it.displayName }.take(120),
                        drafts = defaultedMcqs,
                        status = VerbatimBatchHandoff.STATUS_FINISHED
                    )
                }

                val mergedSummary = summaries.joinToString(" | ")
                offlineSlice.value = offlineSlice.value.copy(
                    offlineDrafts = defaultedMcqs,
                    verbatimMainsDrafts = allMains,
                    verbatimWarnings = allWarnings,
                    verbatimStatusSummary = mergedSummary,
                    batchProgress = BatchImportProgress(),
                    activeImportTab = when {
                        allMcqs.isNotEmpty() -> OfflineImportTab.PREVIEW_EDIT
                        else -> OfflineImportTab.AI_VERBATIM_PDF
                    }
                )
                val finalMsg = when {
                    allMcqs.isNotEmpty() && allMains.isNotEmpty() ->
                        "${allMcqs.size} MCQ PYQs • ${allMains.size} Mains પ્રશ્નો સચોટ રીતે તૈયાર છે!"
                    allMcqs.isNotEmpty() ->
                        "${allMcqs.size} MCQ PYQs સચોટ રીતે કાઢ્યા — Preview & Save માં ચકાસીને સેવ કરો!"
                    allMains.isNotEmpty() ->
                        "${allMains.size} Mains પ્રશ્નો AI સચોટ સ્કેનમાંથી મળ્યા — નીચેથી સીધા Evaluate કરો!"
                    else -> allWarnings.firstOrNull() ?: "PDF માંથી કોઈ પ્રશ્ન મળ્યો નથી."
                }
                statusMsg.value = finalMsg
                taskManager?.finishTask(taskId, "AI PYQ સ્કેન પૂર્ણ", finalMsg)
                refreshVerbatimResume()
            } catch (c: CancellationException) {
                taskManager?.finishTask(taskId)
                offlineSlice.value = offlineSlice.value.copy(batchProgress = BatchImportProgress())
                throw c
            } catch (e: Exception) {
                val errMsg = "AI સચોટ PDF નિષ્કર્ષણ નિષ્ફળ: ${e.message}"
                offlineSlice.value = offlineSlice.value.copy(batchProgress = BatchImportProgress())
                statusMsg.value = errMsg
                taskManager?.finishTask(taskId, "AI PYQ સ્કેન નિષ્ફળ", errMsg, isError = true)
            }
        }
    }

    fun extractImagesVerbatim(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val taskId = "pyq_import_batch"
        activeBatchJob?.cancel()
        activeBatchJob = appScope.launch {
            val subjects = importSubjectsCatalog()
            val microthemes = importMicrothemesCatalog()
            val existing = withContext(Dispatchers.IO) { repository.getAllPyqQuestionsSync() }
            offlineSlice.value = offlineSlice.value.copy(
                verbatimWarnings = emptyList(),
                verbatimStatusSummary = "",
                batchProgress = BatchImportProgress(
                    isRunning = true,
                    processed = 0,
                    total = uris.size,
                    phaseLabel = "ફોટામાંથી AI સચોટ PYQ સ્કેન..."
                )
            )
            lastCheckpointDraftCount = 0
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.PYQ_IMPORT,
                title = "ફોટો → PYQ સ્કેન",
                detail = "ફોટામાંથી AI સચોટ PYQ સ્કેન...",
                routeKey = "pyq_import",
                progressCurrent = 0,
                progressTotal = uris.size
            )
            try {
                val res = verbatimPyqService.extractVerbatimFromImageUris(
                    uris = uris,
                    examCategory = offlineSlice.value.pdfExamCategory,
                    subjects = subjects,
                    microthemes = microthemes,
                    existingQuestions = existing,
                    onProgress = { cur, tot, phase ->
                        val safeTot = tot.coerceAtLeast(1)
                        offlineSlice.value = offlineSlice.value.copy(
                            batchProgress = BatchImportProgress(true, cur, safeTot, phase)
                        )
                        taskManager?.updateTask(taskId, phase, cur, safeTot)
                    },
                    // Durability: keep every finished photo's questions on disk, so a scan that
                    // Android stops in the background still ends up in Preview & Save.
                    onPartialDrafts = { partial ->
                        if (partial.size > lastCheckpointDraftCount) {
                            lastCheckpointDraftCount = partial.size
                            persistOfflineCheckpoint(
                                mode = "AI_VERBATIM_PHOTO",
                                summary = "ફોટો PYQ સ્કેન (${uris.size} ફોટા)",
                                drafts = offlineSlice.value.pdfDefaults.applyToAll(partial),
                                status = VerbatimBatchHandoff.STATUS_RUNNING
                            )
                        }
                    }
                )
                res.onSuccess { out ->
                    val photoMcqs = if (offlineSlice.value.verbatimAutoClassify) {
                        autoClassifyForImport(out.mcqDrafts, subjects, microthemes, taskId)
                    } else {
                        out.mcqDrafts
                    }
                    val defaultedPhoto = offlineSlice.value.pdfDefaults.applyToAll(photoMcqs)
                    if (defaultedPhoto.isNotEmpty()) {
                        persistOfflineCheckpoint("AI_VERBATIM_PHOTO", out.sourceName, defaultedPhoto)
                    }
                    offlineSlice.value = offlineSlice.value.copy(
                        offlineDrafts = defaultedPhoto,
                        verbatimMainsDrafts = out.mainsDrafts,
                        verbatimWarnings = out.warnings,
                        verbatimStatusSummary = out.statusMessage,
                        batchProgress = BatchImportProgress(),
                        activeImportTab = if (out.mcqDrafts.isNotEmpty()) OfflineImportTab.PREVIEW_EDIT else OfflineImportTab.AI_VERBATIM_PDF
                    )
                    statusMsg.value = out.statusMessage
                    taskManager?.finishTask(taskId, "ફોટો PYQ સ્કેન પૂર્ણ", out.statusMessage)
                }.onFailure { err ->
                    val errMsg = "ફોટો PYQ સ્કેન નિષ્ફળ: ${VerbatimPdfPyqService.friendlyImportError(err)}"
                    offlineSlice.value = offlineSlice.value.copy(batchProgress = BatchImportProgress())
                    statusMsg.value = errMsg
                    taskManager?.finishTask(taskId, "ફોટો PYQ સ્કેન નિષ્ફળ", errMsg, isError = true)
                }
            } catch (c: CancellationException) {
                taskManager?.finishTask(taskId)
                offlineSlice.value = offlineSlice.value.copy(batchProgress = BatchImportProgress())
                throw c
            } catch (e: Exception) {
                val errMsg = "ફોટો PYQ સ્કેન નિષ્ફળ: ${e.message}"
                offlineSlice.value = offlineSlice.value.copy(batchProgress = BatchImportProgress())
                statusMsg.value = errMsg
                taskManager?.finishTask(taskId, "ફોટો PYQ સ્કેન નિષ્ફળ", errMsg, isError = true)
            }
        }
    }

    // --- Mode 2: Normal Bulk Text Paste ---
    fun updateBulkInputs(
        text: String,
        cleanEnabled: Boolean,
        examCategory: String,
        defaultYear: String,
        sourceLabel: String
    ) {
        offlineSlice.value = offlineSlice.value.copy(
            bulkTextInput = text,
            bulkCleanEnabled = cleanEnabled,
            bulkExamCategory = examCategory,
            bulkDefaultYear = defaultYear,
            bulkSourceLabel = sourceLabel
        )
    }

    fun cleanBulkTextInEditor() {
        val raw = offlineSlice.value.bulkTextInput
        if (raw.isBlank()) return
        val cleaned = OfflineBulkTextCleaner.cleanBulkText(raw)
        offlineSlice.value = offlineSlice.value.copy(bulkTextInput = cleaned)
        statusMsg.value = "ટેક્સ્ટ સાફ કરવામાં આવ્યો (વધારાની જગ્યા, પૃષ્ઠ નંબર અને તૂટેલી લાઇનો સુધારી)."
    }

    fun parseBulkTextOffline() {
        val slice = offlineSlice.value
        if (slice.bulkTextInput.isBlank()) {
            statusMsg.value = "કૃપા કરીને પ્રશ્નોનો ટેક્સ્ટ પેસ્ટ કરો."
            return
        }
        val taskId = "pyq_import_batch"
        activeBatchJob?.cancel()
        activeBatchJob = appScope.launch {
            lastReportState.value = null
            val subjects = uiState.value.subjects
            val microthemes = uiState.value.microthemes
            val existing = withContext(Dispatchers.IO) { repository.getAllPyqQuestionsSync() }

            offlineSlice.value = offlineSlice.value.copy(
                batchProgress = BatchImportProgress(isRunning = true, processed = 0, total = 1, phaseLabel = "બલ્ક ટેક્સ્ટ પાર્સિંગ ચાલુ છે...")
            )
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.PYQ_IMPORT,
                title = "બલ્ક ટેક્સ્ટ → PYQ",
                detail = "બલ્ક ટેક્સ્ટ પાર્સિંગ ચાલુ છે...",
                routeKey = "pyq_import"
            )
            try {
                val parsed = withContext(Dispatchers.Default) {
                    OfflinePyqParsers.parseNormalBulkText(
                        rawText = slice.bulkTextInput,
                        applyTextCleaner = slice.bulkCleanEnabled,
                        defaultExamCategory = slice.bulkExamCategory,
                        defaultYear = slice.bulkDefaultYear.toIntOrNull() ?: 0,
                        defaultSourceLabel = slice.bulkSourceLabel.ifBlank { "Bulk Text Paste" },
                        subjects = subjects,
                        microthemes = microthemes,
                        existingQuestions = existing,
                        importMode = "BULK_TEXT",
                        preserveVerbatim = true,
                        onProgress = { cur, tot ->
                            val safeTot = tot.coerceAtLeast(1)
                            val lbl = "પ્રશ્ન $cur / $safeTot પાર્સ થઈ રહ્યા છે..."
                            offlineSlice.value = offlineSlice.value.copy(
                                batchProgress = BatchImportProgress(
                                    isRunning = true,
                                    processed = cur,
                                    total = safeTot,
                                    phaseLabel = lbl
                                )
                            )
                            taskManager?.updateTask(taskId, lbl, cur, safeTot)
                        }
                    )
                }

                persistOfflineCheckpoint(
                    mode = "BULK_TEXT",
                    summary = slice.bulkSourceLabel.ifBlank { "Bulk Text Paste" },
                    drafts = parsed
                )

                offlineSlice.value = offlineSlice.value.copy(
                    offlineDrafts = parsed,
                    batchProgress = BatchImportProgress(),
                    activeImportTab = if (parsed.isNotEmpty()) OfflineImportTab.PREVIEW_EDIT else OfflineImportTab.BULK_TEXT
                )
                val msg = if (parsed.isNotEmpty()) {
                    "${parsed.size} પ્રશ્નો બલ્ક ટેક્સ્ટમાંથી પાર્સ થયા."
                } else {
                    "પેસ્ટ કરેલા ટેક્સ્ટમાંથી કોઈ પ્રશ્ન માળખું મળ્યું નથી."
                }
                statusMsg.value = msg
                taskManager?.finishTask(taskId, "બલ્ક ટેક્સ્ટ Import", msg)
            } catch (c: CancellationException) {
                taskManager?.finishTask(taskId)
                throw c
            } catch (e: Exception) {
                val errMsg = "બલ્ક ટેક્સ્ટ પાર્સિંગ નિષ્ફળ: ${e.message}"
                offlineSlice.value = offlineSlice.value.copy(batchProgress = BatchImportProgress())
                statusMsg.value = errMsg
                taskManager?.finishTask(taskId, "બલ્ક ટેક્સ્ટ નિષ્ફળ", errMsg, isError = true)
            }
        }
    }

    // --- Mode 3: Structured Bulk Text Import ---
    fun updateStructuredInputs(text: String, examCategory: String, defaultSource: String) {
        offlineSlice.value = offlineSlice.value.copy(
            structuredTextInput = text,
            structuredExamCategory = examCategory,
            structuredDefaultSource = defaultSource
        )
    }

    fun loadStructuredSample() {
        val sample = """
            YEAR: 2023
            EXAM: UPSC
            SUBJECT: Polity
            TOPIC: Fundamental Rights
            SOURCE: UPSC CSE Prelims 2023 Set A
            PAGE: 4
            QUESTION: Consider the following statements regarding Article 21 of the Constitution of India:
            STATEMENTS:
            1. Right to Privacy is protected as an intrinsic part of Right to Life and Personal Liberty.
            2. It is available only to Indian citizens.
            Which of the statements given above is/are correct?
            OPTIONS:
            A. 1 only
            B. 2 only
            C. Both 1 and 2
            D. Neither 1 nor 2
            ANSWER: A
            EXPLANATION: In K.S. Puttaswamy v. Union of India (2017), the Supreme Court held that Right to Privacy is protected under Article 21. Article 21 applies to both citizens and non-citizens.
            ADDITIONAL NOTES: Important landmark judgment for Prelims & Mains GS-II.
            END QUESTION

            YEAR: 2022
            EXAM: GPSC
            SUBJECT: Economics
            TOPIC: Monetary Policy
            SOURCE: GPSC Class 1-2 Prelims
            QUESTION: નીચેનામાંથી કયું સાધન ભારતીય રિઝર્વ બેંક (RBI) દ્વારા ફુગાવાને નિયંત્રિત કરવા વપરાય છે?
            OPTIONS:
            A. રેપો રેટમાં વધારો
            B. CRR માં વધારો
            C. રિવર્સ રેપો રેટમાં ઘટાડો
            D. માત્ર A અને B
            E. ઉપરમાંથી એક પણ નહીં
            ANSWER:
            NOTES: જવાબ ખાલી રાખેલ છે જેથી Missing Answer બેજ અને Preview Edit ચકાસી શકાય.
            END QUESTION
        """.trimIndent()
        offlineSlice.value = offlineSlice.value.copy(structuredTextInput = sample)
    }

    fun loadTextFileIntoStructured(uri: Uri) {
        launchSafe {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val text = app.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?.removePrefix("\uFEFF")
                        ?: throw IllegalStateException("ફાઇલ વાંચી શકાઈ નથી.")
                    val fileName = runCatching {
                        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { cursor ->
                                if (cursor.moveToFirst()) cursor.getString(0)?.trim().orEmpty() else ""
                            }.orEmpty()
                    }.getOrDefault("")
                    text to fileName
                }
            }
            loaded.onSuccess { (content, fileName) ->
                val cur = offlineSlice.value
                val combined = if (cur.structuredTextInput.isBlank()) content else "${cur.structuredTextInput.trimEnd()}\n\n$content"
                val wc = countWordsFast(combined)
                val nextSource = if (fileName.isNotBlank() &&
                    (cur.structuredDefaultSource.isBlank() || cur.structuredDefaultSource == "Structured Bulk Import")
                ) {
                    fileName.replace(Regex("\\.(txt|md)$", RegexOption.IGNORE_CASE), "")
                } else {
                    cur.structuredDefaultSource
                }
                offlineSlice.value = cur.copy(
                    structuredTextInput = combined,
                    structuredDefaultSource = nextSource
                )
                statusMsg.value = "$wc શબ્દો (${combined.length} અક્ષરો) ફાઇલમાંથી યથાવત્ લોડ થયા — કોઈ લિમિટ નથી અને ટોપિક આપમેળે બદલાશે નહીં."
            }.onFailure { err ->
                statusMsg.value = "ટેક્સ્ટ ફાઇલ લોડ નિષ્ફળ: ${err.localizedMessage}"
            }
        }
    }

    fun structureRawTextWithAiUnlimited() {
        val slice = offlineSlice.value
        val raw = slice.structuredTextInput.trim()
        if (raw.isBlank()) {
            statusMsg.value = "કૃપા કરીને ટેક્સ્ટ દાખલ કરો અથવા .txt ફાઇલ લોડ કરો."
            return
        }
        val taskId = "pyq_import_batch"
        activeBatchJob?.cancel()
        activeBatchJob = appScope.launch {
            lastReportState.value = null
            val subjects = uiState.value.subjects
            val microthemes = uiState.value.microthemes
            val existing = withContext(Dispatchers.IO) { repository.getAllPyqQuestionsSync() }

            offlineSlice.value = offlineSlice.value.copy(
                verbatimWarnings = emptyList(),
                verbatimStatusSummary = "",
                batchProgress = BatchImportProgress(
                    isRunning = true,
                    processed = 0,
                    total = 1,
                    phaseLabel = "AI સ્ટ્રક્ચર્ડ PYQ નિષ્કર્ષણ શરૂ..."
                )
            )
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.PYQ_IMPORT,
                title = "AI સ્ટ્રક્ચર્ડ PYQ",
                detail = "AI સ્ટ્રક્ચર્ડ PYQ નિષ્કર્ષણ શરૂ...",
                routeKey = "pyq_import"
            )
            try {
                val res = verbatimPyqService.extractVerbatimFromRawText(
                    rawText = raw,
                    sourceName = slice.structuredDefaultSource.ifBlank { "Structured Bulk Import" },
                    examCategory = slice.structuredExamCategory,
                    subjects = subjects,
                    microthemes = microthemes,
                    existingQuestions = existing,
                    onProgress = { cur, tot, phase ->
                        val safeTot = tot.coerceAtLeast(1)
                        offlineSlice.value = offlineSlice.value.copy(
                            batchProgress = BatchImportProgress(true, cur, safeTot, phase)
                        )
                        taskManager?.updateTask(taskId, phase, cur, safeTot)
                    }
                )
                res.onSuccess { out ->
                    if (out.mcqDrafts.isNotEmpty()) {
                        persistOfflineCheckpoint("AI_STRUCTURED_UNLIMITED", out.sourceName, out.mcqDrafts)
                    }
                    offlineSlice.value = offlineSlice.value.copy(
                        offlineDrafts = out.mcqDrafts,
                        verbatimMainsDrafts = out.mainsDrafts,
                        verbatimWarnings = out.warnings,
                        verbatimStatusSummary = out.statusMessage,
                        batchProgress = BatchImportProgress(),
                        activeImportTab = if (out.mcqDrafts.isNotEmpty()) OfflineImportTab.PREVIEW_EDIT else OfflineImportTab.STRUCTURED_TEXT
                    )
                    statusMsg.value = out.statusMessage
                    taskManager?.finishTask(taskId, "AI સ્ટ્રક્ચર્ડ PYQ પૂર્ણ", out.statusMessage)
                }.onFailure { err ->
                    val errMsg = "AI સ્ટ્રક્ચર્ડ નિષ્કર્ષણ નિષ્ફળ: ${VerbatimPdfPyqService.friendlyImportError(err)}"
                    offlineSlice.value = offlineSlice.value.copy(batchProgress = BatchImportProgress())
                    statusMsg.value = errMsg
                    taskManager?.finishTask(taskId, "AI સ્ટ્રક્ચર્ડ PYQ નિષ્ફળ", errMsg, isError = true)
                }
            } catch (c: CancellationException) {
                taskManager?.finishTask(taskId)
                offlineSlice.value = offlineSlice.value.copy(batchProgress = BatchImportProgress())
                throw c
            } catch (e: Exception) {
                val errMsg = "AI સ્ટ્રક્ચર્ડ નિષ્કર્ષણ નિષ્ફળ: ${e.message}"
                offlineSlice.value = offlineSlice.value.copy(batchProgress = BatchImportProgress())
                statusMsg.value = errMsg
                taskManager?.finishTask(taskId, "AI સ્ટ્રક્ચર્ડ PYQ નિષ્ફળ", errMsg, isError = true)
            }
        }
    }

    fun parseStructuredBulkOffline() {
        val slice = offlineSlice.value
        if (slice.structuredTextInput.isBlank()) {
            statusMsg.value = "કૃપા કરીને Structured Bulk Text દાખલ કરો."
            return
        }
        val taskId = "pyq_import_batch"
        activeBatchJob?.cancel()
        activeBatchJob = appScope.launch {
            lastReportState.value = null
            val subjects = uiState.value.subjects
            val microthemes = uiState.value.microthemes
            val existing = withContext(Dispatchers.IO) { repository.getAllPyqQuestionsSync() }

            offlineSlice.value = offlineSlice.value.copy(
                batchProgress = BatchImportProgress(isRunning = true, processed = 0, total = 1, phaseLabel = "સ્ટ્રક્ચર્ડ બેચ પાર્સિંગ ચાલુ છે...")
            )
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.PYQ_IMPORT,
                title = "સ્ટ્રક્ચર્ડ ટેક્સ્ટ → PYQ",
                detail = "સ્ટ્રક્ચર્ડ બેચ પાર્સિંગ ચાલુ છે...",
                routeKey = "pyq_import"
            )
            try {
                val parsed = withContext(Dispatchers.Default) {
                    OfflinePyqParsers.parseStructuredBulkText(
                        rawText = slice.structuredTextInput,
                        defaultExamCategory = slice.structuredExamCategory,
                        defaultSourceLabel = slice.structuredDefaultSource.ifBlank { "Structured Bulk Import" },
                        subjects = subjects,
                        microthemes = microthemes,
                        existingQuestions = existing,
                        onProgress = { cur, tot ->
                            val safeTot = tot.coerceAtLeast(1)
                            val lbl = "બેચ પ્રગતિ: $cur / $safeTot પ્રશ્નો"
                            offlineSlice.value = offlineSlice.value.copy(
                                batchProgress = BatchImportProgress(
                                    isRunning = true,
                                    processed = cur,
                                    total = safeTot,
                                    phaseLabel = lbl
                                )
                            )
                            taskManager?.updateTask(taskId, lbl, cur, safeTot)
                        }
                    )
                }

                persistOfflineCheckpoint(
                    mode = "STRUCTURED_TEXT",
                    summary = slice.structuredDefaultSource.ifBlank { "Structured Bulk Import" },
                    drafts = parsed
                )

                offlineSlice.value = offlineSlice.value.copy(
                    offlineDrafts = parsed,
                    batchProgress = BatchImportProgress(),
                    activeImportTab = if (parsed.isNotEmpty()) OfflineImportTab.PREVIEW_EDIT else OfflineImportTab.STRUCTURED_TEXT
                )
                val msg = if (parsed.isNotEmpty()) {
                    "${parsed.size} પ્રશ્નો Structured Bulk માંથી સફળતાપૂર્વક પાર્સ થયા."
                } else {
                    "ઓફલાઇન પેટર્ન મળ્યું નથી — 'AI થી સ્ટ્રક્ચર્ડ પ્રશ્નો બનાવો' બટન દબાવીને કોઈપણ લખાણમાંથી પ્રશ્નો બનાવો!"
                }
                statusMsg.value = msg
                taskManager?.finishTask(taskId, "સ્ટ્રક્ચર્ડ PYQ Import", msg)
            } catch (c: CancellationException) {
                taskManager?.finishTask(taskId)
                throw c
            } catch (e: Exception) {
                val errMsg = "સ્ટ્રક્ચર્ડ પાર્સિંગ નિષ્ફળ: ${e.message}"
                offlineSlice.value = offlineSlice.value.copy(batchProgress = BatchImportProgress())
                statusMsg.value = errMsg
                taskManager?.finishTask(taskId, "સ્ટ્રક્ચર્ડ પાર્સિંગ નિષ્ફળ", errMsg, isError = true)
            }
        }
    }

    // --- Mode 4: Preview, Filter, Duplicate Handling, Edit & Save ---
    fun updateOfflineDraft(updated: OfflinePyqDraft) {
        val currentList = offlineSlice.value.offlineDrafts
        val old = currentList.find { it.tempId == updated.tempId }
        val existingQuestions = uiState.value.questions
        val others = currentList.filter { it.tempId != updated.tempId }

        val recomputed = if (old == null ||
            old.questionText != updated.questionText ||
            old.optionA != updated.optionA ||
            old.optionB != updated.optionB
        ) {
            val dup = OfflineSubjectMapper.findDuplicateMatchDetailed(updated, existingQuestions, others)
            if (dup != null) {
                OfflinePyqParsers.applyDuplicateMatch(updated, dup)
            } else {
                updated.copy(
                    isDuplicate = false,
                    duplicateMatchQuestionId = null,
                    duplicateMatchPreview = ""
                )
            }
        } else {
            updated
        }

        val finalized = OfflinePyqParsers.finalizeDraftStatus(recomputed)
        offlineSlice.value = offlineSlice.value.copy(
            offlineDrafts = currentList.map { if (it.tempId == finalized.tempId) finalized else it }
        )
    }

    fun removeOfflineDraft(tempId: String) {
        offlineSlice.value = offlineSlice.value.copy(
            offlineDrafts = offlineSlice.value.offlineDrafts.filterNot { it.tempId == tempId }
        )
    }

    fun setAllOfflineSelected(selected: Boolean) {
        offlineSlice.value = offlineSlice.value.copy(
            offlineDrafts = offlineSlice.value.offlineDrafts.map { d ->
                val allowSelect = when {
                    !selected -> false
                    d.status == DraftStatus.INCOMPLETE_QUESTION -> false
                    d.isDuplicate && d.duplicateResolution == DuplicateResolution.SKIP -> false
                    else -> true
                }
                d.copy(selected = allowSelect)
            }
        )
    }

    fun setDuplicateResolution(tempId: String, resolution: DuplicateResolution) {
        val target = offlineSlice.value.offlineDrafts.find { it.tempId == tempId } ?: return
        val updated = OfflinePyqParsers.finalizeDraftStatus(
            target.copy(
                duplicateResolution = resolution,
                selected = resolution != DuplicateResolution.SKIP,
                reviewedByUser = resolution == DuplicateResolution.REVIEW || target.reviewedByUser
            )
        )
        offlineSlice.value = offlineSlice.value.copy(
            offlineDrafts = offlineSlice.value.offlineDrafts.map { if (it.tempId == tempId) updated else it }
        )
    }

    fun addAttachmentImagesToOfflineDraft(tempId: String, uris: List<Uri>) = launchSafe {
        val draft = offlineSlice.value.offlineDrafts.find { it.tempId == tempId } ?: return@launchSafe
        val savedPaths = uris.mapNotNull { MediaStorageAndBitmapUtils.copyImageUriToLocalFile(app, it, "pyq_att") }
        if (savedPaths.isNotEmpty()) {
            updateOfflineDraft(draft.copy(attachedImagePaths = draft.attachedImagePaths + savedPaths))
        }
    }

    fun addCameraImageToOfflineDraft(tempId: String, file: File) = launchSafe {
        val draft = offlineSlice.value.offlineDrafts.find { it.tempId == tempId } ?: return@launchSafe
        val savedPath = MediaStorageAndBitmapUtils.copyFileToLocalMedia(app, file, "pyq_cam") ?: return@launchSafe
        updateOfflineDraft(draft.copy(attachedImagePaths = draft.attachedImagePaths + savedPath))
    }

    fun saveSelectedOfflineDrafts() = appScope.launch {
        val taskId = "pyq_save_batch"
        val allDrafts = offlineSlice.value.offlineDrafts
        val selectedDrafts = allDrafts.filter { it.selected }
        if (selectedDrafts.isEmpty()) {
            statusMsg.value = "સેવ કરવા માટે ઓછામાં ઓછો એક માન્ય પ્રશ્ન પસંદ કરો."
            return@launch
        }
        val incompleteSelected = selectedDrafts.count { it.status == DraftStatus.INCOMPLETE_QUESTION }
        if (incompleteSelected > 0) {
            statusMsg.value = "$incompleteSelected અધૂરા (Incomplete) પ્રશ્નો સેવ થઈ શકતા નથી — કૃપા કરીને Edit કરીને પૂર્ણ કરો અથવા પસંદગી દૂર કરો."
            return@launch
        }

        val skippedDups = selectedDrafts.count { it.isDuplicate && it.duplicateResolution == DuplicateResolution.SKIP }
        val toSave = selectedDrafts.filterNot { it.isDuplicate && it.duplicateResolution == DuplicateResolution.SKIP }
        if (toSave.isEmpty()) {
            statusMsg.value = "પસંદ કરેલા પ્રશ્નો ડુપ્લિકેટ હોવાથી અવગણ્યા (Save Separate પસંદ કરી શકો છો)."
            return@launch
        }
        taskManager?.startTask(
            id = taskId,
            type = AppBackgroundTaskType.PYQ_IMPORT,
            title = "PYQ બેંકમાં સેવ",
            detail = "${toSave.size} પ્રશ્નો સાચવાઈ રહ્યા છે...",
            routeKey = "pyq_import"
        )

        try {
        val items = toSave.map { d ->
            // New questions always enter unverified regardless of draft state.
            val verification = "NOT_VERIFIED"
            val entity = PyqQuestionEntity(
                questionText = d.questionText.trim(),
                optionA = d.optionA.trim(),
                optionB = d.optionB.trim(),
                optionC = d.optionC.trim(),
                optionD = d.optionD.trim(),
                correctOption = d.correctOption.trim(),
                explanation = d.explanation.trim(),
                examYear = d.examYear,
                subjectId = d.subjectId,
                // The source box is only filled when the user actually wrote a
                // source — never the imported PDF/photo's file name (that name is
                // kept for the import report only), so an empty source stays empty.
                sourcePdfName = OfflineImportSavePolicy.sourceForSave(d),
                sourcePageNumber = d.pageNumber,
                verificationStatus = verification,
                needsReview = verification != "VERIFIED",
                contentHash = OfflineSubjectMapper.computeNormalizedHash(d.questionText, d.optionA, d.optionB),
                topicName = OfflineSubjectMapper.resolveImportTopicName(
                    d.topicName, d.suggestedMicrothemeIds, uiState.value.microthemes
                ),
                examName = d.examName.ifBlank { d.examCategory },
                paper = d.paper,
                questionType = d.questionType,
                solutionMethod = d.solutionMethod,
                originalLanguage = d.detectedLanguage,
                originalText = d.questionText.trim(),
                officialKeyReference = OfflineImportSavePolicy.officialKeyReferenceForSave(d),
                // A source is stored only when it is actually written inside the question
                // (NCERT/BOOK/other); questions without a written source get no source.
                sourceBook = QuestionSourceExtractor.extractSource(d.questionText, d.explanation),
                imagePathsJson = jsonCodec.encodeToString(d.attachedImagePaths),
                examCategory = d.examCategory,
                statementsJson = jsonCodec.encodeToString(d.statements),
                extraOptionsJson = jsonCodec.encodeToString(d.extraOptions),
                additionalNotes = d.additionalNotes.trim()
            )
            val forceSeparate = d.forceSaveAsSeparate
            Triple(entity, d.suggestedMicrothemeIds, forceSeparate)
        }

        val sourceSummary = toSave.map { it.sourceLabel }.filter { it.isNotBlank() }.distinct().joinToString(", ").take(120)
        val extractionMode = toSave.firstOrNull()?.importMode ?: "BULK_TEXT"

        val report = repository.importOfflinePyqsBatch(
            items = items,
            sourceSummary = sourceSummary.ifBlank { "Offline PYQ Import" },
            totalDetected = allDrafts.size,
            requiringReview = allDrafts.count { it.status != DraftStatus.SUCCESSFULLY_PARSED },
            skippedDuplicatesCount = skippedDups,
            failedPagesCsv = offlineSlice.value.pdfOutcome?.scannedOrEmptyPages?.joinToString(",") ?: "",
            extractionMode = extractionMode
        )

        repository.getLatestRecoverableImportJob("PYQ_OFFLINE")?.let { repository.deleteImportJob(it) }
        lastReportState.value = report
        offlineSlice.value = offlineSlice.value.copy(
            offlineDrafts = emptyList(),
            pdfSources = emptyList(),
            pdfOutcome = null,
            previewStatusFilter = null,
            recoverableOfflineJob = null,
            batchProgress = BatchImportProgress()
        )
        val savedMsg = "${report.importedCount} પ્રશ્નો PYQ બેંકમાં સફળતાપૂર્વક સેવ થયા!"
        statusMsg.value = savedMsg
        taskManager?.finishTask(taskId, "PYQ સેવ પૂર્ણ", savedMsg)
        } catch (c: CancellationException) {
            taskManager?.finishTask(taskId)
            throw c
        } catch (e: Exception) {
            val errMsg = "PYQ સેવ કરવામાં નિષ્ફળ: ${e.message}"
            statusMsg.value = errMsg
            taskManager?.finishTask(taskId, "PYQ સેવ નિષ્ફળ", errMsg, isError = true)
        }
    }

    private fun restoreFinishedVerbatimBatch(jobs: List<ImportJobEntity>, importTaskActive: Boolean) {
        val slice = offlineSlice.value
        val job = VerbatimBatchHandoff.pendingJob(
            jobs = jobs,
            lastRestoredJobId = verbatimRestoredJobId,
            // "Running" means THIS ViewModel's job or any live PYQ-import task in this process:
            // after the app is killed and reopened the job is gone even though its checkpoint is
            // still marked RUNNING — that is exactly the partial batch we want back.
            batchRunning = activeBatchJob?.isActive == true || importTaskActive,
            hasPreviewDrafts = slice.offlineDrafts.isNotEmpty()
        ) ?: return
        val restored = runCatching {
            jsonCodec.decodeFromString<List<OfflinePyqDraft>>(job.stagedPreviewJson)
        }.getOrDefault(emptyList())
        if (restored.isEmpty()) return
        verbatimRestoredJobId = job.id
        offlineSlice.value = slice.copy(
            offlineDrafts = slice.pdfDefaults.applyToAll(restored),
            activeImportTab = OfflineImportTab.PREVIEW_EDIT,
            recoverableOfflineJob = null,
            batchProgress = BatchImportProgress(),
            // Keep the source visible in Preview & Save so a batch restored after the app was
            // stopped in the background is obviously the same scan the user started.
            verbatimStatusSummary = "પુનઃસ્થાપિત: ${job.sourceSummary} (${job.extractionMode})"
        )
        statusMsg.value = if (VerbatimBatchHandoff.isPartial(job)) {
            "અધૂરું સ્કેન (એપ બેકગ્રાઉન્ડમાં અટકી ગયું): અહીં સુધીના ${restored.size} પ્રશ્નો Preview & Save માં સેવ માટે તૈયાર છે."
        } else {
            "AI સચોટ સ્કેન પૂર્ણ: ${restored.size} પ્રશ્નો Preview & Save માં સેવ માટે બાકી છે."
        }
    }

    fun discardOfflineDrafts() {
        launchSafe {
            repository.getLatestRecoverableImportJob("PYQ_OFFLINE")?.let { repository.deleteImportJob(it) }
        }
        refreshVerbatimResume()
        offlineSlice.value = offlineSlice.value.copy(
            offlineDrafts = emptyList(),
            pdfOutcome = null,
            previewStatusFilter = null,
            recoverableOfflineJob = null,
            batchProgress = BatchImportProgress()
        )
    }

    fun resumeRecoverableOfflineJob() {
        val job = offlineSlice.value.recoverableOfflineJob ?: return
        val restored = runCatching {
            jsonCodec.decodeFromString<List<OfflinePyqDraft>>(job.stagedPreviewJson)
        }.getOrDefault(emptyList())
        if (restored.isEmpty()) {
            discardRecoverableOfflineJob()
            return
        }
        offlineSlice.value = offlineSlice.value.copy(
            offlineDrafts = offlineSlice.value.pdfDefaults.applyToAll(restored),
            activeImportTab = OfflineImportTab.PREVIEW_EDIT,
            recoverableOfflineJob = null
        )
        statusMsg.value = "${restored.size} અધૂરા ઇમ્પોર્ટ પ્રશ્નો પુનઃસ્થાપિત થયા."
    }

    fun discardRecoverableOfflineJob() = launchSafe {
        offlineSlice.value.recoverableOfflineJob?.let { repository.deleteImportJob(it) }
        offlineSlice.value = offlineSlice.value.copy(recoverableOfflineJob = null)
    }

    private suspend fun persistOfflineCheckpoint(
        mode: String,
        summary: String,
        drafts: List<OfflinePyqDraft>,
        status: String = VerbatimBatchHandoff.STATUS_FINISHED
    ) {
        if (drafts.isEmpty()) return
        runCatching {
            val encoded = jsonCodec.encodeToString(drafts)
            // Guard against SQLite CursorWindow (~2 MB) crash on massive unlimited batches
            if (encoded.length > 900_000) return@runCatching
            repository.getLatestRecoverableImportJob("PYQ_OFFLINE")?.let { repository.deleteImportJob(it) }
            val job = ImportJobEntity(
                importTarget = "PYQ_OFFLINE",
                extractionMode = mode,
                sourceSummary = summary,
                totalPages = drafts.size,
                completedPages = drafts.size,
                status = status,
                stagedPreviewJson = encoded
            )
            repository.upsertImportJob(job)
        }
    }

    private fun countWordsFast(text: String): Int {
        var count = 0
        var inWord = false
        for (ch in text) {
            if (ch.isWhitespace()) {
                inWord = false
            } else if (!inWord) {
                inWord = true
                count++
            }
        }
        return count
    }

    private fun draftToStubEntity(d: OfflinePyqDraft): PyqQuestionEntity = PyqQuestionEntity(
        id = 0L,
        questionText = d.questionText,
        optionA = d.optionA,
        optionB = d.optionB,
        optionC = d.optionC,
        optionD = d.optionD,
        examYear = d.examYear,
        contentHash = OfflineSubjectMapper.computeNormalizedHash(d.questionText, d.optionA, d.optionB)
    )

    // --- Legacy direct PDF importer preserved for compatibility ---
    fun extractPdfForPreview(uri: Uri, startPage: Int, maxPages: Int) = appScope.launch {
        val taskId = "pyq_legacy_pdf"
        lastReportState.value = null
        importProgress.value = 0 to maxPages
        taskManager?.startTask(
            id = taskId,
            type = AppBackgroundTaskType.PYQ_IMPORT,
            title = "PDF → PYQ નિષ્કર્ષણ",
            detail = "PDF સ્કેન થઈ રહી છે...",
            routeKey = "pyq_import",
            progressCurrent = 0,
            progressTotal = maxPages.coerceAtLeast(1)
        )
        runCatching {
            importer.extractFromPdfUri(
                uri = uri,
                subjects = uiState.value.subjects,
                microthemes = uiState.value.microthemes,
                startPage = startPage,
                maxPages = maxPages,
                onProgress = { cur, tot ->
                    importProgress.value = cur to tot
                    taskManager?.updateTask(taskId, "પૃષ્ઠ $cur/$tot", cur, tot.coerceAtLeast(1))
                }
            )
        }.onSuccess { result ->
            previewState.value = result
            importProgress.value = null
            val msg = "${result.candidates.size} પ્રશ્નો મળ્યા (${result.totalPagesScanned} પૃષ્ઠો)"
            statusMsg.value = msg
            taskManager?.finishTask(taskId, "PDF → PYQ પૂર્ણ", msg)
        }.onFailure { err ->
            importProgress.value = null
            val msg = "PDF નિષ્કર્ષણ નિષ્ફળ: ${err.message}"
            statusMsg.value = msg
            taskManager?.finishTask(taskId, "PDF નિષ્કર્ષણ નિષ્ફળ", msg, isError = true)
        }
    }

    fun updateCandidate(updated: ExtractedPyqCandidate) {
        val current = previewState.value ?: return
        previewState.value = current.copy(
            candidates = current.candidates.map { if (it.tempId == updated.tempId) updated else it }
        )
    }

    fun approveAndImportPreview() = appScope.launch {
        try {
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
                // Store the source only when the question writes one (NCERT/BOOK/other).
                sourceBook = QuestionSourceExtractor.extractSource(c.questionText, c.explanation),
                verificationStatus = "NOT_VERIFIED",
                needsReview = true,
                topicName = OfflineSubjectMapper.resolveImportTopicName(
                    c.topicName, c.suggestedMicrothemeIds, uiState.value.microthemes
                ),
                contentHash = repository.computeQuestionHash(c.questionText, c.optionA, c.optionB)
            )
            entity to c.suggestedMicrothemeIds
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
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            statusMsg.value = "પ્રશ્નો આયાત કરવામાં નિષ્ફળ: ${e.message}"
        }
    }

    fun discardPreview() {
        previewState.value = null
    }

    fun saveExam(exam: ExamEntity) = launchSafe {
        repository.saveOrRenameExam(exam)
        statusMsg.value = if (exam.id == 0L) "નવી પરીક્ષા ઉમેરાઈ!" else "પરીક્ષાનું નામ/માહિતી સમગ્ર એપમાં અપડેટ થઈ!"
    }

    fun moveExamOrder(exam: ExamEntity, delta: Int) = launchSafe {
        repository.moveExamOrder(exam, delta)
    }

    fun deleteExam(exam: ExamEntity, moveContentToExamId: Long? = null) = launchSafe {
        repository.deleteExam(exam, moveContentToExamId, mainsStage = _stageFilter.value == PyqStage.MAINS)
        statusMsg.value = if (moveContentToExamId != null) "પરીક્ષા ડિલીટ થઈ અને સામગ્રી ખસેડાઈ" else "પરીક્ષા ડિલીટ થઈ"
    }

    fun saveSubject(subject: SubjectEntity) = launchSafe {
        // A NEW subject is created only in the stage this module is scoped to
        // (પ્રિલિમ્સ / મેઇન્સ), so one stage's catalogue never changes the other's.
        repository.addOrUpdateSubject(subject, mainsTarget = _stageFilter.value == PyqStage.MAINS)
        statusMsg.value = if (subject.id == 0L) "નવો વિષય ઉમેરાયો!" else "વિષય સમગ્ર એપમાં અપડેટ થયો!"
    }

    fun moveSubjectOrder(subject: SubjectEntity, delta: Int) = launchSafe {
        repository.moveSubjectOrder(subject, delta)
    }

    fun moveSubjectToExam(subject: SubjectEntity, targetExamId: Long?, alsoMovePyqs: Boolean = true) = launchSafe {
        repository.moveSubjectToExam(subject, targetExamId, alsoMovePyqs)
        statusMsg.value = "વિષય પસંદ કરેલ પરીક્ષા સાથે લિંક/ખસેડાયો!"
    }

    fun deleteSubject(subject: SubjectEntity, moveContentToSubjectId: Long? = null) = launchSafe {
        repository.deleteSubject(subject, moveContentToSubjectId)
        statusMsg.value = if (moveContentToSubjectId != null) "વિષય ડિલીટ થયો અને બધો ડેટા ખસેડાયો" else "વિષય ડિલીટ થયો"
    }

    fun addCustomMicrotheme(subjectId: Long, name: String, historicalCount: Int, notes: String = "") = launchSafe {
        if (name.isNotBlank()) {
            repository.addCustomMicrotheme(subjectId, name, historicalCount, notes)
            statusMsg.value = "નવી માઇક્રોથીમ ઉમેરાઈ!"
        }
    }

    fun updateMicrotheme(microtheme: MicrothemeEntity) = launchSafe {
        repository.updateMicrotheme(microtheme)
        statusMsg.value = "માઇક્રોથીમ સમગ્ર એપમાં અપડેટ થઈ!"
    }

    fun moveMicrothemeToSubject(microtheme: MicrothemeEntity, targetSubjectId: Long, alsoMoveLinkedPyqs: Boolean = true, targetTopicId: Long? = null) = launchSafe {
        repository.moveMicrothemeToSubject(microtheme, targetSubjectId, alsoMoveLinkedPyqs, targetTopicId)
        statusMsg.value = "માઇક્રોથીમ નવા વિષયમાં ખસેડાઈ!"
    }

    fun transferMicrothemeLinks(fromMicroId: Long, toMicroId: Long, removeFromSource: Boolean) = launchSafe {
        repository.transferMicrothemeLinks(fromMicroId, toMicroId, removeFromSource)
        statusMsg.value = "માઇક્રોથીમ PYQ લિંક્સ ટ્રાન્સફર થયા!"
    }

    fun deleteMicrotheme(microtheme: MicrothemeEntity, moveLinksToMicroId: Long? = null) = launchSafe {
        repository.deleteMicrotheme(microtheme, moveLinksToMicroId)
        statusMsg.value = "માઇક્રોથીમ ડિલીટ થઈ"
    }

    fun addManualPyq(question: PyqQuestionEntity, microthemeIds: List<Long>) = launchSafe {
        if (!question.hasQuestionMediaOrText()) return@launchSafe
        repository.addManualPyq(question, microthemeIds)
        statusMsg.value = "નવો PYQ પ્રશ્ન ઉમેરાયો!"
    }

    fun updateQuestion(question: PyqQuestionEntity) = launchSafe {
        repository.updateQuestionPreservingHistory(question)
    }

    /**
     * ઓટો-ચકાસણી: દરેક પ્રશ્નનું સ્વરૂપ (સ્થિર / મિક્સ) પ્રશ્નના શબ્દો અને સ્રોત પરથી ગણીને
     * સાચવે. ફક્ત એ પ્રશ્નો માટે જે હજી અનિશ્ચિત છે — યુઝરે જાતે નક્કી કરેલું ક્યારેય બદલાતું નથી.
     * સ્પષ્ટ સંકેત ન હોય તો પ્રશ્ન અનિશ્ચિત જ રહે, એટલે કોષ્ટક ખોટો આંકડો ન બતાવે.
     */
    fun autoClassifyQuestionNatures(announce: Boolean = true) = launchSafe(Dispatchers.IO) {
        val questions = repository.getAllPyqQuestionsSync()
        var statics = 0
        var mixes = 0
        var stillUnknown = 0
        val updates = HashMap<Long, String>()
        questions.forEach { question ->
            if (question.questionNature.isNotBlank()) return@forEach
            when (PyqNature.classify(question)) {
                PyqNature.STATIC -> {
                    updates[question.id] = PyqNature.STATIC
                    statics++
                }
                PyqNature.MIX -> {
                    updates[question.id] = PyqNature.MIX
                    mixes++
                }
                else -> stillUnknown++
            }
        }
        if (updates.isNotEmpty()) repository.setQuestionNatures(updates)
        if (announce) {
            statusMsg.value = if (statics + mixes == 0) {
                "બધા પ્રશ્નો પહેલેથી ચકાસાયેલા છે • $stillUnknown અનિશ્ચિત રહ્યા."
            } else {
                "ઓટો-ચકાસણી: $statics સ્થિર • $mixes મિક્સ • $stillUnknown અનિશ્ચિત (જાતે બદલી શકાય)"
            }
        }
    }

    /** એક પ્રશ્નનું સ્વરૂપ યુઝર જાતે નક્કી કરે ("" = અનિશ્ચિત). */
    fun setQuestionNature(questionId: Long, nature: String) = launchSafe {
        repository.setQuestionNature(questionId, nature)
    }

    /** Manual "🔁 ફક્ત ડુપ્લિકેટ" override for one question. */
    fun setPyqDuplicateOverride(question: PyqQuestionEntity, override: Int) = launchSafe {
        repository.setPyqDuplicateOverride(question.id, override)
        statusMsg.value = when (override) {
            PyqDuplicateOverride.FORCE_IN -> "🔁 ડુપ્લિકેટમાં નાખ્યો — ફક્ત ડુપ્લિકેટ વ્યૂમાં બતાવાશે."
            PyqDuplicateOverride.FORCE_OUT -> "✓ ડુપ્લિકેટ યાદીમાંથી કાઢ્યો."
            else -> "↺ ડુપ્લિકેટ ઓટોમેટિક સેટ થયું."
        }
    }

    /** Same override for a whole selection (bulk bar). */
    fun setPyqDuplicateOverrideForIds(ids: List<Long>, override: Int) = launchSafe {
        repository.setPyqDuplicateOverrideForIds(ids, override)
        statusMsg.value = when (override) {
            PyqDuplicateOverride.FORCE_IN -> "🔁 ${ids.size} પ્રશ્નો ડુપ્લિકેટમાં નાખ્યા."
            PyqDuplicateOverride.FORCE_OUT -> "✓ ${ids.size} પ્રશ્નો ડુપ્લિકેટમાંથી કાઢ્યા."
            else -> "↺ ${ids.size} પ્રશ્નો ડુપ્લિકેટ ઓટોમેટિક સેટ થયા."
        }
    }

    fun saveFullPyqAndMicrothemes(question: PyqQuestionEntity, selectedMicrothemeIds: List<Long>) = launchSafe {
        if (question.id == 0L) {
            if (question.hasQuestionMediaOrText()) {
                repository.addManualPyq(question, selectedMicrothemeIds)
                statusMsg.value = "નવો PYQ પ્રશ્ન ઉમેરાયો!"
            }
        } else {
            val existingLinks = uiState.value.questionMicrothemeLinks
                .filter { it.questionId == question.id }
                .map { it.microthemeId }
                .toSet()
            val desired = selectedMicrothemeIds.toSet()
            repository.updateQuestionPreservingHistory(question)
            (desired - existingLinks).forEach { mId -> repository.linkQuestionToMicrotheme(question.id, mId) }
            (existingLinks - desired).forEach { mId -> repository.unlinkQuestionFromMicrotheme(question.id, mId) }
            statusMsg.value = "PYQ પ્રશ્ન અને લિંક્સ અપડેટ થયા!"
        }
    }

    fun movePyq(
        questionId: Long,
        targetExamId: Long?,
        targetSubjectId: Long?,
        moveMicrothemePair: Pair<Long?, Long>? = null
    ) = launchSafe {
        repository.movePyq(questionId, targetExamId, targetSubjectId, moveMicrothemePair)
        statusMsg.value = "PYQ સફળતાપૂર્વક ખસેડાયો!"
    }

    fun deletePyq(question: PyqQuestionEntity) = launchSafe {
        repository.deletePyq(question)
        statusMsg.value = "PYQ ડિલીટ થયો"
    }

    fun deletePyqsByIds(ids: List<Long>) = launchSafe {
        repository.deletePyqsByIds(ids)
        statusMsg.value = "${ids.size} PYQ ડિલીટ થયા"
    }

    fun deleteAllPyqs() = launchSafe {
        repository.deleteAllPyqs()
        statusMsg.value = "એપમાંથી બધા PYQs ડિલીટ થયા"
    }

    /** બધા વર્ષ વિભાગ: એક વર્ષના બધા PYQ બીજા વર્ષમાં ખસેડો. */
    fun movePyqsExamYear(fromYear: Int, toYear: Int) = launchSafe {
        if (fromYear == toYear || toYear !in 1990..2100) return@launchSafe
        repository.movePyqsExamYear(fromYear, toYear, mainsStage = _stageFilter.value == PyqStage.MAINS)
        statusMsg.value = "વર્ષ $fromYear ના બધા PYQ → $toYear ખસેડાયા"
    }

    /** બધા વર્ષ વિભાગ: એક વર્ષના બધા PYQ કાયમી ડિલીટ કરો. */
    fun deletePyqsByExamYear(year: Int) = launchSafe {
        repository.deletePyqsByExamYear(year, mainsStage = _stageFilter.value == PyqStage.MAINS)
        statusMsg.value = "વર્ષ $year ના બધા PYQ ડિલીટ થયા"
    }

    fun repairPyqs(customNoisePhrases: List<String> = emptyList()) = launchSafe(Dispatchers.IO) {
        val report = runCatching { repository.repairExistingPyqs(customNoisePhrases) }
            .onFailure { statusMsg.value = "રિપેર નિષ્ફળ: ${it.message}" }
            .getOrNull() ?: return@launchSafe
        statusMsg.value = if (report.repairedCount == 0) {
            "બધા ${report.scannedCount} પ્રશ્નો પહેલેથી જ સાફ અને 4-ઓપ્શન ફોર્મેટમાં છે!"
        } else {
            "${report.repairedCount} / ${report.scannedCount} પ્રશ્નો રિપેર થયા (${report.optionsSplitCount} માં 4 ઓપ્શન અલગ કર્યા, ${report.watermarkCleanedCount} માંથી વોટરમાર્ક/નંબર સાફ કર્યા)"
        }
    }

    fun moveQuestionToMicrotheme(questionId: Long, fromMicrothemeId: Long?, toMicrothemeId: Long) = launchSafe {
        repository.moveQuestionToMicrotheme(questionId, fromMicrothemeId, toMicrothemeId)
        statusMsg.value = "પ્રશ્ન સફળતાપૂર્વક નવી માઇક્રોથીમમાં ખસેડ્યો (ઇતિહાસ અને નોંધો સુરક્ષિત)!"
    }

    fun linkQuestionToMicrotheme(questionId: Long, microthemeId: Long) = launchSafe {
        repository.linkQuestionToMicrotheme(questionId, microthemeId)
    }

    fun unlinkQuestionFromMicrotheme(questionId: Long, microthemeId: Long) = launchSafe {
        repository.unlinkQuestionFromMicrotheme(questionId, microthemeId)
    }

    fun createPyqLink(sourceId: Long, targetId: Long, type: String, note: String) = launchSafe {
        val ok = repository.createPyqLink(sourceId, targetId, type, note)
        statusMsg.value = if (ok) "PYQ જોડાણ સફળતાપૂર્વક સાચવાયું!" else "આ જોડાણ પહેલેથી જ મોજૂદ છે અથવા માન્ય નથી."
    }

    fun updatePyqLink(link: PyqLinkEntity) = launchSafe {
        repository.updatePyqLink(link)
    }

    fun deletePyqLink(link: PyqLinkEntity) = launchSafe {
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
        negativeMarkingEnabled: Boolean = true,
        onSaved: (Long) -> Unit
    ) = launchSafe {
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
            startedAt = startedAt,
            negativeMarkingEnabled = negativeMarkingEnabled
        )
        onSaved(id)
    }

    fun exportPracticeResultPdf(summary: ExportedResultSummary, onReady: (File) -> Unit) = launchSafe {
        val file = withContext(Dispatchers.IO) { PyqResultExporter.exportResultPdf(app, summary) }
        onReady(file)
    }

    fun exportPracticeResultImage(summary: ExportedResultSummary, onReady: (File) -> Unit) = launchSafe {
        val file = withContext(Dispatchers.IO) { PyqResultExporter.exportResultImage(app, summary) }
        onReady(file)
    }

    fun saveOmrSheet(
        sheet: OmrSheetEntity,
        logStudyTime: Boolean = false,
        statusNotice: String? = null,
        onSaved: (Long) -> Unit = {}
    ) = launchSafe {
        val savedId = repository.upsertOmrSheet(sheet, logStudyTime)
        if (!statusNotice.isNullOrBlank()) {
            statusMsg.value = statusNotice
        }
        onSaved(savedId)
    }

    fun deleteOmrSheet(sheet: OmrSheetEntity) = launchSafe {
        repository.deleteOmrSheet(sheet)
        statusMsg.value = "OMR શીટ કાઢી નાખી"
    }
}

private data class P5<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
private data class P4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
