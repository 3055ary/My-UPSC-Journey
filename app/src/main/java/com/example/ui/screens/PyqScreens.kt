package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.PyqQuestionEntity
import com.example.data.pdf.ExtractedPyqCandidate
import com.example.ui.components.DarkCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.PyqModuleUiState

@Composable
fun PyqHubScreen(
    state: PyqModuleUiState,
    onOpenPyqBank: () -> Unit,
    onOpenPracticeMode: (String) -> Unit,
    onOpenPdfImport: () -> Unit,
    onOpenLinkedPyqs: () -> Unit,
    onOpenMcqTest: () -> Unit,
    onOpenOmrSheet: () -> Unit = {}
) {
    val ext = LocalUpscColors.current
    val attemptedCount = state.latestAttemptMap.size
    val correctCount = state.latestAttemptMap.values.count { it.isCorrect }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("pyq_hub_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DarkCard(elevated = true) {
                Text("UPSC PYQ & પ્રેક્ટિસ સેન્ટર", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "કુલ ${state.questions.size} વાસ્તવિક PYQs • $attemptedCount પ્રયાસિત • $correctCount સાચા • ${state.pyqLinks.size} લિંક્સ",
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.cyan
                )
            }
        }

        item {
            HubActionCard(
                title = "PYQ બેંક (Question Bank)",
                subtitle = "વર્ષ, વિષય, માઇક્રોથીમ, સાચા/ખોટા અને બુકમાર્ક ફિલ્ટર્સ સાથે બધા PYQs",
                icon = Icons.Default.Quiz,
                accent = MaterialTheme.colorScheme.primary,
                onClick = onOpenPyqBank,
                tag = "open_pyq_bank_btn"
            )
        }

        item {
            DarkCard(
                onClick = { onOpenPracticeMode("MIX") },
                accentBorder = ext.emerald.copy(alpha = 0.45f),
                modifier = Modifier.testTag("open_pyq_practice_btn")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = ext.emerald, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("PYQ પ્રેક્ટિસ (Practice Mode)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "વર્ષ મુજબ (Year-wise), વિષય મુજબ (Subject-wise) અથવા બધા મિક્સ (All Mix) મોડમાં પ્રેક્ટિસ",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textMuted
                            )
                        }
                    }
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = ext.emerald)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterPill("વર્ષ મુજબ", false, { onOpenPracticeMode("YEAR") }, Modifier.testTag("hub_practice_year_chip"))
                    FilterPill("વિષય મુજબ", false, { onOpenPracticeMode("SUBJECT") }, Modifier.testTag("hub_practice_subject_chip"))
                    FilterPill("બધા મિક્સ", false, { onOpenPracticeMode("MIX") }, Modifier.testTag("hub_practice_mix_chip"))
                }
            }
        }

        item {
            HubActionCard(
                title = "UPSC PYQ PDF ઇમ્પોર્ટ (OCR સહિત)",
                subtitle = "કોઈપણ UPSC PDF (2-Column / સ્કેન્ડ હિન્દી-અંગ્રેજી) માંથી પ્રશ્નો કાઢી ચકાસીને સેવ કરો",
                icon = Icons.Default.PictureAsPdf,
                accent = ext.gold,
                onClick = onOpenPdfImport,
                tag = "open_pyq_import_btn"
            )
        }

        item {
            HubActionCard(
                title = "લિંક્ડ PYQs (Linked PYQs)",
                subtitle = "એક PYQ ને અન્ય PYQ, વિષય અને માઇક્રોથીમ સાથે સંબંધ અને નોંધ સાથે જોડો",
                icon = Icons.Default.Link,
                accent = ext.cyan,
                onClick = onOpenLinkedPyqs,
                tag = "open_linked_pyqs_btn"
            )
        }

        item {
            HubActionCard(
                title = "MCQ ટેસ્ટ & આન્સર શીટ",
                subtitle = "કસ્ટમ પ્રશ્ન સંખ્યા અને વિષય પસંદ કરી ફુલ ટેસ્ટ આપો તથા વિશ્લેષણ જુઓ",
                icon = Icons.Default.EditNote,
                accent = ext.pink,
                onClick = onOpenMcqTest,
                tag = "open_mcq_test_btn"
            )
        }

        item {
            HubActionCard(
                title = "OMR શીટ પ્રેક્ટિસ (${state.omrSheets.size})",
                subtitle = "પ્રશ્ન સંખ્યા, વિકલ્પ E સાથે/વિના, ટાઇમર અને આન્સર કી ચેકિંગ સાથે કસ્ટમ OMR",
                icon = Icons.Default.GridView,
                accent = ext.cyan,
                onClick = onOpenOmrSheet,
                tag = "open_omr_sheet_btn"
            )
        }
    }
}

