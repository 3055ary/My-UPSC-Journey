package com.example.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Notebook Digitization (મારી ચોપડી) entities.
 * Added at database version 11 with a non-destructive migration; existing
 * PYQ / study tables and their data are untouched.
 */
@Serializable
@Entity(
    tableName = "notebooks",
    indices = [Index("updatedAt")]
)
data class NotebookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val subject: String = "",
    val topic: String = "",
    /** BCP-47-ish hint used by OCR + TTS: auto | guj | hin | eng */
    val language: String = "auto",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "notebook_pages",
    foreignKeys = [
        ForeignKey(
            entity = NotebookEntity::class,
            parentColumns = ["id"],
            childColumns = ["notebookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("notebookId"), Index("notebookId", "pageNumber")]
)
data class NotebookPageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val notebookId: Long,
    val pageNumber: Int,
    /** Absolute path under the app-private files dir; never a content:// URI. */
    val originalImagePath: String,
    /** Raw OCR output, preserved forever. */
    val extractedText: String = "",
    /** User-corrected text; empty until edited. Never overwrites [extractedText]. */
    val correctedText: String = "",
    /** NFC + lowercased text kept in sync for the FTS index (may be empty). */
    val searchableText: String = "",
    /**
     * JSON array of word bounding boxes `[[text,left,top,right,bottom,conf],…]`
     * in source-image coordinates; used to position the invisible text layer
     * of exported searchable PDFs. Empty when the engine returned no boxes.
     */
    val wordBoxesJson: String = "",
    /** 0..100, or -1 when the engine returned no confidence. */
    val engineConfidence: Int = -1,
    val lowConfidence: Boolean = false,
    /** PENDING | PROCESSING | DONE | FAILED | DEFERRED (offline, later) */
    val processingStatus: String = STATUS_PENDING,
    val createdAt: Long = System.currentTimeMillis()
) {
    /** Text the user sees as current: corrections win over raw OCR. */
    fun displayText(): String = correctedText.ifBlank { extractedText }

    companion object {
        const val STATUS_PENDING = "PENDING"
        const val STATUS_PROCESSING = "PROCESSING"
        const val STATUS_DONE = "DONE"
        const val STATUS_FAILED = "FAILED"
        const val STATUS_DEFERRED = "DEFERRED"
    }
}

/**
 * Full-text index over [NotebookPageEntity.searchableText] (content-table FTS4).
 * Room keeps this in sync through SQL triggers created by migration 10 -> 11.
 * A dedicated normalized column is used because SQLite's unicode61 tokenizer
 * does not normalize Gujarati/Hindi combining marks on its own.
 */
@Fts4(contentEntity = NotebookPageEntity::class, tokenizer = "unicode61")
@Entity(tableName = "notebook_search")
data class NotebookSearchEntity(
    val searchableText: String
)
