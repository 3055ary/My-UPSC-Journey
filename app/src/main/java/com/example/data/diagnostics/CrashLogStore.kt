package com.example.data.diagnostics

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Build
import android.os.Process
import android.os.StatFs
import android.util.Log
import com.example.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One recorded fatal crash.
 *
 * [detail] is the full report text (device, app version, stack trace) — exactly what is
 * needed to fix the cause. It is written to app-private storage only: nothing is uploaded.
 */
data class CrashLogEntry(
    val fileName: String,
    val timestampMs: Long,
    val headline: String,
    val detail: String
)

/**
 * Records why the app died, in the app's own private storage, so a crash can be
 * diagnosed from the phone instead of guessed at.
 *
 * The app had no crash reporting at all: every "the app crashes by itself" report so far
 * had to be answered by code-auditing the whole project. From now on the last crashes are
 * written to `filesDir/crash_logs/` and are shown in Settings → ડાયગ્નોસ્ટિક્સ, where they
 * can be copied with one tap.
 *
 * Nothing here is allowed to throw: it runs inside the uncaught-exception handler, and the
 * process is already dying.
 */
object CrashLogStore {

    private const val TAG = "CrashLogStore"
    private const val DIR = "crash_logs"
    private const val MAX_FILES = 5
    private const val BACKGROUND_FILE = "last_background_error.txt"
    private const val EVENT_FILE = "event_log.txt"
    private const val REPAIR_FILE = "last_auto_repair.txt"
    private const val SESSION_FILE = "session.txt"
    private const val EXIT_PREFS = "crash_diagnostics"
    private const val EXIT_SEEN_KEY = "exit_seen_up_to"
    private const val LAUNCHES_KEY = "launch_history"
    private const val MEMORY_SIGNALS_KEY = "memory_signals"
    private const val MAX_LAUNCH_RECORDS = 30
    private const val MAX_MEMORY_SIGNALS = 12
    private const val STAGE_STARTED = "STARTED"
    private const val STAGE_READY = "READY"
    private const val MAX_EVENT_LINES = 80
    private const val MAX_REPORT_CHARS = 100_000
    private const val MAX_DETAIL_CHARS = 60_000
    // Must match the Room builder name in UpscDatabase.
    private const val DB_NAME = "my_upsc_journey.db"

    /** Application context kept only so non-fatal failures can be recorded from anywhere. */
    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var sessionBegun = false

    private data class SessionInfo(val startMs: Long, val stage: String, val versionName: String)

    /** Chains a recording handler in front of whatever handler is currently installed. */
    fun install(application: Application) {
        appContext = application.applicationContext
        if (!sessionBegun) {
            sessionBegun = true
            runCatching { beginSession(application.applicationContext, System.currentTimeMillis()) }
        }
        runCatching {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            if (previous is RecordingHandler) return
            Thread.setDefaultUncaughtExceptionHandler(RecordingHandler(application, previous))
        }.onFailure { error -> Log.e(TAG, "Unable to install crash recorder", error) }
    }

