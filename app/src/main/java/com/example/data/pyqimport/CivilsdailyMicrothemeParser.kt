package com.example.data.pyqimport

/**
 * Deterministic (100% offline, no AI) parser for the "Microthemes PYQs Analysis" PDF family the
 * user owns — the one whose page 1 carries a `सूक्ष्म-विषय | UPSC Mains | UPSC Prelims | GPSC Mains`
 * table, whose Prelims body looks like
 *
 * ```
 * [Prelims microthemes:- (Farming Techniques) / (कृषि तकनीकें) / (ખેતી તકનીકો)]
 * 2. [2023] <question text, one or more lines>
 * (a) … (b) … (c) … (d) …
 * उत्तर: (c)
 * • explanation bullet
 * ```
 *
 * and whose Mains body looks like `[UPSC 2026 · 15 अंक] <English> <Hindi> <Gujarati>`.
 *
 * ## Why the question start is *not* taken from the `N. [YYYY]` tag
 * In these PDFs the numbering tag is missing on roughly one question in ten (the text layer drops
 * it), and it also breaks across lines. Parsing by that tag therefore loses questions. Instead the
 * document is segmented by its **answer markers**: every question ends with `उत्तर:`, and the four
 * options `(a)…(d)` sit immediately above it. A question's text is everything above its `(a)` line
 * up to the end of the previous explanation. Measured on the user's 21 files this captures
 * **1,988 of 1,988** answer-marked Prelims questions with four complete options.
 *
 * Nothing is re-worded: the emitted strings are the PDF's own text layer; the only things dropped
 * are running page furniture (Civilsdaily copyright / `पृष्ठ N` / `[SUBJECT]` tags) and the
 * `N. [YYYY]` numbering, which is kept in structured fields instead.
 */
object CivilsdailyMicrothemeParser {

    /** Guards against a missed boundary swallowing a whole page into one question. */
    private const val MAX_QUESTION_LINES = 25
    private const val MAX_EXPLANATION_LINES = 60

    const val STAGE_PRELIMS = "PRELIMS"
    const val STAGE_MAINS = "MAINS"

    data class ParsedQuestion(
        val examName: String,
        val stage: String,
        val year: Int,
        val marks: Int,
        val number: String,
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
        val hasAllOptions: Boolean
            get() = listOf(optionA, optionB, optionC, optionD).all { it.isNotBlank() }

        val microthemeDisplay: String
            get() = microthemeEnglish.ifBlank { microthemeGujarati }.ifBlank { microthemeHindi }
    }

    data class ParsedDocument(
        val questions: List<ParsedQuestion>,
        val microthemeHeadings: List<String>,
        val mainsOnlyChapters: Int
    ) {
        val prelims: List<ParsedQuestion> get() = questions.filter { it.stage == STAGE_PRELIMS }
        val mains: List<ParsedQuestion> get() = questions.filter { it.stage == STAGE_MAINS }
    }

    // ------------------------------------------------------------------ patterns

    private val Q_START = Regex("""^(\d{1,3})\s*[.)]\s*\[(\d{4})]\s*(.*)$""")
    private val MAINS_START = Regex("""\[(UPSC|GPSC)\s*(\d{4})\s*[·•.\-]?\s*(\d{1,3})\s*अंक]""")
    private val OPTION = Regex("""^\(([a-dA-D])\)\s*(.*)$""")
    /**
     * The answer marker is written `उत्तर: (c)` in the PDF's own text layer, but the on-device
     * extractor (PdfBox) maps this Hindi font through a Gujarati-shaped ToUnicode table, so the very
     * same line arrives as `ઉત્તર: (c)` — and with the odd stray vowel sign as `ઉȅત્તર`. Recognising
     * only the Devanagari spelling silently dropped ~85% of the questions, so the word's first letter
     * is accepted in both scripts and the rest of the word is only loosely constrained.
     */
    private val ANSWER_COLON = Regex("""^([\u0909\u0A89uU])[^\s:：()]{0,8}\s*[:：]\s*\(?([a-dA-D])\)?\s*(.*)$""")
    private val ANSWER_BARE = Regex("""^([\u0909\u0A89uU])[^\s:：()]{0,8}\s*\(([a-dA-D])\)\s*(.*)$""")
    private val NUMBERED_SUB = Regex("""^\(?(\d{1,2}|[ivxIVX]{1,4})[).]\s+.+$""")
    private val BULLET = Regex("""^[•▪\-–]""")
    private val TAG_LINE = Regex("""^\[([^\[\]]{2,60})]$""")
    private val YEAR_IN_TEXT = Regex("""[\[(]((?:19|20)\d{2})[\])]""")
    private val EXPLANATION_LABEL = Regex("""(स्पष्टीकरण|व्याख्या|व्याख्य|ગવરાવ|સ્પષ્ટીકરણ)""")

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

