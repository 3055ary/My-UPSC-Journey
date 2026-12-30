package com.example.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.SubjectEntity
import com.example.data.db.TaskCardEntity
import com.example.data.db.TaskColumnEntity
import com.example.data.taskboard.TASK_CARD_PALETTE
import com.example.data.taskboard.TASK_PRIORITIES
import com.example.data.taskboard.TaskBoardStats
import com.example.data.taskboard.TaskDueState
import com.example.data.taskboard.TaskSubtask
import com.example.data.taskboard.decodeSubtasks
import com.example.data.taskboard.encodeSubtasks
import com.example.data.taskboard.isBlockerColumn
import com.example.data.taskboard.isDoneColumn
import com.example.data.taskboard.newSubtaskId
import com.example.data.taskboard.parseTaskColorHex
import com.example.data.taskboard.taskCardDepth
import com.example.data.taskboard.taskCardLiftedPose
import com.example.data.taskboard.taskCardProgressPercent
import com.example.data.taskboard.taskDueState
import com.example.data.taskboard.taskDueStateLabel
import com.example.data.taskboard.taskPriorityLabel
import com.example.data.taskboard.taskTextColorOn
import com.example.data.taskboard.taskTimeLabel
import com.example.ui.components.FilterPill
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.TaskBoardUiState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Root-coordinate box of a column or a card — used to hit-test the long-press drag. */
private data class BoardBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val centerY: Float get() = (top + bottom) / 2f
    fun holdsX(x: Float): Boolean = x >= left - 8f && x <= right + 8f
}

/** The card lifted by a long-press, plus where the finger currently is. */
private class BoardDrag(val card: TaskCardEntity, val widthPx: Float, val grabX: Float, val grabY: Float) {
    var pointerX by mutableFloatStateOf(0f)
    var pointerY by mutableFloatStateOf(0f)
    var velocityX by mutableFloatStateOf(0f)
}

/**
 * 3D ટાસ્ક બોર્ડ — replaces the old live 3D mind map.
 *
 *  • Default steps TO-DO · PROGRESS · DONE · BLOCKER, plus any number of custom steps
 *    ("નવું સ્ટેપ" card at the right end of the board).
 *  • Task cards are coloured 3D slabs: extruded bottom face, bevel highlight, lean and depth
 *    shadow, each card free to wear its own colour.
 *  • Long-press a card to lift it, drag it over another step and drop — the step highlights,
 *    an insertion slot shows where it will land, and the move is persisted.
 *  • Tap a card for the full editor (title, notes, tag, colour, step, priority, due date+time,
 *    subject, progress, checklist, pin, move, delete with undo).
 */
