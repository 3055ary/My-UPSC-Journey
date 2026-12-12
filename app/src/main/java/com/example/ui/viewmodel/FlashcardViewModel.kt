package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.GeminiImportService
import com.example.data.db.FlashcardDeckEntity
import com.example.data.db.FlashcardEntity
import com.example.data.db.FlashcardReviewHistoryEntity
import com.example.data.db.ImportJobEntity
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqImportReportEntity
import com.example.data.db.SubjectEntity
import com.example.data.importengine.ExtractionMode
import com.example.data.importengine.FlashcardCardType
import com.example.data.importengine.ImportProgressState
import com.example.data.importengine.ImportSourceDescriptor
import com.example.data.importengine.InputLanguage
import com.example.data.importengine.MediaStorageAndBitmapUtils
import com.example.data.importengine.OutputLanguage
import com.example.data.importengine.UnifiedFlashcardDraft
import com.example.data.importengine.UnifiedImportEngine
import com.example.data.preferences.UserPreferences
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
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class DeckExportPayload(
    val deckTitle: String,
    val description: String = "",
    val cards: List<CardExportItem>
)

@Serializable
data class CardExportItem(
    val frontText: String,
    val backText: String,
    val notes: String = ""
)

data class FlashcardsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val decks: List<FlashcardDeckEntity> = emptyList(),
    val cards: List<FlashcardEntity> = emptyList(),
    val history: List<FlashcardReviewHistoryEntity> = emptyList(),
    val subjects: List<SubjectEntity> = emptyList(),
    val microthemes: List<MicrothemeEntity> = emptyList(),
    val lastUndoCardSnapshot: FlashcardEntity? = null,
    // Smart Flashcards Import Engine State
    val stagedSources: List<ImportSourceDescriptor> = emptyList(),
    val extractionMode: ExtractionMode = ExtractionMode.AUTO,
    val inputLanguage: InputLanguage = InputLanguage.AUTO_DETECT,
    val outputLanguage: OutputLanguage = OutputLanguage.ORIGINAL,
    val selectedCardTypes: Set<FlashcardCardType> = FlashcardCardType.entries.toSet(),
    val fullPdf: Boolean = false,
    val pageStart: Int = 1,
    val pageEnd: Int = 10,
    val unifiedProgress: ImportProgressState = ImportProgressState(),
    val unifiedDrafts: List<UnifiedFlashcardDraft> = emptyList(),
    val recoverableJob: ImportJobEntity? = null,
    val lastImportReport: PyqImportReportEntity? = null,
    val statusMessage: String? = null
)

private data class FlashImportConfig(
    val mode: ExtractionMode = ExtractionMode.AUTO,
    val inputLang: InputLanguage = InputLanguage.AUTO_DETECT,
    val outputLang: OutputLanguage = OutputLanguage.ORIGINAL,
    val selectedTypes: Set<FlashcardCardType> = FlashcardCardType.entries.toSet(),
    val fullPdf: Boolean = false,
    val pageStart: Int = 1,
    val pageEnd: Int = 10
)

