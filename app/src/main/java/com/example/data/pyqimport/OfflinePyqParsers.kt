package com.example.data.pyqimport

import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.SubjectEntity
import kotlinx.coroutines.yield
import java.util.UUID

object OfflinePyqParsers {

    private val optionMapIndic = mapOf(
        "ક" to "A", "ખ" to "B", "ગ" to "C", "ઘ" to "D", "ચ" to "E", "છ" to "F",
        "क" to "A", "ख" to "B", "ग" to "C", "घ" to "D", "च" to "E", "छ" to "F"
    )

    fun mapOptionLetter(rawLetter: String): String {
        val clean = rawLetter.trim().uppercase()
        return optionMapIndic[rawLetter.trim()] ?: clean.takeIf { it in listOf("A", "B", "C", "D", "E", "F") }.orEmpty()
    }

    // ---- Shared option-line detection (structured + block parsers) ----
    // Accepts letter markers "(A)" "A." "A)" "A:" "A -" and numbered markers
    // "(1)" "1." "1)". Both regexes share the same capture layout:
    //   group 1 = paren letter, 2 = inline letter, 3 = paren number,
    //   4 = inline number, 5 = raw option text (captured verbatim).
    private val optLineRegexFull = Regex(
        "^\\s*(?:\\(([A-Fa-fકખગઘચ])\\)|([A-Fa-fકખગઘચ])\\s*[.):\\-–—]|\\(([1-6])\\)|([1-6])\\s*[.)])\\s*(.*)$"
    )
    private val optLineRegexLetterOnly = Regex(
        "^\\s*(?:\\(([A-Fa-fકખગઘચ])\\)|([A-Fa-fકખગઘચ])\\s*[.):\\-–—])()()\\s*(.*)$"
    )
    private val narrowStatementsContextRegex =
        Regex("(?i)consider\\s+(the\\s+)?following|following\\s+statements|statements\\s*:|કથન|कथन")

    /** Maps an option-line match to its canonical key (A–F), or "" when none applies. */
    fun optionKeyFromMatch(m: MatchResult): String {
        val letter = m.groupValues[1].ifBlank { m.groupValues[2] }
        if (letter.isNotBlank()) return mapOptionLetter(letter)
        val num = m.groupValues[3].ifBlank { m.groupValues[4] }
        val n = num.toIntOrNull()
        return if (n != null && n in 1..6) ('A'.code + n - 1).toChar().toString() else ""
    }

    /** Raw option text captured by the match — verbatim, only edge-trimmed. */
    fun optionTextFromMatch(m: MatchResult): String = m.groupValues[5].trim()

    /**
     * Whether a record's leading context may be read with numbered markers
     * (1. / (1)). Numbered lines are statements (or the question number) when
     * the record already carries letter options or an explicit statements
     * lead-in; numbered-option packs never do.
     */
    fun numberedOptionsAllowed(leadingContext: String, hasLetterOptions: Boolean): Boolean =
        !hasLetterOptions && !narrowStatementsContextRegex.containsMatchIn(leadingContext)

    /**
     * True when any line before the answer/explanation section is a letter
     * option line. Section boundaries stop the scan so an "A." line inside an
     * explanation cannot mask a numbered-option record.
     */
    fun recordHasLetterOptions(lines: List<String>): Boolean {
        val sectionStart = Regex(
            "(?i)^\\s*(?:ANSWER|ANS[.:]|CORRECT|EXPLANATION|SOLUTION|RATIONALE|EXP[.:]|NOTES?|ADDITIONAL|જવાબ|સમજૂતી|स्पष्टीकरण)"
        )
        for (line in lines) {
            if (sectionStart.containsMatchIn(line)) return false
            if (optLineRegexLetterOnly.containsMatchIn(line)) return true
        }
        return false
    }

