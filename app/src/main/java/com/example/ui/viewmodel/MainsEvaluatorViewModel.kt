package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.MainsAnswerEntity
import com.example.data.firebase.currentFirebaseUserOrNull
import com.example.data.mains.AnswerLanguage
import com.example.data.mains.EvaluationWorkStatus
import com.example.data.mains.MainsAiService
import com.example.data.mains.MainsEvaluationRecord
import com.example.data.mains.MainsFirestoreRepository
import com.example.data.mains.MainsPaperType
import com.example.data.mains.MainsScoringMath
import com.example.data.mains.MainsVisionOcrService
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
    val ocrPages: List<Bitmap> = emptyList(),
    val isOcrRunning: Boolean = false,
    val ocrExtractedText: String = "",
    val ocrUnclearCount: Int = 0,
    val ocrConfidenceNote: String = "",
    val ocrError: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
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
    private val _ocrPages = MutableStateFlow<List<Bitmap>>(emptyList())
    private val _ocrState = MutableStateFlow(OcrBoxState())
    private val _messages = MutableStateFlow<Pair<String?, String?>>(null to null)

    private data class OcrBoxState(
        val isRunning: Boolean = false,
        val extractedText: String = "",
        val unclearCount: Int = 0,
        val confidenceNote: String = "",
        val error: String? = null
    )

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
        val merged = (cloudEvals + localEvals).distinctBy { it.id }
        Triple(!uid.isNullOrBlank(), profile, merged)
    }

    private val evalBundle = combine(
        _directStatus,
        _activeResult,
        _messages
    ) { status, active, msgs ->
        Triple(status, active, msgs)
    }

    val uiState: StateFlow<MainsEvaluatorUiState> = combine(
        cloudBundle,
        evalBundle,
        _ocrPages,
        _ocrState
    ) { cloud, eval, pages, ocr ->
        MainsEvaluatorUiState(
            isSignedIn = cloud.first,
            profile = cloud.second,
            evaluations = cloud.third,
            directStatus = eval.first,
            activeResult = eval.second,
            ocrPages = pages,
            isOcrRunning = ocr.isRunning,
            ocrExtractedText = ocr.extractedText,
            ocrUnclearCount = ocr.unclearCount,
            ocrConfidenceNote = ocr.confidenceNote,
            ocrError = ocr.error,
            statusMessage = eval.third.first,
            errorMessage = eval.third.second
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
            viewModelScope.launch { firestoreRepo.ensureUserProfile() }
        }
    }

    fun clearMessages() {
        _messages.value = null to null
        _ocrState.value = _ocrState.value.copy(error = null)
    }

    fun clearActiveResult() {
        _activeResult.value = null
        _directStatus.value = DirectEvalUiStatus.Idle
    }

    fun selectResult(evalId: String) {
        val found = uiState.value.evaluations.find { it.id == evalId }
        if (found != null) {
            _activeResult.value = found
            _directStatus.value = DirectEvalUiStatus.Success(found)
        }
    }

    fun addOcrImageUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val res = MainsVisionOcrService.loadBitmapsFromImageUris(app, uris)
            res.onSuccess { loaded ->
                _ocrPages.value = (_ocrPages.value + loaded.bitmaps).take(10)
                if (loaded.truncatedCount > 0) {
                    _messages.value = "મહત્તમ ૧૦ પૃષ્ઠો પસંદ કરી શકાય છે." to null
                }
            }.onFailure { err ->
                _ocrState.value = _ocrState.value.copy(error = err.localizedMessage ?: "છબીઓ લોડ થઈ શકી નથી.")
            }
        }
    }

    fun addOcrPdfUri(uri: Uri) {
        viewModelScope.launch {
            val res = MainsVisionOcrService.renderBitmapsFromPdfUri(app, uri)
            res.onSuccess { loaded ->
                _ocrPages.value = (_ocrPages.value + loaded.bitmaps).take(10)
                _messages.value = "PDF માંથી ${loaded.bitmaps.size} પૃષ્ઠો લોડ થયા." to null
            }.onFailure { err ->
                _ocrState.value = _ocrState.value.copy(error = err.localizedMessage ?: "PDF લોડ થઈ શકી નથી.")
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
        viewModelScope.launch {
            _ocrState.value = _ocrState.value.copy(isRunning = true, error = null)
            val uid = currentFirebaseUserOrNull()?.uid
            if (!uid.isNullOrBlank()) {
                val quota = firestoreRepo.checkAndConsumeDailyAiQuota(incrementEvalCounter = false)
                if (quota.isFailure) {
                    _ocrState.value = _ocrState.value.copy(
                        isRunning = false,
                        error = quota.exceptionOrNull()?.localizedMessage ?: "દૈનિક મર્યાદા પૂરી થઈ."
                    )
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
                } else {
                    val msg = res.exceptionOrNull()?.localizedMessage ?: "OCR નિષ્ફળ ગયું."
                    if (!uid.isNullOrBlank()) {
                        firestoreRepo.logAiUsage("OCR", "gemini-4-hydrogen", 0, 0, false, msg, latency)
                    }
                    _ocrState.value = _ocrState.value.copy(isRunning = false, error = msg)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(DIRECT_EVAL_TAG, "OCR timed out", e)
                _ocrState.value = _ocrState.value.copy(isRunning = false, error = "OCR પ્રક્રિયાનો સમય પૂરો થયો.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(DIRECT_EVAL_TAG, "OCR error", e)
                _ocrState.value = _ocrState.value.copy(isRunning = false, error = e.localizedMessage ?: "OCR ભૂલ")
            }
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
        viewModelScope.launch {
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
     * Evaluates the user's Mains answer directly via Firebase AI Logic (Gemini) for Structure, Content & Keywords.
     * Works for all users (no mandatory login wall) and syncs to Firestore automatically when signed in.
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
        elapsedSeconds: Int = 0
    ) {
        if (questionText.isBlank()) {
            val msg = "કૃપા કરીને પહેલા UPSC Mains પ્રશ્ન દાખલ કરો."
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

        viewModelScope.launch {
            val uid = currentFirebaseUserOrNull()?.uid
            val evalId = UUID.randomUUID().toString()
            val targetLang = languageOverride ?: MainsScoringMath.detectAnswerLanguage(cleanedAnswer)
            val safeMax = maxMarks.coerceIn(1.0, 250.0)
            val safeWordLimit = wordLimit.coerceIn(50, 2500)

            _directStatus.value = DirectEvalUiStatus.Loading("Gemini AI રચના, વિષયવસ્તુ અને કીવર્ડ્સનું મૂલ્યાંકન કરી રહ્યું છે...")
            _messages.value = null to null

            if (!uid.isNullOrBlank()) {
                val quotaCheck = firestoreRepo.checkAndConsumeDailyAiQuota(incrementEvalCounter = true)
                if (quotaCheck.isFailure) {
                    val msg = quotaCheck.exceptionOrNull()?.localizedMessage ?: "દૈનિક AI મર્યાદા પૂરી થઈ."
                    _directStatus.value = DirectEvalUiStatus.Error(msg)
                    _messages.value = null to msg
                    return@launch
                }
                val initialRecord = MainsEvaluationRecord(
                    id = evalId,
                    userId = uid,
                    paperType = paperType.code,
                    questionText = questionText.trim(),
                    topicTag = topicTag.trim(),
                    maxMarks = safeMax,
                    wordLimit = safeWordLimit,
                    language = targetLang.code,
                    answerText = cleanedAnswer,
                    inputMode = inputMode,
                    ocrConfidenceNote = ocrConfidenceNote,
                    workStatus = EvaluationWorkStatus.EVALUATING.code,
                    parentEvalId = parentEvalId,
                    pyqId = pyqId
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
                    targetLanguage = targetLang,
                    onStatusProgress = { progressMsg ->
                        _directStatus.value = DirectEvalUiStatus.Loading(progressMsg)
                    }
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
                        result = evalResult
                    )

                    _localEvaluations.value = listOf(record) + _localEvaluations.value.filterNot { it.id == evalId }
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

                    // Log study effort locally as well
                    val mins = (elapsedSeconds / 60).coerceAtLeast(1)
                    repository.logStudyActivity(DateTimeUtils.todayIso(), null, "MAINS", mins)
                    _messages.value = "AI મૂલ્યાંકન પૂર્ણ: ${record.scaledMarks}/${record.maxMarks.toInt()} ગુણ" to null
                } else {
                    val errMsg = res.exceptionOrNull()?.localizedMessage ?: "AI મૂલ્યાંકન નિષ્ફળ ગયું."
                    if (!uid.isNullOrBlank()) {
                        firestoreRepo.updateEvaluationStatus(uid, evalId, EvaluationWorkStatus.FAILED, errMsg)
                        firestoreRepo.logAiUsage("EVALUATE", "gemini-4-hydrogen", 0, 0, false, errMsg, latency)
                    }
                    _directStatus.value = DirectEvalUiStatus.Error(errMsg)
                    _messages.value = null to errMsg
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(DIRECT_EVAL_TAG, "Mains evaluation timed out", e)
                val msg = "મૂલ્યાંકનનો સમય પૂરો થયો. કૃપા કરીને ફરી પ્રયાસ કરો."
                if (!uid.isNullOrBlank()) {
                    firestoreRepo.updateEvaluationStatus(uid, evalId, EvaluationWorkStatus.FAILED, msg)
                }
                _directStatus.value = DirectEvalUiStatus.Error(msg)
                _messages.value = null to msg
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(DIRECT_EVAL_TAG, "Mains evaluation failed", e)
                val msg = e.localizedMessage ?: "AI મૂલ્યાંકન દરમિયાન ભૂલ આવી."
                if (!uid.isNullOrBlank()) {
                    firestoreRepo.updateEvaluationStatus(uid, evalId, EvaluationWorkStatus.FAILED, msg)
                }
                _directStatus.value = DirectEvalUiStatus.Error(msg)
                _messages.value = null to msg
            }
        }
    }

    fun deleteEvaluation(evalId: String) {
        _localEvaluations.value = _localEvaluations.value.filterNot { it.id == evalId }
        if (_activeResult.value?.id == evalId) {
            _activeResult.value = null
            _directStatus.value = DirectEvalUiStatus.Idle
        }
        val uid = currentFirebaseUserOrNull()?.uid
        if (!uid.isNullOrBlank()) {
            viewModelScope.launch { firestoreRepo.deleteMainsEvaluation(evalId) }
        }
    }
}
