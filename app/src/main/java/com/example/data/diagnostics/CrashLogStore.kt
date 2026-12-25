package com.example.data.diagnostics

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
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
    private const val MAX_DETAIL_CHARS = 60_000

    /** Application context kept only so non-fatal failures can be recorded from anywhere. */
    @Volatile
    private var appContext: Context? = null

    /** Chains a recording handler in front of whatever handler is currently installed. */
    fun install(application: Application) {
        appContext = application.applicationContext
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
            val text = buildReport(now, thread, error)
            val file = File(dir(context), fileNameFor(now, error))
            file.writeText(text)
            prune(context)
        }.onFailure { failure -> Log.e(TAG, "Unable to write crash report", failure) }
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
                appendLine(error.javaClass.name + ": " + error.message)
                appendLine(error.stackTraceToString().take(MAX_DETAIL_CHARS))
            }
            File(dir(context), BACKGROUND_FILE).writeText(text)
        }.onFailure { failure -> Log.e(TAG, "Unable to write background error", failure) }
    }

    /** Records a caught-but-unexpected failure from anywhere in the app. Never throws. */
    fun recordNonFatal(tag: String, error: Throwable) {
        val context = appContext ?: return
        recordBackgroundError(context, tag, error)
    }

    fun backgroundError(context: Context): String? = runCatching {
        val file = File(dir(context), BACKGROUND_FILE)
        if (file.exists()) file.readText().takeIf { it.isNotBlank() } else null
    }.getOrNull()

    fun entries(context: Context): List<CrashLogEntry> = runCatching {
        dir(context).listFiles()
            .orEmpty()
            .filter { it.isFile && it.name.endsWith(".txt") && it.name != BACKGROUND_FILE }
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

    fun clear(context: Context) {
        runCatching {
            dir(context).listFiles()?.forEach { it.delete() }
        }.onFailure { error -> Log.w(TAG, "Unable to clear crash logs", error) }
    }

    /** Human-readable, share-ready text for one entry (used by the copy button). */
    fun forClipboard(entry: CrashLogEntry): String =
        "My UPSC Journey crash report\n${entry.detail}"

    fun displayTime(timestampMs: Long): String =
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date(timestampMs))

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
        runCatching {
            dir(context).listFiles()
                ?.filter { it.isFile && it.name != BACKGROUND_FILE }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(MAX_FILES)
                ?.forEach { it.delete() }
        }
    }
}
