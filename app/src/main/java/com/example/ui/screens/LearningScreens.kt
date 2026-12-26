package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.CapsuleEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.SubjectEntity
import com.example.data.pyqimport.QuestionSourceExtractor
import com.example.ui.components.CircularProgressRing
import com.example.ui.components.DarkCard
import com.example.ui.components.DateTimeUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.GradientHeroCard
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.ModulesUiState
import com.example.ui.viewmodel.PyqModuleUiState
import com.example.ui.viewmodel.HomeSyllabusUiState
import kotlinx.coroutines.delay

/**
 * Merged home hero: the mission summary (stats, readiness ring, response
 * level, analytics chips) and the quote card (date, mission badge, quote,
 * Today ring, daily goal) arranged into ONE card-sized block. [quote] is the
 * showQuoteCard preference: null hides the whole quote half exactly as the
 * old separate card did, leaving the compact mission card.
 */
@Composable
fun DashboardMissionCard(
    state: HomeSyllabusUiState,
    capsuleCount: Int = 0,
    quote: Pair<String, String>? = null,
    dailyProgress: Float = 0f,
    targetMinutes: Int = 1,
    onNextQuote: () -> Unit = {},
    onLogTime: () -> Unit = {},
    onOpenAnalytics: () -> Unit,
    onOpenCapsules: () -> Unit,
    onOpenPreviousPapers: () -> Unit,
    onOpenSubjectQuizzes: () -> Unit,
    onOpenFocusTimer: () -> Unit
) {
    val ext = LocalUpscColors.current
    val today = remember { DateTimeUtils.todayIso() }
    val weekAgo = remember { DateTimeUtils.addDaysToIso(today, -6) }
    val todayMinutes = state.studyTimeLogs.filter { it.dateIso == today }.sumOf { it.durationMinutes }
    val weeklyMinutes = state.studyTimeLogs.filter { it.dateIso in weekAgo..today }.sumOf { it.durationMinutes }
    val attempted = state.practiceSessions.sumOf { it.attemptedCount }.coerceAtLeast(0)
    val correct = state.practiceSessions.sumOf { it.correctCount }.coerceAtLeast(0)
    val accuracy = if (attempted > 0) (correct * 100f / attempted) else 0f
    val mastered = state.microthemes.count { it.isMastered }
    val syllabusProgress = if (state.microthemes.isEmpty()) 0f else mastered.toFloat() / state.microthemes.size
    val readiness = if (attempted > 0) ((accuracy / 100f) * 0.7f + syllabusProgress * 0.3f) else syllabusProgress
    val confidence = when {
        attempted >= 100 -> 3
        attempted >= 30 -> 2
        attempted > 0 -> 1
        else -> 0
    }

    GradientHeroCard(modifier = Modifier.testTag("dashboard_mission_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.EmojiEvents,
                        contentDescription = null,
                        tint = ext.gold,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "UPSC • GPSC મિશન",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (quote != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        DateTimeUtils.gujaratiDateBanner(today),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "\u201C${quote.first}\u201D",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        quote.second,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.84f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }
            if (quote != null) {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .combinedClickable(onClick = onNextQuote),
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "નવો વિચાર",
                            tint = Color(0xFFFFE599),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text("નવો વિચાર", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    }
                }
            }
        }

        // 5 × 2 stat grid: ten key figures, five per row, each in its own box.
        Spacer(Modifier.height(8.dp))
        MissionStatGrid(
            rows = listOf(
                listOf(
                    MissionStat("આજે", "${(dailyProgress * 100).toInt()}%", ext.gold),
                    MissionStat("સજ્જતા", "${(readiness * 100).toInt()}%", ext.emerald),
                    MissionStat("પ્રયાસ", "$attempted", Color.White),
                    MissionStat("ચોકસાઈ", "${accuracy.toInt()}%", Color(0xFFFFE599)),
                    MissionStat("કૅપ્સ્યૂલ", "$capsuleCount", Color.White)
                ),
                listOf(
                    MissionStat("આજે મિનિટ", "$todayMinutes", Color.White),
                    MissionStat("સપ્તાહ મિનિટ", "$weeklyMinutes", Color.White),
                    MissionStat("પ્રતિસાદ", "$confidence/3", ext.cyan),
                    MissionStat("લક્ષ્ય", "$todayMinutes/$targetMinutes", Color(0xFFFFB39A)),
                    MissionStat("સ્ટ્રીક", "${state.preferences.studyStreakDays}", ext.gold)
                )
            )
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MissionAction("વિષયવાર ક્વિઝ", onOpenSubjectQuizzes)
            MissionAction("ગત વર્ષના પેપર", onOpenPreviousPapers)
            MissionAction("કૅપ્સ્યૂલ", onOpenCapsules)
            MissionAction("ફોકસ ટાઇમર", onOpenFocusTimer)
            TextButton(onClick = onOpenAnalytics) { Text("વિગતવાર એનાલિટિક્સ", color = Color.White) }
            if (quote != null) {
                TextButton(onClick = onLogTime) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                    Spacer(Modifier.width(4.dp))
                    Text("સમય ઉમેરો", color = Color.White)
                }
            }
        }
    }
}

