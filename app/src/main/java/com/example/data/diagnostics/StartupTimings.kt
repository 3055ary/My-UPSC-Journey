package com.example.data.diagnostics

import android.os.SystemClock

/**
 * In-process stopwatch for the two numbers that decide whether a launch "feels fast":
 *
 *  * **સ્પ્લેશ** — process start → the shell is allowed to paint, and
 *  * **ડેટા** — process start → the home dashboard has real rows to show.
 *
 * Only the *first* value of each mark is kept for the session (the interesting one), and
 * everything is a plain in-memory [Long], so recording costs nothing on the startup path.
 * The numbers are shown in Settings → ડાયગ્નોસ્ટિક્સ so a slow launch can be reported with
 * evidence instead of a guess.
 */
object StartupTimings {

    @Volatile
    private var processStartMs: Long = SystemClock.elapsedRealtime()

    @Volatile
    private var gateOpenMs: Long = 0L

    @Volatile
    private var homeDataMs: Long = 0L

    /** Called as early as possible in `Application.onCreate()`. */
    fun markProcessStart() {
        processStartMs = SystemClock.elapsedRealtime()
        gateOpenMs = 0L
        homeDataMs = 0L
    }

    /** Called once the splash gate opens (the shell may render). */
    fun markGateOpen() {
        if (gateOpenMs == 0L) gateOpenMs = SystemClock.elapsedRealtime() - processStartMs
    }

    /** Called when the home dashboard first holds real rows. */
    fun markHomeData() {
        if (homeDataMs == 0L) homeDataMs = SystemClock.elapsedRealtime() - processStartMs
    }

    /** Splash duration (ms from process start to gate open), 0 if not marked. */
    fun gateOpenDurationMs(): Long = gateOpenMs

    /** Home-data duration (ms from process start), 0 if not marked. */
    fun homeDataDurationMs(): Long = homeDataMs

    /** One Gujarati line for the diagnostics card, or null before any mark is set. */
    fun summary(): String? {
        if (gateOpenMs == 0L && homeDataMs == 0L) return null
        val gate = if (gateOpenMs == 0L) "—" else "$gateOpenMs ms"
        val home = if (homeDataMs == 0L) "—" else "$homeDataMs ms"
        return "સ્ટાર્ટઅપ: સ્પ્લેશ $gate • હોમ ડેટા $home"
    }
}
