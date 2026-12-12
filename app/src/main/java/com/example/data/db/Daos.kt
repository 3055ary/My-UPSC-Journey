package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class MicrothemeStatsRow(
    val microthemeId: Long,
    val linkedCount: Int,
    val attemptedCount: Int,
    val correctCount: Int
)

data class SubjectProgressRow(
    val subjectId: Long,
    val totalTopics: Int,
    val completedTopics: Int
)

data class LatestQuestionAttemptRow(
    val questionId: Long,
    val isCorrect: Boolean
)

@Dao
interface SyllabusDao {
    @Query("SELECT * FROM subjects ORDER BY sortOrder ASC, id ASC")
    fun observeSubjects(): Flow<List<SubjectEntity>>

    @Query("SELECT * FROM subjects ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllSubjectsSync(): List<SubjectEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSubjectsIgnore(subjects: List<SubjectEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubject(subject: SubjectEntity): Long

    @Query("SELECT * FROM topics ORDER BY id ASC")
    fun observeAllTopics(): Flow<List<TopicEntity>>

    @Query("SELECT * FROM topics WHERE subjectId = :subjectId ORDER BY id ASC")
    fun observeTopicsForSubject(subjectId: Long): Flow<List<TopicEntity>>

    @Query("SELECT * FROM topics")
    suspend fun getAllTopicsSync(): List<TopicEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTopic(topic: TopicEntity): Long

    @Delete
    suspend fun deleteTopic(topic: TopicEntity)

    @Query("SELECT * FROM subtopics ORDER BY id ASC")
    fun observeAllSubtopics(): Flow<List<SubtopicEntity>>

    @Query("SELECT * FROM subtopics")
    suspend fun getAllSubtopicsSync(): List<SubtopicEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubtopic(subtopic: SubtopicEntity): Long

    @Delete
    suspend fun deleteSubtopic(subtopic: SubtopicEntity)

    @Query("SELECT * FROM microthemes ORDER BY subjectId ASC, srNo ASC")
    fun observeAllMicrothemes(): Flow<List<MicrothemeEntity>>

    @Query("SELECT * FROM microthemes WHERE subjectId = :subjectId ORDER BY srNo ASC")
    fun observeMicrothemesForSubject(subjectId: Long): Flow<List<MicrothemeEntity>>

    @Query("SELECT * FROM microthemes")
    suspend fun getAllMicrothemesSync(): List<MicrothemeEntity>

    @Query("SELECT COUNT(*) FROM microthemes")
    suspend fun getMicrothemeCount(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMicrothemesIgnore(microthemes: List<MicrothemeEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMicrotheme(microtheme: MicrothemeEntity): Long

    @Query(
        """
        SELECT subjectId, COUNT(*) AS totalTopics,
        SUM(CASE WHEN isCompleted = 1 THEN 1 ELSE 0 END) AS completedTopics
        FROM topics GROUP BY subjectId
        """
    )
    fun observeSubjectProgress(): Flow<List<SubjectProgressRow>>
}

@Dao
interface PyqDao {
    @Query("SELECT * FROM pyq_questions ORDER BY examYear DESC, id ASC")
    fun observeAllQuestions(): Flow<List<PyqQuestionEntity>>

    @Query("SELECT * FROM pyq_questions ORDER BY examYear DESC, id ASC")
    suspend fun getAllQuestionsSync(): List<PyqQuestionEntity>

    @Query("SELECT * FROM pyq_questions WHERE id = :id")
    suspend fun getQuestionById(id: Long): PyqQuestionEntity?

    @Query("SELECT contentHash FROM pyq_questions")
    suspend fun getAllContentHashes(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuestionIgnore(question: PyqQuestionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuestionsIgnore(questions: List<PyqQuestionEntity>): List<Long>

    @Update
    suspend fun updateQuestion(question: PyqQuestionEntity)

    @Delete
    suspend fun deleteQuestion(question: PyqQuestionEntity)

    @Query("SELECT * FROM question_microtheme_links")
    fun observeAllQuestionMicrothemeLinks(): Flow<List<QuestionMicrothemeCrossRef>>

    @Query("SELECT * FROM question_microtheme_links")
    suspend fun getAllQuestionMicrothemeLinksSync(): List<QuestionMicrothemeCrossRef>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuestionMicrothemeLink(link: QuestionMicrothemeCrossRef)

    @Query("DELETE FROM question_microtheme_links WHERE questionId = :questionId AND microthemeId = :microthemeId")
    suspend fun deleteQuestionMicrothemeLink(questionId: Long, microthemeId: Long)

    @Query("SELECT * FROM pyq_links ORDER BY createdAt DESC")
    fun observeAllPyqLinks(): Flow<List<PyqLinkEntity>>

    @Query("SELECT * FROM pyq_links")
    suspend fun getAllPyqLinksSync(): List<PyqLinkEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPyqLink(link: PyqLinkEntity): Long

    @Update
    suspend fun updatePyqLink(link: PyqLinkEntity)

    @Delete
    suspend fun deletePyqLink(link: PyqLinkEntity)

    @Query("SELECT * FROM pyq_import_reports ORDER BY importedAt DESC")
    fun observeImportReports(): Flow<List<PyqImportReportEntity>>

    @Query("SELECT * FROM pyq_import_reports")
    suspend fun getAllImportReportsSync(): List<PyqImportReportEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImportReport(report: PyqImportReportEntity): Long

    @Query(
        """
        SELECT qml.microthemeId AS microthemeId,
               COUNT(DISTINCT qml.questionId) AS linkedCount,
               COUNT(DISTINCT CASE WHEN r.selectedOption != '' THEN r.questionId END) AS attemptedCount,
               COUNT(DISTINCT CASE WHEN r.isCorrect = 1 THEN r.questionId END) AS correctCount
        FROM question_microtheme_links qml
        LEFT JOIN user_question_responses r ON r.questionId = qml.questionId
        GROUP BY qml.microthemeId
        """
    )
    fun observeMicrothemeStats(): Flow<List<MicrothemeStatsRow>>

    @Query(
        """
        SELECT r1.questionId, r1.isCorrect
        FROM user_question_responses r1
        INNER JOIN (
            SELECT questionId, MAX(answeredAt) AS maxTime
            FROM user_question_responses
            WHERE selectedOption != ''
            GROUP BY questionId
        ) r2 ON r1.questionId = r2.questionId AND r1.answeredAt = r2.maxTime
        """
    )
    fun observeLatestAttemptStatus(): Flow<List<LatestQuestionAttemptRow>>
}

@Dao
interface FlashcardDao {
    @Query("SELECT * FROM flashcard_decks ORDER BY createdAt DESC")
    fun observeDecks(): Flow<List<FlashcardDeckEntity>>

    @Query("SELECT * FROM flashcard_decks")
    suspend fun getAllDecksSync(): List<FlashcardDeckEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDeck(deck: FlashcardDeckEntity): Long

    @Delete
    suspend fun deleteDeck(deck: FlashcardDeckEntity)

    @Query("SELECT * FROM flashcards ORDER BY id ASC")
    fun observeAllCards(): Flow<List<FlashcardEntity>>

    @Query("SELECT * FROM flashcards WHERE deckId = :deckId ORDER BY id ASC")
    fun observeCardsForDeck(deckId: Long): Flow<List<FlashcardEntity>>

    @Query("SELECT * FROM flashcards")
    suspend fun getAllCardsSync(): List<FlashcardEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCard(card: FlashcardEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCards(cards: List<FlashcardEntity>)

    @Delete
    suspend fun deleteCard(card: FlashcardEntity)

    @Query("SELECT * FROM flashcard_review_history ORDER BY reviewedAt DESC")
    fun observeReviewHistory(): Flow<List<FlashcardReviewHistoryEntity>>

    @Query("SELECT * FROM flashcard_review_history")
    suspend fun getAllReviewHistorySync(): List<FlashcardReviewHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReviewHistory(history: FlashcardReviewHistoryEntity): Long
}

@Dao
interface PlannerDao {
    @Query("SELECT * FROM study_tasks ORDER BY dateIso ASC, startTimeMinutes ASC")
    fun observeAllTasks(): Flow<List<StudyTaskEntity>>

    @Query("SELECT * FROM study_tasks")
    suspend fun getAllTasksSync(): List<StudyTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: StudyTaskEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<StudyTaskEntity>)

    @Delete
    suspend fun deleteTask(task: StudyTaskEntity)

    @Query("DELETE FROM study_tasks")
    suspend fun deleteAllTasks()

    @Query("SELECT * FROM target_exams ORDER BY examDateIso ASC")
    fun observeTargetExams(): Flow<List<TargetExamEntity>>

    @Query("SELECT * FROM target_exams")
    suspend fun getAllTargetExamsSync(): List<TargetExamEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTargetExam(exam: TargetExamEntity): Long

    @Delete
    suspend fun deleteTargetExam(exam: TargetExamEntity)
}

@Dao
interface PracticeSessionDao {
    @Query("SELECT * FROM practice_sessions ORDER BY completedAt DESC")
    fun observeSessions(): Flow<List<PracticeSessionEntity>>

    @Query("SELECT * FROM practice_sessions")
    suspend fun getAllSessionsSync(): List<PracticeSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: PracticeSessionEntity): Long

    @Query("SELECT * FROM user_question_responses ORDER BY answeredAt DESC")
    fun observeAllResponses(): Flow<List<UserQuestionResponseEntity>>

    @Query("SELECT * FROM user_question_responses WHERE sessionId = :sessionId")
    suspend fun getResponsesForSession(sessionId: Long): List<UserQuestionResponseEntity>

    @Query("SELECT * FROM user_question_responses")
    suspend fun getAllResponsesSync(): List<UserQuestionResponseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResponses(responses: List<UserQuestionResponseEntity>)
}

@Dao
interface MainsAndCurrentAffairsDao {
    @Query("SELECT * FROM mains_answers ORDER BY updatedAt DESC")
    fun observeMainsAnswers(): Flow<List<MainsAnswerEntity>>

    @Query("SELECT * FROM mains_answers")
    suspend fun getAllMainsAnswersSync(): List<MainsAnswerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMainsAnswer(answer: MainsAnswerEntity): Long

    @Delete
    suspend fun deleteMainsAnswer(answer: MainsAnswerEntity)

    @Query("SELECT * FROM current_affairs ORDER BY dateIso DESC, createdAt DESC")
    fun observeCurrentAffairs(): Flow<List<CurrentAffairsEntity>>

    @Query("SELECT * FROM current_affairs")
    suspend fun getAllCurrentAffairsSync(): List<CurrentAffairsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCurrentAffair(item: CurrentAffairsEntity): Long

    @Delete
    suspend fun deleteCurrentAffair(item: CurrentAffairsEntity)
}

@Dao
interface LibraryDao {
    @Query("SELECT * FROM library_folders ORDER BY isSystemDefault DESC, name ASC")
    fun observeFolders(): Flow<List<LibraryFolderEntity>>

    @Query("SELECT * FROM library_folders")
    suspend fun getAllFoldersSync(): List<LibraryFolderEntity>

    @Query("SELECT COUNT(*) FROM library_folders")
    suspend fun getFolderCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: LibraryFolderEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFoldersIgnore(folders: List<LibraryFolderEntity>)

    @Delete
    suspend fun deleteFolder(folder: LibraryFolderEntity)

    @Query("SELECT * FROM library_files ORDER BY createdAt DESC")
    fun observeAllFiles(): Flow<List<LibraryFileEntity>>

    @Query("SELECT * FROM library_files")
    suspend fun getAllFilesSync(): List<LibraryFileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFile(file: LibraryFileEntity): Long

    @Delete
    suspend fun deleteFile(file: LibraryFileEntity)
}

@Dao
interface AnalyticsAndDashboardDao {
    @Query("SELECT * FROM study_time_logs ORDER BY loggedAt DESC")
    fun observeStudyTimeLogs(): Flow<List<StudyTimeLogEntity>>

    @Query("SELECT * FROM study_time_logs")
    suspend fun getAllStudyTimeLogsSync(): List<StudyTimeLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStudyTimeLog(log: StudyTimeLogEntity): Long

    @Query("DELETE FROM study_time_logs WHERE dateIso = :dateIso")
    suspend fun deleteLogsForDate(dateIso: String)

    @Query("SELECT * FROM dashboard_tiles ORDER BY sortOrder ASC, id ASC")
    fun observeDashboardTiles(): Flow<List<DashboardTileConfigEntity>>

    @Query("SELECT * FROM dashboard_tiles")
    suspend fun getAllDashboardTilesSync(): List<DashboardTileConfigEntity>

    @Query("SELECT COUNT(*) FROM dashboard_tiles")
    suspend fun getDashboardTileCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDashboardTile(tile: DashboardTileConfigEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDashboardTilesIgnore(tiles: List<DashboardTileConfigEntity>)

    @Delete
    suspend fun deleteDashboardTile(tile: DashboardTileConfigEntity)
}

@Dao
interface OmrDao {
    @Query("SELECT * FROM omr_sheets ORDER BY createdAt DESC")
    fun observeOmrSheets(): Flow<List<OmrSheetEntity>>

    @Query("SELECT * FROM omr_sheets")
    suspend fun getAllOmrSheetsSync(): List<OmrSheetEntity>

    @Query("SELECT * FROM omr_sheets WHERE id = :id LIMIT 1")
    suspend fun getOmrSheetByIdSync(id: Long): OmrSheetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOmrSheet(sheet: OmrSheetEntity): Long

    @Delete
    suspend fun deleteOmrSheet(sheet: OmrSheetEntity)
}

@Dao
interface ImportJobDao {
    @Query("SELECT * FROM import_jobs ORDER BY updatedAt DESC")
    fun observeImportJobs(): Flow<List<ImportJobEntity>>

    @Query("SELECT * FROM import_jobs WHERE importTarget = :target AND status IN ('PAUSED', 'RUNNING', 'FAILED') ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatestRecoverableJob(target: String): ImportJobEntity?

    @Query("SELECT * FROM import_jobs")
    suspend fun getAllJobsSync(): List<ImportJobEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJob(job: ImportJobEntity): Long

    @Delete
    suspend fun deleteJob(job: ImportJobEntity)
}

@Dao
interface TranslatorDao {
    @Query("SELECT * FROM translated_documents ORDER BY updatedAt DESC")
    fun observeDocuments(): Flow<List<TranslatedDocumentEntity>>

    @Query("SELECT * FROM translated_documents ORDER BY updatedAt DESC")
    suspend fun getAllDocumentsSync(): List<TranslatedDocumentEntity>

    @Query("SELECT * FROM translated_documents WHERE id = :id LIMIT 1")
    suspend fun getDocumentByIdSync(id: Long): TranslatedDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocument(document: TranslatedDocumentEntity): Long

    @Delete
    suspend fun deleteDocument(document: TranslatedDocumentEntity)

    @Query("SELECT * FROM translated_pages ORDER BY documentId ASC, pageNumber ASC")
    fun observeAllPages(): Flow<List<TranslatedPageEntity>>

    @Query("SELECT * FROM translated_pages WHERE documentId = :documentId ORDER BY pageNumber ASC")
    fun observePagesForDocument(documentId: Long): Flow<List<TranslatedPageEntity>>

    @Query("SELECT * FROM translated_pages WHERE documentId = :documentId ORDER BY pageNumber ASC")
    suspend fun getPagesForDocumentSync(documentId: Long): List<TranslatedPageEntity>

    @Query("SELECT * FROM translated_pages")
    suspend fun getAllPagesSync(): List<TranslatedPageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPage(page: TranslatedPageEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPages(pages: List<TranslatedPageEntity>)

    @Query("DELETE FROM translated_pages WHERE documentId = :documentId")
    suspend fun deletePagesForDocument(documentId: Long)

    @Query("SELECT * FROM upsc_terminology_dictionary ORDER BY subjectCategory ASC, englishTerm ASC")
    fun observeTerminology(): Flow<List<TerminologyEntryEntity>>

    @Query("SELECT * FROM upsc_terminology_dictionary ORDER BY subjectCategory ASC, englishTerm ASC")
    suspend fun getAllTerminologySync(): List<TerminologyEntryEntity>

    @Query("SELECT COUNT(*) FROM upsc_terminology_dictionary")
    suspend fun getTerminologyCount(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTerminologyIgnore(entries: List<TerminologyEntryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTerminology(entry: TerminologyEntryEntity): Long

    @Delete
    suspend fun deleteTerminology(entry: TerminologyEntryEntity)
}


