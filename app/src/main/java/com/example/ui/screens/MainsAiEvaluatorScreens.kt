package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.mains.AnswerLanguage
import com.example.data.mains.DEFAULT_DAILY_AI_LIMIT
import com.example.data.mains.EvaluationWorkStatus
import com.example.data.mains.InlineAnnotation
import com.example.data.mains.MainsEvaluationRecord
import com.example.data.mains.MainsPaperType
import com.example.data.mains.MainsScoringMath
import com.example.data.mains.SectionFeedback
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DarkCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.MainsCloudUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainsEvaluatorScreen(
    state: MainsCloudUiState,
    initialPaper: String = "GS2",
    initialQuestion: String = "",
    initialTopic: String = "",
    initialMarks: Double = 15.0,
    initialWordLimit: Int = 250,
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
    onSubmitEvaluation: (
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
        onQueued: (String) -> Unit
    ) -> Unit,
    onOpenResult: (String) -> Unit,
    onOpenHistory: () -> Unit
) {
    val ext = LocalUpscColors.current
    val initialPaperEnum = remember(initialPaper) {
        MainsPaperType.entries.find { it.code.equals(initialPaper, true) } ?: MainsPaperType.GS2
    }
    var selectedPaper by remember(initialPaperEnum) { mutableStateOf(initialPaperEnum) }
    var questionText by remember(initialQuestion) { mutableStateOf(initialQuestion) }
    var topicTag by remember(initialTopic) { mutableStateOf(initialTopic) }
    var marksText by remember(initialMarks) { mutableStateOf(initialMarks.toInt().toString()) }
    var wordLimitText by remember(initialWordLimit) { mutableStateOf(initialWordLimit.toString()) }
    var inputMode by remember { mutableStateOf("TYPED") } // TYPED, IMAGE_OCR
    var typedAnswer by remember { mutableStateOf("") }
    var selectedLangOverride by remember { mutableStateOf<AnswerLanguage?>(null) }

    val activeAnswer = if (inputMode == "TYPED") typedAnswer else state.ocrExtractedText
    val wordCount = remember(activeAnswer) { MainsScoringMath.countWords(activeAnswer) }
    val detectedLang = remember(activeAnswer, selectedLangOverride) {
        selectedLangOverride ?: MainsScoringMath.detectAnswerLanguage(activeAnswer)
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

    val parentEval = remember(parentEvalId, state.evaluations) {
        if (parentEvalId.isNotBlank()) state.evaluations.find { it.id == parentEvalId } else null
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "AI Mains જવાબ મૂલ્યાંકન",
                subtitle = "UPSC રુબ્રિક • OCR • GU / HI / EN",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenHistory, modifier = Modifier.testTag("open_mains_history_btn")) {
                        Icon(Icons.Default.History, contentDescription = "મૂલ્યાંકન ઇતિહાસ", tint = ext.cyan)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("mains_ai_evaluator_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Quota & Disclaimer Banner
            item {
                val used = state.profile?.dailyAiUsedCount ?: 0
                val limit = state.profile?.dailyAiLimit ?: DEFAULT_DAILY_AI_LIMIT
                DarkCard(elevated = true, accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "દૈનિક AI ઉપયોગ: $used / $limit",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (used >= limit) ext.coral else ext.emerald,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "AI અંદાજિત સ્કોર — આ સત્તાવાર UPSC સ્કોર નથી.",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                        FilterPill(
                            label = "ઇતિહાસ (${state.evaluations.size})",
                            selected = false,
                            onClick = onOpenHistory
                        )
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

            // Paper, Marks, Word Limit, Language
            item {
                DarkCard {
                    Text("૧. પેપર અને પ્રશ્ન માપદંડ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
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
                                    if (initialQuestion.isBlank()) {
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

            // Input Mode Switch: Typed vs Handwritten Photo/PDF OCR
            item {
                DarkCard {
                    Text("૨. જવાબ આપો (ટાઇપ અથવા ફોટો/PDF OCR)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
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
                            label = { Text("તમારો Mains જવાબ અહીં લખો (ગુજરાતી / હિન્દી / English)") },
                            minLines = 7,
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
                                Text("પસંદ કરેલ પૃષ્ઠો (${state.ocrPages.size}/10) — ક્રમ બદલો:", style = MaterialTheme.typography.labelMedium)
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
                                            "${state.ocrUnclearCount} શબ્દો અસ્પષ્ટ ([unclear]) છે — કૃપા કરીને મૂલ્યાંકન પહેલા તપાસો અને સુધારો.",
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
                    val targetWords = wordLimitText.toIntOrNull() ?: 250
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
                }
            }

            state.errorMessage?.let { msg ->
                item {
                    DarkCard(accentBorder = ext.coral) {
                        Text(msg, color = ext.coral, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            item {
                val maxMarks = (marksText.toDoubleOrNull() ?: 15.0).coerceIn(1.0, 250.0)
                val wordLimit = (wordLimitText.toIntOrNull() ?: 250).coerceIn(50, 2500)
                Button(
                    onClick = {
                        onSubmitEvaluation(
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
                            pyqId
                        ) { evalId ->
                            onOpenResult(evalId)
                        }
                    },
                    enabled = questionText.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("submit_mains_eval_btn")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("મૂલ્યાંકન શરૂ કરો (AI Evaluate)", fontWeight = FontWeight.Bold)
                }
            }
        }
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

@OptIn(ExperimentalLayoutApi::class)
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
    var selectedAnnotation by remember { mutableStateOf<InlineAnnotation?>(null) }

    val rubricItems = remember(record?.rubricJson) {
        record?.let { MainsScoringMath.decodeRubric(it.rubricJson) }.orEmpty()
    }
    val intro = remember(record?.introJson) {
        record?.let { MainsScoringMath.decodeSection(it.introJson) } ?: SectionFeedback()
    }
    val body = remember(record?.bodyJson) {
        record?.let { MainsScoringMath.decodeSection(it.bodyJson) } ?: SectionFeedback()
    }
    val conclusion = remember(record?.conclusionJson) {
        record?.let { MainsScoringMath.decodeSection(it.conclusionJson) } ?: SectionFeedback()
    }
    val annotations = remember(record?.annotationsJson, record?.answerText) {
        val raw = record?.let { MainsScoringMath.decodeAnnotations(it.annotationsJson) }.orEmpty()
        record?.let { MainsScoringMath.filterValidAnnotations(raw, it.answerText) }.orEmpty()
    }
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
            // Work Status / In-Progress / Failed Card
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
                                        EvaluationWorkStatus.EVALUATING.code -> "Gemini AI UPSC રુબ્રિક મુજબ મૂલ્યાંકન કરી રહ્યું છે..."
                                        else -> "મૂલ્યાંકન નિષ્ફળ ગયું"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (record.errorMessage.isNotBlank()) {
                                    Text(record.errorMessage, style = MaterialTheme.typography.bodySmall, color = ext.coral)
                                } else if (!isFailed) {
                                    Text(
                                        "તમે એપ બંધ કરો તો પણ બેકગ્રાઉન્ડમાં મૂલ્યાંકન પૂર્ણ થશે.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.textMuted
                                    )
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

            // Prominent Disclaimer + Score Summary
            item {
                DarkCard(elevated = true, accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)) {
                    Surface(
                        color = ext.gold.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "AI estimate, not an official UPSC score • પ્રોમ્પ્ટ ${record.promptVersion}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.gold,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(record.questionText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("રુબ્રિક સ્કોર", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                                Text(
                                    "${record.scoreOutOf100} / 100",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Surface(
                            color = ext.emerald.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("સ્કેલ્ડ ગુણ", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                                Text(
                                    "${record.scaledMarks} / ${record.maxMarks.toInt()}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = ext.emerald,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                    if (record.summaryVerdict.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(record.summaryVerdict, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (parentRecord != null) {
                        val delta = (record.scoreOutOf100 - parentRecord.scoreOutOf100)
                        val sign = if (delta >= 0) "+" else ""
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "અગાઉના પ્રયાસની સરખામણીમાં: $sign${"%.1f".format(delta)} / 100 (${parentRecord.scoreOutOf100} → ${record.scoreOutOf100})",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (delta >= 0) ext.emerald else ext.coral,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Question Demand Coverage
            if (record.demandAnswered.isNotEmpty() || record.demandMissed.isNotEmpty()) {
                item {
                    DarkCard {
                        Text("પ્રશ્નની માંગની પૂર્તતા (Demand Coverage)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (record.demandAnswered.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text("પૂર્ણ કરેલા મુદ્દા:", style = MaterialTheme.typography.labelMedium, color = ext.emerald)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                record.demandAnswered.forEach { d ->
                                    Surface(color = ext.emerald.copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp)) {
                                        Text("✓ $d", style = MaterialTheme.typography.labelSmall, color = ext.emerald, modifier = Modifier.padding(8.dp, 4.dp))
                                    }
                                }
                            }
                        }
                        if (record.demandMissed.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("છૂટી ગયેલા મુદ્દા:", style = MaterialTheme.typography.labelMedium, color = ext.coral)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                record.demandMissed.forEach { d ->
                                    Surface(color = ext.coral.copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp)) {
                                        Text("✗ $d", style = MaterialTheme.typography.labelSmall, color = ext.coral, modifier = Modifier.padding(8.dp, 4.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Rubric Breakdown
            if (rubricItems.isNotEmpty()) {
                item {
                    DarkCard {
                        Text("વિગતવાર UPSC રુબ્રિક સ્કોર (100 માંથી)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        rubricItems.forEach { item ->
                            val ratio = (item.score / item.maxScore.coerceAtLeast(1)).toFloat().coerceIn(0f, 1f)
                            Column(modifier = Modifier.padding(vertical = 5.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(item.criterion, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                    Text("${item.score} / ${item.maxScore}", style = MaterialTheme.typography.labelLarge, color = ext.cyan, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                                    color = ext.cyan
                                )
                                if (item.reason.isNotBlank()) {
                                    Spacer(Modifier.height(3.dp))
                                    Text(item.reason, style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
                                }
                            }
                        }
                    }
                }
            }

            // Intro / Body / Conclusion Feedback
            if (record.workStatus == EvaluationWorkStatus.COMPLETED.code) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionFeedbackCard("૧. પ્રસ્તાવના (Introduction)", intro)
                        SectionFeedbackCard("૨. મુખ્ય ભાગ (Body)", body)
                        SectionFeedbackCard("૩. નિષ્કર્ષ (Conclusion)", conclusion)
                    }
                }
            }

            // Verified Inline Annotations over Student Answer
            if (record.answerText.isNotBlank()) {
                item {
                    DarkCard {
                        Text("તમારો જવાબ & ઇનલાઇન ટિપ્પણીઓ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        val annotatedText = buildAnnotatedString {
                            append(record.answerText)
                            annotations.forEach { ann ->
                                val idx = record.answerText.indexOf(ann.quote, ignoreCase = true)
                                if (idx >= 0) {
                                    val color = when (ann.type) {
                                        "STRENGTH" -> ext.emerald
                                        "WEAKNESS" -> ext.coral
                                        "FACT_CHECK" -> ext.gold
                                        else -> ext.cyan
                                    }
                                    addStyle(
                                        SpanStyle(
                                            background = color.copy(alpha = 0.25f),
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        idx,
                                        (idx + ann.quote.length).coerceAtMost(record.answerText.length)
                                    )
                                }
                            }
                        }
                        Text(annotatedText, style = MaterialTheme.typography.bodyMedium)

                        if (annotations.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text("ટિપ્પણી જોવા મુદ્દા પર ટૅપ કરો:", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                            Spacer(Modifier.height(6.dp))
                            annotations.forEach { ann ->
                                val color = when (ann.type) {
                                    "STRENGTH" -> ext.emerald
                                    "WEAKNESS" -> ext.coral
                                    "FACT_CHECK" -> ext.gold
                                    else -> ext.cyan
                                }
                                Surface(
                                    onClick = { selectedAnnotation = if (selectedAnnotation == ann) null else ann },
                                    color = color.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("\"${ann.quote}\"", style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.Bold)
                                        Text(ann.comment, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Doubtful Claims
            if (record.doubtfulClaims.isNotEmpty()) {
                item {
                    DarkCard(accentBorder = ext.gold.copy(alpha = 0.65f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = ext.gold)
                            Spacer(Modifier.width(8.dp))
                            Text("ચકાસવા લાયક દાવાઓ / તથ્યો (Doubtful Claims)", style = MaterialTheme.typography.titleSmall, color = ext.gold, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(6.dp))
                        record.doubtfulClaims.forEach { claim ->
                            Text("• $claim", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp))
                        }
                    }
                }
            }

            // Strengths, Gaps, Top 3 Improvements
            if (record.strengths.isNotEmpty() || record.gaps.isNotEmpty() || record.topImprovements.isNotEmpty()) {
                item {
                    DarkCard {
                        if (record.strengths.isNotEmpty()) {
                            Text("સકારાત્મક બાબતો (Strengths)", style = MaterialTheme.typography.labelLarge, color = ext.emerald, fontWeight = FontWeight.Bold)
                            record.strengths.forEach { Text("✓ $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
                            Spacer(Modifier.height(8.dp))
                        }
                        if (record.gaps.isNotEmpty()) {
                            Text("ખામીઓ (Gaps)", style = MaterialTheme.typography.labelLarge, color = ext.coral, fontWeight = FontWeight.Bold)
                            record.gaps.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
                            Spacer(Modifier.height(8.dp))
                        }
                        if (record.topImprovements.isNotEmpty()) {
                            Text("ટોચના ૩ સુધારા (Top 3 Improvements)", style = MaterialTheme.typography.labelLarge, color = ext.cyan, fontWeight = FontWeight.Bold)
                            record.topImprovements.forEachIndexed { idx, imp ->
                                Text("${idx + 1}. $imp", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp))
                            }
                        }
                    }
                }
            }

            // Model Answer
            if (record.modelAnswer.isNotBlank()) {
                item {
                    val modelWords = MainsScoringMath.countWords(record.modelAnswer)
                    DarkCard(accentBorder = ext.emerald.copy(alpha = 0.45f)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("AI મોડેલ જવાબ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = ext.emerald)
                            Text("$modelWords શબ્દો (AI-generated)", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(record.modelAnswer, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // Actions
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onReattempt(record) },
                        modifier = Modifier.weight(1f).testTag("reattempt_mains_btn")
                    ) {
                        Icon(Icons.Default.Replay, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("ફરી પ્રયાસ કરો")
                    }
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.coral),
                        modifier = Modifier.weight(1f)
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
private fun SectionFeedbackCard(title: String, section: SectionFeedback) {
    val ext = LocalUpscColors.current
    DarkCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("${section.score} / ${section.maxScore}", style = MaterialTheme.typography.labelLarge, color = ext.cyan, fontWeight = FontWeight.Bold)
        }
        if (section.feedback.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(section.feedback, style = MaterialTheme.typography.bodySmall)
        }
        if (section.suggestedRewrite.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Surface(
                color = ext.emerald.copy(alpha = 0.1f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("સુધારેલ લખાણ (Suggested Rewrite):", style = MaterialTheme.typography.labelSmall, color = ext.emerald, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(section.suggestedRewrite, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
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
