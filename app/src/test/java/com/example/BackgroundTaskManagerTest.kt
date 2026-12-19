package com.example

import com.example.data.background.AppBackgroundTask
import com.example.data.background.AppBackgroundTaskType
import com.example.data.background.BackgroundTaskManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackgroundTaskManagerTest {

    @Test
    fun bannerHidesOnSameRouteAndShowsWhenNavigatedAway() {
        val t1 = AppBackgroundTask(
            id = "doc_translator_active",
            type = AppBackgroundTaskType.DOCUMENT_TRANSLATOR,
            title = "દસ્તાવેજ ભાષાંતર",
            detail = "પૃષ્ઠ 2/10...",
            routeKey = "doc_translator",
            progressCurrent = 2,
            progressTotal = 10
        )
        val t2 = AppBackgroundTask(
            id = "pyq_import_batch",
            type = AppBackgroundTaskType.PYQ_IMPORT,
            title = "AI PDF → PYQ સ્કેન",
            detail = "પૃષ્ઠ 4/8...",
            routeKey = "pyq_import",
            progressCurrent = 4,
            progressTotal = 8
        )

        assertNull(BackgroundTaskManager.resolvePrimaryVisibleBannerTask(emptyList(), "home"))
        assertNull(BackgroundTaskManager.resolvePrimaryVisibleBannerTask(listOf(t1), "doc_translator"))
        assertEquals(t1, BackgroundTaskManager.resolvePrimaryVisibleBannerTask(listOf(t1), "home"))
        assertEquals(t1, BackgroundTaskManager.resolvePrimaryVisibleBannerTask(listOf(t1, t2), "pyq_import"))
        assertEquals(t2, BackgroundTaskManager.resolvePrimaryVisibleBannerTask(listOf(t1, t2), "home"))
    }

    @Test
    fun aggregateNotificationFormatsSingleAndMultipleTasks() {
        val single = AppBackgroundTask(
            id = "1",
            type = AppBackgroundTaskType.DOCUMENT_TRANSLATOR,
            title = "દસ્તાવેજ ભાષાંતર",
            detail = "પૃષ્ઠ 1/4",
            routeKey = "doc_translator",
            progressCurrent = 1,
            progressTotal = 4
        )
        val (sTitle, sDetail) = BackgroundTaskManager.computeAggregateNotificationContent(listOf(single))
        assertTrue(sTitle.contains("25%"))
        assertEquals("પૃષ્ઠ 1/4", sDetail)

        val second = AppBackgroundTask(
            id = "2",
            type = AppBackgroundTaskType.MAINS_EVALUATION,
            title = "AI Mains મૂલ્યાંકન",
            detail = "ચકાસણી ચાલુ છે...",
            routeKey = "mains_ai_evaluator"
        )
        val third = AppBackgroundTask(
            id = "3",
            type = AppBackgroundTaskType.PYQ_IMPORT,
            title = "PDF → PYQ",
            detail = "પેજ 3/10",
            routeKey = "pyq_import"
        )
        val (mTitle, mDetail) = BackgroundTaskManager.computeAggregateNotificationContent(listOf(single, second, third))
        assertTrue(mTitle.contains("3"))
        assertTrue(mDetail.contains("+1"))
    }

    @Test
    fun taskLifecycleTracksActiveStateProperly() {
        val app = RuntimeEnvironment.getApplication()
        val manager = BackgroundTaskManager(app)
        manager.setAppInForeground(true)

        assertFalse(manager.hasActiveTasks)
        manager.startTask(
            id = "job_1",
            type = AppBackgroundTaskType.DOCUMENT_TRANSLATOR,
            title = "દસ્તાવેજ ભાષાંતર",
            detail = "શરૂ...",
            routeKey = "doc_translator",
            progressCurrent = 0,
            progressTotal = 5
        )
        assertTrue(manager.hasActiveTasks)
        assertEquals(1, manager.activeTasks.value.size)

        manager.updateTask("job_1", "પૃષ્ઠ 3/5", progressCurrent = 3, progressTotal = 5)
        val updated = manager.activeTasks.value.firstOrNull()
        assertNotNull(updated)
        assertEquals(3, updated?.progressCurrent)
        assertEquals("પૃષ્ઠ 3/5", updated?.detail)

        manager.finishTask("job_1", "ભાષાંતર પૂર્ણ", "5 પૃષ્ઠ પૂર્ણ")
        assertFalse(manager.hasActiveTasks)
        assertTrue(manager.activeTasks.value.isEmpty())
    }
}
