package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.update.ApkInstallerUtils
import com.example.data.update.GitHubUpdateChecker
import com.example.data.update.VersionInfo
import com.example.ui.components.DarkCard
import com.example.ui.theme.LocalUpscColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AppUpdateSectionCard(
    onStatusMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val ext = LocalUpscColors.current
    val scope = rememberCoroutineScope()

    val currentVersionCode = remember { ApkInstallerUtils.getCurrentVersionCode(context) }
    val currentVersionName = remember { ApkInstallerUtils.getCurrentVersionName(context) }

    var latestInfo by remember { mutableStateOf<VersionInfo?>(null) }
    var isChecking by remember { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val defaultJsonUrl = "https://raw.githubusercontent.com/3055ary/My-UPSC-Journey/main/version.json"

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    fun checkUpdates() {
        isChecking = true
        errorMessage = null
        scope.launch(Dispatchers.IO) {
            val res = GitHubUpdateChecker.fetchLatestVersionInfo(defaultJsonUrl)
            withContext(Dispatchers.Main) {
                isChecking = false
                res.onSuccess { info ->
                    latestInfo = info
                    if (info.versionCode > currentVersionCode) {
                        onStatusMessage("નવું અપડેટ ઉપલબ્ધ છે: v${info.versionName}")
                    } else {
                        onStatusMessage("એપ પહેલેથી જ અપ-ટુ-ડેટ છે!")
                    }
                }.onFailure { err ->
                    errorMessage = "અપડેટ તપાસ નિષ્ફળ: ${err.localizedMessage ?: "Network error"}"
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        checkUpdates()
    }

    val hasUpdate = latestInfo != null && latestInfo!!.versionCode > currentVersionCode

    DarkCard(
        accentBorder = if (hasUpdate) ext.emerald.copy(alpha = 0.6f) else ext.cardBorder,
        modifier = Modifier.testTag("app_update_section_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = if (hasUpdate) ext.emerald else MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("અપડેટ સેન્ટર (GitHub Releases)", style = MaterialTheme.typography.titleMedium)
                    Text("વર્તમાન આવૃત્તિ: v$currentVersionName (Code $currentVersionCode)", style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        if (latestInfo != null) {
            Text("નવી ઉપલબ્ધ આવૃત્તિ: v${latestInfo!!.versionName} (Code ${latestInfo!!.versionCode})", style = MaterialTheme.typography.bodyMedium, color = if (hasUpdate) ext.gold else ext.emerald, fontWeight = FontWeight.SemiBold)
            if (latestInfo!!.releaseNotes.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text("Release Notes: ${latestInfo!!.releaseNotes}", style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
            }
        } else if (isChecking) {
            Text("અપડેટ્સ ચકાસી રહ્યા છીએ...", style = MaterialTheme.typography.bodySmall, color = ext.cyan)
        }

        if (errorMessage != null) {
            Spacer(Modifier.height(4.dp))
            Text(errorMessage!!, style = MaterialTheme.typography.bodySmall, color = ext.coral)
        }

        if (isDownloading) {
            Spacer(Modifier.height(8.dp))
            Text("અપડેટ ડાઉનલોડ થઈ રહ્યું છે... $downloadProgress%", style = MaterialTheme.typography.labelMedium, color = ext.cyan)
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { downloadProgress / 100f },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = ext.emerald,
                trackColor = ext.cardBorder
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { checkUpdates() },
                enabled = !isChecking && !isDownloading,
                modifier = Modifier.weight(1f).testTag("check_updates_btn")
            ) {
                Text(if (isChecking) "ચકાસી રહ્યું છે..." else "અપડેટ તપાસો")
            }

            if (hasUpdate && !isDownloading) {
                Button(
                    onClick = {
                        val info = latestInfo ?: return@Button
                        isDownloading = true
                        errorMessage = null
                        scope.launch(Dispatchers.IO) {
                            val dlRes = GitHubUpdateChecker.downloadApk(context, info.apkUrl) { progress ->
                                scope.launch(Dispatchers.Main) { downloadProgress = progress }
                            }
                            withContext(Dispatchers.Main) {
                                isDownloading = false
                                dlRes.onSuccess { apkFile ->
                                    val instRes = ApkInstallerUtils.verifyAndInstallApk(context, apkFile)
                                    instRes.onFailure { err ->
                                        errorMessage = "ઇન્સ્ટોલેશન નિષ્ફળ: ${err.localizedMessage}"
                                    }
                                }.onFailure { err ->
                                    errorMessage = "ડાઉનલોડ નિષ્ફળ: ${err.localizedMessage}"
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.emerald),
                    modifier = Modifier.weight(1f).testTag("download_update_btn")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("અપડેટ ડાઉનલોડ કરો", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
