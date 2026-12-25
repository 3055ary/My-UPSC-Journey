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
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import android.os.Handler
import android.os.Looper
import android.widget.Toast

/**
 * First-launch initialization progress. The app gate shows this until all
 * seed/bank work finishes, so the user SEES why the first open after install
 * takes time instead of staring at a slow load with zero feedback.
 */
data class StartupStatus(
    val ready: Boolean,
    val step: Int,
    val total: Int,
    val label: String
) {
    companion object {
        /** initial catalog + 5 paper banks + UPSC CSAT 2014–2024 bank = 7 phases (ready = step 7). */
        const val TOTAL_STEPS = 7
    }
}

class UpscApplication : Application() {
    /**
     * Last-resort handler for failures on [applicationScope]. An uncaught
     * exception in any background/import coroutine used to reach the default
     * handler and kill the process (the "app crashed while importing" class of
     * reports). Log it and tell the user instead of crashing.
     */
    private val backgroundErrorHandler = CoroutineExceptionHandler { _, error ->
        Log.e(TAG, "Unhandled application-scope coroutine failure", error)
        Handler(Looper.getMainLooper()).post {
            runCatching {
                Toast.makeText(this, "અણધાર્યી ભૂલ આવી — કૃપા કરીને ફરી પ્રયાસ કરો.", Toast.LENGTH_LONG).show()
            }
        }
    }

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + backgroundErrorHandler)

    /** First-launch readiness + phase progress, collected by the app gate (AppStartupScreen). */
    val startupStatus = MutableStateFlow(
        StartupStatus(
            ready = false,
            step = 0,
            total = StartupStatus.TOTAL_STEPS,
            label = "શરૂઆતની તૈયારીચાલુ છે…"
        )
    )

    /** Flips the gate open (idempotent; also used by the gate's safety timeout). */
    fun markStartupReady() {
        startupStatus.value = StartupStatus(
            ready = true,
            step = StartupStatus.TOTAL_STEPS,
            total = StartupStatus.TOTAL_STEPS,
            label = "તૈયાર"
        )
    }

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
        NotebookRepository(this, database)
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
        // Robolectric tests must reach the shell immediately (and never seed the
        // 5 banks) — same guard the bank block below already uses.
        val gateSkipped = android.os.Build.FINGERPRINT == "robolectric"
        if (gateSkipped) markStartupReady()
        applicationScope.launch {
            fun publish(step: Int, label: String) {
                if (!gateSkipped) startupStatus.value = StartupStatus(false, step, StartupStatus.TOTAL_STEPS, label)
            }
            // A seed/migration problem must not terminate the process through an uncaught
            // coroutine exception. Each task is independent so one failure cannot block others.
            runCatching {
                publish(1, "પ્રારંભિક ડેટા તૈયાર થઈરહ્યો છે…")
                repository.ensureInitialSeedData()
            }.onFailure { error ->
                Log.e(TAG, "Unable to initialize local catalog", error)
            }
            // Skipped under Robolectric: unit tests expect an empty PYQ bank and call
            // ensureDysoPyqBank() themselves when they need it.
            if (!gateSkipped) {
                publish(2, "DY.SO. 2025 પેપર-બેન્ક…")
                runCatching { repository.ensureDysoPyqBank() }.onFailure { error ->
                    Log.e(TAG, "Unable to add the DY.SO. question paper", error)
                }
                publish(3, "STI + STI 2026 પેપર-બેન્ક…")
                runCatching { repository.ensureStiPyqBank() }.onFailure { error ->
                    Log.e(TAG, "Unable to add the STI question paper", error)
                }
                runCatching { repository.ensureSti2026PyqBank() }.onFailure { error ->
                    Log.e(TAG, "Unable to add the STI 2026 question paper", error)
                }
                publish(4, "GPSC 2026 + GPSC 2025 પેપર-બેન્ક…")
                runCatching { repository.ensureGpsc2026PyqBank() }.onFailure { error ->
                    Log.e(TAG, "Unable to add the GPSC 2026 question paper", error)
                }
                runCatching { repository.ensureGpsc2025PyqBank() }.onFailure { error ->
                    Log.e(TAG, "Unable to add the GPSC 2025 question paper", error)
                }
                publish(5, "UPSC CSAT (2014–2024) 874 પ્રશ્ન-બેન્ક…")
                runCatching { repository.ensureUpscCsatPyqBank() }.onFailure { error ->
                    Log.e(TAG, "Unable to add the UPSC CSAT (2014-2024) question bank", error)
                }
                publish(6, "રિવિઝન નોંધ + APK સફાઈ…")
            }
            // One-time recovery of microtheme links wiped by the pre-v1.0.145 REPLACE bug.
            runCatching {
                val rebuilt = repository.rebuildMicrothemeLinksFromTopicNames()
                if (rebuilt > 0) Log.i(TAG, "Rebuilt $rebuilt microtheme link(s) from topicName")
            }.onFailure { error ->
                Log.e(TAG, "Microtheme link rebuild failed: ${error.message}", error)
            }
            // Second pass: restore links from practice-session microtheme scope + heal subjects.
            runCatching {
                val restored = repository.recoverLinksFromPracticeSessions()
                if (restored > 0) Log.i(TAG, "Restored $restored microtheme link(s) from practice sessions")
            }.onFailure { error ->
                Log.e(TAG, "Practice-session link recovery failed: ${error.message}", error)
            }
            runCatching { repository.rolloverMissedRevisions() }.onFailure { error ->
                Log.e(TAG, "Unable to roll over missed revisions", error)
            }
            runCatching { com.example.data.update.ApkInstallerUtils.cleanupStaleCachedApks(this@UpscApplication) }
                .onFailure { error -> Log.e(TAG, "Unable to clean cached update APKs", error) }
            // Always open the gate, even after a swallowed failure above.
            markStartupReady()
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
