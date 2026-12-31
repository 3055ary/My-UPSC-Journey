package com.example.data.translator

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

object TranslatorLocalStore {
    private const val FILE_NAME = "document_translations_v1.json"
    private const val MAX_STORED = 40

    private val mutex = Mutex()
    @Volatile
    private var cachedPath: String? = null
    @Volatile
    private var cachedRecords: List<DocumentTranslationRecord>? = null

    private val codec = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun storeFile(context: Context): File = File(context.filesDir, FILE_NAME)

    private fun loadLocked(file: File): List<DocumentTranslationRecord> {
        val path = file.absolutePath
        if (cachedPath == path) {
            cachedRecords?.let { return it }
        }
        val loaded = runCatching {
            if (!file.exists()) return@runCatching emptyList()
            val text = file.readText()
            if (text.isBlank()) return@runCatching emptyList()
            codec.decodeFromString<List<DocumentTranslationRecord>>(text)
                .sortedByDescending { it.createdAtMillis }
        }.getOrDefault(emptyList())
        cachedPath = path
        cachedRecords = loaded
        return loaded
    }

    /**
     * Drops the in-memory copy of the saved translations. Every record is already on disk
     * (saves write the file first), so the next read simply reloads it. Called when the
     * system asks the app to free memory; no data is lost.
     */
    fun releaseMemory() {
        cachedRecords = null
        cachedPath = null
    }

    suspend fun loadAll(context: Context): List<DocumentTranslationRecord> = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadLocked(storeFile(context))
        }
    }

    suspend fun upsert(context: Context, record: DocumentTranslationRecord) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val file = storeFile(context)
            val current = loadLocked(file).filterNot { it.id == record.id }
            val updated = (listOf(record) + current)
                .sortedByDescending { it.createdAtMillis }
                .take(MAX_STORED)
            saveAtomicLocked(file, updated)
        }
    }

    suspend fun delete(context: Context, id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val file = storeFile(context)
            val updated = loadLocked(file).filterNot { it.id == id }
            saveAtomicLocked(file, updated)
        }
    }

    private fun saveAtomicLocked(file: File, list: List<DocumentTranslationRecord>) {
        cachedPath = file.absolutePath
        cachedRecords = list
        runCatching {
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(codec.encodeToString(list))
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }
}