@Composable
fun TaskBoardScreen(
    state: TaskBoardUiState,
    onBack: () -> Unit,
    onAddCard: (Long, String) -> Unit,
    onSaveCard: (TaskCardEntity, Boolean) -> Unit,
    onUpdateCard: (TaskCardEntity) -> Unit,
    onSetCardColor: (Long, String) -> Unit,
    onMoveCard: (Long, Long, Int) -> Unit,
    onDeleteCard: (TaskCardEntity) -> Unit,
    onUndoDeleteCard: () -> Unit,
    onAddColumn: (String) -> Unit,
    onRenameColumn: (Long, String, String?) -> Unit,
    onMoveColumnOrder: (Long, Int) -> Unit,
    onArchiveColumn: (Long, Boolean) -> Unit,
    onDeleteColumn: (Long) -> Unit,
    onRestoreDefaultColumns: () -> Unit,
    onSetSearch: (String) -> Unit,
    onSetSubjectFilter: (Long?) -> Unit,
    onSetPriorityFilter: (String?) -> Unit,
    onToggleOnlyDueSoon: () -> Unit,
    onClearStatus: () -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val boardState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }

    val columns = state.visibleColumns
    val columnBoxes = remember { mutableStateMapOf<Long, BoardBox>() }
    val cardBoxes = remember { mutableStateMapOf<Long, BoardBox>() }

    var drag by remember { mutableStateOf<BoardDrag?>(null) }
    var hoverColumnId by remember { mutableStateOf<Long?>(null) }
    var hoverIndex by remember { mutableIntStateOf(0) }
    var rootWidth by remember { mutableFloatStateOf(1f) }
    var boardOrigin by remember { mutableStateOf(Offset.Zero) }

    var editingCard by remember { mutableStateOf<TaskCardEntity?>(null) }
    var creatingInColumnId by remember { mutableStateOf<Long?>(null) }
    var showAddColumn by remember { mutableStateOf(false) }
    var managingColumn by remember { mutableStateOf<TaskColumnEntity?>(null) }
    var confirmDeleteCard by remember { mutableStateOf<TaskCardEntity?>(null) }
    var confirmDeleteColumn by remember { mutableStateOf<TaskColumnEntity?>(null) }

    LaunchedEffect(state.statusMessage) {
        val message = state.statusMessage ?: return@LaunchedEffect
        val undoable = message.contains("દૂર થયું")
        val result = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = if (undoable) "પાછું લાવો" else null,
            withDismissAction = !undoable
        )
        if (result == SnackbarResult.ActionPerformed) onUndoDeleteCard()
        onClearStatus()
    }

    Scaffold(
        topBar = {
            UpscTopBar(
                title = "3D ટાસ્ક બોર્ડ",
                subtitle = "કાર્ડ લોન્ગ-પ્રેસ કરીને સ્ટેપ બદલો",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onRestoreDefaultColumns) {
                        Icon(Icons.Default.Restore, contentDescription = "ડિફૉલ્ટ સ્ટેપ્સ પાછા લાવો")
                    }
                    IconButton(onClick = { showAddColumn = true }) {
                        Icon(Icons.Default.Add, contentDescription = "નવું સ્ટેપ ઉમેરો")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color.Transparent
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .onGloballyPositioned { coords ->
                    rootWidth = coords.size.width.toFloat()
                    val b = coords.boundsInRoot()
                    boardOrigin = Offset(b.left, b.top)
                }
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                BoardSummaryRow(
                    stats = state.stats,
                    onlyDueSoon = state.onlyDueSoon,
                    onToggleOnlyDueSoon = onToggleOnlyDueSoon
                )
                BoardFilterRow(
                    state = state,
                    onSetSearch = onSetSearch,
                    onSetSubjectFilter = onSetSubjectFilter,
                    onSetPriorityFilter = onSetPriorityFilter
                )
                Spacer(Modifier.height(8.dp))

                if (columns.isEmpty()) {
                    EmptyBoardHint(onAddColumn = { showAddColumn = true })
                } else {
                    LazyRow(
                        state = boardState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(columns, key = { it.id }) { column ->
                            val cards = state.cardsOf(column.id)
                            val isTarget = drag != null && hoverColumnId == column.id
                            BoardColumnPanel(
                                column = column,
                                cards = cards,
                                isDropTarget = isTarget,
                                draggingCardId = drag?.card?.id,
                                insertionIndex = if (isTarget) hoverIndex else -1,
                                todayEpochDay = state.todayEpochDay,
                                onColumnBounds = { box -> columnBoxes[column.id] = box },
                                onCardBounds = { cardId, box -> cardBoxes[cardId] = box },
                                onAddCard = { creatingInColumnId = column.id },
                                onManageColumn = { managingColumn = column },
                                onOpenCard = { card -> editingCard = card },
                                onToggleDone = { card ->
                                    val doneColumn = columns.firstOrNull { isDoneColumn(it) }
                                    when {
                                        doneColumn != null && card.columnId != doneColumn.id ->
                                            onMoveCard(card.id, doneColumn.id, Int.MAX_VALUE)
                                        else -> onUpdateCard(card.copy(progressPercent = if (card.progressPercent >= 100) 0 else 100))
                                    }
                                },
                                onCycleColor = { card -> onSetCardColor(card.id, nextBoardColor(card.colorHex)) },
                                onDragStart = { card, grabX, grabY, widthPx ->
                                    val origin = cardBoxes[card.id]
                                    drag = BoardDrag(card, widthPx, grabX, grabY).also { d ->
                                        d.pointerX = (origin?.left ?: 0f) + grabX
                                        d.pointerY = (origin?.top ?: 0f) + grabY
                                    }
                                    hoverColumnId = column.id
                                    hoverIndex = cards.size
                                },
                                onDrag = { dx, dy ->
                                    val d = drag ?: return@BoardColumnPanel
                                    d.velocityX = dx
                                    d.pointerX += dx
                                    d.pointerY += dy
                                    val hit = columnBoxes.entries.firstOrNull { (_, box) -> box.holdsX(d.pointerX) }
                                    val targetId = hit?.key
                                    if (targetId != null) {
                                        if (hoverColumnId != targetId) hoverColumnId = targetId
                                        hoverIndex = slotIndexForPointer(
                                            pointerY = d.pointerY,
                                            orderedCards = state.cardsOf(targetId).filterNot { it.id == d.card.id },
                                            cardBoxes = cardBoxes
                                        )
                                    }
                                    if (d.pointerX < rootWidth * 0.14f) {
                                        scope.launch { boardState.scrollBy(-22f) }
                                    } else if (d.pointerX > rootWidth * 0.86f) {
                                        scope.launch { boardState.scrollBy(22f) }
                                    }
                                },
                                onDragFinish = { commit: Boolean ->
                                    val d = drag
                                    val target = hoverColumnId
                                    if (commit && d != null && target != null) {
                                        // Room write happens in the ViewModel, off the pointer frame.
                                        onMoveCard(d.card.id, target, hoverIndex)
                                    }
                                    drag = null
                                    hoverColumnId = null
                                }
                            )
                        }
                        item(key = "task_board_add_step") {
                            AddStepCard(onClick = { showAddColumn = true })
                        }
                    }
                }
            }

            // ---------------------------------------------------- lifted 3D card ghost
            drag?.let { d ->
                val pose = taskCardLiftedPose(d.velocityX)
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (d.pointerX - d.grabX - boardOrigin.x).roundToInt(),
                                (d.pointerY - d.grabY - boardOrigin.y).roundToInt()
                            )
                        }
                        .width(with(density) { d.widthPx.toDp() })
                        .graphicsLayer {
                            rotationY = pose.rotationY
                            rotationX = pose.rotationX
                            scaleX = pose.scale
                            scaleY = pose.scale
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                            cameraDistance = 18f * this.density
                            this.shadowElevation = 22f
                        }
                        .shadow(24.dp, RoundedCornerShape(18.dp), clip = false)
                ) {
                    TaskCard3D(
                        card = d.card,
                        column = columns.firstOrNull { it.id == d.card.columnId },
                        todayEpochDay = state.todayEpochDay,
                        isLifted = true,
                        onTap = null,
                        onToggleDone = null,
                        onCycleColor = null
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------------ dialogs
    creatingInColumnId?.let { columnId ->
        val name = columns.firstOrNull { it.id == columnId }?.name.orEmpty()
        InputDialog(
            title = "\"$name\" માં નવું કાર્ડ",
            label = "કામનું નામ",
            confirmLabel = "ઉમેરો",
            onDismiss = { creatingInColumnId = null },
            onConfirm = { text ->
                onAddCard(columnId, text)
                creatingInColumnId = null
            }
        )
    }

    if (showAddColumn) {
        InputDialog(
            title = "નવું સ્ટેપ ઉમેરો",
            label = "સ્ટેપનું નામ (REVIEW, RESEARCH…)",
            confirmLabel = "સ્ટેપ બનાવો",
            onDismiss = { showAddColumn = false },
            onConfirm = { text ->
                onAddColumn(text)
                showAddColumn = false
            }
        )
    }

    managingColumn?.let { column ->
        ColumnSettingsDialog(
            column = column,
            columns = columns,
            cardCount = state.cardsOf(column.id).size,
            onDismiss = { managingColumn = null },
            onApply = { name, colorHex -> onRenameColumn(column.id, name, colorHex) },
            onMoveOrder = { delta -> onMoveColumnOrder(column.id, delta) },
            onArchive = {
                onArchiveColumn(column.id, !column.isArchived)
                managingColumn = null
            },
            onDelete = {
                confirmDeleteColumn = column
                managingColumn = null
            }
        )
    }

    confirmDeleteColumn?.let { column ->
        ConfirmDialog(
            title = "સ્ટેપ દૂર કરો?",
            message = "\"${column.name}\" દૂર થશે અને તેના ${state.cardsOf(column.id).size} કાર્ડ્સ " +
                "પ્રથમ સ્ટેપમાં જશે — કંઈ ડિલીટ નહીં થાય.",
            confirmLabel = "દૂર કરો",
            onDismiss = { confirmDeleteColumn = null },
            onConfirm = {
                onDeleteColumn(column.id)
                confirmDeleteColumn = null
            }
        )
    }

    confirmDeleteCard?.let { card ->
        ConfirmDialog(
            title = "કાર્ડ દૂર કરો?",
            message = "\"${card.title}\" બોર્ડમાંથી નીકળી જશે. સ્નૅકબારના \"પાછું લાવો\" થી તરત પરત આવી શકે છે.",
            confirmLabel = "દૂર કરો",
            onDismiss = { confirmDeleteCard = null },
            onConfirm = {
                onDeleteCard(card)
                confirmDeleteCard = null
            }
        )
    }

    editingCard?.let { card ->
        CardEditorDialog(
            card = card,
            columns = columns,
            subjects = state.subjects,
            onDismiss = { editingCard = null },
            onSave = { updated ->
                onSaveCard(updated, false)
                editingCard = null
            },
            onDelete = {
                confirmDeleteCard = card
                editingCard = null
            }
        )
    }
}

// ---------------------------------------------------------------------------
// Column panel + cards
// ---------------------------------------------------------------------------

@Composable
private fun BoardColumnPanel(
    column: TaskColumnEntity,
    cards: List<TaskCardEntity>,
    isDropTarget: Boolean,
    draggingCardId: Long?,
    insertionIndex: Int,
    todayEpochDay: Long,
    onColumnBounds: (BoardBox) -> Unit,
    onCardBounds: (Long, BoardBox) -> Unit,
    onAddCard: () -> Unit,
    onManageColumn: () -> Unit,
    onOpenCard: (TaskCardEntity) -> Unit,
    onToggleDone: (TaskCardEntity) -> Unit,
    onCycleColor: (TaskCardEntity) -> Unit,
    onDragStart: (TaskCardEntity, Float, Float, Float) -> Unit,
    onDrag: (Float, Float) -> Unit,
    onDragFinish: (Boolean) -> Unit
) {
    val ext = LocalUpscColors.current
    val accent = Color(parseTaskColorHex(column.accentColorHex))
    val scroll = rememberScrollState()

    Surface(
        modifier = Modifier
            .width(282.dp)
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val b = coords.boundsInRoot()
                onColumnBounds(BoardBox(b.left, b.top, b.right, b.bottom))
            }
            .graphicsLayer {
                rotationY = if (isDropTarget) 0f else -2.2f
                cameraDistance = 24f * this.density
                scaleX = if (isDropTarget) 1.015f else 1f
                scaleY = if (isDropTarget) 1.015f else 1f
            },
        shape = RoundedCornerShape(24.dp),
        color = ext.cardSurface.copy(alpha = if (isDropTarget) 0.99f else 0.94f),
        border = BorderStroke(if (isDropTarget) 2.dp else 1.dp, if (isDropTarget) accent else ext.cardBorder),
        shadowElevation = if (isDropTarget) 14.dp else 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = column.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${cards.size}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accent)
                        .padding(horizontal = 8.dp, vertical = 1.dp)
                )
                IconButton(onClick = onAddCard, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "\"${column.name}\" માં કાર્ડ ઉમેરો",
                        tint = accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onManageColumn, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Default.Layers, contentDescription = "સ્ટેપ સેટિંગ્સ", modifier = Modifier.size(17.dp))
                }
            }
            if (isDoneColumn(column) || isBlockerColumn(column)) {
                Text(
                    text = if (isDoneColumn(column)) "પૂર્ણ થયેલ કામ" else "અટકેલ કામ — કારણ નોંધો",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(9.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                if (cards.isEmpty()) {
                    EmptyColumnSlot(isDropTarget = isDropTarget, accent = accent)
                }
                cards.forEachIndexed { index, card ->
                    if (isDropTarget && insertionIndex == index && card.id != draggingCardId) {
                        DropSlotLine(accent = accent)
                    }
                    if (card.id == draggingCardId) {
                        GhostCardSlot()
                    } else {
                        DraggableTaskCard(
                            card = card,
                            column = column,
                            index = index,
                            count = cards.size,
                            todayEpochDay = todayEpochDay,
                            onBounds = { box -> onCardBounds(card.id, box) },
                            onTap = { onOpenCard(card) },
                            onToggleDone = { onToggleDone(card) },
                            onCycleColor = { onCycleColor(card) },
                            onDragStart = { grabX, grabY, widthPx -> onDragStart(card, grabX, grabY, widthPx) },
                            onDrag = onDrag,
                            onDragEnd = { onDragFinish(true) },
                            onDragCancel = { onDragFinish(false) }
                        )
                    }
                }
                if (isDropTarget && insertionIndex >= cards.size && cards.isNotEmpty()) {
                    DropSlotLine(accent = accent)
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun DraggableTaskCard(
    card: TaskCardEntity,
    column: TaskColumnEntity,
    index: Int,
    count: Int,
    todayEpochDay: Long,
    onBounds: (BoardBox) -> Unit,
    onTap: () -> Unit,
    onToggleDone: () -> Unit,
    onCycleColor: () -> Unit,
    onDragStart: (Float, Float, Float) -> Unit,
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
) {
    val density = LocalDensity.current
    var sizePx by remember { mutableStateOf(Size.Zero) }
    var lifted by remember { mutableStateOf(false) }
    val depth = taskCardDepth(index, count)
    val shadowColor = Color(parseTaskColorHex(card.colorHex, 0xFF14181F.toInt()))
    val elevation by animateDpAsState(
        targetValue = if (lifted) 18.dp else (2.dp + depth.lift.dp / 2f),
        animationSpec = tween(170),
        label = "card-lift"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                sizePx = coords.size.toSize()
                val b = coords.boundsInRoot()
                onBounds(BoardBox(b.left, b.top, b.right, b.bottom))
            }
            .graphicsLayer {
                rotationY = depth.rotationY
                rotationX = depth.rotationX
                scaleX = depth.scale
                scaleY = depth.scale
                transformOrigin = TransformOrigin(0.5f, 0.65f)
                cameraDistance = 16f * this.density
            }
            .shadow(elevation, RoundedCornerShape(18.dp), clip = false, ambientColor = shadowColor, spotColor = shadowColor)
            .pointerInput(card.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset ->
                        lifted = true
                        onDragStart(offset.x, offset.y, sizePx.width)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount.x, dragAmount.y)
                    },
                    onDragEnd = {
                        lifted = false
                        onDragEnd()
                    },
                    onDragCancel = {
                        lifted = false
                        onDragCancel()
                    }
                )
            }
            .clickable(onClick = onTap)
    ) {
        TaskCard3D(
            card = card,
            column = column,
            todayEpochDay = todayEpochDay,
            isLifted = lifted,
            onTap = null,
            onToggleDone = onToggleDone,
            onCycleColor = onCycleColor
        )
    }
}

