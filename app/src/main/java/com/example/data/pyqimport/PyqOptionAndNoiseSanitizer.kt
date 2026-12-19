package com.example.data.pyqimport

import com.example.data.db.PyqQuestionEntity

data class SanitizedOptionSet(
    val questionText: String,
    val optionA: String,
    val optionB: String,
    val optionC: String,
    val optionD: String,
    val extraOptions: List<ExtraOptionItem>,
    val optionsSplit: Boolean,
    val watermarkCleaned: Boolean,
    val duplicateQuestionNumberCleaned: Boolean
) {
    val changed: Boolean
        get() = optionsSplit || watermarkCleaned || duplicateQuestionNumberCleaned
}

data class PyqSanitizeReport(
    val scannedCount: Int = 0,
    val repairedCount: Int = 0,
    val optionsSplitCount: Int = 0,
    val watermarkCleanedCount: Int = 0,
    val repeatedNoiseLinesDetected: List<String> = emptyList()
)

object PyqOptionAndNoiseSanitizer {

    private val indicToLatinOption = mapOf(
        'ક' to "A", 'ખ' to "B", 'ગ' to "C", 'ઘ' to "D", 'ચ' to "E", 'છ' to "F",
        'क' to "A", 'ख' to "B", 'ग' to "C", 'घ' to "D", 'च' to "E", 'छ' to "F"
    )

    private val optionOrder = mapOf(
        "A" to 0, "B" to 1, "C" to 2, "D" to 3, "E" to 4, "F" to 5
    )

    private val standalonePagePatterns = listOf(
        Regex("(?i)^\\s*(?:page|pg\\.?|p\\.?\\s*no\\.?)\\s*\\d{1,4}(?:\\s*(?:of|/)\\s*\\d{1,4})?\\s*$"),
        Regex("^\\s*[-–—|•·]*\\s*\\d{1,4}\\s*[-–—|•·]*\\s*$"),
        Regex("^\\s*\\d{1,4}\\s*\\)\\s*$"),
        Regex("^\\s*\\[\\s*\\d{1,4}\\s*\\]\\s*$"),
        Regex("^\\s*[_=*~-]{4,}\\s*$")
    )

    private val strongWatermarkLinePatterns = listOf(
        Regex("(?i)^\\s*(?:copyright|©|®|all\\s+rights\\s+reserved|disclaimer|printed\\s+(?:at|by)|published\\s+by).*$"),
        Regex("(?i)^\\s*(?:https?://|www\\.|t\\.me/|telegram|whatsapp|youtube|instagram|facebook|twitter|join\\s+(?:us\\s+on|our\\s+telegram|telegram)|subscribe\\s+(?:to|now|for)|follow\\s+us|download\\s+(?:the\\s+)?app|scan\\s+qr).*$"),
        Regex("(?i)^\\s*@[a-z0-9_.-]{4,}\\s*$"),
        // Specific coaching / publication watermarks (standalone line)
        Regex("(?i)^\\s*study\\s+ias\\s+with\\s+.{2,80}$"),
        Regex("(?i)^\\s*study\\s+ias\\s*(?:\\(.*\\)|official|channel|academy|notes|pdf)?\\s*$"),
        Regex("(?i)^\\s*knowledge\\s+india\\s+publication(?:s)?(?:\\s*\\([^)]{0,16}\\))?.*$"),
        Regex("(?i)^\\s*(?:pw\\s*)?only\\s*ias(?:\\s+(?:official|editorial|notes|pdf|test|channel|academy|by\\s+pw))?.*$"),
        Regex("(?i)^\\s*(?:vision|drishti|forum|vajiram(?:\\s*&\\s*ravi)?|insights?|shankar|dhyeya|sanskriti|rau'?s|lukmaan|plutus|gs\\s*score|next|kautilya|chahal|chronicle|ghatna\\s*chakra|youth\\s*competition|yct|arihant|disha|kiran|pinnacle|studyiq|unacademy|byju'?s|testbook|adda\\s*247|utkarsh|world\\s*inbox|web\\s*sankul|yuva\\s*upanishad|liberty\\s*career|ice\\s*rajkot|gyan\\s*live|kiswa|bharat\\s*academy|sankalp|mission\\s*ias|target\\s*ias|crack\\s*upsc|upsc\\s*guide)\\s*(?:ias|academy|institute|coaching|classes|publications?|books?|editorial|notes|official|channel|app|pdf|exam\\s*prep|test\\s*series|\\([^)]{0,16}\\))\\s*(?:[-–—|•].*)?$"),
        // Generic "<Brand> Publication(s) (XX)" footer line (2..6 title/ascii words ending in Publication/Publications)
        Regex("^[A-Za-z][A-Za-z0-9&.'-]{1,24}(?:\\s+[A-Za-z0-9&.'-]{1,24}){1,5}\\s+Publications?(?:\\s*\\([A-Za-z0-9]{1,8}\\))?\\s*$"),
        // Generic "Join/Follow/Visit ... Telegram/YouTube/PDF"
        Regex("(?i)^.*\\b(?:t\\.me/[a-z0-9_]+|telegram\\s+channel|youtube\\s+channel|free\\s+pdf\\s+download|for\\s+more\\s+free\\s+notes|visit\\s+our\\s+website|call\\s*[:+-]?\\s*\\+?91[-\\s]?[6-9]\\d{9})\\b.*$")
    )

