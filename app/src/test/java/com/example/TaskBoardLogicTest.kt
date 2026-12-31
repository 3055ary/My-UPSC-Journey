package com.example

import com.example.data.db.TaskCardEntity
import com.example.data.db.TaskColumnEntity
import com.example.data.taskboard.DEFAULT_TASK_COLUMNS
import com.example.data.taskboard.STICKY_TICK_GREEN
import com.example.data.taskboard.TASK_CARD_PALETTE
import com.example.data.taskboard.TASK_COLUMN_PALETTE
import com.example.data.taskboard.TaskDueState
import com.example.data.taskboard.TaskSubtask
import com.example.data.taskboard.cardsForColumn
import com.example.data.taskboard.completedAtForColumn
import com.example.data.taskboard.decodeSubtasks
import com.example.data.taskboard.encodeSubtasks
import com.example.data.taskboard.filterTaskCards
import com.example.data.taskboard.isBlockerColumn
import com.example.data.taskboard.isDoneColumn
import com.example.data.taskboard.moveCardToColumn
import com.example.data.taskboard.moveColumn
import com.example.data.taskboard.nextCardSortOrder
import com.example.data.taskboard.nextColumnSortOrder
import com.example.data.taskboard.nextTaskCardColor
import com.example.data.taskboard.parseTaskColorHex
import com.example.data.taskboard.isStickyCardColor
import com.example.data.taskboard.nearestStickyColorHex
import com.example.data.taskboard.reTapedStepColorHex
import com.example.data.taskboard.reorderCardInColumn
import com.example.data.taskboard.stickyRestylePlan
import com.example.data.taskboard.stickyTiltDegrees
import com.example.data.taskboard.taskClockLabel
import com.example.data.taskboard.taskDueDateLabel
import com.example.data.taskboard.taskDueLabel
import com.example.data.taskboard.taskBoardStats
import com.example.data.taskboard.taskCardDepth
import com.example.data.taskboard.taskCardProgressPercent
import com.example.data.taskboard.taskColorIsLight
import com.example.data.taskboard.taskDueState
import com.example.data.taskboard.taskTextColorOn
import com.example.data.taskboard.taskTimeLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3D ટાસ્ક બોર્ડ board maths — the rules the screen and the repository both rely on
 * (steps, per-card colours, long-press move ordering, due buckets, 3D depth).
 */
class TaskBoardLogicTest {

    private fun column(id: Long, name: String, order: Int, color: String = "#9255F5") =
        TaskColumnEntity(id = id, name = name, accentColorHex = color, sortOrder = order)

    private fun card(
        id: Long,
        columnId: Long,
        title: String = "task $id",
        order: Int = 0,
        color: String = "#E63276",
        due: String? = null,
        progress: Int = 0,
        pinned: Boolean = false
    ) = TaskCardEntity(
        id = id,
        columnId = columnId,
        title = title,
        colorHex = color,
        sortOrder = order,
        dueDateIso = due,
        progressPercent = progress,
        isPinned = pinned
    )

    // ------------------------------------------------------------- default steps

    @Test
    fun theBoardShipsWithTodoProgressDoneBlockerInThatOrder() {
        assertEquals(
            listOf("TO-DO", "PROGRESS", "DONE", "BLOCKER"),
            DEFAULT_TASK_COLUMNS.map { it.name }
        )
        // Every default step carries its own colour (rose / amber / emerald / slate-teal).
        assertEquals(4, DEFAULT_TASK_COLUMNS.map { it.accentColorHex }.distinct().size)
        DEFAULT_TASK_COLUMNS.forEach {
            assertNotEquals(0, parseTaskColorHex(it.accentColorHex, fallback = 0))
        }
    }

    @Test
    fun doneAndBlockerStepsAreRecognisedByTheirNames() {
        assertTrue(isDoneColumn(column(3, "DONE", 2)))
        assertTrue(isDoneColumn(column(3, "પૂર્ણ", 2)))
        assertFalse(isDoneColumn(column(1, "TO-DO", 0)))
        assertTrue(isBlockerColumn(column(4, "BLOCKER", 3)))
        assertTrue(isBlockerColumn(column(4, "Blocked", 3)))
        assertFalse(isBlockerColumn(column(2, "PROGRESS", 1)))
    }

