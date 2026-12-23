package com.example.data.pyqimport

import java.security.MessageDigest

/**
 * Canonical content hash used to dedupe PYQ imports: first 24 hex chars of the
 * SHA-256 of "questionText|optionA|optionB" lowercased with whitespace runs
 * collapsed to single spaces and trimmed.
 *
 * Extracted from AppRepository so tests (notably the bundled-seed removal suite)
 * can recompute hashes without a database or Android context; AppRepository
 * delegates here so every existing call site keeps byte-identical results.
 */
object QuestionHashes {
    fun compute(questionText: String, optionA: String, optionB: String): String {
        val normalized = (questionText + "|" + optionA + "|" + optionB)
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .trim()
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }
}
