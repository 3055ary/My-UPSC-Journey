package com.example.data.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * Stages of the in-app update pipeline. [step] is the 1-based step number shown to the
 * user ("પગલું 2/4") so the install never looks like it silently stopped.
 */
enum class ApkInstallStage(val step: Int) {
    VERIFYING(1),
    STAGING(2),
    AWAITING_CONFIRM(3),
    INSTALLING(4),
    DONE(4),
    FAILED(4),
    CANCELLED(4);

    companion object {
        const val TOTAL_STEPS = 4
    }
}

/** One progress tick of the install pipeline. [percent] is 0..100 for the current stage. */
data class ApkInstallUpdate(
    val stage: ApkInstallStage,
    val percent: Int,
    val label: String
)

sealed class ApkInstallOutcome {
    /** Android needs the user to confirm the install; launch this intent from an Activity. */
    data class ConfirmationRequired(val confirmIntent: Intent) : ApkInstallOutcome()

    data object Installed : ApkInstallOutcome()

    data object Cancelled : ApkInstallOutcome()

    data class Failed(val message: String) : ApkInstallOutcome()

    /** The system installer never called back (some OEMs suppress the commit callback). */
    data object NoResponse : ApkInstallOutcome()
}

/**
 * Bridges Android's [PackageInstaller] session callbacks (delivered to
 * [InstallResultReceiver]) with the foreground update screen that started the install.
 *
 * Why this exists: PackageInstaller reports `STATUS_PENDING_USER_ACTION` to a
 * BroadcastReceiver, and Android 10+ blocks `startActivity` from a background receiver.
 * The old code launched the confirmation dialog from the receiver, so tapping
 * "Install Update" did nothing at all and the modal stayed on the same screen.
 * Now the foreground Compose screen receives the confirmation intent through this
 * coordinator and launches it from its own Activity, which always works.
 */
object ApkInstallCoordinator {

    private const val TAG = "ApkInstallCoordinator"

    /** How long to wait for PackageInstaller to report the pending user action. */
    const val CONFIRM_CALLBACK_TIMEOUT_MS = 20_000L

    /** How long to wait for the final install result after the user confirmed. */
    const val RESULT_CALLBACK_TIMEOUT_MS = 120_000L

    private data class InstallCallback(
        val sessionId: Int,
        val status: Int,
        val message: String,
        val confirmIntent: Intent?
    )

    private val callbacks = Channel<InstallCallback>(Channel.CONFLATED)
    private val activeListeners = AtomicInteger(0)

    /** Session id of the install attempt currently shown in the UI (-1 = none yet). */
    private val expectedSessionId = AtomicInteger(-1)

    /** True while an update screen is listening for installer callbacks. */
    val hasActiveListener: Boolean
        get() = activeListeners.get() > 0

    /**
     * Called by [InstallResultReceiver] for every PackageInstaller status.
     * Returns true when a foreground update screen is listening (so the receiver must
     * not try to start the confirmation activity itself).
     */
    fun onInstallerCallback(
        sessionId: Int,
        status: Int,
        message: String,
        confirmIntent: Intent?
    ): Boolean {
        val expected = expectedSessionId.get()
        if (sessionId >= 0 && expected >= 0 && sessionId != expected) {
            // Late callback from a previous/abandoned session — never let it drive the UI.
            Log.i(TAG, "Ignoring stale installer callback for session $sessionId (expected $expected)")
            return hasActiveListener
        }
        callbacks.trySend(InstallCallback(sessionId, status, message, confirmIntent))
        return hasActiveListener
    }

