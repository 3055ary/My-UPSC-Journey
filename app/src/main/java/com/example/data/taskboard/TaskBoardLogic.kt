package com.example.data.taskboard

import com.example.data.db.TaskCardEntity
import com.example.data.db.TaskColumnEntity
import com.example.data.studyplan.isoToEpochDay
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Pure board maths for the 3D ટાસ્ક બોર્ડ (the feature that replaced the live 3D mind map).
 *
 * Everything here is UI-free and JVM-testable: card/column ordering, colour parsing, subtask
 * JSON, due-date buckets and the 3D depth a card sits at. `TaskBoardLogicTest` covers it.
 */

/** A single check item on a card ("Read Laxmiks Ch-4 ✔"). */
@Serializable
data class TaskSubtask(
    val id: String,
    val title: String,
    val isDone: Boolean = false
)

/** The four shipped board steps, in order. Colours follow the reference board design. */
data class TaskColumnSpec(val name: String, val accentColorHex: String)

val DEFAULT_TASK_COLUMNS: List<TaskColumnSpec> = listOf(
    TaskColumnSpec("TO-DO", "#E63276"),      // rose
    TaskColumnSpec("PROGRESS", "#CF9517"),   // amber
    TaskColumnSpec("DONE", "#2FA0D8"),       // ice — the photo's DONE notes are white/icy blue
    TaskColumnSpec("BLOCKER", "#62969F")     // slate teal
)

/**
 * Tape colours the board shipped with before the sticky-note pass. A step is only re-taped while
 * it still wears the colour it was seeded with, so a step the user recoloured is never touched.
 */
val LEGACY_TASK_STEP_COLORS: Map<String, String> = mapOf("#2E9E6B" to "#2FA0D8")

/** Card body colours offered in the colour picker (round-robin on add). */
/**
 * Sticky-note inks sampled from the reference board photo: marigold TO-DO notes, hot-magenta
 * PROGRESS notes, ice-cyan and paper-white DONE notes. Light papers get dark ink automatically
 * via [taskTextColorOn], so a card stays readable whichever swatch the user picks.
 */
val TASK_CARD_PALETTE: List<String> = listOf(
    "#F2B01E", "#E63276", "#2E9E6B", "#4FC3E8",
    "#FF9F45", "#9BE7DE", "#B58AFF", "#F5F1E4"
)

/** The green of a drawn ✅ — used for completed checklist ticks on the notes. */
const val STICKY_TICK_GREEN: Long = 0xFF22A45D

/** Extra step colours handed to user-created columns. */
/** Tape colours for steps — the same note family, so custom steps match the wall they sit on. */
val TASK_COLUMN_PALETTE: List<String> = listOf(
    "#2FA0D8", "#F2B01E", "#E63276", "#2E9E6B",
    "#FF9F45", "#9BE7DE", "#B58AFF", "#62969F"
)

/** Swatches the previous palette could produce and the sticky one cannot: retired by a re-style. */
val LEGACY_TASK_CARD_COLORS: List<String> = listOf(
    "#CF9517", "#62969F", "#9255F5", "#22D3EE", "#FF7A59", "#4C8DFF"
)

val TASK_PRIORITIES: List<String> = listOf("LOW", "NORMAL", "HIGH", "URGENT")

/** Gujarati labels for the four priority levels. */
fun taskPriorityLabel(priority: String): String = when (priority.uppercase()) {
    "LOW" -> "ધીમું"
    "HIGH" -> "ઊંચું"
    "URGENT" -> "અત્યંત જરૂરી"
    else -> "સામાન્ય"
}

// ---------------------------------------------------------------------------
// Colour helpers (no android.graphics — so plain JUnit can call them).
// ---------------------------------------------------------------------------

/**
 * Parses "#RRGGBB" / "#AARRGGBB" into a packed ARGB int, or [fallback] when malformed.
 * Deliberately hand-rolled: [android.graphics.Color.parseColor] throws on device-shaped
 * junk (a colour typed by the user in a text field) and cannot be unit-tested on the JVM.
 */
