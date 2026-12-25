package com.example.ui.screens

import com.example.ui.launchSafe
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.db.StudyTaskEntity
import com.example.ui.components.DarkCard
import com.example.ui.components.DateTimeUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.ModulesUiState
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

private val academicMonths2026To2027 = listOf(
    2026 to 4, 2026 to 5, 2026 to 6, 2026 to 7, 2026 to 8, 2026 to 9,
    2026 to 10, 2026 to 11, 2026 to 12, 2027 to 1, 2027 to 2, 2027 to 3
)

private val guMonthNames = listOf(
    "જાન્યુઆરી", "ફેબ્રુઆરી", "માર્ચ", "એપ્રિલ", "મે", "જૂન",
    "જુલાઈ", "ઓગસ્ટ", "સપ્ટેમ્બર", "ઓક્ટોબર", "નવેમ્બર", "ડિસેમ્બર"
)

@Composable
fun PlannerScreen(
    state: ModulesUiState,
    onBack: () -> Unit,
    onCheckOverlap: suspend (String, Int, Int, Long) -> Boolean,
    onSaveTask: (StudyTaskEntity, Boolean) -> Unit,
    onToggleTask: (StudyTaskEntity) -> Unit,
    onDeleteTask: (StudyTaskEntity) -> Unit,
    onOpenStudyPlan: () -> Unit = {}
) {
    val ext = LocalUpscColors.current
    val scope = rememberCoroutineScope()
    val today = remember { DateTimeUtils.todayIso() }

    var viewMode by remember { mutableStateOf("MONTHLY") } // DAILY, WEEKLY, MONTHLY, YEARLY
    var selectedDateIso by remember { mutableStateOf(today) }
    var monthIndex by remember {
        val parts = today.split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 12
        val idx = academicMonths2026To2027.indexOf(y to m).takeIf { it >= 0 } ?: 8
        mutableIntStateOf(idx)
    }

    var showAddTaskDialog by remember { mutableStateOf(false) }
    var overlapWarningTask by remember { mutableStateOf<Pair<StudyTaskEntity, Boolean>?>(null) }

    val (curYear, curMonth) = academicMonths2026To2027[monthIndex]

    val displayedTasks = remember(state.tasks, viewMode, selectedDateIso, curYear, curMonth) {
        when (viewMode) {
            "DAILY" -> state.tasks.filter { it.dateIso == selectedDateIso }
            "WEEKLY" -> {
                val endIso = DateTimeUtils.addDaysToIso(selectedDateIso, 6)
                state.tasks.filter { it.dateIso in selectedDateIso..endIso }
            }
            "MONTHLY" -> {
                val prefix = String.format(Locale.US, "%04d-%02d", curYear, curMonth)
                state.tasks.filter { it.dateIso.startsWith(prefix) }
            }
            else -> state.tasks.filter { it.dateIso in "2026-04-01".."2027-03-31" }
        }
    }

    val selectedDayTasks = remember(state.tasks, selectedDateIso) {
        state.tasks.filter { it.dateIso == selectedDateIso }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "સ્ટડી પ્લાનર & કેલેન્ડર",
                subtitle = "એપ્રિલ 2026 – માર્ચ 2027 (12-કલાક AM/PM)",
                onBack = onBack
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddTaskDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("planner_add_task_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "કાર્ય ઉમેરો")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 3D-style entry into box based study planning
            item {
                DarkCard(
                    accentBorder = ext.cyan.copy(alpha = 0.55f),
                    onClick = onOpenStudyPlan
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "સ્ટડી પ્લાનિંગ • બોક્સ",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ext.cyan
                            )
                            Text(
                                "બોક્સ + સબ્જેક્ટ + એક્ઝામ તારીખ → બાકી દિવસો એવરેજે વહેંચાય",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                        Icon(
                            Icons.Default.OpenInNew,
                            contentDescription = "સ્ટડી પ્લાનિંગ ખોલો",
                            tint = ext.cyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterPill("દૈનિક", viewMode == "DAILY", { viewMode = "DAILY" })
                    FilterPill("સાપ્તાહિક (7 દિવસ)", viewMode == "WEEKLY", { viewMode = "WEEKLY" })
                    FilterPill("માસિક કેલેન્ડર", viewMode == "MONTHLY", { viewMode = "MONTHLY" })
                    FilterPill("વાર્ષિક (2026-27)", viewMode == "YEARLY", { viewMode = "YEARLY" })
                }
            }

            if (viewMode == "MONTHLY") {
                item {
                    DarkCard(elevated = true) {
                        // Month selector header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { if (monthIndex > 0) monthIndex-- },
                                enabled = monthIndex > 0
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "પાછલો મહિનો")
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${guMonthNames[curMonth - 1]} $curYear",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = "તારીખ પર ક્લિક કરો",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textMuted
                                )
                            }
                            IconButton(
                                onClick = { if (monthIndex < academicMonths2026To2027.lastIndex) monthIndex++ },
                                enabled = monthIndex < academicMonths2026To2027.lastIndex
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "આગલો મહિનો")
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        // Weekday headers
                        Row(modifier = Modifier.fillMaxWidth()) {
                            listOf("રવિ", "સોમ", "મંગળ", "બુધ", "ગુરુ", "શુક્ર", "શનિ").forEach { d ->
                                Text(
                                    text = d,
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textMuted
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))

                        // Calendar grid cells
                        val cal = Calendar.getInstance().apply { set(curYear, curMonth - 1, 1) }
                        val firstDayOffset = cal.get(Calendar.DAY_OF_WEEK) - 1 // 0..6
                        val maxDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                        val cells = List(firstDayOffset) { null } + (1..maxDays).toList()
                        val rows = cells.chunked(7)

                        rows.forEach { week ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                for (i in 0 until 7) {
                                    val dayNum = week.getOrNull(i)
                                    if (dayNum == null) {
                                        Spacer(Modifier.weight(1f).aspectRatio(1f))
                                    } else {
                                        val iso = String.format(Locale.US, "%04d-%02d-%02d", curYear, curMonth, dayNum)
                                        val dayTasks = state.tasks.filter { it.dateIso == iso }
                                        val hasPending = dayTasks.any { !it.isCompleted }
                                        val hasDone = dayTasks.any { it.isCompleted }
                                        val hasRevision = dayTasks.any { it.isRevision }
                                        val isSelected = iso == selectedDateIso
                                        val isToday = iso == today

                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { selectedDateIso = iso },
                                            shape = RoundedCornerShape(12.dp),
                                            color = when {
                                                isSelected -> MaterialTheme.colorScheme.primary
                                                isToday -> MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                                else -> ext.cardSurface
                                            },
                                            border = BorderStroke(
                                                1.dp,
                                                if (isSelected) MaterialTheme.colorScheme.primary else ext.cardBorder
                                            )
                                        ) {
                                            Column(
                                                modifier = Modifier.fillMaxSize().padding(3.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "$dayNum",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    if (hasPending) Box(Modifier.size(5.dp).clip(CircleShape).background(ext.gold))
                                                    if (hasRevision) Box(Modifier.size(5.dp).clip(CircleShape).background(ext.cyan))
                                                    if (hasDone) Box(Modifier.size(5.dp).clip(CircleShape).background(ext.emerald))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (viewMode == "YEARLY") {
                item {
                    Text("એપ્રિલ 2026 – માર્ચ 2027 (12 મહિના)", style = MaterialTheme.typography.titleMedium)
                }
                items(academicMonths2026To2027.chunked(2)) { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { (yr, mo) ->
                            val prefix = String.format(Locale.US, "%04d-%02d", yr, mo)
                            val mTasks = state.tasks.filter { it.dateIso.startsWith(prefix) }
                            val idx = academicMonths2026To2027.indexOf(yr to mo)
                            DarkCard(
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    monthIndex = idx
                                    viewMode = "MONTHLY"
                                }
                            ) {
                                Text("${guMonthNames[mo - 1]} $yr", style = MaterialTheme.typography.titleSmall)
                                Text("${mTasks.size} કાર્યો • ${mTasks.count { it.isCompleted }} પૂર્ણ", style = MaterialTheme.typography.labelSmall, color = ext.cyan)
                            }
                        }
                    }
                }
            }

            item {
                val headerText = if (viewMode == "MONTHLY" || viewMode == "DAILY") {
                    "${DateTimeUtils.gujaratiDateBanner(selectedDateIso)} ના કાર્યો (${selectedDayTasks.size})"
                } else {
                    "કાર્યો અને રિવિઝન (${displayedTasks.size})"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(headerText, style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { showAddTaskDialog = true }) { Text("+ ઉમેરો") }
                }
            }

            val listToShow = if (viewMode == "MONTHLY" || viewMode == "DAILY") selectedDayTasks else displayedTasks
            if (listToShow.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.CalendarMonth,
                        title = "આ તારીખે કોઈ કાર્ય શેડ્યૂલ નથી",
                        subtitle = "સમય (AM/PM) સાથે નવું કાર્ય ઉમેરો — આપોઆપ રિવિઝન શેડ્યૂલ પણ બની જશે.",
                        actionLabel = "+ નવું કાર્ય ઉમેરો",
                        onAction = { showAddTaskDialog = true }
                    )
                }
            } else {
                items(listToShow, key = { it.id }) { task ->
                    DarkCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f).clickable { onToggleTask(task) }
                            ) {
                                Icon(
                                    if (task.isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = "સ્થિતિ બદલો",
                                    tint = if (task.isCompleted) ext.emerald else MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(task.title, style = MaterialTheme.typography.titleSmall)
                                    val endMin = (task.startTimeMinutes + task.durationMinutes).coerceAtMost(1439)
                                    Text(
                                        text = "${task.dateIso} • ${DateTimeUtils.formatMinutes12Hour(task.startTimeMinutes)} – ${DateTimeUtils.formatMinutes12Hour(endMin)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (task.isRevision) ext.cyan else ext.gold
                                    )
                                }
                            }
                            IconButton(onClick = { onDeleteTask(task) }) {
                                Icon(Icons.Default.Delete, contentDescription = "કાઢો", tint = ext.coral)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddTaskDialog) {
        var title by remember { mutableStateOf("") }
        var dateIso by remember { mutableStateOf(selectedDateIso) }
        var hour12 by remember { mutableIntStateOf(9) }
        var minute by remember { mutableIntStateOf(0) }
        var isPm by remember { mutableStateOf(false) }
        var duration by remember { mutableStateOf("60") }
        var isImportant by remember { mutableStateOf(false) }
        var createRevisions by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showAddTaskDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("નવું શેડ્યૂલ કરેલ કાર્ય") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("કાર્ય / ટોપિકનું નામ") })
                    OutlinedTextField(value = dateIso, onValueChange = { dateIso = it }, label = { Text("તારીખ (YYYY-MM-DD)") })
                    Text("સમય (12-કલાક AM/PM):", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = hour12.toString(),
                            onValueChange = { hour12 = it.toIntOrNull()?.coerceIn(1, 12) ?: hour12 },
                            label = { Text("કલાક (1-12)") },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = minute.toString(),
                            onValueChange = { minute = it.toIntOrNull()?.coerceIn(0, 59) ?: minute },
                            label = { Text("મિનિટ") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterPill("AM", !isPm, { isPm = false })
                        FilterPill("PM", isPm, { isPm = true })
                    }
                    OutlinedTextField(value = duration, onValueChange = { duration = it }, label = { Text("સમયગાળો (મિનિટ)") })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isImportant, onCheckedChange = { isImportant = it })
                        Text("મહત્વપૂર્ણ")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = createRevisions, onCheckedChange = { createRevisions = it })
                        Text("આપોઆપ +1, +3, +7, +15, +30 રિવિઝન")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (title.isBlank()) return@Button
                    val hour24 = when {
                        !isPm && hour12 == 12 -> 0
                        isPm && hour12 != 12 -> hour12 + 12
                        else -> hour12
                    }
                    val startMin = hour24 * 60 + minute
                    val dur = (duration.toIntOrNull() ?: 60).coerceIn(10, 480)
                    val newTask = StudyTaskEntity(
                        title = title.trim(),
                        dateIso = dateIso.trim(),
                        startTimeMinutes = startMin,
                        durationMinutes = dur,
                        priority = if (isImportant) "IMPORTANT" else "NORMAL"
                    )
                    scope.launchSafe {
                        val overlaps = onCheckOverlap(newTask.dateIso, newTask.startTimeMinutes, newTask.durationMinutes, 0L)
                        if (overlaps) {
                            overlapWarningTask = newTask to createRevisions
                        } else {
                            onSaveTask(newTask, createRevisions)
                        }
                        showAddTaskDialog = false
                    }
                }) { Text("સાચવો") }
            },
            dismissButton = {
                TextButton(onClick = { showAddTaskDialog = false }) { Text("રદ કરો") }
            }
        )
    }

    overlapWarningTask?.let { (task, autoRev) ->
        AlertDialog(
            onDismissRequest = { overlapWarningTask = null },
            containerColor = ext.cardElevated,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = ext.gold)
                    Spacer(Modifier.width(8.dp))
                    Text("સમય ઓવરલેપ ચેતવણી")
                }
            },
            text = {
                Text("${task.dateIso} ના ${DateTimeUtils.formatMinutes12Hour(task.startTimeMinutes)} સમયે પહેલેથી જ અન્ય કાર્ય છે. શું તમે ઓવરલેપ સાથે સાચવવા માંગો છો?")
            },
            confirmButton = {
                Button(onClick = {
                    onSaveTask(task.copy(allowOverlap = true), autoRev)
                    overlapWarningTask = null
                }) { Text("ઓવરલેપ સાથે સાચવો") }
            },
            dismissButton = {
                TextButton(onClick = { overlapWarningTask = null }) { Text("રદ કરો") }
            }
        )
    }
}

