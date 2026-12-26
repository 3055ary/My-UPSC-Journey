package com.example.data.pyqimport

/**
 * Finds answer keys printed apart from the questions (e.g. a key table at the end of a
 * paper: "1. (b)  2. (c)  3. (a) ...") in the digital text of the whole PDF, and fills the
 * `correctOption` of extracted questions that the AI could not read on their own page.
 *
 * Conservative by design: a line counts as a key line only when it packs three or more
 * "number + letter" entries (or one entry next to an answer keyword); a question number that
 * maps to two different letters is dropped rather than guessed.
 */
internal object VerbatimAnswerKeys {

    private val entry = Regex("""(?<![\p{L}\w.])(\d{1,3})\s*[.):\-–]\s*\(?([A-Ea-e])\)?(?![\p{L}\w])""")
    private val keyword = Regex("""(?i)answer|answers|key|જવાબ|કુંજી|उत्तर|कुंजी""")

    fun normalizeNumber(raw: String): String =
        raw.trim().trimStart('0').ifEmpty { "0" }

    fun scan(text: String): Map<String, String> {
        if (text.isBlank()) return emptyMap()
        val normalized = OfflineBulkTextCleaner.normalizeIndicDigits(text)
        val votes = mutableMapOf<String, MutableSet<String>>()
        for (line in normalized.lines()) {
            val hits = entry.findAll(line).toList()
            if (hits.isEmpty()) continue
            val qualifies = hits.size >= 3 || (line.length <= 60 && keyword.containsMatchIn(line))
            if (!qualifies) continue
            for (hit in hits) {
                val letter = hit.groupValues[2].uppercase()
                if (letter !in setOf("A", "B", "C", "D")) continue
                votes.getOrPut(normalizeNumber(hit.groupValues[1])) { mutableSetOf() }.add(letter)
            }
        }
        return votes.filterValues { it.size == 1 }.mapValues { it.value.first() }
    }

    fun applyTo(drafts: List<OfflinePyqDraft>, keys: Map<String, String>): List<OfflinePyqDraft> {
        if (keys.isEmpty()) return drafts
        return drafts.map { d ->
            if (d.correctOption.isNotBlank()) return@map d
            val letter = keys[normalizeNumber(d.questionNumber)] ?: return@map d
            d.copy(correctOption = letter)
        }
    }
}
