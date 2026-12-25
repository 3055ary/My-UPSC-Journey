package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.UpscApplication
import com.example.data.background.AppBackgroundTaskType
import com.example.data.mains.AiUsageLogRecord
import com.example.data.mains.AnswerLanguage
import com.example.data.mains.EvaluationWorkStatus
import com.example.data.mains.MainsAiService
import com.example.data.mains.MainsEvaluationPdfExporter
import com.example.data.mains.MainsEvaluationRecord
import com.example.data.mains.MainsFirestoreRepository
import com.example.data.mains.MainsLocalEvaluationStore
import com.example.data.mains.MainsMockQuestionItem
import com.example.data.mains.MainsMockSessionRecord
import com.example.data.mains.MainsPaperType
import com.example.data.mains.MainsPyqRecord
import com.example.data.mains.MainsPyqSeedBank
import com.example.data.mains.MainsScoringMath
import com.example.data.mains.MainsVisionOcrService
import com.example.data.mains.PyqModelAnswerRecord
import com.example.data.mains.ScriptLanguageOption
import com.example.data.mains.SmartNoteRecord
import com.example.data.mains.SmartNotesPdfExporter
import com.example.data.mains.UserQuotaProfile
import com.example.data.mains.hasLegacyOfficialFlag
import com.example.data.mains.hasVerifiedOfficialStatus
import com.example.worker.MainsEvaluationWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import kotlinx.coroutines.Dispatchers