    /**
     * Verifies the downloaded APK, streams it into a [PackageInstaller] session
     * (reporting real byte progress) and commits it. Waits for the first installer
     * callback and returns [ApkInstallOutcome.ConfirmationRequired] when Android wants
     * the user to confirm, so the caller can launch the intent from the foreground.
     */
    suspend fun stageAndCommit(
        context: Context,
        apkFile: File,
        expectedMinVersionCode: Int? = null,
        confirmTimeoutMs: Long = CONFIRM_CALLBACK_TIMEOUT_MS,
        onUpdate: (ApkInstallUpdate) -> Unit = {}
    ): ApkInstallOutcome {
        onUpdate(
            ApkInstallUpdate(
                stage = ApkInstallStage.VERIFYING,
                percent = 0,
                label = "APK ફાઇલ ચકાસાઈ રહી છે… (Verifying downloaded APK)"
            )
        )
        val verification = withContext(Dispatchers.IO) {
            ApkInstallerUtils.verifyDownloadedApk(context, apkFile, expectedMinVersionCode)
        }
        verification.exceptionOrNull()?.let { error ->
            return ApkInstallOutcome.Failed(error.localizedMessage ?: "APK ચકાસણી નિષ્ફળ ગઈ.")
        }

        activeListeners.incrementAndGet()
        try {
            expectedSessionId.set(-1)
            drainCallbacks()
            var lastPercent = -1
            val session = withContext(Dispatchers.IO) {
                ApkInstallerUtils.installWithPackageInstallerSession(
                    context = context,
                    apkFile = apkFile,
                    expectedMinVersionCode = expectedMinVersionCode,
                    onSessionCreated = { sessionId -> expectedSessionId.set(sessionId) },
                    onProgress = { percent ->
                        val clamped = percent.coerceIn(0, 100)
                        if (clamped != lastPercent) {
                            lastPercent = clamped
                            onUpdate(
                                ApkInstallUpdate(
                                    stage = ApkInstallStage.STAGING,
                                    percent = clamped,
                                    label = "ઇન્સ્ટોલર સેશનમાં લખાઈ રહ્યું છે… (Staging APK $clamped%)"
                                )
                            )
                        }
                    }
                )
            }
            if (session.isFailure) {
                val message = session.exceptionOrNull()?.localizedMessage
                    ?: "Android ઇન્સ્ટોલર સેશન શરૂ કરી શકાયું નથી."
                Log.w(TAG, "PackageInstaller session failed: $message")
                return ApkInstallOutcome.Failed(message)
            }

            onUpdate(
                ApkInstallUpdate(
                    stage = ApkInstallStage.AWAITING_CONFIRM,
                    percent = 100,
                    label = "Android ઇન્સ્ટોલર પુષ્ટિની રાહ જોઈ રહ્યું છે… (Waiting for system installer)"
                )
            )

            val callback = withTimeoutOrNull(confirmTimeoutMs) { callbacks.receive() }
            if (callback == null) {
                Log.w(TAG, "No PackageInstaller callback within ${confirmTimeoutMs}ms")
                return ApkInstallOutcome.NoResponse
            }
            return resolveCallback(callback.status, callback.message, callback.confirmIntent)
        } finally {
            activeListeners.decrementAndGet()
        }
    }

    /**
     * Waits for the final install result after the confirmation screen was shown.
     * Pending-user-action events are skipped because they were already handled.
     */
    suspend fun awaitInstallResult(
        timeoutMs: Long = RESULT_CALLBACK_TIMEOUT_MS
    ): ApkInstallOutcome {
        activeListeners.incrementAndGet()
        try {
            while (true) {
                val callback = withTimeoutOrNull(timeoutMs) { callbacks.receive() } ?: return ApkInstallOutcome.NoResponse
                if (callback.status == PackageInstaller.STATUS_PENDING_USER_ACTION) continue
                return resolveCallback(callback.status, callback.message, callback.confirmIntent)
            }
        } finally {
            activeListeners.decrementAndGet()
        }
    }

    /** Drops any buffered callback so a stale status cannot be attributed to a new install. */
    fun drainCallbacks() {
        while (callbacks.tryReceive().isSuccess) {
            // drain
        }
    }

    internal fun resolveCallback(
        status: Int,
        message: String,
        confirmIntent: Intent?
    ): ApkInstallOutcome {
        return when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                if (confirmIntent == null) {
                    ApkInstallOutcome.Failed("Android ઇન્સ્ટોલ પુષ્ટિ સ્ક્રીન ખૂલી શકી નથી.")
                } else {
                    ApkInstallOutcome.ConfirmationRequired(confirmIntent)
                }
            }

            PackageInstaller.STATUS_SUCCESS -> ApkInstallOutcome.Installed
            PackageInstaller.STATUS_FAILURE_ABORTED -> ApkInstallOutcome.Cancelled
            else -> ApkInstallOutcome.Failed(
                message.ifBlank {
                    "Android ઇન્સ્ટોલરે ઇન્સ્ટોલ નિષ્ફળ કર્યું (status $status)."
                }
            )
        }
    }
}
