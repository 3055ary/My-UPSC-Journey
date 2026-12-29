package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.ExamEntity
import com.example.data.db.isMainsSyllabusId
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.PyqRichMediaCodec
import com.example.data.db.SubjectEntity
import com.example.data.db.isCorrectPyqOption
import com.example.data.db.isDualAnswerKey
import com.example.ui.theme.LocalUpscColors
import com.example.data.tricks.TrickKeywordMatcher
import com.example.data.tricks.TrickKeywordRegistry
import com.example.data.tricks.TrickTag
import com.example.data.tricks.TrickTagCodec
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject

private val pyqDialogJson = Json { ignoreUnknownKeys = true }

private fun parseExtraOptionE(rawJson: String): String {
    if (rawJson.isBlank() || rawJson == "[]") return ""
    return runCatching {
        val arr = JSONArray(rawJson)
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i)
            if (obj != null) {
                val lbl = obj.optString("label").trim()
                val txt = obj.optString("text").trim()
                if (lbl.equals("E", true)) return@runCatching txt
            } else {
                val str = arr.optString(i).trim()
                if (str.isNotBlank()) {
                    return@runCatching str.removePrefix("E.").removePrefix("E)").trim()
                }
            }
        }
        ""
    }.getOrDefault("")
}

private fun encodeExtraOptionE(optEText: String): String {
    val trimmed = optEText.trim().removePrefix("E.").trim()
    if (trimmed.isBlank()) return "[]"
    val arr = JSONArray()
    arr.put(JSONObject().apply {
        put("label", "E")
        put("text", trimmed)
    })
    return arr.toString()
}

/**
 * Known options for the editor's pickers (sources / question types / solution
 * methods) collected from the questions already in the app, so the dialog can
 * offer one-tap selection alongside free-text "add new".
 */
data class PyqEditorKnownOptions(
    val sources: List<String> = emptyList(),
    val types: List<String> = emptyList(),
    val methods: List<String> = emptyList()
) {
    companion object {
        val Empty = PyqEditorKnownOptions()

        fun from(questions: List<PyqQuestionEntity>): PyqEditorKnownOptions = PyqEditorKnownOptions(
            sources = questions
                .flatMap { it.sourcePdfName.split(",").map(String::trim) }
                .filter { it.isNotBlank() && !it.equals("Manual Entry", ignoreCase = true) }
                .distinct()
                .sorted(),
            types = questions.map { it.questionType }.filter { it.isNotBlank() }.distinct().sorted(),
            methods = questions.map { it.solutionMethod }.filter { it.isNotBlank() }.distinct().sorted()
        )
    }
}