    // Inline watermark snippets that may be glued to the end of an option or question line without a newline
    private val inlineWatermarkTrailingPatterns = listOf(
        Regex("(?i)\\s+study\\s+ias\\s+with\\s+[a-z][a-z .'-]{2,60}(?:\\s+knowledge\\s+india\\s+publication(?:s)?(?:\\s*\\([^)]{0,12}\\))?)?\\s*$"),
        Regex("(?i)\\s+knowledge\\s+india\\s+publication(?:s)?(?:\\s*\\([^)]{0,12}\\))?\\s*$"),
        Regex("(?i)\\s+(?:t\\.me/\\S+|https?://\\S+|www\\.\\S+)\\s*$"),
        Regex("(?i)\\s+(?:telegram|youtube|whatsapp)\\s*[:\\-]\\s*\\S+\\s*$"),
        Regex("(?i)\\s+(?:©|copyright)\\s*\\d{0,4}[^\\n]{0,60}$"),
        Regex("(?i)\\s+join\\s+(?:our\\s+)?telegram\\b[^\\n]{0,60}$"),
        Regex("(?i)\\s+(?:vision|drishti|forum|vajiram|insights|shankar|dhyeya|sanskriti|rau'?s|gs\\s*score|pw\\s*onlyias|onlyias|studyiq|unacademy|testbook|ghatna\\s*chakra|world\\s*inbox|web\\s*sankul|yuva\\s*upanishad)\\s+(?:ias|academy|publication(?:s)?|notes|pdf|official|test\\s*series)(?:\\s*\\([^)]{0,12}\\))?\\s*$")
    )

    // Strong footer line combined check used for PDF trailing page marker like "केवल दो 61)\nStudy IAS..."
    private val trailingBarePageParenRegex = Regex("\\s+(\\d{1,3})\\)\\s*$")

    private val protectedLegalOrCitationBeforeNumber = Regex(
        "(?i)(?:article|section|act|schedule|amendment|part|chapter|clause|rule|order|para|fig|figure|table|list|statement|assertion|reason|year|in|of|from|to|since|until|before|after|approx|circa|no|num|number|q|ques|question|अनुच्छेद|धारा|अधिनियम|भाग|અનુચ્છેદ|કલમ|ધારા|વર્ષ)\\s*$"
    )

    private val connectorWordBeforeOption = Regex(
        "(?i)(?:\\b(?:and|or|both|neither|either|not|only|with|statement|statements|assertion|reason|option|options|list|column|group|pair|pairs|article|section|part|clause|subsection|vitamin|type|para|figure|class|category|schedule|amendment|annexure|appendix|note|of|in|for|by|to|from|as|vs|versus)\\s+|[,/&]|(?:^|\\s)(?:અને|અથવા|બંને|કથન|વિધાન|વિકલ્પ|કારણ|સૂચિ|और|या|दोनों|कथन|कारण|विकल्प|सूची)\\s+)$"
    )

    private val connectorOrVerbAfterOption = Regex(
        "(?i)^(?:(?:and|or|is|are|was|were|be|been|has|have|had|will|would|shall|should|can|could|may|might|correct|incorrect|true|false|alone|together|respectively|vs\\.?|versus)\\b|only\\s*[,.)]|(?:અને|અથવા|છે|હતા|હતી|और|या|है|हैं|था|थी)(?:\\s|$|[,.।]))"
    )

