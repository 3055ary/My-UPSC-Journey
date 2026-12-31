package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.mains.DEFAULT_DAILY_AI_LIMIT
import com.example.data.mains.EvaluationExamType
import com.example.data.mains.EvaluationScope
import com.example.data.mains.EvaluationSetupConfig
import com.example.data.mains.MainsAnnotatedSheetRenderer
import com.example.data.mains.MainsEvaluationRecord
import com.example.data.mains.AnswerAnalysisSummary
import com.example.data.mains.AspectReview
import com.example.data.mains.MainsPaperType
import com.example.data.mains.MainsScoringMath
import com.example.data.mains.MainsVisionOcrService
import com.example.data.mains.PaperCategory
import com.example.data.mains.TopperCopyInsights
import com.example.data.mains.ScriptLanguageOption
import com.example.ui.theme.fontFamilyForScript
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Warm ivory/teal/terracotta editorial palette matching the Likho Evaluation screenshots.
 */
object LikhoPalette {
    val PaperBg = Color(0xFFFAF6EE)
    val CardWhite = Color(0xFFFFFFFF)
    val CardWarm = Color(0xFFFDF8EE)
    val CardBorder = Color(0xFFE7DEC9)
    val Divider = Color(0xFFEBE4D4)
    val Teal = Color(0xFF5F9EA0)
    val TealSoft = Color(0xFFE2EFEE)
    val TealBorder = Color(0xFF6DA8AA)
    val DeepTeal = Color(0xFF0A756D)
    val BrownBtn = Color(0xFFA04A0D)
    val ScoreBrown = Color(0xFF7B4A21)
    val DarkNavy = Color(0xFF0B1325)
    val DarkNavyInner = Color(0xFF131D36)
    val Gold = Color(0xFFF1C44C)
    val GoldBorder = Color(0xFF8C6B28)
    val Ink = Color(0xFF232524)
    val Muted = Color(0xFF6E6759)
    val LabelBrown = Color(0xFF7C664A)
    val AmberBg = Color(0xFFFDF4E5)
    val AmberText = Color(0xFFB45309)
    val AmberBorder = Color(0xFFEBD3AC)
    val GreenBg = Color(0xFFEAF7EE)
    val GreenText = Color(0xFF1B7A43)
}

private val OPTIONAL_SUBJECT_SUGGESTIONS = listOf(
    "Sociology", "Geography", "PSIR", "History", "Gujarati Lit.", "Anthropology", "Pub. Admin."
)

