package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable object HomeRoute

@Serializable object SyllabusRoute

/**
 * વિષય → ટોપિક → માઇક્રોથીમ → પ્રશ્નો: a subject opens its topic list; a topic opens the
 * microthemes filed under it ([SubjectDetailRoute.topicId] = -1 means the whole subject).
 */
@Serializable data class SubjectTopicsRoute(val subjectId: Long)

@Serializable data class SubjectDetailRoute(val subjectId: Long, val topicId: Long = -1L)

@Serializable data class MicrothemeListRoute(val subjectId: Long = -1L)

@Serializable data class MicrothemeDetailRoute(val microthemeId: Long)

@Serializable object FlashcardsRoute

@Serializable data class FlashcardStudyRoute(val deckId: Long)

@Serializable object PyqHubRoute

@Serializable object PyqBankRoute

@Serializable data class PyqDetailRoute(val questionId: Long)

@Serializable data class PyqPracticeRoute(
    val subjectId: Long = -1L,
    val microthemeId: Long = -1L,
    /** Comma separated microtheme ids — a topic practises exactly its own microthemes. */
    val microthemeIdsCsv: String = "",
    /** The topic whose microthemes are being practised (for the header / session title). */
    val topicId: Long = -1L,
    val year: Int = -1,
    val filterMode: String = "ALL", // ALL, UNATTEMPTED, INCORRECT, BOOKMARKED, NEEDS_REVIEW
    val practiceTab: String = "MIX", // MIX, YEAR, SUBJECT
    val paper: String = "",
    val examId: Long = -1L
)

@Serializable object PyqImportRoute

@Serializable object LinkedPyqsRoute

@Serializable object McqTestRoute

@Serializable data class OmrSheetRoute(val sheetId: Long = -1L)

@Serializable object PlannerRoute

@Serializable object RevisionScheduleRoute

@Serializable object MainsRoute

@Serializable object CurrentAffairsRoute

@Serializable object LibraryRoute

@Serializable object AnalyticsRoute

@Serializable object SettingsRoute

@Serializable object MoreHubRoute

@Serializable object CapsulesRoute

@Serializable object PreviousPapersRoute

@Serializable object SubjectQuizzesRoute

@Serializable object ProfileRoute

@Serializable object FocusTimerRoute

@Serializable object MistakeNotebookRoute

@Serializable object NotebookHubRoute

@Serializable object NotebookSearchRoute

@Serializable object NotebookSettingsRoute

@Serializable data class NotebookDetailRoute(val notebookId: Long)

@Serializable data class NotebookPageRoute(val pageId: Long)

/** 3D ટાસ્ક બોર્ડ (task board) — replaced the old live 3D mind map. */
@Serializable object TaskBoardRoute

@Serializable object StudyPlanningRoute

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
    val pyqId: String = ""
)

@Serializable data class MainsResultRoute(val evalId: String)

@Serializable object MainsHistoryRoute

@Serializable object MainsPyqRoute

@Serializable object MainsMockTestRoute

@Serializable object SmartNotesRoute

@Serializable object DocumentTranslatorRoute

