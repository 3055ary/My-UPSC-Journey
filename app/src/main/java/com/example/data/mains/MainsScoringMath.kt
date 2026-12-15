package com.example.data.mains

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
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

    fun parseAndValidateEvaluationJson(
        rawJson: String,
        answerText: String,
        paperType: MainsPaperType,
        questionText: String,
        maxMarks: Double,
        expectedLang: AnswerLanguage,
        modelUsed: String,
        promptTokens: Int,
        outputTokens: Int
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

        MainsEvaluationResult(
            isOffTopicOrBlank = offTopicOrBlank,
            detectedLanguage = expectedLang.code,
            scoreOutOf100 = score100,
            scaledMarks = scaled,
            rubricItems = rubricItems,
            demandAnswered = parseStringArray(obj, "demandAnswered"),
            demandMissed = parseStringArray(obj, "demandMissed"),
            intro = introSec,
            body = bodySec,
            conclusion = conclSec,
            annotations = verifiedAnnotations,
            strengths = parseStringArray(obj, "strengths"),
            gaps = parseStringArray(obj, "gaps"),
            topImprovements = parseStringArray(obj, "topImprovements").take(3),
            doubtfulClaims = parseStringArray(obj, "doubtfulClaims"),
            modelAnswer = obj.optString("modelAnswer").trim(),
            summaryVerdict = obj.optString("summaryVerdict").trim(),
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
        result: MainsEvaluationResult
    ): MainsEvaluationRecord = MainsEvaluationRecord(
        id = evalId,
        userId = userId,
        paperType = paperType.code,
        questionText = questionText.trim(),
        topicTag = topicTag.trim(),
        maxMarks = maxMarks.coerceIn(1.0, 250.0),
        wordLimit = wordLimit.coerceIn(50, 2500),
        language = result.detectedLanguage,
        answerText = answerText.trim(),
        inputMode = inputMode,
        ocrConfidenceNote = ocrConfidenceNote,
        scoreOutOf100 = result.scoreOutOf100,
        scaledMarks = result.scaledMarks,
        rubricJson = encodeRubric(result.rubricItems),
        demandAnswered = result.demandAnswered,
        demandMissed = result.demandMissed,
        introJson = encodeSection(result.intro),
        bodyJson = encodeSection(result.body),
        conclusionJson = encodeSection(result.conclusion),
        annotationsJson = encodeAnnotations(result.annotations),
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
        promptVersion = result.promptVersion,
        modelUsed = result.modelUsed,
        promptTokens = result.promptTokens,
        outputTokens = result.outputTokens,
        workStatus = EvaluationWorkStatus.COMPLETED.code,
        parentEvalId = parentEvalId,
        pyqId = pyqId
    )

    fun encodeRubric(items: List<RubricItem>): String = json.encodeToString(items)
    fun decodeRubric(raw: String): List<RubricItem> =
        runCatching { json.decodeFromString<List<RubricItem>>(raw) }.getOrDefault(emptyList())

    fun encodeSection(section: SectionFeedback): String = json.encodeToString(section)
    fun decodeSection(raw: String): SectionFeedback =
        runCatching { json.decodeFromString<SectionFeedback>(raw) }.getOrDefault(SectionFeedback())

    fun encodeAnnotations(items: List<InlineAnnotation>): String = json.encodeToString(items)
    fun decodeAnnotations(raw: String): List<InlineAnnotation> =
        runCatching { json.decodeFromString<List<InlineAnnotation>>(raw) }.getOrDefault(emptyList())

    fun encodeSmartNoteSources(items: List<SmartNoteSource>): String = json.encodeToString(items)
    fun decodeSmartNoteSources(raw: String): List<SmartNoteSource> =
        runCatching { json.decodeFromString<List<SmartNoteSource>>(raw) }.getOrDefault(emptyList())
}
