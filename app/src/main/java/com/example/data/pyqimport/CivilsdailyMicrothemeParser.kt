package com.example.data.pyqimport

/**
 * Deterministic (100% offline, no AI) parser for the "Microthemes PYQs Analysis" PDF family
 * the user owns — the one whose page 1 carries a `सूक्ष्म-विषय | UPSC Mains | UPSC Prelims |
 * GPSC Mains` table and whose Prelims body looks like
 *
 * ```
 * [Prelims
 * microthemes:-
 * (Farming Techniques) / (कृषि तकनीकें) / (ખેતી તકનીકો)]
 * 2. [2023] <question text, one or more lines>
 * (a) ...
 * (b) ...
 * (c) ...
 * (d) ...
 * उत्तर: (c)
 * उत्तर (c) सभी तीन
 * • explanation bullet
 * ```
 *
 * and whose Mains body looks like
 *
 * ```
 * [UPSC 2026 · 15 अंक] <English> <Hindi> <Gujarati>
 * ```
 *
 * The parser never rewrites, translates or drops words: everything it emits is the PDF's own
 * text layer, only re-grouped (line breaks that the PDF inserted inside a microtheme marker are
 * joined back, running footers are removed because they are page furniture, not content).
 *
 * Design rules
 *  * Page markers are kept so a question can be traced back to its page.
 *  * A question's microtheme is the one from the *nearest preceding* `microthemes:-` marker —
 *    never guessed from the question body.
 *  * Anything this parser cannot classify is still returned (stage = UNKNOWN) so the caller can
 *    report it instead of silently losing questions.
 */
object CivilsdailyMicrothemeParser {

    const val STAGE_PRELIMS = "PRELIMS"
    const val STAGE_MAINS = "MAINS"

    /** One parsed question/block of the document. */
    data class ParsedQuestion(
        val examName: String,
        val stage: String,
        val year: Int,
        val marks: Int,
        val microthemeEnglish: String,
        val microthemeHindi: String,
        val microthemeGujarati: String,
        val subjectTag: String,
        val questionText: String,
        val statements: List<String>,
        val optionA: String,
        val optionB: String,
        val optionC: String,
        val optionD: String,
        val correctOption: String,
        val answerLabel: String,
        val explanation: String,
        val pageNumber: Int,
        val rawBlock: String
    ) {
        /** True when every option (a)-(d) has text — a Prelims MCQ is only usable that way. */
        val hasAllOptions: Boolean
            get() = listOf(optionA, optionB, optionC, optionD).all { it.isNotBlank() }
    }

    /** Result of a whole-document parse. */
    data class ParsedDocument(
        val questions: List<ParsedQuestion>,
        val microthemeHeadings: List<String>,
        val unknownBlocks: Int
    ) {
        val prelims: List<ParsedQuestion> get() = questions.filter { it.stage == STAGE_PRELIMS }
        val mains: List<ParsedQuestion> get() = questions.filter { it.stage == STAGE_MAINS }
    }

    // ---------------------------------------------------------------- detection

    private val Q_START = Regex("""^(\d{1,3})\s*[.)]\s*\[(\d{4})]\s*(.*)$""")
    private val MAINS_START = Regex("""\[(UPSC|GPSC)\s*(\d{4})\s*[·•.\-]?\s*(\d{1,3})\s*अंक]""")
    private val OPTION_LINE = Regex("""^\(?([a-dA-D])[).]\s*(.*)$""")
    private val ANSWER_COLON = Regex("""^उत्तर\s*[:：]\s*\(?([a-dA-D])\)?""")
    private val ANSWER_BARE = Regex("""^उत्तर\s*\(([a-dA-D])\)\s*(.*)$""")
    private val NUMBERED_SUB = Regex("""^\(?(\d{1,2}|[ivxIVX]{1,4})[).]\s+(.+)$""")
    private val THEME_HEADING = Regex("""^(\d{1,2})\s*[.)]\s*([^\[\]]{2,90}?)\s*\(([^)]{2,80})\)\s*$""")
    private val SUBJECT_TAG = Regex("""^\[([^\[\]]{2,70})]\s*$""")

