package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.MicrothemeEntity
import com.example.data.db.SubtopicEntity
import com.example.data.db.TopicEntity
import com.example.ui.components.DarkCard
import com.example.ui.components.DateTimeUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.HomeSyllabusUiState

@Composable
fun SyllabusScreen(
    state: HomeSyllabusUiState,
    onOpenSubject: (Long) -> Unit,
    onOpenAllMicrothemes: () -> Unit,
    onSaveTopic: (TopicEntity, Boolean) -> Unit
) {
    val ext = LocalUpscColors.current
    var showAddTopicDialog by remember { mutableStateOf(false) }

    val totalMicrothemes = state.microthemes.size
    val totalHistorical = state.microthemes.sumOf { it.historicalQuestionCount }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DarkCard(elevated = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("UPSC સિલેબસ & માઇક્રોથીમ્સ", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "${state.subjects.size} વિષયો • $totalMicrothemes માઇક્રોથીમ્સ • $totalHistorical ઐતિહાસિક પ્રશ્નો (PDF)",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.cyan
                        )
                    }
                    IconButton(onClick = { showAddTopicDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "નવો ટોપિક ઉમેરો", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenAllMicrothemes,
                        modifier = Modifier.weight(1f).testTag("open_all_microthemes_btn")
                    ) {
                        Text("બધી 225 માઇક્રોથીમ્સ જુઓ")
                    }
                    OutlinedButton(
                        onClick = { showAddTopicDialog = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("+ વ્યક્તિગત ટોપિક")
                    }
                }
            }
        }

        items(state.subjects, key = { it.id }) { subject ->
            val subjectMicros = state.microthemes.filter { it.subjectId == subject.id }
            val subjectTopics = state.topics.filter { it.subjectId == subject.id }
            val completedTopics = subjectTopics.count { it.isCompleted }
            val masteredMicros = subjectMicros.count { it.isMastered }
            val actualLinkedPyqs = state.pyqQuestions.count { it.subjectId == subject.id }
            val historicalTotal = subjectMicros.sumOf { it.historicalQuestionCount }
            val progress = if (subjectMicros.isNotEmpty() || subjectTopics.isNotEmpty()) {
                val mRatio = if (subjectMicros.isNotEmpty()) masteredMicros.toFloat() / subjectMicros.size else 0f
                val tRatio = if (subjectTopics.isNotEmpty()) completedTopics.toFloat() / subjectTopics.size else mRatio
                (mRatio + tRatio) / 2f
            } else 0f
            val accent = DateTimeUtils.parseColorHex(subject.colorHex)

            DarkCard(
                onClick = { onOpenSubject(subject.id) },
                accentBorder = accent.copy(alpha = 0.4f),
                modifier = Modifier.testTag("subject_card_${subject.id}")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(subject.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text("${subject.gujaratiName} • ${subject.paperTag}", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                    }
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = accent)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("${subjectMicros.size} Microthemes", style = MaterialTheme.typography.labelMedium, color = accent)
                    Text("PDF પ્રશ્નો: $historicalTotal", style = MaterialTheme.typography.labelMedium, color = ext.gold)
                    Text("લિંક્ડ PYQs: $actualLinkedPyqs", style = MaterialTheme.typography.labelMedium, color = ext.emerald)
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                    color = accent,
                    trackColor = ext.cardBorder.copy(alpha = 0.45f)
                )
            }
        }
    }

    if (showAddTopicDialog && state.subjects.isNotEmpty()) {
        var selectedSubjectId by remember { mutableStateOf(state.subjects.first().id) }
        var topicName by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var autoRevision by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showAddTopicDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("વ્યક્તિગત ટોપિક ઉમેરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.subjects.forEach { subj ->
                            FilterPill(subj.name, selectedSubjectId == subj.id, { selectedSubjectId = subj.id })
                        }
                    }
                    OutlinedTextField(value = topicName, onValueChange = { topicName = it }, label = { Text("ટોપિકનું નામ") })
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("નોંધ") })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = autoRevision, onCheckedChange = { autoRevision = it })
                        Text("આપોઆપ +1,3,7,15,30 રિવિઝન ઉમેરો")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveTopic(
                        TopicEntity(subjectId = selectedSubjectId, name = topicName.trim(), notes = notes.trim()),
                        autoRevision
                    )
                    showAddTopicDialog = false
                }) { Text("સાચવો") }
            },
            dismissButton = {
                TextButton(onClick = { showAddTopicDialog = false }) { Text("રદ કરો") }
            }
        )
    }
}

