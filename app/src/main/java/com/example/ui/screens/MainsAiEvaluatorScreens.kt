package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.firebase.GeminiDirectFallbackClient
import com.example.data.mains.AnswerLanguage
import com.example.data.mains.DEFAULT_DAILY_AI_LIMIT
import com.example.data.mains.MainsPyqRecord
import com.example.data.mains.EvaluationSetupConfig
import com.example.data.mains.EvaluationWorkStatus
import com.example.data.mains.MainsEvaluationRecord
import com.example.data.mains.MainsPaperType
import com.example.data.mains.MAINS_SOURCE_REVIEW_PRACTICE
import com.example.data.mains.MainsScoringMath
import com.example.data.mains.PaperCategory
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DarkCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.EvaluationReportView
import com.example.ui.components.EvaluationStep1PaperSettingsView
import com.example.ui.components.EvaluationStep2UploadScriptsView
import com.example.ui.components.FilterPill
import com.example.ui.components.GeminiApiKeyDialog
import com.example.ui.components.LikhoPalette
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.DirectEvalUiStatus
import com.example.ui.viewmodel.MainsCloudUiState
import com.example.ui.viewmodel.MainsEvaluatorUiState
import kotlinx.coroutines.delay

private enum class EvalWizardStep {
    PAPER_SETTINGS,
    UPLOAD_SCRIPTS,
    REPORT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainsEvaluatorScreen(
    state: MainsEvaluatorUiState,
    bankMainsPyqs: List<MainsPyqRecord> = emptyList(),
    initialPaper: String = "GS1",
    initialQuestion: String = "",
    initialTopic: String = "",
    initialMarks: Double = 15.0,
    initialWordLimit: Int = 250,
    initialAnswer: String = "",
    parentEvalId: String = "",
    pyqId: String = "",
    onBack: () -> Unit,
    onStudyTopperCopy: (List<Uri>, MainsPaperType) -> Unit,
    onAddImages: (List<Uri>) -> Unit,
    onAddPdf: (Uri) -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onRemovePage: (Int) -> Unit,
    onClearOcr: () -> Unit,
    onUpdateOcrText: (String) -> Unit,
    onRunOcr: (AnswerLanguage?) -> Unit,
    onSaveDraft: (paper: MainsPaperType, question: String, answer: String, elapsedSeconds: Int, summary: String) -> Unit,
    onEvaluateDirect: (
        paper: MainsPaperType,
        question: String,
        topic: String,
        maxMarks: Double,
        wordLimit: Int,
        answerText: String,
        inputMode: String,
        ocrNote: String,
        langOverride: AnswerLanguage?,
        parentEvalId: String,
        pyqId: String,
        elapsedSeconds: Int,
        languageOption: com.example.data.mains.ScriptLanguageOption?,
        examLabel: String
    ) -> Unit,
    onSubmitHandwritten: (
        config: EvaluationSetupConfig,
        questionOverride: String,
        topicTag: String,
        maxMarksOverride: Double?,
        wordLimitOverride: Int?,
        parentEvalId: String,
        pyqId: String,
        elapsedSeconds: Int
    ) -> Unit,
    onHardRefresh: (List<MainsEvaluationRecord>) -> Unit,
    onGenerateModelAnswer: (MainsEvaluationRecord) -> Unit,
    onFairnessChanged: (evalId: String, vote: String, stars: Int) -> Unit,
    onExportPdf: (records: List<MainsEvaluationRecord>, includeModelAnswer: Boolean, uri: Uri) -> Unit,
    onDeleteEvaluation: (String) -> Unit,
    onClearResult: () -> Unit,
    onSelectResult: (String) -> Unit,
    onOpenCloudHistory: () -> Unit,
    onCopyFeedback: (String) -> Unit = {}
) {
    val initialPaperEnum = remember(initialPaper) {
        MainsPaperType.entries.find { it.code.equals(initialPaper, true) } ?: MainsPaperType.GS1
    }
    val initialCategory = remember(initialPaperEnum) {
        when (initialPaperEnum) {
            MainsPaperType.ESSAY -> PaperCategory.ESSAY
            MainsPaperType.LANG_EN, MainsPaperType.LANG_GU -> PaperCategory.LANGUAGE
            else -> PaperCategory.GS
        }
    }
    val launchedWithContent = initialQuestion.isNotBlank() || initialAnswer.isNotBlank() || parentEvalId.isNotBlank()

    var currentStep by remember {
        mutableStateOf(
            when {
                state.activeResult != null -> EvalWizardStep.REPORT
                state.directStatus is DirectEvalUiStatus.Loading || launchedWithContent -> EvalWizardStep.UPLOAD_SCRIPTS
                else -> EvalWizardStep.PAPER_SETTINGS
            }
        )
    }

    var setupConfig by remember(initialPaperEnum, initialCategory) {
        mutableStateOf(
            EvaluationSetupConfig(
                paperCategory = initialCategory,
                paperType = initialPaperEnum,
                languageCode = "GU"
            )
        )
    }

    var inputMode by remember(initialAnswer) {
        mutableStateOf(if (initialAnswer.isNotBlank()) "TYPED" else "HANDWRITTEN")
    }
    var questionText by remember(initialQuestion) { mutableStateOf(initialQuestion) }
    var topicTag by remember(initialTopic) { mutableStateOf(initialTopic) }
    var marksText by remember(initialMarks, launchedWithContent) {
        mutableStateOf(if (launchedWithContent) initialMarks.toInt().toString() else "")
    }
    var wordLimitText by remember(initialWordLimit, launchedWithContent) {
        mutableStateOf(if (launchedWithContent) initialWordLimit.toString() else "")
    }
    var typedAnswer by remember(initialAnswer) { mutableStateOf(initialAnswer) }
    val context = LocalContext.current
    var showPyqPickerDialog by remember { mutableStateOf(false) }
    var showLocalHistoryDialog by remember { mutableStateOf(false) }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var hasDirectApiKey by remember { mutableStateOf(GeminiDirectFallbackClient.hasUserApiKey(context)) }
    var selectedQuestionIndex by remember { mutableIntStateOf(0) }
    var pendingPdfIncludeModel by remember { mutableStateOf<Boolean?>(null) }

    if (showApiKeyDialog) {
        GeminiApiKeyDialog(
            onDismiss = { showApiKeyDialog = false },
            onSaved = { saved -> hasDirectApiKey = saved }
        )
    }

    // Writing Practice Stopwatch (for typed answers)
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var timerRunning by remember { mutableStateOf(false) }
    LaunchedEffect(timerRunning) {
        while (timerRunning) {
            delay(1000L)
            elapsedSeconds++
        }
    }

    // Automatically open Report screen when evaluation completes
    LaunchedEffect(state.activeResult?.id) {
        if (state.activeResult != null) {
            selectedQuestionIndex = 0
            currentStep = EvalWizardStep.REPORT
        }
    }

    val reportRecords = remember(state.activeGroupResults, state.activeResult) {
        when {
            state.activeGroupResults.isNotEmpty() -> state.activeGroupResults
            state.activeResult != null -> listOf(state.activeResult)
            else -> emptyList()
        }
    }

    val parentEval = remember(parentEvalId, state.evaluations) {
        if (parentEvalId.isNotBlank()) state.evaluations.find { it.id == parentEvalId } else null
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        if (uris.isNotEmpty()) {
            inputMode = "HANDWRITTEN"
            onAddImages(uris)
        }
    }

    val topperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6)
    ) { uris ->
        if (uris.isNotEmpty()) onStudyTopperCopy(uris, setupConfig.effectivePaperTypeForFirestore)
    }
    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            inputMode = "HANDWRITTEN"
            onAddPdf(uri)
        }
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val includeModel = pendingPdfIncludeModel
        if (uri != null && includeModel != null && reportRecords.isNotEmpty()) {
            onExportPdf(reportRecords, includeModel, uri)
        }
        pendingPdfIncludeModel = null
    }

    val quotaUsed = state.profile?.dailyAiUsedCount ?: 0
    val quotaLimit = state.profile?.dailyAiLimit ?: DEFAULT_DAILY_AI_LIMIT
    val isEvaluating = state.directStatus is DirectEvalUiStatus.Loading
    val evalLoadingText = (state.directStatus as? DirectEvalUiStatus.Loading)?.statusText.orEmpty()
    val evalErrorText = (state.directStatus as? DirectEvalUiStatus.Error)?.message ?: state.ocrError

    Scaffold(
        containerColor = LikhoPalette.PaperBg,
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = LikhoPalette.CardWhite,
                    titleContentColor = LikhoPalette.Ink,
                    navigationIconContentColor = LikhoPalette.Ink
                ),
                navigationIcon = {
                    IconButton(
                        onClick = {
                            when (currentStep) {
                                EvalWizardStep.REPORT -> {
                                    onClearResult()
                                    currentStep = EvalWizardStep.PAPER_SETTINGS
                                }
                                EvalWizardStep.UPLOAD_SCRIPTS -> currentStep = EvalWizardStep.PAPER_SETTINGS
                                EvalWizardStep.PAPER_SETTINGS -> onBack()
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = when (currentStep) {
                            EvalWizardStep.PAPER_SETTINGS -> "AI Answer Evaluation"
                            EvalWizardStep.UPLOAD_SCRIPTS -> "Upload Answer Copy"
                            EvalWizardStep.REPORT -> "Evaluation Report"
                        },
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = LikhoPalette.Ink
                    )
                },
                actions = {
                    IconButton(
                        onClick = { showApiKeyDialog = true },
                        modifier = Modifier.testTag("mains_eval_api_key_btn")
                    ) {
                        Icon(
                            Icons.Default.VpnKey,
                            contentDescription = "Gemini API Key",
                            tint = if (hasDirectApiKey) LikhoPalette.DeepTeal else LikhoPalette.Muted
                        )
                    }
                    if (state.evaluations.isNotEmpty() || state.isSignedIn) {
                        IconButton(
                            onClick = {
                                if (state.isSignedIn) onOpenCloudHistory()
                                else showLocalHistoryDialog = true
                            },
                            modifier = Modifier.testTag("open_mains_history_btn")
                        ) {
                            Icon(Icons.Default.History, contentDescription = "Evaluation History", tint = LikhoPalette.DeepTeal)
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(LikhoPalette.PaperBg)
                .padding(padding)
                .testTag("mains_ai_evaluator_screen"),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            item(key = "wizard_step_${currentStep.name}") {
                when (currentStep) {
                    EvalWizardStep.PAPER_SETTINGS -> {
                        EvaluationStep1PaperSettingsView(
                            config = setupConfig,
                            isSignedIn = state.isSignedIn,
                            quotaUsed = quotaUsed,
                            quotaLimit = quotaLimit,
                            onConfigChange = { setupConfig = it },
                            onContinueToUpload = { currentStep = EvalWizardStep.UPLOAD_SCRIPTS }
                        )
                    }

                    EvalWizardStep.UPLOAD_SCRIPTS -> {
                        EvaluationStep2UploadScriptsView(
                            config = setupConfig,
                            uploadedPages = state.ocrPages,
                            inputMode = inputMode,
                            typedAnswer = typedAnswer,
                            questionText = questionText,
                            topicTag = topicTag,
                            marksText = marksText,
                            wordLimitText = wordLimitText,
                            elapsedSeconds = elapsedSeconds,
                            timerRunning = timerRunning,
                            isEvaluating = isEvaluating,
                            evaluatingStatusText = evalLoadingText,
                            errorMessage = evalErrorText,
                            onStudyTopperCopy = {
                                topperPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            isStudyingTopper = state.isStudyingTopper,
                            topperProgress = state.topperProgress,
                            topperInsights = state.topperInsights,
                            topperError = state.topperError,
                            onBackToSettings = { currentStep = EvalWizardStep.PAPER_SETTINGS },
                            onPickImages = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onPickPdf = {
                                pdfPicker.launch(arrayOf("application/pdf"))
                            },
                            onMovePage = onMovePage,
                            onRemovePage = onRemovePage,
                            onClearPages = onClearOcr,
                            onToggleInputMode = { inputMode = it },
                            onTypedAnswerChange = { typedAnswer = it },
                            onQuestionChange = { questionText = it },
                            onTopicChange = { topicTag = it },
                            onMarksChange = { marksText = it },
                            onWordLimitChange = { wordLimitText = it },
                            onOpenPyqPicker = { showPyqPickerDialog = true },
                            onToggleTimer = { timerRunning = !timerRunning },
                            onResetTimer = {
                                timerRunning = false
                                elapsedSeconds = 0
                            },
                            hasDirectApiKey = hasDirectApiKey,
                            onOpenApiKeyDialog = { showApiKeyDialog = true },
                            onSubmitEvaluation = {
                                timerRunning = false
                                val marksOverride = marksText.toDoubleOrNull()?.takeIf { it > 0.0 }
                                val wordLimitOverride = wordLimitText.toIntOrNull()?.takeIf { it >= 50 }
                                if (inputMode == "TYPED") {
                                    val resolvedMarks = (marksOverride ?: setupConfig.defaultMarks).coerceIn(1.0, 250.0)
                                    val resolvedWords = (wordLimitOverride ?: setupConfig.defaultWordLimit).coerceIn(50, 2500)
                                    val langOpt = setupConfig.languageOption
                                    onEvaluateDirect(
                                        setupConfig.effectivePaperTypeForFirestore,
                                        questionText,
                                        topicTag,
                                        resolvedMarks,
                                        resolvedWords,
                                        typedAnswer,
                                        "TYPED",
                                        "",
                                        langOpt.firestoreFallback,
                                        parentEvalId,
                                        pyqId,
                                        elapsedSeconds,
                                        langOpt,
                                        setupConfig.examType.label
                                    )
                                } else {
                                    onSubmitHandwritten(
                                        setupConfig,
                                        questionText,
                                        topicTag,
                                        marksOverride,
                                        wordLimitOverride,
                                        parentEvalId,
                                        pyqId,
                                        elapsedSeconds
                                    )
                                }
                            }
                        )
                    }

                    EvalWizardStep.REPORT -> {
                        if (reportRecords.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = LikhoPalette.DeepTeal)
                            }
                        } else {
                            EvaluationReportView(
                                records = reportRecords,
                                selectedIndex = selectedQuestionIndex,
                                parentRecord = parentEval,
                                isGeneratingModelAnswer = state.isGeneratingModelAnswer,
                                isExportingPdf = state.isExportingPdf,
                                isHardRefreshing = isEvaluating,
                                onSelectQuestionIndex = { selectedQuestionIndex = it },
                                onExportEvaluatedPdf = {
                                    pendingPdfIncludeModel = false
                                    val first = reportRecords.first()
                                    val safeName = "Evaluated_Copy_${first.paperType}_${System.currentTimeMillis() / 1000}.pdf"
                                    pdfExportLauncher.launch(safeName)
                                },
                                onExportCombinedPdf = {
                                    pendingPdfIncludeModel = true
                                    val first = reportRecords.first()
                                    val safeName = "Evaluated_Copy_Model_Answer_${first.paperType}_${System.currentTimeMillis() / 1000}.pdf"
                                    pdfExportLauncher.launch(safeName)
                                },
                                onHardRefresh = { onHardRefresh(reportRecords) },
                                onFairnessChanged = onFairnessChanged,
                                onGenerateModelAnswer = onGenerateModelAnswer,
                                onReattempt = { prev ->
                                    onClearResult()
                                    questionText = prev.questionText
                                    topicTag = prev.topicTag
                                    marksText = MainsScoringMath.formatMark(prev.maxMarks)
                                    wordLimitText = prev.wordLimit.toString()
                                    typedAnswer = prev.answerText
                                    inputMode = if (prev.answerText.isNotBlank()) "TYPED" else "HANDWRITTEN"
                                    currentStep = EvalWizardStep.UPLOAD_SCRIPTS
                                },
                                onNewEvaluation = {
                                    onClearResult()
                                    onClearOcr()
                                    questionText = ""
                                    typedAnswer = ""
                                    marksText = ""
                                    wordLimitText = ""
                                    currentStep = EvalWizardStep.PAPER_SETTINGS
                                },
                                onDeleteRecord = { id ->
                                    onDeleteEvaluation(id)
                                    if (reportRecords.size <= 1) {
                                        currentStep = EvalWizardStep.PAPER_SETTINGS
                                    }
                                },
                                onCopiedMessage = onCopyFeedback
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPyqPickerDialog) {
        val targetPaper = setupConfig.effectivePaperTypeForFirestore
        val paperQuestions = remember(targetPaper, bankMainsPyqs) {
            bankMainsPyqs.filter { it.paperType.equals(targetPaper.code, ignoreCase = true) }
        }
        AlertDialog(
            onDismissRequest = { showPyqPickerDialog = false },
            containerColor = LikhoPalette.CardWhite,
            title = { Text("${targetPaper.code} Mains પ્રેક્ટિસ પ્રશ્નો (${paperQuestions.size}) • સ્રોત ચકાસણી બાકી", color = LikhoPalette.Ink) },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(paperQuestions, key = { it.id }) { pyq ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = LikhoPalette.PaperBg,
                            border = BorderStroke(1.dp, LikhoPalette.CardBorder),
                            onClick = {
                                questionText = pyq.questionText
                                topicTag = pyq.topic
                                marksText = pyq.maxMarks.toInt().toString()
                                wordLimitText = pyq.wordLimit.toString()
                                showPyqPickerDialog = false
                            }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    "${pyq.year} • ${pyq.topic} • ${pyq.maxMarks.toInt()}M / ${pyq.wordLimit}w",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LikhoPalette.DeepTeal,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(pyq.questionText, style = MaterialTheme.typography.bodySmall, color = LikhoPalette.Ink)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    if (pyq.sourceReviewStatus == MAINS_SOURCE_REVIEW_PRACTICE) {
                                        "પ્રેક્ટિસ કેસ • સત્તાવાર UPSC PYQ નહીં"
                                    } else {
                                        "સ્રોત ચકાસણી બાકી • પ્રેક્ટિસ માટે"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LikhoPalette.Muted
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPyqPickerDialog = false }) {
                    Text("Close", color = LikhoPalette.DeepTeal)
                }
            }
        )
    }

    if (showLocalHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showLocalHistoryDialog = false },
            containerColor = LikhoPalette.CardWhite,
            title = { Text("Saved Evaluations (${state.evaluations.size})", color = LikhoPalette.Ink) },
            text = {
                if (state.evaluations.isEmpty()) {
                    Text("No saved evaluations yet.", color = LikhoPalette.Muted)
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.evaluations, key = { it.id }) { rec ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = LikhoPalette.PaperBg,
                                border = BorderStroke(1.dp, LikhoPalette.CardBorder),
                                onClick = {
                                    onSelectResult(rec.id)
                                    showLocalHistoryDialog = false
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${rec.resolvedPaperDisplay()} • ${rec.resolvedLanguageCode()} • ${MainsScoringMath.formatMark(rec.scaledMarks)}/${MainsScoringMath.formatMark(rec.maxMarks)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LikhoPalette.DeepTeal,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            rec.questionText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LikhoPalette.Ink,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { onDeleteEvaluation(rec.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = LikhoPalette.BrownBtn)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLocalHistoryDialog = false }) {
                    Text("Close", color = LikhoPalette.DeepTeal)
                }
            }
        )
    }
}

@Composable
fun MainsResultScreen(
    evalId: String,
    state: MainsCloudUiState,
    onBack: () -> Unit,
    onRetry: (String) -> Unit,
    onReattempt: (MainsEvaluationRecord) -> Unit,
    onDelete: (String) -> Unit,
    onExportPdf: (records: List<MainsEvaluationRecord>, includeModelAnswer: Boolean, uri: Uri) -> Unit = { _, _, _ -> },
    onGenerateModelAnswer: (MainsEvaluationRecord) -> Unit = {},
    onFairnessChanged: (evalId: String, vote: String, stars: Int) -> Unit = { _, _, _ -> },
    onCopiedMessage: (String) -> Unit = {}
) {
    val ext = LocalUpscColors.current
    val record = state.evaluations.find { it.id == evalId }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var pendingPdfIncludeModel by remember { mutableStateOf<Boolean?>(null) }

    val parentRecord = remember(record?.parentEvalId, state.evaluations) {
        val pid = record?.parentEvalId.orEmpty()
        if (pid.isNotBlank()) state.evaluations.find { it.id == pid } else null
    }

    val groupRecords = remember(record, state.evaluations) {
        if (record == null) emptyList()
        else {
            val gid = record.questionGroupId.ifBlank { record.id }
            state.evaluations
                .filter { (it.questionGroupId.ifBlank { it.id }) == gid }
                .sortedBy { it.questionNumber }
                .ifEmpty { listOf(record) }
        }
    }
    var selectedIdx by remember(evalId) {
        mutableIntStateOf(groupRecords.indexOfFirst { it.id == evalId }.coerceAtLeast(0))
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val includeModel = pendingPdfIncludeModel
        if (uri != null && includeModel != null && groupRecords.isNotEmpty()) {
            onExportPdf(groupRecords, includeModel, uri)
        }
        pendingPdfIncludeModel = null
    }

    Scaffold(
        containerColor = LikhoPalette.PaperBg,
        topBar = {
            UpscTopBar(
                title = "Evaluation Report",
                subtitle = record?.let { "${it.resolvedPaperDisplay()} • ${it.resolvedLanguageCode()} • ${MainsScoringMath.formatMark(it.maxMarks)} Marks" },
                onBack = onBack,
                actions = {
                    if (record != null) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = ext.coral)
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (record == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = LikhoPalette.DeepTeal)
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(LikhoPalette.PaperBg)
                .padding(padding)
                .testTag("mains_result_screen"),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (record.workStatus != EvaluationWorkStatus.COMPLETED.code) {
                item {
                    val isFailed = record.workStatus == EvaluationWorkStatus.FAILED.code
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        DarkCard(elevated = true, accentBorder = if (isFailed) ext.coral else ext.cyan) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isFailed) {
                                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = ext.coral)
                                } else {
                                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = when (record.workStatus) {
                                            EvaluationWorkStatus.QUEUED.code -> "Evaluation queued..."
                                            EvaluationWorkStatus.EXTRACTING.code -> "Reading handwritten text..."
                                            EvaluationWorkStatus.EVALUATING.code -> "Gemini AI is evaluating your answer..."
                                            else -> "Evaluation failed"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (record.errorMessage.isNotBlank()) {
                                        Text(record.errorMessage, style = MaterialTheme.typography.bodySmall, color = ext.coral)
                                    }
                                }
                            }
                            if (isFailed) {
                                Spacer(Modifier.height(10.dp))
                                Button(onClick = { onRetry(record.id) }, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Default.Refresh, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Retry")
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    EvaluationReportView(
                        records = groupRecords,
                        selectedIndex = selectedIdx,
                        parentRecord = parentRecord,
                        isGeneratingModelAnswer = state.isGeneratingModelAnswerForId == record.id,
                        isExportingPdf = false,
                        isHardRefreshing = false,
                        onSelectQuestionIndex = { selectedIdx = it },
                        onExportEvaluatedPdf = {
                            pendingPdfIncludeModel = false
                            pdfExportLauncher.launch("Evaluated_Copy_${record.paperType}_${System.currentTimeMillis() / 1000}.pdf")
                        },
                        onExportCombinedPdf = {
                            pendingPdfIncludeModel = true
                            pdfExportLauncher.launch("Evaluated_Copy_Model_Answer_${record.paperType}_${System.currentTimeMillis() / 1000}.pdf")
                        },
                        onHardRefresh = { onRetry(record.id) },
                        onFairnessChanged = onFairnessChanged,
                        onGenerateModelAnswer = onGenerateModelAnswer,
                        onReattempt = onReattempt,
                        onNewEvaluation = onBack,
                        onDeleteRecord = { showDeleteConfirm = true },
                        onCopiedMessage = onCopiedMessage
                    )
                }
            }
        }
    }

    if (showDeleteConfirm && record != null) {
        ConfirmDeleteDialog(
            title = "મૂલ્યાંકન ડિલીટ કરો?",
            message = "આ Mains મૂલ્યાંકન કાયમી રીતે ડિલીટ થશે.",
            onDismiss = { showDeleteConfirm = false },
            onConfirm = {
                onDelete(record.id)
                onBack()
            }
        )
    }
}

@Composable
fun MainsHistoryScreen(
    state: MainsCloudUiState,
    onBack: () -> Unit,
    onOpenResult: (String) -> Unit,
    onRetry: (String) -> Unit,
    onDelete: (String) -> Unit,
    onStartNewEvaluation: () -> Unit
) {
    val ext = LocalUpscColors.current
    var selectedPaper by remember { mutableStateOf("ALL") }

    val filtered = remember(state.evaluations, selectedPaper) {
        if (selectedPaper == "ALL") state.evaluations
        else state.evaluations.filter { it.paperType.equals(selectedPaper, true) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "Mains AI મૂલ્યાંકન ઇતિહાસ",
                subtitle = "${filtered.size} મૂલ્યાંકનો",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterPill("બધા", selectedPaper == "ALL", { selectedPaper = "ALL" })
                MainsPaperType.entries.forEach { p ->
                    FilterPill(p.code, selectedPaper == p.code, { selectedPaper = p.code })
                }
            }

            if (filtered.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Default.AutoAwesome,
                    title = "હજુ કોઈ AI મૂલ્યાંકન નથી",
                    subtitle = "તમારો પ્રથમ Mains જવાબ ટાઇપ કરીને અથવા ફોટો અપલોડ કરીને AI મૂલ્યાંકન મેળવો.",
                    actionLabel = "જવાબ તપાસો",
                    onAction = onStartNewEvaluation
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { item ->
                        DarkCard(onClick = { onOpenResult(item.id) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${item.resolvedPaperDisplay()} • ${item.resolvedLanguageCode()} • ${MainsScoringMath.formatMark(item.maxMarks)} ગુણ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.cyan
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    when (item.workStatus) {
                                        EvaluationWorkStatus.COMPLETED.code -> {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ext.emerald, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                "${MainsScoringMath.formatMark(item.scaledMarks)}/${MainsScoringMath.formatMark(item.maxMarks)} (${item.scoreOutOf100}%)",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = ext.emerald,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        EvaluationWorkStatus.FAILED.code -> {
                                            TextButton(onClick = { onRetry(item.id) }) {
                                                Text("Retry", color = ext.coral)
                                            }
                                        }
                                        else -> {
                                            Text("પ્રક્રિયામાં...", style = MaterialTheme.typography.labelSmall, color = ext.gold)
                                        }
                                    }
                                    IconButton(onClick = { onDelete(item.id) }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", tint = ext.coral, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                item.questionText,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