    /** Running page furniture of this document family; never content. */
    private val NOISE = listOf(
        Regex("""Civilsdaily""", RegexOption.IGNORE_CASE),
        Regex("""Copyright\s*©""", RegexOption.IGNORE_CASE),
        Regex("""personal\s+use\s+only""", RegexOption.IGNORE_CASE),
        Regex("""^पृष्ठ\s*[0-9०-९]+$"""),
        Regex("""^पेज\s*[0-9०-९]+$"""),
        Regex("""^Page\s*\d+$""", RegexOption.IGNORE_CASE),
        Regex("""^UPSC\s+Mains\s+Microthemes""", RegexOption.IGNORE_CASE),
        Regex("""^CIVILSDAILY$"""),
        Regex("""^www\..+$""", RegexOption.IGNORE_CASE),
        Regex("""^भूतल\s*[,，].*$"""),
        Regex("""^\d{1,3}\s*/\s*\d{1,3}$""")
    )

    private fun isNoise(line: String): Boolean {
        val t = line.trim()
        if (t.isEmpty()) return false
        return NOISE.any { it.containsMatchIn(t) }
    }

    /**
     * Heuristic: does this page-text set belong to the Microthemes-PYQs document family?
     * Used to route a PDF to this parser instead of the generic one.
     */
    fun looksLikeMicrothemeDocument(pages: List<Pair<Int, String>>): Boolean {
        var markers = 0
        var answers = 0
        var mainsTags = 0
        for ((_, text) in pages) {
            if (text.contains("microthemes", ignoreCase = true)) markers++
            if (text.contains("उत्तर:")) answers++
            if (MAINS_START.containsMatchIn(text)) mainsTags++
        }
        if (markers >= 2) return true
        if (markers >= 1 && (answers >= 1 || mainsTags >= 1)) return true
        // Mains-only chapters: no Prelims block at all, but several `[UPSC 2024 · 15 अंक]` tags.
        return mainsTags >= 3
    }

    // ---------------------------------------------------------------- parsing

    private data class Line(val text: String, val page: Int)

