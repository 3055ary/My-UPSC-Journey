package com.example.ui.screens

import com.example.ui.launchSafe
import android.Manifest
import android.app.Activity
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.UpscApplication
import com.example.data.update.ApkInstallCoordinator
import com.example.data.update.ApkInstallOutcome
import com.example.data.update.ApkInstallUpdate
import com.example.data.update.ApkInstallerUtils
import com.example.data.update.GitHubUpdateChecker
import com.example.data.update.ReleaseCheckResult
import com.example.ui.components.DarkCard
import com.example.ui.theme.LocalUpscColors
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun AppUpdateSectionCard(
    onStatusMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val ext = LocalUpscColors.current
    val scope = rememberCoroutineScope()
    val downloadManager = remember(context) {
        (context.applicationContext as? UpscApplication)?.appUpdateDownloadManager
    }
    val dlState = downloadManager?.state?.collectAsStateWithLifecycle()?.value

    val currentVersionCode = remember { ApkInstallerUtils.getCurrentVersionCode(context) }
    val currentVersionName = remember { ApkInstallerUtils.getCurrentVersionName(context) }

    var releaseState by remember { mutableStateOf<ReleaseCheckResult?>(null) }
    var isChecking by remember { mutableStateOf(false) }
    var localIsDownloading by remember { mutableStateOf(false) }
    var localDownloadProgress by remember { mutableIntStateOf(0) }
    var verifiedApkFile by remember { mutableStateOf<File?>(null) }
    var waitingInstallPermission by remember { mutableStateOf(false) }
    var isPreparingInstall by remember { mutableStateOf(false) }
    var installPercent by remember { mutableIntStateOf(0) }
    var installStageLabel by remember { mutableStateOf<String?>(null) }
    var installAttempt by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val isDownloading = dlState?.isDownloading ?: localIsDownloading
    val downloadProgress = if (dlState != null && (dlState.isDownloading || dlState.downloadedApkFile != null)) {
        dlState.progress
    } else localDownloadProgress

    LaunchedEffect(dlState?.downloadedApkFile, dlState?.errorMessage) {
        val dlFile = dlState?.downloadedApkFile
        val dlErr = dlState?.errorMessage
        val avail = releaseState as? ReleaseCheckResult.UpdateAvailable
        if (dlFile != null && dlFile.exists() && avail != null && dlState.versionCode == avail.latestVersionCode && verifiedApkFile?.absolutePath != dlFile.absolutePath) {
            verifiedApkFile = dlFile
            onStatusMessage("અપડેટ v${avail.latestVersionName} ડાઉનલોડ પૂર્ણ — 'Install Update' દબાવો.")
        } else if (!dlErr.isNullOrBlank()) {
            errorMessage = "ડાઉનલોડ અથવા ચકાસણી નિષ્ફળ: $dlErr"
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val installLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val avail = releaseState as? ReleaseCheckResult.UpdateAvailable
        val installedCode = ApkInstallerUtils.getCurrentVersionCode(context)
        if (avail != null && installedCode >= avail.latestVersionCode) {
            isPreparingInstall = false
            installStageLabel = null
            verifiedApkFile = null
            onStatusMessage("અપડેટ સફળતાપૂર્વક ઇન્સ્ટોલ થયું: v${avail.latestVersionName}")
            runCatching { ApkInstallerUtils.cleanupStaleCachedApks(context) }
        } else if (result.resultCode == Activity.RESULT_CANCELED) {
            isPreparingInstall = false
            installStageLabel = null
            errorMessage = "ઇન્સ્ટોલેશન રદ થયું. ફરીથી 'Install Update' દબાવો."
        }
        // Otherwise the system installer is still finishing; the PackageInstaller
        // callback reports the final result (see ApkInstallCoordinator).
    }

    fun launchVerifiedApk(apkFile: File, expectedVersionCode: Int? = (releaseState as? ReleaseCheckResult.UpdateAvailable)?.latestVersionCode) {
        if (!ApkInstallerUtils.canRequestPackageInstalls(context)) {
            waitingInstallPermission = true
            ApkInstallerUtils.openInstallPermissionSettings(context)
            errorMessage = "'Install unknown apps' પરવાનગી આપ્યા પછી 'Install Update' દબાવો."
            return
        }
        waitingInstallPermission = false
        errorMessage = null
        isPreparingInstall = true
        installPercent = 0
        installStageLabel = "APK ફાઇલ ચકાસાઈ રહી છે…"
        val attempt = ++installAttempt
        scope.launchSafe {
            // Fast path: stream directly into PackageInstaller.Session with real byte progress,
            // then show Android's confirmation dialog from THIS Activity (never from the receiver).
            val outcome = ApkInstallCoordinator.stageAndCommit(
                context = context,
                apkFile = apkFile,
                expectedMinVersionCode = expectedVersionCode,
                onUpdate = { update: ApkInstallUpdate ->
                    scope.launch(Dispatchers.Main.immediate) {
                        if (attempt != installAttempt) return@launch
                        installPercent = update.percent
                        installStageLabel = update.label
                    }
                }
            )
            if (attempt != installAttempt) return@launchSafe
            when (outcome) {
                is ApkInstallOutcome.ConfirmationRequired -> {
                    installStageLabel = "Android ઇન્સ્ટોલર ખૂલી રહ્યું છે… તેમાં 'Install' પર પુષ્ટિ કરો."
                    val resultDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                        ApkInstallCoordinator.awaitInstallResult()
                    }
                    val launched = runCatching { installLauncher.launch(outcome.confirmIntent) }
                    if (launched.isFailure) {
                        runCatching {
                            installLauncher.launch(
                                ApkInstallerUtils.buildInstallIntent(context, apkFile, forActivityResult = true)
                            )
                        }.onFailure { err ->
                            isPreparingInstall = false
                            installStageLabel = null
                            errorMessage = "ઇન્સ્ટોલેશન નિષ્ફળ: ${err.localizedMessage}"
                        }
                    }
                    when (val finalOutcome = resultDeferred.await()) {
                        ApkInstallOutcome.Installed -> {
                            isPreparingInstall = false
                            installStageLabel = null
                            verifiedApkFile = null
                            onStatusMessage("અપડેટ ઇન્સ્ટોલ થઈ ગયું છે.")
                        }

                        ApkInstallOutcome.Cancelled -> {
                            isPreparingInstall = false
                            installStageLabel = null
                            errorMessage = "ઇન્સ્ટોલેશન રદ થયું. ફરીથી 'Install Update' દબાવો."
                        }

                        is ApkInstallOutcome.Failed -> {
                            isPreparingInstall = false
                            installStageLabel = null
                            errorMessage = finalOutcome.message
                        }

                        ApkInstallOutcome.NoResponse -> {
                            isPreparingInstall = false
                            installStageLabel = null
                        }

                        is ApkInstallOutcome.ConfirmationRequired -> Unit
                    }
                }

                ApkInstallOutcome.Installed -> {
                    isPreparingInstall = false
                    installStageLabel = null
                    verifiedApkFile = null
                    onStatusMessage("અપડેટ ઇન્સ્ટોલ થઈ ગયું છે.")
                }

                ApkInstallOutcome.Cancelled -> {
                    isPreparingInstall = false
                    installStageLabel = null
                    errorMessage = "ઇન્સ્ટોલેશન રદ થયું. ફરીથી 'Install Update' દબાવો."
                }

                is ApkInstallOutcome.Failed, ApkInstallOutcome.NoResponse -> {
                    // Safe fallback to the legacy ACTION_VIEW installer on OEMs with
                    // restricted PackageInstaller sessions.
                    isPreparingInstall = false
                    installStageLabel = null
                    runCatching {
                        val intent = ApkInstallerUtils.buildInstallIntent(context, apkFile, forActivityResult = false)
                        context.startActivity(intent)
                    }.onFailure { err ->
                        errorMessage = "ઇન્સ્ટોલેશન નિષ્ફળ: ${err.localizedMessage}"
                    }
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val readyFile = verifiedApkFile
            if (event == Lifecycle.Event.ON_RESUME) {
                val avail = releaseState as? ReleaseCheckResult.UpdateAvailable
                val installedCode = ApkInstallerUtils.getCurrentVersionCode(context)
                if (isPreparingInstall && avail != null && installedCode >= avail.latestVersionCode) {
                    // Came back from the system installer with the update applied.
                    isPreparingInstall = false
                    installStageLabel = null
                    verifiedApkFile = null
                    onStatusMessage("અપડેટ સફળતાપૂર્વક ઇન્સ્ટોલ થયું: v${avail.latestVersionName}")
                } else if (waitingInstallPermission && readyFile != null && readyFile.exists()) {
                    if (ApkInstallerUtils.canRequestPackageInstalls(context)) {
                        waitingInstallPermission = false
                        launchVerifiedApk(readyFile)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun checkUpdates() {
        if (isChecking || isDownloading) return
        isChecking = true
        errorMessage = null
        scope.launchSafe {
            val res = GitHubUpdateChecker.checkOfficialRelease(context)
            val cached = if (res is ReleaseCheckResult.UpdateAvailable) {
                withContext(Dispatchers.IO) {
                    GitHubUpdateChecker.getCachedVerifiedApkIfReady(context, res.latestVersionCode)
                }
            } else null

            isChecking = false
            releaseState = res
            verifiedApkFile = cached
            when (res) {
                is ReleaseCheckResult.UpdateAvailable -> {
                    onStatusMessage("નવું અપડેટ ઉપલબ્ધ છે: v${res.latestVersionName}")
                }
                is ReleaseCheckResult.AlreadyUpToDate -> {
                    onStatusMessage("એપ પહેલેથી જ અપ-ટુ-ડેટ છે!")
                }
                is ReleaseCheckResult.NoReleaseAvailable -> {
                    errorMessage = res.message
                }
                is ReleaseCheckResult.NoInternet -> {
                    errorMessage = res.message
                }
                is ReleaseCheckResult.Error -> {
                    errorMessage = res.message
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

    val avail = releaseState as? ReleaseCheckResult.UpdateAvailable
    val upToDate = releaseState as? ReleaseCheckResult.AlreadyUpToDate
    val hasUpdate = avail != null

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
                Icon(
                    Icons.Default.SystemUpdate,
                    contentDescription = null,
                    tint = if (hasUpdate) ext.emerald else MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("અપડેટ સેન્ટર (GitHub Releases)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "વર્તમાન આવૃત્તિ: v$currentVersionName (Code $currentVersionCode)",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        when {
            isChecking -> {
                Text("અપડેટ્સ તપાસી રહ્યા છીએ...", style = MaterialTheme.typography.bodySmall, color = ext.cyan)
            }
            avail != null -> {
                Text(
                    "નવી ઉપલબ્ધ આવૃત્તિ: v${avail.latestVersionName} (Code ${avail.latestVersionCode})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ext.gold,
                    fontWeight = FontWeight.SemiBold
                )
                if (avail.releaseNotes.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Release Notes: ${avail.releaseNotes}", style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
                }
            }
            upToDate != null -> {
                Text(
                    "અપ-ટુ-ડેટ: v${upToDate.latestVersionName} (Code ${upToDate.latestVersionCode})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ext.emerald,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        errorMessage?.let { message ->
            Spacer(Modifier.height(4.dp))
            Text(message, style = MaterialTheme.typography.bodySmall, color = ext.coral)
        }

        if (isPreparingInstall) {
            Spacer(Modifier.height(6.dp))
            Text(
                installStageLabel ?: "ઝડપી ઇન્સ્ટોલર તૈયાર થઈ રહ્યું છે...",
                style = MaterialTheme.typography.labelMedium,
                color = ext.cyan
            )
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { (installPercent.coerceIn(0, 100)) / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .testTag("install_progress_bar"),
                color = ext.cyan,
                trackColor = ext.cardBorder
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "ઇન્સ્ટોલેશન પ્રગતિ: $installPercent%",
                style = MaterialTheme.typography.labelSmall,
                color = ext.cyan
            )
        }

        if (isDownloading) {
            Spacer(Modifier.height(8.dp))
            Text("અપડેટ ડાઉનલોડ થઈ રહ્યું છે... $downloadProgress%", style = MaterialTheme.typography.labelMedium, color = ext.cyan)
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { downloadProgress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = ext.emerald,
                trackColor = ext.cardBorder
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { checkUpdates() },
                enabled = !isChecking && !isDownloading,
                modifier = Modifier
                    .weight(1f)
                    .testTag("check_updates_btn")
            ) {
                Text(if (isChecking) "ચકાસી રહ્યું છે..." else "અપડેટ તપાસો")
            }

            if (avail != null && !isDownloading) {
                val readyApk = verifiedApkFile?.takeIf { it.exists() }
                Button(
                    onClick = {
                        if (readyApk != null) {
                            launchVerifiedApk(readyApk)
                            return@Button
                        }
                        if (downloadManager != null) {
                            errorMessage = null
                            downloadManager.startDownload(avail)
                            onStatusMessage("અપડેટ બેકગ્રાઉન્ડમાં ડાઉનલોડ થઈ રહ્યું છે...")
                            return@Button
                        }
                        localIsDownloading = true
                        localDownloadProgress = 0
                        errorMessage = null
                        scope.launchSafe {
                            val verifiedRes = withContext(Dispatchers.IO) {
                                val cached = GitHubUpdateChecker.getCachedVerifiedApkIfReady(context, avail.latestVersionCode)
                                if (cached != null) return@withContext Result.success(cached)

                                val dlRes = GitHubUpdateChecker.downloadApk(context, avail.apkDownloadUrl) { progress ->
                                    scope.launch(Dispatchers.Main.immediate) {
                                        localDownloadProgress = progress
                                    }
                                }
                                dlRes.mapCatching { apkFile ->
                                    ApkInstallerUtils.verifyDownloadedApk(
                                        context = context,
                                        apkFile = apkFile,
                                        expectedMinVersionCode = avail.latestVersionCode
                                    ).onFailure { apkFile.delete() }.getOrThrow()
                                    apkFile
                                }
                            }
                            localIsDownloading = false
                            verifiedRes.onSuccess { apkFile ->
                                verifiedApkFile = apkFile
                                launchVerifiedApk(apkFile)
                            }.onFailure { err ->
                                errorMessage = "ડાઉનલોડ અથવા ચકાસણી નિષ્ફળ: ${err.localizedMessage}"
                            }
                        }
                    },
                    enabled = !isPreparingInstall,
                    colors = ButtonDefaults.buttonColors(containerColor = ext.emerald),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("download_update_btn")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (readyApk != null) "Install Update" else "Update Now",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
