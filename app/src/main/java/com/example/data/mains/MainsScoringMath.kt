package com.example.data.mains

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.round

object MainsScoringMath {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun detectAnswerLanguage(text: String): AnswerLanguage {
        var gujaratiChars = 0
        var devanagariChars = 0
        var latinChars = 0
        for (ch in text) {
            when (ch.code) {
                in 0x0A80..0x0AFF -> gujaratiChars++
                in 0x0900..0x097F -> devanagariChars++
                in 'A'.code..'Z'.code, in 'a'.code..'z'.code -> latinChars++
            }
        }
        return when {
            gujaratiChars >= 6 && gujaratiChars >= devanagariChars -> AnswerLanguage.GU
            devanagariChars >= 6 -> AnswerLanguage.HI
            else -> AnswerLanguage.EN
        }
    }

    fun countWords(text: String): Int =
        text.trim().split(Regex("\\s+")).count { it.isNotBlank() }

    /**
     * Rounds marks to nearest 0.25 (quarter mark), matching real UPSC/GPSC evaluation sheets
     * such as 11.75/20, 1.25/2, 8.5/13, 0.75/2.
     */
    fun roundToQuarter(value: Double): Double =
        round(value * 4.0) / 4.0

    fun formatMark(value: Double): String {
        val rounded = roundToQuarter(value)
        return when {
            rounded % 1.0 == 0.0 -> rounded.toInt().toString()
            (rounded * 10.0) % 1.0 == 0.0 -> String.format(java.util.Locale.US, "%.1f", rounded)
            else -> String.format(java.util.Locale.US, "%.2f", rounded)
        }
    }

    /**
     * Computes Likho-style 4-part score breakdown summing cleanly to maxMarks:
     * - Introduction & Context: 10% (2/20, 1.5/15, 1/10)
     * - Core Body Content:      65% (13/20, 9.75/15, 6.5/10)
     * - Structure & Presentation: 15% (3/20, 2.25/15, 1.5/10)
     * - Way Forward & Conclusion: 10% (2/20, 1.5/15, 1/10)
     */
    fun compute4PartBreakdown(
        maxMarks: Double,
        intro: SectionFeedback,
        body: SectionFeedback,
        conclusion: SectionFeedback,
        structurePct: Int,
        scoreOutOf100: Double
    ): ScoreBreakdown4Part {
        val safeMax = maxMarks.coerceIn(1.0, 250.0)
        val introMax = roundToQuarter(safeMax * 0.10).coerceAtLeast(0.25)
        val structMax = roundToQuarter(safeMax * 0.15).coerceAtLeast(0.25)
        val conclMax = roundToQuarter(safeMax * 0.10).coerceAtLeast(0.25)
        val bodyMax = roundToQuarter((safeMax - introMax - structMax - conclMax).coerceAtLeast(0.5))

        val introRatio = if (intro.maxScore > 0) (intro.score.toDouble() / intro.maxScore).coerceIn(0.0, 1.0) else (scoreOutOf100 / 100.0)
        val bodyRatio = if (body.maxScore > 0) (body.score.toDouble() / body.maxScore).coerceIn(0.0, 1.0) else (scoreOutOf100 / 100.0)
        val conclRatio = if (conclusion.maxScore > 0) (conclusion.score.toDouble() / conclusion.maxScore).coerceIn(0.0, 1.0) else (scoreOutOf100 / 100.0)
        val structRatio = (structurePct.coerceIn(0, 100) / 100.0)

        return ScoreBreakdown4Part(
            introScore = roundToQuarter(introRatio * introMax).coerceIn(0.0, introMax),
            introMax = introMax,
            bodyScore = roundToQuarter(bodyRatio * bodyMax).coerceIn(0.0, bodyMax),
            bodyMax = bodyMax,
            structureScore = roundToQuarter(structRatio * structMax).coerceIn(0.0, structMax),
            structureMax = structMax,
            conclusionScore = roundToQuarter(conclRatio * conclMax).coerceIn(0.0, conclMax),
            conclusionMax = conclMax
        )
    }

    fun parse4PartBreakdown(obj: JSONObject?, fallback: ScoreBreakdown4Part, maxMarks: Double): ScoreBreakdown4Part {
        if (obj == null) return fallback
        val safeMax = maxMarks.coerceIn(1.0, 250.0)
        val iMax = obj.optDouble("introMax", fallback.introMax).takeIf { !it.isNaN() && it > 0 } ?: fallback.introMax
        val bMax = obj.optDouble("bodyMax", fallback.bodyMax).takeIf { !it.isNaN() && it > 0 } ?: fallback.bodyMax
        val sMax = obj.optDouble("structureMax", fallback.structureMax).takeIf { !it.isNaN() && it > 0 } ?: fallback.structureMax
        val cMax = obj.optDouble("conclusionMax", fallback.conclusionMax).takeIf { !it.isNaN() && it > 0 } ?: fallback.conclusionMax

        val rawTotalMax = iMax + bMax + sMax + cMax
        val scale = if (rawTotalMax > 0 && kotlin.math.abs(rawTotalMax - safeMax) > 0.5) safeMax / rawTotalMax else 1.0

        val niMax = roundToQuarter(iMax * scale).coerceAtLeast(0.25)
        val nbMax = roundToQuarter(bMax * scale).coerceAtLeast(0.25)
        val nsMax = roundToQuarter(sMax * scale).coerceAtLeast(0.25)
        val ncMax = roundToQuarter((safeMax - niMax - nbMax - nsMax).coerceAtLeast(0.25))

        return ScoreBreakdown4Part(
            introScore = roundToQuarter(obj.optDouble("introScore", fallback.introScore) * scale).coerceIn(0.0, niMax),
            introMax = niMax,
            bodyScore = roundToQuarter(obj.optDouble("bodyScore", fallback.bodyScore) * scale).coerceIn(0.0, nbMax),
            bodyMax = nbMax,
            structureScore = roundToQuarter(obj.optDouble("structureScore", fallback.structureScore) * scale).coerceIn(0.0, nsMax),
            structureMax = nsMax,
            conclusionScore = roundToQuarter(obj.optDouble("conclusionScore", fallback.conclusionScore) * scale).coerceIn(0.0, ncMax),
            conclusionMax = ncMax
        )
    }