    /**
     * Mode 2: Normal Bulk Text Paste Parser (100% Offline).
     * Supports all 12 UPSC/GPSC question formats, Gujarati/Hindi/English,
     * detached answer keys, passage propagation, and cross-page page markers.
     */
    suspend fun parseNormalBulkText(
        rawText: String,
        applyTextCleaner: Boolean = true,
        defaultExamCategory: String = OfflineExamCategory.UPSC.code,
        defaultYear: Int = 0,
        defaultSourceLabel: String = "Bulk Text Paste",
        defaultPageNumber: Int = 0,
        pageMarkers: Map<IntRange, Int> = emptyMap(),
        crossPageBoundaryOffsets: Set<Int> = emptySet(),
        subjects: List<SubjectEntity> = emptyList(),
        microthemes: List<MicrothemeEntity> = emptyList(),
        existingQuestions: List<PyqQuestionEntity> = emptyList(),
        importMode: String = "BULK_TEXT",
        preserveVerbatim: Boolean = false,
        defaultSubject: String = "",
        defaultTopic: String = "",
        defaultPaper: String = "",
        onProgress: suspend (Int, Int) -> Unit = { _, _ -> }
    ): List<OfflinePyqDraft> {
        val stripped = rawText.removePrefix("\uFEFF")
        if (stripped.isBlank()) return emptyList()

        val workingText = if (applyTextCleaner && !preserveVerbatim) {
            OfflineBulkTextCleaner.cleanBulkText(stripped)
        } else {
            stripped
                .replace("\r\n", "\n")
                .replace("\r", "\n")
                .lines()
                .joinToString("\n") { OfflineBulkTextCleaner.splitInlineOptions(it) }
                .trim()
        }

        val (bodyText, detachedAnswerMap, detachedExpMap) = extractDetachedAnswerKey(workingText)

        // Match question start boundaries: Q1., Q.1, Question 1, પ્રશ્ન 1, प्रश्न 1, or numbered "1. ..." / "1) ..."
        // Carefully avoid confusing numbered statements inside a question ("1. Statement...") by requiring either
        // Q/Question/પ્રશ્ન/प्रश्न prefix OR preceded by blank line / answer line / start of text AND having options later.
        val qStartRegex = Regex(
            "(?m)^(?:[ \\t]*)(?:(?:Q\\.?\\s*|Ques\\.?\\s*|Question\\s+|પ્રશ્ન\\s*|प्रश्न\\s*)([\\d૦-૯०-९]+)[.)\\]:-]?|([\\d૦-૯०-९]+)[.)]\\s+(?=\\S))"
        )

        val candidateStarts = qStartRegex.findAll(bodyText).toList()
        val validatedBlocks = mutableListOf<Triple<Int, String, String>>() // startOffset, qNum, blockText

        if (candidateStarts.isNotEmpty()) {
            val confirmedIndices = mutableListOf<Pair<Int, String>>()
            for (i in candidateStarts.indices) {
                val m = candidateStarts[i]
                val rawNum = OfflineBulkTextCleaner.normalizeIndicDigits(
                    m.groupValues[1].ifBlank { m.groupValues[2] }
                )
                val isExplicitQPrefix = m.groupValues[1].isNotBlank()
                val startIdx = m.range.first
                val prevChunk = if (startIdx > 0) bodyText.substring((startIdx - 140).coerceAtLeast(0), startIdx) else ""
                val isAfterStatementHeader = Regex("(?i)(?:consider the following|following statements|નીચેના વિધાનો|निम्नलिखित कथनों|statements\\s*:)\\s*$")
                    .containsMatchIn(prevChunk.trimEnd())

                if (isExplicitQPrefix) {
                    confirmedIndices.add(startIdx to rawNum)
                } else {
                    val lookAheadEnd = (startIdx + 1800).coerceAtMost(bodyText.length)
                    val lookAhead = bodyText.substring(startIdx, lookAheadEnd)
                    val hasOptionMarkers = Regex("(?m)^\\s*(?:\\([a-fA-Fકખગઘ]\\)|[A-Fa-fકખગઘ][.)]\\s+)").containsMatchIn(lookAhead)
                    val prevEndsQuestionBlock = startIdx == 0 ||
                        prevChunk.trimEnd().isEmpty() ||
                        Regex("\\n[ \\t]*\\n$").containsMatchIn(prevChunk) ||
                        Regex("(?m)^\\s*(?:\\([dDeEઘ]\\)|[D-Ed-eઘ][.)]|Ans|Answer|જવાબ|उत्तर|Exp|Explanation|સમજૂતી|व्याख्या).*$")
                            .containsMatchIn(prevChunk.trimEnd().lines().lastOrNull().orEmpty())
                    if (!isAfterStatementHeader && hasOptionMarkers && prevEndsQuestionBlock) {
                        confirmedIndices.add(startIdx to rawNum)
                    }
                }
            }

            if (confirmedIndices.isNotEmpty()) {
                for (i in confirmedIndices.indices) {
                    val start = confirmedIndices[i].first
                    val qNum = confirmedIndices[i].second
                    val end = if (i + 1 < confirmedIndices.size) confirmedIndices[i + 1].first else bodyText.length
                    val chunk = bodyText.substring(start, end).trim()
                    if (chunk.isNotBlank()) validatedBlocks.add(Triple(start, qNum, chunk))
                }
            } else {
                validatedBlocks.add(Triple(0, "1", bodyText))
            }
        } else {
            // Single unnumbered block fallback
            validatedBlocks.add(Triple(0, "1", bodyText))
        }

        val drafts = mutableListOf<OfflinePyqDraft>()
        var activePassageContext = ""
        var activeYear = defaultYear

        val total = validatedBlocks.size
        val useFastIndex = total > 150
        val fastDupIndex = if (useFastIndex) OfflineSubjectMapper.BatchDuplicateIndex(existingQuestions) else null
        for ((idx, triple) in validatedBlocks.withIndex()) {
            val (blockStartOffset, qNum, rawBlock) = triple
            if (idx % 25 == 0) {
                onProgress(idx, total)
                yield()
            }

            // Detect year override inside/above block (only in non-verbatim mode to keep file values exact)
            if (!preserveVerbatim) {
                detectYearInText(rawBlock)?.let { activeYear = it }
            }

            // Extract passage if a passage block precedes the question (only in non-verbatim mode)
            if (!preserveVerbatim) {
                val passageMatch = Regex("(?is)(?:Directions?\\s*\\([^)]*\\)\\s*:?|Read the following passage[^\\n]*:?|Passage\\s*:|ગદ્યખંડ\\s*:|परिच्छेद\\s*:)\\s*(.+?)(?=\\n\\s*(?:Q\\.?\\s*\\d+|\\d{1,6}[.)]\\s+|પ્રશ્ન|प्रश्न))")
                    .find(rawBlock)
                if (passageMatch != null) {
                    activePassageContext = passageMatch.groupValues[1].trim()
                }
            }

            val parsed = parseSingleNormalBlock(
                rawBlock = rawBlock,
                qNum = qNum,
                tempId = "${importMode.lowercase()}_${idx}_${UUID.randomUUID().toString().take(6)}",
                examCategory = defaultExamCategory,
                examYear = activeYear,
                sourceLabel = defaultSourceLabel,
                pageNumber = resolvePageForOffset(blockStartOffset, pageMarkers, defaultPageNumber),
                detachedAnswer = detachedAnswerMap[qNum],
                detachedExplanation = detachedExpMap[qNum],
                passageContext = if (preserveVerbatim) "" else activePassageContext,
                crossedPageBoundary = crossPageBoundaryOffsets.any { it in blockStartOffset..(blockStartOffset + rawBlock.length) },
                subjects = subjects,
                microthemes = microthemes,
                existingQuestions = existingQuestions,
                earlierDrafts = if (useFastIndex) emptyList() else drafts,
                importMode = importMode,
                fastDupIndex = fastDupIndex,
                preserveVerbatim = preserveVerbatim,
                explicitSubject = defaultSubject,
                explicitTopic = defaultTopic,
                explicitPaper = defaultPaper
            )
            if (parsed != null) {
                drafts.add(parsed)
            }
        }
        onProgress(total, total)
        return drafts
    }

