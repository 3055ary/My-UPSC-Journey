package com.example

import com.example.data.backup.FolderBackupManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Google Drive's SAF provider cannot be used as a tree from app code
 * ("Unknown authority com.google.android.apps.docs.storage"), so Home routes
 * Drive URIs through the single-file picker flow and only local folders
 * through the tree flow. These tests pin the pure authority routing the
 * Drive backup button depends on — no device needed.
 */
class FolderBackupManagerTest {

    @Test
    fun authorityOfExtractsProviderFromContentUris() {
        assertEquals(
            "com.google.android.apps.docs.storage",
            FolderBackupManager.authorityOf(
                "content://com.google.android.apps.docs.storage/tree/root%3A/document/root%3A"
            )
        )
        assertEquals(
            "com.android.externalstorage.documents",
            FolderBackupManager.authorityOf(
                "content://com.android.externalstorage.documents/tree/primary%3ADownload/document/primary%3ADownload"
            )
        )
        assertEquals(
            "com.google.android.apps.docs.storage.legacy",
            FolderBackupManager.authorityOf("content://com.google.android.apps.docs.storage.legacy/document/acc%3D1")
        )
    }

    @Test
    fun authorityOfHandlesMalformedInput() {
        assertEquals("", FolderBackupManager.authorityOf(""))
        assertEquals("", FolderBackupManager.authorityOf("not-a-uri"))
        assertEquals(
            "com.google.android.apps.docs.storage",
            FolderBackupManager.authorityOf("content://com.google.android.apps.docs.storage")
        )
    }

    @Test
    fun driveAuthoritiesAreDetected() {
        assertTrue(FolderBackupManager.isDriveAuthority("com.google.android.apps.docs.storage"))
        assertTrue(FolderBackupManager.isDriveAuthority("com.google.android.apps.docs.storage.legacy"))
        assertTrue(FolderBackupManager.isDriveAuthority("com.google.android.apps.docs.files"))
        assertFalse(FolderBackupManager.isDriveAuthority("com.android.externalstorage.documents"))
        assertFalse(FolderBackupManager.isDriveAuthority("com.android.providers.downloads.documents"))
        assertFalse(FolderBackupManager.isDriveAuthority(""))
    }

    @Test
    fun driveTreeUrisRouteToFileFlowAndLocalOnesDoNot() {
        assertTrue(
            FolderBackupManager.isDriveUri(
                "content://com.google.android.apps.docs.storage/tree/root%3A/document/root%3A"
            )
        )
        assertTrue(
            FolderBackupManager.isDriveUri(
                "content://com.google.android.apps.docs.storage/document/acc%3D1%3Bdoc%3D42"
            )
        )
        assertFalse(
            FolderBackupManager.isDriveUri(
                "content://com.android.externalstorage.documents/tree/primary%3ADownload%2FMyUPSC/document/primary%3ADownload%2FMyUPSC"
            )
        )
    }
}