@Composable
fun RevisionScheduleScreen(
    state: ModulesUiState,
    onBack: () -> Unit,
    onToggleTask: (StudyTaskEntity) -> Unit,
    onReschedule: (StudyTaskEntity, String, Int) -> Unit,
    onDeleteTask: (StudyTaskEntity) -> Unit
) {
    val ext = LocalUpscColors.current
    val today = remember { DateTimeUtils.todayIso() }
    var filter by remember { mutableStateOf("DUE") } // DUE, UPCOMING, COMPLETED
    var reschedulingTask by remember { mutableStateOf<StudyTaskEntity?>(null) }

    val revisions = remember(state.tasks, filter, today) {
        val allRev = state.tasks.filter { it.isRevision }
        when (filter) {
            "DUE" -> allRev.filter { !it.isCompleted && it.dateIso <= today }
            "UPCOMING" -> allRev.filter { !it.isCompleted && it.dateIso > today }
            else -> allRev.filter { it.isCompleted }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "રિવિઝન શેડ્યૂલ (+1,3,7,15,30)",
                subtitle = "ચૂકી ગયેલ રિવિઝન આપોઆપ આજના દિવસે ખસેડાય છે",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterPill("આજના બાકી", filter == "DUE", { filter = "DUE" })
                FilterPill("આગામી", filter == "UPCOMING", { filter = "UPCOMING" })
                FilterPill("પૂર્ણ", filter == "COMPLETED", { filter = "COMPLETED" })
            }

            if (revisions.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Default.Schedule,
                    title = "આ શ્રેણીમાં કોઈ રિવિઝન નથી",
                    subtitle = "સિલેબસ કે પ્લાનરમાં નવો ટોપિક ઉમેરતા આપોઆપ +1, +3, +7, +15, +30 દિવસના રિવિઝન બનશે."
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(revisions, key = { it.id }) { rev ->
                        DarkCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f).clickable { onToggleTask(rev) }
                                ) {
                                    Icon(
                                        if (rev.isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = "પૂર્ણ કરો",
                                        tint = if (rev.isCompleted) ext.emerald else ext.cyan
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(rev.title, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${rev.dateIso} • ${DateTimeUtils.formatMinutes12Hour(rev.startTimeMinutes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.gold
                                        )
                                    }
                                }
                                Row {
                                    IconButton(onClick = { reschedulingTask = rev }) {
                                        Icon(Icons.Default.EditCalendar, contentDescription = "તારીખ બદલો", tint = ext.cyan)
                                    }
                                    IconButton(onClick = { onDeleteTask(rev) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "કાઢો", tint = ext.coral)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    reschedulingTask?.let { task ->
        var newDate by remember(task) { mutableStateOf(DateTimeUtils.addDaysToIso(today, 1)) }
        var newHour by remember(task) { mutableStateOf("9") }
        AlertDialog(
            onDismissRequest = { reschedulingTask = null },
            containerColor = ext.cardElevated,
            title = { Text("રિવિઝન ફરીથી શેડ્યૂલ કરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newDate, onValueChange = { newDate = it }, label = { Text("નવી તારીખ (YYYY-MM-DD)") })
                    OutlinedTextField(value = newHour, onValueChange = { newHour = it }, label = { Text("સવાર/સાંજ કલાક (0-23)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val h = (newHour.toIntOrNull() ?: 9).coerceIn(0, 23)
                    onReschedule(task, newDate.trim(), h * 60)
                    reschedulingTask = null
                }) { Text("બદલો") }
            },
            dismissButton = {
                TextButton(onClick = { reschedulingTask = null }) { Text("રદ કરો") }
            }
        )
    }
}
