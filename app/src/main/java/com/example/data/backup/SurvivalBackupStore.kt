package com.example.data.backup

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream

/**
 * Pure decision logic for the uninstall-proof "survival backup" ZIP that lives in
 * shared Downloads storage (`Download/MyUPSC-Journey/MyUPSC_Backup.zip`), so it
 * survives app uninstall/reinstall on the same device. Kept free of Android APIs
 * so the policy is unit-testable.
 */
object SurvivalBackupPolicy {

    /** Even without data changes, refresh the survival copy at least once a day. */
    const val REFRESH_INTERVAL_MS: Long = 24L * 60L * 60L * 1000L

    /**
     * A write is never allowed more often than this, no matter how often the data changes.
     *
     * The backup is a disaster-recovery copy (it survives uninstall), not a live mirror: a
     * few minutes of staleness is harmless, while writing it after every edit meant a full
     * export + ZIP + MediaStore copy of the entire database several times per session —
     * which is what made the app feel slow right after launch and while typing.
     */
    const val MIN_WRITE_INTERVAL_MS: Long = 10L * 60L * 1000L

    /** True while the last successful write is too recent to justify another one. */
    fun tooSoon(lastWriteAtMillis: Long, nowMillis: Long): Boolean =
        lastWriteAtMillis > 0L && nowMillis - lastWriteAtMillis < MIN_WRITE_INTERVAL_MS

    fun shouldWrite(
        fingerprintChanged: Boolean,
        lastWriteAtMillis: Long,
        nowMillis: Long,
        optOut: Boolean,
        force: Boolean
    ): Boolean {
        if (force) return true
        if (optOut) return false
        if (fingerprintChanged) return true
        return nowMillis - lastWriteAtMillis >= REFRESH_INTERVAL_MS
    }

    fun shouldRestore(
        hasUserData: Boolean,
        optOut: Boolean,
        backupPresent: Boolean
    ): Boolean = !hasUserData && !optOut && backupPresent
}

/** Metadata of the survival backup file currently waiting in Downloads. */
data class SurvivalBackupFileInfo(
    val sizeBytes: Long,
    val modifiedAtMillis: Long
)

/**
 * Reads/writes the survival clone ZIP through MediaStore so the file lives in
 * shared Downloads storage and survives uninstall (API 29+; on older versions the
 * app-scoped external folder would be wiped with the app, so writes are skipped
 * and Android Auto Backup / manual Clone ZIP remain the fallback).
 */
object SurvivalBackupStore {

    const val FILE_NAME = "MyUPSC_Backup.zip"

    /** MediaStore RELATIVE_PATH (no trailing slash on insert; read back with one). */
    const val RELATIVE_PATH_DIR = "Download/MyUPSC-Journey"

    val isSupported: Boolean get() = Build.VERSION.SDK_INT >= 29

    private fun queryBackups(context: Context): List<Pair<Uri, SurvivalBackupFileInfo>> {
        if (!isSupported) return emptyList()
        val resolver = context.contentResolver
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.RELATIVE_PATH
        )
        val results = mutableListOf<Pair<Uri, SurvivalBackupFileInfo>>()
        runCatching {
            resolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
                arrayOf(FILE_NAME),
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val pathCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
                while (cursor.moveToNext()) {
                    val relativePath = cursor.getString(pathCol).orEmpty()
                    if (!relativePath.startsWith(RELATIVE_PATH_DIR)) continue
                    val uri = Uri.withAppendedPath(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        cursor.getLong(idCol).toString()
                    )
                    val info = SurvivalBackupFileInfo(
                        sizeBytes = cursor.getLong(sizeCol),
                        modifiedAtMillis = cursor.getLong(modifiedCol) * 1000L
                    )
                    results += uri to info
                }
            }
        }
        return results
    }

    fun latestInfo(context: Context): SurvivalBackupFileInfo? =
        queryBackups(context).firstOrNull()?.second

    fun openLatest(context: Context): InputStream? {
        val uri = queryBackups(context).firstOrNull()?.first ?: return null
        return runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
    }

    /**
     * Replaces any previous survival ZIP with [source]'s contents.
     * Returns the number of bytes written. Throws [IOException] on failure.
     */
    fun write(context: Context, source: File): Long {
        if (!isSupported) throw IOException("Survival backup requires Android 10+ (API 29+)")
        val resolver = context.contentResolver
        queryBackups(context).forEach { (uri, _) ->
            runCatching { resolver.delete(uri, null, null) }
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, FILE_NAME)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
            put(MediaStore.MediaColumns.RELATIVE_PATH, RELATIVE_PATH_DIR)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Downloads માં બેકઅપ ફાઇલ બનાવી શકાઈ નહીં")
        var written = 0L
        try {
            val out = resolver.openOutputStream(uri)
                ?: throw IOException("Downloads ફાઇલ ખોલી શકાઈ નહીં")
            out.use { destination ->
                FileInputStream(source).use { input ->
                    written = input.copyTo(destination)
                }
                destination.flush()
            }
            val done = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, done, null, null)
        } catch (error: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw error
        }
        return written
    }

    /** Deletes the survival ZIP (used by factory reset so a reset is not undone). */
    fun delete(context: Context): Boolean {
        if (!isSupported) return false
        var deletedAny = false
        queryBackups(context).forEach { (uri, _) ->
            deletedAny = runCatching {
                context.contentResolver.delete(uri, null, null) > 0
            }.getOrDefault(false) || deletedAny
        }
        return deletedAny
    }
}
