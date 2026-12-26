package com.example

import com.example.data.backup.DriveBackupRouting
import com.example.data.backup.DriveBackupRouting.Action
import com.example.data.backup.DriveBackupRouting.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Drive buttons must ask for a location/name **once** and then keep writing the same
 * MyUPSC_Backup.zip — the reported bug was a picker on every press and a new "(1)", "(2)" file
 * each time.
 */
class DriveBackupRoutingTest {

    private val savedUri = "content://com.google.android.apps.docs.storage/document/acc%3D1%3Bdoc%3Dxyz"

    @Test
    fun savedFileIsUsedWithoutAnyPicker() {
        assertEquals(
            Step.USE_SAVED_FILE,
            DriveBackupRouting.step(Action.BACKUP, savedUri, backupExists = true)
        )
        assertEquals(
            Step.USE_SAVED_FILE,
            DriveBackupRouting.step(Action.RESTORE, savedUri, backupExists = true)
        )
        // Even when no backup was recorded yet, an already-granted file wins.
        assertEquals(
            Step.USE_SAVED_FILE,
            DriveBackupRouting.step(Action.BACKUP, savedUri, backupExists = false)
        )
    }

    @Test
    fun firstEverBackupCreatesTheFile() {
        assertEquals(
            Step.CREATE_NEW_FILE,
            DriveBackupRouting.step(Action.BACKUP, savedFileUri = "", backupExists = false)
        )
    }

    @Test
    fun laterBackupReusesTheExistingFileInsteadOfCopying() {
        // Grant lost (reinstall/Drive re-login) but a backup exists: re-authorise it, never
        // create MyUPSC_Backup (1).zip.
        assertEquals(
            Step.PICK_EXISTING_FILE,
            DriveBackupRouting.step(Action.BACKUP, savedFileUri = "", backupExists = true)
        )
        assertEquals(
            Step.PICK_EXISTING_FILE,
            DriveBackupRouting.step(Action.RESTORE, savedFileUri = "", backupExists = true)
        )
    }

    @Test
    fun restoreNeverCreatesAFile() {
        assertEquals(
            Step.PICK_EXISTING_FILE,
            DriveBackupRouting.step(Action.RESTORE, savedFileUri = "", backupExists = false)
        )
    }

    @Test
    fun explicitLocationChangeOpensTheCreatePicker() {
        assertEquals(
            Step.CREATE_NEW_FILE,
            DriveBackupRouting.step(Action.BACKUP, savedUri, backupExists = true, forceNewFile = true)
        )
    }

    @Test
    fun backupExistsCoversBothSignals() {
        assertFalse(DriveBackupRouting.backupExists(savedFileUri = "", lastBackupAtMillis = 0L))
        assertTrue(DriveBackupRouting.backupExists(savedFileUri = savedUri, lastBackupAtMillis = 0L))
        assertTrue(DriveBackupRouting.backupExists(savedFileUri = "", lastBackupAtMillis = 1_700_000_000_000L))
    }
}