    // -------------------------------------------------------------------- colours

    @Test
    fun colorParsingAcceptsHexFormsAndRejectsJunk() {
        assertEquals(0xFFE63276.toInt(), parseTaskColorHex("#E63276"))
        assertEquals(0x80E63276.toInt(), parseTaskColorHex("#80E63276"))
        assertEquals(0xFF112233.toInt(), parseTaskColorHex("123"))      // shorthand → 112233
        assertEquals(0xFF9255F5.toInt(), parseTaskColorHex("not-a-colour"))
        assertEquals(0xFF9255F5.toInt(), parseTaskColorHex(null))
        assertEquals(0x12345678, parseTaskColorHex("", fallback = 0x12345678))
    }

    @Test
    fun textColorKeepsCardTitlesReadable() {
        // A bright amber card needs ink, a deep rose card needs paper-white.
        assertTrue(taskColorIsLight("#FFD166"))
        assertFalse(taskColorIsLight("#E63276"))
        assertEquals(0xFF101418.toInt(), taskTextColorOn("#FFD166"))
        assertEquals(0xFFFFFFFF.toInt(), taskTextColorOn("#E63276"))
    }

    @Test
    fun newCardsNeverRepeatAColorAlreadyUsedInThatColumn() {
        val used = listOf("#E63276", "#CF9517", "#2E9E6B")
        val next = nextTaskCardColor(used)
        assertFalse(used.contains(next.uppercase()))
        // Once every palette colour is used, it falls back to round-robin instead of failing.
        val all = TASK_CARD_PALETTE.toList()
        assertEquals(all[all.size % all.size], nextTaskCardColor(all))
    }

    // -------------------------------------------------------------------- ordering

    @Test
    fun sortOrdersAppendAtTheBottomOfAColumn() {
        val cards = listOf(card(1, 10, order = 0), card(2, 10, order = 1))
        assertEquals(2, nextCardSortOrder(cardsForColumn(cards + card(9, 20), 10L)))
        assertEquals(2, cardsForColumn(cards, 10L).size)
        assertEquals(listOf(1L, 2L), cardsForColumn(cards, 10L).map { it.id })
        assertEquals(0, nextColumnSortOrder(emptyList()))
        assertEquals(7, nextColumnSortOrder(listOf(column(1, "A", 3), column(2, "B", 6))))
    }

    @Test
    fun reorderWithinAColumnRewritesSortOrdersDensely() {
        val cards = (1..4).map { card(it.toLong(), 10, order = it - 1) }
        val moved = reorderCardInColumn(cards, cardId = 4, targetIndex = 0)
        val columnCards = cardsForColumn(moved, 10L)
        assertEquals(listOf(4L, 1L, 2L, 3L), columnCards.map { it.id })
        assertEquals(listOf(0, 1, 2, 3), columnCards.map { it.sortOrder })
    }

    @Test
    fun outOfRangeTargetsClampInsteadOfCrashing() {
        val cards = listOf(card(1, 10, order = 0), card(2, 10, order = 1))
        // 99 clamps to the last slot, so card 1 travels to the bottom instead of throwing.
        assertEquals(
            listOf(2L, 1L),
            cardsForColumn(reorderCardInColumn(cards, 1, targetIndex = 99), 10L).map { it.id }
        )
        assertEquals(
            listOf(2L, 1L),
            cardsForColumn(reorderCardInColumn(cards, 2, targetIndex = -5), 10L).map { it.id }
        )
        // Unknown ids are returned untouched.
        assertEquals(cards, reorderCardInColumn(cards, cardId = 999, targetIndex = 1))
    }

