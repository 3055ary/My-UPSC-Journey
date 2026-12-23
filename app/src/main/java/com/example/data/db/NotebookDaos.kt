package com.example.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Notebook list row with lightweight page statistics. */
data class NotebookWithStats(
    @Embedded val notebook: NotebookEntity,
    val pageCount: Int = 0,
    val doneCount: Int = 0,
    val failedCount: Int = 0
)

/** Aggregate OCR progress for one notebook. */
data class NotebookProgress(
    val total: Int,
    val done: Int,
    val pending: Int,
    val failed: Int,
    /** Named deferredCount because DEFERRED/deferred is an SQL keyword. */
    val deferredCount: Int
)

/** One offline search result with snippet + location. */
data class NotebookSearchHit(
    val pageId: Long,
    val notebookId: Long,
    val pageNumber: Int,
    val notebookTitle: String,
    val subject: String,
    val snippetText: String
)

@Dao
interface NotebookDao {
    @Query(
        """
        SELECT n.*, COUNT(p.id) AS pageCount,
          COALESCE(SUM(CASE WHEN p.processingStatus = 'DONE' THEN 1 ELSE 0 END), 0) AS doneCount,
          COALESCE(SUM(CASE WHEN p.processingStatus = 'FAILED' THEN 1 ELSE 0 END), 0) AS failedCount
        FROM notebooks n
        LEFT JOIN notebook_pages p ON p.notebookId = n.id
        GROUP BY n.id
        ORDER BY n.updatedAt DESC
        """
    )
    fun observeNotebooksWithStats(): Flow<List<NotebookWithStats>>

    @Query("SELECT * FROM notebooks WHERE id = :id LIMIT 1")
    fun observeNotebook(id: Long): Flow<NotebookEntity?>

    @Query("SELECT * FROM notebooks WHERE id = :id LIMIT 1")
    suspend fun getNotebook(id: Long): NotebookEntity?

    @Query("SELECT * FROM notebooks ORDER BY id ASC")
    suspend fun getAllSync(): List<NotebookEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotebook(notebook: NotebookEntity): Long

    @Update
    suspend fun updateNotebook(notebook: NotebookEntity)

    @Query("UPDATE notebooks SET updatedAt = :now WHERE id = :id")
    suspend fun touchNotebook(id: Long, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM notebooks WHERE id = :id")
    suspend fun deleteNotebook(id: Long)
}

@Dao
interface NotebookPageDao {
    @Query("SELECT * FROM notebook_pages WHERE notebookId = :notebookId ORDER BY pageNumber ASC, id ASC")
    fun observePages(notebookId: Long): Flow<List<NotebookPageEntity>>

    @Query("SELECT * FROM notebook_pages WHERE id = :id LIMIT 1")
    fun observePage(id: Long): Flow<NotebookPageEntity?>

    @Query("SELECT * FROM notebook_pages WHERE id = :id LIMIT 1")
    suspend fun getPage(id: Long): NotebookPageEntity?

    @Query("SELECT * FROM notebook_pages ORDER BY id ASC")
    suspend fun getAllSync(): List<NotebookPageEntity>

    @Query("SELECT * FROM notebook_pages WHERE notebookId = :notebookId ORDER BY pageNumber ASC, id ASC")
    suspend fun getPages(notebookId: Long): List<NotebookPageEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPage(page: NotebookPageEntity): Long

    @Update
    suspend fun updatePage(page: NotebookPageEntity)

    @Query("UPDATE notebook_pages SET pageNumber = :pageNumber WHERE id = :id")
    suspend fun setPageNumber(id: Long, pageNumber: Int)

    @Query(
        """
        UPDATE notebook_pages
        SET extractedText = :extracted, searchableText = :searchable,
            wordBoxesJson = :wordBoxesJson,
            engineConfidence = :confidence, lowConfidence = :low,
            processingStatus = :status
        WHERE id = :id
        """
    )
    suspend fun updateOcrResult(
        id: Long,
        extracted: String,
        searchable: String,
        wordBoxesJson: String,
        confidence: Int,
        low: Boolean,
        status: String
    )

    @Query(
        """
        UPDATE notebook_pages
        SET correctedText = :corrected, searchableText = :searchable, lowConfidence = :low
        WHERE id = :id
        """
    )
    suspend fun updateCorrectedText(id: Long, corrected: String, searchable: String, low: Boolean)

    @Query("UPDATE notebook_pages SET processingStatus = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: String)

    @Query("DELETE FROM notebook_pages WHERE id = :id")
    suspend fun deletePage(id: Long)

    @Query("SELECT * FROM notebook_pages WHERE notebookId = :notebookId AND processingStatus IN ('PENDING','FAILED','DEFERRED','PROCESSING') ORDER BY pageNumber ASC")
    suspend fun getProcessablePages(notebookId: Long): List<NotebookPageEntity>

    @Query("UPDATE notebook_pages SET processingStatus = 'PENDING' WHERE notebookId = :notebookId AND processingStatus = 'PROCESSING'")
    suspend fun releaseStuckProcessing(notebookId: Long)

    @Query(
        """
        SELECT COUNT(*) AS total,
          COALESCE(SUM(CASE WHEN processingStatus = 'DONE' THEN 1 ELSE 0 END), 0) AS done,
          COALESCE(SUM(CASE WHEN processingStatus IN ('PENDING','PROCESSING') THEN 1 ELSE 0 END), 0) AS pending,
          COALESCE(SUM(CASE WHEN processingStatus = 'FAILED' THEN 1 ELSE 0 END), 0) AS failed,
          COALESCE(SUM(CASE WHEN processingStatus = 'DEFERRED' THEN 1 ELSE 0 END), 0) AS deferredCount
        FROM notebook_pages WHERE notebookId = :notebookId
        """
    )
    fun observeProgress(notebookId: Long): Flow<NotebookProgress>

    /**
     * Offline FTS search across page text with notebook metadata and snippet.
     * [matchQuery] must be built by [NotebookTextNormalizer.toMatchQuery].
     */
    @Query(
        """
        SELECT p.id AS pageId, p.notebookId AS notebookId, p.pageNumber AS pageNumber,
          n.title AS notebookTitle, n.subject AS subject,
          snippet(notebook_search, 0, '[', ']', '…', 12) AS snippetText
        FROM notebook_search
        JOIN notebook_pages p ON p.rowid = notebook_search.rowid
        JOIN notebooks n ON n.id = p.notebookId
        WHERE notebook_search MATCH :matchQuery
        LIMIT 200
        """
    )
    suspend fun search(matchQuery: String): List<NotebookSearchHit>

    /** Fallback substring search used when the FTS matcher cannot parse a query. */
    @Query(
        """
        SELECT p.id AS pageId, p.notebookId AS notebookId, p.pageNumber AS pageNumber,
          n.title AS notebookTitle, n.subject AS subject,
          substr(p.searchableText, MAX(1, instr(p.searchableText, :needle) - 30), 90) AS snippetText
        FROM notebook_pages p
        JOIN notebooks n ON n.id = p.notebookId
        WHERE p.searchableText LIKE '%' || :needle || '%'
        ORDER BY p.notebookId, p.pageNumber
        LIMIT 200
        """
    )
    suspend fun searchLike(needle: String): List<NotebookSearchHit>
}
