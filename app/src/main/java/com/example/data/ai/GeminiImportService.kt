package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.db.MicrothemeEntity
import com.example.data.db.SubjectEntity
import com.example.data.importengine.ExtractionMode
import com.example.data.importengine.FlashcardCardType
import com.example.data.importengine.InputLanguage
import com.example.data.importengine.OutputLanguage
import com.example.data.importengine.UnifiedFlashcardDraft
import com.example.data.importengine.UnifiedPyqDraft
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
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

private const val TAG = "GeminiImportService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

class GeminiImportService {

    private val pyqSchema = Schema.obj(
        properties = mapOf(
            "detectedLanguage" to Schema.string("Detected primary language code: GU, HI, EN, or OTHER"),
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "examName" to Schema.string("Exam name such as UPSC, GPSC, etc."),
                        "examYear" to Schema.integer("4-digit exam year if explicitly visible, else 0"),
                        "paper" to Schema.string("Paper name such as Prelims GS, CSAT, Mains"),
                        "questionNumber" to Schema.string("Question number as printed in source"),
                        "subjectName" to Schema.string("Best matching UPSC subject name in English"),
                        "topicName" to Schema.string("Specific topic name"),
                        "microthemeHint" to Schema.string("Most relevant microtheme keyword"),
                        "questionType" to Schema.enumeration(
                            listOf("MCQ", "STATEMENT", "MATCH_FOLLOWING", "MAP_BASED", "DIAGRAM_BASED"),
                            "Question format"
                        ),
                        "originalText" to Schema.string("Verbatim original question + options exactly as printed/handwritten in source language. Use [અસ્પષ્ટ] for unreadable segments."),
                        "questionText" to Schema.string("Question stem in requested output language (exact original if ORIGINAL). Use [અસ્પષ્ટ] if unreadable."),
                        "optionA" to Schema.string("Option A text"),
                        "optionB" to Schema.string("Option B text"),
                        "optionC" to Schema.string("Option C text"),
                        "optionD" to Schema.string("Option D text"),
                        "officialAnswerOption" to Schema.string("A, B, C, or D ONLY if an official answer key is explicitly printed on page; otherwise empty string"),
                        "aiSuggestedOption" to Schema.string("Best reasoned answer option A, B, C, or D if official key is missing, else empty"),
                        "explanation" to Schema.string("Short accurate UPSC explanation citing NCERT/book/concept without inventing fake page numbers"),
                        "sourceBook" to Schema.string("Explicit book/paper reference if present in source"),
                        "confidenceLevel" to Schema.enumeration(listOf("HIGH", "MEDIUM", "LOW")),
                        "hasVisualReference" to Schema.boolean("True if question refers to a map, chart, table, or diagram on this page"),
                        "unclearText" to Schema.string("Any blurry/unclear parts separated by ; or empty string")
                    ),
                    optionalProperties = listOf(
                        "examName", "examYear", "paper", "questionNumber", "topicName",
                        "microthemeHint", "officialAnswerOption", "aiSuggestedOption",
                        "explanation", "sourceBook", "unclearText"
                    )
                )
            )
        )
    )

    private val flashcardSchema = Schema.obj(
        properties = mapOf(
            "detectedLanguage" to Schema.string("Detected primary language code: GU, HI, EN, or OTHER"),
            "cards" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "cardType" to Schema.enumeration(
                            FlashcardCardType.entries.map { it.code },
                            "Smart flash card category"
                        ),
                        "frontText" to Schema.string("Clear prompt/question/term on card front. Never hallucinate unreadable text; use [અસ્પષ્ટ]."),
                        "backText" to Schema.string("Accurate factual answer/definition/points from source"),
                        "shortRevisionText" to Schema.string("Ultra-concise 1-2 line memory hook for quick revision"),
                        "originalText" to Schema.string("Exact verbatim excerpt from the source image/text without changing words or dates"),
                        "aiExplanation" to Schema.string("Brief conceptual note clearly separate from verbatim source text"),
                        "subjectName" to Schema.string("Relevant UPSC subject in English"),
                        "topicName" to Schema.string("Specific topic/chapter name"),
                        "microthemeHint" to Schema.string("Relevant microtheme keyword"),
                        "examYear" to Schema.integer("Year if explicitly present, else 0"),
                        "confidenceLevel" to Schema.enumeration(listOf("HIGH", "MEDIUM", "LOW")),
                        "isVerifiedBySource" to Schema.boolean("True if directly grounded in visible source text, false if inferred"),
                        "hasVisualReference" to Schema.boolean("True if card relies on a map, diagram, or table in source"),
                        "unclearText" to Schema.string("Any unclear/unreadable phrases or empty string")
                    ),
                    optionalProperties = listOf(
                        "shortRevisionText", "aiExplanation", "topicName",
                        "microthemeHint", "examYear", "unclearText"
                    )
                )
            )
        )
    )

    private fun buildModel(modelName: String, level: ThinkingLevel, schema: Schema): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryPyqModel by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, pyqSchema) }
    private val fallbackPyqModel by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, pyqSchema) }

    private val primaryCardModel by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, flashcardSchema) }
    private val fallbackCardModel by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, flashcardSchema) }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun runStreamingJsonWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        buildContent: () -> com.google.firebase.ai.type.Content
    ): String {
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
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; switching to fallback", e)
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
            Log.w(TAG, "Primary model hit transient error; switching to fallback", e)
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

    suspend fun extractPyqsFromPageImage(
        bitmap: Bitmap,
        pageNumber: Int,
        sourceName: String,
        mode: ExtractionMode,
        inputLang: InputLanguage,
        outputLang: OutputLanguage,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>,
        previewImagePath: String
    ): List<UnifiedPyqDraft> {
        val subjectList = subjects.joinToString(", ") { "${it.name} (${it.gujaratiName})" }
        val promptText = """
            You are a high-precision UPSC/GPSC Previous Year Question extractor.
            SOURCE: "$sourceName", Page $pageNumber.
            INPUT LANGUAGE HINT: ${inputLang.label}.
            REQUESTED OUTPUT LANGUAGE: ${outputLang.label}.

            STRICT SOURCE FIDELITY RULES:
            1. Read BOTH 1-column and 2-column or mixed layouts in natural reading order (left column top-to-bottom, then right column top-to-bottom).
            2. In `originalText`, preserve the EXACT original words, spelling, punctuation, dates, numbers, and printed options in the source language. NEVER rewrite or alter `originalText`.
            3. If any text, date, figure, or option is blurry/cut/unreadable, write "[અસ્પષ્ટ]" in place of that fragment and list it in `unclearText` with confidenceLevel="LOW". NEVER guess or invent missing text.
            4. If Output Language is NOT Original Language, translate ONLY `questionText`, `optionA..D`, and `explanation` into ${outputLang.label}, keeping `originalText` completely intact.
            5. NEVER claim an official answer key unless an answer key/answer marker is explicitly visible on the page. Put explicit printed key in `officialAnswerOption`; put your AI-reasoned suggestion in `aiSuggestedOption`.
            6. Available subjects: $subjectList.
        """.trimIndent()

        val rawJson = runStreamingJsonWithFallback(primaryPyqModel, fallbackPyqModel) {
            content {
                image(bitmap)
                text(promptText)
            }
        }
        return parsePyqJsonResponse(
            rawJson = rawJson,
            sourceName = sourceName,
            pageNumber = pageNumber,
            mode = mode,
            outputLang = outputLang,
            subjects = subjects,
            microthemes = microthemes,
            previewImagePath = previewImagePath
        )
    }

    suspend fun extractPyqsFromOcrText(
        rawSourceText: String,
        pageNumber: Int,
        sourceName: String,
        mode: ExtractionMode,
        inputLang: InputLanguage,
        outputLang: OutputLanguage,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>,
        previewImagePath: String
    ): List<UnifiedPyqDraft> {
        val subjectList = subjects.joinToString(", ") { "${it.name} (${it.gujaratiName})" }
        val promptText = """
            Structure and verify these extracted MCQ/PYQ blocks from "$sourceName" Page $pageNumber.
            INPUT LANGUAGE HINT: ${inputLang.label} | OUTPUT LANGUAGE: ${outputLang.label}.
            CRITICAL RULES:
            - Keep exact original wording, dates, numbers in `originalText`. Do not alter or invent missing options.
            - Mark unclear/garbled parts as "[અસ્પષ્ટ]" and set confidenceLevel="LOW".
            - Do NOT treat AI guesses as official keys: leave `officialAnswerOption` empty unless explicitly present as Answer/उत्तर/જવાબ in source text, and put your reasoned suggestion in `aiSuggestedOption`.
            - Subjects: $subjectList.

            RAW SOURCE TEXT:
            $rawSourceText
        """.trimIndent()

        val rawJson = runStreamingJsonWithFallback(primaryPyqModel, fallbackPyqModel) {
            content { text(promptText) }
        }
        return parsePyqJsonResponse(
            rawJson = rawJson,
            sourceName = sourceName,
            pageNumber = pageNumber,
            mode = mode,
            outputLang = outputLang,
            subjects = subjects,
            microthemes = microthemes,
            previewImagePath = previewImagePath
        )
    }

    suspend fun extractFlashcardsFromPageImage(
        bitmap: Bitmap,
        pageNumber: Int,
        sourceName: String,
        preferredTypes: List<FlashcardCardType>,
        inputLang: InputLanguage,
        outputLang: OutputLanguage,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>,
        previewImagePath: String
    ): List<UnifiedFlashcardDraft> {
        val subjectList = subjects.joinToString(", ") { "${it.name} (${it.gujaratiName})" }
        val typesList = if (preferredTypes.isEmpty()) {
            FlashcardCardType.entries.joinToString(", ") { "${it.code} (${it.labelEn})" }
        } else {
            preferredTypes.joinToString(", ") { "${it.code} (${it.labelEn})" }
        }

        val promptText = """
            Extract high-yield UPSC/GPSC Smart Flash Cards directly from this study material image ($sourceName, Page $pageNumber).
            INPUT LANGUAGE HINT: ${inputLang.label}.
            OUTPUT LANGUAGE: ${outputLang.label}.
            PREFERRED CARD TYPES: $typesList.

            STRICT RULES:
            1. Read 1-column, 2-column, mixed layouts, tables, handwritten notes, maps, and diagrams accurately.
            2. Preserve exact wording, dates, constitutional articles, names, and facts in `originalText`.
            3. Use `[અસ્પષ્ટ]` for any unreadable text and record it in `unclearText` with confidenceLevel="LOW". Never fabricate dates or facts.
            4. Put a crisp memory-friendly question/cue in `frontText`, complete source-backed answer in `backText`, ultra-short revision cue in `shortRevisionText`, and any helpful AI context strictly inside `aiExplanation`.
            5. Mark `isVerifiedBySource=true` only when directly grounded in the visible page; set `hasVisualReference=true` if the card refers to a map, chart, or diagram.
            6. Available subjects: $subjectList.
        """.trimIndent()

        val rawJson = runStreamingJsonWithFallback(primaryCardModel, fallbackCardModel) {
            content {
                image(bitmap)
                text(promptText)
            }
        }
        return parseFlashcardJsonResponse(
            rawJson = rawJson,
            sourceName = sourceName,
            pageNumber = pageNumber,
            mode = ExtractionMode.WITHOUT_OCR,
            outputLang = outputLang,
            subjects = subjects,
            microthemes = microthemes,
            previewImagePath = previewImagePath
        )
    }

    suspend fun extractFlashcardsFromText(
        rawSourceText: String,
        pageNumber: Int,
        sourceName: String,
        mode: ExtractionMode,
        preferredTypes: List<FlashcardCardType>,
        inputLang: InputLanguage,
        outputLang: OutputLanguage,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>,
        previewImagePath: String
    ): List<UnifiedFlashcardDraft> {
        val subjectList = subjects.joinToString(", ") { "${it.name} (${it.gujaratiName})" }
        val typesList = if (preferredTypes.isEmpty()) {
            FlashcardCardType.entries.joinToString(", ") { it.code }
        } else {
            preferredTypes.joinToString(", ") { it.code }
        }

        val promptText = """
            Generate structured Smart Flash Cards from this extracted study text ($sourceName, Page $pageNumber).
            INPUT LANGUAGE: ${inputLang.label} | OUTPUT LANGUAGE: ${outputLang.label}.
            PREFERRED CARD TYPES: $typesList.
            Preserve exact source excerpts in `originalText`. Separate AI context into `aiExplanation`. Mark unclear parts as `[અસ્પષ્ટ]`.
            Subjects: $subjectList.

            TEXT:
            $rawSourceText
        """.trimIndent()

        val rawJson = runStreamingJsonWithFallback(primaryCardModel, fallbackCardModel) {
            content { text(promptText) }
        }
        return parseFlashcardJsonResponse(
            rawJson = rawJson,
            sourceName = sourceName,
            pageNumber = pageNumber,
            mode = mode,
            outputLang = outputLang,
            subjects = subjects,
            microthemes = microthemes,
            previewImagePath = previewImagePath
        )
    }

    private fun parsePyqJsonResponse(
        rawJson: String,
        sourceName: String,
        pageNumber: Int,
        mode: ExtractionMode,
        outputLang: OutputLanguage,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>,
        previewImagePath: String
    ): List<UnifiedPyqDraft> {
        if (rawJson.isBlank()) return emptyList()
        val root = JSONObject(rawJson)
        val detectedLang = root.optString("detectedLanguage", "AUTO").ifBlank { "AUTO" }
        val arr = root.optJSONArray("questions") ?: return emptyList()
        val list = mutableListOf<UnifiedPyqDraft>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val qText = obj.optString("questionText").trim()
            val origText = obj.optString("originalText").trim().ifBlank { qText }
            if (qText.isBlank() && origText.isBlank()) continue

            val optA = obj.optString("optionA").trim()
            val optB = obj.optString("optionB").trim()
            val optC = obj.optString("optionC").trim()
            val optD = obj.optString("optionD").trim()
            val officialAns = obj.optString("officialAnswerOption").trim().uppercase().take(1)
                .takeIf { it in listOf("A", "B", "C", "D") }.orEmpty()
            val aiAns = obj.optString("aiSuggestedOption").trim().uppercase().take(1)
                .takeIf { it in listOf("A", "B", "C", "D") }.orEmpty()
            val subjectName = obj.optString("subjectName").trim()
            val matchedSubjectId = subjects.find {
                it.name.equals(subjectName, ignoreCase = true) ||
                    it.gujaratiName.contains(subjectName, ignoreCase = true)
            }?.id

            val topicName = obj.optString("topicName").trim()
            val microHint = obj.optString("microthemeHint").trim()
            val suggestedMicros = matchMicrothemesForText("$qText $topicName $microHint", matchedSubjectId, microthemes)
            val unclear = obj.optString("unclearText").split(";").map { it.trim() }.filter { it.isNotBlank() }
            val confidence = obj.optString("confidenceLevel", "MEDIUM").uppercase()
            val hasVisual = obj.optBoolean("hasVisualReference", false)

            val needsReview = unclear.isNotEmpty() || confidence == "LOW" ||
                origText.contains("[અસ્પષ્ટ]") || qText.contains("[અસ્પષ્ટ]") ||
                optA.isBlank() || optB.isBlank() || officialAns.isBlank()

            val verStatus = when {
                unclear.isNotEmpty() || confidence == "LOW" || optA.isBlank() || optB.isBlank() -> "NEEDS_REVIEW"
                officialAns.isBlank() -> "NOT_VERIFIED"
                else -> "VERIFIED"
            }

            list.add(
                UnifiedPyqDraft(
                    tempId = "${pageNumber}_${i}_${UUID.randomUUID().toString().take(5)}",
                    examName = obj.optString("examName", "UPSC").ifBlank { "UPSC" },
                    examYear = obj.optInt("examYear", 0),
                    paper = obj.optString("paper", "Prelims GS"),
                    questionNumber = obj.optString("questionNumber", ""),
                    subjectId = matchedSubjectId,
                    topicName = topicName,
                    suggestedMicrothemeIds = suggestedMicros,
                    questionType = obj.optString("questionType", "MCQ"),
                    questionText = qText.ifBlank { origText },
                    optionA = optA,
                    optionB = optB,
                    optionC = optC,
                    optionD = optD,
                    officialAnswerOption = officialAns,
                    aiSuggestedOption = aiAns,
                    explanation = obj.optString("explanation").trim(),
                    sourceBook = obj.optString("sourceBook").trim(),
                    sourcePdfName = sourceName,
                    sourcePageNumber = pageNumber,
                    originalLanguage = detectedLang,
                    outputLanguage = outputLang.code,
                    originalText = origText,
                    translatedText = if (outputLang != OutputLanguage.ORIGINAL && qText != origText) qText else "",
                    extractionMode = mode.name,
                    confidenceLevel = confidence,
                    unclearSegments = unclear,
                    previewImagePath = previewImagePath,
                    attachedImagePaths = if (hasVisual && previewImagePath.isNotBlank()) listOf(previewImagePath) else emptyList(),
                    verificationStatus = verStatus,
                    needsReview = needsReview
                )
            )
        }
        return list
    }

    private fun parseFlashcardJsonResponse(
        rawJson: String,
        sourceName: String,
        pageNumber: Int,
        mode: ExtractionMode,
        outputLang: OutputLanguage,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>,
        previewImagePath: String
    ): List<UnifiedFlashcardDraft> {
        if (rawJson.isBlank()) return emptyList()
        val root = JSONObject(rawJson)
        val detectedLang = root.optString("detectedLanguage", "AUTO").ifBlank { "AUTO" }
        val arr = root.optJSONArray("cards") ?: return emptyList()
        val list = mutableListOf<UnifiedFlashcardDraft>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val front = obj.optString("frontText").trim()
            val back = obj.optString("backText").trim()
            if (front.isBlank() || back.isBlank()) continue

            val orig = obj.optString("originalText").trim().ifBlank { "$front — $back" }
            val subjectName = obj.optString("subjectName").trim()
            val matchedSubjectId = subjects.find {
                it.name.equals(subjectName, ignoreCase = true) ||
                    it.gujaratiName.contains(subjectName, ignoreCase = true)
            }?.id
            val topicName = obj.optString("topicName").trim()
            val microHint = obj.optString("microthemeHint").trim()
            val matchedMicroId = matchMicrothemesForText("$front $back $topicName $microHint", matchedSubjectId, microthemes).firstOrNull()
            val unclear = obj.optString("unclearText").trim()
            val confidence = obj.optString("confidenceLevel", "MEDIUM").uppercase()
            val verifiedBySource = obj.optBoolean("isVerifiedBySource", true)
            val hasVisual = obj.optBoolean("hasVisualReference", false)

            list.add(
                UnifiedFlashcardDraft(
                    tempId = "fc_${pageNumber}_${i}_${UUID.randomUUID().toString().take(5)}",
                    cardType = FlashcardCardType.fromCode(obj.optString("cardType")).code,
                    frontText = front,
                    backText = back,
                    shortRevisionText = obj.optString("shortRevisionText").trim(),
                    originalText = orig,
                    aiExplanation = obj.optString("aiExplanation").trim(),
                    sourceLanguage = detectedLang,
                    outputLanguage = outputLang.code,
                    sourceFileName = sourceName,
                    sourcePageNumber = pageNumber,
                    extractionMode = mode.name,
                    confidenceLevel = confidence,
                    unclearText = unclear,
                    subjectId = matchedSubjectId,
                    topicName = topicName,
                    microthemeId = matchedMicroId,
                    examYear = obj.optInt("examYear", 0),
                    isVerifiedBySource = verifiedBySource,
                    hasVisualReference = hasVisual,
                    previewImagePath = previewImagePath,
                    attachedImagePaths = if (hasVisual && previewImagePath.isNotBlank()) listOf(previewImagePath) else emptyList(),
                    needsReview = unclear.isNotBlank() || confidence == "LOW" || front.contains("[અસ્પષ્ટ]") || back.contains("[અસ્પષ્ટ]")
                )
            )
        }
        return list
    }

    companion object {
        fun matchMicrothemesForText(
            text: String,
            subjectId: Long?,
            microthemes: List<MicrothemeEntity>
        ): List<Long> {
            val tokens = text.lowercase().split(Regex("[\\s,.;:()/?!\\-]+")).filter { it.length >= 4 }.toSet()
            if (tokens.isEmpty()) return emptyList()
            val pool = if (subjectId != null) microthemes.filter { it.subjectId == subjectId } else microthemes
            return pool.mapNotNull { m ->
                val nameTokens = m.name.lowercase().split(Regex("[\\s,.;:()/?!\\-]+")).filter { it.length >= 4 }
                val score = nameTokens.count { nt -> tokens.any { it.contains(nt) || nt.contains(it) } }
                if (score > 0) m.id to score else null
            }.sortedByDescending { it.second }.take(3).map { it.first }
        }
    }
}
