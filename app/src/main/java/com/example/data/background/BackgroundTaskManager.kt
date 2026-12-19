package com.example.data.background

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.update.ApkInstallerUtils
import com.example.data.update.GitHubUpdateChecker
import com.example.data.update.ReleaseCheckResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

enum class AppBackgroundTaskType {
    DOCUMENT_TRANSLATOR,
    MAINS_EVALUATION,
    MAINS_OCR,
    MAINS_MODEL_ANSWER,
    MAINS_SMART_NOTE,
    PYQ_IMPORT,
    LIBRARY_IMPORT,
    PDF_EXPORT,
    BACKUP_RESTORE,
    APP_UPDATE
}

data class AppBackgroundTask(
    val id: String,
    val type: AppBackgroundTaskType,
    val title: String,
    val detail: String,
    val routeKey: String,
    val progressCurrent: Int = 0,
    val progressTotal: Int = 0,
    val startedAtMs: Long = System.currentTimeMillis()
)

class BackgroundTaskManager(
    private val context: Context
) {
    private val _activeTasks = MutableStateFlow<List<AppBackgroundTask>>(emptyList())
    val activeTasks: StateFlow<List<AppBackgroundTask>> = _activeTasks.asStateFlow()

    @Volatile
    private var _isAppInForeground: Boolean = true
    val isAppInForeground: Boolean get() = _isAppInForeground

    private val completionNotifCounter = AtomicInteger(4200)

    val hasActiveTasks: Boolean
        get() = _activeTasks.value.isNotEmpty()

    fun setAppInForeground(inForeground: Boolean) {
        _isAppInForeground = inForeground
    }

    fun ensureNotificationChannel() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (nm.getNotificationChannel(CHANNEL_ID_PROGRESS) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(
                            CHANNEL_ID_PROGRESS,
                            "ચાલુ બેકગ્રાઉન્ડ કાર્યો",
                            NotificationManager.IMPORTANCE_LOW
                        ).apply {
                            description = "AI મૂલ્યાંકન, PDF ભાષાંતર, PYQ Import અને ડાઉનલોડની પ્રગતિ"
                            setShowBadge(false)
                        }
                    )
                }
                if (nm.getNotificationChannel(CHANNEL_ID_RESULTS) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(
                            CHANNEL_ID_RESULTS,
                            "પૂર્ણ થયેલ કાર્યો",
                            NotificationManager.IMPORTANCE_DEFAULT
                        ).apply {
                            description = "બેકગ્રાઉન્ડ કાર્ય પૂર્ણ થાય ત્યારે સૂચના"
                        }
                    )
                }
            }
        }
    }

    fun startTask(
        id: String,
        type: AppBackgroundTaskType,
        title: String,
        detail: String,
        routeKey: String,
        progressCurrent: Int = 0,
        progressTotal: Int = 0
    ) {
        ensureNotificationChannel()
        val task = AppBackgroundTask(
            id = id,
            type = type,
            title = title,
            detail = detail,
            routeKey = routeKey,
            progressCurrent = progressCurrent,
            progressTotal = progressTotal.coerceAtLeast(0)
        )
        var wasEmpty = false
        _activeTasks.update { list ->
            wasEmpty = list.isEmpty()
            list.filterNot { it.id == id } + task
        }
        if (wasEmpty) {
            startKeepAliveServiceSafely()
        } else {
            runCatching { TaskKeepAliveService.refreshOngoingNotification(context, _activeTasks.value) }
        }
    }

    fun updateTask(
        id: String,
        detail: String,
        progressCurrent: Int? = null,
        progressTotal: Int? = null
    ) {
        var updated = false
        _activeTasks.update { list ->
            list.map { existing ->
                if (existing.id == id) {
                    updated = true
                    existing.copy(
                        detail = detail,
                        progressCurrent = progressCurrent ?: existing.progressCurrent,
                        progressTotal = (progressTotal ?: existing.progressTotal).coerceAtLeast(0)
                    )
                } else {
                    existing
                }
            }
        }
        if (updated) {
            runCatching { TaskKeepAliveService.refreshOngoingNotification(context, _activeTasks.value) }
        }
    }

    fun finishTask(
        id: String,
        completionTitle: String? = null,
        completionMessage: String? = null,
        isError: Boolean = false
    ) {
        var removed: AppBackgroundTask? = null
        var nowEmpty = false
        _activeTasks.update { list ->
            removed = list.find { it.id == id }
            val next = list.filterNot { it.id == id }
            nowEmpty = next.isEmpty()
            next
        }
        if (removed == null) return

        if (nowEmpty) {
            stopKeepAliveServiceSafely()
        } else {
            runCatching { TaskKeepAliveService.refreshOngoingNotification(context, _activeTasks.value) }
        }

        val notifyUser = !completionMessage.isNullOrBlank() && !_isAppInForeground
        if (notifyUser) {
            val title = completionTitle?.takeIf { it.isNotBlank() }
                ?: if (isError) "${removed!!.title} — ભૂલ" else "${removed!!.title} — પૂર્ણ"
            runCatching {
                TaskKeepAliveService.postCompletionNotification(
                    context = context,
                    notifId = completionNotifCounter.incrementAndGet(),
                    title = title,
                    message = completionMessage!!
                )
            }
        }
    }

    private fun startKeepAliveServiceSafely() {
        runCatching {
            val intent = TaskKeepAliveService.createStartIntent(context)
            ContextCompat.startForegroundService(context, intent)
        }.onFailure { err ->
            // On Android 12+ if started from background, gracefully show ongoing notification without crashing.
            Log.w(TAG, "Foreground service start unavailable (${err.javaClass.simpleName}); posting ongoing notification")
            runCatching { TaskKeepAliveService.refreshOngoingNotification(context, _activeTasks.value) }
        }
    }

    private fun stopKeepAliveServiceSafely() {
        runCatching {
            context.stopService(TaskKeepAliveService.createStartIntent(context))
        }
        runCatching { TaskKeepAliveService.cancelOngoingNotification(context) }
    }

    companion object {
        const val TAG = "BackgroundTaskMgr"
        const val CHANNEL_ID_PROGRESS = "upsc_background_tasks_progress"
        const val CHANNEL_ID_RESULTS = "upsc_background_tasks_results"
        const val ONGOING_NOTIFICATION_ID = 4100

        /**
         * Pure helper for banner visibility: hides the global banner when the user is already
         * looking at the screen where the task runs, and surfaces any backgrounded task otherwise.
         */
        fun resolvePrimaryVisibleBannerTask(
            tasks: List<AppBackgroundTask>,
            currentRouteKey: String?
        ): AppBackgroundTask? {
            if (tasks.isEmpty()) return null
            return tasks.lastOrNull { it.routeKey != currentRouteKey }
        }

        /**
         * Pure helper formatting the ongoing foreground notification title & detail text.
         */
        fun computeAggregateNotificationContent(tasks: List<AppBackgroundTask>): Pair<String, String> {
            if (tasks.isEmpty()) return "My UPSC Journey" to "તૈયાર"
            if (tasks.size == 1) {
                val t = tasks.first()
                val pctSuffix = if (t.progressTotal > 0 && t.progressCurrent > 0) {
                    val pct = ((t.progressCurrent.toFloat() / t.progressTotal.toFloat()) * 100f).toInt().coerceIn(0, 100)
                    " ($pct%)"
                } else ""
                return "${t.title}$pctSuffix" to t.detail.ifBlank { "બેકગ્રાઉન્ડમાં ચાલુ છે..." }
            }
            val names = tasks.take(2).joinToString(" • ") { it.title }
            val extra = if (tasks.size > 2) " +${tasks.size - 2}" else ""
            return "${tasks.size} કાર્યો બેકગ્રાઉન્ડમાં ચાલુ છે" to "$names$extra"
        }
    }
}