    private val structuralKeepLinePatterns = Regex(
        "(?i)^\\s*(?:" +
            "(?:Q\\.?\\s*\\d+|Ques\\.?\\s*\\d+|Question\\s*\\d+|પ્રશ્ન\\s*[\\d૦-૯]+|प्रश्न\\s*[\\d०-९]+|\\d{1,3}[.)]\\s+)" +
            "|\\(?[A-Fa-fકખગઘकखगघ]\\)[\\s.:)]" +
            "|[A-Fa-fકખગઘकखगघ][.)]\\s+" +
            "|(?:consider the following|which of the following|how many of the above|select the correct|matching|list\\s*-?\\s*i+|statement|assertion|reason|code|directions?|passage|answer|ans\\.?|explanation|solution|correct\\s+answer|note\\s*:|नीचेना|નીચેના|વિધાન|निम्नलिखित|कथन|उपर्युक्त|कूट|सूची|केवल\\s+|सभी\\s+|कोई\\s+भी\\s+नहीं|only\\s+(?:one|two|three|four)|all\\s+(?:three|four)|none|both\\s+1|neither\\s+1)" +
            ")"
    )

    private val duplicateLeadingNumberBlockRegex = Regex(
        "^\\s*\\(([\\d૦-૯०-९]{1,4})\\)\\s*\\n\\s*\\1[.)]\\s+"
    )

    private val questionEmbeddedOptionsStartRegex = Regex(
        "(?m)^\\s*(?:\\(([aAકक])\\)|([aAકक])[.)])\\s*\\S"
    )

    fun mapOptionKey(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        val first = t[0]
        return indicToLatinOption[first] ?: t.uppercase().takeIf { it in optionOrder.keys }.orEmpty()
    }

    fun isStandalonePageNoiseLine(line: String): Boolean {
        val t = line.trim()
        if (t.isEmpty()) return false
        return standalonePagePatterns.any { it.matches(t) }
    }

    fun isLikelyNoiseOrWatermarkLine(line: String): Boolean {
        val t = line.trim()
        if (t.isEmpty()) return false
        if (isStandalonePageNoiseLine(t)) return true
        // Never strip genuine UPSC question/instruction/option lines
        if (structuralKeepLinePatterns.containsMatchIn(t)) return false
        return strongWatermarkLinePatterns.any { it.matches(t) }
    }

    /**
     * Detects running headers/footers/watermarks repeated across >= 3 distinct pages/blocks
     * while protecting genuine UPSC structural wording and generic short option phrases.
     */
    fun detectRepeatedNoiseLines(blocks: List<String>, minOccurrences: Int = 3): Set<String> {
        if (blocks.size < minOccurrences) return emptySet()
        val counts = mutableMapOf<String, Int>()
        for (block in blocks) {
            val seenInBlock = mutableSetOf<String>()
            for (rawLine in block.lines()) {
                val line = rawLine.trim().replace(Regex("[ \\t\\u00A0]+"), " ")
                if (line.length !in 6..120) continue
                if (line.endsWith("?") || line.endsWith("।") || line.endsWith(":")) continue
                if (structuralKeepLinePatterns.containsMatchIn(line)) continue
                val key = line.lowercase()
                if (seenInBlock.add(key)) {
                    counts[key] = (counts[key] ?: 0) + 1
                }
            }
        }
        val threshold = minOccurrences.coerceAtLeast(3)
        return counts.filterValues { it >= threshold }.keys
    }

    /**
     * Detects strong coaching/publisher lines repeated inside option/question/explanation fields
     * across an existing Room DB question set (conservative: only lines matching watermark/promo/brand
     * clues or non-content lines repeating in option overflow lines).
     */
    fun detectDbWatermarkLines(questions: List<PyqQuestionEntity>): Set<String> {
        val optionOverflowCounts = mutableMapOf<String, Int>()
        for (q in questions) {
            val seenInQ = mutableSetOf<String>()
            val optFields = listOf(q.optionA, q.optionB, q.optionC, q.optionD)
            for (opt in optFields) {
                val lines = opt.lines().map { it.trim().replace(Regex("[ \\t\\u00A0]+"), " ") }.filter { it.isNotEmpty() }
                if (lines.size < 2) continue
                for (overflow in lines.drop(1)) {
                    if (overflow.length !in 8..110) continue
                    if (structuralKeepLinePatterns.containsMatchIn(overflow)) continue
                    if (overflow.endsWith("?")) continue
                    // Only flag non-option lines inside multi-line option overflow if they look non-academic or repeat widely
                    val key = overflow.lowercase()
                    if (seenInQ.add(key)) {
                        optionOverflowCounts[key] = (optionOverflowCounts[key] ?: 0) + 1
                    }
                }
            }
        }
        return optionOverflowCounts.filter { (key, count) ->
            count >= 3 || (count >= 2 && isLikelyNoiseOrWatermarkLine(key))
        }.keys
    }