fun parseTaskColorHex(hex: String?, fallback: Int = 0xFF9255F5.toInt()): Int {
    val text = hex?.trim()?.removePrefix("#") ?: return fallback
    val digits: String = when (text.length) {
        6 -> "FF$text"
        8 -> text
        3 -> text.map { char -> "$char$char" }.joinToString(separator = "", prefix = "FF")
        else -> return fallback
    }
    if (!digits.all { it in "0123456789abcdefABCDEF" }) return fallback
    return digits.toLong(16).toInt()
}

/** Same value as [parseTaskColorHex] but with alpha replaced by [alphaPercent]/100. */
fun taskColorWithAlpha(hex: String, alphaPercent: Int): Int {
    val argb = parseTaskColorHex(hex)
    val a = (alphaPercent.coerceIn(0, 100) * 255) / 100
    return (argb and 0x00FFFFFF) or (a shl 24)
}

/** Perceived luminance 0..1 — decides whether card text goes white or ink. */
fun taskColorIsLight(hex: String): Boolean {
    val argb = parseTaskColorHex(hex)
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    // ITU-R BT.601 luma, expressed on a 0..1 scale.
    val luma = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
    return luma > 0.68
}

/** Text colour that stays readable on a card painted [colorHex]. */
fun taskTextColorOn(colorHex: String, ink: Int = 0xFF101418.toInt(), paper: Int = 0xFFFFFFFF.toInt()): Int =
    if (taskColorIsLight(colorHex)) ink else paper

/** Next palette entry that no card in [usedHex] already wears (falls back to round-robin). */
/** ARGB → HSL (h in 0..360, s/l in 0..1). Pure Kotlin so the JVM tests can use it. */
private fun argbToHsl(argb: Int): FloatArray {
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val lightness = (max + min) / 2f
    val delta = max - min
    if (delta <= 0f) return floatArrayOf(0f, 0f, lightness)
    val saturation = if (lightness > 0.5f) delta / (2f - max - min) else delta / (max + min)
    val hue = when (max) {
        r -> ((g - b) / delta) + if (g < b) 6f else 0f
        g -> ((b - r) / delta) + 2f
        else -> ((r - g) / delta) + 4f
    } * 60f
    return floatArrayOf(hue, saturation, lightness)
}

/** Hue distance wraps around the wheel, so red and magenta are neighbours, not opposites. */
private fun hslDistance(from: FloatArray, to: FloatArray): Float {
    val rawHue = kotlin.math.abs(from[0] - to[0])
    val hue = minOf(rawHue, 360f - rawHue) / 360f
    return hue * 0.65f + kotlin.math.abs(from[1] - to[1]) * 0.2f +
        kotlin.math.abs(from[2] - to[2]) * 0.15f
}

/** The palette ordered nearest-first to [hex]; unknown colours fall back to the palette order. */
fun stickyColorsBySimilarity(
    hex: String,
    palette: List<String> = TASK_CARD_PALETTE
): List<String> {
    if (palette.isEmpty()) return emptyList()
    val from = argbToHsl(parseTaskColorHex(hex, fallback = 0xFF9255F5.toInt()))
    return palette.sortedBy { candidate ->
        hslDistance(from, argbToHsl(parseTaskColorHex(candidate, fallback = 0xFF9255F5.toInt())))
    }
}

/** The sticky swatch closest to [hex] — an old colour becomes its nearest note, never a random one. */
fun nearestStickyColorHex(hex: String, palette: List<String> = TASK_CARD_PALETTE): String =
    stickyColorsBySimilarity(hex, palette).firstOrNull() ?: hex

/** True when [hex] is a colour the current note palette can still produce ("#F2B01E" or "f2b01e"). */
fun isStickyCardColor(hex: String, palette: List<String> = TASK_CARD_PALETTE): Boolean {
    val key = hex.trim().removePrefix("#").uppercase()
    if (key.isEmpty()) return false
    return palette.any { it.trim().removePrefix("#").uppercase() == key }
}

/**
 * The tape a step should wear: an untouched system step moves to the photo colour, anything the
 * user picked (or any custom step) keeps exactly what it has.
 */
fun reTapedStepColorHex(
    accentColorHex: String,
    isSystem: Boolean,
    legacy: Map<String, String> = LEGACY_TASK_STEP_COLORS
): String {
    if (!isSystem) return accentColorHex
    return legacy[accentColorHex.trim().uppercase()] ?: accentColorHex
}

