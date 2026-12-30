package com.example.ui.screens

import com.example.data.db.LatestQuestionAttemptRow
import com.example.data.db.PyqQuestionEntity
import com.example.data.pyqimport.QuestionSourceExtractor
import org.json.JSONArray

/**
 * "ક્ષેત્ર" selector + full-detail search for the PYQ bank.
 *
 * The list can be narrowed to **one** field of every filtered question (only that field is shown,
 * nothing else), and the search box looks into *all* of a question's details — question, options,
 * answer, explanation, paper, microtheme, source, question type, how to solve it, plus notes and
 * page/metadata — and matches the typed words anywhere inside them.
 *
 * Everything here is pure so it can be unit-tested and so the bank screen can precompute the search
 * text once per question list instead of on every keystroke.
 */
enum class PyqFieldOption(val label: String) {
    ALL("બધું"),
    QUESTION("પ્રશ્ન"),
    OPTIONS("વિકલ્પો"),
    ANSWER("જવાબ"),
    EXPLANATION("સમજૂતી"),
    PAPER("પેપર"),
    MICROTHEME("માઇક્રોથીમ"),
    SOURCE("સોર્સ"),
    QUESTION_TYPE("પ્રશ્નનો પ્રકાર"),
    SOLUTION("સોલ્વ કરવાની રીત");

    val isField: Boolean get() = this != ALL
}

/** Gujarati label for a stored option key, e.g. "A" -> "A". */
internal fun pyqOptionLines(q: PyqQuestionEntity): List<String> {
    val lines = mutableListOf<String>()
    listOf("A" to q.optionA, "B" to q.optionB, "C" to q.optionC, "D" to q.optionD).forEach { (key, text) ->
        if (text.isNotBlank()) lines += "$key) ${text.trim()}"
    }
    extraOptionTexts(q).forEachIndexed { index, text ->
        val key = ('E' + index)
        lines += "$key) $text"
    }
    return lines
}

/** Extra options stored as a JSON array (v5 import field). Never throws. */
internal fun extraOptionTexts(q: PyqQuestionEntity): List<String> {
    if (q.extraOptionsJson.isBlank() || q.extraOptionsJson == "[]") return emptyList()
    return runCatching {
        val arr = JSONArray(q.extraOptionsJson)
        (0 until arr.length()).mapNotNull { idx ->
            arr.optString(idx).trim().takeIf { it.isNotBlank() }
        }
    }.getOrDefault(emptyList())
}

/** Statements stored as a JSON array, de-duplicated against the question text. */
internal fun pyqStatementLines(q: PyqQuestionEntity): List<String> =
    parseExtraStatementsToDisplay(q.questionText, q.statementsJson)

/** The written source of a question (marker text, book/chapter), never the imported file name. */
internal fun pyqSourceText(q: PyqQuestionEntity): String {
    val written = runCatching {
        QuestionSourceExtractor.extractSource(q.questionText, q.explanation)
    }.getOrDefault("")
    return listOf(
        written,
        q.sourceBook,
        q.sourceChapter,
        q.officialKeyReference
    ).map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(" • ")
}

/** Human-readable answer: the official key letter plus the matching option text. */
internal fun pyqAnswerText(q: PyqQuestionEntity): String {
    val key = q.correctOption.trim().uppercase()
    if (key.isBlank()) return ""
    val optionText = when {
        key.startsWith("A") -> q.optionA
        key.startsWith("B") -> q.optionB
        key.startsWith("C") -> q.optionC
        key.startsWith("D") -> q.optionD
        else -> extraOptionTexts(q).getOrNull(key.first() - 'E')
    }
    val clean = optionText?.trim().orEmpty()
    return if (clean.isBlank()) key else "$key) $clean"
}

