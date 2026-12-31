package com.example.ui.screens

import com.example.ui.launchSafe
import android.app.Activity
import android.content.Intent
import android.net.Uri
import com.example.ui.components.LinkCopyButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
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
import com.example.data.update.ApkInstallStage
import com.example.data.update.ApkInstallUpdate
import com.example.data.update.ApkInstallerUtils
import com.example.data.update.GitHubUpdateChecker
import com.example.data.update.ReleaseCheckResult
import com.example.ui.components.DarkCard
import com.example.ui.theme.LocalUpscColors
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class UpdateModalPhase {
    CHECKING,
    UPDATE_AVAILABLE,
    UP_TO_DATE,
    NO_RELEASE,
    NO_INTERNET,
    DOWNLOADING,
    DOWNLOAD_COMPLETE,
    READY_TO_INSTALL,
    INSTALL_PREPARING,
    AWAITING_CONFIRM,
    INSTALLING,
    INSTALL_SUCCESS,
    INSTALLATION_CANCELLED,
    CHECK_FAILED
}

/** Short Gujarati + English label for each install step, shown under the progress bar. */
private fun installStageText(stage: ApkInstallStage): String = when (stage) {
    ApkInstallStage.VERIFYING -> "પગલું 1/4: APK ચકાસણી"
    ApkInstallStage.STAGING -> "પગલું 2/4: ઇન્સ્ટોલર તૈયારી"
    ApkInstallStage.AWAITING_CONFIRM -> "પગલું 3/4: Android પુષ્ટિ"
    ApkInstallStage.INSTALLING -> "પગલું 4/4: ઇન્સ્ટોલેશન"
    ApkInstallStage.DONE -> "પગલું 4/4: પૂર્ણ"
    ApkInstallStage.FAILED -> "ઇન્સ્ટોલેશન નિષ્ફળ"
    ApkInstallStage.CANCELLED -> "ઇન્સ્ટોલેશન રદ"
}

