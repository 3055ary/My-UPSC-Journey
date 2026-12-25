package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.UpscApplication
import com.example.data.background.AppBackgroundTaskType
import com.example.data.db.CapsuleEntity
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
import com.example.data.library.PdfThumbnailAndFileManager
import com.example.data.preferences.UserPreferences
import com.example.data.repository.AppRepository
import com.example.data.repository.SurvivalBackupOutcome
import com.example.data.repository.DuplicatePdfPolicy
import com.example.ui.theme.DarkThemeStyle
import com.example.worker.RevisionNotificationScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PendingDuplicatePdf(
    val folderId: Long,
    val uri: Uri,
    val originalFileName: String,
    val subjectId: Long? = null,
    val topicId: Long? = null,
    val microthemeId: Long? = null
)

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
    val capsules: List<CapsuleEntity> = emptyList(),
    val practiceSessions: List<PracticeSessionEntity> = emptyList(),
    val responses: List<UserQuestionResponseEntity> = emptyList(),
    val flashcards: List<FlashcardEntity> = emptyList(),
    val pendingDuplicatePdf: PendingDuplicatePdf? = null,
    val statusMessage: String? = null
)

class PlannerAndModulesViewModel(
    private val app: Application,
    private val repository: AppRepository
) : ViewModel() {

    private val statusMsg = MutableStateFlow<String?>(null)
    private val pendingDuplicateFlow = MutableStateFlow<PendingDuplicatePdf?>(null)
    private val backfillingIds = java.util.Collections.synchronizedSet(mutableSetOf<Long>())

    private val appScope get() = (app as? UpscApplication)?.applicationScope ?: viewModelScope
    private val taskManager get() = (app as? UpscApplication)?.backgroundTaskManager

    init {
        // Surface the one-time "survival backup restored" message (reinstall after
        // uninstall) through the same status channel as other backup messages.
        viewModelScope.launch {
            repository.survivalRestoreEvent.collect { msg -> statusMsg.value = msg }
        }
    }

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
        repository.examsFlow,
        pendingDuplicateFlow
    ) { a, b, c, examList, pendingDup ->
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
            pendingDuplicatePdf = pendingDup,
            statusMessage = c.e
        )
    }.combine(repository.capsulesFlow) { base, capsules ->
        base.copy(capsules = capsules)
    }
        // The whole database snapshot (questions, links, sessions) is mapped here; keep it
        // off the main thread so the first frame is not blocked by tens of thousands of rows.
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ModulesUiState()
        )

    fun clearStatus() { statusMsg.value = null }

    fun saveCapsule(capsule: CapsuleEntity) = viewModelScope.launch {
        if (capsule.title.isBlank() || capsule.content.isBlank()) {
            statusMsg.value = "કૅપ્સ્યૂલનું શીર્ષક અને લખાણ જરૂરી છે."
            return@launch
        }
        repository.upsertCapsule(capsule)
        statusMsg.value = "કૅપ્સ્યૂલ સાચવાયું!"
    }

    fun toggleCapsuleRead(capsule: CapsuleEntity) = viewModelScope.launch {
        repository.upsertCapsule(capsule.copy(isRead = !capsule.isRead))
    }

    fun deleteCapsule(capsule: CapsuleEntity) = viewModelScope.launch {
        repository.deleteCapsule(capsule)
        statusMsg.value = "કૅપ્સ્યૂલ ડિલીટ થયું!"
    }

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

    // --- Study Library & PDF Cover Thumbnails ---
    fun saveFolder(folder: LibraryFolderEntity) = viewModelScope.launch {
        if (folder.name.isNotBlank()) {
            repository.upsertLibraryFolder(folder)
            statusMsg.value = "ફોલ્ડર '${folder.name.trim()}' સાચવાયું!"
        }
    }

    fun deleteFolder(folder: LibraryFolderEntity, moveContentsToFolderId: Long? = null) = viewModelScope.launch {
        if (!folder.isSystemDefault) {
            repository.deleteLibraryFolderSafely(folder, moveContentsToFolderId)
            statusMsg.value = "ફોલ્ડર '${folder.name}' ડિલીટ થયું"
        }
    }

    fun moveFolder(folderId: Long, newParentId: Long?) = viewModelScope.launch {
        val ok = repository.moveLibraryFolder(folderId, newParentId)
        statusMsg.value = if (ok) "ફોલ્ડર ખસેડાયું!" else "ફોલ્ડર તેના પોતાના સબફોલ્ડરમાં ખસેડી શકાય નહીં."
    }

    fun mergeFolders(sourceFolderId: Long, targetFolderId: Long) = viewModelScope.launch {
        val ok = repository.mergeLibraryFolders(sourceFolderId, targetFolderId)
        statusMsg.value = if (ok) "ફોલ્ડર્સ સુરક્ષિત રીતે મર્જ થયા!" else "ફોલ્ડર મર્જ કરી શકાયું નહીં."
    }

    fun reorderFolder(folder: LibraryFolderEntity, delta: Int) = viewModelScope.launch {
        repository.reorderLibraryFolder(folder, delta)
    }

    fun toggleFolderHidden(folder: LibraryFolderEntity) = viewModelScope.launch {
        repository.toggleLibraryFolderHidden(folder)
        statusMsg.value = if (!folder.isHidden) "'${folder.name}' છુપાવ્યું" else "'${folder.name}' હવે દેખાશે"
    }

    fun syncSubjectFolders() = viewModelScope.launch {
        val created = repository.syncAllSubjectLibraryFolders()
        statusMsg.value = if (created > 0) "$created વિષય ફોલ્ડર્સ ઉમેરાયા!" else "બધા વિષય ફોલ્ડર્સ પહેલેથી તૈયાર છે"
    }

    fun importPdfToFolder(
        folderId: Long,
        uri: Uri,
        subjectId: Long? = null,
        topicId: Long? = null,
        microthemeId: Long? = null,
        duplicatePolicy: DuplicatePdfPolicy? = null
    ) = appScope.launch {
        val taskId = "lib_pdf_${System.currentTimeMillis()}"
        runCatching {
            if (duplicatePolicy == null) {
                val (origName, _) = PdfThumbnailAndFileManager.resolveOriginalFileNameAndSize(app, uri, "Document.pdf")
                val existing = uiState.value.libraryFiles.find {
                    it.folderId == folderId && it.fileType.equals("PDF", true) && it.title.equals(origName, false)
                }
                if (existing != null) {
                    pendingDuplicateFlow.value = PendingDuplicatePdf(folderId, uri, origName, subjectId, topicId, microthemeId)
                    return@launch
                }
            }
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.LIBRARY_IMPORT,
                title = "Library PDF અપલોડ",
                detail = "PDF લાઇબ્રેરીમાં સાચવાઈ રહી છે...",
                routeKey = "library"
            )
            val result = repository.importPdfIntoFolder(
                folderId = folderId,
                uri = uri,
                subjectId = subjectId,
                topicId = topicId,
                microthemeId = microthemeId,
                duplicatePolicy = duplicatePolicy ?: DuplicatePdfPolicy.KEEP_BOTH
            )
            pendingDuplicateFlow.value = null
            val msg = when {
                result.savedFile != null -> "PDF ઉમેરાઈ: ${result.savedFile.title}"
                result.wasDuplicate -> "ડુપ્લિકેટ PDF છોડી દેવાઈ"
                else -> "PDF ઉમેરી શકાઈ નહીં"
            }
            statusMsg.value = msg
            taskManager?.finishTask(taskId, "Library PDF", msg)
        }.onFailure { err ->
            pendingDuplicateFlow.value = null
            val msg = "PDF અપલોડ ભૂલ: ${err.message}"
            statusMsg.value = msg
            taskManager?.finishTask(taskId, "PDF અપલોડ ભૂલ", msg, isError = true)
        }
    }

    fun resolvePendingDuplicatePdf(policy: DuplicatePdfPolicy) {
        val pending = pendingDuplicateFlow.value ?: return
        if (policy == DuplicatePdfPolicy.SKIP) {
            pendingDuplicateFlow.value = null
            statusMsg.value = "ડુપ્લિકેટ PDF છોડી દેવાઈ"
            return
        }
        importPdfToFolder(
            folderId = pending.folderId,
            uri = pending.uri,
            subjectId = pending.subjectId,
            topicId = pending.topicId,
            microthemeId = pending.microthemeId,
            duplicatePolicy = policy
        )
    }

    fun dismissPendingDuplicatePdf() {
        pendingDuplicateFlow.value = null
    }

    fun importImageToFolder(
        folderId: Long,
        uri: Uri,
        subjectId: Long? = null,
        topicId: Long? = null,
        microthemeId: Long? = null
    ) = appScope.launch {
        val taskId = "lib_img_${System.currentTimeMillis()}"
        taskManager?.startTask(
            id = taskId,
            type = AppBackgroundTaskType.LIBRARY_IMPORT,
            title = "Library છબી અપલોડ",
            detail = "છબી સાચવાઈ રહી છે...",
            routeKey = "library"
        )
        runCatching {
            repository.importImageIntoFolder(folderId, uri, subjectId, topicId, microthemeId)
            val msg = "છબી સફળતાપૂર્વક સાચવાઈ!"
            statusMsg.value = msg
            taskManager?.finishTask(taskId, "Library છબી", msg)
        }.onFailure {
            val msg = "છબી સાચવી શકાઈ નહીં: ${it.message}"
            statusMsg.value = msg
            taskManager?.finishTask(taskId, "છબી અપલોડ ભૂલ", msg, isError = true)
        }
    }

    fun backfillPdfThumbnail(file: LibraryFileEntity) {
        if (!file.fileType.equals("PDF", true)) return
        if (!backfillingIds.add(file.id)) return
        appScope.launch {
            try {
                repository.backfillPdfThumbnailIfNeeded(file)
            } finally {
                backfillingIds.remove(file.id)
            }
        }
    }

    fun renameFile(file: LibraryFileEntity, newTitle: String) = viewModelScope.launch {
        if (newTitle.isNotBlank()) {
            repository.renameLibraryFile(file, newTitle)
            statusMsg.value = "ફાઇલનું નામ બદલાયું: ${newTitle.trim()}"
        }
    }

    fun toggleFileFavorite(file: LibraryFileEntity) = viewModelScope.launch {
        repository.toggleLibraryFileFavorite(file)
    }

    fun moveFileToFolder(file: LibraryFileEntity, targetFolderId: Long) = viewModelScope.launch {
        repository.moveLibraryFile(file, targetFolderId)
        statusMsg.value = "ફાઇલ ખસેડાઈ!"
    }

    fun saveFile(file: LibraryFileEntity) = viewModelScope.launch {
        if (file.title.isNotBlank()) repository.upsertLibraryFile(file)
    }

    fun deleteFile(file: LibraryFileEntity) = viewModelScope.launch {
        repository.deleteLibraryFile(file)
        statusMsg.value = "'${file.title}' ડિલીટ થઈ"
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

    /** Writes the uninstall-proof survival ZIP to Downloads/MyUPSC-Journey now. */
    fun survivalBackupNow() {
        val taskId = "survival_backup_now"
        taskManager?.startTask(
            id = taskId,
            type = AppBackgroundTaskType.BACKUP_RESTORE,
            title = "સુરક્ષા બેકઅપ",
            detail = "Downloads માં બેકઅપ સેવ થઈ રહ્યું છે...",
            routeKey = "settings"
        )
        appScope.launch {
            repository.writeSurvivalBackupIfNeeded(force = true)
                .onSuccess { outcome ->
                    val msg = when (outcome) {
                        is SurvivalBackupOutcome.Written -> {
                            val mb = outcome.bytes / 1024.0 / 1024.0
                            "સુરક્ષા બેકઅપ સેવ થયો (${"%.1f".format(mb)} MB) — Downloads/MyUPSC-Journey માં! " +
                                "એપ અનઇન્સ્ટોલ કરી ફરી ઇન્સ્ટોલ કરો તો પણ ડેટા પાછો મળશે."
                        }
                        SurvivalBackupOutcome.SkippedOptOut -> "ઓટો-બેકઅપ બંધ છે — પહેલા તે ચાલુ કરો."
                        SurvivalBackupOutcome.SkippedUnchanged -> "ડેટા પહેલેથી જ સેવાયેલો છે."
                        SurvivalBackupOutcome.Unsupported -> "આ Android વર્ઝનમાં ઓટો-બેકઅપ ઉપલભ્ય નથી — JSON/Clone બેકઅપ વાપરો."
                    }
                    statusMsg.value = msg
                    taskManager?.finishTask(taskId, "બેકઅપ પૂર્ણ", msg)
                }
                .onFailure { error ->
                    val msg = "સુરક્ષા બેકઅપ નિષ્ફળ: ${error.message}"
                    statusMsg.value = msg
                    taskManager?.finishTask(taskId, "બેકઅપ ભૂલ", msg, isError = true)
                }
        }
    }

    /** Toggles the automatic uninstall-proof backup (off = opt-out preference). */
    fun setSurvivalAutoBackup(enabled: Boolean) {
        appScope.launch {
            repository.preferencesRepository.updateSurvivalBackupOptOut(!enabled)
            if (enabled) {
                survivalBackupNow()
            } else {
                statusMsg.value = "ઓટો-બેકઅપ બંધ કર્યું. (Downloads માં પડેલી જૂની ફાઇલ રહેશે — જોઈએ તો કાઢી નાખો.)"
            }
        }
    }

    fun exportBackupToUri(uri: Uri) = appScope.launch {
        val taskId = "backup_export"
        taskManager?.startTask(
            id = taskId,
            type = AppBackgroundTaskType.BACKUP_RESTORE,
            title = "JSON બેકઅપ",
            detail = "બેકઅપ ફાઇલ બની રહી છે...",
            routeKey = "settings"
        )
        runCatching {
            val json = repository.exportBackupJson()
            app.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } ?: error("ફાઇલ ખોલી શકાઈ નહીં")
        }.onSuccess {
            val msg = "સંપૂર્ણ JSON બેકઅપ સફળતાપૂર્વક સેવ થયો!"
            statusMsg.value = msg
            taskManager?.finishTask(taskId, "બેકઅપ પૂર્ણ", msg)
        }.onFailure {
            val msg = "બેકઅપ નિષ્ફળ: ${it.message}"
            statusMsg.value = msg
            taskManager?.finishTask(taskId, "બેકઅપ ભૂલ", msg, isError = true)
        }
    }

    fun restoreFromJsonString(rawJson: String) = appScope.launch {
        val taskId = "backup_restore"
        taskManager?.startTask(
            id = taskId,
            type = AppBackgroundTaskType.BACKUP_RESTORE,
            title = "બેકઅપ રીસ્ટોર",
            detail = "ડેટા રીસ્ટોર થઈ રહ્યો છે...",
            routeKey = "settings"
        )
        repository.restoreFromBackupJson(rawJson)
            .onSuccess { count ->
                val msg = "બેકઅપ રીસ્ટોર થયો ($count રેકોર્ડ્સ પુનઃસ્થાપિત)!"
                statusMsg.value = msg
                taskManager?.finishTask(taskId, "રીસ્ટોર પૂર્ણ", msg)
            }
            .onFailure {
                val msg = "રીસ્ટોર નિષ્ફળ: ${it.message}"
                statusMsg.value = msg
                taskManager?.finishTask(taskId, "રીસ્ટોર ભૂલ", msg, isError = true)
            }
    }

    fun restoreFromUri(uri: Uri) = appScope.launch {
        runCatching {
            app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("ફાઇલ વાંચી શકાઈ નહીં")
        }.onSuccess { raw ->
            restoreFromJsonString(raw)
        }.onFailure {
            statusMsg.value = "રીસ્ટોર નિષ્ફળ: ${it.message}"
        }
    }

    fun exportCloneZipToUri(uri: Uri) = appScope.launch {
        val taskId = "clone_export"
        taskManager?.startTask(
            id = taskId,
            type = AppBackgroundTaskType.BACKUP_RESTORE,
            title = "પૂર્ણ Clone ZIP",
            detail = "Clone ફાઇલ બની રહી છે (ડેટા + ફાઇલો)...",
            routeKey = "settings"
        )
        runCatching {
            app.contentResolver.openOutputStream(uri)?.use { out ->
                repository.exportCloneZip(out)
            } ?: error("ફાઇલ ખોલી શકાઈ નહીં")
        }.onSuccess {
            val msg = "પૂર્ણ Clone ZIP સેવ થયો! APK + આ ZIP = મિત્ર માટે આખી એપ."
            statusMsg.value = msg
            taskManager?.finishTask(taskId, "Clone પૂર્ણ", msg)
        }.onFailure {
            val msg = "Clone ZIP નિષ્ફળ: ${it.message}"
            statusMsg.value = msg
            taskManager?.finishTask(taskId, "Clone ભૂલ", msg, isError = true)
        }
    }

    fun restoreCloneZipFromUri(uri: Uri) = appScope.launch {
        val taskId = "clone_restore"
        taskManager?.startTask(
            id = taskId,
            type = AppBackgroundTaskType.BACKUP_RESTORE,
            title = "Clone ZIP રિસ્ટોર",
            detail = "ડેટા + ફાઇલો restore થઈ રહ્યા છે...",
            routeKey = "settings"
        )
        runCatching {
            app.contentResolver.openInputStream(uri)?.use { input ->
                repository.restoreCloneZip(input).getOrThrow()
            } ?: error("ફાઇલ વાંચી શકાઈ નહીં")
        }.onSuccess { count ->
            val msg = "Clone restore થયો ($count રેકોર્ડ્સ + બધી ફાઇલો)!"
            statusMsg.value = msg
            taskManager?.finishTask(taskId, "Restore પૂર્ણ", msg)
        }.onFailure {
            val msg = "Clone restore નિષ્ફળ: ${it.message}"
            statusMsg.value = msg
            taskManager?.finishTask(taskId, "Restore ભૂલ", msg, isError = true)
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
        statusMsg.value = "એપ ફેક્ટરી રીસેટ થઈ (15 વિષયો / 277 માઇક્રોથીમ્સ પુનઃસ્થાપિત)"
    }

    fun deleteAllPyqs() = viewModelScope.launch {
        repository.deleteAllPyqs()
        statusMsg.value = "બધા PYQ પ્રશ્નો કાયમી રીતે ડિલીટ થઈ ગયા!"
    }
}

private data class M5<A, B, C, D, E>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
    val e: E
)
