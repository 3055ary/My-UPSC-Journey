package com.example.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.example.ui.components.DarkCard
import com.example.ui.components.FilterPill
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.PyqModuleUiState

@Composable
fun PyqMicrothemeAnalysisScreen(
    state: PyqModuleUiState,
    onBack: () -> Unit,
    onOpenPracticeForMicrotheme: (Long) -> Unit
) {
    val ext = LocalUpscColors.current
    var selectedTopFilter by remember { mutableStateOf("ALL") } // ALL, TOP10, TOP20, TOP30, TOP80
    var selectedSubjectId by remember { mutableStateOf<Long?>(null) } // null = all subjects
    var selectedExamIds by remember { mutableStateOf(setOf<Long>()) } // empty = all exams (multi-select)
    var searchQuery by remember { mutableStateOf("") }

    val subjectMap = remember(state.subjects) { state.subjects.associateBy { it.id } }

    // Aggregated stats per microtheme — always the actual linked questions (never
    // the historical PDF metadata), narrowed to the multi-exam selection, so the
    // numbers stay accurate as the user adds their own questions.
    val allStatsList = remember(
        state.microthemes, state.subjects, state.exams, state.questions,
        state.questionMicrothemeLinks, state.latestAttemptMap, selectedExamIds
    ) {
        PyqAnalysisLogic.buildStats(
            microthemes = state.microthemes,
            subjects = state.subjects,
            exams = state.exams,
            links = state.questionMicrothemeLinks,
            questions = state.questions,
            attemptMap = state.latestAttemptMap,
            selectedExamIds = selectedExamIds
        )
    }

    // Filter by subject if selected
    val subjectFilteredList = remember(allStatsList, selectedSubjectId) {
        if (selectedSubjectId == null) {
            allStatsList
        } else {
            allStatsList.filter { it.microtheme.subjectId == selectedSubjectId }
        }
    }

    // Filter by search query (supports both Gujarati & English alias)
    val searchFilteredList = remember(subjectFilteredList, searchQuery, subjectMap) {
        if (searchQuery.isBlank()) {
            subjectFilteredList
        } else {
            subjectFilteredList.filter { item ->
                item.microtheme.matchesSearch(searchQuery) ||
                    (subjectMap[item.microtheme.subjectId]?.matchesSearch(searchQuery) == true)
            }
        }
    }

    // Apply Top 10 / 20 / 30 / 80 filter
    val displayList = remember(searchFilteredList, selectedTopFilter) {
        PyqAnalysisLogic.applyTopFilter(searchFilteredList, selectedTopFilter)
    }

    // Syllabus coverage for the subject-filtered scope: themes that actually have
    // at least one question, against the 80% coverage target.
    val (coveredThemes, totalThemes, coveragePct) = remember(subjectFilteredList) {
        PyqAnalysisLogic.coverage(subjectFilteredList)
    }

    // Year-wise distribution for the exam selection (shows how years differ).
    val yearCounts = remember(state.questions, state.exams, selectedExamIds) {
        PyqAnalysisLogic.yearDistribution(state.questions, state.exams, selectedExamIds)
    }

    val maxPyqs = allStatsList.firstOrNull()?.pyqCount?.coerceAtLeast(1) ?: 1
    val totalPyqsSum = allStatsList.sumOf { it.pyqCount }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "સંપૂર્ણ PYQ માઇક્રો થીમ એનાલિસિસ",
                subtitle = "સૌથી વધુ થી ઓછા પ્રશ્નો • Top Imp Microthemes",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("pyq_microtheme_analysis_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Hero Analytics Summary Card
            item {
                DarkCard(
                    elevated = true,
                    accentBorder = ext.gold.copy(alpha = 0.6f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.TrendingUp, contentDescription = null, tint = ext.gold, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "UPSC Prelims પ્રશ્નભારણ રેન્કિંગ",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = ext.gold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "કુલ ${allStatsList.size} માઇક્રો થીમ્સ • ${totalPyqsSum} પ્રશ્નોનું વિશ્લેષણ\nસૌથી વધુ પ્રશ્નો પૂછાયા હોય તેવા વિષયો અગ્રતા મુજબ ગોઠવાયેલા છે.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textMuted
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "સિલેબસ કવરેજ: $coveragePct% ($coveredThemes/$totalThemes થીમ્સ • 80% ટાર્ગેટ)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (coveragePct >= 80) ext.emerald else ext.gold
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = ext.gold.copy(alpha = 0.15f),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Analytics, contentDescription = null, tint = ext.gold, modifier = Modifier.size(24.dp))
                            }
                        }
                    }
                }
            }

            // 1b. Exam multi-select: scopes stats, coverage and the year graph to one
            // or several exams at once; empty selection = all exams.
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "પરીક્ષા પસંદગી (એક થી વધુ):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ext.textMuted
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterPill(
                            label = "બધી પરીક્ષા",
                            selected = selectedExamIds.isEmpty(),
                            onClick = { selectedExamIds = emptySet() }
                        )
                        state.exams.forEach { exam ->
                            FilterPill(
                                label = exam.name,
                                selected = exam.id in selectedExamIds,
                                onClick = {
                                    selectedExamIds = if (exam.id in selectedExamIds) {
                                        selectedExamIds - exam.id
                                    } else {
                                        selectedExamIds + exam.id
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // 1c. Year-wise graph: differences across all years for the selection.
            item {
                YearDistributionCard(yearCounts = yearCounts)
            }

            // 2. Top Important Filter Chips (All, Top 10, Top 20, Top 30, Top 80)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "ટોપ મહત્વપૂર્ણ થીમ ફિલ્ટર:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "ALL" to "બધી થીમ્સ (${searchFilteredList.size})",
                            "TOP10" to "Top 10 Imp ⭐",
                            "TOP20" to "Top 20 Imp 🔥",
                            "TOP30" to "Top 30 Imp 🎯",
                            "TOP80" to "Top 80 Imp 📈"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = selectedTopFilter == key,
                                onClick = { selectedTopFilter = key },
                                label = { Text(label, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ext.gold,
                                    selectedLabelColor = Color.Black
                                ),
                                modifier = Modifier.testTag("filter_chip_$key")
                            )
                        }
                    }
                }
            }

            // 3. Subject Filter Strip (Horizontal Scroll)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "વિષય અનુસાર ફિલ્ટર:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ext.textMuted
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterPill(
                            label = "બધા વિષયો",
                            selected = selectedSubjectId == null,
                            onClick = { selectedSubjectId = null }
                        )
                        state.subjects.forEach { subject ->
                            FilterPill(
                                label = subject.name,
                                selected = selectedSubjectId == subject.id,
                                onClick = { selectedSubjectId = subject.id }
                            )
                        }
                    }
                }
            }

            // 4. Search Filter Box
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("માઇક્રો થીમ અથવા વિષય શોધો...") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("microtheme_search_input"),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            }

            // 5. Header count label
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val label = when (selectedTopFilter) {
                        "TOP10" -> "Top 10 મોસ્ટ Important માઇક્રો થીમ્સ"
                        "TOP20" -> "Top 20 મોસ્ટ Important માઇક્રો થીમ્સ"
                        "TOP30" -> "Top 30 મોસ્ટ Important માઇક્રો થીમ્સ"
                        "TOP80" -> "Top 80 મોસ્ટ Important માઇક્રો થીમ્સ"
                        else -> "બધી માઇક્રો થીમ્સ (સૌથી વધુ -> ઓછા PYQ)"
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${displayList.size} થીમ્સ",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = ext.cyan
                    )
                }
            }

            // 6. Microtheme items list
            itemsIndexed(displayList) { index, itemStat ->
                val rank = index + 1
                val isTop10 = rank <= 10
                val isTop20 = rank <= 20
                val isTop30 = rank <= 30

                val rankBadgeColor = when {
                    rank == 1 -> ext.gold
                    rank == 2 -> Color(0xFFC0C0C0) // Silver
                    rank == 3 -> Color(0xFFCD7F32) // Bronze
                    isTop10 -> ext.gold
                    isTop20 -> ext.emerald
                    isTop30 -> ext.cyan
                    else -> ext.textMuted
                }

                DarkCard(
                    accentBorder = when {
                        isTop10 -> ext.gold.copy(alpha = 0.6f)
                        isTop20 -> ext.emerald.copy(alpha = 0.5f)
                        else -> ext.cardBorder
                    },
                    modifier = Modifier.testTag("microtheme_rank_card_$rank")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Rank Number Badge
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = rankBadgeColor.copy(alpha = 0.2f),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "#$rank",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = rankBadgeColor
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))

                            // Name & Subject
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = itemStat.microtheme.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.weight(1f)
                                    )
                                    // Badge with PYQ count
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (isTop10) ext.gold.copy(alpha = 0.2f) else ext.cyan.copy(alpha = 0.15f)
                                    ) {
                                        Text(
                                            text = "${itemStat.pyqCount} PYQs",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isTop10) ext.gold else ext.cyan,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = itemStat.subjectName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.textMuted
                                    )
                                    if (itemStat.microtheme.isMastered) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = ext.emerald.copy(alpha = 0.2f)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ext.emerald, modifier = Modifier.size(12.dp))
                                                Spacer(Modifier.width(2.dp))
                                                Text("માસ્ટર્ડ", style = MaterialTheme.typography.labelSmall, color = ext.emerald)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        // Relative Weightage Progress Bar
                        val progress = (itemStat.pyqCount.toFloat() / maxPyqs).coerceIn(0.04f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = when {
                                isTop10 -> ext.gold
                                isTop20 -> ext.emerald
                                else -> ext.cyan
                            },
                            trackColor = ext.cardBorder
                        )

                        Spacer(Modifier.height(10.dp))

                        // Practice Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (itemStat.attemptedCount > 0) {
                                Text(
                                    text = "તમારો સ્કોર: ${itemStat.correctCount}/${itemStat.attemptedCount} સાચા",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (itemStat.correctCount == itemStat.attemptedCount) ext.emerald else ext.cyan
                                )
                            } else {
                                Text(
                                    text = "હજુ પ્રયાસ કર્યો નથી",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.textMuted
                                )
                            }

                            Button(
                                onClick = { onOpenPracticeForMicrotheme(itemStat.microtheme.id) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isTop10) ext.gold else MaterialTheme.colorScheme.primary
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("practice_microtheme_btn_${itemStat.microtheme.id}")
                            ) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = if (isTop10) Color.Black else Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "પ્રેક્ટિસ કરો",
                                    color = if (isTop10) Color.Black else Color.White,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


