package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.diagnostics.CrashLogStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Pins the diagnostics enhancements: the event log keeps a short history of
 * recent non-fatal failures (not just the latest), and [CrashLogStore]
 * can build the full real-time report that is copied from Settings.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CrashLogDiagnosticsTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun nonFatalEventsAccumulateHistory() {
        val dir = File(context.filesDir, "crash_logs").apply { mkdirs() }
        deleteRecursively(dir)

        CrashLogStore.recordNonFatal("Sync", IllegalStateException("first failure"))
        CrashLogStore.recordNonFatal("Sync", IllegalStateException("second failure"))
        CrashLogStore.recordNonFatal("Translate", IllegalArgumentException("third warning"))

        // Latest single background-error file still holds only the newest.
        val latest = CrashLogStore.backgroundError(context).orEmpty()
        assertTrue(latest.contains("third warning"))

        // The event log is a timestamped, oldest-first history of all three.
        val events = CrashLogStore.eventLog(context).orEmpty()
        assertTrue(events.contains("first failure"))
        assertTrue(events.contains("second failure"))
        assertTrue(events.contains("third warning"))
        assertTrue(
            events.indexOf("first failure") < events.indexOf("second failure") &&
                events.indexOf("second failure") < events.indexOf("third warning")
        )
        assertTrue(events.contains("Sync") && events.contains("Translate"))

        CrashLogStore.clear(context)
        assertEquals(null, CrashLogStore.eventLog(context))
    }

    @Test
    fun fullReportContainsSectionsAndProblems() {
        CrashLogStore.clear(context)
        CrashLogStore.recordNonFatal("Sync", IllegalStateException("offline write failed"))
        CrashLogStore.recordNonFatal("Sync", IllegalStateException("timeout"))
        CrashLogStore.recordNonFatal("Sync", IllegalStateException("timeout again"))
        CrashLogStore.recordNonFatal("Sync", IllegalStateException("timeout third"))
        CrashLogStore.recordNonFatal("Sync", IllegalStateException("timeout fourth"))
        CrashLogStore.recordNonFatal("Translate", IllegalArgumentException("mlkit unavailable"))

        val report = CrashLogStore.buildFullReport(
            context,
            appFacts = listOf(
                "screen: Settings → ડાયગ્નોસ્ટિક્સ",
                "last Drive backup: never"
            )
        )

        assertTrue(report.contains("Diagnostics Report"))
        assertTrue(report.contains("[Startup]"))
        assertTrue(report.contains("[Storage]"))
        assertTrue(report.contains("[Database]"))
        assertTrue(report.contains("[App facts]"))
        assertTrue(report.contains("last Drive backup: never"))
        assertTrue(report.contains("[Problems detected]"))
        assertTrue(report.contains("[Recent warnings and errors]"))
        assertTrue(report.contains("[Last background error]"))
        assertTrue(report.contains("[Auto-repair]"))
        assertTrue(report.contains("[Crash reports]"))
        assertTrue(report.contains("offline write failed"))
        assertTrue(report.contains("mlkit unavailable"))
        assertTrue(report.contains("=== End of report ==="))
    }

    @Test
    fun fullReportSurfacesWarningFactsAsProblems() {
        CrashLogStore.clear(context)
        val report = CrashLogStore.buildFullReport(
            context,
            appFacts = listOf(
                "catalog seeded: true",
                "⚠ સેવ કરેલી backup file ની પરવાનગી મળતી નથી — Drive બેકઅપ ફરી દબાવો."
            )
        )
        assertTrue(report.contains("[Problems detected]"))
        assertTrue(report.contains("backup file ની પરવાનગી મળતી નથી"))
        // The warning fact also appears (without the ⚠ marker) under Problems.
        val problemsSection = report.substringAfter("[Problems detected]")
        assertTrue(problemsSection.contains("backup file ની પરવાનગી મળતી નથી"))
    }

    private fun deleteRecursively(file: File) {
        file.listFiles()?.forEach { deleteRecursively(it) }
        file.delete()
    }
}