@Composable
fun UpdateNotificationModal(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val ext = LocalUpscColors.current
    val scope = rememberCoroutineScope()
    val downloadManager = remember(context) {
        (context.applicationContext as? UpscApplication)?.appUpdateDownloadManager
    }
    val dlState = downloadManager?.state?.collectAsStateWithLifecycle()?.value

    var phase by remember { mutableStateOf(UpdateModalPhase.CHECKING) }
    var checkResult by remember { mutableStateOf<ReleaseCheckResult?>(null) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var downloadedApkFile by remember { mutableStateOf<File?>(null) }
    var verifiedApkPath by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var needsInstallPermission by remember { mutableStateOf(false) }
    var installStage by remember { mutableStateOf(ApkInstallStage.VERIFYING) }
    var installPercent by remember { mutableIntStateOf(0) }
    var installLabel by remember { mutableStateOf("") }
    // Bumped on every new install attempt so a late coroutine result can never
    // overwrite the state of a newer attempt.
    var installAttempt by remember { mutableIntStateOf(0) }

    val installApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val avail = checkResult as? ReleaseCheckResult.UpdateAvailable
        val currentCode = ApkInstallerUtils.getCurrentVersionCode(context)
        if (avail != null && currentCode >= avail.latestVersionCode) {
            installAttempt++
            installStage = ApkInstallStage.DONE
            installPercent = 100
            phase = UpdateModalPhase.INSTALL_SUCCESS
            downloadedApkFile = null
            verifiedApkPath = null
            runCatching { ApkInstallerUtils.cleanupStaleCachedApks(context) }
        } else if (result.resultCode == Activity.RESULT_CANCELED) {
            installAttempt++
            phase = UpdateModalPhase.INSTALLATION_CANCELLED
        }
        // Otherwise the system installer is still finishing; the PackageInstaller
        // callback (see ApkInstallCoordinator.awaitInstallResult) reports the result.
    }

    /**
     * Full install pipeline with visible progress:
     * 1/4 verify APK → 2/4 stage into PackageInstaller session (real %) →
     * 3/4 show Android's confirmation dialog from THIS Activity →
     * 4/4 report the real result (installed / cancelled / failed).
     */
    fun launchSystemInstaller(apkFile: File, expectedVersionCode: Int?) {
        if (!ApkInstallerUtils.canRequestPackageInstalls(context)) {
            needsInstallPermission = true
            phase = UpdateModalPhase.READY_TO_INSTALL
            return
        }
        needsInstallPermission = false
        val attempt = ++installAttempt
        phase = UpdateModalPhase.INSTALL_PREPARING
        installStage = ApkInstallStage.VERIFYING
        installPercent = 0
        installLabel = "APK ફાઇલ ચકાસાઈ રહી છે…"
        errorMessage = null
        scope.launchSafe {
            val outcome = ApkInstallCoordinator.stageAndCommit(
                context = context,
                apkFile = apkFile,
                expectedMinVersionCode = expectedVersionCode,
                onUpdate = { update: ApkInstallUpdate ->
                    scope.launch(Dispatchers.Main.immediate) {
                        if (attempt != installAttempt) return@launch
                        installStage = update.stage
                        installPercent = update.percent
                        installLabel = update.label
                    }
                }
            )
            if (attempt != installAttempt) return@launchSafe

            when (outcome) {
                is ApkInstallOutcome.ConfirmationRequired -> {
                    verifiedApkPath = apkFile.absolutePath
                    phase = UpdateModalPhase.AWAITING_CONFIRM
                    installStage = ApkInstallStage.AWAITING_CONFIRM
                    installPercent = 100
                    installLabel = "Android ઇન્સ્ટોલર ખૂલી રહ્યું છે… તેમાં 'Install' પર પુષ્ટિ કરો."
                    // Start listening BEFORE the confirmation dialog opens so an immediate
                    // cancel/confirm callback can never be missed.
                    val resultDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                        ApkInstallCoordinator.awaitInstallResult()
                    }
                    val launched = runCatching {
                        installApkLauncher.launch(outcome.confirmIntent)
                    }
                    if (launched.isFailure) {
                        // Some OEM builds refuse the confirmation activity; fall back to the
                        // standard package-archive installer so the user always sees a dialog.
                        val fallback = runCatching {
                            installApkLauncher.launch(
                                ApkInstallerUtils.buildInstallIntent(
                                    context = context,
                                    apkFile = apkFile,
                                    forActivityResult = true
                                )
                            )
                        }
                        if (fallback.isFailure) {
                            errorMessage = "Android ઇન્સ્ટોલર ખોલી શકાયું નથી: " +
                                "${fallback.exceptionOrNull()?.localizedMessage ?: "Unknown error"}"
                            phase = UpdateModalPhase.CHECK_FAILED
                            return@launchSafe
                        }
                    }
                    phase = UpdateModalPhase.INSTALLING
                    installStage = ApkInstallStage.INSTALLING
                    installLabel = "Android ઇન્સ્ટોલરમાં ઇન્સ્ટોલ થઈ રહ્યું છે… (Installing…)"
                    val finalOutcome = resultDeferred.await()
                    if (attempt != installAttempt) return@launchSafe
                    when (finalOutcome) {
                        ApkInstallOutcome.Installed -> {
                            installStage = ApkInstallStage.DONE
                            installPercent = 100
                            phase = UpdateModalPhase.INSTALL_SUCCESS
                            downloadedApkFile = null
                            verifiedApkPath = null
                            runCatching { ApkInstallerUtils.cleanupStaleCachedApks(context) }
                        }

                        ApkInstallOutcome.Cancelled -> {
                            phase = UpdateModalPhase.INSTALLATION_CANCELLED
                        }

                        is ApkInstallOutcome.Failed -> {
                            errorMessage = finalOutcome.message
                            phase = UpdateModalPhase.INSTALLATION_CANCELLED
                        }

                        ApkInstallOutcome.NoResponse -> {
                            errorMessage = "ઇન્સ્ટોલેશનનું પરિણામ મળ્યું નથી. એપ ખોલીને ફરી ચકાસો."
                            phase = UpdateModalPhase.INSTALLATION_CANCELLED
                        }

                        is ApkInstallOutcome.ConfirmationRequired -> Unit
                    }
                }

                ApkInstallOutcome.Installed -> {
                    installStage = ApkInstallStage.DONE
                    installPercent = 100
                    phase = UpdateModalPhase.INSTALL_SUCCESS
                    downloadedApkFile = null
                    verifiedApkPath = null
                    runCatching { ApkInstallerUtils.cleanupStaleCachedApks(context) }
                }

                ApkInstallOutcome.Cancelled -> phase = UpdateModalPhase.INSTALLATION_CANCELLED

                is ApkInstallOutcome.Failed, ApkInstallOutcome.NoResponse -> {
                    // Fast session path unavailable on this device: fall back to the classic
                    // package-archive installer instead of stopping silently.
                    val reason = (outcome as? ApkInstallOutcome.Failed)?.message
                    needsInstallPermission = !ApkInstallerUtils.canRequestPackageInstalls(context)
                    if (needsInstallPermission) {
                        phase = UpdateModalPhase.READY_TO_INSTALL
                        return@launchSafe
                    }
                    installLabel = "ઝડપી ઇન્સ્ટોલર ઉપલબ્ધ નથી — Android સ્ટાન્ડર્ડ ઇન્સ્ટોલર ખૂલી રહ્યું છે…"
                    val fallback = runCatching {
                        installApkLauncher.launch(
                            ApkInstallerUtils.buildInstallIntent(
                                context = context,
                                apkFile = apkFile,
                                forActivityResult = true
                            )
                        )
                    }
                    if (fallback.isFailure) {
                        errorMessage = reason ?: "Android ઇન્સ્ટોલર ખોલી શકાયું નથી."
                        phase = UpdateModalPhase.CHECK_FAILED
                    } else {
                        phase = UpdateModalPhase.INSTALLING
                        installStage = ApkInstallStage.INSTALLING
                        installPercent = 100
                        // The classic package-archive installer never answers the
                        // PackageInstaller callback, so poll the installed version code
                        // and report the real outcome as soon as it changes.
                        val avail = checkResult as? ReleaseCheckResult.UpdateAvailable
                        var installed = false
                        var waitedSeconds = 0
                        while (waitedSeconds < 90) {
                            delay(1_000)
                            waitedSeconds++
                            if (attempt != installAttempt) return@launchSafe
                            val code = ApkInstallerUtils.getCurrentVersionCode(context)
                            if (avail != null && code >= avail.latestVersionCode) {
                                installed = true
                                break
                            }
                            if (phase == UpdateModalPhase.INSTALLATION_CANCELLED) return@launchSafe
                        }
                        if (attempt != installAttempt) return@launchSafe
                        if (installed) {
                            installStage = ApkInstallStage.DONE
                            installPercent = 100
                            phase = UpdateModalPhase.INSTALL_SUCCESS
                            downloadedApkFile = null
                            verifiedApkPath = null
                            runCatching { ApkInstallerUtils.cleanupStaleCachedApks(context) }
                        } else if (phase == UpdateModalPhase.INSTALLING) {
                            errorMessage = "ઇન્સ્ટોલેશન પૂર્ણ થયું નથી. ફરી 'Install Update' દબાવો."
                            phase = UpdateModalPhase.INSTALLATION_CANCELLED
                        }
                    }
                }
            }
        }
    }

    val installPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val granted = ApkInstallerUtils.canRequestPackageInstalls(context)
        needsInstallPermission = !granted
        val file = downloadedApkFile
        val avail = checkResult as? ReleaseCheckResult.UpdateAvailable
        if (granted && file != null) {
            phase = UpdateModalPhase.READY_TO_INSTALL
            launchSystemInstaller(file, avail?.latestVersionCode)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val file = downloadedApkFile
            if (event == Lifecycle.Event.ON_RESUME) {
                val avail = checkResult as? ReleaseCheckResult.UpdateAvailable
                val installedCode = ApkInstallerUtils.getCurrentVersionCode(context)
                if (avail != null &&
                    installedCode >= avail.latestVersionCode &&
                    (phase == UpdateModalPhase.INSTALLING ||
                        phase == UpdateModalPhase.AWAITING_CONFIRM ||
                        phase == UpdateModalPhase.INSTALL_PREPARING)
                ) {
                    // Returned from the system installer with the new version installed.
                    installAttempt++
                    installStage = ApkInstallStage.DONE
                    installPercent = 100
                    phase = UpdateModalPhase.INSTALL_SUCCESS
                    downloadedApkFile = null
                    verifiedApkPath = null
                    runCatching { ApkInstallerUtils.cleanupStaleCachedApks(context) }
                } else if (needsInstallPermission && file != null) {
                    val granted = ApkInstallerUtils.canRequestPackageInstalls(context)
                    if (granted) {
                        needsInstallPermission = false
                        phase = UpdateModalPhase.READY_TO_INSTALL
                        launchSystemInstaller(file, avail?.latestVersionCode)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun performCheck() {
        if (phase == UpdateModalPhase.DOWNLOADING ||
            phase == UpdateModalPhase.INSTALL_PREPARING ||
            phase == UpdateModalPhase.AWAITING_CONFIRM ||
            phase == UpdateModalPhase.INSTALLING
        ) {
            return
        }
        // Any in-flight install coroutine from a previous attempt is now stale.
        installAttempt++
        val ongoing = downloadManager?.state?.value
        if (ongoing != null && ongoing.isDownloading) {
            phase = UpdateModalPhase.DOWNLOADING
            downloadProgress = ongoing.progress
            return
        }
        phase = UpdateModalPhase.CHECKING
        errorMessage = null
        downloadedApkFile = null
        verifiedApkPath = null
        needsInstallPermission = false
        scope.launchSafe {
            val res = GitHubUpdateChecker.checkOfficialRelease(context)
            val cachedApk = if (res is ReleaseCheckResult.UpdateAvailable) {
                withContext(Dispatchers.IO) {
                    GitHubUpdateChecker.getCachedVerifiedApkIfReady(context, res.latestVersionCode)
                }
            } else null

            checkResult = res
            if (res is ReleaseCheckResult.UpdateAvailable && cachedApk != null) {
                downloadedApkFile = cachedApk
                verifiedApkPath = cachedApk.absolutePath
                needsInstallPermission = !ApkInstallerUtils.canRequestPackageInstalls(context)
                phase = UpdateModalPhase.READY_TO_INSTALL
            } else {
                phase = when (res) {
                    is ReleaseCheckResult.UpdateAvailable -> UpdateModalPhase.UPDATE_AVAILABLE
                    is ReleaseCheckResult.AlreadyUpToDate -> UpdateModalPhase.UP_TO_DATE
                    is ReleaseCheckResult.NoReleaseAvailable -> UpdateModalPhase.NO_RELEASE
                    is ReleaseCheckResult.NoInternet -> UpdateModalPhase.NO_INTERNET
                    is ReleaseCheckResult.Error -> {
                        errorMessage = res.message
                        UpdateModalPhase.CHECK_FAILED
                    }
                }
            }
        }
    }

    fun startDownloadAndInstall(avail: ReleaseCheckResult.UpdateAvailable) {
        if (phase == UpdateModalPhase.DOWNLOADING || phase == UpdateModalPhase.CHECKING) return
        phase = UpdateModalPhase.DOWNLOADING
        downloadProgress = 0
        errorMessage = null
        downloadedApkFile = null
        verifiedApkPath = null

        if (downloadManager != null) {
            downloadManager.startDownload(avail)
            return
        }

        scope.launchSafe {
            val outcome = withContext(Dispatchers.IO) {
                val cached = GitHubUpdateChecker.getCachedVerifiedApkIfReady(context, avail.latestVersionCode)
                if (cached != null) {
                    return@withContext Result.success(cached)
                }
                val dlRes = GitHubUpdateChecker.downloadApk(context, avail.apkDownloadUrl) { p ->
                    scope.launch(Dispatchers.Main.immediate) {
                        downloadProgress = p
                    }
                }
                dlRes.mapCatching { apkFile ->
                    val verRes = ApkInstallerUtils.verifyDownloadedApk(
                        context = context,
                        apkFile = apkFile,
                        expectedMinVersionCode = avail.latestVersionCode
                    )
                    verRes.onFailure { apkFile.delete() }.getOrThrow()
                    apkFile
                }
            }

            outcome.onSuccess { apkFile ->
                downloadedApkFile = apkFile
                verifiedApkPath = apkFile.absolutePath
                phase = UpdateModalPhase.READY_TO_INSTALL
                launchSystemInstaller(apkFile, avail.latestVersionCode)
            }.onFailure { err ->
                errorMessage = err.localizedMessage ?: "ડાઉનલોડ અથવા APK ચકાસણી નિષ્ફળ."
                phase = UpdateModalPhase.CHECK_FAILED
            }
        }
    }

    LaunchedEffect(dlState?.isDownloading, dlState?.progress, dlState?.downloadedApkFile, dlState?.errorMessage) {
        val ds = dlState ?: return@LaunchedEffect
        val avail = checkResult as? ReleaseCheckResult.UpdateAvailable
        if (ds.isDownloading) {
            phase = UpdateModalPhase.DOWNLOADING
            downloadProgress = ds.progress
        } else if (avail != null && ds.versionCode == avail.latestVersionCode && ds.downloadedApkFile != null && ds.downloadedApkFile.exists() && phase == UpdateModalPhase.DOWNLOADING) {
            downloadedApkFile = ds.downloadedApkFile
            verifiedApkPath = ds.downloadedApkFile.absolutePath
            phase = UpdateModalPhase.READY_TO_INSTALL
            launchSystemInstaller(ds.downloadedApkFile, avail.latestVersionCode)
        } else if (!ds.errorMessage.isNullOrBlank() && phase == UpdateModalPhase.DOWNLOADING) {
            errorMessage = ds.errorMessage
            phase = UpdateModalPhase.CHECK_FAILED
        }
    }

    LaunchedEffect(Unit) {
        performCheck()
    }

    val isBusy = phase == UpdateModalPhase.CHECKING ||
        phase == UpdateModalPhase.DOWNLOADING ||
        phase == UpdateModalPhase.INSTALL_PREPARING ||
        phase == UpdateModalPhase.AWAITING_CONFIRM ||
        phase == UpdateModalPhase.INSTALLING

    AlertDialog(
        onDismissRequest = onDismiss,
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
                when (phase) {
                    UpdateModalPhase.CHECKING -> {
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
                                    "અપડેટ્સ તપાસી રહ્યા છીએ... (Checking for updates...)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ext.cyan
                                )
                            }
                        }
                    }

                    UpdateModalPhase.UPDATE_AVAILABLE,
                    UpdateModalPhase.DOWNLOADING,
                    UpdateModalPhase.DOWNLOAD_COMPLETE,
                    UpdateModalPhase.READY_TO_INSTALL,
                    UpdateModalPhase.INSTALL_PREPARING,
                    UpdateModalPhase.AWAITING_CONFIRM,
                    UpdateModalPhase.INSTALLING,
                    UpdateModalPhase.INSTALL_SUCCESS,
                    UpdateModalPhase.INSTALLATION_CANCELLED -> {
                        val res = checkResult as? ReleaseCheckResult.UpdateAvailable
                        if (res != null) {
                            DarkCard(accentBorder = ext.emerald) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CloudDownload, contentDescription = null, tint = ext.emerald)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "નવું અપડેટ ઉપલબ્ધ છે (Update Available)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ext.emerald,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "નવી આવૃત્તિ: v${res.latestVersionName} (Code ${res.latestVersionCode})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "હાલ ઇન્સ્ટોલ થયેલ: v${res.installedVersionName} (Code ${res.installedVersionCode})",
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
                                    Text("Release Notes:", style = MaterialTheme.typography.labelMedium, color = ext.gold)
                                    Text(
                                        res.releaseNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        when (phase) {
                            UpdateModalPhase.DOWNLOADING -> {
                                Text(
                                    "અપડેટ ડાઉનલોડ થઈ રહ્યું છે... $downloadProgress% (Downloading Update...)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ext.cyan
                                )
                                LinearProgressIndicator(
                                    progress = { downloadProgress / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50)),
                                    color = ext.emerald,
                                    trackColor = ext.cardBorder
                                )
                            }

                            UpdateModalPhase.DOWNLOAD_COMPLETE -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ext.emerald, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "ડાઉનલોડ પૂર્ણ (Download Complete) — APK ચકાસાઈ રહ્યું છે...",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ext.emerald
                                    )
                                }
                            }

                            UpdateModalPhase.READY_TO_INSTALL -> {
                                DarkCard(accentBorder = ext.cyan) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.InstallMobile, contentDescription = null, tint = ext.cyan)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "ઇન્સ્ટોલ માટે તૈયાર (Ready to Install)",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = ext.cyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    if (needsInstallPermission) {
                                        Text(
                                            "એપ અપડેટ ઇન્સ્ટોલ કરવા માટે Android સેટિંગ્સમાં 'Allow from this source' પરવાનગી ચાલુ કરો, પછી પાછા આવી ઇન્સ્ટોલ કરો.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ext.gold
                                        )
                                    } else {
                                        Text(
                                            "ડાઉનલોડ પૂર્ણ અને APK વેરિફાઇ થઈ ગયું છે. Android સિસ્ટમ ઇન્સ્ટોલરથી પુષ્ટિ કરો.",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }

                            UpdateModalPhase.INSTALL_PREPARING,
                            UpdateModalPhase.AWAITING_CONFIRM,
                            UpdateModalPhase.INSTALLING -> {
                                DarkCard(accentBorder = ext.cyan) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.InstallMobile,
                                            contentDescription = null,
                                            tint = ext.cyan
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            installStageText(installStage),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = ext.cyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        if (installLabel.isBlank()) {
                                            "ઇન્સ્ટોલેશન ચાલુ છે… (Installing update…)"
                                        } else {
                                            installLabel
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.testTag("install_stage_label")
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    LinearProgressIndicator(
                                        progress = { (installPercent.coerceIn(0, 100)) / 100f },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(50))
                                            .testTag("install_progress_bar"),
                                        color = ext.emerald,
                                        trackColor = ext.cardBorder
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "પ્રગતિ: $installPercent% • પગલું ${installStage.step}/${ApkInstallStage.TOTAL_STEPS}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.emerald,
                                        modifier = Modifier.testTag("install_progress_text")
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "Android ઇન્સ્ટોલર સ્ક્રીન ખૂલે ત્યારે 'Install' પર પુષ્ટિ કરવી. ઇન્સ્ટોલ થતાં એપ જાતે બંધ થઈને નવી આવૃત્તિમાં ખૂલશે.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textMuted
                                    )
                                    if (!errorMessage.isNullOrBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            errorMessage.orEmpty(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.coral
                                        )
                                    }
                                }
                            }

                            UpdateModalPhase.INSTALL_SUCCESS -> {
                                DarkCard(accentBorder = ext.emerald) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = ext.emerald
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "અપડેટ ઇન્સ્ટોલ થઈ ગયું (Update Installed)",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = ext.emerald,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "હાલની આવૃત્તિ: v${ApkInstallerUtils.getCurrentVersionName(context)} (Code ${ApkInstallerUtils.getCurrentVersionCode(context)}). એપ ફરીથી ખોલો.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }

                            UpdateModalPhase.INSTALLATION_CANCELLED -> {
                                DarkCard(accentBorder = ext.gold) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Cancel, contentDescription = null, tint = ext.gold)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "ઇન્સ્ટોલેશન રદ થયું (Installation Cancelled)",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = ext.gold,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        errorMessage ?: "ડાઉનલોડ કરેલ APK તૈયાર છે. તમે ફરીથી 'Install Update' દબાવીને ઇન્સ્ટોલ કરી શકો છો.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }

                            else -> Unit
                        }
                    }

                    UpdateModalPhase.UP_TO_DATE -> {
                        val res = checkResult as? ReleaseCheckResult.AlreadyUpToDate
                        DarkCard(accentBorder = ext.cyan) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ext.emerald)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "એપ પહેલેથી જ અપ-ટુ-ડેટ છે (Already Up to Date)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            if (res != null) {
                                Text(
                                    "ઇન્સ્ટોલ થયેલ આવૃત્તિ: v${res.installedVersionName} (Code ${res.installedVersionCode})",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    "નવીનતમ Release: v${res.latestVersionName} (Code ${res.latestVersionCode})",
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
                    }

                    UpdateModalPhase.NO_INTERNET -> {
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
                                "અપડેટ તપાસવા માટે ઇન્ટરનેટ કનેક્શન જરૂરી છે. કૃપા કરીને નેટવર્ક ચકાસો અને ફરી પ્રયાસ કરો.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    UpdateModalPhase.NO_RELEASE -> {
                        val msg = (checkResult as? ReleaseCheckResult.NoReleaseAvailable)?.message
                            ?: "GitHub Releases પર હજુ કોઈ પ્રકાશિત આવૃત્તિ ઉપલબ્ધ નથી."
                        DarkCard(accentBorder = ext.gold) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = ext.gold)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "કોઈ સત્તાવાર રિલીઝ ઉપલબ્ધ નથી",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ext.gold,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "$msg\nહાલની આવૃત્તિ: v${ApkInstallerUtils.getCurrentVersionName(context)} (Code ${ApkInstallerUtils.getCurrentVersionCode(context)})",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    UpdateModalPhase.CHECK_FAILED -> {
                        DarkCard(accentBorder = ext.coral) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = ext.coral)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "અપડેટ તપાસ નિષ્ફળ (Update Check Failed)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ext.coral,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                errorMessage ?: "GitHub Release સાથે સમસ્યા આવી.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            val avail = checkResult as? ReleaseCheckResult.UpdateAvailable
            when (phase) {
                UpdateModalPhase.UPDATE_AVAILABLE -> {
                    if (avail != null) {
                        Button(
                            onClick = { startDownloadAndInstall(avail) },
                            colors = ButtonDefaults.buttonColors(containerColor = ext.emerald),
                            modifier = Modifier.testTag("download_update_action_btn")
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, tint = Color.Black)
                            Spacer(Modifier.width(6.dp))
                            Text("Update Now", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                UpdateModalPhase.DOWNLOADING, UpdateModalPhase.DOWNLOAD_COMPLETE -> {
                    Button(onClick = {}, enabled = false) {
                        Text("ડાઉનલોડ ચાલુ ($downloadProgress%)")
                    }
                }

                UpdateModalPhase.INSTALL_PREPARING,
                UpdateModalPhase.AWAITING_CONFIRM,
                UpdateModalPhase.INSTALLING -> {
                    Button(
                        onClick = {},
                        enabled = false,
                        colors = ButtonDefaults.buttonColors(containerColor = ext.cyan),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("install_in_progress_btn")
                    ) {
                        Icon(Icons.Default.InstallMobile, contentDescription = null, tint = Color.Black)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (phase == UpdateModalPhase.AWAITING_CONFIRM) {
                                "Android પુષ્ટિની રાહ… ($installPercent%)"
                            } else {
                                "ઇન્સ્ટોલ ચાલુ છે… ($installPercent%)"
                            },
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                UpdateModalPhase.INSTALL_SUCCESS -> {
                    Button(
                        onClick = { ApkInstallerUtils.relaunchApp(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = ext.emerald),
                        modifier = Modifier.testTag("reopen_app_after_install_btn")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.Black)
                        Spacer(Modifier.width(6.dp))
                        Text("Reopen App (એપ ખોલો)", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }

                UpdateModalPhase.READY_TO_INSTALL, UpdateModalPhase.INSTALLATION_CANCELLED -> {
                    val file = downloadedApkFile
                    if (needsInstallPermission) {
                        Button(
                            onClick = {
                                val settingsIntent = ApkInstallerUtils.buildInstallPermissionSettingsIntent(context)
                                if (settingsIntent != null) {
                                    installPermissionLauncher.launch(settingsIntent)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ext.gold),
                            modifier = Modifier.testTag("grant_install_permission_btn")
                        ) {
                            Text("Allow Install Permission", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    } else if (file != null) {
                        Button(
                            onClick = { launchSystemInstaller(file, avail?.latestVersionCode) },
                            colors = ButtonDefaults.buttonColors(containerColor = ext.emerald),
                            modifier = Modifier.testTag("install_update_action_btn")
                        ) {
                            Text("Install Update (ઇન્સ્ટોલ કરો)", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                UpdateModalPhase.NO_INTERNET, UpdateModalPhase.CHECK_FAILED -> {
                    Button(
                        onClick = { performCheck() },
                        enabled = !isBusy,
                        modifier = Modifier.testTag("retry_update_check_btn")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Retry (ફરી Check કરો)")
                    }
                }

                UpdateModalPhase.UP_TO_DATE, UpdateModalPhase.NO_RELEASE -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { performCheck() }, enabled = !isBusy) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Check")
                        }
                        Button(onClick = onDismiss) {
                            Text("ઠીક છે (Done)")
                        }
                    }
                }

                UpdateModalPhase.CHECKING -> Unit
            }
        },
        dismissButton = {
            val res = checkResult
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val installInFlight = phase == UpdateModalPhase.INSTALL_PREPARING ||
                    phase == UpdateModalPhase.AWAITING_CONFIRM ||
                    phase == UpdateModalPhase.INSTALLING
                if (res is ReleaseCheckResult.UpdateAvailable &&
                    phase != UpdateModalPhase.DOWNLOADING &&
                    !installInFlight
                ) {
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
                        Text("Release")
                    }
                    // 🔗 copies the release page link.
                    LinkCopyButton(url = res.htmlUrl)
                }
                if (phase == UpdateModalPhase.UP_TO_DATE ||
                    phase == UpdateModalPhase.READY_TO_INSTALL ||
                    phase == UpdateModalPhase.INSTALL_SUCCESS
                ) {
                    TextButton(onClick = { ApkInstallerUtils.relaunchApp(context) }) {
                        Text("Reopen App")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(if (phase == UpdateModalPhase.DOWNLOADING) "બેકગ્રાઉન્ડમાં ચાલુ રાખો" else "Later (પછીથી)")
                }
            }
        }
    )
}
