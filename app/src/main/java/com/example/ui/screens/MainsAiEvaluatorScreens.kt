package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.mains.AnswerLanguage
import com.example.data.mains.DEFAULT_DAILY_AI_LIMIT
import com.example.data.mains.EvaluationWorkStatus
import com.example.data.mains.MainsEvaluationRecord
import com.example.data.mains.MainsPaperType
import com.example.data.mains.MAINS_SOURCE_REVIEW_PRACTICE
import com.example.data.mains.MainsPyqSeedBank
import com.example.data.mains.MainsScoringMath
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DarkCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.MainsEvaluationFullFeedbackStack
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.DirectEvalUiStatus
import com.example.ui.viewmodel.MainsCloudUiState
import com.example.ui.viewmodel.MainsEvaluatorUiState
import kotlinx.coroutines.delay

@Composable
fun MainsEvaluatorScreen(
    state: MainsEvaluatorUiState,
    initialPaper: String = "GS2",
    initialQuestion: String = "",
    initialTopic: String = "",
    initialMarks: Double = 15.0,
    initialWordLimit: Int = 250,
    initialAnswer: String = "",
    parentEvalId: String = "",
    pyqId: String = "",
    onBack: () -> Unit,
    onAddImages: (List<android.net.Uri>) -> Unit,
    onAddPdf: (android.net.Uri) -> Unit,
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
        elapsedSeconds: Int
    ) -> Unit,
    onClearResult: () -> Unit,
    onSelectResult: (String) -> Unit,
    onOpenCloudHistory: () -> Unit,
    onCopyFeedback: (String) -> Unit = {}
) {
    val ext = LocalUpscColors.current
    val listState = rememberLazyListState()
    val initialPaperEnum = remember(initialPaper) {
        MainsPaperType.entries.find { it.code.equals(initialPaper, true) } ?: MainsPaperType.GS2
    }
    var selectedPaper by remember(initialPaperEnum) { mutableStateOf(initialPaperEnum) }
    var questionText by remember(initialQuestion) { mutableStateOf(initialQuestion) }
    var topicTag by remember(initialTopic) { mutableStateOf(initialTopic) }
    var marksText by remember(initialMarks) { mutableStateOf(initialMarks.toInt().toString()) }
    var wordLimitText by remember(initialWordLimit) { mutableStateOf(initialWordLimit.toString()) }
    var inputMode by remember { mutableStateOf("TYPED") } // TYPED, IMAGE_OCR, PDF_OCR
    var typedAnswer by remember(initialAnswer) { mutableStateOf(initialAnswer) }
    var selectedLangOverride by remember { mutableStateOf<AnswerLanguage?>(null) }
    var showPyqPickerDialog by remember { mutableStateOf(false) }

    // Writing Practice Stopwatch
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var timerRunning by remember { mutableStateOf(false) }
    LaunchedEffect(timerRunning) {
        while (timerRunning) {
            delay(1000L)
            elapsedSeconds++
        }
    }

    val activeAnswer = if (inputMode == "TYPED") typedAnswer else state.ocrExtractedText
    val wordCount = remember(activeAnswer) { MainsScoringMath.countWords(activeAnswer) }
    val detectedLang = remember(activeAnswer, selectedLangOverride) {
        selectedLangOverride ?: MainsScoringMath.detectAnswerLanguage(activeAnswer)
    }

    val parentEval = remember(parentEvalId, state.evaluations) {
        if (parentEvalId.isNotBlank()) state.evaluations.find { it.id == parentEvalId } else null
    }

    // Auto-scroll smoothly down to the feedback card when evaluation succeeds
    LaunchedEffect(state.activeResult?.id, parentEval != null) {
        if (state.activeResult != null) {
            val feedbackIdx = if (parentEval != null) 5 else 4
            listState.animateScrollToItem(index = feedbackIdx)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            inputMode = "IMAGE_OCR"
            onAddImages(uris)
        }
    }

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            inputMode = "PDF_OCR"
            onAddPdf(uri)
        }
    }

    val recommendedMins = when {
        selectedPaper == MainsPaperType.ESSAY -> 90
        (marksText.toIntOrNull() ?: 15) >= 20 -> 14
        (marksText.toIntOrNull() ?: 15) >= 15 -> 11
        else -> 7
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "Mains Answer Evaluation",
                subtitle = "Structure • Content • Keywords AI Feedback",
                onBack = onBack,
                actions = {
                    if (state.isSignedIn) {
                        IconButton(onClick = onOpenCloudHistory, modifier = Modifier.testTag("open_mains_history_btn")) {
                            Icon(Icons.Default.History, contentDescription = "મૂલ્યાંકન ઇતિહાસ", tint = ext.cyan)
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("mains_ai_evaluator_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Mode & Quota / Sync Banner (Never blocks writing or direct AI evaluation)
            item {
                DarkCard(elevated = true, accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            if (state.isSignedIn) {
                                val used = state.profile?.dailyAiUsedCount ?: 0
                                val limit = state.profile?.dailyAiLimit ?: DEFAULT_DAILY_AI_LIMIT
                                Text(
                                    "દૈનિક AI ઉપયોગ: $used / $limit • ક્લાઉડ સિંક ચાલુ",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (used >= limit) ext.coral else ext.emerald,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Text(
                                    "Direct AI Evaluator • ઓફલાઇન ડ્રાફ્ટ સેવ ઉપલબ્ધ",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ext.cyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                "પ્રશ્ન લખો અથવા Mains પ્રેક્ટિસ પ્રશ્ન પસંદ કરો, જવાબ લખો અને Structure, Content & Keywords પર AI ફીડબેક મેળવો.",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                        if (state.evaluations.isNotEmpty()) {
                            Spacer(Modifier.width(8.dp))
                            FilterPill(
                                label = "ઇતિહાસ (${state.evaluations.size})",
                                selected = false,
                                onClick = {
                                    if (state.isSignedIn) {
                                        onOpenCloudHistory()
                                    } else {
                                        state.evaluations.firstOrNull()?.let { onSelectResult(it.id) }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            if (parentEval != null) {
                item {
                    DarkCard(accentBorder = ext.gold.copy(alpha = 0.6f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null, tint = ext.gold)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("ફરી પ્રયાસ મોડ (Re-attempt)", style = MaterialTheme.typography.labelLarge, color = ext.gold)
                                Text(
                                    "અગાઉનો સ્કોર: ${parentEval.scoreOutOf100}/100 (${parentEval.scaledMarks}/${parentEval.maxMarks})",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }

            // 1. Paper, Question, Quick UPSC PYQ Picker & Language
            item {
                DarkCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("૧. પેપર અને પ્રશ્ન", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        TextButton(
                            onClick = { showPyqPickerDialog = true },
                            modifier = Modifier.testTag("mains_eval_load_pyq_btn")
                        ) {
                            Icon(Icons.Default.Quiz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Mains પ્રેક્ટિસ પ્રશ્ન લોડ કરો")
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MainsPaperType.entries.forEach { p ->
                            FilterPill(
                                label = p.code,
                                selected = selectedPaper == p,
                                onClick = {
                                    selectedPaper = p
                                    if (initialQuestion.isBlank() && questionText.isBlank()) {
                                        marksText = p.defaultMarks.toInt().toString()
                                        wordLimitText = p.defaultWordLimit.toString()
                                    }
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = questionText,
                        onValueChange = { questionText = it },
                        label = { Text("UPSC Mains પ્રશ્ન લખો / પેસ્ટ કરો *") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("mains_eval_question_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = topicTag,
                            onValueChange = { topicTag = it },
                            label = { Text("વિષય/ટોપિક") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f)
                        )
                        OutlinedTextField(
                            value = marksText,
                            onValueChange = { marksText = it.filter(Char::isDigit).take(3) },
                            label = { Text("ગુણ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.7f)
                        )
                        OutlinedTextField(
                            value = wordLimitText,
                            onValueChange = { wordLimitText = it.filter(Char::isDigit).take(4) },
                            label = { Text("શબ્દો") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("ફીડબેક ભાષા:", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterPill("Auto (${detectedLang.displayLabel})", selectedLangOverride == null, { selectedLangOverride = null })
                        AnswerLanguage.entries.forEach { lang ->
                            FilterPill(lang.displayLabel, selectedLangOverride == lang, { selectedLangOverride = lang })
                        }
                    }
                }
            }

            // 2. Answer Writing Studio + Timer + OCR + Submit Button
            item {
                val targetWords = (wordLimitText.toIntOrNull() ?: 250).coerceAtLeast(50)
                DarkCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("૨. જવાબ લેખન", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (timerRunning) ext.cyan.copy(alpha = 0.16f) else ext.cardElevated,
                            border = BorderStroke(1.dp, if (timerRunning) ext.cyan else ext.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Timer, contentDescription = null, tint = ext.cyan, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "%02d:%02d / %dm".format(elapsedSeconds / 60, elapsedSeconds % 60, recommendedMins),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ext.cyan,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(
                                    onClick = { timerRunning = !timerRunning },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("mains_eval_timer_toggle_btn")
                                ) {
                                    Icon(
                                        if (timerRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = if (timerRunning) "ટાયમર રોકો" else "ટાયમર શરૂ કરો",
                                        tint = ext.cyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (elapsedSeconds > 0) {
                                    IconButton(
                                        onClick = { timerRunning = false; elapsedSeconds = 0 },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = "રીસેટ", tint = ext.textMuted, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterPill(
                            label = "ટાઇપ કરેલ જવાબ",
                            selected = inputMode == "TYPED",
                            onClick = { inputMode = "TYPED" }
                        )
                        FilterPill(
                            label = "હસ્તલિખિત ફોટો / PDF (${state.ocrPages.size})",
                            selected = inputMode != "TYPED",
                            onClick = { inputMode = "IMAGE_OCR" }
                        )
                    }
                    Spacer(Modifier.height(10.dp))

                    if (inputMode == "TYPED") {
                        OutlinedTextField(
                            value = typedAnswer,
                            onValueChange = { typedAnswer = it },
                            label = { Text("પ્રસ્તાવના, મુખ્ય મુદ્દા અને નિષ્કર્ષ સાથે તમારો Mains જવાબ લખો") },
                            minLines = 8,
                            modifier = Modifier.fillMaxWidth().testTag("mains_eval_typed_answer")
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier.weight(1f).testTag("pick_ocr_images_btn")
                            ) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ફોટો પસંદ કરો")
                            }
                            OutlinedButton(
                                onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                                modifier = Modifier.weight(1f).testTag("pick_ocr_pdf_btn")
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("PDF પસંદ કરો")
                            }
                        }

                        if (state.ocrPages.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("પસંદ કરેલ પૃષ્ઠો (${state.ocrPages.size}/10):", style = MaterialTheme.typography.labelMedium)
                                TextButton(onClick = onClearOcr) { Text("સાફ કરો") }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                itemsIndexed(state.ocrPages) { idx, bmp ->
                                    OcrPagePreviewCard(
                                        pageIndex = idx,
                                        totalPages = state.ocrPages.size,
                                        bitmap = bmp,
                                        onMoveLeft = { onMovePage(idx, -1) },
                                        onMoveRight = { onMovePage(idx, 1) },
                                        onRemove = { onRemovePage(idx) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { onRunOcr(selectedLangOverride) },
                                enabled = !state.isOcrRunning,
                                modifier = Modifier.fillMaxWidth().testTag("run_handwritten_ocr_btn")
                            ) {
                                if (state.isOcrRunning) {
                                    CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Gemini OCR ટેક્સ્ટ વાંચી રહ્યું છે...")
                                } else {
                                    Icon(Icons.Default.DocumentScanner, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("હસ્તલિખિત ટેક્સ્ટ વાંચો (OCR)")
                                }
                            }
                        }

                        state.ocrError?.let { err ->
                            Spacer(Modifier.height(8.dp))
                            Text(err, style = MaterialTheme.typography.labelSmall, color = ext.coral)
                        }

                        if (state.ocrExtractedText.isNotBlank() || state.ocrPages.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            if (state.ocrUnclearCount > 0) {
                                Surface(
                                    color = ext.gold.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, ext.gold.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Warning, contentDescription = null, tint = ext.gold, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "${state.ocrUnclearCount} શબ્દો અસ્પષ્ટ ([unclear]) છે — મૂલ્યાંકન પહેલા તપાસો.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ext.gold
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                            OutlinedTextField(
                                value = state.ocrExtractedText,
                                onValueChange = onUpdateOcrText,
                                label = { Text("વાંચેલું લખાણ (સંપાદન કરી શકાય છે)") },
                                minLines = 6,
                                modifier = Modifier.fillMaxWidth().testTag("ocr_extracted_text_field")
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "શબ્દ સંખ્યા: $wordCount / $targetWords",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (wordCount > targetWords + 30) ext.coral else ext.cyan
                        )
                        Text(
                            "ભાષા: ${detectedLang.displayLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.textMuted
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { (wordCount.toFloat() / targetWords.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
                        color = if (wordCount > targetWords + 30) ext.coral else ext.cyan
                    )
                }
            }

            // 3. Action Buttons: Save Draft + AI Evaluate
            item {
                val maxMarks = (marksText.toDoubleOrNull() ?: 15.0).coerceIn(1.0, 250.0)
                val wordLimit = (wordLimitText.toIntOrNull() ?: 250).coerceIn(50, 2500)
                val isEvaluating = state.directStatus is DirectEvalUiStatus.Loading

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val summary = state.activeResult?.let {
                                    "AI ${it.scaledMarks}/${it.maxMarks.toInt()} (S:${it.structureScore}% C:${it.contentScore}% K:${it.keywordsScore}%)"
                                }.orEmpty()
                                onSaveDraft(selectedPaper, questionText, activeAnswer, elapsedSeconds, summary)
                            },
                            enabled = questionText.isNotBlank() || activeAnswer.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("mains_eval_save_draft_btn")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ડ્રાફ્ટ સાચવો")
                        }

                        Button(
                            onClick = {
                                timerRunning = false
                                onEvaluateDirect(
                                    selectedPaper,
                                    questionText,
                                    topicTag,
                                    maxMarks,
                                    wordLimit,
                                    activeAnswer,
                                    inputMode,
                                    state.ocrConfidenceNote,
                                    selectedLangOverride,
                                    parentEvalId,
                                    pyqId,
                                    elapsedSeconds
                                )
                            },
                            enabled = questionText.isNotBlank() && !isEvaluating,
                            modifier = Modifier
                                .weight(1.6f)
                                .height(48.dp)
                                .testTag("submit_mains_eval_btn")
                        ) {
                            if (isEvaluating) {
                                CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("તપાસ ચાલુ...")
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("AI ફીડબેક મેળવો", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (state.directStatus is DirectEvalUiStatus.Loading) {
                        DarkCard(accentBorder = ext.cyan) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = ext.cyan)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        state.directStatus.statusText,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "Structure, Content અને UPSC Keywords નું ઊંડાણપૂર્વક વિશ્લેષણ ચાલી રહ્યું છે.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.textMuted
                                    )
                                }
                            }
                        }
                    }

                    if (state.directStatus is DirectEvalUiStatus.Error) {
                        DarkCard(accentBorder = ext.coral) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = ext.coral)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    state.directStatus.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.coral,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // 4. Instant AI Evaluation Results Panel (Structure • Content • Keywords + Full Feedback)
            state.activeResult?.let { evaluated ->
                item(key = "active_result_${evaluated.id}") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        MainsEvaluationFullFeedbackStack(
                            record = evaluated,
                            parentRecord = parentEval,
                            onCopiedMessage = onCopyFeedback
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onSaveDraft(
                                        selectedPaper,
                                        evaluated.questionText,
                                        evaluated.answerText,
                                        elapsedSeconds,
                                        "AI ${evaluated.scaledMarks}/${evaluated.maxMarks.toInt()} | S:${evaluated.structureScore}% C:${evaluated.contentScore}% K:${evaluated.keywordsScore}%"
                                    )
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Default.BookmarkAdded, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ફીડબેક સાથે સાચવો")
                            }
                            OutlinedButton(
                                onClick = { onClearResult() },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("જવાબ સુધારો")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPyqPickerDialog) {
        val paperQuestions = remember(selectedPaper) {
            MainsPyqSeedBank.curatedQuestions.filter { it.paperType.equals(selectedPaper.code, ignoreCase = true) }
        }
        AlertDialog(
            onDismissRequest = { showPyqPickerDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("${selectedPaper.code} Mains પ્રેક્ટિસ પ્રશ્નો (${paperQuestions.size}) • સ્રોત ચકાસણી બાકી") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(paperQuestions, key = { it.id }) { pyq ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = ext.cardSurface,
                            border = BorderStroke(1.dp, ext.cardBorder),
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
                                    color = ext.cyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(pyq.questionText, style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    if (pyq.sourceReviewStatus == MAINS_SOURCE_REVIEW_PRACTICE) {
                                        "પ્રેક્ટિસ કેસ • સત્તાવાર UPSC PYQ નહીં"
                                    } else {
                                        "સ્રોત ચકાસણી બાકી • પ્રેક્ટિસ માટે"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textMuted
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPyqPickerDialog = false }) { Text("બંધ કરો") }
            }
        )
    }
}

@Composable
private fun OcrPagePreviewCard(
    pageIndex: Int,
    totalPages: Int,
    bitmap: Bitmap,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onRemove: () -> Unit
) {
    val ext = LocalUpscColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ext.cardSurface,
        border = BorderStroke(1.dp, ext.cardBorder),
        modifier = Modifier.width(126.dp)
    ) {
        Column(modifier = Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "પૃષ્ઠ ${pageIndex + 1}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                ) {
                    Text(
                        "P${pageIndex + 1}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(28.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "હટાવો", tint = ext.coral, modifier = Modifier.size(16.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = onMoveLeft, enabled = pageIndex > 0, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "આગળ", modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onMoveRight, enabled = pageIndex < totalPages - 1, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "પાછળ", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
fun MainsResultScreen(
    evalId: String,
    state: MainsCloudUiState,
    onBack: () -> Unit,
    onRetry: (String) -> Unit,
    onReattempt: (MainsEvaluationRecord) -> Unit,
    onDelete: (String) -> Unit
) {
    val ext = LocalUpscColors.current
    val record = state.evaluations.find { it.id == evalId }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val parentRecord = remember(record?.parentEvalId, state.evaluations) {
        val pid = record?.parentEvalId.orEmpty()
        if (pid.isNotBlank()) state.evaluations.find { it.id == pid } else null
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "Mains AI મૂલ્યાંકન પરિણામ",
                subtitle = record?.let { "${it.paperType} • ${it.language} • ${it.maxMarks.toInt()} ગુણ" },
                onBack = onBack,
                actions = {
                    if (record != null) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "ડિલીટ કરો", tint = ext.coral)
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (record == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("mains_result_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (record.workStatus != EvaluationWorkStatus.COMPLETED.code) {
                item {
                    val isFailed = record.workStatus == EvaluationWorkStatus.FAILED.code
                    DarkCard(
                        elevated = true,
                        accentBorder = if (isFailed) ext.coral else ext.cyan
                    ) {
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
                                        EvaluationWorkStatus.QUEUED.code -> "મૂલ્યાંકન કતારમાં છે..."
                                        EvaluationWorkStatus.EXTRACTING.code -> "ટેક્સ્ટ વાંચી રહ્યું છે..."
                                        EvaluationWorkStatus.EVALUATING.code -> "Gemini AI Structure, Content & Keywords નું મૂલ્યાંકન કરી રહ્યું છે..."
                                        else -> "મૂલ્યાંકન નિષ્ફળ ગયું"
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
                                Text("ફરી પ્રયાસ કરો (Retry)")
                            }
                        }
                    }
                }
            }

            item {
                MainsEvaluationFullFeedbackStack(
                    record = record,
                    parentRecord = parentRecord
                )
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onReattempt(record) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("reattempt_mains_btn")
                    ) {
                        Icon(Icons.Default.Replay, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("ફરી પ્રયાસ કરો")
                    }
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.coral),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("ડિલીટ કરો")
                    }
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
                                    "${item.paperType} • ${item.language} • ${item.maxMarks.toInt()} ગુણ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.cyan
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    when (item.workStatus) {
                                        EvaluationWorkStatus.COMPLETED.code -> {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ext.emerald, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                "${item.scaledMarks}/${item.maxMarks.toInt()} (${item.scoreOutOf100}%)",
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
