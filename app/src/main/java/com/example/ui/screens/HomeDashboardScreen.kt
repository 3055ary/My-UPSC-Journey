package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.CapsuleEntity
import com.example.data.db.DashboardTileConfigEntity
import com.example.data.db.StudyTaskEntity
import com.example.data.db.TargetExamEntity
import com.example.data.seed.MicrothemeSeedData
import com.example.ui.components.CircularProgressRing
import com.example.ui.components.DarkCard
import com.example.ui.components.DateTimeUtils
import com.example.ui.components.FilterPill
import com.example.ui.components.GradientHeroCard
import com.example.ui.components.LavenderFeatureCard
import com.example.ui.components.PastelQuickTile
import com.example.ui.components.StatBadgePill
import com.example.ui.theme.LocalUpscColors
import com.example.ui.theme.PastelAmberBg
import com.example.ui.theme.PastelAmberIcon
import com.example.ui.theme.PastelBlueBg
import com.example.ui.theme.PastelBlueIcon
import com.example.ui.theme.PastelGreenBg
import com.example.ui.theme.PastelGreenIcon
import com.example.ui.theme.PastelRoseBg
import com.example.ui.theme.PastelRoseIcon
import com.example.ui.viewmodel.HomeSyllabusUiState

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeDashboardScreen(
    state: HomeSyllabusUiState,
    onNavigateRoute: (String) -> Unit,
    onUpdateUserName: (String) -> Unit,
    onNextQuote: () -> Unit,
    onSaveExam: (String, String, String, Long) -> Unit,
    onDeleteExam: (TargetExamEntity) -> Unit,
    onToggleTask: (StudyTaskEntity) -> Unit,
    onAddQuickTask: (String, String, Int, Int, Long?, Boolean, Boolean) -> Unit,
    onLogStudyTime: (Int, Long?, String) -> Unit,
    onMoveTile: (DashboardTileConfigEntity, Int) -> Unit,
    onRenameTile: (DashboardTileConfigEntity, String, String) -> Unit,
    onDeleteOrHideTile: (DashboardTileConfigEntity) -> Unit,
    onAddCustomTile: (String, String, String) -> Unit,
    onRestoreTiles: () -> Unit,
    capsules: List<CapsuleEntity> = emptyList()
) {
    val ext = LocalUpscColors.current
    val today = remember { DateTimeUtils.todayIso() }
    val epochDay = remember { DateTimeUtils.currentEpochDay() }

    var taskFilter by remember { mutableStateOf("TODAY") }
    var showEditNameDialog by remember { mutableStateOf(false) }
    var showAddExamDialog by remember { mutableStateOf(false) }
    var editingTargetExam by remember { mutableStateOf<TargetExamEntity?>(null) }
    var showQuickTaskDialog by remember { mutableStateOf(false) }
    var showLogTimeDialog by remember { mutableStateOf(false) }
    var selectedTileForAction by remember { mutableStateOf<DashboardTileConfigEntity?>(null) }
    var showRenameTileDialog by remember { mutableStateOf<DashboardTileConfigEntity?>(null) }
    var showAddTileDialog by remember { mutableStateOf(false) }
    var showUpdateNotificationModal by remember { mutableStateOf(false) }

    val todayTasks = state.tasks.filter { it.dateIso == today }
    val completedToday = todayTasks.count { it.isCompleted }
    val pendingAll = state.tasks.filter { !it.isCompleted }
    val todayRevisions = todayTasks.filter { it.isRevision }
    val upcomingRevisions = state.tasks.filter { it.isRevision && !it.isCompleted && it.dateIso > today }
    val dueFlashcards = state.flashcards.count { it.nextReviewEpochDay <= epochDay }
    val todayMinutes = state.studyTimeLogs.filter { it.dateIso == today }.sumOf { it.durationMinutes }
    val targetMinutes = state.preferences.dailyStudyTargetMinutes.coerceAtLeast(1)

    val dailyProgress = remember(todayTasks, todayMinutes, targetMinutes) {
        val taskRatio = if (todayTasks.isNotEmpty()) completedToday.toFloat() / todayTasks.size else 0f
        val timeRatio = (todayMinutes.toFloat() / targetMinutes).coerceIn(0f, 1f)
        if (todayTasks.isNotEmpty()) (taskRatio * 0.6f + timeRatio * 0.4f).coerceIn(0f, 1f) else timeRatio
    }

    val filteredTasks = remember(state.tasks, taskFilter, today) {
        when (taskFilter) {
            "TODAY" -> state.tasks.filter { it.dateIso == today }
            "PENDING" -> state.tasks.filter { !it.isCompleted }
            "UPCOMING" -> state.tasks.filter { it.dateIso > today }
            "IMPORTANT" -> state.tasks.filter { it.priority == "IMPORTANT" && !it.isCompleted }
            else -> todayTasks
        }
    }

    val quote = MicrothemeSeedData.motivationalQuotes.getOrElse(
        state.preferences.currentQuoteIndex % MicrothemeSeedData.motivationalQuotes.size
    ) { MicrothemeSeedData.motivationalQuotes.first() }

    val visibleTiles = state.dashboardTiles.filter { it.isVisible }.sortedBy { it.sortOrder }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Top Greeting Profile Header (Matches Reference Screenshot)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .combinedClickable(onClick = { onNavigateRoute("profile") })
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(ext.lavenderCardBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = state.preferences.userName.firstOrNull()?.uppercase() ?: "U",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = ext.primaryPurple
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = DateTimeUtils.gujaratiGreeting(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = state.preferences.userName,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = { showEditNameDialog = true },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "નામ બદલો",
                                    tint = ext.lavenderAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatBadgePill(
                        icon = Icons.Default.LocalFireDepartment,
                        text = "${state.preferences.studyStreakDays}",
                        tint = ext.gold
                    )
                    StatBadgePill(
                        icon = Icons.Default.Timer,
                        text = "${todayMinutes}m",
                        tint = ext.cyan,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .combinedClickable(onClick = { showLogTimeDialog = true })
                    )
                }
            }
        }

        // Reference-style mission snapshot. The existing hero and all lower cards remain below it.
        item {
            DashboardMissionCard(
                state = state,
                capsuleCount = capsules.size,
                onOpenAnalytics = { onNavigateRoute("analytics") },
                onOpenCapsules = { onNavigateRoute("capsules") },
                onOpenPreviousPapers = { onNavigateRoute("previous_papers") },
                onOpenSubjectQuizzes = { onNavigateRoute("subject_quizzes") },
                onOpenFocusTimer = { onNavigateRoute("focus_timer") }
            )
        }

        // 2. Hero Motivational & Daily Target Card
        if (state.preferences.showQuoteCard) {
            item {
                GradientHeroCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = DateTimeUtils.gujaratiDateBanner(today),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.80f)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = ext.gold.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, ext.gold.copy(alpha = 0.65f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.EmojiEvents,
                                        contentDescription = null,
                                        tint = ext.gold,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "UPSC • GPSC મિશન",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFFFE599)
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "“${quote.first}”",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = quote.second,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.84f)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressRing(
                                progress = dailyProgress,
                                centerLabel = "${(dailyProgress * 100).toInt()}%",
                                subLabel = "Today",
                                size = 78.dp,
                                ringColor = ext.gold,
                                trackColorOverride = Color.White.copy(alpha = 0.22f),
                                centerLabelColor = Color.White,
                                subLabelColor = Color.White.copy(alpha = 0.80f)
                            )
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .combinedClickable(onClick = onNextQuote),
                                shape = RoundedCornerShape(50),
                                color = Color.White.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = "નવો વિચાર",
                                        tint = Color(0xFFFFE599),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("નવો વિચાર", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "દૈનિક લક્ષ્ય: $todayMinutes / $targetMinutes મિનિટ",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                        TextButton(onClick = { showLogTimeDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                            Spacer(Modifier.width(4.dp))
                            Text("સમય ઉમેરો", color = Color.White)
                        }
                    }
                }
            }
        }

        // 2.4 Live 3D Mind-Map hub — everything driven from one 3D map
        item {
            DarkCard(
                onClick = { onNavigateRoute("mind_map") },
                elevated = true,
                accentBorder = ext.cyan.copy(alpha = 0.55f),
                modifier = Modifier.testTag("home_mind_map_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ext.cyan.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.AccountTree,
                            contentDescription = null,
                            tint = ext.cyan,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "3D માઇન્ડ મેપ (Live)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "એક્ઝામ → વિષય → માઇક્રોથીમ → બધા મોડ્યુલ • ડ્રેગ-ઝૂમ-ટેપ",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = ext.cyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // 2.5 UPSC AI Study Studio — Flagship Tools (Likho Eval, Exact PDF→PYQ, EN→GU/HI Translator)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ext.gold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "AI અભ્યાસ સ્ટુડિયો (Study Studio)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = ext.emerald.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "UPSC • GPSC",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ext.emerald
                        )
                    }
                }
                DarkCard(
                    onClick = { onNavigateRoute("mains_ai_evaluator") },
                    elevated = true,
                    accentBorder = ext.emerald.copy(alpha = 0.55f),
                    modifier = Modifier.testTag("home_ai_eval_studio_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(ext.emerald.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ext.emerald, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "AI Answer Evaluation (Likho)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "હસ્તલિખિત ફોટા/PDF • લાલ-પેન માર્જિન એનોટેશન • Model Answer & PDF",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = ext.emerald, modifier = Modifier.size(18.dp))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DarkCard(
                        onClick = { onNavigateRoute("pyq_import") },
                        accentBorder = ext.gold.copy(alpha = 0.5f),
                        modifier = Modifier.weight(1f).testTag("home_verbatim_pyq_card")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = ext.gold, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "PDF → Exact PYQ",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "જેવું છે તેવું લખાણ",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted,
                            maxLines = 1
                        )
                    }
                    DarkCard(
                        onClick = { onNavigateRoute("doc_translator") },
                        accentBorder = ext.cyan.copy(alpha = 0.5f),
                        modifier = Modifier.weight(1f).testTag("home_translator_card")
                    ) {
                        Icon(Icons.Default.Translate, contentDescription = null, tint = ext.cyan, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "PDF / Photo Translator",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "EN → ગુજરાતી / हिन्दी",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // 3. Prominent "Update Notification" Action Card
        item {
            DarkCard(
                onClick = { showUpdateNotificationModal = true },
                accentBorder = ext.brightViolet,
                elevated = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("update_notification_button")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(ext.primaryPurple),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.SystemUpdate,
                                contentDescription = "Update Notification",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Update Notification",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "GitHub Releases API થી નવી આવૃત્તિ તપાસો",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textMuted
                            )
                        }
                    }
                    Button(
                        onClick = { showUpdateNotificationModal = true },
                        colors = ButtonDefaults.buttonColors(containerColor = ext.brightViolet),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text(
                            text = "Check",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // 4. Target Exam Countdown Section
        if (state.preferences.showCountdownCard) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Flag, contentDescription = null, tint = ext.coral, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "લક્ષ્ય પરીક્ષાઓ કાઉન્ટડાઉન",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Row {
                            TextButton(
                                onClick = { onNavigateRoute("catalog_manager") },
                                modifier = Modifier.testTag("home_catalog_manager_btn")
                            ) {
                                Text("મેનેજર", color = ext.cyan)
                            }
                            TextButton(
                                onClick = { editingTargetExam = null; showAddExamDialog = true },
                                modifier = Modifier.testTag("add_exam_button")
                            ) {
                                Text("+ નવી પરીક્ષા", color = ext.primaryPurple, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (state.targetExams.isEmpty()) {
                        DarkCard(onClick = { editingTargetExam = null; showAddExamDialog = true }) {
                            Text(
                                text = "હજુ કોઈ લક્ષ્ય પરીક્ષા ઉમેરેલી નથી. '+ નવી પરીક્ષા' પર ક્લિક કરીને ઉમેરો.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            state.targetExams.forEach { exam ->
                                val daysLeft = DateTimeUtils.daysUntil(exam.examDateIso)
                                DarkCard(
                                    modifier = Modifier.width(220.dp),
                                    elevated = true
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = exam.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { editingTargetExam = exam; showAddExamDialog = true },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = "નામ બદલો", tint = ext.lavenderAccent, modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(
                                            onClick = { onDeleteExam(exam) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "કાઢી નાખો", tint = ext.coral, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Text(
                                        text = if (daysLeft != null && daysLeft >= 0) "$daysLeft દિવસ બાકી" else exam.examDateIso,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = ext.gold
                                    )
                                    Text(
                                        text = exam.examDateIso,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Today's Tasks & Revisions Section
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "આજના કાર્યો (Tasks & Revisions)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "$completedToday of ${todayTasks.size} પૂર્ણ (આજે) • ${pendingAll.size} બાકી",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .combinedClickable(onClick = { showQuickTaskDialog = true })
                                .testTag("quick_add_task_button"),
                            shape = CircleShape,
                            color = ext.brightViolet
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Add, contentDescription = "નવું કાર્ય", tint = Color.White)
                            }
                        }
                        CircularProgressRing(
                            progress = if (todayTasks.isEmpty()) 0f else completedToday.toFloat() / todayTasks.size,
                            centerLabel = if (todayTasks.isEmpty()) "0%" else "${(completedToday * 100 / todayTasks.size)}%",
                            size = 42.dp,
                            strokeWidth = 4.dp,
                            ringColor = ext.brightViolet
                        )
                    }
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterPill("આજ (${todayTasks.size})", taskFilter == "TODAY", { taskFilter = "TODAY" })
                    FilterPill("બાકી (${pendingAll.size})", taskFilter == "PENDING", { taskFilter = "PENDING" })
                    FilterPill("આગામી", taskFilter == "UPCOMING", { taskFilter = "UPCOMING" })
                    FilterPill("મહત્વપૂર્ણ", taskFilter == "IMPORTANT", { taskFilter = "IMPORTANT" })
                }

                if (filteredTasks.isEmpty()) {
                    DarkCard(onClick = { showQuickTaskDialog = true }) {
                        Text(
                            text = "આજના દિવસ માટે કોઈ ટાસ્ક શેડ્યૂલ નથી. '+' દબાવી નવું કાર્ય ઉમેરો.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        items(filteredTasks.take(5), key = { it.id }) { task ->
            DarkCard(onClick = { onToggleTask(task) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (task.isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = "પૂર્ણ સ્થિતિ",
                            tint = if (task.isCompleted) ext.emerald else ext.brightViolet
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${task.dateIso} • ${DateTimeUtils.formatMinutes12Hour(task.startTimeMinutes)} (${task.durationMinutes}m)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (task.isRevision) ext.cyan else ext.textMuted
                            )
                        }
                    }
                    if (task.priority == "IMPORTANT") {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ext.coral.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "મહત્વપૂર્ણ",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.coral
                            )
                        }
                    }
                }
            }
        }

        // 6. 4 Canonical Pastel Quick Access Tiles (Matches Reference Screenshot)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "લાઇબ્રેરી & અભ્યાસ ફોલ્ડર્સ",
                        style = MaterialTheme.typography.labelLarge,
                        color = ext.primaryPurple
                    )
                    TextButton(onClick = { onNavigateRoute("planner") }) {
                        Text("બધા ટાસ્ક જુઓ →", color = ext.primaryPurple)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PastelQuickTile(
                        title = "My Folders",
                        subtitle = "${state.subjects.size} વિષય ફોલ્ડર્સ",
                        icon = Icons.Default.Folder,
                        backgroundColor = ext.primaryPurple.copy(alpha = 0.11f),
                        iconTint = ext.primaryPurple,
                        onClick = { onNavigateRoute("library") },
                        modifier = Modifier.weight(1f).testTag("pastel_tile_folders")
                    )
                    PastelQuickTile(
                        title = "Study Planner",
                        subtitle = "& Tasks (${pendingAll.size})",
                        icon = Icons.Default.CalendarMonth,
                        backgroundColor = ext.emerald.copy(alpha = 0.12f),
                        iconTint = ext.emerald,
                        onClick = { onNavigateRoute("planner") },
                        modifier = Modifier.weight(1f).testTag("pastel_tile_planner")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PastelQuickTile(
                        title = "Analytics",
                        subtitle = "${state.practiceSessions.size} ટેસ્ટ રિપોર્ટ",
                        icon = Icons.Default.Analytics,
                        backgroundColor = ext.gold.copy(alpha = 0.13f),
                        iconTint = ext.gold,
                        onClick = { onNavigateRoute("analytics") },
                        modifier = Modifier.weight(1f).testTag("pastel_tile_analytics")
                    )
                    PastelQuickTile(
                        title = "Revisions",
                        subtitle = "${todayRevisions.size} આજે • ${upcomingRevisions.size} આગામી",
                        icon = Icons.Default.EmojiEvents,
                        backgroundColor = ext.coral.copy(alpha = 0.12f),
                        iconTint = ext.coral,
                        onClick = { onNavigateRoute("revisions") },
                        modifier = Modifier.weight(1f).testTag("pastel_tile_revisions")
                    )
                }
            }
        }

        // 7. Full-Width Light Lavender Feature Cards (Matches Reference Screenshot)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LavenderFeatureCard(
                    title = "દૈનિક રૂટિન & આદતો",
                    subtitle = "સ્ટ્રીક્સ • અભ્યાસ સમય • આજના રિવિઝન",
                    icon = Icons.Default.LocalFireDepartment,
                    onClick = { onNavigateRoute("revisions") },
                    centeredLayout = true
                )
                LavenderFeatureCard(
                    title = "MCQ SHEET & પ્રેક્ટિસ સેન્ટર",
                    subtitle = "વિષય સંચાલન • પ્રશ્ન બેંક (${state.pyqQuestions.size}) • લાઇવ ટેસ્ટ • પરિણામ વિશ્લેષણ",
                    icon = Icons.Default.Quiz,
                    onClick = { onNavigateRoute("pyq_hub") }
                )
                LavenderFeatureCard(
                    title = "PYQ Import Center (Exact PDF + Offline)",
                    subtitle = "AI સચોટ PDF/Photo → PYQ • Bulk Text • Structured Import",
                    icon = Icons.Default.PictureAsPdf,
                    onClick = { onNavigateRoute("pyq_import") },
                    modifier = Modifier.testTag("lavender_offline_pyq_import_card")
                )
                LavenderFeatureCard(
                    title = "Smart Flash Cards (${state.flashcards.size})",
                    subtitle = "$dueFlashcards બાકી • Leitner 5-Box સ્પેસ્ડ રિપીટિશન",
                    icon = Icons.Default.Style,
                    onClick = { onNavigateRoute("flashcards") },
                    modifier = Modifier.testTag("lavender_flashcards_card")
                )
            }
        }

        // 8. Subject-wise Progress Snapshot
        item {
            val masteredMicrothemes = state.microthemes.count { it.isMastered }
            DarkCard(onClick = { onNavigateRoute("syllabus") }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "વિષયવાર પ્રગતિ ($masteredMicrothemes/${state.microthemes.size} માઇક્રોથીમ્સ)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = ext.primaryPurple, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.height(10.dp))
                state.subjects.take(4).forEach { subject ->
                    val micros = state.microthemes.filter { it.subjectId == subject.id }
                    val mastered = micros.count { it.isMastered }
                    val ratio = if (micros.isNotEmpty()) mastered.toFloat() / micros.size else 0f
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(subject.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                            Text("$mastered/${micros.size}", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        }
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = DateTimeUtils.parseColorHex(subject.colorHex),
                            trackColor = ext.cardBorder.copy(alpha = 0.45f)
                        )
                    }
                }
            }
        }

        // 9. Customizable Quick Access Shortcuts
        if (state.preferences.showQuickAccessSection) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("કસ્ટમ શોર્ટકટ ટાઇલ્સ", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                        Text(
                            text = "ખસેડવા કે દૂર કરવા ટાઇલ પર લાંબો સમય દબાવો",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                    Row {
                        IconButton(onClick = { showAddTileDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = "કસ્ટમ ટાઇલ ઉમેરો", tint = ext.primaryPurple)
                        }
                        IconButton(onClick = onRestoreTiles) {
                            Icon(Icons.Default.Tune, contentDescription = "ટાઇલ્સ રીસેટ કરો", tint = ext.textMuted)
                        }
                    }
                }
            }

            val rows = visibleTiles.chunked(2)
            items(rows) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { tile ->
                        val accent = DateTimeUtils.parseColorHex(tile.accentColorHex, ext.brightViolet)
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .combinedClickable(
                                    onClick = { onNavigateRoute(tile.routeKey) },
                                    onLongClick = { selectedTileForAction = tile }
                                )
                                .testTag("dashboard_tile_${tile.tileKey}"),
                            shape = RoundedCornerShape(18.dp),
                            color = ext.cardSurface,
                            border = BorderStroke(1.dp, ext.cardBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(accent.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = tileIconForRoute(tile.routeKey),
                                        contentDescription = tile.title,
                                        tint = accent
                                    )
                                }
                                Text(
                                    text = tile.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = tile.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        // 10. Recent Practice & Activity Summary
        if (state.practiceSessions.isNotEmpty()) {
            item {
                val latest = state.practiceSessions.first()
                DarkCard(onClick = { onNavigateRoute("analytics") }) {
                    Text("તાજેતરની પ્રવૃત્તિ & પ્રદર્શન", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${latest.title} • ${latest.correctCount}/${latest.totalQuestions} સાચા (${"%.1f".format(latest.accuracyPercent)}%)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.emerald
                    )
                }
            }
        }
    }

    // Dialogs
    if (showEditNameDialog) {
        var nameInput by remember { mutableStateOf(state.preferences.userName) }
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("પ્રોફાઇલ નામ બદલો") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("તમારું નામ") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateUserName(nameInput)
                    showEditNameDialog = false
                }) { Text("સાચવો") }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) { Text("રદ કરો") }
            }
        )
    }

    if (showAddExamDialog) {
        var examName by remember(editingTargetExam) { mutableStateOf(editingTargetExam?.name ?: "UPSC Prelims 2027") }
        var examDate by remember(editingTargetExam) { mutableStateOf(editingTargetExam?.examDateIso ?: "2027-05-23") }
        var examNotes by remember(editingTargetExam) { mutableStateOf(editingTargetExam?.targetNotes.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showAddExamDialog = false; editingTargetExam = null },
            containerColor = ext.cardElevated,
            title = { Text(if (editingTargetExam == null) "નવી લક્ષ્ય પરીક્ષા ઉમેરો" else "લક્ષ્ય પરીક્ષા સંપાદિત કરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = examName, onValueChange = { examName = it }, label = { Text("પરીક્ષાનું નામ") })
                    OutlinedTextField(value = examDate, onValueChange = { examDate = it }, label = { Text("તારીખ (YYYY-MM-DD)") })
                    OutlinedTextField(value = examNotes, onValueChange = { examNotes = it }, label = { Text("નોંધ (વૈકલ્પિક)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveExam(examName, examDate, examNotes, editingTargetExam?.id ?: 0L)
                    showAddExamDialog = false
                    editingTargetExam = null
                }) { Text(if (editingTargetExam == null) "ઉમેરો" else "સાચવો") }
            },
            dismissButton = {
                TextButton(onClick = { showAddExamDialog = false; editingTargetExam = null }) { Text("રદ કરો") }
            }
        )
    }

    if (showQuickTaskDialog) {
        var title by remember { mutableStateOf("") }
        var hour by remember { mutableIntStateOf(9) }
        var duration by remember { mutableIntStateOf(60) }
        var important by remember { mutableStateOf(false) }
        var scheduleRevisions by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showQuickTaskDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("આજનું નવું કાર્ય / ટોપિક") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("કાર્ય કે ટોપિકનું નામ") })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = hour.toString(),
                            onValueChange = { hour = it.toIntOrNull()?.coerceIn(0, 23) ?: hour },
                            label = { Text("કલાક (0-23)") },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = duration.toString(),
                            onValueChange = { duration = it.toIntOrNull()?.coerceIn(10, 480) ?: duration },
                            label = { Text("મિનિટ") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = important, onCheckedChange = { important = it })
                        Text("મહત્વપૂર્ણ")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = scheduleRevisions, onCheckedChange = { scheduleRevisions = it })
                        Text("આપોઆપ +1,3,7,15,30 રિવિઝન ઉમેરો")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAddQuickTask(title, today, hour * 60, duration, null, important, scheduleRevisions)
                    showQuickTaskDialog = false
                }) { Text("ઉમેરો") }
            },
            dismissButton = {
                TextButton(onClick = { showQuickTaskDialog = false }) { Text("રદ કરો") }
            }
        )
    }

    if (showLogTimeDialog) {
        var minsText by remember { mutableStateOf("45") }
        AlertDialog(
            onDismissRequest = { showLogTimeDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("અભ્યાસ સમય ઉમેરો") },
            text = {
                OutlinedTextField(
                    value = minsText,
                    onValueChange = { minsText = it },
                    label = { Text("મિનિટ (દા.ત. 45)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val m = minsText.toIntOrNull() ?: 0
                    if (m > 0) onLogStudyTime(m, null, today)
                    showLogTimeDialog = false
                }) { Text("નોંધો") }
            },
            dismissButton = {
                TextButton(onClick = { showLogTimeDialog = false }) { Text("રદ કરો") }
            }
        )
    }

    selectedTileForAction?.let { tile ->
        AlertDialog(
            onDismissRequest = { selectedTileForAction = null },
            containerColor = ext.cardElevated,
            title = { Text(tile.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            onMoveTile(tile, -1)
                            selectedTileForAction = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("ઉપર ખસેડો (Move Up)")
                    }
                    OutlinedButton(
                        onClick = {
                            onMoveTile(tile, 1)
                            selectedTileForAction = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.ArrowDownward, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("નીચે ખસેડો (Move Down)")
                    }
                    OutlinedButton(
                        onClick = {
                            showRenameTileDialog = tile
                            selectedTileForAction = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("નામ / વિગત બદલો (Rename / Edit)")
                    }
                    Button(
                        onClick = {
                            onDeleteOrHideTile(tile)
                            selectedTileForAction = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ext.coral),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (tile.isCustom) "કાઢી નાખો (Delete)" else "ડેશબોર્ડથી છુપાવો")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedTileForAction = null }) { Text("બંધ કરો") }
            }
        )
    }

    showRenameTileDialog?.let { tile ->
        var title by remember { mutableStateOf(tile.title) }
        var sub by remember { mutableStateOf(tile.subtitle) }
        AlertDialog(
            onDismissRequest = { showRenameTileDialog = null },
            containerColor = ext.cardElevated,
            title = { Text("ટાઇલ સંપાદિત કરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("શીર્ષક") })
                    OutlinedTextField(value = sub, onValueChange = { sub = it }, label = { Text("પેટા-શીર્ષક") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onRenameTile(tile, title, sub)
                    showRenameTileDialog = null
                }) { Text("સાચવો") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameTileDialog = null }) { Text("રદ કરો") }
            }
        )
    }

    if (showAddTileDialog) {
        var title by remember { mutableStateOf("") }
        var sub by remember { mutableStateOf("") }
        var route by remember { mutableStateOf("library") }
        AlertDialog(
            onDismissRequest = { showAddTileDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("નવો ડેશબોર્ડ શોર્ટકટ / ફોલ્ડર") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("નામ") })
                    OutlinedTextField(value = sub, onValueChange = { sub = it }, label = { Text("વિગત") })
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("library" to "લાઇબ્રેરી", "current_affairs" to "કરંટ અફેર્સ", "mains" to "મેઇન્સ", "flashcards" to "ફ્લેશકાર્ડ્સ", "pyq_import" to "PYQ Import").forEach { (r, label) ->
                            FilterPill(label, route == r, { route = r })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAddCustomTile(title, sub, route)
                    showAddTileDialog = false
                }) { Text("ઉમેરો") }
            },
            dismissButton = {
                TextButton(onClick = { showAddTileDialog = false }) { Text("રદ કરો") }
            }
        )
    }

    if (showUpdateNotificationModal) {
        UpdateNotificationModal(
            onDismiss = { showUpdateNotificationModal = false }
        )
    }
}

private fun tileIconForRoute(route: String): ImageVector = when (route) {
    "microthemes" -> Icons.Default.School
    "flashcards" -> Icons.Default.Style
    "pyq_import" -> Icons.Default.PictureAsPdf
    "pyq_bank" -> Icons.Default.Quiz
    "planner" -> Icons.Default.CalendarMonth
    "mcq_test" -> Icons.Default.EditNote
    "omr_sheet" -> Icons.Default.GridView
    "linked_pyq" -> Icons.Default.Link
    "mains" -> Icons.Default.Book
    "mains_ai_evaluator" -> Icons.Default.AutoAwesome
    "doc_translator" -> Icons.Default.Translate
    "library" -> Icons.Default.Folder
    "current_affairs" -> Icons.Default.Newspaper
    "analytics" -> Icons.Default.Analytics
    else -> Icons.Default.Folder
}
