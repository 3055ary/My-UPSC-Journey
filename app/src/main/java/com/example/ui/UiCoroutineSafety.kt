package com.example.ui

import android.util.Log
import com.example.data.diagnostics.CrashLogStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

private const val TAG = "UiCoroutineSafety"

/**
 * `rememberCoroutineScope().launch { … }` in a screen is a UI-scope coroutine: if the body
 * throws (file export, clipboard, image copy, install intent, download verification) the
 * exception reaches Android's default handler and the app dies while the user is simply
 * tapping a button.
 *
 * This is the same call with the failure reported instead of fatal: logout + on-phone crash
 * log (Settings → ડાયગ્નોસ્ટિક્સ) so it can be fixed. Cancellation is rethrown untouched.
 */
fun CoroutineScope.launchSafe(
    context: CoroutineContext = EmptyCoroutineContext,
    block: suspend CoroutineScope.() -> Unit
): Job = launch(context) {
    try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        Log.e(TAG, "Unhandled UI coroutine failure", error)
        CrashLogStore.recordNonFatal("ui/launchSafe", error)
    }
}
