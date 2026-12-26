package com.example.data.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

/**
 * Raised when the user-chosen folder/file (e.g. a Google Drive folder picked in the
 * system picker) is no longer accessible — permission revoked, file/folder deleted,
 * provider unavailable ("Unknown authority"), or a fresh install where the persisted
 * grant is gone. The UI then asks the user to press the button again and re-pick.
 */
class FolderPermissionLostException : IOException("Drive folder permission lost")

/**
 * Writes/reads the single backup ZIP through the Storage Access Framework
 * (DocumentsContract). No Google OAuth verification/test-user setup is ever needed.
 *
 * Two ways to reach the file:
 *  1. **Single file (used for Google Drive):** a file URI granted by the system
 *     picker's CREATE_DOCUMENT / OPEN_DOCUMENT flow. The picker itself handles
 *     browsing Drive and creating/opening the file; this app only streams to the
 *     granted URI — the one operation Drive's provider supports reliably.
 *  2. **Tree folder (legacy, local folders only):** a folder URI from
 *     ACTION_OPEN_DOCUMENT_TREE, kept for users who already picked a local
 *     folder with an older version. Local providers handle child listing and
 *     [DocumentsContract.createDocument] fine.
 *
 * Drive tree URIs must NOT go through way 2: Google Drive's DocumentsProvider
 * (`com.google.android.apps.docs.storage`) fails child queries / document
 * creation from app code on many devices with
 * `IllegalArgumentException: Unknown authority com.google.android.apps.docs.storage`
 * (or a permission denial) — that was the "Drive બેકઅપ નિષ્ફળ: Unknown authority …"
 * report. Callers route Drive URIs to way 1 (see [isDriveUri]).
 *
 * All functions block; callers must invoke them from an IO dispatcher.
 */
class FolderBackupManager(context: Context) {

    private val appContext: Context = context.applicationContext

    /** Replaces any previous backup file in [folderUriString] with [zipFile]. (Local tree folders.) */
    fun writeBackup(folderUriString: String, zipFile: File) {
        val treeUri = Uri.parse(folderUriString)
        val rootId = treeRootId(treeUri)
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
        try {
            findDocumentUri(treeUri, rootId, FILE_NAME)?.let { existing ->
                runCatching { DocumentsContract.deleteDocument(appContext.contentResolver, existing) }
            }
            val docUri = DocumentsContract.createDocument(
                appContext.contentResolver,
                parentUri,
                MIME_TYPE,
                FILE_NAME
            ) ?: throw IOException("Drive ફોલ્ડરમાં બેકઅપ ફાઇલ બનાવી શકાઈ નહીં")
            appContext.contentResolver.openOutputStream(docUri)?.use { out ->
                FileInputStream(zipFile).use { input -> input.copyTo(out) }
            } ?: throw IOException("Drive બેકઅપ ફાઇલ ખોલી શકાઈ નહીં")
        } catch (error: Exception) {
            if (isAccessDenied(error)) throw FolderPermissionLostException()
            throw error
        }
    }

    /**
     * Writes [zipFile] over the single backup file already granted at
     * [fileUriString] (the Google Drive path). The stream is closed on every
     * path — Drive only uploads/commits the file when the stream closes.
     */
    fun writeBackupToFile(fileUriString: String, zipFile: File) {
        val docUri = Uri.parse(fileUriString)
        val out = try {
            appContext.contentResolver.openOutputStream(docUri)
        } catch (error: Exception) {
            if (isAccessDenied(error)) throw FolderPermissionLostException()
            throw error
        } ?: throw FolderPermissionLostException()
        out.use { output ->
            FileInputStream(zipFile).use { input -> input.copyTo(output) }
        }
    }

    /**
     * Opens the backup file in [folderUriString] for streaming download, or
     * null when no backup exists in that folder yet. Caller must close it.
     * (Local tree folders.)
     */
    fun openBackup(folderUriString: String): InputStream? {
        val treeUri = Uri.parse(folderUriString)
        val rootId = treeRootId(treeUri)
        val docUri = try {
            findDocumentUri(treeUri, rootId, FILE_NAME)
        } catch (error: Exception) {
            if (isAccessDenied(error)) throw FolderPermissionLostException()
            throw error
        } ?: return null
        return try {
            appContext.contentResolver.openInputStream(docUri)
        } catch (error: Exception) {
            if (isAccessDenied(error)) throw FolderPermissionLostException()
            throw error
        }
    }

    /**
     * Opens the single granted backup file at [fileUriString] (the Google
     * Drive path). Caller must close the stream. Throws
     * [FolderPermissionLostException] when the grant/file is gone.
     */
    fun openBackupFromFile(fileUriString: String): InputStream {
        val docUri = Uri.parse(fileUriString)
        return try {
            appContext.contentResolver.openInputStream(docUri)
        } catch (error: Exception) {
            if (isAccessDenied(error)) throw FolderPermissionLostException()
            throw error
        } ?: throw FolderPermissionLostException()
    }

    private fun treeRootId(treeUri: Uri): String = try {
        DocumentsContract.getTreeDocumentId(treeUri)
    } catch (error: Exception) {
        throw FolderPermissionLostException()
    }

    private fun findDocumentUri(treeUri: Uri, rootId: String, targetName: String): Uri? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
        )
        appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                if (cursor.getString(nameColumn) == targetName) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(idColumn))
                }
            }
        }
        return null
    }

    /**
     * True for framework/provider failures that mean "this URI can no longer be
     * used" (revoked grant, deleted file, provider not found — Android reports
     * that as `IllegalArgumentException: Unknown authority …` — or unsupported
     * operation), as opposed to a genuine IO failure mid-transfer.
     */
    private fun isAccessDenied(error: Throwable): Boolean =
        error is SecurityException ||
            error is FileNotFoundException ||
            error is IllegalArgumentException ||
            error is UnsupportedOperationException

    companion object {
        const val FILE_NAME = "MyUPSC_Backup.zip"
        const val MIME_TYPE = "application/zip"

        /**
         * Authorities of Google Drive's DocumentsProvider across Drive app
         * versions (current + legacy). Tree operations on these are unreliable
         * from app code, so Drive URIs always use the single-file picker flow.
         */
        private val DRIVE_AUTHORITIES = setOf(
            "com.google.android.apps.docs.storage",
            "com.google.android.apps.docs.storage.legacy",
            "com.google.android.apps.docs.files"
        )

        /**
         * Authority segment of a content URI string, parsed by hand (no
         * android.net.Uri) so the routing decision is unit-testable on the JVM.
         */
        fun authorityOf(uriString: String): String {
            val schemeEnd = uriString.indexOf("://")
            if (schemeEnd < 0) return ""
            val rest = uriString.substring(schemeEnd + 3)
            val end = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
            return if (end < 0) rest else rest.substring(0, end)
        }

        fun isDriveAuthority(authority: String): Boolean = authority in DRIVE_AUTHORITIES

        /** True when [uriString] points at Google Drive's storage provider. */
        fun isDriveUri(uriString: String): Boolean = isDriveAuthority(authorityOf(uriString))
    }
}