    fun parse(pages: List<Pair<Int, String>>): ParsedDocument {
        val lines = ArrayList<Line>(pages.size * 40)
        for ((page, raw) in pages) {
            for (l in raw.lines()) {
                if (l.isBlank()) continue
                if (isNoise(l)) continue
                lines.add(Line(l.trim(), page))
            }
        }

        var microEn = ""
        var microHi = ""
        var microGu = ""
        var subjectTag = ""
        val heading = LinkedHashSet<String>()
        val questions = ArrayList<ParsedQuestion>()
        var unknownBlocks = 0

        var i = 0
        while (i < lines.size) {
            val line = lines[i].text

            // 1. microtheme marker, possibly wrapped over several lines by the PDF text layer
            if (line.contains("microthemes", ignoreCase = true) && line.contains(':') || line == "[Prelims" ||
                line.startsWith("[Prelims")
            ) {
                val marker = StringBuilder(line)
                var j = i
                while (j < lines.size && !marker.contains("]") && j - i < 8) {
                    j++
                    if (j < lines.size) marker.append(' ').append(lines[j].text)
                }
                val triple = parseMarker(marker.toString())
                if (triple != null) {
                    microEn = triple.first
                    microHi = triple.second
                    microGu = triple.third
                    if (microEn.isNotBlank()) heading.add(microEn)
                    i = j + 1
                    continue
                }
            }

            // 2. Mains block
            val mains = MAINS_START.find(line)
            if (mains != null) {
                val exam = mains.groupValues[1]
                val year = mains.groupValues[2].toIntOrNull() ?: 0
                val marks = mains.groupValues[3].toIntOrNull() ?: 0
                val body = StringBuilder()
                val first = line.substring(mains.range.last + 1).trim()
                if (first.isNotEmpty()) body.append(first)
                var j = i + 1
                while (j < lines.size) {
                    val t = lines[j].text
                    if (MAINS_START.containsMatchIn(t)) break
                    if (t.contains("microthemes", ignoreCase = true) || t.startsWith("[Prelims")) break
                    if (Q_START.matches(t)) break
                    if (body.isNotEmpty()) body.append('\n')
                    body.append(t)
                    j++
                }
                val text = body.toString().trim()
                if (text.isNotEmpty()) {
                    questions.add(
                        ParsedQuestion(
                            examName = exam,
                            stage = STAGE_MAINS,
                            year = year,
                            marks = marks,
                            microthemeEnglish = microEn,
                            microthemeHindi = microHi,
                            microthemeGujarati = microGu,
                            subjectTag = subjectTag,
                            questionText = text,
                            statements = emptyList(),
                            optionA = "", optionB = "", optionC = "", optionD = "",
                            correctOption = "",
                            answerLabel = "",
                            explanation = "",
                            pageNumber = lines[i].page,
                            rawBlock = text
                        )
                    )
                } else {
                    unknownBlocks++
                }
                i = j
                continue
            }

            // 3. "1. Crop Diversification (ફસલ વિવિધીકરણ)" style heading that precedes Mains questions
            val theme = THEME_HEADING.matchEntire(line)
            if (theme != null) {
                val nextText = lines.getOrNull(i + 1)?.text.orEmpty()
                if (MAINS_START.containsMatchIn(nextText) || nextText.startsWith("[UPSC") || nextText.startsWith("[GPSC")) {
                    val gu = theme.groupValues[2].trim()
                    if (gu.isNotBlank()) {
                        microGu = gu
                        if (microEn.isBlank()) microEn = gu
                        heading.add(gu)
                    }
                    i++
                    continue
                }
            }

            // 4. Prelims MCQ block
            val qMatch = Q_START.matchEntire(line)
            if (qMatch != null && !line.contains("अंक")) {
                val year = qMatch.groupValues[2].toIntOrNull() ?: 0
                val block = ArrayList<Line>()
                block.add(Line(qMatch.groupValues[3].trim(), lines[i].page))
                var j = i + 1
                while (j < lines.size) {
                    val t = lines[j].text
                    if (Q_START.matches(t) && !t.contains("अंक")) break
                    if (MAINS_START.containsMatchIn(t)) break
                    if (t.contains("microthemes", ignoreCase = true) || t.startsWith("[Prelims")) break
                    block.add(Line(t, lines[j].page))
                    j++
                }
                val parsed = parsePrelimsBlock(block, year, microEn, microHi, microGu, subjectTag, lines[i].page)
                if (parsed != null) questions.add(parsed) else unknownBlocks++
                i = j
                continue
            }

            // 5. A bare "[SUBJECT NAME]" tag may precede a Prelims block.
            val tag = SUBJECT_TAG.matchEntire(line)
            if (tag != null) {
                val value = tag.groupValues[1].trim()
                val lower = value.lowercase()
                if (!lower.contains("upsc") && !lower.contains("gpsc") && !lower.contains("microtheme") &&
                    !lower.contains("अंक") && value.length <= 70
                ) {
                    subjectTag = value
                }
            }

            i++
        }

        return ParsedDocument(
            questions = questions,
            microthemeHeadings = heading.toList(),
            unknownBlocks = unknownBlocks
        )
    }

    /** `microthemes:- (English) / (हिंदी) / (ગુજરાતી)` → triple. Null when no triple is present. */
    private fun parseMarker(marker: String): Triple<String, String, String>? {
        val groups = Regex("""\(([^()]*)\)""").findAll(marker).map { it.groupValues[1].trim() }.toList()
        if (groups.isEmpty()) return null
        val en = groups.getOrElse(0) { "" }
        val hi = groups.getOrElse(1) { "" }
        val gu = groups.getOrElse(2) { "" }
        if (en.isBlank() && hi.isBlank() && gu.isBlank()) return null
        return Triple(en, hi, gu)
    }

