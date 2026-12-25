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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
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
import com.example.data.diagnostics.CrashLogEntry
import com.example.data.diagnostics.CrashLogStore
import com.example.data.diagnostics.StartupTimings
import com.example.ui.components.DarkCard
import com.example.ui.theme.LocalUpscColors
import kotlinx.coroutines.Dispatchers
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
    var expanded by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) { CrashLogStore.entries(context) }
        val loadedBackgroundError = withContext(Dispatchers.IO) { CrashLogStore.backgroundError(context) }
        entries = loaded
        backgroundError = loadedBackgroundError
    }

    DarkCard(accentBorder = ext.cyan.copy(alpha = 0.45f), modifier = Modifier.testTag("settings_crash_log_card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.BugReport, contentDescription = null, tint = ext.cyan, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "ક્રેશ લોગ & ડાયગ્નોસ્ટિક્સ",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "એપ પોતાની જાતે બંધ થાય તો કારણ આ લોગમાં નોંધાય છે. કંઈ ખોટું લાગે તો 'કૉપી કરો' દબાવીને રિપોર્ટ મોકલો.",
            style = MaterialTheme.typography.bodySmall,
            color = ext.textMuted
        )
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
    }
}