data class AppUpdateDownloadState(
    val isDownloading: Boolean = false,
    val progress: Int = 0,
    val versionCode: Int = 0,
    val versionName: String = "",
    val downloadedApkFile: File? = null,
    val errorMessage: String? = null
)

class AppUpdateDownloadManager(
    private val context: Context,
    private val appScope: CoroutineScope,
    private val taskManager: BackgroundTaskManager
) {
    private val _state = MutableStateFlow(AppUpdateDownloadState())
    val state: StateFlow<AppUpdateDownloadState> = _state.asStateFlow()

    private var downloadJob: Job? = null

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun startDownload(avail: ReleaseCheckResult.UpdateAvailable) {
        val current = _state.value
        if (current.isDownloading && current.versionCode == avail.latestVersionCode) return

        downloadJob?.cancel()
        _state.value = AppUpdateDownloadState(
            isDownloading = true,
            progress = 0,
            versionCode = avail.latestVersionCode,
            versionName = avail.latestVersionName
        )

        val taskId = "app_update_${avail.latestVersionCode}"
        taskManager.startTask(
            id = taskId,
            type = AppBackgroundTaskType.APP_UPDATE,
            title = "એપ અપડેટ v${avail.latestVersionName}",
            detail = "ડાઉનલોડ શરૂ થઈ રહ્યું છે...",
            routeKey = "settings",
            progressCurrent = 0,
            progressTotal = 100
        )

        downloadJob = appScope.launch {
            try {
                val outcome = withContext(Dispatchers.IO) {
                    val cached = GitHubUpdateChecker.getCachedVerifiedApkIfReady(context, avail.latestVersionCode)
                    if (cached != null) return@withContext Result.success(cached)

                    val dlRes = GitHubUpdateChecker.downloadApk(context, avail.apkDownloadUrl) { p ->
                        val clamped = p.coerceIn(0, 100)
                        _state.update { it.copy(progress = clamped) }
                        taskManager.updateTask(
                            id = taskId,
                            detail = "ડાઉનલોડ થઈ રહ્યું છે... $clamped%",
                            progressCurrent = clamped,
                            progressTotal = 100
                        )
                    }
                    dlRes.mapCatching { apkFile ->
                        ApkInstallerUtils.verifyDownloadedApk(
                            context = context,
                            apkFile = apkFile,
                            expectedMinVersionCode = avail.latestVersionCode
                        ).onFailure { apkFile.delete() }.getOrThrow()
                        apkFile
                    }
                }

                outcome.onSuccess { apkFile ->
                    _state.value = AppUpdateDownloadState(
                        isDownloading = false,
                        progress = 100,
                        versionCode = avail.latestVersionCode,
                        versionName = avail.latestVersionName,
                        downloadedApkFile = apkFile
                    )
                    taskManager.finishTask(
                        id = taskId,
                        completionTitle = "અપડેટ v${avail.latestVersionName} તૈયાર છે",
                        completionMessage = "એપ ખોલીને 'Install Update' દબાવો."
                    )
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "ડાઉનલોડ અથવા APK ચકાસણી નિષ્ફળ."
                    _state.value = AppUpdateDownloadState(
                        isDownloading = false,
                        versionCode = avail.latestVersionCode,
                        versionName = avail.latestVersionName,
                        errorMessage = msg
                    )
                    taskManager.finishTask(
                        id = taskId,
                        completionTitle = "અપડેટ ડાઉનલોડ નિષ્ફળ",
                        completionMessage = msg,
                        isError = true
                    )
                }
            } catch (c: CancellationException) {
                _state.update { it.copy(isDownloading = false) }
                taskManager.finishTask(id = taskId)
                throw c
            }
        }
    }
}