    fun parsePageAnnotations(arr: JSONArray?, totalPages: Int): List<PageAnnotation> {
        if (arr == null || totalPages <= 0) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val comment = obj.optString("comment").trim()
                if (comment.isBlank()) continue
                val pageNum = obj.optInt("pageNumber", 1).coerceIn(1, totalPages)
                val side = if (obj.optString("side", "RIGHT").equals("LEFT", ignoreCase = true)) "LEFT" else "RIGHT"
                val yStart = obj.optDouble("yStartPct", 0.15).toFloat().coerceIn(0.05f, 0.88f)
                val yEnd = obj.optDouble("yEndPct", (yStart + 0.14f).toDouble()).toFloat().coerceIn(yStart + 0.04f, 0.96f)
                val type = obj.optString("type", "IMPROVE").uppercase().let {
                    if (it in setOf("STRENGTH", "WEAKNESS", "IMPROVE", "FACT_CHECK")) it else "IMPROVE"
                }
                val label = obj.optString("label").trim().ifBlank {
                    when (type) {
                        "STRENGTH" -> "Good"
                        "WEAKNESS" -> "Gap"
                        "FACT_CHECK" -> "Check"
                        else -> "Improve"
                    }
                }
                add(
                    PageAnnotation(
                        pageNumber = pageNum,
                        side = side,
                        yStartPct = yStart,
                        yEndPct = yEnd,
                        type = type,
                        label = label,
                        comment = comment
                    )
                )
            }
        }
    }

    /**
     * Real UPSC CSE topper per-question score benchmarks calibrated to published
     * AIR 1–10 marksheets (2017–2025: GS1 42–49%, GS2 49–53%, GS3 35–43%, GS4/Essay 46–57%).
     * Returns (topperLow, topperHigh, recommendedTimeMinutes).
     */
    fun topperBenchmarkBand(maxMarks: Double, paperType: MainsPaperType): Triple<Double, Double, Int> {
        val safeMax = maxMarks.coerceIn(1.0, 250.0)
        val (lowPct, highPct) = when (paperType) {
            MainsPaperType.GS1 -> 0.45 to 0.56
            MainsPaperType.GS2 -> 0.48 to 0.60
            MainsPaperType.GS3 -> 0.40 to 0.52
            MainsPaperType.GS4 -> 0.50 to 0.62
            MainsPaperType.ESSAY -> 0.48 to 0.60
            MainsPaperType.LANG_EN -> 0.48 to 0.62
            MainsPaperType.LANG_GU -> 0.48 to 0.62
        }
        val low = roundToQuarter(safeMax * lowPct).coerceAtLeast(0.25)
        val high = roundToQuarter(safeMax * highPct).coerceIn(low + 0.25, safeMax)
        val timeMin = when {
            paperType == MainsPaperType.ESSAY -> 90
            safeMax <= 10.5 -> 7
            safeMax <= 15.5 -> 11
            safeMax <= 20.5 -> 14
            else -> ((safeMax / 15.0) * 11.0).toInt().coerceIn(7, 90)
        }
        return Triple(low, high, timeMin)
    }

    fun detectDirectiveWord(questionText: String): String {
        val q = questionText.trim()
        val pairs = listOf(
            Regex("\\bcritically\\s+(examine|analy[sz]e|evaluate|assess)\\b", RegexOption.IGNORE_CASE) to "Critically Examine",
            Regex("\\b(evaluate|assess)\\b", RegexOption.IGNORE_CASE) to "Evaluate",
            Regex("\\bcompare\\b|\\bcontrast\\b|\\bdistinguish\\b", RegexOption.IGNORE_CASE) to "Compare",
            Regex("\\bcomment\\b|ટિપ્પણી|टिप्पणी", RegexOption.IGNORE_CASE) to "Comment",
            Regex("\\belucidate\\b|\\billustrate\\b|\\bsubstantiate\\b|સ્પષ્ટ કરો", RegexOption.IGNORE_CASE) to "Elucidate",
            Regex("\\benumerate\\b|\\blist\\b|યાદી", RegexOption.IGNORE_CASE) to "Enumerate",
            Regex("\\bjustify\\b|ન્યાયી ઠેરવો", RegexOption.IGNORE_CASE) to "Justify",
            Regex("\\bexamine\\b|તપાસો|परीक्षण", RegexOption.IGNORE_CASE) to "Examine",
            Regex("\\banaly[sz]e\\b|વિશ્લેષણ|विश्लेषण", RegexOption.IGNORE_CASE) to "Analyse",
            Regex("\\bdiscuss\\b|ચર્ચા|चर्चा", RegexOption.IGNORE_CASE) to "Discuss",
            Regex("\\bexplain\\b|સમજાવો|समझाइए", RegexOption.IGNORE_CASE) to "Explain",
            Regex("વિવેચનાત્મક", RegexOption.IGNORE_CASE) to "Critically Examine",
            Regex("મૂલ્યાંકન", RegexOption.IGNORE_CASE) to "Evaluate"
        )
        return pairs.firstOrNull { (regex, _) -> regex.containsMatchIn(q) }?.second ?: "Discuss"
    }

    fun parseAnalysisSummary(
        obj: JSONObject?,
        wordCount: Int,
        wordLimit: Int,
        strengths: List<String>,
        gaps: List<String>,
        topImprovements: List<String>,
        summaryVerdict: String,
        structureScore: Int,
        contentScore: Int,
        maxMarks: Double = 15.0,
        paperType: MainsPaperType = MainsPaperType.GS2,
        questionText: String = ""
    ): AnswerAnalysisSummary {
        val computedWordStatus = when {
            wordLimit > 0 && wordCount > (wordLimit * 1.10).toInt() -> "EXCEEDED"
            wordLimit > 0 && wordCount < (wordLimit * 0.65).toInt() -> "UNDER"
            else -> "OPTIMAL"
        }
        val (defLow, defHigh, defTime) = topperBenchmarkBand(maxMarks, paperType)
        val defDirective = if (questionText.isNotBlank()) detectDirectiveWord(questionText) else ""
        if (obj == null) {
            return AnswerAnalysisSummary(
                strengthsHighlights = strengths.take(3),
                weaknessesHighlights = gaps.take(3),
                valueAdditions = topImprovements.take(3),
                wordLimitStatus = computedWordStatus,
                presentationRating = structureScore.coerceIn(0, 100),
                relevanceRating = contentScore.coerceIn(0, 100),
                hasIntroduction = structureScore >= 30,
                hasSubheadings = structureScore >= 50,
                hasDataOrArticles = contentScore >= 55,
                hasExamplesOrDiagrams = contentScore >= 60,
                hasConclusion = structureScore >= 40,
                suggestions = topImprovements.ifEmpty { gaps.take(4) },
                finalVerdict = summaryVerdict,
                directiveWord = defDirective,
                directiveCompliance = "",
                directiveFeedback = "",
                topperScoreLow = defLow,
                topperScoreHigh = defHigh,
                topperGapNote = "",
                beforeAfterUpgrades = emptyList(),
                diagramSuggestion = "",
                recommendedTimeMinutes = defTime
            )
        }
        val parsedLow = obj.optDouble("topperScoreLow", defLow).takeIf { !it.isNaN() && it > 0.0 }?.let { roundToQuarter(it).coerceIn(0.25, maxMarks) } ?: defLow
        val parsedHigh = obj.optDouble("topperScoreHigh", defHigh).takeIf { !it.isNaN() && it > 0.0 }?.let { roundToQuarter(it).coerceIn(parsedLow, maxMarks) } ?: defHigh.coerceAtLeast(parsedLow)
        val rawCompliance = obj.optString("directiveCompliance").trim().uppercase().let {
            if (it in setOf("FULL", "PARTIAL", "MISSED")) it else ""
        }
        return AnswerAnalysisSummary(
            strengthsHighlights = parseStringArray(obj, "strengthsHighlights").ifEmpty { strengths.take(3) },
            weaknessesHighlights = parseStringArray(obj, "weaknessesHighlights").ifEmpty { gaps.take(3) },
            valueAdditions = parseStringArray(obj, "valueAdditions").ifEmpty { topImprovements.take(3) },
            wordLimitStatus = obj.optString("wordLimitStatus", computedWordStatus).uppercase().let {
                if (it in setOf("EXCEEDED", "OPTIMAL", "UNDER")) it else computedWordStatus
            },
            presentationRating = obj.optInt("presentationRating", structureScore).coerceIn(0, 100),
            relevanceRating = obj.optInt("relevanceRating", contentScore).coerceIn(0, 100),
            hasIntroduction = obj.optBoolean("hasIntroduction", structureScore >= 30),
            hasSubheadings = obj.optBoolean("hasSubheadings", structureScore >= 50),
            hasDataOrArticles = obj.optBoolean("hasDataOrArticles", contentScore >= 55),
            hasExamplesOrDiagrams = obj.optBoolean("hasExamplesOrDiagrams", contentScore >= 60),
            hasConclusion = obj.optBoolean("hasConclusion", structureScore >= 40),
            suggestions = parseStringArray(obj, "suggestions").ifEmpty { topImprovements.ifEmpty { gaps.take(4) } },
            finalVerdict = obj.optString("finalVerdict").trim().ifBlank { summaryVerdict },
            directiveWord = obj.optString("directiveWord").trim().ifBlank { defDirective },
            directiveCompliance = rawCompliance,
            directiveFeedback = obj.optString("directiveFeedback").trim(),
            topperScoreLow = parsedLow,
            topperScoreHigh = parsedHigh,
            topperGapNote = obj.optString("topperGapNote").trim(),
            beforeAfterUpgrades = parseStringArray(obj, "beforeAfterUpgrades").take(4),
            diagramSuggestion = obj.optString("diagramSuggestion").trim(),
            recommendedTimeMinutes = obj.optInt("recommendedTimeMinutes", defTime).coerceIn(3, 120)
        )
    }

    fun buildDefaultAnalysisSummary(record: MainsEvaluationRecord): AnswerAnalysisSummary {
        val wordCount = record.resolvedWordCount()
        val computedWordStatus = when {
            record.wordLimit > 0 && wordCount > (record.wordLimit * 1.10).toInt() -> "EXCEEDED"
            record.wordLimit > 0 && wordCount < (record.wordLimit * 0.65).toInt() -> "UNDER"
            else -> "OPTIMAL"
        }
        val effectiveStruct = if (record.structureScore > 0) record.structureScore else record.scoreOutOf100.toInt()
        val effectiveContent = if (record.contentScore > 0) record.contentScore else record.scoreOutOf100.toInt()
        val paper = MainsPaperType.entries.find { it.code.equals(record.paperType, true) } ?: MainsPaperType.GS2
        val (defLow, defHigh, defTime) = topperBenchmarkBand(record.maxMarks, paper)
        return AnswerAnalysisSummary(
            strengthsHighlights = record.strengths.take(3),
            weaknessesHighlights = record.gaps.take(3),
            valueAdditions = record.keywordsMissing.take(3).ifEmpty { record.topImprovements.take(3) },
            wordLimitStatus = computedWordStatus,
            presentationRating = effectiveStruct.coerceIn(0, 100),
            relevanceRating = effectiveContent.coerceIn(0, 100),
            hasIntroduction = effectiveStruct >= 30,
            hasSubheadings = effectiveStruct >= 50,
            hasDataOrArticles = record.keywordsUsed.isNotEmpty() || effectiveContent >= 55,
            hasExamplesOrDiagrams = effectiveContent >= 60,
            hasConclusion = effectiveStruct >= 40,
            suggestions = record.topImprovements.ifEmpty { record.gaps.take(4) },
            finalVerdict = record.summaryVerdict,
            directiveWord = detectDirectiveWord(record.questionText),
            topperScoreLow = defLow,
            topperScoreHigh = defHigh,
            recommendedTimeMinutes = defTime
        )
    }

    fun expectedRubricSpec(paperType: MainsPaperType, questionText: String): List<Pair<String, Int>> {
        val isCaseStudy = paperType == MainsPaperType.GS4 && (
            questionText.contains("case", ignoreCase = true) ||
                questionText.contains("situation", ignoreCase = true) ||
                questionText.contains("dilemma", ignoreCase = true) ||
                questionText.contains("કેસ", ignoreCase = true) ||
                questionText.contains("પરિસ્થિતિ", ignoreCase = true) ||
                questionText.length > 350
            )
        return when {
            paperType == MainsPaperType.ESSAY -> listOf(
                "Theme Understanding & Thesis" to 20,
                "Multi-Dimensional Breadth (PESTEL)" to 25,
                "Philosophical Depth & Critical Analysis" to 20,
                "Coherence, Transitions & Flow" to 20,
                "Language, Examples & Quotes" to 15
            )
            isCaseStudy -> listOf(
                "Stakeholders & Ethical Issues" to 25,
                "Options & Merit-Demerit Analysis" to 25,
                "Practical & Ethical Justification" to 30,
                "Constitutional & Philosophical Values" to 15,
                "Structure, Tone & Word Limit" to 5
            )
            paperType == MainsPaperType.LANG_EN || paperType == MainsPaperType.LANG_GU -> listOf(
                "Language Accuracy (Grammar, Spelling & Syntax)" to 30,
                "Comprehension / Demand Fidelity" to 25,
                "Vocabulary, Idiom & Expression" to 20,
                "Structure, Coherence & Presentation" to 15,
                "Word Limit & Format Compliance" to 10
            )
            else -> listOf(
                "Demand of the Question" to 25,
                "Content Accuracy & Depth" to 30,
                "Structure & Coherence" to 15,
                "Examples, Data & Constitutional/Committee Citations" to 15,
                "Presentation & Clarity" to 10,
                "Word Limit Adherence" to 5
            )
        }
    }

    fun computeScoreOutOf100(rubricItems: List<RubricItem>): Double {
        if (rubricItems.isEmpty()) return 0.0
        val totalMax = rubricItems.sumOf { it.maxScore.coerceAtLeast(1) }
        val rawSum = rubricItems.sumOf { item ->
            item.score.coerceIn(0.0, item.maxScore.toDouble())
        }
        val normalized = if (totalMax == 100) {
            rawSum
        } else {
            (rawSum / totalMax.toDouble()) * 100.0
        }
        return (round(normalized.coerceIn(0.0, 100.0) * 10.0) / 10.0)
    }

    fun scaleScore(scoreOutOf100: Double, maxMarks: Double): Double {
        if (maxMarks <= 0.0) return 0.0
        val clamped100 = scoreOutOf100.coerceIn(0.0, 100.0)
        val raw = (clamped100 / 100.0) * maxMarks
        return (round(raw.coerceIn(0.0, maxMarks) * 10.0) / 10.0)
    }

    fun normalizeForQuoteMatch(text: String): String =
        text.replace(Regex("\\s+"), " ").trim().lowercase()

    fun filterValidAnnotations(
        annotations: List<InlineAnnotation>,
        answerText: String
    ): List<InlineAnnotation> {
        val normalizedAnswer = normalizeForQuoteMatch(answerText)
        if (normalizedAnswer.isBlank()) return emptyList()
        return annotations.mapNotNull { ann ->
            val qNorm = normalizeForQuoteMatch(ann.quote)
            if (qNorm.length >= 4 && normalizedAnswer.contains(qNorm)) {
                ann.copy(quote = ann.quote.trim(), comment = ann.comment.trim())
            } else {
                null
            }
        }
    }

    fun buildRubricItemsFromJson(
        obj: JSONObject,
        paperType: MainsPaperType,
        questionText: String,
        isOffTopicOrBlank: Boolean
    ): List<RubricItem> {
        if (isOffTopicOrBlank) {
            return expectedRubricSpec(paperType, questionText).map { (name, max) ->
                RubricItem(
                    criterion = name,
                    maxScore = max,
                    score = 0.0,
                    reason = "જવાબ પ્રશ્નના સંદર્ભમાં નથી અથવા ખાલી છે."
                )
            }
        }
        val expected = expectedRubricSpec(paperType, questionText)
        val arr = obj.optJSONArray("rubric")
        if (arr == null || arr.length() == 0) {
            return expected.map { (name, max) ->
                RubricItem(criterion = name, maxScore = max, score = 0.0, reason = "No breakdown returned.")
            }
        }
        val parsed = (0 until arr.length()).mapNotNull { i ->
            val item = arr.optJSONObject(i) ?: return@mapNotNull null
            val crit = item.optString("criterion").trim().ifBlank { return@mapNotNull null }
            val maxScore = item.optInt("maxScore", 0).coerceIn(1, 100)
            val score = item.optDouble("score", 0.0).coerceIn(0.0, maxScore.toDouble())
            val reason = item.optString("reason").trim()
            RubricItem(criterion = crit, maxScore = maxScore, score = score, reason = reason)
        }
        return if (parsed.isNotEmpty()) parsed else expected.map { (name, max) ->
            RubricItem(name, max, 0.0, "")
        }
    }

    fun parseSectionFeedback(obj: JSONObject?, defaultMax: Int): SectionFeedback {
        if (obj == null) return SectionFeedback(maxScore = defaultMax)
        val maxS = obj.optInt("maxScore", defaultMax).coerceIn(1, 100)
        val sc = obj.optInt("score", 0).coerceIn(0, maxS)
        return SectionFeedback(
            score = sc,
            maxScore = maxS,
            reviewedText = obj.optString("reviewedText").trim(),
            feedback = obj.optString("feedback").trim(),
            suggestedRewrite = obj.optString("suggestedRewrite").trim()
        )
    }

    fun parseStringArray(obj: JSONObject, key: String): List<String> {
        val arr = obj.optJSONArray(key) ?: return emptyList()
        return (0 until arr.length())
            .map { arr.optString(it).trim() }
            .filter { it.isNotBlank() }
    }

    private val ASPECT_VERDICTS = setOf("GOOD", "PARTIAL", "MISSING")
    private val ASPECT_POINT_KINDS = setOf("CORRECT", "IMPROVE", "MISSING", "FACT_CHECK")

    /**
     * Parses the mentor-style part-wise review (`aspectReviews`) — each aspect
     * mirrors one part of the student's answer with pinpointed ✓/✗ points.
     * Tolerant of missing/blank entries so older AI responses keep working.
     */
    fun parseAspectReviews(arr: JSONArray?): List<AspectReview> {
        if (arr == null) return emptyList()
        val out = mutableListOf<AspectReview>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val aspect = o.optString("aspect").trim()
            if (aspect.isBlank()) continue
            val verdictRaw = o.optString("verdict", "PARTIAL").trim().uppercase()
            val verdict = verdictRaw.takeIf { it in ASPECT_VERDICTS } ?: "PARTIAL"
            val ptsArr = o.optJSONArray("points")
            val points = buildList {
                if (ptsArr != null) {
                    for (j in 0 until ptsArr.length()) {
                        val p = ptsArr.optJSONObject(j) ?: continue
                        val kindRaw = p.optString("kind", "IMPROVE").trim().uppercase()
                        val kind = kindRaw.takeIf { it in ASPECT_POINT_KINDS } ?: "IMPROVE"
                        val text = p.optString("text").trim()
                        if (text.isNotBlank()) add(AspectReviewPoint(kind = kind, text = text))
                    }
                }
            }
            if (points.isEmpty()) continue
            out.add(AspectReview(aspect = aspect, verdict = verdict, points = points))
        }
        return out
    }

    fun parseAndValidateEvaluationJson(
        rawJson: String,
        answerText: String,
        paperType: MainsPaperType,
        questionText: String,
        maxMarks: Double,
        expectedLang: AnswerLanguage,
        modelUsed: String,
        promptTokens: Int,
        outputTokens: Int,
        answerLanguageCode: String = expectedLang.code,
        wordLimit: Int = paperType.defaultWordLimit
    ): Result<MainsEvaluationResult> = runCatching {
        val trimmedAnswer = answerText.trim()
        val obj = JSONObject(rawJson)
        val aiBlankFlag = obj.optBoolean("isOffTopicOrBlank", false)
        val isEffectivelyBlank = countWords(trimmedAnswer) < 5
        val offTopicOrBlank = aiBlankFlag || isEffectivelyBlank

        val rubricItems = buildRubricItemsFromJson(obj, paperType, questionText, offTopicOrBlank)
        val score100 = if (offTopicOrBlank) {
            minOf(computeScoreOutOf100(rubricItems), 5.0)
        } else {
            computeScoreOutOf100(rubricItems)
        }
        val scaled = scaleScore(score100, maxMarks)

        val rawAnnotationsArr = obj.optJSONArray("annotations")
        val rawAnnotations = buildList {
            if (rawAnnotationsArr != null) {
                for (i in 0 until rawAnnotationsArr.length()) {
                    val item = rawAnnotationsArr.optJSONObject(i) ?: continue
                    val quote = item.optString("quote")
                    val type = item.optString("type", "IMPROVE").uppercase()
                    val comment = item.optString("comment")
                    if (quote.isNotBlank() && comment.isNotBlank()) {
                        add(InlineAnnotation(quote = quote, type = type, comment = comment))
                    }
                }
            }
        }
        val verifiedAnnotations = filterValidAnnotations(rawAnnotations, trimmedAnswer)

        val introSec = parseSectionFeedback(obj.optJSONObject("intro"), 15)
        val bodySec = parseSectionFeedback(obj.optJSONObject("body"), 70)
        val conclSec = parseSectionFeedback(obj.optJSONObject("conclusion"), 15)

        val derivedStruct = run {
            val secMax = (introSec.maxScore + bodySec.maxScore + conclSec.maxScore).coerceAtLeast(1)
            (((introSec.score + bodySec.score + conclSec.score).toDouble() / secMax) * 100.0).toInt().coerceIn(0, 100)
        }
        val derivedContent = rubricItems.firstOrNull {
            it.criterion.contains("Content", ignoreCase = true) || it.criterion.contains("Analysis", ignoreCase = true)
        }?.let { ((it.score / it.maxScore.coerceAtLeast(1)) * 100.0).toInt().coerceIn(0, 100) }
            ?: score100.toInt().coerceIn(0, 100)

        val rawStructScore = if (obj.has("structureScore")) obj.optInt("structureScore", derivedStruct) else derivedStruct
        val rawContentScore = if (obj.has("contentScore")) obj.optInt("contentScore", derivedContent) else derivedContent
        val rawKeywordsScore = if (obj.has("keywordsScore")) obj.optInt("keywordsScore", score100.toInt()) else score100.toInt()

        val finalStructScore = if (offTopicOrBlank) 0 else rawStructScore.coerceIn(0, 100)
        val finalContentScore = if (offTopicOrBlank) 0 else rawContentScore.coerceIn(0, 100)
        val finalKeywordsScore = if (offTopicOrBlank) 0 else rawKeywordsScore.coerceIn(0, 100)

        val keywordsUsed = if (offTopicOrBlank) emptyList() else parseStringArray(obj, "keywordsUsed").distinct()
        val keywordsMissing = parseStringArray(obj, "keywordsMissing").distinct()
        val strengths = parseStringArray(obj, "strengths")
        val gaps = parseStringArray(obj, "gaps")
        val topImprovements = parseStringArray(obj, "topImprovements").take(3)
        val summaryVerdict = obj.optString("summaryVerdict").trim()
        val words = countWords(trimmedAnswer)

        val fallbackBreakdown = compute4PartBreakdown(
            maxMarks = maxMarks,
            intro = introSec,
            body = bodySec,
            conclusion = conclSec,
            structurePct = finalStructScore,
            scoreOutOf100 = score100
        )
        val breakdown = if (offTopicOrBlank) {
            fallbackBreakdown.copy(introScore = 0.0, bodyScore = 0.0, structureScore = 0.0, conclusionScore = 0.0)
        } else {
            parse4PartBreakdown(obj.optJSONObject("breakdown4Part"), fallbackBreakdown, maxMarks)
        }

        val analysis = parseAnalysisSummary(
            obj = obj.optJSONObject("analysisSummary"),
            wordCount = words,
            wordLimit = wordLimit,
            strengths = strengths,
            gaps = gaps,
            topImprovements = topImprovements,
            summaryVerdict = summaryVerdict,
            structureScore = finalStructScore,
            contentScore = finalContentScore,
            maxMarks = maxMarks,
            paperType = paperType,
            questionText = questionText
        )

        MainsEvaluationResult(
            isOffTopicOrBlank = offTopicOrBlank,
            detectedLanguage = expectedLang.code,
            answerLanguageCode = answerLanguageCode,
            detectedQuestion = questionText,
            detectedWordCount = words,
            detectedMaxMarks = maxMarks,
            scoreOutOf100 = score100,
            scaledMarks = scaled,
            breakdown4Part = breakdown,
            rubricItems = rubricItems,
            demandAnswered = parseStringArray(obj, "demandAnswered"),
            demandMissed = parseStringArray(obj, "demandMissed"),
            intro = introSec,
            body = bodySec,
            conclusion = conclSec,
            annotations = verifiedAnnotations,
            analysisSummary = analysis,
            aspectReviews = parseAspectReviews(obj.optJSONArray("aspectReviews")),
            strengths = strengths,
            gaps = gaps,
            topImprovements = topImprovements,
            doubtfulClaims = parseStringArray(obj, "doubtfulClaims"),
            modelAnswer = obj.optString("modelAnswer").trim(),
            summaryVerdict = summaryVerdict,
            structureScore = finalStructScore,
            structureFeedback = obj.optString("structureFeedback").trim(),
            contentScore = finalContentScore,
            contentFeedback = obj.optString("contentFeedback").trim(),
            keywordsScore = finalKeywordsScore,
            keywordsFeedback = obj.optString("keywordsFeedback").trim(),
            keywordsUsed = keywordsUsed,
            keywordsMissing = keywordsMissing,
            promptVersion = MAINS_EVAL_PROMPT_VERSION,
            modelUsed = modelUsed,
            promptTokens = promptTokens,
            outputTokens = outputTokens
        )
    }

    /**
     * Parses a multimodal Vision evaluation JSON response supporting 1 question (SINGLE) or
     * multiple questions (MULTIPLE / FULL_PAPER) detected across handwritten answer sheet pages.
     */
    fun parseVisionEvaluationJson(
        rawJson: String,
        config: EvaluationSetupConfig,
        totalPages: Int,
        questionOverride: String,
        maxMarksOverride: Double?,
        wordLimitOverride: Int?,
        modelUsed: String,
        promptTokens: Int,
        outputTokens: Int
    ): Result<List<MainsEvaluationResult>> = runCatching {
        val root = JSONObject(rawJson)
        val questionsArr = root.optJSONArray("questions")
        require(questionsArr != null && questionsArr.length() > 0) {
            "AI મૂલ્યાંકન પરિણામમાં કોઈ પ્રશ્ન મળ્યો નથી."
        }
        val paperType = config.effectivePaperTypeForFirestore
        val langOpt = config.languageOption

        buildList {
            for (i in 0 until questionsArr.length()) {
                val qObj = questionsArr.optJSONObject(i) ?: continue
                val qNumber = qObj.optInt("questionNumber", i + 1).coerceAtLeast(1)
                val detectedQ = qObj.optString("detectedQuestion").trim()
                val resolvedQuestion = when {
                    i == 0 && questionOverride.isNotBlank() -> questionOverride.trim()
                    detectedQ.isNotBlank() -> detectedQ
                    else -> "Question $qNumber (${config.contextBadge})"
                }
                val aiMarks = qObj.optDouble("detectedMaxMarks", 0.0).takeIf { !it.isNaN() && it > 0.0 }
                val resolvedMaxMarks = when {
                    i == 0 && maxMarksOverride != null && maxMarksOverride > 0.0 -> maxMarksOverride
                    aiMarks != null -> aiMarks.coerceIn(1.0, 250.0)
                    else -> config.defaultMarks
                }
                val aiWordLimit = qObj.optInt("detectedWordLimit", 0).takeIf { it >= 50 }
                val resolvedWordLimit = when {
                    i == 0 && wordLimitOverride != null && wordLimitOverride >= 50 -> wordLimitOverride
                    aiWordLimit != null -> aiWordLimit.coerceIn(50, 2500)
                    else -> config.defaultWordLimit
                }

                val extractedText = qObj.optString("extractedAnswerText").trim()
                val aiWordCount = qObj.optInt("detectedWordCount", 0)
                val resolvedWordCount = if (aiWordCount > 0) aiWordCount else countWords(extractedText)
                val isBlank = qObj.optBoolean("isOffTopicOrBlank", false) ||
                    (resolvedWordCount < 5 && qObj.optJSONArray("pageAnnotations")?.length() == 0)

                val rubricItems = buildRubricItemsFromJson(qObj, paperType, resolvedQuestion, isBlank)
                val introSec = parseSectionFeedback(qObj.optJSONObject("intro"), 15)
                val bodySec = parseSectionFeedback(qObj.optJSONObject("body"), 70)
                val conclSec = parseSectionFeedback(qObj.optJSONObject("conclusion"), 15)

                val score100 = if (isBlank) {
                    minOf(computeScoreOutOf100(rubricItems), 5.0)
                } else {
                    computeScoreOutOf100(rubricItems)
                }

                val derivedStruct = run {
                    val secMax = (introSec.maxScore + bodySec.maxScore + conclSec.maxScore).coerceAtLeast(1)
                    (((introSec.score + bodySec.score + conclSec.score).toDouble() / secMax) * 100.0).toInt().coerceIn(0, 100)
                }
                val derivedContent = rubricItems.firstOrNull {
                    it.criterion.contains("Content", ignoreCase = true) || it.criterion.contains("Analysis", ignoreCase = true)
                }?.let { ((it.score / it.maxScore.coerceAtLeast(1)) * 100.0).toInt().coerceIn(0, 100) }
                    ?: score100.toInt().coerceIn(0, 100)

                val finalStruct = if (isBlank) 0 else qObj.optInt("structureScore", derivedStruct).coerceIn(0, 100)
                val finalContent = if (isBlank) 0 else qObj.optInt("contentScore", derivedContent).coerceIn(0, 100)
                val finalKeywords = if (isBlank) 0 else qObj.optInt("keywordsScore", score100.toInt()).coerceIn(0, 100)

                val fallbackBreakdown = compute4PartBreakdown(
                    maxMarks = resolvedMaxMarks,
                    intro = introSec,
                    body = bodySec,
                    conclusion = conclSec,
                    structurePct = finalStruct,
                    scoreOutOf100 = score100
                )
                val breakdown = if (isBlank) {
                    fallbackBreakdown.copy(introScore = 0.0, bodyScore = 0.0, structureScore = 0.0, conclusionScore = 0.0)
                } else {
                    parse4PartBreakdown(qObj.optJSONObject("breakdown4Part"), fallbackBreakdown, resolvedMaxMarks)
                }

                val scaledMarks = if (isBlank) {
                    0.0
                } else {
                    roundToQuarter(breakdown.totalScore).coerceIn(0.0, resolvedMaxMarks)
                }
                val effectiveScore100 = if (isBlank) 0.0 else (round((scaledMarks / resolvedMaxMarks) * 1000.0) / 10.0).coerceIn(0.0, 100.0)

                val strengths = parseStringArray(qObj, "strengths")
                val gaps = parseStringArray(qObj, "gaps")
                val topImprovements = parseStringArray(qObj, "topImprovements").take(3)
                val summaryVerdict = qObj.optString("summaryVerdict").trim()
                val pageAnnotations = parsePageAnnotations(qObj.optJSONArray("pageAnnotations"), totalPages)
                val analysis = parseAnalysisSummary(
                    obj = qObj.optJSONObject("analysisSummary"),
                    wordCount = resolvedWordCount,
                    wordLimit = resolvedWordLimit,
                    strengths = strengths,
                    gaps = gaps,
                    topImprovements = topImprovements,
                    summaryVerdict = summaryVerdict,
                    structureScore = finalStruct,
                    contentScore = finalContent,
                    maxMarks = resolvedMaxMarks,
                    paperType = paperType,
                    questionText = resolvedQuestion
                )

                val rawInlineArr = qObj.optJSONArray("annotations")
                val rawInline = buildList {
                    if (rawInlineArr != null) {
                        for (k in 0 until rawInlineArr.length()) {
                            val a = rawInlineArr.optJSONObject(k) ?: continue
                            val q = a.optString("quote")
                            val c = a.optString("comment")
                            val t = a.optString("type", "IMPROVE").uppercase()
                            if (q.isNotBlank() && c.isNotBlank()) add(InlineAnnotation(q, t, c))
                        }
                    }
                }
                val verifiedInline = if (extractedText.isNotBlank()) filterValidAnnotations(rawInline, extractedText) else emptyList()

                add(
                    MainsEvaluationResult(
                        isOffTopicOrBlank = isBlank,
                        detectedLanguage = langOpt.firestoreFallback.code,
                        answerLanguageCode = langOpt.code,
                        detectedQuestion = resolvedQuestion,
                        detectedWordCount = resolvedWordCount,
                        detectedMaxMarks = resolvedMaxMarks,
                        questionNumber = qNumber,
                        extractedAnswerText = extractedText,
                        scoreOutOf100 = effectiveScore100,
                        scaledMarks = scaledMarks,
                        breakdown4Part = breakdown,
                        rubricItems = rubricItems,
                        demandAnswered = parseStringArray(qObj, "demandAnswered"),
                        demandMissed = parseStringArray(qObj, "demandMissed"),
                        intro = introSec,
                        body = bodySec,
                        conclusion = conclSec,
                        annotations = verifiedInline,
                        pageAnnotations = pageAnnotations,
                        aspectReviews = parseAspectReviews(qObj.optJSONArray("aspectReviews")),
                        analysisSummary = analysis,
                        strengths = strengths,
                        gaps = gaps,
                        topImprovements = topImprovements,
                        doubtfulClaims = parseStringArray(qObj, "doubtfulClaims"),
                        modelAnswer = qObj.optString("modelAnswer").trim(),
                        summaryVerdict = summaryVerdict,
                        structureScore = finalStruct,
                        structureFeedback = qObj.optString("structureFeedback").trim(),
                        contentScore = finalContent,
                        contentFeedback = qObj.optString("contentFeedback").trim(),
                        keywordsScore = finalKeywords,
                        keywordsFeedback = qObj.optString("keywordsFeedback").trim(),
                        keywordsUsed = if (isBlank) emptyList() else parseStringArray(qObj, "keywordsUsed").distinct(),
                        keywordsMissing = parseStringArray(qObj, "keywordsMissing").distinct(),
                        promptVersion = MAINS_EVAL_PROMPT_VERSION,
                        modelUsed = modelUsed,
                        promptTokens = promptTokens,
                        outputTokens = outputTokens
                    )
                )
            }
        }.also { list ->
            require(list.isNotEmpty()) { "AI મૂલ્યાંકન પરિણામ ખાલી છે." }
        }
    }

    fun resultToRecord(
        evalId: String,
        userId: String,
        paperType: MainsPaperType,
        questionText: String,
        topicTag: String,
        maxMarks: Double,
        wordLimit: Int,
        answerText: String,
        inputMode: String,
        ocrConfidenceNote: String,
        parentEvalId: String,
        pyqId: String,
        result: MainsEvaluationResult,
        examType: String = "UPSC",
        paperCategory: String = when (paperType) {
            MainsPaperType.ESSAY -> "ESSAY"
            MainsPaperType.LANG_EN, MainsPaperType.LANG_GU -> "LANGUAGE"
            else -> "GS"
        },
        optionalSubject: String = "",
        evalScope: String = "SINGLE",
        localPagePaths: List<String> = emptyList(),
        questionGroupId: String = "",
        questionNumber: Int = result.questionNumber
    ): MainsEvaluationRecord {
        val safeMax = (if (result.detectedMaxMarks > 0.0) result.detectedMaxMarks else maxMarks).coerceIn(1.0, 250.0)
        val effectiveQuestion = questionText.trim().ifBlank { result.detectedQuestion.trim() }
        val effectiveAnswer = answerText.trim().ifBlank { result.extractedAnswerText.trim() }
        val effectiveWords = if (result.detectedWordCount > 0) result.detectedWordCount else countWords(effectiveAnswer)
        val breakdown = result.breakdown4Part ?: compute4PartBreakdown(
            maxMarks = safeMax,
            intro = result.intro,
            body = result.body,
            conclusion = result.conclusion,
            structurePct = result.structureScore,
            scoreOutOf100 = result.scoreOutOf100
        )
        val analysis = result.analysisSummary ?: parseAnalysisSummary(
            obj = null,
            wordCount = effectiveWords,
            wordLimit = wordLimit,
            strengths = result.strengths,
            gaps = result.gaps,
            topImprovements = result.topImprovements,
            summaryVerdict = result.summaryVerdict,
            structureScore = result.structureScore,
            contentScore = result.contentScore,
            maxMarks = safeMax,
            paperType = paperType,
            questionText = effectiveQuestion
        )
        val safeLangFallback = AnswerLanguage.fromCode(result.detectedLanguage).code
        val langCode = result.answerLanguageCode.ifBlank { safeLangFallback }
        return MainsEvaluationRecord(
            id = evalId,
            userId = userId,
            paperType = paperType.code,
            examType = examType,
            paperCategory = paperCategory,
            optionalSubject = optionalSubject.trim(),
            evalScope = evalScope,
            questionText = effectiveQuestion,
            topicTag = topicTag.trim(),
            maxMarks = safeMax,
            wordLimit = wordLimit.coerceIn(50, 2500),
            wordCount = effectiveWords,
            language = safeLangFallback,
            answerLanguageCode = langCode,
            answerText = effectiveAnswer,
            inputMode = inputMode,
            ocrConfidenceNote = ocrConfidenceNote,
            scoreOutOf100 = result.scoreOutOf100,
            scaledMarks = result.scaledMarks.coerceIn(0.0, safeMax),
            breakdownJson = encodeBreakdown4Part(breakdown),
            rubricJson = encodeRubric(result.rubricItems),
            demandAnswered = result.demandAnswered,
            demandMissed = result.demandMissed,
            introJson = encodeSection(result.intro),
            bodyJson = encodeSection(result.body),
            conclusionJson = encodeSection(result.conclusion),
            annotationsJson = encodeAnnotations(result.annotations),
            pageAnnotationsJson = encodePageAnnotations(result.pageAnnotations),
            aspectReviewsJson = encodeAspectReviews(result.aspectReviews),
            analysisJson = encodeAnalysisSummary(analysis),
            strengths = result.strengths,
            gaps = result.gaps,
            topImprovements = result.topImprovements,
            doubtfulClaims = result.doubtfulClaims,
            modelAnswer = result.modelAnswer,
            summaryVerdict = result.summaryVerdict,
            structureScore = result.structureScore,
            structureFeedback = result.structureFeedback,
            contentScore = result.contentScore,
            contentFeedback = result.contentFeedback,
            keywordsScore = result.keywordsScore,
            keywordsFeedback = result.keywordsFeedback,
            keywordsUsed = result.keywordsUsed,
            keywordsMissing = result.keywordsMissing,
            localPagePathsJson = encodeStringList(localPagePaths),
            questionGroupId = questionGroupId.ifBlank { evalId },
            questionNumber = questionNumber.coerceAtLeast(1),
            promptVersion = result.promptVersion,
            modelUsed = result.modelUsed,
            promptTokens = result.promptTokens,
            outputTokens = result.outputTokens,
            workStatus = EvaluationWorkStatus.COMPLETED.code,
            parentEvalId = parentEvalId,
            pyqId = pyqId
        )
    }

    fun encodeRubric(items: List<RubricItem>): String = json.encodeToString(items)
    fun decodeRubric(raw: String): List<RubricItem> =
        runCatching { json.decodeFromString<List<RubricItem>>(raw) }.getOrDefault(emptyList())

    fun encodeSection(section: SectionFeedback): String = json.encodeToString(section)
    fun decodeSection(raw: String): SectionFeedback =
        runCatching { json.decodeFromString<SectionFeedback>(raw) }.getOrDefault(SectionFeedback())

    fun encodeAnnotations(items: List<InlineAnnotation>): String = json.encodeToString(items)
    fun decodeAnnotations(raw: String): List<InlineAnnotation> =
        runCatching { json.decodeFromString<List<InlineAnnotation>>(raw) }.getOrDefault(emptyList())

    fun encodeBreakdown4Part(breakdown: ScoreBreakdown4Part): String = json.encodeToString(breakdown)
    fun decodeBreakdown4Part(raw: String, fallback: ScoreBreakdown4Part): ScoreBreakdown4Part =
        if (raw.isBlank() || raw == "{}") fallback
        else runCatching { json.decodeFromString<ScoreBreakdown4Part>(raw) }.getOrDefault(fallback)

    fun encodePageAnnotations(items: List<PageAnnotation>): String = json.encodeToString(items)
    fun decodePageAnnotations(raw: String): List<PageAnnotation> =
        runCatching { json.decodeFromString<List<PageAnnotation>>(raw) }.getOrDefault(emptyList())

    fun encodeAspectReviews(items: List<AspectReview>): String = json.encodeToString(items)
    fun decodeAspectReviews(raw: String): List<AspectReview> =
        runCatching { json.decodeFromString<List<AspectReview>>(raw) }.getOrDefault(emptyList())

    fun encodeAnalysisSummary(summary: AnswerAnalysisSummary): String = json.encodeToString(summary)
    fun decodeAnalysisSummary(raw: String, fallback: AnswerAnalysisSummary): AnswerAnalysisSummary =
        if (raw.isBlank() || raw == "{}") fallback
        else runCatching { json.decodeFromString<AnswerAnalysisSummary>(raw) }.getOrDefault(fallback)

    fun encodeStringList(items: List<String>): String = json.encodeToString(items)
    fun decodeStringList(raw: String): List<String> =
        runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())

    fun encodeSmartNoteSources(items: List<SmartNoteSource>): String = json.encodeToString(items)
    fun decodeSmartNoteSources(raw: String): List<SmartNoteSource> =
        runCatching { json.decodeFromString<List<SmartNoteSource>>(raw) }.getOrDefault(emptyList())
}
