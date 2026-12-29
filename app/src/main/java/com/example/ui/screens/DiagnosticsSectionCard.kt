package com.example.ui.screens

import com.example.ui.launchSafe
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.diagnostics.AppSelfRepair
import com.example.data.diagnostics.CrashLogEntry
import com.example.data.diagnostics.CrashLogStore
import com.example.data.diagnostics.StartupTimings
import com.example.ui.components.DarkCard
import com.example.ui.theme.LocalUpscColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings → ડાયગ્નોસ્ટિક્સ: the app's own crash log.
 *
 * The app used to die silently — no report, no trace — so every "it crashes by itself"
 * report had to be diagnosed by reading code. This card shows the fatal crashes the app
 * has recorded (timestamp, exception, stack trace) plus the last non-fatal background
 * failure, and can copy the whole thing to the clipboard in one tap.
 */
@Composable
fun DiagnosticsSectionCard() {
    val ext = LocalUpscColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var entries by remember { mutableStateOf<List<CrashLogEntry>>(emptyList()) }
    var backgroundError by remember { mutableStateOf<String?>(null) }
    var eventLogText by remember { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    var buildingReport by remember { mutableStateOf(false) }
    var reportCopied by remember { mutableStateOf(false) }
    var repairRunning by remember { mutableStateOf(false) }
    var lastRepairText by remember { mutableStateOf<String?>(null) }

    suspend fun loadAll() {
        val loaded = withContext(Dispatchers.IO) { CrashLogStore.entries(context) }
        val loadedBackgroundError = withContext(Dispatchers.IO) { CrashLogStore.backgroundError(context) }
        val loadedEvents = withContext(Dispatchers.IO) { CrashLogStore.eventLog(context) }
        val loadedRepair = withContext(Dispatchers.IO) { CrashLogStore.lastRepairSummary(context) }
        entries = loaded
        backgroundError = loadedBackgroundError
        eventLogText = loadedEvents
        if (lastRepairText == null) lastRepairText = loadedRepair
    }

    LaunchedEffect(Unit) { loadAll() }

    DarkCard(accentBorder = ext.cyan.copy(alpha = 0.45f), modifier = Modifier.testTag("settings_crash_log_card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.BugReport, contentDescription = null, tint = ext.cyan, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "ક્રેશ લોગ & ડાયગ્નોસ્ટિક્સ",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = { scope.launchSafe { loadAll() } },
                modifier = Modifier.testTag("diagnostics_refresh_btn")
            ) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "રિફ્રેશ",
                    tint = ext.cyan,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "એપ પોતાની જાતે બંધ થાય તો કારણ આ લોગમાં નોંધાય છે. કંઈ ખોટું લાગે તો 'કૉપી કરો' દબાવીને રિપોર્ટ મોકલો.",
            style = MaterialTheme.typography.bodySmall,
            color = ext.textMuted
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                if (!buildingReport) {
                    scope.launchSafe {
                        buildingReport = true
                        try {
                            val report = withContext(Dispatchers.IO) {
                                CrashLogStore.buildFullReport(context, appFacts = diagnosticsFacts(context))
                            }
                            clipboard.setText(AnnotatedString(report))
                            reportCopied = true
                            loadAll()
                        } finally {
                            buildingReport = false
                        }
                    }
                }
            },
            enabled = !buildingReport,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("diagnostics_full_report_btn")
        ) {
            if (buildingReport) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(6.dp))
                Text("રિપોર્ટ બની રહ્યો છે…")
            } else {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (reportCopied) "આખો રિપોર્ટ કૉપી થયો ✓" else "આખો રિપોર્ટ કૉપી કરો")
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Real-time રિપોર્ટ: crash, દરેક ભૂલ/ચેતવણી, startup સમય, storage અને database સ્થિતિ — બધું એકસાથે બનશે. કૉપી કરીને અહીં paste કરો.",
            style = MaterialTheme.typography.labelSmall,
            color = ext.textMuted
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = {
                if (!repairRunning) {
                    scope.launchSafe {
                        val app = context.applicationContext as? com.example.UpscApplication
                        if (app != null) {
                            repairRunning = true
                            try {
                                val result = AppSelfRepair(
                                    context = context.applicationContext,
                                    db = app.database,
                                    repository = app.repository,
                                    deletedBundledIds = {
                                        app.preferencesRepository.preferencesFlow.first().deletedBundledSubjectIdSet()
                                    }
                                ).run()
                                lastRepairText = result.summary()
                                reportCopied = false
                                loadAll()
                            } finally {
                                repairRunning = false
                            }
                        }
                    }
                }
            },
            enabled = !repairRunning,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("diagnostics_autorepair_btn")
        ) {
            if (repairRunning) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ext.cyan)
                Spacer(Modifier.width(6.dp))
                Text("Auto-repair ચાલી રહ્યું છે…")
            } else {
                Icon(Icons.Default.Build, contentDescription = null, tint = ext.cyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Auto-Repair ચલાવો (સ્વ-સુધારો)")
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Bot ડેટા-ખામીઓ આપમેળે સુધારે છે: અનાથ links, ખાલી stage, ફરી દેખાયેલા કાઢેલા subjects, જૂની cache. એપ crash પછી / રોજ આપમેળે પણ ચાલે છે. Code-ભૂલો નવા update થી સુધરશે — આ રિપોર્ટ એમાં મદદ કરે છે.",
            style = MaterialTheme.typography.labelSmall,
            color = ext.textMuted
        )
        lastRepairText?.let { repairSummary ->
            Spacer(Modifier.height(6.dp))
            Text(
                "છેલ્લો auto-repair:\n" + repairSummary,
                style = MaterialTheme.typography.labelSmall,
                color = ext.emerald,
                modifier = Modifier.fillMaxWidth().testTag("diagnostics_last_repair")
            )
        }
        StartupTimings.summary()?.let { timing ->
            Spacer(Modifier.height(8.dp))
            Text(
                timing,
                style = MaterialTheme.typography.labelSmall,
                color = ext.cyan,
                modifier = Modifier.testTag("startup_timings")
            )
            Text(
                "સ્પ્લેશ = એપ ખૂલવાનો સમય, હોમ ડેટા = ડેશબોર્ડ પર આંકડા આવવાનો સમય. બંને ઓછા હોવા જોઈએ.",
                style = MaterialTheme.typography.labelSmall,
                color = ext.textMuted
            )
        }
        Spacer(Modifier.height(10.dp))

        val latest = entries.firstOrNull()
        if (latest == null) {
            Text(
                "કોઈ ક્રેશ નોંધાયેલ નથી ✓",
                style = MaterialTheme.typography.bodyMedium,
                color = ext.emerald,
                modifier = Modifier.testTag("crash_log_empty")
            )
        } else {
            Text(
                "છેલ્લો ક્રેશ: ${CrashLogStore.displayTime(latest.timestampMs)}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = ext.coral
            )
            Spacer(Modifier.height(4.dp))
            Text(
                latest.headline,
                style = MaterialTheme.typography.bodySmall,
                color = ext.textMuted
            )
            if (entries.size > 1) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "કુલ ${entries.size} ક્રેશ રિપોર્ટ સેવ છે",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted
                )
            }
            if (expanded) {
                Spacer(Modifier.height(6.dp))
                Text(
                    latest.detail.take(4000),
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("crash_log_details_btn")
                ) { Text(if (expanded) "વિગત સંકોચો" else "વિગત જુઓ") }
                OutlinedButton(
                    onClick = {
                        clipboard.setText(
                            AnnotatedString(
                                entries.joinToString("\n\n${"-".repeat(40)}\n\n") { CrashLogStore.forClipboard(it) }
                            )
                        )
                        copied = true
                    },
                    modifier = Modifier.testTag("crash_log_copy_btn")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (copied) "કૉપી થયું ✓" else "કૉપી કરો")
                }
            }
            TextButton(
                onClick = {
                    scope.launchSafe {
                        withContext(Dispatchers.IO) { CrashLogStore.clear(context) }
                        entries = emptyList()
                        backgroundError = null
                        eventLogText = null
                        reportCopied = false
                        expanded = false
                        copied = false
                    }
                },
                modifier = Modifier.testTag("crash_log_clear_btn")
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("લોગ કાઢી નાખો")
            }
        }

        val eventsText = eventLogText
        if (!eventsText.isNullOrBlank()) {
            val eventLineList = eventsText.lineSequence().filter { it.isNotBlank() }.toList()
            Spacer(Modifier.height(8.dp))
            Text(
                "તાજેતરની ચેતવણીઓ / ભૂલો (${eventLineList.size})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = ext.gold
            )
            Text(
                eventLineList.takeLast(6).joinToString("\n"),
                style = MaterialTheme.typography.labelSmall,
                color = ext.textMuted,
                modifier = Modifier.fillMaxWidth().testTag("crash_log_events")
            )
        }

        val bg = backgroundError
        if (!bg.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                "છેલ્લી બેકગ્રાઉન્ડ ભૂલ",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = ext.gold
            )
            Text(
                bg.take(600),
                style = MaterialTheme.typography.labelSmall,
                color = ext.textMuted,
                modifier = Modifier.fillMaxWidth().testTag("crash_log_background_error")
            )
        }

        if (!eventsText.isNullOrBlank() || !bg.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = {
                    scope.launchSafe {
                        withContext(Dispatchers.IO) { CrashLogStore.clearOldWarnings(context) }
                        eventLogText = null
                        backgroundError = null
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("diagnostics_clear_old_btn")
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("જૂનું લખાણ સાફ કરો")
            }
        }
    }
}

