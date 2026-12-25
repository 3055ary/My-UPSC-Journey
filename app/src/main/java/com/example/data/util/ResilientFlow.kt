package com.example.data.util

import android.database.sqlite.SQLiteException
import android.util.Log
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference

private const val TAG = "ResilientFlow"

/**
 * True for failures that mean "the data could not be read right now" rather than
 * "the code is wrong": disk full, IO hiccup, Room/SQLite read failure, a DataStore
 * that is momentarily unavailable.
 *
 * These used to travel straight up the collector chain. Because the app collects its
 * data flows from the Compose tree and from `viewModelScope`, one such failure reached
 * Android's default uncaught-exception handler and killed the process — the
 * "app crashes by itself while I am using it" class of report.
 */
fun Throwable.isRecoverableDataError(): Boolean {
    if (this is IOException || this is SQLiteException) return true
    val text = message.orEmpty()
    // Room/SQLite surface lock + corruption problems as plain IllegalStateException.
    return this is IllegalStateException && (
        text.contains("database is locked", ignoreCase = true) ||
            text.contains("disk image is malformed", ignoreCase = true) ||
            text.contains("no space left", ignoreCase = true)
        )
}

/**
 * Makes a UI-collected data stream non-fatal.
 *
 * - Transient/recoverable errors are retried with a small back-off (re-subscribing the
 *   upstream flow, which re-runs the Room/DataStore query).
 * - If it still fails, the **last good value** is emitted once and the stream completes
 *   instead of throwing, so `stateIn`/`collectAsStateWithLifecycle` keep the last screen
 *   state instead of crashing the app.
 * - Anything that is not a data error (a real programming mistake) is still rethrown so
 *   it is not silently hidden.
 *
 * The last good value is remembered per flow instance (shared by all collectors of the
 * same repository property), so a screen opened after a failure still shows the data.
 */
internal fun <T> Flow<T>.resilient(
    tag: String = TAG,
    maxRetries: Int = 3,
    retryDelayMs: Long = 250L,
    fallback: (() -> T?)? = null,
    isRecoverable: (Throwable) -> Boolean = { it.isRecoverableDataError() },
    onError: (Throwable) -> Unit = { error ->
        Log.w(TAG, "[$tag] Recoverable data-stream failure: ${error.message}", error)
    }
): Flow<T> {
    val lastValue = AtomicReference<T?>(null)
    return this
        .onEach { value -> lastValue.set(value) }
        .retryWhen { cause, attempt ->
            if (!isRecoverable(cause)) return@retryWhen false
            onError(cause)
            if (attempt >= maxRetries) return@retryWhen false
            delay(retryDelayMs * (attempt + 1))
            true
        }
        .catch { cause ->
            if (!isRecoverable(cause)) throw cause
            // Already reported by retryWhen; report once more only when no retry ran.
            if (maxRetries <= 0) onError(cause)
            val value = lastValue.get() ?: fallback?.invoke()
            if (value != null) emit(value)
        }
}
