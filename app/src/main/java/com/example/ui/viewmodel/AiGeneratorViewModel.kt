package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiConnectivityAndErrorUtils
import com.example.data.db.FlashcardDeckEntity
import com.example.data.db.FlashcardEntity
import com.example.data.db.ImportJobEntity
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.SubjectEntity
import com.example.data.db.TopicEntity
import com.example.data.importengine.AiGeneratorEngine
import com.example.data.importengine.AiGeneratorProgressState
import com.example.data.importengine.ExtractionMode
import com.example.data.importengine.GeneratedItemDraft
import com.example.data.importengine.GeneratorDifficulty
import com.example.data.importengine.GeneratorOutputLang
import com.example.data.importengine.GeneratorSourceDescriptor
import com.example.data.importengine.GeneratorTier
import com.example.data.importengine.GeneratorType
import com.example.data.importengine.GeneratorTaskUnit
import com.example.data.repository.AppRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class AiGeneratorConfig(
    val directInputText: String = "",
    val generatorType: GeneratorType = GeneratorType.MCQ,
    val difficulty: GeneratorDifficulty = GeneratorDifficulty.MEDIUM,
    val count: Int = 10,
    val outputLang: GeneratorOutputLang = GeneratorOutputLang.GUJARATI,
    val extractionMode: ExtractionMode = ExtractionMode.AUTO,
    val generationTier: GeneratorTier = GeneratorTier.STANDARD,
    val selectedSubjectId: Long? = null,
    val selectedTopicName: String = "",
    val selectedMicrothemeId: Long? = null,
    val pageRangeSpec: String = "All",
    val selectedDeckId: Long? = null,
    val customDeckTitle: String = "AI Generated Flashcards"
)

@Serializable
private data class AiGeneratorJobPayload(
    val config: AiGeneratorConfig = AiGeneratorConfig(),
    val drafts: List<GeneratedItemDraft> = emptyList(),
    val unitContextMap: Map<String, String> = emptyMap()
)

data class AiGeneratorUiState(
    val subjects: List<SubjectEntity> = emptyList(),
    val topics: List<TopicEntity> = emptyList(),
    val microthemes: List<MicrothemeEntity> = emptyList(),
    val decks: List<FlashcardDeckEntity> = emptyList(),
    val stagedSources: List<GeneratorSourceDescriptor> = emptyList(),
    val config: AiGeneratorConfig = AiGeneratorConfig(),
    val progress: AiGeneratorProgressState = AiGeneratorProgressState(),
    val drafts: List<GeneratedItemDraft> = emptyList(),
    val recoverableJob: ImportJobEntity? = null,
    val isPreparingFiles: Boolean = false,
    val regeneratingItemId: String? = null,
    val lastSavedSummary: String? = null,
    val statusMessage: String? = null
)

private data class AiGeneratorMutableSlice(
    val stagedSources: List<GeneratorSourceDescriptor> = emptyList(),
    val config: AiGeneratorConfig = AiGeneratorConfig(),
    val progress: AiGeneratorProgressState = AiGeneratorProgressState(),
    val drafts: List<GeneratedItemDraft> = emptyList(),
    val unitContextMap: Map<String, String> = emptyMap(),
    val recoverableJob: ImportJobEntity? = null,
    val isPreparingFiles: Boolean = false,
    val regeneratingItemId: String? = null,
    val lastSavedSummary: String? = null,
    val statusMessage: String? = null
)