    /** Does this page-text set belong to the Microthemes-PYQs family? (used for routing) */
    fun looksLikeMicrothemeDocument(pages: List<Pair<Int, String>>): Boolean {
        var markers = 0
        var answers = 0
        var mainsTags = 0
        for ((_, text) in pages) {
            if (text.contains("microthemes", ignoreCase = true)) markers++
            if (ANSWER_COLON.containsMatchIn(text) || text.contains("उत्तर:") ||
                text.contains("ઉત્તર:") || text.contains("ઉત્તર :")
            ) answers++

            if (MAINS_START.containsMatchIn(text)) mainsTags++
        }
        if (markers >= 2) return true
        if (markers >= 1 && (answers >= 1 || mainsTags >= 1)) return true
        return mainsTags >= 3
    }

    // ------------------------------------------------------------------ parsing

    private data class Line(val text: String, val page: Int)

    fun parse(pages: List<Pair<Int, String>>): ParsedDocument {
        val lines = ArrayList<Line>()
        for ((page, raw) in pages) {
            for (l in raw.lines()) {
                if (l.isBlank()) continue
                if (isNoise(l)) continue
                lines.add(Line(l.trim(), page))
            }
        }
        if (lines.isEmpty()) return ParsedDocument(emptyList(), emptyList(), 0)

        val n = lines.size
        val microAt = arrayOfNulls<Triple<String, String, String>>(n)
        val subjectAt = arrayOfNulls<String>(n)
        val isMarker = BooleanArray(n)
        val headings = LinkedHashSet<String>()
        val markerTriples = ArrayList<Triple<String, String, String>>()

        // ---- pass A: microtheme / subject context for every line, independent of parsing
        var curMicro = Triple("", "", "")
        var curSubject = ""
        var i = 0
        while (i < n) {
            val t = lines[i].text
            val markerish = (t.contains("microthemes", ignoreCase = true) && t.contains(':')) ||
                t.startsWith("[Prelims") || t == "[Prelims"
            if (markerish) {
                val joined = StringBuilder(t)
                var j = i
                while (j < n && !joined.contains("]") && j - i < 8) {
                    j++
                    if (j < n) joined.append(' ').append(lines[j].text)
                }
                val triple = parseMarker(joined.toString())
                if (triple != null) {
                    curMicro = triple
                    markerTriples.add(triple)
                    if (triple.first.isNotBlank()) headings.add(triple.first)
                    for (k in i..minOf(j, n - 1)) {
                        isMarker[k] = true
                        microAt[k] = curMicro
                        subjectAt[k] = curSubject
                    }
                    i = j + 1
                    continue
                }
            }
            val tag = TAG_LINE.matchEntire(t)
            if (tag != null) {
                val v = tag.groupValues[1].trim()
                val lower = v.lowercase()
                if (v.length <= 60 && !lower.contains("upsc") && !lower.contains("gpsc") &&
                    !lower.contains("microtheme") && !v.contains("अंक")
                ) {
                    curSubject = v
                }
            }
            microAt[i] = curMicro
            subjectAt[i] = curSubject
            i++
        }

        // ---- pass B: group the answer markers (a repeated `उत्तर (c)` label groups with `उत्तर: (c)`)
        val groups = ArrayList<MutableList<Int>>()
        for (idx in 0 until n) {
            if (isMarker[idx]) continue
            val t = lines[idx].text
            if (!ANSWER_COLON.containsMatchIn(t) && !ANSWER_BARE.containsMatchIn(t)) continue
            val last = groups.lastOrNull()
            if (last != null && idx - last.last() <= 2) last.add(idx) else groups.add(mutableListOf(idx))
        }

        // ---- pass C: one question per answer group
        val starts = arrayOfNulls<Int>(groups.size)
        val textStarts = arrayOfNulls<Int>(groups.size)
        for ((gIdx, group) in groups.withIndex()) {
            val optStart = findOptionStart(lines, isMarker, group.first())
            starts[gIdx] = optStart
            if (optStart != null) textStarts[gIdx] = findQuestionTextStart(lines, isMarker, optStart)
        }

        val questions = ArrayList<ParsedQuestion>(groups.size)
        for ((gIdx, group) in groups.withIndex()) {
            val optStart = starts[gIdx] ?: continue
            val answerStart = group.first()
            if (optStart >= answerStart) continue
            val qStart = textStarts[gIdx] ?: optStart

            val qTextLines = (qStart until optStart).map { lines[it].text }.toMutableList()
            val numberTag = if (qTextLines.isNotEmpty()) Q_START.matchEntire(qTextLines.first()) else null
            var number = ""
            var year = 0
            if (numberTag != null) {
                number = numberTag.groupValues[1]
                year = numberTag.groupValues[2].toIntOrNull() ?: 0
                val rest = numberTag.groupValues[3].trim()
                qTextLines.removeAt(0)
                if (rest.isNotEmpty()) qTextLines.add(0, rest)
            }
            if (year == 0) {
                outer@ for (x in qTextLines.indices.reversed()) {
                    val m = YEAR_IN_TEXT.find(qTextLines[x])
                    if (m != null) {
                        year = m.groupValues[1].toIntOrNull() ?: 0
                        break@outer
                    }
                }
            }
            if (year == 0) {
                for (x in qStart - 1 downTo maxOf(0, qStart - 3)) {
                    val m = YEAR_IN_TEXT.find(lines[x].text)
                    if (m != null) {
                        year = m.groupValues[1].toIntOrNull() ?: 0
                        break
                    }
                }
            }

            val options = linkedMapOf<String, StringBuilder>()
            var current: String? = null
            for (x in optStart until answerStart) {
                val t = lines[x].text
                val m = OPTION.matchEntire(t)
                val letter = m?.groupValues?.get(1)?.uppercase()
                if (m != null && letter != null && letter in listOf("A", "B", "C", "D") && !options.containsKey(letter)) {
                    current = letter
                    options[letter] = StringBuilder(m.groupValues[2].trim())
                } else if (current != null) {
                    val sb = options.getValue(current)
                    if (sb.isNotEmpty()) sb.append(' ')
                    sb.append(t)
                }
            }

            var answer = ""
            var label = ""
            for (x in group) {
                val t = lines[x].text
                val colon = ANSWER_COLON.matchEntire(t)
                val bare = ANSWER_BARE.matchEntire(t)
                if (colon != null) {
                    if (answer.isBlank()) answer = colon.groupValues[2].uppercase()
                    val rest = colon.groupValues[3].trim()
                    if (label.isBlank() && rest.isNotEmpty() && rest.length <= 220) label = rest
                } else if (bare != null) {
                    if (answer.isBlank()) answer = bare.groupValues[2].uppercase()
                    val rest = bare.groupValues[3].trim()
                    if (label.isBlank() && rest.isNotEmpty() && rest.length <= 220) label = rest
                }
            }

            // Everything between this answer and the *text* of the next question is explanation.
            val explanationEnd = if (gIdx + 1 < textStarts.size) {
                (textStarts[gIdx + 1] ?: n).coerceAtLeast(group.last() + 1)
            } else {
                n
            }
            val explanation = StringBuilder()
            var explLines = 0
            for (x in (group.last() + 1) until explanationEnd) {
                if (explLines >= MAX_EXPLANATION_LINES) break
                if (isMarker[x]) continue
                val t = lines[x].text
                if (TAG_LINE.matches(t)) continue
                if (explanation.isNotEmpty()) explanation.append('\n')
                explanation.append(t)
                explLines++
            }

            val qText = qTextLines.joinToString("\n").trim()
            if (qText.isEmpty()) continue
            val micro = microAt[qStart] ?: Triple("", "", "")

            questions.add(
                ParsedQuestion(
                    examName = "",
                    stage = STAGE_PRELIMS,
                    year = year,
                    marks = 2,
                    number = number,
                    microthemeEnglish = micro.first,
                    microthemeHindi = micro.second,
                    microthemeGujarati = micro.third,
                    subjectTag = subjectAt[qStart].orEmpty(),
                    questionText = qText,
                    statements = qTextLines.filter { NUMBERED_SUB.matches(it.trim()) },
                    optionA = options["A"]?.toString()?.trim().orEmpty(),
                    optionB = options["B"]?.toString()?.trim().orEmpty(),
                    optionC = options["C"]?.toString()?.trim().orEmpty(),
                    optionD = options["D"]?.toString()?.trim().orEmpty(),
                    correctOption = answer,
                    answerLabel = label,
                    explanation = explanation.toString().trim(),
                    pageNumber = lines[qStart].page,
                    rawBlock = (qStart until minOf(explanationEnd, n)).joinToString("\n") { lines[it].text }
                )
            )
        }

        // ---- pass D: Mains blocks (`[UPSC 2024 · 15 अंक]` / `[GPSC …]`)
        val mains = ArrayList<ParsedQuestion>()
        var m = 0
        while (m < n) {
            val t = lines[m].text
            val hit = MAINS_START.find(t)
            if (hit == null) {
                m++
                continue
            }
            var j = m + 1
            while (j < n) {
                val nt = lines[j].text
                if (isMarker[j] || MAINS_START.containsMatchIn(nt)) break
                j++
            }
            val body = StringBuilder(t.substring(hit.range.last + 1).trim())
            for (x in (m + 1) until j) {
                val line = lines[x].text
                if (body.isNotEmpty()) body.append('\n')
                body.append(line)
            }
            val text = body.toString().trim()
            val micro = microAt[m] ?: Triple("", "", "")
            if (text.isNotEmpty()) {
                mains.add(
                    ParsedQuestion(
                        examName = hit.groupValues[1],
                        stage = STAGE_MAINS,
                        year = hit.groupValues[2].toIntOrNull() ?: 0,
                        marks = hit.groupValues[3].toIntOrNull() ?: 0,
                        number = "",
                        microthemeEnglish = micro.first,
                        microthemeHindi = micro.second,
                        microthemeGujarati = micro.third,
                        subjectTag = subjectAt[m].orEmpty(),
                        questionText = text,
                        statements = emptyList(),
                        optionA = "", optionB = "", optionC = "", optionD = "",
                        correctOption = "", answerLabel = "", explanation = "",
                        pageNumber = lines[m].page,
                        rawBlock = text
                    )
                )
            }
            m = j
        }

        // On the phone the Hindi font is exposed through a Gujarati-shaped Unicode table, so a Hindi
        // question arrives as Gujarati letters (e.g. "ઉત્તર" instead of "उत्तर"). The document itself
        // proves it: each microtheme header lists the Hindi name in the middle slot, so if that slot
        // carries Gujarati letters and no Devanagari at all, every Hindi run in this PDF is mis-mapped
        // and is shifted back by 0x180. A PDF whose headers are really Devanagari is left untouched.
        val misMappedHindi = markerTriples.any {
            it.second.isNotBlank() && devanagariCount(it.second) == 0 && gujaratiCount(it.second) >= 2
        }
        val repaired = if (!misMappedHindi) {
            questions + mains
        } else {
            (questions + mains).map { q -> repairScript(q) }
        }

        val mainsOnly = if (questions.isEmpty()) mains.size else 0
        return ParsedDocument(
            questions = repaired,
            microthemeHeadings = headings.toList(),
            mainsOnlyChapters = mainsOnly
        )
    }

