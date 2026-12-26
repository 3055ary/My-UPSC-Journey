package com.example.data.mains

import com.example.data.db.PyqQuestionEntity

/** Stage value for Mains questions stored in the PYQ bank (`pyq_questions.stage`). */
const val PYQ_STAGE_MAINS = "MAINS"

private val MAINS_PAPER_CODES = setOf("GS1", "GS2", "GS3", "GS4", "ESSAY")

/**
 * Mains practice view of one PYQ-bank question. Mains questions are stored in
 * the PYQ bank with stage = MAINS; this adapts them for the practice bank,
 * mock test and answer-writing picker. Id is prefixed so it never clashes with
 * a cloud document id.
 */
fun PyqQuestionEntity.toMainsPyqRecord(): MainsPyqRecord {
    val code = paper.uppercase().replace(" ", "")
    return MainsPyqRecord(
        id = "pyq_$id",
        year = examYear.takeIf { it > 0 } ?: 0,
        paperType = code.takeIf { it in MAINS_PAPER_CODES } ?: "GS2",
        topic = topicName.trim(),
        questionText = questionText.trim(),
        source = sourcePdfName.trim().ifBlank { "PYQ બેંક" }
    )
}

/** The Mains questions of a PYQ bank snapshot, newest year first. */
fun List<PyqQuestionEntity>.mainsBankRecords(): List<MainsPyqRecord> =
    asSequence()
        .filter { it.stage == PYQ_STAGE_MAINS && it.questionText.isNotBlank() }
        .map { it.toMainsPyqRecord() }
        .sortedByDescending { it.year }
        .toList()
