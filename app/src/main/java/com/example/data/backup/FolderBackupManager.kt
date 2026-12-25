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
 * Raised when the user-chosen folder (e.g. a Google Drive folder picked in the
 * system picker) is no longer accessible — permission revoked, folder deleted,
 * or a fresh install where the persisted grant is gone. The UI then asks the
 * user to press the button again and re-pick the folder.
 */
class FolderPermissionLostException : IOException("Drive folder permission lost")

/**
 * Writes/reads the single backup ZIP inside a user-chosen folder through the
 * Storage Access Framework (DocumentsContract). The folder is typically the
 * user's Google Drive folder picked once per install in the system picker, so
 * no Google OAuth verification/test-user setup is ever needed. The backup
 * file ([FILE_NAME]) always replaces the previous one in that folder.
 *
 * All functions block; callers must invoke them from an IO dispatcher.
 */
class FolderBackupManager(context: Context) {

    private val appContext: Context = context.applicationContext

    /** Replaces any previous backup file in [folderUriString] with [zipFile]. */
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
        } catch (error: SecurityException) {
            throw FolderPermissionLostException()
        } catch (error: FileNotFoundException) {
            throw FolderPermissionLostException()
        }
    }

    /**
     * Opens the backup file in [folderUriString] for streaming download, or
     * null when no backup exists in that folder yet. Caller must close it.
     */
    fun openBackup(folderUriString: String): InputStream? {
        val treeUri = Uri.parse(folderUriString)
        val rootId = treeRootId(treeUri)
        val docUri = try {
            findDocumentUri(treeUri, rootId, FILE_NAME)
        } catch (error: SecurityException) {
            throw FolderPermissionLostException()
        } catch (error: FileNotFoundException) {
            throw FolderPermissionLostException()
        } ?: return null
        return try {
            appContext.contentResolver.openInputStream(docUri)
        } catch (error: SecurityException) {
            throw FolderPermissionLostException()
        } catch (error: FileNotFoundException) {
            throw FolderPermissionLostException()
        }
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

    companion object {
        const val FILE_NAME = "MyUPSC_Backup.zip"
        const val MIME_TYPE = "application/zip"
    }
}
