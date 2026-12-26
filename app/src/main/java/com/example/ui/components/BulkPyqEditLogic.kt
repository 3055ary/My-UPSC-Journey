package com.example.ui.components

import com.example.data.db.PyqQuestionEntity

/**
 * What a bulk edit does to the question ↔ microtheme links.
 *
 * [KEEP] leaves every question's links exactly as they are, [ADD] unions the picked
 * microthemes into each question, [REPLACE] makes every question carry exactly the picked
 * set (removing links the user did not pick).
 */
enum class BulkMicrothemeMode(val label: String) {
    KEEP("રાખો"),
    ADD("ઉમેરો"),
    REPLACE("બદલો")
}

/**
 * One "apply to the whole selection" instruction.
 *
 * Every property is nullable and `null` means **keep the stored value**, so ticking one field
 * in the dialog can never wipe the other twelve: the manager prints exactly what it changed
 * (see [BulkPyqEditLogic.changedFieldLabels]) before the user confirms.
 */
data class BulkPyqPatch(
    val examName: String? = null,
    val examCategory: String? = null,
    val examId: Long? = null,
    val examYear: Int? = null,
    val subjectId: Long? = null,
    val paper: String? = null,
    val topicName: String? = null,
    val sourcePdfName: String? = null,
    /**
     * Wipe the whole source block, not just the visible "સોર્સ / PDF" box: the printed source
     * book, chapter and page number and a "Source: …" answer-key reference are stored in their
     * own columns, so clearing only [sourcePdfName] left text behind in the question card and
     * made the clear look broken.
     */
    val clearAllSource: Boolean = false,
    val questionType: String? = null,
    val solutionMethod: String? = null,
    val explanation: String? = null,
    val correctOption: String? = null,
    val verificationStatus: String? = null,
    val isBookmarked: Boolean? = null,
    val microthemeMode: BulkMicrothemeMode = BulkMicrothemeMode.KEEP,
    val microthemeIds: List<Long> = emptyList()
) {
    companion object {
        val EMPTY = BulkPyqPatch()
    }
}

/**
 * Pure bulk-edit engine: applies a [BulkPyqPatch] to a stored question and resolves the
 * microtheme links. Kept free of Compose/Room so the "select all → change once → every
 * selected question changes" contract is unit-tested off-device.
 */
object BulkPyqEditLogic {

    /** True when the dialog would not change anything (confirm button stays disabled). */
    fun isNoOp(patch: BulkPyqPatch): Boolean =
        patch.examName == null &&
            patch.examCategory == null &&
            patch.examId == null &&
            patch.examYear == null &&
            patch.subjectId == null &&
            patch.paper == null &&
            patch.topicName == null &&
            patch.sourcePdfName == null &&
            !patch.clearAllSource &&
            patch.questionType == null &&
            patch.solutionMethod == null &&
            patch.explanation == null &&
            patch.correctOption == null &&
            patch.verificationStatus == null &&
            patch.isBookmarked == null &&
            (patch.microthemeMode == BulkMicrothemeMode.KEEP || patch.microthemeIds.isEmpty())

    /**
     * Gujarati labels of the fields this patch will actually change. An empty
     * string (or year 0) is a deliberate *clear*, so its label says so plainly
     * ("ખાલી થશે") instead of pretending the field is being set to a value.
     */
    fun changedFieldLabels(patch: BulkPyqPatch): List<String> = buildList {
        if (patch.examName != null || patch.examCategory != null || patch.examId != null) add("પરીક્ષા")
        if (patch.examYear != null) add(if (patch.examYear == 0) "વર્ષ ખાલી થશે" else "વર્ષ")
        if (patch.subjectId != null) add("વિષય")
        if (patch.paper != null) add(if (patch.paper.isEmpty()) "પેપર ખાલી થશે" else "પેપર")
        if (patch.topicName != null) add(if (patch.topicName.isEmpty()) "ટોપિક ખાલી થશે" else "ટોપિક")
        if (patch.clearAllSource) {
            add("સોર્સ સાવ ખાલી થશે (પુસ્તક • પાનું • સંદર્ભ સહિત)")
        } else if (patch.sourcePdfName != null) {
            add(if (patch.sourcePdfName.isEmpty()) "સોર્સ / PDF ખાલી થશે" else "સોર્સ / PDF")
        }
        if (patch.questionType != null) add("પ્રશ્નનો પ્રકાર")
        if (patch.solutionMethod != null) add("સોલ્વ કરવાની રીત")
        if (patch.explanation != null) add(if (patch.explanation.isEmpty()) "સમજૂતી ખાલી થશે" else "સમજૂતી")
        if (patch.correctOption != null) add("જવાબ")
        if (patch.microthemeMode != BulkMicrothemeMode.KEEP && patch.microthemeIds.isNotEmpty()) {
            add("માઇક્રોથીમ (${patch.microthemeMode.label})")
        }
        if (patch.verificationStatus != null) add("ચકાસણી")
        if (patch.isBookmarked != null) add("બુકમાર્ક")
    }

