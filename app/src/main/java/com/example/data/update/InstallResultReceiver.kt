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
 * Immediately launches the system install confirmation dialog on STATUS_PENDING_USER_ACTION
 * and removes the cached APK on STATUS_SUCCESS.
 */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirmIntent) }
                        .onFailure { Log.e(TAG, "Failed to launch install confirmation", it) }
                }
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
    }

    companion object {
        private const val TAG = "InstallResultReceiver"
    }
}