    /**
     * Mode 3: Structured Bulk Text Exact-Tag Parser (100% Offline).
     * Supports: YEAR:, EXAM:, SUBJECT:, TOPIC:, SOURCE:, PAGE:, QUESTION:, STATEMENTS:,
     * OPTIONS:, A..F, ANSWER:, EXPLANATION:, ADDITIONAL NOTES:, END QUESTION.
     * Supports 100/500+ items with chunked yielding and zero fabricated answers.
     */
    suspend fun parseStructuredBulkText(
        rawText: String,
        defaultExamCategory: String = OfflineExamCategory.UPSC.code,
        defaultSourceLabel: String = "Structured Bulk Import",
        subjects: List<SubjectEntity> = emptyList(),
        microthemes: List<MicrothemeEntity> = emptyList(),
        existingQuestions: List<PyqQuestionEntity> = emptyList(),
        onProgress: suspend (Int, Int) -> Unit = { _, _ -> }
    ): List<OfflinePyqDraft> {
        val normalizedRaw = rawText.removePrefix("\uFEFF")
        if (normalizedRaw.isBlank()) return emptyList()
        val lines = normalizedRaw.replace("\r\n", "\n").replace("\r", "\n").lines()

        // Split lines into question records terminated by END QUESTION or implicitly by new YEAR:/QUESTION:
        val rawRecords = mutableListOf<List<String>>()
        var currentLines = mutableListOf<String>()
        var hasQuestionInCurrent = false

        val endTagRegex = Regex("(?i)^\\s*END\\s+QUESTION\\s*:?\\s*$")
        val questionTagRegex = Regex("(?i)^\\s*QUESTION\\s*:")
        val yearTagRegex = Regex("(?i)^\\s*YEAR\\s*:")

        for (line in lines) {
            if (endTagRegex.matches(line)) {
                if (currentLines.any { it.isNotBlank() }) {
                    rawRecords.add(currentLines.toList())
                }
                currentLines = mutableListOf()
                hasQuestionInCurrent = false
                continue
            }
            if ((questionTagRegex.containsMatchIn(line) || yearTagRegex.containsMatchIn(line)) && hasQuestionInCurrent) {
                // Previous record didn't have END QUESTION -> flush safely
                val hasContent = currentLines.any { it.isNotBlank() }
                if (hasContent && (questionTagRegex.containsMatchIn(line) || currentLines.any { questionTagRegex.containsMatchIn(it) })) {
                    rawRecords.add(currentLines.toList())
                    currentLines = mutableListOf()
                    hasQuestionInCurrent = false
                }
            }
            if (questionTagRegex.containsMatchIn(line)) {
                hasQuestionInCurrent = true
            }
            currentLines.add(line)
        }
        if (currentLines.any { it.isNotBlank() }) {
            rawRecords.add(currentLines.toList())
        }

        val drafts = mutableListOf<OfflinePyqDraft>()
        val total = rawRecords.size
        val useFastIndex = total > 150
        val fastDupIndex = if (useFastIndex) OfflineSubjectMapper.BatchDuplicateIndex(existingQuestions) else null

        val hasExplicitQuestionTag = normalizedRaw.contains(Regex("(?i)^\\s*QUESTION\\s*:", RegexOption.MULTILINE))
        if (hasExplicitQuestionTag) {
            for ((idx, recLines) in rawRecords.withIndex()) {
                if (idx % 25 == 0) {
                    onProgress(idx, total)
                    yield()
                }
                val parsed = parseStructuredRecord(
                    lines = recLines,
                    index = idx,
                    defaultExamCategory = defaultExamCategory,
                    defaultSourceLabel = defaultSourceLabel,
                    subjects = subjects,
                    microthemes = microthemes,
                    existingQuestions = existingQuestions,
                    earlierDrafts = if (useFastIndex) emptyList() else drafts,
                    fastDupIndex = fastDupIndex
                )
                if (parsed != null) {
                    drafts.add(parsed)
                }
            }
        }

        // Smart verbatim fallback: if the uploaded .txt file / pasted text has NO QUESTION:/END QUESTION
        // tags (or tagged pass yielded nothing), extract any leading file-level header tags (YEAR:, EXAM:,
        // SUBJECT:, TOPIC:, PAPER:, SOURCE:) and parse the questions verbatim with NO text cleaning and
        // NO auto-guessed topics or subjects.
        if (drafts.isEmpty()) {
            val (headerDefaults, bodyText) = extractLeadingFileHeaderTags(normalizedRaw.replace("\r\n", "\n").replace("\r", "\n"))
            val resolvedExamCat = if (headerDefaults.exam.isNotBlank()) {
                val upper = headerDefaults.exam.uppercase()
                when {
                    upper.contains("GPSC") -> OfflineExamCategory.GPSC.code
                    upper.contains("UPSC") -> OfflineExamCategory.UPSC.code
                    else -> headerDefaults.exam
                }
            } else {
                defaultExamCategory
            }
            val fallbackDrafts = parseNormalBulkText(
                rawText = bodyText,
                applyTextCleaner = false,
                defaultExamCategory = resolvedExamCat,
                defaultYear = headerDefaults.year,
                defaultSourceLabel = headerDefaults.source.ifBlank { defaultSourceLabel },
                subjects = subjects,
                microthemes = microthemes,
                existingQuestions = existingQuestions,
                importMode = "STRUCTURED_AUTO_FALLBACK",
                preserveVerbatim = true,
                defaultSubject = headerDefaults.subject,
                defaultTopic = headerDefaults.topic,
                defaultPaper = headerDefaults.paper,
                onProgress = onProgress
            )
            if (fallbackDrafts.isNotEmpty()) {
                onProgress(fallbackDrafts.size, fallbackDrafts.size)
                return fallbackDrafts
            }
        }
        onProgress(total, total)
        return drafts
    }

    private data class LeadingFileHeader(
        val year: Int = 0,
        val exam: String = "",
        val subject: String = "",
        val topic: String = "",
        val paper: String = "",
        val source: String = ""
    )

    private fun extractLeadingFileHeaderTags(text: String): Pair<LeadingFileHeader, String> {
        val headerTagRegex = Regex(
            "(?i)^\\s*(YEAR|EXAM|SUBJECT|TOPIC|SUBTOPIC|MICROTHEME|CHAPTER|UNIT|TAG|PAPER|SOURCE)\\s*:\\s*(.*)$"
        )
        val lines = text.lines()
        var year = 0
        var exam = ""
        var subject = ""
        var topic = ""
        var paper = ""
        var source = ""
        var consumeUntil = 0
        var sawAnyTag = false

        for ((idx, line) in lines.withIndex()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                if (sawAnyTag) {
                    consumeUntil = idx + 1
                    break
                }
                continue
            }
            val m = headerTagRegex.find(trimmed) ?: break
            sawAnyTag = true
            consumeUntil = idx + 1
            val tag = m.groupValues[1].uppercase()
            val value = m.groupValues[2].trim()
            when (tag) {
                "YEAR" -> year = OfflineBulkTextCleaner.normalizeIndicDigits(value).toIntOrNull()
                    ?: Regex("(19\\d{2}|20\\d{2})").find(value)?.value?.toIntOrNull() ?: 0
                "EXAM" -> exam = value
                "SUBJECT" -> subject = value
                "TOPIC", "SUBTOPIC", "MICROTHEME", "CHAPTER", "UNIT", "TAG" -> {
                    if (tag == "TOPIC" || topic.isBlank()) topic = value
                }
                "PAPER" -> paper = value
                "SOURCE" -> source = value
            }
        }

