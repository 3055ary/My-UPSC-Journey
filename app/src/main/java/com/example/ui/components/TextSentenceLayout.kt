package com.example.ui.components

import com.example.data.tts.GlobalTtsManager

// Compiled once. This runs during composition (remember { layoutSentences(text) }) for every
// question shown, so per-call Regex compilation churned the heap on the main thread.
// Statement markers: "1. ", "12. " — never a digit-dot inside a number
// (lookbehind blocks "1985. " / "Q.1. " / "(1.5)").
private val STATEMENT_MARKER = Regex("(?<![\\d.)])\\d{1,2}\\.\\s+")
private val ASK_LINE_PATTERN = Regex(
    "ઉપર\\s+પૈકી|નીચે\\s+પૈકી|ઉપરોક્ત\\s+પૈકી|Which\\s+of\\s+the\\s+following|Which\\s+of\\s+these",
    RegexOption.IGNORE_CASE
)

/**
 * Display-only line structuring for question / explanation text.
 *
 * Practice, detail and test screens historically rendered a stored
 * one-paragraph PYQ as a single blob. This helper gives statements and the
 * final ask-line their own lines so the copy reads the same everywhere
 * (matching the edit screen). It NEVER mutates stored data — display only —
 * and is idempotent: already-structured text passes through unchanged.
 */
internal fun structureDisplayText(text: String): String {
    if (text.isBlank()) return text
    val stmtMarker = STATEMENT_MARKER
    val askPattern = ASK_LINE_PATTERN
    return text.lineSequence().joinToString("\n") { rawLine ->
        var line = rawLine.trimEnd()
        if (line.isBlank()) return@joinToString line

        val markers = stmtMarker.findAll(line).count()
        val firstMarker = stmtMarker.find(line)
        val afterColon = firstMarker != null && line.substring(0, firstMarker.range.first).contains(':')
        // Split only when this clearly is a statement list: two or more
        // markers on the line, or a single marker right after a lead-in colon.
        if (markers >= 2 || (markers == 1 && afterColon)) {
            line = line.replace(stmtMarker) { m -> "\n" + m.value }
            if (line.startsWith("\n")) line = line.substring(1)
        }

        // The closing ask-line ("ઉપર પૈકી …" / "Which of the following …")
        // gets its own line when it trails the statements on the same line.
        val ask = askPattern.find(line)
        if (ask != null && ask.range.first > 0) {
            val head = line.substring(0, ask.range.first).trimEnd()
            if (head.isNotBlank()) {
                line = "$head\n${line.substring(ask.range.first)}"
            }
        }

        line.lines().joinToString("\n") { it.trimEnd() }
    }
}

/** Sentence fragments plus the display string they sit in and their char ranges. */
internal data class SentenceLayout(
    val sentences: List<String>,
    val display: String,
    val ranges: List<IntRange>
)

/**
 * Maps [GlobalTtsManager.sentencesOf] fragments back onto display text that
 * KEEPS the original line structure (the old UI rejoined them with a single
 * space, flattening every question into one paragraph).
 *
 * [SentenceLayout.display] is always byte-identical to
 * [structureDisplayText] of the input, so callers that hand it to TTS
 * playback (`readFrom`) stay index-aligned with the rendered sentences.
 */
internal fun layoutSentences(text: String): SentenceLayout {
    val structured = structureDisplayText(text)
    val sentences = GlobalTtsManager.sentencesOf(structured)
    if (sentences.isEmpty()) return SentenceLayout(emptyList(), structured, emptyList())

    val display = StringBuilder()
    val ranges = ArrayList<IntRange>(sentences.size)
    var cursor = 0
    for (sentence in sentences) {
        val start = structured.indexOf(sentence, cursor)
        if (start < 0) {
            // Defensive fallback: keep the legacy single-space join for this
            // fragment if the sentence cannot be located (should not happen —
            // sentencesOf only returns substrings of its input).
            if (display.isNotEmpty() && display.last().let { !it.isWhitespace() }) {
                display.append(' ')
            }
            val st = display.length
            display.append(sentence)
            ranges.add(st until display.length)
            continue
        }
        // Re-insert the exact gap (spaces / newlines) the splitter consumed.
        display.append(structured, cursor, start)
        val st = display.length
        display.append(sentence)
        ranges.add(st until display.length)
        cursor = start + sentence.length
    }
    if (cursor < structured.length) {
        display.append(structured, cursor, structured.length)
    }
    return SentenceLayout(sentences, display.toString(), ranges)
}