data class MainsCloudUiState(
    val userId: String = "",
    val profile: UserQuotaProfile? = null,
    val isAdmin: Boolean = false,
    val evaluations: List<MainsEvaluationRecord> = emptyList(),
    val mockSessions: List<MainsMockSessionRecord> = emptyList(),
    val smartNotes: List<SmartNoteRecord> = emptyList(),
    val mainsPyqs: List<MainsPyqRecord> = emptyList(),
    val pyqModelAnswers: Map<String, PyqModelAnswerRecord> = emptyMap(),
    val usageLogs: List<AiUsageLogRecord> = emptyList(),
    val ocrPages: List<Bitmap> = emptyList(),
    val isOcrRunning: Boolean = false,
    val ocrExtractedText: String = "",
    val ocrUnclearCount: Int = 0,
    val ocrConfidenceNote: String = "",
    val ocrError: String? = null,
    val isGeneratingModelAnswerForId: String? = null,
    val isGeneratingSmartNote: Boolean = false,
    val lastSavedSmartNoteId: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class MainsCloudViewModel(
    private val app: Application,
    private val currentUserId: String,
    private val firestoreRepo: MainsFirestoreRepository,
    private val aiService: MainsAiService
) : ViewModel() {

    private val _ocrPages = MutableStateFlow<List<Bitmap>>(emptyList())
    private val _ocrState = MutableStateFlow(OcrTransientState())
    private val _busyFlags = MutableStateFlow(BusyTransientState())
    private val _isAdmin = MutableStateFlow(firestoreRepo.isSignedInAsAdmin())
    private val _localPagePathsMap = MutableStateFlow<Map<String, String>>(emptyMap())

    private val appScope get() = (app as? UpscApplication)?.applicationScope ?: viewModelScope
    private val taskManager get() = (app as? UpscApplication)?.backgroundTaskManager

    private data class OcrTransientState(
        val isRunning: Boolean = false,
        val extractedText: String = "",
        val unclearCount: Int = 0,
        val confidenceNote: String = "",
        val error: String? = null
    )

    private data class BusyTransientState(
        val generatingModelAnswerPyqId: String? = null,
        val generatingSmartNote: Boolean = false,
        val lastSavedSmartNoteId: String? = null,
        val statusMessage: String? = null,
        val errorMessage: String? = null
    )

    private val cloudStreamsFlow = combine(
        firestoreRepo.observeUserProfile(currentUserId),
        firestoreRepo.observeMainsEvaluations(currentUserId),
        firestoreRepo.observeMockSessions(currentUserId),
        firestoreRepo.observeSmartNotes(currentUserId),
        firestoreRepo.observeMainsPyqs(currentUserId)
    ) { profile, evals, mocks, notes, pyqs ->
        CloudBundleA(profile, evals, mocks, notes, pyqs)
    }

    private val auxStreamsFlow = combine(
        firestoreRepo.observePyqModelAnswers(currentUserId),
        firestoreRepo.observeAiUsageLogs(currentUserId),
        _isAdmin,
        _ocrPages,
        _ocrState
    ) { modelAnswers, logs, admin, pages, ocr ->
        CloudBundleB(modelAnswers, logs, admin, pages, ocr)
    }

    private data class CloudBundleA(
        val profile: UserQuotaProfile?,
        val evals: List<MainsEvaluationRecord>,
        val mocks: List<MainsMockSessionRecord>,
        val notes: List<SmartNoteRecord>,
        val pyqs: List<MainsPyqRecord>
    )

    private data class CloudBundleB(
        val modelAnswers: Map<String, PyqModelAnswerRecord>,
        val logs: List<AiUsageLogRecord>,
        val isAdmin: Boolean,
        val ocrPages: List<Bitmap>,
        val ocr: OcrTransientState
    )

    val uiState: StateFlow<MainsCloudUiState> = combine(
        cloudStreamsFlow,
        auxStreamsFlow,
        _busyFlags,
        _localPagePathsMap
    ) { a, b, busy, localPaths ->
        val hydratedEvals = a.evals.map { rec ->
            val savedPaths = localPaths[rec.id]
            if (savedPaths != null && savedPaths != "[]" && rec.localPagePathsJson == "[]") {
                rec.copy(localPagePathsJson = savedPaths)
            } else {
                rec
            }
        }
        MainsCloudUiState(
            userId = currentUserId,
            profile = a.profile,
            isAdmin = b.isAdmin,
            evaluations = hydratedEvals,
            mockSessions = a.mocks,
            smartNotes = a.notes,
            mainsPyqs = a.pyqs,
            pyqModelAnswers = b.modelAnswers,
            usageLogs = b.logs,
            ocrPages = b.ocrPages,
            isOcrRunning = b.ocr.isRunning,
            ocrExtractedText = b.ocr.extractedText,
            ocrUnclearCount = b.ocr.unclearCount,
            ocrConfidenceNote = b.ocr.confidenceNote,
            ocrError = b.ocr.error,
            isGeneratingModelAnswerForId = busy.generatingModelAnswerPyqId,
            isGeneratingSmartNote = busy.generatingSmartNote,
            lastSavedSmartNoteId = busy.lastSavedSmartNoteId,
            statusMessage = busy.statusMessage,
            errorMessage = busy.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainsCloudUiState(
            userId = currentUserId,
            // Show the bundled bank immediately while Firestore is loading or offline.
            mainsPyqs = MainsPyqSeedBank.curatedQuestions
        )
    )

    init {
        // Constructed on the first frame when a user is signed in; the local evaluation store
        // is a blocking JSON file read, so the whole block belongs on IO.
        launchSafe(Dispatchers.IO) {
            firestoreRepo.ensureUserProfile()
            _isAdmin.value = firestoreRepo.checkAdminRole(currentUserId)
            val locals = MainsLocalEvaluationStore.loadAll(app)
            _localPagePathsMap.value = locals.associate { it.id to it.localPagePathsJson }
        }
    }

    fun clearMessages() {
        _busyFlags.value = _busyFlags.value.copy(statusMessage = null, errorMessage = null)
        _ocrState.value = _ocrState.value.copy(error = null)
    }

    // --- OCR Pages & Vision Extraction ---
    fun addOcrImageUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        launchSafe {
            val res = MainsVisionOcrService.loadBitmapsFromImageUris(app, uris)
            res.onSuccess { loaded ->
                val merged = (_ocrPages.value + loaded.bitmaps).take(10)
                _ocrPages.value = merged
                if (loaded.truncatedCount > 0) {
                    _busyFlags.value = _busyFlags.value.copy(statusMessage = "મહત્તમ ૧૦ પૃષ્ઠો પસંદ કરી શકાય છે.")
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
                val merged = (_ocrPages.value + loaded.bitmaps).take(10)
                _ocrPages.value = merged
                _busyFlags.value = _busyFlags.value.copy(
                    statusMessage = "PDF માંથી ${loaded.bitmaps.size} પૃષ્ઠો લોડ થયા."
                )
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
        _ocrState.value = OcrTransientState()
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
        val taskId = "mains_cloud_ocr"
        appScope.launch {
            _ocrState.value = _ocrState.value.copy(isRunning = true, error = null)
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.MAINS_OCR,
                title = "હસ્તલિખિત OCR સ્કેન",
                detail = "${pages.size} પેજ સ્કેન થઈ રહ્યા છે...",
                routeKey = "mains_ai_evaluator"
            )
            val quota = firestoreRepo.checkAndConsumeDailyAiQuota(incrementEvalCounter = false)
            if (quota.isFailure) {
                val err = quota.exceptionOrNull()?.message ?: "દૈનિક મર્યાદા પૂરી થઈ."
                _ocrState.value = _ocrState.value.copy(
                    isRunning = false,
                    error = err
                )
                taskManager?.finishTask(taskId, "OCR નિષ્ફળ", err, isError = true)
                return@launch
            }
            val start = System.currentTimeMillis()
            try {
                val res = aiService.extractHandwrittenText(pages, languageHint)
                val latency = System.currentTimeMillis() - start
                if (res.isSuccess) {
                    val out = res.getOrThrow()
                    firestoreRepo.logAiUsage("OCR", out.modelUsed, out.promptTokens, out.outputTokens, true, latencyMs = latency)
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
                    firestoreRepo.logAiUsage("OCR", "gemini-4-hydrogen", 0, 0, false, msg, latency)
                    _ocrState.value = _ocrState.value.copy(isRunning = false, error = msg)
                    taskManager?.finishTask(taskId, "OCR નિષ્ફળ", msg, isError = true)
                }
            } catch (e: CancellationException) {
                taskManager?.finishTask(taskId)
                throw e
            } catch (e: Exception) {
                Log.e("MainsCloudVM", "OCR error", e)
                val msg = e.localizedMessage ?: "OCR ભૂલ"
                _ocrState.value = _ocrState.value.copy(isRunning = false, error = msg)
                taskManager?.finishTask(taskId, "OCR નિષ્ફળ", msg, isError = true)
            }
        }
    }

    // --- Mains Answer Evaluation (WorkManager Background Job) ---
    fun submitMainsEvaluation(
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
        onQueued: (String) -> Unit = {}
    ) {
        if (questionText.isBlank()) {
            _busyFlags.value = _busyFlags.value.copy(errorMessage = "કૃપા કરીને પ્રશ્ન દાખલ કરો.")
            return
        }
        launchSafe {
            val evalId = UUID.randomUUID().toString()
            val detectedLang = languageOverride ?: MainsScoringMath.detectAnswerLanguage(answerText)
            val initialRecord = MainsEvaluationRecord(
                id = evalId,
                userId = currentUserId,
                paperType = paperType.code,
                questionText = questionText.trim(),
                topicTag = topicTag.trim(),
                maxMarks = maxMarks.coerceIn(1.0, 250.0),
                wordLimit = wordLimit.coerceIn(50, 2500),
                language = detectedLang.code,
                answerText = answerText.trim(),
                inputMode = inputMode,
                ocrConfidenceNote = ocrConfidenceNote,
                scoreOutOf100 = 0.0,
                scaledMarks = 0.0,
                workStatus = EvaluationWorkStatus.QUEUED.code,
                parentEvalId = parentEvalId,
                pyqId = pyqId
            )
            val saveRes = firestoreRepo.createOrReplaceEvaluation(initialRecord)
            if (saveRes.isSuccess) {
                MainsEvaluationWorker.enqueue(app, currentUserId, evalId)
                _busyFlags.value = _busyFlags.value.copy(
                    statusMessage = "મૂલ્યાંકન બેકગ્રાઉન્ડમાં શરૂ થયું છે."
                )
                onQueued(evalId)
            } else {
                _busyFlags.value = _busyFlags.value.copy(
                    errorMessage = saveRes.exceptionOrNull()?.localizedMessage ?: "મૂલ્યાંકન શરૂ થઈ શક્યું નહીં."
                )
            }
        }
    }

    fun retryEvaluation(evalId: String) {
        launchSafe {
            firestoreRepo.updateEvaluationStatus(currentUserId, evalId, EvaluationWorkStatus.QUEUED, "")
            MainsEvaluationWorker.enqueue(app, currentUserId, evalId)
            _busyFlags.value = _busyFlags.value.copy(statusMessage = "મૂલ્યાંકન ફરીથી કતારમાં મૂકાયું.")
        }
    }

    fun deleteEvaluation(evalId: String) {
        launchSafe {
            firestoreRepo.deleteMainsEvaluation(evalId)
                .onSuccess { _busyFlags.value = _busyFlags.value.copy(statusMessage = "મૂલ્યાંકન ડિલીટ થયું.") }
                .onFailure { _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage) }
        }
    }

    fun generateModelAnswerForEvaluation(record: MainsEvaluationRecord) {
        val taskId = "cloud_eval_model_${record.id}"
        appScope.launch {
            _busyFlags.value = _busyFlags.value.copy(generatingModelAnswerPyqId = record.id, errorMessage = null)
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.MAINS_MODEL_ANSWER,
                title = "AI મોડેલ જવાબ",
                detail = "મોડેલ જવાબ તૈયાર થઈ રહ્યો છે...",
                routeKey = "mains_ai_history"
            )
            val quota = firestoreRepo.checkAndConsumeDailyAiQuota(incrementEvalCounter = false)
            if (quota.isFailure) {
                val err = quota.exceptionOrNull()?.message
                _busyFlags.value = _busyFlags.value.copy(
                    generatingModelAnswerPyqId = null,
                    errorMessage = err
                )
                taskManager?.finishTask(taskId, "મોડેલ જવાબ નિષ્ફળ", err, isError = true)
                return@launch
            }
            val start = System.currentTimeMillis()
            val langOpt = ScriptLanguageOption.fromCode(record.resolvedLanguageCode())
            try {
                val res = aiService.generateEvaluationModelAnswer(record, langOpt)
                val latency = System.currentTimeMillis() - start
                if (res.isSuccess) {
                    val out = res.getOrThrow()
                    firestoreRepo.updateEvaluationModelAnswer(currentUserId, record.id, out.answerText)
                    firestoreRepo.logAiUsage("MODEL_ANSWER", out.modelUsed, out.promptTokens, out.outputTokens, true, latencyMs = latency)
                    val okMsg = "AI મોડેલ જવાબ તૈયાર છે."
                    _busyFlags.value = _busyFlags.value.copy(
                        generatingModelAnswerPyqId = null,
                        statusMessage = okMsg
                    )
                    taskManager?.finishTask(taskId, "AI મોડેલ જવાબ", okMsg)
                } else {
                    val msg = res.exceptionOrNull()?.localizedMessage ?: "મોડેલ જવાબ બન્યો નહીં."
                    firestoreRepo.logAiUsage("MODEL_ANSWER", "gemini-4-hydrogen", 0, 0, false, msg, latency)
                    _busyFlags.value = _busyFlags.value.copy(generatingModelAnswerPyqId = null, errorMessage = msg)
                    taskManager?.finishTask(taskId, "મોડેલ જવાબ નિષ્ફળ", msg, isError = true)
                }
            } catch (e: CancellationException) {
                taskManager?.finishTask(taskId)
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "મોડેલ જવાબમાં ભૂલ આવી."
                _busyFlags.value = _busyFlags.value.copy(generatingModelAnswerPyqId = null, errorMessage = msg)
                taskManager?.finishTask(taskId, "મોડેલ જવાબ નિષ્ફળ", msg, isError = true)
            }
        }
    }

    fun saveEvaluationFairness(evalId: String, vote: String, stars: Int) {
        appScope.launch {
            firestoreRepo.updateEvaluationFairness(currentUserId, evalId, vote, stars)
        }
    }

    fun exportEvaluationPdf(records: List<MainsEvaluationRecord>, includeModelAnswer: Boolean, targetUri: Uri) {
        val taskId = "cloud_eval_pdf_${records.firstOrNull()?.id ?: "export"}"
        appScope.launch {
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.PDF_EXPORT,
                title = "મૂલ્યાંકન PDF સેવ",
                detail = "PDF બની રહી છે...",
                routeKey = "mains_ai_history"
            )
            MainsEvaluationPdfExporter.exportEvaluationReportPdf(app, records, includeModelAnswer, targetUri)
                .onSuccess {
                    val okMsg = if (includeModelAnswer) "Combined PDF સાચવાઈ ગઈ!" else "Evaluated Copy PDF સાચવાઈ ગઈ!"
                    _busyFlags.value = _busyFlags.value.copy(statusMessage = okMsg)
                    taskManager?.finishTask(taskId, "PDF સેવ થઈ", okMsg)
                }
                .onFailure {
                    val err = it.localizedMessage ?: "PDF સેવ થઈ શકી નહીં."
                    _busyFlags.value = _busyFlags.value.copy(errorMessage = err)
                    taskManager?.finishTask(taskId, "PDF ભૂલ", err, isError = true)
                }
        }
    }

    // --- Mains PYQs & AI Model Answer ---
    fun generatePyqModelAnswer(pyq: MainsPyqRecord, language: AnswerLanguage) {
        val taskId = "cloud_pyq_model_${pyq.id}"
        appScope.launch {
            _busyFlags.value = _busyFlags.value.copy(generatingModelAnswerPyqId = pyq.id, errorMessage = null)
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.MAINS_MODEL_ANSWER,
                title = "PYQ મોડેલ જવાબ",
                detail = "${pyq.topic.ifBlank { pyq.paperType }} માટે મોડેલ જવાબ...",
                routeKey = "mains_pyq"
            )
            val quota = firestoreRepo.checkAndConsumeDailyAiQuota(incrementEvalCounter = false)
            if (quota.isFailure) {
                val err = quota.exceptionOrNull()?.message
                _busyFlags.value = _busyFlags.value.copy(
                    generatingModelAnswerPyqId = null,
                    errorMessage = err
                )
                taskManager?.finishTask(taskId, "મોડેલ જવાબ નિષ્ફળ", err, isError = true)
                return@launch
            }
            val start = System.currentTimeMillis()
            try {
                val res = aiService.generatePyqModelAnswer(pyq, language)
                val latency = System.currentTimeMillis() - start
                if (res.isSuccess) {
                    val out = res.getOrThrow()
                    firestoreRepo.savePyqModelAnswer(pyq.id, language, out.answerText, out.modelUsed)
                    firestoreRepo.logAiUsage("MODEL_ANSWER", out.modelUsed, out.promptTokens, out.outputTokens, true, latencyMs = latency)
                    val okMsg = "AI મોડેલ જવાબ તૈયાર છે."
                    _busyFlags.value = _busyFlags.value.copy(
                        generatingModelAnswerPyqId = null,
                        statusMessage = okMsg
                    )
                    taskManager?.finishTask(taskId, "PYQ મોડેલ જવાબ", okMsg)
                } else {
                    val msg = res.exceptionOrNull()?.localizedMessage ?: "મોડેલ જવાબ બન્યો નહીં."
                    firestoreRepo.logAiUsage("MODEL_ANSWER", "gemini-4-hydrogen", 0, 0, false, msg, latency)
                    _busyFlags.value = _busyFlags.value.copy(generatingModelAnswerPyqId = null, errorMessage = msg)
                    taskManager?.finishTask(taskId, "મોડેલ જવાબ નિષ્ફળ", msg, isError = true)
                }
            } catch (e: CancellationException) {
                taskManager?.finishTask(taskId)
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "મોડેલ જવાબમાં ભૂલ આવી."
                _busyFlags.value = _busyFlags.value.copy(generatingModelAnswerPyqId = null, errorMessage = msg)
                taskManager?.finishTask(taskId, "મોડેલ જવાબ નિષ્ફળ", msg, isError = true)
            }
        }
    }

    fun saveAdminMainsPyq(pyq: MainsPyqRecord) {
        launchSafe {
            firestoreRepo.saveAdminMainsPyq(pyq)
                .onSuccess {
                    val message = when {
                        pyq.hasVerifiedOfficialStatus() -> "Admin-વેરિફાઇડ Mains પ્રશ્ન સાચવ્યો."
                        pyq.hasLegacyOfficialFlag() -> "Mains પ્રશ્ન સાચવ્યો • legacy ફ્લેગ; સ્રોત ચકાસણી જરૂરી"
                        else -> "Mains પ્રશ્ન સાચવ્યો • સ્રોત ચકાસણી બાકી"
                    }
                    _busyFlags.value = _busyFlags.value.copy(statusMessage = message)
                }
                .onFailure { _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage) }
        }
    }

    fun seedCuratedPyqsToCloud() {
        launchSafe {
            firestoreRepo.seedCuratedPyqsAsAdmin()
                .onSuccess { count ->
                    _busyFlags.value = _busyFlags.value.copy(statusMessage = "$count ક્યુરેટેડ Mains પ્રશ્નો અપલોડ થયા • સ્રોત ચકાસણી બાકી")
                }
                .onFailure { _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage) }
        }
    }

    fun deleteAdminMainsPyq(pyqId: String) {
        launchSafe {
            firestoreRepo.deleteAdminMainsPyq(pyqId)
                .onSuccess { _busyFlags.value = _busyFlags.value.copy(statusMessage = "PYQ ડિલીટ થયો.") }
                .onFailure { _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage) }
        }
    }

    // --- Mains Mock Tests ---
    fun createMockTestSession(
        title: String,
        paperType: String,
        mode: String,
        questions: List<MainsMockQuestionItem>,
        durationMinutes: Int,
        onCreated: (String) -> Unit
    ) {
        if (questions.isEmpty()) {
            _busyFlags.value = _busyFlags.value.copy(errorMessage = "મોક ટેસ્ટ માટે ઓછામાં ઓછો ૧ પ્રશ્ન પસંદ કરો.")
            return
        }
        launchSafe {
            val session = MainsMockSessionRecord(
                id = UUID.randomUUID().toString(),
                userId = currentUserId,
                title = title,
                paperType = paperType,
                mode = mode,
                totalQuestions = questions.size,
                durationMinutes = durationMinutes,
                remainingSeconds = durationMinutes * 60,
                status = "IN_PROGRESS",
                questionsJson = MainsScoringMath.json.encodeToString(questions),
                answersJson = "{}",
                evaluationIdsJson = "{}",
                totalMaxMarks = questions.sumOf { it.maxMarks }
            )
            firestoreRepo.saveMockSession(session)
                .onSuccess { id -> onCreated(id) }
                .onFailure { _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage) }
        }
    }

    fun autosaveMockSession(
        session: MainsMockSessionRecord,
        answersMap: Map<String, String>,
        remainingSeconds: Int
    ) {
        launchSafe {
            firestoreRepo.saveMockSession(
                session.copy(
                    answersJson = MainsScoringMath.json.encodeToString(answersMap),
                    remainingSeconds = remainingSeconds.coerceAtLeast(0)
                )
            )
        }
    }

    fun submitMockTestForBatchEvaluation(
        session: MainsMockSessionRecord,
        answersMap: Map<String, String>,
        languageOverride: AnswerLanguage? = null
    ) {
        launchSafe {
            val questions = runCatching {
                MainsScoringMath.json.decodeFromString<List<MainsMockQuestionItem>>(session.questionsJson)
            }.getOrDefault(emptyList())
            val evalIdsMap = mutableMapOf<String, String>()

            questions.forEach { q ->
                val ansText = answersMap[q.questionId].orEmpty().trim()
                val evalId = UUID.randomUUID().toString()
                evalIdsMap[q.questionId] = evalId
                val lang = languageOverride ?: MainsScoringMath.detectAnswerLanguage(ansText)
                val evalRecord = MainsEvaluationRecord(
                    id = evalId,
                    userId = currentUserId,
                    paperType = q.paperType,
                    questionText = q.questionText,
                    topicTag = q.topic,
                    maxMarks = q.maxMarks,
                    wordLimit = q.wordLimit,
                    language = lang.code,
                    answerText = ansText,
                    inputMode = "TYPED",
                    workStatus = EvaluationWorkStatus.QUEUED.code,
                    mockSessionId = session.id
                )
                firestoreRepo.createOrReplaceEvaluation(evalRecord)
            }

            firestoreRepo.saveMockSession(
                session.copy(
                    status = "SUBMITTED",
                    answersJson = MainsScoringMath.json.encodeToString(answersMap),
                    evaluationIdsJson = MainsScoringMath.json.encodeToString(evalIdsMap),
                    remainingSeconds = 0
                )
            ).onSuccess {
                evalIdsMap.values.forEach { evalId ->
                    MainsEvaluationWorker.enqueue(app, currentUserId, evalId)
                }
                _busyFlags.value = _busyFlags.value.copy(
                    statusMessage = "મોક ટેસ્ટ સબમિટ થયો. બધા ${evalIdsMap.size} જવાબોનું AI મૂલ્યાંકન શરૂ થયું છે."
                )
            }.onFailure {
                _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage)
            }
        }
    }

    fun deleteMockSession(mockId: String) {
        launchSafe {
            firestoreRepo.deleteMockSession(mockId)
                .onSuccess { _busyFlags.value = _busyFlags.value.copy(statusMessage = "મોક ટેસ્ટ ડિલીટ થયો.") }
                .onFailure { _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage) }
        }
    }

    // --- Smart Notes ---
    fun generateSmartNote(
        topic: String,
        language: AnswerLanguage,
        useSearchGrounding: Boolean
    ) {
        if (topic.isBlank()) {
            _busyFlags.value = _busyFlags.value.copy(errorMessage = "કૃપા કરીને ટોપિક લખો.")
            return
        }
        val taskId = "smart_note_${UUID.randomUUID()}"
        appScope.launch {
            _busyFlags.value = _busyFlags.value.copy(generatingSmartNote = true, errorMessage = null)
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.MAINS_SMART_NOTE,
                title = "AI સ્માર્ટ નોટ",
                detail = "'${topic.trim().take(40)}' નોટ બની રહી છે...",
                routeKey = "smart_notes"
            )
            val quota = firestoreRepo.checkAndConsumeDailyAiQuota(incrementEvalCounter = false)
            if (quota.isFailure) {
                val err = quota.exceptionOrNull()?.message
                _busyFlags.value = _busyFlags.value.copy(
                    generatingSmartNote = false,
                    errorMessage = err
                )
                taskManager?.finishTask(taskId, "સ્માર્ટ નોટ નિષ્ફળ", err, isError = true)
                return@launch
            }
            val start = System.currentTimeMillis()
            try {
                val res = aiService.generateSmartNote(topic, language, useSearchGrounding)
                val latency = System.currentTimeMillis() - start
                if (res.isSuccess) {
                    val out = res.getOrThrow()
                    val record = SmartNoteRecord(
                        id = UUID.randomUUID().toString(),
                        userId = currentUserId,
                        title = out.title,
                        topic = topic.trim(),
                        language = language.code,
                        contentMarkdown = out.contentMarkdown,
                        sourcesJson = MainsScoringMath.encodeSmartNoteSources(out.sources),
                        tags = out.tags,
                        isAiGenerated = true
                    )
                    firestoreRepo.saveSmartNote(record)
                    firestoreRepo.logAiUsage("SMART_NOTES", out.modelUsed, out.promptTokens, out.outputTokens, true, latencyMs = latency)
                    val okMsg = "સ્માર્ટ નોટ તૈયાર અને સાચવાઈ ગઈ!"
                    _busyFlags.value = _busyFlags.value.copy(
                        generatingSmartNote = false,
                        lastSavedSmartNoteId = record.id,
                        statusMessage = okMsg
                    )
                    taskManager?.finishTask(taskId, "સ્માર્ટ નોટ તૈયાર", okMsg)
                } else {
                    val msg = res.exceptionOrNull()?.localizedMessage ?: "નોટ્સ જનરેટ થઈ શકી નહીં."
                    firestoreRepo.logAiUsage("SMART_NOTES", "gemini-4-hydrogen", 0, 0, false, msg, latency)
                    _busyFlags.value = _busyFlags.value.copy(generatingSmartNote = false, errorMessage = msg)
                    taskManager?.finishTask(taskId, "સ્માર્ટ નોટ નિષ્ફળ", msg, isError = true)
                }
            } catch (e: CancellationException) {
                taskManager?.finishTask(taskId)
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "નોટ્સ જનરેટમાં ભૂલ આવી."
                _busyFlags.value = _busyFlags.value.copy(generatingSmartNote = false, errorMessage = msg)
                taskManager?.finishTask(taskId, "સ્માર્ટ નોટ નિષ્ફળ", msg, isError = true)
            }
        }
    }

    fun saveEditedSmartNote(note: SmartNoteRecord) {
        appScope.launch {
            firestoreRepo.saveSmartNote(note)
                .onSuccess { _busyFlags.value = _busyFlags.value.copy(statusMessage = "નોટ સાચવાઈ ગઈ.") }
                .onFailure { _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage) }
        }
    }

    fun deleteSmartNote(noteId: String) {
        appScope.launch {
            firestoreRepo.deleteSmartNote(noteId)
                .onSuccess { _busyFlags.value = _busyFlags.value.copy(statusMessage = "નોટ ડિલીટ થઈ.") }
                .onFailure { _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage) }
        }
    }

    fun exportSmartNotePdf(note: SmartNoteRecord, uri: Uri) {
        val taskId = "smart_note_pdf_${note.id}"
        appScope.launch {
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.PDF_EXPORT,
                title = "સ્માર્ટ નોટ PDF સેવ",
                detail = "PDF સેવ થઈ રહી છે...",
                routeKey = "smart_notes"
            )
            SmartNotesPdfExporter.exportNoteToUri(app, note, uri)
                .onSuccess {
                    val okMsg = "PDF સફળતાપૂર્વક સેવ થઈ!"
                    _busyFlags.value = _busyFlags.value.copy(statusMessage = okMsg)
                    taskManager?.finishTask(taskId, "PDF સેવ થઈ", okMsg)
                }
                .onFailure {
                    val err = it.localizedMessage ?: "PDF સેવ થઈ શકી નહીં."
                    _busyFlags.value = _busyFlags.value.copy(errorMessage = err)
                    taskManager?.finishTask(taskId, "PDF ભૂલ", err, isError = true)
                }
        }
    }

    // --- Privacy: Delete All Cloud AI Data ---
    fun deleteAllCloudAiData(onDone: () -> Unit = {}) {
        launchSafe {
            firestoreRepo.deleteAllUserCloudData()
                .onSuccess { count ->
                    _busyFlags.value = _busyFlags.value.copy(statusMessage = "ક્લાઉડમાંથી $count રેકોર્ડ્સ કાયમી ડિલીટ થયા.")
                    onDone()
                }
                .onFailure { _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage) }
        }
    }
}