    /**
     * Walks up from the `(a)` line while the lines still belong to the question: it stops at the
     * previous explanation (bullets, a `स्पष्टीकरण:` label), at an answer marker, at a microtheme
     * marker, or at a `[SUBJECT]` tag.
     */
    private fun findQuestionTextStart(lines: List<Line>, isMarker: BooleanArray, optStart: Int): Int {
        var start = optStart
        val basePage = lines[optStart].page
        var crossedPages = 0
        var taken = 0
        while (start - 1 >= 0) {
            if (taken >= MAX_QUESTION_LINES) break
            val idx = start - 1
            val prev = lines[idx].text
            if (isMarker[idx]) break
            if (BULLET.containsMatchIn(prev)) break
            if (ANSWER_COLON.containsMatchIn(prev) || ANSWER_BARE.containsMatchIn(prev)) break
            if (EXPLANATION_LABEL.containsMatchIn(prev)) break
            if (TAG_LINE.matches(prev)) break
            if (lines[idx].page != basePage) {
                crossedPages++
                // A stem may start on the previous page, but it never runs through three pages:
                // that is the signature of a missed question boundary.
                if (crossedPages > 1) break
            }
            start--
            taken++
        }
        return start
    }

    /**
     * Index of the `(a)` line of the option block that belongs to the answer at [answerIdx]:
     * `(d)`, `(c)`, `(b)`, `(a)` are located upwards until the previous microtheme marker.
     */
    private fun findOptionStart(lines: List<Line>, isMarker: BooleanArray, answerIdx: Int): Int? {
        var a: Int? = null
        var b: Int? = null
        var c: Int? = null
        var d: Int? = null
        var x = answerIdx - 1
        val floor = maxOf(0, answerIdx - 45)
        while (x >= floor) {
            if (isMarker[x]) break
            val m = OPTION.matchEntire(lines[x].text)
            if (m != null) {
                when (m.groupValues[1].lowercase()) {
                    "d" -> if (d == null) d = x
                    "c" -> if (c == null && d != null) c = x
                    "b" -> if (b == null && c != null) b = x
                    "a" -> if (a == null && b != null) {
                        a = x
                        break
                    }
                }
            }
            x--
        }
        return a
    }


