package com.example

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.util.Log
import com.example.data.background.AppUpdateDownloadManager
import com.example.data.background.BackgroundTaskManager
import com.example.data.db.UpscDatabase
import com.example.data.mains.MainsAiService
import com.example.data.mains.MainsFirestoreRepository
import com.example.data.notebook.NotebookRepository
import com.example.data.notebook.SearchablePdfGenerator
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.tts.GlobalTtsManager
import com.example.data.repository.AppRepository
import com.example.worker.AppUpdateWorker
import com.example.worker.RevisionNotificationScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class UpscApplication : Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: UpscDatabase by lazy { UpscDatabase.getInstance(this) }
    val preferencesRepository: UserPreferencesRepository by lazy { UserPreferencesRepository(this) }
    val repository: AppRepository by lazy { AppRepository(this, database, preferencesRepository) }
    val mainsFirestoreRepository: MainsFirestoreRepository by lazy { MainsFirestoreRepository(this) }
    val mainsAiService: MainsAiService by lazy { MainsAiService(this) }
    val backgroundTaskManager: BackgroundTaskManager by lazy { BackgroundTaskManager(this) }
    val appUpdateDownloadManager: AppUpdateDownloadManager by lazy {
        AppUpdateDownloadManager(this, applicationScope, backgroundTaskManager)
    }

    /** Notebook digitization (Modules 1–5): OCR, PDF import, exports, search. */
    val notebookRepository: NotebookRepository by lazy {
        NotebookRepository(
            this,
            database,
            androidx.work.WorkManager.getInstance(this)
        )
    }

    /** Genuine searchable-PDF generator (Module 3). */
    val searchablePdfGenerator: SearchablePdfGenerator by lazy { SearchablePdfGenerator(this) }

    /** The app's single global TextToSpeech engine (Module 6). */
    val ttsManager: GlobalTtsManager by lazy { GlobalTtsManager(this) }

    private var startedActivityCount = 0

    override fun onCreate() {
        super.onCreate()
        // Track whether the app is visible so background tasks know when to post completion notifications.
        runCatching {
            registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityStarted(activity: Activity) {
                    startedActivityCount++
                    backgroundTaskManager.setAppInForeground(startedActivityCount > 0)
                }
                override fun onActivityResumed(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivityStopped(activity: Activity) {
                    startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
                    backgroundTaskManager.setAppInForeground(startedActivityCount > 0)
                }
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            })
        }.onFailure { error -> Log.e(TAG, "Unable to track app visibility", error) }
        // Install Firebase App Check once before any Firebase service (Auth, Firestore, AI) is accessed.
        runCatching { com.example.data.firebase.configureAppCheck(this, null) }
            .onFailure { error -> Log.e(TAG, "Unable to configure Firebase App Check", error) }
        applicationScope.launch {
            // A seed/migration problem must not terminate the process through an uncaught
            // coroutine exception. Each task is independent so one failure cannot block others.
            runCatching { repository.ensureInitialSeedData() }.onFailure { error ->
                Log.e(TAG, "Unable to initialize local catalog", error)
            }
            runCatching { repository.rolloverMissedRevisions() }.onFailure { error ->
                Log.e(TAG, "Unable to roll over missed revisions", error)
            }
            runCatching { com.example.data.update.ApkInstallerUtils.cleanupStaleCachedApks(this@UpscApplication) }
                .onFailure { error -> Log.e(TAG, "Unable to clean cached update APKs", error) }
        }
        runCatching {
            backgroundTaskManager.ensureNotificationChannel()
            RevisionNotificationScheduler.createNotificationChannel(this)
        }.onFailure { error -> Log.e(TAG, "Unable to create notification channel", error) }
        runCatching {
            RevisionNotificationScheduler.scheduleDailyCheck(this)
        }.onFailure { error -> Log.e(TAG, "Unable to schedule revision reminders", error) }
        runCatching {
            AppUpdateWorker.schedule(this)
        }.onFailure { error -> Log.e(TAG, "Unable to schedule update checks", error) }
    }

    private companion object {
        const val TAG = "UpscApplication"
    }
}
