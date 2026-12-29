package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.AppRepository
import com.example.data.studyplan.StudyPlanBox
import com.example.data.studyplan.StudyPlanBoxItem
import com.example.data.studyplan.StudyPlanBoxStore
import com.example.data.studyplan.daysBetween
import com.example.data.studyplan.evenlyDistribute
import com.example.data.studyplan.isoToEpochDay
import com.example.data.studyplan.studyDaysAfterBuffer
import com.example.data.studyplan.todayEpochDay
import com.example.data.db.SubjectEntity
import com.example.ui.screens.STAGE_FILTER_MAINS
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers

data class StudyPlanUiState(
    val loading: Boolean = true,
    val boxes: List<StudyPlanBox> = emptyList(),
    val subjects: List<SubjectEntity> = emptyList(),
    val todayEpochDay: Long = 0L,
    val statusMessage: String? = null
)

/**
 * Study Planning — boxes, subject allocation, exam-date auto-averaging,
 * +/− day adjustments, day locking, revision buffer and progress tracking.
 * Persists through the atomic [StudyPlanBoxStore] (offline JSON, no Room migration).
 */
class StudyPlanViewModel(
    private val store: StudyPlanBoxStore,
    private val repository: AppRepository
) : ViewModel() {

    private val _state = MutableStateFlow(StudyPlanUiState())
    val state: StateFlow<StudyPlanUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        // `store.load()` reads a JSON file on the device; it used to run on the main thread
        // during ViewModel construction, i.e. inside the first frame.
        launchSafe(Dispatchers.IO) {
            val boxes = store.load()
            // The app-wide પ્રિલિમ્સ / મેઇન્સ switch picks the stage's subjects here too.
            val prefs = repository.preferencesRepository.preferencesFlow.first()
            val subjects = if (prefs.syllabusStageFilter == STAGE_FILTER_MAINS) {
                repository.mainsSubjectsFlow.first()
            } else {
                repository.subjectsFlow.first()
            }
            _state.update {
                it.copy(
                    loading = false,
                    boxes = boxes,
                    subjects = subjects,
                    todayEpochDay = todayEpochDay()
                )
            }
        }
    }

    fun clearStatus() = _state.update { it.copy(statusMessage = null) }

    // ------------------------------------------------------------------ boxes

    fun createBox(name: String) = mutate("બોક્સ ઉમેરાયું ✅") { boxes ->
        val id = "box_" + System.currentTimeMillis() + "_" + (boxes.size + 1)
        boxes + StudyPlanBox(
            id = id,
            name = name.ifBlank { "નવું બોક્સ" },
            createdAt = System.currentTimeMillis()
        )
    }

    fun renameBox(boxId: String, name: String) = mutate("નામ બદલાયું ✅") { boxes ->
        boxes.map { if (it.id == boxId) it.copy(name = name.ifBlank { it.name }) else it }
    }

    fun deleteBox(boxId: String) = mutate("બોક્સ દૂર થયું 🗑") { boxes ->
        boxes.filterNot { it.id == boxId }
    }

    fun setExamDate(boxId: String, iso: String?) = mutate(
        if (iso == null) "તારીખ દૂર થઈ" else "એક્ઝામ તારીખ સેવ ✅ — દિવસો આપોઆપ વહેંચાયા"
    ) { boxes ->
        boxes.map { box ->
            if (box.id != boxId) box
            else {
                val updated = box.copy(examDate = iso)
                autoAllocate(updated)
            }
        }
    }

    fun setRevisionBuffer(boxId: String, percent: Int) = mutate("રિવિઝન બફર ${percent.coerceIn(0, 60)}% ✅") { boxes ->
        boxes.map { box ->
            if (box.id != boxId) box
            else {
                val updated = box.copy(revisionBufferPercent = percent.coerceIn(0, 60))
                autoAllocate(updated)
            }
        }
    }

    /** બધા બાકી રહેલા (unlocked) સબ્જેક્ટ્સમાં એવરેજે ફરી વહેંચો. */
    fun redistribute(boxId: String) = mutate("એવરેજે ફરી વહેંચાયું ✅") { boxes ->
        boxes.map { if (it.id == boxId) autoAllocate(it) else it }
    }

    // --------------------------------------------------------------- subjects

    fun addSubject(boxId: String, subjectId: Long) = mutate("સબ્જેક્ટ ઉમેરાયું ✅") { boxes ->
        boxes.map { box ->
            if (box.id != boxId || box.items.any { it.subjectId == subjectId }) box
            else {
                val updated = box.copy(items = box.items + StudyPlanBoxItem(subjectId = subjectId))
                autoAllocate(updated)
            }
        }
    }

    /** કેટલોગમાંથી બધા બાકી સબ્જેક્ટ્સ એક જ ટેપે ઉમેરો. */
    fun addAllMissingSubjects(boxId: String) = mutate("બધા સબ્જેક્ટ્સ ઉમેરાયા ✅") { boxes ->
        boxes.map { box ->
            if (box.id != boxId) box
            else {
                val existing = box.items.map { it.subjectId }.toSet()
                val missing = _state.value.subjects
                    .filter { it.id !in existing }
                    .map { StudyPlanBoxItem(subjectId = it.id) }
                if (missing.isEmpty()) box
                else autoAllocate(box.copy(items = box.items + missing))
            }
        }
    }

    fun removeSubject(boxId: String, subjectId: Long) = mutate("સબ્જેક્ટ દૂર થયો 🗑") { boxes ->
        boxes.map { box ->
            if (box.id != boxId) box
            else autoAllocate(box.copy(items = box.items.filterNot { it.subjectId == subjectId }))
        }
    }

    /** +/− adjustment on one subject's allocated days (live, immediate). */
    fun adjustDays(boxId: String, subjectId: Long, delta: Int) = mutate(null) { boxes ->
        boxes.map { box ->
            if (box.id != boxId) box
            else box.copy(
                items = box.items.map { item ->
                    if (item.subjectId != subjectId) item
                    else item.copy(allocatedDays = (item.allocatedDays + delta).coerceAtLeast(0))
                }
            )
        }
    }

    fun toggleLock(boxId: String, subjectId: Long) = mutate("દિવસ લૉક 🔒") { boxes ->
        boxes.map { box ->
            if (box.id != boxId) box
            else box.copy(
                items = box.items.map { item ->
                    if (item.subjectId != subjectId) item else item.copy(locked = !item.locked)
                }
            )
        }
    }

    /** Tap the status badge to cycle 0 → 25 → 50 → 75 → 100 → 0 progress. */
    fun cycleProgress(boxId: String, subjectId: Long) = mutate(null) { boxes ->
        boxes.map { box ->
            if (box.id != boxId) box
            else box.copy(
                items = box.items.map { item ->
                    if (item.subjectId != subjectId) item
                    else {
                        val next = when {
                            item.progressPercent >= 100 -> 0
                            else -> ((item.progressPercent / 25) + 1) * 25
                        }
                        item.copy(progressPercent = next.coerceIn(0, 100))
                    }
                }
            )
        }
    }

    fun moveItem(boxId: String, subjectId: Long, up: Boolean) = mutate(null) { boxes ->
        boxes.map { box ->
            if (box.id != boxId) box
            else {
                val list = box.items.toMutableList()
                val idx = list.indexOfFirst { it.subjectId == subjectId }
                val target = if (up) idx - 1 else idx + 1
                if (idx >= 0 && target in list.indices) {
                    val item = list.removeAt(idx)
                    list.add(target, item)
                    box.copy(items = list)
                } else box
            }
        }
    }

    // ------------------------------------------------------------- internals

    /** Auto-average: exam date − today, minus revision buffer, across unlocked subjects. */
    private fun autoAllocate(box: StudyPlanBox): StudyPlanBox {
        val examDay = isoToEpochDay(box.examDate) ?: return box
        val total = daysBetween(todayEpochDay(), examDay)
        if (total <= 0) return box.copy(items = box.items.map { it.copy(allocatedDays = 0) })
        val studyDays = studyDaysAfterBuffer(total, box.revisionBufferPercent)
        return box.copy(items = evenlyDistribute(box.items, studyDays))
    }

    private fun mutate(status: String?, transform: (List<StudyPlanBox>) -> List<StudyPlanBox>): Unit {
        launchSafe {
            val next = store.replaceAll(transform)
            _state.update { it.copy(boxes = next, statusMessage = status ?: it.statusMessage) }
        }
    }
}