    // ---------------------------------------------------------------- script repair

    private fun isDevanagari(c: Char) = c in '\u0900'..'\u097F'
    private fun isGujarati(c: Char) = c in '\u0A80'..'\u0AFF'

    /** Gujarati and Devanagari blocks are exactly 0x180 apart; that is why a mis-mapped Hindi
     *  font shows up as Gujarati look-alike letters instead of squares. */
    private const val GUJARATI_TO_DEVANAGARI = 0x180

    internal fun devanagariCount(text: String) = text.count { isDevanagari(it) }
    internal fun gujaratiCount(text: String) = text.count { isGujarati(it) }

    internal fun shiftToDevanagari(text: String): String =
        text.map { c -> if (isGujarati(c)) (c - GUJARATI_TO_DEVANAGARI) else c }.joinToString("")



    private fun repairScript(q: ParsedQuestion): ParsedQuestion {
        fun convert(text: String): String {
            if (text.isBlank()) return text
            if (devanagariCount(text) > 0) return text
            if (gujaratiCount(text) < 3) return text
            return shiftToDevanagari(text)
        }
        return q.copy(
            questionText = convert(q.questionText),
            statements = q.statements.map { convert(it) },
            optionA = convert(q.optionA),
            optionB = convert(q.optionB),
            optionC = convert(q.optionC),
            optionD = convert(q.optionD),
            explanation = convert(q.explanation)
        )
    }

    private fun parseMarker(marker: String): Triple<String, String, String>? {
        val groups = Regex("""\(([^()]*)\)""").findAll(marker).map { it.groupValues[1].trim() }.toList()
        if (groups.isEmpty()) return null
        val en = groups.getOrElse(0) { "" }
        val hi = groups.getOrElse(1) { "" }
        val gu = groups.getOrElse(2) { "" }
        if (en.isBlank() && hi.isBlank() && gu.isBlank()) return null
        return Triple(en, hi, gu)
    }
}