    fun cleanNoiseFromText(
        raw: String,
        extraNoiseLines: Set<String> = emptySet(),
        customNoisePhrases: List<String> = emptyList(),
        stripTrailingBarePageParen: Boolean = true,
        protectPureDigitValue: Boolean = false
    ): Pair<String, Boolean> {
        if (raw.isBlank()) return raw to false
        val normalized = raw
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace('\u00A0', ' ')
            .replace('\u200B', ' ')
            .trim()
        // Fix B: a pure-digit single-line OPTION value (e.g. "15", "45") is a genuine
        // answer choice, not a standalone page marker - never strip it in option context.
        if (protectPureDigitValue && standalonePagePatterns[1].matches(normalized)) {
            return normalized to false
        }
        val extraLower = extraNoiseLines.map { it.trim().lowercase() }.filter { it.length >= 6 }.toSet()
        val customClean = customNoisePhrases.map { it.trim() }.filter { it.length >= 3 }

        val kept = mutableListOf<String>()
        var changed = false
        for (origLine in normalized.lines()) {
            var line = origLine.replace(Regex("[ \\t]+"), " ").trim()
            if (line.isEmpty()) {
                if (kept.lastOrNull()?.isNotEmpty() == true) kept.add("")
                continue
            }

            // Custom user-supplied noise removal
            for (phrase in customClean) {
                if (line.contains(phrase, ignoreCase = true)) {
                    line = line.replace(Regex(Regex.escape(phrase), RegexOption.IGNORE_CASE), " ")
                        .replace(Regex("[ \\t]+"), " ")
                        .trim()
                    changed = true
                }
            }
            if (line.isEmpty()) continue

            val low = line.lowercase()
            val protectedDigitLine = protectPureDigitValue && standalonePagePatterns[1].matches(line)
            if (low in extraLower || (isLikelyNoiseOrWatermarkLine(line) && !protectedDigitLine)) {
                changed = true
                // If the previous kept line ends with a bare page marker like "केवल दो 61)", strip "61)" now!
                if (kept.isNotEmpty()) {
                    val prev = kept.last()
                    val m = trailingBarePageParenRegex.find(prev)
                    if (m != null) {
                        val before = prev.substring(0, m.range.first)
                        val num = m.groupValues[1].toIntOrNull() ?: 0
                        if (num in 1..999 &&
                            before.isNotBlank() &&
                            !protectedLegalOrCitationBeforeNumber.containsMatchIn(before + " ")
                        ) {
                            kept[kept.lastIndex] = before.trimEnd()
                        }
                    }
                }
                continue
            }

            // Check inline trailing watermark snippets on the same line
            var updatedLine = line
            for (pattern in inlineWatermarkTrailingPatterns) {
                val stripped = pattern.replace(updatedLine, "").trim()
                if (stripped != updatedLine && stripped.isNotEmpty()) {
                    updatedLine = stripped
                    changed = true
                }
            }
            val protectedUpdatedDigit = protectPureDigitValue && standalonePagePatterns[1].matches(updatedLine)
            if (updatedLine.lowercase() in extraLower ||
                (isLikelyNoiseOrWatermarkLine(updatedLine) && !protectedUpdatedDigit)
            ) {
                changed = true
                continue
            }
            kept.add(updatedLine)
        }

        // Remove blank trailing lines
        while (kept.isNotEmpty() && kept.last().isBlank()) kept.removeAt(kept.lastIndex)
        while (kept.isNotEmpty() && kept.first().isBlank()) kept.removeAt(0)

        var out = kept.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()

        // Strip trailing bare page number paren like "केवल दो 61)" when isolated at end of option/text
        if (stripTrailingBarePageParen && out.isNotBlank()) {
            val m = trailingBarePageParenRegex.find(out)
            if (m != null) {
                val before = out.substring(0, m.range.first)
                val num = m.groupValues[1].toIntOrNull() ?: 0
                if (num in 1..999 &&
                    before.trim().isNotEmpty() &&
                    !before.trim().endsWith("(") &&
                    !protectedLegalOrCitationBeforeNumber.containsMatchIn(before + " ") &&
                    !(num >= 1900 && num <= 2099) &&
                    // Only strip when preceded by non-digit word or punctuation (avoids "1 and 2)" or "only 1)")
                    !Regex("(?:\\b\\d|only\\s*$|केवल\\s*$)", RegexOption.IGNORE_CASE).containsMatchIn(before.trim())
                ) {
                    out = before.trimEnd()
                    changed = true
                }
            }
        }

        val normOriginal = raw.trim()
        return out to (changed || (out != normOriginal && out != normalized))
    }

