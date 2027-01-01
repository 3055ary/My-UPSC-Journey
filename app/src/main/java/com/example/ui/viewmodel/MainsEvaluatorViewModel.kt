package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.UpscApplication
import com.example.data.background.AppBackgroundTaskType
import com.example.data.db.MainsAnswerEntity
import com.example.data.firebase.currentFirebaseUserOrNull
import com.example.data.mains.AnswerLanguage
import com.example.data.mains.EvaluationScope
import com.example.data.mains.EvaluationSetupConfig
import com.example.data.mains.EvaluationWorkStatus
import com.example.data.mains.MainsAiService
import com.example.data.mains.MainsEvaluationPdfExporter
import com.example.data.mains.MainsEvaluationRecord
import com.example.data.mains.MainsFirestoreRepository
import com.example.data.mains.MainsLocalEvaluationStore
import com.example.data.mains.MainsPaperType
import com.example.data.mains.MainsScoringMath
import com.example.data.mains.MainsTopperInsightStore
import com.example.data.mains.MainsVisionOcrService
import com.example.data.mains.TopperCopyInsights
import com.example.data.mains.ScriptLanguageOption
import com.example.data.mains.UserQuotaProfile
import com.example.data.repository.AppRepository
import com.example.ui.components.DateTimeUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import kotlinx.coroutines.Dispatchers

private const val DIRECT_EVAL_TAG = "MainsEvalVM"

sealed interface DirectEvalUiStatus {
    data object Idle : DirectEvalUiStatus
    data class Loading(val statusText: String) : DirectEvalUiStatus
    data class Success(val record: MainsEvaluationRecord) : DirectEvalUiStatus
    data class Error(val message: String) : DirectEvalUiStatus
}

