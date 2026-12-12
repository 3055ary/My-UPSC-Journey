package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.ImportJobEntity
import com.example.data.db.TerminologyEntryEntity
import com.example.data.db.TranslatedDocumentEntity
import com.example.data.db.TranslatedPageEntity
import com.example.data.repository.AppRepository
import com.example.data.translator.DocumentTranslatorEngine
import com.example.data.translator.LayoutPreservationMode
import com.example.data.translator.TerminologySeedData
import com.example.data.translator.TranslatedPageBlock
import com.example.data.translator.TranslatedPdfAndTextExporter
import com.example.data.translator.TranslationQualityStatus
import com.example.data.translator.TranslatorExtractionMode
import com.example.data.translator.TranslatorInputLang
import com.example.data.translator.TranslatorOutputLang
import com.example.data.translator.TranslatorProgressState
import com.example.data.translator.TranslatorSourceDescriptor
import com.example.data.translator.TranslatorVerificationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

data class TranslatorSetupConfig(
    val extractionMode: TranslatorExtractionMode = TranslatorExtractionMode.AUTO,
    val inputLang: TranslatorInputLang = TranslatorInputLang.AUTO_DETECT,
    val outputLang: TranslatorOutputLang = TranslatorOutputLang.GUJARATI,
    val layoutMode: LayoutPreservationMode = LayoutPreservationMode.HIGH_FIDELITY,
    val bothPageMode: Boolean = true,
    val subjectCategory: String = "Indian Polity",
    val folderName: String = "My Translated Documents",
    val pageRangeSpec: String = "All",
    val keepEnglishParentheses: Boolean = true
)

data class TranslatorUiState(
    val documents: List<TranslatedDocumentEntity> = emptyList(),
    val allPages: List<TranslatedPageEntity> = emptyList(),
    val terminology: List<TerminologyEntryEntity> = emptyList(),
    val stagedSources: List<TranslatorSourceDescriptor> = emptyList(),
    val config: TranslatorSetupConfig = TranslatorSetupConfig(),
    val progress: TranslatorProgressState = TranslatorProgressState(),
    val activeDocumentId: Long? = null,
    val recoverableJob: ImportJobEntity? = null,
    val aiConsentGranted: Boolean = false,
    val showConsentDialog: Boolean = false,
    val isPreparingFiles: Boolean = false,
    val statusMessage: String? = null
)

private data class TranslatorMutableSlice(
    val stagedSources: List<TranslatorSourceDescriptor> = emptyList(),
    val config: TranslatorSetupConfig = TranslatorSetupConfig(),
    val progress: TranslatorProgressState = TranslatorProgressState(),
    val activeDocumentId: Long? = null,
    val recoverableJob: ImportJobEntity? = null,
    val aiConsentGranted: Boolean = false,
    val showConsentDialog: Boolean = false,
    val isPreparingFiles: Boolean = false,
    val statusMessage: String? = null
)