private data class MissionStat(val label: String, val value: String, val color: Color)

/**
 * 5 × 2 stat grid — the mission card's ten key figures arranged as five
 * boxes per row over two rows; every value and label ellipsizes instead of
 * overlapping.
 */
@Composable
private fun MissionStatGrid(rows: List<List<MissionStat>>) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                row.forEach { stat ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = stat.value,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = stat.color,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stat.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MissionAction(label: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clip(RoundedCornerShape(50)),
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.30f))
    ) {
        TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium)
        }
    }
}

private fun Modifier.backgroundSafe(color: Color): Modifier = this.background(color)

/** Real preparation metrics inserted above the existing analytics charts. */
@Composable
fun PreparationAnalyticsOverview(state: ModulesUiState) {
    val ext = LocalUpscColors.current
    val today = remember { DateTimeUtils.todayIso() }
    val weekAgo = remember { DateTimeUtils.addDaysToIso(today, -6) }
    val daily = state.studyTimeLogs.filter { it.dateIso == today }.sumOf { it.durationMinutes }
    val weekly = state.studyTimeLogs.filter { it.dateIso in weekAgo..today }.sumOf { it.durationMinutes }
    val attempts = state.responses.count { it.selectedOption.isNotBlank() }
    val correct = state.responses.count { it.selectedOption.isNotBlank() && it.isCorrect }
    val accuracy = if (attempts > 0) correct * 100f / attempts else 0f
    val mastered = state.microthemes.count { it.isMastered }
    val syllabusRatio = if (state.microthemes.isEmpty()) 0f else mastered.toFloat() / state.microthemes.size
    val readiness = if (attempts > 0) ((accuracy / 100f) * 0.7f + syllabusRatio * 0.3f) else syllabusRatio

    DarkCard(elevated = true, accentBorder = ext.primaryPurple.copy(alpha = 0.45f), modifier = Modifier.testTag("preparation_analytics_overview")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("તૈયારીનો સ્નેપશોટ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("વાસ્તવિક Room ડેટા • કોઈ કાલ્પનિક સ્કોર નહીં", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
            }
            CircularProgressRing(
                progress = readiness,
                centerLabel = "${(readiness * 100).toInt()}%",
                subLabel = "સજ્જતા",
                size = 76.dp,
                strokeWidth = 7.dp,
                ringColor = ext.primaryPurple
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AnalyticsMetric("આજે", "${daily}m", ext.cyan, Modifier.weight(1f))
            AnalyticsMetric("સપ્તાહ", "${weekly}m", ext.gold, Modifier.weight(1f))
            AnalyticsMetric("ચોકસાઈ", "${accuracy.toInt()}%", ext.emerald, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Text("પ્રયાસિત જવાબો: $attempts • માસ્ટર માઇક્રોથીમ: $mastered/${state.microthemes.size}", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
    }
}

@Composable
private fun AnalyticsMetric(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    DarkCard(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = LocalUpscColors.current.textMuted)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
fun CapsulesScreen(
    state: ModulesUiState,
    onBack: () -> Unit,
    onSaveCapsule: (CapsuleEntity) -> Unit,
    onToggleRead: (CapsuleEntity) -> Unit,
    onDeleteCapsule: (CapsuleEntity) -> Unit
) {
    val ext = LocalUpscColors.current
    var filter by remember { mutableStateOf("ALL") }
    var query by remember { mutableStateOf("") }
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CapsuleEntity?>(null) }
    val subjectMap = remember(state.subjects) { state.subjects.associateBy { it.id } }
    val filtered = remember(state.capsules, filter, query) {
        state.capsules.filter { capsule ->
            val matchesFilter = when (filter) {
                "UNREAD" -> !capsule.isRead
                "READ" -> capsule.isRead
                else -> true
            }
            val matchesQuery = query.isBlank() || capsule.title.contains(query, true) ||
                capsule.summary.contains(query, true) || capsule.content.contains(query, true)
            matchesFilter && matchesQuery
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "હિસ્ટરી કૅપ્સ્યૂલ",
                subtitle = "${state.capsules.size} કૅપ્સ્યૂલ • ઑફલાઇન",
                onBack = onBack,
                actions = {
                    androidx.compose.material3.IconButton(onClick = { editing = null; showEditor = true }) {
                        Icon(Icons.Default.Add, contentDescription = "નવો કૅપ્સ્યૂલ")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("કૅપ્સ્યૂલ શોધો...") },
                leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterPill("બધા (${state.capsules.size})", filter == "ALL", { filter = "ALL" })
                FilterPill("અવાંચ્યું (${state.capsules.count { !it.isRead }})", filter == "UNREAD", { filter = "UNREAD" })
                FilterPill("વાંચ્યું (${state.capsules.count { it.isRead }})", filter == "READ", { filter = "READ" })
            }
            LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Text(
                        "ફ્રી અને પ્રીમિયમ લેબલ સાથે તમારી વ્યક્તિગત નોંધો. વાંચવાની સ્થિતિ પણ સાચવાય છે.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted
                    )
                }
                if (filtered.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.MenuBook,
                            title = if (state.capsules.isEmpty()) "હજુ કૅપ્સ્યૂલ નથી" else "આ ફિલ્ટરમાં કૅપ્સ્યૂલ નથી",
                            subtitle = "નવો કૅપ્સ્યૂલ ઉમેરો અથવા હાલના કૅપ્સ્યૂલની શોધ બદલો.",
                            actionLabel = "+ નવો કૅપ્સ્યૂલ",
                            onAction = { editing = null; showEditor = true }
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { capsule ->
                        val subject = subjectMap[capsule.subjectId]
                        DarkCard(modifier = Modifier.testTag("capsule_card_${capsule.id}")) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (capsule.isPremium) ext.gold.copy(alpha = 0.18f) else ext.emerald.copy(alpha = 0.14f)
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (capsule.isPremium) Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = ext.gold, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text(if (capsule.isPremium) "પ્રીમિયમ" else "ફ્રી", style = MaterialTheme.typography.labelSmall, color = if (capsule.isPremium) ext.gold else ext.emerald)
                                    }
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(if (capsule.isRead) "વાંચ્યું" else "અવાંચ્યું", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                            }
                            Spacer(Modifier.height(7.dp))
                            Text(capsule.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (capsule.summary.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(capsule.summary, style = MaterialTheme.typography.bodySmall, color = ext.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.height(6.dp))
                            com.example.ui.components.TtsReadableText(
                                contentKey = "capsule_${capsule.id}",
                                text = capsule.content,
                                speechText = buildString {
                                    append(capsule.title)
                                    if (capsule.summary.isNotBlank()) { append("\n"); append(capsule.summary) }
                                    if (capsule.content.isNotBlank()) { append("\n"); append(capsule.content) }
                                },
                                tts = com.example.ui.components.rememberGlobalTts(),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 4
                            )
                            if (subject != null) {
                                Spacer(Modifier.height(5.dp))
                                Text(subject.name, style = MaterialTheme.typography.labelSmall, color = ext.primaryPurple)
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { onToggleRead(capsule) }, modifier = Modifier.weight(1f)) {
                                    Icon(if (capsule.isRead) Icons.Default.History else Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (capsule.isRead) "અવાંચ્યું કરો" else "વાંચ્યું કરો")
                                }
                                com.example.ui.components.CompactSpeakerButton(
                                    contentKey = "capsule_${capsule.id}",
                                    text = buildString {
                                        append(capsule.title)
                                        if (capsule.summary.isNotBlank()) { append("\n"); append(capsule.summary) }
                                        if (capsule.content.isNotBlank()) { append("\n"); append(capsule.content) }
                                    },
                                    tts = com.example.ui.components.rememberGlobalTts(),
                                    tint = ext.cyan
                                )
                                androidx.compose.material3.IconButton(onClick = { editing = capsule; showEditor = true }) {
                                    Icon(Icons.Default.Edit, contentDescription = "સંપાદિત", tint = ext.primaryPurple)
                                }
                                androidx.compose.material3.IconButton(onClick = { onDeleteCapsule(capsule) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "ડિલીટ", tint = ext.coral)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        CapsuleEditorDialog(
            initial = editing,
            subjects = state.subjects,
            onDismiss = { showEditor = false },
            onSave = {
                onSaveCapsule(it)
                showEditor = false
            }
        )
    }
}

@Composable
private fun CapsuleEditorDialog(
    initial: CapsuleEntity?,
    subjects: List<SubjectEntity>,
    onDismiss: () -> Unit,
    onSave: (CapsuleEntity) -> Unit
) {
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var summary by remember(initial) { mutableStateOf(initial?.summary.orEmpty()) }
    var content by remember(initial) { mutableStateOf(initial?.content.orEmpty()) }
    var subjectId by remember(initial) { mutableLongStateOf(initial?.subjectId ?: -1L) }
    var premium by remember(initial) { mutableStateOf(initial?.isPremium ?: false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "નવો કૅપ્સ્યૂલ" else "કૅપ્સ્યૂલ સંપાદિત") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("શીર્ષક") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = summary, onValueChange = { summary = it }, label = { Text("ટૂંકો સારાંશ") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("કૅપ્સ્યૂલ લખાણ") }, minLines = 4, modifier = Modifier.fillMaxWidth())
                Text("વિષય (વૈકલ્પિક)", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterPill("વિષય નહીં", subjectId == -1L, { subjectId = -1L })
                    subjects.forEach { subject -> FilterPill(subject.name, subjectId == subject.id, { subjectId = subject.id }) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("પ્રીમિયમ લેબલ", modifier = Modifier.weight(1f))
                    Switch(checked = premium, onCheckedChange = { premium = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank() && content.isNotBlank(),
                onClick = {
                    onSave(
                        (initial ?: CapsuleEntity(title = "", content = "")).copy(
                            title = title.trim(),
                            summary = summary.trim(),
                            content = content.trim(),
                            subjectId = subjectId.takeIf { it != -1L },
                            isPremium = premium,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            ) { Text("સાચવો") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("રદ કરો") } }
    )
}

/** Groups only questions that actually exist in the app's PYQ table. */
/** Paper labels are inferred only from explicit question metadata. */
fun paperNameForQuestion(question: PyqQuestionEntity): String {
    val metadata = listOf(question.paper, question.examName, question.questionType).joinToString(" ").uppercase()
    return when {
        metadata.contains("CSAT") -> "CSAT"
        metadata.contains("GS PAPER-1") || metadata.contains("GS PAPER 1") || metadata.contains("GS1") || metadata.contains("GS-1") -> "GS Paper-1"
        question.paper.isNotBlank() -> question.paper
        question.examName.isNotBlank() -> question.examName
        else -> question.examCategory.ifBlank { "PYQ" }
    }
}

@Composable
fun FocusTimerScreen(
    state: ModulesUiState,
    onBack: () -> Unit,
    onSave: (minutes: Int, subjectId: Long?, dateIso: String) -> Unit
) {
    val ext = LocalUpscColors.current
    var running by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var targetMinutes by remember { mutableIntStateOf(25) }
    var targetText by remember { mutableStateOf("25") }
    var subjectId by remember { mutableLongStateOf(-1L) }
    LaunchedEffect(running) {
        if (running) {
            while (running) {
                delay(1000L)
                elapsedSeconds++
            }
        }
    }
    val totalSeconds = (targetMinutes * 60).coerceAtLeast(60)
    val recentLogs = remember(state.studyTimeLogs) { state.studyTimeLogs.filter { it.activityType == "STUDY" }.take(5) }
    val subjectMap = remember(state.subjects) { state.subjects.associateBy { it.id } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { UpscTopBar(title = "ફોકસ ટાઇમર", subtitle = "અભ્યાસ સમય ઑફલાઇન નોંધો", onBack = onBack) }
    ) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                DarkCard(elevated = true, modifier = Modifier.testTag("focus_timer_card")) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        CircularProgressRing(
                            progress = if (totalSeconds == 0) 0f else elapsedSeconds.toFloat() / totalSeconds,
                            centerLabel = formatFocusTime(elapsedSeconds),
                            subLabel = if (running) "ચાલી રહ્યું છે" else "થાંભ્યું",
                            size = 160.dp,
                            strokeWidth = 11.dp,
                            ringColor = ext.primaryPurple
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { running = !running }) {
                                Icon(if (running) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(if (running) "થાંભો" else "શરૂ")
                            }
                            OutlinedButton(onClick = { running = false; elapsedSeconds = 0 }) { Text("રીસેટ") }
                        }
                    }
                }
            }
            item {
                DarkCard {
                    Text("ટાર્ગેટ અને વિષય", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = targetText,
                        onValueChange = {
                            targetText = it
                            it.toIntOrNull()?.let { minutes -> targetMinutes = minutes.coerceIn(1, 600) }
                        },
                        label = { Text("ટાર્ગેટ (મિનિટ)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterPill("વિષય નહીં", subjectId == -1L, { subjectId = -1L })
                        state.subjects.forEach { subject -> FilterPill(subject.name, subjectId == subject.id, { subjectId = subject.id }) }
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        val minutes = ((elapsedSeconds + 59) / 60).coerceAtLeast(1)
                        onSave(minutes, subjectId.takeIf { it != -1L }, DateTimeUtils.todayIso())
                        running = false
                        elapsedSeconds = 0
                    },
                    enabled = elapsedSeconds >= 60,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("અભ્યાસ સમય સાચવો (૧ મિનિટ પછી સક્રિય)")
                }
            }
            item {
                Text("તાજેતરના અભ્યાસ સમય", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            if (recentLogs.isEmpty()) {
                item { EmptyStateCard(icon = Icons.Default.Timer, title = "હજુ સમય નોંધાયો નથી", subtitle = "ટાઇમર શરૂ કરીને ઓછામાં ઓછો એક મિનિટ પૂર્ણ કરો.") }
            } else {
                items(recentLogs, key = { it.id }) { log ->
                    DarkCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(log.dateIso, style = MaterialTheme.typography.bodyMedium)
                                Text(subjectMap[log.subjectId]?.name ?: "સામાન્ય અભ્યાસ", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                            }
                            Text("${log.durationMinutes} મિનિટ", style = MaterialTheme.typography.titleSmall, color = ext.primaryPurple, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

private fun formatFocusTime(totalSeconds: Int): String {
    val seconds = totalSeconds.coerceAtLeast(0)
    return "%02d:%02d".format(seconds / 60, seconds % 60)
}
