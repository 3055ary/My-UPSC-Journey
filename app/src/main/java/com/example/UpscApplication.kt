package com.example

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.example.data.background.AppUpdateDownloadManager
import com.example.data.background.BackgroundTaskManager
import com.example.data.db.UpscDatabase
import com.example.data.diagnostics.AppSelfRepair
import com.example.data.diagnostics.CrashLogStore
import com.example.data.diagnostics.StartupTimings
import com.example.data.mains.MainsAiService
import com.example.data.mains.MainsFirestoreRepository
import com.example.data.notebook.NotebookRepository
import com.example.data.notebook.SearchablePdfGenerator
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.tts.GlobalTtsManager
import com.example.worker.AppUpdateWorker
import com.example.worker.RevisionNotificationScheduler
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * First-launch initialization progress. The app gate shows this until the fresh-install
 * seed/bank work finishes, so the user SEES why the first open after install takes time
 * instead of staring at a slow load with zero feedback.
 */
data class StartupStatus(
    val ready: Boolean,
    val step: Int,
    val total: Int,
    val label: String
) {
    companion object {
        /**
         * Startup is now 3 phases on purpose: catalog seed (1) → bundled paper banks (2)
         * → ready (3). The old 7-phase chain also made every launch wait for full-table
         * housekeeping (link rebuild, practice recovery, revision rollover, APK cleanup)
         * before the gate opened, which made a normal launch feel like a slow load.
         * That housekeeping still runs — it now runs in the background *after* the gate
         * opens, so the home screen paints immediately.
         */
        const val TOTAL_STEPS = 3

        /**
         * How long the post-gate housekeeping (link rebuild, practice recovery, revision
         * rollover, APK cleanup) waits before touching the database. The gate is already open
         * when it runs, so this only buys the first screens a quiet IO window instead of
         * queueing full-table scans behind the user's very first taps.
         */
        const val HOUSEKEEPING_START_DELAY_MS = 6_000L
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
        // Kept on disk so a silent background failure can actually be seen and reported.
        runCatching { CrashLogStore.recordBackgroundError(this, "applicationScope", error) }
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
            label = "શરૂઆતની તૈયારી ચાલુ છે…"
        )
    )

    /** Flips the gate open (idempotent; also used by the gate's safety timeout). */
    fun markStartupReady() {
        if (startupStatus.value.ready) return
        StartupTimings.markGateOpen()
        CrashLogStore.markSessionReady()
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

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // Earliest possible moment: also covers ContentProvider-init crashes,
        // which run before Application.onCreate. install() is idempotent.
        runCatching { CrashLogStore.install(this) }
    }

    override fun onCreate() {
        super.onCreate()
        // FIRST: record why the process died, so a crash can be diagnosed from the phone
        // (Settings → ડાયગ્નોસ્ટિક્સ) instead of guessed at.
        CrashLogStore.install(this)
        // Native crashes, ANRs and low-memory kills bypass the Java handler; pick them up
        // from the system's exit history (off the main thread, once per death).
        CrashLogStore.recordLaunch(this)
        applicationScope.launch { CrashLogStore.recordHistoricalExits(this@UpscApplication) }
        // Memory-pressure signals from the system (before a low-memory kill), with the
        // numbers needed to see what used the RAM. Logged to the event list, off the main thread.
        registerComponentCallbacks(object : android.content.ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                // Cached (background) kills follow BACKGROUND/MODERATE/COMPLETE, not only RUNNING_LOW.
                applicationScope.launch { CrashLogStore.recordMemoryPressure(this@UpscApplication, level) }
                // Give back reloadable memory before the system has to kill the process.
                if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                    com.example.data.translator.TranslatorLocalStore.releaseMemory()
                }
            }

            override fun onConfigurationChanged(newConfig: android.content.res.Configuration) = Unit

            override fun onLowMemory() {
                com.example.data.translator.TranslatorLocalStore.releaseMemory()
                applicationScope.launch { CrashLogStore.recordMemoryPressure(this@UpscApplication, -1) }
            }
        })
        // Start the launch stopwatch before anything else touches the database.
        StartupTimings.markProcessStart()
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
            // Once the gate is open it must never be closed again by a later phase
            // update (that used to leave the user staring at the splash again).
            var gateOpen = gateSkipped
            fun publish(step: Int, label: String) {
                if (gateOpen) return
                startupStatus.value = StartupStatus(false, step, StartupStatus.TOTAL_STEPS, label)
            }
            fun openGate() {
                gateOpen = true
                markStartupReady()
            }

            // FAST PATH — a returning user is already seeded. Open the shell on the first
            // frame and let the (idempotent) seed/bank verification run in the background,
            // instead of holding the splash screen until every bank check has finished.
            // A fresh install keeps the gate closed, so nothing renders against an empty
            // catalog.
            if (!gateSkipped) {
                val alreadySeeded = runCatching {
                    preferencesRepository.preferencesFlow.first().initialCatalogSeeded
                }.getOrDefault(false)
                if (alreadySeeded) openGate()
            }

            // A seed/migration problem must not terminate the process through an uncaught
            // coroutine exception. Each task is independent so one failure cannot block others.
            publish(1, "પ્રારંભિક ડેટા તૈયાર થઈ રહ્યો છે…")
            guarded("initial catalog seed") { repository.ensureInitialSeedData() }
            // Skipped under Robolectric: unit tests expect an empty PYQ bank and call
            // ensureDysoPyqBank() themselves when they need it.
            if (!gateSkipped) {
                publish(2, "પેપર-બેન્ક તૈયાર થઈ રહી છે…")
                guarded("the DY.SO. question paper") { repository.ensureDysoPyqBank() }
                guarded("the STI question paper") { repository.ensureStiPyqBank() }
                guarded("the STI 2026 question paper") { repository.ensureSti2026PyqBank() }
                guarded("the GPSC 2026 question paper") { repository.ensureGpsc2026PyqBank() }
                guarded("the GPSC 2025 question paper") { repository.ensureGpsc2025PyqBank() }
                guarded("the UPSC CSAT (2014-2024) question bank") { repository.ensureUpscCsatPyqBank() }
                // After every bank above is loaded, so fresh installs classify bundled questions too.
                guarded("question types for stored PYQs") {
                    val typed = repository.backfillQuestionTypesIfNeeded()
                    if (typed > 0) Log.i(TAG, "Assigned a question type to $typed PYQ(s)")
                }
                guarded("moving compatible reasoning questions to CSAT") {
                    val report = repository.ensureReasoningQuestionsMovedToCsat()
                    if (report.movedCount > 0) {
                        Log.i(TAG, "Moved ${report.movedCount} compatible reasoning question(s) to CSAT microthemes")
                    }
                }
                // Last, so every seed above (catalog, papers, CSAT) is already in place: the
                // user wants the app without subjects/microthemes, and the removed UPSC
                // subject-wise bank's questions gone. Runs once per install.
                guarded("the one-time syllabus cleanup") {
                    if (repository.applySyllabusResetIfNeeded()) {
                        Log.i(TAG, "Syllabus cleanup: subjects/microthemes removed, UPSC subject-wise bank deleted")
                    }
                }
                // …and then the user's own subject list, in Prelims and Mains both. Runs after
                // the cleanup, which is what would otherwise delete it.
                guarded("the subject catalog (Prelims + Mains)") {
                    val added = repository.ensureSubjectCatalogSeeded()
                    if (added > 0) Log.i(TAG, "Added $added subject row(s): 21 subjects in Prelims and Mains")
                }
                // The user's CSAT plan: the 52 CSAT themes in both stages, the app's CSAT
                // questions filed under the theme each one names, and every other microtheme
                // deleted. Runs after the catalog (it files into the CSAT subject) and once only.
                guarded("the CSAT themes plan") {
                    if (repository.applyCsatOnlyMicrothemePlanIfNeeded()) {
                        Log.i(TAG, "CSAT plan: 52 themes filed in Prelims and Mains, other microthemes removed")
                    }
                }
                // Rows of the retired subject-wise UPSC bank that builds before the syllabus reset
                // left behind (the reset skipped them on installs already past its version).
                guarded("the retired UPSC bank purge") {
                    val removed = repository.purgeRetiredUpscBankRowsIfNeeded()
                    if (removed > 0) Log.i(TAG, "Purged $removed retired UPSC bank question row(s)")
                }
                // One-time, targeted: brings back CSAT #50 "વિધાન અને તર્ક" and its one bank question
                // (deleted by the user). Runs after the plan above, which would otherwise remove it.
                guarded("the restored CSAT microtheme #50") {
                    if (repository.restoreDeletedCsatStatementAndArgumentIfNeeded()) {
                        Log.i(TAG, "Restored CSAT microtheme #50 and its bank question")
                    }
                }
                // One-time CSAT link repair: re-files CSAT questions under their classified
                // themes (e.g. #52 lost its Prelims links when its Mains copy was deleted).
                // Insert-only; questions themselves are never touched.
                guarded("the CSAT microtheme link repair") {
                    if (repository.restoreCsatQuestionLinksIfNeeded()) {
                        Log.i(TAG, "Restored missing CSAT microtheme links")
                    }
                }
                // …and the topic → microtheme catalogue the user sent: the topics they named, and
                // inside each one their microthemes, in Prelims and Mains both. Runs once.
                guarded("the topic and microtheme catalogue") {
                    val seeded = repository.applySyllabusTopicSeedIfNeeded()
                    if (seeded.topicsAdded > 0 || seeded.microthemesAdded > 0) {
                        Log.i(
                            TAG,
                            "Catalogue: ${seeded.topicsAdded} topic(s), ${seeded.microthemesAdded} " +
                                "microtheme row(s) in Prelims and Mains, ${seeded.microthemesFiled} filed"
                        )
                    }
                }
                // …and the bundled CivilsDaily microtheme PYQ books (11 PDFs): every question
                // filed under the microtheme its PDF names, inside its topic. Runs after the
                // catalogue above (it files into those subjects/topics) and once per book.
                guarded("the CivilsDaily microtheme question books") {
                    repository.ensureCivilsDailyMicrothemeBank()
                }
            }
            // ---- Gate opens HERE (no-op when the fast path already opened it). ----
            publish(3, "એપ તૈયાર છે…")
            openGate()

            // Everything below is idempotent housekeeping, and each item full-scans
            // questions, links or sessions. It used to run the instant the gate opened, so the
            // user's very first taps competed with back-to-back table scans on the same Room
            // executor and the app kept "feeling busy" right after launch. The gate is already
            // open here, so let the first screens settle first, and keep the repairs sequential
            // (they touch the same tables).
            applicationScope.launch {
                delay(StartupStatus.HOUSEKEEPING_START_DELAY_MS)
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
                // Auto-repair bot: fixes data defects (orphan links, blank stages,
                // resurrected deleted subjects, stale cache) without user action.
                // Runs after a crash, or at most once a day; Settings can run it
                // on demand. Fully guarded — a repair failure must never break launch.
                runCatching {
                    val nowMs = System.currentTimeMillis()
                    val lastRepairAt = CrashLogStore.lastRepairTimestamp(this@UpscApplication)
                    val crashedSinceRepair =
                        CrashLogStore.entries(this@UpscApplication).firstOrNull()?.let { it.timestampMs > lastRepairAt } == true
                    if (lastRepairAt == 0L || crashedSinceRepair || nowMs - lastRepairAt > 24L * 60 * 60 * 1000) {
                        AppSelfRepair(
                            context = this@UpscApplication,
                            db = database,
                            repository = repository,
                            deletedBundledIds = {
                                preferencesRepository.preferencesFlow.first().deletedBundledSubjectIdSet()
                            }
                        ).run(nowMs)
                    }
                }.onFailure { error ->
                    CrashLogStore.recordNonFatal("AutoRepair", error)
                }
            }
        }
        runCatching {
            backgroundTaskManager.ensureNotificationChannel()
            RevisionNotificationScheduler.createNotificationChannel(this)
        }.onFailure { error -> Log.e(TAG, "Unable to create notification channel", error) }
        // WorkManager initialises its own database on first use; doing that on the main
        // thread during onCreate adds tens to hundreds of milliseconds to every cold start.
        // Scheduling is not time-critical, so it happens on the application scope instead —
        // the first frame no longer waits for it.
        applicationScope.launch {
            runCatching {
                RevisionNotificationScheduler.scheduleDailyCheck(this@UpscApplication)
            }.onFailure { error -> Log.e(TAG, "Unable to schedule revision reminders", error) }
            runCatching {
                AppUpdateWorker.schedule(this@UpscApplication)
            }.onFailure { error -> Log.e(TAG, "Unable to schedule update checks", error) }
        }
    }

    /**
     * Runs one startup step and never lets it kill the process.
     *
     * [runCatching] only catches [Exception]; an [OutOfMemoryError] while parsing a large
     * bundled bank (the CSAT asset is >3 MB of JSON) or a [StackOverflowError] escaped it
     * and terminated the app a few seconds after the user opened it. Errors are caught
     * and reported here as well, so a heavy seed can at worst be skipped and retried on
     * the next launch instead of crashing the app.
     */
    private inline fun guarded(label: String, block: () -> Unit) {
        try {
            block()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.e(TAG, "Startup step failed: $label", error)
            runCatching { CrashLogStore.recordBackgroundError(this, "startup/$label", error) }
        }
    }

    private companion object {
        const val TAG = "UpscApplication"
    }
}
