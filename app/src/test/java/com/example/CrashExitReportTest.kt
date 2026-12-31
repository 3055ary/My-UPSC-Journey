package com.example

import com.example.data.diagnostics.CrashLogStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The exit report must name the build that actually died (not the build installed now),
 * and must explain the raw reason/importance codes in plain language.
 */
class CrashExitReportTest {

    @Test
    fun buildForPidReturnsTheBuildRecordedForThatProcess() {
        val launches = "100|1.0.299|299|1000;200|1.0.301|301|2000;300|1.0.307|307|3000"
        assertEquals("v1.0.301 (301)", CrashLogStore.buildForPid(launches, 200))
        assertEquals("v1.0.299 (299)", CrashLogStore.buildForPid(launches, 100))
    }

    @Test
    fun buildForPidIsNullWhenNoLaunchRecordExists() {
        assertNull(CrashLogStore.buildForPid(null, 7095))
        assertNull(CrashLogStore.buildForPid("100|1.0.299|299|1000", 7095))
    }

    @Test
    fun buildForPidIgnoresMalformedRows() {
        assertNull(CrashLogStore.buildForPid("garbage;7095|1.0.301", 7095))
    }

    @Test
    fun lowMemoryReasonAndCachedImportanceAreExplained() {
        // Values from the field report: reason 3 = LOW_MEMORY, importance 400 = cached.
        assertEquals(
            "LOW_MEMORY (system ran out of RAM and killed the app)",
            CrashLogStore.describeReason(3)
        )
        assertEquals("cached (in background, not visible)", CrashLogStore.describeImportance(400))
        assertEquals("foreground (in use)", CrashLogStore.describeImportance(100))
    }

    @Test
    fun trimLevelsHaveReadableNames() {
        assertEquals("BACKGROUND", CrashLogStore.trimLevelName(40))
        assertEquals("MODERATE", CrashLogStore.trimLevelName(60))
        assertEquals("COMPLETE", CrashLogStore.trimLevelName(80))
    }
}