    /**
     * Splits inline side-by-side options inside a single text chunk (e.g.
     * "केवल एक (b) केवल दो" or "(A) X (b) Y (C) Z (d) W").
     * Only splits when markers are strictly ascending after `baseKey` and not inside prose connectors.
     */
    private fun extractOptionSplits(
        baseKey: String,
        rawText: String,
        occupiedKeys: Set<String>
    ): List<Pair<String, String>> {
        val text = rawText
            .replace('\u00A0', ' ')
            .replace('\u200B', ' ')
            .trim()
        if (text.isEmpty()) return emptyList()

        // Strip redundant leading marker matching baseKey (e.g., "(A) केवल एक" -> "केवल एक")
        val cleanedStart = stripLeadingOptionMarker(baseKey, text)
        val baseOrder = optionOrder[baseKey] ?: return listOf(baseKey to cleanedStart)

        // Candidate marker: either "(b)"/"(B)"/"(ખ)" OR 2+-space/newline separated "b)"/"B."
        val markerRegex = Regex(
            "(?:(?:^|[ \\t\\n]+)(\\(([a-fA-Fકખગઘकखगघ])\\))(?:[ \\t]+|(?=[^\\sA-Za-z0-9])))|(?:(?:^|[ \\t]{2,}|\\n)(([A-Fa-fકખગઘकखगघ])[.)])[ \\t]+)"
        )
        val validSplits = mutableListOf<Triple<Int, Int, String>>() // matchStart, contentStart, key
        var lastOrder = baseOrder

        for (m in markerRegex.findAll(cleanedStart)) {
            val rawLetter = m.groupValues[2].ifBlank { m.groupValues[4] }
            val key = mapOptionKey(rawLetter)
            val ord = optionOrder[key] ?: continue
            if (ord <= lastOrder) continue
            // If that target slot is already filled with non-empty text, do NOT split into it!
            if (key in occupiedKeys) continue

            val markerTokenStart = (m.groups[1] ?: m.groups[3])?.range?.first ?: m.range.first
            val prefix = cleanedStart.substring(0, markerTokenStart)
            if (prefix.isBlank()) continue
            // Avoid splitting prose like "Both (a) and (b) are correct" or "Article 21 (b)"
            if (connectorWordBeforeOption.containsMatchIn(prefix)) continue
            val contentStart = m.range.last + 1
            val after = cleanedStart.substring(contentStart).trimStart()
            if (after.isEmpty()) continue
            if (connectorOrVerbAfterOption.containsMatchIn(after)) continue
            // For lowercase single-letter parenthesized markers right after a digit/letter without spaces, skip
            val prevChar = cleanedStart.getOrNull(markerTokenStart - 1)
            if (prevChar != null && !prevChar.isWhitespace() && prevChar != ':' && prevChar != ';' && prevChar != '।' && prevChar != '.') continue

            validSplits.add(Triple(markerTokenStart, contentStart, key))
            lastOrder = ord
        }

        if (validSplits.isEmpty()) {
            return listOf(baseKey to cleanedStart)
        }

        val out = mutableListOf<Pair<String, String>>()
        val firstEnd = validSplits.first().first
        out.add(baseKey to cleanedStart.substring(0, firstEnd).trim())
        for (i in validSplits.indices) {
            val (_, cStart, key) = validSplits[i]
            val cEnd = if (i + 1 < validSplits.size) validSplits[i + 1].first else cleanedStart.length
            val chunk = cleanedStart.substring(cStart, cEnd).trim()
            if (chunk.isNotEmpty()) out.add(key to chunk)
        }
        return out
    }

