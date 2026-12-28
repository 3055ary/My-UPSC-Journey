package com.example.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.DashboardTileConfigEntity
import com.example.data.db.ExamEntity
import com.example.data.db.FlashcardEntity
import com.example.data.db.MicrothemeEntity
import com.example.data.db.MicrothemeStatsRow
import com.example.data.db.PracticeSessionEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.hasQuestionMediaOrText
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.StudyTaskEntity
import com.example.data.db.StudyTimeLogEntity
import com.example.data.db.SubjectEntity
import com.example.data.db.TopicEntity
import com.example.data.db.TargetExamEntity
import com.example.data.diagnostics.StartupTimings
import com.example.data.preferences.UserPreferences
import com.example.data.repository.AppRepository
import com.example.data.seed.MicrothemeSeedData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeSyllabusUiState(
    val preferences: UserPreferences = UserPreferences(),
    val exams: List<ExamEntity> = emptyList(),
    val subjects: List<SubjectEntity> = emptyList(),
    /** Topics of the Prelims stage: વિષય → ટોપિક → માઇક્રોથીમ. */
    val topics: List<TopicEntity> = emptyList(),
    val microthemes: List<MicrothemeEntity> = emptyList(),
    /** Mains copies; shown only when the Mains stage is part of the active scope. */
    val mainsSubjects: List<SubjectEntity> = emptyList(),
    /** Mains copies of the topics (ids >= MAINS_SYLLABUS_ID_BASE). */
    val mainsTopics: List<TopicEntity> = emptyList(),
    val mainsMicrothemes: List<MicrothemeEntity> = emptyList(),
    val microthemeStats: Map<Long, MicrothemeStatsRow> = emptyMap(),
    val pyqQuestions: List<PyqQuestionEntity> = emptyList(),
    val questionMicrothemeLinks: List<QuestionMicrothemeCrossRef> = emptyList(),
    val tasks: List<StudyTaskEntity> = emptyList(),
    val targetExams: List<TargetExamEntity> = emptyList(),
    val flashcards: List<FlashcardEntity> = emptyList(),
    val practiceSessions: List<PracticeSessionEntity> = emptyList(),
    val studyTimeLogs: List<StudyTimeLogEntity> = emptyList(),
    val dashboardTiles: List<DashboardTileConfigEntity> = emptyList()
)

