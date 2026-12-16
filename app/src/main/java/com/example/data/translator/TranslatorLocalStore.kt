package com.example.data.translator

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

object TranslatorLocalStore {
    private const val FILE_NAME = "document_translations_v1.json"
    private const val MAX_STORED = 40

    private val codec = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun storeFile(context: Context): File = File(context.filesDir, FILE_NAME)

    suspend fun loadAll(context: Context): List<DocumentTranslationRecord> = withContext(Dispatchers.IO) {
        runCatching {
            val file = storeFile(context)
            if (!file.exists()) return@withContext emptyList()
            val text = file.readText()
            if (text.isBlank()) return@withContext emptyList()
            codec.decodeFromString<List<DocumentTranslationRecord>>(text)
                .sortedByDescending { it.createdAtMillis }
        }.getOrDefault(emptyList())
    }

    suspend fun upsert(context: Context, record: DocumentTranslationRecord) = withContext(Dispatchers.IO) {
        val current = loadAll(context).filterNot { it.id == record.id }
        val updated = (listOf(record) + current).take(MAX_STORED)
        saveInternal(context, updated)
    }

    suspend fun delete(context: Context, id: String) = withContext(Dispatchers.IO) {
        val updated = loadAll(context).filterNot { it.id == id }
        saveInternal(context, updated)
    }

    private fun saveInternal(context: Context, list: List<DocumentTranslationRecord>) {
        runCatching {
            storeFile(context).writeText(codec.encodeToString(list))
        }
    }
}
