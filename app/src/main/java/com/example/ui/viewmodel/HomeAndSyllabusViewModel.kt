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
import com.example.data.db.SubjectProgressRow
import com.example.data.db.SubtopicEntity
import com.example.data.db.TargetExamEntity
import com.example.data.db.TopicEntity
import com.example.data.preferences.UserPreferences
import com.example.data.repository.AppRepository
import com.example.data.seed.MicrothemeSeedData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeSyllabusUiState(
    val preferences: UserPreferences = UserPreferences(),
    val exams: List<ExamEntity> = emptyList(),
    val subjects: List<SubjectEntity> = emptyList(),
    val topics: List<TopicEntity> = emptyList(),
    val subtopics: List<SubtopicEntity> = emptyList(),
    val microthemes: List<MicrothemeEntity> = emptyList(),
    val subjectProgress: Map<Long, SubjectProgressRow> = emptyMap(),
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
        repository.topicsFlow,
        repository.subtopicsFlow,
        repository.microthemesFlow
    ) { prefs, subjects, topics, subtopics, microthemes ->
        Tuple5(prefs, subjects, topics, subtopics, microthemes)
    }

    private val statsFlow = combine(
        repository.subjectProgressFlow,
        repository.microthemeStatsFlow,
        repository.pyqQuestionsFlow,
        repository.questionMicrothemeLinksFlow,
        repository.tasksFlow
    ) { sProg, mStats, pyqs, qmLinks, tasks ->
        Tuple5(sProg, mStats, pyqs, qmLinks, tasks)
    }

    private val activityFlow = combine(
        repository.targetExamsFlow,
        repository.cardsFlow,
        repository.practiceSessionsFlow,
        repository.studyTimeLogsFlow,
        repository.dashboardTilesFlow
    ) { exams, cards, sessions, logs, tiles ->
        Tuple5(exams, cards, sessions, logs, tiles)
    }

    val uiState: StateFlow<HomeSyllabusUiState> = combine(
        baseFlow,
        statsFlow,
        activityFlow,
        repository.examsFlow
    ) { b, s, a, examList ->
        HomeSyllabusUiState(
            preferences = b.first,
            exams = examList,
            subjects = b.second,
            topics = b.third,
            subtopics = b.fourth,
            microthemes = b.fifth,
            subjectProgress = s.first.associateBy { it.subjectId },
            microthemeStats = s.second.associateBy { it.microthemeId },
            pyqQuestions = s.third,
            questionMicrothemeLinks = s.fourth,
            tasks = s.fifth,
            targetExams = a.first,
            flashcards = a.second,
            practiceSessions = a.third,
            studyTimeLogs = a.fourth,
            dashboardTiles = a.fifth
        )
    }
        // The whole database snapshot (questions, links, sessions) is mapped here; keep it
        // off the main thread so the first frame is not blocked by tens of thousands of rows.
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
            createRevisionsIfTopic = createRevisions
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
    fun saveTopic(topic: TopicEntity, scheduleRevisions: Boolean = true) = launchSafe {
        if (topic.name.isNotBlank()) {
            repository.addOrUpdateTopic(topic, scheduleRevisions)
        }
    }

    fun moveTopicToSubject(topic: TopicEntity, targetSubjectId: Long) = launchSafe {
        repository.moveTopicToSubject(topic, targetSubjectId)
    }

    fun deleteTopic(topic: TopicEntity) = launchSafe {
        repository.deleteTopic(topic)
    }

    fun saveSubtopic(subtopic: SubtopicEntity) = launchSafe {
        if (subtopic.name.isNotBlank()) {
            repository.addOrUpdateSubtopic(subtopic)
        }
    }

    fun deleteSubtopic(subtopic: SubtopicEntity) = launchSafe {
        repository.deleteSubtopic(subtopic)
    }

    fun updateMicrotheme(microtheme: MicrothemeEntity) = launchSafe {
        repository.updateMicrotheme(microtheme)
    }

    fun addCustomMicrotheme(subjectId: Long, name: String, historicalCount: Int, notes: String = "") = launchSafe {
        if (name.isNotBlank()) {
            repository.addCustomMicrotheme(subjectId, name, historicalCount, notes)
        }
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

private data class Tuple5<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)
