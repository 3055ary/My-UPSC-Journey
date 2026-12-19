package com.example.data.pyqimport

object OfflineBulkTextCleaner {

    private val pageFooterOrNoisePatterns = listOf(
        Regex("(?i)^\\s*page\\s*\\d+(\\s*(of|/)\\s*\\d+)?\\s*$"),
        Regex("(?i)^\\s*p\\.?\\s*no\\.?\\s*\\d+\\s*$"),
        Regex("^\\s*[-–—]?\\s*\\d{1,4}\\s*[-–—]?\\s*$"),
        Regex("(?i)^\\s*(?:copyright|©|all rights reserved|www\\.|http|t\\.me/|telegram).*$"),
        Regex("^\\s*[_=*~-]{4,}\\s*$")
    )

    private val structuralBoundaryRegex = Regex(
        "^\\s*(?:" +
            "(?:Q\\.?\\s*\\d+|Ques\\.?\\s*\\d+|Question\\s*\\d+|પ્રશ્ન\\s*[\\d૦-૯]+|प्रश्न\\s*[\\d०-९]+|\\d{1,3}[.)]\\s+)" +
            "|\\(?[A-Fa-fકખગઘચ]\\)[\\s.:)]" +
            "|[A-Fa-f][.)]\\s+" +
            "|(?:ક|ખ|ગ|ઘ)[.)]\\s+" +
            "|(?:Statement|Statements|List\\s*-?\\s*I+|Assertion|Reason|Note|Passage|Directions?|Code|વિધાન|સૂચિ|કથન|કારણ|ગદ્યખંડ|નોંધ|सूची|कथन|कारण|परिच्छेद)" +
            "|(?:Correct\\s*Answer|Answer(?:\\s*Key)?|Ans\\.?|Explanation|Solution|Exp\\.?|જવાબ|સમજૂતી|સ્પષ્ટીકરણ|उत्तर|व्याख्या)\\s*[:.\\-–]?" +
            "|(?:I{1,3}|IV|V|VI)\\.\\s+" +
            "|\\d+\\.\\s+" +
            ")",
        RegexOption.IGNORE_CASE
    )

    /**
     * Cleans noisy PDF-copied or pasted bulk text strictly offline without changing meaning or answers.
     * - Normalizes spacing and Indic/ASCII digits
     * - Strips watermark/page-number noise lines and repeated header lines
     * - Splits inline packed options like "(a) X (b) Y (c) Z (d) W"
     * - Joins broken mid-sentence line wraps while keeping options, statements, and answers on clean lines
     */
    fun cleanBulkText(raw: String, additionalRepeatedNoise: Set<String> = emptySet()): String {
        val normalizedNewlines = raw
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace('\u00A0', ' ')
            .replace('\u200B', ' ')
            .replace(Regex("[ \\t]+"), " ")

        val rawLines = normalizedNewlines.lines().map { it.trim() }

        // Detect lines repeated >= 3 times (running headers/footers like coaching academy names)
        val lineFreq = rawLines
            .filter { it.length in 5..80 && !structuralBoundaryRegex.containsMatchIn(it) }
            .groupingBy { it.lowercase() }
            .eachCount()
        val repeatedNoise = (lineFreq.filterValues { it >= 3 }.keys +
            additionalRepeatedNoise.map { it.trim().lowercase() }.filter { it.length >= 5 })
            .toSet()

        val cleanedLines = mutableListOf<String>()
        for (line in rawLines) {
            if (line.isBlank()) {
                if (cleanedLines.lastOrNull()?.isNotEmpty() == true) {
                    cleanedLines.add("")
                }
                continue
            }
            if (line.lowercase() in repeatedNoise) continue
            if (pageFooterOrNoisePatterns.any { it.matches(line) }) continue
            if (PyqOptionAndNoiseSanitizer.isLikelyNoiseOrWatermarkLine(line)) continue

            // Split single-line packed options: "(a) Foo (b) Bar (c) Baz (d) Qux"
            val unpacked = splitInlineOptions(line)
            for (subLine in unpacked.lines()) {
                val trimmed = subLine.trim()
                if (trimmed.isEmpty()) continue
                if (PyqOptionAndNoiseSanitizer.isLikelyNoiseOrWatermarkLine(trimmed)) continue
                val prev = cleanedLines.lastOrNull()
                val isBoundary = structuralBoundaryRegex.containsMatchIn(trimmed)
                val prevEndsComplete = prev == null || prev.isEmpty() ||
                    prev.endsWith(".") || prev.endsWith("?") || prev.endsWith("!") ||
                    prev.endsWith("।") || prev.endsWith(":") || prev.endsWith(";") ||
                    structuralBoundaryRegex.containsMatchIn(prev)

                if (!isBoundary && !prevEndsComplete) {
                    // Join broken sentence wrap
                    val joined = if (prev.endsWith("-")) {
                        prev.dropLast(1) + trimmed
                    } else {
                        "$prev $trimmed"
                    }
                    cleanedLines[cleanedLines.lastIndex] = joined
                } else {
                    cleanedLines.add(trimmed)
                }
            }
        }

        return cleanedLines.joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    fun splitInlineOptions(line: String): String {
        val normLine = line.replace('\u00A0', ' ').replace('\u200B', ' ')
        if (Regex("(?i)^\\s*(?:Correct\\s*Answer|Answer|Ans\\.?|Explanation|Solution|Exp\\.?|સાચો\\s*જવાબ|જવાબ|સમજૂતી|उत्तर|व्याख्या)\\s*[:.\\-–]").containsMatchIn(normLine)) {
            return normLine
        }
        // Matches inline (a)...(b)... or (A)...(b)... (mixed case) or (क)...(ख)... when preceded by whitespace
        val inlineParen = Regex("(?<=[ \\t])\\(([a-fA-Fકખગઘकखगघ])\\)(?:[ \\t]+|(?=[^\\sA-Za-z0-9]))")
        val afterParen = inlineParen.replace(normLine) { m ->
            val before = normLine.substring(0, m.range.first).trimEnd()
            val after = normLine.substring(m.range.last + 1).trimStart()
            // Avoid splitting prose like "Both (a) and (b) are correct"
            val skipBefore = Regex("(?i)(?:\\b(?:and|or|both|neither|either|statement|assertion|reason|article|section|part|clause|option|list)|[,/&]|અને|અથવા|બંને|और|या|दोनों)$")
                .containsMatchIn(before)
            val skipAfter = Regex("(?i)^(?:and|or|is|are|was|were|only\\s*[,.)]|correct|incorrect|true|false)(?:\\s|$)").containsMatchIn(after)
            if (skipBefore || skipAfter) m.value else "\n(${m.groupValues[1]}) "
        }
        // Also split 2+-space/tab separated "B. ...  C. ..." or "b) ...  d) ..."
        val inlineDot = Regex("(?<=[ \\t]{2}|\\t)([A-Fa-fકખગઘकखगघ])[.)][ \\t]+(?=[^\\s])")
        return inlineDot.replace(afterParen) { m -> "\n${m.groupValues[1]}. " }
    }

    fun normalizeIndicDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '૦'..'૯' -> sb.append(('0'.code + (ch.code - '૦'.code)).toChar())
                in '०'..'९' -> sb.append(('0'.code + (ch.code - '०'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