/**
 * Plans a re-style of the cards that still wear a retired swatch. Cards already on the sticky
 * palette are left out of the plan entirely, and the replacements are assigned nearest-first while
 * skipping colours their neighbours already wear, so a re-styled column keeps one colour per note.
 */
fun stickyRestylePlan(
    cards: List<TaskCardEntity>,
    palette: List<String> = TASK_CARD_PALETTE
): Map<Long, String> {
    if (palette.isEmpty()) return emptyMap()
    val taken = mutableSetOf<String>()
    cards.forEach { card ->
        if (isStickyCardColor(card.colorHex, palette)) taken += card.colorHex.trim().uppercase()
    }
    val plan = LinkedHashMap<Long, String>()
    cards.forEach { card ->
        if (isStickyCardColor(card.colorHex, palette)) return@forEach
        val ranked = stickyColorsBySimilarity(card.colorHex, palette)
        val pick = ranked.firstOrNull { it.uppercase() !in taken } ?: ranked.first()
        plan[card.id] = pick
        taken += pick.uppercase()
    }
    return plan
}

fun nextTaskCardColor(usedHex: List<String>, palette: List<String> = TASK_CARD_PALETTE): String {
    if (palette.isEmpty()) return "#9255F5"
    val used = usedHex.map { it.uppercase() }.toSet()
    palette.firstOrNull { it.uppercase() !in used }?.let { return it }
    return palette[usedHex.size % palette.size]
}

/** A stable colour for a card id, used when a card carries no colour of its own. */
fun taskColorForColumn(column: TaskColumnEntity?, fallback: String = "#9255F5"): String =
    column?.accentColorHex?.takeIf { it.isNotBlank() } ?: fallback

// ---------------------------------------------------------------------------
// Subtask JSON codec
// ---------------------------------------------------------------------------

private val boardJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
private val subtaskSerializer = ListSerializer(TaskSubtask.serializer())

fun encodeSubtasks(items: List<TaskSubtask>): String =
    runCatching { boardJson.encodeToString(subtaskSerializer, items) }.getOrDefault("[]")

fun decodeSubtasks(raw: String?): List<TaskSubtask> {
    val text = raw?.takeIf { it.isNotBlank() } ?: return emptyList()
    return runCatching { boardJson.decodeFromString(subtaskSerializer, text) }.getOrDefault(emptyList())
}

fun newSubtaskId(): String = "st_" + System.currentTimeMillis().toString(36) +
    "_" + ((Math.random() * 1_000_000).toInt().toString(36))

/** 0..100 — subtask completion when there are check items, else the manual progress value. */
fun taskCardProgressPercent(card: TaskCardEntity): Int {
    val subtasks = decodeSubtasks(card.subtasksJson)
    if (subtasks.isNotEmpty()) {
        val done = subtasks.count { it.isDone }
        return (done * 100) / subtasks.size
    }
    return card.progressPercent.coerceIn(0, 100)
}

// ---------------------------------------------------------------------------
// Ordering — the board is persisted as (columnId, sortOrder) pairs.
// ---------------------------------------------------------------------------

/** Cards of [columnId] in display order. */
fun cardsForColumn(cards: List<TaskCardEntity>, columnId: Long): List<TaskCardEntity> =
    cards.filter { it.columnId == columnId }.sortedWith(compareBy({ it.sortOrder }, { it.id }))

/** Sorts a whole column's list the way the board renders it (pinned cards first). */
fun sortedColumnCards(cards: List<TaskCardEntity>): List<TaskCardEntity> =
    cards.sortedWith(compareByDescending<TaskCardEntity> { it.isPinned }.thenBy { it.sortOrder }.thenBy { it.id })

/** Where a brand-new card lands: bottom of its column. */
fun nextCardSortOrder(cardsInColumn: List<TaskCardEntity>): Int = cardsInColumn.size

/** Where a brand-new step lands: right end of the board. */
fun nextColumnSortOrder(columns: List<TaskColumnEntity>): Int =
    if (columns.isEmpty()) 0 else (columns.maxOf { it.sortOrder } + 1)

/**
 * Moves [cardId] inside its own column to [targetIndex] (0-based, clamped) and rewrites the
 * column's sortOrder values to 0..n-1. Cards of other columns are returned untouched.
 */