@Composable
fun EvaluationStep1PaperSettingsView(
    config: EvaluationSetupConfig,
    isSignedIn: Boolean,
    quotaUsed: Int,
    quotaLimit: Int,
    onConfigChange: (EvaluationSetupConfig) -> Unit,
    onContinueToUpload: () -> Unit,
    modifier: Modifier = Modifier
) {
    var examDropdownExpanded by remember { mutableStateOf(false) }
    var otherLangExpanded by remember { mutableStateOf(false) }

    val availableGsPapers = remember(config.examType) {
        if (config.examType == EvaluationExamType.GPSC) {
            listOf(MainsPaperType.GS1, MainsPaperType.GS2, MainsPaperType.GS3)
        } else {
            listOf(MainsPaperType.GS1, MainsPaperType.GS2, MainsPaperType.GS3, MainsPaperType.GS4)
        }
    }

    val safeSelectedPaper = when {
        config.paperCategory == PaperCategory.LANGUAGE ->
            if (config.paperType == MainsPaperType.LANG_EN || config.paperType == MainsPaperType.LANG_GU) {
                config.paperType
            } else {
                MainsPaperType.LANG_GU
            }
        config.paperType in availableGsPapers -> config.paperType
        else -> availableGsPapers.first()
    }
    val effectiveConfig = config.copy(paperType = safeSelectedPaper)
    val remainingQuota = (quotaLimit - quotaUsed).coerceAtLeast(0)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LikhoPalette.PaperBg)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("likho_step1_settings"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Title + Quota Pill
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Start a New Answer Evaluation",
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 23.sp,
                color = LikhoPalette.Ink,
                textAlign = TextAlign.Center
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = LikhoPalette.CardWhite,
                border = BorderStroke(1.dp, LikhoPalette.CardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.WorkspacePremium,
                        contentDescription = null,
                        tint = LikhoPalette.Teal,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            com.example.data.mains.UNLIMITED_AI_EVALUATIONS && isSignedIn ->
                                "Unlimited AI Evaluations (∞)"
                            com.example.data.mains.UNLIMITED_AI_EVALUATIONS ->
                                "Unlimited AI Evaluations • Offline Safe"
                            isSignedIn ->
                                "$remainingQuota Evaluations Left ($quotaUsed/${quotaLimit.coerceAtLeast(DEFAULT_DAILY_AI_LIMIT)})"
                            else ->
                                "Direct AI Evaluation • Offline Safe"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = LikhoPalette.DeepTeal,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Select Exam Dropdown
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.School, contentDescription = null, tint = LikhoPalette.Teal, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    "SELECT EXAM",
                    style = MaterialTheme.typography.labelSmall,
                    color = LikhoPalette.LabelBrown,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
            }
            Box(modifier = Modifier.fillMaxWidth(0.72f)) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { examDropdownExpanded = true }
                        .testTag("likho_exam_dropdown"),
                    shape = RoundedCornerShape(14.dp),
                    color = LikhoPalette.CardWhite,
                    border = BorderStroke(1.dp, LikhoPalette.CardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(Modifier.width(18.dp))
                        Text(
                            effectiveConfig.examType.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = LikhoPalette.Ink
                        )
                        Icon(Icons.Default.ArrowDropDown, contentDescription = "Select exam", tint = LikhoPalette.Teal)
                    }
                }
                DropdownMenu(
                    expanded = examDropdownExpanded,
                    onDismissRequest = { examDropdownExpanded = false }
                ) {
                    EvaluationExamType.entries.forEach { exam ->
                        DropdownMenuItem(
                            text = { Text(exam.label, fontWeight = FontWeight.SemiBold) },
                            onClick = {
                                examDropdownExpanded = false
                                onConfigChange(effectiveConfig.copy(examType = exam))
                            }
                        )
                    }
                }
            }
        }

        // 1. Select Paper Category
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StepSectionHeader(
                icon = Icons.AutoMirrored.Filled.MenuBook,
                text = "1. SELECT ${effectiveConfig.examType.label} PAPER CATEGORY"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LikhoSelectCard(
                    label = "General Studies",
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    selected = effectiveConfig.paperCategory == PaperCategory.GS,
                    onClick = { onConfigChange(effectiveConfig.copy(paperCategory = PaperCategory.GS)) },
                    modifier = Modifier.weight(1f)
                )
                LikhoSelectCard(
                    label = "Essay",
                    icon = Icons.Default.Description,
                    selected = effectiveConfig.paperCategory == PaperCategory.ESSAY,
                    onClick = { onConfigChange(effectiveConfig.copy(paperCategory = PaperCategory.ESSAY)) },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LikhoSelectCard(
                    label = "Optional",
                    icon = Icons.Default.Layers,
                    selected = effectiveConfig.paperCategory == PaperCategory.OPTIONAL,
                    onClick = { onConfigChange(effectiveConfig.copy(paperCategory = PaperCategory.OPTIONAL)) },
                    modifier = Modifier.weight(1f)
                )
                LikhoSelectCard(
                    label = "Language",
                    icon = Icons.Default.Translate,
                    selected = effectiveConfig.paperCategory == PaperCategory.LANGUAGE,
                    onClick = {
                        val keepLangPaper = if (
                            effectiveConfig.paperType == MainsPaperType.LANG_EN ||
                            effectiveConfig.paperType == MainsPaperType.LANG_GU
                        ) {
                            effectiveConfig.paperType
                        } else {
                            MainsPaperType.LANG_GU
                        }
                        onConfigChange(
                            effectiveConfig.copy(
                                paperCategory = PaperCategory.LANGUAGE,
                                paperType = keepLangPaper,
                                languageCode = if (keepLangPaper == MainsPaperType.LANG_EN) "EN" else "GU"
                            )
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        HorizontalDivider(color = LikhoPalette.Divider)

        // 2. Select Specific Paper
        when (effectiveConfig.paperCategory) {
            PaperCategory.GS -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StepSectionHeader(
                        icon = Icons.Default.School,
                        text = "2. SELECT GENERAL STUDIES PAPER"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        availableGsPapers.take(2).forEach { paper ->
                            LikhoPaperPillCard(
                                label = "GS Paper ${paper.code.removePrefix("GS")}",
                                selected = effectiveConfig.paperType == paper,
                                onClick = { onConfigChange(effectiveConfig.copy(paperType = paper)) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (availableGsPapers.size > 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableGsPapers.drop(2).forEach { paper ->
                                LikhoPaperPillCard(
                                    label = "GS Paper ${paper.code.removePrefix("GS")}",
                                    selected = effectiveConfig.paperType == paper,
                                    onClick = { onConfigChange(effectiveConfig.copy(paperType = paper)) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (availableGsPapers.size == 3) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            PaperCategory.ESSAY -> {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = LikhoPalette.TealSoft,
                    border = BorderStroke(1.dp, LikhoPalette.TealBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, tint = LikhoPalette.DeepTeal)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Essay Paper (નિબંધ)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = LikhoPalette.DeepTeal)
                            Text("Default: 125 Marks • ~1000 words • Multi-dimensional PESTEL evaluation", style = MaterialTheme.typography.labelSmall, color = LikhoPalette.Muted)
                        }
                    }
                }
            }
            PaperCategory.LANGUAGE -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StepSectionHeader(
                        icon = Icons.Default.Translate,
                        text = "2. SELECT LANGUAGE PAPER"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LikhoPaperPillCard(
                            label = "Paper B • English",
                            selected = effectiveConfig.paperType == MainsPaperType.LANG_EN,
                            onClick = {
                                onConfigChange(
                                    effectiveConfig.copy(
                                        paperType = MainsPaperType.LANG_EN,
                                        languageCode = "EN"
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        LikhoPaperPillCard(
                            label = "Paper A • ગુજરાતી",
                            selected = effectiveConfig.paperType == MainsPaperType.LANG_GU,
                            onClick = {
                                onConfigChange(
                                    effectiveConfig.copy(
                                        paperType = MainsPaperType.LANG_GU,
                                        languageCode = "GU"
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    val langPaperName =
                        if (effectiveConfig.paperType == MainsPaperType.LANG_EN) "English" else "ગુજરાતી"
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = LikhoPalette.TealSoft,
                        border = BorderStroke(1.dp, LikhoPalette.TealBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Translate, contentDescription = null, tint = LikhoPalette.DeepTeal)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    "ભાષા પ્રમાણે ચકાસણે: $langPaperName",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = LikhoPalette.DeepTeal
                                )
                                Text(
                                    "વ્યાકરણ, જોડણી, શબ્દભંડોળ, અભિવ્યક્તિ અને પ્રસ્તુતિ — આખું મૂલ્યાંકન, ફીડબેક અને મોડલ આન્સર $langPaperName ભાષામાં જ થશે.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LikhoPalette.Muted
                                )
                            }
                        }
                    }
                }
            }
            PaperCategory.OPTIONAL -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StepSectionHeader(icon = Icons.Default.Layers, text = "2. ENTER OPTIONAL SUBJECT")
                    OutlinedTextField(
                        value = effectiveConfig.optionalSubject,
                        onValueChange = { onConfigChange(effectiveConfig.copy(optionalSubject = it)) },
                        label = { Text("Optional Subject (e.g. Sociology, History)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OPTIONAL_SUBJECT_SUGGESTIONS.forEach { subj ->
                            val selected = effectiveConfig.optionalSubject.equals(subj, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) LikhoPalette.Teal else LikhoPalette.CardWhite,
                                border = BorderStroke(1.dp, if (selected) LikhoPalette.Teal else LikhoPalette.CardBorder),
                                modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                                    onConfigChange(effectiveConfig.copy(optionalSubject = subj))
                                }
                            ) {
                                Text(
                                    subj,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) Color.White else LikhoPalette.Ink,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = LikhoPalette.Divider)

        // 3. Select Evaluation Scope
        val scopeHeadingPaper = when (effectiveConfig.paperCategory) {
            PaperCategory.ESSAY -> "ESSAY"
            PaperCategory.OPTIONAL -> effectiveConfig.optionalSubject.ifBlank { "OPTIONAL" }.uppercase()
            PaperCategory.GS -> "GS PAPER ${effectiveConfig.paperType.code.removePrefix("GS")}"
            PaperCategory.LANGUAGE ->
                if (effectiveConfig.paperType == MainsPaperType.LANG_EN) "LANGUAGE B (EN)" else "LANGUAGE A (GU)"
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StepSectionHeader(
                icon = Icons.Default.AutoAwesome,
                text = "3. SELECT EVALUATION SCOPE ($scopeHeadingPaper):"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EvaluationScope.entries.forEach { scope ->
                    LikhoPaperPillCard(
                        label = scope.label,
                        selected = effectiveConfig.scope == scope,
                        onClick = { onConfigChange(effectiveConfig.copy(scope = scope)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        HorizontalDivider(color = LikhoPalette.Divider)

        // 4. Select Language of the Answer (15 OCR Languages)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StepSectionHeader(
                    icon = Icons.Default.Translate,
                    text = "4. SELECT LANGUAGE OF THE ANSWER",
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = LikhoPalette.CardWhite,
                    border = BorderStroke(1.dp, LikhoPalette.CardBorder)
                ) {
                    Text(
                        "Native OCR",
                        style = MaterialTheme.typography.labelSmall,
                        color = LikhoPalette.Ink,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            val selectedOpt = effectiveConfig.languageOption
            val isOtherSelected = !selectedOpt.isPrimary

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LikhoLanguageCard(
                    title = "English",
                    subtitle = "English",
                    selected = selectedOpt.code == "EN",
                    onClick = { onConfigChange(effectiveConfig.copy(languageCode = "EN")) },
                    modifier = Modifier.weight(1f)
                )
                LikhoLanguageCard(
                    title = "Hindi",
                    subtitle = "हिन्दी",
                    selected = selectedOpt.code == "HI",
                    onClick = { onConfigChange(effectiveConfig.copy(languageCode = "HI")) },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LikhoLanguageCard(
                    title = "Gujarati",
                    subtitle = "ગુજરાતી",
                    selected = selectedOpt.code == "GU",
                    onClick = { onConfigChange(effectiveConfig.copy(languageCode = "GU")) },
                    modifier = Modifier.weight(1f)
                )
                Box(modifier = Modifier.weight(1f)) {
                    LikhoLanguageCard(
                        title = if (isOtherSelected) selectedOpt.englishName else "Other Languages",
                        subtitle = if (isOtherSelected) selectedOpt.nativeLabel else "12 More Languages",
                        selected = isOtherSelected,
                        showDropdownArrow = true,
                        onClick = { otherLangExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(
                        expanded = otherLangExpanded,
                        onDismissRequest = { otherLangExpanded = false }
                    ) {
                        ScriptLanguageOption.OTHERS.forEach { lang ->
                            DropdownMenuItem(
                                text = { Text("${lang.englishName} (${lang.nativeLabel})") },
                                onClick = {
                                    otherLangExpanded = false
                                    onConfigChange(effectiveConfig.copy(languageCode = lang.code))
                                }
                            )
                        }
                    }
                }
            }
        }

        // Bottom Continue CTA
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Button(
                onClick = { onContinueToUpload() },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LikhoPalette.Teal,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                modifier = Modifier.testTag("likho_continue_to_upload_btn")
            ) {
                Text(
                    "Continue to Upload Scripts",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun StepSectionHeader(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = LikhoPalette.Teal, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = LikhoPalette.LabelBrown,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LikhoSelectCard(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(78.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) LikhoPalette.TealSoft else LikhoPalette.CardWhite,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) LikhoPalette.TealBorder else LikhoPalette.CardBorder
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (selected) {
                SelectedCheckBadge(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) LikhoPalette.Teal else LikhoPalette.LabelBrown,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) LikhoPalette.DeepTeal else LikhoPalette.Ink,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun LikhoPaperPillCard(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) LikhoPalette.TealSoft else LikhoPalette.CardWhite,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) LikhoPalette.TealBorder else LikhoPalette.CardBorder
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (selected) {
                SelectedCheckBadge(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) LikhoPalette.Teal else LikhoPalette.Ink,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 8.dp)
            )
        }
    }
}

@Composable
private fun LikhoLanguageCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDropdownArrow: Boolean = false
) {
    Surface(
        modifier = modifier
            .height(74.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) LikhoPalette.TealSoft else LikhoPalette.CardWhite,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) LikhoPalette.TealBorder else LikhoPalette.CardBorder
        )
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (selected) LikhoPalette.Teal.copy(alpha = 0.2f) else Color(0xFFF3EFE6),
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                Text(
                    "OCR",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) LikhoPalette.DeepTeal else LikhoPalette.Muted,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
            if (selected) {
                SelectedCheckBadge(modifier = Modifier.align(Alignment.TopEnd))
            } else if (showDropdownArrow) {
                Icon(
                    Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    tint = LikhoPalette.Muted,
                    modifier = Modifier.align(Alignment.TopEnd).size(18.dp)
                )
            }
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = LikhoPalette.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontFamily = fontFamilyForScript(subtitle),
                    fontSize = 11.sp,
                    color = LikhoPalette.Muted,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SelectedCheckBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(16.dp)
            .clip(CircleShape)
            .background(LikhoPalette.Teal),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Default.CheckCircle,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
fun EvaluationStep2UploadScriptsView(
    config: EvaluationSetupConfig,
    uploadedPages: List<Bitmap>,
    inputMode: String, // "HANDWRITTEN" or "TYPED"
    typedAnswer: String,
    questionText: String,
    topicTag: String,
    marksText: String,
    wordLimitText: String,
    elapsedSeconds: Int,
    timerRunning: Boolean,
    isEvaluating: Boolean,
    evaluatingStatusText: String,
    errorMessage: String?,
    onBackToSettings: () -> Unit,
    onPickImages: () -> Unit,
    onPickPdf: () -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onRemovePage: (Int) -> Unit,
    onClearPages: () -> Unit,
    onStudyTopperCopy: () -> Unit,
    isStudyingTopper: Boolean,
    topperProgress: String?,
    topperInsights: TopperCopyInsights?,
    topperError: String?,
    onToggleInputMode: (String) -> Unit,
    onTypedAnswerChange: (String) -> Unit,
    onQuestionChange: (String) -> Unit,
    onTopicChange: (String) -> Unit,
    onMarksChange: (String) -> Unit,
    onWordLimitChange: (String) -> Unit,
    onOpenPyqPicker: () -> Unit,
    onToggleTimer: () -> Unit,
    onResetTimer: () -> Unit,
    onSubmitEvaluation: () -> Unit,
    hasDirectApiKey: Boolean = false,
    onOpenApiKeyDialog: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showOptionalDetails by remember(questionText, inputMode) {
        mutableStateOf(questionText.isNotBlank() || inputMode == "TYPED")
    }
    var zoomPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val canSubmit = if (inputMode == "TYPED") {
        questionText.isNotBlank() && MainsScoringMath.countWords(typedAnswer) >= 5 && !isEvaluating
    } else {
        uploadedPages.isNotEmpty() && !isEvaluating
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LikhoPalette.PaperBg)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("likho_step2_upload"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Row: Back to Paper Settings + Context Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onBackToSettings() }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = LikhoPalette.Ink,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "Back to Paper Settings",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = LikhoPalette.Ink
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = LikhoPalette.TealSoft,
                border = BorderStroke(1.dp, LikhoPalette.TealBorder.copy(alpha = 0.45f))
            ) {
                Text(
                    config.contextBadge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = LikhoPalette.Teal,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        // Title
        Text(
            text = "Submit Handwritten Answer Sheets",
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            color = LikhoPalette.Ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        // Two Dashed Upload Cards (matching reference Screenshot_2026_1213_194159.png)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DashedUploadCard(
                title = "Upload Images",
                subtitle = if (uploadedPages.isEmpty()) "JPG / PNG pages" else "${uploadedPages.size} page(s) added",
                icon = Icons.Default.Image,
                iconBg = LikhoPalette.TealSoft,
                iconTint = LikhoPalette.Teal,
                onClick = {
                    onToggleInputMode("HANDWRITTEN")
                    onPickImages()
                },
                modifier = Modifier.weight(1f).testTag("pick_ocr_images_btn")
            )
            DashedUploadCard(
                title = "Upload PDF File",
                subtitle = "(Max. 50 MB)",
                icon = Icons.Default.Description,
                iconBg = Color(0xFFF3ECE1),
                iconTint = LikhoPalette.ScoreBrown,
                onClick = {
                    onToggleInputMode("HANDWRITTEN")
                    onPickPdf()
                },
                modifier = Modifier.weight(1f).testTag("pick_ocr_pdf_btn")
            )
        }

        // 🏆 Topper copy study — extracted benchmark upgrades all future evaluations
        Surface(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "🏆 ટોપર કોપી અધ્યયન (વૈકલ્પિક)",
                        style = MaterialTheme.typography.titleSmall,
                        color = LikhoPalette.Ink,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onStudyTopperCopy, enabled = !isStudyingTopper) {
                        Text(
                            if (isStudyingTopper) "અધ્યયન ચાલુ..." else "📷 ફોટા પસંદ કરો",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                if (isStudyingTopper && !topperProgress.isNullOrBlank()) {
                    Text(
                        "⏳ $topperProgress",
                        style = MaterialTheme.typography.labelMedium,
                        color = LikhoPalette.Muted,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                if (!topperError.isNullOrBlank()) {
                    Text(
                        "⚠ $topperError",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                topperInsights?.let { ins ->
                    Text(
                        ins.summary,
                        style = MaterialTheme.typography.labelLarge,
                        color = LikhoPalette.Ink,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    if (ins.keywords.isNotEmpty()) {
                        Text(
                            "🔑 " + ins.keywords.take(8).joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = LikhoPalette.Muted,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    if (ins.strengths.isNotEmpty()) {
                        Text(
                            "✅ " + ins.strengths.take(3).joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = LikhoPalette.GreenText,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    if (ins.weaknesses.isNotEmpty()) {
                        Text(
                            "⚠ " + ins.weaknesses.take(3).joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    Text(
                        "આ બેન્ચમાર્ક પરથી દરેક નવા મૂલ્યાંકન અને મોડલ આન્સર અપગ્રેડ થશે ✓",
                        style = MaterialTheme.typography.labelSmall,
                        color = LikhoPalette.GreenText,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        }

        // Uploaded Pages Preview Strip
        if (uploadedPages.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = LikhoPalette.CardWhite,
                border = BorderStroke(1.dp, LikhoPalette.CardBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Uploaded Sheets (${uploadedPages.size}/${MainsVisionOcrService.MAX_PAGES_PER_UPLOAD}) • Tap to zoom",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = LikhoPalette.Ink
                        )
                        TextButton(onClick = onClearPages, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text("Clear", color = LikhoPalette.BrownBtn)
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(uploadedPages) { idx, bmp ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = LikhoPalette.PaperBg,
                                border = BorderStroke(1.dp, LikhoPalette.CardBorder),
                                modifier = Modifier.width(120.dp)
                            ) {
                                Column(modifier = Modifier.padding(6.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(112.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { zoomPreviewBitmap = bmp }
                                    ) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Page ${idx + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Surface(
                                            color = LikhoPalette.DarkNavy.copy(alpha = 0.8f),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
                                        ) {
                                            Text(
                                                "P${idx + 1}",
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onRemovePage(idx) },
                                            modifier = Modifier.align(Alignment.TopEnd).size(26.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        IconButton(onClick = { onMovePage(idx, -1) }, enabled = idx > 0, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Move left", modifier = Modifier.size(15.dp))
                                        }
                                        IconButton(onClick = { onMovePage(idx, 1) }, enabled = idx < uploadedPages.lastIndex, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Move right", modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Optional Toggle: Question Override / Typed Answer / PYQ Loader
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = LikhoPalette.CardWhite,
            border = BorderStroke(1.dp, LikhoPalette.CardBorder)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showOptionalDetails = !showOptionalDetails },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = LikhoPalette.Teal, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Optional: Question / Type Answer / PYQ",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = LikhoPalette.Ink
                        )
                    }
                    Icon(
                        if (showOptionalDetails) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = LikhoPalette.Muted
                    )
                }

                AnimatedVisibility(visible = showOptionalDetails) {
                    Column(
                        modifier = Modifier.padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterPill(
                                label = "Handwritten Sheet",
                                selected = inputMode != "TYPED",
                                onClick = { onToggleInputMode("HANDWRITTEN") },
                                accentColor = LikhoPalette.Teal
                            )
                            FilterPill(
                                label = "Type / Paste Answer",
                                selected = inputMode == "TYPED",
                                onClick = { onToggleInputMode("TYPED") },
                                accentColor = LikhoPalette.Teal
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (inputMode == "TYPED") "Enter question to evaluate:"
                                else "Leave blank to auto-detect from sheet:",
                                style = MaterialTheme.typography.labelSmall,
                                color = LikhoPalette.Muted,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onOpenPyqPicker, modifier = Modifier.testTag("mains_eval_load_pyq_btn")) {
                                Icon(Icons.Default.Quiz, contentDescription = null, modifier = Modifier.size(15.dp), tint = LikhoPalette.DeepTeal)
                                Spacer(Modifier.width(4.dp))
                                Text("Load PYQ", color = LikhoPalette.DeepTeal)
                            }
                        }

                        OutlinedTextField(
                            value = questionText,
                            onValueChange = onQuestionChange,
                            label = { Text(if (inputMode == "TYPED") "Question *" else "Question (optional)") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth().testTag("mains_eval_question_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = topicTag,
                                onValueChange = onTopicChange,
                                label = { Text("Topic") },
                                singleLine = true,
                                modifier = Modifier.weight(1.3f)
                            )
                            OutlinedTextField(
                                value = marksText,
                                onValueChange = { onMarksChange(it.filter(Char::isDigit).take(3)) },
                                label = { Text("Marks") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(0.75f)
                            )
                            OutlinedTextField(
                                value = wordLimitText,
                                onValueChange = { onWordLimitChange(it.filter(Char::isDigit).take(4)) },
                                label = { Text("Words") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(0.85f)
                            )
                        }

                        if (inputMode == "TYPED") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Words: ${MainsScoringMath.countWords(typedAnswer)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LikhoPalette.DeepTeal,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = LikhoPalette.TealSoft
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Timer, contentDescription = null, tint = LikhoPalette.DeepTeal, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "%02d:%02d".format(elapsedSeconds / 60, elapsedSeconds % 60),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = LikhoPalette.DeepTeal
                                        )
                                        IconButton(onClick = onToggleTimer, modifier = Modifier.size(28.dp)) {
                                            Icon(
                                                if (timerRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                tint = LikhoPalette.DeepTeal,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        if (elapsedSeconds > 0) {
                                            IconButton(onClick = onResetTimer, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Default.Refresh, contentDescription = null, tint = LikhoPalette.Muted, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = typedAnswer,
                                onValueChange = onTypedAnswerChange,
                                label = { Text("Write or paste your answer here") },
                                minLines = 6,
                                modifier = Modifier.fillMaxWidth().testTag("mains_eval_typed_answer")
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = LikhoPalette.Divider)

        // Centered Submit for Evaluation Button
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onSubmitEvaluation,
                enabled = canSubmit,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LikhoPalette.Teal,
                    contentColor = Color.White,
                    disabledContainerColor = LikhoPalette.Teal.copy(alpha = 0.42f),
                    disabledContentColor = Color.White.copy(alpha = 0.9f)
                ),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
                modifier = Modifier.testTag("submit_mains_eval_btn")
            ) {
                if (isEvaluating) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Evaluating...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Submit for Evaluation", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                }
            }

            if (isEvaluating && evaluatingStatusText.isNotBlank()) {
                Text(
                    evaluatingStatusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = LikhoPalette.DeepTeal,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                val showApiKeyCta = errorMessage.contains("App Check", ignoreCase = true) ||
                    errorMessage.contains("API Key", ignoreCase = true) ||
                    errorMessage.contains("ટોકન", ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, Color(0xFFFECACA)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            errorMessage,
                            color = Color(0xFFB91C1C),
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (showApiKeyCta) {
                            Button(
                                onClick = onOpenApiKeyDialog,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LikhoPalette.DeepTeal,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("mains_eval_add_api_key_btn")
                            ) {
                                Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (hasDirectApiKey) "Gemini API Key બદલો" else "Gemini API Key ઉમેરો (ત્વરિત ઉકેલ)",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Multilingual Reassurance Note (exact text matching Screenshot_2026_1213_194159.png)
        Text(
            text = "1. Question and Answer in different languages ? Don't worry ! Our AI will evaluate it accurately and gives feedback in the language you have written your answer in.",
            style = MaterialTheme.typography.bodySmall,
            color = LikhoPalette.Ink,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }

    zoomPreviewBitmap?.let { bmp ->
        FullScreenZoomableImageDialog(
            title = "Uploaded Sheet Preview",
            bitmap = bmp,
            onDismiss = { zoomPreviewBitmap = null }
        )
    }
}

@Composable
private fun DashedUploadCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(142.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(LikhoPalette.CardWhite)
            .clickable(onClick = onClick)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRoundRect(
                color = LikhoPalette.CardBorder,
                style = Stroke(
                    width = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                ),
                cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx())
            )
        }
        Column(
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
            }
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = LikhoPalette.Ink,
                textAlign = TextAlign.Center
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = LikhoPalette.Muted,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EvaluationReportView(
    records: List<MainsEvaluationRecord>,
    selectedIndex: Int,
    parentRecord: MainsEvaluationRecord? = null,
    isGeneratingModelAnswer: Boolean = false,
    isExportingPdf: Boolean = false,
    isHardRefreshing: Boolean = false,
    onSelectQuestionIndex: (Int) -> Unit = {},
    onExportEvaluatedPdf: () -> Unit,
    onExportCombinedPdf: () -> Unit,
    onHardRefresh: () -> Unit,
    onFairnessChanged: (evalId: String, vote: String, stars: Int) -> Unit,
    onGenerateModelAnswer: (MainsEvaluationRecord) -> Unit,
    onReattempt: (MainsEvaluationRecord) -> Unit,
    onNewEvaluation: () -> Unit,
    onDeleteRecord: ((String) -> Unit)? = null,
    onCopiedMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val safeIdx = selectedIndex.coerceIn(0, (records.size - 1).coerceAtLeast(0))
    val record = records.getOrNull(safeIdx) ?: return

    var scoreExpanded by remember(record.id) { mutableStateOf(true) }
    var evaluatedCopyExpanded by remember(record.id) { mutableStateOf(true) }
    var detailedRubricExpanded by remember(record.id) { mutableStateOf(false) }
    var zoomState by remember { mutableStateOf<Pair<String, Bitmap>?>(null) }

    val fallbackBreakdown = remember(record.id, record.maxMarks, record.introJson, record.bodyJson, record.conclusionJson, record.structureScore, record.scoreOutOf100) {
        MainsScoringMath.compute4PartBreakdown(
            maxMarks = record.maxMarks,
            intro = MainsScoringMath.decodeSection(record.introJson),
            body = MainsScoringMath.decodeSection(record.bodyJson),
            conclusion = MainsScoringMath.decodeSection(record.conclusionJson),
            structurePct = record.structureScore,
            scoreOutOf100 = record.scoreOutOf100
        )
    }
    val breakdown = remember(record.breakdownJson, fallbackBreakdown) {
        MainsScoringMath.decodeBreakdown4Part(record.breakdownJson, fallbackBreakdown)
    }

    val pagePaths = remember(record.localPagePathsJson) {
        MainsScoringMath.decodeStringList(record.localPagePathsJson)
    }
    val pageAnnotations = remember(record.pageAnnotationsJson) {
        MainsScoringMath.decodePageAnnotations(record.pageAnnotationsJson)
    }
    val aspectReviews = remember(record.id, record.aspectReviewsJson) {
        MainsScoringMath.decodeAspectReviews(record.aspectReviewsJson)
    }

    // Render red-pen annotated page bitmaps off the main thread
    val annotatedPageBitmaps by produceState<List<Bitmap>>(
        initialValue = emptyList(),
        key1 = record.id,
        key2 = record.pageAnnotationsJson,
        key3 = record.localPagePathsJson
    ) {
        value = withContext(Dispatchers.IO) {
            // One full-resolution page at a time (see mapPersistedPageBitmaps): the output sheets
            // are the same as before, but the source pages no longer all sit in memory together.
            val rendered = MainsVisionOcrService.mapPersistedPageBitmaps(pagePaths) { idx, raw ->
                MainsAnnotatedSheetRenderer.renderAnnotatedPageBitmap(
                    context = context,
                    sourcePage = raw,
                    pageNumber = idx + 1,
                    annotations = pageAnnotations,
                    languageCode = record.resolvedLanguageCode()
                )
            }
            if (rendered.isNotEmpty()) {
                rendered
            } else if (record.answerText.isNotBlank()) {
                listOf(MainsAnnotatedSheetRenderer.renderTypedAnswerSheetBitmap(context, record))
            } else {
                emptyList()
            }
        }
    }

    val analysisBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = record.id,
        key2 = record.analysisJson,
        key3 = record.scaledMarks
    ) {
        value = withContext(Dispatchers.IO) {
            MainsAnnotatedSheetRenderer.renderAnswerAnalysisBitmap(context, record)
        }
    }

    val writtenWords = record.resolvedWordCount()
    val wordLimitExceeded = record.wordLimit > 0 && writtenWords > record.wordLimit

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LikhoPalette.PaperBg)
            .padding(horizontal = 14.dp, vertical = 14.dp)
            .testTag("likho_evaluation_report"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Evaluation Report Title Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = LikhoPalette.CardWhite,
            border = BorderStroke(1.dp, LikhoPalette.CardBorder)
        ) {
            Column(
                modifier = Modifier.padding(vertical = 18.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    "Evaluation Report",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 26.sp,
                    color = LikhoPalette.Ink
                )
                Text(
                    "${records.size} Question${if (records.size == 1) "" else "s"} Evaluated • ${record.resolvedPaperDisplay()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = LikhoPalette.Muted,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Question Switcher (for Multiple Questions / Full Paper)
        if (records.size > 1) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                records.forEachIndexed { idx, qRec ->
                    val selected = idx == safeIdx
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (selected) LikhoPalette.DeepTeal else LikhoPalette.CardWhite,
                        border = BorderStroke(1.dp, if (selected) LikhoPalette.DeepTeal else LikhoPalette.CardBorder),
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onSelectQuestionIndex(idx) }
                    ) {
                        Text(
                            "Q${idx + 1}: ${MainsScoringMath.formatMark(qRec.scaledMarks)}/${MainsScoringMath.formatMark(qRec.maxMarks)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) Color.White else LikhoPalette.Ink,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // 2. Question Statement Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = LikhoPalette.CardWhite,
            border = BorderStroke(1.dp, LikhoPalette.CardBorder)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(
                    text = "${safeIdx + 1}. \"${record.questionText}\"",
                    fontFamily = fontFamilyForScript(record.questionText),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp,
                    lineHeight = 22.sp,
                    color = LikhoPalette.Ink
                )
                if (parentRecord != null) {
                    val delta = record.scaledMarks - parentRecord.scaledMarks
                    val sign = if (delta >= 0) "+" else ""
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Re-attempt delta: $sign${MainsScoringMath.formatMark(delta)} (${MainsScoringMath.formatMark(parentRecord.scaledMarks)} → ${MainsScoringMath.formatMark(record.scaledMarks)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (delta >= 0) LikhoPalette.GreenText else Color(0xFFB91C1C),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 3. SCORE OBTAINED Collapsible Card (exact match to IMG_20261213_195909_147.jpg)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = LikhoPalette.CardWhite,
            border = BorderStroke(1.dp, LikhoPalette.CardBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "SCORE OBTAINED",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            color = LikhoPalette.Muted
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                MainsScoringMath.formatMark(record.scaledMarks),
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 36.sp,
                                color = LikhoPalette.ScoreBrown
                            )
                            Text(
                                " / ${MainsScoringMath.formatMark(record.maxMarks)}",
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Medium,
                                fontSize = 20.sp,
                                color = LikhoPalette.Muted,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = LikhoPalette.PaperBg,
                        border = BorderStroke(1.dp, LikhoPalette.CardBorder),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { scoreExpanded = !scoreExpanded }
                    ) {
                        Icon(
                            imageVector = if (scoreExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = "Toggle breakdown",
                            tint = LikhoPalette.Ink,
                            modifier = Modifier.padding(6.dp)
                        )
                    }
                }

                AnimatedVisibility(visible = scoreExpanded) {
                    Column(
                        modifier = Modifier.padding(top = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ScoreBreakdownRow("Introduction & Context", breakdown.introScore, breakdown.introMax)
                        ScoreBreakdownRow("Core Body Content", breakdown.bodyScore, breakdown.bodyMax)
                        ScoreBreakdownRow("Structure & Presentation", breakdown.structureScore, breakdown.structureMax)
                        ScoreBreakdownRow("Way Forward & Conclusion", breakdown.conclusionScore, breakdown.conclusionMax)
                    }
                }
            }
        }

        // 3B. Authentic UPSC Topper-Benchmark Evaluation Card (Strengths, Flaws, Directive Audit, Upgrades, Diagram)
        val topperAnalysis = remember(record.id, record.analysisJson, record.scaledMarks) {
            MainsScoringMath.decodeAnalysisSummary(
                raw = record.analysisJson,
                fallback = MainsScoringMath.buildDefaultAnalysisSummary(record)
            )
        }
        TopperBenchmarkReportCard(
            record = record,
            analysis = topperAnalysis
        )

        // 3C. Mentor-style part-wise review (✓/✗ pinpointed points like a teacher's red-pen copy)
        if (aspectReviews.isNotEmpty()) {
            AspectReviewReportCard(aspectReviews = aspectReviews)
        }

        // 4. "PDF of Evaluated Copy" Button Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = LikhoPalette.CardWhite,
            border = BorderStroke(1.dp, LikhoPalette.CardBorder)
        ) {
            Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                Button(
                    onClick = onExportEvaluatedPdf,
                    enabled = !isExportingPdf,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LikhoPalette.Teal,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("export_evaluated_pdf_btn")
                ) {
                    if (isExportingPdf) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Preparing PDF...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("PDF of Evaluated Copy", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }

        // 5. Dark Navy "Evaluated Copy ^" Viewer (Sheets + Fairness Widget + Answer Analysis)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = LikhoPalette.DarkNavy
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header Row: Gold title + Hard Refresh button
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { evaluatedCopyExpanded = !evaluatedCopyExpanded }
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Evaluated Copy",
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = LikhoPalette.Gold
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            if (evaluatedCopyExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = "Toggle Evaluated Copy",
                            tint = LikhoPalette.Gold,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = LikhoPalette.Gold.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, LikhoPalette.GoldBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !isHardRefreshing) { onHardRefresh() }
                            .testTag("likho_hard_refresh_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isHardRefreshing) {
                                CircularProgressIndicator(Modifier.size(13.dp), color = LikhoPalette.Gold, strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = LikhoPalette.Gold, modifier = Modifier.size(15.dp))
                            }
                            Spacer(Modifier.width(5.dp))
                            Text(
                                "Hard Refresh",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = LikhoPalette.Gold
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = evaluatedCopyExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        // Answer Sheet Pages with red-pen margin annotations
                        annotatedPageBitmaps.forEachIndexed { idx, bmp ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(LikhoPalette.DarkNavyInner)
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (pagePaths.isNotEmpty()) {
                                            "ANSWER SHEET • PAGE ${idx + 1} OF ${annotatedPageBitmaps.size}"
                                        } else {
                                            "TYPED ANSWER • ANNOTATED SHEET"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LikhoPalette.Gold,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.ZoomIn, contentDescription = null, tint = LikhoPalette.Gold, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            "tap to zoom",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LikhoPalette.Gold.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            zoomState = "Page ${idx + 1} • Evaluated Copy" to bmp
                                        },
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color.White
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Annotated Page ${idx + 1}",
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        // "Was the evaluation fair?" Rating Widget (exact match to IMG_20261213_195909_407.jpg)
                        EvaluationFairnessCard(
                            currentVote = record.fairnessVote,
                            currentStars = record.fairnessStars,
                            onSelectVote = { vote -> onFairnessChanged(record.id, vote, record.fairnessStars) },
                            onSelectStars = { stars -> onFairnessChanged(record.id, record.fairnessVote, stars) }
                        )

                        // "ANSWER ANALYSIS" Infographic Poster Card
                        analysisBitmap?.let { posterBmp ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(LikhoPalette.DarkNavyInner)
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "ANSWER ANALYSIS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LikhoPalette.Gold,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.ZoomIn, contentDescription = null, tint = LikhoPalette.Gold, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            "tap to zoom full screen",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LikhoPalette.Gold.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { zoomState = "Answer Analysis" to posterBmp },
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color.White
                                ) {
                                    Image(
                                        bitmap = posterBmp.asImageBitmap(),
                                        contentDescription = "Answer Analysis Infographic",
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Word Count Warning Banner (exact match to tall_4.png)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = if (wordLimitExceeded) LikhoPalette.AmberBg else LikhoPalette.GreenBg,
            border = BorderStroke(1.dp, if (wordLimitExceeded) LikhoPalette.AmberBorder else Color(0xFFBBE3C8))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (wordLimitExceeded) Icons.Default.Warning else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (wordLimitExceeded) LikhoPalette.AmberText else LikhoPalette.GreenText,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Written: $writtenWords words",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = LikhoPalette.Ink
                    )
                }
                Text(
                    text = if (wordLimitExceeded) {
                        "Word Limit Exceeded (Limit: ${record.wordLimit} words)"
                    } else {
                        "Within Word Limit (Limit: ${record.wordLimit} words)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (wordLimitExceeded) LikhoPalette.AmberText else LikhoPalette.GreenText
                )
            }
        }

        // 7. Collapsible Deep Rubric + Structure/Content/Keywords Triad Drawer
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = LikhoPalette.CardWhite,
            border = BorderStroke(1.dp, LikhoPalette.CardBorder)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { detailedRubricExpanded = !detailedRubricExpanded }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Detailed Rubric • Structure • Content • Keywords",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = LikhoPalette.DeepTeal
                    )
                    Icon(
                        if (detailedRubricExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = LikhoPalette.DeepTeal
                    )
                }
                AnimatedVisibility(visible = detailedRubricExpanded) {
                    Box(modifier = Modifier.padding(top = 10.dp)) {
                        MainsEvaluationFullFeedbackStack(
                            record = record,
                            parentRecord = parentRecord,
                            onCopiedMessage = onCopiedMessage
                        )
                    }
                }
            }
        }

        // 8. Generate Model Answer Card (Deep Teal button matching tall_4.png)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = LikhoPalette.CardWhite,
            border = BorderStroke(1.dp, LikhoPalette.CardBorder)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (record.modelAnswer.isBlank()) {
                    Button(
                        onClick = { onGenerateModelAnswer(record) },
                        enabled = !isGeneratingModelAnswer,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LikhoPalette.DeepTeal,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("likho_generate_model_ans_btn")
                    ) {
                        if (isGeneratingModelAnswer) {
                            CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Generating Model Answer...", fontWeight = FontWeight.Bold)
                        } else {
                            Text(
                                "Generate Topper Model Answer",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Topper-Grade Model Answer (UPSC Standard)",
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = LikhoPalette.DeepTeal
                            )
                            Text(
                                "${MainsScoringMath.countWords(record.modelAnswer)} words • ${ScriptLanguageOption.fromCode(record.resolvedLanguageCode()).englishName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = LikhoPalette.Muted
                            )
                        }
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(record.modelAnswer))
                            onCopiedMessage("Model answer copied!")
                        }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy model answer", tint = LikhoPalette.DeepTeal)
                        }
                        IconButton(
                            onClick = { onGenerateModelAnswer(record) },
                            enabled = !isGeneratingModelAnswer
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Regenerate model answer", tint = LikhoPalette.DeepTeal)
                        }
                    }
                    HorizontalDivider(color = LikhoPalette.Divider)
                    FormattedMarkdownText(
                        markdown = record.modelAnswer,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = fontFamilyForScript(record.modelAnswer),
                            lineHeight = 22.sp
                        ),
                        color = LikhoPalette.Ink
                    )
                }
            }
        }

        // 9. Combined PDF of Evaluated Copy + Model Answer Card (Terracotta Brown button matching tall_4.png)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = LikhoPalette.CardWarm,
            border = BorderStroke(1.dp, LikhoPalette.AmberBorder)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Default.PictureAsPdf,
                        contentDescription = null,
                        tint = LikhoPalette.BrownBtn,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Combined PDF of Evaluated Copy + Model Answer",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = LikhoPalette.Ink,
                        textAlign = TextAlign.Center
                    )
                }
                Button(
                    onClick = onExportCombinedPdf,
                    enabled = !isExportingPdf,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LikhoPalette.BrownBtn,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_combined_pdf_btn")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("PDF", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                }
                if (records.any { it.modelAnswer.isBlank() }) {
                    Text(
                        "Tip: Tap 'Generate Model Answer' above first to include the model answer inside the PDF.",
                        style = MaterialTheme.typography.labelSmall,
                        color = LikhoPalette.Muted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Bottom Utility Actions: Re-attempt, New Evaluation, Delete
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onReattempt(record) },
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, LikhoPalette.TealBorder)
            ) {
                Icon(Icons.Default.Replay, contentDescription = null, tint = LikhoPalette.DeepTeal, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Re-attempt", color = LikhoPalette.DeepTeal, maxLines = 1)
            }
            OutlinedButton(
                onClick = onNewEvaluation,
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, LikhoPalette.CardBorder)
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = LikhoPalette.Ink, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("New Eval", color = LikhoPalette.Ink, maxLines = 1)
            }
            if (onDeleteRecord != null) {
                IconButton(onClick = { onDeleteRecord(record.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFDC2626))
                }
            }
        }
    }

    zoomState?.let { (title, bmp) ->
        FullScreenZoomableImageDialog(
            title = title,
            bitmap = bmp,
            onDismiss = { zoomState = null }
        )
    }
}

@Composable
private fun ScoreBreakdownRow(
    label: String,
    score: Double,
    maxScore: Double
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = LikhoPalette.PaperBg
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = LikhoPalette.Ink
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    MainsScoringMath.formatMark(score),
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = LikhoPalette.Teal
                )
                Text(
                    " / ${MainsScoringMath.formatMark(maxScore)}",
                    fontFamily = FontFamily.Serif,
                    fontSize = 13.sp,
                    color = LikhoPalette.Muted
                )
            }
        }
    }
}

@Composable
private fun EvaluationFairnessCard(
    currentVote: String,
    currentStars: Int,
    onSelectVote: (String) -> Unit,
    onSelectStars: (Int) -> Unit
) {
    val options = listOf(
        "TOO_STRICT" to "Too strict",
        "JUST_RIGHT" to "Just right",
        "TOO_GENEROUS" to "Too generous"
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = LikhoPalette.CardWarm,
        border = BorderStroke(1.dp, LikhoPalette.CardBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "Was the evaluation fair?",
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = LikhoPalette.Ink
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { (code, label) ->
                    val selected = currentVote == code
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectVote(code) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) LikhoPalette.DeepTeal else LikhoPalette.CardWhite,
                        border = BorderStroke(1.dp, if (selected) LikhoPalette.DeepTeal else LikhoPalette.CardBorder)
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Color.White else LikhoPalette.Ink,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                        )
                    }
                }
            }
            Text(
                "How many stars for this evaluation?",
                style = MaterialTheme.typography.labelSmall,
                color = LikhoPalette.Muted
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..5).forEach { star ->
                    val filled = star <= currentStars
                    IconButton(
                        onClick = { onSelectStars(star) },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = if (filled) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = "$star stars",
                            tint = if (filled) LikhoPalette.Gold else LikhoPalette.CardBorder,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FullScreenZoomableImageDialog(
    title: String,
    bitmap: Bitmap,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF50B1325))
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                scale = if (scale > 1.2f) 1f else 2.2f
                                offset = Offset.Zero
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = nextScale
                            offset = if (nextScale > 1.02f) offset + pan else Offset.Zero
                        }
                    }
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )
            // Top bar overlay
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color(0xAA0B1325))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = LikhoPalette.Gold
                    )
                    Text(
                        "Pinch to zoom • Double-tap to reset",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun AspectReviewReportCard(aspectReviews: List<AspectReview>) {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("aspect_review_card"),
        shape = RoundedCornerShape(18.dp),
        color = LikhoPalette.CardWhite,
        border = BorderStroke(1.2.dp, LikhoPalette.GoldBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "ભાગ-વાઇઝ મૂલ્યાંકન (Part-wise Mentor Review)",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = LikhoPalette.DeepTeal
                    )
                    Text(
                        "✓ શું સાચું છે • ✗ શું ઉમેરવું / સુધારવું — ચોક્કસ તથ્ય સાથે",
                        style = MaterialTheme.typography.labelSmall,
                        color = LikhoPalette.Muted
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = LikhoPalette.PaperBg,
                    border = BorderStroke(1.dp, LikhoPalette.CardBorder)
                ) {
                    Text(
                        "${aspectReviews.size} ભાગ",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = LikhoPalette.ScoreBrown,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }

            aspectReviews.forEachIndexed { idx, ar ->
                if (idx > 0) HorizontalDivider(color = LikhoPalette.Divider)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            ar.aspect,
                            fontFamily = fontFamilyForScript(ar.aspect),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = LikhoPalette.Ink,
                            modifier = Modifier.weight(1f)
                        )
                        val (verdictLabel, verdictFg, verdictBg) = when (ar.verdict) {
                            "GOOD" -> Triple("સારું ✓", LikhoPalette.GreenText, LikhoPalette.GreenBg)
                            "MISSING" -> Triple("ખૂટે ✗", Color(0xFF9F1239), Color(0xFFFFF1F2))
                            else -> Triple("અધૂરું", LikhoPalette.AmberText, LikhoPalette.AmberBg)
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = verdictBg,
                            border = BorderStroke(1.dp, verdictFg.copy(alpha = 0.3f))
                        ) {
                            Text(
                                verdictLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = verdictFg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    ar.points.forEach { p ->
                        val (symbol, pointColor) = when (p.kind) {
                            "CORRECT" -> "✓" to LikhoPalette.GreenText
                            "FACT_CHECK" -> "⚑" to LikhoPalette.AmberText
                            else -> "✗" to Color(0xFFB91C1C)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                symbol,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = pointColor
                            )
                            Text(
                                p.text,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamilyForScript(p.text)),
                                color = LikhoPalette.Ink,
                                lineHeight = 18.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopperBenchmarkReportCard(
    record: MainsEvaluationRecord,
    analysis: AnswerAnalysisSummary
) {
    val paperEnum = MainsPaperType.entries.find { it.code.equals(record.paperType, true) } ?: MainsPaperType.GS2
    val (fallbackLow, fallbackHigh, fallbackTime) = remember(record.maxMarks, record.paperType) {
        MainsScoringMath.topperBenchmarkBand(record.maxMarks, paperEnum)
    }
    val topperLow = if (analysis.topperScoreLow > 0.0) analysis.topperScoreLow else fallbackLow
    val topperHigh = if (analysis.topperScoreHigh >= topperLow && analysis.topperScoreHigh > 0.0) analysis.topperScoreHigh else fallbackHigh
    val recTime = if (analysis.recommendedTimeMinutes > 0) analysis.recommendedTimeMinutes else fallbackTime
    val directive = analysis.directiveWord.ifBlank { MainsScoringMath.detectDirectiveWord(record.questionText) }
    val strengths = (analysis.strengthsHighlights.ifEmpty { record.strengths }).distinct().take(5)
    val flaws = (analysis.weaknessesHighlights.ifEmpty { record.gaps }).distinct().take(5)
    val upgrades = (analysis.suggestions.ifEmpty { record.topImprovements }).distinct().take(5)

    val complianceBg = when (analysis.directiveCompliance) {
        "FULL" -> LikhoPalette.GreenBg
        "MISSED" -> Color(0xFFFEE2E2)
        else -> LikhoPalette.AmberBg
    }
    val complianceFg = when (analysis.directiveCompliance) {
        "FULL" -> LikhoPalette.GreenText
        "MISSED" -> Color(0xFF991B1B)
        else -> LikhoPalette.AmberText
    }
    val gapToTopper = (topperLow - record.scaledMarks)

    Surface(
        modifier = Modifier.fillMaxWidth().testTag("topper_benchmark_card"),
        shape = RoundedCornerShape(18.dp),
        color = LikhoPalette.CardWhite,
        border = BorderStroke(1.2.dp, LikhoPalette.GoldBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "UPSC Topper Benchmark Review",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = LikhoPalette.DeepTeal
                    )
                    Text(
                        "Real CSE AIR 1–10 marking calibration • Ideal Time: $recTime min",
                        style = MaterialTheme.typography.labelSmall,
                        color = LikhoPalette.Muted
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = LikhoPalette.PaperBg,
                    border = BorderStroke(1.dp, LikhoPalette.CardBorder)
                ) {
                    Text(
                        "Topper: ${MainsScoringMath.formatMark(topperLow)}–${MainsScoringMath.formatMark(topperHigh)}/${MainsScoringMath.formatMark(record.maxMarks)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = LikhoPalette.ScoreBrown,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }

            // Directive Compliance Row
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = complianceBg,
                border = BorderStroke(1.dp, complianceFg.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val compLabel = when (analysis.directiveCompliance) {
                        "FULL" -> "FULL MATCH"
                        "PARTIAL" -> "PARTIAL MATCH"
                        "MISSED" -> "MISSED"
                        else -> "CHECKED"
                    }
                    Text(
                        "Directive Word: $directive  •  $compLabel",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = complianceFg
                    )
                    if (analysis.directiveFeedback.isNotBlank()) {
                        Text(
                            analysis.directiveFeedback,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamilyForScript(analysis.directiveFeedback)),
                            color = LikhoPalette.Ink
                        )
                    } else if (gapToTopper > 0.0) {
                        Text(
                            "Topper બેન્ચમાર્ક સુધી પહોંચવા હજુ +${MainsScoringMath.formatMark(gapToTopper)} ગુણની જરૂર છે.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LikhoPalette.Ink
                        )
                    }
                }
            }

            if (analysis.topperGapNote.isNotBlank()) {
                Text(
                    analysis.topperGapNote,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamilyForScript(analysis.topperGapNote)),
                    color = LikhoPalette.Muted
                )
            }

            // Strengths (શું વિશેષતા છે)
            if (strengths.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LikhoPalette.GreenBg,
                    border = BorderStroke(1.dp, Color(0xFFBBE3C8)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            "✓ શું વિશેષતા છે (Strengths)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = LikhoPalette.GreenText
                        )
                        strengths.forEach { s ->
                            Text(
                                "• $s",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamilyForScript(s)),
                                color = LikhoPalette.Ink
                            )
                        }
                    }
                }
            }

            // Flaws / Gaps (શું ખામી છે)
            if (flaws.isNotEmpty() || record.demandMissed.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFF1F2),
                    border = BorderStroke(1.dp, Color(0xFFFECDD3)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            "✕ શું ખામી છે (Flaws & Missing)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF9F1239)
                        )
                        flaws.forEach { f ->
                            Text(
                                "• $f",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamilyForScript(f)),
                                color = LikhoPalette.Ink
                            )
                        }
                        if (record.demandMissed.isNotEmpty()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "છૂટી ગયેલી માંગ: ${record.demandMissed.joinToString(" | ")}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamilyForScript(record.demandMissed.first())),
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF9F1239)
                            )
                        }
                    }
                }
            }

            // Improvements (શું સુધારા કરવાની જરૂર છે)
            if (upgrades.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LikhoPalette.PaperBg,
                    border = BorderStroke(1.dp, LikhoPalette.CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            "★ શું સુધારા કરવાની જરૂર છે (Action Plan)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = LikhoPalette.DeepTeal
                        )
                        upgrades.forEachIndexed { idx, u ->
                            Text(
                                "${idx + 1}. $u",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamilyForScript(u)),
                                color = LikhoPalette.Ink
                            )
                        }
                    }
                }
            }

            // Before -> After Topper Upgrades
            if (analysis.beforeAfterUpgrades.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LikhoPalette.AmberBg,
                    border = BorderStroke(1.dp, LikhoPalette.AmberBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "↻ Topper Upgrade (પહેલા → સુધારો)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = LikhoPalette.AmberText
                        )
                        analysis.beforeAfterUpgrades.forEach { item ->
                            Text(
                                "• $item",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamilyForScript(item)),
                                color = LikhoPalette.Ink
                            )
                        }
                    }
                }
            }

            // Diagram / Flowchart Suggestion
            if (analysis.diagramSuggestion.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF0FDFA),
                    border = BorderStroke(1.dp, Color(0xFF99F6E4)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "◇ Diagram / Flowchart Idea",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = LikhoPalette.DeepTeal
                        )
                        Text(
                            analysis.diagramSuggestion,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamilyForScript(analysis.diagramSuggestion)),
                            color = LikhoPalette.Ink
                        )
                    }
                }
            }
        }
    }
}
