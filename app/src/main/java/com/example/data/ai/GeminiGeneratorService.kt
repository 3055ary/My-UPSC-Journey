package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.db.MicrothemeEntity
import com.example.data.db.SubjectEntity
import com.example.data.importengine.ExtractionMode
import com.example.data.importengine.GeneratedItemDraft
import com.example.data.importengine.GeneratorDifficulty
import com.example.data.importengine.GeneratorOutputLang
import com.example.data.importengine.GeneratorTier
import com.example.data.importengine.GeneratorType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

private const val TAG = "GeminiGeneratorService"
private const val MODEL_HYDROGEN = "gemini-4-hydrogen"
private const val MODEL_FLASH_LITE = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val GEN_TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val GEN_NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val GEN_TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

class GeminiGeneratorService {

    private val generatorSchema = Schema.obj(
        properties = mapOf(
            "items" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "frontText" to Schema.string("Card front question/prompt OR full MCQ question stem in target language. Use [અસ્પષ્ટ] if source segment is unreadable."),
                        "backText" to Schema.string("Accurate factual answer, concise notes, fact, definition, revision takeaway, or detailed answer."),
                        "optionA" to Schema.string("MCQ option A (required when MCQ, else empty)"),
                        "optionB" to Schema.string("MCQ option B (required when MCQ, else empty)"),
                        "optionC" to Schema.string("MCQ option C (required when MCQ, else empty)"),
                        "optionD" to Schema.string("MCQ option D (required when MCQ, else empty)"),
                        "correctOption" to Schema.string("A, B, C, or D for MCQ; empty string for non-MCQ"),
                        "explanation" to Schema.string("Clear UPSC/GPSC factual explanation referencing concepts/dates/articles from source"),
                        "shortRevisionText" to Schema.string("Crisp 1-2 line quick memory hook"),
                        "originalExcerpt" to Schema.string("Exact verbatim supporting phrase/date/article from source without alteration"),
                        "subjectName" to Schema.string("Best matching UPSC subject name in English"),
                        "topicName" to Schema.string("Specific topic name"),
                        "microthemeHint" to Schema.string("Relevant microtheme keyword"),
                        "confidenceLevel" to Schema.enumeration(listOf("HIGH", "MEDIUM", "LOW")),
                        "unclearText" to Schema.string("Any unreadable/blurry part from source, or empty string")
                    ),
                    optionalProperties = listOf(
                        "optionA", "optionB", "optionC", "optionD", "correctOption",
                        "explanation", "shortRevisionText", "originalExcerpt",
                        "subjectName", "topicName", "microthemeHint", "unclearText"
                    )
                )
            )
        )
    )

    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = generatorSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val hydrogenModel by lazy { buildModel(MODEL_HYDROGEN, ThinkingLevel.LOW) }
    private val flashLiteModel by lazy { buildModel(MODEL_FLASH_LITE, ThinkingLevel.MINIMAL) }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || GEN_NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return GEN_TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || GEN_TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun runStreamingWithTier(
        tier: GeneratorTier,
        buildContent: () -> Content
    ): String {
        val primary = if (tier == GeneratorTier.ADVANCED) hydrogenModel else flashLiteModel
        val fallback = if (tier == GeneratorTier.ADVANCED) flashLiteModel else hydrogenModel
        val promptContent = buildContent()
        return try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val sb = StringBuilder()
                primary.generateContentStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) sb.append(delta)
                }
                sb.toString()
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary generator model timed out; failing over", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val sb = StringBuilder()
                fallback.generateContentStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) sb.append(delta)
                }
                sb.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary generator model transient error; failing over", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val sb = StringBuilder()
                fallback.generateContentStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) sb.append(delta)
                }
                sb.toString()
            }
        }
    }

    private fun buildGenerationInstruction(
        type: GeneratorType,
        count: Int,
        difficulty: GeneratorDifficulty,
        outputLang: GeneratorOutputLang,
        tier: GeneratorTier,
        subjectName: String,
        topicName: String,
        microthemeName: String,
        subjects: List<SubjectEntity>
    ): String {
        val subjectCatalog = subjects.joinToString(", ") { "${it.name} (${it.gujaratiName})" }
        val tierInstructions = if (tier == GeneratorTier.ADVANCED) {
            "MODE: ADVANCED UPSC ANALYTICAL DEPTH — Use multi-statement / conceptual cross-checking, Constitutional article/committee/year accuracy, elimination-friendly UPSC Prelims/GPSC style distractors (for MCQs), and NCERT-grade depth."
        } else {
            "MODE: STANDARD — Clear, crisp, accurate NCERT/competitive-exam study material grounded in the provided source."
        }
        val typeSpec = when (type) {
            GeneratorType.MCQ ->
                "Generate exactly $count Multiple Choice Questions (MCQs). Every item MUST include non-empty `optionA`, `optionB`, `optionC`, `optionD`, a verified `correctOption` ('A','B','C', or 'D'), `backText` (answer summary), and `explanation` explaining WHY the correct option is right and distractors are wrong."
            GeneratorType.QA_FLASHCARD ->
                "Generate exactly $count Q&A Flashcards. `frontText` = clear recall question/prompt; `backText` = crisp factual answer; `shortRevisionText` = 1-line hook."
            GeneratorType.SHORT_NOTES ->
                "Generate exactly $count structured Short Notes cards. `frontText` = Note Heading / Sub-topic; `backText` = structured bullet summary (key dates, facts, significance)."
            GeneratorType.IMPORTANT_FACTS ->
                "Generate exactly $count Important Facts cards. `frontText` = Fact Cue / Event / Article / Scheme; `backText` = verified high-yield fact & year/person."
            GeneratorType.DEFINITIONS ->
                "Generate exactly $count Definition cards. `frontText` = Concept / Term; `backText` = precise exam-ready definition + context."
            GeneratorType.REVISION_CARDS ->
                "Generate exactly $count Quick Revision Cards. `frontText` = 1-line trigger prompt; `backText` = ultra-crisp 2-3 key takeaways for last-minute revision."
            GeneratorType.QUESTION_EXPLANATION ->
                "Generate exactly $count Question & Explanation Cards. `frontText` = analytical UPSC/GPSC question; `backText` = direct answer; `explanation` = detailed conceptual & NCERT-style explanation."
        }
        return """
            You are a senior UPSC / GPSC & NCERT Academic Content Generator.
            OUTPUT LANGUAGE: ${outputLang.label} (Write all generated questions, notes, options, answers, and explanations strictly in natural ${outputLang.label}; preserve exact source terms in `originalExcerpt`).
            DIFFICULTY: ${difficulty.labelEn}.
            $tierInstructions
            TASK: $typeSpec
            CONTEXT HINT: Subject="$subjectName", Topic="$topicName", Microtheme="$microthemeName".
            Available Subjects: $subjectCatalog.

            STRICT GROUNDING & ANTI-HALLUCINATION RULES:
            1. Ground EVERY item strictly in the provided source text/image. Preserve dates, numbers, Constitutional Articles, Acts, names, and locations verbatim.
            2. If any source fragment is blurry, illegible, or missing, write "[અસ્પષ્ટ]" and put it in `unclearText` with confidenceLevel="LOW". NEVER fabricate facts to fill gaps.
            3. Avoid duplicate items; cover distinct concepts from the source cleanly.
        """.trimIndent()
    }

    suspend fun generateFromText(
        sourceText: String,
        sourceName: String,
        pageNumber: Int,
        type: GeneratorType,
        count: Int,
        difficulty: GeneratorDifficulty,
        outputLang: GeneratorOutputLang,
        tier: GeneratorTier,
        extractionMode: ExtractionMode,
        selectedSubjectId: Long?,
        selectedTopicName: String,
        selectedMicrothemeId: Long?,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>
    ): List<GeneratedItemDraft> {
        val subjName = subjects.find { it.id == selectedSubjectId }?.name ?: "Auto-Detect"
        val microName = microthemes.find { it.id == selectedMicrothemeId }?.name ?: ""
        val instructions = buildGenerationInstruction(
            type = type,
            count = count.coerceIn(1, 30),
            difficulty = difficulty,
            outputLang = outputLang,
            tier = tier,
            subjectName = subjName,
            topicName = selectedTopicName,
            microthemeName = microName,
            subjects = subjects
        )
        val fullPrompt = """
            $instructions

            SOURCE ($sourceName, Page $pageNumber):
            $sourceText
        """.trimIndent()

        val rawJson = runStreamingWithTier(tier) { content { text(fullPrompt) } }
        return parseGeneratedItems(
            rawJson = rawJson,
            type = type,
            difficulty = difficulty,
            outputLang = outputLang,
            tier = tier,
            extractionMode = extractionMode,
            sourceName = sourceName,
            pageNumber = pageNumber,
            selectedSubjectId = selectedSubjectId,
            selectedTopicName = selectedTopicName,
            selectedMicrothemeId = selectedMicrothemeId,
            subjects = subjects,
            microthemes = microthemes
        )
    }

    suspend fun generateFromImage(
        bitmap: Bitmap,
        sourceName: String,
        pageNumber: Int,
        type: GeneratorType,
        count: Int,
        difficulty: GeneratorDifficulty,
        outputLang: GeneratorOutputLang,
        tier: GeneratorTier,
        extractionMode: ExtractionMode,
        selectedSubjectId: Long?,
        selectedTopicName: String,
        selectedMicrothemeId: Long?,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>
    ): List<GeneratedItemDraft> {
        val subjName = subjects.find { it.id == selectedSubjectId }?.name ?: "Auto-Detect"
        val microName = microthemes.find { it.id == selectedMicrothemeId }?.name ?: ""
        val instructions = buildGenerationInstruction(
            type = type,
            count = count.coerceIn(1, 30),
            difficulty = difficulty,
            outputLang = outputLang,
            tier = tier,
            subjectName = subjName,
            topicName = selectedTopicName,
            microthemeName = microName,
            subjects = subjects
        )
        val prompt = """
            $instructions
            SOURCE IMAGE: "$sourceName", Page $pageNumber. Read 1-column, 2-column, tables, maps, and diagrams accurately. Mark blurry text as "[અસ્પષ્ટ]".
        """.trimIndent()

        val rawJson = runStreamingWithTier(tier) {
            content {
                image(bitmap)
                text(prompt)
            }
        }
        return parseGeneratedItems(
            rawJson = rawJson,
            type = type,
            difficulty = difficulty,
            outputLang = outputLang,
            tier = tier,
            extractionMode = extractionMode,
            sourceName = sourceName,
            pageNumber = pageNumber,
            selectedSubjectId = selectedSubjectId,
            selectedTopicName = selectedTopicName,
            selectedMicrothemeId = selectedMicrothemeId,
            subjects = subjects,
            microthemes = microthemes
        )
    }

    suspend fun regenerateSingleItem(
        existing: GeneratedItemDraft,
        sourceContext: String,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>
    ): GeneratedItemDraft? {
        val type = GeneratorType.fromCode(existing.generatorType)
        val difficulty = GeneratorDifficulty.fromCode(existing.difficulty)
        val outputLang = GeneratorOutputLang.fromCode(existing.outputLanguage)
        val tier = GeneratorTier.fromCode(existing.generationTier)
        val subjName = subjects.find { it.id == existing.subjectId }?.name ?: "General"
        val microName = microthemes.find { it.id == existing.microthemeId }?.name ?: ""
        val instructions = buildGenerationInstruction(
            type = type,
            count = 1,
            difficulty = difficulty,
            outputLang = outputLang,
            tier = tier,
            subjectName = subjName,
            topicName = existing.topicName,
            microthemeName = microName,
            subjects = subjects
        )
        val prompt = """
            $instructions
            Regenerate ONE fresh, improved, sharper item replacing this previous draft (do not repeat it verbatim; improve clarity and UPSC exam quality while staying 100% faithful to the source).
            PREVIOUS DRAFT: ${existing.frontText} | ${existing.backText}
            SOURCE CONTEXT:
            ${sourceContext.ifBlank { existing.originalExcerpt.ifBlank { existing.frontText + "\n" + existing.backText } }.take(3500)}
        """.trimIndent()

        val rawJson = runStreamingWithTier(tier) { content { text(prompt) } }
        val items = parseGeneratedItems(
            rawJson = rawJson,
            type = type,
            difficulty = difficulty,
            outputLang = outputLang,
            tier = tier,
            extractionMode = ExtractionMode.AUTO,
            sourceName = existing.sourceFileName,
            pageNumber = existing.sourcePageNumber,
            selectedSubjectId = existing.subjectId,
            selectedTopicName = existing.topicName,
            selectedMicrothemeId = existing.microthemeId,
            subjects = subjects,
            microthemes = microthemes
        )
        return items.firstOrNull()?.copy(
            tempId = existing.tempId,
            isBookmarked = existing.isBookmarked,
            selected = existing.selected
        )
    }

    fun parseGeneratedItems(
        rawJson: String,
        type: GeneratorType,
        difficulty: GeneratorDifficulty,
        outputLang: GeneratorOutputLang,
        tier: GeneratorTier,
        extractionMode: ExtractionMode,
        sourceName: String,
        pageNumber: Int,
        selectedSubjectId: Long?,
        selectedTopicName: String,
        selectedMicrothemeId: Long?,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>
    ): List<GeneratedItemDraft> {
        if (rawJson.isBlank()) {
            throw IllegalStateException("AI તરફથી ખાલી જવાબ મળ્યો. કૃપા કરીને ફરી પ્રયાસ કરો.")
        }
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("items") ?: return emptyList()
        val list = mutableListOf<GeneratedItemDraft>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val front = obj.optString("frontText").trim()
            val back = obj.optString("backText").trim()
            val optA = obj.optString("optionA").trim()
            val optB = obj.optString("optionB").trim()
            val optC = obj.optString("optionC").trim()
            val optD = obj.optString("optionD").trim()
            val corr = obj.optString("correctOption").trim().uppercase().take(1)
                .takeIf { it in listOf("A", "B", "C", "D") }.orEmpty()
            val explanation = obj.optString("explanation").trim()

            if (front.isBlank()) continue
            if (!type.isMcq && back.isBlank() && explanation.isBlank()) continue

            val aiSubjName = obj.optString("subjectName").trim()
            val resolvedSubjectId = selectedSubjectId ?: subjects.find {
                it.name.equals(aiSubjName, ignoreCase = true) ||
                    it.gujaratiName.contains(aiSubjName, ignoreCase = true)
            }?.id

            val resolvedTopic = selectedTopicName.ifBlank { obj.optString("topicName").trim() }
            val microHint = obj.optString("microthemeHint").trim()
            val resolvedMicroId = selectedMicrothemeId ?: GeminiImportService.matchMicrothemesForText(
                "$front $back $resolvedTopic $microHint",
                resolvedSubjectId,
                microthemes
            ).firstOrNull()

            val unclear = obj.optString("unclearText").trim()
            val confidence = obj.optString("confidenceLevel", "HIGH").uppercase()
            val hasUnclear = unclear.isNotBlank() ||
                confidence == "LOW" ||
                front.contains("[અસ્પષ્ટ]") ||
                back.contains("[અસ્પષ્ટ]")

            val resolvedBack = when {
                type.isMcq && back.isBlank() -> {
                    val ansText = when (corr) {
                        "A" -> optA; "B" -> optB; "C" -> optC; "D" -> optD; else -> ""
                    }
                    if (corr.isNotBlank()) "($corr) $ansText".trim() else explanation
                }
                else -> back.ifBlank { explanation }
            }

            list.add(
                GeneratedItemDraft(
                    tempId = "gen_${pageNumber}_${i}_${UUID.randomUUID().toString().take(6)}",
                    generatorType = type.code,
                    isMcq = type.isMcq,
                    frontText = front,
                    backText = resolvedBack,
                    optionA = optA,
                    optionB = optB,
                    optionC = optC,
                    optionD = optD,
                    correctOption = corr,
                    explanation = explanation.ifBlank { if (!type.isMcq) resolvedBack else "" },
                    shortRevisionText = obj.optString("shortRevisionText").trim()
                        .ifBlank { resolvedBack.take(140) },
                    originalExcerpt = obj.optString("originalExcerpt").trim(),
                    difficulty = difficulty.code,
                    outputLanguage = outputLang.code,
                    subjectId = resolvedSubjectId,
                    topicName = resolvedTopic,
                    microthemeId = resolvedMicroId,
                    sourceFileName = sourceName,
                    sourcePageNumber = pageNumber,
                    extractionMode = extractionMode.name,
                    generationTier = tier.code,
                    confidenceLevel = confidence,
                    unclearText = unclear,
                    needsReview = hasUnclear || (type.isMcq && (optA.isBlank() || optB.isBlank() || corr.isBlank()))
                )
            )
        }
        return list
    }
}
