package com.example.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "exams")
data class ExamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val shortCode: String = "",
    val description: String = "",
    val examDateIso: String = "",
    val colorHex: String = "#9255F5",
    val sortOrder: Int = 0,
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "subjects",
    indices = [Index("examId")]
)
data class SubjectEntity(
    @PrimaryKey val id: Long,
    val name: String,
    val gujaratiName: String,
    val paperTag: String,
    val colorHex: String,
    val sortOrder: Int,
    val isCustom: Boolean = false,
    val expectedMicrothemesCount: Int = 0,
    val expectedHistoricalQsCount: Int = 0,
    val examId: Long? = null,
    val englishAlias: String = ""
) {
    fun matchesSearch(query: String): Boolean {
        val q = query.trim()
        if (q.isBlank()) return true
        return name.contains(q, ignoreCase = true) ||
            gujaratiName.contains(q, ignoreCase = true) ||
            englishAlias.contains(q, ignoreCase = true) ||
            paperTag.contains(q, ignoreCase = true)
    }
}

/**
 * A level between a [SubjectEntity] and its [MicrothemeEntity]s — the app's tree is
 *
 *     વિષય (subject) → ટોપિક (topic) → માઇક્રોથીમ (microtheme) → પ્રશ્નો (questions)
 *
 * and both stages keep their own rows in this one table, exactly like subjects and
 * microthemes: a Prelims topic id is below [com.example.data.db.MAINS_SYLLABUS_ID_BASE], its
 * Mains copy is the same id + that base. Deleting a topic must never delete the microthemes
 * inside it, so the link lives on the microtheme ([MicrothemeEntity.topicId]) and is cleared
 * by the repository when the topic goes — hence no foreign key here.
 */
@Serializable
@Entity(
    tableName = "topics",
    indices = [Index("subjectId")]
)
data class TopicEntity(
    @PrimaryKey val id: Long,
    val subjectId: Long,
    val name: String,
    val sortOrder: Int,
    val isCustom: Boolean = false,
    val englishAlias: String = ""
) {
    fun matchesSearch(query: String): Boolean {
        val q = query.trim()
        if (q.isBlank()) return true
        return name.contains(q, ignoreCase = true) || englishAlias.contains(q, ignoreCase = true)
    }
}

@Serializable
@Entity(
    tableName = "microthemes",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("subjectId"), Index("topicId")]
)
data class MicrothemeEntity(
    @PrimaryKey val id: Long,
    val subjectId: Long,
    val srNo: Int,
    val name: String,
    val historicalQuestionCount: Int,
    val notes: String = "",
    val isBookmarked: Boolean = false,
    val isMastered: Boolean = false,
    val isCustom: Boolean = false,
    val englishAlias: String = "",
    /** The [TopicEntity] this microtheme sits under; null = directly under the subject. */
    val topicId: Long? = null
) {
    fun matchesSearch(query: String): Boolean {
        val q = query.trim()
        if (q.isBlank()) return true
        return name.contains(q, ignoreCase = true) ||
            englishAlias.contains(q, ignoreCase = true) ||
            notes.contains(q, ignoreCase = true)
    }
}

/**
 * Manual override values stored in [PyqQuestionEntity.duplicateOverride] for the
 * PYQ bank's "🔁 ફક્ત ડુપ્લિકેટ" view — the user can force a question into or out of
 * the duplicate set, independent of the automatic text matching.
 */
object PyqDuplicateOverride {
    /** Decide from the normalized question text only (the default). */
    const val AUTO = 0

    /** Always show in the duplicate-only view. */
    const val FORCE_IN = 1

    /** Never show in the duplicate-only view. */
    const val FORCE_OUT = 2
}

