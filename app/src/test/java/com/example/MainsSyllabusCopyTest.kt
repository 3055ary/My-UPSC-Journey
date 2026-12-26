package com.example

import com.example.data.db.MAINS_SYLLABUS_ID_BASE
import com.example.data.db.MainsSyllabusCopySql
import com.example.data.db.isMainsSyllabusId
import com.example.ui.screens.isMainsOnlyScope
import com.example.ui.screens.twinCount
import com.example.ui.screens.twinIdIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainsSyllabusCopyTest {

    @Test
    fun mainsIdsNeverCollideWithPrelimsIds() {
        assertFalse(isMainsSyllabusId(999_999L))
        assertTrue(isMainsSyllabusId(MAINS_SYLLABUS_ID_BASE))
        assertTrue(isMainsSyllabusId(MAINS_SYLLABUS_ID_BASE + 2_000L))
    }

    @Test
    fun copySqlUsesTheSameBaseAsTheIdHelpers() {
        assertTrue(MainsSyllabusCopySql.SUBJECTS.contains("+ ${MAINS_SYLLABUS_ID_BASE}"))
        assertTrue(MainsSyllabusCopySql.MICROTHEMES.contains("+ ${MAINS_SYLLABUS_ID_BASE}"))
    }

    @Test
    fun twinMatchesPrelimsRowAndItsMainsCopy() {
        val scope = setOf(MAINS_SYLLABUS_ID_BASE + 5L)
        assertTrue(twinIdIn(5L, scope))
        assertTrue(twinIdIn(MAINS_SYLLABUS_ID_BASE + 5L, scope))
        assertFalse(twinIdIn(6L, scope))
    }

    @Test
    fun twinCountSumsBothStages() {
        val counts = mapOf<Long?, Int>(5L to 2, (MAINS_SYLLABUS_ID_BASE + 5L) to 3)
        assertEquals(5, counts.twinCount(5L))
        assertEquals(3, counts.twinCount(MAINS_SYLLABUS_ID_BASE + 5L))
        assertEquals(0, counts.twinCount(9L))
    }

    @Test
    fun mainsOnlyScopeIsOnlyTheMainsStage() {
        assertTrue(isMainsOnlyScope(setOf("MAINS")))
        assertFalse(isMainsOnlyScope(setOf("MAINS", "PRELIMS")))
        assertFalse(isMainsOnlyScope(setOf("PRELIMS")))
        assertFalse(isMainsOnlyScope(emptySet()))
    }
}
