package com.example.data.backup

import java.io.IOException
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Raised when Google Drive access needs fresh user consent (the previously
 * granted Drive scope was revoked or never completed). The UI asks the user to
 * press the button again, which re-runs Google Sign-In with the Drive scope.
 */
class DrivePermissionRequiredException : IOException("Drive permission required")

/** One file entry returned by the Drive files list API. */
data class DriveFileRef(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val modifiedAtMillis: Long
)

/**
 * Pure helpers for the manual Google Drive backup (Home buttons). Kept free of
 * Android APIs so the selection/timestamp logic is unit-testable.
 */
object DriveBackupPolicy {

    const val FILE_NAME = "MyUPSC_Backup.zip"

    const val MIME_TYPE = "application/zip"

    /** Drive scope that lets the app manage only the files it creates itself. */
    const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"

    /** Scope string expected by GoogleAuthUtil.getToken. */
    const val AUTH_SCOPE = "oauth2:https://www.googleapis.com/auth/drive.file"

    fun latestBackupFile(files: List<DriveFileRef>): DriveFileRef? =
        files.filter { it.name == FILE_NAME }
            .maxWithOrNull(compareBy<DriveFileRef>({ it.modifiedAtMillis }, { it.id }))

    /** Parses a Drive RFC 3339 timestamp (with/without millis, Z or offset). */
    fun parseRfc3339(raw: String?): Long {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return 0L
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (pattern in patterns) {
            try {
                val format = SimpleDateFormat(pattern, Locale.US)
                format.timeZone = TimeZone.getTimeZone("UTC")
                format.isLenient = false
                return format.parse(text)?.time ?: continue
            } catch (_: ParseException) {
                // Try the next pattern.
            } catch (_: IllegalArgumentException) {
                // Try the next pattern.
            }
        }
        return 0L
    }
}