/** The coloured 3D slab: extruded lower face + bevel highlight + chip row + title + due line. */
@Composable
private fun TaskCard3D(
    card: TaskCardEntity,
    column: TaskColumnEntity?,
    todayEpochDay: Long,
    isLifted: Boolean,
    onTap: (() -> Unit)?,
    onToggleDone: (() -> Unit)?,
    onCycleColor: (() -> Unit)?
) {
    val body = Color(parseTaskColorHex(card.colorHex, 0xFF9255F5.toInt()))
    val ink = Color(taskTextColorOn(card.colorHex))
    val done = card.progressPercent >= 100 || isDoneColumn(column)
    val shape = RoundedCornerShape(18.dp)

    Box(modifier = Modifier.fillMaxWidth()) {
        // Fake thickness: a darker slab peeking out below/right of the card face.
        Canvas(modifier = Modifier.matchParentSize().padding(top = 8.dp)) {
            drawRoundRect(
                color = body.copy(alpha = 0.42f),
                topLeft = Offset(5f, 10f),
                size = Size(size.width - 10f, size.height - 14f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(20f, 20f)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        0f to body.copy(alpha = 0.97f),
                        0.55f to body,
                        1f to body.copy(alpha = 0.86f)
                    )
                )
                .border(
                    width = if (isLifted) 1.6.dp else 1.dp,
                    color = Color.White.copy(alpha = if (isLifted) 0.75f else 0.35f),
                    shape = shape
                )
                .then(if (onTap != null) Modifier.clickable(onClick = onTap) else Modifier)
                .padding(start = 13.dp, end = 11.dp, top = 10.dp, bottom = 11.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.55f))
            )
            Spacer(Modifier.height(9.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (card.tag.isNotBlank()) {
                    CardChip(text = card.tag.trim().uppercase(), ink = ink)
                    Spacer(Modifier.width(6.dp))
                }
                if (card.isPinned) {
                    Icon(
                        Icons.Default.PushPin,
                        contentDescription = "પિન થયેલ કાર્ડ",
                        tint = ink.copy(alpha = 0.92f),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Spacer(Modifier.weight(1f))
                if (onCycleColor != null) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.24f))
                            .clickable(onClick = onCycleColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Flag,
                            contentDescription = "કાર્ડનો રંગ બદલો",
                            tint = ink,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(7.dp))
            Text(
                text = card.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                color = ink,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None
            )
            if (card.notes.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = card.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = ink.copy(alpha = 0.86f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val subtasks = decodeSubtasks(card.subtasksJson)
            val percent = taskCardProgressPercent(card)
            if (subtasks.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "ચેક ${subtasks.count { it.isDone }}/${subtasks.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ink.copy(alpha = 0.92f)
                    )
                    Spacer(Modifier.width(8.dp))
                    subtasks.take(7).forEach { item ->
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    Color.White.copy(alpha = if (item.isDone) 0.95f else 0.28f)
                                )
                        )
                        Spacer(Modifier.width(3.dp))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val due = taskDueState(card.dueDateIso, todayEpochDay)
                val dueText = buildDueLabel(card, due)
                if (dueText.isNotBlank()) {
                    CardChip(
                        text = dueText,
                        ink = ink,
                        strong = due == TaskDueState.OVERDUE || due == TaskDueState.TODAY
                    )
                }
                Spacer(Modifier.weight(1f))
                if (card.priority == "URGENT" || card.priority == "HIGH") {
                    CardChip(
                        text = taskPriorityLabel(card.priority),
                        ink = ink,
                        strong = card.priority == "URGENT"
                    )
                    Spacer(Modifier.width(6.dp))
                }
                if (onToggleDone != null || percent > 0) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (done) 0.95f else 0.24f))
                            .then(if (onToggleDone != null) Modifier.clickable(onClick = onToggleDone) else Modifier),
                        contentAlignment = Alignment.Center
                    ) {
                        if (done) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = "પૂર્ણ",
                                tint = body,
                                modifier = Modifier.size(15.dp)
                            )
                        } else {
                            Text(
                                text = if (percent > 0) "$percent" else "·",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = ink
                            )
                        }
                    }
                }
            }
            if (percent in 1..99 || subtasks.isNotEmpty()) {
                Spacer(Modifier.height(9.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((percent / 100f).coerceIn(0.03f, 1f))
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.95f))
                    )
                }
            }
        }
    }
}

