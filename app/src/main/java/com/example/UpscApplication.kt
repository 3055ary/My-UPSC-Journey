package com.example

import android.app.Application
import android.util.Log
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
    val mainsAiService: MainsAiService by lazy { MainsAiService() }

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch {
            // A seed/migration problem must not terminate the process through an uncaught
            // coroutine exception. Each task is independent so one failure cannot block others.
            runCatching { repository.ensureInitialSeedData() }.onFailure { error ->
                Log.e(TAG, "Unable to initialize local catalog", error)
            }
            runCatching { repository.rolloverMissedRevisions() }.onFailure { error ->
                Log.e(TAG, "Unable to roll over missed revisions", error)
            }
        }
        runCatching {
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