@Composable
fun SubjectDetailScreen(
    subjectId: Long,
    state: HomeSyllabusUiState,
    onBack: () -> Unit,
    onOpenMicrotheme: (Long) -> Unit,
    onOpenMicrothemesForSubject: (Long) -> Unit,
    onPracticeSubject: (Long) -> Unit,
    onSaveTopic: (TopicEntity, Boolean) -> Unit,
    onDeleteTopic: (TopicEntity) -> Unit,
    onSaveSubtopic: (SubtopicEntity) -> Unit,
    onDeleteSubtopic: (SubtopicEntity) -> Unit
) {
    val ext = LocalUpscColors.current
    val subject = state.subjects.find { it.id == subjectId }
    val topics = state.topics.filter { it.subjectId == subjectId }
    val microthemes = state.microthemes.filter { it.subjectId == subjectId }
    val linkedPyqs = state.pyqQuestions.filter { it.subjectId == subjectId }

    var showAddTopicDialog by remember { mutableStateOf(false) }
    var editingTopic by remember { mutableStateOf<TopicEntity?>(null) }
    var addingSubtopicForTopicId by remember { mutableStateOf<Long?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = subject?.name ?: "વિષય વિગત",
                subtitle = "${microthemes.size} માઇક્રોથીમ્સ • ${linkedPyqs.size} આયાત કરેલ PYQs",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                DarkCard(elevated = true) {
                    Text(subject?.gujaratiName ?: "", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "PDF ઐતિહાસિક પ્રશ્નો: ${microthemes.sumOf { it.historicalQuestionCount }} | વાસ્તવિક આયાત કરેલ PYQs: ${linkedPyqs.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.cyan
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onOpenMicrothemesForSubject(subjectId) }, modifier = Modifier.weight(1f)) {
                            Text("માઇક્રોથીમ્સ (${microthemes.size})")
                        }
                        OutlinedButton(onClick = { onPracticeSubject(subjectId) }, modifier = Modifier.weight(1f)) {
                            Text("PYQ પ્રેક્ટિસ")
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("વ્યક્તિગત ટોપિક્સ & સબ-ટોપિક્સ (${topics.size})", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { showAddTopicDialog = true }) {
                        Text("+ ટોપિક ઉમેરો")
                    }
                }
            }

            if (topics.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.Add,
                        title = "હજુ કોઈ વ્યક્તિગત ટોપિક ઉમેરેલ નથી",
                        subtitle = "તમારો સિલેબસ ટ્રેક કરવા, નોંધ ઉમેરવા અને આપોઆપ રિવિઝન મેળવવા ટોપિક ઉમેરો.",
                        actionLabel = "+ નવો ટોપિક ઉમેરો",
                        onAction = { showAddTopicDialog = true }
                    )
                }
            } else {
                items(topics, key = { it.id }) { topic ->
                    val subtopics = state.subtopics.filter { it.topicId == topic.id }
                    DarkCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                IconButton(onClick = { onSaveTopic(topic.copy(isCompleted = !topic.isCompleted), false) }) {
                                    Icon(
                                        if (topic.isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = "ટોપિક પૂર્ણ",
                                        tint = if (topic.isCompleted) ext.emerald else MaterialTheme.colorScheme.primary
                                    )
                                }
                                Column {
                                    Text(topic.name, style = MaterialTheme.typography.titleSmall)
                                    if (topic.notes.isNotBlank()) {
                                        Text(topic.notes, style = MaterialTheme.typography.bodySmall, color = ext.textMuted, maxLines = 2)
                                    }
                                }
                            }
                            Row {
                                IconButton(onClick = { addingSubtopicForTopicId = topic.id }) {
                                    Icon(Icons.Default.Add, contentDescription = "સબ-ટોપિક ઉમેરો", tint = ext.cyan)
                                }
                                IconButton(onClick = { editingTopic = topic }) {
                                    Icon(Icons.Default.Edit, contentDescription = "સંપાદિત કરો", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { onDeleteTopic(topic) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "કાઢી નાખો", tint = ext.coral)
                                }
                            }
                        }
                        subtopics.forEach { sub ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 24.dp, top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Checkbox(
                                        checked = sub.isCompleted,
                                        onCheckedChange = { onSaveSubtopic(sub.copy(isCompleted = it)) }
                                    )
                                    Text(sub.name, style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { onDeleteSubtopic(sub) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "કાઢો", tint = ext.coral, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("આ વિષયની ટોચની માઇક્રોથીમ્સ", style = MaterialTheme.typography.titleMedium)
            }

            items(microthemes.take(8), key = { it.id }) { micro ->
                val stats = state.microthemeStats[micro.id]
                DarkCard(onClick = { onOpenMicrotheme(micro.id) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${micro.srNo}. ${micro.name}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "PDF પ્રશ્નો: ${micro.historicalQuestionCount} • લિંક્ડ PYQs: ${stats?.linkedCount ?: 0}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }

    if (showAddTopicDialog || editingTopic != null) {
        val initial = editingTopic ?: TopicEntity(subjectId = subjectId, name = "")
        var name by remember(initial) { mutableStateOf(initial.name) }
        var notes by remember(initial) { mutableStateOf(initial.notes) }
        var autoRev by remember { mutableStateOf(editingTopic == null) }
        AlertDialog(
            onDismissRequest = {
                showAddTopicDialog = false
                editingTopic = null
            },
            containerColor = ext.cardElevated,
            title = { Text(if (editingTopic == null) "નવો ટોપિક ઉમેરો" else "ટોપિક સંપાદિત કરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("ટોપિકનું નામ") })
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("વ્યક્તિગત નોંધ") })
                    if (editingTopic == null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = autoRev, onCheckedChange = { autoRev = it })
                            Text("આપોઆપ +1,3,7,15,30 રિવિઝન ઉમેરો")
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveTopic(initial.copy(name = name.trim(), notes = notes.trim()), autoRev)
                    showAddTopicDialog = false
                    editingTopic = null
                }) { Text("સાચવો") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddTopicDialog = false
                    editingTopic = null
                }) { Text("રદ કરો") }
            }
        )
    }

    addingSubtopicForTopicId?.let { tId ->
        var subName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addingSubtopicForTopicId = null },
            containerColor = ext.cardElevated,
            title = { Text("સબ-ટોપિક ઉમેરો") },
            text = { OutlinedTextField(value = subName, onValueChange = { subName = it }, label = { Text("સબ-ટોપિકનું નામ") }) },
            confirmButton = {
                Button(onClick = {
                    onSaveSubtopic(SubtopicEntity(topicId = tId, name = subName.trim()))
                    addingSubtopicForTopicId = null
                }) { Text("ઉમેરો") }
            },
            dismissButton = {
                TextButton(onClick = { addingSubtopicForTopicId = null }) { Text("રદ કરો") }
            }
        )
    }
}