    private fun stripLeadingOptionMarker(key: String, text: String): String {
        val indicPattern = when (key) {
            "A" -> "A|a|ક|क"
            "B" -> "B|b|ખ|ख"
            "C" -> "C|c|ગ|ग"
            "D" -> "D|d|ઘ|घ"
            "E" -> "E|e|ચ|च"
            "F" -> "F|f|છ|छ"
            else -> Regex.escape(key)
        }
        val leadRegex = Regex("^\\s*(?:\\((?:$indicPattern)\\)|(?:$indicPattern)[.)])\\s+")
        val stripped = leadRegex.replace(text, "").trim()
        return stripped.ifEmpty { text }
    }

    private fun tryRescueOptionsFromQuestionStem(
        stem: String
    ): Pair<String, Map<String, String>>? {
        val m = questionEmbeddedOptionsStartRegex.find(stem) ?: return null
        val before = stem.substring(0, m.range.first).trim()
        val optBlock = stem.substring(m.range.first).trim()
        if (before.length < 8) return null
        val unpacked = optBlock.lines().joinToString("\n") { OfflineBulkTextCleaner.splitInlineOptions(it) }
        val optLineRegex = Regex("^\\s*(?:\\(([A-Fa-fકખગઘकखगघ])\\)|([A-Fa-fકખગઘकखगघ])[.)])\\s*(.*)$")
        val map = linkedMapOf<String, String>()
        var currentKey = ""
        for (line in unpacked.lines()) {
            val t = line.trim()
            if (t.isEmpty()) continue
            val om = optLineRegex.find(t)
            if (om != null) {
                val key = mapOptionKey(om.groupValues[1].ifBlank { om.groupValues[2] })
                if (key.isNotBlank()) {
                    currentKey = key
                    map[key] = om.groupValues[3].trim()
                    continue
                }
            }
            if (currentKey.isNotBlank()) {
                map[currentKey] = "${map[currentKey].orEmpty()} $t".trim()
            } else {
                return null
            }
        }
        return if (map.size >= 3 && "A" in map && "B" in map) before to map else null
    }