    @Test
    fun longPressMoveFilesTheCardInTheNewStepAndOrdersBothColumns() {
        val columns = listOf(column(10, "TO-DO", 0, "#E63276"), column(20, "DONE", 1, "#2E9E6B"))
        val cards = listOf(
            card(1, 10, order = 0),
            card(2, 10, order = 1),
            card(3, 20, order = 0)
        )
        val after = moveCardToColumn(cards, columns, cardId = 1, targetColumnId = 20, targetIndex = 0)

        assertEquals(listOf(1L, 3L), cardsForColumn(after, 20L).map { it.id })
        assertEquals(listOf(0, 1), cardsForColumn(after, 20L).map { it.sortOrder })
        assertEquals(listOf(2L), cardsForColumn(after, 10L).map { it.id })
        assertEquals(listOf(0), cardsForColumn(after, 10L).map { it.sortOrder })
        assertEquals(20L, after.first { it.id == 1L }.columnId)
    }

    @Test
    fun adoptingColumnColorTintsTheCardWhenItLandsInDone() {
        val columns = listOf(column(10, "TO-DO", 0, "#E63276"), column(20, "DONE", 1, "#2E9E6B"))
        val cards = listOf(card(1, 10, order = 0, color = "#E63276"))
        val tinted = moveCardToColumn(
            cards, columns, cardId = 1, targetColumnId = 20, targetIndex = 0, adoptColumnColor = true
        )
        assertEquals("#2E9E6B", tinted.first().colorHex)
        val untouched = moveCardToColumn(
            cards, columns, cardId = 1, targetColumnId = 20, targetIndex = 0
        )
        assertEquals("#E63276", untouched.first().colorHex)
    }

    @Test
    fun movingToAnUnknownStepIsANoOp() {
        val columns = listOf(column(10, "TO-DO", 0))
        val cards = listOf(card(1, 10, order = 0))
        assertEquals(cards, moveCardToColumn(cards, columns, 1, targetColumnId = 99, targetIndex = 0))
    }

    @Test
    fun stepReorderMovesOnlyTheTargetStep() {
        val columns = listOf(column(1, "TO-DO", 0), column(2, "PROGRESS", 1), column(3, "DONE", 2))
        val shifted = moveColumn(columns, columnId = 3, delta = -2)
        assertEquals(listOf(3L, 1L, 2L), shifted.sortedBy { it.sortOrder }.map { it.id })
        assertEquals(listOf(0, 1, 2), shifted.sortedBy { it.sortOrder }.map { it.sortOrder })
        // Edges stay put.
        assertEquals(columns, moveColumn(columns, columnId = 1, delta = -1))
    }

    // ---------------------------------------------------------------- completedAt

    @Test
    fun landingInDoneStampsCompletedAtAndLeavingClearsIt() {
        val done = column(20, "DONE", 1)
        val todo = column(10, "TO-DO", 0)
        val inDone = card(1, 20, order = 0)
        assertEquals(1234L, completedAtForColumn(done, listOf(inDone), 1L, now = 1234L))
        assertNull(completedAtForColumn(todo, listOf(inDone.copy(completedAt = null)), 1L, now = 1234L))
        assertNull(completedAtForColumn(null, listOf(inDone), 1L, now = 1234L))
    }

    // -------------------------------------------------------------- subtasks/checklist

    @Test
    fun subtaskJsonSurvivesRoundTripAndBadInput() {
        val items = listOf(
            TaskSubtask("a", "Laxmiks Ch-4", true),
            TaskSubtask("b", "NCERT Class 12", false)
        )
        val encoded = encodeSubtasks(items)
        assertEquals(items, decodeSubtasks(encoded))
        assertEquals(emptyList<TaskSubtask>(), decodeSubtasks("{not json"))
        assertEquals(emptyList<TaskSubtask>(), decodeSubtasks(null))
        assertEquals(emptyList<TaskSubtask>(), decodeSubtasks(""))
    }

    @Test
    fun checklistCompletionOverridesManualProgress() {
        val withSubtasks = card(1, 10).copy(
            progressPercent = 10,
            subtasksJson = encodeSubtasks(
                listOf(
                    TaskSubtask("a", "one", true),
                    TaskSubtask("b", "two", true),
                    TaskSubtask("c", "three", false),
                    TaskSubtask("d", "four", false)
                )
            )
        )
        assertEquals(50, taskCardProgressPercent(withSubtasks))
        assertEquals(10, taskCardProgressPercent(card(1, 10, progress = 10)))
        assertEquals(100, taskCardProgressPercent(card(1, 10, progress = 160)))
    }