@Composable
fun MicrothemeListScreen(
    initialSubjectId: Long,
    state: HomeSyllabusUiState,
    onBack: () -> Unit,
    onOpenMicrotheme: (Long) -> Unit,
    onPracticeMicrotheme: (Long) -> Unit,
    onToggleBookmark: (MicrothemeEntity) -> Unit,
    onAddCustomMicrotheme: (Long, String, Int) -> Unit
) {
    val ext = LocalUpscColors.current
    var selectedSubjectId by remember(initialSubjectId) { mutableStateOf(initialSubjectId) }
    var searchQuery by remember { mutableStateOf("") }
    var onlyLinkedOrBookmarked by remember { mutableStateOf("ALL") } // ALL, BOOKMARKED, HAS_PYQ
    var showAddMicroDialog by remember { mutableStateOf(false) }

    val subjectMap = remember(state.subjects) { state.subjects.associateBy { it.id } }

    val filtered = remember(state.microthemes, selectedSubjectId, searchQuery, onlyLinkedOrBookmarked, state.microthemeStats) {
        state.microthemes.filter { m ->
            val matchSubject = selectedSubjectId == -1L || m.subjectId == selectedSubjectId
            val matchQuery = searchQuery.isBlank() || m.name.contains(searchQuery, ignoreCase = true)
            val stats = state.microthemeStats[m.id]
            val matchExtra = when (onlyLinkedOrBookmarked) {
                "BOOKMARKED" -> m.isBookmarked
                "HAS_PYQ" -> (stats?.linkedCount ?: 0) > 0
                else -> true
            }
            matchSubject && matchQuery && matchExtra
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "વિષયવાર માઇક્રોથીમ્સ",
                subtitle = "${filtered.size} / ${state.microthemes.size} માઇક્રોથીમ્સ • Civilsdaily 2008–26",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showAddMicroDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "માઇક્રોથીમ ઉમેરો")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("માઇક્રોથીમ શોધો...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterPill("બધા (225)", selectedSubjectId == -1L, { selectedSubjectId = -1L })
                state.subjects.forEach { subj ->
                    val count = state.microthemes.count { it.subjectId == subj.id }
                    FilterPill("${subj.name} ($count)", selectedSubjectId == subj.id, { selectedSubjectId = subj.id })
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterPill("બધી", onlyLinkedOrBookmarked == "ALL", { onlyLinkedOrBookmarked = "ALL" })
                FilterPill("બુકમાર્ક", onlyLinkedOrBookmarked == "BOOKMARKED", { onlyLinkedOrBookmarked = "BOOKMARKED" })
                FilterPill("લિંક્ડ PYQs", onlyLinkedOrBookmarked == "HAS_PYQ", { onlyLinkedOrBookmarked = "HAS_PYQ" })
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { micro ->
                    val subj = subjectMap[micro.subjectId]
                    val stats = state.microthemeStats[micro.id]
                    val linkedCount = stats?.linkedCount ?: 0
                    val attempted = stats?.attemptedCount ?: 0
                    val correct = stats?.correctCount ?: 0
                    val accuracy = if (attempted > 0) (correct * 100) / attempted else 0
                    val accent = DateTimeUtils.parseColorHex(subj?.colorHex ?: "#8A6BFF")

                    DarkCard(
                        onClick = { onOpenMicrotheme(micro.id) },
                        modifier = Modifier.testTag("microtheme_card_${micro.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${subj?.name ?: ""} • #${micro.srNo}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent
                                )
                                Text(
                                    text = micro.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            IconButton(onClick = { onToggleBookmark(micro.copy(isBookmarked = !micro.isBookmarked)) }) {
                                Icon(
                                    if (micro.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = "બુકમાર્ક",
                                    tint = if (micro.isBookmarked) ext.gold else ext.textMuted
                                )
                            }
                        }
                        val subjCount = state.pyqQuestions.count { it.subjectId == micro.subjectId }
                        val canPractice = linkedCount > 0 || subjCount > 0 || state.pyqQuestions.isNotEmpty()
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("PDF પ્રશ્નો: ${micro.historicalQuestionCount}", style = MaterialTheme.typography.labelMedium, color = ext.gold)
                            Text(
                                "લિંક્ડ PYQs: ${if (linkedCount > 0) "$linkedCount" else "$subjCount (વિષય)"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.emerald
                            )
                            Text("ચોકસાઈ: $accuracy%", style = MaterialTheme.typography.labelMedium, color = ext.cyan)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onOpenMicrotheme(micro.id) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("લિંક્ડ PYQs")
                            }
                            Button(
                                onClick = { onPracticeMicrotheme(micro.id) },
                                enabled = canPractice,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("પ્રેક્ટિસ")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddMicroDialog && state.subjects.isNotEmpty()) {
        var subjId by remember { mutableStateOf(if (selectedSubjectId != -1L) selectedSubjectId else state.subjects.first().id) }
        var name by remember { mutableStateOf("") }
        var histCount by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showAddMicroDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("કસ્ટમ માઇક્રોથીમ ઉમેરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.subjects.forEach { s ->
                            FilterPill(s.name, subjId == s.id, { subjId = s.id })
                        }
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("માઇક્રોથીમનું નામ") })
                    OutlinedTextField(value = histCount, onValueChange = { histCount = it }, label = { Text("ઐતિહાસિક પ્રશ્નો") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAddCustomMicrotheme(subjId, name, histCount.toIntOrNull() ?: 0)
                    showAddMicroDialog = false
                }) { Text("ઉમેરો") }
            },
            dismissButton = {
                TextButton(onClick = { showAddMicroDialog = false }) { Text("રદ કરો") }
            }
        )
    }
}

@Composable
fun MicrothemeDetailScreen(
    microthemeId: Long,
    state: HomeSyllabusUiState,
    onBack: () -> Unit,
    onPracticeMicrotheme: (Long) -> Unit,
    onOpenPyqDetail: (Long) -> Unit,
    onUpdateMicrotheme: (MicrothemeEntity) -> Unit,
    onLinkPyq: (Long, Long) -> Unit,
    onUnlinkPyq: (Long, Long) -> Unit
) {
    val ext = LocalUpscColors.current
    val micro = state.microthemes.find { it.id == microthemeId }
    val subject = state.subjects.find { it.id == micro?.subjectId }
    val stats = state.microthemeStats[microthemeId]
    val linkedQuestionIds = state.questionMicrothemeLinks.filter { it.microthemeId == microthemeId }.map { it.questionId }.toSet()
    val linkedQuestions = state.pyqQuestions.filter { it.id in linkedQuestionIds }

    var notesText by remember(micro?.notes) { mutableStateOf(micro?.notes.orEmpty()) }
    var showLinkPicker by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = micro?.name ?: "માઇક્રોથીમ",
                subtitle = subject?.name,
                onBack = onBack,
                actions = {
                    if (micro != null) {
                        IconButton(onClick = { onUpdateMicrotheme(micro.copy(isBookmarked = !micro.isBookmarked)) }) {
                            Icon(
                                if (micro.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = "બુકમાર્ક",
                                tint = if (micro.isBookmarked) ext.gold else ext.textMuted
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (micro == null) return@Scaffold
        val attempted = stats?.attemptedCount ?: 0
        val correct = stats?.correctCount ?: 0
        val incorrect = (attempted - correct).coerceAtLeast(0)
        val accuracy = if (attempted > 0) (correct * 100) / attempted else 0

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                DarkCard(elevated = true) {
                    Text(micro.name, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    val subjCount = state.pyqQuestions.count { it.subjectId == micro.subjectId }
                    val canPractice = linkedQuestions.isNotEmpty() || subjCount > 0 || state.pyqQuestions.isNotEmpty()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("PDF ઐતિહાસિક પ્રશ્નો: ${micro.historicalQuestionCount}", color = ext.gold, style = MaterialTheme.typography.labelLarge)
                        Text(
                            "આયાત લિંક્ડ PYQs: ${if (linkedQuestions.isNotEmpty()) "${linkedQuestions.size}" else "$subjCount (વિષય)"}",
                            color = ext.emerald,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "પ્રયાસ: $attempted • સાચા: $correct • ખોટા: $incorrect • ચોકસાઈ: $accuracy%",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.cyan
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onPracticeMicrotheme(micro.id) },
                            enabled = canPractice,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (linkedQuestions.isNotEmpty()) "પ્રેક્ટિસ કરો (${linkedQuestions.size})" else "પ્રેક્ટિસ કરો ($subjCount)")
                        }
                        OutlinedButton(
                            onClick = { onUpdateMicrotheme(micro.copy(isMastered = !micro.isMastered)) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (micro.isMastered) "માસ્ટર્ડ ✓" else "માસ્ટર્ડ માર્ક કરો")
                        }
                    }
                }
            }

            item {
                DarkCard {
                    Text("માઇક્રોથીમ નોંધ", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        placeholder = { Text("મુખ્ય મુદ્દાઓ, કલમો, ટૂંકા નોંધ અહીં લખો...") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { onUpdateMicrotheme(micro.copy(notes = notesText)) }) {
                        Text("નોંધ સાચવો")
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("લિંક્ડ PYQs (${linkedQuestions.size})", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { showLinkPicker = true }) {
                        Text("+ PYQ લિંક કરો")
                    }
                }
            }

            if (linkedQuestions.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.Link,
                        title = "આ માઇક્રોથીમ સાથે કોઈ PYQ લિંક નથી",
                        subtitle = "PYQ બેંકમાંથી આ માઇક્રોથીમ સાથે પ્રશ્ન જોડો અથવા PYQ PDF ઇમ્પોર્ટ કરો.",
                        actionLabel = "+ PYQ લિંક કરો",
                        onAction = { showLinkPicker = true }
                    )
                }
            } else {
                items(linkedQuestions, key = { it.id }) { q ->
                    DarkCard(onClick = { onOpenPyqDetail(q.id) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("UPSC ${q.examYear} • પૃષ્ઠ ${q.sourcePageNumber}", style = MaterialTheme.typography.labelSmall, color = ext.gold)
                            IconButton(onClick = { onUnlinkPyq(q.id, micro.id) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "અનલિંક કરો", tint = ext.coral, modifier = Modifier.size(16.dp))
                            }
                        }
                        Text(q.questionText, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    if (showLinkPicker) {
        val unlinked = state.pyqQuestions.filter { it.id !in linkedQuestionIds }
        AlertDialog(
            onDismissRequest = { showLinkPicker = false },
            containerColor = ext.cardElevated,
            title = { Text("PYQ જોડો") },
            text = {
                LazyColumn(modifier = Modifier.height(320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(unlinked, key = { it.id }) { q ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = ext.cardSurface,
                            border = BorderStroke(1.dp, ext.cardBorder),
                            onClick = {
                                onLinkPyq(q.id, microthemeId)
                                showLinkPicker = false
                            }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("UPSC ${q.examYear}", style = MaterialTheme.typography.labelSmall, color = ext.gold)
                                Text(q.questionText, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLinkPicker = false }) { Text("બંધ કરો") }
            }
        )
    }
}
