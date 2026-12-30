package com.example.data.backup

import com.example.data.db.CapsuleEntity
import com.example.data.db.CurrentAffairsEntity
import com.example.data.db.DashboardTileConfigEntity
import com.example.data.db.ExamEntity
import com.example.data.db.FlashcardDeckEntity
import com.example.data.db.FlashcardEntity
import com.example.data.db.FlashcardReviewHistoryEntity
import com.example.data.db.ImportJobEntity
import com.example.data.db.LibraryFileEntity
import com.example.data.db.LibraryFolderEntity
import com.example.data.db.MainsAnswerEntity
import com.example.data.db.MicrothemeEntity
import com.example.data.db.NotebookEntity
import com.example.data.db.NotebookPageEntity
import com.example.data.db.QuestionAnnotationEntity
import com.example.data.db.OmrSheetEntity
import com.example.data.db.PracticeSessionEntity
import com.example.data.db.PyqImportReportEntity
import com.example.data.db.PyqLinkEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.StudyTaskEntity
import com.example.data.db.StudyTimeLogEntity
import com.example.data.db.SubjectEntity
import com.example.data.db.TaskCardEntity
import com.example.data.db.TaskColumnEntity
import com.example.data.db.TargetExamEntity
import com.example.data.db.UserQuestionResponseEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Legacy topic row from a pre-v16 backup. The topic system is gone: these rows are
 * kept only to keep old backups decodable and are merged into the matching microtheme
 * (or a fresh custom one) when a restore happens. Extra unknown keys are ignored.
 */
@Serializable
data class LegacyTopicEntry(
    val id: Long = 0,
    val subjectId: Long = 0,
    val name: String = "",
    val notes: String = ""
)

/** Legacy subtopic row from a pre-v16 backup (folded into the microtheme's notes). */
@Serializable
data class LegacySubtopicEntry(
    val id: Long = 0,
    val topicId: Long = 0,
    val name: String = "",
    val notes: String = ""
)

@Serializable
data class UpscFullBackup(
    val backupVersion: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val exams: List<ExamEntity> = emptyList(),
    val subjects: List<SubjectEntity> = emptyList(),
    val topics: List<LegacyTopicEntry> = emptyList(),
    val subtopics: List<LegacySubtopicEntry> = emptyList(),
    val microthemes: List<MicrothemeEntity> = emptyList(),
    val pyqQuestions: List<PyqQuestionEntity> = emptyList(),
    val questionMicrothemeLinks: List<QuestionMicrothemeCrossRef> = emptyList(),
    val pyqLinks: List<PyqLinkEntity> = emptyList(),
    val flashcardDecks: List<FlashcardDeckEntity> = emptyList(),
    val flashcards: List<FlashcardEntity> = emptyList(),
    val flashcardReviewHistory: List<FlashcardReviewHistoryEntity> = emptyList(),
    val studyTasks: List<StudyTaskEntity> = emptyList(),
    val targetExams: List<TargetExamEntity> = emptyList(),
    val practiceSessions: List<PracticeSessionEntity> = emptyList(),
    val userResponses: List<UserQuestionResponseEntity> = emptyList(),
    val mainsAnswers: List<MainsAnswerEntity> = emptyList(),
    val currentAffairs: List<CurrentAffairsEntity> = emptyList(),
    val libraryFolders: List<LibraryFolderEntity> = emptyList(),
    val libraryFiles: List<LibraryFileEntity> = emptyList(),
    val studyTimeLogs: List<StudyTimeLogEntity> = emptyList(),
    val capsules: List<CapsuleEntity> = emptyList(),
    val pyqImportReports: List<PyqImportReportEntity> = emptyList(),
    val dashboardTiles: List<DashboardTileConfigEntity> = emptyList(),
    val omrSheets: List<OmrSheetEntity> = emptyList(),
    val importJobs: List<ImportJobEntity> = emptyList(),
    // v2 additions (older JSON backups decode with defaults)
    val questionAnnotations: List<QuestionAnnotationEntity> = emptyList(),
    val notebooks: List<NotebookEntity> = emptyList(),
    val notebookPages: List<NotebookPageEntity> = emptyList(),
    // v3 additions: the 3D task board (steps + 3D cards). Old backups decode these
    // as empty lists and the repository re-seeds the four default steps.
    val taskColumns: List<TaskColumnEntity> = emptyList(),
    val taskCards: List<TaskCardEntity> = emptyList(),
    // The user's own Gemini API key (optional). It rides along inside the
    // backup ZIP / JSON so a Drive or clone restore on a fresh install
    // brings it back. Older backups without this field decode as "" and
    // leave the currently saved key untouched.
    val geminiApiKey: String = "",
    // Seed subject ids the user deliberately deleted before this backup, so a
    // restore (incl. the startup seed backfill that follows it) does not
    // resurrect them. Older backups decode as "" and change nothing.
    val deletedBundledSubjectIdsCsv: String = "",
    // User-added exam years (Syllabus screen), kept so a restore on a fresh
    // install brings back every year filter entry. Older backups decode as ""
    // and leave the currently saved years untouched.
    val customExamYearsCsv: String = ""
)

object BackupJsonCodec {
    val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(backup: UpscFullBackup): String = json.encodeToString(UpscFullBackup.serializer(), backup)

    fun decode(rawJson: String): UpscFullBackup = json.decodeFromString(UpscFullBackup.serializer(), rawJson)
}
