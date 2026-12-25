package com.example.data.pyqimport

/**
 * Infers the question-type code for PYQs that are already stored in the app (bundled banks
 * and older imports that were saved before the type existed). It reuses the PDF importer's
 * [OfflinePyqParsers.detectQuestionType] so both paths classify the same way.
 */
object QuestionTypeBackfill {
    /** Bump when the detection rules change so every install re-runs the backfill once. */
    const val VERSION = 1

    /** Stored values that mean "no type chosen yet". Only these rows are reclassified. */
    val UNCLASSIFIED_CODES: Set<String> = setOf("", "MCQ", OfflineQuestionType.STANDARD_MCQ.code)

    /**
     * Returns the inferred type code, or null when the row must keep what it has: either a
     * type is already set (DIAGRAM_BASED, a user's choice, …) or the question still reads as
     * a plain MCQ (the stored value is left alone rather than rewritten).
     */
    fun inferCode(
        storedType: String,
        questionText: String,
        optionA: String,
        optionB: String,
        optionC: String,
        optionD: String
    ): String? {
        if (storedType.trim() !in UNCLASSIFIED_CODES) return null
        val inferred = OfflinePyqParsers.detectQuestionType(
            stem = questionText,
            statements = OfflinePyqParsers.extractStatementsFromStem(questionText),
            options = mapOf("A" to optionA, "B" to optionB, "C" to optionC, "D" to optionD),
            // Language is not a question shape: pass "" so the MULTILINGUAL fallback is skipped.
            detectedLanguage = ""
        )
        return inferred.code.takeIf { inferred != OfflineQuestionType.STANDARD_MCQ }
    }
}