/** The text shown for one selected field; blank when the question has nothing for it. */
fun pyqFieldValue(
    q: PyqQuestionEntity,
    field: PyqFieldOption,
    microNames: List<String> = emptyList(),
    subjectName: String = ""
): String = when (field) {
    PyqFieldOption.ALL -> ""
    PyqFieldOption.QUESTION -> buildString {
        append(q.questionText.trim())
        pyqStatementLines(q).forEach { statement ->
            if (isNotBlank()) append("\n")
            append(statement)
        }
    }.trim()
    PyqFieldOption.OPTIONS -> pyqOptionLines(q).joinToString("\n")
    PyqFieldOption.ANSWER -> pyqAnswerText(q)
    PyqFieldOption.EXPLANATION -> q.explanation.trim()
    PyqFieldOption.PAPER -> listOf(
        paperNameForQuestion(q),
        if (q.examYear > 0) "${q.examYear}" else "",
        q.examName
    ).map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(" • ")
    PyqFieldOption.MICROTHEME ->
        (microNames + listOf(q.topicName)).map { it.trim() }.filter { it.isNotBlank() }
            .distinct().joinToString(", ")
    PyqFieldOption.SOURCE -> pyqSourceText(q)
    PyqFieldOption.QUESTION_TYPE -> PyqAnalysisLogic.questionTypeLabel(q.questionType)
    PyqFieldOption.SOLUTION -> listOf(q.solutionMethod, q.personalNotes, q.additionalNotes)
        .map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString("\n")
}

/**
 * The filtered questions grouped by their value for one field: one group per distinct
 * detail (blank values form one last group), largest groups first. Tapping a group in the
 * bank shows every question carrying that detail, so the whole group can be selected,
 * bulk-edited or copied at once.
 */
fun pyqFieldGroups(
    questions: List<PyqQuestionEntity>,
    field: PyqFieldOption,
    microNamesByQuestion: (PyqQuestionEntity) -> List<String>,
    subjectNameByQuestion: (PyqQuestionEntity) -> String
): List<Pair<String, List<PyqQuestionEntity>>> {
    if (!field.isField) return emptyList()
    return questions
        .groupBy { q ->
            pyqFieldValue(q, field, microNamesByQuestion(q), subjectNameByQuestion(q)).trim()
        }
        .entries
        .sortedWith(
            compareBy<Map.Entry<String, List<PyqQuestionEntity>>> { it.key.isBlank() }
                .thenByDescending { it.value.size }
                .thenBy { it.key }
        )
        .map { it.key to it.value }
}

/** Per-question search-haystack cap: bounds memory on very large banks without losing search. */
private const val MAX_PYQ_HAYSTACK_CHARS = 8_000

/**
 * Everything the search box must look into, lowercased once so typing stays fast even with
 * thousands of questions.
 */
fun pyqSearchHaystack(
    q: PyqQuestionEntity,
    microNames: List<String> = emptyList(),
    subjectName: String = ""
): String = buildString {
    append(q.questionText).append(' ')
    append(q.optionA).append(' ').append(q.optionB).append(' ')
    append(q.optionC).append(' ').append(q.optionD).append(' ')
    extraOptionTexts(q).forEach { append(it).append(' ') }
    pyqStatementLines(q).forEach { append(it).append(' ') }
    append(pyqAnswerText(q)).append(' ')
    append(q.explanation).append(' ')
    append(q.paper).append(' ').append(paperNameForQuestion(q)).append(' ')
    append(q.examName).append(' ').append(q.examCategory).append(' ')
    if (q.examYear > 0) append(q.examYear).append(' ')
    append(q.topicName).append(' ')
    microNames.forEach { append(it).append(' ') }
    append(subjectName).append(' ')
    append(pyqSourceText(q)).append(' ')
    append(PyqAnalysisLogic.questionTypeLabel(q.questionType)).append(' ')
    append(q.questionType).append(' ')
    append(q.solutionMethod).append(' ')
    append(q.personalNotes).append(' ')
    append(q.additionalNotes).append(' ')
    append(q.originalText).append(' ')
    if (q.sourcePageNumber > 0) append("પૃષ્ઠ ${q.sourcePageNumber} ").append(q.sourcePageNumber).append(' ')
}.lowercase().take(MAX_PYQ_HAYSTACK_CHARS)

