package com.example

import com.example.data.studyplan.StudyPlanBox
import com.example.data.studyplan.StudyPlanBoxItem
import com.example.data.studyplan.StudyPlanBoxStore
import com.example.data.studyplan.StudyPlanItemStatus
import com.example.data.studyplan.daysBetween
import com.example.data.studyplan.epochDayToIso
import com.example.data.studyplan.evenlyDistribute
import com.example.data.studyplan.isoToEpochDay
import com.example.data.studyplan.itemDateRanges
import com.example.data.studyplan.itemStatus
import com.example.data.studyplan.studyDaysAfterBuffer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StudyPlanBoxStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun store(): StudyPlanBoxStore =
        StudyPlanBoxStore(File(tmp.root, "study_plan_boxes.json"))

    private fun box(
        id: String = "box_1",
        name: String = "Prelims Sprint",
        items: List<StudyPlanBoxItem> = emptyList(),
        examDate: String? = null,
        buffer: Int = 0
    ) = StudyPlanBox(
        id = id,
        name = name,
        examDate = examDate,
        revisionBufferPercent = buffer,
        items = items,
        createdAt = 1L
    )

    // ------------------------------------------------------------------ store

    @Test
    fun saveThenLoad_roundTripsAllBoxes() = runBlocking {
        val s = store()
        val boxes = listOf(
            box(id = "box_1", items = listOf(StudyPlanBoxItem(11L, 5, locked = true, progressPercent = 50))),
            box(id = "box_2", name = "Mains Wave", examDate = "2027-05-25", buffer = 20)
        )
        s.save(boxes)
        assertEquals(boxes, s.load())
    }

    @Test
    fun upsert_addsNewAndUpdatesExisting() = runBlocking {
        val s = store()
        s.upsert(box(id = "a"))
        s.upsert(box(id = "a", name = "Renamed"))
        s.upsert(box(id = "b", name = "Second"))
        val loaded = s.load()
        assertEquals(2, loaded.size)
        assertEquals("Renamed", loaded.first { it.id == "a" }.name)
    }

    @Test
    fun delete_removesOnlyTargetBox() = runBlocking {
        val s = store()
        s.save(listOf(box(id = "a"), box(id = "b")))
        val next = s.delete("a")
        assertEquals(listOf("b"), next.map { it.id })
        assertEquals(next, s.load())
    }

    @Test
    fun load_onMissingFile_returnsEmptyList() = runBlocking {
        assertEquals(emptyList<StudyPlanBox>(), store().load())
    }

    @Test
    fun load_onCorruptFile_returnsEmptyListWithoutCrashing() = runBlocking {
        val f = File(tmp.root, "study_plan_boxes.json")
        f.writeText("{ not valid json !!")
        assertEquals(emptyList<StudyPlanBox>(), StudyPlanBoxStore(f).load())
    }

    @Test
    fun save_leavesNoTmpFileBehind() = runBlocking {
        val s = store()
        s.save(listOf(box()))
        val f = File(tmp.root, "study_plan_boxes.json")
        assertTrue(f.exists())
        assertFalse(File(tmp.root, "study_plan_boxes.json.tmp").exists())
    }

    @Test
    fun replaceAll_transformsAtomically() = runBlocking {
        val s = store()
        s.save(listOf(box(id = "a")))
        val next = s.replaceAll { list -> list.map { it.copy(name = "X") } }
        assertEquals("X", next.first().name)
        assertEquals("X", s.load().first().name)
    }

    // ----------------------------------------------------------- allocation

    @Test
    fun evenlyDistribute_splitsRemainderToFirstUnlocked() {
        val items = listOf(
            StudyPlanBoxItem(1L),
            StudyPlanBoxItem(2L),
            StudyPlanBoxItem(3L)
        )
        val out = evenlyDistribute(items, 10)
        assertEquals(listOf(4, 3, 3), out.map { it.allocatedDays })
    }

    @Test
    fun evenlyDistribute_keepsLockedDaysAndSharesTheRest() {
        val items = listOf(
            StudyPlanBoxItem(1L, allocatedDays = 5, locked = true),
            StudyPlanBoxItem(2L),
            StudyPlanBoxItem(3L)
        )
        val out = evenlyDistribute(items, 10)
        assertEquals(5, out[0].allocatedDays) // locked untouched
        assertEquals(3, out[1].allocatedDays) // 10 - 5 = 5 → 3 + 2
        assertEquals(2, out[2].allocatedDays)
    }

    @Test
    fun evenlyDistribute_neverGoesNegative() {
        val items = listOf(
            StudyPlanBoxItem(1L, allocatedDays = 8, locked = true),
            StudyPlanBoxItem(2L)
        )
        val out = evenlyDistribute(items, 5)
        assertEquals(8, out[0].allocatedDays)
        assertEquals(0, out[1].allocatedDays)
    }

    @Test
    fun studyDaysAfterBuffer_reservesRevisionShare() {
        assertEquals(80, studyDaysAfterBuffer(100, 20))
        assertEquals(10, studyDaysAfterBuffer(10, 0))
        assertEquals(2, studyDaysAfterBuffer(5, 60))
        assertEquals(0, studyDaysAfterBuffer(0, 20))
        assertEquals(0, studyDaysAfterBuffer(-3, 10))
    }

    @Test
    fun daysBetween_countsWholeDaysAndClampsPastDates() {
        assertEquals(10, daysBetween(100, 110))
        assertEquals(0, daysBetween(110, 100))
        assertEquals(0, daysBetween(100, 100))
    }

    // --------------------------------------------------------------- dates

    @Test
    fun isoRoundTrip_isStable() {
        val iso = "2027-06-01"
        val day = isoToEpochDay(iso)
        assertEquals(iso, epochDayToIso(day!!))
        assertNull(isoToEpochDay("not-a-date"))
        assertNull(isoToEpochDay(""))
        assertNull(isoToEpochDay(null))
        assertNull(isoToEpochDay("2027-13-45"))
    }

    @Test
    fun itemDateRanges_layOutSubjectsSequentially() {
        val items = listOf(
            StudyPlanBoxItem(1L, allocatedDays = 2),
            StudyPlanBoxItem(2L, allocatedDays = 3),
            StudyPlanBoxItem(3L, allocatedDays = 0)
        )
        val ranges = itemDateRanges(items, startDay = 1_000L)
        assertEquals(epochDayToIso(1_000L), ranges[0].first)
        assertEquals(epochDayToIso(1_001L), ranges[0].second)
        assertEquals(epochDayToIso(1_002L), ranges[1].first)
        assertEquals(epochDayToIso(1_004L), ranges[1].second)
        assertNull(ranges[2].first)
        assertNull(ranges[2].second)
    }

    @Test
    fun itemStatus_reflectsCalendarPosition() {
        val past = epochDayToIso(100L) to epochDayToIso(105L)
        val current = epochDayToIso(100L) to epochDayToIso(110L)
        val future = epochDayToIso(200L) to epochDayToIso(210L)
        assertEquals(StudyPlanItemStatus.COMPLETED, itemStatus(past, today = 150L))
        assertEquals(StudyPlanItemStatus.IN_PROGRESS, itemStatus(current, today = 105L))
        assertEquals(StudyPlanItemStatus.UPCOMING, itemStatus(future, today = 150L))
        assertEquals(StudyPlanItemStatus.NOT_ALLOCATED, itemStatus(null to null, today = 150L))
    }

    @Test
    fun fullAutoAverageScenario_examDateDrivesEvenAllocation() {
        // 30 days to exam, 10% buffer → 27 study days over 3 subjects = 9 each.
        val today = isoToEpochDay("2027-05-01")!!
        val exam = isoToEpochDay("2027-05-31")!!
        val total = daysBetween(today, exam)
        val studyDays = studyDaysAfterBuffer(total, 10)
        assertEquals(27, studyDays)
        val items = evenlyDistribute(
            listOf(StudyPlanBoxItem(1L), StudyPlanBoxItem(2L), StudyPlanBoxItem(3L)),
            studyDays
        )
        assertEquals(listOf(9, 9, 9), items.map { it.allocatedDays })
        val ranges = itemDateRanges(items, today)
        assertEquals(epochDayToIso(today), ranges[0].first)
        assertEquals(epochDayToIso(today + 8), ranges[0].second)
        assertEquals(epochDayToIso(today + 26), ranges[2].second)
    }
}
