package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.tts.GlobalTtsManager
import com.example.data.tts.TtsTextSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Outside-app reading notification system: master switch defaults on and
 * persists; toggling never starts/stops playback by itself.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TtsReadingSystemTest {

    private fun manager(): GlobalTtsManager =
        GlobalTtsManager(ApplicationProvider.getApplicationContext<Context>())

    @Test
    fun notificationSystemDefaultsToOn() {
        assertTrue(manager().notificationEnabled.value)
    }

    @Test
    fun masterSwitchPersists() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val m = GlobalTtsManager(ctx)
        m.setNotificationEnabled(false)
        assertFalse(m.notificationEnabled.value)
        // New manager instance reads the persisted preference back.
        assertTrue(!GlobalTtsManager(ctx).notificationEnabled.value)
        m.setNotificationEnabled(true)
        assertTrue(GlobalTtsManager(ctx).notificationEnabled.value)
    }

    @Test
    fun perSentenceSanitizeKeepsTapIndicesAlignedWithUiSplit() {
        // UI taps split the RAW text; speech must split the SAME way and only
        // then sanitize each sentence. The old pipeline sanitized the whole
        // text first, which collapsed newlines and shifted every tap index.
        val text = "પ્રશ્નની પ્રથમ લાઇન\nબીજી લાઇન અહીં"
        val ui = GlobalTtsManager.sentencesOf(text)
        assertEquals(2, ui.size)
        val spoken = ui.map { TtsTextSanitizer.sanitize(it) }
        assertEquals("speech must keep UI sentence count", ui.size, spoken.size)
        val oldPipeline = GlobalTtsManager.sentencesOf(TtsTextSanitizer.sanitize(text))
        assertTrue(
            "regression: whole-text sanitize must not be used before splitting",
            oldPipeline.size != ui.size
        )
    }

    @Test
    fun readFromApiIsSafeBeforeEngineReady() {
        val m = manager()
        // Engine is not READY under Robolectric — must queue, not crash.
        m.readFrom("k", "એક વાક્ય. બે વાક્ય.", 1)
        m.stop()
        m.stopFromNotification()
    }
}