fun reorderCardInColumn(
    allCards: List<TaskCardEntity>,
    cardId: Long,
    targetIndex: Int
): List<TaskCardEntity> {
    val card = allCards.firstOrNull { it.id == cardId } ?: return allCards
    val column = sortedColumnCards(allCards.filter { it.columnId == card.columnId })
    val moved = column.filter { it.id == cardId }.firstOrNull() ?: return allCards
    val without = column.filterNot { it.id == cardId }
    val rebuilt = without.toMutableList().apply {
        add(targetIndex.coerceIn(0, without.size), moved)
    }
    val rebuiltWithOrder = rebuilt.mapIndexed { index, item -> item.copy(sortOrder = index) }
    val byId = rebuiltWithOrder.associateBy { it.id }
    return allCards.map { byId[it.id] ?: it }
}

/**
 * Long-press drop: moves [cardId] into [targetColumnId] at [targetIndex] (clamped), re-ordering
 * both the source and the target column. The card also adopts the target step's accent colour
 * when [adoptColumnColor] is true, which is what makes a card turn green the moment it is dragged
 * into DONE.
 */
fun moveCardToColumn(
    allCards: List<TaskCardEntity>,
    columns: List<TaskColumnEntity>,
    cardId: Long,
    targetColumnId: Long,
    targetIndex: Int,
    adoptColumnColor: Boolean = false,
    now: Long = System.currentTimeMillis()
): List<TaskCardEntity> {
    val card = allCards.firstOrNull { it.id == cardId } ?: return allCards
    val targetColumn = columns.firstOrNull { it.id == targetColumnId } ?: return allCards
    var working = allCards
    if (card.columnId != targetColumnId) {
        val moved = card.copy(
            columnId = targetColumnId,
            sortOrder = nextCardSortOrder(cardsForColumn(working, targetColumnId)),
            updatedAt = now,
            colorHex = if (adoptColumnColor) targetColumn.accentColorHex else card.colorHex
        )
        working = working.map { if (it.id == cardId) moved else it }
        // Compact the step the card left, so sortOrder stays dense (0..n-1) and a later
        // "add card here" can never collide with a leftover gap.
        val leftColumnId = card.columnId
        val renumbered = sortedColumnCards(working.filter { it.columnId == leftColumnId })
            .mapIndexed { index, item -> item.id to item.copy(sortOrder = index) }
            .toMap()
        working = working.map { renumbered[it.id] ?: it }
    }
    return reorderCardInColumn(working, cardId, targetIndex)
}

/** Reorder the steps themselves (long-press a header, or ◀ ▶ in the step menu). */
fun moveColumn(columns: List<TaskColumnEntity>, columnId: Long, delta: Int): List<TaskColumnEntity> {
    if (delta == 0) return columns
    val ordered = columns.sortedBy { it.sortOrder }
    val index = ordered.indexOfFirst { it.id == columnId }
    if (index < 0) return columns
    val target = (index + delta).coerceIn(0, ordered.lastIndex)
    if (target == index) return columns
    val moved = ordered.toMutableList().apply { add(target, removeAt(index)) }
    val rebuilt = moved.mapIndexed { position, column -> column.copy(sortOrder = position) }
    val byId = rebuilt.associateBy { it.id }
    return columns.map { byId[it.id] ?: it }
}

// ---------------------------------------------------------------------------
// Done / blocker semantics
// ---------------------------------------------------------------------------

/** Step names that mean "finished" — the board stamps completedAt when a card lands here. */
private val DONE_STEP_NAMES = setOf("DONE", "COMPLETED", "FINISHED", "પૂર્ણ", "પૂર્ણ થયું", "થઈ ગયું")

/** Step names that mean "stuck". */
private val BLOCKER_STEP_NAMES = setOf("BLOCKER", "BLOCKED", "અટકેલ", "અટવાયેલ")

fun isDoneColumn(column: TaskColumnEntity?): Boolean =
    column != null && column.name.trim().uppercase() in DONE_STEP_NAMES

fun isBlockerColumn(column: TaskColumnEntity?): Boolean =
    column != null && column.name.trim().uppercase() in BLOCKER_STEP_NAMES