class AiGeneratorViewModel(
    application: Application,
    private val repository: AppRepository
) : AndroidViewModel(application) {

    private val engine = AiGeneratorEngine(application)
    private val jsonCodec = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutableSlice = MutableStateFlow(AiGeneratorMutableSlice())
    private var activeJob: Job? = null

    val uiState: StateFlow<AiGeneratorUiState> = combine(
        repository.subjectsFlow,
        repository.topicsFlow,
        repository.microthemesFlow,
        repository.decksFlow,
        mutableSlice
    ) { subjects, topics, microthemes, decks, slice ->
        AiGeneratorUiState(
            subjects = subjects,
            topics = topics,
            microthemes = microthemes,
            decks = decks,
            stagedSources = slice.stagedSources,
            config = slice.config,
            progress = slice.progress,
            drafts = slice.drafts,
            recoverableJob = slice.recoverableJob,
            isPreparingFiles = slice.isPreparingFiles,
            regeneratingItemId = slice.regeneratingItemId,
            lastSavedSummary = slice.lastSavedSummary,
            statusMessage = slice.statusMessage
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AiGeneratorUiState())

    init {
        viewModelScope.launch {
            val job = repository.getLatestRecoverableImportJob("AI_GENERATOR")
            mutableSlice.update { it.copy(recoverableJob = job) }
        }
    }

    fun clearStatus() {
        mutableSlice.update { it.copy(statusMessage = null) }
    }

    fun updateConfig(transform: (AiGeneratorConfig) -> AiGeneratorConfig) {
        mutableSlice.update { it.copy(config = transform(it.config)) }
    }

    fun addSourceUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            mutableSlice.update { it.copy(isPreparingFiles = true) }
            val descriptors = engine.inspectAndStageSources(uris)
            mutableSlice.update { st ->
                st.copy(
                    stagedSources = st.stagedSources + descriptors,
                    isPreparingFiles = false,
                    statusMessage = "${descriptors.size} ફાઇલ AI Generator માટે તૈયાર છે"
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

    fun clearSources() {
        mutableSlice.update { st ->
            st.copy(
                stagedSources = emptyList(),
                config = st.config.copy(directInputText = "")
            )
        }
    }

    fun startGeneration(onlyFailedUnits: List<Int>? = null, resumeFromJob: ImportJobEntity? = null) {
        val current = mutableSlice.value
        if (resumeFromJob == null && current.config.directInputText.isBlank() && current.stagedSources.isEmpty()) {
            mutableSlice.update {
                it.copy(statusMessage = "કૃપા કરીને પહેલા લખાણ લખો અથવા PDF / TXT / ફોટો અપલોડ કરો")
            }
            return
        }
        if (!AiConnectivityAndErrorUtils.isNetworkConnected(getApplication())) {
            mutableSlice.update {
                it.copy(
                    statusMessage = "ઇન્ટરનેટ કનેક્શન ઉપલબ્ધ નથી. AI Generate કરવા માટે Wi-Fi / Mobile Data ચાલુ કરો.",
                    progress = it.progress.copy(
                        errorMessage = "ઇન્ટરનેટ કનેક્શન ઉપલબ્ધ નથી (Offline). AI Generate માટે ઓનલાઇન કનેક્શન જરૂરી છે."
                    )
                )
            }
            return
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            var cfg = mutableSlice.value.config
            var sources = mutableSlice.value.stagedSources
            val collectedDrafts = if (onlyFailedUnits != null || resumeFromJob != null) {
                mutableSlice.value.drafts.toMutableList()
            } else {
                mutableListOf()
            }
            val contextCache = mutableSlice.value.unitContextMap.toMutableMap()
            var jobId = resumeFromJob?.id ?: mutableSlice.value.recoverableJob?.id ?: 0L
            var completedCount = 0
            var totalUnits = 1
            val failedUnits = mutableListOf<Int>()

            // Cold-start recovery: restore stagedSources, config, drafts & unit context from DB
            if (resumeFromJob != null) {
                val decodedSources = runCatching {
                    jsonCodec.decodeFromString<List<GeneratorSourceDescriptor>>(resumeFromJob.sourceDescriptorsJson)
                }.getOrDefault(emptyList())
                val decodedPayload = runCatching {
                    jsonCodec.decodeFromString<AiGeneratorJobPayload>(resumeFromJob.stagedPreviewJson)
                }.getOrNull()

                if (decodedSources.isNotEmpty()) sources = decodedSources
                if (decodedPayload != null) {
                    cfg = decodedPayload.config
                    collectedDrafts.clear()
                    collectedDrafts.addAll(decodedPayload.drafts)
                    contextCache.putAll(decodedPayload.unitContextMap)
                }

                if (cfg.directInputText.isBlank() && sources.isEmpty()) {
                    mutableSlice.update {
                        it.copy(
                            statusMessage = "અધૂરો AI Generator સત્ર પુનઃસ્થાપિત કરવા માટે મૂળ સ્રોત મળી શક્યો નથી.",
                            recoverableJob = null
                        )
                    }
                    repository.deleteImportJob(resumeFromJob)
                    return@launch
                }

                mutableSlice.update {
                    it.copy(
                        stagedSources = sources,
                        config = cfg,
                        drafts = collectedDrafts.toList(),
                        unitContextMap = contextCache.toMap()
                    )
                }
            }

            try {
                val allUnits = engine.buildTaskUnits(cfg.directInputText, sources, cfg.pageRangeSpec)
                if (allUnits.isEmpty()) {
                    mutableSlice.update { it.copy(statusMessage = "કોઈ માન્ય લખાણ કે પૃષ્ઠ મળ્યું નથી") }
                    return@launch
                }

                val alreadyDoneKeys = collectedDrafts.map { "${it.sourceFileName}|${it.sourcePageNumber}" }.toSet()
                val unitsToRun: List<GeneratorTaskUnit> = when {
                    onlyFailedUnits != null -> allUnits.filter { it.unitIndex in onlyFailedUnits }
                    resumeFromJob != null -> allUnits.filterIndexed { idx, u ->
                        val doneByCount = idx < resumeFromJob.completedPages
                        val doneByDraft = "${u.sourceName}|${u.pageNumber}" in alreadyDoneKeys
                        !(doneByCount || doneByDraft)
                    }
                    else -> allUnits
                }

                totalUnits = allUnits.size.coerceAtLeast(1)
                completedCount = (allUnits.size - unitsToRun.size).coerceAtLeast(0)

                val sourceSummary = buildSourceSummary(cfg, sources)
                jobId = repository.upsertImportJob(
                    ImportJobEntity(
                        id = jobId,
                        importTarget = "AI_GENERATOR",
                        extractionMode = cfg.extractionMode.name,
                        inputLanguage = "AUTO",
                        outputLanguage = cfg.outputLang.code,
                        sourceSummary = sourceSummary,
                        sourceDescriptorsJson = jsonCodec.encodeToString(sources),
                        totalPages = totalUnits,
                        completedPages = completedCount,
                        status = "RUNNING",
                        stagedPreviewJson = jsonCodec.encodeToString(
                            AiGeneratorJobPayload(cfg, collectedDrafts, contextCache)
                        )
                    )
                )

                mutableSlice.update {
                    it.copy(
                        drafts = collectedDrafts.toList(),
                        lastSavedSummary = null,
                        progress = AiGeneratorProgressState(
                            jobId = jobId,
                            isRunning = true,
                            totalUnits = totalUnits,
                            completedUnits = completedCount,
                            currentLabel = sourceSummary,
                            statusMessage = "${cfg.generationTier.labelGu} • ${cfg.generatorType.labelGu} જનરેટ થઈ રહ્યા છે..."
                        )
                    )
                }

                val subjects = uiState.value.subjects
                val microthemes = uiState.value.microthemes
                val basePerUnit = (cfg.count.coerceIn(1, 30) / totalUnits).coerceAtLeast(1)
                val remainder = cfg.count.coerceIn(1, 30) % totalUnits

                for ((loopIdx, unit) in unitsToRun.withIndex()) {
                    val nowState = mutableSlice.value.progress
                    if (nowState.isPaused || nowState.isCancelled) break

                    val desiredCount = if (totalUnits == 1) {
                        cfg.count.coerceIn(1, 30)
                    } else {
                        (basePerUnit + if (loopIdx < remainder) 1 else 0).coerceIn(1, 15)
                    }

                    mutableSlice.update {
                        it.copy(
                            progress = it.progress.copy(
                                currentLabel = "${unit.sourceName} (ભાગ/પૃષ્ઠ ${unit.pageNumber})",
                                statusMessage = "${unit.sourceName} • પૃષ્ઠ ${unit.pageNumber} વિશ્લેષણ ચાલુ છે..."
                            )
                        )
                    }

                    try {
                        val output = engine.generateForUnit(
                            unit = unit,
                            countForUnit = desiredCount,
                            type = cfg.generatorType,
                            difficulty = cfg.difficulty,
                            outputLang = cfg.outputLang,
                            tier = cfg.generationTier,
                            extractionMode = cfg.extractionMode,
                            selectedSubjectId = cfg.selectedSubjectId,
                            selectedTopicName = cfg.selectedTopicName,
                            selectedMicrothemeId = cfg.selectedMicrothemeId,
                            subjects = subjects,
                            microthemes = microthemes
                        )
                        collectedDrafts.addAll(output.drafts)
                        contextCache["${unit.sourceName}|${unit.pageNumber}"] = output.extractedSourceContext
                        completedCount++

                        mutableSlice.update {
                            it.copy(
                                drafts = collectedDrafts.toList(),
                                unitContextMap = contextCache.toMap(),
                                progress = it.progress.copy(
                                    completedUnits = completedCount
                                )
                            )
                        }

                        repository.upsertImportJob(
                            ImportJobEntity(
                                id = jobId,
                                importTarget = "AI_GENERATOR",
                                extractionMode = cfg.extractionMode.name,
                                inputLanguage = "AUTO",
                                outputLanguage = cfg.outputLang.code,
                                sourceSummary = sourceSummary,
                                sourceDescriptorsJson = jsonCodec.encodeToString(sources),
                                totalPages = totalUnits,
                                completedPages = completedCount,
                                status = "RUNNING",
                                stagedPreviewJson = jsonCodec.encodeToString(
                                    AiGeneratorJobPayload(cfg, collectedDrafts, contextCache)
                                )
                            )
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failedUnits.add(unit.unitIndex)
                        val friendlyErr = AiConnectivityAndErrorUtils.formatFriendlyAiError(e)
                        mutableSlice.update {
                            it.copy(
                                progress = it.progress.copy(
                                    failedUnits = failedUnits.toList(),
                                    errorMessage = "${unit.sourceName} (p.${unit.pageNumber}): $friendlyErr"
                                )
                            )
                        }
                    }
                }

                val wasPaused = mutableSlice.value.progress.isPaused
                val hasFailures = failedUnits.isNotEmpty()
                val finalStatus = when {
                    wasPaused -> "PAUSED"
                    hasFailures -> "FAILED"
                    else -> "COMPLETED"
                }
                val finalJob = ImportJobEntity(
                    id = jobId,
                    importTarget = "AI_GENERATOR",
                    extractionMode = cfg.extractionMode.name,
                    inputLanguage = "AUTO",
                    outputLanguage = cfg.outputLang.code,
                    sourceSummary = sourceSummary,
                    sourceDescriptorsJson = jsonCodec.encodeToString(sources),
                    totalPages = totalUnits,
                    completedPages = completedCount,
                    status = finalStatus,
                    stagedPreviewJson = jsonCodec.encodeToString(
                        AiGeneratorJobPayload(cfg, collectedDrafts, contextCache)
                    ),
                    errorMessage = if (hasFailures) mutableSlice.value.progress.errorMessage.orEmpty() else ""
                )
                repository.upsertImportJob(finalJob)

                mutableSlice.update {
                    it.copy(
                        recoverableJob = if (wasPaused || hasFailures) finalJob else null,
                        progress = it.progress.copy(
                            isRunning = false,
                            canResume = wasPaused || hasFailures,
                            statusMessage = when {
                                wasPaused -> "જનરેશન રોકાયું (Paused) — ગમે ત્યારે ચાલુ રાખો"
                                hasFailures && collectedDrafts.isEmpty() -> "AI જનરેશન નિષ્ફળ — ફરી પ્રયાસ કરો"
                                hasFailures -> "${collectedDrafts.size} આઇટમ્સ બની, ${failedUnits.size} ભાગ નિષ્ફળ"
                                else -> "કુલ ${collectedDrafts.size} AI આઇટમ્સ તૈયાર ✓"
                            }
                        ),
                        statusMessage = if (!wasPaused && !hasFailures && collectedDrafts.isNotEmpty()) {
                            "${collectedDrafts.size} ${cfg.generatorType.labelGu} તૈયાર ✓"
                        } else null
                    )
                }
            } catch (ce: CancellationException) {
                val isPausedNow = mutableSlice.value.progress.isPaused
                if (isPausedNow && jobId > 0L) {
                    withContext(NonCancellable) {
                        val pausedJob = ImportJobEntity(
                            id = jobId,
                            importTarget = "AI_GENERATOR",
                            extractionMode = cfg.extractionMode.name,
                            inputLanguage = "AUTO",
                            outputLanguage = cfg.outputLang.code,
                            sourceSummary = buildSourceSummary(cfg, sources),
                            sourceDescriptorsJson = jsonCodec.encodeToString(sources),
                            totalPages = totalUnits,
                            completedPages = completedCount,
                            status = "PAUSED",
                            stagedPreviewJson = jsonCodec.encodeToString(
                                AiGeneratorJobPayload(cfg, collectedDrafts, contextCache)
                            )
                        )
                        repository.upsertImportJob(pausedJob)
                        mutableSlice.update {
                            it.copy(
                                recoverableJob = pausedJob,
                                drafts = collectedDrafts.toList(),
                                unitContextMap = contextCache.toMap(),
                                progress = it.progress.copy(
                                    isRunning = false,
                                    canResume = true,
                                    statusMessage = "જનરેશન રોકાયું (Paused) — ગમે ત્યારે ચાલુ રાખો"
                                )
                            )
                        }
                    }
                }
                throw ce
            } finally {
                AiGeneratorEngine.cleanupTempFiles(getApplication())
            }
        }
    }

    fun pauseGeneration() {
        mutableSlice.update {
            it.copy(progress = it.progress.copy(isPaused = true, isRunning = false, canResume = true))
        }
        activeJob?.cancel()
    }

    fun resumeGeneration() {
        viewModelScope.launch {
            val recJob = mutableSlice.value.recoverableJob
                ?: repository.getLatestRecoverableImportJob("AI_GENERATOR")
            if (recJob != null) {
                mutableSlice.update {
                    it.copy(
                        recoverableJob = recJob,
                        progress = it.progress.copy(isPaused = false, isCancelled = false, errorMessage = null)
                    )
                }
                startGeneration(resumeFromJob = recJob)
            } else {
                mutableSlice.update { it.copy(statusMessage = "ફરી શરૂ કરવા માટે કોઈ અધૂરો સત્ર ઉપલબ્ધ નથી") }
            }
        }
    }

    fun retryFailedUnits() {
        val failed = mutableSlice.value.progress.failedUnits
        if (failed.isEmpty()) {
            startGeneration()
            return
        }
        mutableSlice.update {
            it.copy(progress = it.progress.copy(isPaused = false, isCancelled = false, failedUnits = emptyList(), errorMessage = null))
        }
        startGeneration(onlyFailedUnits = failed)
    }

    fun cancelGeneration() {
        val job = mutableSlice.value.recoverableJob
        mutableSlice.update {
            it.copy(
                recoverableJob = null,
                progress = it.progress.copy(isCancelled = true, isPaused = false, isRunning = false, canResume = false)
            )
        }
        activeJob?.cancel()
        viewModelScope.launch {
            if (job != null) repository.deleteImportJob(job)
            repository.getLatestRecoverableImportJob("AI_GENERATOR")?.let { repository.deleteImportJob(it) }
        }
        AiGeneratorEngine.cleanupTempFiles(getApplication())
    }

    fun discardRecoverableJob() {
        val job = mutableSlice.value.recoverableJob ?: return
        viewModelScope.launch {
            repository.deleteImportJob(job)
            mutableSlice.update { it.copy(recoverableJob = null) }
        }
    }

    fun updateDraft(updated: GeneratedItemDraft) {
        mutableSlice.update { st ->
            st.copy(drafts = st.drafts.map { if (it.tempId == updated.tempId) updated else it })
        }
    }

    fun deleteDraft(tempId: String) {
        mutableSlice.update { st ->
            st.copy(drafts = st.drafts.filterNot { it.tempId == tempId })
        }
    }

    fun toggleBookmarkDraft(tempId: String) {
        mutableSlice.update { st ->
            st.copy(drafts = st.drafts.map { if (it.tempId == tempId) it.copy(isBookmarked = !it.isBookmarked) else it })
        }
    }

    fun toggleSelectDraft(tempId: String) {
        mutableSlice.update { st ->
            st.copy(drafts = st.drafts.map { if (it.tempId == tempId) it.copy(selected = !it.selected) else it })
        }
    }

    fun selectAllDrafts(selectAll: Boolean) {
        mutableSlice.update { st ->
            st.copy(drafts = st.drafts.map { it.copy(selected = selectAll) })
        }
    }

    fun regenerateSingleDraft(tempId: String) {
        val existing = mutableSlice.value.drafts.find { it.tempId == tempId } ?: return
        if (!AiConnectivityAndErrorUtils.isNetworkConnected(getApplication())) {
            mutableSlice.update { it.copy(statusMessage = "ઇન્ટરનેટ કનેક્શન ઉપલબ્ધ નથી. Regenerate માટે ઓનલાઇન આવો.") }
            return
        }
        viewModelScope.launch {
            mutableSlice.update { it.copy(regeneratingItemId = tempId) }
            runCatching {
                val contextKey = "${existing.sourceFileName}|${existing.sourcePageNumber}"
                val ctxText = mutableSlice.value.unitContextMap[contextKey]
                    ?: mutableSlice.value.config.directInputText.ifBlank { existing.originalExcerpt }
                val fresh = engine.regenerateSingleItem(
                    existing = existing,
                    sourceContext = ctxText,
                    subjects = uiState.value.subjects,
                    microthemes = uiState.value.microthemes
                )
                if (fresh != null) {
                    mutableSlice.update { st ->
                        st.copy(
                            drafts = st.drafts.map { if (it.tempId == tempId) fresh else it },
                            regeneratingItemId = null,
                            statusMessage = "આઇટમ ફરી જનરેટ થઈ ✓"
                        )
                    }
                } else {
                    mutableSlice.update { it.copy(regeneratingItemId = null, statusMessage = "ફરી જનરેટમાં ખાલી જવાબ મળ્યો") }
                }
            }.onFailure { err ->
                val friendly = AiConnectivityAndErrorUtils.formatFriendlyAiError(err)
                mutableSlice.update {
                    it.copy(regeneratingItemId = null, statusMessage = "Regenerate નિષ્ફળ: $friendly")
                }
            }
        }
    }

    fun regenerateAll() {
        startGeneration()
    }

    fun saveSelectedToFlashcards(deckId: Long?, customDeckTitle: String) {
        val selectedDrafts = mutableSlice.value.drafts.filter { it.selected }
        if (selectedDrafts.isEmpty()) {
            mutableSlice.update { it.copy(statusMessage = "સેવ કરવા માટે ઓછામાં ઓછી 1 આઇટમ પસંદ કરો") }
            return
        }
        viewModelScope.launch {
            val cfg = mutableSlice.value.config
            val targetDeckId = deckId ?: repository.createOrGetDeckByTitle(
                title = customDeckTitle.ifBlank {
                    cfg.selectedTopicName.ifBlank { "AI ${cfg.generatorType.labelEn}" }
                },
                subjectId = cfg.selectedSubjectId,
                microthemeId = cfg.selectedMicrothemeId,
                categoryType = "IMPORTED"
            )

            val entities = selectedDrafts.map { draft ->
                val genType = GeneratorType.fromCode(draft.generatorType)
                val resolvedBack = if (draft.isMcq && draft.optionA.isNotBlank()) {
                    buildString {
                        appendLine("સાચો જવાબ: ${draft.correctOption.ifBlank { draft.backText }}")
                        if (draft.optionA.isNotBlank()) appendLine("(A) ${draft.optionA}")
                        if (draft.optionB.isNotBlank()) appendLine("(B) ${draft.optionB}")
                        if (draft.optionC.isNotBlank()) appendLine("(C) ${draft.optionC}")
                        if (draft.optionD.isNotBlank()) appendLine("(D) ${draft.optionD}")
                        if (draft.explanation.isNotBlank()) {
                            appendLine()
                            append(draft.explanation)
                        }
                    }.trim()
                } else {
                    draft.backText
                }

                FlashcardEntity(
                    deckId = targetDeckId,
                    subjectId = draft.subjectId ?: cfg.selectedSubjectId,
                    microthemeId = draft.microthemeId ?: cfg.selectedMicrothemeId,
                    frontText = draft.frontText,
                    backText = resolvedBack,
                    notes = if (draft.topicName.isNotBlank()) "Topic: ${draft.topicName} • Difficulty: ${draft.difficulty}" else "",
                    isImportant = draft.isBookmarked,
                    cardType = genType.flashcardCardTypeCode,
                    originalText = draft.originalExcerpt.ifBlank { draft.frontText },
                    shortRevisionText = draft.shortRevisionText.ifBlank { resolvedBack.take(120) },
                    aiExplanation = draft.explanation,
                    sourceLanguage = "AUTO",
                    outputLanguage = draft.outputLanguage,
                    sourceFileName = draft.sourceFileName,
                    sourcePageNumber = draft.sourcePageNumber,
                    extractionMode = "${draft.extractionMode}_AI_GEN",
                    isVerifiedBySource = !draft.needsReview
                )
            }

            val report = repository.importValidatedFlashcards(
                cards = entities,
                sourceSummary = selectedDrafts.firstOrNull()?.sourceFileName ?: "AI Generator",
                extractionMode = cfg.extractionMode.name,
                totalDetected = selectedDrafts.size,
                requiringReview = selectedDrafts.count { it.needsReview },
                failedPagesCsv = ""
            )

            val savedIds = selectedDrafts.map { it.tempId }.toSet()
            val summary = "${report.importedCount} ફ્લેશકાર્ડ્સ ડેકમાં સેવ થયા (${report.duplicateCount} ડુપ્લિકેટ છોડ્યા) ✓"
            mutableSlice.update { st ->
                st.copy(
                    drafts = st.drafts.map { if (it.tempId in savedIds) it.copy(isSaved = true) else it },
                    lastSavedSummary = summary,
                    statusMessage = summary
                )
            }
        }
    }

    fun saveSelectedToMcqBank() {
        val selectedMcqs = mutableSlice.value.drafts.filter {
            it.selected && (it.isMcq || (it.optionA.isNotBlank() && it.optionB.isNotBlank()))
        }
        if (selectedMcqs.isEmpty()) {
            mutableSlice.update {
                it.copy(statusMessage = "MCQ Bank માં સેવ કરવા માટે A-D વિકલ્પો સાથેનો ઓછામાં ઓછો 1 MCQ પસંદ કરો")
            }
            return
        }
        viewModelScope.launch {
            val cfg = mutableSlice.value.config
            val mapped = selectedMcqs.map { draft ->
                val hash = repository.computeQuestionHash(draft.frontText, draft.optionA, draft.optionB)
                val microIds = listOfNotNull(draft.microthemeId ?: cfg.selectedMicrothemeId)
                val entity = PyqQuestionEntity(
                    questionText = draft.frontText,
                    optionA = draft.optionA.ifBlank { "વિકલ્પ (A)" },
                    optionB = draft.optionB.ifBlank { "વિકલ્પ (B)" },
                    optionC = draft.optionC.ifBlank { "વિકલ્પ (C)" },
                    optionD = draft.optionD.ifBlank { "વિકલ્પ (D)" },
                    correctOption = draft.correctOption,
                    explanation = draft.explanation.ifBlank { draft.backText },
                    examYear = 0,
                    subjectId = draft.subjectId ?: cfg.selectedSubjectId,
                    sourcePdfName = draft.sourceFileName,
                    sourcePageNumber = draft.sourcePageNumber,
                    verificationStatus = if (draft.needsReview || draft.correctOption.isBlank()) "NEEDS_REVIEW" else "VERIFIED",
                    isBookmarked = draft.isBookmarked,
                    needsReview = draft.needsReview || draft.correctOption.isBlank(),
                    personalNotes = if (draft.topicName.isNotBlank()) "Topic: ${draft.topicName} (${draft.difficulty})" else "",
                    contentHash = hash,
                    examName = "AI Generated (${draft.difficulty})",
                    paper = draft.generationTier,
                    topicName = draft.topicName,
                    questionType = "MCQ",
                    originalLanguage = draft.outputLanguage,
                    originalText = draft.originalExcerpt.ifBlank { draft.frontText },
                    translatedText = draft.frontText,
                    aiSuggestedOption = draft.correctOption
                )
                entity to microIds
            }

            val report = repository.importValidatedPyqs(
                questionsWithMicrothemes = mapped,
                sourcePdfName = selectedMcqs.firstOrNull()?.sourceFileName ?: "AI Generator",
                totalDetected = selectedMcqs.size,
                requiringReview = selectedMcqs.count { it.needsReview },
                failedPagesCsv = "",
                extractionMode = cfg.extractionMode.name
            )

            val savedIds = selectedMcqs.map { it.tempId }.toSet()
            val summary = "${report.importedCount} MCQs પ્રશ્ન બેંકમાં સેવ થયા (${report.duplicateCount} ડુપ્લિકેટ છોડ્યા) ✓"
            mutableSlice.update { st ->
                st.copy(
                    drafts = st.drafts.map { if (it.tempId in savedIds) it.copy(isSaved = true) else it },
                    lastSavedSummary = summary,
                    statusMessage = summary
                )
            }
        }
    }

    private fun buildSourceSummary(cfg: AiGeneratorConfig, sources: List<GeneratorSourceDescriptor>): String {
        return when {
            sources.isNotEmpty() -> sources.joinToString(", ") { it.fileName }.take(80)
            cfg.selectedTopicName.isNotBlank() -> "Direct Text (${cfg.selectedTopicName})"
            else -> "Direct Text Input"
        }
    }
}
