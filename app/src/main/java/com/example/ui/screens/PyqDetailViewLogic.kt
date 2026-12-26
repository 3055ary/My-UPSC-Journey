package com.example.ui.screens

import com.example.data.db.PyqQuestionEntity

/**
 * Which part of a PYQ record the Master Catalog Manager's PYQ tab should print.
 *
 * The manager already lists every question, but each row is only a two-line preview. This
 * enum lets the user tick exactly the details they want (પ્રશ્ન / વિકલ્પો / જવાબ / સમજૂતી /
 * પેપર / માઇક્રોથીમ / સોર્સ / પ્રશ્નનો પ્રકાર / સોલ્વ કરવાની રીત / …) and then read those fields
 * **in full** for every question that survives the exam + year + subject filters.
 *
 * Declaration order is display order.
 */
enum class PyqDetailField(val label: String) {
    QUESTION("પ્રશ્ન"),
    OPTIONS("વિકલ્પો"),
    ANSWER("જવાબ"),
    EXPLANATION("સમજૂતી"),
    PAPER("પેપર"),
    MICROTHEME("માઇક્રોથીમ"),
    TOPIC("ટોપિક"),
    SOURCE("સોર્સ / PDF"),
    QUESTION_TYPE("પ્રશ્નનો પ્રકાર"),
    SOLUTION_METHOD("સોલ્વ કરવાની રીત"),
    EXAM("પરીક્ષા"),
    YEAR("વર્ષ"),
    SUBJECT("વિષય"),
    STATUS("સ્ટેટસ / બુકમાર્ક");

    companion object {
        /** Shown when a ticked field is genuinely empty, so a gap is visible instead of hidden. */
        const val EMPTY = "—"

        fun fromName(name: String): PyqDetailField? = entries.firstOrNull { it.name == name }
    }
}

/**
 * Pure helpers behind the PYQ detail view: the tick-selection codec, per-field formatting and
 * the widened search. Kept out of the composable so it can be unit-tested without a device.
 */
object PyqDetailViewLogic {

    val ALL_FIELDS: List<PyqDetailField> = PyqDetailField.entries.toList()

    /** Everything ticked by default: open the tab and the whole record is readable at once. */
    val DEFAULT_SELECTION: Set<PyqDetailField> = ALL_FIELDS.toSet()

    /** CSV ⇄ selection, so the choice survives navigation and configuration changes. */
    fun encode(fields: Collection<PyqDetailField>): String =
        ALL_FIELDS.filter { it in fields }.joinToString(",") { it.name }

    fun decode(csv: String): Set<PyqDetailField> =
        csv.split(',')
            .mapNotNull { PyqDetailField.fromName(it.trim()) }
            .toSet()

    fun toggle(fields: Set<PyqDetailField>, field: PyqDetailField): Set<PyqDetailField> =
        if (field in fields) fields - field else fields + field

    fun fieldsToRender(selected: Set<PyqDetailField>): List<PyqDetailField> =
        ALL_FIELDS.filter { it in selected }

    /**
     * The questions whose complete information must be listed because the user ticked them.
     *
     * Returns an empty list when the view is off or nothing is ticked, so the caller can fall
     * back to the normal filtered list; otherwise the result keeps the bank's order and
     * ignores exam/year/subject/search entirely — the ticked set *is* the query.
     */
    fun selectedQuestions(
        all: List<PyqQuestionEntity>,
        selectedIds: Set<Long>,
        enabled: Boolean
    ): List<PyqQuestionEntity> =
        if (!enabled || selectedIds.isEmpty()) emptyList() else all.filter { it.id in selectedIds }

    /**
     * In the selection-info view an empty field picker still means "show everything": ticking a
     * question is a request to read its whole record, not to see a two-line preview.
     */
    fun effectiveFields(
        selected: Set<PyqDetailField>,
        selectionInfoActive: Boolean
    ): Set<PyqDetailField> =
        if (selectionInfoActive && selected.isEmpty()) DEFAULT_SELECTION else selected