private fun buildDueLabel(card: TaskCardEntity, due: TaskDueState): String {
    val parts = mutableListOf<String>()
    card.dueDateIso?.let { iso -> parts.add(shortDateLabel(iso)) }
    taskTimeLabel(card.dueTimeMinutes).takeIf { it.isNotBlank() }?.let { parts.add(it) }
    taskDueStateLabel(due).takeIf { it.isNotBlank() && it != "પછી" }?.let { parts.add(it) }
    return parts.joinToString(" · ")
}

/** "2026-01-05" → "05/01"; anything unparseable is shown as-is. */
private fun shortDateLabel(iso: String): String {
    val p = iso.split("-")
    return if (p.size == 3) "${p[2]}/${p[1]}" else iso
}

@Composable
private fun CardChip(text: String, ink: Color, strong: Boolean = false) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (strong) Color.Black.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.22f))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (strong) Color.White else ink.copy(alpha = 0.95f)
        )
    }
}

@Composable
private fun DropSlotLine(accent: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .background(accent)
    )
}

@Composable
private fun GhostCardSlot() {
    val ext = LocalUpscColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(ext.cardBorder.copy(alpha = 0.3f))
            .border(1.5.dp, ext.cardBorder, RoundedCornerShape(18.dp))
    )
}

@Composable
private fun EmptyColumnSlot(isDropTarget: Boolean, accent: Color) {
    val ext = LocalUpscColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 130.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(accent.copy(alpha = if (isDropTarget) 0.18f else 0.07f))
            .border(1.5.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (isDropTarget) "અહીં છોડો ⬇" else "કાર્ડ લોન્ગ-પ્રેસ કરીને અહીં લાવો",
            style = MaterialTheme.typography.labelMedium,
            color = ext.textMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(14.dp)
        )
    }
}

