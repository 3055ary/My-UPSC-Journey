package com.example.data.studyplan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Calendar
import java.util.Locale

/**
 * One subject inside a study plan box.
 * [allocatedDays] — days auto-averaged (or manually +/−) for this subject.
 * [locked] — locked subjects keep their days when the box is re-averaged.
 * [progressPercent] — 0..100 user-set completion (tap the status badge to cycle).
 */
@Serializable
data class StudyPlanBoxItem(
    val subjectId: Long,
    val allocatedDays: Int = 0,
    val locked: Boolean = false,
    val progressPercent: Int = 0
)

/**
 * A study plan box: create boxes, add subjects, pick an exam date and the
 * remaining days are auto-averaged across the arranged (unlocked) subjects.
 * [revisionBufferPercent] reserves that share of remaining days for revision
 * before distributing study days.
 */
@Serializable
data class StudyPlanBox(
    val id: String,
    val name: String,
    val examDate: String? = null, // ISO yyyy-MM-dd
    val revisionBufferPercent: Int = 0, // 0..60
    val items: List<StudyPlanBoxItem> = emptyList(),
    val createdAt: Long = 0L
)

@Serializable
data class StudyPlanBoxFile(
    val schema: Int = 1,
    val boxes: List<StudyPlanBox> = emptyList()
)

// ---------------------------------------------------------------------------
// Pure date helpers (API-24 safe — Calendar based, no java.time).
// ---------------------------------------------------------------------------

const val STUDY_PLAN_DAY_MS = 86_400_000L

/** Parses ISO yyyy-MM-dd into an epoch-day number (days since 1970-01-01 UTC-normalised). */
fun isoToEpochDay(iso: String?): Long? {
    if (iso.isNullOrBlank()) return null
    val parts = iso.trim().split("-")
    if (parts.size != 3) return null
    val year = parts[0].toIntOrNull() ?: return null
    val month = parts[1].toIntOrNull() ?: return null
    val day = parts[2].toIntOrNull() ?: return null
    if (month !in 1..12 || day !in 1..31 || year < 1900 || year > 2200) return null
    val c = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    c.clear()
    c.set(year, month - 1, day, 0, 0, 0)
    c.set(Calendar.MILLISECOND, 0)
    return c.timeInMillis / STUDY_PLAN_DAY_MS
}

