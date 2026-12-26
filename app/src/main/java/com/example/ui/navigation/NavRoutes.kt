package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable object HomeRoute

@Serializable object SyllabusRoute

@Serializable data class SubjectDetailRoute(val subjectId: Long)

@Serializable data class MicrothemeListRoute(val subjectId: Long = -1L)

@Serializable data class MicrothemeDetailRoute(val microthemeId: Long)

@Serializable object FlashcardsRoute

@Serializable data class FlashcardStudyRoute(val deckId: Long)

@Serializable object PyqHubRoute

@Serializable data class PyqBankRoute(val preset: String = "LIST") // LIST | PAPERS | MISTAKES

@Serializable data class PyqDetailRoute(val questionId: Long)

@Serializable data class PyqPracticeRoute(
    val subjectId: Long = -1L,
    val microthemeId: Long = -1L,
    val year: Int = -1,
    val filterMode: String = "ALL", // ALL, UNATTEMPTED, INCORRECT, BOOKMARKED, NEEDS_REVIEW
    val practiceTab: String = "MIX", // MIX, YEAR, SUBJECT
    val paper: String = "",
    val examId: Long = -1L
)

@Serializable object PyqImportRoute

@Serializable object LinkedPyqsRoute


@Serializable data class OmrSheetRoute(val sheetId: Long = -1L)

@Serializable data class PlannerRoute(val tab: Int = 0) // 0 Calendar | 1 Box Planning | 2 Revisions


@Serializable object MainsRoute

@Serializable data class NotesRoute(val tab: Int = 0) // 0 CurrentAffairs | 1 Capsules

@Serializable object LibraryRoute

@Serializable object AnalyticsRoute

@Serializable object SettingsRoute

@Serializable object MoreHubRoute





@Serializable object FocusTimerRoute


@Serializable object NotebookHubRoute

@Serializable object NotebookSearchRoute

@Serializable object NotebookSettingsRoute

@Serializable data class NotebookDetailRoute(val notebookId: Long)

@Serializable data class NotebookPageRoute(val pageId: Long)

@Serializable object MindMapRoute


@Serializable object PyqMicrothemeAnalysisRoute

@Serializable data class CatalogManagerRoute(val initialTab: Int = 0)

@Serializable data class MainsEvaluatorRoute(
    val paper: String = "GS2",
    val question: String = "",
    val topic: String = "",
    val maxMarks: Double = 15.0,
    val wordLimit: Int = 250,
    val answer: String = "",
    val parentEvalId: String = "",
    val pyqId: String = "",
    val tab: String = "EVAL" // EVAL | HISTORY (merged evaluator + history screen)
)

@Serializable data class MainsResultRoute(val evalId: String)


@Serializable object MainsPyqRoute

@Serializable object MainsMockTestRoute

@Serializable object SmartNotesRoute

@Serializable object DocumentTranslatorRoute