/** completedAt to store when a card ends up in [column] (kept when it was already stamped). */
fun completedAtForColumn(
    column: TaskColumnEntity?,
    cards: List<TaskCardEntity>,
    cardId: Long,
    now: Long = System.currentTimeMillis()
): Long? {
    val inDone = isDoneColumn(column)
    val previous = cards.firstOrNull { it.id == cardId }?.completedAt
    return when {
        inDone -> previous ?: now
        previous != null -> null
        else -> null
    }
}

// ---------------------------------------------------------------------------
// Due-date buckets
// ---------------------------------------------------------------------------

enum class TaskDueState { NONE, OVERDUE, TODAY, SOON, LATER }

/** Buckets a due date against today: overdue / today / within 3 days / later. */
fun taskDueState(dueDateIso: String?, todayEpochDay: Long): TaskDueState {
    val due = isoToEpochDay(dueDateIso) ?: return TaskDueState.NONE
    return when {
        due < todayEpochDay -> TaskDueState.OVERDUE
        due == todayEpochDay -> TaskDueState.TODAY
        due - todayEpochDay <= 3L -> TaskDueState.SOON
        else -> TaskDueState.LATER
    }
}

fun taskDueStateLabel(state: TaskDueState): String = when (state) {
    TaskDueState.OVERDUE -> "મુદત વીતી"
    TaskDueState.TODAY -> "આજે"
    TaskDueState.SOON -> "જલ્દી"
    TaskDueState.LATER -> "પછી"
    TaskDueState.NONE -> ""
}

/**
 * ISO date as written on the reference notes: "2026-11-19" → "19.11.26". Anything that is not a
 * plain yyyy-mm-dd date passes through untouched rather than showing a mangled stamp.
 */
fun taskDueDateLabel(iso: String): String {
    val parts = iso.split("-")
    return if (parts.size == 3 && parts[0].length == 4 && parts[1].length == 2 && parts[2].length == 2) {
        "${parts[2]}.${parts[1]}.${parts[0].takeLast(2)}"
    } else {
        iso
    }
}

/** "12:30 PM" → "12PM", "9:00 AM" → "9AM" — the compressed clock a hand-written note uses. */
fun taskClockLabel(minutesOfDay: Int): String =
    taskTimeLabel(minutesOfDay).replace(":00", "").replace(" ", "")

/**
 * The whole `DUE:` line of a note: date, clock and the bucket label, e.g.
 * `DUE: 19.11.26, 12PM · આજે`. Blank when the card carries no schedule at all.
 */
fun taskDueLabel(card: TaskCardEntity, due: TaskDueState): String {
    val stamp = mutableListOf<String>()
    card.dueDateIso?.let { stamp.add(taskDueDateLabel(it)) }
    taskClockLabel(card.dueTimeMinutes).takeIf { it.isNotBlank() }?.let { stamp.add(it) }
    val state = taskDueStateLabel(due).takeIf { it.isNotBlank() && it != "પછી" }
    return when {
        stamp.isNotEmpty() -> "DUE: " + stamp.joinToString(", ") + (state?.let { " · $it" } ?: "")
        state != null -> "DUE: $state"
        else -> ""
    }
}

/** "12:30 PM" from minutes-of-day; blank when no time is set. */
fun taskTimeLabel(minutesOfDay: Int): String {
    if (minutesOfDay < 0 || minutesOfDay > 1439) return ""
    val h24 = minutesOfDay / 60
    val m = minutesOfDay % 60
    val suffix = if (h24 < 12) "AM" else "PM"
    val h12 = when {
        h24 == 0 -> 12
        h24 > 12 -> h24 - 12
        else -> h24
    }
    return String.format(Locale.US, "%d:%02d %s", h12, m, suffix)
}

// ---------------------------------------------------------------------------
// Board stats
// ---------------------------------------------------------------------------

data class TaskBoardStats(
    val total: Int = 0,
    val done: Int = 0,
    val inProgress: Int = 0,
    val blocker: Int = 0,
    val overdue: Int = 0,
    val today: Int = 0
) {
    val completionPercent: Int
        get() = if (total <= 0) 0 else (done * 100) / total
}

