package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.DashboardTileConfigEntity
import com.example.data.db.FlashcardEntity
import com.example.data.db.MicrothemeEntity
import com.example.data.db.MicrothemeStatsRow
import com.example.data.db.PracticeSessionEntity
import com.example.data.db.PyqQuestionEntity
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeSyllabusUiState(
    val preferences: UserPreferences = UserPreferences(),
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
        activityFlow
    ) { b, s, a ->
        HomeSyllabusUiState(
            preferences = b.first,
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
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeSyllabusUiState()
    )

    fun updateUserName(name: String) = viewModelScope.launch {
        repository.preferencesRepository.updateUserName(name)
    }

    fun nextQuote() = viewModelScope.launch {
        repository.preferencesRepository.nextQuote(MicrothemeSeedData.motivationalQuotes.size)
    }

    fun saveTargetExam(name: String, dateIso: String, notes: String) = viewModelScope.launch {
        if (name.isNotBlank() && dateIso.isNotBlank()) {
            repository.upsertTargetExam(
                TargetExamEntity(name = name.trim(), examDateIso = dateIso.trim(), targetNotes = notes.trim())
            )
        }
    }

    fun deleteTargetExam(exam: TargetExamEntity) = viewModelScope.launch {
        repository.deleteTargetExam(exam)
    }

    fun toggleTaskCompleted(task: StudyTaskEntity) = viewModelScope.launch {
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
    ) = viewModelScope.launch {
        if (title.isBlank()) return@launch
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

    fun logStudySession(minutes: Int, subjectId: Long?, dateIso: String) = viewModelScope.launch {
        if (minutes > 0) {
            repository.logStudyActivity(dateIso, subjectId, "STUDY", minutes)
        }
    }

    // Dashboard tile customization
    fun moveDashboardTile(tile: DashboardTileConfigEntity, delta: Int) = viewModelScope.launch {
        repository.moveDashboardTile(tile, delta)
    }

    fun renameDashboardTile(tile: DashboardTileConfigEntity, newTitle: String, newSubtitle: String) = viewModelScope.launch {
        if (newTitle.isNotBlank()) {
            repository.upsertDashboardTile(tile.copy(title = newTitle.trim(), subtitle = newSubtitle.trim()))
        }
    }

    fun deleteOrHideDashboardTile(tile: DashboardTileConfigEntity) = viewModelScope.launch {
        if (tile.isCustom) {
            repository.deleteDashboardTile(tile)
        } else {
            repository.upsertDashboardTile(tile.copy(isVisible = false))
        }
    }

    fun addCustomDashboardTile(title: String, subtitle: String, routeKey: String) = viewModelScope.launch {
        if (title.isBlank()) return@launch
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

    fun restoreAllDefaultTiles() = viewModelScope.launch {
        uiState.value.dashboardTiles.forEach { tile ->
            if (!tile.isVisible) repository.upsertDashboardTile(tile.copy(isVisible = true))
        }
    }

    // Syllabus & Microthemes
    fun saveTopic(topic: TopicEntity, scheduleRevisions: Boolean = true) = viewModelScope.launch {
        if (topic.name.isNotBlank()) {
            repository.addOrUpdateTopic(topic, scheduleRevisions)
        }
    }

    fun deleteTopic(topic: TopicEntity) = viewModelScope.launch {
        repository.deleteTopic(topic)
    }

    fun saveSubtopic(subtopic: SubtopicEntity) = viewModelScope.launch {
        if (subtopic.name.isNotBlank()) {
            repository.addOrUpdateSubtopic(subtopic)
        }
    }

    fun deleteSubtopic(subtopic: SubtopicEntity) = viewModelScope.launch {
        repository.deleteSubtopic(subtopic)
    }

    fun updateMicrotheme(microtheme: MicrothemeEntity) = viewModelScope.launch {
        repository.updateMicrotheme(microtheme)
    }

    fun addCustomMicrotheme(subjectId: Long, name: String, historicalCount: Int) = viewModelScope.launch {
        if (name.isNotBlank()) {
            repository.addCustomMicrotheme(subjectId, name, historicalCount)
        }
    }

    fun linkPyqToMicrotheme(questionId: Long, microthemeId: Long) = viewModelScope.launch {
        repository.linkQuestionToMicrotheme(questionId, microthemeId)
    }

    fun unlinkPyqFromMicrotheme(questionId: Long, microthemeId: Long) = viewModelScope.launch {
        repository.unlinkQuestionFromMicrotheme(questionId, microthemeId)
    }
}

private data class Tuple5<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)