@Serializable
@Entity(
    tableName = "pyq_questions",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index("subjectId"),
        Index("examYear"),
        Index("examId"),
        Index(value = ["contentHash"], unique = true)
    ]
)
data class PyqQuestionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val questionText: String,
    val optionA: String,
    val optionB: String,
    val optionC: String,
    val optionD: String,
    val correctOption: String = "", // "A", "B", "C", "D", or "" if no official key
    val explanation: String = "",
    val examYear: Int = 0,
    val subjectId: Long? = null,
    val sourcePdfName: String = "",
    val sourcePageNumber: Int = 0,
    val verificationStatus: String = "NOT_VERIFIED", // VERIFIED, NEEDS_REVIEW, NOT_VERIFIED
    val isBookmarked: Boolean = false,
    val needsReview: Boolean = false,
    val personalNotes: String = "",
    val contentHash: String,
    val createdAt: Long = System.currentTimeMillis(),
    // v3 Multilingual & Source Fidelity Fields
    val examName: String = "UPSC",
    val paper: String = "",
    val topicName: String = "",
    val questionType: String = "MCQ", // one of the 13 "UPSC Prelims MCQ Types" codes (see OfflineQuestionType)
    val originalLanguage: String = "AUTO", // GU, EN, HI, MIXED
    val originalText: String = "",
    @ColumnInfo(name = "translatedText")
    val alternateText: String = "",
    @ColumnInfo(name = "aiSuggestedOption")
    val legacyMetadata: String = "",
    val officialKeyReference: String = "",
    val sourceBook: String = "",
    val sourceChapter: String = "",
    val imagePathsJson: String = "[]",
    val editHistoryJson: String = "[]",
    // v5 Offline PYQ Import Center Fields
    val examCategory: String = "UPSC", // UPSC, GPSC, OTHER
    val statementsJson: String = "[]",
    val extraOptionsJson: String = "[]",
    val additionalNotes: String = "",
    // v6 Unified Exam Relation
    val examId: Long? = null,
    // v7 Rich Media (Per-section Photo + Size + Replace-Text mode)
    val richMediaJson: String = "{}",
    // v14: how to approach/solve the question (user-picked or self-added label)
    val solutionMethod: String = "",
    // v15: manual override for the "🔁 ફક્ત ડુપ્લિકેટ" view.
    // 0 = automatic (text match decides), 1 = forced IN, 2 = forced OUT.
    val duplicateOverride: Int = 0,
    // v16: Prelims or Mains. Mains questions live in this same bank with stage = "MAINS".
    val stage: String = "PRELIMS",
    // v20: પ્રશ્નનું સ્વરૂપ — "STATIC" (સિદ્ધાંત/તથ્ય આધારિત) કે "MIX" (કરંટ-લિંક્ડ).
    // ખાલી = હજી અનિશ્ચિત; એવા પ્રશ્નો કોઈ પણ કોષ્ટકમાં સ્થિર/મિક્સ તરીકે ગણાતા નથી.
    val questionNature: String = "",
    // v22: [ટ્રીક] કી-વર્ડ નોંધ — JSON list of TrickTag (see data/tricks/TrickKeywords.kt).
    // ખાલી = કોઈ કી-વર્ડ મેન્યુઅલ નોંધાયો નથી (લખાણમાંથી ઓટો-શોધ અલગથી ચાલે છે).
    val trickTagsJson: String = "[]"
)

/**
 * Per-question practice annotations (highlights, pen strokes, photos) shown in
 * the post-answer review state and persisted across attempts.
 */