        if (!sawAnyTag) return LeadingFileHeader() to text
        val remaining = lines.drop(consumeUntil).joinToString("\n").trim()
        return if (remaining.isBlank()) {
            LeadingFileHeader() to text
        } else {
            LeadingFileHeader(year, exam, subject, topic, paper, source) to remaining
        }
    }

    private fun parseStructuredRecord(
        lines: List<String>,
        index: Int,
        defaultExamCategory: String,
        defaultSourceLabel: String,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>,
        existingQuestions: List<PyqQuestionEntity>,
        earlierDrafts: List<OfflinePyqDraft>,
        fastDupIndex: OfflineSubjectMapper.BatchDuplicateIndex? = null
    ): OfflinePyqDraft? {
        var year = 0
        var examRaw = ""
        var paperRaw = ""
        var subjectRaw = ""
        var topicRaw = ""
        var sourceRaw = ""
        var pageNum = 0
        val questionBuf = StringBuilder()
        val statementsBuf = mutableListOf<String>()
        val optionsMap = linkedMapOf<String, String>()
        var answerRaw = ""
        val expBuf = StringBuilder()
        val notesBuf = StringBuilder()

        var activeSection = "" // QUESTION, STATEMENTS, OPTIONS, EXPLANATION, NOTES
        var currentOptionKey = ""

        val tagRegex = Regex(
            "(?i)^\\s*(YEAR|EXAM|PAPER|SUBJECT|TOPIC|SUBTOPIC|MICROTHEME|CHAPTER|UNIT|TAG|SOURCE|PAGE|QUESTION|STATEMENTS|OPTIONS|ANSWER|EXPLANATION|ADDITIONAL\\s+NOTES|NOTES)\\s*:\\s*(.*)$"
        )
        val optLineRegex = optLineRegexFull
        val hasLetterOptions = recordHasLetterOptions(lines)

        for (rawLine in lines) {
            val line = rawLine.trimEnd()
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                when (activeSection) {
                    "QUESTION" -> if (questionBuf.isNotEmpty()) questionBuf.append('\n')
                    "EXPLANATION" -> if (expBuf.isNotEmpty()) expBuf.append('\n')
                    "NOTES" -> if (notesBuf.isNotEmpty()) notesBuf.append('\n')
                }
                continue
            }

            val tagMatch = tagRegex.find(trimmed)
            if (tagMatch != null) {
                val tag = tagMatch.groupValues[1].uppercase().replace(Regex("\\s+"), " ")
                val value = tagMatch.groupValues[2].trim()
                currentOptionKey = ""
                when (tag) {
                    "YEAR" -> {
                        year = OfflineBulkTextCleaner.normalizeIndicDigits(value).toIntOrNull()
                            ?: Regex("(19\\d{2}|20\\d{2})").find(value)?.value?.toIntOrNull() ?: 0
                        activeSection = ""
                    }
                    "EXAM" -> {
                        examRaw = value
                        activeSection = ""
                    }
                    "PAPER" -> {
                        paperRaw = value
                        activeSection = ""
                    }
                    "SUBJECT" -> {
                        subjectRaw = value
                        activeSection = ""
                    }
                    "TOPIC" -> {
                        topicRaw = value
                        activeSection = ""
                    }
                    "SUBTOPIC", "MICROTHEME", "CHAPTER", "UNIT", "TAG" -> {
                        if (topicRaw.isBlank()) topicRaw = value
                        activeSection = ""
                    }
                    "SOURCE" -> {
                        sourceRaw = value
                        activeSection = ""
                    }
                    "PAGE" -> {
                        pageNum = OfflineBulkTextCleaner.normalizeIndicDigits(value).toIntOrNull() ?: 0
                        activeSection = ""
                    }
                    "QUESTION" -> {
                        activeSection = "QUESTION"
                        if (value.isNotBlank()) questionBuf.append(value)
                    }
                    "STATEMENTS" -> {
                        activeSection = "STATEMENTS"
                        if (value.isNotBlank()) statementsBuf.add(value)
                    }
                    "OPTIONS" -> {
                        activeSection = "OPTIONS"
                        if (value.isNotBlank()) {
                            val optM = optLineRegex.find(value)
                            if (optM != null) {
                                val key = optionKeyFromMatch(optM)
                                if (key.isNotBlank()) {
                                    optionsMap[key] = optionTextFromMatch(optM)
                                    currentOptionKey = key
                                }
                            }
                        }
                    }
                    "ANSWER" -> {
                        answerRaw = value
                        activeSection = "ANSWER"
                    }
                    "EXPLANATION" -> {
                        activeSection = "EXPLANATION"
                        if (value.isNotBlank()) expBuf.append(value)
                    }
                    "ADDITIONAL NOTES", "NOTES" -> {
                        activeSection = "NOTES"
                        if (value.isNotBlank()) notesBuf.append(value)
                    }
                }
                continue
            }

            // Detect option lines even if OPTIONS: tag was omitted after QUESTION:
            // Letter markers (A. / (a) / A: / A -) are options everywhere outside
            // the answer/explanation sections. Numbered markers (1. / (1)) are only
            // trusted inside an explicit OPTIONS section or when the record itself
            // shows no letter options and no statements lead-in — otherwise "1." is
            // a numbered statement or the question number.
            val optMatch = when (activeSection) {
                "OPTIONS" -> optLineRegex.find(trimmed)
                "QUESTION", "" -> {
                    val allowNumbers = questionBuf.isNotEmpty() &&
                        numberedOptionsAllowed(questionBuf.toString(), hasLetterOptions)
                    (if (allowNumbers) optLineRegex else optLineRegexLetterOnly).find(trimmed)
                }
                // Numbered lines inside STATEMENTS belong to the statement list.
                "STATEMENTS" -> optLineRegexLetterOnly.find(trimmed)
                else -> null
            }

            if (optMatch != null) {
                val key = optionKeyFromMatch(optMatch)
                if (key.isNotBlank()) {
                    activeSection = "OPTIONS"
                    currentOptionKey = key
                    optionsMap[key] = optionTextFromMatch(optMatch)
                    continue
                }
            }

            // Append continuation lines
            when (activeSection) {
                "QUESTION" -> {
                    if (questionBuf.isNotEmpty() && !questionBuf.endsWith('\n')) questionBuf.append('\n')
                    questionBuf.append(trimmed)
                }
                "STATEMENTS" -> statementsBuf.add(trimmed)
                "OPTIONS" -> {
                    if (currentOptionKey.isNotBlank()) {
                        optionsMap[currentOptionKey] = "${optionsMap[currentOptionKey].orEmpty()} $trimmed".trim()
                    }
                }
                "EXPLANATION" -> {
                    if (expBuf.isNotEmpty() && !expBuf.endsWith('\n')) expBuf.append('\n')
                    expBuf.append(trimmed)
                }
                "NOTES" -> {
                    if (notesBuf.isNotEmpty() && !notesBuf.endsWith('\n')) notesBuf.append('\n')
                    notesBuf.append(trimmed)
                }
                "ANSWER" -> if (answerRaw.isBlank()) answerRaw = trimmed
                else -> {
                    if (questionBuf.isNotEmpty()) questionBuf.append('\n')
                    questionBuf.append(trimmed)
                    activeSection = "QUESTION"
                }
            }
        }

        val qText = questionBuf.toString().trim()
        if (qText.isBlank() && optionsMap.isEmpty()) return null

        val extractedStatements = if (statementsBuf.isNotEmpty()) statementsBuf else extractStatementsFromStem(qText)
        val cleanAnswer = normalizeAnswerLetter(answerRaw)
        val explanation = expBuf.toString().trim()
        val notes = notesBuf.toString().trim()

        val (examCat, examName) = if (examRaw.isNotBlank()) {
            val upper = examRaw.uppercase()
            when {
                upper.contains("GPSC") -> OfflineExamCategory.GPSC.code to examRaw
                upper.contains("UPSC") -> OfflineExamCategory.UPSC.code to examRaw
                else -> OfflineExamCategory.OTHER.code to examRaw
            }
        } else {
            defaultExamCategory to defaultExamCategory
        }

        val combinedForMap = "$qText ${optionsMap.values.joinToString(" ")} $explanation"
        val detectedLang = OfflineSubjectMapper.detectScriptLanguage(combinedForMap)
        val (subjId, subjName) = OfflineSubjectMapper.mapSubject(
            explicitSubject = subjectRaw,
            questionAndContext = combinedForMap,
            subjects = subjects,
            allowKeywordGuess = false
        )
        val (resolvedTopic, microIds) = OfflineSubjectMapper.suggestTopicAndMicrothemes(
            explicitTopic = topicRaw,
            questionText = qText,
            explanation = explanation,
            subjectId = subjId,
            microthemes = microthemes,
            autoSuggestFromBody = false
        )

        val extraOpts = optionsMap.entries
            .filter { it.key !in listOf("A", "B", "C", "D") && it.value.isNotBlank() }
            .map { ExtraOptionItem(it.key, it.value) }

        val qType = detectQuestionType(qText, extractedStatements, optionsMap, detectedLang)
        var draft = OfflinePyqDraft(
            tempId = "struct_${index}_${UUID.randomUUID().toString().take(6)}",
            examCategory = examCat,
            examName = examName,
            examYear = year,
            paper = paperRaw.ifBlank { if (examCat == "GPSC") "GPSC Prelims" else "Prelims GS" },
            sourceLabel = sourceRaw.ifBlank { defaultSourceLabel },
            pageNumber = pageNum,
            questionNumber = (index + 1).toString(),
            subjectId = subjId,
            subjectName = subjName,
            topicName = resolvedTopic,
            suggestedMicrothemeIds = microIds,
            questionType = qType.code,
            questionText = qText,
            statements = extractedStatements,
            optionA = optionsMap["A"].orEmpty(),
            optionB = optionsMap["B"].orEmpty(),
            optionC = optionsMap["C"].orEmpty(),
            optionD = optionsMap["D"].orEmpty(),
            extraOptions = extraOpts,
            correctOption = cleanAnswer,
            explanation = explanation,
            additionalNotes = notes,
            detectedLanguage = detectedLang,
            importMode = "STRUCTURED_TEXT"
        )
        draft = PyqOptionAndNoiseSanitizer.sanitizeDraft(draft)

        val dupMatch = if (fastDupIndex != null) {
            fastDupIndex.checkAndRegister(draft)?.let {
                OfflineSubjectMapper.DuplicateMatch(it.first, it.second, isExact = true)
            }
        } else {
            OfflineSubjectMapper.findDuplicateMatchDetailed(draft, existingQuestions, earlierDrafts)
        }
        draft = applyDuplicateMatch(draft, dupMatch)
        return finalizeDraftStatus(draft, extraReviewReasons = emptyList())
    }

    private fun parseSingleNormalBlock(
        rawBlock: String,
        qNum: String,
        tempId: String,
        examCategory: String,
        examYear: Int,
        sourceLabel: String,
        pageNumber: Int,
        detachedAnswer: String?,
        detachedExplanation: String?,
        passageContext: String,
        crossedPageBoundary: Boolean,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>,
        existingQuestions: List<PyqQuestionEntity>,
        earlierDrafts: List<OfflinePyqDraft>,
        importMode: String,
        fastDupIndex: OfflineSubjectMapper.BatchDuplicateIndex? = null,
        preserveVerbatim: Boolean = false,
        explicitSubject: String = "",
        explicitTopic: String = "",
        explicitPaper: String = ""
    ): OfflinePyqDraft? {
        val cleanedBlock = rawBlock
            .replace(Regex("^\\s*(?:Q\\.?\\s*|Ques\\.?\\s*|Question\\s+|પ્રશ્ન\\s*|प्रश्न\\s*)?[\\d૦-૯०-९]{1,6}[.)\\]:-]?\\s*"), "")
            .trim()
        if (cleanedBlock.length < 6) return null

        val lines = cleanedBlock.lines()
        val optLineRegex = optLineRegexFull
        val hasLetterOptions = recordHasLetterOptions(lines)
        val inlineAnsRegex = Regex(
            "(?i)^\\s*(?:Correct\\s*Answer|Answer|Ans\\.?|સાચો\\s*જવાબ|જવાબ|सही\\s*उत्तर|उत्तर)\\s*[:.\\-–]?\\s*(.*)$"
        )
        val inlineExpRegex = Regex(
            "(?i)^\\s*(?:Explanation|Solution|Rationale|Exp\\.?|સમજૂતી|સ્પષ્ટીકરણ|વ્યાખ્યા|व्याख्या|स्पष्टीकरण)\\s*[:.\\-–]?\\s*(.*)$"
        )
        val inlineNotesRegex = Regex(
            "(?i)^\\s*(?:Additional\\s*Notes?|Extra\\s*Notes?|Notes?|વધારાની\\s*નોંધ|નોંધ|टिप्पणी)\\s*[:.\\-–]?\\s*(.*)$"
        )

        val stemLines = mutableListOf<String>()
        val optionsMap = linkedMapOf<String, String>()
        val expLines = mutableListOf<String>()
        val notesLines = mutableListOf<String>()
        var inlineAnsRaw = ""

        var section = "STEM" // STEM, OPT, ANS, EXP, NOTES
        var currentOptKey = ""

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                if (section == "STEM" && stemLines.isNotEmpty()) stemLines.add("")
                else if (section == "EXP" && expLines.isNotEmpty()) expLines.add("")
                continue
            }

            val expMatch = inlineExpRegex.find(trimmed)
            if (expMatch != null) {
                section = "EXP"
                expMatch.groupValues[1].trim().takeIf { it.isNotBlank() }?.let { expLines.add(it) }
                continue
            }
            val notesMatch = inlineNotesRegex.find(trimmed)
            if (notesMatch != null && (optionsMap.isNotEmpty() || inlineAnsRaw.isNotBlank())) {
                section = "NOTES"
                notesMatch.groupValues[1].trim().takeIf { it.isNotBlank() }?.let { notesLines.add(it) }
                continue
            }
            val ansMatch = inlineAnsRegex.find(trimmed)
            if (ansMatch != null) {
                section = "ANS"
                val ansPayload = ansMatch.groupValues[1].trim()
                val extracted = normalizeAnswerLetter(ansPayload)
                if (extracted.isNotBlank()) inlineAnsRaw = extracted
                // Check if explanation immediately follows the answer token on same line: "Ans: (b) Because..."
                val afterLetter = ansPayload.replace(Regex("^\\(?[A-Fa-fકખગઘચ]\\)?[.):\\s-]*"), "").trim()
                if (afterLetter.length > 10 && !afterLetter.equals(extracted, true)) {
                    expLines.add(afterLetter)
                    section = "EXP"
                }
                continue
            }

            val optMatch = when {
                section == "OPT" -> optLineRegex.find(trimmed)
                section == "STEM" -> {
                    val allowNumbers = stemLines.isNotEmpty() &&
                        numberedOptionsAllowed(stemLines.joinToString("\n"), hasLetterOptions)
                    (if (allowNumbers) optLineRegex else optLineRegexLetterOnly).find(trimmed)
                }
                else -> null
            }
            if (optMatch != null) {
                val key = optionKeyFromMatch(optMatch)
                if (key.isNotBlank()) {
                    section = "OPT"
                    currentOptKey = key
                    optionsMap[key] = optionTextFromMatch(optMatch)
                    continue
                }
            }

            when (section) {
                "STEM" -> stemLines.add(trimmed)
                "OPT" -> {
                    if (currentOptKey.isNotBlank()) {
                        optionsMap[currentOptKey] = "${optionsMap[currentOptKey].orEmpty()} $trimmed".trim()
                    } else {
                        stemLines.add(trimmed)
                    }
                }
                "ANS" -> {
                    if (inlineAnsRaw.isBlank()) {
                        inlineAnsRaw = normalizeAnswerLetter(trimmed)
                    } else {
                        expLines.add(trimmed)
                        section = "EXP"
                    }
                }
                "EXP" -> expLines.add(trimmed)
                "NOTES" -> notesLines.add(trimmed)
            }
        }

        var stem = stemLines.joinToString("\n").trim()
        if (passageContext.isNotBlank() &&
            !stem.contains(passageContext.take(30)) &&
            Regex("(?i)(?:above passage|based on the passage|આપેલા ગદ્યખંડ|उपर्युक्त परिच्छेद)").containsMatchIn(stem)
        ) {
            stem = "Passage:\n$passageContext\n\n$stem"
        }

        val statements = extractStatementsFromStem(stem)
        val correctOpt = inlineAnsRaw.ifBlank { detachedAnswer.orEmpty() }
        val explanation = expLines.joinToString("\n").trim().ifBlank { detachedExplanation.orEmpty() }
        val notes = notesLines.joinToString("\n").trim()

        val combined = "$stem ${optionsMap.values.joinToString(" ")} $explanation"
        val detectedLang = OfflineSubjectMapper.detectScriptLanguage(combined)
        val (resolvedExamCat, resolvedExamName) = if (preserveVerbatim || examCategory != OfflineExamCategory.UPSC.code) {
            examCategory to examCategory
        } else {
            OfflineSubjectMapper.detectExamCategory("$sourceLabel $stem")
        }
        val (subjId, subjName) = OfflineSubjectMapper.mapSubject(
            explicitSubject = explicitSubject,
            questionAndContext = combined,
            subjects = subjects,
            allowKeywordGuess = !preserveVerbatim
        )
        val (topicName, microIds) = OfflineSubjectMapper.suggestTopicAndMicrothemes(
            explicitTopic = explicitTopic,
            questionText = stem,
            explanation = explanation,
            subjectId = subjId,
            microthemes = microthemes,
            autoSuggestFromBody = !preserveVerbatim
        )
        val qType = detectQuestionType(stem, statements, optionsMap, detectedLang)
        val extraOpts = optionsMap.entries
            .filter { it.key !in listOf("A", "B", "C", "D") && it.value.isNotBlank() }
            .map { ExtraOptionItem(it.key, it.value) }

        val extraReasons = mutableListOf<String>()
        if (crossedPageBoundary) {
            extraReasons.add("પૃષ્ઠ સીમા પર વિભાજિત પ્રશ્ન — કૃપા કરીને ચકાસો")
        }
        if (stem.lowercase().contains("shown in the map") || stem.lowercase().contains("given map") ||
            stem.lowercase().contains("diagram") || stem.lowercase().contains("figure above") ||
            stem.lowercase().contains("નકશા") || stem.lowercase().contains("આકૃતિ") ||
            stem.lowercase().contains("मानचित्र") || stem.lowercase().contains("चित्र में")
        ) {
            extraReasons.add("નકશા / ડાયાગ્રામ સંદર્ભ — જરૂર મુજબ છબી જોડી શકો છો")
        }

        var draft = OfflinePyqDraft(
            tempId = tempId,
            examCategory = resolvedExamCat,
            examName = resolvedExamName,
            examYear = examYear,
            paper = explicitPaper.ifBlank { if (resolvedExamCat == "GPSC") "GPSC Prelims" else "Prelims GS" },
            sourceLabel = sourceLabel,
            pageNumber = pageNumber,
            questionNumber = qNum,
            subjectId = subjId,
            subjectName = subjName,
            topicName = topicName,
            suggestedMicrothemeIds = microIds,
            questionType = qType.code,
            questionText = stem,
            statements = statements,
            optionA = optionsMap["A"].orEmpty(),
            optionB = optionsMap["B"].orEmpty(),
            optionC = optionsMap["C"].orEmpty(),
            optionD = optionsMap["D"].orEmpty(),
            extraOptions = extraOpts,
            correctOption = correctOpt,
            explanation = explanation,
            additionalNotes = notes,
            detectedLanguage = detectedLang,
            importMode = importMode
        )
        draft = PyqOptionAndNoiseSanitizer.sanitizeDraft(draft)

        val dupMatch = if (fastDupIndex != null) {
            fastDupIndex.checkAndRegister(draft)?.let {
                OfflineSubjectMapper.DuplicateMatch(it.first, it.second, isExact = true)
            }
        } else {
            OfflineSubjectMapper.findDuplicateMatchDetailed(draft, existingQuestions, earlierDrafts)
        }
        draft = applyDuplicateMatch(draft, dupMatch)
        return finalizeDraftStatus(draft, extraReasons)
    }

    /** Applies an exact duplicate as SKIP and a fuzzy candidate as REVIEW, never silently dropping the latter. */
    fun applyDuplicateMatch(
        draft: OfflinePyqDraft,
        match: OfflineSubjectMapper.DuplicateMatch?
    ): OfflinePyqDraft {
        if (match == null) return draft
        return draft.copy(
            isDuplicate = true,
            duplicateMatchQuestionId = match.questionId,
            duplicateMatchPreview = match.preview,
            duplicateResolution = if (match.isExact) DuplicateResolution.SKIP else DuplicateResolution.REVIEW,
            selected = if (match.isExact) false else draft.selected
        )
    }

    fun finalizeDraftStatus(
        draft: OfflinePyqDraft,
        extraReviewReasons: List<String> = emptyList()
    ): OfflinePyqDraft {
        val reasons = mutableListOf<String>()
        val optCount = draft.allOptionPairs.size
        val missingQ = draft.questionText.isBlank()
        val incompleteOpts = optCount < 2
        val partialOpts = optCount in 2..3
        val missingAns = draft.correctOption.isBlank()

        if (missingQ) reasons.add("પ્રશ્નનું લખાણ ખાલી છે")
        if (incompleteOpts) reasons.add("ઓછામાં ઓછા 2 વિકલ્પો જરૂરી છે")
        if (partialOpts) reasons.add("4માંથી ફક્ત $optCount વિકલ્પો મળ્યા")
        if (missingAns) reasons.add("જવાબ ઉપલબ્ધ નથી (ખાલી રાખેલ)")
        if (draft.isDuplicate) {
            reasons.add(
                if (draft.duplicateResolution == DuplicateResolution.NOT_DUPLICATE) {
                    "✓ ડુપ્લિકેટ નહીં — નિશ્ચિત; નવા પ્રશ્ન તરીકે ઉમેરાશે"
                } else {
                    draft.duplicateMatchPreview.ifBlank { "ડુપ્લિકેટ પ્રશ્ન" }
                }
            )
        }
        reasons.addAll(extraReviewReasons)

        val status = when {
            missingQ || incompleteOpts -> DraftStatus.INCOMPLETE_QUESTION
            partialOpts -> DraftStatus.MISSING_OPTIONS
            draft.isDuplicate && draft.duplicateResolution !in setOf(
                DuplicateResolution.SAVE_SEPARATE,
                DuplicateResolution.NOT_DUPLICATE
            ) -> DraftStatus.DUPLICATE_QUESTION
            missingAns -> DraftStatus.MISSING_ANSWER
            extraReviewReasons.isNotEmpty() && !draft.reviewedByUser -> DraftStatus.NEEDS_REVIEW
            else -> DraftStatus.SUCCESSFULLY_PARSED
        }

        val defaultSelected = when (status) {
            DraftStatus.INCOMPLETE_QUESTION -> false
            DraftStatus.DUPLICATE_QUESTION -> when (draft.duplicateResolution) {
                DuplicateResolution.SKIP -> false
                DuplicateResolution.REVIEW -> draft.selected
                DuplicateResolution.SAVE_SEPARATE -> true
                DuplicateResolution.NOT_DUPLICATE -> true
            }
            else -> draft.selected
        }

        return draft.copy(
            status = status,
            statusReasons = reasons.distinct(),
            selected = defaultSelected
        )
    }

    fun normalizeAnswerLetter(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        val lower = trimmed.lowercase()
        if (lower in setOf("none", "na", "n/a", "null", "-", "--", "unknown", "missing", "નથી", "नहीं")) {
            return ""
        }
        val m = Regex("^\\(?([A-Fa-fકખગઘચ])\\)?(?:[.)\\s:-].*)?$").find(trimmed)
        if (m != null) {
            return mapOptionLetter(m.groupValues[1])
        }
        val innerM = Regex("(?:option|ans|answer|વિકલ્પ|જવાબ|उत्तर)?\\s*\\(?([A-Fa-fકખગઘચ])\\)?", RegexOption.IGNORE_CASE).find(trimmed)
        return innerM?.groupValues?.get(1)?.let { mapOptionLetter(it) }.orEmpty()
    }

    fun extractStatementsFromStem(stem: String): List<String> {
        // ASCII + Gujarati + Devanagari digits, or Roman numerals, each own line:
        // "1. …" / "૧. …" / "९. …" / "I." …
        val stmtRegex = Regex("(?m)^\\s*(?:([1-9૧-૯०-९])\\.|(I{1,3}|IV|V|VI)\\.)\\s+(.+)$")
        return stmtRegex.findAll(stem).map { m ->
            val prefix = m.groupValues[1].ifBlank { m.groupValues[2] }
            "$prefix. ${m.groupValues[3].trim()}"
        }.toList()
    }

    fun detectQuestionType(
        stem: String,
        statements: List<String>,
        options: Map<String, String>,
        detectedLanguage: String
    ): OfflineQuestionType {
        val lower = "$stem ${options.values.joinToString(" ")}".lowercase()
        return when {
            // 1–5. Column matching: 2 or 3 columns × (how-many-pairs / elimination).
            isColumnMatch(lower) -> when {
                hasThreeColumns(lower) && isHowManyPairsCorrect(lower) ->
                    OfflineQuestionType.THREE_COLUMN_HOW_MANY_CORRECT
                hasThreeColumns(lower) ->
                    OfflineQuestionType.THREE_COLUMN_ELIMINATION
                isHowManyPairsCorrect(lower) ->
                    OfflineQuestionType.TWO_COLUMN_HOW_MANY_CORRECT
                else ->
                    OfflineQuestionType.TWO_COLUMN_ELIMINATION
            }

            // 6–10. Assertion-Reason: 3 statements vs 2 statements.
            isAssertionReason(lower) -> when {
                statements.size >= 3 -> OfflineQuestionType.THREE_STATEMENT_ASSERT_REASON
                else -> OfflineQuestionType.TWO_STATEMENT_ASSERT_REASON
            }

            // 11. Five or more numbered statements.
            statements.size >= 5 -> OfflineQuestionType.FIVE_OR_MORE_STATEMENTS

            // 12. Four numbered statements — always elimination-style options.
            statements.size == 4 -> OfflineQuestionType.FOUR_STATEMENT_ELIMINATION

            // 13–15. Three numbered statements: pair options → counting options → elimination.
            statements.size == 3 -> {
                val optionText = options.values.joinToString(" ").lowercase()
                when {
                    // Pair options may sit in the parsed option cells or, when the whole
                    // question is one block of text, inline in the stem itself.
                    options.values.count { isPairOption(it) } >= 2 || isPairOption(lower) ->
                        OfflineQuestionType.THREE_STATEMENT_PAIR_OPTIONS
                    isCountingOptions(optionText) || isCountingOptions(lower) ||
                        lower.contains("how many") || lower.contains("કેટલા") ->
                        OfflineQuestionType.THREE_STATEMENT_HOW_MANY_CORRECT
                    else -> OfflineQuestionType.THREE_STATEMENT_ELIMINATION
                }
            }

            // 16. Two numbered statements — standard 2-statement options.
            statements.size == 2 -> OfflineQuestionType.TWO_STATEMENT_STANDARD

            // 17. One statement or no statements at all — the direct one-liner.
            else -> OfflineQuestionType.DIRECT_SINGLE_STATEMENT
        }
    }

    /** True when the text is a column/list matching question (List-I/List-II…, જોડકાં, match). */
    private fun isColumnMatch(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("match the following") || lower.contains("match list") ||
            lower.contains("list-i") || lower.contains("list i") || lower.contains("list-ii") ||
            lower.contains("list ii") || lower.contains("list-iii") || lower.contains("list iii") ||
            lower.contains("જોડકાં") || lower.contains("જોડકા") || lower.contains("જોડો") ||
            lower.contains("સૂચિ") || lower.contains("सूची") ||
            lower.contains("how many pairs") || lower.contains("how many of the above pairs") ||
            lower.contains("how many of these pairs") || lower.contains("pairs are correct") ||
            lower.contains("pair is correct") || lower.contains("pair are correct") ||
            lower.contains("કેટલા જોડકાં") || lower.contains("કેટલી જોડી") ||
            lower.contains("કેટલા જોડા")
    }

    /** True when the matching question uses three columns (List-I, List-II and List-III). */
    private fun hasThreeColumns(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("list-iii") || lower.contains("list iii") ||
            lower.contains("list i, list ii") || lower.contains("list i,list ii") ||
            lower.contains("three column") || lower.contains("3 column") ||
            lower.contains("ત્રણ કોલમ") || lower.contains("3 કોલમ")
    }

    /** True when the matching question asks "how many pairs are correct?" instead of elimination. */
    private fun isHowManyPairsCorrect(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("how many pairs") || lower.contains("how many of the above pairs") ||
            lower.contains("how many of these pairs") || lower.contains("how many of the pairs") ||
            lower.contains("pairs are correct") || lower.contains("pair are correct") ||
            lower.contains("pair is correct") ||
            lower.contains("કેટલા જોડકાં સાચા") || lower.contains("કેટલી જોડી સાચી") ||
            lower.contains("કેટલા જોડા સાચા")
    }

    /** True when the question is an Assertion–Reason (અભિકથન-કારણ) pair. */
    private fun isAssertionReason(text: String): Boolean {
        val lower = text.lowercase()
        return (lower.contains("assertion") && lower.contains("reason")) ||
            (lower.contains("અભિકથન") && lower.contains("કારણ")) ||
            (lower.contains("कथन (a)") && lower.contains("कारण (r)")) ||
            (lower.contains("assertion (a)") && lower.contains("reason (r)")) ||
            (lower.contains("અભિકથન (a)") && lower.contains("કારણ (r)")) ||
            (lower.contains("અભિકથન") && lower.contains("કારણ ("))
    }

    /** True when an option is a *pair* of statements ("1 & 2", "2 and 3", "1 અને 3" — two different). */
    private fun isPairOption(text: String): Boolean {
        val lower = text.lowercase()
        val pairPattern = Regex(
            "\\b(?:1\\s*(?:&|and|અને|और)\\s*[23]|2\\s*(?:&|and|અને|और)\\s*[13]|" +
                "3\\s*(?:&|and|અને|और)\\s*[12]|[23]\\s*(?:&|and|અને|और)\\s*1|" +
                "[13]\\s*(?:&|and|અને|और)\\s*2|[12]\\s*(?:&|and|અને|और)\\s*3)\\b"
        )
        return pairPattern.containsMatchIn(lower)
    }

    /** True when options are the "only one / only two / all three / none" counting style. */
    private fun isCountingOptions(text: String): Boolean {
        val lower = text.lowercase()
        return Regex(
            "\\b(?:only\\s*(?:one|two|three|1|2|3)|(?:one|two|three)\\s*only|" +
                "all\\s*(?:three|1,\\s*2,\\s*3)|none|neither|both)\\b"
        ).containsMatchIn(lower) ||
            Regex("ફક્ત\\s*(?:એક|બે|ત્રણ|1|2|3)|એકપણ\\s*નહીં|બંને|બધા\\s*વિધાન|ત્રણેય").containsMatchIn(lower)
    }

    private fun extractDetachedAnswerKey(text: String): Triple<String, Map<String, String>, Map<String, String>> {
        val headerRegex = Regex("(?im)^\\s*(?:Answer\\s*Key|Answers|Official\\s*Key|જવાબ\\s*કી|જવાબો|उत्तर\\s*कुंजी)\\s*:?\\s*$")
        val m = headerRegex.find(text) ?: return Triple(text, emptyMap(), emptyMap())

        val body = text.substring(0, m.range.first).trim()
        val keySection = text.substring(m.range.last + 1).trim()
        val ansMap = mutableMapOf<String, String>()
        val expMap = mutableMapOf<String, String>()

        val entryRegex = Regex("(?:Q\\.?\\s*)?([\\d૦-૯०-९]{1,4})\\s*[.):\\-–]\\s*\\(?([A-Fa-fકખગઘચ])\\)?([^\\n]*)")
        for (line in keySection.lines()) {
            val matches = entryRegex.findAll(line).toList()
            if (matches.size > 1) {
                for (em in matches) {
                    val qn = OfflineBulkTextCleaner.normalizeIndicDigits(em.groupValues[1])
                    val ans = mapOptionLetter(em.groupValues[2])
                    if (ans.isNotBlank()) ansMap[qn] = ans
                }
            } else if (matches.size == 1) {
                val em = matches[0]
                val qn = OfflineBulkTextCleaner.normalizeIndicDigits(em.groupValues[1])
                val ans = mapOptionLetter(em.groupValues[2])
                val note = em.groupValues[3].trim().removePrefix("-").removePrefix(":").trim()
                if (ans.isNotBlank()) ansMap[qn] = ans
                if (note.length > 4) expMap[qn] = note
            }
        }
        return Triple(body, ansMap, expMap)
    }

    private fun detectYearInText(text: String): Int? {
        val norm = OfflineBulkTextCleaner.normalizeIndicDigits(text.take(180))
        val m = Regex("\\b(199\\d|200\\d|201\\d|202[0-9])\\b").find(norm)
        return m?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun resolvePageForOffset(offset: Int, pageMarkers: Map<IntRange, Int>, fallbackPage: Int): Int {
        for ((range, page) in pageMarkers) {
            if (offset in range) return page
        }
        return fallbackPage
    }
}
