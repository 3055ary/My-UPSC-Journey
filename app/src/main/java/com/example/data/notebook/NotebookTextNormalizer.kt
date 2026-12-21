package com.example.data.notebook

import java.text.Normalizer
import java.util.Locale

/**
 * Unicode normalization + FTS query building for Gujarati/Hindi/English.
 * SQLite's unicode61 tokenizer does not normalize Indic combining marks, so
 * both indexing and querying go through [normalize] to keep them consistent.
 */
object NotebookTextNormalizer {

    /** NFC + lowercase + strip zero-width characters. */
    fun normalize(raw: String): String {
        var s = Normalizer.normalize(raw, Normalizer.Form.NFC)
        s = s.replace("\u200B", "")
            .replace("\u200C", "")
            .replace("\u200D", "")
            .replace("\uFEFF", "")
        s = s.lowercase(Locale.ROOT)
        return s.trim()
    }

    /**
     * Builds a safe FTS4 MATCH expression from raw user input.
     * Returns a blank string when nothing searchable remains; callers should
     * fall back to a LIKE query in that case.
     *
     * Each term is quoted (so Gujarati matras / conjuncts stay one token) and
     * the final term gets a `*` for incremental prefix search.
     */
    fun toMatchQuery(userQuery: String): String {
        val cleaned = normalize(userQuery)
            .replace(Regex("[\"*()^{}\\[\\]:{}]+"), " ")
            .trim()
        if (cleaned.isBlank()) return ""
        val terms = cleaned.split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(8)
        if (terms.isEmpty()) return ""
        return terms.mapIndexed { index, term ->
            val escaped = term.replace("\"", "")
            if (escaped.isEmpty()) return@mapIndexed ""
            if (index == terms.lastIndex && escaped.length >= 2) {
                "\"$escaped\"*"
            } else {
                "\"$escaped\""
            }
        }.filter { it.isNotBlank() }.joinToString(" ")
    }

    /** Normalized needle for the LIKE fallback search. */
    fun toLikeNeedle(userQuery: String): String = normalize(userQuery)
}