@Serializable
@Entity(
    tableName = "question_annotations",
    foreignKeys = [
        ForeignKey(
            entity = PyqQuestionEntity::class,
            parentColumns = ["id"],
            childColumns = ["questionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("questionId")]
)
data class QuestionAnnotationEntity(
    @PrimaryKey val questionId: Long,
    /** [{"b":"Q"|"EXP"|"OPT_A","s":<sentence>,"c":"#RRGGBB"}] */
    val highlightsJson: String = "[]",
    /** [{"b":"Q","c":"#RRGGBB","p":[x,y,… normalized]}] */
    val strokesJson: String = "[]",
    /** Absolute paths of app-private annotation photos. */
    val photosJson: String = "[]",
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "question_microtheme_links",
    primaryKeys = ["questionId", "microthemeId"],
    foreignKeys = [
        ForeignKey(
            entity = PyqQuestionEntity::class,
            parentColumns = ["id"],
            childColumns = ["questionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MicrothemeEntity::class,
            parentColumns = ["id"],
            childColumns = ["microthemeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("questionId"), Index("microthemeId")]
)
data class QuestionMicrothemeCrossRef(
    val questionId: Long,
    val microthemeId: Long
)

@Serializable
@Entity(
    tableName = "pyq_links",
    foreignKeys = [
        ForeignKey(
            entity = PyqQuestionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sourceQuestionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PyqQuestionEntity::class,
            parentColumns = ["id"],
            childColumns = ["targetQuestionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("sourceQuestionId"),
        Index("targetQuestionId"),
        Index(value = ["sourceQuestionId", "targetQuestionId"], unique = true)
    ]
)
data class PyqLinkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceQuestionId: Long,
    val targetQuestionId: Long,
    val relationshipType: String = "Concept Repeat",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "flashcard_decks",
    indices = [Index("subjectId"), Index("microthemeId")]
)
data class FlashcardDeckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val subjectId: Long? = null,
    val microthemeId: Long? = null,
    val boxColorHex: String = "#7438D1",
    val cardColorHex: String = "#9255F5",
    val fontSizeSp: Int = 16,
    val showTableSurface: Boolean = false,
    val dailyTarget: Int = 25,
    val createdAt: Long = System.currentTimeMillis(),
    // v3 Smart Deck Fields
    val examYear: Int = 0,
    val categoryType: String = "CUSTOM", // SUBJECT, TOPIC, MICROTHEME, YEAR, IMPORTED, CUSTOM
    val isImportedDeck: Boolean = false
)

@Serializable
@Entity(
    tableName = "flashcards",
    foreignKeys = [
        ForeignKey(
            entity = FlashcardDeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deckId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("deckId"), Index("subjectId"), Index("microthemeId"), Index("nextReviewEpochDay")]
)
data class FlashcardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deckId: Long,
    val subjectId: Long? = null,
    val microthemeId: Long? = null,
    val frontText: String,
    val backText: String,
    val notes: String = "",
    val frontImageUri: String = "",
    val backImageUri: String = "",
    val leitnerBox: Int = 1, // 1..5
    val status: String = "NEW", // NEW, KNOWN, NEED_PRACTICE, DIFFICULT
    val isImportant: Boolean = false,
    val intervalDays: Int = 1,
    val nextReviewEpochDay: Long = 0L,
    val lastReviewedAt: Long = 0L,
    val reviewCount: Int = 0,
    val correctCount: Int = 0,
    // v3 Smart Flashcard Import Fields
    val cardType: String = "QA",
    val examYear: Int = 0,
    val originalText: String = "",
    val shortRevisionText: String = "",
    @ColumnInfo(name = "aiExplanation")
    val legacyDetail: String = "",
    val sourceLanguage: String = "AUTO",
    val outputLanguage: String = "ORIGINAL",
    val sourceFileName: String = "",
    val sourcePageNumber: Int = 0,
    val extractionMode: String = "MANUAL",
    val isVerifiedBySource: Boolean = true,
    val extraImageUrisJson: String = "[]",
    val linkedDeckIdsCsv: String = "",
    val isForgotten: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "flashcard_review_history",
    foreignKeys = [
        ForeignKey(
            entity = FlashcardEntity::class,
            parentColumns = ["id"],
            childColumns = ["cardId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("cardId"), Index("deckId")]
)
data class FlashcardReviewHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cardId: Long,
    val deckId: Long,
    val previousBox: Int,
    val newBox: Int,
    val outcome: String, // KNOWN, NEED_PRACTICE, DIFFICULT
    val reviewedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "study_tasks",
    indices = [Index("dateIso"), Index("subjectId"), Index("isRevision")]
)
data class StudyTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val subjectId: Long? = null,
    val microthemeId: Long? = null,
    val dateIso: String, // YYYY-MM-DD
    val startTimeMinutes: Int, // 0..1439
    val durationMinutes: Int = 60,
    val priority: String = "NORMAL", // NORMAL, IMPORTANT
    val isCompleted: Boolean = false,
    val isRevision: Boolean = false,
    val revisionStageDay: Int? = null, // 1, 3, 7, 15, 30
    val parentTopicOrTaskId: Long? = null,
    val allowOverlap: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "target_exams")
data class TargetExamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val examDateIso: String, // YYYY-MM-DD
    val targetNotes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "practice_sessions")
data class PracticeSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val mode: String, // PYQ_PRACTICE, MCQ_TEST
    val subjectFilterId: Long? = null,
    val microthemeFilterId: Long? = null,
    val yearFilter: Int? = null,
    val totalQuestions: Int,
    val attemptedCount: Int,
    val correctCount: Int,
    val incorrectCount: Int,
    val marksObtained: Double,
    val maxMarks: Double,
    val accuracyPercent: Double,
    val durationSeconds: Long,
    val startedAt: Long,
    val completedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "user_question_responses",
    foreignKeys = [
        ForeignKey(
            entity = PracticeSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PyqQuestionEntity::class,
            parentColumns = ["id"],
            childColumns = ["questionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId"), Index("questionId")]
)
data class UserQuestionResponseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val questionId: Long,
    val selectedOption: String = "", // A, B, C, D, or ""
    val isCorrect: Boolean = false,
    val markedForReview: Boolean = false,
    val answeredAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "mains_answers",
    indices = [Index("paperType"), Index("subjectId"), Index("writingDateIso")]
)
data class MainsAnswerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val paperType: String, // GS1, GS2, GS3, GS4, ESSAY, OPTIONAL
    val questionPrompt: String,
    val answerBody: String,
    val wordCount: Int,
    val writingDateIso: String,
    val timeSpentMinutes: Int = 0,
    val subjectId: Long? = null,
    val linkedPyqId: Long? = null,
    val selfScoreNote: String = "",
    val fatal5NotesJson: String = "",
    val personalNotes: String = "",
    val isDraft: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "capsules",
    indices = [Index("subjectId"), Index("isRead"), Index("updatedAt")]
)
data class CapsuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val summary: String = "",
    val content: String,
    val subjectId: Long? = null,
    val isPremium: Boolean = false,
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "current_affairs",
    indices = [Index("dateIso"), Index("subjectId"), Index("microthemeId")]
)
data class CurrentAffairsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String,
    val dateIso: String,
    val source: String = "",
    val subjectId: Long? = null,
    val microthemeId: Long? = null,
    val linkedPyqId: Long? = null,
    val isBookmarked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "library_folders",
    foreignKeys = [
        ForeignKey(
            entity = LibraryFolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["parentFolderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("parentFolderId")]
)
data class LibraryFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val parentFolderId: Long? = null,
    val subjectId: Long? = null,
    val isSystemDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val sortOrder: Int = 0,
    val isHidden: Boolean = false,
    val categoryGroup: String = "STUDY",
    val description: String = ""
)

@Serializable
@Entity(
    tableName = "library_files",
    foreignKeys = [
        ForeignKey(
            entity = LibraryFolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("folderId"), Index("subjectId")]
)
data class LibraryFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val folderId: Long,
    val title: String,
    val fileType: String, // PDF, IMAGE, NOTE
    val uriString: String = "",
    val noteContent: String = "",
    val subjectId: Long? = null,
    val microthemeId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val localFilePath: String = "",
    val thumbnailPath: String = "",
    val fileSizeBytes: Long = 0L,
    val pageCount: Int = 0,
    val isFavorite: Boolean = false,
    val contentHash: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "study_time_logs",
    indices = [Index("dateIso"), Index("subjectId")]
)
data class StudyTimeLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateIso: String,
    val subjectId: Long? = null,
    val activityType: String, // STUDY, PYQ, FLASHCARD, MAINS, REVISION
    val durationMinutes: Int,
    val loggedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "pyq_import_reports")
data class PyqImportReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourcePdfName: String,
    val totalDetected: Int,
    val successfullyExtracted: Int,
    val requiringReview: Int,
    val failedPagesCsv: String,
    val duplicateCount: Int,
    val importedCount: Int,
    val importedAt: Long = System.currentTimeMillis(),
    val importTarget: String = "PYQ", // PYQ or FLASHCARD
    val extractionMode: String = "AUTO" // OCR, WITHOUT_OCR, AUTO
)

@Serializable
@Entity(tableName = "import_jobs")
data class ImportJobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val importTarget: String, // PYQ or PYQ_OFFLINE
    val extractionMode: String, // PDF_TEXT, BULK_TEXT, STRUCTURED_TEXT
    val inputLanguage: String = "AUTO",
    val outputLanguage: String = "ORIGINAL",
    val sourceSummary: String = "",
    val sourceDescriptorsJson: String = "[]",
    val pageRangeStart: Int = 1,
    val pageRangeEnd: Int = 0,
    val totalPages: Int = 0,
    val completedPages: Int = 0,
    val status: String = "PAUSED", // RUNNING, PAUSED, COMPLETED, CANCELLED, FAILED
    val stagedPreviewJson: String = "[]",
    val errorMessage: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "dashboard_tiles")
data class DashboardTileConfigEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tileKey: String,
    val title: String,
    val subtitle: String,
    val routeKey: String,
    val sortOrder: Int,
    val isVisible: Boolean = true,
    val isCustom: Boolean = false,
    val accentColorHex: String = "#9255F5",
    /** Web link for a shortcut tile ("" = none). Tapping the tile opens it; 🔗 copies it. */
    val linkUrl: String = ""
)

@Serializable
@Entity(
    tableName = "omr_sheets",
    indices = [Index("createdAt"), Index("status")]
)
data class OmrSheetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val subjectId: Long? = null,
    val startQuestionNumber: Int = 1,
    val questionCount: Int = 100,
    val includeOptionE: Boolean = false,
    val treatEAsUnattempted: Boolean = true,
    val timerEnabled: Boolean = true,
    val durationMinutes: Int = 120,
    val elapsedSeconds: Long = 0L,
    val marksPerCorrect: Double = 2.0,
    val negativeMarksPerWrong: Double = 0.6667,
    val lockSelectionMode: Boolean = false,
    val responsesJson: String = "{}",
    val answerKeyJson: String = "{}",
    val flaggedQuestionsJson: String = "[]",
    val status: String = "IN_PROGRESS",
    val correctCount: Int = 0,
    val incorrectCount: Int = 0,
    val unattemptedCount: Int = 0,
    val marksObtained: Double = 0.0,
    val maxMarks: Double = 0.0,
    val accuracyPercent: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    // Optional question-paper PDF attached for practice (v21). The file lives in
    // app-private storage; [pdfAnnotationsJson] holds PdfInkStrokes (page-tagged
    // pen/highlighter strokes) drawn over it during/after practice.
    val pdfFilePath: String = "",
    val pdfName: String = "",
    val pdfPageCount: Int = 0,
    val pdfLastPage: Int = 0,
    val pdfAnnotationsJson: String = "[]",
    // Universal PDF exam extras (v25): printed question# → 0-based PDF page
    // mapping (auto-detected and/or manually edited), the reader zoom the
    // student left the page at, and when this attempt was first started.
    // All defaulted so pre-v25 sheets behave exactly as before.
    val pdfQuestionPageMapJson: String = "{}",
    val pdfZoomLevel: Float = 1f,
    val pdfExamStartedAt: Long = 0L,
    // Questions the student marked as skipped/dropped (છોડેલ) during the
    // attempt — distinct from bookmarks/flags and from answered bubbles.
    // A dropped question simply stays unattempted; v26, defaulted empty.
    val droppedQuestionsJson: String = "[]"
)