@Composable
fun PyqEditorDialog(
    initial: PyqQuestionEntity?,
    exams: List<ExamEntity>,
    subjects: List<SubjectEntity>,
    microthemes: List<MicrothemeEntity>,
    initialLinkedMicroIds: List<Long>,
    defaultSubjectId: Long? = null,
    defaultExamId: Long? = null,
    /** Stage a NEW question starts in — callers with stage context pass the app-wide pick. */
    defaultStage: String = "PRELIMS",
    known: PyqEditorKnownOptions = PyqEditorKnownOptions.Empty,
    initialTab: Int = 0, // 0 = Content & Photos, 1 = Exam/Subject/Links
    onDismiss: () -> Unit,
    onSave: (PyqQuestionEntity, List<Long>) -> Unit
) {
    val ext = LocalUpscColors.current
    var editorTab by remember(initial, initialTab) { mutableIntStateOf(initialTab) }

    val initialSelectedExam = remember(initial, exams, defaultExamId) {
        initial?.examId?.let { id -> exams.find { it.id == id } }
            ?: initial?.let { q ->
                exams.find { it.name.equals(q.examName, true) || it.shortCode.equals(q.examCategory, true) }
            }
            ?: defaultExamId?.let { id -> exams.find { it.id == id } }
            ?: exams.firstOrNull()
    }
    var selectedExamId by remember(initial) { mutableStateOf(initialSelectedExam?.id) }
    var customExamName by remember(initial) { mutableStateOf(initial?.examName ?: initialSelectedExam?.name ?: "UPSC") }
    var examYearText by remember(initial) {
        mutableStateOf((initial?.examYear ?: 0).takeIf { it > 0 }?.toString() ?: "2024")
    }
    var paper by remember(initial) { mutableStateOf(initial?.paper ?: "Prelims") }
    // Prelims or Mains. Mains questions live in the same PYQ bank with stage = MAINS.
    // A NEW question starts in the stage the caller passes (the app-wide પ્રિલિમ્સ /
    // મેઇન્સ pick), so a question added while મેઇન્સ is selected is a Mains question.
    var stage by remember(initial) {
        mutableStateOf(
            when {
                initial?.stage == "MAINS" -> "MAINS"
                initial?.stage == "PRELIMS" -> "PRELIMS"
                defaultStage.equals("MAINS", true) -> "MAINS"
                else -> "PRELIMS"
            }
        )
    }
    var topicName by remember(initial) { mutableStateOf(initial?.topicName.orEmpty()) }
    var sourceName by remember(initial) { mutableStateOf(initial?.sourcePdfName ?: "Manual Entry") }
    // Multi-select sources: the chips hold picked known sources; the text field above
    // writes a free "where it came from" — both are saved joined with ", ".
    var selectedSources by remember(initial) {
        mutableStateOf(
            initial?.sourcePdfName?.split(",")?.map(String::trim)?.filter(String::isNotBlank)?.toSet()
                ?: emptySet()
        )
    }
    var questionType by remember(initial) {
        mutableStateOf(initial?.questionType?.ifBlank { "MCQ" } ?: "MCQ")
    }
    var solutionMethod by remember(initial) { mutableStateOf(initial?.solutionMethod.orEmpty()) }
    var extraSources by remember { mutableStateOf(listOf<String>()) }
    var extraTypes by remember { mutableStateOf(listOf<String>()) }
    var extraMethods by remember { mutableStateOf(listOf<String>()) }
    var selectedSubjectId by remember(initial) { mutableStateOf(initial?.subjectId ?: defaultSubjectId) }
    var selectedMicroIds by remember(initial, initialLinkedMicroIds) { mutableStateOf(initialLinkedMicroIds.toSet()) }
    var microSearch by remember { mutableStateOf("") }

    var questionText by remember(initial) { mutableStateOf(initial?.questionText.orEmpty()) }
    val initialStatements = remember(initial) {
        if (initial == null) "" else runCatching {
            pyqDialogJson.decodeFromString<List<String>>(initial.statementsJson)
        }.getOrDefault(emptyList()).joinToString("\n")
    }
    var statementsText by remember(initial) { mutableStateOf(initialStatements) }
    var optA by remember(initial) { mutableStateOf(initial?.optionA.orEmpty()) }
    var optB by remember(initial) { mutableStateOf(initial?.optionB.orEmpty()) }
    var optC by remember(initial) { mutableStateOf(initial?.optionC.orEmpty()) }
    var optD by remember(initial) { mutableStateOf(initial?.optionD.orEmpty()) }
    var optE by remember(initial) { mutableStateOf(initial?.let { parseExtraOptionE(it.extraOptionsJson) }.orEmpty()) }
    var correctOption by remember(initial) { mutableStateOf(initial?.correctOption.orEmpty()) }
    var explanation by remember(initial) { mutableStateOf(initial?.explanation.orEmpty()) }
    var notes by remember(initial) { mutableStateOf(initial?.personalNotes?.ifBlank { initial.additionalNotes } ?: initial?.additionalNotes.orEmpty()) }
    var verified by remember(initial) { mutableStateOf(initial?.verificationStatus == "VERIFIED") }

    // [ટ્રીક] કી-વર્ડ: ઓટો-શોધ (લખાણ) + યુઝરની પસંદગી + ✓ પડ્યો / × પડ્યો નોંધ.
    val trickContext = LocalContext.current
    remember(trickContext) { TrickKeywordRegistry.ensureLoaded(trickContext) }
    val userTrickKeywords by TrickKeywordRegistry.userKeywords.collectAsState()
    val trickKeywords = remember(userTrickKeywords) { TrickKeywordRegistry.all() }
    val storedTricks = remember(initial) {
        initial?.let { TrickTagCodec.parse(it.trickTagsJson) }.orEmpty()
    }
    // k -> "T" / "F" / "" : યુઝરે પસંદ કરેલા (કે જેમાં ✓/× નોંધ હોઈ શકે)
    var trickSelected by remember(initial) {
        mutableStateOf(
            storedTricks.filter { !it.off }.associate { it.k to (if (it.r == "T" || it.r == "F") it.r else "") }
        )
    }
    // યુઝરે ઓટો-મળેલા છતાં કાઢી નાખેલા કી-વર્ડ
    var trickDeselected by remember(initial) {
        mutableStateOf(storedTricks.filter { it.off }.map { it.k }.toSet())
    }
    val trickDetected = remember(questionText, statementsText, trickKeywords) {
        TrickKeywordMatcher.detect(
            (listOf(questionText) + statementsText.lines()).joinToString("\n"),
            trickKeywords
        )
    }
    val trickEffective = (trickDetected + trickSelected.keys) - trickDeselected
    fun toggleTrick(id: String) {
        if (id in trickEffective) {
            trickSelected = trickSelected - id
            trickDeselected = trickDeselected + id
        } else {
            trickDeselected = trickDeselected - id
            trickSelected = trickSelected + (id to trickSelected[id].orEmpty())
        }
    }
    fun setTrickOutcome(id: String, r: String) {
        val current = trickSelected[id].orEmpty()
        trickDeselected = trickDeselected - id
        trickSelected = trickSelected + (id to (if (current == r) "" else r))
    }

    var richMedia by remember(initial) {
        mutableStateOf(PyqRichMediaCodec.parse(initial?.richMediaJson))
    }
    var expandedQuestionPhoto by remember(initial) {
        mutableStateOf(richMedia.questionMedia.hasImage)
    }
    var expandedOptionPhotoKey by remember { mutableStateOf<String?>(null) }
    var expandedExplanationPhoto by remember(initial) {
        mutableStateOf(richMedia.explanationMedia.hasImage)
    }

    // Subjects and microthemes come in two copies (Prelims and Mains); show only the chosen stage's.
    val stageSubjects = remember(subjects, stage) {
        subjects.filter { isMainsSyllabusId(it.id) == (stage == "MAINS") }
    }
    val stageMicrothemes = remember(microthemes, stage) {
        microthemes.filter { isMainsSyllabusId(it.id) == (stage == "MAINS") }
    }
    val availableMicros = remember(stageMicrothemes, selectedSubjectId, microSearch) {
        stageMicrothemes.filter { m ->
            (selectedSubjectId == null || m.subjectId == selectedSubjectId) &&
                m.matchesSearch(microSearch)
        }.take(60)
    }

    val canSave = questionText.isNotBlank() || richMedia.questionMedia.hasImage

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = {
            Text(
                if (initial == null) "નવો PYQ પ્રશ્ન ઉમેરો" else "PYQ સંપાદન • ફોટો & સાઇઝ",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterPill(
                        label = "પ્રશ્ન • વિકલ્પ • જવાબ • ફોટો",
                        selected = editorTab == 0,
                        onClick = { editorTab = 0 }
                    )
                    FilterPill(
                        label = "પરીક્ષા • વિષય • માઇક્રોથીમ",
                        selected = editorTab == 1,
                        onClick = { editorTab = 1 }
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (editorTab == 0) {
                        // --- QUESTION ---
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("૧. પ્રશ્ન (Question)", style = MaterialTheme.typography.labelLarge, color = ext.lavenderAccent)
                            FilterPill(
                                label = if (richMedia.questionMedia.hasImage) "ફોટો (${richMedia.questionMedia.heightDp}dp)" else "+ પ્રશ્ન ફોટો",
                                selected = expandedQuestionPhoto || richMedia.questionMedia.hasImage,
                                onClick = { expandedQuestionPhoto = !expandedQuestionPhoto }
                            )
                        }
                        OutlinedTextField(
                            value = questionText,
                            onValueChange = { questionText = it },
                            label = {
                                Text(
                                    if (richMedia.questionMedia.hasImage && richMedia.questionMedia.replaceText) {
                                        "પ્રશ્ન ટેક્સ્ટ (ફોટો મોડ ચાલુ — વૈકલ્પિક)"
                                    } else {
                                        "પ્રશ્નનું લખાણ *"
                                    }
                                )
                            },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (expandedQuestionPhoto) {
                            MediaSlotEditorBlock(
                                title = "પ્રશ્ન માટે ફોટો અને સાઇઝ",
                                slot = richMedia.questionMedia,
                                onSlotChange = { updated ->
                                    richMedia = richMedia.copy(questionMedia = updated)
                                }
                            )
                        }

                        OutlinedTextField(
                            value = statementsText,
                            onValueChange = { statementsText = it },
                            label = { Text("વિધાનો (Statements - દરેક અલગ લાઇનમાં)") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )

                        TrickKeywordSection(
                            keywords = trickKeywords,
                            selected = trickEffective,
                            detected = trickDetected,
                            outcomes = trickSelected,
                            onToggle = { toggleTrick(it) },
                            onOutcome = { id, r -> setTrickOutcome(id, r) },
                            onAdd = { label, expectTrue, aliases ->
                                TrickKeywordRegistry.add(trickContext, label, expectTrue, aliases)
                            },
                            onRemove = { id ->
                                TrickKeywordRegistry.remove(trickContext, id)
                                trickSelected = trickSelected - id
                                trickDeselected = trickDeselected - id
                            }
                        )

                        // --- OPTIONS A..E ---
                        Text("૨. વિકલ્પો (ટેક્સ્ટ અથવા ફોટો + સાઇઝ)", style = MaterialTheme.typography.labelLarge, color = ext.lavenderAccent)

                        val optionBindings = listOf(
                            Triple("A", optA) { v: String -> optA = v },
                            Triple("B", optB) { v: String -> optB = v },
                            Triple("C", optC) { v: String -> optC = v },
                            Triple("D", optD) { v: String -> optD = v },
                            Triple("E", optE) { v: String -> optE = v }
                        )

                        optionBindings.forEach { (key, value, setter) ->
                            val optSlot = richMedia.optionSlot(key)
                            val isOptPhotoExpanded = expandedOptionPhotoKey == key
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = value,
                                    onValueChange = setter,
                                    label = {
                                        val suffix = if (optSlot.hasImage && optSlot.replaceText) " (ફોટો મોડ)" else if (key == "E") " (વૈકલ્પિક)" else ""
                                        Text("વિકલ્પ $key$suffix")
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            expandedOptionPhotoKey = if (isOptPhotoExpanded) null else key
                                        },
                                    color = if (optSlot.hasImage) ext.cyan.copy(alpha = 0.2f) else ext.cardSurface,
                                    border = BorderStroke(1.dp, if (optSlot.hasImage || isOptPhotoExpanded) ext.cyan else ext.cardBorder)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AddPhotoAlternate,
                                            contentDescription = "વિકલ્પ $key ફોટો",
                                            tint = if (optSlot.hasImage) ext.cyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (optSlot.hasImage) "${optSlot.heightDp}dp" else "ફોટો",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (optSlot.hasImage) ext.cyan else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (isOptPhotoExpanded) {
                                MediaSlotEditorBlock(
                                    title = "વિકલ્પ ($key) માટે ફોટો & સાઇઝ",
                                    slot = optSlot,
                                    onSlotChange = { updated ->
                                        richMedia = richMedia.withOptionSlot(key, updated)
                                    }
                                )
                            }
                        }

                        // --- ANSWER & EXPLANATION ---
                        Text("૩. સાચો જવાબ અને સમજૂતી:", style = MaterialTheme.typography.labelLarge, color = ext.lavenderAccent)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isDualAnswerKey(correctOption)) {
                                FilterPill(
                                    label = "બહુવિકલ્પ ($correctOption)",
                                    selected = true,
                                    onClick = { /* preserve dual answer unless user taps a single option */ }
                                )
                            }
                            listOf("A", "B", "C", "D", "E", "").forEach { opt ->
                                FilterPill(
                                    label = opt.ifBlank { "ખાલી" },
                                    selected = if (opt.isBlank()) correctOption.isBlank() else isCorrectPyqOption(correctOption, opt),
                                    onClick = { correctOption = opt }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("સમજૂતી (Explanation)", style = MaterialTheme.typography.labelMedium)
                            FilterPill(
                                label = if (richMedia.explanationMedia.hasImage) "ફોટો (${richMedia.explanationMedia.heightDp}dp)" else "+ સમજૂતી ફોટો",
                                selected = expandedExplanationPhoto || richMedia.explanationMedia.hasImage,
                                onClick = { expandedExplanationPhoto = !expandedExplanationPhoto }
                            )
                        }
                        OutlinedTextField(
                            value = explanation,
                            onValueChange = { explanation = it },
                            label = {
                                Text(
                                    if (richMedia.explanationMedia.hasImage && richMedia.explanationMedia.replaceText) {
                                        "સમજૂતી ટેક્સ્ટ (ફોટો મોડ ચાલુ)"
                                    } else {
                                        "સમજૂતી / સ્પષ્ટીકરણ"
                                    }
                                )
                            },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (expandedExplanationPhoto) {
                            MediaSlotEditorBlock(
                                title = "સમજૂતી માટે ફોટો & સાઇઝ",
                                slot = richMedia.explanationMedia,
                                onSlotChange = { updated ->
                                    richMedia = richMedia.copy(explanationMedia = updated)
                                }
                            )
                        }

                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("વધારાની / વ્યક્તિગત નોંધ") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        // --- METADATA & LINKS TAB ---
                        Text("સ્ટેજ (પ્રિલિમ્સ / મેઇન્સ):", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterPill(
                                label = "પ્રિલિમ્સ",
                                selected = stage == "PRELIMS",
                                onClick = {
                                    if (stage != "PRELIMS") {
                                        stage = "PRELIMS"
                                        selectedSubjectId = null
                                        selectedMicroIds = emptySet()
                                    }
                                },
                                modifier = Modifier.testTag("pyq_editor_stage_prelims")
                            )
                            FilterPill(
                                label = "મેઇન્સ",
                                selected = stage == "MAINS",
                                onClick = {
                                    if (stage != "MAINS") {
                                        stage = "MAINS"
                                        selectedSubjectId = null
                                        selectedMicroIds = emptySet()
                                    }
                                },
                                modifier = Modifier.testTag("pyq_editor_stage_mains")
                            )
                        }
                        Text("પરીક્ષા પસંદ કરો:", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            exams.forEach { exam ->
                                FilterPill(
                                    label = exam.name,
                                    selected = selectedExamId == exam.id,
                                    onClick = {
                                        selectedExamId = exam.id
                                        customExamName = exam.name
                                    }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = examYearText,
                                onValueChange = { examYearText = it.filter(Char::isDigit).take(4) },
                                label = { Text("વર્ષ") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = paper,
                                onValueChange = { paper = it },
                                label = { Text("પેપર") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text("વિષય:", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterPill(
                                label = "કોઈ નહીં",
                                selected = selectedSubjectId == null,
                                onClick = { selectedSubjectId = null }
                            )
                            stageSubjects.forEach { subj ->
                                FilterPill(
                                    label = subj.gujaratiName,
                                    selected = selectedSubjectId == subj.id,
                                    onClick = { selectedSubjectId = subj.id }
                                )
                            }
                        }

                        Text("માઇક્રોથીમ લિંક (${selectedMicroIds.size} પસંદ):", style = MaterialTheme.typography.labelLarge)
                        OutlinedTextField(
                            value = microSearch,
                            onValueChange = { microSearch = it },
                            label = { Text("માઇક્રોથીમ શોધો...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 140.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(availableMicros, key = { it.id }) { m ->
                                val checked = m.id in selectedMicroIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            selectedMicroIds = if (checked) selectedMicroIds - m.id else selectedMicroIds + m.id
                                        }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { c ->
                                            selectedMicroIds = if (c) selectedMicroIds + m.id else selectedMicroIds - m.id
                                        }
                                    )
                                    Text(m.name, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = topicName,
                                onValueChange = { topicName = it },
                                label = { Text("ટોપિક") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = sourceName,
                                onValueChange = { sourceName = it },
                                label = { Text("ક્યાંથી આવ્યું? (સોર્સ)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        // Question type — pick a known type or add a new one.
                        EditorChoiceChips(
                            label = "પ્રશ્ન પ્રકાર",
                            options = (com.example.data.pyqimport.OfflineQuestionType.entries.map { it.code } +
                                known.types + extraTypes + questionType).distinct(),
                            selected = setOf(questionType),
                            multi = false,
                            display = com.example.ui.screens.PyqAnalysisLogic::questionTypeLabel,
                            onToggle = { questionType = it },
                            onAdd = { text ->
                                extraTypes = (extraTypes + text).distinct()
                                questionType = text
                            },
                            addPlaceholder = "નવો પ્રકાર"
                        )
                        Spacer(Modifier.height(8.dp))
                        // How to solve — pick a method or add your own.
                        EditorChoiceChips(
                            label = "કેવી રીતે સોલ્વ કરવું?",
                            options = (solutionMethodStarters + known.methods + extraMethods + solutionMethod)
                                .filter { it.isNotBlank() }.distinct(),
                            selected = setOf(solutionMethod),
                            multi = false,
                            display = { it },
                            onToggle = { solutionMethod = it },
                            onAdd = { text ->
                                extraMethods = (extraMethods + text).distinct()
                                solutionMethod = text
                            },
                            addPlaceholder = "નવી રીત"
                        )
                        Spacer(Modifier.height(8.dp))
                        // Sources — select any number of known sources, or add a new one.
                        EditorChoiceChips(
                            label = "સોર્સ (એક થી વધુ)",
                            options = (known.sources + extraSources + selectedSources).distinct(),
                            selected = selectedSources,
                            multi = true,
                            display = { it },
                            onToggle = { opt ->
                                selectedSources = if (opt in selectedSources) {
                                    selectedSources - opt
                                } else {
                                    selectedSources + opt
                                }
                            },
                            onAdd = { text ->
                                extraSources = (extraSources + text).distinct()
                                selectedSources = selectedSources + text
                                if (sourceName == "Manual Entry" || sourceName.isBlank()) sourceName = text
                            },
                            addPlaceholder = "નવો સોર્સ"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { verified = !verified },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = verified, onCheckedChange = { verified = it })
                            Text("ચકાસાયેલ પ્રશ્ન (Verified)")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSave,
                onClick = {
                    val chosenExam = exams.find { it.id == selectedExamId }
                    val resolvedName = chosenExam?.name ?: customExamName.ifBlank { "UPSC" }
                    val resolvedCategory = chosenExam?.shortCode?.ifBlank { resolvedName } ?: resolvedName
                    val stmtsList = statementsText.lines().map { it.trim() }.filter { it.isNotBlank() }
                    val extraOptsJson = encodeExtraOptionE(optE)
                    val status = when {
                        verified -> "VERIFIED"
                        else -> "NOT_VERIFIED"
                    }
                    val base = initial ?: PyqQuestionEntity(
                        questionText = questionText.trim(),
                        optionA = optA.trim(),
                        optionB = optB.trim(),
                        optionC = optC.trim(),
                        optionD = optD.trim(),
                        contentHash = ""
                    )
                    val encodedMedia = PyqRichMediaCodec.encode(richMedia)
                    val entity = base.copy(
                        questionText = questionText.trim(),
                        optionA = optA.trim(),
                        optionB = optB.trim(),
                        optionC = optC.trim(),
                        optionD = optD.trim(),
                        correctOption = correctOption.trim(),
                        explanation = explanation.trim(),
                        examYear = examYearText.toIntOrNull() ?: 0,
                        subjectId = selectedSubjectId,
                        verificationStatus = status,
                        needsReview = status != "VERIFIED",
                        personalNotes = notes.trim(),
                        additionalNotes = notes.trim(),
                        examId = selectedExamId,
                        examName = resolvedName,
                        examCategory = resolvedCategory,
                        paper = paper.trim(),
                        stage = stage,
                        topicName = topicName.trim(),
                        statementsJson = pyqDialogJson.encodeToString(stmtsList),
                        extraOptionsJson = extraOptsJson,
                        richMediaJson = encodedMedia,
                        questionType = questionType.trim().ifBlank { "MCQ" },
                        trickTagsJson = run {
                            val knownIds = trickKeywords.map { it.id }.toSet()
                            TrickTagCodec.encode(
                                trickEffective.filter { it in knownIds }
                                    .map { TrickTag(it, trickSelected[it].orEmpty()) } +
                                    trickDeselected
                                        .filter { it in trickDetected && it in knownIds }
                                        .map { TrickTag(it, off = true) }
                            )
                        },
                        solutionMethod = solutionMethod.trim(),
                        // Picked chips + free-text field, comma-joined. The default
                        // "Manual Entry" placeholder only survives when nothing else was chosen.
                        sourcePdfName = (selectedSources + sourceName.trim())
                            .filter { it.isNotBlank() && (it != "Manual Entry" || selectedSources.isEmpty()) }
                            .distinct()
                            .joinToString(", ")
                    )
                    onSave(entity, selectedMicroIds.toList())
                    onDismiss()
                }
            ) { Text("સાચવો") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}

/** Starter labels for "how to solve" — the rest comes from known/added options. */
val solutionMethodStarters = listOf(
    "તર્ક દ્વારા",
    "કાઢીનાખવાની રીત",
    "યાદ રાખવાની રીત",
    "ગણતરી",
    "નકશો / આકૃતિ",
    "અનુમાન"
)

/**
 * Horizontal chip picker used by the PYQ editor: known options + a "＋ નવું" chip that
 * reveals a text field for self-added values. `multi` toggles membership in `selected`;
 * single-select replaces the selection.
 */
@Composable
fun EditorChoiceChips(
    label: String,
    options: List<String>,
    selected: Set<String>,
    multi: Boolean,
    display: (String) -> String,
    onToggle: (String) -> Unit,
    onAdd: (String) -> Unit,
    addPlaceholder: String
) {
    var adding by remember { mutableStateOf(false) }
    var newText by remember { mutableStateOf("") }
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = LocalUpscColors.current.textMuted
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { opt ->
                FilterPill(
                    label = display(opt),
                    selected = opt in selected,
                    onClick = { onToggle(opt) },
                    accentColor = LocalUpscColors.current.gold
                )
            }
            FilterPill(
                label = "＋ નવું",
                selected = adding,
                onClick = {
                    adding = !adding
                    newText = ""
                },
                accentColor = LocalUpscColors.current.gold
            )
        }
        if (adding) {
            Spacer(Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newText,
                    onValueChange = { newText = it },
                    label = { Text(addPlaceholder) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    enabled = newText.isNotBlank(),
                    onClick = {
                        val text = newText.trim()
                        onAdd(text)
                        newText = ""
                        adding = false
                    }
                ) { Text("ઉમેરો") }
            }
        }
    }
}

@Composable
fun PyqMoveDialog(
    question: PyqQuestionEntity,
    exams: List<ExamEntity>,
    subjects: List<SubjectEntity>,
    microthemes: List<MicrothemeEntity>,
    linkedMicroIds: List<Long>,
    onDismiss: () -> Unit,
    onConfirmMove: (targetExamId: Long?, targetSubjectId: Long?, moveMicroPair: Pair<Long?, Long>?) -> Unit
) {
    val ext = LocalUpscColors.current
    var targetExamId by remember(question) {
        mutableStateOf(
            question.examId ?: exams.find {
                it.name.equals(question.examName, true) || it.shortCode.equals(question.examCategory, true)
            }?.id
        )
    }
    var targetSubjectId by remember(question) { mutableStateOf(question.subjectId) }
    var targetMicroId by remember(question) { mutableStateOf<Long?>(null) }
    var removeOldMicroLink by remember { mutableStateOf(true) }
    var microQuery by remember { mutableStateOf("") }

    // A question moves only within its own stage: offer that stage's copies.
    val questionIsMains = question.stage == "MAINS"
    val stageSubjects = remember(subjects, questionIsMains) {
        subjects.filter { isMainsSyllabusId(it.id) == questionIsMains }
    }
    val stageMicrothemes = remember(microthemes, questionIsMains) {
        microthemes.filter { isMainsSyllabusId(it.id) == questionIsMains }
    }
    val microCandidates = remember(stageMicrothemes, targetSubjectId, microQuery) {
        stageMicrothemes.filter { m ->
            (targetSubjectId == null || m.subjectId == targetSubjectId) &&
                m.matchesSearch(microQuery)
        }.take(40)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardElevated,
        title = { Text("PYQ ખસેડો / લિંક બદલો", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    question.questionText.take(100),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("૧. પરીક્ષા:", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    exams.forEach { exam ->
                        FilterPill(
                            label = exam.name,
                            selected = targetExamId == exam.id,
                            onClick = { targetExamId = exam.id }
                        )
                    }
                }
                Text("૨. વિષય:", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterPill(
                        label = "કોઈ નહીં",
                        selected = targetSubjectId == null,
                        onClick = { targetSubjectId = null }
                    )
                    stageSubjects.forEach { subj ->
                        FilterPill(
                            label = subj.gujaratiName,
                            selected = targetSubjectId == subj.id,
                            onClick = { targetSubjectId = subj.id }
                        )
                    }
                }
                Text("૩. નવી માઇક્રોથીમ (વૈકલ્પિક):", style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(
                    value = microQuery,
                    onValueChange = { microQuery = it },
                    label = { Text("માઇક્રોથીમ શોધો") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 150.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(microCandidates, key = { it.id }) { m ->
                        val selected = targetMicroId == m.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { targetMicroId = if (selected) null else m.id },
                            color = if (selected) ext.primaryPurple.copy(alpha = 0.25f) else ext.cardSurface,
                            border = BorderStroke(1.dp, if (selected) ext.primaryPurple else ext.cardBorder)
                        ) {
                            Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(m.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                if (selected) Icon(Icons.Default.Check, null, tint = ext.emerald)
                            }
                        }
                    }
                }
                if (targetMicroId != null && linkedMicroIds.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { removeOldMicroLink = !removeOldMicroLink },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = removeOldMicroLink, onCheckedChange = { removeOldMicroLink = it })
                        Text("જૂની માઇક્રોથીમમાંથી હટાવીને ખસેડો", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pair = targetMicroId?.let { toId ->
                        val fromId = if (removeOldMicroLink) linkedMicroIds.firstOrNull() else null
                        fromId to toId
                    }
                    onConfirmMove(targetExamId, targetSubjectId, pair)
                    onDismiss()
                }
            ) { Text("ખસેડો") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}