class FlashcardViewModel(
    private val app: Application,
    private val repository: AppRepository
) : ViewModel() {

    private val geminiService = GeminiImportService()
    private val unifiedEngine = UnifiedImportEngine(app, geminiService)
    private val exportCodec = Json { prettyPrint = true; ignoreUnknownKeys = true }

    private val undoSnapshot = MutableStateFlow<FlashcardEntity?>(null)
    private val stagedSourcesFlow = MutableStateFlow<List<ImportSourceDescriptor>>(emptyList())
    private val importConfigFlow = MutableStateFlow(FlashImportConfig())
    private val unifiedProgressFlow = MutableStateFlow(ImportProgressState())
    private val unifiedDraftsFlow = MutableStateFlow<List<UnifiedFlashcardDraft>>(emptyList())
    private val recoverableJobFlow = MutableStateFlow<ImportJobEntity?>(null)
    private val lastReportFlow = MutableStateFlow<PyqImportReportEntity?>(null)
    private val statusMsgFlow = MutableStateFlow<String?>(null)

    private var activeImportJob: Job? = null
    @Volatile
    private var pauseRequested = false

    init {
        viewModelScope.launch {
            recoverableJobFlow.value = repository.getLatestRecoverableImportJob("FLASHCARD")
        }
    }

    private val coreFlow = combine(
        repository.preferencesFlow,
        repository.decksFlow,
        repository.cardsFlow,
        repository.reviewHistoryFlow
    ) { prefs, decks, cards, hist ->
        Quad(prefs, decks, cards, hist)
    }

    private val metaFlow = combine(
        repository.subjectsFlow,
        repository.microthemesFlow,
        undoSnapshot,
        lastReportFlow,
        statusMsgFlow
    ) { subjects, microthemes, undo, rep, msg ->
        Quint(subjects, microthemes, undo, rep, msg)
    }

    private val importFlow = combine(
        stagedSourcesFlow,
        importConfigFlow,
        unifiedProgressFlow,
        unifiedDraftsFlow,
        recoverableJobFlow
    ) { srcs, cfg, prog, drafts, rec ->
        Quint(srcs, cfg, prog, drafts, rec)
    }

    val uiState: StateFlow<FlashcardsUiState> = combine(
        coreFlow,
        metaFlow,
        importFlow
    ) { core, meta, imp ->
        FlashcardsUiState(
            preferences = core.first,
            decks = core.second,
            cards = core.third,
            history = core.fourth,
            subjects = meta.a,
            microthemes = meta.b,
            lastUndoCardSnapshot = meta.c,
            lastImportReport = meta.d,
            statusMessage = meta.e,
            stagedSources = imp.a,
            extractionMode = imp.b.mode,
            inputLanguage = imp.b.inputLang,
            outputLanguage = imp.b.outputLang,
            selectedCardTypes = imp.b.selectedTypes,
            fullPdf = imp.b.fullPdf,
            pageStart = imp.b.pageStart,
            pageEnd = imp.b.pageEnd,
            unifiedProgress = imp.c,
            unifiedDrafts = imp.d,
            recoverableJob = imp.e
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FlashcardsUiState()
    )

    fun clearStatus() { statusMsgFlow.value = null }

    // --- Unified Smart Flashcard Import ---
    fun addSourceUris(uris: List<Uri>) = viewModelScope.launch {
        val descriptors = unifiedEngine.buildDescriptors(uris)
        if (descriptors.isEmpty()) {
            statusMsgFlow.value = "પસંદ કરેલ ફાઇલો વાંચી શકાઈ નહીં"
            return@launch
        }
        stagedSourcesFlow.value = stagedSourcesFlow.value + descriptors
        val maxPages = stagedSourcesFlow.value.filter { it.isPdf }.maxOfOrNull { it.pageCount }
        if (maxPages != null && importConfigFlow.value.pageEnd > maxPages) {
            importConfigFlow.value = importConfigFlow.value.copy(pageEnd = maxPages.coerceAtLeast(1))
        }
    }

    fun addCameraCapture(file: File, displayName: String) = viewModelScope.launch {
        val localPath = MediaStorageAndBitmapUtils.copyFileToLocalMedia(app, file, "fc_cam") ?: return@launch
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
        importConfigFlow.value = importConfigFlow.value.copy(
            mode = mode,
            inputLang = inputLang,
            outputLang = outputLang,
            fullPdf = fullPdf,
            pageStart = pageStart,
            pageEnd = pageEnd
        )
    }

    fun toggleCardType(type: FlashcardCardType) {
        val cur = importConfigFlow.value.selectedTypes.toMutableSet()
        if (type in cur && cur.size > 1) cur.remove(type) else cur.add(type)
        importConfigFlow.value = importConfigFlow.value.copy(selectedTypes = cur)
    }

    fun selectAllCardTypes(selectAll: Boolean) {
        val next = if (selectAll) FlashcardCardType.entries.toSet() else setOf(FlashcardCardType.QA, FlashcardCardType.IMPORTANT_FACTS)
        importConfigFlow.value = importConfigFlow.value.copy(selectedTypes = next)
    }

    fun startUnifiedFlashcardImport() {
        val sources = stagedSourcesFlow.value
        if (sources.isEmpty()) return
        unifiedDraftsFlow.value = emptyList()
        lastReportFlow.value = null
        launchFlashcardWorker(sources, importConfigFlow.value, 0, 0L, emptyList())
    }

    fun pauseUnifiedImport() {
        pauseRequested = true
        statusMsgFlow.value = "ચાલુ પૃષ્ઠ પૂર્ણ થયા પછી થોભાવાશે..."
    }

    fun resumeUnifiedImport() {
        val jobEntity = recoverableJobFlow.value
        if (jobEntity != null && !unifiedProgressFlow.value.isPaused) {
            val sources = runCatching {
                exportCodec.decodeFromString<List<ImportSourceDescriptor>>(jobEntity.sourceDescriptorsJson)
            }.getOrDefault(emptyList())
            if (sources.isEmpty()) {
                discardRecoverableJob()
                return
            }
            val restored = runCatching {
                exportCodec.decodeFromString<List<UnifiedFlashcardDraft>>(jobEntity.stagedPreviewJson)
            }.getOrDefault(emptyList())
            val cfg = FlashImportConfig(
                mode = runCatching { ExtractionMode.valueOf(jobEntity.extractionMode) }.getOrDefault(ExtractionMode.AUTO),
                inputLang = InputLanguage.entries.find { it.code == jobEntity.inputLanguage } ?: InputLanguage.AUTO_DETECT,
                outputLang = OutputLanguage.entries.find { it.code == jobEntity.outputLanguage } ?: OutputLanguage.ORIGINAL,
                selectedTypes = importConfigFlow.value.selectedTypes,
                fullPdf = jobEntity.pageRangeEnd == 0,
                pageStart = jobEntity.pageRangeStart,
                pageEnd = if (jobEntity.pageRangeEnd > 0) jobEntity.pageRangeEnd else 10
            )
            stagedSourcesFlow.value = sources
            importConfigFlow.value = cfg
            unifiedDraftsFlow.value = restored
            launchFlashcardWorker(sources, cfg, jobEntity.completedPages, jobEntity.id, restored)
        } else {
            val prog = unifiedProgressFlow.value
            val sources = stagedSourcesFlow.value
            if (sources.isNotEmpty()) {
                launchFlashcardWorker(sources, importConfigFlow.value, prog.completedPages, prog.jobId, unifiedDraftsFlow.value)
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

    private fun launchFlashcardWorker(
        sources: List<ImportSourceDescriptor>,
        cfg: FlashImportConfig,
        startFromIndex: Int,
        existingJobId: Long,
        initialDrafts: List<UnifiedFlashcardDraft>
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
                        importTarget = "FLASHCARD",
                        extractionMode = cfg.mode.name,
                        inputLanguage = cfg.inputLang.code,
                        outputLanguage = cfg.outputLang.code,
                        sourceSummary = summaryName,
                        sourceDescriptorsJson = exportCodec.encodeToString(sources),
                        pageRangeStart = cfg.pageStart,
                        pageRangeEnd = if (cfg.fullPdf) 0 else cfg.pageEnd,
                        totalPages = pageTasks.size,
                        completedPages = startFromIndex,
                        status = "RUNNING",
                        stagedPreviewJson = exportCodec.encodeToString(initialDrafts)
                    )
                )
            }

            val accumulated = initialDrafts.toMutableList()
            val failedPages = mutableListOf<String>()
            val subjects = uiState.value.subjects
            val microthemes = uiState.value.microthemes
            val preferredTypes = cfg.selectedTypes.toList()

            for (idx in startFromIndex until pageTasks.size) {
                if (pauseRequested) {
                    val pausedEntity = ImportJobEntity(
                        id = dbJobId,
                        importTarget = "FLASHCARD",
                        extractionMode = cfg.mode.name,
                        inputLanguage = cfg.inputLang.code,
                        outputLanguage = cfg.outputLang.code,
                        sourceSummary = summaryName,
                        sourceDescriptorsJson = exportCodec.encodeToString(sources),
                        pageRangeStart = cfg.pageStart,
                        pageRangeEnd = if (cfg.fullPdf) 0 else cfg.pageEnd,
                        totalPages = pageTasks.size,
                        completedPages = idx,
                        status = "PAUSED",
                        stagedPreviewJson = exportCodec.encodeToString(accumulated.toList())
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
                    statusMessage = "સ્માર્ટ ફ્લેશ કાર્ડ્સ બની રહ્યા છે..."
                )

                try {
                    val pageCards = unifiedEngine.processSingleSourcePageForFlashcards(
                        descriptor = src,
                        pageNumber = pageNum,
                        mode = cfg.mode,
                        preferredTypes = preferredTypes,
                        inputLang = cfg.inputLang,
                        outputLang = cfg.outputLang,
                        subjects = subjects,
                        microthemes = microthemes
                    )
                    accumulated.addAll(pageCards)
                    unifiedDraftsFlow.value = accumulated.toList()

                    repository.upsertImportJob(
                        ImportJobEntity(
                            id = dbJobId,
                            importTarget = "FLASHCARD",
                            extractionMode = cfg.mode.name,
                            inputLanguage = cfg.inputLang.code,
                            outputLanguage = cfg.outputLang.code,
                            sourceSummary = summaryName,
                            sourceDescriptorsJson = exportCodec.encodeToString(sources),
                            pageRangeStart = cfg.pageStart,
                            pageRangeEnd = if (cfg.fullPdf) 0 else cfg.pageEnd,
                            totalPages = pageTasks.size,
                            completedPages = idx + 1,
                            status = "RUNNING",
                            stagedPreviewJson = exportCodec.encodeToString(accumulated.toList())
                        )
                    )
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

            repository.upsertImportJob(
                ImportJobEntity(
                    id = dbJobId,
                    importTarget = "FLASHCARD",
                    extractionMode = cfg.mode.name,
                    inputLanguage = cfg.inputLang.code,
                    outputLanguage = cfg.outputLang.code,
                    sourceSummary = summaryName,
                    sourceDescriptorsJson = exportCodec.encodeToString(sources),
                    pageRangeStart = cfg.pageStart,
                    pageRangeEnd = if (cfg.fullPdf) 0 else cfg.pageEnd,
                    totalPages = pageTasks.size,
                    completedPages = pageTasks.size,
                    status = "COMPLETED",
                    stagedPreviewJson = exportCodec.encodeToString(accumulated.toList())
                )
            )
            recoverableJobFlow.value = null
            unifiedProgressFlow.value = ImportProgressState(
                jobId = dbJobId,
                isRunning = false,
                totalPages = pageTasks.size,
                completedPages = pageTasks.size,
                failedPages = failedPages.toList(),
                statusMessage = "${accumulated.size} સ્માર્ટ ફ્લેશ કાર્ડ્સ પૂર્વાવલોકન માટે તૈયાર!"
            )
            statusMsgFlow.value = "${accumulated.size} ફ્લેશ કાર્ડ્સ બન્યા — ચકાસીને ડેકમાં સેવ કરો."
        }
    }

    fun updateDraft(updated: UnifiedFlashcardDraft) {
        unifiedDraftsFlow.value = unifiedDraftsFlow.value.map {
            if (it.tempId == updated.tempId) updated else it
        }
    }

    fun removeDraft(tempId: String) {
        unifiedDraftsFlow.value = unifiedDraftsFlow.value.filterNot { it.tempId == tempId }
    }

    fun recheckDraftWithMode(tempId: String, mode: ExtractionMode, targetType: FlashcardCardType? = null) = viewModelScope.launch {
        val draft = unifiedDraftsFlow.value.find { it.tempId == tempId } ?: return@launch
        if (draft.previewImagePath.isBlank()) {
            statusMsgFlow.value = "મૂળ પૃષ્ઠ છબી ઉપલબ્ધ નથી."
            return@launch
        }
        statusMsgFlow.value = "ફરીથી ${mode.labelGu} દ્વારા કાર્ડ બની રહ્યું છે..."
        val types = listOf(targetType ?: FlashcardCardType.fromCode(draft.cardType))
        val inLang = InputLanguage.entries.find { it.code == draft.sourceLanguage } ?: InputLanguage.AUTO_DETECT
        val outLang = OutputLanguage.entries.find { it.code == draft.outputLanguage } ?: OutputLanguage.ORIGINAL
        val subjects = uiState.value.subjects
        val microthemes = uiState.value.microthemes

        runCatching {
            withContext(Dispatchers.IO) {
                if (mode == ExtractionMode.WITHOUT_OCR) {
                    val bmp = MediaStorageAndBitmapUtils.loadBitmapForAi(draft.previewImagePath)
                        ?: error("ઇમેજ લોડ થઈ શકી નહીં")
                    try {
                        geminiService.extractFlashcardsFromPageImage(
                            bitmap = bmp,
                            pageNumber = draft.sourcePageNumber,
                            sourceName = draft.sourceFileName,
                            preferredTypes = types,
                            inputLang = inLang,
                            outputLang = outLang,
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
                        val localCards = UnifiedImportEngine.parseStudyNotesToFlashcardsLocal(
                            rawText = ocrText,
                            pageNumber = draft.sourcePageNumber,
                            sourceName = draft.sourceFileName,
                            mode = ExtractionMode.OCR,
                            preferredType = types.firstOrNull() ?: FlashcardCardType.IMPORTANT_FACTS,
                            outputLang = outLang,
                            subjects = subjects,
                            microthemes = microthemes,
                            previewImagePath = draft.previewImagePath
                        )
                        runCatching {
                            geminiService.extractFlashcardsFromText(
                                rawSourceText = ocrText,
                                pageNumber = draft.sourcePageNumber,
                                sourceName = draft.sourceFileName,
                                mode = ExtractionMode.OCR,
                                preferredTypes = types,
                                inputLang = inLang,
                                outputLang = outLang,
                                subjects = subjects,
                                microthemes = microthemes,
                                previewImagePath = draft.previewImagePath
                            ).ifEmpty { localCards }
                        }.getOrElse { localCards }
                    }
                }
            }
        }.onSuccess { refreshed ->
            val first = refreshed.firstOrNull()
            if (first != null) {
                updateDraft(
                    first.copy(
                        tempId = draft.tempId,
                        attachedImagePaths = draft.attachedImagePaths.ifEmpty { first.attachedImagePaths }
                    )
                )
                statusMsgFlow.value = "કાર્ડ પુનઃનિર્મિત થયું!"
            }
        }.onFailure { err ->
            statusMsgFlow.value = "પુનઃનિર્માણ નિષ્ફળ: ${err.message}"
        }
    }

    fun changeDraftLanguage(tempId: String, targetLang: OutputLanguage) = viewModelScope.launch {
        val draft = unifiedDraftsFlow.value.find { it.tempId == tempId } ?: return@launch
        if (targetLang == OutputLanguage.ORIGINAL) {
            updateDraft(draft.copy(outputLanguage = OutputLanguage.ORIGINAL.code))
            return@launch
        }
        statusMsgFlow.value = "${targetLang.label} માં કાર્ડ બદલાઈ રહ્યું છે..."
        val text = draft.originalText.ifBlank { "${draft.frontText}\n${draft.backText}" }
        runCatching {
            withContext(Dispatchers.IO) {
                geminiService.extractFlashcardsFromText(
                    rawSourceText = text,
                    pageNumber = draft.sourcePageNumber,
                    sourceName = draft.sourceFileName,
                    mode = runCatching { ExtractionMode.valueOf(draft.extractionMode) }.getOrDefault(ExtractionMode.AUTO),
                    preferredTypes = listOf(FlashcardCardType.fromCode(draft.cardType)),
                    inputLang = InputLanguage.entries.find { it.code == draft.sourceLanguage } ?: InputLanguage.AUTO_DETECT,
                    outputLang = targetLang,
                    subjects = uiState.value.subjects,
                    microthemes = uiState.value.microthemes,
                    previewImagePath = draft.previewImagePath
                )
            }
        }.onSuccess { list ->
            val converted = list.firstOrNull()
            if (converted != null) {
                updateDraft(
                    draft.copy(
                        frontText = converted.frontText,
                        backText = converted.backText,
                        shortRevisionText = converted.shortRevisionText,
                        aiExplanation = converted.aiExplanation,
                        outputLanguage = targetLang.code
                    )
                )
            }
        }.onFailure { err ->
            statusMsgFlow.value = "ભાષા બદલવી નિષ્ફળ: ${err.message}"
        }
    }

    fun addAttachmentImagesToDraft(tempId: String, uris: List<Uri>) = viewModelScope.launch {
        val draft = unifiedDraftsFlow.value.find { it.tempId == tempId } ?: return@launch
        val paths = uris.mapNotNull { MediaStorageAndBitmapUtils.copyImageUriToLocalFile(app, it, "fc_att") }
        if (paths.isNotEmpty()) {
            updateDraft(draft.copy(attachedImagePaths = draft.attachedImagePaths + paths))
        }
    }

    fun addCameraImageToDraft(tempId: String, file: File) = viewModelScope.launch {
        val draft = unifiedDraftsFlow.value.find { it.tempId == tempId } ?: return@launch
        val path = MediaStorageAndBitmapUtils.copyFileToLocalMedia(app, file, "fc_cam") ?: return@launch
        updateDraft(draft.copy(attachedImagePaths = draft.attachedImagePaths + path))
    }

    fun approveAndSaveUnifiedCards(
        selectedOnly: Boolean,
        existingDeckId: Long?,
        newDeckTitle: String,
        deckColorHex: String = "#7438D1"
    ) = viewModelScope.launch {
        val drafts = unifiedDraftsFlow.value
        val approved = if (selectedOnly) {
            drafts.filter { it.selected && it.frontText.isNotBlank() && it.backText.isNotBlank() }
        } else {
            drafts.filter { it.frontText.isNotBlank() && it.backText.isNotBlank() }
        }
        if (approved.isEmpty()) {
            statusMsgFlow.value = "સેવ કરવા માટે ઓછામાં ઓછું એક કાર્ડ પસંદ કરો."
            return@launch
        }

        val firstDraft = approved.first()
        val resolvedDeckId = existingDeckId ?: repository.upsertDeck(
            FlashcardDeckEntity(
                title = newDeckTitle.trim().ifBlank { "AI Smart Deck (${firstDraft.sourceFileName.take(24)})" },
                description = "ઇમ્પોર્ટેડ ફ્લેશ કાર્ડ્સ (${firstDraft.extractionMode})",
                subjectId = firstDraft.subjectId,
                microthemeId = firstDraft.microthemeId,
                boxColorHex = deckColorHex,
                cardColorHex = deckColorHex,
                examYear = firstDraft.examYear,
                categoryType = "IMPORTED",
                isImportedDeck = true
            )
        )

        val entities = approved.map { d ->
            val allImgs = (d.attachedImagePaths + listOfNotNull(d.previewImagePath.takeIf { d.hasVisualReference && it.isNotBlank() })).distinct()
            FlashcardEntity(
                deckId = resolvedDeckId,
                subjectId = d.subjectId,
                microthemeId = d.microthemeId,
                frontText = d.frontText.trim(),
                backText = d.backText.trim(),
                notes = d.topicName,
                frontImageUri = allImgs.firstOrNull().orEmpty(),
                backImageUri = allImgs.getOrNull(1).orEmpty(),
                cardType = d.cardType,
                examYear = d.examYear,
                originalText = d.originalText.ifBlank { d.frontText },
                shortRevisionText = d.shortRevisionText,
                aiExplanation = d.aiExplanation,
                sourceLanguage = d.sourceLanguage,
                outputLanguage = d.outputLanguage,
                sourceFileName = d.sourceFileName,
                sourcePageNumber = d.sourcePageNumber,
                extractionMode = d.extractionMode,
                isVerifiedBySource = d.isVerifiedBySource,
                extraImageUrisJson = exportCodec.encodeToString(allImgs)
            )
        }

        val report = repository.importValidatedFlashcards(
            cards = entities,
            sourceSummary = stagedSourcesFlow.value.joinToString(", ") { it.displayName }.ifBlank { firstDraft.sourceFileName },
            extractionMode = importConfigFlow.value.mode.name,
            totalDetected = drafts.size,
            requiringReview = drafts.count { it.needsReview },
            failedPagesCsv = unifiedProgressFlow.value.failedPages.joinToString(", ")
        )

        repository.getLatestRecoverableImportJob("FLASHCARD")?.let { repository.deleteImportJob(it) }
        recoverableJobFlow.value = null
        lastReportFlow.value = report
        unifiedDraftsFlow.value = emptyList()
        stagedSourcesFlow.value = emptyList()
        unifiedProgressFlow.value = ImportProgressState()
        statusMsgFlow.value = "${report.importedCount} સ્માર્ટ ફ્લેશ કાર્ડ્સ ડેકમાં સેવ થયા!"
    }

    fun discardUnifiedDrafts() {
        unifiedDraftsFlow.value = emptyList()
        unifiedProgressFlow.value = ImportProgressState()
    }

    // --- Existing & Enhanced Flashcards Operations ---
    fun saveDeck(deck: FlashcardDeckEntity) = viewModelScope.launch {
        if (deck.title.isNotBlank()) repository.upsertDeck(deck)
    }

    fun deleteDeck(deck: FlashcardDeckEntity) = viewModelScope.launch {
        repository.deleteDeck(deck)
    }

    fun saveCard(card: FlashcardEntity) = viewModelScope.launch {
        if (card.frontText.isNotBlank() && card.backText.isNotBlank()) {
            repository.upsertCard(card)
        }
    }

    fun deleteCard(card: FlashcardEntity) = viewModelScope.launch {
        repository.deleteCard(card)
    }

    fun toggleImportant(card: FlashcardEntity) = viewModelScope.launch {
        repository.upsertCard(card.copy(isImportant = !card.isImportant))
    }

    fun toggleForgotten(card: FlashcardEntity) = viewModelScope.launch {
        repository.toggleCardForgotten(card)
    }

    fun linkCardToDeck(card: FlashcardEntity, extraDeckId: Long) = viewModelScope.launch {
        repository.linkCardToDeck(card, extraDeckId)
        statusMsgFlow.value = "કાર્ડ ડુપ્લિકેટ વિના બીજા ડેક સાથે જોડાયું!"
    }

    fun unlinkCardFromDeck(card: FlashcardEntity, deckId: Long) = viewModelScope.launch {
        repository.unlinkCardFromDeck(card, deckId)
    }

    fun parseAndInsertBulkCards(
        deckId: Long,
        subjectId: Long?,
        microthemeId: Long?,
        rawText: String
    ) = viewModelScope.launch {
        val parsed = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { line ->
                val parts = when {
                    line.contains("::") -> line.split("::", limit = 2)
                    line.contains("|") -> line.split("|", limit = 2)
                    line.contains(" - ") -> line.split(" - ", limit = 2)
                    else -> emptyList()
                }
                if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                    FlashcardEntity(
                        deckId = deckId,
                        subjectId = subjectId,
                        microthemeId = microthemeId,
                        frontText = parts[0].trim(),
                        backText = parts[1].trim()
                    )
                } else null
            }
        if (parsed.isNotEmpty()) repository.insertBulkCards(parsed)
    }

    fun reviewCard(card: FlashcardEntity, outcome: String) = viewModelScope.launch {
        undoSnapshot.value = card
        repository.reviewFlashcard(card, outcome)
    }

    fun undoLastReview() = viewModelScope.launch {
        val snapshot = undoSnapshot.value ?: return@launch
        repository.restoreCardState(snapshot)
        undoSnapshot.value = null
    }

    fun exportDeckJson(deck: FlashcardDeckEntity): String {
        val cards = uiState.value.cards.filter {
            it.deckId == deck.id || it.linkedDeckIdsCsv.split(",").mapNotNull { id -> id.trim().toLongOrNull() }.contains(deck.id)
        }.map {
            CardExportItem(it.frontText, it.backText, it.notes)
        }
        return exportCodec.encodeToString(
            DeckExportPayload.serializer(),
            DeckExportPayload(deck.title, deck.description, cards)
        )
    }

    fun importDeckJson(rawJson: String, subjectId: Long? = null, microthemeId: Long? = null): Result<Int> {
        return runCatching {
            val payload = exportCodec.decodeFromString(DeckExportPayload.serializer(), rawJson)
            viewModelScope.launch {
                val deckId = repository.upsertDeck(
                    FlashcardDeckEntity(
                        title = payload.deckTitle.ifBlank { "આયાત કરેલ ડેક" },
                        description = payload.description,
                        subjectId = subjectId,
                        microthemeId = microthemeId
                    )
                )
                val cards = payload.cards.map {
                    FlashcardEntity(
                        deckId = deckId,
                        subjectId = subjectId,
                        microthemeId = microthemeId,
                        frontText = it.frontText,
                        backText = it.backText,
                        notes = it.notes
                    )
                }
                repository.insertBulkCards(cards)
            }
            payload.cards.size
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

private data class Quint<A, B, C, D, E>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
    val e: E
)