    private class RecordingHandler(
        private val application: Application,
        private val previous: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, error: Throwable) {
            runCatching { record(application, thread, error) }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                Process.killProcess(Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }

    /** Writes the fatal report to disk. Never throws. */
    fun record(context: Context, thread: Thread, error: Throwable) {
        runCatching {
            val now = System.currentTimeMillis()
            val fileName = fileNameFor(now, error)
            // Stage 1: tiny marker first — survives even if building the full
            // report fails (e.g. under the OOM that caused the crash).
            val tiny = buildString {
                appendLine("CRASH: ${error.javaClass.name}: ${error.message.orEmpty().take(400)}")
                appendLine(stamp(now))
                appendLine("App : v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • ${Build.MODEL} • Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                appendLine("Thread: ${thread.name}")
            }
            writeCrashFiles(context, fileName, tiny)
            // Stage 2: full report replaces the tiny marker.
            writeCrashFiles(context, fileName, buildReport(now, thread, error))
            prune(context)
        }.onFailure { failure -> Log.e(TAG, "Unable to write crash report", failure) }
    }

    /**
     * Session breadcrumb: records that a process started. If the NEXT process
     * finds the previous session still in STARTED stage (never reached ready),
     * the previous process died during startup without a Java crash record
     * (very-early crash, native crash, OOM/system kill) — synthesize a crash
     * entry from that fact alone so diagnostics is never silently empty.
     */
    internal fun beginSession(context: Context, now: Long) {
        runCatching {
            val prev = readSession(context)
            if (prev != null && prev.stage == STAGE_STARTED && prev.startMs > 0L && now - prev.startMs > 3_000L) {
                val headline = "SessionDiedDuringStartup: previous launch (v${prev.versionName}, ${stamp(prev.startMs)}) never reached ready state and left no Java crash record"
                val detail = buildString {
                    appendLine("CRASH: $headline")
                    appendLine(stamp(prev.startMs))
                    appendLine("App : v${prev.versionName}")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    appendLine("---")
                    appendLine("The previous process died during startup BEFORE the app became ready, without a Java uncaught-exception record. Likely causes: crash during very early startup (before/around Application.onCreate), native crash, out-of-memory kill, or system kill. This entry is synthesized by the session breadcrumb so the death is never invisible in diagnostics.")
                }
                writeCrashFiles(context, "crash_${prev.startMs}_SessionDied.txt", detail)
                prune(context)
            }
            writeSession(context, now, STAGE_STARTED)
        }
    }

    /** Marks the current session healthy (called once the startup gate opens). */
    fun markSessionReady() {
        val context = appContext ?: return
        markSessionReady(context)
    }

    internal fun markSessionReady(context: Context) {
        runCatching {
            val prev = readSession(context)
            writeSession(context, prev?.startMs?.takeIf { it > 0L } ?: System.currentTimeMillis(), STAGE_READY)
        }
    }

    /** One-line summary of the current/last session for the report, or null. */
    fun lastSessionSummary(context: Context): String? = runCatching {
        val session = readSession(context) ?: return@runCatching null
        "started ${displayTime(session.startMs)} • stage ${session.stage} • v${session.versionName}"
    }.getOrNull()

    private fun readSession(context: Context): SessionInfo? = runCatching {
        val file = File(dir(context), SESSION_FILE)
        if (!file.exists()) return@runCatching null
        val parts = file.readText().trim().split("|")
        if (parts.size < 3) return@runCatching null
        SessionInfo(parts[0].toLongOrNull() ?: 0L, parts[1], parts[2])
    }.getOrNull()

    private fun writeSession(context: Context, startMs: Long, stage: String) {
        runCatching {
            File(dir(context), SESSION_FILE).writeText("$startMs|$stage|${BuildConfig.VERSION_NAME}")
        }
    }

    /** Primary (files) + mirror (cache) crash directories, primary first. */
    private fun crashDirs(context: Context): List<File> =
        listOf(dir(context), mirrorDir(context))

    private fun mirrorDir(context: Context): File =
        File(context.cacheDir, DIR).apply { if (!exists()) mkdirs() }

    private fun writeCrashFiles(context: Context, fileName: String, text: String) {
        crashDirs(context).forEach { directory ->
            runCatching {
                directory.mkdirs()
                val file = File(directory, fileName)
                file.writeText(text)
                runCatching { java.io.FileOutputStream(file, true).use { it.fd.sync() } }
            }
        }
    }

    /**
     * Remembers which build and pid this process is, so a later exit record can name the
     * build that actually died (the installed build may have been updated since).
     * Call once at process start, before [recordHistoricalExits]. Never throws.
     */
    fun recordLaunch(context: Context, now: Long = System.currentTimeMillis()) {
        runCatching {
            val prefs = context.getSharedPreferences(EXIT_PREFS, Context.MODE_PRIVATE)
            val entry = "${Process.myPid()}|${BuildConfig.VERSION_NAME}|${BuildConfig.VERSION_CODE}|$now"
            val kept = (prefs.getString(LAUNCHES_KEY, "").orEmpty().split(';') + entry)
                .filter { it.isNotBlank() }
                .takeLast(MAX_LAUNCH_RECORDS)
            prefs.edit().putString(LAUNCHES_KEY, kept.joinToString(";")).apply()
        }.onFailure { Log.w(TAG, "Unable to record launch", it) }
    }

    /** The build recorded for [pid] at launch, e.g. "v1.0.301 (301)", or null if unknown. */
    internal fun buildForPid(launches: String?, pid: Int): String? =
        launches.orEmpty().split(';')
            .map { it.split('|') }
            .lastOrNull { it.size >= 3 && it[0] == pid.toString() }
            ?.let { "v${it[1]} (${it[2]})" }

    /** Plain-language meaning of an ApplicationExitInfo reason code. */
    internal fun describeReason(reason: Int): String = when (reason) {
        android.app.ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY (system ran out of RAM and killed the app)"
        android.app.ApplicationExitInfo.REASON_CRASH -> "CRASH (uncaught Java exception)"
        android.app.ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE (native code crash)"
        android.app.ApplicationExitInfo.REASON_ANR -> "ANR (app did not respond)"
        android.app.ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE (CPU/wakelock/memory policy)"
        android.app.ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED (force stop)"
        android.app.ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED (killed by a signal)"
        else -> "code $reason"
    }

    /** Plain-language meaning of the importance the process had when it died. */
    internal fun describeImportance(importance: Int): String = when {
        importance >= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED ->
            "cached (in background, not visible)"
        importance >= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE ->
            "service (background work running)"
        importance >= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE ->
            "visible (on screen behind something)"
        else -> "foreground (in use)"
    }

    /** Human name of a ComponentCallbacks2 trim level. */
    internal fun trimLevelName(level: Int): String = when (level) {
        android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> "RUNNING_MODERATE"
        android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> "RUNNING_LOW"
        android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> "RUNNING_CRITICAL"
        android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> "UI_HIDDEN"
        android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> "BACKGROUND"
        android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE -> "MODERATE"
        android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> "COMPLETE"
        else -> "level $level"
    }

    /**
     * Records process deaths the Java handler can never see: native crashes, ANRs
     * (app frozen > 5 s) and low-memory kills. Android 11+ keeps them in
     * [ActivityManager.getHistoricalProcessExitReasons]. Java crashes are skipped here
     * because [RecordingHandler] already wrote them. Each death is recorded once
     * (timestamp watermark in SharedPreferences). Never throws.
     */
    fun recordHistoricalExits(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        runCatching { recordHistoricalExitsApi30(context) }
            .onFailure { error -> Log.w(TAG, "Unable to read process exit history", error) }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    private fun recordHistoricalExitsApi30(context: Context) {
        val prefs = context.getSharedPreferences(EXIT_PREFS, Context.MODE_PRIVATE)
        val seenUpTo = prefs.getLong(EXIT_SEEN_KEY, 0L)
        val am = context.getSystemService(android.app.ActivityManager::class.java) ?: return
        val exits = am.getHistoricalProcessExitReasons(context.packageName, 0, 20)
        var newest = seenUpTo
        exits.sortedBy { it.timestamp }.forEach { exit ->
            if (exit.timestamp <= seenUpTo) return@forEach
            newest = maxOf(newest, exit.timestamp)
            val kind = when (exit.reason) {
                android.app.ApplicationExitInfo.REASON_CRASH_NATIVE -> "NativeCrash"
                android.app.ApplicationExitInfo.REASON_ANR -> "ANR"
                android.app.ApplicationExitInfo.REASON_LOW_MEMORY -> "LowMemoryKill"
                android.app.ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "InitFailure"
                else -> null
            } ?: return@forEach
            writeExitEntry(context, exit, kind)
        }
        prefs.edit().putLong(EXIT_SEEN_KEY, newest).apply()
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    private fun writeExitEntry(context: Context, exit: android.app.ApplicationExitInfo, kind: String) {
        val trace = runCatching {
            exit.traceInputStream?.use { it.readBytes().toString(Charsets.UTF_8) }
        }.getOrNull().orEmpty().take(MAX_DETAIL_CHARS)
        val text = buildString {
            appendLine("CRASH: $kind: ${exit.description.orEmpty().take(300).ifBlank { "system recorded this process death" }}")
            appendLine(stamp(exit.timestamp))
            val launches = context.getSharedPreferences(EXIT_PREFS, Context.MODE_PRIVATE).getString(LAUNCHES_KEY, null)
            appendLine("App : ${buildForPid(launches, exit.pid) ?: "unknown build (no launch record for pid ${exit.pid})"}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("System: reason ${exit.reason} • status ${exit.status} • importance ${exit.importance} • pid ${exit.pid}")
            appendLine("Meaning: ${describeReason(exit.reason)} • ${describeImportance(exit.importance)}")
            val signal = lastMemorySignalBefore(context, exit.timestamp)
            appendLine(
                if (signal != null) "Last memory signal before this death: $signal"
                else "Last memory signal before this death: none recorded (the system can kill a cached app without calling it)"
            )
            appendLine("---")
            mainThreadStack(trace)?.let { stack ->
                appendLine("Main thread stack (what the app was doing when it stopped responding):")
                appendLine(stack)
                appendLine("---")
            }
            appendLine(trace.ifBlank { "(no trace provided by the system)" })
        }
        writeCrashFiles(context, "crash_${exit.timestamp}_$kind.txt", text)
        prune(context)
    }

    /** The main thread's frames from a system trace, or null when absent. */
    private fun mainThreadStack(trace: String): String? {
        val lines = trace.lines()
        val start = lines.indexOfFirst { it.startsWith("\"main\"") }
        if (start < 0) return null
        return lines.drop(start).takeWhile { it.isNotBlank() }.take(60).joinToString("\n")
    }

    /**
     * Non-fatal failures (a background coroutine that failed but did not kill the app).
     * Kept separately and shown next to the crash list — these are the "something broke
     * silently" clues.
     */
    fun recordBackgroundError(context: Context, tag: String, error: Throwable) {
        runCatching {
            val now = System.currentTimeMillis()
            val text = buildString {
                appendLine("${stamp(now)} • $tag")
                appendLine("v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • ${Build.MODEL} • Android ${Build.VERSION.RELEASE}")
                appendLine(error.javaClass.name + ": " + (error.message ?: "(no message)"))
                appendLine(error.stackTraceToString().take(MAX_DETAIL_CHARS))
            }
            File(dir(context), BACKGROUND_FILE).writeText(text)
            appendEvent(context, tag, error, now)
        }.onFailure { failure -> Log.e(TAG, "Unable to write background error", failure) }
    }

    /**
     * Records a system memory-pressure signal (onTrimMemory / onLowMemory) with the
     * numbers needed to see what used the RAM: available/total device memory, the
     * low-memory flag, Java heap and native heap. A low-memory kill itself cannot run
     * code, so these lines are the only record of the pressure that led to it.
     * [level] is the ComponentCallbacks2 trim level, or -1 for onLowMemory. Never throws.
     */
    fun recordMemoryPressure(context: Context, level: Int, now: Long = System.currentTimeMillis()) {
        runCatching {
            // UI_HIDDEN fires on every normal background, so it is not a pressure signal.
            if (level == android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) return@runCatching
            val mb = 1024L * 1024L
            val info = android.app.ActivityManager.MemoryInfo()
            context.getSystemService(android.app.ActivityManager::class.java)?.getMemoryInfo(info)
            val runtime = Runtime.getRuntime()
            val javaUsedMb = (runtime.totalMemory() - runtime.freeMemory()) / mb
            val nativeMb = android.os.Debug.getNativeHeapAllocatedSize() / mb
            val levelText = if (level < 0) "onLowMemory" else "trim ${trimLevelName(level)}"
            val line = "${stamp(now)} • MemoryPressure • $levelText • device avail ${info.availMem / mb} MB of " +
                "${info.totalMem / mb} MB • lowMemory ${info.lowMemory} • java heap $javaUsedMb MB • " +
                "native $nativeMb MB"
            appendEventLine(context, line)
            val prefs = context.getSharedPreferences(EXIT_PREFS, Context.MODE_PRIVATE)
            val kept = (prefs.getString(MEMORY_SIGNALS_KEY, null).orEmpty().lines() + "$now\t$line")
                .filter { it.isNotBlank() }
                .takeLast(MAX_MEMORY_SIGNALS)
            prefs.edit().putString(MEMORY_SIGNALS_KEY, kept.joinToString("\n")).apply()
        }.onFailure { error -> Log.w(TAG, "Unable to record memory pressure", error) }
    }

    /** The latest memory-pressure line recorded at or before [timestampMs], or null. */
    internal fun lastMemorySignalBefore(context: Context, timestampMs: Long): String? = runCatching {
        val prefs = context.getSharedPreferences(EXIT_PREFS, Context.MODE_PRIVATE)
        prefs.getString(MEMORY_SIGNALS_KEY, null).orEmpty().lines()
            .mapNotNull { row ->
                val tab = row.indexOf('\t')
                if (tab < 0) null else row.substring(0, tab).toLongOrNull()?.let { it to row.substring(tab + 1) }
            }
            .lastOrNull { it.first <= timestampMs }
            ?.let { (at, line) -> "$line (${(timestampMs - at) / 60_000} min before)" }
    }.getOrNull()

    /** Records a caught-but-unexpected failure from anywhere in the app. Never throws. */
    fun recordNonFatal(tag: String, error: Throwable) {
        val context = appContext ?: return
        recordBackgroundError(context, tag, error)
    }

    fun backgroundError(context: Context): String? = runCatching {
        val file = File(dir(context), BACKGROUND_FILE)
        if (file.exists()) file.readText().takeIf { it.isNotBlank() } else null
    }.getOrNull()

    /** Recent non-fatal failures, oldest first (one line each, capped). */
    fun eventLog(context: Context): String? = runCatching {
        val file = File(dir(context), EVENT_FILE)
        if (file.exists()) file.readText().takeIf { it.isNotBlank() } else null
    }.getOrNull()

    /** When the auto-repair bot last ran (0 = never this install). */
    fun lastRepairTimestamp(context: Context): Long = runCatching {
        val file = File(dir(context), REPAIR_FILE)
        if (file.exists()) file.readText().lineSequence().firstOrNull()?.trim()?.toLongOrNull() ?: 0L else 0L
    }.getOrDefault(0L)

    /** Human-readable summary of the last auto-repair run, or null if never. */
    fun lastRepairSummary(context: Context): String? = runCatching {
        val file = File(dir(context), REPAIR_FILE)
        if (!file.exists()) return@runCatching null
        val rest = file.readText().lineSequence().drop(1).joinToString("\n").ifBlank { null }
        rest
    }.getOrNull()

    /** Persists the latest auto-repair outcome so the report/UI can show it. */
    fun recordRepair(
        context: Context,
        summary: String,
        timestampMs: Long = System.currentTimeMillis(),
        hadProblems: Boolean = true
    ) {
        runCatching {
            File(dir(context), REPAIR_FILE).writeText("$timestampMs\n$summary")
            // A clean run is not a warning: keep it out of the "recent warnings" list.
            if (hadProblems) {
                val oneLine = summary.replace("\n", " ").lineSequence().first().take(300)
                appendEventLine(context, "${stamp(timestampMs)} • AutoRepair • $oneLine")
            }
        }
    }

    fun entries(context: Context): List<CrashLogEntry> = runCatching {
        crashDirs(context)
            .flatMap { directory -> directory.listFiles().orEmpty().toList() }
            .filter { it.isFile && it.name.endsWith(".txt") && it.name != BACKGROUND_FILE && it.name != EVENT_FILE && it.name != REPAIR_FILE && it.name != SESSION_FILE }
            .groupBy { it.name }
            .values
            .mapNotNull { copies -> copies.maxByOrNull { it.lastModified() } }
            .sortedByDescending { it.lastModified() }
            .mapNotNull { file ->
                val text = runCatching { file.readText() }.getOrNull() ?: return@mapNotNull null
                val headline = text.lineSequence()
                    .firstOrNull { it.startsWith("CRASH:") }
                    ?.removePrefix("CRASH:")
                    ?.trim()
                    ?: file.name
                CrashLogEntry(
                    fileName = file.name,
                    timestampMs = runCatching { parseStamp(file.name) }.getOrNull() ?: file.lastModified(),
                    headline = headline,
                    detail = text
                )
            }
    }.getOrDefault(emptyList())

    fun latest(context: Context): CrashLogEntry? = entries(context).firstOrNull()

    /**
     * Wipes only the on-screen "recent warnings" list and the last background
     * error. Saved crash reports and the auto-repair history are kept.
     */
    fun clearOldWarnings(context: Context) {
        runCatching {
            File(dir(context), BACKGROUND_FILE).delete()
            File(dir(context), EVENT_FILE).delete()
        }.onFailure { error -> Log.w(TAG, "Unable to clear old warnings", error) }
    }

    /**
     * Deletes saved crash reports only. The warnings list, last background error,
     * auto-repair history and session breadcrumb are bookkeeping and are kept.
     */
    fun clear(context: Context) {
        runCatching {
            crashDirs(context).forEach { directory ->
                directory.listFiles()
                    ?.filter { it.isFile && !isBookkeepingFile(it.name) }
                    ?.forEach { it.delete() }
            }
        }.onFailure { error -> Log.w(TAG, "Unable to clear crash logs", error) }
    }

    /** Deletes every crash-log file, including bookkeeping. Used by tests to reset state. */
    internal fun resetAll(context: Context) {
        runCatching {
            crashDirs(context).forEach { directory ->
                directory.listFiles()?.forEach { it.delete() }
            }
        }
    }

    private fun isBookkeepingFile(name: String): Boolean =
        name == BACKGROUND_FILE || name == EVENT_FILE || name == REPAIR_FILE || name == SESSION_FILE

    /** Human-readable, share-ready text for one entry (used by the copy button). */
    fun forClipboard(entry: CrashLogEntry): String =
        "My UPSC Journey crash report\n${entry.detail}"

    fun displayTime(timestampMs: Long): String =
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date(timestampMs))

    /**
     * Builds the full shareable diagnostics report from everything currently
     * known on the device: app/device, startup timings, storage + database
     * health, caller-supplied app facts, auto-detected problems, the
     * recent-error event log, the last background error and every recorded
     * crash. Generated fresh on each call (real-time) — call from an IO
     * dispatcher. Never throws; contains no API keys, URIs or user content.
     * Facts starting with "⚠" are also mirrored into the problems section.
     */
    fun buildFullReport(
        context: Context,
        appFacts: List<String> = emptyList(),
        now: Long = System.currentTimeMillis()
    ): String {
        val problems = mutableListOf<String>()
        val events = eventLog(context).orEmpty()
        val eventLines = events.lineSequence().filter { it.isNotBlank() }.toList()
        if (eventLines.size >= 5) {
            problems += "તાજેતરમાં ${eventLines.size} background ભૂલો/ચેતવણીઓ નોંધાઈ છે — નીચે [Recent warnings and errors] જુઓ."
        }
        val crashEntries = entries(context)
        crashEntries.firstOrNull()?.let { latest ->
            problems += "છેલ્લો crash: ${displayTime(latest.timestampMs)} — ${latest.headline.take(160)}"
        }
        if (crashEntries.any { it.headline.startsWith("SessionDiedDuringStartup") }) {
            problems += "છેલ્લું session startup દરમિયાન અચાનક બંધ થયું હતું (Java crash record નથી) — નીચે [Crash reports] માં SessionDied એન્ટ્રી અને [Session] વિગત જુઓ."
        }
        appFacts.filter { it.startsWith("⚠") }.forEach { problems += it.removePrefix("⚠").trim() }
        if (StartupTimings.gateOpenDurationMs() > 8_000L) {
            problems += "સ્પ્લેશ ધીમો હતો (${StartupTimings.gateOpenDurationMs()} ms) — storage/database સ્થિતિ નીચે જુઓ."
        }
        val lastRepairAt = lastRepairTimestamp(context)
        if (lastRepairAt == 0L) {
            problems += "Auto-repair (સ્વ-સુધારો bot) આ install પર હજુ ચાલ્યું નથી — Settings માંથી એકવાર ચલાવો."
        } else if (crashEntries.firstOrNull()?.let { it.timestampMs > lastRepairAt } == true) {
            problems += "છેલ્લા crash પછી auto-repair ચલ્યું નથી — app ફરી ખોલવાથી અથવા Settings માંથી ચલાવો."
        }
        if (StartupTimings.homeDataDurationMs() > 20_000L) {
            problems += "હોમ ડેટા ધીમો હતો (${StartupTimings.homeDataDurationMs()} ms) — storage/database સ્થિતિ નીચે જુઓ."
        }

        val sb = StringBuilder()
        sb.appendLine("My UPSC Journey — Diagnostics Report")
        sb.appendLine("Generated: ${stamp(now)}")
        sb.appendLine("App: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        sb.appendLine("ABI: ${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()} • Heap used/max: ${heapText()}")
        sb.appendLine()
        sb.appendLine("[Startup]")
        sb.appendLine(StartupTimings.summary() ?: "not recorded this launch")
        sb.appendLine()
        sb.appendLine("[Session]")
        sb.appendLine(lastSessionSummary(context) ?: "not recorded")
        sb.appendLine()
        sb.appendLine("[Storage]")
        sb.appendLine(storageText(context, problems))
        sb.appendLine()
        sb.appendLine("[Database]")
        sb.appendLine(databaseText(context, problems))
        sb.appendLine()
        sb.appendLine("[App facts]")
        sb.appendLine(appFacts.joinToString("\n").ifBlank { "none supplied" })
        sb.appendLine()
        sb.appendLine("[Problems detected]")
        if (problems.isEmpty()) {
            sb.appendLine("કોઈ સ્પષ્ટ સમસ્યા દેખાઈ નથી ✓")
        } else {
            problems.forEach { sb.appendLine("- $it") }
        }
        sb.appendLine()
        sb.appendLine("[Auto-repair]")
        if (lastRepairAt == 0L) {
            sb.appendLine("never run on this install (runs automatically after a crash / daily, or on demand from Settings)")
        } else {
            sb.appendLine("last run: ${displayTime(lastRepairAt)}")
            sb.appendLine(lastRepairSummary(context).orEmpty().ifBlank { "(no detail recorded)" })
        }
        sb.appendLine()
        sb.appendLine("[Recent warnings and errors]")
        sb.appendLine(events.ifBlank { "none recorded" })
        sb.appendLine()
        sb.appendLine("[Last background error]")
        sb.appendLine(backgroundError(context)?.take(4000) ?: "none recorded")
        sb.appendLine()
        sb.appendLine("[Crash reports] (${crashEntries.size})")
        if (crashEntries.isEmpty()) {
            sb.appendLine("none recorded")
        } else {
            crashEntries.forEach { entry ->
                sb.appendLine("----- ${displayTime(entry.timestampMs)} -----")
                sb.appendLine(entry.detail.take(6000))
            }
        }
        sb.appendLine("=== End of report ===")
        val text = sb.toString()
        return if (text.length > MAX_REPORT_CHARS) text.take(MAX_REPORT_CHARS) else text
    }

    private fun heapText(): String = runCatching {
        val runtime = Runtime.getRuntime()
        val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
        val maxMb = runtime.maxMemory() / (1024 * 1024)
        "$usedMb/$maxMb MB"
    }.getOrDefault("unknown")

    private fun storageText(context: Context, problems: MutableList<String>): String {
        val statFs = runCatching { StatFs(context.filesDir.path) }.getOrNull() ?: return "unavailable"
        val freeMb = statFs.availableBytes / (1024 * 1024)
        val totalMb = statFs.totalBytes / (1024 * 1024)
        if (freeMb < 200) {
            problems += "Storage ખૂબ ઓછું છે ($freeMb MB ખાલી) — જગ્યા ખાલી કરો, નહિ તો backup/ડેટા જોખમમાં."
        }
        return "free: $freeMb MB • total: ${totalMb / 1024} GB"
    }

    private fun databaseText(context: Context, problems: MutableList<String>): String {
        val dbFile = context.getDatabasePath(DB_NAME)
        if (!dbFile.exists()) return "database file not created yet"
        val lines = mutableListOf<String>()
        val dbMb = dbFile.length() / (1024 * 1024)
        val walMb = File(dbFile.path + "-wal").length() / (1024 * 1024)
        lines += "file: $dbMb MB (WAL $walMb MB)"
        if (dbMb > 400) {
            problems += "Database ખૂબ મોટી છે ($dbMb MB) — બિનજરૂરી ફાઇલો સાફ કરી storage ખાલી કરો."
        }
        var quickCheck = "skipped"
        try {
            SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { sqlite ->
                lines += "user_version: ${queryLong(sqlite, "PRAGMA user_version")?.toString() ?: "?"}"
                val quick = queryString(sqlite, "PRAGMA quick_check")
                if (quick != null) {
                    quickCheck = quick
                    if (quick != "ok") {
                        problems += "Database quick_check failed: $quick — Drive backup લઈ લો."
                    }
                }
                for (table in listOf("subjects", "microthemes", "pyq_questions", "question_microtheme_links")) {
                    lines += "$table: ${queryLong(sqlite, "SELECT COUNT(*) FROM `$table`")?.toString() ?: "n/a"}"
                }
            }
        } catch (error: Exception) {
            lines += "check skipped (${error.javaClass.simpleName})"
        }
        lines += "quick_check: $quickCheck"
        return lines.joinToString("\n")
    }

    private fun queryLong(db: SQLiteDatabase, sql: String): Long? = runCatching {
        db.rawQuery(sql, null).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
    }.getOrNull()

    private fun queryString(db: SQLiteDatabase, sql: String): String? = runCatching {
        db.rawQuery(sql, null).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()

    private fun appendEvent(context: Context, tag: String, error: Throwable, timestampMs: Long) {
        val firstLine = error.message.orEmpty().lineSequence().firstOrNull().orEmpty().take(200)
        appendEventLine(context, "${stamp(timestampMs)} • $tag • ${error.javaClass.name}: $firstLine")
    }

    private fun appendEventLine(context: Context, line: String) {
        runCatching {
            val file = File(dir(context), EVENT_FILE)
            val existing = if (file.exists()) {
                file.readText().lineSequence().filter { it.isNotBlank() }.toList()
            } else {
                emptyList()
            }
            file.writeText((existing + line).takeLast(MAX_EVENT_LINES).joinToString("\n") + "\n")
        }
    }

    private fun buildReport(timestampMs: Long, thread: Thread, error: Throwable): String = buildString {
        appendLine("CRASH: ${error.javaClass.name}: ${error.message.orEmpty().take(400)}")
        appendLine(stamp(timestampMs))
        appendLine("App : v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("Thread: ${thread.name}")
        appendLine("---")
        appendLine(error.stackTraceToString().take(MAX_DETAIL_CHARS))
    }

    private fun dir(context: Context): File =
        File(context.filesDir, DIR).apply { if (!exists()) mkdirs() }

    private fun fileNameFor(timestampMs: Long, error: Throwable): String =
        "crash_${timestampMs}_${error.javaClass.simpleName.take(30)}.txt"

    private fun parseStamp(fileName: String): Long =
        fileName.removePrefix("crash_").substringBefore('_').toLong()

    private fun stamp(timestampMs: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestampMs))

    private fun prune(context: Context) {
        crashDirs(context).forEach { directory ->
            runCatching {
                directory.listFiles()
                    ?.filter { it.isFile && it.name != BACKGROUND_FILE && it.name != EVENT_FILE && it.name != REPAIR_FILE && it.name != SESSION_FILE }
                    ?.sortedByDescending { it.lastModified() }
                    ?.drop(MAX_FILES)
                    ?.forEach { it.delete() }
            }
        }
    }
}
