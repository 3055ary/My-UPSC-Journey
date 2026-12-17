package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.studyplan.StudyPlanBox
import com.example.data.studyplan.StudyPlanBoxItem
import com.example.data.studyplan.StudyPlanItemStatus
import com.example.data.studyplan.daysBetween
import com.example.data.studyplan.epochDayToDisplay
import com.example.data.studyplan.isoToEpochDay
import com.example.data.studyplan.itemDateRanges
import com.example.data.studyplan.itemStatus
import com.example.data.studyplan.studyDaysAfterBuffer
import com.example.ui.components.DarkCard
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.StudyPlanUiState
import kotlinx.coroutines.launch

/**
 * Box-based Study Planning:
 *  • create boxes, add subjects into each box,
 *  • pick an exam date → remaining days auto-averaged across arranged subjects,
 *  • +/− day adjustments per subject, lock days, revision buffer %,
 *  • sequential date ranges, progress badges (tap to cycle), 1-tap jump to subject.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyPlanningScreen(
    state: StudyPlanUiState,
    onBack: () -> Unit,
    onCreateBox: (String) -> Unit,
    onRenameBox: (String, String) -> Unit,
    onDeleteBox: (String) -> Unit,
    onSetExamDate: (String, String?) -> Unit,
    onSetBuffer: (String, Int) -> Unit,
    onRedistribute: (String) -> Unit,
    onAddSubject: (String, Long) -> Unit,
    onAddAllMissing: (String) -> Unit,
    onRemoveSubject: (String, Long) -> Unit,
    onAdjustDays: (String, Long, Int) -> Unit,
    onToggleLock: (String, Long) -> Unit,
    onCycleProgress: (String, Long) -> Unit,
    onMoveItem: (String, Long, Boolean) -> Unit,
    onOpenSubject: (Long) -> Unit,
    onClearStatus: () -> Unit
) {
    val ext = LocalUpscColors.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var selectedBoxId by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<StudyPlanBox?>(null) }
    var showAddSubjectDialog by remember { mutableStateOf(false) }

    val boxes = state.boxes
    val selectedBox = boxes.firstOrNull { it.id == selectedBoxId } ?: boxes.firstOrNull()

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onClearStatus()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("સ્ટડી પ્લાનિંગ • બોક્સ", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "પાછળ")
                    }
                },
                actions = {
                    IconButton(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "નવું બોક્સ", tint = ext.cyan)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ---------------------------------------------------- box selector
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(boxes, key = { it.id }) { box ->
                        val selected = box.id == selectedBox?.id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (selected) ext.cyan.copy(alpha = 0.18f)
                                    else ext.cardSurface
                                )
                                .border(
                                    1.dp,
                                    if (selected) ext.cyan else ext.cardBorder,
                                    RoundedCornerShape(50)
                                )
                                .clickable { selectedBoxId = box.id }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = box.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) ext.cyan else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    item {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(ext.lavenderCardBg)
                                .border(1.dp, ext.cyan.copy(alpha = 0.5f), RoundedCornerShape(50))
                                .clickable { showCreateDialog = true }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "+ નવું બોક્સ",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = ext.lavenderAccent
                            )
                        }
                    }
                }
            }

            if (selectedBox == null) {
                item {
                    DarkCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.School,
                                contentDescription = null,
                                tint = ext.cyan,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                "પહેલાં એક બોક્સ બનાવો",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "દરેક બોક્સમાં સબ્જેક્ટ્સ ઉમેરી, એક્ઝામ તારીખ પસંદ કરો —\nબાકીના દિવસો એવરેજે વહેંચાઈ જશે.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ext.textMuted
                            )
                            FilledTonalButton(onClick = { showCreateDialog = true }) {
                                Text("બોક્સ બનાવો")
                            }
                        }
                    }
                }
                return@LazyColumn
            }

            val box = selectedBox
            val examDay = isoToEpochDay(box.examDate)
            val today = state.todayEpochDay
            val totalDaysLeft = examDay?.let { daysBetween(today, it) } ?: 0
            val studyDays = studyDaysAfterBuffer(totalDaysLeft, box.revisionBufferPercent)
            val allocatedTotal = box.items.sumOf { it.allocatedDays }
            val ranges = if (examDay != null) {
                itemDateRanges(box.items, today)
            } else {
                box.items.map { null to null }
            }

            // ------------------------------------------------- exam control card
            item {
                DarkCard(elevated = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "એક્ઝામ તારીખ",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ext.textMuted
                                )
                                Text(
                                    text = box.examDate?.let { epochDayToDisplay(isoToEpochDay(it) ?: today) }
                                        ?: "પસંદ કરો",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (examDay != null) ext.cyan else ext.coral
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "$totalDaysLeft",
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ext.gold,
                                    fontSize = 34.sp
                                )
                                Text(
                                    "દિવસ બાકી",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textMuted
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val cal = java.util.Calendar.getInstance()
                                    DatePickerDialog(
                                        context,
                                        { _, y, m, d ->
                                            onSetExamDate(
                                                box.id,
                                                String.format(
                                                    java.util.Locale.US,
                                                    "%04d-%02d-%02d",
                                                    y,
                                                    m + 1,
                                                    d
                                                )
                                            )
                                        },
                                        cal.get(java.util.Calendar.YEAR),
                                        cal.get(java.util.Calendar.MONTH),
                                        cal.get(java.util.Calendar.DAY_OF_MONTH)
                                    ).apply {
                                        datePicker.minDate = System.currentTimeMillis() - 86_400_000L
                                    }.show()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
            Icons.Default.CalendarMonth,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (examDay == null) "તારીખ પસંદ કરો" else "તારીખ બદલો",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            OutlinedButton(
                                onClick = { onRedistribute(box.id) },
                                enabled = examDay != null && box.items.isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    "એવરેજે વહેંચો",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // revision buffer pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "રિવિઝન બફર:",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                            listOf(0, 10, 20, 30, 40).forEach { pct ->
                                val active = box.revisionBufferPercent == pct
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            if (active) ext.pink.copy(alpha = 0.20f) else ext.cardElevated
                                        )
                                        .border(
                                            1.dp,
                                            if (active) ext.pink else ext.cardBorder,
                                            RoundedCornerShape(50)
                                        )
                                        .clickable { onSetBuffer(box.id, pct) }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        "$pct%",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                        color = if (active) ext.pink else ext.textMuted
                                    )
                                }
                            }
                        }

                        // live summary line
                        val over = examDay != null && allocatedTotal > studyDays
                        Text(
                            text = buildString {
                                append("કુલ ફાળવણી: $allocatedTotal")
                                if (examDay != null) append(" / $studyDays દિવસ")
                                if (box.revisionBufferPercent > 0) {
                                    append(" (બફર ${box.revisionBufferPercent}%)")
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (over) ext.coral else ext.emerald
                        )
                        if (over) {
                            Text(
                                "⚠ ફાળવેલા દિવસો એવરેજ કરતાં વધુ છે — 'એવરેજે વહેંચો' દબાવો.",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.coral
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                onClick = { renameTarget = box },
                                modifier = Modifier.weight(1f)
                            ) { Text("નામ બદલો", style = MaterialTheme.typography.labelMedium) }
                            TextButton(
                                onClick = { onAddAllMissingSubjects(box.id) },
                                modifier = Modifier.weight(1f)
                            ) { Text("બધા સબ્જેક્ટ", style = MaterialTheme.typography.labelMedium) }
                            TextButton(
                                onClick = { onDeleteBox(box.id) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    "બોક્સ ડિલીટ",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ext.coral
                                )
                            }
                        }
                    }
                }
            }

            // ------------------------------------------------------ subject rows
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "સબ્જેક્ટ્સ (${box.items.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FilledTonalButton(onClick = { showAddSubjectDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("સબ્જેક્ટ ઉમેરો", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (box.items.isEmpty()) {
                item {
                    DarkCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("આ બોક્સમાં હજી સબ્જેક્ટ નથી", fontWeight = FontWeight.Bold)
                            Text(
                                "ઉમેરો → તારીખ પસંદ કરો → દિવસો આપોઆપ વહેંચાશે.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textMuted
                            )
                        }
                    }
                }
            }

            itemsIndexed(box.items, key = { _, item -> item.subjectId }) { index, item ->
                val subject = state.subjects.firstOrNull { it.id == item.subjectId }
                val name = if (subject != null) {
                    subject.gujaratiName.ifBlank { subject.name }
                } else {
                    "વિષય #${item.subjectId}"
                }
                val range = ranges.getOrElse(index) { null to null }
                val status = itemStatus(range, state.todayEpochDay)

                DarkCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // order controls + color dot
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = { onMoveItem(box.id, item.subjectId, up = true) },
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(
                                    Icons.Default.KeyboardArrowUp,
                                    contentDescription = "ઉપર",
                                    modifier = Modifier.size(16.dp),
                                    tint = ext.textMuted
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(
                                        runCatching { Color(android.graphics.Color.parseColor(subject?.colorHex ?: "#7C6CFF")) }
                                            .getOrDefault(ext.primaryPurple)
                                    )
                            )
                            IconButton(
                                onClick = { onMoveItem(box.id, item.subjectId, up = false) },
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = "નીચે",
                                    modifier = Modifier.size(16.dp),
                                    tint = ext.textMuted
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    Icons.Default.OpenInNew,
                                    contentDescription = "વિષય ખોલો",
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clickable { onOpenSubject(item.subjectId) },
                                    tint = ext.lavenderAccent
                                )
                            }
                            if (range.first != null && range.second != null) {
                                Text(
                                    text = "${epochDayToDisplay(isoToEpochDay(range.first) ?: 0L)} → ${
                                        epochDayToDisplay(isoToEpochDay(range.second) ?: 0L)
                                    }",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textMuted
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // status / progress badge (tap cycles progress)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            when (status) {
                                                StudyPlanItemStatus.COMPLETED -> ext.emerald.copy(alpha = 0.18f)
                                                StudyPlanItemStatus.IN_PROGRESS -> ext.cyan.copy(alpha = 0.16f)
                                                StudyPlanItemStatus.UPCOMING -> ext.gold.copy(alpha = 0.14f)
                                                StudyPlanItemStatus.NOT_ALLOCATED -> ext.cardElevated
                                            }
                                        )
                                        .clickable { onCycleProgress(box.id, item.subjectId) }
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = when {
                                            item.progressPercent > 0 -> "${item.progressPercent}%"
                                            status == StudyPlanItemStatus.COMPLETED -> "પૂર્ણ ✓"
                                            status == StudyPlanItemStatus.IN_PROGRESS -> "ચાલુ ●"
                                            status == StudyPlanItemStatus.UPCOMING -> "આગળ"
                                            else -> "બાકી"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = when (status) {
                                            StudyPlanItemStatus.COMPLETED -> ext.emerald
                                            StudyPlanItemStatus.IN_PROGRESS -> ext.cyan
                                            StudyPlanItemStatus.UPCOMING -> ext.gold
                                            StudyPlanItemStatus.NOT_ALLOCATED -> ext.textMuted
                                        }
                                    )
                                }
                                if (item.locked) {
                                    Icon(
                                        Icons.Default.Lock,
                                        contentDescription = "દિવસ લૉક",
                                        modifier = Modifier.size(12.dp),
                                        tint = ext.pink
                                    )
                                }
                            }
                        }

                        // days adjuster: − [days] +
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(ext.cardElevated)
                                .border(1.dp, ext.cardBorder, RoundedCornerShape(12.dp))
                                .padding(horizontal = 2.dp, vertical = 2.dp)
                        ) {
                            IconButton(
                                onClick = { onAdjustDays(box.id, item.subjectId, -1) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.Default.Remove,
                                    contentDescription = "ઓછા દિવસ",
                                    modifier = Modifier.size(16.dp),
                                    tint = ext.coral
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "${item.allocatedDays}",
                                    fontWeight = FontWeight.ExtraBold,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ext.cyan
                                )
                                Text(
                                    "દિવસ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textMuted,
                                    fontSize = 8.sp
                                )
                            }
                            IconButton(
                                onClick = { onAdjustDays(box.id, item.subjectId, +1) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = "વધારો દિવસ",
                                    modifier = Modifier.size(16.dp),
                                    tint = ext.emerald
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = { onToggleLock(box.id, item.subjectId) },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    if (item.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                                    contentDescription = if (item.locked) "અનલૉક" else "લૉક",
                                    modifier = Modifier.size(16.dp),
                                    tint = if (item.locked) ext.pink else ext.textMuted
                                )
                            }
                            IconButton(
                                onClick = { onRemoveSubject(box.id, item.subjectId) },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "દૂર કરો",
                                    modifier = Modifier.size(16.dp),
                                    tint = ext.coral
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    // -------------------------------------------------------------- dialogs
    if (showCreateDialog) {
        BoxNameDialog(
            title = "નવું બોક્સ",
            initial = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = {
                onCreateBox(it)
                showCreateDialog = false
            }
        )
    }

    renameTarget?.let { target ->
        BoxNameDialog(
            title = "બોક્સનું નામ બદલો",
            initial = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = {
                onRenameBox(target.id, it)
                renameTarget = null
            }
        )
    }

    if (showAddSubjectDialog && selectedBox != null) {
        val box = selectedBox
        val existing = box.items.map { it.subjectId }.toSet()
        val available = state.subjects.filter { it.id !in existing }
        AlertDialog(
            onDismissRequest = { showAddSubjectDialog = false },
            title = { Text("સબ્જેક્ટ ઉમેરો — ${box.name}") },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth().height(320.dp)) {
                    if (available.isEmpty()) {
                        item {
                            Text(
                                "બધા સબ્જેક્ટ્સ પહેલેથી ઉમેરેલા છે ✓",
                                color = ext.textMuted
                            )
                        }
                    }
                    items(available, key = { it.id }) { subject ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onAddSubject(box.id, subject.id)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(
                                        runCatching {
                                            Color(android.graphics.Color.parseColor(subject.colorHex))
                                        }.getOrDefault(ext.primaryPurple)
                                    )
                            )
                            Text(
                                subject.gujaratiName.ifBlank { subject.name },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                Icons.Default.Add,
                                contentDescription = "ઉમેરો",
                                tint = ext.cyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onAddAllMissingSubjects(box.id)
                    showAddSubjectDialog = false
                }) { Text("બધા ઉમેરો") }
            },
            dismissButton = {
                TextButton(onClick = { showAddSubjectDialog = false }) { Text("બંધ કરો") }
            }
        )
    }
}

@Composable
private fun BoxNameDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("બોક્સનું નામ (દા.ત. Prelims Sprint)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim()) },
                enabled = name.isNotBlank()
            ) { Text("સેવ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો", color = MaterialTheme.colorScheme.error) }
        }
    )
}
