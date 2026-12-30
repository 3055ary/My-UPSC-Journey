package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.MicrothemeEntity
import com.example.data.db.TopicEntity
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DarkCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.TopicMoveDialog
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.HomeSyllabusUiState

/**
 * One level of the app's tree:  **વિષય → ટોપિક → માઇક્રોથીમ → પ્રશ્નો**.
 *
 * Tapping a subject here lists its topics; tapping a topic opens the microthemes filed under
 * it; tapping a microtheme opens its questions. Nothing is created automatically — the list is
 * exactly what the user added (topics of the same stage as [subjectId], Prelims or Mains).
 */
@Composable
fun SubjectTopicsScreen(
    subjectId: Long,
    state: HomeSyllabusUiState,
    scope: SyllabusScopeUi = SyllabusScopeUi(),
    onBack: () -> Unit,
    onOpenTopic: (Long) -> Unit,
    onOpenMicrothemesForSubject: (Long) -> Unit,
    onOpenUntopicedMicrothemes: () -> Unit = {},
    onCreateTopicWithMicrothemes: (Long, String, String, List<Long>) -> Unit = { _, _, _, _ -> },
    onDeleteMicrotheme: (MicrothemeEntity) -> Unit = {},
    onPracticeSubject: (Long) -> Unit,
    onSaveTopic: (TopicEntity) -> Unit = {},
    onDeleteTopic: (TopicEntity) -> Unit = {},
    onMoveTopic: (TopicEntity, Long, Boolean, Boolean) -> Unit = { _, _, _, _ -> },
    onAddCustomMicrotheme: (Long, String, Int, String, Long?) -> Unit = { _, _, _, _, _ -> }
) {
    val ext = LocalUpscColors.current
    val subject = remember(state.allSubjects(), subjectId) { state.allSubjects().find { it.id == subjectId } }
    val topics = remember(state.topics, state.mainsTopics, subjectId) {
        (state.topics + state.mainsTopics).distinctBy { it.id }
            .filter { it.subjectId == subjectId }
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
    }
    val microthemes = remember(state.microthemes, state.mainsMicrothemes, subjectId) {
        state.allMicrothemes().filter { it.subjectId == subjectId }
    }
    val topicsById = remember(state.topics, state.mainsTopics) {
        (state.topics + state.mainsTopics).distinctBy { it.id }.associateBy { it.id }
    }
    // Linked PYQ questions per microtheme → per topic, for the counts on the cards.
    val linksPerMicrotheme = remember(state.questionMicrothemeLinks) {
        state.questionMicrothemeLinks.groupingBy { it.microthemeId }.eachCount()
    }
    val questionCountByTopic = remember(microthemes, linksPerMicrotheme) {
        microthemes.groupBy { it.topicId }.mapValues { (_, list) ->
            list.sumOf { linksPerMicrotheme[it.id] ?: 0 }
        }
    }
    val untopiced = remember(microthemes) { microthemes.filter { it.topicId == null } }
    // Every question filed anywhere under this subject (all topics together):
    // direct subject questions plus those linked to any of its microthemes.
    val totalPracticeQuestions = remember(state.pyqQuestions, state.questionMicrothemeLinks, subjectId, microthemes) {
        PyqAnalysisLogic.subjectPracticeQuestionIds(
            questions = state.pyqQuestions,
            links = state.questionMicrothemeLinks,
            subjectId = subjectId,
            subjectMicrothemeIds = microthemes.map { it.id }.toSet()
        ).size
    }

    var editingTopic by remember { mutableStateOf<TopicEntity?>(null) }
    var showTopicEditor by remember { mutableStateOf(false) }
    var deletingTopic by remember { mutableStateOf<TopicEntity?>(null) }
    var movingTopic by remember { mutableStateOf<TopicEntity?>(null) }
    var showUntopicedTopicEditor by remember { mutableStateOf(false) }
    var showUntopicedDelete by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = subject?.name ?: "વિષય",
                subtitle = "${topics.size} ટોપિક • ${microthemes.size} માઇક્રોથીમ",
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
                    Text(
                        subject?.paperTag?.ifBlank { subject.gujaratiName } ?: "",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "વિષય › ટોપિક › માઇક્રોથીમ › પ્રશ્નો",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onOpenMicrothemesForSubject(subjectId) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("બધી માઇક્રોથીમ (${microthemes.size})")
                        }
                        OutlinedButton(onClick = { onPracticeSubject(subjectId) }, modifier = Modifier.weight(1f)) {
                            Text("બધા ટોપિકની પ્રેક્ટિસ")
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "બધા ટોપિકના મળીને કુલ $totalPracticeQuestions પ્રશ્નો એકસાથે પ્રેક્ટિસ થશે",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ટોપિક (${topics.size})", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { editingTopic = null; showTopicEditor = true }) {
                        Text("+ ટોપિક ઉમેરો")
                    }
                }
            }

            if (topics.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.AccountTree,
                        title = "હજી કોઈ ટોપિક નથી",
                        subtitle = "આ વિષયમાં ટોપિક ઉમેરો, પછી દરેક ટોપિકમાં માઇક્રોથીમ અને તેમાં પ્રશ્નો ગોઠવો."
                    )
                }
            }

            items(topics, key = { it.id }) { topic ->
                DarkCard(onClick = { onOpenTopic(topic.id) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(topic.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${microthemes.count { it.topicId == topic.id }} માઇક્રોથીમ • " +
                                    "${questionCountByTopic[topic.id] ?: 0} પ્રશ્નો",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                        IconButton(
                            onClick = { editingTopic = topic; showTopicEditor = true },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "ટોપિકનું નામ બદલો",
                                tint = ext.lavenderAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = { movingTopic = topic },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.DriveFileMove,
                                contentDescription = "ટોપિક ખસેડો",
                                tint = ext.cyan,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(onClick = { deletingTopic = topic }, modifier = Modifier.size(30.dp)) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "ટોપિક ડિલીટ કરો",
                                tint = ext.coral,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = ext.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (untopiced.isNotEmpty()) {
                item {
                    // Same actions as a regular topic card: edit (= create a topic and
                    // file these microthemes under it) and delete (= remove these
                    // topic-less microthemes, questions stay). Tapping the card opens
                    // only the topic-less microthemes, unlike a real topic's list.
                    DarkCard(onClick = onOpenUntopicedMicrothemes) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("ટોપિક વગરની માઇક્રોથીમ", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${untopiced.size} માઇક્રોથીમ • ટોપિકમાં ગોઠવવા માટે ખોલો",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textMuted
                                )
                            }
                            IconButton(
                                onClick = { showUntopicedTopicEditor = true },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "આ માઇક્રોથીમ માટે નવો ટોપિક બનાવો",
                                    tint = ext.lavenderAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(onClick = { showUntopicedDelete = true }, modifier = Modifier.size(30.dp)) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "ટોપિક વગરની માઇક્રોથીમ ડિલીટ કરો",
                                    tint = ext.coral,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = ext.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Topics the user created for the other stage show up there; this screen stays
            // strictly on the opened subject's stage, exactly like its microthemes.
            if (topicsById.isNotEmpty() && topics.isEmpty() && untopiced.isNotEmpty()) {
                item {
                    Text(
                        "આ વિષયની માઇક્રોથીમ ટોપિકમાં ગોઠવો, પછી એ ટોપિક અહીં દેખાશે.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted
                    )
                }
            }
        }
    }

    if (showTopicEditor) {
        TopicEditorDialog(
            initial = editingTopic,
            subjectId = subjectId,
            onDismiss = { showTopicEditor = false },
            onSave = { topic ->
                onSaveTopic(topic)
                showTopicEditor = false
            }
        )
    }

    deletingTopic?.let { topic ->
        ConfirmDeleteDialog(
            title = "ટોપિક ડિલીટ કરો?",
            message = "\"${topic.name}\" ટોપિક ડિલીટ થશે. તેની માઇક્રોથીમ અને પ્રશ્નો રહેશે — એ ફક્ત વિષયના સ્તરે આવી જશે.",
            onDismiss = { deletingTopic = null },
            onConfirm = {
                onDeleteTopic(topic)
                deletingTopic = null
            }
        )
    }

    movingTopic?.let { topic ->
        TopicMoveDialog(
            topic = topic,
            subjects = state.subjectsLike(subjectId),
            microthemeCount = microthemes.count { it.topicId == topic.id },
            onDismiss = { movingTopic = null },
            onConfirmMove = { targetSubjectId, moveMicros, alsoPyqs ->
                onMoveTopic(topic, targetSubjectId, moveMicros, alsoPyqs)
                movingTopic = null
            }
        )
    }

    if (showUntopicedTopicEditor) {
        TopicEditorDialog(
            initial = null,
            subjectId = subjectId,
            onDismiss = { showUntopicedTopicEditor = false },
            onSave = { topic ->
                onCreateTopicWithMicrothemes(
                    subjectId,
                    topic.name,
                    topic.englishAlias,
                    untopiced.map { it.id }
                )
                showUntopicedTopicEditor = false
            }
        )
    }

    if (showUntopicedDelete) {
        ConfirmDeleteDialog(
            title = "ટોપિક વગરની માઇક્રોથીમ ડિલીટ કરો?",
            message = "આ વિષયની ${untopiced.size} ટોપિક-વગરની માઇક્રોથીમ કાયમી ડિલીટ થશે. તેમના લિંક થયેલા પ્રશ્નો રહેશે — ફક્ત માઇક્રોથીમ જશે.",
            onDismiss = { showUntopicedDelete = false },
            onConfirm = {
                untopiced.forEach { onDeleteMicrotheme(it) }
                showUntopicedDelete = false
            }
        )
    }
}

/** Add or rename a topic. Only the user creates topics — there is no default one. */
@Composable
fun TopicEditorDialog(
    initial: TopicEntity?,
    subjectId: Long,
    onDismiss: () -> Unit,
    onSave: (TopicEntity) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var alias by remember(initial) { mutableStateOf(initial?.englishAlias ?: "") }
    val ext = LocalUpscColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text(if (initial == null) "નવો ટોપિક" else "ટોપિક સંપાદિત કરો") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("ટોપિકનું નામ") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = alias,
                    onValueChange = { alias = it },
                    label = { Text("English નામ (શોધ માટે, વૈકલ્પિક)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotBlank()) {
                        onSave(
                            (initial ?: TopicEntity(
                                id = 0L,
                                subjectId = subjectId,
                                name = trimmed,
                                sortOrder = 0
                            )).copy(name = trimmed, englishAlias = alias.trim())
                        )
                    }
                }
            ) { Text("સેવ કરો") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("રદ કરો") } }
    )
}

/**
 * Moves one microtheme to a topic of the same subject (or back to the subject level).
 * The microtheme and its questions are untouched — only its parent changes.
 */
@Composable
fun MicrothemeTopicDialog(
    microtheme: MicrothemeEntity,
    topics: List<TopicEntity>,
    microthemes: List<MicrothemeEntity>,
    onDismiss: () -> Unit,
    onConfirm: (Long?) -> Unit
) {
    val ext = LocalUpscColors.current
    val countByTopic = remember(microthemes) {
        microthemes.groupBy { it.topicId }.mapValues { it.value.size }
    }
    var selected by remember(microtheme, topics) { mutableStateOf(microtheme.topicId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("ટોપિક પસંદ કરો") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                TopicChoiceRow(
                    label = "ટોપિક વગર (સીધું વિષય નીચે)",
                    count = countByTopic[null] ?: 0,
                    selected = selected == null,
                    onClick = { selected = null }
                )
                if (topics.isEmpty()) {
                    Text(
                        "આ વિષયમાં હજી કોઈ ટોપિક નથી — પહેલાં ટોપિક ઉમેરો.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted
                    )
                }
                topics.forEach { topic ->
                    TopicChoiceRow(
                        label = topic.name,
                        count = countByTopic[topic.id] ?: 0,
                        selected = selected == topic.id,
                        onClick = { selected = topic.id }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected) }) { Text("ખસેડો") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("રદ કરો") } }
    )
}

@Composable
private fun TopicChoiceRow(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text("$count", style = MaterialTheme.typography.labelSmall)
    }
}