    /**
     * Full conservative sanitizer for question stem + options A..F.
     * - Strips explicit coaching/publication watermarks, URLs/telegram promos, and bare trailing page markers
     * - Splits merged side-by-side options (e.g. "(A) X (b) Y 61)\nWatermark", "(C) Z (d) W") into separate A/B/C/D
     * - Deduplicates exact repeated leading question number like "(174)\n174. ..."
     * - Never fabricates options or alters legitimate exam content
     */
    fun sanitize(
        questionText: String,
        optionA: String,
        optionB: String,
        optionC: String,
        optionD: String,
        extraOptions: List<ExtraOptionItem> = emptyList(),
        extraNoiseLines: Set<String> = emptySet(),
        customNoisePhrases: List<String> = emptyList()
    ): SanitizedOptionSet {
        var watermarkCleaned = false
        var dupNumCleaned = false

        // 1. Clean questionText watermarks & exact duplicate leading "(174)\n174. ..."
        val (cleanQ0, qNoiseChanged) = cleanNoiseFromText(
            raw = questionText,
            extraNoiseLines = extraNoiseLines,
            customNoisePhrases = customNoisePhrases,
            stripTrailingBarePageParen = false
        )
        if (qNoiseChanged) watermarkCleaned = true

        var cleanQ = cleanQ0
        val dupM = duplicateLeadingNumberBlockRegex.find(cleanQ)
        if (dupM != null) {
            val num = dupM.groupValues[1]
            cleanQ = "$num. " + cleanQ.substring(dupM.range.last + 1).trimStart()
            dupNumCleaned = true
        }

        // 2. Clean raw options first so watermarks/page numbers don't attach to split chunks
        val rawMap = linkedMapOf(
            "A" to optionA,
            "B" to optionB,
            "C" to optionC,
            "D" to optionD
        )
        val extraMap = linkedMapOf<String, String>()
        for (ex in extraOptions) {
            val k = mapOptionKey(ex.label)
            if (k.isNotBlank() && ex.text.isNotBlank()) {
                extraMap[k] = ex.text
            }
        }

        val preCleaned = linkedMapOf<String, String>()
        for ((k, v) in rawMap + extraMap) {
            if (v.isBlank()) {
                preCleaned[k] = ""
            } else {
                val (c, ch) = cleanNoiseFromText(
                    raw = v,
                    extraNoiseLines = extraNoiseLines,
                    customNoisePhrases = customNoisePhrases,
                    stripTrailingBarePageParen = true,
                    protectPureDigitValue = true
                )
                if (ch) watermarkCleaned = true
                preCleaned[k] = c
            }
        }

        // 3. Rescue options embedded inside questionText if fewer than 2 options exist
        var optionsSplit = false
        val filledBefore = preCleaned.values.count { it.isNotBlank() }
        if (filledBefore <= 1) {
            val rescued = tryRescueOptionsFromQuestionStem(cleanQ)
            if (rescued != null && rescued.second.size >= 3) {
                cleanQ = rescued.first
                for ((k, v) in rescued.second) {
                    if (preCleaned[k].isNullOrBlank()) {
                        val (cv, ch) = cleanNoiseFromText(
                        v, extraNoiseLines, customNoisePhrases,
                        stripTrailingBarePageParen = true, protectPureDigitValue = true
                    )
                        if (ch) watermarkCleaned = true
                        preCleaned[k] = cv
                    }
                }
                optionsSplit = true
            }
        }

        // 4. Split merged side-by-side options inside A..F slots (only into empty target slots!)
        val finalMap = linkedMapOf<String, String>()
        val occupied = preCleaned.filterValues { it.isNotBlank() }.keys.toMutableSet()
        for (k in listOf("A", "B", "C", "D", "E", "F")) {
            val v = preCleaned[k].orEmpty()
            if (v.isBlank()) {
                if (k in listOf("A", "B", "C", "D") && k !in finalMap) finalMap[k] = ""
                continue
            }
            val splitParts = extractOptionSplits(k, v, occupied - k)
            if (splitParts.size > 1) {
                optionsSplit = true
                for ((sk, sv) in splitParts) {
                    // Clean trailing bare page paren on each newly split piece (e.g. "केवल दो 61)"!)
                    val (cleanSv, chSv) = cleanNoiseFromText(
                        raw = sv,
                        extraNoiseLines = extraNoiseLines,
                        customNoisePhrases = customNoisePhrases,
                        stripTrailingBarePageParen = true,
                        protectPureDigitValue = true
                    )
                    if (chSv) watermarkCleaned = true
                    finalMap[sk] = cleanSv
                    occupied.add(sk)
                }
            } else if (finalMap[k].isNullOrBlank()) {
                val singleVal = splitParts.firstOrNull()?.second ?: v
                val (cleanSv, chSv) = cleanNoiseFromText(
                    raw = singleVal,
                    extraNoiseLines = extraNoiseLines,
                    customNoisePhrases = customNoisePhrases,
                    stripTrailingBarePageParen = true,
                    protectPureDigitValue = true
                )
                if (chSv && cleanSv != v) watermarkCleaned = true
                if (singleVal != v && !v.startsWith("($k)", ignoreCase = true) && !v.startsWith("$k.", ignoreCase = true)) {
                    // Only flag watermarkCleaned if something meaningful changed beyond whitespace
                    watermarkCleaned = true
                }
                finalMap[k] = cleanSv
            }
        }

        // Preserve any extra options beyond F verbatim
        val outExtras = mutableListOf<ExtraOptionItem>()
        for ((k, v) in finalMap) {
            if (k !in listOf("A", "B", "C", "D") && v.isNotBlank()) {
                outExtras.add(ExtraOptionItem(k, v))
            }
        }
        for (ex in extraOptions) {
            val k = mapOptionKey(ex.label)
            if (k !in listOf("A", "B", "C", "D", "E", "F") && ex.text.isNotBlank()) {
                outExtras.add(ex)
            }
        }

        // Detect effective structural diff even if only redundant "(A)" prefix or trailing whitespace got cleaned
        val effA = finalMap["A"].orEmpty()
        val effB = finalMap["B"].orEmpty()
        val effC = finalMap["C"].orEmpty()
        val effD = finalMap["D"].orEmpty()

        val anyOptionDiff = effA != optionA || effB != optionB || effC != optionC || effD != optionD
        val anyQDiff = cleanQ != questionText

        return SanitizedOptionSet(
            questionText = cleanQ,
            optionA = effA,
            optionB = effB,
            optionC = effC,
            optionD = effD,
            extraOptions = outExtras,
            optionsSplit = optionsSplit,
            watermarkCleaned = watermarkCleaned || (anyOptionDiff && !optionsSplit) || (anyQDiff && !dupNumCleaned),
            duplicateQuestionNumberCleaned = dupNumCleaned
        )
    }

