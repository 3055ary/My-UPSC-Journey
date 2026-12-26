package com.example.data.pyqimport

/**
 * Rescues questions from an AI answer whose JSON was cut off mid-object.
 *
 * Gemini (and the schema-less direct-API fallback) sometimes stops generating in the middle of
 * the `questions` array — the response ends inside the last object or even inside a string.
 * `org.json` then throws `Unterminated object at character NNN of {"questions": [...]}`, and
 * because that exception carries the whole raw payload it used to abort the entire PDF import
 * and dump the raw JSON into the warnings card.
 *
 * This object rebuilds a *valid* document from the pieces that were actually received:
 *  - `[{...},{...}` (bare array)  ->  `[{...},{...}]`
 *  - `{"…header…","questions":[{...},{...`  ->  `{"…header…","questions":[{...},{...}]}`
 *
 * Only complete objects are kept; a half-written object is dropped. Escaped quotes, `[`/`]`
 * and `{`/`}` inside strings are respected, so option text with brackets cannot confuse it.
 * Pure Kotlin (no org.json) so it is cheap to unit-test.
 */
object PyqJsonSalvage {

    /** A repaired document plus how many complete question objects survived. */
    data class Salvage(val json: String, val keptObjectCount: Int)

    private const val QUESTIONS_KEY = "\"questions\""

    /**
     * Removes ``` fences some models wrap their JSON in — they make `JSONObject(...)` fail for
     * a payload that is otherwise perfectly fine.
     */
    fun stripCodeFences(raw: String): String {
        val text = raw.trim()
        if (!text.contains("```")) return text
        return text.lines()
            .filterNot { it.trim().startsWith("```") }
            .joinToString("\n")
            .trim()
    }

    /**
     * Rebuilds [raw] without its truncated tail.
     *
     * Returns `null` when the payload has no recognizable question container (nothing to
     * repair) — the caller should then keep its original parse error.
     */
    fun repairTruncated(raw: String): Salvage? {
        val text = raw.trim()
        if (text.isEmpty()) return null

        val firstChar = text.firstOrNull { !it.isWhitespace() }
        if (firstChar == '[') {
            val start = text.indexOfFirst { !it.isWhitespace() }
            val elements = scanArray(text, start)
            return Salvage(
                json = "[" + elements.joinToString(",") + "]",
                keptObjectCount = elements.size
            )
        }
        if (firstChar != '{') return null

        val keyIndex = text.indexOf(QUESTIONS_KEY)
        if (keyIndex < 0) return null
        var i = keyIndex + QUESTIONS_KEY.length
        while (i < text.length && text[i].isWhitespace()) i++
        if (i >= text.length || text[i] != ':') return null
        i++
        while (i < text.length && text[i].isWhitespace()) i++
        if (i >= text.length) return null

        val prefix = text.substring(0, keyIndex)

        if (text[i] == '{') {
            // `"questions": { … }` — a single question object.
            val end = findBalancedEnd(text, i) ?: return null
            val only = text.substring(i, end + 1)
            return Salvage(prefix + QUESTIONS_KEY + ":[" + only + "]}", 1)
        }
        if (text[i] != '[') return null

        val elements = scanArray(text, i)
        return Salvage(
            json = prefix + QUESTIONS_KEY + ":[" + elements.joinToString(",") + "]}",
            keptObjectCount = elements.size
        )
    }

    /** Every complete element of the array that starts at [openIndex]; the cut-off tail is skipped. */
    private fun scanArray(text: String, openIndex: Int): List<String> {
        val elements = mutableListOf<String>()
        var i = openIndex + 1
        var depth = 0
        var inString = false
        var escaped = false
        var elementStart = -1

        while (i < text.length) {
            val ch = text[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
                i++
                continue
            }
            when (ch) {
                '"' -> {
                    if (elementStart < 0) elementStart = i
                    inString = true
                }
                '{', '[' -> {
                    if (elementStart < 0) elementStart = i
                    depth++
                }
                '}', ']' -> {
                    if (depth == 0) return elements // this closes the array we are scanning
                    depth--
                    if (depth == 0) {
                        if (elementStart >= 0) elements.add(text.substring(elementStart, i + 1).trim())
                        elementStart = -1
                    }
                }
                ',' -> {
                    if (depth == 0) {
                        if (elementStart >= 0) {
                            elements.add(text.substring(elementStart, i).trim())
                            elementStart = -1
                        }
                    }
                }
                else -> {
                    if (!ch.isWhitespace() && elementStart < 0) elementStart = i
                }
            }
            i++
        }
        // Input ended before the array closed: whatever was still open is dropped.
        return elements
    }

    /** Index of the `}`/`]` that closes the container opened at [openIndex], or `null` if it never closes. */
    private fun findBalancedEnd(text: String, openIndex: Int): Int? {
        var depth = 0
        var inString = false
        var escaped = false
        var i = openIndex
        while (i < text.length) {
            val ch = text[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
                i++
                continue
            }
            when (ch) {
                '"' -> inString = true
                '{', '[' -> depth++
                '}', ']' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
            i++
        }
        return null
    }
}