class HomeAndSyllabusViewModel(
    private val repository: AppRepository
) : ViewModel() {

    private val baseFlow = combine(
        repository.preferencesFlow,
        repository.subjectsFlow,
        repository.microthemesFlow
    ) { prefs, subjects, microthemes ->
        SubjectsGroup(prefs, subjects, microthemes)
    }

    /**
     * Small tables the dashboard renders directly: today's tasks, target exams, flashcards,
     * practice-session reports, study-time minutes and dashboard tiles. A few hundred light
     * rows, always available within milliseconds.
     */
    private val planFlow = combine(
        combine(repository.tasksFlow, repository.targetExamsFlow) { tasks, targets -> tasks to targets },
        combine(repository.cardsFlow, repository.practiceSessionsFlow) { cards, sessions -> cards to sessions },
        combine(repository.studyTimeLogsFlow, repository.dashboardTilesFlow) { logs, tiles -> logs to tiles }
    ) { (tasks, targets), (cards, sessions), (logs, tiles) ->
        HomePlanGroup(tasks, targets, cards, sessions, logs, tiles)
    }

    /**
     * The heavy half of the dashboard state: the paged 900+ row question bank, one link row per
     * question/microtheme pair, and the two aggregate tables.
     *
     * The home screen never renders those rows — it only shows the counts derived from them —
     * and the outer [uiState] combine cannot emit until *every* upstream has emitted at least
     * once. That made the whole dashboard (greeting, subjects, today's tasks, study timer) wait
     * behind the slowest read in the app. This group therefore starts with an empty placeholder
     * and drops the real rows in as soon as they arrive: nothing is faked, the placeholder
     * carries no rows, and every other screen that does render questions simply re-composes a
     * moment later.
     */
    private val bankFlow = combine(
        repository.pyqQuestionsFlow,
        repository.questionMicrothemeLinksFlow,
        repository.microthemeStatsFlow
    ) { pyqs, links, mStats ->
        HomeBankGroup(pyqs, links, mStats)
    }.onStart { emit(HomeBankGroup(emptyList(), emptyList(), emptyList())) }

    /**
     * Mains copies of the shared catalogue (see MAINS_SYLLABUS_ID_BASE), plus the topic level of
     * both stages: વિષય → ટોપિક → માઇક્રોથીમ.
     */
    private val mainsCatalogFlow = combine(
        combine(repository.mainsSubjectsFlow, repository.mainsMicrothemesFlow) { subjects, microthemes ->
            subjects to microthemes
        },
        combine(repository.topicsFlow, repository.mainsTopicsFlow) { topics, mainsTopics ->
            topics to mainsTopics
        }
    ) { mains, topics -> MainsCatalogGroup(mains.first, mains.second, topics.first, topics.second) }

    val uiState: StateFlow<HomeSyllabusUiState> = combine(
        baseFlow,
        planFlow,
        bankFlow,
        repository.examsFlow,
        mainsCatalogFlow
    ) { b, plan, bank, examList, mains ->
        HomeSyllabusUiState(
            preferences = b.preferences,
            exams = examList,
            subjects = b.subjects,
            topics = mains.topics,
            microthemes = b.microthemes,
            mainsSubjects = mains.subjects,
            mainsTopics = mains.mainsTopics,
            mainsMicrothemes = mains.microthemes,
            microthemeStats = bank.microthemeStats.associateBy { it.microthemeId },
            pyqQuestions = bank.pyqQuestions,
            questionMicrothemeLinks = bank.questionMicrothemeLinks,
            tasks = plan.tasks,
            targetExams = plan.targetExams,
            flashcards = plan.flashcards,
            practiceSessions = plan.practiceSessions,
            studyTimeLogs = plan.studyTimeLogs,
            dashboardTiles = plan.dashboardTiles
        )
    }
        // The whole database snapshot (questions, links, sessions) is mapped here; keep it
        // off the main thread so the first frame is not blocked by tens of thousands of rows.
        .onEach { state ->
            // First emission that actually carries catalog rows = "the home screen has data".
            if (state.subjects.isNotEmpty()) StartupTimings.markHomeData()
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = HomeSyllabusUiState()
        )

    // Exam + year scope for the syllabus/microtheme screens (empty = all).
    // Lives here so the Syllabus card, subject detail, microtheme list and
    // microtheme detail all show the same selection's questions and microthemes.
    var scopeExamIds by mutableStateOf(setOf<Long>())
    var scopeYears by mutableStateOf(setOf<Int>())
    // Prelims / Mains selection (PyqStage values; empty = both).
    var scopeStages by mutableStateOf(setOf<String>())

    fun toggleScopeExam(examId: Long) {
        scopeExamIds = if (examId in scopeExamIds) scopeExamIds - examId else scopeExamIds + examId
    }

    fun toggleScopeYear(year: Int) {
        scopeYears = if (year in scopeYears) scopeYears - year else scopeYears + year
    }

    fun clearScopeExams() {
        scopeExamIds = emptySet()
    }

    fun clearScopeYears() {
        scopeYears = emptySet()
    }

    fun toggleScopeStage(stage: String) {
        scopeStages = if (stage in scopeStages) scopeStages - stage else scopeStages + stage
    }

    fun clearScopeStages() {
        scopeStages = emptySet()
    }

    /**
     * App-wide stage switch. The PYQ screens' stage selector and the syllabus card's
     * પ્રિલિમ્સ / મેઇન્સ pills both land here, so the syllabus tree and every question
     * list follow the same stage.
     */
    fun setStageScope(stage: String) {
        scopeStages = if (stage == "MAINS") setOf("MAINS") else setOf("PRELIMS")
    }

    fun updateUserName(name: String) = launchSafe {
        repository.preferencesRepository.updateUserName(name)
    }

    fun nextQuote() = launchSafe {
        repository.preferencesRepository.nextQuote(MicrothemeSeedData.motivationalQuotes.size)
    }

    fun saveTargetExam(name: String, dateIso: String, notes: String, id: Long = 0L) = launchSafe {
        if (name.isNotBlank() && dateIso.isNotBlank()) {
            repository.upsertTargetExam(
                TargetExamEntity(id = id, name = name.trim(), examDateIso = dateIso.trim(), targetNotes = notes.trim())
            )
        }
    }

    fun deleteTargetExam(exam: TargetExamEntity) = launchSafe {
        repository.deleteTargetExam(exam)
    }

    fun toggleTaskCompleted(task: StudyTaskEntity) = launchSafe {
        repository.toggleTaskCompleted(task)
    }

    fun addQuickTask(
        title: String,
        dateIso: String,
        startMinutes: Int,
        durationMinutes: Int,
        subjectId: Long?,
        important: Boolean,
        createRevisions: Boolean
    ) = launchSafe {
        if (title.isBlank()) return@launchSafe
        repository.upsertTask(
            StudyTaskEntity(
                title = title.trim(),
                subjectId = subjectId,
                dateIso = dateIso,
                startTimeMinutes = startMinutes,
                durationMinutes = durationMinutes,
                priority = if (important) "IMPORTANT" else "NORMAL",
                allowOverlap = true
            ),
            createAutoRevisions = createRevisions
        )
    }

    fun logStudySession(minutes: Int, subjectId: Long?, dateIso: String) = launchSafe {
        if (minutes > 0) {
            repository.logStudyActivity(dateIso, subjectId, "STUDY", minutes)
        }
    }

    // Dashboard tile customization
    fun moveDashboardTile(tile: DashboardTileConfigEntity, delta: Int) = launchSafe {
        repository.moveDashboardTile(tile, delta)
    }

    fun renameDashboardTile(tile: DashboardTileConfigEntity, newTitle: String, newSubtitle: String) = launchSafe {
        if (newTitle.isNotBlank()) {
            repository.upsertDashboardTile(tile.copy(title = newTitle.trim(), subtitle = newSubtitle.trim()))
        }
    }

    fun deleteOrHideDashboardTile(tile: DashboardTileConfigEntity) = launchSafe {
        if (tile.isCustom) {
            repository.deleteDashboardTile(tile)
        } else {
            repository.upsertDashboardTile(tile.copy(isVisible = false))
        }
    }

    fun addCustomDashboardTile(title: String, subtitle: String, routeKey: String) = launchSafe {
        if (title.isBlank()) return@launchSafe
        val nextOrder = (uiState.value.dashboardTiles.maxOfOrNull { it.sortOrder } ?: 0) + 1
        repository.upsertDashboardTile(
            DashboardTileConfigEntity(
                tileKey = "custom_${System.currentTimeMillis()}",
                title = title.trim(),
                subtitle = subtitle.trim().ifEmpty { "કસ્ટમ ફોલ્ડર / શોર્ટકટ" },
                routeKey = routeKey,
                sortOrder = nextOrder,
                isVisible = true,
                isCustom = true,
                accentColorHex = "#8A6BFF"
            )
        )
    }

    fun restoreAllDefaultTiles() = launchSafe {
        uiState.value.dashboardTiles.forEach { tile ->
            if (!tile.isVisible) repository.upsertDashboardTile(tile.copy(isVisible = true))
        }
    }

    // Exams & Subjects
    fun saveExam(exam: ExamEntity) = launchSafe {
        repository.saveOrRenameExam(exam)
    }

    fun addCustomExamYear(year: Int) = launchSafe {
        repository.addCustomExamYear(year)
    }

    fun removeCustomExamYear(year: Int) = launchSafe {
        repository.removeCustomExamYear(year)
    }

    fun moveExamOrder(exam: ExamEntity, delta: Int) = launchSafe {
        repository.moveExamOrder(exam, delta)
    }

    fun deleteExam(exam: ExamEntity, moveContentToExamId: Long? = null) = launchSafe {
        repository.deleteExam(exam, moveContentToExamId)
    }

    fun saveSubject(subject: SubjectEntity) = launchSafe {
        repository.addOrUpdateSubject(subject)
    }

    fun moveSubjectOrder(subject: SubjectEntity, delta: Int) = launchSafe {
        repository.moveSubjectOrder(subject, delta)
    }

    // Syllabus / microtheme ordering. [visibleIds] is the on-screen list in its current
    // order, so ↑/↓ always move a row past the neighbour the user can actually see.
    fun reorderSubject(subjectId: Long, delta: Int, visibleIds: List<Long> = emptyList()) = launchSafe {
        repository.reorderSubject(subjectId, delta, visibleIds)
    }

    fun setSubjectPosition(subjectId: Long, position: Int, visibleIds: List<Long> = emptyList()) = launchSafe {
        repository.setSubjectPosition(subjectId, position, visibleIds)
    }

    fun reorderMicrotheme(microthemeId: Long, delta: Int, visibleIds: List<Long> = emptyList()) = launchSafe {
        repository.reorderMicrotheme(microthemeId, delta, visibleIds)
    }

    fun setMicrothemePosition(microthemeId: Long, position: Int, visibleIds: List<Long> = emptyList()) = launchSafe {
        repository.setMicrothemePosition(microthemeId, position, visibleIds)
    }

    fun moveSubjectToExam(subject: SubjectEntity, targetExamId: Long?, alsoMovePyqs: Boolean = true) = launchSafe {
        repository.moveSubjectToExam(subject, targetExamId, alsoMovePyqs)
    }

    fun deleteSubject(subject: SubjectEntity, moveContentToSubjectId: Long? = null) = launchSafe {
        repository.deleteSubject(subject, moveContentToSubjectId)
    }

    // Syllabus & Microthemes
    fun updateMicrotheme(microtheme: MicrothemeEntity) = launchSafe {
        repository.updateMicrotheme(microtheme)
    }

    fun addCustomMicrotheme(
        subjectId: Long,
        name: String,
        historicalCount: Int,
        notes: String = "",
        topicId: Long? = null
    ) = launchSafe {
        if (name.isNotBlank()) {
            repository.addCustomMicrotheme(subjectId, name, historicalCount, notes, topicId)
        }
    }

    // Topics: વિષય → ટોપિક → માઇક્રોથીમ → પ્રશ્નો
    fun saveTopic(topic: TopicEntity) = launchSafe {
        repository.addOrUpdateTopic(topic)
    }

    fun deleteTopic(topic: TopicEntity) = launchSafe {
        repository.deleteTopic(topic)
    }

    fun moveMicrothemeToTopic(microtheme: MicrothemeEntity, topicId: Long?) = launchSafe {
        repository.moveMicrothemeToTopic(microtheme, topicId)
    }

    fun moveMicrothemeToSubject(
        microtheme: MicrothemeEntity,
        targetSubjectId: Long,
        alsoMoveLinkedPyqs: Boolean = true
    ) = launchSafe {
        repository.moveMicrothemeToSubject(microtheme, targetSubjectId, alsoMoveLinkedPyqs)
    }

    fun transferMicrothemeLinks(fromMicroId: Long, toMicroId: Long, removeFromSource: Boolean) = launchSafe {
        repository.transferMicrothemeLinks(fromMicroId, toMicroId, removeFromSource)
    }

    fun deleteMicrotheme(microtheme: MicrothemeEntity, moveLinksToMicroId: Long? = null) = launchSafe {
        repository.deleteMicrotheme(microtheme, moveLinksToMicroId)
    }

    fun linkPyqToMicrotheme(questionId: Long, microthemeId: Long) = launchSafe {
        repository.linkQuestionToMicrotheme(questionId, microthemeId)
    }

    fun linkPyqsToMicrotheme(questionIds: List<Long>, microthemeId: Long) = launchSafe {
        repository.linkQuestionsToMicrotheme(questionIds, microthemeId)
    }

    fun unlinkPyqFromMicrotheme(questionId: Long, microthemeId: Long) = launchSafe {
        repository.unlinkQuestionFromMicrotheme(questionId, microthemeId)
    }

    fun addManualPyq(question: PyqQuestionEntity, microthemeIds: List<Long>) = launchSafe {
        if (question.hasQuestionMediaOrText()) {
            repository.addManualPyq(question, microthemeIds)
        }
    }

    fun updatePyq(question: PyqQuestionEntity) = launchSafe {
        repository.updateQuestionPreservingHistory(question)
    }

    fun movePyq(
        questionId: Long,
        targetExamId: Long?,
        targetSubjectId: Long?,
        moveMicrothemePair: Pair<Long?, Long>? = null
    ) = launchSafe {
        repository.movePyq(questionId, targetExamId, targetSubjectId, moveMicrothemePair)
    }

    fun deletePyq(question: PyqQuestionEntity) = launchSafe {
        repository.deletePyq(question)
    }
}

/** Mains copies of the catalogue + the topic level of both stages. */
private data class MainsCatalogGroup(
    val subjects: List<SubjectEntity>,
    val microthemes: List<MicrothemeEntity>,
    val topics: List<TopicEntity>,
    val mainsTopics: List<TopicEntity>
)

private data class SubjectsGroup(
    val preferences: UserPreferences,
    val subjects: List<SubjectEntity>,
    val microthemes: List<MicrothemeEntity>
)

/** Small, always-available dashboard tables (tasks, tiles, timers). */
private data class HomePlanGroup(
    val tasks: List<StudyTaskEntity>,
    val targetExams: List<TargetExamEntity>,
    val flashcards: List<FlashcardEntity>,
    val practiceSessions: List<PracticeSessionEntity>,
    val studyTimeLogs: List<StudyTimeLogEntity>,
    val dashboardTiles: List<DashboardTileConfigEntity>
)

/** The heavy, deferred dashboard tables (question bank + derived aggregates). */
private data class HomeBankGroup(
    val pyqQuestions: List<PyqQuestionEntity>,
    val questionMicrothemeLinks: List<QuestionMicrothemeCrossRef>,
    val microthemeStats: List<MicrothemeStatsRow>
)