class TranslatorViewModel(
    application: Application,
    private val repository: AppRepository
) : AndroidViewModel(application) {

    private val engine = DocumentTranslatorEngine(application)
    private val jsonCodec = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutableSlice = MutableStateFlow(TranslatorMutableSlice())
    private var activeTranslationJob: Job? = null

    val uiState: StateFlow<TranslatorUiState> = combine(
        repository.translatedDocumentsFlow,
        repository.translatedPagesFlow,
        repository.terminologyEntriesFlow,
        mutableSlice
    ) { docs, pages, terms, slice ->
        TranslatorUiState(
            documents = docs,
            allPages = pages,
            terminology = terms,
            stagedSources = slice.stagedSources,
            config = slice.config,
            progress = slice.progress,
            activeDocumentId = slice.activeDocumentId,
            recoverableJob = slice.recoverableJob,
            aiConsentGranted = slice.aiConsentGranted,
            showConsentDialog = slice.showConsentDialog,
            isPreparingFiles = slice.isPreparingFiles,
            statusMessage = slice.statusMessage
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TranslatorUiState())

    init {
        viewModelScope.launch {
            val job = repository.getLatestRecoverableImportJob("TRANSLATOR")
            mutableSlice.update { it.copy(recoverableJob = job) }
        }
    }

    fun clearStatus() {
        mutableSlice.update { it.copy(statusMessage = null) }
    }

    fun updateConfig(transform: (TranslatorSetupConfig) -> TranslatorSetupConfig) {
        mutableSlice.update { it.copy(config = transform(it.config)) }
    }

    fun addSourceUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            mutableSlice.update { it.copy(isPreparingFiles = true) }
            val descriptors = engine.inspectAndStageSources(uris)
            val inferredLang = descriptors.firstOrNull()?.detectedLanguageHint
            mutableSlice.update { st ->
                val updatedLang = when (inferredLang) {
                    "EN" -> TranslatorInputLang.ENGLISH
                    "HI" -> TranslatorInputLang.HINDI
                    "GU" -> TranslatorInputLang.GUJARATI
                    else -> st.config.inputLang
                }
                st.copy(
                    stagedSources = st.stagedSources + descriptors,
                    config = st.config.copy(inputLang = updatedLang),
                    isPreparingFiles = false,
                    statusMessage = "${descriptors.size} ફાઇલ અનુવાદ માટે તૈયાર છે"
                )
            }
        }
    }

    fun addCameraCapture(file: File) {
        viewModelScope.launch {
            mutableSlice.update { it.copy(isPreparingFiles = true) }
            val desc = engine.stageCameraCaptureFile(file)
            mutableSlice.update { st ->
                st.copy(
                    stagedSources = if (desc != null) st.stagedSources + desc else st.stagedSources,
                    isPreparingFiles = false,
                    statusMessage = if (desc != null) "કેમેરા ફોટો ઉમેરાયો" else "ફોટો લોડ કરવામાં ભૂલ"
                )
            }
        }
    }

    fun removeStagedSource(id: String) {
        mutableSlice.update { st ->
            st.copy(stagedSources = st.stagedSources.filterNot { it.id == id })
        }
    }

    fun clearStagedSources() {
        mutableSlice.update { it.copy(stagedSources = emptyList()) }
    }

    fun requestStartTranslation() {
        val state = mutableSlice.value
        if (state.stagedSources.isEmpty()) {
            mutableSlice.update { it.copy(statusMessage = "કૃપા કરીને પહેલા PDF, TXT અથવા ફોટો પસંદ કરો") }
            return
        }
        if (!com.example.data.ai.AiConnectivityAndErrorUtils.isNetworkConnected(getApplication())) {
            mutableSlice.update {
                it.copy(
                    statusMessage = "ઇન્ટરનેટ કનેક્શન ઉપલબ્ધ નથી. AI અનુવાદ માટે Wi-Fi/Mobile Data ચાલુ કરો.",
                    progress = it.progress.copy(
                        errorMessage = "ઇન્ટરનેટ કનેક્શન ઉપલબ્ધ નથી (Offline). AI અનુવાદ માટે ઇન્ટરનેટ ચાલુ કરો."
                    )
                )
            }
            return
        }
        if (!state.aiConsentGranted) {
            mutableSlice.update { it.copy(showConsentDialog = true) }
        } else {
            beginTranslationBatch(resumeFromDocId = null)
        }
    }

    fun confirmAiConsentAndStart() {
        mutableSlice.update { it.copy(aiConsentGranted = true, showConsentDialog = false) }
        beginTranslationBatch(resumeFromDocId = null)
    }

    fun dismissConsentDialog() {
        mutableSlice.update { it.copy(showConsentDialog = false) }
    }

    private fun beginTranslationBatch(resumeFromDocId: Long?, failedPagesOnly: List<Int>? = null) {
        val current = mutableSlice.value
        if (current.stagedSources.isEmpty() && resumeFromDocId == null) return

        activeTranslationJob?.cancel()
        activeTranslationJob = viewModelScope.launch {
            val dictionary = repository.getAllTerminologySync()
            var sources = mutableSlice.value.stagedSources
            var cfg = mutableSlice.value.config
            var existingJobEntity = mutableSlice.value.recoverableJob
            var targetDocId = resumeFromDocId
            var completedCount = 0
            val failedList = mutableListOf<Int>()
            var jobId = existingJobEntity?.id ?: 0L
            var totalToProcess = 1
            var docTitleForJob = ""

            // Cold-start recovery: restore stagedSources & config from DB ImportJobEntity / DocumentEntity
            if (sources.isEmpty() && targetDocId != null) {
                val dbJob = existingJobEntity ?: repository.getLatestRecoverableImportJob("TRANSLATOR")
                if (dbJob != null) {
                    existingJobEntity = dbJob
                    jobId = dbJob.id
                    sources = runCatching {
                        jsonCodec.decodeFromString<List<TranslatorSourceDescriptor>>(dbJob.sourceDescriptorsJson)
                    }.getOrDefault(emptyList())
                }
                val docSnap = repository.getTranslatedDocumentSync(targetDocId)
                if (docSnap != null) {
                    cfg = cfg.copy(
                        extractionMode = runCatching { TranslatorExtractionMode.valueOf(docSnap.extractionMode) }
                            .getOrDefault(cfg.extractionMode),
                        inputLang = TranslatorInputLang.entries.find { it.code == docSnap.inputLanguage } ?: cfg.inputLang,
                        outputLang = TranslatorOutputLang.entries.find { it.code == docSnap.outputLanguage } ?: cfg.outputLang,
                        layoutMode = runCatching { LayoutPreservationMode.valueOf(docSnap.layoutMode) }
                            .getOrDefault(cfg.layoutMode),
                        bothPageMode = docSnap.bothPageMode,
                        subjectCategory = docSnap.subjectCategory,
                        folderName = docSnap.folderName,
                        pageRangeSpec = docSnap.pageRangeLabel
                    )
                    if (sources.isEmpty() && docSnap.originalFilePath.isNotBlank() && File(docSnap.originalFilePath).exists()) {
                        sources = listOf(
                            TranslatorSourceDescriptor(
                                id = "recovered_${docSnap.id}",
                                uriString = Uri.fromFile(File(docSnap.originalFilePath)).toString(),
                                fileName = docSnap.sourceFileName.ifBlank { docSnap.title },
                                fileType = docSnap.sourceFileType.ifBlank { "PDF" },
                                totalPages = docSnap.totalPages.coerceAtLeast(1),
                                fileSizeBytes = File(docSnap.originalFilePath).length(),
                                detectedLanguageHint = docSnap.inputLanguage,
                                localOriginalPath = docSnap.originalFilePath
                            )
                        )
                    }
                }
                if (sources.isEmpty()) {
                    mutableSlice.update {
                        it.copy(
                            statusMessage = "અધૂરો સત્ર પુનઃસ્થાપિત કરવા માટે મૂળ ફાઇલ મળી નથી. કૃપા કરીને ફાઇલ ફરી અપલોડ કરો.",
                            recoverableJob = null
                        )
                    }
                    dbJob?.let { repository.deleteImportJob(it) }
                    return@launch
                }
                mutableSlice.update { it.copy(stagedSources = sources, config = cfg) }
            }

            try {
                if (targetDocId == null) {
                    val primary = sources.first()
                    val selectedPages = if (sources.size == 1 && (primary.fileType == "PDF" || primary.fileType == "TXT")) {
                        DocumentTranslatorEngine.parsePageRange(cfg.pageRangeSpec, primary.totalPages)
                    } else {
                        val total = sources.sumOf { it.totalPages.coerceAtLeast(1) }
                        (1..total).toList()
                    }
                    val docTitle = if (sources.size == 1) {
                        primary.fileName.substringBeforeLast('.').ifBlank { primary.fileName }
                    } else {
                        "${primary.fileName.substringBeforeLast('.')} (+${sources.size - 1})"
                    }
                    targetDocId = repository.upsertTranslatedDocument(
                        TranslatedDocumentEntity(
                            title = docTitle,
                            sourceFileName = sources.joinToString(", ") { it.fileName }.take(120),
                            sourceFileType = primary.fileType,
                            originalFilePath = primary.localOriginalPath,
                            inputLanguage = cfg.inputLang.code,
                            outputLanguage = cfg.outputLang.code,
                            extractionMode = cfg.extractionMode.name,
                            layoutMode = cfg.layoutMode.name,
                            bothPageMode = cfg.bothPageMode,
                            subjectCategory = cfg.subjectCategory,
                            folderName = cfg.folderName.ifBlank { "My Translated Documents" },
                            pageRangeLabel = cfg.pageRangeSpec.ifBlank { "All" },
                            totalPages = selectedPages.size,
                            translatedPageCount = 0,
                            qualitySummary = TranslationQualityStatus.NEEDS_REVIEW.name,
                            aiConsentAccepted = true
                        )
                    )
                }

                val docId = targetDocId
                val docEntity = repository.getTranslatedDocumentSync(docId) ?: return@launch
                docTitleForJob = docEntity.title
                val existingPages = repository.getTranslatedPagesSync(docId).map { it.pageNumber }.toSet()

                // Map global logical page -> (source descriptor, source page num)
                val tasks = mutableListOf<Triple<Int, TranslatorSourceDescriptor, Int>>()
                if (sources.size == 1 && (sources.first().fileType == "PDF" || sources.first().fileType == "TXT")) {
                    val primary = sources.first()
                    val pageNums = failedPagesOnly ?: DocumentTranslatorEngine.parsePageRange(cfg.pageRangeSpec, primary.totalPages)
                    pageNums.forEach { pNum ->
                        if (failedPagesOnly != null || pNum !in existingPages) {
                            tasks.add(Triple(pNum, primary, pNum))
                        }
                    }
                } else {
                    var logicalIdx = 1
                    sources.forEach { src ->
                        for (p in 1..src.totalPages.coerceAtLeast(1)) {
                            if ((failedPagesOnly != null && logicalIdx in failedPagesOnly) || (failedPagesOnly == null && logicalIdx !in existingPages)) {
                                tasks.add(Triple(logicalIdx, src, p))
                            }
                            logicalIdx++
                        }
                    }
                }

                totalToProcess = (existingPages.size + tasks.size).coerceAtLeast(1)
                completedCount = existingPages.size

                jobId = repository.upsertImportJob(
                    ImportJobEntity(
                        id = jobId,
                        importTarget = "TRANSLATOR",
                        extractionMode = cfg.extractionMode.name,
                        inputLanguage = cfg.inputLang.code,
                        outputLanguage = cfg.outputLang.code,
                        sourceSummary = docEntity.title,
                        sourceDescriptorsJson = jsonCodec.encodeToString(sources),
                        totalPages = totalToProcess,
                        completedPages = completedCount,
                        status = "RUNNING",
                        stagedPreviewJson = docId.toString()
                    )
                )

                mutableSlice.update {
                    it.copy(
                        activeDocumentId = docId,
                        progress = TranslatorProgressState(
                            documentId = docId,
                            isRunning = true,
                            totalPages = totalToProcess,
                            completedPages = completedCount,
                            currentFileName = docEntity.title,
                            statusMessage = "AI અનુવાદ શરૂ થઈ રહ્યો છે..."
                        )
                    )
                }

                for ((logicalPageNum, srcDesc, srcPageNum) in tasks) {
                    val stateNow = mutableSlice.value.progress
                    if (stateNow.isPaused || stateNow.isCancelled) break

                    mutableSlice.update {
                        it.copy(
                            progress = it.progress.copy(
                                currentFileName = srcDesc.fileName,
                                currentPageNumber = logicalPageNum,
                                currentModeUsed = cfg.extractionMode.labelEn,
                                statusMessage = "${srcDesc.fileName} – પૃષ્ઠ $srcPageNum અનુવાદ થઈ રહ્યું છે..."
                            )
                        )
                    }

                    try {
                        val translatedPage = engine.translateSinglePage(
                            documentId = docId,
                            source = srcDesc,
                            pageNumber = srcPageNum,
                            mode = cfg.extractionMode,
                            inputLang = cfg.inputLang,
                            outputLang = cfg.outputLang,
                            subjectCategory = cfg.subjectCategory,
                            dictionary = dictionary,
                            keepEnglishParentheses = cfg.keepEnglishParentheses
                        ).copy(pageNumber = logicalPageNum)

                        repository.upsertTranslatedPage(translatedPage)
                        completedCount++
                        mutableSlice.update {
                            it.copy(
                                progress = it.progress.copy(
                                    completedPages = completedCount,
                                    currentModeUsed = translatedPage.extractionMethodUsed
                                )
                            )
                        }
                        repository.upsertImportJob(
                            ImportJobEntity(
                                id = jobId,
                                importTarget = "TRANSLATOR",
                                extractionMode = cfg.extractionMode.name,
                                inputLanguage = cfg.inputLang.code,
                                outputLanguage = cfg.outputLang.code,
                                sourceSummary = docEntity.title,
                                sourceDescriptorsJson = jsonCodec.encodeToString(sources),
                                totalPages = totalToProcess,
                                completedPages = completedCount,
                                status = "RUNNING",
                                stagedPreviewJson = docId.toString()
                            )
                        )
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failedList.add(logicalPageNum)
                        val friendlyErr = com.example.data.ai.AiConnectivityAndErrorUtils.formatFriendlyAiError(e)
                        mutableSlice.update {
                            it.copy(
                                progress = it.progress.copy(
                                    failedPages = failedList.toList(),
                                    errorMessage = "પૃષ્ઠ $logicalPageNum ભૂલ: $friendlyErr"
                                )
                            )
                        }
                    }
                }

                val finalPages = repository.getTranslatedPagesSync(docId)
                val docRefreshed = repository.getTranslatedDocumentSync(docId)
                if (docRefreshed != null && finalPages.isNotEmpty()) {
                    generateAndLinkExports(docRefreshed, finalPages)
                }

                val wasPaused = mutableSlice.value.progress.isPaused
                val hasFailures = failedList.isNotEmpty()
                val finalStatusJob = when {
                    wasPaused -> "PAUSED"
                    hasFailures -> "FAILED"
                    else -> "COMPLETED"
                }
                val latestJob = ImportJobEntity(
                    id = jobId,
                    importTarget = "TRANSLATOR",
                    extractionMode = cfg.extractionMode.name,
                    inputLanguage = cfg.inputLang.code,
                    outputLanguage = cfg.outputLang.code,
                    sourceSummary = docEntity.title,
                    sourceDescriptorsJson = jsonCodec.encodeToString(sources),
                    totalPages = totalToProcess,
                    completedPages = completedCount,
                    status = finalStatusJob,
                    stagedPreviewJson = docId.toString(),
                    errorMessage = if (hasFailures) mutableSlice.value.progress.errorMessage.orEmpty() else ""
                )
                repository.upsertImportJob(latestJob)

                mutableSlice.update {
                    it.copy(
                        recoverableJob = if (wasPaused || hasFailures) latestJob else null,
                        progress = it.progress.copy(
                            isRunning = false,
                            canResume = wasPaused || hasFailures,
                            statusMessage = when {
                                wasPaused -> "અનુવાદ રોકવામાં આવ્યો (Paused) — ગમે ત્યારે ફરી શરૂ કરી શકાય છે"
                                hasFailures -> "પૂર્ણ ($completedCount પેજ), ${failedList.size} પેજ નિષ્ફળ — ફરી પ્રયાસ કરો"
                                else -> "અનુવાદ પૂર્ણ ($completedCount પૃષ્ઠ) અને ઓફલાઇન સેવ ✓"
                            }
                        ),
                        statusMessage = if (!hasFailures && !wasPaused) "દસ્તાવેજ અનુવાદ સફળતાપૂર્વક સેવ થયો" else null
                    )
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                val docId = targetDocId
                val isPausedNow = mutableSlice.value.progress.isPaused
                if (isPausedNow && docId != null && jobId > 0L) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                        val pausedJob = ImportJobEntity(
                            id = jobId,
                            importTarget = "TRANSLATOR",
                            extractionMode = cfg.extractionMode.name,
                            inputLanguage = cfg.inputLang.code,
                            outputLanguage = cfg.outputLang.code,
                            sourceSummary = docTitleForJob.ifBlank { "Document #$docId" },
                            sourceDescriptorsJson = jsonCodec.encodeToString(sources),
                            totalPages = totalToProcess,
                            completedPages = completedCount,
                            status = "PAUSED",
                            stagedPreviewJson = docId.toString()
                        )
                        repository.upsertImportJob(pausedJob)
                        val partialPages = repository.getTranslatedPagesSync(docId)
                        val partialDoc = repository.getTranslatedDocumentSync(docId)
                        if (partialDoc != null && partialPages.isNotEmpty()) {
                            generateAndLinkExports(partialDoc, partialPages)
                        }
                        mutableSlice.update {
                            it.copy(
                                recoverableJob = pausedJob,
                                progress = it.progress.copy(
                                    isRunning = false,
                                    canResume = true,
                                    statusMessage = "અનુવાદ રોકવામાં આવ્યો (Paused) — ગમે ત્યારે ફરી શરૂ કરી શકાય છે"
                                )
                            )
                        }
                    }
                }
                throw ce
            } finally {
                DocumentTranslatorEngine.cleanupTemporaryProcessingFiles(getApplication())
            }
        }
    }

    fun pauseTranslation() {
        mutableSlice.update {
            it.copy(progress = it.progress.copy(isPaused = true, isRunning = false, canResume = true))
        }
        activeTranslationJob?.cancel()
    }

    fun resumeTranslation() {
        viewModelScope.launch {
            val slice = mutableSlice.value
            val recJob = slice.recoverableJob ?: repository.getLatestRecoverableImportJob("TRANSLATOR")
            val docId = slice.activeDocumentId ?: recJob?.stagedPreviewJson?.toLongOrNull()
            if (docId != null) {
                mutableSlice.update {
                    it.copy(
                        recoverableJob = recJob,
                        progress = it.progress.copy(isPaused = false, isCancelled = false, errorMessage = null)
                    )
                }
                beginTranslationBatch(resumeFromDocId = docId)
            } else {
                mutableSlice.update {
                    it.copy(statusMessage = "ફરી શરૂ કરવા માટે કોઈ અધૂરો સત્ર ઉપલબ્ધ નથી")
                }
            }
        }
    }

    fun retryFailedPages() {
        val slice = mutableSlice.value
        val docId = slice.activeDocumentId ?: slice.recoverableJob?.stagedPreviewJson?.toLongOrNull() ?: return
        val failed = slice.progress.failedPages
        if (failed.isEmpty()) {
            resumeTranslation()
            return
        }
        mutableSlice.update {
            it.copy(progress = it.progress.copy(isPaused = false, isCancelled = false, failedPages = emptyList(), errorMessage = null))
        }
        beginTranslationBatch(resumeFromDocId = docId, failedPagesOnly = failed)
    }

    fun cancelTranslation() {
        val jobToDelete = mutableSlice.value.recoverableJob
        mutableSlice.update {
            it.copy(
                recoverableJob = null,
                progress = it.progress.copy(isCancelled = true, isPaused = false, isRunning = false, canResume = false)
            )
        }
        activeTranslationJob?.cancel()
        viewModelScope.launch {
            if (jobToDelete != null) repository.deleteImportJob(jobToDelete)
            repository.getLatestRecoverableImportJob("TRANSLATOR")?.let { repository.deleteImportJob(it) }
        }
        DocumentTranslatorEngine.cleanupTemporaryProcessingFiles(getApplication())
    }

    fun discardRecoverableJob() {
        val job = mutableSlice.value.recoverableJob ?: return
        viewModelScope.launch {
            repository.deleteImportJob(job)
            mutableSlice.update { it.copy(recoverableJob = null) }
        }
    }

    fun setActiveDocument(docId: Long?) {
        mutableSlice.update { it.copy(activeDocumentId = docId) }
    }

    fun updatePageTranslation(page: TranslatedPageEntity, newTranslatedText: String) {
        viewModelScope.launch {
            val terms = repository.getAllTerminologySync()
            val doc = repository.getTranslatedDocumentSync(page.documentId)
            val blocks = TranslatedPdfAndTextExporter.decodeBlocks(page.blocksJson)
            val unclear = TranslatedPdfAndTextExporter.decodeUnclearSegments(page.unclearSegmentsJson)
            val verification = TranslatorVerificationEngine.verifyPage(
                originalText = page.originalText,
                translatedText = newTranslatedText,
                blocks = blocks,
                unclearSegments = unclear,
                dictionary = terms,
                subjectCategory = doc?.subjectCategory ?: "General",
                layoutAdjusted = page.layoutAdjusted
            )
            val updated = page.copy(
                translatedText = newTranslatedText.trim(),
                isEdited = true,
                qualityStatus = verification.status.name,
                verificationNotes = verification.notesSummary
            )
            repository.upsertTranslatedPage(updated)
            if (doc != null) {
                val pages = repository.getTranslatedPagesSync(doc.id)
                generateAndLinkExports(doc, pages)
            }
            mutableSlice.update { it.copy(statusMessage = "અનુવાદ સુધારો સાચવ્યો") }
        }
    }

    fun updatePageBlock(page: TranslatedPageEntity, blockIndex: Int, updatedBlock: TranslatedPageBlock) {
        viewModelScope.launch {
            val blocks = TranslatedPdfAndTextExporter.decodeBlocks(page.blocksJson).toMutableList()
            if (blockIndex !in blocks.indices) return@launch
            blocks[blockIndex] = updatedBlock
            val combinedTranslated = blocks.joinToString("\n\n") { b ->
                if (b.blockType == "TABLE" && b.rowsTranslated.isNotEmpty()) {
                    b.rowsTranslated.joinToString("\n") { r -> r.joinToString(" | ") }
                } else b.translatedText
            }.trim()
            val doc = repository.getTranslatedDocumentSync(page.documentId)
            val terms = repository.getAllTerminologySync()
            val verification = TranslatorVerificationEngine.verifyPage(
                originalText = page.originalText,
                translatedText = combinedTranslated,
                blocks = blocks,
                unclearSegments = TranslatedPdfAndTextExporter.decodeUnclearSegments(page.unclearSegmentsJson),
                dictionary = terms,
                subjectCategory = doc?.subjectCategory ?: "General",
                layoutAdjusted = page.layoutAdjusted
            )
            repository.upsertTranslatedPage(
                page.copy(
                    translatedText = combinedTranslated,
                    blocksJson = jsonCodec.encodeToString(blocks),
                    isEdited = true,
                    qualityStatus = verification.status.name,
                    verificationNotes = verification.notesSummary
                )
            )
            if (doc != null) {
                generateAndLinkExports(doc, repository.getTranslatedPagesSync(doc.id))
            }
            mutableSlice.update { it.copy(statusMessage = "ફકરો/બ્લોક સાચવ્યો") }
        }
    }

    fun retranslateSingleBlock(page: TranslatedPageEntity, blockIndex: Int) {
        val blocks = TranslatedPdfAndTextExporter.decodeBlocks(page.blocksJson).toMutableList()
        if (blockIndex !in blocks.indices) return
        val block = blocks[blockIndex]
        if (block.originalText.isBlank()) return
        viewModelScope.launch {
            mutableSlice.update { it.copy(statusMessage = "પસંદ કરેલ ફકરાનો ફરી અનુવાદ થઈ રહ્યો છે...") }
            runCatching {
                val doc = repository.getTranslatedDocumentSync(page.documentId)
                val terms = repository.getAllTerminologySync()
                val cfg = mutableSlice.value.config
                val (newText, isUnclear) = engine.retranslateSingleBlock(
                    originalBlockText = block.originalText,
                    surroundingContext = page.originalText,
                    outputLang = TranslatorOutputLang.entries.find { it.code == doc?.outputLanguage } ?: cfg.outputLang,
                    subjectCategory = doc?.subjectCategory ?: cfg.subjectCategory,
                    dictionary = terms,
                    keepEnglishParentheses = cfg.keepEnglishParentheses
                )
                blocks[blockIndex] = block.copy(translatedText = newText, isUnclear = isUnclear)
                val combined = blocks.joinToString("\n\n") { it.translatedText }.trim()
                val ver = TranslatorVerificationEngine.verifyPage(
                    originalText = page.originalText,
                    translatedText = combined,
                    blocks = blocks,
                    unclearSegments = TranslatedPdfAndTextExporter.decodeUnclearSegments(page.unclearSegmentsJson),
                    dictionary = terms,
                    subjectCategory = doc?.subjectCategory ?: "General"
                )
                repository.upsertTranslatedPage(
                    page.copy(
                        translatedText = combined,
                        blocksJson = jsonCodec.encodeToString(blocks),
                        isEdited = true,
                        qualityStatus = ver.status.name,
                        verificationNotes = ver.notesSummary
                    )
                )
                mutableSlice.update { it.copy(statusMessage = "ફકરાનો ફરી અનુવાદ પૂર્ણ ✓") }
            }.onFailure { err ->
                val friendly = com.example.data.ai.AiConnectivityAndErrorUtils.formatFriendlyAiError(err)
                mutableSlice.update { it.copy(statusMessage = "ફરી અનુવાદ નિષ્ફળ: $friendly") }
            }
        }
    }

    fun updatePageNote(page: TranslatedPageEntity, note: String) {
        viewModelScope.launch {
            repository.upsertTranslatedPage(page.copy(personalNote = note.trim()))
            mutableSlice.update { it.copy(statusMessage = "વ્યક્તિગત નોંધ સેવ થઈ") }
        }
    }

    fun acceptPageAsVerified(page: TranslatedPageEntity) {
        viewModelScope.launch {
            repository.upsertTranslatedPage(
                page.copy(
                    qualityStatus = TranslationQualityStatus.VERIFIED_BY_CHECKS.name,
                    verificationNotes = page.verificationNotes + "\n✓ વપરાશકર્તા દ્વારા સ્વીકૃત"
                )
            )
            mutableSlice.update { it.copy(statusMessage = "પૃષ્ઠ #${page.pageNumber} સ્વીકાર્યું ✓") }
        }
    }

    fun swapTechnicalTermOnPage(page: TranslatedPageEntity, oldTerm: String, newTerm: String) {
        if (oldTerm.isBlank() || newTerm.isBlank()) return
        val updatedText = page.translatedText.replace(oldTerm, newTerm)
        updatePageTranslation(page, updatedText)
    }

    fun sendToFlashcard(frontText: String, backText: String, page: TranslatedPageEntity, subjectCategory: String) {
        viewModelScope.launch {
            repository.sendTranslatedSnippetToFlashcard(
                frontText = frontText.ifBlank { "પૃષ્ઠ ${page.pageNumber} નોંધ" },
                backText = backText,
                originalText = page.originalText,
                subjectCategory = subjectCategory,
                sourceFileName = "Doc#${page.documentId}",
                pageNumber = page.pageNumber
            )
            mutableSlice.update { it.copy(statusMessage = "Smart Flash Cards માં સેવ થયું ✓") }
        }
    }

    fun sendToPyq(questionText: String, page: TranslatedPageEntity, subjectCategory: String) {
        viewModelScope.launch {
            val ok = repository.sendTranslatedSnippetToPyq(
                questionText = questionText,
                originalText = page.originalText,
                subjectCategory = subjectCategory,
                sourceFileName = "Doc#${page.documentId}",
                pageNumber = page.pageNumber
            )
            mutableSlice.update {
                it.copy(statusMessage = if (ok) "PYQ પ્રશ્ન બેંકમાં ઉમેરાયું ✓" else "આ પ્રશ્ન પહેલેથી મોજૂદ છે")
            }
        }
    }

    suspend fun regenerateExportsForDoc(
        docId: Long,
        bothPageModeOverride: Boolean? = null
    ): TranslatedDocumentEntity? = withContext(Dispatchers.IO) {
        val doc = repository.getTranslatedDocumentSync(docId) ?: return@withContext null
        val pages = repository.getTranslatedPagesSync(docId)
        generateAndLinkExports(doc, pages, bothPageModeOverride)
    }

    private suspend fun generateAndLinkExports(
        doc: TranslatedDocumentEntity,
        pages: List<TranslatedPageEntity>,
        bothPageModeOverride: Boolean? = null
    ): TranslatedDocumentEntity = withContext(Dispatchers.IO) {
        val layoutMode = runCatching { LayoutPreservationMode.valueOf(doc.layoutMode) }
            .getOrDefault(LayoutPreservationMode.HIGH_FIDELITY)
        val effectiveBothPage = bothPageModeOverride ?: doc.bothPageMode
        val pdfResult = TranslatedPdfAndTextExporter.exportTranslatedPdf(
            context = getApplication(),
            document = doc,
            pages = pages,
            layoutMode = layoutMode,
            bothPageMode = effectiveBothPage
        )
        val guTxtFile = TranslatedPdfAndTextExporter.exportGujaratiTextFile(getApplication(), doc, pages)
        val biTxtFile = TranslatedPdfAndTextExporter.exportBilingualTextFile(getApplication(), doc, pages)

        val quality = when {
            pages.any { it.qualityStatus == TranslationQualityStatus.UNCLEAR_SOURCE_TEXT.name } ->
                TranslationQualityStatus.UNCLEAR_SOURCE_TEXT.name
            pages.any { it.qualityStatus == TranslationQualityStatus.NEEDS_REVIEW.name } ->
                TranslationQualityStatus.NEEDS_REVIEW.name
            pdfResult.layoutAdjusted ->
                TranslationQualityStatus.LAYOUT_WARNING.name
            else -> TranslationQualityStatus.VERIFIED_BY_CHECKS.name
        }

        val updated = doc.copy(
            translatedPdfPath = pdfResult.file.absolutePath,
            translatedTextPath = guTxtFile.absolutePath,
            bilingualTextPath = biTxtFile.absolutePath,
            translatedPageCount = pages.size,
            qualitySummary = quality,
            hasTranslated = pages.isNotEmpty()
        )
        repository.upsertTranslatedDocument(updated)
        updated
    }

    fun buildShareFileIntent(file: File, mimeType: String, title: String): Intent =
        TranslatedPdfAndTextExporter.buildShareIntent(getApplication(), file, mimeType, title)

    // Library Management
    fun renameDocument(doc: TranslatedDocumentEntity, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch {
            repository.upsertTranslatedDocument(doc.copy(title = newTitle.trim()))
            mutableSlice.update { it.copy(statusMessage = "દસ્તાવેજનું નામ બદલાયું") }
        }
    }

    fun moveDocumentToFolder(doc: TranslatedDocumentEntity, folderName: String, subjectCategory: String) {
        viewModelScope.launch {
            repository.upsertTranslatedDocument(
                doc.copy(
                    folderName = folderName.trim().ifBlank { "My Translated Documents" },
                    subjectCategory = subjectCategory
                )
            )
            mutableSlice.update { it.copy(statusMessage = "ફોલ્ડરમાં ખસેડવામાં આવ્યું") }
        }
    }

    fun toggleBookmarkDocument(doc: TranslatedDocumentEntity) {
        viewModelScope.launch {
            repository.upsertTranslatedDocument(doc.copy(isBookmarked = !doc.isBookmarked))
        }
    }

    fun deleteDocumentWithMode(doc: TranslatedDocumentEntity, mode: String) {
        viewModelScope.launch {
            repository.deleteTranslatedDocumentWithMode(doc, mode)
            mutableSlice.update {
                it.copy(
                    activeDocumentId = if (it.activeDocumentId == doc.id && mode == "BOTH") null else it.activeDocumentId,
                    statusMessage = when (mode) {
                        "ORIGINAL_ONLY" -> "માત્ર મૂળ ફાઇલ કાઢી નાખી (અનુવાદ સુરક્ષિત)"
                        "TRANSLATED_ONLY" -> "માત્ર અનુવાદિત ફાઇલો કાઢી નાખી (મૂળ ફાઇલ સુરક્ષિત)"
                        else -> "મૂળ અને અનુવાદિત બંને દસ્તાવેજો કાઢી નાખ્યા"
                    }
                )
            }
        }
    }

    // Terminology Dictionary CRUD
    fun upsertDictionaryEntry(
        id: Long = 0L,
        subjectCategory: String,
        englishTerm: String,
        gujaratiTerm: String,
        includeEnglishInParentheses: Boolean
    ) {
        if (englishTerm.isBlank() || gujaratiTerm.isBlank()) return
        viewModelScope.launch {
            repository.upsertTerminologyEntry(
                TerminologyEntryEntity(
                    id = id,
                    subjectCategory = subjectCategory.ifBlank { TerminologySeedData.allSubjectCategories.first() },
                    englishTerm = englishTerm.trim(),
                    gujaratiTerm = gujaratiTerm.trim(),
                    includeEnglishInParentheses = includeEnglishInParentheses,
                    isDefault = false
                )
            )
            mutableSlice.update { it.copy(statusMessage = "શબ્દકોશ એન્ટ્રી સેવ થઈ ✓") }
        }
    }

    fun deleteDictionaryEntry(entry: TerminologyEntryEntity) {
        viewModelScope.launch {
            repository.deleteTerminologyEntry(entry)
            mutableSlice.update { it.copy(statusMessage = "શબ્દકોશ એન્ટ્રી કાઢી નાખી") }
        }
    }
}