/**
 * Year-wise question distribution so the differences across years are visible at
 * a glance. Bars scale to the busiest year of the current exam selection; count
 * labels appear when there is room, and year labels thin out on long ranges.
 */
@Composable
private fun YearDistributionCard(yearCounts: List<Pair<Int, Int>>) {
    val ext = LocalUpscColors.current
    val textMeasurer = rememberTextMeasurer()
    val total = yearCounts.sumOf { it.second }
    val maxYear = yearCounts.maxByOrNull { it.second }
    val avg = if (yearCounts.isEmpty()) 0 else (total + yearCounts.size / 2) / yearCounts.size

    DarkCard(elevated = true) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.TrendingUp,
                        contentDescription = null,
                        tint = ext.gold,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "વર્ષ મુજબ પ્રશ્નો — તફાવતો",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ext.gold
                    )
                }
                Text(
                    text = "$total પ્રશ્નો • ${yearCounts.size} વર્ષો",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = ext.cyan
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (yearCounts.isEmpty()) {
                    "વર્ષ મુજબનો ડેટા નથી — પ્રશ્નોમાં exam year ઉમેરો."
                } else {
                    "સરેરાશ $avg/વર્ષ • વધુમાં-વધુ ${maxYear?.second ?: 0} પ્રશ્નો (${maxYear?.first ?: 0})"
                },
                style = MaterialTheme.typography.bodySmall,
                color = ext.textMuted
            )
            if (yearCounts.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                ) {
                    val n = yearCounts.size
                    val labelStep = maxOf(1, (n + 11) / 12)
                    val showCounts = n <= 16
                    val baseY = size.height - 18f
                    val slot = size.width / n
                    val barW = slot * 0.62f
                    val maxCount = yearCounts.maxOf { it.second }.coerceAtLeast(1)
                    val labelStyle = TextStyle(color = ext.textMuted, fontSize = 9.sp)
                    val countStyle = TextStyle(
                        color = ext.textMuted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    drawLine(
                        color = ext.textMuted.copy(alpha = 0.5f),
                        start = Offset(0f, baseY),
                        end = Offset(size.width, baseY),
                        strokeWidth = 2f
                    )
                    yearCounts.forEachIndexed { i, (year, count) ->
                        val barH = (count.toFloat() / maxCount) * (baseY - 24f)
                        val left = i * slot + (slot - barW) / 2f
                        val barColor = if (count == maxCount) ext.cyan else ext.gold
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, baseY - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barW / 3f, barW / 3f)
                        )
                        if (showCounts && barH > 16f) {
                            val m = textMeasurer.measure(
                                AnnotatedString(count.toString()),
                                style = countStyle
                            )
                            drawText(
                                m,
                                topLeft = Offset(
                                    left + (barW - m.size.width) / 2f,
                                    baseY - barH - m.size.height - 2f
                                )
                            )
                        }
                        if (i % labelStep == 0) {
                            val lm = textMeasurer.measure(
                                AnnotatedString(year.toString()),
                                style = labelStyle
                            )
                            drawText(
                                lm,
                                topLeft = Offset(i * slot + (slot - lm.size.width) / 2f, baseY + 4f)
                            )
                        }
                    }
                }
            }
        }
    }
}
