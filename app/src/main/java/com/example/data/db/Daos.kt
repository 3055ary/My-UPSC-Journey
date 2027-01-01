package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class MicrothemeStatsRow(
    val microthemeId: Long,
    val linkedCount: Int,
    val attemptedCount: Int,
    val correctCount: Int,
    /** Linked questions that came from a PDF import (sourcePdfName set) — the real "PDF પ્રશ્નો". */
    val pdfLinkedCount: Int = 0
)

/** Recovery hint: a question that a practice session had scoped to a microtheme. */
data class PracticeMicrothemeHint(
    val questionId: Long,
    val microthemeId: Long
)

data class LatestQuestionAttemptRow(
    val questionId: Long,
    val isCorrect: Boolean
)

data class QuestionIdHashRow(
    val id: Long,
    val contentHash: String
)

data class QuestionIdHashYearRow(
    val id: Long,
    val contentHash: String,
    val examYear: Int
)

@Dao
interface SyllabusDao {
    @Query("SELECT * FROM exams ORDER BY sortOrder ASC, id ASC")
    fun observeExams(): Flow<List<ExamEntity>>

    @Query("SELECT * FROM exams ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllExamsSync(): List<ExamEntity>

    @Query("SELECT * FROM exams WHERE id = :id LIMIT 1")
    suspend fun getExamById(id: Long): ExamEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertExamsIgnore(exams: List<ExamEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExam(exam: ExamEntity): Long

    @Delete
    suspend fun deleteExam(exam: ExamEntity)

    // Prelims rows only (ids below MAINS_SYLLABUS_ID_BASE). Mains copies are read by the
    // *Mains* / *AnyStage* queries below.
    @Query("SELECT * FROM subjects WHERE id < 1000000 ORDER BY sortOrder ASC, id ASC")
    fun observeSubjects(): Flow<List<SubjectEntity>>

    @Query("SELECT * FROM subjects WHERE id >= 1000000 ORDER BY sortOrder ASC, id ASC")
    fun observeMainsSubjects(): Flow<List<SubjectEntity>>

    @Query("SELECT * FROM subjects WHERE id < 1000000 ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllSubjectsSync(): List<SubjectEntity>

    @Query("SELECT * FROM subjects ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllSubjectsAnyStageSync(): List<SubjectEntity>

    // ---- Topics: the level between a subject and its microthemes (વિષય → ટોપિક → માઇક્રોથીમ) ----
    @Query("SELECT * FROM topics WHERE id < 1000000 ORDER BY sortOrder ASC, id ASC")
    fun observeTopics(): Flow<List<TopicEntity>>

    @Query("SELECT * FROM topics WHERE id >= 1000000 ORDER BY sortOrder ASC, id ASC")
    fun observeMainsTopics(): Flow<List<TopicEntity>>

    @Query("SELECT * FROM topics ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllTopicsAnyStageSync(): List<TopicEntity>

    @Query("SELECT * FROM topics WHERE subjectId = :subjectId ORDER BY sortOrder ASC, id ASC")
    suspend fun getTopicsForSubjectSync(subjectId: Long): List<TopicEntity>

    @Query("SELECT * FROM topics WHERE id = :id LIMIT 1")
    suspend fun getTopicById(id: Long): TopicEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTopic(topic: TopicEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTopicsIgnore(topics: List<TopicEntity>)

    @Delete
    suspend fun deleteTopic(topic: TopicEntity)

    /** Deleting a topic detaches its microthemes instead of deleting them. */
    @Query("UPDATE microthemes SET topicId = NULL WHERE topicId = :topicId")
    suspend fun detachMicrothemesFromTopic(topicId: Long): Int

    @Query("SELECT * FROM microthemes WHERE topicId = :topicId ORDER BY srNo ASC, id ASC")
    suspend fun getMicrothemesForTopicSync(topicId: Long): List<MicrothemeEntity>

    @Query("SELECT COUNT(*) FROM microthemes WHERE topicId = :topicId")
    suspend fun countMicrothemesInTopic(topicId: Long): Int

    @Query("SELECT * FROM subjects WHERE id = :id LIMIT 1")
    suspend fun getSubjectById(id: Long): SubjectEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSubjectsIgnore(subjects: List<SubjectEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubject(subject: SubjectEntity): Long

    /**
     * UPDATE-by-PK edit path. Never use [upsertSubject] to EDIT an existing row:
     * INSERT..REPLACE deletes the old row first, which fires the subjects' children
     * ON DELETE CASCADE (topics + microthemes, and through them every
     * question_microtheme_links row) — the "edit a subject and its questions vanish" bug.
     * Returns the number of rows updated (0 = row does not exist yet).
     */
    @Update
    suspend fun updateSubject(subject: SubjectEntity): Int

    @Delete
    suspend fun deleteSubject(subject: SubjectEntity)

    @Query("SELECT * FROM microthemes WHERE id < 1000000 ORDER BY subjectId ASC, srNo ASC")
    fun observeAllMicrothemes(): Flow<List<MicrothemeEntity>>

    @Query("SELECT * FROM microthemes WHERE id >= 1000000 ORDER BY subjectId ASC, srNo ASC")
    fun observeMainsMicrothemes(): Flow<List<MicrothemeEntity>>

    @Query("SELECT * FROM microthemes WHERE subjectId = :subjectId ORDER BY srNo ASC")
    fun observeMicrothemesForSubject(subjectId: Long): Flow<List<MicrothemeEntity>>

    @Query("SELECT * FROM microthemes WHERE id < 1000000")
    suspend fun getAllMicrothemesSync(): List<MicrothemeEntity>

    @Query("SELECT * FROM microthemes")
    suspend fun getAllMicrothemesAnyStageSync(): List<MicrothemeEntity>

    @Query("SELECT COUNT(*) FROM microthemes WHERE id < 1000000")
    suspend fun getMicrothemeCount(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMicrothemesIgnore(microthemes: List<MicrothemeEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMicrotheme(microtheme: MicrothemeEntity): Long

    /**
     * Safe UPDATE-by-PK edit path. Editing a microtheme through INSERT..REPLACE
     * deletes the old row and its ON DELETE CASCADE children — every row of
     * question_microtheme_links — which is exactly why renaming/moving a
     * microtheme used to make its questions disappear. Returns rows updated
     * (0 = not inserted yet).
     */
    @Update
    suspend fun updateMicrotheme(microtheme: MicrothemeEntity): Int

    @Query("SELECT * FROM microthemes WHERE id = :id LIMIT 1")
    suspend fun getMicrothemeById(id: Long): MicrothemeEntity?

    @Delete
    suspend fun deleteMicrotheme(microtheme: MicrothemeEntity)

    @Query("UPDATE subjects SET name = :name, gujaratiName = :gujaratiName, englishAlias = :englishAlias WHERE id = :id AND isCustom = 0 AND englishAlias = ''")
    suspend fun syncBuiltInSubjectLocalization(id: Long, name: String, gujaratiName: String, englishAlias: String)

    @Query("UPDATE microthemes SET name = :name, englishAlias = :englishAlias WHERE id = :id AND isCustom = 0 AND englishAlias = ''")
    suspend fun syncBuiltInMicrothemeLocalization(id: Long, name: String, englishAlias: String)

    /** Moves only one stage's subjects (Mains copies have ids >= 1_000_000). */
    @Query("UPDATE subjects SET examId = :toExamId WHERE examId = :fromExamId AND ((id >= 1000000) = :mains)")
    suspend fun reassignSubjectExamForStage(fromExamId: Long, toExamId: Long?, mains: Boolean)

    @Query("SELECT COUNT(*) FROM subjects WHERE examId = :examId")
    suspend fun countSubjectsWithExam(examId: Long): Int

    @Query("UPDATE microthemes SET subjectId = :toSubjectId WHERE subjectId = :fromSubjectId")
    suspend fun reassignMicrothemesSubject(fromSubjectId: Long, toSubjectId: Long)

}

@Dao
interface PyqDao {
    @Query("SELECT * FROM pyq_questions ORDER BY examYear DESC, id ASC")
    fun observeAllQuestions(): Flow<List<PyqQuestionEntity>>

    @Query("SELECT * FROM pyq_questions ORDER BY examYear DESC, id ASC")
    suspend fun getAllQuestionsSync(): List<PyqQuestionEntity>

    /**
     * Reads a bounded page so a large PYQ bank never has to be materialized through one
     * Android CursorWindow. The repository concatenates pages in the same order.
     */
    @Query("SELECT * FROM pyq_questions ORDER BY examYear DESC, id ASC LIMIT :limit OFFSET :offset")
    suspend fun getQuestionPageSync(limit: Int, offset: Int): List<PyqQuestionEntity>

    @Query("SELECT * FROM pyq_questions WHERE id = :id")
    suspend fun getQuestionById(id: Long): PyqQuestionEntity?

    @Query("SELECT contentHash FROM pyq_questions")
    suspend fun getAllContentHashes(): List<String>

    @Query("SELECT * FROM pyq_questions WHERE sourcePdfName != '' OR sourceBook != ''")
    suspend fun getQuestionsWithSourceSync(): List<PyqQuestionEntity>

    /**
     * Cheap probe: how many rows still carry one of these exact સોર્સ / PDF values?
     * Lets the one-time label migrations decide whether to run at all without
     * materialising every sourced question first.
     */
    @Query("SELECT COUNT(*) FROM pyq_questions WHERE sourcePdfName IN (:labels)")
    suspend fun countQuestionsWithSourceLabels(labels: List<String>): Int

    /** Cheap probe for "any row whose સોર્સ / PDF still looks like a CSAT label". */
    @Query(
        "SELECT COUNT(*) FROM pyq_questions " +
            "WHERE sourcePdfName LIKE '%UPSC CSAT%' OR sourceBook LIKE '%UPSC CSAT%'"
    )
    suspend fun countQuestionsWithCsatSourceLabel(): Int

    @Query("SELECT id, contentHash FROM pyq_questions WHERE contentHash IN (:hashes)")
    suspend fun getQuestionIdsByContentHashes(hashes: List<String>): List<QuestionIdHashRow>

    @Query("SELECT id, contentHash, examYear FROM pyq_questions WHERE contentHash IN (:hashes)")
    suspend fun getQuestionIdHashYears(hashes: List<String>): List<QuestionIdHashYearRow>

    @Query("UPDATE pyq_questions SET examYear = :toYear WHERE examYear = :fromYear AND questionText LIKE :textPrefix || '%'")
    suspend fun retagExamYearByTextPrefix(textPrefix: String, fromYear: Int, toYear: Int): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuestionIgnore(question: PyqQuestionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuestionsIgnore(questions: List<PyqQuestionEntity>): List<Long>

    @Update
    suspend fun updateQuestion(question: PyqQuestionEntity)

    /** પ્રશ્નનું સ્વરૂપ (સ્થિર/મિક્સ) — બાકીના ખેતરોને અડ્યા વગર, એટલે edit-ઇતિહાસ ન બને. */
    @Query("UPDATE pyq_questions SET questionNature = :nature WHERE id = :id")
    suspend fun updateQuestionNature(id: Long, nature: String)

    /** ઘણા પ્રશ્નોનું સ્વરૂપ એક જ ટ્રાન્ઝેક્શનમાં (ઓટો-ચકાસણી એક હજાર પ્રશ્નો પણ ઝડપથી લખે). */
    @Transaction
    suspend fun updateQuestionNatures(updates: Map<Long, String>) {
        updates.forEach { (id, nature) -> updateQuestionNature(id, nature) }
    }

    /**
     * Moves one bundled paper's label (e.g. "STI ADV 28/2024-25") out of sourcePdfName
     * and into the paper name ("STI Prelims" -> "STI Prelims • STI ADV 28/2024-25"),
     * clearing the source column. Rows whose paper already carries the label are left
     * untouched, so running this on every startup is a no-op after the first pass and
     * can never duplicate the label.
     */
    @Query(
        """
        UPDATE pyq_questions
        SET paper = CASE
                WHEN paper IS NULL OR paper = '' THEN :source
                WHEN paper LIKE '%' || :source || '%' THEN paper
                ELSE paper || ' • ' || :source
            END,
            sourcePdfName = ''
        WHERE sourcePdfName = :source
        """
    )
    suspend fun moveSourceLabelToPaper(source: String)

    @Delete
    suspend fun deleteQuestion(question: PyqQuestionEntity)

    @Query("DELETE FROM pyq_questions WHERE id IN (:ids)")
    suspend fun deleteQuestionsByIds(ids: List<Long>)

    @Query("DELETE FROM pyq_questions")
    suspend fun deleteAllQuestions()

    @Query("DELETE FROM pyq_questions WHERE contentHash IN (:hashes)")
    suspend fun deleteQuestionsByContentHashes(hashes: List<String>): Int

    /** Stage-scoped: [mains] = true touches only Mains questions, false only Prelims ones. */
    @Query("DELETE FROM pyq_questions WHERE examYear = :year AND ((stage = 'MAINS') = :mains)")
    suspend fun deleteQuestionsByExamYearForStage(year: Int, mains: Boolean)

    @Query("UPDATE pyq_questions SET examYear = :toYear WHERE examYear = :fromYear AND ((stage = 'MAINS') = :mains)")
    suspend fun moveQuestionsExamYearForStage(fromYear: Int, toYear: Int, mains: Boolean)

    /** Shared-exam rename: an exam is one catalogue object, so a rename applies to both stages. */
    @Query(
        """
        UPDATE pyq_questions
        SET examId = :newExamId, examName = :newExamName, examCategory = :newExamCategory
        WHERE examId = :oldExamId OR UPPER(examName) = UPPER(:oldName) OR UPPER(examCategory) = UPPER(:oldName)
        """
    )
    suspend fun propagateExamRenameOrMove(
        oldExamId: Long,
        oldName: String,
        newExamId: Long?,
        newExamName: String,
        newExamCategory: String
    )

    /** Stage-scoped move of an exam's questions; [mains] selects the stage. */
    @Query(
        """
        UPDATE pyq_questions
        SET examId = :newExamId, examName = :newExamName, examCategory = :newExamCategory
        WHERE ((examId = :oldExamId OR UPPER(examName) = UPPER(:oldName) OR UPPER(examCategory) = UPPER(:oldName))
            AND ((stage = 'MAINS') = :mains))
        """
    )
    suspend fun propagateExamMoveForStage(
        oldExamId: Long,
        oldName: String,
        newExamId: Long?,
        newExamName: String,
        newExamCategory: String,
        mains: Boolean
    )

    @Query("UPDATE pyq_questions SET examId = NULL WHERE examId = :examId AND ((stage = 'MAINS') = :mains)")
    suspend fun clearExamIdOnQuestionsForStage(examId: Long, mains: Boolean)

    @Query("SELECT COUNT(*) FROM pyq_questions WHERE examId = :examId")
    suspend fun countQuestionsWithExam(examId: Long): Int

    @Query("UPDATE pyq_questions SET subjectId = :toSubjectId WHERE subjectId = :fromSubjectId")
    suspend fun reassignQuestionsSubject(fromSubjectId: Long, toSubjectId: Long?)

    @Query("UPDATE pyq_questions SET subjectId = :toSubjectId WHERE id IN (SELECT questionId FROM question_microtheme_links WHERE microthemeId = :microthemeId)")
    suspend fun reassignSubjectForMicrothemeQuestions(microthemeId: Long, toSubjectId: Long)

    @Query("UPDATE pyq_questions SET examId = :examId, examName = :examName, examCategory = :examCategory WHERE subjectId = :subjectId")
    suspend fun updateQuestionsExamBySubject(subjectId: Long, examId: Long?, examName: String, examCategory: String)

    @Query("UPDATE flashcard_decks SET subjectId = :toSubjectId WHERE subjectId = :fromSubjectId")
    suspend fun reassignDecksSubject(fromSubjectId: Long, toSubjectId: Long?)

    @Query("UPDATE flashcards SET subjectId = :toSubjectId WHERE subjectId = :fromSubjectId")
    suspend fun reassignCardsSubject(fromSubjectId: Long, toSubjectId: Long?)

    @Query("UPDATE study_tasks SET subjectId = :toSubjectId WHERE subjectId = :fromSubjectId")
    suspend fun reassignTasksSubject(fromSubjectId: Long, toSubjectId: Long?)

    @Query("UPDATE mains_answers SET subjectId = :toSubjectId WHERE subjectId = :fromSubjectId")
    suspend fun reassignMainsSubject(fromSubjectId: Long, toSubjectId: Long?)

    @Query("UPDATE current_affairs SET subjectId = :toSubjectId WHERE subjectId = :fromSubjectId")
    suspend fun reassignCurrentAffairsSubject(fromSubjectId: Long, toSubjectId: Long?)

    @Query("UPDATE library_folders SET subjectId = :toSubjectId WHERE subjectId = :fromSubjectId")
    suspend fun reassignLibraryFoldersSubject(fromSubjectId: Long, toSubjectId: Long?)

    @Query("UPDATE library_files SET subjectId = :toSubjectId WHERE subjectId = :fromSubjectId")
    suspend fun reassignLibraryFilesSubject(fromSubjectId: Long, toSubjectId: Long?)

    @Query("UPDATE omr_sheets SET subjectId = :toSubjectId WHERE subjectId = :fromSubjectId")
    suspend fun reassignOmrSubject(fromSubjectId: Long, toSubjectId: Long?)

    @Query("UPDATE study_time_logs SET subjectId = :toSubjectId WHERE subjectId = :fromSubjectId")
    suspend fun reassignTimeLogsSubject(fromSubjectId: Long, toSubjectId: Long?)

    @Query("UPDATE practice_sessions SET subjectFilterId = :toSubjectId WHERE subjectFilterId = :fromSubjectId")
    suspend fun reassignPracticeSessionsSubject(fromSubjectId: Long, toSubjectId: Long?)

    @Query("UPDATE flashcard_decks SET microthemeId = :toMicroId WHERE microthemeId = :fromMicroId")
    suspend fun reassignDecksMicrotheme(fromMicroId: Long, toMicroId: Long?)

    @Query("UPDATE flashcards SET microthemeId = :toMicroId WHERE microthemeId = :fromMicroId")
    suspend fun reassignCardsMicrotheme(fromMicroId: Long, toMicroId: Long?)

    @Query("UPDATE study_tasks SET microthemeId = :toMicroId WHERE microthemeId = :fromMicroId")
    suspend fun reassignTasksMicrotheme(fromMicroId: Long, toMicroId: Long?)

    @Query("UPDATE current_affairs SET microthemeId = :toMicroId WHERE microthemeId = :fromMicroId")
    suspend fun reassignCurrentAffairsMicrotheme(fromMicroId: Long, toMicroId: Long?)

    @Query("UPDATE library_files SET microthemeId = :toMicroId WHERE microthemeId = :fromMicroId")
    suspend fun reassignLibraryFilesMicrotheme(fromMicroId: Long, toMicroId: Long?)

    @Query("UPDATE practice_sessions SET microthemeFilterId = :toMicroId WHERE microthemeFilterId = :fromMicroId")
    suspend fun reassignPracticeSessionsMicrotheme(fromMicroId: Long, toMicroId: Long?)

    // Subject-follow family: when a microtheme is moved to another subject (edit dialog
    // or move dialog), everything keyed by BOTH subjectId and microthemeId must follow,
    // or the content disappears from the new subject's filtered screens.
    @Query("UPDATE flashcard_decks SET subjectId = :toSubjectId WHERE microthemeId = :microthemeId")
    suspend fun reassignSubjectForDecksOfMicrotheme(microthemeId: Long, toSubjectId: Long)

    @Query("UPDATE flashcards SET subjectId = :toSubjectId WHERE microthemeId = :microthemeId")
    suspend fun reassignSubjectForCardsOfMicrotheme(microthemeId: Long, toSubjectId: Long)

    @Query("UPDATE study_tasks SET subjectId = :toSubjectId WHERE microthemeId = :microthemeId")
    suspend fun reassignSubjectForTasksOfMicrotheme(microthemeId: Long, toSubjectId: Long)

    @Query("UPDATE current_affairs SET subjectId = :toSubjectId WHERE microthemeId = :microthemeId")
    suspend fun reassignSubjectForCurrentAffairsOfMicrotheme(microthemeId: Long, toSubjectId: Long)

    @Query("UPDATE library_files SET subjectId = :toSubjectId WHERE microthemeId = :microthemeId")
    suspend fun reassignSubjectForLibraryFilesOfMicrotheme(microthemeId: Long, toSubjectId: Long)

    @Query("UPDATE practice_sessions SET subjectFilterId = :toSubjectId WHERE microthemeFilterId = :microthemeId")
    suspend fun reassignSubjectForPracticeSessionsOfMicrotheme(microthemeId: Long, toSubjectId: Long)

    // --- One-time "empty syllabus" cleanup -------------------------------------------------
    // The cleanup deletes every subject (which cascades its microthemes and their question
    // links) and then sweeps whatever still points at a subject/microtheme id: the rows are
    // kept, only the reference goes. Every statement is idempotent — a second run matches
    // nothing — and they are narrow on purpose, so no user content is deleted by the sweep.
    @Query("DELETE FROM question_microtheme_links")
    suspend fun deleteAllQuestionMicrothemeLinks(): Int

    @Query("UPDATE pyq_questions SET subjectId = NULL, topicName = '' WHERE subjectId IS NOT NULL OR topicName != ''")
    suspend fun clearAllQuestionSubjectsAndTopics(): Int

    @Query("UPDATE flashcard_decks SET subjectId = NULL, microthemeId = NULL WHERE subjectId IS NOT NULL OR microthemeId IS NOT NULL")
    suspend fun clearAllDeckSubjectRefs(): Int

    @Query("UPDATE flashcards SET subjectId = NULL, microthemeId = NULL WHERE subjectId IS NOT NULL OR microthemeId IS NOT NULL")
    suspend fun clearAllCardSubjectRefs(): Int

    @Query("UPDATE study_tasks SET subjectId = NULL, microthemeId = NULL WHERE subjectId IS NOT NULL OR microthemeId IS NOT NULL")
    suspend fun clearAllTaskSubjectRefs(): Int

    @Query("UPDATE mains_answers SET subjectId = NULL WHERE subjectId IS NOT NULL")
    suspend fun clearAllMainsSubjectRefs(): Int

    @Query("UPDATE capsules SET subjectId = NULL WHERE subjectId IS NOT NULL")
    suspend fun clearAllCapsuleSubjectRefs(): Int

    @Query("UPDATE current_affairs SET subjectId = NULL, microthemeId = NULL WHERE subjectId IS NOT NULL OR microthemeId IS NOT NULL")
    suspend fun clearAllCurrentAffairsSubjectRefs(): Int

    @Query("UPDATE library_folders SET subjectId = NULL WHERE subjectId IS NOT NULL")
    suspend fun clearAllLibraryFolderSubjectRefs(): Int

    @Query("UPDATE library_files SET subjectId = NULL, microthemeId = NULL WHERE subjectId IS NOT NULL OR microthemeId IS NOT NULL")
    suspend fun clearAllLibraryFileSubjectRefs(): Int

    @Query("UPDATE study_time_logs SET subjectId = NULL WHERE subjectId IS NOT NULL")
    suspend fun clearAllTimeLogSubjectRefs(): Int

    @Query("UPDATE omr_sheets SET subjectId = NULL WHERE subjectId IS NOT NULL")
    suspend fun clearAllOmrSubjectRefs(): Int

    @Query("UPDATE practice_sessions SET subjectFilterId = NULL, microthemeFilterId = NULL WHERE subjectFilterId IS NOT NULL OR microthemeFilterId IS NOT NULL")
    suspend fun clearAllPracticeSessionSubjectRefs(): Int

    @Query("SELECT * FROM question_microtheme_links")
    fun observeAllQuestionMicrothemeLinks(): Flow<List<QuestionMicrothemeCrossRef>>

    @Query("SELECT * FROM question_microtheme_links")
    suspend fun getAllQuestionMicrothemeLinksSync(): List<QuestionMicrothemeCrossRef>

    @Query("SELECT * FROM question_microtheme_links WHERE microthemeId = :microthemeId")
    suspend fun getLinksForMicrothemeSync(microthemeId: Long): List<QuestionMicrothemeCrossRef>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuestionMicrothemeLink(link: QuestionMicrothemeCrossRef)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuestionMicrothemeLinks(links: List<QuestionMicrothemeCrossRef>)

    @Query("DELETE FROM question_microtheme_links WHERE questionId = :questionId AND microthemeId = :microthemeId")
    suspend fun deleteQuestionMicrothemeLink(questionId: Long, microthemeId: Long)

    @Query("DELETE FROM question_microtheme_links WHERE microthemeId = :microthemeId")
    suspend fun deleteAllLinksForMicrotheme(microthemeId: Long)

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

    @Query("DELETE FROM pyq_import_reports")
    suspend fun deleteAllImportReports()

    @Query(
        """
        SELECT qml.microthemeId AS microthemeId,
               COUNT(DISTINCT qml.questionId) AS linkedCount,
               COUNT(DISTINCT CASE WHEN q.sourcePdfName IS NOT NULL AND q.sourcePdfName != '' THEN qml.questionId END) AS pdfLinkedCount,
               COUNT(DISTINCT CASE WHEN r.selectedOption != '' THEN r.questionId END) AS attemptedCount,
               COUNT(DISTINCT CASE WHEN r.isCorrect = 1 THEN r.questionId END) AS correctCount
        FROM question_microtheme_links qml
        LEFT JOIN user_question_responses r ON r.questionId = qml.questionId
        LEFT JOIN pyq_questions q ON q.id = qml.questionId
        GROUP BY qml.microthemeId
        """
    )
    fun observeMicrothemeStats(): Flow<List<MicrothemeStatsRow>>

    /**
     * Questions a practice session was run inside a specific microtheme for — a durable
     * trace of the question↔microtheme pairing used to restore links wiped by the old
     * REPLACE-on-edit bug (links themselves are gone, but the session scope survives).
     */
    @Query(
        """
        SELECT DISTINCT r.questionId AS questionId, s.microthemeFilterId AS microthemeId
        FROM user_question_responses r
        INNER JOIN practice_sessions s ON s.id = r.sessionId
        WHERE s.microthemeFilterId IS NOT NULL
        """
    )
    suspend fun getPracticeMicrothemeHints(): List<PracticeMicrothemeHint>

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

    @Delete
    suspend fun deleteSession(session: PracticeSessionEntity)

    @Query("DELETE FROM practice_sessions WHERE id IN (:ids)")
    suspend fun deleteSessionsByIds(ids: List<Long>)

    @Query("DELETE FROM practice_sessions")
    suspend fun deleteAllSessions()

    @Query("SELECT * FROM user_question_responses ORDER BY answeredAt DESC")
    fun observeAllResponses(): Flow<List<UserQuestionResponseEntity>>

    @Query("SELECT * FROM user_question_responses WHERE sessionId = :sessionId")
    suspend fun getResponsesForSession(sessionId: Long): List<UserQuestionResponseEntity>

    @Query("SELECT * FROM user_question_responses")
    suspend fun getAllResponsesSync(): List<UserQuestionResponseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResponses(responses: List<UserQuestionResponseEntity>)

    @Query("DELETE FROM user_question_responses")
    suspend fun deleteAllResponses()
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
    @Query("SELECT * FROM library_folders ORDER BY isHidden ASC, sortOrder ASC, isSystemDefault DESC, id ASC")
    fun observeFolders(): Flow<List<LibraryFolderEntity>>

    @Query("SELECT * FROM library_folders ORDER BY isHidden ASC, sortOrder ASC, isSystemDefault DESC, id ASC")
    suspend fun getAllFoldersSync(): List<LibraryFolderEntity>

    @Query("SELECT * FROM library_folders WHERE id = :id LIMIT 1")
    suspend fun getFolderByIdSync(id: Long): LibraryFolderEntity?

    @Query("SELECT COUNT(*) FROM library_folders")
    suspend fun getFolderCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: LibraryFolderEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFoldersIgnore(folders: List<LibraryFolderEntity>)

    @Delete
    suspend fun deleteFolder(folder: LibraryFolderEntity)

    @Query("SELECT * FROM library_files ORDER BY isFavorite DESC, createdAt DESC")
    fun observeAllFiles(): Flow<List<LibraryFileEntity>>

    @Query("SELECT * FROM library_files")
    suspend fun getAllFilesSync(): List<LibraryFileEntity>

    @Query("SELECT * FROM library_files WHERE id = :id LIMIT 1")
    suspend fun getFileByIdSync(id: Long): LibraryFileEntity?

    @Query("SELECT * FROM library_files WHERE folderId = :folderId")
    suspend fun getFilesInFolderSync(folderId: Long): List<LibraryFileEntity>

    @Query("UPDATE library_files SET folderId = :targetFolderId, updatedAt = :updatedAt WHERE folderId = :sourceFolderId")
    suspend fun reassignFilesToFolder(sourceFolderId: Long, targetFolderId: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE library_folders SET parentFolderId = :newParentFolderId WHERE parentFolderId = :oldParentFolderId")
    suspend fun reassignChildFoldersParent(oldParentFolderId: Long, newParentFolderId: Long?)

    @Query("SELECT COUNT(*) FROM library_files WHERE localFilePath = :path AND :path != ''")
    suspend fun countFilesByLocalPath(path: String): Int

    @Query("SELECT COUNT(*) FROM library_files WHERE thumbnailPath = :path AND :path != ''")
    suspend fun countFilesByThumbnailPath(path: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFile(file: LibraryFileEntity): Long

    @Delete
    suspend fun deleteFile(file: LibraryFileEntity)
}

@Dao
interface AnalyticsAndDashboardDao {
    @Query("SELECT * FROM capsules ORDER BY updatedAt DESC, id DESC")
    fun observeCapsules(): Flow<List<CapsuleEntity>>

    @Query("SELECT * FROM capsules")
    suspend fun getAllCapsulesSync(): List<CapsuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCapsule(capsule: CapsuleEntity): Long

    @Delete
    suspend fun deleteCapsule(capsule: CapsuleEntity)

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
interface QuestionAnnotationDao {
    @Query("SELECT * FROM question_annotations")
    fun observeAll(): Flow<List<QuestionAnnotationEntity>>

    @Query("SELECT * FROM question_annotations")
    suspend fun getAllSync(): List<QuestionAnnotationEntity>

    @Query("SELECT * FROM question_annotations WHERE questionId = :questionId")
    suspend fun get(questionId: Long): QuestionAnnotationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(annotation: QuestionAnnotationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(annotations: List<QuestionAnnotationEntity>)

    @Query("DELETE FROM question_annotations WHERE questionId = :questionId")
    suspend fun delete(questionId: Long)
}

@Dao
interface TaskBoardDao {
    @Query("SELECT * FROM task_columns ORDER BY sortOrder ASC, id ASC")
    fun observeColumns(): Flow<List<TaskColumnEntity>>

    @Query("SELECT * FROM task_columns ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllColumnsSync(): List<TaskColumnEntity>

    @Query("SELECT COUNT(*) FROM task_columns")
    suspend fun getColumnCount(): Int

    @Query("SELECT * FROM task_columns WHERE id = :columnId LIMIT 1")
    suspend fun getColumnByIdSync(columnId: Long): TaskColumnEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertColumn(column: TaskColumnEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertColumnsIgnore(columns: List<TaskColumnEntity>)

    @Delete
    suspend fun deleteColumn(column: TaskColumnEntity)

    @Query("DELETE FROM task_columns")
    suspend fun deleteAllColumns()

    @Query("SELECT * FROM task_cards ORDER BY columnId ASC, sortOrder ASC, id ASC")
    fun observeCards(): Flow<List<TaskCardEntity>>

    @Query("SELECT * FROM task_cards")
    suspend fun getAllCardsSync(): List<TaskCardEntity>

    @Query("SELECT * FROM task_cards WHERE columnId = :columnId ORDER BY sortOrder ASC, id ASC")
    suspend fun getCardsForColumnSync(columnId: Long): List<TaskCardEntity>

    @Query("SELECT * FROM task_cards WHERE id = :cardId LIMIT 1")
    suspend fun getCardByIdSync(cardId: Long): TaskCardEntity?

    @Query("SELECT COUNT(*) FROM task_cards")
    suspend fun getCardCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCard(card: TaskCardEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCards(cards: List<TaskCardEntity>)

    @Delete
    suspend fun deleteCard(card: TaskCardEntity)

    @Query("DELETE FROM task_cards WHERE id = :cardId")
    suspend fun deleteCardById(cardId: Long)

    @Query("DELETE FROM task_cards WHERE columnId = :columnId")
    suspend fun deleteCardsForColumn(columnId: Long)

    @Query("DELETE FROM task_cards")
    suspend fun deleteAllCards()
}