    // ---------------------------------------------------------------------- due state

    @Test
    fun dueDatesBucketIntoOverdueTodaySoonLater() {
        val today = 20_000L
        assertEquals(TaskDueState.NONE, taskDueState(null, today))
        assertEquals(TaskDueState.NONE, taskDueState("garbage", today))
        assertEquals(TaskDueState.OVERDUE, taskDueState("2024-11-09", 20_500L)) // ~2025 → past
        assertEquals(TaskDueState.LATER, taskDueState("2200-01-01", today))
        // Exact day math through the shared ISO helpers.
        val todayIso = com.example.data.studyplan.epochDayToIso(today)
        assertEquals(TaskDueState.TODAY, taskDueState(todayIso, today))
        assertEquals(TaskDueState.SOON, taskDueState(com.example.data.studyplan.epochDayToIso(today + 2), today))
        assertEquals(TaskDueState.OVERDUE, taskDueState(com.example.data.studyplan.epochDayToIso(today - 1), today))
    }

    @Test
    fun timeLabelsUseAmPmAndIgnoreUnsetTimes() {
        assertEquals("", taskTimeLabel(-1))
        assertEquals("", taskTimeLabel(24 * 60))
        assertEquals("12:05 AM", taskTimeLabel(5))
        assertEquals("12:30 PM", taskTimeLabel(12 * 60 + 30))
        assertEquals("9:00 PM", taskTimeLabel(21 * 60))
    }

    // ------------------------------------------------------------------------ stats

    @Test
    fun boardStatsCountEachStepAndCompletionPercent() {
        val columns = listOf(
            column(10, "TO-DO", 0), column(20, "PROGRESS", 1), column(30, "DONE", 2), column(40, "BLOCKER", 3)
        )
        val today = com.example.data.studyplan.todayEpochDay()
        val cards = listOf(
            card(1, 10),
            card(2, 20),
            card(3, 30),
            card(4, 40),
            card(5, 10, due = com.example.data.studyplan.epochDayToIso(today - 4))
        )
        val stats = taskBoardStats(cards, columns, today)
        assertEquals(5, stats.total)
        assertEquals(1, stats.done)
        assertEquals(3, stats.inProgress)
        assertEquals(1, stats.blocker)
        assertEquals(1, stats.overdue)
        // TO-DO + PROGRESS both count as "still open", DONE/BLOCKER are their own buckets.
        assertEquals(20, stats.completionPercent)
        assertEquals(0, taskBoardStats(emptyList(), columns, today).completionPercent)
    }

    @Test
    fun doneCardsDoNotCountAsOverdueEvenWhenTheDatePassed() {
        val columns = listOf(column(10, "TO-DO", 0), column(30, "DONE", 2))
        val today = com.example.data.studyplan.todayEpochDay()
        val past = com.example.data.studyplan.epochDayToIso(today - 10)
        val stats = taskBoardStats(listOf(card(1, 30, due = past)), columns, today)
        assertEquals(0, stats.overdue)
        assertEquals(1, stats.done)
    }

    // --------------------------------------------------------------------- filters

    @Test
    fun filtersMatchTitleNotesTagSubjectPriorityAndDueWindow() {
        val cards = listOf(
            card(1, 10, title = "Modern History revision", color = "#E63276"),
            card(2, 10, title = "Economics NCERT", color = "#CF9517").copy(
                notes = "chapter 3 graphs", tag = "ECON", subjectId = 7L, priority = "HIGH"
            ),
            card(3, 10, title = "Essay practice", color = "#2E9E6B").copy(
                dueDateIso = com.example.data.studyplan.epochDayToIso(
                    com.example.data.studyplan.todayEpochDay()
                )
            )
        )
        assertEquals(3, filterTaskCards(cards).size)
        assertEquals(listOf(2L), filterTaskCards(cards, query = "graphs").map { it.id })
        assertEquals(listOf(2L), filterTaskCards(cards, query = "econ").map { it.id })
        assertEquals(listOf(2L), filterTaskCards(cards, subjectId = 7L).map { it.id })
        assertEquals(listOf(2L), filterTaskCards(cards, priority = "high").map { it.id })
        val today = com.example.data.studyplan.todayEpochDay()
        assertEquals(listOf(3L), filterTaskCards(cards, onlyDueSoon = true, todayEpochDay = today).map { it.id })
        assertTrue(filterTaskCards(cards, query = "   ").size == 3)
    }

