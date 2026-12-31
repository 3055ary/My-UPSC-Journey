package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.example.data.db.SubjectEntity
import com.example.data.db.TaskCardEntity
import com.example.data.db.TaskColumnEntity
import com.example.data.repository.AppRepository
import com.example.data.studyplan.todayEpochDay
import com.example.data.taskboard.DEFAULT_TASK_COLUMNS
import com.example.data.taskboard.TASK_CARD_PALETTE
import com.example.data.taskboard.filterTaskCards
import com.example.data.taskboard.moveColumn
import com.example.data.taskboard.nextTaskCardColor
import com.example.data.taskboard.taskBoardStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update

/** Everything the 3D task board renders. */
data class TaskBoardUiState(
    val loading: Boolean = true,
    val columns: List<TaskColumnEntity> = emptyList(),
    val cards: List<TaskCardEntity> = emptyList(),
    val subjects: List<SubjectEntity> = emptyList(),
    val todayEpochDay: Long = 0L,
    val searchQuery: String = "",
    val subjectFilterId: Long? = null,
    val priorityFilter: String? = null,
    val onlyDueSoon: Boolean = false,
    val statusMessage: String? = null
) {
    /** Columns with archived steps hidden and cards after the active filters applied. */
    val visibleColumns: List<TaskColumnEntity> get() = columns.filterNot { it.isArchived }

    val visibleCards: List<TaskCardEntity>
        get() = filterTaskCards(
            cards = cards,
            query = searchQuery,
            subjectId = subjectFilterId,
            priority = priorityFilter,
            onlyDueSoon = onlyDueSoon,
            todayEpochDay = todayEpochDay
        )

    fun cardsOf(columnId: Long): List<TaskCardEntity> =
        visibleCards.filter { it.columnId == columnId }
            .sortedWith(compareByDescending<TaskCardEntity> { it.isPinned }
                .thenBy { it.sortOrder }
                .thenBy { it.id })

    val stats get() = taskBoardStats(cards, columns, todayEpochDay)
}

/**
 * 3D ટાસ્ક બોર્ડ — steps (TO-DO / PROGRESS / DONE / BLOCKER + custom ones) and the coloured 3D
 * task cards that move between them on a long-press drag. All writes go through
 * [AppRepository] so the board is part of the Room database (and of JSON/Drive backups).
 */