// ---------------------------------------------------------------------------
// 3D Task Board (v23) — kanban steps + task cards that replace the old mind map.
// ---------------------------------------------------------------------------

/**
 * One vertical step of the 3D task board. The four shipped defaults (TO-DO, PROGRESS,
 * DONE, BLOCKER) are marked [isSystem] so the reset action can bring them back; users can
 * add any number of extra steps with their own name and accent colour.
 */
@Serializable
@Entity(
    tableName = "task_columns",
    indices = [Index("sortOrder")]
)
data class TaskColumnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val accentColorHex: String = "#9255F5",
    val sortOrder: Int = 0,
    val isSystem: Boolean = false,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * A draggable 3D card on the board. [colorHex] is the card's own body colour (every card may
 * differ), [sortOrder] is its position inside [columnId], and [subtasksJson] holds a JSON array
 * of [com.example.data.taskboard.TaskSubtask] check-items.
 */
@Serializable
@Entity(
    tableName = "task_cards",
    indices = [Index("columnId"), Index("subjectId"), Index("dueDateIso")]
)
data class TaskCardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val columnId: Long,
    val title: String,
    val notes: String = "",
    val tag: String = "", // "MATH", "GS2 • Paper 1" — the small chip on the card face
    val colorHex: String = "#9255F5",
    val subjectId: Long? = null,
    val dueDateIso: String? = null, // YYYY-MM-DD
    val dueTimeMinutes: Int = -1, // 0..1439, -1 = no time set
    val priority: String = "NORMAL", // LOW, NORMAL, HIGH, URGENT
    val progressPercent: Int = 0, // 0..100
    val subtasksJson: String = "[]",
    val isPinned: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
)

