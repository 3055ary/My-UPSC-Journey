package com.example.data.pyqimport

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * On-disk cache of finished AI page results for one PDF.
 *
 * Why it exists: a 40-page AI verbatim scan takes many minutes. When the user presses
 * "રદ કરો" (or Android stops the app) the pages already read are kept in Preview & Save, but
 * re-adding the same PDF used to start again from page 1 — every already-read page was paid for
 * a second time. This cache stores the **raw AI answer of each finished page** (text mode and
 * vision mode separately), so adding the same PDF again resumes at the first page that has no
 * stored answer and the questions of the finished pages are rebuilt exactly as before (the same
 * parser runs on the same JSON — nothing about the extraction changes, only the network call is
 * skipped).
 *
 * A page counts as "done" only once its result was actually accepted (a page the model flagged as
 * a broken text layer is not done until its Vision OCR answer is stored).
 *
 * The cache can never break a scan: every read/write failure is swallowed and simply behaves like
 * a cache miss.
 */
class VerbatimPageCache(
    private val dir: File,
    private val now: () -> Long = System::currentTimeMillis
) {

    /** How far a previous scan of this exact PDF got. */
    data class PdfScanProgress(
        val donePages: Int,
        val totalPages: Int
    ) {
        val hasProgress: Boolean get() = donePages > 0 && donePages < totalPages
        val nextPage: Int get() = (donePages + 1).coerceAtLeast(1)
    }

    fun open(
        sourceName: String,
        sizeBytes: Long,
        pageCount: Int,
        firstPage: Int = 1,
        lastPage: Int = Int.MAX_VALUE
    ): Session {
        val key = key(sourceName, sizeBytes, pageCount)
        val loaded = read(key, sourceName, sizeBytes, pageCount)
        return Session(key, loaded, firstPage, lastPage)
    }

    /** Read-only view of how many pages of this PDF are already finished. */
    fun progress(
        sourceName: String,
        sizeBytes: Long,
        pageCount: Int,
        firstPage: Int = 1,
        lastPage: Int = Int.MAX_VALUE
    ): PdfScanProgress {
        val effectiveLast = minOf(lastPage, pageCount)
        val total = (effectiveLast - firstPage + 1).coerceAtLeast(1)
        val file = read(key(sourceName, sizeBytes, pageCount), sourceName, sizeBytes, pageCount)
        val doneInRange = file.done.count { it in firstPage..effectiveLast }
        return PdfScanProgress(donePages = doneInRange, totalPages = total.coerceAtLeast(1))
    }

    /** Forgets a PDF's progress so the next scan starts from its first page again. */
    fun clear(sourceName: String, sizeBytes: Long, pageCount: Int) {
        runCatching { File(dir, "${key(sourceName, sizeBytes, pageCount)}.json").delete() }
    }

    fun clearAll() {
        runCatching { dir.listFiles()?.forEach { it.delete() } }
    }

    inner class Session internal constructor(
        private val key: String,
        initial: VerbatimPageCacheFile,
        private val firstPage: Int,
        private val lastPage: Int
    ) {
        private var file: VerbatimPageCacheFile = initial
        private var dirty = false

        @Synchronized
        fun textJson(page: Int): String? = file.pages[textSlot(page)]

        @Synchronized
        fun visionJson(page: Int): String? = file.pages[visionSlot(page)]

        @Synchronized
        fun putText(page: Int, rawJson: String) = put(textSlot(page), rawJson)

        @Synchronized
        fun putVision(page: Int, rawJson: String) = put(visionSlot(page), rawJson)

        @Synchronized
        fun isDone(page: Int): Boolean = page in file.done

        @Synchronized
        fun markDone(page: Int) {
            if (page in file.done) return
            file = file.copy(done = (file.done + page).sorted(), updatedAt = now())
            dirty = true
            persist()
        }

        @Synchronized
        fun donePages(): List<Int> = file.done.filter { it in firstPage..lastPage }

        @Synchronized
        fun hasAnyDone(): Boolean = file.done.isNotEmpty()

        private fun put(slot: String, rawJson: String) {
            if (rawJson.isBlank()) return
            // Keep one PDF's cache small enough to never be a problem on a phone.
            if (rawJson.length > MAX_SLOT_CHARS) return
            if (file.pages[slot] == rawJson) return
            val projected = file.pages.values.sumOf { it.length } + rawJson.length
            if (projected > MAX_FILE_CHARS) return
            file = file.copy(
                pages = file.pages + (slot to rawJson),
                updatedAt = now()
            )
            dirty = true
            persist()
        }

        /** Writes the whole session atomically; a failure only means "no resume next time". */
        @Synchronized
        fun flush() = persist()

        private fun persist() {
            if (!dirty) return
            runCatching {
                if (!dir.exists()) dir.mkdirs()
                val target = File(dir, "$key.json")
                val tmp = File(dir, "$key.json.tmp")
                tmp.writeText(json.encodeToString(file))
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    target.writeText(tmp.readText())
                    tmp.delete()
                }
                dirty = false
            }
        }
    }

    private fun read(key: String, sourceName: String, sizeBytes: Long, pageCount: Int): VerbatimPageCacheFile {
        val blank = VerbatimPageCacheFile(sourceName = sourceName, sizeBytes = sizeBytes, pageCount = pageCount)
        return runCatching {
            val file = File(dir, "$key.json")
            if (!file.exists()) return blank
            val decoded = json.decodeFromString<VerbatimPageCacheFile>(file.readText())
            // A different document that happens to share the key must never be reused.
            if (decoded.sourceName != sourceName) blank else decoded
        }.getOrDefault(blank)
    }

    companion object {
        private const val MAX_SLOT_CHARS = 400_000
        private const val MAX_FILE_CHARS = 3_000_000
        private const val MAX_FILES = 24
        private const val MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        @Volatile
        private var instance: VerbatimPageCache? = null

        /** Process-wide cache used by the extractor and the Import Center UI. */
        fun forContext(context: Context): VerbatimPageCache {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: VerbatimPageCache(
                    File(context.applicationContext.filesDir, "verbatim_page_cache")
                ).also { created ->
                    created.prune()
                    instance = created
                }
            }
        }

        private fun textSlot(page: Int) = "t$page"

        private fun visionSlot(page: Int) = "v$page"

        /**
         * Bump when the extraction prompt or the page parser changes: stored AI answers from an
         * older version must not be replayed into a newer parser.
         */
        private const val CACHE_VERSION = 1

        /** Stable key for one PDF: a renamed copy or an edited file gets its own progress. */
        fun key(sourceName: String, sizeBytes: Long, pageCount: Int): String {
            val sizePart = if (sizeBytes > 0) sizeBytes.toString() else "n"
            val raw = "$CACHE_VERSION|$sourceName|$sizePart|$pageCount"
            val digest = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray())
            return digest.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }.take(20)
        }

        /**
         * Same size probe everywhere, so the scan and the Import Center compute the same key.
         */
        fun resolveSizeBytes(context: Context, uri: Uri): Long {
            runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { fd ->
                    if (fd.length > 0) return fd.length
                }
            }
            return runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else 0L
                    } ?: 0L
            }.getOrDefault(0L)
        }
    }

    /** Deletes stale PDFs so the cache never grows without bound. */
    fun prune() {
        runCatching {
            val files = dir.listFiles { f -> f.name.endsWith(".json") }?.toList() ?: return
            val cutoff = now() - MAX_AGE_MS
            files.forEach { if (it.lastModified() < cutoff) it.delete() }
            val remaining = files.filter { it.exists() }.sortedByDescending { it.lastModified() }
            remaining.drop(MAX_FILES).forEach { it.delete() }
        }
    }
}

@Serializable
internal data class VerbatimPageCacheFile(
    val version: Int = 1,
    val sourceName: String = "",
    val sizeBytes: Long = 0L,
    val pageCount: Int = 0,
    val updatedAt: Long = 0L,
    /** "t&lt;page&gt;" = page read from the PDF text layer, "v&lt;page&gt;" = page read by Vision OCR. */
    val pages: Map<String, String> = emptyMap(),
    /** Pages whose result is final (accepted, no re-read pending). */
    val done: List<Int> = emptyList()
)
