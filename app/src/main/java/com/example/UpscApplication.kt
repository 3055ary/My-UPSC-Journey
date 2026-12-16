package com.example

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.example.data.background.AppUpdateDownloadManager
import com.example.data.background.BackgroundTaskManager
import com.example.data.db.UpscDatabase
import com.example.data.mains.MainsAiService
import com.example.data.mains.MainsFirestoreRepository
import com.example.data.preferences.UserPreferencesRepository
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
        }
        // Install Firebase App Check once before any Firebase service (Auth, Firestore, AI) is accessed.
        com.example.data.firebase.configureAppCheck(this, null)
        applicationScope.launch {
            repository.ensureInitialSeedData()
            repository.rolloverMissedRevisions()
            runCatching { com.example.data.update.ApkInstallerUtils.cleanupStaleCachedApks(this@UpscApplication) }
        }
        runCatching {
            backgroundTaskManager.ensureNotificationChannel()
            RevisionNotificationScheduler.createNotificationChannel(this)
            RevisionNotificationScheduler.scheduleDailyCheck(this)
            AppUpdateWorker.schedule(this)
        }
    }
}