    /**
     * Returns the question with every set field replaced, untouched fields preserved and
     * contentHash / id / media / history kept exactly as they were.
     */
    fun apply(question: PyqQuestionEntity, patch: BulkPyqPatch): PyqQuestionEntity {
        var updated = question
        if (patch.examName != null) updated = updated.copy(examName = patch.examName)
        if (patch.examCategory != null) updated = updated.copy(examCategory = patch.examCategory)
        // A picked exam always re-points the FK; clearing it (null) is not offered on purpose,
        // so a wrong relation can never be dropped by accident.
        if (patch.examId != null) updated = updated.copy(examId = patch.examId)
        if (patch.examYear != null) updated = updated.copy(examYear = patch.examYear)
        if (patch.subjectId != null) updated = updated.copy(subjectId = patch.subjectId)
        if (patch.paper != null) updated = updated.copy(paper = patch.paper)
        if (patch.topicName != null) updated = updated.copy(topicName = patch.topicName)
        if (patch.clearAllSource) {
            // Every column that can make the "સોર્સ" row non-empty. A real answer-key
            // reference (not just "Source: <label>") is left untouched.
            val keyRef = updated.officialKeyReference.trim()
            val keyRefIsJustSource = keyRef.startsWith("Source:", ignoreCase = true)
            updated = updated.copy(
                sourcePdfName = "",
                sourceBook = "",
                sourceChapter = "",
                sourcePageNumber = 0,
                officialKeyReference = if (keyRefIsJustSource) "" else updated.officialKeyReference
            )
        }
        if (patch.sourcePdfName != null) updated = updated.copy(sourcePdfName = patch.sourcePdfName)
        if (patch.questionType != null) updated = updated.copy(questionType = patch.questionType)
        if (patch.solutionMethod != null) updated = updated.copy(solutionMethod = patch.solutionMethod)
        if (patch.explanation != null) updated = updated.copy(explanation = patch.explanation)
        if (patch.correctOption != null) updated = updated.copy(correctOption = patch.correctOption)
        if (patch.verificationStatus != null) {
            updated = updated.copy(
                verificationStatus = patch.verificationStatus,
                needsReview = patch.verificationStatus != "VERIFIED"
            )
        }
        if (patch.isBookmarked != null) updated = updated.copy(isBookmarked = patch.isBookmarked)
        return updated
    }

    /**
     * The microtheme ids this question must end up with.
     *
     * A mode with nothing picked is treated as [BulkMicrothemeMode.KEEP] — a bulk edit must
     * never silently unlink every microtheme from the whole selection.
     */
    fun microthemeIds(current: List<Long>, patch: BulkPyqPatch): List<Long> = when {
        patch.microthemeMode == BulkMicrothemeMode.KEEP -> current
        patch.microthemeIds.isEmpty() -> current
        patch.microthemeMode == BulkMicrothemeMode.ADD -> (current + patch.microthemeIds).distinct()
        else -> patch.microthemeIds.distinct()
    }

    /**
     * "બધા પસંદ" helper: ids of the questions currently visible under the tab's filters.
     * Selecting what the user can see (instead of the whole bank) is what makes
     * "select all → edit once" safe.
     */
    fun idsOf(questions: List<PyqQuestionEntity>): Set<Long> = questions.mapTo(linkedSetOf()) { it.id }
}