    /** The label + full value pair printed for one ticked field. */
    fun valueOf(
        field: PyqDetailField,
        question: PyqQuestionEntity,
        examLabel: String,
        subjectLabel: String,
        microthemeNames: List<String>
    ): String = when (field) {
        PyqDetailField.QUESTION ->
            question.questionText.trim().ifBlank { "[ ફોટો / મીડિયા પ્રશ્ન ]" }
        PyqDetailField.OPTIONS -> optionsText(question)
        PyqDetailField.ANSWER ->
            question.correctOption.trim().ifBlank { PyqDetailField.EMPTY }
        PyqDetailField.EXPLANATION ->
            question.explanation.trim().ifBlank { PyqDetailField.EMPTY }
        PyqDetailField.PAPER ->
            question.paper.trim().ifBlank { PyqDetailField.EMPTY }
        PyqDetailField.MICROTHEME ->
            microthemeNames.filter { it.isNotBlank() }.distinct().joinToString(", ")
                .ifBlank { "લિંક નથી" }
        PyqDetailField.TOPIC ->
            question.topicName.trim().ifBlank { PyqDetailField.EMPTY }
        PyqDetailField.SOURCE -> sourceText(question)
        PyqDetailField.QUESTION_TYPE ->
            PyqAnalysisLogic.questionTypeLabel(question.questionType.trim().ifBlank { "MCQ" })
        PyqDetailField.SOLUTION_METHOD ->
            question.solutionMethod.trim().ifBlank { PyqDetailField.EMPTY }
        PyqDetailField.EXAM ->
            examLabel.trim().ifBlank { question.examCategory.trim().ifBlank { PyqDetailField.EMPTY } }
        PyqDetailField.YEAR ->
            if (question.examYear > 0) question.examYear.toString() else PyqDetailField.EMPTY
        PyqDetailField.SUBJECT ->
            subjectLabel.trim().ifBlank { PyqDetailField.EMPTY }
        PyqDetailField.STATUS -> statusText(question)
    }

    /** "A. text" lines, with a ✓ on the stored answer key. */
    fun optionsText(question: PyqQuestionEntity): String {
        val correct = question.correctOption.trim().uppercase()
        val lines = listOf("A", "B", "C", "D").mapNotNull { letter ->
            val text = when (letter) {
                "A" -> question.optionA
                "B" -> question.optionB
                "C" -> question.optionC
                else -> question.optionD
            }.trim()
            if (text.isBlank()) null
            else "$letter. $text" + if (correct == letter) "  ✅" else ""
        }
        return lines.joinToString("\n").ifBlank { PyqDetailField.EMPTY }
    }

    fun sourceText(question: PyqQuestionEntity): String = buildList {
        question.sourcePdfName.trim().takeIf { it.isNotBlank() }?.let { add(it) }
        question.sourceBook.trim().takeIf { it.isNotBlank() }?.let { add(it) }
        if (question.sourcePageNumber > 0) add("પાનું ${question.sourcePageNumber}")
    }.distinct().joinToString(" • ").ifBlank { PyqDetailField.EMPTY }

    fun statusText(question: PyqQuestionEntity): String = buildList {
        add(
            when (question.verificationStatus) {
                "VERIFIED" -> "વેરિફાઈડ ✓"
                "NEEDS_REVIEW" -> "ચકાસણી જરૂરી"
                else -> "અનવેરિફાઈડ"
            }
        )
        if (question.isBookmarked) add("બુકમાર્ક ★")
        if (question.needsReview) add("રિવ્યૂ ફ્લેગ")
    }.joinToString(" • ")

    /**
     * Search across every detail the user can now see — question, options, answer,
     * explanation, paper, topic, source, question type, solution method — plus the exam,
     * year and subject labels. Blank query matches everything.
     */
    fun matchesSearch(
        question: PyqQuestionEntity,
        query: String,
        examLabel: String,
        subjectLabel: String,
        /** Labels the caller knows but the row does not store: microtheme names, stage, status, attempt. */
        extraLabels: List<String> = emptyList()
    ): Boolean {
        val needle = query.trim()
        if (needle.isBlank()) return true
        val haystacks = listOf(
            question.questionText,
            question.optionA,
            question.optionB,
            question.optionC,
            question.optionD,
            question.extraOptionsJson,
            question.correctOption,
            question.explanation,
            question.statementsJson,
            question.paper,
            question.topicName,
            question.sourcePdfName,
            question.sourceBook,
            question.solutionMethod,
            question.personalNotes,
            question.additionalNotes,
            question.examName,
            question.examCategory,
            question.stage,
            question.verificationStatus,
            if (question.sourcePageNumber > 0) question.sourcePageNumber.toString() else "",
            PyqAnalysisLogic.questionTypeLabel(question.questionType),
            examLabel,
            subjectLabel,
            question.examYear.toString()
        ) + extraLabels
        return haystacks.any { it.contains(needle, ignoreCase = true) }
    }
}