    // ------------------------------------------------------------------------ 3D depth

    @Test
    fun cardDepthLeansTheStackAndStaysClamped() {
        val back = taskCardDepth(position = 0, count = 4)
        val front = taskCardDepth(position = 3, count = 4)
        assertTrue("top card leans more", kotlin.math.abs(back.rotationY) > kotlin.math.abs(front.rotationY))
        assertTrue("front cards sit lower/tilted back", front.rotationX > back.rotationX)
        assertTrue(back.scale > front.scale)
        // Degenerate inputs never produce NaN / inverted stacks.
        assertEquals(0f, taskCardDepth(0, 0).rotationY)
        (0..30).forEach { i ->
            val depth = taskCardDepth(i, 30)
            assertTrue(depth.rotationY in -7f..0f)
            assertTrue(depth.rotationX in 0f..5f)
            assertTrue(depth.scale in 1f..1.04f)
        }
        assertEquals(0f, kotlin.math.abs(taskCardDepth(2, 4, strength = 0f).rotationY))
        // Huge drag velocities clamp so the card can never fold through the board.
        val wild = com.example.data.taskboard.taskCardLiftedPose(100_000f)
        assertTrue(wild.rotationY <= 12f && wild.rotationY >= -12f)
        assertEquals(20f, wild.lift)
    }

    // -------------------------------------------------------------- sticky-note look
    //
    // The board is meant to read like the reference photo: a wall of hand-stuck notes whose
    // colour, lean and "DUE:" wording all come from these rules.

    @Test
    fun everyPaletteColorIsAStickyNoteSomeoneCouldPeelOff() {
        assertEquals(TASK_CARD_PALETTE.size, TASK_CARD_PALETTE.distinct().size)
        TASK_CARD_PALETTE.forEach { hex ->
            assertEquals("6-digit hex: $hex", 7, hex.length)
            assertNotEquals("parses: $hex", 0, parseTaskColorHex(hex, fallback = 0))
        }
        // Paper-white notes take dark ink, magenta notes take light ink — both stay readable.
        assertTrue(taskColorIsLight("#F5F1E4"))
        assertFalse(taskColorIsLight("#E63276"))
        assertNotEquals(taskTextColorOn("#F5F1E4"), taskTextColorOn("#E63276"))
        // The ✅ tile is opaque green.
        assertEquals(0xFF22A45D.toInt(), STICKY_TICK_GREEN.toInt())
    }

    @Test
    fun notesLeanByATinyStableAmountLikeHandStuckPaper() {
        assertEquals(0f, stickyTiltDegrees(7L, maxDegrees = 0f))
        (1L..240L).forEach { id ->
            val tilt = stickyTiltDegrees(id)
            assertTrue("tilt in range for $id", tilt in -1.7f..1.7f)
            assertEquals("tilt is stable for $id", tilt, stickyTiltDegrees(id))
        }
        // Enough spread that the stack never looks like a printed table.
        assertTrue(
            "tilts must vary",
            (1L..240L).map { stickyTiltDegrees(it) }.distinct().size > 120
        )
        assertNotEquals(stickyTiltDegrees(1L), stickyTiltDegrees(2L))
    }

    @Test
    fun theDueLineIsWrittenTheWayTheReferenceNotesSayIt() {
        assertEquals("19.11.26", taskDueDateLabel("2026-11-19"))
        assertEquals("2026-11", taskDueDateLabel("2026-11"))            // un-parseable passes through
        assertEquals("19.05.30", taskDueDateLabel("2030-05-19"))
        assertEquals("12PM", taskClockLabel(12 * 60))
        assertEquals("12:30PM", taskClockLabel(12 * 60 + 30))
        assertEquals("", taskClockLabel(-1))

        val due = card(1, 10, due = "2026-11-19").copy(dueTimeMinutes = 12 * 60)
        assertEquals(
            "DUE: 19.11.26, 12PM · મુદત વીતી",
            taskDueLabel(due, TaskDueState.OVERDUE)
        )
        assertEquals("DUE: 19.11.26", taskDueLabel(due.copy(dueTimeMinutes = -1), TaskDueState.LATER))
        assertEquals("DUE: આજે", taskDueLabel(due.copy(dueDateIso = null, dueTimeMinutes = -1), TaskDueState.TODAY))
        assertEquals("", taskDueLabel(due.copy(dueDateIso = null, dueTimeMinutes = -1), TaskDueState.NONE))
    }