@Composable
private fun AddStepCard(onClick: () -> Unit) {
    val ext = LocalUpscColors.current
    Surface(
        modifier = Modifier
            .width(118.dp)
            .fillMaxSize()
            .graphicsLayer {
                rotationY = -3f
                cameraDistance = 24f * this.density
            },
        shape = RoundedCornerShape(24.dp),
        color = ext.cardElevated.copy(alpha = 0.6f),
        border = BorderStroke(1.5.dp, ext.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClick = onClick),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = ext.lavenderAccent)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "નવું સ્ટેપ",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun EmptyBoardHint(onAddColumn: () -> Unit) {
    val ext = LocalUpscColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(18.dp),
        shape = RoundedCornerShape(24.dp),
        color = ext.cardSurface,
        border = BorderStroke(1.dp, ext.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("બોર્ડ પર કોઈ સ્ટેપ નથી", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "TO-DO · PROGRESS · DONE · BLOCKER પાછા લાવો, અથવા નવું સ્ટેપ બનાવો.",
                style = MaterialTheme.typography.bodySmall,
                color = ext.textMuted,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(onClick = onAddColumn) { Text("નવું સ્ટેપ ઉમેરો") }
        }
    }
}

// ---------------------------------------------------------------------------
// Summary + filters
// ---------------------------------------------------------------------------

@Composable
private fun BoardSummaryRow(stats: TaskBoardStats, onlyDueSoon: Boolean, onToggleOnlyDueSoon: () -> Unit) {
    val ext = LocalUpscColors.current
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { SummaryPill("કુલ", "${stats.total}", ext.lavenderAccent, false, null) }
        item { SummaryPill("PROGRESS", "${stats.inProgress}", Color(0xFFCF9517), false, null) }
        item { SummaryPill("DONE", "${stats.done}", Color(0xFF2E9E6B), false, null) }
        item { SummaryPill("BLOCKER", "${stats.blocker}", Color(0xFF62969F), false, null) }
        item { SummaryPill("મુદત વીતી", "${stats.overdue}", Color(0xFFE63276), onlyDueSoon, onToggleOnlyDueSoon) }
        item { SummaryPill("પૂર્ણતા", "${stats.completionPercent}%", ext.cyan, false, null) }
    }
}