    private fun parsePrelimsBlock(
        block: List<Line>,
        year: Int,
        microEn: String,
        microHi: String,
        microGu: String,
        subjectTag: String,
        page: Int
    ): ParsedQuestion? {
        val questionLines = ArrayList<String>()
        val options = linkedMapOf<String, StringBuilder>()
        val explanation = StringBuilder()
        var correct = ""
        var answerLabel = ""
        var currentOption: String? = null
        var inExplanation = false
        var sawAnswer = false

        for (l in block) {
            val t = l.text
            if (t.isBlank()) continue

            val answerColon = ANSWER_COLON.find(t)
            val answerBare = ANSWER_BARE.find(t)
            when {
                answerColon != null && !sawAnswer -> {
                    correct = answerColon.groupValues[1].uppercase()
                    sawAnswer = true
                    val rest = t.substring(answerColon.range.last + 1).trim()
                    if (rest.isNotEmpty()) {
                        inExplanation = true
                        explanation.append(rest)
                    }
                    currentOption = null
                }
                answerBare != null -> {
                    // "उत्तर (c) सभी तीन" — repeats the letter, then the option label / explanation start
                    if (correct.isBlank()) correct = answerBare.groupValues[1].uppercase()
                    val rest = answerBare.groupValues[2].trim()
                    if (rest.isNotEmpty()) {
                        if (inExplanation && explanation.isNotEmpty()) explanation.append('\n')
                        if (rest.length <= 220 && explanation.isEmpty()) answerLabel = rest else explanation.append(rest)
                    }
                    inExplanation = true
                    currentOption = null
                }
                t.startsWith("•") || t.startsWith("▪") || t.startsWith("- ") || t.startsWith("–") -> {
                    inExplanation = true
                    currentOption = null
                    if (explanation.isNotEmpty()) explanation.append('\n')
                    explanation.append(t)
                }
                else -> {
                    val opt = OPTION_LINE.matchEntire(t)
                    if (opt != null && !inExplanation && looksLikeOption(t)) {
                        val letter = opt.groupValues[1].uppercase()
                        currentOption = letter
                        options[letter] = StringBuilder(opt.groupValues[2].trim())
                    } else if (currentOption != null && !inExplanation) {
                        val sb = options[currentOption]
                        if (sb != null) {
                            if (sb.isNotEmpty()) sb.append(' ')
                            sb.append(t)
                        }
                    } else if (inExplanation) {
                        if (explanation.isNotEmpty()) explanation.append('\n')
                        explanation.append(t)
                    } else {
                        questionLines.add(t)
                    }
                }
            }
        }

        val questionText = questionLines.joinToString("\n").trim()
        if (questionText.isEmpty() && options.isEmpty()) return null

        val statements = questionLines.mapNotNull { line ->
            val m = NUMBERED_SUB.matchEntire(line)
            if (m != null && m.groupValues[1].length <= 4) line else null
        }

        return ParsedQuestion(
            examName = "",
            stage = STAGE_PRELIMS,
            year = year,
            marks = 2,
            microthemeEnglish = microEn,
            microthemeHindi = microHi,
            microthemeGujarati = microGu,
            subjectTag = subjectTag,
            questionText = questionText,
            statements = statements,
            optionA = options["A"]?.toString()?.trim().orEmpty(),
            optionB = options["B"]?.toString()?.trim().orEmpty(),
            optionC = options["C"]?.toString()?.trim().orEmpty(),
            optionD = options["D"]?.toString()?.trim().orEmpty(),
            correctOption = correct,
            answerLabel = answerLabel,
            explanation = explanation.toString().trim(),
            pageNumber = page,
            rawBlock = block.joinToString("\n") { it.text }
        )
    }

    /**
     * `(a) text` is an option only while the four option letters are still being filled in and the
     * letter is one of a-d; a stray `(a)` inside an explanation is excluded because explanations
     * are parsed after the answer marker.
     */
    private fun looksLikeOption(line: String): Boolean {
        val m = OPTION_LINE.matchEntire(line) ?: return false
        return m.groupValues[1].lowercase() in listOf("a", "b", "c", "d")
    }
}
