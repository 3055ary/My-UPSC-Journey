package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.diagnostics.CrashLogStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

private const val TAG = "ViewModelSafety"

/**
 * Drop-in replacement for `viewModelScope.launch` that cannot kill the app.
 *
 * `viewModelScope` has no exception handler: an uncaught exception inside one of its
 * coroutines goes straight to Android's default uncaught-exception handler and the
 * process dies — no dialog, no "app has stopped", just a silent disappearance. Every
 * "the app closed by itself after I tapped something" report is this shape: a Room
 * write, a file, a network call or a JSON parse failing inside a ViewModel coroutine.
 *
 * `launchSafe` keeps the exact same lifecycle (cancelled when the ViewModel clears) but
 * reports the failure instead of crashing: it is logged, recorded in the on-phone crash
 * log (Settings → ડાયગ્નોસ્ટિક્સ) so the cause can be fixed, and the app keeps running.
 * Cancellation is never swallowed.
 */
fun ViewModel.launchSafe(
    context: CoroutineContext = EmptyCoroutineContext,
    block: suspend CoroutineScope.() -> Unit
): Job = viewModelScope.launch(context) {
    try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        val name = this@launchSafe.javaClass.simpleName
        Log.e(TAG, "Unhandled coroutine failure in $name", error)
        CrashLogStore.recordNonFatal("viewModel/$name", error)
    }
}