class TaskBoardViewModel(
    private val repository: AppRepository
) : ViewModel() {

    private val _state = MutableStateFlow(TaskBoardUiState())
    val state: StateFlow<TaskBoardUiState> = _state.asStateFlow()

    /** Last deleted card, so the snackbar can offer "પાછું લાવો". */
    private var lastDeleted: TaskCardEntity? = null

    init {
        launchSafe {
            repository.ensureTaskBoardSeeded()
            combine(
                repository.taskColumnsFlow,
                repository.taskCardsFlow,
                repository.allSubjectsFlow
            ) { columns, cards, subjects ->
                _state.value.copy(
                    loading = false,
                    columns = columns.sortedBy { it.sortOrder },
                    cards = cards,
                    subjects = subjects.sortedBy { it.name },
                    todayEpochDay = todayEpochDay()
                )
            }.collect { next -> _state.value = next }
        }
    }

    fun clearStatus() = _state.update { it.copy(statusMessage = null) }

    // ------------------------------------------------------------------ cards

    fun addCard(columnId: Long, title: String) {
        val used = _state.value.cardsOf(columnId).map { it.colorHex }
        launchSafe {
            repository.addTaskCard(
                columnId = columnId,
                title = title,
                colorHex = nextTaskCardColor(used, TASK_CARD_PALETTE)
            )
            _state.update { it.copy(statusMessage = "કાર્ડ ઉમેરાયું ✅") }
        }
    }

    /** Quick add straight from a card's edit sheet, keeping its own colour/date/etc. */
    fun saveCard(card: TaskCardEntity, isNew: Boolean) {
        launchSafe {
            if (isNew) {
                repository.addTaskCard(
                    columnId = card.columnId,
                    title = card.title,
                    notes = card.notes,
                    tag = card.tag,
                    subjectId = card.subjectId,
                    colorHex = card.colorHex,
                    dueDateIso = card.dueDateIso,
                    dueTimeMinutes = card.dueTimeMinutes,
                    priority = card.priority
                )
            } else {
                repository.updateTaskCard(card)
            }
            _state.update { it.copy(statusMessage = "કાર્ડ સેવ થયું ✅") }
        }
    }

    fun updateCard(card: TaskCardEntity, status: String? = null) {
        launchSafe {
            repository.updateTaskCard(card)
            if (status != null) _state.update { it.copy(statusMessage = status) }
        }
    }

    fun setCardColor(cardId: Long, colorHex: String) {
        launchSafe {
            repository.setTaskCardColor(cardId, colorHex)
            _state.update { it.copy(statusMessage = "રંગ બદલાયો 🎨") }
        }
    }

    fun togglePinned(cardId: Long) {
        launchSafe { repository.toggleTaskCardPinned(cardId) }
    }

    /** Tap the progress badge: 0 → 25 → 50 → 75 → 100 → 0 (subtask-free cards only). */
    fun cycleCardProgress(card: TaskCardEntity) {
        val next = when {
            card.progressPercent >= 100 -> 0
            else -> ((card.progressPercent / 25) + 1) * 25
        }
        launchSafe { repository.updateTaskCard(card.copy(progressPercent = next.coerceIn(0, 100))) }
    }

    /**
     * Long-press drop target: [targetIndex] is the slot inside the destination column (or the
     * end when it is larger than the column's card count).
     */
    fun moveCard(cardId: Long, targetColumnId: Long, targetIndex: Int) {
        val alreadyThere = _state.value.let { s ->
            s.cards.firstOrNull { it.id == cardId }?.columnId == targetColumnId
        }
        launchSafe {
            repository.moveTaskCard(
                cardId = cardId,
                targetColumnId = targetColumnId,
                targetIndex = targetIndex
            )
            val name = _state.value.columns.firstOrNull { it.id == targetColumnId }?.name.orEmpty()
            _state.update {
                it.copy(statusMessage = if (alreadyThere) "ક્રમ બદલાયું ↔" else "કાર્ડ \"$name\" માં ગયું ✅")
            }
        }
    }

    /** Move a card to a step straight from the edit sheet (no drag needed). */
    fun moveCardToColumnByName(cardId: Long, columnId: Long) = moveCard(cardId, columnId, Int.MAX_VALUE)

    fun deleteCard(card: TaskCardEntity) {
        lastDeleted = card
        launchSafe {
            repository.deleteTaskCard(card.id)
            _state.update { it.copy(statusMessage = "કાર્ડ દૂર થયું 🗑") }
        }
    }

    fun undoDeleteCard() {
        val card = lastDeleted ?: return
        lastDeleted = null
        launchSafe {
            repository.restoreTaskCard(card)
            _state.update { it.copy(statusMessage = "કાર્ડ પાછું આવ્યું ↩️") }
        }
    }

    // ---------------------------------------------------------------- columns

    fun addColumn(name: String) {
        val trimmed = name.trim().ifBlank { DEFAULT_TASK_COLUMNS.first().name }
        launchSafe {
            repository.addTaskColumn(trimmed)
            _state.update { it.copy(statusMessage = "\"$trimmed\" સ્ટેપ ઉમેરાયું ➕") }
        }
    }

    fun renameColumn(columnId: Long, name: String, accentColorHex: String?) {
        launchSafe {
            repository.renameTaskColumn(columnId, name, accentColorHex)
            _state.update { it.copy(statusMessage = "સ્ટેપ અપડેટ ✅") }
        }
    }

    fun moveColumnOrder(columnId: Long, delta: Int) {
        launchSafe {
            repository.saveTaskColumnOrder(moveColumn(_state.value.columns, columnId, delta))
        }
    }

    fun archiveColumn(columnId: Long, archived: Boolean) {
        launchSafe {
            repository.setTaskColumnArchived(columnId, archived)
            _state.update {
                it.copy(statusMessage = if (archived) "સ્ટેપ છુપાવ્યો 👁" else "સ્ટેપ દેખાય છે 👁")
            }
        }
    }

    fun deleteColumn(columnId: Long) {
        val column = _state.value.columns.firstOrNull { it.id == columnId } ?: return
        val remaining = _state.value.columns.size
        if (remaining <= 1) {
            _state.update { it.copy(statusMessage = "છેલ્લું સ્ટેપ દૂર કરી શકાતું નથી ⚠️") }
            return
        }
        launchSafe {
            repository.deleteTaskColumn(columnId)
            _state.update { it.copy(statusMessage = "\"${column.name}\" દૂર — કાર્ડ્સ પહેલા સ્ટેપે ગયા 🗑") }
        }
    }

    fun restoreDefaultColumns() {
        launchSafe {
            repository.resetTaskBoardDefaults()
            _state.update { it.copy(statusMessage = "ડિફૉલ્ટ સ્ટેપ્સ પાછા આવ્યા ✅") }
        }
    }

    /**
     * One tap that brings retired swatches onto the sticky-note palette. Cards already painted with
     * a palette colour keep it, so this never overwrites a choice the user actually made.
     */
    fun restyleLegacyCardColors() {
        launchSafe {
            val changed = repository.restyleLegacyTaskCards()
            val taped = repository.reTapeLegacyTaskSteps()
            _state.update {
                it.copy(
                    statusMessage = when {
                        changed > 0 && taped > 0 -> "$changed કાર્ડ + $taped સ્ટેપ નોટ-પેલેટમાં આવ્યા 🎨"
                        changed > 0 -> "$changed કાર્ડ નોટ-પેલેટમાં આવ્યા 🎨"
                        taped > 0 -> "$taped સ્ટેપના ટેપ-રંગ ફોટા પ્રમાણે થયા 🎨"
                        else -> "બધા રંગ પહેલેથી નોટ-પેલેટમાં છે ✅"
                    }
                )
            }
        }
    }

    // --------------------------------------------------------------- filters

    fun setSearch(query: String) = _state.update { it.copy(searchQuery = query) }

    fun setSubjectFilter(subjectId: Long?) = _state.update { it.copy(subjectFilterId = subjectId) }

    fun setPriorityFilter(priority: String?) = _state.update { it.copy(priorityFilter = priority) }

    fun toggleOnlyDueSoon() = _state.update { it.copy(onlyDueSoon = !it.onlyDueSoon) }

    /** Colour offered to a brand-new card so no two neighbours match. */
    fun suggestColorFor(columnId: Long): String =
        nextTaskCardColor(_state.value.cardsOf(columnId).map { it.colorHex }, TASK_CARD_PALETTE)
}
