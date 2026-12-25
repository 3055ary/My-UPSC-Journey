package com.example

import android.content.Intent
import android.content.pm.PackageInstaller
import com.example.data.update.ApkInstallCoordinator
import com.example.data.update.ApkInstallOutcome
import com.example.data.update.ApkInstallStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression coverage for the "Install Update does nothing" bug:
 * every PackageInstaller status must map to a visible UI step, and the confirmation
 * intent must be handed to the foreground update screen instead of being launched by
 * the BroadcastReceiver (Android 10+ blocks that).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ApkInstallFlowTest {

    @Test
    fun pendingUserActionIsHandedToTheForegroundScreen() {
        val confirmIntent = Intent("com.example.CONFIRM_INSTALL")
        val outcome = ApkInstallCoordinator.resolveCallback(
            status = PackageInstaller.STATUS_PENDING_USER_ACTION,
            message = "",
            confirmIntent = confirmIntent
        )
        assertTrue(outcome is ApkInstallOutcome.ConfirmationRequired)
        assertEquals(
            confirmIntent,
            (outcome as ApkInstallOutcome.ConfirmationRequired).confirmIntent
        )
    }

    @Test
    fun missingConfirmationIntentFailsClearlyInsteadOfHanging() {
        val outcome = ApkInstallCoordinator.resolveCallback(
            status = PackageInstaller.STATUS_PENDING_USER_ACTION,
            message = "",
            confirmIntent = null
        )
        assertTrue(outcome is ApkInstallOutcome.Failed)
        assertTrue((outcome as ApkInstallOutcome.Failed).message.isNotBlank())
    }

    @Test
    fun successAbortAndFailureMapToDistinctOutcomes() {
        assertTrue(
            ApkInstallCoordinator.resolveCallback(
                PackageInstaller.STATUS_SUCCESS, "", null
            ) is ApkInstallOutcome.Installed
        )
        assertTrue(
            ApkInstallCoordinator.resolveCallback(
                PackageInstaller.STATUS_FAILURE_ABORTED, "user cancelled", null
            ) is ApkInstallOutcome.Cancelled
        )
        val failure = ApkInstallCoordinator.resolveCallback(
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE, "signature mismatch", null
        )
        assertTrue(failure is ApkInstallOutcome.Failed)
        assertEquals("signature mismatch", (failure as ApkInstallOutcome.Failed).message)
    }

    @Test
    fun installerCallbacksAreNotClaimedWhenNoUpdateScreenIsListening() {
        ApkInstallCoordinator.drainCallbacks()
        assertFalse(
            ApkInstallCoordinator.onInstallerCallback(
                sessionId = 12,
                status = PackageInstaller.STATUS_SUCCESS,
                message = "",
                confirmIntent = null
            )
        )
        ApkInstallCoordinator.drainCallbacks()
    }

    @Test
    fun installProgressIsReportedInFourSteps() {
        assertEquals(4, ApkInstallStage.TOTAL_STEPS)
        assertEquals(1, ApkInstallStage.VERIFYING.step)
        assertEquals(2, ApkInstallStage.STAGING.step)
        assertEquals(3, ApkInstallStage.AWAITING_CONFIRM.step)
        assertEquals(4, ApkInstallStage.INSTALLING.step)
    }

    @Test
    fun startupGateOnlyWaitsForSeedAndBanks() {
        // Housekeeping (link rebuild, revision rollover, APK cleanup) must never hold the
        // gate closed again — it runs after the app is already usable.
        assertEquals(3, StartupStatus.TOTAL_STEPS)
    }
}