data class MainsEvaluatorUiState(
    val isSignedIn: Boolean = false,
    val profile: UserQuotaProfile? = null,
    val evaluations: List<MainsEvaluationRecord> = emptyList(),
    val directStatus: DirectEvalUiStatus = DirectEvalUiStatus.Idle,
    val activeResult: MainsEvaluationRecord? = null,
    val activeGroupResults: List<MainsEvaluationRecord> = emptyList(),
    val ocrPages: List<Bitmap> = emptyList(),
    val isOcrRunning: Boolean = false,
    val isGeneratingModelAnswer: Boolean = false,
    val isExportingPdf: Boolean = false,
    val ocrExtractedText: String = "",
    val ocrUnclearCount: Int = 0,
    val ocrConfidenceNote: String = "",
    val ocrError: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val topperInsights: TopperCopyInsights? = null,
    val isStudyingTopper: Boolean = false,
    val topperProgress: String? = null,
    val topperError: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainsEvaluatorViewModel(
    private val app: Application,
    private val repository: AppRepository,
    firestoreRepoProvider: () -> MainsFirestoreRepository,
    private val aiService: MainsAiService
) : ViewModel() {

    // Direct evaluation works offline. Do not initialize Firestore until a signed-in user
    // actually needs cloud quota, history, or synchronization.
    private val firestoreRepo: MainsFirestoreRepository by lazy { firestoreRepoProvider() }

    private val _authUid = MutableStateFlow(currentFirebaseUserOrNull()?.uid)
    private val _localEvaluations = MutableStateFlow<List<MainsEvaluationRecord>>(emptyList())
    private val _directStatus = MutableStateFlow<DirectEvalUiStatus>(DirectEvalUiStatus.Idle)
    private val _activeResult = MutableStateFlow<MainsEvaluationRecord?>(null)
    private val _activeGroupResults = MutableStateFlow<List<MainsEvaluationRecord>>(emptyList())
    private val _ocrPages = MutableStateFlow<List<Bitmap>>(emptyList())
    private val _ocrState = MutableStateFlow(OcrBoxState())
    private val _flags = MutableStateFlow(BusyFlags())
    private val _messages = MutableStateFlow<Pair<String?, String?>>(null to null)

    private val appScope get() = (app as? UpscApplication)?.applicationScope ?: viewModelScope
    private val taskManager get() = (app as? UpscApplication)?.backgroundTaskManager

    private data class OcrBoxState(
        val isRunning: Boolean = false,
        val extractedText: String = "",
        val unclearCount: Int = 0,
        val confidenceNote: String = "",
        val error: String? = null
    )

    private data class BusyFlags(
        val isGeneratingModelAnswer: Boolean = false,
        val isExportingPdf: Boolean = false
    )

    private data class TopperStudyState(
        val insights: TopperCopyInsights? = null,
        val isStudying: Boolean = false,
        val progress: String? = null,
        val error: String? = null
    )

    private val _topperStudy = MutableStateFlow(TopperStudyState())

    init {
        // Two JSON stores are read here; constructing this ViewModel happens on the first
        // frame, so the reads must not sit between the user and the home screen.
        launchSafe(Dispatchers.IO) {
            val storedTopper = MainsTopperInsightStore.latestAny(app)
            if (storedTopper != null) {
                _topperStudy.value = TopperStudyState(insights = storedTopper)
            }
            val saved = MainsLocalEvaluationStore.loadAll(app)
            if (saved.isNotEmpty()) {
                _localEvaluations.value = saved
            }
        }
    }

    private val cloudEvaluationsFlow = _authUid.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList())
        else firestoreRepo.observeMainsEvaluations(uid)
    }

    private val cloudProfileFlow = _authUid.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(null)
        else firestoreRepo.observeUserProfile(uid)
    }

    private val cloudBundle = combine(
        _authUid,
        cloudProfileFlow,
        cloudEvaluationsFlow,
        _localEvaluations
    ) { uid, profile, cloudEvals, localEvals ->
        val localById = localEvals.associateBy { it.id }
        val mergedCloud = cloudEvals.map { c ->
            val local = localById[c.id]
            if (local != null && c.localPagePathsJson == "[]" && local.localPagePathsJson != "[]") {
                c.copy(
                    localPagePathsJson = local.localPagePathsJson,
                    fairnessVote = c.fairnessVote.ifBlank { local.fairnessVote },
                    fairnessStars = if (c.fairnessStars > 0) c.fairnessStars else local.fairnessStars,
                    modelAnswer = c.modelAnswer.ifBlank { local.modelAnswer }
                )
            } else {
                c
            }
        }
        val merged = (localEvals + mergedCloud).distinctBy { it.id }
        Triple(!uid.isNullOrBlank(), profile, merged)
    }

    private val evalBundle = combine(
        _directStatus,
        _activeResult,
        _activeGroupResults,
        _messages,
        _topperStudy
    ) { status, active, group, msgs, topper ->
        EvalBundle(status, active, group, msgs, topper)
    }

    private data class EvalBundle(
        val status: DirectEvalUiStatus,
        val active: MainsEvaluationRecord?,
        val group: List<MainsEvaluationRecord>,
        val msgs: Pair<String?, String?>,
        val topper: TopperStudyState
    )

    val uiState: StateFlow<MainsEvaluatorUiState> = combine(
        cloudBundle,
        evalBundle,
        _ocrPages,
        _ocrState,
        _flags
    ) { cloud, eval, pages, ocr, flags ->
        MainsEvaluatorUiState(
            isSignedIn = cloud.first,
            profile = cloud.second,
            evaluations = cloud.third,
            directStatus = eval.status,
            activeResult = eval.active,
            activeGroupResults = eval.group,
            ocrPages = pages,
            isOcrRunning = ocr.isRunning,
            isGeneratingModelAnswer = flags.isGeneratingModelAnswer,
            isExportingPdf = flags.isExportingPdf,
            ocrExtractedText = ocr.extractedText,
            ocrUnclearCount = ocr.unclearCount,
            ocrConfidenceNote = ocr.confidenceNote,
            ocrError = ocr.error,
            statusMessage = eval.msgs.first,
            errorMessage = eval.msgs.second,
            topperInsights = eval.topper.insights,
            isStudyingTopper = eval.topper.isStudying,
            topperProgress = eval.topper.progress,
            topperError = eval.topper.error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainsEvaluatorUiState(isSignedIn = currentFirebaseUserOrNull() != null)
    )

    fun refreshAuthState() {
        val uid = currentFirebaseUserOrNull()?.uid
        _authUid.value = uid
        if (!uid.isNullOrBlank()) {
            launchSafe { firestoreRepo.ensureUserProfile() }
        }
    }

    fun clearMessages() {
        _messages.value = null to null
        _ocrState.value = _ocrState.value.copy(error = null)
    }

    fun clearActiveResult() {
        _activeResult.value = null
        _activeGroupResults.value = emptyList()
        _directStatus.value = DirectEvalUiStatus.Idle
    }

    fun selectResult(evalId: String) {
        val all = uiState.value.evaluations
        val found = all.find { it.id == evalId } ?: return
        val groupId = found.questionGroupId.ifBlank { found.id }
        val group = all
            .filter { (it.questionGroupId.ifBlank { it.id }) == groupId }
            .sortedBy { it.questionNumber }
            .ifEmpty { listOf(found) }
        _activeResult.value = found
        _activeGroupResults.value = group
        _directStatus.value = DirectEvalUiStatus.Success(found)
    }

    fun addOcrImageUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        launchSafe {
            val res = MainsVisionOcrService.loadBitmapsFromImageUris(app, uris)
            res.onSuccess { loaded ->
                _ocrPages.value = (_ocrPages.value + loaded.bitmaps).take(MainsVisionOcrService.MAX_PAGES_PER_UPLOAD)
                if (loaded.truncatedCount > 0) {
                    _messages.value = "મહત્તમ ${MainsVisionOcrService.MAX_PAGES_PER_UPLOAD} પૃષ્ઠો પસંદ કરી શકાય છે." to null
                } else {
                    _messages.value = "${loaded.bitmaps.size} ફોટા ઉમેરાયા." to null
                }
            }.onFailure { err ->
                _ocrState.value = _ocrState.value.copy(error = err.localizedMessage ?: "છબીઓ લોડ થઈ શકી નથી.")
            }
        }
    }

    fun addOcrPdfUri(uri: Uri) {
        launchSafe {
            val res = MainsVisionOcrService.renderBitmapsFromPdfUri(app, uri)
            res.onSuccess { loaded ->
                _ocrPages.value = (_ocrPages.value + loaded.bitmaps).take(MainsVisionOcrService.MAX_PAGES_PER_UPLOAD)
                val extra = if (loaded.truncatedCount > 0) " (પ્રથમ ${loaded.bitmaps.size} પેજ લોડ થયા)" else ""
                _messages.value = "PDF માંથી ${loaded.bitmaps.size} પૃષ્ઠો લોડ થયા.$extra" to null
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "PDF લોડ થઈ શકી નથી."
                _ocrState.value = _ocrState.value.copy(error = msg)
                _messages.value = null to msg
            }
        }
    }

    fun moveOcrPage(index: Int, delta: Int) {
        val list = _ocrPages.value.toMutableList()
        val target = index + delta
        if (index in list.indices && target in list.indices) {
            val tmp = list[target]
            list[target] = list[index]
            list[index] = tmp
            _ocrPages.value = list
        }
    }

    fun removeOcrPage(index: Int) {
        val list = _ocrPages.value.toMutableList()
        if (index in list.indices) {
            list.removeAt(index)
            _ocrPages.value = list
        }
    }

    fun clearOcrState() {
        _ocrPages.value = emptyList()
        _ocrState.value = OcrBoxState()
    }

    fun updateOcrExtractedText(text: String) {
        _ocrState.value = _ocrState.value.copy(extractedText = text)
    }

    fun runHandwrittenOcr(languageHint: AnswerLanguage? = null) {
        val pages = _ocrPages.value
        if (pages.isEmpty()) {
            _ocrState.value = _ocrState.value.copy(error = "પહેલા જવાબના ફોટા અથવા PDF પસંદ કરો.")
            return
        }
        val taskId = "mains_ocr_direct"
        appScope.launch {
            _ocrState.value = _ocrState.value.copy(isRunning = true, error = null)
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.MAINS_OCR,
                title = "હસ્તલિખિત OCR સ્કેન",
                detail = "${pages.size} પેજમાંથી ટેક્સ્ટ વાંચાઈ રહ્યો છે...",
                routeKey = "mains_ai_evaluator"
            )
            val uid = currentFirebaseUserOrNull()?.uid
            if (!uid.isNullOrBlank()) {
                val quota = firestoreRepo.checkAndConsumeDailyAiQuota(incrementEvalCounter = false)
                if (quota.isFailure) {
                    val err = quota.exceptionOrNull()?.localizedMessage ?: "દૈનિક મર્યાદા પૂરી થઈ."
                    _ocrState.value = _ocrState.value.copy(
                        isRunning = false,
                        error = err
                    )
                    taskManager?.finishTask(taskId, "OCR નિષ્ફળ", err, isError = true)
                    return@launch
                }
            }
            val start = System.currentTimeMillis()
            try {
                val res = aiService.extractHandwrittenText(pages, languageHint)
                val latency = System.currentTimeMillis() - start
                if (res.isSuccess) {
                    val out = res.getOrThrow()
                    if (!uid.isNullOrBlank()) {
                        firestoreRepo.logAiUsage("OCR", out.modelUsed, out.promptTokens, out.outputTokens, true, latencyMs = latency)
                    }
                    _ocrState.value = _ocrState.value.copy(
                        isRunning = false,
                        extractedText = out.extractedText,
                        unclearCount = out.unclearMarkerCount,
                        confidenceNote = out.confidenceNote,
                        error = null
                    )
                    taskManager?.finishTask(taskId, "OCR પૂર્ણ", "${pages.size} પેજમાંથી ટેક્સ્ટ તૈયાર છે.")
                } else {
                    val msg = res.exceptionOrNull()?.localizedMessage ?: "OCR નિષ્ફળ ગયું."
                    if (!uid.isNullOrBlank()) {
                        firestoreRepo.logAiUsage("OCR", "gemini-4-hydrogen", 0, 0, false, msg, latency)
                    }
                    _ocrState.value = _ocrState.value.copy(isRunning = false, error = msg)
                    taskManager?.finishTask(taskId, "OCR નિષ્ફળ", msg, isError = true)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(DIRECT_EVAL_TAG, "OCR timed out", e)
                val err = "OCR પ્રક્રિયાનો સમય પૂરો થયો."
                _ocrState.value = _ocrState.value.copy(isRunning = false, error = err)
                taskManager?.finishTask(taskId, "OCR નિષ્ફળ", err, isError = true)
            } catch (e: CancellationException) {
                taskManager?.finishTask(taskId)
                throw e
            } catch (e: Exception) {
                Log.e(DIRECT_EVAL_TAG, "OCR error", e)
                val err = e.localizedMessage ?: "OCR ભૂલ"
                _ocrState.value = _ocrState.value.copy(isRunning = false, error = err)
                taskManager?.finishTask(taskId, "OCR નિષ્ફળ", err, isError = true)
            }
        }
    }

    /**
     * Direct Likho-style multimodal Gemini Vision evaluation of handwritten sheets (images or PDF pages).
     * Persists uploaded pages locally, auto-detects question(s), computes 4-part quarter-mark breakdown,
     * produces red-pen page margin annotations + Answer Analysis infographic, and opens the Evaluation Report.
     */
    fun submitHandwrittenForEvaluation(
        config: EvaluationSetupConfig,
        questionOverride: String = "",
        topicTag: String = "",
        maxMarksOverride: Double? = null,
        wordLimitOverride: Int? = null,
        parentEvalId: String = "",
        pyqId: String = "",
        elapsedSeconds: Int = 0
    ) {
        val pages = _ocrPages.value
        if (pages.isEmpty()) {
            val msg = "કૃપા કરીને પહેલા જવાબના ફોટા અથવા PDF અપલોડ કરો."
            _directStatus.value = DirectEvalUiStatus.Error(msg)
            _messages.value = null to msg
            return
        }
        appScope.launch {
            executeVisionEvaluation(
                pages = pages,
                config = config,
                questionOverride = questionOverride,
                topicTag = topicTag,
                maxMarksOverride = maxMarksOverride,
                wordLimitOverride = wordLimitOverride,
                parentEvalId = parentEvalId,
                pyqId = pyqId,
                elapsedSeconds = elapsedSeconds,
                existingPaths = emptyList()
            )
        }
    }

    /**
     * Re-runs a fresh AI evaluation on the active evaluation copy ("Hard Refresh" button).
     */
    fun hardRefreshEvaluation(records: List<MainsEvaluationRecord>) {
        val first = records.firstOrNull() ?: return
        appScope.launch {
            val savedPaths = MainsScoringMath.decodeStringList(first.localPagePathsJson)
            val persistedBitmaps = MainsVisionOcrService.loadPersistedPageBitmapsForAi(savedPaths)
            if (persistedBitmaps.isNotEmpty()) {
                val paper = MainsPaperType.entries.find { it.code.equals(first.paperType, true) } ?: MainsPaperType.GS1
                val config = EvaluationSetupConfig(
                    examType = com.example.data.mains.EvaluationExamType.fromCode(first.examType),
                    paperCategory = com.example.data.mains.PaperCategory.fromCode(first.paperCategory),
                    paperType = paper,
                    optionalSubject = first.optionalSubject,
                    scope = EvaluationScope.fromCode(first.evalScope),
                    languageCode = first.resolvedLanguageCode()
                )
                executeVisionEvaluation(
                    pages = persistedBitmaps,
                    config = config,
                    questionOverride = if (records.size == 1) first.questionText else "",
                    topicTag = first.topicTag,
                    maxMarksOverride = if (records.size == 1) first.maxMarks else null,
                    wordLimitOverride = if (records.size == 1) first.wordLimit else null,
                    parentEvalId = first.parentEvalId,
                    pyqId = first.pyqId,
                    elapsedSeconds = 0,
                    existingPaths = savedPaths
                )
            } else if (first.answerText.isNotBlank()) {
                val paper = MainsPaperType.entries.find { it.code.equals(first.paperType, true) } ?: MainsPaperType.GS1
                val langOpt = ScriptLanguageOption.fromCode(first.resolvedLanguageCode())
                evaluateAnswerDirect(
                    paperType = paper,
                    questionText = first.questionText,
                    topicTag = first.topicTag,
                    maxMarks = first.maxMarks,
                    wordLimit = first.wordLimit,
                    answerText = first.answerText,
                    inputMode = first.inputMode,
                    ocrConfidenceNote = first.ocrConfidenceNote,
                    languageOverride = langOpt.firestoreFallback,
                    parentEvalId = first.parentEvalId,
                    pyqId = first.pyqId,
                    elapsedSeconds = 0,
                    languageOption = langOpt,
                    examLabel = first.examType
                )
            } else {
                _messages.value = null to "Hard Refresh માટે મૂળ જવાબ પેજ ઉપલબ્ધ નથી."
            }
        }
    }

    private suspend fun executeVisionEvaluation(
        pages: List<Bitmap>,
        config: EvaluationSetupConfig,
        questionOverride: String,
        topicTag: String,
        maxMarksOverride: Double?,
        wordLimitOverride: Int?,
        parentEvalId: String,
        pyqId: String,
        elapsedSeconds: Int,
        existingPaths: List<String>
    ) {
        val uid = currentFirebaseUserOrNull()?.uid
        val groupId = UUID.randomUUID().toString()
        val taskId = "mains_eval_$groupId"
        val startStatus = "હસ્તલિખિત ${pages.size} પેજ અપલોડ અને તૈયાર થઈ રહ્યા છે..."
        _directStatus.value = DirectEvalUiStatus.Loading(startStatus)
        _messages.value = null to null
        taskManager?.startTask(
            id = taskId,
            type = AppBackgroundTaskType.MAINS_EVALUATION,
            title = "AI Mains મૂલ્યાંકન",
            detail = startStatus,
            routeKey = "mains_ai_evaluator"
        )

        if (!uid.isNullOrBlank()) {
            val quotaCheck = firestoreRepo.checkAndConsumeDailyAiQuota(incrementEvalCounter = true)
            if (quotaCheck.isFailure) {
                val msg = quotaCheck.exceptionOrNull()?.localizedMessage ?: "દૈનિક AI મર્યાદા પૂરી થઈ."
                _directStatus.value = DirectEvalUiStatus.Error(msg)
                _messages.value = null to msg
                taskManager?.finishTask(taskId, "AI મૂલ્યાંકન નિષ્ફળ", msg, isError = true)
                return
            }
        }

        val persistedPaths = if (existingPaths.isNotEmpty()) {
            existingPaths
        } else {
            MainsVisionOcrService.persistPageBitmaps(app, groupId, pages)
        }

        val startMs = System.currentTimeMillis()
        try {
            val res = aiService.evaluateHandwrittenSheets(
                pages = pages,
                config = config,
                questionOverride = questionOverride,
                maxMarksOverride = maxMarksOverride,
                wordLimitOverride = wordLimitOverride,
                onStatusProgress = { progress ->
                    _directStatus.value = DirectEvalUiStatus.Loading(progress)
                    taskManager?.updateTask(taskId, progress)
                }
            )
            val latency = System.currentTimeMillis() - startMs

            if (res.isSuccess) {
                val results = res.getOrThrow()
                val paperType = config.effectivePaperTypeForFirestore
                val records = results.mapIndexed { idx, evalResult ->
                    val evalId = if (idx == 0) groupId else "${groupId}_q${idx + 1}"
                    val record = MainsScoringMath.resultToRecord(
                        evalId = evalId,
                        userId = uid.orEmpty(),
                        paperType = paperType,
                        questionText = evalResult.detectedQuestion.ifBlank { questionOverride },
                        topicTag = topicTag,
                        maxMarks = evalResult.detectedMaxMarks.takeIf { it > 0.0 } ?: (maxMarksOverride ?: config.defaultMarks),
                        wordLimit = wordLimitOverride ?: config.defaultWordLimit,
                        answerText = evalResult.extractedAnswerText,
                        inputMode = "IMAGE_VISION",
                        ocrConfidenceNote = "${pages.size} handwritten page(s) evaluated directly",
                        parentEvalId = parentEvalId,
                        pyqId = pyqId,
                        result = evalResult,
                        examType = config.examType.code,
                        paperCategory = config.paperCategory.code,
                        optionalSubject = config.optionalSubject,
                        evalScope = config.scope.code,
                        localPagePaths = persistedPaths,
                        questionGroupId = groupId,
                        questionNumber = idx + 1
                    )
                    if (!uid.isNullOrBlank()) {
                        firestoreRepo.createOrReplaceEvaluation(record)
                    }
                    record
                }

                if (!uid.isNullOrBlank()) {
                    val totalPrompt = results.sumOf { it.promptTokens }
                    val totalOut = results.sumOf { it.outputTokens }
                    firestoreRepo.logAiUsage(
                        featureType = "VISION_EVAL",
                        modelUsed = results.firstOrNull()?.modelUsed.orEmpty(),
                        promptTokens = totalPrompt,
                        outputTokens = totalOut,
                        success = true,
                        latencyMs = latency
                    )
                }

                if (records.isEmpty()) {
                    val msg = "AI મૂલ્યાંકનનું પરિણામ ખાલી આવ્યું."
                    _directStatus.value = DirectEvalUiStatus.Error(msg)
                    _messages.value = null to msg
                    taskManager?.finishTask(taskId, "AI મૂલ્યાંકન", msg, isError = true)
                    return
                }

                val updatedLocal = (records + _localEvaluations.value).distinctBy { it.id }
                _localEvaluations.value = updatedLocal
                MainsLocalEvaluationStore.saveAll(app, updatedLocal)

                val first = records.first()
                _activeGroupResults.value = records
                _activeResult.value = first
                _directStatus.value = DirectEvalUiStatus.Success(first)

                // Guarantee a Topper-Grade Model Answer even when Vision output omitted it (e.g., FULL_PAPER / truncated JSON)
                if (first.modelAnswer.isBlank() && first.questionText.isNotBlank()) {
                    _directStatus.value = DirectEvalUiStatus.Success(first)
                    taskManager?.updateTask(taskId, "ટોપર મોડેલ જવાબ તૈયાર થઈ રહ્યો છે...")
                    val langOpt = ScriptLanguageOption.fromCode(first.resolvedLanguageCode())
                    val mRes = runCatching { aiService.generateEvaluationModelAnswer(first, langOpt) }.getOrNull()
                    val generated = mRes?.getOrNull()?.answerText?.trim().orEmpty()
                    if (generated.isNotBlank()) {
                        val enriched = first.copy(modelAnswer = generated)
                        val enrichedList = records.mapIndexed { idx, r -> if (idx == 0) enriched else r }
                        _activeGroupResults.value = enrichedList
                        _activeResult.value = enriched
                        _directStatus.value = DirectEvalUiStatus.Success(enriched)
                        replaceLocalRecord(enriched)
                        if (!uid.isNullOrBlank()) {
                            firestoreRepo.updateEvaluationModelAnswer(uid, enriched.id, generated)
                        }
                    }
                }

                val mins = (elapsedSeconds / 60).coerceAtLeast(1)
                repository.logStudyActivity(DateTimeUtils.todayIso(), null, "MAINS", mins)
                val summaryMsg = if (records.size == 1) {
                    "મૂલ્યાંકન પૂર્ણ: ${MainsScoringMath.formatMark(first.scaledMarks)}/${MainsScoringMath.formatMark(first.maxMarks)}"
                } else {
                    "${records.size} પ્રશ્નોનું મૂલ્યાંકન પૂર્ણ!"
                }
                _messages.value = summaryMsg to null
                taskManager?.finishTask(taskId, "AI મૂલ્યાંકન પૂર્ણ", summaryMsg)
            } else {
                val errMsg = res.exceptionOrNull()?.localizedMessage ?: "AI મૂલ્યાંકન નિષ્ફળ ગયું."
                if (!uid.isNullOrBlank()) {
                    firestoreRepo.logAiUsage("VISION_EVAL", "gemini-4-hydrogen", 0, 0, false, errMsg, latency)
                }
                _directStatus.value = DirectEvalUiStatus.Error(errMsg)
                _messages.value = null to errMsg
                taskManager?.finishTask(taskId, "AI મૂલ્યાંકન નિષ્ફળ", errMsg, isError = true)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(DIRECT_EVAL_TAG, "Vision evaluation timed out", e)
            val msg = "મૂલ્યાંકનનો સમય પૂરો થયો. કૃપા કરીને ઓછા પેજ સાથે ફરી પ્રયાસ કરો."
            _directStatus.value = DirectEvalUiStatus.Error(msg)
            _messages.value = null to msg
            taskManager?.finishTask(taskId, "AI મૂલ્યાંકન નિષ્ફળ", msg, isError = true)
        } catch (e: CancellationException) {
            taskManager?.finishTask(taskId)
            throw e
        } catch (e: Exception) {
            Log.e(DIRECT_EVAL_TAG, "Vision evaluation failed", e)
            val msg = e.localizedMessage ?: "AI મૂલ્યાંકન દરમિયાન ભૂલ આવી."
            _directStatus.value = DirectEvalUiStatus.Error(msg)
            _messages.value = null to msg
            taskManager?.finishTask(taskId, "AI મૂલ્યાંકન નિષ્ફળ", msg, isError = true)
        }
    }

    /**
     * Generates an on-demand model answer for the selected evaluated question.
     */
    fun generateModelAnswerForRecord(record: MainsEvaluationRecord) {
        if (_flags.value.isGeneratingModelAnswer) return
        val taskId = "mains_model_ans_${record.id}"
        appScope.launch {
            _flags.value = _flags.value.copy(isGeneratingModelAnswer = true)
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.MAINS_MODEL_ANSWER,
                title = "AI મોડેલ જવાબ",
                detail = "મોડેલ જવાબ તૈયાર થઈ રહ્યો છે...",
                routeKey = "mains_ai_evaluator"
            )
            val uid = currentFirebaseUserOrNull()?.uid
            if (!uid.isNullOrBlank()) {
                val quota = firestoreRepo.checkAndConsumeDailyAiQuota(incrementEvalCounter = false)
                if (quota.isFailure) {
                    val err = quota.exceptionOrNull()?.localizedMessage ?: "દૈનિક AI મર્યાદા પૂરી થઈ."
                    _flags.value = _flags.value.copy(isGeneratingModelAnswer = false)
                    _messages.value = null to err
                    taskManager?.finishTask(taskId, "મોડેલ જવાબ નિષ્ફળ", err, isError = true)
                    return@launch
                }
            }
            val start = System.currentTimeMillis()
            val langOpt = ScriptLanguageOption.fromCode(record.resolvedLanguageCode())
            try {
                val res = aiService.generateEvaluationModelAnswer(record, langOpt)
                val latency = System.currentTimeMillis() - start
                if (res.isSuccess) {
                    val out = res.getOrThrow()
                    val updated = record.copy(modelAnswer = out.answerText)
                    replaceLocalRecord(updated)
                    if (!uid.isNullOrBlank()) {
                        firestoreRepo.updateEvaluationModelAnswer(uid, record.id, out.answerText)
                        firestoreRepo.logAiUsage("MODEL_ANSWER", out.modelUsed, out.promptTokens, out.outputTokens, true, latencyMs = latency)
                    }
                    val okMsg = "મોડેલ જવાબ તૈયાર થઈ ગયો!"
                    _messages.value = okMsg to null
                    taskManager?.finishTask(taskId, "મોડેલ જવાબ તૈયાર", okMsg)
                } else {
                    val err = res.exceptionOrNull()?.localizedMessage ?: "મોડેલ જવાબ બન્યો નહીં."
                    _messages.value = null to err
                    taskManager?.finishTask(taskId, "મોડેલ જવાબ નિષ્ફળ", err, isError = true)
                }
            } catch (e: CancellationException) {
                taskManager?.finishTask(taskId)
                throw e
            } catch (e: Exception) {
                Log.e(DIRECT_EVAL_TAG, "Model answer failed", e)
                val err = e.localizedMessage ?: "મોડેલ જવાબમાં ભૂલ આવી."
                _messages.value = null to err
                taskManager?.finishTask(taskId, "મોડેલ જવાબ નિષ્ફળ", err, isError = true)
            } finally {
                _flags.value = _flags.value.copy(isGeneratingModelAnswer = false)
            }
        }
    }

    /**
     * Studies a topper's answer copy (photos) and persists the extracted
     * benchmark — every later evaluation/model answer upgrades against it.
     */
    fun analyzeTopperCopy(uris: List<Uri>, paperType: MainsPaperType) {
        if (_topperStudy.value.isStudying || uris.isEmpty()) return
        val keep = _topperStudy.value.insights
        _topperStudy.value = TopperStudyState(
            insights = keep,
            isStudying = true,
            progress = "ટોપર કોપીના ફોટા લોડ થઈરહ્યા છે…"
        )
        launchSafe {
            try {
                val loaded = MainsVisionOcrService.loadBitmapsFromImageUris(app, uris).getOrNull()
                val bitmaps = loaded?.bitmaps.orEmpty()
                if (bitmaps.isEmpty()) {
                    _topperStudy.value = TopperStudyState(
                        insights = keep,
                        error = "ફોટા લોડ ના થયા — ફરી પ્રયાસ કરો."
                    )
                    return@launchSafe
                }
                val result = aiService.analyzeTopperCopy(bitmaps, paperType.code) { p ->
                    _topperStudy.value = _topperStudy.value.copy(progress = p)
                }
                result.fold(
                    onSuccess = { ins ->
                        MainsTopperInsightStore.save(app, ins)
                        _topperStudy.value = TopperStudyState(insights = ins)
                    },
                    onFailure = { e ->
                        _topperStudy.value = TopperStudyState(
                            insights = keep,
                            error = e.message ?: "અધ્યયન નિષ્ફળ — ફરી પ્રયાસ કરો."
                        )
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _topperStudy.value = TopperStudyState(
                    insights = keep,
                    error = e.message ?: "અધ્યયન નિષ્ફળ — ફરી પ્રયાસ કરો."
                )
            }
        }
    }

    /**
     * Saves "Was the evaluation fair?" vote & star rating locally and in Firestore.
     */
    fun saveFairnessFeedback(evalId: String, vote: String, stars: Int) {
        val current = uiState.value.evaluations.find { it.id == evalId }
            ?: _activeResult.value?.takeIf { it.id == evalId }
            ?: return
        val updated = current.copy(fairnessVote = vote, fairnessStars = stars.coerceIn(0, 5))
        launchSafe {
            replaceLocalRecord(updated)
            val uid = currentFirebaseUserOrNull()?.uid
            if (!uid.isNullOrBlank()) {
                firestoreRepo.updateEvaluationFairness(uid, evalId, vote, stars)
            }
        }
    }

    /**
     * Exports "PDF of Evaluated Copy" or "Combined PDF of Evaluated Copy + Model Answer".
     */
    fun exportEvaluationPdf(
        records: List<MainsEvaluationRecord>,
        includeModelAnswer: Boolean,
        targetUri: Uri
    ) {
        if (records.isEmpty()) return
        val taskId = "mains_pdf_${records.first().id}"
        appScope.launch {
            _flags.value = _flags.value.copy(isExportingPdf = true)
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.PDF_EXPORT,
                title = "મૂલ્યાંકન PDF સેવ",
                detail = "Evaluated Copy PDF બની રહી છે...",
                routeKey = "mains_ai_evaluator"
            )
            val res = MainsEvaluationPdfExporter.exportEvaluationReportPdf(
                context = app,
                records = records,
                includeModelAnswer = includeModelAnswer,
                targetUri = targetUri
            )
            _flags.value = _flags.value.copy(isExportingPdf = false)
            res.onSuccess {
                val okMsg = if (includeModelAnswer) {
                    "Evaluated Copy + Model Answer PDF સાચવાઈ ગઈ!"
                } else {
                    "Evaluated Copy PDF સાચવાઈ ગઈ!"
                }
                _messages.value = okMsg to null
                taskManager?.finishTask(taskId, "PDF સેવ થઈ", okMsg)
            }.onFailure { err ->
                val errMsg = err.localizedMessage ?: "PDF સેવ થઈ શકી નહીં."
                _messages.value = null to errMsg
                taskManager?.finishTask(taskId, "PDF ભૂલ", errMsg, isError = true)
            }
        }
    }

    private suspend fun replaceLocalRecord(updated: MainsEvaluationRecord) {
        val list = listOf(updated) + _localEvaluations.value.filterNot { it.id == updated.id }
        _localEvaluations.value = list
        MainsLocalEvaluationStore.saveAll(app, list)
        if (_activeResult.value?.id == updated.id) {
            _activeResult.value = updated
            _directStatus.value = DirectEvalUiStatus.Success(updated)
        }
        val grp = _activeGroupResults.value
        if (grp.any { it.id == updated.id }) {
            _activeGroupResults.value = grp.map { if (it.id == updated.id) updated else it }
        }
    }

    fun saveDraftLocally(
        paperType: MainsPaperType,
        questionText: String,
        answerText: String,
        elapsedSeconds: Int,
        evaluationSummary: String = ""
    ) {
        if (questionText.isBlank() && answerText.isBlank()) return
        launchSafe {
            val words = MainsScoringMath.countWords(answerText)
            repository.upsertMainsAnswer(
                MainsAnswerEntity(
                    paperType = paperType.code,
                    questionPrompt = questionText.trim(),
                    answerBody = answerText.trim(),
                    wordCount = words,
                    timeSpentMinutes = (elapsedSeconds / 60).coerceAtLeast(1),
                    selfScoreNote = evaluationSummary,
                    writingDateIso = DateTimeUtils.todayIso(),
                    isDraft = evaluationSummary.isBlank()
                )
            )
            _messages.value = "તમારો જવાબ ઓફલાઇન સાચવાઈ ગયો છે!" to null
        }
    }

    /**
     * Evaluates a typed Mains answer directly via Firebase AI Logic (Gemini).
     * Works for all users (no mandatory login wall) and syncs to Firestore when signed in.
     */
    fun evaluateAnswerDirect(
        paperType: MainsPaperType,
        questionText: String,
        topicTag: String,
        maxMarks: Double,
        wordLimit: Int,
        answerText: String,
        inputMode: String,
        ocrConfidenceNote: String = "",
        languageOverride: AnswerLanguage? = null,
        parentEvalId: String = "",
        pyqId: String = "",
        elapsedSeconds: Int = 0,
        languageOption: ScriptLanguageOption? = null,
        examLabel: String = "UPSC"
    ) {
        if (questionText.isBlank()) {
            val msg = "કૃપા કરીને પહેલા UPSC/GPSC Mains પ્રશ્ન દાખલ કરો."
            _directStatus.value = DirectEvalUiStatus.Error(msg)
            _messages.value = null to msg
            return
        }
        val cleanedAnswer = answerText.trim()
        if (MainsScoringMath.countWords(cleanedAnswer) < 5) {
            val msg = "મૂલ્યાંકન માટે ઓછામાં ઓછા ૫ શબ્દોનો જવાબ લખો."
            _directStatus.value = DirectEvalUiStatus.Error(msg)
            _messages.value = null to msg
            return
        }

        val taskId = "mains_typed_eval_${UUID.randomUUID()}"
        appScope.launch {
            val uid = currentFirebaseUserOrNull()?.uid
            val evalId = UUID.randomUUID().toString()
            val detectedLang = languageOverride ?: MainsScoringMath.detectAnswerLanguage(cleanedAnswer)
            val resolvedOpt = languageOption ?: ScriptLanguageOption.fromAnswerLanguage(detectedLang)
            val safeMax = maxMarks.coerceIn(1.0, 250.0)
            val safeWordLimit = wordLimit.coerceIn(50, 2500)

            val initMsg = "Gemini AI રચના, વિષયવસ્તુ અને કીવર્ડ્સનું મૂલ્યાંકન કરી રહ્યું છે..."
            _directStatus.value = DirectEvalUiStatus.Loading(initMsg)
            _messages.value = null to null
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.MAINS_EVALUATION,
                title = "AI Mains મૂલ્યાંકન",
                detail = initMsg,
                routeKey = "mains_ai_evaluator"
            )

            if (!uid.isNullOrBlank()) {
                val quotaCheck = firestoreRepo.checkAndConsumeDailyAiQuota(incrementEvalCounter = true)
                if (quotaCheck.isFailure) {
                    val msg = quotaCheck.exceptionOrNull()?.localizedMessage ?: "દૈનિક AI મર્યાદા પૂરી થઈ."
                    _directStatus.value = DirectEvalUiStatus.Error(msg)
                    _messages.value = null to msg
                    taskManager?.finishTask(taskId, "AI મૂલ્યાંકન નિષ્ફળ", msg, isError = true)
                    return@launch
                }
                val initialRecord = MainsEvaluationRecord(
                    id = evalId,
                    userId = uid,
                    paperType = paperType.code,
                    examType = examLabel,
                    questionText = questionText.trim(),
                    topicTag = topicTag.trim(),
                    maxMarks = safeMax,
                    wordLimit = safeWordLimit,
                    wordCount = MainsScoringMath.countWords(cleanedAnswer),
                    language = resolvedOpt.firestoreFallback.code,
                    answerLanguageCode = resolvedOpt.code,
                    answerText = cleanedAnswer,
                    inputMode = inputMode,
                    ocrConfidenceNote = ocrConfidenceNote,
                    workStatus = EvaluationWorkStatus.EVALUATING.code,
                    parentEvalId = parentEvalId,
                    pyqId = pyqId,
                    questionGroupId = evalId
                )
                firestoreRepo.createOrReplaceEvaluation(initialRecord)
            }

            val startMs = System.currentTimeMillis()
            try {
                val res = aiService.evaluateAnswer(
                    paperType = paperType,
                    questionText = questionText.trim(),
                    answerText = cleanedAnswer,
                    maxMarks = safeMax,
                    wordLimit = safeWordLimit,
                    targetLanguage = resolvedOpt.firestoreFallback,
                    onStatusProgress = { progressMsg ->
                        _directStatus.value = DirectEvalUiStatus.Loading(progressMsg)
                        taskManager?.updateTask(taskId, progressMsg)
                    },
                    languageOption = resolvedOpt,
                    examLabel = examLabel
                )
                val latency = System.currentTimeMillis() - startMs

                if (res.isSuccess) {
                    val evalResult = res.getOrThrow()
                    val record = MainsScoringMath.resultToRecord(
                        evalId = evalId,
                        userId = uid.orEmpty(),
                        paperType = paperType,
                        questionText = questionText,
                        topicTag = topicTag,
                        maxMarks = safeMax,
                        wordLimit = safeWordLimit,
                        answerText = cleanedAnswer,
                        inputMode = inputMode,
                        ocrConfidenceNote = ocrConfidenceNote,
                        parentEvalId = parentEvalId,
                        pyqId = pyqId,
                        result = evalResult,
                        examType = examLabel,
                        questionGroupId = evalId
                    )

                    val updatedLocal = listOf(record) + _localEvaluations.value.filterNot { it.id == evalId }
                    _localEvaluations.value = updatedLocal
                    MainsLocalEvaluationStore.saveAll(app, updatedLocal)
                    _activeGroupResults.value = listOf(record)
                    _activeResult.value = record
                    _directStatus.value = DirectEvalUiStatus.Success(record)

                    if (!uid.isNullOrBlank()) {
                        firestoreRepo.updateEvaluationCompleted(uid, evalId, evalResult)
                        firestoreRepo.logAiUsage(
                            featureType = "EVALUATE",
                            modelUsed = evalResult.modelUsed,
                            promptTokens = evalResult.promptTokens,
                            outputTokens = evalResult.outputTokens,
                            success = true,
                            latencyMs = latency
                        )
                    }

                    val mins = (elapsedSeconds / 60).coerceAtLeast(1)
                    repository.logStudyActivity(DateTimeUtils.todayIso(), null, "MAINS", mins)
                    val okMsg = "AI મૂલ્યાંકન પૂર્ણ: ${MainsScoringMath.formatMark(record.scaledMarks)}/${MainsScoringMath.formatMark(record.maxMarks)} ગુણ"
                    _messages.value = okMsg to null
                    taskManager?.finishTask(taskId, "AI મૂલ્યાંકન પૂર્ણ", okMsg)
                } else {
                    val errMsg = res.exceptionOrNull()?.localizedMessage ?: "AI મૂલ્યાંકન નિષ્ફળ ગયું."
                    if (!uid.isNullOrBlank()) {
                        firestoreRepo.updateEvaluationStatus(uid, evalId, EvaluationWorkStatus.FAILED, errMsg)
                        firestoreRepo.logAiUsage("EVALUATE", "gemini-4-hydrogen", 0, 0, false, errMsg, latency)
                    }
                    _directStatus.value = DirectEvalUiStatus.Error(errMsg)
                    _messages.value = null to errMsg
                    taskManager?.finishTask(taskId, "AI મૂલ્યાંકન નિષ્ફળ", errMsg, isError = true)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(DIRECT_EVAL_TAG, "Mains evaluation timed out", e)
                val msg = "મૂલ્યાંકનનો સમય પૂરો થયો. કૃપા કરીને ફરી પ્રયાસ કરો."
                if (!uid.isNullOrBlank()) {
                    firestoreRepo.updateEvaluationStatus(uid, evalId, EvaluationWorkStatus.FAILED, msg)
                }
                _directStatus.value = DirectEvalUiStatus.Error(msg)
                _messages.value = null to msg
                taskManager?.finishTask(taskId, "AI મૂલ્યાંકન નિષ્ફળ", msg, isError = true)
            } catch (e: CancellationException) {
                taskManager?.finishTask(taskId)
                throw e
            } catch (e: Exception) {
                Log.e(DIRECT_EVAL_TAG, "Mains evaluation failed", e)
                val msg = e.localizedMessage ?: "AI મૂલ્યાંકન દરમિયાન ભૂલ આવી."
                if (!uid.isNullOrBlank()) {
                    firestoreRepo.updateEvaluationStatus(uid, evalId, EvaluationWorkStatus.FAILED, msg)
                }
                _directStatus.value = DirectEvalUiStatus.Error(msg)
                _messages.value = null to msg
                taskManager?.finishTask(taskId, "AI મૂલ્યાંકન નિષ્ફળ", msg, isError = true)
            }
        }
    }

    fun deleteEvaluation(evalId: String) {
        val target = uiState.value.evaluations.find { it.id == evalId }
        val updatedLocal = _localEvaluations.value.filterNot { it.id == evalId }
        _localEvaluations.value = updatedLocal
        launchSafe {
            MainsLocalEvaluationStore.saveAll(app, updatedLocal)
            target?.let {
                val paths = MainsScoringMath.decodeStringList(it.localPagePathsJson)
                val stillReferenced = updatedLocal.any { other -> other.localPagePathsJson == it.localPagePathsJson }
                if (!stillReferenced && paths.isNotEmpty()) {
                    MainsVisionOcrService.deletePersistedPages(paths)
                }
            }
        }
        if (_activeResult.value?.id == evalId) {
            _activeResult.value = null
            _activeGroupResults.value = _activeGroupResults.value.filterNot { it.id == evalId }
            _directStatus.value = DirectEvalUiStatus.Idle
        }
        val uid = currentFirebaseUserOrNull()?.uid
        if (!uid.isNullOrBlank()) {
            launchSafe { firestoreRepo.deleteMainsEvaluation(evalId) }
        }
    }
}