    fun sanitizeDraft(
        draft: OfflinePyqDraft,
        extraNoiseLines: Set<String> = emptySet(),
        customNoisePhrases: List<String> = emptyList()
    ): OfflinePyqDraft {
        val res = sanitize(
            questionText = draft.questionText,
            optionA = draft.optionA,
            optionB = draft.optionB,
            optionC = draft.optionC,
            optionD = draft.optionD,
            extraOptions = draft.extraOptions,
            extraNoiseLines = extraNoiseLines,
            customNoisePhrases = customNoisePhrases
        )
        val (cleanExp, _) = cleanNoiseFromText(
            raw = draft.explanation,
            extraNoiseLines = extraNoiseLines,
            customNoisePhrases = customNoisePhrases,
            stripTrailingBarePageParen = false
        )
        if (!res.changed && cleanExp == draft.explanation) return draft
        val cleanStatements = draft.statements.mapNotNull { st ->
            val (cs, _) = cleanNoiseFromText(st, extraNoiseLines, customNoisePhrases, stripTrailingBarePageParen = false)
            cs.takeIf { it.isNotBlank() }
        }
        return draft.copy(
            questionText = res.questionText,
            statements = cleanStatements,
            optionA = res.optionA,
            optionB = res.optionB,
            optionC = res.optionC,
            optionD = res.optionD,
            extraOptions = res.extraOptions,
            explanation = cleanExp
        )
    }

    fun repairEntity(
        entity: PyqQuestionEntity,
        extraNoiseLines: Set<String> = emptySet(),
        customNoisePhrases: List<String> = emptyList()
    ): Pair<PyqQuestionEntity, SanitizedOptionSet> {
        val existingExtras = parseExtrasJson(entity.extraOptionsJson)
        val res = sanitize(
            questionText = entity.questionText,
            optionA = entity.optionA,
            optionB = entity.optionB,
            optionC = entity.optionC,
            optionD = entity.optionD,
            extraOptions = existingExtras,
            extraNoiseLines = extraNoiseLines,
            customNoisePhrases = customNoisePhrases
        )
        val (cleanExp, expChanged) = cleanNoiseFromText(
            raw = entity.explanation,
            extraNoiseLines = extraNoiseLines,
            customNoisePhrases = customNoisePhrases,
            stripTrailingBarePageParen = false
        )
        val (cleanNotes, notesChanged) = cleanNoiseFromText(
            raw = entity.additionalNotes,
            extraNoiseLines = extraNoiseLines,
            customNoisePhrases = customNoisePhrases,
            stripTrailingBarePageParen = false
        )
        val anyChanged = res.changed || expChanged || notesChanged
        if (!anyChanged) return entity to res

        val effectiveResult = res.copy(
            watermarkCleaned = res.watermarkCleaned || expChanged || notesChanged
        )
        val updatedExtrasJson = encodeExtrasJson(res.extraOptions)
        val updated = entity.copy(
            questionText = res.questionText,
            optionA = res.optionA,
            optionB = res.optionB,
            optionC = res.optionC,
            optionD = res.optionD,
            extraOptionsJson = updatedExtrasJson,
            explanation = cleanExp,
            additionalNotes = cleanNotes,
            originalText = entity.originalText.ifBlank { entity.questionText }
        )
        return updated to effectiveResult
    }

    private fun parseExtrasJson(json: String): List<ExtraOptionItem> {
        if (json.isBlank() || json == "[]") return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i)
                    if (obj != null) {
                        val lbl = obj.optString("label").trim()
                        val txt = obj.optString("text").trim()
                        if (lbl.isNotBlank() && txt.isNotBlank()) add(ExtraOptionItem(lbl, txt))
                    } else {
                        val s = arr.optString(i).trim()
                        if (s.isNotBlank()) add(ExtraOptionItem("E", s.removePrefix("E.").trim()))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeExtrasJson(extras: List<ExtraOptionItem>): String {
        if (extras.isEmpty()) return "[]"
        val arr = org.json.JSONArray()
        for (ex in extras) {
            arr.put(
                org.json.JSONObject()
                    .put("label", ex.label)
                    .put("text", ex.text)
            )
        }
        return arr.toString()
    }
}
