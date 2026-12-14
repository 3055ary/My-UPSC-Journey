package com.example.ui.screens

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.MicrothemeEntity
import com.example.ui.components.DarkCard
import com.example.ui.components.FilterPill
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.PyqModuleUiState

data class MicrothemePyqStat(
    val microtheme: MicrothemeEntity,
    val subjectName: String,
    val subjectColor: String,
    val pyqCount: Int,
    val attemptedCount: Int,
    val correctCount: Int
)

@Composable
fun PyqMicrothemeAnalysisScreen(
    state: PyqModuleUiState,
    onBack: () -> Unit,
    onOpenPracticeForMicrotheme: (Long) -> Unit
) {
    val ext = LocalUpscColors.current
    var selectedTopFilter by remember { mutableStateOf("ALL") } // ALL, TOP10, TOP20, TOP30
    var selectedSubjectId by remember { mutableStateOf<Long?>(null) } // null = all subjects
    var searchQuery by remember { mutableStateOf("") }

    val subjectMap = remember(state.subjects) { state.subjects.associateBy { it.id } }
    val linkMap = remember(state.questionMicrothemeLinks) {
        state.questionMicrothemeLinks.groupBy { it.microthemeId }
    }
    val attemptMap = remember(state.latestAttemptMap) { state.latestAttemptMap }

    // Calculate aggregated stats per microtheme
    val allStatsList = remember(state.microthemes, state.questions, state.questionMicrothemeLinks, state.latestAttemptMap) {
        state.microthemes.map { micro ->
            val linkedQuestions = linkMap[micro.id]?.mapNotNull { link ->
                state.questions.find { it.id == link.questionId }
            } ?: emptyList()

            val actualLinkedCount = linkedQuestions.size
            // Use actual linked count if available, otherwise fallback to authoritative historical count
            val count = if (actualLinkedCount > 0) {
                actualLinkedCount
            } else {
                micro.historicalQuestionCount.coerceAtLeast(0)
            }

            // Calculate attempted & correct from linked questions
            var attempted = 0
            var correct = 0
            linkedQuestions.forEach { q ->
                attemptMap[q.id]?.let { att ->
                    attempted++
                    if (att.isCorrect) correct++
                }
            }

            val subject = subjectMap[micro.subjectId]
            val subjName = subject?.name ?: "General Studies"
            val subjColor = subject?.colorHex ?: "#6366F1"

            MicrothemePyqStat(
                microtheme = micro,
                subjectName = subjName,
                subjectColor = subjColor,
                pyqCount = count,
                attemptedCount = attempted,
                correctCount = correct
            )
        }.sortedByDescending { it.pyqCount }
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

    // Apply Top 10, Top 20, Top 30 filter
    val displayList = remember(searchFilteredList, selectedTopFilter) {
        when (selectedTopFilter) {
            "TOP10" -> searchFilteredList.take(10)
            "TOP20" -> searchFilteredList.take(20)
            "TOP30" -> searchFilteredList.take(30)
            else -> searchFilteredList
        }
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

            // 2. Top Important Filter Chips (All, Top 10, Top 20, Top 30)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "ટોપ મહત્વપૂર્ણ થીમ ફિલ્ટર:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "ALL" to "બધી થીમ્સ (${searchFilteredList.size})",
                            "TOP10" to "Top 10 Imp ⭐",
                            "TOP20" to "Top 20 Imp 🔥",
                            "TOP30" to "Top 30 Imp 🎯"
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