    // --------------------------------------------------- photo pass: tapes + re-style

    @Test
    fun stepTapesComeFromTheNoteFamilyAndNoneNeedsReTaping() {
        // The four shipped tapes are already the photo's colours — a fresh install is never re-taped.
        DEFAULT_TASK_COLUMNS.forEach {
            assertEquals(it.accentColorHex, reTapedStepColorHex(it.accentColorHex, isSystem = true))
        }
        assertEquals(4, DEFAULT_TASK_COLUMNS.map { it.accentColorHex }.distinct().size)
        // Custom steps are dressed from the tape palette, so a new step matches the wall.
        assertEquals(8, TASK_COLUMN_PALETTE.distinct().size)
        assertTrue(TASK_COLUMN_PALETTE.all { it.length == 7 && it.startsWith("#") })
    }

    @Test
    fun reTapingMovesUntouchedDefaultStepsAndNothingElse() {
        assertEquals("#2FA0D8", reTapedStepColorHex("#2E9E6B", isSystem = true))
        // a custom step the user painted emerald stays emerald
        assertEquals("#2E9E6B", reTapedStepColorHex("#2E9E6B", isSystem = false))
        // a system step the user re-coloured is theirs
        assertEquals("#FF0000", reTapedStepColorHex("#FF0000", isSystem = true))
        // the legacy lookup ignores hex case, and the replacement is the photo tape
        assertEquals("#2FA0D8", reTapedStepColorHex("#2e9e6b", isSystem = true))
        assertEquals("#2e9e6b", reTapedStepColorHex("#2e9e6b", isSystem = false))
    }

    @Test
    fun retiredSwatchesBecomeTheirNearestStickyNote() {
        assertEquals("#F2B01E", nearestStickyColorHex("#CF9517"))   // amber → marigold
        assertEquals("#B58AFF", nearestStickyColorHex("#9255F5"))   // violet → lilac
        assertEquals("#FF9F45", nearestStickyColorHex("#FF7A59"))   // coral → tangerine
        assertEquals("#4FC3E8", nearestStickyColorHex("#22D3EE"))   // cyan → ice
        assertTrue(isStickyCardColor("#F2B01E"))
        assertTrue(isStickyCardColor(" f2b01e "))
        assertFalse(isStickyCardColor("#9255F5"))
    }

    @Test
    fun aRestylePlanSkipsFreshNotesAndKeepsTheirColorsDistinct() {
        val cards = listOf(
            card(1, 10, color = "#F2B01E"),   // already a note colour — never touched
            card(2, 10, color = "#9255F5"),   // violet
            card(3, 10, color = "#4C8DFF"),   // blue, also nearest to ice
            card(4, 10, color = "#2E9E6B")    // emerald, still on the palette
        )
        val plan = stickyRestylePlan(cards)
        assertEquals(setOf(2L, 3L), plan.keys)
        plan.values.forEach { assertTrue("plan colour $it must be sticky", isStickyCardColor(it)) }
        assertEquals(plan.size, plan.values.distinct().size)
        val worn = cards.filter { isStickyCardColor(it.colorHex) }.map { it.colorHex.uppercase() }
        plan.values.forEach { assertFalse("a neighbour already wears $it", worn.contains(it.uppercase())) }
        // running it over the restyled board is a no-op, so the button can be pressed twice
        val restyled = cards.map { it.copy(colorHex = plan[it.id] ?: it.colorHex) }
        assertEquals(emptyMap<Long, String>(), stickyRestylePlan(restyled))
    }
}
