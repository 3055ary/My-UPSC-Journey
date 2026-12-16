package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.data.mains.MainsScoringMath
import com.example.data.mains.MainsVisionOcrService
import com.example.data.mains.PyqModelAnswerRecord
import com.example.data.mains.ScriptLanguageOption
import com.example.data.mains.SmartNoteRecord
import com.example.data.mains.SmartNotesPdfExporter
import com.example.data.mains.UserQuotaProfile
import com.example.worker.MainsEvaluationWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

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
        initialValue = MainsCloudUiState(userId = currentUserId)
    )

    init {
        viewModelScope.launch {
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
        viewModelScope.launch {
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
        viewModelScope.launch {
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
        viewModelScope.launch {
            _ocrState.value = _ocrState.value.copy(isRunning = true, error = null)
            val quota = firestoreRepo.checkAndConsumeDailyAiQuota(incrementEvalCounter = false)
            if (quota.isFailure) {
                _ocrState.value = _ocrState.value.copy(
                    isRunning = false,
                    error = quota.exceptionOrNull()?.message ?: "દૈનિક મર્યાદા પૂરી થઈ."
                )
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
                } else {
                    val msg = res.exceptionOrNull()?.localizedMessage ?: "OCR નિષ્ફળ ગયું."
                    firestoreRepo.logAiUsage("OCR", "gemini-4-hydrogen", 0, 0, false, msg, latency)
                    _ocrState.value = _ocrState.value.copy(isRunning = false, error = msg)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainsCloudVM", "OCR error", e)
                _ocrState.value = _ocrState.value.copy(isRunning = false, error = e.localizedMessage ?: "OCR ભૂલ")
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
        viewModelScope.launch {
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
        viewModelScope.launch {
            firestoreRepo.updateEvaluationStatus(currentUserId, evalId, EvaluationWorkStatus.QUEUED, "")
            MainsEvaluationWorker.enqueue(app, currentUserId, evalId)
            _busyFlags.value = _busyFlags.value.copy(statusMessage = "મૂલ્યાંકન ફરીથી કતારમાં મૂકાયું.")
        }
    }

    fun deleteEvaluation(evalId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteMainsEvaluation(evalId)
                .onSuccess { _busyFlags.value = _busyFlags.value.copy(statusMessage = "મૂલ્યાંકન ડિલીટ થયું.") }
                .onFailure { _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage) }
        }
    }

    fun generateModelAnswerForEvaluation(record: MainsEvaluationRecord) {
        viewModelScope.launch {
            _busyFlags.value = _busyFlags.value.copy(generatingModelAnswerPyqId = record.id, errorMessage = null)
            val quota = firestoreRepo.checkAndConsumeDailyAiQuota(incrementEvalCounter = false)
            if (quota.isFailure) {
                _busyFlags.value = _busyFlags.value.copy(
                    generatingModelAnswerPyqId = null,
                    errorMessage = quota.exceptionOrNull()?.message
                )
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
                    _busyFlags.value = _busyFlags.value.copy(
                        generatingModelAnswerPyqId = null,
                        statusMessage = "AI મોડેલ જવાબ તૈયાર છે."
                    )
                } else {
                    val msg = res.exceptionOrNull()?.localizedMessage ?: "મોડેલ જવાબ બન્યો નહીં."
                    firestoreRepo.logAiUsage("MODEL_ANSWER", "gemini-4-hydrogen", 0, 0, false, msg, latency)
                    _busyFlags.value = _busyFlags.value.copy(generatingModelAnswerPyqId = null, errorMessage = msg)
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun saveEvaluationFairness(evalId: String, vote: String, stars: Int) {
        viewModelScope.launch {
            firestoreRepo.updateEvaluationFairness(currentUserId, evalId, vote, stars)
        }
    }

    fun exportEvaluationPdf(records: List<MainsEvaluationRecord>, includeModelAnswer: Boolean, targetUri: Uri) {
        viewModelScope.launch {
            MainsEvaluationPdfExporter.exportEvaluationReportPdf(app, records, includeModelAnswer, targetUri)
                .onSuccess {
                    _busyFlags.value = _busyFlags.value.copy(
                        statusMessage = if (includeModelAnswer) "Combined PDF સાચવાઈ ગઈ!" else "Evaluated Copy PDF સાચવાઈ ગઈ!"
                    )
                }
                .onFailure {
                    _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage ?: "PDF સેવ થઈ શકી નહીં.")
                }
        }
    }

    // --- Mains PYQs & AI Model Answer ---
    fun generatePyqModelAnswer(pyq: MainsPyqRecord, language: AnswerLanguage) {
        viewModelScope.launch {
            _busyFlags.value = _busyFlags.value.copy(generatingModelAnswerPyqId = pyq.id, errorMessage = null)
            val quota = firestoreRepo.checkAndConsumeDailyAiQuota(incrementEvalCounter = false)
            if (quota.isFailure) {
                _busyFlags.value = _busyFlags.value.copy(
                    generatingModelAnswerPyqId = null,
                    errorMessage = quota.exceptionOrNull()?.message
                )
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
                    _busyFlags.value = _busyFlags.value.copy(
                        generatingModelAnswerPyqId = null,
                        statusMessage = "AI મોડેલ જવાબ તૈયાર છે."
                    )
                } else {
                    val msg = res.exceptionOrNull()?.localizedMessage ?: "મોડેલ જવાબ બન્યો નહીં."
                    firestoreRepo.logAiUsage("MODEL_ANSWER", "gemini-4-hydrogen", 0, 0, false, msg, latency)
                    _busyFlags.value = _busyFlags.value.copy(generatingModelAnswerPyqId = null, errorMessage = msg)
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun saveAdminMainsPyq(pyq: MainsPyqRecord) {
        viewModelScope.launch {
            firestoreRepo.saveAdminMainsPyq(pyq)
                .onSuccess { _busyFlags.value = _busyFlags.value.copy(statusMessage = "સત્તાવાર Mains PYQ સાચવ્યો.") }
                .onFailure { _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage) }
        }
    }

    fun seedOfficialPyqsToCloud() {
        viewModelScope.launch {
            firestoreRepo.seedOfficialPyqsAsAdmin()
                .onSuccess { count ->
                    _busyFlags.value = _busyFlags.value.copy(statusMessage = "$count સત્તાવાર Mains PYQs ક્લાઉડમાં અપલોડ થયા.")
                }
                .onFailure { _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage) }
        }
    }

    fun deleteAdminMainsPyq(pyqId: String) {
        viewModelScope.launch {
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
        viewModelScope.launch {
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
        viewModelScope.launch {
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
        viewModelScope.launch {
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
        viewModelScope.launch {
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
        viewModelScope.launch {
            _busyFlags.value = _busyFlags.value.copy(generatingSmartNote = true, errorMessage = null)
            val quota = firestoreRepo.checkAndConsumeDailyAiQuota(incrementEvalCounter = false)
            if (quota.isFailure) {
                _busyFlags.value = _busyFlags.value.copy(
                    generatingSmartNote = false,
                    errorMessage = quota.exceptionOrNull()?.message
                )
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
                    _busyFlags.value = _busyFlags.value.copy(
                        generatingSmartNote = false,
                        lastSavedSmartNoteId = record.id,
                        statusMessage = "સ્માર્ટ નોટ તૈયાર અને સાચવાઈ ગઈ!"
                    )
                } else {
                    val msg = res.exceptionOrNull()?.localizedMessage ?: "નોટ્સ જનરેટ થઈ શકી નહીં."
                    firestoreRepo.logAiUsage("SMART_NOTES", "gemini-4-hydrogen", 0, 0, false, msg, latency)
                    _busyFlags.value = _busyFlags.value.copy(generatingSmartNote = false, errorMessage = msg)
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun saveEditedSmartNote(note: SmartNoteRecord) {
        viewModelScope.launch {
            firestoreRepo.saveSmartNote(note)
                .onSuccess { _busyFlags.value = _busyFlags.value.copy(statusMessage = "નોટ સાચવાઈ ગઈ.") }
                .onFailure { _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage) }
        }
    }

    fun deleteSmartNote(noteId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteSmartNote(noteId)
                .onSuccess { _busyFlags.value = _busyFlags.value.copy(statusMessage = "નોટ ડિલીટ થઈ.") }
                .onFailure { _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage) }
        }
    }

    fun exportSmartNotePdf(note: SmartNoteRecord, uri: Uri) {
        viewModelScope.launch {
            SmartNotesPdfExporter.exportNoteToUri(app, note, uri)
                .onSuccess { _busyFlags.value = _busyFlags.value.copy(statusMessage = "PDF સફળતાપૂર્વક સેવ થઈ!") }
                .onFailure { _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage ?: "PDF સેવ થઈ શકી નહીં.") }
        }
    }

    // --- Privacy: Delete All Cloud AI Data ---
    fun deleteAllCloudAiData(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            firestoreRepo.deleteAllUserCloudData()
                .onSuccess { count ->
                    _busyFlags.value = _busyFlags.value.copy(statusMessage = "ક્લાઉડમાંથી $count રેકોર્ડ્સ કાયમી ડિલીટ થયા.")
                    onDone()
                }
                .onFailure { _busyFlags.value = _busyFlags.value.copy(errorMessage = it.localizedMessage) }
        }
    }
}
