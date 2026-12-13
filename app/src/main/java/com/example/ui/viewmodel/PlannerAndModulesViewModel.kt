package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.CurrentAffairsEntity
import com.example.data.db.ExamEntity
import com.example.data.db.FlashcardEntity
import com.example.data.db.LibraryFileEntity
import com.example.data.db.LibraryFolderEntity
import com.example.data.db.MainsAnswerEntity
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PracticeSessionEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.StudyTaskEntity
import com.example.data.db.StudyTimeLogEntity
import com.example.data.db.SubjectEntity
import com.example.data.db.TopicEntity
import com.example.data.db.UserQuestionResponseEntity
import com.example.data.preferences.UserPreferences
import com.example.data.repository.AppRepository
import com.example.ui.theme.DarkThemeStyle
import com.example.worker.RevisionNotificationScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ModulesUiState(
    val preferences: UserPreferences = UserPreferences(),
    val exams: List<ExamEntity> = emptyList(),
    val subjects: List<SubjectEntity> = emptyList(),
    val topics: List<TopicEntity> = emptyList(),
    val microthemes: List<MicrothemeEntity> = emptyList(),
    val pyqQuestions: List<PyqQuestionEntity> = emptyList(),
    val tasks: List<StudyTaskEntity> = emptyList(),
    val mainsAnswers: List<MainsAnswerEntity> = emptyList(),
    val currentAffairs: List<CurrentAffairsEntity> = emptyList(),
    val libraryFolders: List<LibraryFolderEntity> = emptyList(),
    val libraryFiles: List<LibraryFileEntity> = emptyList(),
    val studyTimeLogs: List<StudyTimeLogEntity> = emptyList(),
    val practiceSessions: List<PracticeSessionEntity> = emptyList(),
    val responses: List<UserQuestionResponseEntity> = emptyList(),
    val flashcards: List<FlashcardEntity> = emptyList(),
    val statusMessage: String? = null
)