@Composable
private fun SummaryPill(
    label: String,
    value: String,
    color: Color,
    selected: Boolean,
    onClick: (() -> Unit)?
) {
    val ext = LocalUpscColors.current
    Surface(
        modifier = Modifier
            .clip(CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = CircleShape,
        color = if (selected) color else ext.cardSurface,
        border = BorderStroke(1.dp, if (selected) color else ext.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun BoardFilterRow(
    state: TaskBoardUiState,
    onSetSearch: (String) -> Unit,
    onSetSubjectFilter: (Long?) -> Unit,
    onSetPriorityFilter: (String?) -> Unit
) {
    val ext = LocalUpscColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSetSearch,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            placeholder = { Text("કાર્ડ શોધો — નામ, નોંધ, ટૅગ", style = MaterialTheme.typography.bodySmall) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(19.dp)) },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSetSearch("") }) {
                        Icon(Icons.Default.Close, contentDescription = "શોધ સાફ કરો", modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            textStyle = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(7.dp))
        LazyRow(
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterPill(
                    label = "બધી પ્રાયોરિટી",
                    selected = state.priorityFilter == null,
                    onClick = { onSetPriorityFilter(null) }
                )
            }
            items(TASK_PRIORITIES) { priority ->
                FilterPill(
                    label = taskPriorityLabel(priority),
                    selected = state.priorityFilter == priority,
                    onClick = { onSetPriorityFilter(if (state.priorityFilter == priority) null else priority) },
                    accentColor = Color(parseTaskColorHex(priorityColor(priority)))
                )
            }
            item {
                FilterPill(
                    label = "બધા વિષય",
                    selected = state.subjectFilterId == null,
                    onClick = { onSetSubjectFilter(null) }
                )
            }
            items(state.subjects) { subject ->
                FilterPill(
                    label = subject.name,
                    selected = state.subjectFilterId == subject.id,
                    onClick = { onSetSubjectFilter(if (state.subjectFilterId == subject.id) null else subject.id) }
                )
            }
        }
    }
}

private fun priorityColor(priority: String): String = when (priority) {
    "URGENT" -> "#E63276"
    "HIGH" -> "#CF9517"
    "LOW" -> "#62969F"
    else -> "#9255F5"
}

// ---------------------------------------------------------------------------
// Dialogs
// ---------------------------------------------------------------------------

