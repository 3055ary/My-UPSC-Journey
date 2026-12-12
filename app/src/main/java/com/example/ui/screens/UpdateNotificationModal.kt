package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.update.ApkInstallerUtils
import com.example.data.update.GitHubUpdateChecker
import com.example.data.update.ReleaseCheckResult
import com.example.ui.components.DarkCard
import com.example.ui.theme.LocalUpscColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun UpdateNotificationModal(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ext = LocalUpscColors.current
    val scope = rememberCoroutineScope()

    var checkResult by remember { mutableStateOf<ReleaseCheckResult?>(null) }
    var isChecking by remember { mutableStateOf(true) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var downloadedApkFile by remember { mutableStateOf<File?>(null) }
    var downloadErrorMessage by remember { mutableStateOf<String?>(null) }
    var showPermissionHint by remember { mutableStateOf(false) }

    fun performCheck() {
        isChecking = true
        downloadErrorMessage = null
        scope.launch {
            val res = GitHubUpdateChecker.checkOfficialRelease(context)
            withContext(Dispatchers.Main) {
                checkResult = res
                isChecking = false
            }
        }
    }

    LaunchedEffect(Unit) {
        performCheck()
    }

    AlertDialog(
        onDismissRequest = {
            if (!isDownloading) onDismiss()
        },
        containerColor = ext.cardElevated,
        shape = RoundedCornerShape(20.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Update Notification",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isChecking) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "GitHub Releases API થી ચકાસી રહ્યા છીએ...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ext.cyan
                            )
                        }
                    }
                } else {
                    when (val res = checkResult) {
                        is ReleaseCheckResult.UpdateAvailable -> {
                            DarkCard(accentBorder = ext.emerald) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CloudDownload, contentDescription = null, tint = ext.emerald)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "નવું અપડેટ ઉપલબ્ધ છે!",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ext.emerald,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "ઉપલબ્ધ નવી આવૃત્તિ: v${res.latestVersionName} (Code ${res.latestVersionCode})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "વર્તમાન ઇન્સ્ટોલ થયેલ: v${res.installedVersionName} (Code ${res.installedVersionCode})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.textMuted
                                )
                                Text(
                                    "રિલીઝ તારીખ: ${res.releaseDate} • કદ: ${res.apkSizeFormatted}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.cyan
                                )
                                if (res.releaseNotes.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text("સુધારાઓ / What's New:", style = MaterialTheme.typography.labelMedium, color = ext.gold)
                                    Text(
                                        res.releaseNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (isDownloading) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "APK ડાઉનલોડ થઈ રહ્યું છે: $downloadProgress%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ext.cyan
                                )
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { downloadProgress / 100f },
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                                    color = ext.emerald,
                                    trackColor = ext.cardBorder
                                )
                            }

                            if (downloadedApkFile != null) {
                                Spacer(Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ext.emerald, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "APK સફળતાપૂર્વક ડાઉનલોડ અને વેરિફાઇ થયું!",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ext.emerald
                                    )
                                }
                            }

                            if (downloadErrorMessage != null) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    downloadErrorMessage!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.coral
                                )
                            }

                            if (showPermissionHint) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Android સુરક્ષા નિયમ: એપ ઇન્સ્ટોલ કરવા માટે 'Unknown App Install' પરવાનગી આપવી પડશે.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.gold
                                )
                            }
                        }

                        is ReleaseCheckResult.AlreadyUpToDate -> {
                            DarkCard(accentBorder = ext.cyan) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ext.emerald)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "તમે My UPSC Journey ની નવીનતમ આવૃત્તિ વાપરી રહ્યા છો.",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "ઇન્સ્ટોલ કરેલ આવૃત્તિ: v${res.installedVersionName} (Code ${res.installedVersionCode})",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    "સત્તાવાર રિલીઝ: v${res.latestVersionName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.textMuted
                                )
                                Text(
                                    "છેલ્લી ચકાસણી: ${res.lastCheckedTime}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.cyan
                                )
                            }
                        }

                        is ReleaseCheckResult.NoInternet -> {
                            DarkCard(accentBorder = ext.coral) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.WifiOff, contentDescription = null, tint = ext.coral)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "ઇન્ટરનેટ કનેક્શન નથી",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ext.coral,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Internet connection is required to check for updates.\nકૃપા કરીને ઇન્ટરનેટ કનેક્શન ચકાસો અને ફરી પ્રયાસ કરો.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        is ReleaseCheckResult.NoReleaseAvailable -> {
                            DarkCard(accentBorder = ext.gold) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Info, contentDescription = null, tint = ext.gold)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "હજુ સુધી કોઈ સત્તાવાર રિલીઝ ઉપલબ્ધ નથી",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ext.gold,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "No official release is currently available on GitHub Releases.\nતમારી ઇન્સ્ટોલ કરેલ આવૃત્તિ v${ApkInstallerUtils.getCurrentVersionName(context)} સંપૂર્ણપણે અપ-ટુ-ડેટ છે.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        is ReleaseCheckResult.Error -> {
                            DarkCard(accentBorder = ext.coral) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = ext.coral)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "અપડેટ ચકાસણી નિષ્ફળ",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ext.coral,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(res.message, style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        null -> Unit
                    }
                }
            }
        },
        confirmButton = {
            val res = checkResult
            if (res is ReleaseCheckResult.UpdateAvailable) {
                if (downloadedApkFile != null) {
                    Button(
                        onClick = {
                            val file = downloadedApkFile ?: return@Button
                            if (!ApkInstallerUtils.canRequestPackageInstalls(context)) {
                                showPermissionHint = true
                                ApkInstallerUtils.openInstallPermissionSettings(context)
                            } else {
                                val installResult = ApkInstallerUtils.launchPackageInstaller(context, file)
                                installResult.onFailure { err ->
                                    downloadErrorMessage = "ઇન્સ્ટોલેશન નિષ્ફળ: ${err.localizedMessage}"
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ext.emerald),
                        modifier = Modifier.testTag("install_update_action_btn")
                    ) {
                        Text("Install Update (ઇન્સ્ટોલ કરો)", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = {
                            isDownloading = true
                            downloadErrorMessage = null
                            scope.launch(Dispatchers.IO) {
                                val dlRes = GitHubUpdateChecker.downloadApk(context, res.apkDownloadUrl) { p ->
                                    scope.launch(Dispatchers.Main) { downloadProgress = p }
                                }
                                withContext(Dispatchers.Main) {
                                    isDownloading = false
                                    dlRes.onSuccess { apkFile ->
                                        // Verify APK
                                        val verRes = ApkInstallerUtils.verifyDownloadedApk(context, apkFile)
                                        verRes.onSuccess {
                                            downloadedApkFile = apkFile
                                        }.onFailure { err ->
                                            downloadErrorMessage = "સુરક્ષા ચકાસણી નિષ્ફળ: ${err.localizedMessage}"
                                        }
                                    }.onFailure { err ->
                                        downloadErrorMessage = "ડાઉનલોડ નિષ્ફળ: ${err.localizedMessage}"
                                    }
                                }
                            }
                        },
                        enabled = !isDownloading,
                        colors = ButtonDefaults.buttonColors(containerColor = ext.emerald),
                        modifier = Modifier.testTag("download_update_action_btn")
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, tint = Color.Black)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isDownloading) "ડાઉનલોડ ચાલુ..." else "Download Update", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            } else if (res is ReleaseCheckResult.NoInternet || res is ReleaseCheckResult.Error) {
                Button(onClick = { performCheck() }) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Retry (ફરી પ્રયાસ કરો)")
                }
            } else {
                Button(onClick = onDismiss) {
                    Text("ઠીક છે (Done)")
                }
            }
        },
        dismissButton = {
            val res = checkResult
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (res is ReleaseCheckResult.UpdateAvailable) {
                    TextButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(res.htmlUrl)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }
                        }
                    ) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("View Release")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Later (પછીથી)")
                }
            }
        }
    )
}