class PlannerAndModulesViewModel(
    private val app: Application,
    private val repository: AppRepository
) : ViewModel() {

    private val statusMsg = MutableStateFlow<String?>(null)

    private val partA = combine(
        repository.preferencesFlow,
        repository.subjectsFlow,
        repository.topicsFlow,
        repository.microthemesFlow,
        repository.pyqQuestionsFlow
    ) { prefs, subj, topics, micro, pyq ->
        M5(prefs, subj, topics, micro, pyq)
    }

    private val partB = combine(
        repository.tasksFlow,
        repository.mainsAnswersFlow,
        repository.currentAffairsFlow,
        repository.libraryFoldersFlow,
        repository.libraryFilesFlow
    ) { tasks, mains, ca, folders, files ->
        M5(tasks, mains, ca, folders, files)
    }

    private val partC = combine(
        repository.studyTimeLogsFlow,
        repository.practiceSessionsFlow,
        repository.allResponsesFlow,
        repository.cardsFlow,
        statusMsg
    ) { logs, sessions, responses, cards, msg ->
        M5(logs, sessions, responses, cards, msg)
    }

    val uiState: StateFlow<ModulesUiState> = combine(
        partA,
        partB,
        partC,
        repository.examsFlow
    ) { a, b, c, examList ->
        ModulesUiState(
            preferences = a.a,
            exams = examList,
            subjects = a.b,
            topics = a.c,
            microthemes = a.d,
            pyqQuestions = a.e,
            tasks = b.a,
            mainsAnswers = b.b,
            currentAffairs = b.c,
            libraryFolders = b.d,
            libraryFiles = b.e,
            studyTimeLogs = c.a,
            practiceSessions = c.b,
            responses = c.c,
            flashcards = c.d,
            statusMessage = c.e
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ModulesUiState()
    )

    fun clearStatus() { statusMsg.value = null }

    // --- Planner & Revisions ---
    suspend fun checkOverlap(dateIso: String, startMin: Int, durationMin: Int, excludeId: Long = 0L): Boolean {
        return repository.hasTaskOverlap(dateIso, startMin, durationMin, excludeId)
    }

    fun saveTask(task: StudyTaskEntity, autoCreateRevisions: Boolean) = viewModelScope.launch {
        repository.upsertTask(task, createRevisionsIfTopic = autoCreateRevisions)
        statusMsg.value = if (autoCreateRevisions) "કાર્ય અને +1,3,7,15,30 રિવિઝન ઉમેરાયા!" else "કાર્ય સાચવાયું!"
    }

    fun toggleTaskCompleted(task: StudyTaskEntity) = viewModelScope.launch {
        repository.toggleTaskCompleted(task)
    }

    fun rescheduleRevision(task: StudyTaskEntity, newDateIso: String, newStartMinutes: Int) = viewModelScope.launch {
        repository.upsertTask(task.copy(dateIso = newDateIso, startTimeMinutes = newStartMinutes))
        statusMsg.value = "રિવિઝન $newDateIso પર ખસેડાયું"
    }

    fun deleteTask(task: StudyTaskEntity) = viewModelScope.launch {
        repository.deleteTask(task)
    }

    // --- Mains Answer Writing ---
    fun saveMainsAnswer(answer: MainsAnswerEntity) = viewModelScope.launch {
        repository.upsertMainsAnswer(answer)
        statusMsg.value = if (answer.isDraft) "ડ્રાફ્ટ સાચવાયો" else "જવાબ સબમિટ અને સાચવાયો!"
    }

    fun deleteMainsAnswer(answer: MainsAnswerEntity) = viewModelScope.launch {
        repository.deleteMainsAnswer(answer)
    }

    // --- Current Affairs ---
    fun saveCurrentAffair(item: CurrentAffairsEntity) = viewModelScope.launch {
        repository.upsertCurrentAffair(item)
        statusMsg.value = "કરંટ અફેર્સ નોંધ સાચવાઈ!"
    }

    fun deleteCurrentAffair(item: CurrentAffairsEntity) = viewModelScope.launch {
        repository.deleteCurrentAffair(item)
    }

    // --- Study Library ---
    fun saveFolder(folder: LibraryFolderEntity) = viewModelScope.launch {
        if (folder.name.isNotBlank()) repository.upsertLibraryFolder(folder)
    }

    fun deleteFolder(folder: LibraryFolderEntity) = viewModelScope.launch {
        if (!folder.isSystemDefault) repository.deleteLibraryFolder(folder)
    }

    fun saveFile(file: LibraryFileEntity) = viewModelScope.launch {
        if (file.title.isNotBlank()) repository.upsertLibraryFile(file)
    }

    fun deleteFile(file: LibraryFileEntity) = viewModelScope.launch {
        repository.deleteLibraryFile(file)
    }

    // --- Settings & Backup ---
    fun updateLanguage(mode: String) = viewModelScope.launch {
        repository.preferencesRepository.updateLanguageMode(mode)
    }

    fun updateDarkTheme(style: DarkThemeStyle) = viewModelScope.launch {
        repository.preferencesRepository.updateDarkThemeStyle(style)
    }

    fun updateFontScale(scale: Float) = viewModelScope.launch {
        repository.preferencesRepository.updateFontScale(scale)
        statusMsg.value = "ફૉન્ટ સાઇઝ બદલાયો"
    }

    fun updateTargets(studyMin: Int, flashTarget: Int, pyqTarget: Int) = viewModelScope.launch {
        repository.preferencesRepository.updateStudyTargets(studyMin, flashTarget, pyqTarget)
        statusMsg.value = "દૈનિક ટાર્ગેટ અપડેટ થયા"
    }

    fun updateRevisionIntervals(csv: String) = viewModelScope.launch {
        repository.preferencesRepository.updateRevisionIntervals(csv)
        statusMsg.value = "રિવિઝન અંતરાલ સાચવાયા"
    }

    fun updateNotifications(enabled: Boolean, hour: Int, minute: Int) = viewModelScope.launch {
        repository.preferencesRepository.updateNotificationSettings(enabled, hour, minute)
        if (enabled) {
            RevisionNotificationScheduler.scheduleDailyCheck(app)
            RevisionNotificationScheduler.triggerImmediateCheck(app)
        } else {
            RevisionNotificationScheduler.cancelDailyCheck(app)
        }
    }

    fun updateDashboardVisibility(quote: Boolean, countdown: Boolean, quickAccess: Boolean) = viewModelScope.launch {
        repository.preferencesRepository.updateDashboardVisibility(quote, countdown, quickAccess)
    }

    fun updateFatal5Criteria(csv: String) = viewModelScope.launch {
        repository.preferencesRepository.updateFatal5Criteria(csv)
    }

    suspend fun exportBackupJson(): String = repository.exportBackupJson()

    fun exportBackupToUri(uri: Uri) = viewModelScope.launch {
        runCatching {
            val json = repository.exportBackupJson()
            app.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } ?: error("ફાઇલ ખોલી શકાઈ નહીં")
        }.onSuccess {
            statusMsg.value = "સંપૂર્ણ JSON બેકઅપ સફળતાપૂર્વક સેવ થયો!"
        }.onFailure {
            statusMsg.value = "બેકઅપ નિષ્ફળ: ${it.message}"
        }
    }

    fun restoreFromJsonString(rawJson: String) = viewModelScope.launch {
        repository.restoreFromBackupJson(rawJson)
            .onSuccess { count -> statusMsg.value = "બેકઅપ રીસ્ટોર થયો ($count રેકોર્ડ્સ પુનઃસ્થાપિત)!" }
            .onFailure { statusMsg.value = "રીસ્ટોર નિષ્ફળ: ${it.message}" }
    }

    fun restoreFromUri(uri: Uri) = viewModelScope.launch {
        runCatching {
            app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("ફાઇલ વાંચી શકાઈ નહીં")
        }.onSuccess { raw ->
            restoreFromJsonString(raw)
        }.onFailure {
            statusMsg.value = "રીસ્ટોર નિષ્ફળ: ${it.message}"
        }
    }

    fun resetDailyProgress() = viewModelScope.launch {
        repository.resetDailyProgressOnly()
        statusMsg.value = "આજની પ્રગતિ રીસેટ થઈ"
    }

    fun resetStudyPlans() = viewModelScope.launch {
        repository.resetStudyPlansOnly()
        statusMsg.value = "સ્ટડી પ્લાન રીસેટ થયા"
    }

    fun factoryReset() = viewModelScope.launch {
        repository.factoryResetAllData()
        statusMsg.value = "એપ ફેક્ટરી રીસેટ થઈ (225 માઇક્રોથીમ્સ પુનઃસ્થાપિત)"
    }
}

private data class M5<A, B, C, D, E>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
    val e: E
)
