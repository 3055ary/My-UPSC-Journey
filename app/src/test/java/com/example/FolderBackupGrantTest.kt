package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.FolderBackupManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Drive backup file grant bookkeeping must be safe for every URI we may have stored —
 * a foreign/blank URI is simply "no grant" (the UI then re-authorises the same file) instead of a
 * crash that would send the user to the picker with an error.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FolderBackupGrantTest {

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val manager = FolderBackupManager(context)

    @Test
    fun blankUriHasNoGrant() {
        assertFalse(manager.hasPersistedGrant(""))
        assertFalse(manager.takePersistedGrant(""))
    }

    @Test
    fun ungrantedDriveUriHasNoPersistedGrant() {
        val driveFile =
            "content://com.google.android.apps.docs.storage/document/acc%3D1%3Bdoc%3Dbackup"
        assertFalse(manager.hasPersistedGrant(driveFile))
    }

    @Test
    fun savingTheLocationIsIndependentOfTheGrant() {
        // A stored URI is what lets the buttons skip the picker; the grant check only decides
        // between "write it now" and "re-authorise this same file once".
        val driveFile =
            "content://com.google.android.apps.docs.storage/document/acc%3D1%3Bdoc%3Dbackup"
        assertFalse(FolderBackupManager.isDriveUri("content://com.android.externalstorage.documents/tree/primary"))
        assertTrue(FolderBackupManager.isDriveUri(driveFile))
    }
}