@Composable
private fun HubActionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    tag: String
) {
    DarkCard(
        onClick = onClick,
        accentBorder = accent.copy(alpha = 0.45f),
        modifier = Modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LocalUpscColors.current.textMuted)
                }
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = accent)
        }
    }
}

@Composable
fun PyqBankScreen(
    state: PyqModuleUiState,
    onBack: () -> Unit,
    onOpenQuestionDetail: (Long) -> Unit,
    onStartFilteredPractice: (Long, Long, Int, String) -> Unit,
    onToggleBookmark: (PyqQuestionEntity) -> Unit
) {
    val ext = LocalUpscColors.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedSubjectId by remember { mutableStateOf(-1L) }
    var selectedMicrothemeId by remember { mutableStateOf(-1L) }
    var selectedYear by remember { mutableStateOf(-1) }
    var statusFilter by remember { mutableStateOf("ALL") } // ALL, ATTEMPTED, UNATTEMPTED, CORRECT, INCORRECT, BOOKMARKED, NEEDS_REVIEW
    var sortAscending by remember { mutableStateOf(false) }

    val subjectMap = remember(state.subjects) { state.subjects.associateBy { it.id } }
    val years = remember(state.questions) { state.questions.map { it.examYear }.filter { it > 0 }.distinct().sortedDescending() }
    val qMicroMap = remember(state.questionMicrothemeLinks) {
        state.questionMicrothemeLinks.groupBy({ it.questionId }, { it.microthemeId })
    }

    val filtered = remember(
        state.questions, searchQuery, selectedSubjectId, selectedMicrothemeId,
        selectedYear, statusFilter, sortAscending, state.latestAttemptMap, qMicroMap
    ) {
        val list = state.questions.filter { q ->
            val matchQuery = searchQuery.isBlank() ||
                q.questionText.contains(searchQuery, true) ||
                q.explanation.contains(searchQuery, true)
            val matchSubject = selectedSubjectId == -1L || q.subjectId == selectedSubjectId
            val matchMicro = selectedMicrothemeId == -1L || (qMicroMap[q.id]?.contains(selectedMicrothemeId) == true)
            val matchYear = selectedYear == -1 || q.examYear == selectedYear
            val attempt = state.latestAttemptMap[q.id]
            val matchStatus = when (statusFilter) {
                "ATTEMPTED" -> attempt != null
                "UNATTEMPTED" -> attempt == null
                "CORRECT" -> attempt?.isCorrect == true
                "INCORRECT" -> attempt?.isCorrect == false
                "BOOKMARKED" -> q.isBookmarked
                "NEEDS_REVIEW" -> q.needsReview || q.verificationStatus != "VERIFIED"
                else -> true
            }
            matchQuery && matchSubject && matchMicro && matchYear && matchStatus
        }
        if (sortAscending) list.sortedBy { it.examYear } else list.sortedByDescending { it.examYear }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "PYQ બેંક (${filtered.size})",
                subtitle = "કુલ ${state.questions.size} વાસ્તવિક પ્રશ્નો",
                onBack = onBack,
                actions = {
                    TextButton(onClick = { sortAscending = !sortAscending }) {
                        Text(if (sortAscending) "વર્ષ ↑" else "વર્ષ ↓")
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("પ્રશ્ન કે સ્પષ્ટીકરણ શોધો...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterPill("બધા વિષયો", selectedSubjectId == -1L, { selectedSubjectId = -1L; selectedMicrothemeId = -1L })
                state.subjects.forEach { s ->
                    FilterPill(s.name, selectedSubjectId == s.id, { selectedSubjectId = s.id; selectedMicrothemeId = -1L })
                }
            }

            if (selectedSubjectId != -1L) {
                val subjMicros = state.microthemes.filter { it.subjectId == selectedSubjectId }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterPill("બધી માઇક્રોથીમ", selectedMicrothemeId == -1L, { selectedMicrothemeId = -1L })
                    subjMicros.forEach { m ->
                        FilterPill(m.name, selectedMicrothemeId == m.id, { selectedMicrothemeId = m.id })
                    }
                }
            }

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterPill("બધા વર્ષ", selectedYear == -1, { selectedYear = -1 })
                years.forEach { y ->
                    FilterPill("$y", selectedYear == y, { selectedYear = y })
                }
            }

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "ALL" to "બધા",
                    "UNATTEMPTED" to "બાકી",
                    "ATTEMPTED" to "પ્રયાસિત",
                    "CORRECT" to "સાચા",
                    "INCORRECT" to "ખોટા",
                    "BOOKMARKED" to "બુકમાર્ક",
                    "NEEDS_REVIEW" to "ચકાસણી"
                ).forEach { (key, label) ->
                    FilterPill(label, statusFilter == key, { statusFilter = key })
                }
            }

            Button(
                onClick = { onStartFilteredPractice(selectedSubjectId, selectedMicrothemeId, selectedYear, statusFilter) },
                enabled = filtered.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().testTag("practice_filtered_pyqs_btn")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("ફિલ્ટર કરેલ ${filtered.size} PYQs ની પ્રેક્ટિસ કરો")
            }

            if (filtered.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Default.Quiz,
                    title = "આ ફિલ્ટરમાં કોઈ PYQ નથી",
                    subtitle = "ફિલ્ટર બદલો અથવા PDF ઇમ્પોર્ટમાંથી નવા પ્રશ્નો ઉમેરો."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { q ->
                        val subjName = subjectMap[q.subjectId]?.name ?: "સામાન્ય"
                        val attempt = state.latestAttemptMap[q.id]
                        DarkCard(
                            onClick = { onOpenQuestionDetail(q.id) },
                            modifier = Modifier.testTag("pyq_item_${q.id}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "UPSC ${if (q.examYear > 0) q.examYear else "N/A"} • $subjName • પૃ. ${q.sourcePageNumber}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.gold
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (attempt != null) {
                                        Text(
                                            text = if (attempt.isCorrect) "સાચો ✓" else "ખોટો ✗",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (attempt.isCorrect) ext.emerald else ext.coral
                                        )
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    IconButton(onClick = { onToggleBookmark(q.copy(isBookmarked = !q.isBookmarked)) }, modifier = Modifier.size(28.dp)) {
                                        Icon(
                                            if (q.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                            contentDescription = "બુકમાર્ક",
                                            tint = if (q.isBookmarked) ext.gold else ext.textMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            Text(q.questionText, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "સ્થિતિ: ${q.verificationStatus} • ${q.sourcePdfName.take(28)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PyqDetailScreen(
    questionId: Long,
    state: PyqModuleUiState,
    onBack: () -> Unit,
    onOpenQuestion: (Long) -> Unit,
    onUpdateQuestion: (PyqQuestionEntity) -> Unit,
    onLinkMicrotheme: (Long, Long) -> Unit,
    onUnlinkMicrotheme: (Long, Long) -> Unit,
    onCreatePyqLink: (Long, Long, String, String) -> Unit
) {
    val ext = LocalUpscColors.current
    val question = state.questions.find { it.id == questionId }
    val subject = state.subjects.find { it.id == question?.subjectId }
    val linkedMicroIds = state.questionMicrothemeLinks.filter { it.questionId == questionId }.map { it.microthemeId }.toSet()
    val linkedMicros = state.microthemes.filter { it.id in linkedMicroIds }
    val relatedLinks = state.pyqLinks.filter { it.sourceQuestionId == questionId || it.targetQuestionId == questionId }

    var notes by remember(question?.personalNotes) { mutableStateOf(question?.personalNotes.orEmpty()) }
    var showMicroPicker by remember { mutableStateOf(false) }
    var showPyqLinkDialog by remember { mutableStateOf(false) }
    var showEditQuestionDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "PYQ વિગત",
                subtitle = "UPSC ${question?.examYear ?: ""} • ${subject?.name ?: ""}",
                onBack = onBack,
                actions = {
                    if (question != null) {
                        IconButton(
                            onClick = { showEditQuestionDialog = true },
                            modifier = Modifier.testTag("edit_verify_pyq_btn")
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "સંપાદિત / ચકાસો",
                                tint = ext.cyan
                            )
                        }
                        IconButton(onClick = { onUpdateQuestion(question.copy(isBookmarked = !question.isBookmarked)) }) {
                            Icon(
                                if (question.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = "બુકમાર્ક",
                                tint = if (question.isBookmarked) ext.gold else ext.textMuted
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (question == null) return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                DarkCard(elevated = true) {
                    Text(
                        "સ્રોત: ${question.sourcePdfName} (પૃષ્ઠ ${question.sourcePageNumber}) • ${question.verificationStatus}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.cyan
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(question.questionText, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    listOf("A" to question.optionA, "B" to question.optionB, "C" to question.optionC, "D" to question.optionD).forEach { (key, opt) ->
                        val isAns = question.correctOption.equals(key, true)
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isAns) ext.emerald.copy(alpha = 0.2f) else ext.cardSurface,
                            border = BorderStroke(1.dp, if (isAns) ext.emerald else ext.cardBorder)
                        ) {
                            Text(
                                text = "($key) $opt",
                                modifier = Modifier.padding(10.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isAns) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                    if (question.correctOption.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("સાચો જવાબ: (${question.correctOption})", style = MaterialTheme.typography.titleSmall, color = ext.emerald)
                    } else {
                        Spacer(Modifier.height(8.dp))
                        Text("જવાબ ચકાસાયેલ નથી (Unverified)", style = MaterialTheme.typography.labelMedium, color = ext.gold)
                    }
                    if (question.explanation.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("સ્પષ્ટીકરણ:", style = MaterialTheme.typography.labelLarge, color = ext.gold)
                        Text(question.explanation, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            item {
                DarkCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("લિંક્ડ માઇક્રોથીમ્સ (${linkedMicros.size})", style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { showMicroPicker = true }) { Text("+ જોડો") }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        linkedMicros.forEach { m ->
                            FilterPill("${m.name} ✕", true, { onUnlinkMicrotheme(question.id, m.id) })
                        }
                    }
                }
            }

            item {
                DarkCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("લિંક્ડ PYQs (${relatedLinks.size})", style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { showPyqLinkDialog = true }) { Text("+ PYQ જોડો") }
                    }
                    if (relatedLinks.isEmpty()) {
                        Text("હજુ કોઈ PYQ જોડાયેલ નથી.", style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
                    } else {
                        relatedLinks.forEach { link ->
                            val otherId = if (link.sourceQuestionId == questionId) link.targetQuestionId else link.sourceQuestionId
                            val otherQ = state.questions.find { it.id == otherId }
                            if (otherQ != null) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = ext.cardElevated,
                                    onClick = { onOpenQuestion(otherQ.id) }
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("${link.relationshipType} • UPSC ${otherQ.examYear}", style = MaterialTheme.typography.labelSmall, color = ext.cyan)
                                        Text(otherQ.questionText, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        if (link.note.isNotBlank()) {
                                            Text("નોંધ: ${link.note}", style = MaterialTheme.typography.labelSmall, color = ext.gold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                DarkCard {
                    Text("વ્યક્તિગત નોંધ / ગુજરાતી સમજૂતી", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        placeholder = { Text("અહીં વ્યક્તિગત નોંધ કે ગુજરાતી સમજૂતી ઉમેરો...") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { onUpdateQuestion(question.copy(personalNotes = notes)) }) {
                        Text("નોંધ સાચવો")
                    }
                }
            }
        }
    }

    if (showMicroPicker) {
        AlertDialog(
            onDismissRequest = { showMicroPicker = false },
            containerColor = ext.cardElevated,
            title = { Text("માઇક્રોથીમ લિંક કરો") },
            text = {
                LazyColumn(modifier = Modifier.height(300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val candidates = state.microthemes.filter { it.id !in linkedMicroIds }
                    items(candidates, key = { it.id }) { m ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = ext.cardSurface,
                            onClick = {
                                onLinkMicrotheme(questionId, m.id)
                                showMicroPicker = false
                            }
                        ) {
                            Text(m.name, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMicroPicker = false }) { Text("બંધ કરો") } }
        )
    }

    if (showPyqLinkDialog) {
        var targetId by remember { mutableStateOf<Long?>(null) }
        var relType by remember { mutableStateOf("Concept Repeat") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPyqLinkDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("અન્ય PYQ સાથે લિંક કરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Concept Repeat", "Same Theme", "Static + Current", "Follow-up").forEach { t ->
                            FilterPill(t, relType == t, { relType = t })
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("જોડાણ નોંધ") })
                    LazyColumn(modifier = Modifier.height(200.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(state.questions.filter { it.id != questionId }, key = { it.id }) { cand ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = if (targetId == cand.id) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else ext.cardSurface,
                                border = BorderStroke(1.dp, if (targetId == cand.id) MaterialTheme.colorScheme.primary else ext.cardBorder),
                                onClick = { targetId = cand.id }
                            ) {
                                Text("(${cand.examYear}) ${cand.questionText.take(90)}", modifier = Modifier.padding(8.dp), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = targetId != null,
                    onClick = {
                        targetId?.let { onCreatePyqLink(questionId, it, relType, note) }
                        showPyqLinkDialog = false
                    }
                ) { Text("લિંક સાચવો") }
            },
            dismissButton = { TextButton(onClick = { showPyqLinkDialog = false }) { Text("રદ કરો") } }
        )
    }

    if (showEditQuestionDialog && question != null) {
        var editedQ by remember(question) { mutableStateOf(question.questionText) }
        var editedAns by remember(question) { mutableStateOf(question.correctOption) }
        var editedExp by remember(question) { mutableStateOf(question.explanation) }
        var editedSubjId by remember(question) { mutableStateOf(question.subjectId) }
        var markVerified by remember(question) { mutableStateOf(question.verificationStatus == "VERIFIED") }

        AlertDialog(
            onDismissRequest = { showEditQuestionDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("PYQ ચકાસો & સંપાદિત કરો") },
            text = {
                LazyColumn(modifier = Modifier.height(340.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        OutlinedTextField(value = editedQ, onValueChange = { editedQ = it }, label = { Text("પ્રશ્ન") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                    }
                    item {
                        Text("સાચો જવાબ પસંદ કરો:", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("A", "B", "C", "D").forEach { opt ->
                                FilterPill(opt, editedAns.equals(opt, true), { editedAns = opt })
                            }
                        }
                    }
                    item {
                        Text("વિષય:", style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.subjects.forEach { s ->
                                FilterPill(s.name, editedSubjId == s.id, { editedSubjId = s.id })
                            }
                        }
                    }
                    item {
                        OutlinedTextField(value = editedExp, onValueChange = { editedExp = it }, label = { Text("સ્પષ્ટીકરણ / સમજૂતી") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = markVerified, onCheckedChange = { markVerified = it })
                            Text("ચકાસાયેલ (VERIFIED) તરીકે માર્ક કરો")
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val status = if (markVerified && editedAns.isNotBlank()) "VERIFIED" else "UNVERIFIED"
                    onUpdateQuestion(
                        question.copy(
                            questionText = editedQ.trim(),
                            correctOption = editedAns.trim(),
                            explanation = editedExp.trim(),
                            subjectId = editedSubjId,
                            verificationStatus = status,
                            needsReview = status != "VERIFIED"
                        )
                    )
                    showEditQuestionDialog = false
                }) { Text("સાચવો") }
            },
            dismissButton = { TextButton(onClick = { showEditQuestionDialog = false }) { Text("રદ કરો") } }
        )
    }
}

@Composable
fun PyqImportScreen(
    state: PyqModuleUiState,
    onBack: () -> Unit,
    onStartExtract: (Uri, Int, Int, Boolean) -> Unit,
    onUpdateCandidate: (ExtractedPyqCandidate) -> Unit,
    onApproveAndSave: () -> Unit,
    onDiscardPreview: () -> Unit
) {
    val ext = LocalUpscColors.current
    var startPageText by remember { mutableStateOf("7") }
    var maxPagesText by remember { mutableStateOf("10") }
    var useOcrFallback by remember { mutableStateOf(true) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var editingCandidate by remember { mutableStateOf<ExtractedPyqCandidate?>(null) }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedUri = uri
            onStartExtract(
                uri,
                startPageText.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                maxPagesText.toIntOrNull()?.coerceIn(1, 50) ?: 10,
                useOcrFallback
            )
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "PYQ PDF ઇમ્પોર્ટ સિસ્ટમ",
                subtitle = "પસંદગી → નિષ્કર્ષણ → પૂર્વાવલોકન → મંજૂરી → Room DB",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                DarkCard(elevated = true) {
                    Text("PDF નિષ્કર્ષણ સેટિંગ્સ", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "મલ્ટિ-કોલમ PDF પાર્સર અને સ્કેન્ડ/જૂના હિન્દી ફોન્ટ માટે ઓન-ડિવાઇસ ML Kit Devanagari OCR.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startPageText,
                            onValueChange = { startPageText = it },
                            label = { Text("શરૂઆતનું પૃષ્ઠ") },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxPagesText,
                            onValueChange = { maxPagesText = it },
                            label = { Text("મહત્તમ પૃષ્ઠો") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("OCR ફોલબેક સક્ષમ રાખો", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = useOcrFallback, onCheckedChange = { useOcrFallback = it })
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.fillMaxWidth().testTag("pick_pyq_pdf_btn")
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("PDF ફાઇલ પસંદ કરો અને કાઢો")
                    }
                }
            }

            state.pdfImportProgress?.let { (cur, tot) ->
                item {
                    DarkCard {
                        Text("પૃષ્ઠ $cur / $tot સ્કેન થઈ રહ્યું છે...", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { if (tot > 0) cur.toFloat() / tot else 0f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            state.lastReport?.let { rep ->
                item {
                    DarkCard(accentBorder = ext.emerald) {
                        Text("તાજેતરનો ઇમ્પોર્ટ રિપોર્ટ — ${rep.sourcePdfName}", style = MaterialTheme.typography.titleMedium, color = ext.emerald)
                        Spacer(Modifier.height(6.dp))
                        Text("કુલ શોધાયેલ પ્રશ્નો: ${rep.totalDetected}")
                        Text("સફળતાપૂર્વક કાઢેલા: ${rep.successfullyExtracted}")
                        Text("ચકાસણી જરૂરી (Needs Review): ${rep.requiringReview}")
                        Text("નિષ્ફળ પૃષ્ઠો: ${rep.failedPagesCsv.ifBlank { "કોઈ નહીં" }}")
                        Text("ડુપ્લિકેટ અવગણેલા: ${rep.duplicateCount}")
                        Text("ડેટાબેઝમાં સેવ થયા: ${rep.importedCount}", fontWeight = FontWeight.Bold, color = ext.emerald)
                    }
                }
            }

            state.pdfPreview?.let { preview ->
                item {
                    DarkCard(accentBorder = ext.gold) {
                        Text("પૂર્વાવલોકન અને ચકાસણી (${preview.candidates.size} પ્રશ્નો)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "OCR પૃષ્ઠો: ${preview.usedOcrPages.size} • નિષ્ફળ પૃષ્ઠો: ${preview.failedPages.joinToString(",").ifBlank { "0" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.cyan
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onApproveAndSave, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("મંજૂર કરી સેવ કરો")
                            }
                            OutlinedButton(onClick = onDiscardPreview, modifier = Modifier.weight(1f)) {
                                Text("રદ કરો")
                            }
                        }
                    }
                }

                items(preview.candidates, key = { it.tempId }) { cand ->
                    DarkCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = cand.selected,
                                onCheckedChange = { onUpdateCandidate(cand.copy(selected = it)) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "પૃષ્ઠ ${cand.sourcePageNumber} • વર્ષ ${if (cand.examYear > 0) cand.examYear else "N/A"} • ${cand.verificationStatus}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (cand.verificationStatus == "VERIFIED") ext.emerald else ext.gold
                                )
                                Text(cand.questionText, style = MaterialTheme.typography.bodySmall, maxLines = 4)
                                Text(
                                    "જવાબ: ${cand.correctOption.ifBlank { "Unverified" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.cyan
                                )
                            }
                            IconButton(onClick = { editingCandidate = cand }) {
                                Icon(Icons.Default.Edit, contentDescription = "પૂર્વાવલોકન સંપાદિત કરો", tint = ext.cyan)
                            }
                        }
                    }
                }
            }

            if (state.importReports.isNotEmpty()) {
                item {
                    Text("પાછલા PDF ઇમ્પોર્ટ ઇતિહાસ (${state.importReports.size})", style = MaterialTheme.typography.titleMedium)
                }
                items(state.importReports, key = { it.id }) { rep ->
                    DarkCard {
                        Text(rep.sourcePdfName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "આયાત: ${rep.importedCount} • ડુપ્લિકેટ: ${rep.duplicateCount} • ચકાસણી: ${rep.requiringReview} • નિષ્ફળ પૃષ્ઠો: ${rep.failedPagesCsv.ifBlank { "0" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                }
            }
        }
    }

    editingCandidate?.let { cand ->
        var qText by remember(cand) { mutableStateOf(cand.questionText) }
        var optA by remember(cand) { mutableStateOf(cand.optionA) }
        var optB by remember(cand) { mutableStateOf(cand.optionB) }
        var optC by remember(cand) { mutableStateOf(cand.optionC) }
        var optD by remember(cand) { mutableStateOf(cand.optionD) }
        var ans by remember(cand) { mutableStateOf(cand.correctOption) }
        var yrText by remember(cand) { mutableStateOf(if (cand.examYear > 0) cand.examYear.toString() else "") }
        var expText by remember(cand) { mutableStateOf(cand.explanation) }
        AlertDialog(
            onDismissRequest = { editingCandidate = null },
            containerColor = ext.cardElevated,
            title = { Text("આયાત કરેલ પ્રશ્ન સંપાદિત કરો") },
            text = {
                LazyColumn(modifier = Modifier.height(340.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { OutlinedTextField(value = qText, onValueChange = { qText = it }, label = { Text("પ્રશ્ન") }, minLines = 2, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = optA, onValueChange = { optA = it }, label = { Text("(A)") }, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = optB, onValueChange = { optB = it }, label = { Text("(B)") }, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = optC, onValueChange = { optC = it }, label = { Text("(C)") }, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = optD, onValueChange = { optD = it }, label = { Text("(D)") }, modifier = Modifier.fillMaxWidth()) }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("A", "B", "C", "D").forEach { o -> FilterPill(o, ans.equals(o, true), { ans = o }) }
                        }
                    }
                    item { OutlinedTextField(value = yrText, onValueChange = { yrText = it }, label = { Text("પરીક્ષા વર્ષ") }, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = expText, onValueChange = { expText = it }, label = { Text("સ્પષ્ટીકરણ") }, minLines = 2, modifier = Modifier.fillMaxWidth()) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleanAns = ans.trim()
                    onUpdateCandidate(
                        cand.copy(
                            questionText = qText.trim(),
                            optionA = optA.trim(),
                            optionB = optB.trim(),
                            optionC = optC.trim(),
                            optionD = optD.trim(),
                            correctOption = cleanAns,
                            examYear = yrText.toIntOrNull() ?: cand.examYear,
                            explanation = expText.trim(),
                            verificationStatus = if (cleanAns.isNotBlank()) "VERIFIED" else "UNVERIFIED",
                            selected = true
                        )
                    )
                    editingCandidate = null
                }) { Text("અપડેટ કરો") }
            },
            dismissButton = { TextButton(onClick = { editingCandidate = null }) { Text("રદ કરો") } }
        )
    }
}
