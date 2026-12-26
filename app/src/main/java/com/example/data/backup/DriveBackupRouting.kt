package com.example.data.backup

/**
 * Decides which system picker (if any) the Home "Drive બેકઅપ / Drive રિસ્ટોર" buttons must open.
 *
 * The reported bug: every backup press asked for a location again and created a **new**
 * `MyUPSC_Backup.zip` (`MyUPSC_Backup (1).zip`, `(2)`, …). Two rules prevent that:
 *  - once a file has been granted, every later press writes **that** file (no picker at all);
 *  - when the grant is gone but a backup already exists, the picker is the *open* picker, so the
 *    user re-authorises the **existing** file — the create picker is only ever used the very first
 *    time (or when the user explicitly asks for another location).
 *
 * Pure logic (no Android types) so it stays unit-testable.
 */
object DriveBackupRouting {

    enum class Action { BACKUP, RESTORE }

    enum class Step {
        /** Write/read the already-granted file — no UI at all. */
        USE_SAVED_FILE,

        /** Show the "open file" picker so an existing backup is re-authorised (never a copy). */
        PICK_EXISTING_FILE,

        /** Show the "create file" picker — first backup only, or an explicit location change. */
        CREATE_NEW_FILE
    }

    /**
     * @param savedFileUri the persisted backup file URI ("" = none yet)
     * @param backupExists true when this install already made a Drive backup (so a file exists
     *   in Drive and must be overwritten instead of duplicated)
     * @param forceNewFile the user explicitly pressed "બીજી ફાઇલ / સ્થાન પસંદ કરો"
     */
    fun step(
        action: Action,
        savedFileUri: String,
        backupExists: Boolean,
        forceNewFile: Boolean = false
    ): Step {
        if (forceNewFile) return Step.CREATE_NEW_FILE
        if (savedFileUri.isNotBlank()) return Step.USE_SAVED_FILE
        return when (action) {
            // A restore always needs an existing file.
            Action.RESTORE -> Step.PICK_EXISTING_FILE
            // A backup overwrites the file made earlier; only the first one needs creating.
            Action.BACKUP -> if (backupExists) Step.PICK_EXISTING_FILE else Step.CREATE_NEW_FILE
        }
    }

    /** True when a backup should already exist in Drive for this install. */
    fun backupExists(savedFileUri: String, lastBackupAtMillis: Long): Boolean =
        savedFileUri.isNotBlank() || lastBackupAtMillis > 0L
}
