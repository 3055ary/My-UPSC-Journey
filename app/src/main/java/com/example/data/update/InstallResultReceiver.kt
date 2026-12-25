package com.example.data.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import java.io.File

/**
 * Handles commit callbacks from Android's streaming [PackageInstaller.Session] API.
 *
 * The callback is handed to [ApkInstallCoordinator] so the foreground update screen
 * (modal or settings card) can launch the system confirmation dialog from its Activity.
 * Android 10+ blocks activity starts made directly from a BroadcastReceiver, which is
 * exactly why tapping "Install Update" used to produce no visible reaction at all.
 * When no update screen is listening (user closed the dialog), we still try the legacy
 * direct launch so a backgrounded install is never silently lost.
 */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)

        val confirmIntent = if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_INTENT)
            }
        } else {
            null
        }

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                Log.i(TAG, "PackageInstaller needs user confirmation")
            }

            PackageInstaller.STATUS_SUCCESS -> {
                Log.i(TAG, "PackageInstaller update succeeded")
                runCatching {
                    File(File(context.cacheDir, "updates"), "app-release.apk").delete()
                    ApkInstallerUtils.clearVerificationCache()
                }
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                Log.i(TAG, "PackageInstaller update cancelled by user: $message")
            }

            else -> {
                Log.e(TAG, "PackageInstaller update failed (status=$status): $message")
            }
        }

        val handledByUi = ApkInstallCoordinator.onInstallerCallback(
            sessionId = sessionId,
            status = status,
            message = message,
            confirmIntent = confirmIntent
        )
        if (!handledByUi && confirmIntent != null) {
            confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(confirmIntent) }
                .onFailure { Log.e(TAG, "Failed to launch install confirmation", it) }
        }
    }

    companion object {
        private const val TAG = "InstallResultReceiver"
    }
}
