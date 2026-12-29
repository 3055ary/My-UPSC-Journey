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
import com.example.data.db.UserQuestionResponseEntity
import com.example.data.library.PdfThumbnailAndFileManager
import com.example.data.preferences.UserPreferences
import com.example.data.repository.AppRepository
import com.example.data.backup.FolderPermissionLostException
import com.example.ui.screens.STAGE_FILTER_MAINS
import java.io.IOException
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
    val microthemeId: Long? = null
)

data class ModulesUiState(
    val preferences: UserPreferences = UserPreferences(),
    val exams: List<ExamEntity> = emptyList(),
    val subjects: List<SubjectEntity> = emptyList(),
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

    private val _driveSyncInProgress = MutableStateFlow(false)

    /** True while a manual Drive backup/restore from Home is running. */
    val driveSyncInProgress: StateFlow<Boolean> = _driveSyncInProgress

    /** Both stages' catalogue rows, kept apart so the app-wide stage switch can pick one. */
    private val stageCatalogFlow = combine(
        repository.subjectsFlow,
        repository.mainsSubjectsFlow,
        repository.microthemesFlow,
        repository.mainsMicrothemesFlow
    ) { subj, mainsSubj, micro, mainsMicro ->
        MainsCatalog(subj, mainsSubj, micro, mainsMicro)
    }

    private val partA = combine(
        repository.preferencesFlow,
        stageCatalogFlow,
        repository.pyqQuestionsFlow
    ) { prefs, catalog, pyq ->
        // The app-wide પ્રિલિમ્સ / મેઇન્સ switch scopes the planner, library and
        // current-affairs screens to one stage's catalogue; ALL keeps Prelims rows.
        val mainsCatalog = prefs.syllabusStageFilter == STAGE_FILTER_MAINS
        M4(
            prefs,
            if (mainsCatalog) catalog.mainsSubjects else catalog.subjects,
            if (mainsCatalog) catalog.mainsMicrothemes else catalog.microthemes,
            pyq
        )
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
            microthemes = a.c,
            pyqQuestions = a.d,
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

    fun saveCapsule(capsule: CapsuleEntity) = launchSafe {
        if (capsule.title.isBlank() || capsule.content.isBlank()) {
            statusMsg.value = "કૅપ્સ્યૂલનું શીર્ષક અને લખાણ જરૂરી છે."
            return@launchSafe
        }
        repository.upsertCapsule(capsule)
        statusMsg.value = "કૅપ્સ્યૂલ સાચવાયું!"
    }

    fun toggleCapsuleRead(capsule: CapsuleEntity) = launchSafe {
        repository.upsertCapsule(capsule.copy(isRead = !capsule.isRead))
    }

    fun deleteCapsule(capsule: CapsuleEntity) = launchSafe {
        repository.deleteCapsule(capsule)
        statusMsg.value = "કૅપ્સ્યૂલ ડિલીટ થયું!"
    }

    // --- Planner & Revisions ---
    suspend fun checkOverlap(dateIso: String, startMin: Int, durationMin: Int, excludeId: Long = 0L): Boolean {
        return repository.hasTaskOverlap(dateIso, startMin, durationMin, excludeId)
    }

    fun saveTask(task: StudyTaskEntity, autoCreateRevisions: Boolean) = launchSafe {
        repository.upsertTask(task, createAutoRevisions = autoCreateRevisions)
        statusMsg.value = if (autoCreateRevisions) "કાર્ય અને +1,3,7,15,30 રિવિઝન ઉમેરાયા!" else "કાર્ય સાચવાયું!"
    }

    fun toggleTaskCompleted(task: StudyTaskEntity) = launchSafe {
        repository.toggleTaskCompleted(task)
    }

    fun rescheduleRevision(task: StudyTaskEntity, newDateIso: String, newStartMinutes: Int) = launchSafe {
        repository.upsertTask(task.copy(dateIso = newDateIso, startTimeMinutes = newStartMinutes))
        statusMsg.value = "રિવિઝન $newDateIso પર ખસેડાયું"
    }

    fun deleteTask(task: StudyTaskEntity) = launchSafe {
        repository.deleteTask(task)
    }

    // --- Mains Answer Writing ---
    fun saveMainsAnswer(answer: MainsAnswerEntity) = launchSafe {
        repository.upsertMainsAnswer(answer)
        statusMsg.value = if (answer.isDraft) "ડ્રાફ્ટ સાચવાયો" else "જવાબ સબમિટ અને સાચવાયો!"
    }

    fun deleteMainsAnswer(answer: MainsAnswerEntity) = launchSafe {
        repository.deleteMainsAnswer(answer)
    }

    // --- Current Affairs ---
    fun saveCurrentAffair(item: CurrentAffairsEntity) = launchSafe {
        repository.upsertCurrentAffair(item)
        statusMsg.value = "કરંટ અફેર્સ નોંધ સાચવાઈ!"
    }

    fun deleteCurrentAffair(item: CurrentAffairsEntity) = launchSafe {
        repository.deleteCurrentAffair(item)
    }

    // --- Study Library & PDF Cover Thumbnails ---
    fun saveFolder(folder: LibraryFolderEntity) = launchSafe {
        if (folder.name.isNotBlank()) {
            repository.upsertLibraryFolder(folder)
            statusMsg.value = "ફોલ્ડર '${folder.name.trim()}' સાચવાયું!"
        }
    }

    fun deleteFolder(folder: LibraryFolderEntity, moveContentsToFolderId: Long? = null) = launchSafe {
        if (!folder.isSystemDefault) {
            repository.deleteLibraryFolderSafely(folder, moveContentsToFolderId)
            statusMsg.value = "ફોલ્ડર '${folder.name}' ડિલીટ થયું"
        }
    }

    fun moveFolder(folderId: Long, newParentId: Long?) = launchSafe {
        val ok = repository.moveLibraryFolder(folderId, newParentId)
        statusMsg.value = if (ok) "ફોલ્ડર ખસેડાયું!" else "ફોલ્ડર તેના પોતાના સબફોલ્ડરમાં ખસેડી શકાય નહીં."
    }

    fun mergeFolders(sourceFolderId: Long, targetFolderId: Long) = launchSafe {
        val ok = repository.mergeLibraryFolders(sourceFolderId, targetFolderId)
        statusMsg.value = if (ok) "ફોલ્ડર્સ સુરક્ષિત રીતે મર્જ થયા!" else "ફોલ્ડર મર્જ કરી શકાયું નહીં."
    }

    fun reorderFolder(folder: LibraryFolderEntity, delta: Int) = launchSafe {
        repository.reorderLibraryFolder(folder, delta)
    }

    fun toggleFolderHidden(folder: LibraryFolderEntity) = launchSafe {
        repository.toggleLibraryFolderHidden(folder)
        statusMsg.value = if (!folder.isHidden) "'${folder.name}' છુપાવ્યું" else "'${folder.name}' હવે દેખાશે"
    }

    fun syncSubjectFolders() = launchSafe {
        val created = repository.syncAllSubjectLibraryFolders()
        statusMsg.value = if (created > 0) "$created વિષય ફોલ્ડર્સ ઉમેરાયા!" else "બધા વિષય ફોલ્ડર્સ પહેલેથી તૈયાર છે"
    }

    fun importPdfToFolder(
        folderId: Long,
        uri: Uri,
        subjectId: Long? = null,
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
                    pendingDuplicateFlow.value = PendingDuplicatePdf(folderId, uri, origName, subjectId, microthemeId = microthemeId)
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
            repository.importImageIntoFolder(folderId, uri, subjectId, microthemeId)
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

    fun renameFile(file: LibraryFileEntity, newTitle: String) = launchSafe {
        if (newTitle.isNotBlank()) {
            repository.renameLibraryFile(file, newTitle)
            statusMsg.value = "ફાઇલનું નામ બદલાયું: ${newTitle.trim()}"
        }
    }

    fun toggleFileFavorite(file: LibraryFileEntity) = launchSafe {
        repository.toggleLibraryFileFavorite(file)
    }

    fun moveFileToFolder(file: LibraryFileEntity, targetFolderId: Long) = launchSafe {
        repository.moveLibraryFile(file, targetFolderId)
        statusMsg.value = "ફાઇલ ખસેડાઈ!"
    }

    fun saveFile(file: LibraryFileEntity) = launchSafe {
        if (file.title.isNotBlank()) repository.upsertLibraryFile(file)
    }

    fun deleteFile(file: LibraryFileEntity) = launchSafe {
        repository.deleteLibraryFile(file)
        statusMsg.value = "'${file.title}' ડિલીટ થઈ"
    }

    // --- Settings & Backup ---
    fun updateLanguage(mode: String) = launchSafe {
        repository.preferencesRepository.updateLanguageMode(mode)
    }

    fun updateDarkTheme(style: DarkThemeStyle) = launchSafe {
        repository.preferencesRepository.updateDarkThemeStyle(style)
    }

    fun updateFontScale(scale: Float) = launchSafe {
        repository.preferencesRepository.updateFontScale(scale)
        statusMsg.value = "ફૉન્ટ સાઇઝ બદલાયો"
    }

    fun updateTargets(studyMin: Int, flashTarget: Int, pyqTarget: Int) = launchSafe {
        repository.preferencesRepository.updateStudyTargets(studyMin, flashTarget, pyqTarget)
        statusMsg.value = "દૈનિક ટાર્ગેટ અપડેટ થયા"
    }

    fun updateRevisionIntervals(csv: String) = launchSafe {
        repository.preferencesRepository.updateRevisionIntervals(csv)
        statusMsg.value = "રિવિઝન અંતરાલ સાચવાયા"
    }

    fun updateNotifications(enabled: Boolean, hour: Int, minute: Int) = launchSafe {
        repository.preferencesRepository.updateNotificationSettings(enabled, hour, minute)
        if (enabled) {
            RevisionNotificationScheduler.scheduleDailyCheck(app)
            RevisionNotificationScheduler.triggerImmediateCheck(app)
        } else {
            RevisionNotificationScheduler.cancelDailyCheck(app)
        }
    }

    fun updateDashboardVisibility(quote: Boolean, countdown: Boolean, quickAccess: Boolean) = launchSafe {
        repository.preferencesRepository.updateDashboardVisibility(quote, countdown, quickAccess)
    }

    fun updateFatal5Criteria(csv: String) = launchSafe {
        repository.preferencesRepository.updateFatal5Criteria(csv)
    }

    suspend fun exportBackupJson(): String = repository.exportBackupJson()

    /** Manual Google Drive backup (Home button): uploads the full app clone ZIP now. */
    fun driveBackupNow(folderUri: String) {
        if (_driveSyncInProgress.value) return
        val taskId = "drive_backup_now"
        taskManager?.startTask(
            id = taskId,
            type = AppBackgroundTaskType.BACKUP_RESTORE,
            title = "Drive બેકઅપ",
            detail = "Google Drive પર બેકઅપ અપલોડ થઈ રહ્યું છે...",
            routeKey = "home"
        )
        _driveSyncInProgress.value = true
        appScope.launch {
            try {
                repository.driveBackupNow(folderUri)
                    .onSuccess { bytes ->
                        val mb = bytes / 1024.0 / 1024.0
                        val msg = "✅ Drive માં સંપૂર્ણ બેકઅપ સેવ થયો (${"%.1f".format(mb)} MB) — MyUPSC_Backup.zip"
                        statusMsg.value = msg
                        taskManager?.finishTask(taskId, "બેકઅપ પૂર્ણ", msg)
                    }
                    .onFailure { error ->
                        val msg = driveErrorMessage(error, isBackup = true)
                        statusMsg.value = msg
                        taskManager?.finishTask(taskId, "બેકઅપ ભૂલ", msg, isError = true)
                    }
            } finally {
                _driveSyncInProgress.value = false
            }
        }
    }

    /** Manual Google Drive restore (Home button): brings the backup-time data back. */
    fun driveRestoreNow(folderUri: String) {
        if (_driveSyncInProgress.value) return
        val taskId = "drive_restore_now"
        taskManager?.startTask(
            id = taskId,
            type = AppBackgroundTaskType.BACKUP_RESTORE,
            title = "Drive રિસ્ટોર",
            detail = "Google Drive માંથી બેકઅપ ડાઉનલોડ થઈ રહ્યું છે...",
            routeKey = "home"
        )
        _driveSyncInProgress.value = true
        appScope.launch {
            try {
                repository.driveRestoreNow(folderUri)
                    .onSuccess { count ->
                        val msg = if (count > 0) {
                            "✅ Drive માંથી બેકઅપ પાછું મેળવાયું ($count રેકોર્ડ) — તમારો ડેટા પાછો આવી ગયો છે!"
                        } else {
                            "Drive માં કોઈ બેકઅપ ફાઇલ મળી નથી — પહેલાં Drive બેકઅપ બટન દબાવો."
                        }
                        statusMsg.value = msg
                        taskManager?.finishTask(taskId, "રિસ્ટોર પૂર્ણ", msg, isError = count <= 0)
                    }
                    .onFailure { error ->
                        val msg = driveErrorMessage(error, isBackup = false)
                        statusMsg.value = msg
                        taskManager?.finishTask(taskId, "રિસ્ટોર ભૂલ", msg, isError = true)
                    }
            } finally {
                _driveSyncInProgress.value = false
            }
        }
    }

    /** Manual Drive backup into a single picker-granted file (Google Drive path). */
    fun driveBackupToFileNow(fileUri: String) {
        if (_driveSyncInProgress.value) return
        val taskId = "drive_backup_now"
        taskManager?.startTask(
            id = taskId,
            type = AppBackgroundTaskType.BACKUP_RESTORE,
            title = "Drive બેકઅપ",
            detail = "Google Drive પર બેકઅપ અપલોડ થઈ રહ્યું છે...",
            routeKey = "home"
        )
        _driveSyncInProgress.value = true
        appScope.launch {
            try {
                // Remember the picked file first so later presses (and a
                // reinstall) go straight to it; a permission failure below
                // clears it again so the picker is offered next press.
                runCatching { repository.preferencesRepository.updateDriveBackupFileUri(fileUri) }
                repository.driveBackupToFileNow(fileUri)
                    .onSuccess { bytes ->
                        val mb = bytes / 1024.0 / 1024.0
                        val msg = "✅ Drive માં સંપૂર્ણ બેકઅપ સેવ થયો (${"%.1f".format(mb)} MB) — " +
                            "એ જ MyUPSC_Backup.zip ફાઇલ ઉપર લખાયો (નવી ફાઇલ બની નથી)"
                        statusMsg.value = msg
                        taskManager?.finishTask(taskId, "બેકઅપ પૂર્ણ", msg)
                    }
                    .onFailure { error ->
                        val msg = driveErrorMessage(error, isBackup = true)
                        statusMsg.value = msg
                        taskManager?.finishTask(taskId, "બેકઅપ ભૂલ", msg, isError = true)
                    }
            } finally {
                _driveSyncInProgress.value = false
            }
        }
    }

    /** Manual Drive restore from a single picker-granted file (Google Drive path). */
    fun driveRestoreFromFileNow(fileUri: String) {
        if (_driveSyncInProgress.value) return
        val taskId = "drive_restore_now"
        taskManager?.startTask(
            id = taskId,
            type = AppBackgroundTaskType.BACKUP_RESTORE,
            title = "Drive રિસ્ટોર",
            detail = "Google Drive માંથી બેકઅપ ડાઉનલોડ થઈ રહ્યું છે...",
            routeKey = "home"
        )
        _driveSyncInProgress.value = true
        appScope.launch {
            try {
                runCatching { repository.preferencesRepository.updateDriveBackupFileUri(fileUri) }
                repository.driveRestoreFromFileNow(fileUri)
                    .onSuccess { count ->
                        val msg = if (count > 0) {
                            "✅ Drive માંથી બેકઅપ પાછું મેળવાયું ($count રેકોર્ડ) — તમારો ડેટા પાછો આવી ગયો છે!"
                        } else {
                            "Drive માં કોઈ બેકઅપ ફાઇલ મળી નથી — પહેલાં Drive બેકઅપ બટન દબાવો."
                        }
                        statusMsg.value = msg
                        taskManager?.finishTask(taskId, "રિસ્ટોર પૂર્ણ", msg, isError = count <= 0)
                    }
                    .onFailure { error ->
                        val msg = driveErrorMessage(error, isBackup = false)
                        statusMsg.value = msg
                        taskManager?.finishTask(taskId, "રિસ્ટોર ભૂલ", msg, isError = true)
                    }
            } finally {
                _driveSyncInProgress.value = false
            }
        }
    }

    private fun driveErrorMessage(error: Throwable, isBackup: Boolean): String {
        val action = if (isBackup) "બેકઅપ" else "રિસ્ટોર"
        val rawMessage = error.message ?: ""
        return when {
            error is FolderPermissionLostException ->
                "Drive ફાઇલની પરવાનગી નથી મળી. ફરી Drive $action દબાવો અને પહેલેથી સેવ કરેલી " +
                    "MyUPSC_Backup.zip જ પસંદ કરો — એ જ ફાઇલ ઉપર લખાશે, નવી ફાઇલ નહીં બને. " +
                    "(Google Drive એપ બંધ હોય તો ચાલુ કરો.)"
            rawMessage.contains("Unknown authority") ->
                "Drive સ્ટોરેજ મળતું નથી — Google Drive એપ ચાલુ છે અને અપડેટ છે કે તપાસો, પછી ફરી Drive $action દબાવો."
            else -> {
                val hint = if (error is IOException) " (ઇન્ટરનેટ ચાલુ છે કે તપાસો)" else ""
                "Drive $action નિષ્ફળ: ${rawMessage.ifBlank { "અજ્ઞાત ભૂલ" }}$hint"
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

    fun resetDailyProgress() = launchSafe {
        repository.resetDailyProgressOnly()
        statusMsg.value = "આજની પ્રગતિ રીસેટ થઈ"
    }

    fun resetStudyPlans() = launchSafe {
        repository.resetStudyPlansOnly()
        statusMsg.value = "સ્ટડી પ્લાન રીસેટ થયા"
    }

    fun factoryReset() = launchSafe {
        repository.factoryResetAllData()
        statusMsg.value = "એપ ફેક્ટરી રીસેટ થઈ (15 વિષયો / 284 માઇક્રોથીમ્સ પુનઃસ્થાપિત)"
    }

    fun deleteAllPyqs() = launchSafe {
        repository.deleteAllPyqs()
        statusMsg.value = "બધા PYQ પ્રશ્નો કાયમી રીતે ડિલીટ થઈ ગયા!"
    }
}

private data class M4<A, B, C, D>(
    val a: A,
    val b: B,
    val c: C,
    val d: D
)

/** Both stages' subject/microtheme rows, kept apart so the stage switch can pick one. */
private data class MainsCatalog(
    val subjects: List<SubjectEntity>,
    val mainsSubjects: List<SubjectEntity>,
    val microthemes: List<MicrothemeEntity>,
    val mainsMicrothemes: List<MicrothemeEntity>
)

private data class M5<A, B, C, D, E>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
    val e: E
)

