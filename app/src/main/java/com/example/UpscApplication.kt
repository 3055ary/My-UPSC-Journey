package com.example

import android.app.Application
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

    override fun onCreate() {
        super.onCreate()
        // Install Firebase App Check once before any Firebase service (Auth, Firestore, AI) is accessed.
        com.example.data.firebase.configureAppCheck(this, null)
        applicationScope.launch {
            repository.ensureInitialSeedData()
            repository.rolloverMissedRevisions()
            runCatching { com.example.data.update.ApkInstallerUtils.cleanupStaleCachedApks(this@UpscApplication) }
        }
        runCatching {
            RevisionNotificationScheduler.createNotificationChannel(this)
            RevisionNotificationScheduler.scheduleDailyCheck(this)
            AppUpdateWorker.schedule(this)
        }
    }
}
