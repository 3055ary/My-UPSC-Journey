package com.example.data.backup

import android.content.Context
import android.util.Log
import com.google.android.gms.auth.GoogleAuthException
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Minimal Google Drive REST client for the manual Home-button backup.
 *
 * The app owns exactly one file, [DriveBackupPolicy.FILE_NAME], created with
 * the `drive.file` scope (visible in the user's Drive). Backup = upload the
 * full clone ZIP (create once, then replace the same file). Restore =
 * download that file and hand its stream to the clone-ZIP restorer.
 *
 * All functions block; callers must invoke them from an IO dispatcher.
 * Access tokens come from [GoogleAuthUtil] for the already signed-in Google
 * account (sign-in with the Drive scope happens on the Home screen).
 */
class DriveBackupManager(context: Context) {

    private val appContext: Context = context.applicationContext

    private class TokenExpiredException : IOException("Drive token expired")

    private companion object {
        const val TAG = "DriveBackup"
        const val FILES_BASE = "https://www.googleapis.com/drive/v3/files"
        const val UPLOAD_BASE = "https://www.googleapis.com/upload/drive/v3/files"
    }

    /** Uploads [zipFile] to Drive, replacing the previous backup file if present. */
    fun uploadBackup(accountEmail: String, zipFile: File) {
        withValidToken(accountEmail) { token ->
            val existing = findLatestWithToken(token)
            if (existing == null) {
                createWithToken(token, zipFile)
            } else {
                updateWithToken(token, existing.id, zipFile)
            }
        }
    }

    /**
     * Opens the newest backup file in Drive for streaming download, or null
     * when no backup exists yet. The caller owns and must close the stream
     * (closing it also disconnects the underlying HTTP connection).
     */
    fun openLatestBackup(accountEmail: String): Pair<DriveFileRef, InputStream>? =
        withValidToken(accountEmail) { token ->
            val latest = findLatestWithToken(token) ?: return@withValidToken null
            val conn = openConnection(
                url = "$FILES_BASE/${encodePath(latest.id)}?alt=media",
                method = "GET",
                token = token
            )
            checkResponse(conn)
            latest to conn.inputStream
        }

    // ------------------------------------------------------------------ token

    private fun fetchToken(accountEmail: String): String {
        return try {
            GoogleAuthUtil.getToken(appContext, accountEmail, DriveBackupPolicy.AUTH_SCOPE)
        } catch (error: UserRecoverableAuthException) {
            Log.w(TAG, "Drive scope needs fresh consent: ${error.message}", error)
            throw DrivePermissionRequiredException()
        } catch (error: GoogleAuthException) {
            throw IOException(error.localizedMessage ?: "Google token failed", error)
        }
    }

    private fun <T> withValidToken(accountEmail: String, block: (String) -> T): T {
        val token = fetchToken(accountEmail)
        return try {
            block(token)
        } catch (expired: TokenExpiredException) {
            runCatching { GoogleAuthUtil.invalidateToken(appContext, token) }
            block(fetchToken(accountEmail))
        }
    }

    // ------------------------------------------------------------------- list

    private fun findLatestWithToken(token: String): DriveFileRef? {
        val query = URLEncoder.encode(
            "name = '${DriveBackupPolicy.FILE_NAME}' and trashed = false",
            "UTF-8"
        )
        val fields = URLEncoder.encode("files(id,name,size,modifiedTime)", "UTF-8")
        val conn = openConnection(
            url = "$FILES_BASE?q=$query&fields=$fields&orderBy=modifiedTime%20desc&pageSize=5",
            method = "GET",
            token = token
        )
        checkResponse(conn)
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        val files = JSONObject(body).optJSONArray("files") ?: return null
        val refs = mutableListOf<DriveFileRef>()
        for (index in 0 until files.length()) {
            val item = files.optJSONObject(index) ?: continue
            val sizeBytes = item.optString("size").toLongOrNull() ?: item.optLong("size", 0L)
            refs += DriveFileRef(
                id = item.optString("id"),
                name = item.optString("name"),
                sizeBytes = sizeBytes,
                modifiedAtMillis = DriveBackupPolicy.parseRfc3339(item.optString("modifiedTime"))
            )
        }
        return DriveBackupPolicy.latestBackupFile(refs)
    }

    // ----------------------------------------------------------------- upload

    private fun createWithToken(token: String, zipFile: File) {
        val boundary = "myupsc_drive_backup_boundary"
        val metadata = JSONObject()
            .put("name", DriveBackupPolicy.FILE_NAME)
            .put("mimeType", DriveBackupPolicy.MIME_TYPE)
        val jsonBytes = metadata.toString().toByteArray(Charsets.UTF_8)
        val partPrefix = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"
            .toByteArray(Charsets.UTF_8)
        val partSeparator = "\r\n--$boundary\r\nContent-Type: ${DriveBackupPolicy.MIME_TYPE}\r\n\r\n"
            .toByteArray(Charsets.UTF_8)
        val partSuffix = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val totalBytes = partPrefix.size.toLong() + jsonBytes.size.toLong() +
            partSeparator.size.toLong() + zipFile.length() + partSuffix.size.toLong()

        val conn = openConnection(
            url = "$UPLOAD_BASE?uploadType=multipart",
            method = "POST",
            token = token,
            contentType = "multipart/related; boundary=$boundary"
        )
        conn.doOutput = true
        conn.setFixedLengthStreamingMode(totalBytes)
        conn.outputStream.use { out ->
            out.write(partPrefix)
            out.write(jsonBytes)
            out.write(partSeparator)
            FileInputStream(zipFile).use { input -> input.copyTo(out) }
            out.write(partSuffix)
            out.flush()
        }
        checkResponse(conn)
        conn.disconnect()
    }

    private fun updateWithToken(token: String, fileId: String, zipFile: File) {
        val conn = openConnection(
            url = "$UPLOAD_BASE/${encodePath(fileId)}?uploadType=media",
            method = "PATCH",
            token = token,
            contentType = DriveBackupPolicy.MIME_TYPE
        )
        conn.doOutput = true
        conn.setFixedLengthStreamingMode(zipFile.length())
        FileInputStream(zipFile).use { input ->
            conn.outputStream.use { out -> input.copyTo(out) }
        }
        checkResponse(conn)
        conn.disconnect()
    }

    // ------------------------------------------------------------------- http

    private fun openConnection(
        url: String,
        method: String,
        token: String,
        contentType: String? = null
    ): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.setRequestProperty("Authorization", "Bearer $token")
        if (contentType != null) {
            conn.setRequestProperty("Content-Type", contentType)
        }
        conn.connectTimeout = 30_000
        conn.readTimeout = 300_000
        conn.useCaches = false
        return conn
    }

    private fun checkResponse(conn: HttpURLConnection) {
        val code = conn.responseCode
        if (code == 401) {
            runCatching { conn.disconnect() }
            throw TokenExpiredException()
        }
        if (code !in 200..299) {
            val body = runCatching {
                conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
            }.getOrDefault("")
            runCatching { conn.disconnect() }
            throw IOException("Drive API $code ${body.take(200)}".trim())
        }
    }

    private fun encodePath(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