@Composable
private fun ColumnSettingsDialog(
    column: TaskColumnEntity,
    columns: List<TaskColumnEntity>,
    cardCount: Int,
    onDismiss: () -> Unit,
    onApply: (String, String) -> Unit,
    onMoveOrder: (Int) -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit
) {
    val ext = LocalUpscColors.current
    var name by remember { mutableStateOf(column.name) }
    var colorHex by remember { mutableStateOf(column.accentColorHex) }
    val index = columns.indexOfFirst { it.id == column.id }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onApply(name, colorHex); onDismiss() }) { Text("સેવ કરો") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("બંધ કરો") } },
        title = { Text("સ્ટેપ સેટિંગ્સ") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("સ્ટેપનું નામ") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text("સ્ટેપનો રંગ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(7.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    com.example.data.taskboard.TASK_COLUMN_PALETTE.chunked(4).forEach { row ->
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            row.forEach { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color(parseTaskColorHex(hex)))
                                        .border(
                                            width = if (colorHex.equals(hex, true)) 3.dp else 1.dp,
                                            color = if (colorHex.equals(hex, true))
                                                MaterialTheme.colorScheme.onSurface else ext.cardBorder,
                                            shape = CircleShape
                                        )
                                        .clickable { colorHex = hex }
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "$cardCount કાર્ડ્સ · સ્થાન ${index + 1}/${columns.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.textMuted
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onMoveOrder(-1) },
                        enabled = index > 0,
                        modifier = Modifier.weight(1f)
                    ) { Text("◀ ડાબે") }
                    OutlinedButton(
                        onClick = { onMoveOrder(1) },
                        enabled = index in 0 until columns.lastIndex,
                        modifier = Modifier.weight(1f)
                    ) { Text("જમણે ▶") }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onArchive,
                        modifier = Modifier.weight(1f)
                    ) { Text(if (column.isArchived) "સ્ટેપ બતાવો" else "સ્ટેપ છુપાવો") }
                    OutlinedButton(
                        onClick = onDelete,
                        enabled = columns.size > 1,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f)
                    ) { Text("દૂર કરો") }
                }
                if (columns.size <= 1) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "છેલ્લું સ્ટેપ દૂર કરી શકાતું નથી.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted
                    )
                }
            }
        }
    )
}

