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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure decision logic for the uninstall-proof "survival backup" ZIP that lives in
 * shared Downloads storage (`Download/MyUPSC-Journey/MyUPSC_Backup_<ts>.zip`), so
 * it survives app uninstall/reinstall on the same device. Kept free of Android
 * APIs so the policy is unit-testable.
 */
object SurvivalBackupPolicy {

    /** Even without data changes, refresh the survival copy at least once a day. */
    const val REFRESH_INTERVAL_MS: Long = 24L * 60L * 60L * 1000L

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

/** Metadata of a survival backup file currently waiting in Downloads. */
data class SurvivalBackupFileInfo(
    val sizeBytes: Long,
    val modifiedAtMillis: Long
)

/**
 * Reads/writes survival clone ZIPs through MediaStore so the files live in shared
 * Downloads storage and survive uninstall (API 29+; on older versions the
 * app-scoped external folder would be wiped with the app, so writes are skipped
 * and Android Auto Backup / manual Clone ZIP remain the fallback).
 *
 * Writes are crash-safe: each backup is written to a NEW pending file and only
 * published (IS_PENDING cleared) once complete; older copies are pruned only
 * after the new one is safely published (newest two kept). A kill mid-write
 * therefore leaves the previous backup intact. Pre-existing plain
 * "MyUPSC_Backup.zip" files from older versions are still recognized.
 */
object SurvivalBackupStore {

    /** Legacy fixed display name (v1.0.165–v1.0.167); still matched by queries. */
    const val FILE_NAME = "MyUPSC_Backup.zip"

    const val DISPLAY_NAME_PREFIX = "MyUPSC_Backup"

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
                "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
                arrayOf("$DISPLAY_NAME_PREFIX%.zip"),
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

    /** All survival ZIPs in Downloads, newest first (restore tries them in order). */
    fun listBackupsNewestFirst(context: Context): List<Uri> =
        queryBackups(context).map { it.first }

    /**
     * Publishes [source]'s contents as a new timestamped survival ZIP, then prunes
     * all but the newest two copies. Returns bytes written. Throws [IOException]
     * on failure (previous backups remain untouched in that case).
     */
    fun write(context: Context, source: File): Long {
        if (!isSupported) throw IOException("Survival backup requires Android 10+ (API 29+)")
        val resolver = context.contentResolver
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "${DISPLAY_NAME_PREFIX}_$stamp.zip")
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
        // New copy is safely published — now prune everything except it and the
        // previous newest copy (kept as a fallback if the new file is damaged).
        val others = queryBackups(context).map { it.first }.filter { it != uri }
        others.forEachIndexed { index, oldUri ->
            if (index > 0) runCatching { resolver.delete(oldUri, null, null) }
        }
        return written
    }

    /** Deletes every survival ZIP (used by factory reset so a reset is not undone). */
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