fun taskBoardStats(
    cards: List<TaskCardEntity>,
    columns: List<TaskColumnEntity>,
    todayEpochDay: Long
): TaskBoardStats {
    val byId = columns.associateBy { it.id }
    var done = 0
    var progress = 0
    var blocker = 0
    var overdue = 0
    var today = 0
    cards.forEach { card ->
        val column = byId[card.columnId]
        when {
            isDoneColumn(column) -> done++
            isBlockerColumn(column) -> blocker++
            else -> progress++
        }
        when (taskDueState(card.dueDateIso, todayEpochDay)) {
            TaskDueState.OVERDUE -> if (!isDoneColumn(column)) overdue++
            TaskDueState.TODAY -> if (!isDoneColumn(column)) today++
            else -> Unit
        }
    }
    return TaskBoardStats(
        total = cards.size,
        done = done,
        inProgress = progress,
        blocker = blocker,
        overdue = overdue,
        today = today
    )
}

// ---------------------------------------------------------------------------
// Filtering
// ---------------------------------------------------------------------------

/** Search / subject / priority / due filters applied before the columns are rendered. */
fun filterTaskCards(
    cards: List<TaskCardEntity>,
    query: String = "",
    subjectId: Long? = null,
    priority: String? = null,
    onlyDueSoon: Boolean = false,
    todayEpochDay: Long = 0L
): List<TaskCardEntity> {
    val needle = query.trim().lowercase()
    return cards.filter { card ->
        (needle.isEmpty() ||
            card.title.lowercase().contains(needle) ||
            card.notes.lowercase().contains(needle) ||
            card.tag.lowercase().contains(needle)) &&
            (subjectId == null || card.subjectId == subjectId) &&
            (priority.isNullOrBlank() || card.priority.equals(priority, ignoreCase = true)) &&
            (!onlyDueSoon || taskDueState(card.dueDateIso, todayEpochDay).let {
                it == TaskDueState.OVERDUE || it == TaskDueState.TODAY
            })
    }
}

// ---------------------------------------------------------------------------
// 3D depth — how far "back" a card sits in its stack.
// ---------------------------------------------------------------------------

data class TaskCardDepth(val rotationY: Float, val rotationX: Float, val lift: Float, val scale: Float) {
    val isFlat: Boolean get() = rotationY == 0f && rotationX == 0f && lift == 0f && scale == 1f
}

/**
 * Fakes perspective without a real 3D engine: cards higher in a column lean slightly and sit
 * deeper, cards at the front are flat and a hair larger. [position] is 0 for the top card,
 * [count] the cards in that column. Values stay clamped so long columns never fold through zero.
 */
fun taskCardDepth(position: Int, count: Int, strength: Float = 1f): TaskCardDepth {
    if (count <= 0) return TaskCardDepth(0f, 0f, 0f, 1f)
    val depthRatio = (position.toFloat() / count.toFloat()).coerceIn(0f, 1f)
    val s = strength.coerceIn(0f, 1f)
    return TaskCardDepth(
        rotationY = -5.5f * s * (1f - depthRatio),
        rotationX = 4f * s * depthRatio,
        lift = (1f - depthRatio) * 6f * s,
        scale = 1f + (1f - depthRatio) * 0.03f * s
    )
}

/**
 * A stable, tiny in-plane tilt in degrees for a note, derived from its id. Real sticky notes are
 * never stuck on perfectly straight, so the same id always leans the same way and a stack of them
 * reads as hand-placed paper instead of a spreadsheet.
 */
fun stickyTiltDegrees(cardId: Long, maxDegrees: Float = 1.7f): Float {
    val limit = maxDegrees.coerceIn(0f, 12f)
    if (limit == 0f) return 0f
    val scrambled = kotlin.math.abs((cardId * 2654435761L) % 997L)
    val unit = scrambled.toFloat() / 997f
    return (unit * 2f - 1f) * limit
}

/** The picked-up (long-press dragging) pose: bigger, tilted toward the drag direction. */
fun taskCardLiftedPose(dragVelocityPx: Float): TaskCardDepth {
    val lean = (dragVelocityPx / 60f).coerceIn(-12f, 12f)
    return TaskCardDepth(rotationY = lean, rotationX = -6f, lift = 20f, scale = 1.08f)
}