@Composable
private fun CardEditorDialog(
    card: TaskCardEntity,
    columns: List<TaskColumnEntity>,
    subjects: List<SubjectEntity>,
    onDismiss: () -> Unit,
    onSave: (TaskCardEntity) -> Unit,
    onDelete: () -> Unit
) {
    val ext = LocalUpscColors.current
    val context = LocalContext.current
    var draft by remember { mutableStateOf(card) }
    var subtasks = remember { mutableStateListOf<TaskSubtask>().apply { addAll(decodeSubtasks(card.subtasksJson)) } }
    var newSubtask by remember { mutableStateOf("") }
    var showSubjectMenu by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
                .alpha(1f),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, ext.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(Color(parseTaskColorHex(draft.colorHex)))
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        text = "કાર્ડ એડિટ કરો",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "બંધ કરો")
                    }
                }
                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = draft.title,
                    onValueChange = { draft = draft.copy(title = it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("કામનું નામ") },
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp)
                )
                Spacer(Modifier.height(9.dp))
                OutlinedTextField(
                    value = draft.notes,
                    onValueChange = { draft = draft.copy(notes = it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("નોંધ / વિગત") },
                    minLines = 2,
                    maxLines = 5,
                    shape = RoundedCornerShape(16.dp)
                )
                Spacer(Modifier.height(9.dp))
                OutlinedTextField(
                    value = draft.tag,
                    onValueChange = { draft = draft.copy(tag = it.take(20)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("ટૅગ (MATH · week-3)") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )

                Spacer(Modifier.height(15.dp))
                EditorSectionLabel("કાર્ડનો રંગ")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(TASK_CARD_PALETTE) { hex ->
                        val picked = draft.colorHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(parseTaskColorHex(hex)))
                                .border(
                                    width = if (picked) 3.dp else 1.dp,
                                    color = if (picked) MaterialTheme.colorScheme.onSurface
                                        else Color.White.copy(alpha = 0.7f),
                                    shape = CircleShape
                                )
                                .clickable { draft = draft.copy(colorHex = hex) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (picked) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color(taskTextColorOn(hex)),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(13.dp))
                EditorSectionLabel("સ્ટેપ — અહીંથી તરત ખસેડો")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(columns) { column ->
                        FilterPill(
                            label = column.name,
                            selected = draft.columnId == column.id,
                            onClick = { draft = draft.copy(columnId = column.id, sortOrder = Int.MAX_VALUE) },
                            accentColor = Color(parseTaskColorHex(column.accentColorHex))
                        )
                    }
                }

                Spacer(Modifier.height(13.dp))
                EditorSectionLabel("પ્રાયોરિટી")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(TASK_PRIORITIES) { priority ->
                        FilterPill(
                            label = taskPriorityLabel(priority),
                            selected = draft.priority.equals(priority, ignoreCase = true),
                            onClick = { draft = draft.copy(priority = priority) },
                            accentColor = Color(parseTaskColorHex(priorityColor(priority)))
                        )
                    }
                }

                Spacer(Modifier.height(13.dp))
                EditorSectionLabel("મુદત")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        val cal = java.util.Calendar.getInstance()
                        android.app.DatePickerDialog(
                            context,
                            { _, year, month, day ->
                                draft = draft.copy(
                                    dueDateIso = String.format(
                                        java.util.Locale.US, "%04d-%02d-%02d", year, month + 1, day
                                    )
                                )
                            },
                            cal.get(java.util.Calendar.YEAR),
                            cal.get(java.util.Calendar.MONTH),
                            cal.get(java.util.Calendar.DAY_OF_MONTH)
                        ).show()
                    }) {
                        Icon(Icons.Default.Alarm, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(draft.dueDateIso ?: "તારીખ પસંદ કરો", maxLines = 1)
                    }
                    Spacer(Modifier.width(6.dp))
                    IconButton(onClick = {
                        val current = if (draft.dueTimeMinutes < 0) 9 * 60 else draft.dueTimeMinutes
                        android.app.TimePickerDialog(
                            context,
                            { _, hour, minute -> draft = draft.copy(dueTimeMinutes = hour * 60 + minute) },
                            current / 60,
                            current % 60,
                            false
                        ).show()
                    }) {
                        Icon(Icons.Default.Schedule, contentDescription = "સમય પસંદ કરો")
                    }
                    if (draft.dueTimeMinutes >= 0) {
                        Text(
                            text = taskTimeLabel(draft.dueTimeMinutes),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { draft = draft.copy(dueDateIso = null, dueTimeMinutes = -1) }) {
                        Text("દૂર કરો")
                    }
                }

                Spacer(Modifier.height(9.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EditorSectionLabel("વિષય")
                    Spacer(Modifier.width(10.dp))
                    Box {
                        FilledTonalButton(onClick = { showSubjectMenu = true }) {
                            Text(
                                text = subjects.firstOrNull { it.id == draft.subjectId }?.name ?: "વિષય પસંદ કરો",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        DropdownMenu(
                            expanded = showSubjectMenu,
                            onDismissRequest = { showSubjectMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("કોઈ વિષય નહીં") },
                                onClick = {
                                    draft = draft.copy(subjectId = null)
                                    showSubjectMenu = false
                                }
                            )
                            subjects.forEach { subject ->
                                DropdownMenuItem(
                                    text = { Text(subject.name) },
                                    onClick = {
                                        draft = draft.copy(subjectId = subject.id)
                                        showSubjectMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(9.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EditorSectionLabel("પ્રગતિ")
                    Slider(
                        value = draft.progressPercent.toFloat(),
                        onValueChange = { draft = draft.copy(progressPercent = it.roundToInt().coerceIn(0, 100)) },
                        valueRange = 0f..100f,
                        steps = 3,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "${draft.progressPercent}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EditorSectionLabel("ચેકલિસ્ટ")
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { draft = draft.copy(isPinned = !draft.isPinned) }) {
                        Icon(
                            Icons.Default.PushPin,
                            contentDescription = "કાર્ડ પિન કરો / ખોલો",
                            tint = if (draft.isPinned) ext.lavenderAccent else ext.textMuted
                        )
                    }
                }
                subtasks.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(21.dp)
                                .clip(CircleShape)
                                .background(if (item.isDone) ext.emerald else ext.cardBorder.copy(alpha = 0.7f))
                                .clickable {
                                    val position = subtasks.indexOfFirst { each -> each.id == item.id }
                                    if (position >= 0) {
                                        subtasks[position] = item.copy(isDone = !item.isDone)
                                        draft = draft.copy(subtasksJson = encodeSubtasks(subtasks.toList()))
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (item.isDone) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyMedium,
                            textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                subtasks.removeAll { each -> each.id == item.id }
                                draft = draft.copy(subtasksJson = encodeSubtasks(subtasks.toList()))
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "ચેક ઐટમ દૂર કરો", modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newSubtask,
                        onValueChange = { newSubtask = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("નવી ચેક ઐટમ", style = MaterialTheme.typography.bodySmall) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = {
                        if (newSubtask.isNotBlank()) {
                            subtasks.add(TaskSubtask(newSubtaskId(), newSubtask.trim()))
                            draft = draft.copy(subtasksJson = encodeSubtasks(subtasks.toList()))
                            newSubtask = ""
                        }
                    }) {
                        Icon(Icons.Default.Add, contentDescription = "ચેકલિસ્ટમાં ઉમેરો")
                    }
                }

                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("દૂર કરો")
                    }
                    FilledTonalButton(onClick = { onSave(draft) }, modifier = Modifier.weight(1f)) {
                        Text("સેવ કરો")
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
private fun InputDialog(
    title: String,
    label: String,
    initial: String = "",
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(label) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("રદ કરો") } }
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("રહો દૂર") } }
    )
}

// ---------------------------------------------------------------------------
// Small helpers
// ---------------------------------------------------------------------------

/** Insertion slot for the dragged card inside the hovered column, from the finger's Y. */
private fun slotIndexForPointer(
    pointerY: Float,
    orderedCards: List<TaskCardEntity>,
    cardBoxes: Map<Long, BoardBox>
): Int {
    var index = 0
    for (card in orderedCards) {
        val box = cardBoxes[card.id] ?: continue
        if (pointerY <= box.centerY) return index
        index++
    }
    return orderedCards.size
}

/** Next palette colour after the card's current one. */
private fun nextBoardColor(current: String): String {
    val idx = TASK_CARD_PALETTE.indexOfFirst { it.equals(current, ignoreCase = true) }
    return TASK_CARD_PALETTE[(idx + 1 + TASK_CARD_PALETTE.size) % TASK_CARD_PALETTE.size]
}