/**
 * Small, secret-free facts the full report cannot derive on its own: backup
 * state straight from the live preferences singleton (never a second
 * DataStore instance) plus whether the picked backup file's permission grant
 * still exists. Lines starting with "⚠" also land in the report's problems
 * section.
 */
private suspend fun diagnosticsFacts(context: android.content.Context): List<String> {
    val facts = mutableListOf<String>()
    facts += "screen: Settings → ડાયગ્નોસ્ટિક્સ"
    val app = context.applicationContext as? com.example.UpscApplication
    val prefs = runCatching { app?.preferencesRepository?.preferencesFlow?.first() }.getOrNull()
    if (prefs != null) {
        facts += "catalog seeded: ${prefs.initialCatalogSeeded}"
        facts += if (prefs.driveLastBackupAtMillis > 0) {
            "last Drive backup: ${CrashLogStore.displayTime(prefs.driveLastBackupAtMillis)} " +
                "(${prefs.driveLastBackupBytes / (1024 * 1024)} MB)"
        } else {
            "last Drive backup: never"
        }
        val fileConfigured = prefs.driveBackupFileUri.isNotBlank()
        facts += "backup file configured: $fileConfigured"
        if (fileConfigured) {
            val granted = runCatching {
                context.contentResolver.persistedUriPermissions.any { it.uri.toString() == prefs.driveBackupFileUri }
            }.getOrDefault(false)
            facts += "backup file permission granted: $granted"
            if (!granted) {
                facts += "⚠ સેવ કરેલી backup file ની પરવાનગી મળતી નથી — Drive બેકઅપ ફરી દબાવીને file પસંદ કરો."
            }
        }
        facts += "deleted bundled subjects: ${prefs.deletedBundledSubjectIdsCsv.ifBlank { "none" }}"
        facts += "custom exam years: ${prefs.customExamYearsCsv.ifBlank { "none" }}"
    }
    return facts
}
