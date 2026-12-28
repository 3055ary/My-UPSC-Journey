package com.example.data.pyqimport

/**
 * Infers the question-type code for PYQs that are already stored in the app (bundled banks
 * and older imports that were saved before the type existed). It reuses the PDF importer's
 * [OfflinePyqParsers.detectQuestionType] so both paths classify the same way.
 *
 * The taxonomy is the 13 MCQ types of the "UPSC Prelims MCQ Types (2020–2025)" reference
 * PDF, applied to every Prelims question of every exam in the app. A stored value that is
 * already one of the 13 codes is kept as-is (a user's explicit choice or an earlier
 * classification in the same system); every other value — blank, the legacy "MCQ" default,
 * the old type codes — is replaced with the type the question's structure reads as. Because
 * the fallback of [OfflinePyqParsers.detectQuestionType] is
 * [OfflineQuestionType.DIRECT_SINGLE_STATEMENT], a row is never returned untyped: no Prelims
 * question is left without one of the 13 types.
 */
object QuestionTypeBackfill {
    /** Bump when the detection rules change so every install re-runs the backfill once. */
    const val VERSION = 2

    /** Every code of the current 13-type taxonomy. */
    val TYPE_CODES: Set<String> = OfflineQuestionType.entries.mapTo(mutableSetOf()) { it.code }

    /**
     * Returns the inferred type code, or null when the row must keep what it has: the stored
     * type is already one of the 13 PDF-taxonomy codes.
     */
    fun inferCode(
        storedType: String,
        questionText: String,
        optionA: String,
        optionB: String,
        optionC: String,
        optionD: String
    ): String? {
        if (storedType.trim() in TYPE_CODES) return null
        val inferred = OfflinePyqParsers.detectQuestionType(
            stem = questionText,
            statements = OfflinePyqParsers.extractStatementsFromStem(questionText),
            options = mapOf("A" to optionA, "B" to optionB, "C" to optionC, "D" to optionD),
            // Language is not a question shape: pass "" so no language-based branch can fire.
            detectedLanguage = ""
        )
        return inferred.code
    }
}