/**
 * True when every word typed in [query] appears somewhere in [haystack] (already lowercased).
 * Blank query matches everything; an empty haystack matches nothing but a blank query.
 */
private val PYQ_SEARCH_SPLIT_REGEX = Regex("\\s+")

fun pyqMatchesSearch(haystack: String, query: String): Boolean {
    val words = query.trim().lowercase().split(PYQ_SEARCH_SPLIT_REGEX).filter { it.isNotBlank() }
    if (words.isEmpty()) return true
    return words.all { haystack.contains(it) }
}

/** All filter criteria of the bank screen, in one immutable value. */
data class PyqBankFilter(
    val stage: String,
    val searchQuery: String = "",
    val examId: Long? = null,
    val subjectId: Long = -1L,
    val microthemeId: Long = -1L,
    val year: Int = -1,
    val statusFilter: String = "ALL",
    val sortAscending: Boolean = false
)

/**
 * The bank list: stage + search (all fields) + exam/subject/microtheme/year + status, then sorted
 * by year. [searchIndex] holds the precomputed [pyqSearchHaystack] per question id.
 */
fun filterPyqBank(
    questions: List<PyqQuestionEntity>,
    filter: PyqBankFilter,
    examLabelsById: Map<Long, List<String>>,
    microIdsByQuestion: Map<Long, List<Long>>,
    attemptByQuestion: Map<Long, LatestQuestionAttemptRow>,
    searchIndex: Map<Long, String>
): List<PyqQuestionEntity> {
    val stageSet = setOf(filter.stage)
    val searchWords = filter.searchQuery.trim().lowercase().split(PYQ_SEARCH_SPLIT_REGEX).filter { it.isNotBlank() }
    val list = questions.filter { q ->
        val matchStage = PyqStage.matches(q.stage, stageSet)
        val matchExam = filter.examId == null || q.examId == filter.examId ||
            examLabelsById[filter.examId]?.any { label ->
                label.isNotBlank() && (
                    q.examName.equals(label, true) || q.examCategory.equals(label, true)
                    )
            } == true
        val matchQuery = searchWords.isEmpty() ||
            searchWords.all { searchIndex[q.id].orEmpty().contains(it) }
        // Exact-id matching: a Prelims subject filter never pulls in Mains questions
        // filed under the twin subject (and vice versa) — stages stay separate.
        val matchSubject = filter.subjectId == -1L || q.subjectId == filter.subjectId
        val matchMicro = filter.microthemeId == -1L ||
            (microIdsByQuestion[q.id]?.any { it == filter.microthemeId } == true)
        val matchYear = filter.year == -1 || q.examYear == filter.year
        val attempt = attemptByQuestion[q.id]
        val matchStatus = when (filter.statusFilter) {
            "ATTEMPTED" -> attempt != null
            "UNATTEMPTED" -> attempt == null
            "CORRECT" -> attempt?.isCorrect == true
            "INCORRECT" -> attempt?.isCorrect == false
            "BOOKMARKED" -> q.isBookmarked
            "NEEDS_REVIEW" -> q.needsReview || q.verificationStatus != "VERIFIED"
            "VERIFIED", "UNVERIFIED" -> matchesVerificationFilter(q.verificationStatus, filter.statusFilter)
            "OTHERS" -> isOtherUnlinkedPyq(q, microIdsByQuestion[q.id].orEmpty())
            else -> true
        }
        matchStage && matchExam && matchQuery && matchSubject && matchMicro && matchYear && matchStatus
    }
    return if (filter.sortAscending) list.sortedBy { it.examYear } else list.sortedByDescending { it.examYear }
}