/** Formats an epoch-day back to ISO yyyy-MM-dd. */
fun epochDayToIso(epochDay: Long): String {
    val c = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    c.clear()
    c.timeInMillis = epochDay * STUDY_PLAN_DAY_MS
    return String.format(Locale.US, "%04d-%02d-%02d",
        c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
}

/** Today's epoch-day in device-local time. */
fun todayEpochDay(): Long {
    val now = Calendar.getInstance()
    val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utc.clear()
    utc.set(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
    utc.set(Calendar.MILLISECOND, 0)
    return utc.timeInMillis / STUDY_PLAN_DAY_MS
}

/** Human short date "12 જાન્યુ" style via dd/MM/yyyy — locale safe display. */
fun epochDayToDisplay(epochDay: Long): String {
    val c = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    c.clear()
    c.timeInMillis = epochDay * STUDY_PLAN_DAY_MS
    return String.format(Locale.US, "%02d/%02d/%04d",
        c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR))
}

/** Whole days from [fromDay] (inclusive) to [toDay] (exclusive); 0 when past/invalid. */
fun daysBetween(fromDay: Long, toDay: Long): Int = (toDay - fromDay).coerceAtLeast(0).toInt()

/**
 * Study days available after reserving the revision buffer.
 * e.g. 100 days to exam, 20% buffer → 80 study days to distribute.
 */
fun studyDaysAfterBuffer(totalDays: Int, bufferPercent: Int): Int {
    if (totalDays <= 0) return 0
    val buffer = (totalDays * bufferPercent.coerceIn(0, 60)) / 100
    return (totalDays - buffer).coerceAtLeast(0)
}

/**
 * Evenly distributes [availableDays] across the UNLOCKED subjects.
 * Locked subjects keep their current allocation; the rest share what remains.
 * Remainder days go one-by-one to the first unlocked subjects.
 */
fun evenlyDistribute(items: List<StudyPlanBoxItem>, availableDays: Int): List<StudyPlanBoxItem> {
    if (items.isEmpty()) return emptyList()
    val lockedSum = items.filter { it.locked }.sumOf { it.allocatedDays.coerceAtLeast(0) }
    val remaining = (availableDays - lockedSum).coerceAtLeast(0)
    val unlockedCount = items.count { !it.locked }
    if (unlockedCount == 0) return items
    val per = remaining / unlockedCount
    var remainder = remaining % unlockedCount
    return items.map { item ->
        if (item.locked) item
        else {
            val extra = if (remainder > 0) { remainder -= 1; 1 } else 0
            item.copy(allocatedDays = per + extra)
        }
    }
}

/**
 * Sequential date ranges for arranged subjects starting at [startDay].
 * Returns one (startIso, endIso) pair per item — nulls when no days allocated.
 * Items are laid out back-to-back in list order.
 */
fun itemDateRanges(
    items: List<StudyPlanBoxItem>,
    startDay: Long
): List<Pair<String?, String?>> {
    var cursor = startDay
    return items.map { item ->
        val days = item.allocatedDays.coerceAtLeast(0)
        if (days == 0) {
            null to null
        } else {
            val start = cursor
            val end = cursor + days - 1
            cursor = end + 1
            epochDayToIso(start) to epochDayToIso(end)
        }
    }
}

/** Status of an item's date range relative to today. */
enum class StudyPlanItemStatus { NOT_ALLOCATED, UPCOMING, IN_PROGRESS, COMPLETED }

fun itemStatus(range: Pair<String?, String?>, today: Long): StudyPlanItemStatus {
    val start = isoToEpochDay(range.first) ?: return StudyPlanItemStatus.NOT_ALLOCATED
    val end = isoToEpochDay(range.second) ?: return StudyPlanItemStatus.NOT_ALLOCATED
    return when {
        today > end -> StudyPlanItemStatus.COMPLETED
        today >= start -> StudyPlanItemStatus.IN_PROGRESS
        else -> StudyPlanItemStatus.UPCOMING
    }
}

// ---------------------------------------------------------------------------
// Store — atomic JSON persistence (Mutex + tmp → renameTo, zero Room migration).
// ---------------------------------------------------------------------------

class StudyPlanBoxStore(private val file: File) {

    private val mutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun load(): List<StudyPlanBox> = withContext(Dispatchers.IO) {
        mutex.withLock { readLocked() }
    }

    suspend fun save(boxes: List<StudyPlanBox>): Unit = withContext(Dispatchers.IO) {
        mutex.withLock { writeLocked(boxes) }
    }

    suspend fun upsert(box: StudyPlanBox): List<StudyPlanBox> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readLocked()
            val next = if (current.any { it.id == box.id }) {
                current.map { if (it.id == box.id) box else it }
            } else {
                current + box
            }
            writeLocked(next)
            next
        }
    }

    suspend fun delete(id: String): List<StudyPlanBox> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readLocked()
            val next = current.filterNot { it.id == id }
            writeLocked(next)
            next
        }
    }

    suspend fun replaceAll(transform: (List<StudyPlanBox>) -> List<StudyPlanBox>): List<StudyPlanBox> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val next = transform(readLocked())
                writeLocked(next)
                next
            }
        }

    private fun readLocked(): List<StudyPlanBox> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val text = file.readText()
            if (text.isBlank()) emptyList()
            else json.decodeFromString<StudyPlanBoxFile>(text).boxes
        }.getOrDefault(emptyList())
    }

    private fun writeLocked(boxes: List<StudyPlanBox>) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(StudyPlanBoxFile(boxes = boxes)))
            if (!tmp.renameTo(file)) {
                // Fallback for filesystems where rename-over-existing fails.
                file.delete()
                tmp.renameTo(file)
            }
        }
    }
}
