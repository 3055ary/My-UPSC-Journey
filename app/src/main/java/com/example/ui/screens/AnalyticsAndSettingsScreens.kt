package com.example.ui.screens

import com.example.ui.launchSafe
import android.content.Intent
import android.widget.Toast
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.firebase.GoogleSignInButton
import com.example.data.mains.DEFAULT_DAILY_AI_LIMIT
import com.example.ui.components.CircularProgressRing
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DarkCard
import com.example.ui.components.DateTimeUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.DarkThemeStyle
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.ModulesUiState
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

@Composable
fun AnalyticsScreen(
    state: ModulesUiState,
    onOpenMicrothemeAnalysis: () -> Unit = {}
) {
    val ext = LocalUpscColors.current
    val today = remember { DateTimeUtils.todayIso() }
    val weekAgo = remember { DateTimeUtils.addDaysToIso(today, -6) }
    val monthAgo = remember { DateTimeUtils.addDaysToIso(today, -29) }

    var tab by remember { mutableStateOf("OVERALL") } // OVERALL, PRELIMS, MAINS

    val dailyMins = state.studyTimeLogs.filter { it.dateIso == today }.sumOf { it.durationMinutes }
    val weeklyMins = state.studyTimeLogs.filter { it.dateIso in weekAgo..today }.sumOf { it.durationMinutes }
    val monthlyMins = state.studyTimeLogs.filter { it.dateIso in monthAgo..today }.sumOf { it.durationMinutes }
    val totalHours = state.studyTimeLogs.sumOf { it.durationMinutes } / 60.0

    val responsesAttempted = state.responses.filter { it.selectedOption.isNotBlank() }
    val pyqCorrect = responsesAttempted.count { it.isCorrect }
    val pyqIncorrect = responsesAttempted.count { !it.isCorrect }
    val pyqAccuracy = if (responsesAttempted.isNotEmpty()) (pyqCorrect * 100f) / responsesAttempted.size else 0f

    val totalMicros = state.microthemes.size.coerceAtLeast(1)
    val masteredMicros = state.microthemes.count { it.isMastered }
    val totalTopics = state.topics.size
    val completedTopics = state.topics.count { it.isCompleted }

    val knownCards = state.flashcards.count { it.status == "KNOWN" }
    val totalCards = state.flashcards.size

    val revisions = state.tasks.filter { it.isRevision }
    val completedRevisions = revisions.count { it.isCompleted }

    val hasAnyActivity = state.studyTimeLogs.isNotEmpty() ||
        responsesAttempted.isNotEmpty() ||
        state.mainsAnswers.isNotEmpty() ||
        totalCards > 0 ||
        completedTopics > 0 ||
        masteredMicros > 0

    val prelimsScore = if (responsesAttempted.isNotEmpty() || masteredMicros > 0) {
        ((pyqAccuracy * 0.6f) + ((masteredMicros * 100f / totalMicros) * 0.4f)).coerceIn(0f, 100f)
    } else 0f

    val mainsScore = if (state.mainsAnswers.isNotEmpty()) {
        (state.mainsAnswers.count { !it.isDraft } * 10f).coerceIn(0f, 100f)
    } else 0f

    val overallScore = ((prelimsScore + mainsScore) / 2f).coerceIn(0f, 100f)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text("પ્રગતિ અને એનાલિટિક્સ ચાર્ટ", style = MaterialTheme.typography.headlineSmall)
                Text("પ્રિલિમ્સ, મેઇન્સ અને સમગ્ર અભ્યાસનું વાસ્તવિક મૂલ્યાંકન", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
            }
        }

        item {
            PreparationAnalyticsOverview(state)
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterPill("સમગ્ર", tab == "OVERALL", { tab = "OVERALL" }, Modifier.weight(1f))
                FilterPill("પ્રિલિમ્સ", tab == "PRELIMS", { tab = "PRELIMS" }, Modifier.weight(1f))
                FilterPill("મેઇન્સ", tab == "MAINS", { tab = "MAINS" }, Modifier.weight(1f))
            }
        }
        item {
            DarkCard(
                onClick = onOpenMicrothemeAnalysis,
                accentBorder = ext.gold.copy(alpha = 0.5f),
                modifier = Modifier.testTag("analytics_microtheme_analysis_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("માઇક્રો થીમ PYQ એનાલિસિસ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ext.gold)
                        Spacer(Modifier.height(2.dp))
                        Text("સૌથી વધુ થી ઓછા PYQ ક્રમ અને Top 10, 20, 30 Imp માઇક્રો થીમ્સ જુઓ", style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
                    }
                    Icon(Icons.Default.Analytics, contentDescription = null, tint = ext.gold)
                }
            }
        }

        if (!hasAnyActivity) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Analytics,
                    title = "હજુ કોઈ વાસ્તવિક અભ્યાસ ડેટા નથી",
                    subtitle = "જ્યારે તમે PYQ પ્રેક્ટિસ, ફ્લેશકાર્ડ્સ, મેઇન્સ જવાબ કે અભ્યાસ સમય નોંધશો, ત્યારે અહીં વાસ્તવિક Room ડેટા આધારિત વિશ્લેષણ દેખાશે."
                )
            }
        } else {
            item {
                val activeScore = when (tab) {
                    "PRELIMS" -> prelimsScore
                    "MAINS" -> mainsScore
                    else -> overallScore
                }
                DarkCard(elevated = true) {
                    Text("કુલ પરીક્ષા સજ્જતા (Readiness)", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressRing(
                            progress = activeScore / 100f,
                            centerLabel = "${activeScore.toInt()}%",
                            subLabel = "તૈયારી",
                            size = 112.dp,
                            strokeWidth = 10.dp,
                            ringColor = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "દૈનિક: ${dailyMins}m • સાપ્તાહિક: ${weeklyMins}m • માસિક: ${monthlyMins}m",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.cyan
                    )
                }
            }

            item {
                DarkCard {
                    Text("પ્રિલિમ્સ vs મેઇન્સ સરખામણી", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    Text("પ્રિલિમ્સ સજ્જતા: ${prelimsScore.toInt()}%", style = MaterialTheme.typography.labelMedium)
                    LinearProgressIndicator(
                        progress = { prelimsScore / 100f },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                        color = ext.cyan
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("મેઇન્સ સજ્જતા: ${mainsScore.toInt()}%", style = MaterialTheme.typography.labelMedium)
                    LinearProgressIndicator(
                        progress = { mainsScore / 100f },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                        color = ext.gold
                    )
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DarkCard(modifier = Modifier.weight(1f)) {
                        Text("કુલ અભ્યાસ", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        Text("${"%.1f".format(totalHours)} કલાક", style = MaterialTheme.typography.titleMedium, color = ext.cyan)
                    }
                    DarkCard(modifier = Modifier.weight(1f)) {
                        Text("અભ્યાસ સાતત્ય", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        Text("${state.preferences.studyStreakDays} દિવસ", style = MaterialTheme.typography.titleMedium, color = ext.gold)
                    }
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DarkCard(modifier = Modifier.weight(1f)) {
                        Text("PYQ પ્રયાસ & ચોકસાઈ", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        Text("${responsesAttempted.size} (${pyqAccuracy.toInt()}%)", style = MaterialTheme.typography.titleMedium, color = ext.emerald)
                        Text("✓ $pyqCorrect  ✗ $pyqIncorrect", style = MaterialTheme.typography.labelSmall)
                    }
                    DarkCard(modifier = Modifier.weight(1f)) {
                        Text("ફ્લેશકાર્ડ & રિવિઝન", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        Text("$knownCards/$totalCards કાર્ડ્સ", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text("રિવિઝન: $completedRevisions/${revisions.size}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            item {
                DarkCard {
                    Text("વિષયવાર સિલેબસ & માઇક્રોથીમ પૂર્ણતા", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    state.subjects.forEach { subj ->
                        val micros = state.microthemes.filter { it.subjectId == subj.id }
                        val mastered = micros.count { it.isMastered }
                        val ratio = if (micros.isNotEmpty()) mastered.toFloat() / micros.size else 0f
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(subj.name, style = MaterialTheme.typography.bodySmall)
                                Text("$mastered/${micros.size} માઇક્રોથીમ્સ", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                            }
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
                                color = DateTimeUtils.parseColorHex(subj.colorHex)
                            )
                        }
                    }
                }
            }

            // Weak subjects from actual responses
            val weakSubjects = state.subjects.mapNotNull { subj ->
                val subjQIds = state.pyqQuestions.filter { it.subjectId == subj.id }.map { it.id }.toSet()
                val att = responsesAttempted.filter { it.questionId in subjQIds }
                if (att.isNotEmpty()) {
                    val acc = (att.count { it.isCorrect } * 100) / att.size
                    subj.name to acc
                } else null
            }.sortedBy { it.second }

            if (weakSubjects.isNotEmpty()) {
                item {
                    DarkCard {
                        Text("નબળા અને મજબૂત વિષયો (વાસ્તવિક ચોકસાઈ)", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        weakSubjects.forEach { (name, acc) ->
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(name, style = MaterialTheme.typography.bodySmall)
                                Text("$acc%", color = if (acc < 50) ext.coral else ext.emerald, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    state: ModulesUiState,
    onBack: () -> Unit,
    onUpdateLanguage: (String) -> Unit,
    onUpdateTheme: (DarkThemeStyle) -> Unit,
    onUpdateFontScale: (Float) -> Unit,
    onUpdateTargets: (Int, Int, Int) -> Unit,
    onUpdateIntervals: (String) -> Unit,
    onUpdateNotifications: (Boolean, Int, Int) -> Unit,
    onUpdateDashboardVisibility: (Boolean, Boolean, Boolean) -> Unit,
    onUpdateFatal5: (String) -> Unit,
    onExportJsonString: suspend () -> String,
    onSaveBackupToUri: (android.net.Uri) -> Unit,
    onRestoreFromUri: (android.net.Uri) -> Unit,
    onRestoreFromJson: (String) -> Unit,
    onExportCloneZipToUri: (android.net.Uri) -> Unit,
    onRestoreCloneZipFromUri: (android.net.Uri) -> Unit,
    onResetDaily: () -> Unit,
    onResetPlans: () -> Unit,
    onFactoryReset: () -> Unit,
    currentUser: FirebaseUser? = null,
    dailyAiCallsUsed: Int = 0,
    dailyAiLimit: Int = DEFAULT_DAILY_AI_LIMIT,
    onSignInSuccess: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onDeleteAllCloudAiData: () -> Unit = {},
    onDeleteAllPyqs: () -> Unit = {},
    onSurvivalBackupNow: () -> Unit = {},
    onSurvivalAutoBackupChange: (Boolean) -> Unit = {}
) {
    val ext = LocalUpscColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val survivalDateFormat = remember {
        java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale("gu", "IN"))
    }

    var studyTargetText by remember(state.preferences.dailyStudyTargetMinutes) {
        mutableStateOf(state.preferences.dailyStudyTargetMinutes.toString())
    }
    var flashTargetText by remember(state.preferences.dailyFlashcardTarget) {
        mutableStateOf(state.preferences.dailyFlashcardTarget.toString())
    }
    var pyqTargetText by remember(state.preferences.dailyPyqTarget) {
        mutableStateOf(state.preferences.dailyPyqTarget.toString())
    }
    var intervalsText by remember(state.preferences.revisionIntervalsCsv) {
        mutableStateOf(state.preferences.revisionIntervalsCsv)
    }
    var fatal5Text by remember(state.preferences.fatal5CriteriaCsv) {
        mutableStateOf(state.preferences.fatal5CriteriaCsv)
    }

    var showPasteRestoreDialog by remember { mutableStateOf(false) }
    var showFactoryResetConfirm by remember { mutableStateOf(false) }
    var showDeleteCloudConfirm by remember { mutableStateOf(false) }
    var showDeleteAllPyqsConfirm by remember { mutableStateOf(false) }
    var authErrorText by remember { mutableStateOf<String?>(null) }
    var showUpdateModal by remember { mutableStateOf(false) }

    val createBackupDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) onSaveBackupToUri(uri)
    }
    val openRestoreDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onRestoreFromUri(uri)
    }
    val createCloneDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) onExportCloneZipToUri(uri)
    }
    val openCloneDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onRestoreCloneZipFromUri(uri)
    }
    val notificationPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onUpdateNotifications(granted, state.preferences.dailyReminderHour, state.preferences.dailyReminderMinute)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "સેટિંગ્સ & ડેટા બેકઅપ",
                subtitle = "ઓફલાઇન સ્ટોરેજ • Google Cloud AI સિંક",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            state.statusMessage?.let { msg ->
                item {
                    DarkCard(accentBorder = ext.emerald) {
                        Text(msg, style = MaterialTheme.typography.bodyMedium, color = ext.emerald)
                    }
                }
            }

            item {
                DarkCard(
                    elevated = true,
                    accentBorder = if (currentUser != null) ext.emerald.copy(alpha = 0.5f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    modifier = Modifier.testTag("settings_cloud_account_card")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.CloudDone,
                            contentDescription = null,
                            tint = if (currentUser != null) ext.emerald else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Google એકાઉન્ટ & Mains AI સિંક", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    if (currentUser != null) {
                        Text(
                            text = "${currentUser.displayName ?: "UPSC Aspirant"} (${currentUser.email ?: currentUser.uid})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (com.example.data.mains.UNLIMITED_AI_EVALUATIONS) {
                                "AI Evaluations: અનલિમિટેડ (∞)"
                            } else {
                                "આજનો AI ઉપયોગ: $dailyAiCallsUsed / $dailyAiLimit કૉલ્સ"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.cyan
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onSignOut,
                                modifier = Modifier.weight(1f).testTag("settings_sign_out_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("સાઇન આઉટ")
                            }
                            OutlinedButton(
                                onClick = { showDeleteCloudConfirm = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.coral),
                                modifier = Modifier.weight(1f).testTag("settings_delete_cloud_btn")
                            ) {
                                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Cloud AI ડિલીટ")
                            }
                        }
                    } else {
                        Text(
                            text = "Mains AI મૂલ્યાંકન, મોક ટેસ્ટ અને સ્માર્ટ નોટ્સ માટે Google વડે સાઇન ઇન કરો. ઓફલાઇન Prelims ડેટા પર કોઈ અસર નહીં થાય.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textMuted
                        )
                        if (!authErrorText.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(authErrorText.orEmpty(), style = MaterialTheme.typography.labelSmall, color = ext.coral)
                        }
                        Spacer(Modifier.height(10.dp))
                        GoogleSignInButton(
                            onAuthSuccess = {
                                authErrorText = null
                                onSignInSuccess()
                            },
                            onAuthError = { authErrorText = it },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            item {
                DarkCard {
                    Text("ભાષા અને થીમ (Theme & Language)", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterPill("ગુજરાતી (પ્રાથમિક)", state.preferences.languageMode == "GU", { onUpdateLanguage("GU") }, Modifier.weight(1f))
                        FilterPill("ગુજરાતી + English", state.preferences.languageMode == "GU_EN", { onUpdateLanguage("GU_EN") }, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("થીમ પસંદ કરો (Select Theme):", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterPill(
                                label = "UPSC Heritage ★",
                                selected = state.preferences.darkThemeStyle == DarkThemeStyle.UPSC_HERITAGE,
                                onClick = { onUpdateTheme(DarkThemeStyle.UPSC_HERITAGE) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterPill(
                                label = "Civil Night ★",
                                selected = state.preferences.darkThemeStyle == DarkThemeStyle.CIVIL_NIGHT,
                                onClick = { onUpdateTheme(DarkThemeStyle.CIVIL_NIGHT) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterPill(
                                label = "Modern Gradient",
                                selected = state.preferences.darkThemeStyle == DarkThemeStyle.MODERN_GRADIENT,
                                onClick = { onUpdateTheme(DarkThemeStyle.MODERN_GRADIENT) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterPill(
                                label = "Green & Mint",
                                selected = state.preferences.darkThemeStyle == DarkThemeStyle.GREEN_MINT,
                                onClick = { onUpdateTheme(DarkThemeStyle.GREEN_MINT) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterPill(
                                label = "Off-White Lavender",
                                selected = state.preferences.darkThemeStyle == DarkThemeStyle.OFFWHITE_LAVENDER,
                                onClick = { onUpdateTheme(DarkThemeStyle.OFFWHITE_LAVENDER) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterPill(
                                label = "Indigo Night",
                                selected = state.preferences.darkThemeStyle == DarkThemeStyle.INDIGO_NIGHT,
                                onClick = { onUpdateTheme(DarkThemeStyle.INDIGO_NIGHT) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterPill(
                                label = "Obsidian AMOLED",
                                selected = state.preferences.darkThemeStyle == DarkThemeStyle.OBSIDIAN_AMOLED,
                                onClick = { onUpdateTheme(DarkThemeStyle.OBSIDIAN_AMOLED) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterPill(
                                label = "Sepia Reading",
                                selected = state.preferences.darkThemeStyle == DarkThemeStyle.SEPIA_READING,
                                onClick = { onUpdateTheme(DarkThemeStyle.SEPIA_READING) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterPill(
                                label = "⚡ Futuristic 3D",
                                selected = state.preferences.darkThemeStyle == DarkThemeStyle.FUTURISTIC,
                                onClick = { onUpdateTheme(DarkThemeStyle.FUTURISTIC) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            item {
                DarkCard {
                    Text("ફૉન્ટ સાઇઝ (Font Size)", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterPill("A- (નાનું)", state.preferences.fontScale <= 0.9f, { onUpdateFontScale(0.85f) }, Modifier.weight(1f))
                        FilterPill("Default", state.preferences.fontScale in 0.95f..1.05f, { onUpdateFontScale(1.0f) }, Modifier.weight(1f))
                        FilterPill("A+ (મોટું)", state.preferences.fontScale >= 1.1f, { onUpdateFontScale(1.15f) }, Modifier.weight(1f))
                    }
                }
            }

            item {
                DarkCard {
                    Text("દૈનિક ટાર્ગેટ અને રિવિઝન અંતરાલ", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = studyTargetText, onValueChange = { studyTargetText = it }, label = { Text("અભ્યાસ (m)") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = flashTargetText, onValueChange = { flashTargetText = it }, label = { Text("કાર્ડ્સ") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = pyqTargetText, onValueChange = { pyqTargetText = it }, label = { Text("PYQs") }, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        onUpdateTargets(
                            studyTargetText.toIntOrNull() ?: 240,
                            flashTargetText.toIntOrNull() ?: 25,
                            pyqTargetText.toIntOrNull() ?: 20
                        )
                    }, modifier = Modifier.fillMaxWidth()) { Text("ટાર્ગેટ સાચવો") }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = intervalsText,
                        onValueChange = { intervalsText = it },
                        label = { Text("સ્પેસ્ડ રિપીટિશન / રિવિઝન દિવસો (અલ્પવિરામથી)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = { onUpdateIntervals(intervalsText) }, modifier = Modifier.fillMaxWidth()) {
                        Text("રિવિઝન અંતરાલ અપડેટ કરો")
                    }
                }
            }

            item {
                DarkCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("લોકલ રિમાઇન્ડર નોટિફિકેશન", style = MaterialTheme.typography.titleSmall)
                            Text("દૈનિક રિવિઝન અને બાકી ફ્લેશકાર્ડ્સ માટે", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        }
                        Switch(
                            checked = state.preferences.notificationsEnabled,
                            onCheckedChange = { enable ->
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onUpdateNotifications(enable, state.preferences.dailyReminderHour, state.preferences.dailyReminderMinute)
                                }
                            }
                        )
                    }
                }
            }

            item {
                val tts = com.example.ui.components.rememberGlobalTts()
                val notifOn by tts.notificationEnabled.collectAsState()
                val ttsPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    if (granted) tts.setNotificationEnabled(true)
                }
                DarkCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("વાંચન બહાર પણ દેખાય", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "સ્ટેટસ-બાર/લોક સ્ક્રીન નોટિફિકેશન + play/pause/stop • ઍપ બહાર પણ વાંચન ચાલુ રહે",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                        Switch(
                            checked = notifOn,
                            onCheckedChange = { enable ->
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    ttsPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    tts.setNotificationEnabled(enable)
                                }
                            }
                        )
                    }
                }
            }

            item {
                DarkCard {
                    Text("ડેશબોર્ડ કસ્ટમાઇઝેશન અને Fatal5 માપદંડ", style = MaterialTheme.typography.titleMedium)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("મોટિવેશનલ ક્વોટ કાર્ડ")
                        Switch(
                            checked = state.preferences.showQuoteCard,
                            onCheckedChange = { onUpdateDashboardVisibility(it, state.preferences.showCountdownCard, state.preferences.showQuickAccessSection) }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("લક્ષ્ય પરીક્ષા કાઉન્ટડાઉન")
                        Switch(
                            checked = state.preferences.showCountdownCard,
                            onCheckedChange = { onUpdateDashboardVisibility(state.preferences.showQuoteCard, it, state.preferences.showQuickAccessSection) }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("ઝડપી ઍક્સેસ ટાઇલ્સ")
                        Switch(
                            checked = state.preferences.showQuickAccessSection,
                            onCheckedChange = { onUpdateDashboardVisibility(state.preferences.showQuoteCard, state.preferences.showCountdownCard, it) }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = fatal5Text,
                        onValueChange = { fatal5Text = it },
                        label = { Text("મેઇન્સ Fatal5 માપદંડ (અલ્પવિરામથી)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = { onUpdateFatal5(fatal5Text) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Fatal5 માપદંડ સાચવો")
                    }
                }
            }

            item {
                DarkCard(accentBorder = MaterialTheme.colorScheme.primary, elevated = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Update Notification (અપડેટ ચકાસણી)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("સત્તાવાર GitHub Releases API થી નવી આવૃત્તિ તપાસો", style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
                            }
                        }
                        Button(
                            onClick = { showUpdateModal = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text("Check", color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }
            }

            item {
                DarkCard(elevated = true) {
                    Text("ડેટા બેકઅપ & રીસ્ટોર (JSON Support)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "તમારા બધા વિષયો, માઇક્રોથીમ્સ, PYQs, લિંક્સ, ફ્લેશકાર્ડ્સ, પ્લાનર અને મેઇન્સ જવાબો સુરક્ષિત JSON તરીકે સેવ/રીસ્ટોર કરો.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                scope.launchSafe {
                                    val json = onExportJsonString()
                                    clipboard.setText(AnnotatedString(json))
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("copy_backup_json_btn")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("કોપી JSON")
                        }
                        Button(
                            onClick = { createBackupDoc.launch("my_upsc_journey_backup_${DateTimeUtils.todayIso()}.json") },
                            colors = ButtonDefaults.buttonColors(containerColor = ext.emerald),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.Black)
                            Spacer(Modifier.width(4.dp))
                            Text("JSON સેવ કરો", color = Color.Black)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { openRestoreDoc.launch(arrayOf("application/json", "text/plain")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("JSON ફાઇલ")
                        }
                        OutlinedButton(
                            onClick = { showPasteRestoreDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("પેસ્ટથી રીસ્ટોર")
                        }
                    }
                }
            }

            item {
                DarkCard(elevated = true, accentBorder = ext.gold.copy(alpha = 0.45f)) {
                    Text(
                        "APK + પૂર્ણ Clone (આખી એપ મિત્રને આપો)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ext.gold
                    )
                    Text(
                        "APK = એપના features/સ્ક્રીન. Clone ZIP = તમારો સંપૂર્ણ ડેટા — PYQs, PDF/ફાઇલો, નોટબુક, annotations, ફ્લેશકાર્ડ્સ, પ્લાનર, મેઇન્સ જવાબો, ડેશબોર્ડ. મિત્ર APK install + Clone ZIP restore = 100% clone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, android.net.Uri.parse(APK_DOWNLOAD_URL))
                                    )
                                }.onFailure {
                                    Toast.makeText(
                                        context,
                                        "APK ડાઉનલોડ ખોલી શકાઈ નહીં: ${it.message}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("apk_download_btn")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("APK ડાઉનલોડ")
                        }
                        Button(
                            onClick = { createCloneDoc.launch("my_upsc_clone_${DateTimeUtils.todayIso()}.zip") },
                            colors = ButtonDefaults.buttonColors(containerColor = ext.emerald),
                            modifier = Modifier.weight(1f).testTag("clone_zip_export_btn")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clone ZIP બનાવો", color = Color.Black)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { openCloneDoc.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                        modifier = Modifier.fillMaxWidth().testTag("clone_zip_restore_btn")
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clone ZIP રિસ્ટોર કરો")
                    }
                }
            }

            item {
                val survivalPrefs = state.preferences
                DarkCard(elevated = true, accentBorder = ext.emerald.copy(alpha = 0.5f)) {
                    Text(
                        "🔒 સુરક્ષા બેકઅપ (અનઇન્સ્ટોલ-પ્રૂફ)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ext.emerald
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "તમારા ઉમેરેલા પેપરો, પ્રશ્નો અને બીજો બધો ડેટા આપમેળે " +
                            "Downloads/MyUPSC-Journey/MyUPSC_Backup.zip માં સેવાય છે. એપ અનઇન્સ્ટોલ કરી " +
                            "નવું વર્ઝન ઇન્સ્ટોલ કરો તો પણ આ ફાઇલ રહે છે અને ડેટા આપમેળે પાછો મળી જશે.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "ઓટો-બેકઅપ ચાલુ",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(
                            checked = !survivalPrefs.survivalBackupOptOut,
                            onCheckedChange = onSurvivalAutoBackupChange,
                            modifier = Modifier.testTag("survival_backup_switch")
                        )
                    }
                    Text(
                        if (survivalPrefs.survivalBackupAtMillis > 0L) {
                            val whenText = survivalDateFormat.format(
                                java.util.Date(survivalPrefs.survivalBackupAtMillis)
                            )
                            val mb = survivalPrefs.survivalBackupBytes / 1024.0 / 1024.0
                            "છેલ્લું સેવ બેકઅપ: $whenText • ${"%.1f".format(mb)} MB"
                        } else {
                            "હજુ સુરક્ષા બેકઅપ બન્યું નથી — નીચેનું બટન દબાવો, અથવા એપ વાપરતા રહો; આપમેળે બનશે."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted,
                        modifier = Modifier.testTag("survival_backup_status")
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onSurvivalBackupNow,
                        colors = ButtonDefaults.buttonColors(containerColor = ext.emerald),
                        modifier = Modifier.fillMaxWidth().testTag("survival_backup_now_btn")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("હમણાં સુરક્ષિત બેકઅપ લો", color = Color.Black)
                    }
                }
            }

            item {
                DiagnosticsSectionCard()
            }

            item {
                DarkCard(accentBorder = ext.coral.copy(alpha = 0.5f)) {
                    Text("એપ Reset અને Data Management", style = MaterialTheme.typography.titleMedium, color = ext.coral)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onResetDaily, modifier = Modifier.fillMaxWidth()) {
                        Text("1. આજના દિવસની પ્રગતિ રીસેટ કરો")
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = onResetPlans, modifier = Modifier.fillMaxWidth()) {
                        Text("2. અભ્યાસ આયોજન અને રિવિઝન રીસેટ કરો")
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { showDeleteAllPyqsConfirm = true },
                        enabled = state.pyqQuestions.isNotEmpty(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.coral),
                        modifier = Modifier.fillMaxWidth().testTag("settings_delete_all_pyqs_btn")
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("3. બધા PYQ પ્રશ્નો ડિલીટ કરો (${state.pyqQuestions.size})")
                    }
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = { showFactoryResetConfirm = true },
                        colors = ButtonDefaults.buttonColors(containerColor = ext.coral),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("4. સંપૂર્ણ એપ Reset કરો (Factory Reset)")
                    }
                }
            }
        }
    }

    if (showPasteRestoreDialog) {
        var jsonInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasteRestoreDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("JSON પેસ્ટ કરીને રીસ્ટોર કરો") },
            text = {
                OutlinedTextField(value = jsonInput, onValueChange = { jsonInput = it }, label = { Text("બેકઅપ JSON") }, minLines = 5)
            },
            confirmButton = {
                Button(onClick = {
                    onRestoreFromJson(jsonInput)
                    showPasteRestoreDialog = false
                }) { Text("રીસ્ટોર કરો") }
            },
            dismissButton = { TextButton(onClick = { showPasteRestoreDialog = false }) { Text("રદ કરો") } }
        )
    }

    if (showFactoryResetConfirm) {
        AlertDialog(
            onDismissRequest = { showFactoryResetConfirm = false },
            containerColor = ext.cardElevated,
            title = { Text("સંપૂર્ણ એપ રીસેટ?") },
            text = {
                val subjectCount = state.subjects.size.takeIf { it > 0 } ?: 15
                val microCount = state.microthemes.size.takeIf { it > 0 } ?: 277
                Text("આનાથી તમારો વ્યક્તિગત અભ્યાસ ડેટા ભૂંસાઈ જશે અને મૂળ $subjectCount વિષયો / $microCount માઇક્રોથીમ્સ પુનઃસ્થાપિત થશે. પહેલા JSON બેકઅપ લેવાની સલાહ છે.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onFactoryReset()
                        showFactoryResetConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.coral)
                ) { Text("હા, રીસેટ કરો") }
            },
            dismissButton = { TextButton(onClick = { showFactoryResetConfirm = false }) { Text("રદ કરો") } }
        )
    }

    if (showDeleteCloudConfirm) {
        ConfirmDeleteDialog(
            title = "બધો Cloud AI ડેટા ડિલીટ કરો?",
            message = "તમારા બધા Mains AI મૂલ્યાંકન, મોક ટેસ્ટ, સ્માર્ટ નોટ્સ અને વપરાશ લોગ ક્લાઉડમાંથી કાયમી ડિલીટ થશે. ઓફલાઇન Prelims ડેટા સુરક્ષિત રહેશે.",
            onDismiss = { showDeleteCloudConfirm = false },
            onConfirm = {
                onDeleteAllCloudAiData()
                showDeleteCloudConfirm = false
            }
        )
    }

    if (showDeleteAllPyqsConfirm) {
        ConfirmDeleteDialog(
            title = "બધા PYQ પ્રશ્નો ડિલીટ કરો?",
            message = "એપમાં સેવ કરેલા બધા ${state.pyqQuestions.size} PYQ પ્રશ્નો અને તેની લિંક્સ કાયમી રીતે ડિલીટ થશે.",
            onDismiss = { showDeleteAllPyqsConfirm = false },
            onConfirm = {
                onDeleteAllPyqs()
                showDeleteAllPyqsConfirm = false
            }
        )
    }

    if (showUpdateModal) {
        UpdateNotificationModal(onDismiss = { showUpdateModal = false })
    }
}

private data class HubModuleItem(
    val title: String,
    val subtitle: String,
    val routeKey: String,
    val icon: ImageVector
)

private data class HubCategoryGroup(
    val categoryTitle: String,
    val items: List<HubModuleItem>
)

@Composable
fun MoreHubScreen(
    onNavigateRoute: (String) -> Unit
) {
    val ext = LocalUpscColors.current
    var searchQuery by remember { mutableStateOf("") }

    val groupedCategories = remember {
        listOf(
            HubCategoryGroup(
                categoryTitle = "1. Mains AI & જવાબ લેખન",
                items = listOf(
                    HubModuleItem("Mains AI મૂલ્યાંકન (GS 1–4 & Essay)", "ફોટો OCR + ટાઇપ્ડ + UPSC રુબ્રિક સ્કોરિંગ", "mains_ai_evaluator", Icons.Default.AutoAwesome),
                    HubModuleItem("Mains પ્રેક્ટિસ પ્રશ્નો", "ક્યુરેટેડ પ્રેક્ટિસ • સ્રોત ચકાસણી બાકી • AI મોડેલ જવાબ", "mains_pyq", Icons.Default.Quiz),
                    HubModuleItem("Mains મોક ટેસ્ટ સિમ્યુલેટર", "ટાઇમર + ઓટો-સેવ + બેચ AI મૂલ્યાંકન", "mains_mock_test", Icons.Default.EditNote),
                    HubModuleItem("AI સ્માર્ટ નોટ્સ & PDF", "Google Search Grounding + GU/HI/EN + A4 PDF", "smart_notes", Icons.Default.NoteAlt),
                    HubModuleItem("Mains AI મૂલ્યાંકન ઇતિહાસ", "અગાઉના સ્કોર અને ફરી પ્રયાસ તુલના", "mains_ai_history", Icons.Default.History),
                    HubModuleItem("મેઇન્સ જવાબ લેખન (Offline Log)", "GS 1–4, Essay, Optional & Fatal5", "mains", Icons.Default.Book)
                )
            ),
            HubCategoryGroup(
                categoryTitle = "2. Prelims, પેપર & ક્વિઝ",
                items = listOf(
                    HubModuleItem("AI PDF & ફોટો ટ્રાન્સલેટર", "English → ગુજરાતી / हिन्दी • Bilingual Reader • PDF Export & Glossary", "doc_translator", Icons.Default.Translate),
                    HubModuleItem("ગત વર્ષના પેપર", "વર્ષ, GS Paper-1 અને CSAT • વાસ્તવિક PYQ ડેટા", "previous_papers", Icons.Default.Book),
                    HubModuleItem("વિષયવાર ક્વિઝ", "વિષય based પ્રેક્ટિસ અને ચોકસાઈ", "subject_quizzes", Icons.Default.Quiz),
                    HubModuleItem("મિસટેક નોટબુક", "ખોટા જવાબોની ફરી પ્રેક્ટિસ", "mistake_notebook", Icons.Default.EditNote),
                    HubModuleItem("બધી માઇક્રોથીમ્સ", "સંપૂર્ણ માઇક્રોથીમ સૂચિ અને પ્રેક્ટિસ", "microthemes", Icons.Default.School)
                )
            ),
            HubCategoryGroup(
                categoryTitle = "3. અભ્યાસ લાઇબ્રેરી, PDFs & કરંટ અફેર્સ",
                items = listOf(
                    HubModuleItem("માય સ્ટડી લાઇબ્રેરી", "NCERT, Standard Books, Cover Grid PDFs & Smart Folder Merge", "library", Icons.Default.Folder),
                    HubModuleItem("કરંટ અફેર્સ", "ઓફલાઇન નોંધ, સ્રોત & માઇક્રોથીમ લિંક", "current_affairs", Icons.Default.Newspaper)
                )
            ),
            HubCategoryGroup(
                categoryTitle = "4. પ્લાનર, રિવિઝન & ફ્લેશકાર્ડ્સ",
                items = listOf(
                    HubModuleItem("ફ્લેશ કાર્ડ્સ (Leitner 5-Box)", "15 વિષય ડેક્સ, માઇક્રોથીમ કાર્ડ્સ, સ્પેસ્ડ રિપીટિશન", "flashcards", Icons.Default.Style),
                    HubModuleItem("3D માઇન્ડ મેપ (Live)", "એક્ઝામ → વિષય → માઇક્રોથીમ → મોડ્યુલ • ડ્રેગ-ઝૂમ-ટેપ", "mind_map", Icons.Default.AccountTree),
                    HubModuleItem("સ્ટડી પ્લાનિંગ • બોક્સ", "બોક્સ + સબ્જેક્ટ + એક્ઝામ તારીખ → એવરેજે દિવસો +/−", "study_plan", Icons.Default.Inbox),
                    HubModuleItem("સ્ટડી પ્લાનર & કેલેન્ડર", "એપ્રિલ 2026 – માર્ચ 2027 (AM/PM)", "planner", Icons.Default.CalendarMonth),
                    HubModuleItem("રિવિઝન શેડ્યૂલ", "+1, +3, +7, +15, +30 આપોઆપ રિમાઇન્ડર", "revisions", Icons.Default.Schedule),
                    HubModuleItem("ફોકસ ટાઇમર", "અભ્યાસ સમય શરૂ/થાંભો અને ઑફલાઇન સાચવો", "focus_timer", Icons.Default.Schedule),
                    HubModuleItem("હિસ્ટરી કૅપ્સ્યૂલ", "ફ્રી/પ્રીમિયમ લેબલ • બધા/અવાંચ્યું/વાંચ્યું", "capsules", Icons.Default.History)
                )
            ),
            HubCategoryGroup(
                categoryTitle = "5. કેટલોગ મેનેજર & સેટિંગ્સ",
                items = listOf(
                    HubModuleItem("પરીક્ષા, વિષય, માઇક્રોથીમ & PYQ મેનેજર", "ઉમેરો • નામ બદલો • લિંક/ખસેડો • ડિલીટ (સંપૂર્ણ એપ માટે)", "catalog_manager", Icons.Default.Tune),
                    HubModuleItem("મારી પ્રોફાઇલ", "નામ, દૈનિક લક્ષ્ય, સ્ટ્રીક અને પ્રગતિ", "profile", Icons.Default.Settings),
                    HubModuleItem("સેટિંગ્સ & બેકઅપ", "Google એકાઉન્ટ, થીમ, ટાર્ગેટ, JSON બેકઅપ", "settings", Icons.Default.Settings)
                )
            ),
            HubCategoryGroup(
                categoryTitle = "6. મારી ચોપડી • Notebook Digitization",
                items = listOf(
                    HubModuleItem("મારી ચોપડી", "ફોટો/PDF → AI વાંચન → સુધારો → શોધી શકાય PDF", "notebook_hub", Icons.Default.NoteAlt),
                    HubModuleItem("ચોપડી સર્ચ (Offline FTS)", "ગુજરાતી/हिन्दી/English લખાણ + સ્નિપેટ • ઇન્ટરનેટ વગર", "notebook_search", Icons.Default.Search),
                    HubModuleItem("ચોપડી સેટિંગ્સ & ગોપનીયતા", "OCR એન્જિન, મફત ક્લાઉડ સંમતિ, ફાઇલ ડિલીટ", "notebook_settings", Icons.Default.Lock)
                )
            )
        )
    }

    val filteredGroups = remember(groupedCategories, searchQuery) {
        if (searchQuery.isBlank()) {
            groupedCategories
        } else {
            groupedCategories.mapNotNull { group ->
                val matching = group.items.filter {
                    it.title.contains(searchQuery, true) ||
                        it.subtitle.contains(searchQuery, true) ||
                        group.categoryTitle.contains(searchQuery, true)
                }
                if (matching.isEmpty()) null else group.copy(items = matching)
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("more_hub_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("બધા UPSC મોડ્યુલ્સ (સફર & સાધનો)", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("મોડ્યુલ કે સાધન શોધો...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        filteredGroups.forEach { group ->
            item(key = "header_${group.categoryTitle}") {
                Text(
                    text = group.categoryTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = ext.gold,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(group.items, key = { it.routeKey }) { module ->
                DarkCard(
                    onClick = { onNavigateRoute(module.routeKey) },
                    modifier = Modifier.testTag("more_item_${module.routeKey}")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = module.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(module.title, style = MaterialTheme.typography.titleMedium)
                            Text(module.subtitle, style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
                        }
                    }
                }
            }
        }
    }
}

/** Latest-release APK asset; GitHub redirects /latest/download to the newest tag. */
private const val APK_DOWNLOAD_URL =
    "https://github.com/3055ary/My-UPSC-Journey/releases/latest/download/app-release.apk"
