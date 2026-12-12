package com.example.data.translator

import android.graphics.Bitmap
import android.util.Log
import com.example.data.db.TerminologyEntryEntity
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
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "GeminiTranslatorService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 28_000L
private const val FALLBACK_TIMEOUT_MS = 38_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class GeminiPageTranslationOutput(
    val detectedLanguage: String,
    val fullOriginalText: String,
    val fullTranslatedText: String,
    val blocks: List<TranslatedPageBlock>,
    val visualLabels: List<VisualLabelAnnotation>,
    val unclearSegments: List<String>,
    val hasVisualElements: Boolean
)

class GeminiTranslatorService {

    private val pageTranslationSchema = Schema.obj(
        properties = mapOf(
            "detectedLanguage" to Schema.string("Detected primary language: EN, HI, GU, SA, or OTHER"),
            "hasVisualElements" to Schema.boolean("True if page contains map, chart, diagram, flow-chart, or illustration"),
            "fullOriginalText" to Schema.string("Exact verbatim original page text preserving all source words, dates, headings, and numbers. Use [અસ્પષ્ટ] for unreadable segments."),
            "fullTranslatedText" to Schema.string("Natural, context-aware high-quality translation in target language matching full meaning, tone, headings, bullets, and technical glossary."),
            "unclearSegments" to Schema.array(
                items = Schema.string("Unclear or unreadable phrase/area in source")
            ),
            "visualLabels" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "originalLabel" to Schema.string("Original label/caption on map, chart, or diagram"),
                        "translatedLabel" to Schema.string("Translated Gujarati label/caption"),
                        "note" to Schema.string("Location/context note e.g. Top-right diagram legend")
                    ),
                    optionalProperties = listOf("note")
                )
            ),
            "blocks" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "blockType" to Schema.enumeration(
                            listOf("HEADING", "SUBHEADING", "PARAGRAPH", "BULLET", "TABLE", "FOOTNOTE", "CAPTION", "HEADER_FOOTER"),
                            "Structural role on the page"
                        ),
                        "originalText" to Schema.string("Verbatim source text of this block"),
                        "translatedText" to Schema.string("Context-aware translated text of this block"),
                        "rowsOriginal" to Schema.array(
                            items = Schema.array(items = Schema.string("Original cell text"))
                        ),
                        "rowsTranslated" to Schema.array(
                            items = Schema.array(items = Schema.string("Translated cell text"))
                        ),
                        "isUnclear" to Schema.boolean("True if part of this block is blurry or unreadable")
                    ),
                    optionalProperties = listOf("rowsOriginal", "rowsTranslated", "isUnclear")
                )
            )
        ),
        optionalProperties = listOf("unclearSegments", "visualLabels")
    )

    private val singleBlockSchema = Schema.obj(
        properties = mapOf(
            "translatedText" to Schema.string("Updated context-aware translation"),
            "isUnclear" to Schema.boolean("True if source text has unreadable fragments")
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

    private val primaryPageModel by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, pageTranslationSchema) }
    private val fallbackPageModel by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, pageTranslationSchema) }

    private val primaryBlockModel by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, singleBlockSchema) }
    private val fallbackBlockModel by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, singleBlockSchema) }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun runStreamingJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        buildContent: () -> Content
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
            Log.w(TAG, "Primary translation timed out; switching to fallback", e)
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
            Log.w(TAG, "Primary translation transient error; switching to fallback", e)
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

    private fun buildGlossaryInstruction(
        subjectCategory: String,
        dictionary: List<TerminologyEntryEntity>,
        keepEnglishParentheses: Boolean
    ): String {
        val relevant = dictionary.filter {
            it.subjectCategory.equals(subjectCategory, ignoreCase = true) ||
                subjectCategory.equals("General", ignoreCase = true) ||
                it.subjectCategory.contains(subjectCategory, ignoreCase = true)
        }.take(45)
        if (relevant.isEmpty()) return ""
        val lines = relevant.joinToString("\n") {
            val fmt = if (keepEnglishParentheses && it.includeEnglishInParentheses) {
                "${it.gujaratiTerm} (${it.englishTerm})"
            } else {
                it.gujaratiTerm
            }
            "- ${it.englishTerm} => $fmt"
        }
        return "\nUPSC/GPSC TERMINOLOGY GLOSSARY (Use consistently across document):\n$lines\n"
    }

    suspend fun translatePageFromBitmap(
        bitmap: Bitmap,
        pageNumber: Int,
        sourceName: String,
        inputLang: TranslatorInputLang,
        outputLang: TranslatorOutputLang,
        subjectCategory: String,
        dictionary: List<TerminologyEntryEntity>,
        keepEnglishParentheses: Boolean
    ): GeminiPageTranslationOutput {
        val glossary = buildGlossaryInstruction(subjectCategory, dictionary, keepEnglishParentheses)
        val prompt = """
            You are an expert UPSC/GPSC academic & textbook document translator specializing in accurate, natural ${outputLang.label}.
            DOCUMENT: "$sourceName", Page $pageNumber | SUBJECT DOMAIN: $subjectCategory.
            SOURCE LANGUAGE HINT: ${inputLang.label} | TARGET OUTPUT LANGUAGE: ${outputLang.label}.

            CONTEXT-AWARE TRANSLATION & STRICT FIDELITY RULES:
            1. Read the entire page structure cleanly: 1-column, 2-column, mixed layout, headings, subheadings, numbered lists, bullet points, tables, footnotes, headers/footers, and handwritten notes.
            2. Translate by full sentence & paragraph context for natural, idiomatic, exam-ready ${outputLang.label} — NEVER mechanical word-by-word translation.
            3. Keep `originalText` and `fullOriginalText` 100% VERBATIM in the source language. Never alter or rewrite original facts, dates, years, Constitutional Articles, Acts, or numeric values.
            4. If any text is blurry, cut off, smudged, or unreadable, insert "[અસ્પષ્ટ]" in place of that fragment, list it in `unclearSegments`, and set `isUnclear=true`. NEVER guess missing content.
            5. For maps, charts, diagrams, or figures: set `hasVisualElements=true` and extract every visible label/title/caption cleanly in `visualLabels` with accurate Gujarati translations.
            6. Preserve tables cleanly in `rowsOriginal` and `rowsTranslated` matching row and column counts.
            7. Technical UPSC term clarity: ${if (keepEnglishParentheses) "Keep important technical terms in natural format e.g. ગુજરાતી શબ્દ (English Term)." else "Use crisp standard Gujarati equivalents."}
            $glossary
        """.trimIndent()

        val rawJson = runStreamingJson(primaryPageModel, fallbackPageModel) {
            content {
                image(bitmap)
                text(prompt)
            }
        }
        return parsePageTranslationJson(rawJson)
    }

    suspend fun translateStructuredText(
        sourceText: String,
        pageNumber: Int,
        sourceName: String,
        inputLang: TranslatorInputLang,
        outputLang: TranslatorOutputLang,
        subjectCategory: String,
        dictionary: List<TerminologyEntryEntity>,
        keepEnglishParentheses: Boolean
    ): GeminiPageTranslationOutput {
        val glossary = buildGlossaryInstruction(subjectCategory, dictionary, keepEnglishParentheses)
        val prompt = """
            You are an expert UPSC/GPSC multilingual academic translator converting "$sourceName" Page $pageNumber into natural ${outputLang.label}.
            SUBJECT DOMAIN: $subjectCategory | SOURCE LANGUAGE HINT: ${inputLang.label}.

            RULES:
            1. Preserve complete meaning, paragraph structure, headings, bullets, numbered points, tables, and footnotes.
            2. Translate contextually — natural exam-ready ${outputLang.label}, NOT literal word-by-word translation.
            3. Keep `originalText` / `fullOriginalText` verbatim in the original language. Preserve every year, percentage, numeric value, Constitutional article, and proper noun.
            4. Mark garbled/unreadable fragments strictly as "[અસ્પષ્ટ]" and list them in `unclearSegments`.
            5. Technical term clarity: ${if (keepEnglishParentheses) "Keep major technical terms as ગુજરાતી શબ્દ (English Term)." else "Use clean standard Gujarati terminology."}
            $glossary

            SOURCE PAGE TEXT:
            $sourceText
        """.trimIndent()

        val rawJson = runStreamingJson(primaryPageModel, fallbackPageModel) {
            content { text(prompt) }
        }
        return parsePageTranslationJson(rawJson, fallbackOriginalText = sourceText)
    }

    suspend fun retranslateSingleBlock(
        originalBlockText: String,
        surroundingContext: String,
        outputLang: TranslatorOutputLang,
        subjectCategory: String,
        dictionary: List<TerminologyEntryEntity>,
        keepEnglishParentheses: Boolean
    ): Pair<String, Boolean> {
        val glossary = buildGlossaryInstruction(subjectCategory, dictionary, keepEnglishParentheses)
        val prompt = """
            Re-translate this specific passage accurately into natural, exam-ready ${outputLang.label} for UPSC/GPSC study notes.
            Subject: $subjectCategory
            Keep numbers, years, dates, and technical accuracy 100% faithful to the source.
            ${if (keepEnglishParentheses) "Keep key technical terms with English in parentheses: ગુજરાતી (English)." else ""}
            If any word is unclear, preserve "[અસ્પષ્ટ]" and set isUnclear=true.
            $glossary

            SURROUNDING CONTEXT:
            ${surroundingContext.take(600)}

            TEXT TO RE-TRANSLATE:
            $originalBlockText
        """.trimIndent()

        val rawJson = runStreamingJson(primaryBlockModel, fallbackBlockModel) {
            content { text(prompt) }
        }
        val root = JSONObject(rawJson)
        return root.optString("translatedText").trim() to root.optBoolean("isUnclear", false)
    }

    private fun parsePageTranslationJson(
        rawJson: String,
        fallbackOriginalText: String = ""
    ): GeminiPageTranslationOutput {
        if (rawJson.isBlank()) {
            throw IllegalStateException("AI તરફથી ખાલી જવાબ મળ્યો. કૃપા કરીને ફરી પ્રયાસ કરો.")
        }
        val root = JSONObject(rawJson)
        val detectedLang = root.optString("detectedLanguage", "AUTO").ifBlank { "AUTO" }
        val hasVisual = root.optBoolean("hasVisualElements", false)
        val fullOrig = root.optString("fullOriginalText").trim().ifBlank { fallbackOriginalText.trim() }
        val fullTrans = root.optString("fullTranslatedText").trim()

        val unclearArr = root.optJSONArray("unclearSegments") ?: JSONArray()
        val unclearList = buildList {
            for (i in 0 until unclearArr.length()) {
                val s = unclearArr.optString(i).trim()
                if (s.isNotBlank()) add(s)
            }
        }

        val labelsArr = root.optJSONArray("visualLabels") ?: JSONArray()
        val labelsList = buildList {
            for (i in 0 until labelsArr.length()) {
                val obj = labelsArr.optJSONObject(i) ?: continue
                val o = obj.optString("originalLabel").trim()
                val t = obj.optString("translatedLabel").trim()
                if (o.isNotBlank() || t.isNotBlank()) {
                    add(VisualLabelAnnotation(o, t, obj.optString("note").trim()))
                }
            }
        }

        val blocksArr = root.optJSONArray("blocks") ?: JSONArray()
        val blocksList = buildList {
            for (i in 0 until blocksArr.length()) {
                val obj = blocksArr.optJSONObject(i) ?: continue
                val origRows = parseTableRows(obj.optJSONArray("rowsOriginal"))
                val transRows = parseTableRows(obj.optJSONArray("rowsTranslated"))
                add(
                    TranslatedPageBlock(
                        blockType = obj.optString("blockType", "PARAGRAPH").uppercase(),
                        originalText = obj.optString("originalText").trim(),
                        translatedText = obj.optString("translatedText").trim(),
                        rowsOriginal = origRows,
                        rowsTranslated = transRows,
                        isUnclear = obj.optBoolean("isUnclear", false)
                    )
                )
            }
        }

        val effectiveOriginal = fullOrig.ifBlank {
            blocksList.joinToString("\n\n") { it.originalText }.trim()
        }
        val effectiveTranslated = fullTrans.ifBlank {
            blocksList.joinToString("\n\n") { block ->
                if (block.blockType == "TABLE" && block.rowsTranslated.isNotEmpty()) {
                    block.rowsTranslated.joinToString("\n") { row -> row.joinToString(" | ") }
                } else {
                    block.translatedText
                }
            }.trim()
        }

        return GeminiPageTranslationOutput(
            detectedLanguage = detectedLang,
            fullOriginalText = effectiveOriginal,
            fullTranslatedText = effectiveTranslated,
            blocks = if (blocksList.isNotEmpty()) blocksList else listOf(
                TranslatedPageBlock(
                    blockType = "PARAGRAPH",
                    originalText = effectiveOriginal,
                    translatedText = effectiveTranslated,
                    isUnclear = unclearList.isNotEmpty()
                )
            ),
            visualLabels = labelsList,
            unclearSegments = unclearList,
            hasVisualElements = hasVisual || labelsList.isNotEmpty()
        )
    }

    private fun parseTableRows(arr: JSONArray?): List<List<String>> {
        if (arr == null) return emptyList()
        return buildList {
            for (r in 0 until arr.length()) {
                val rowArr = arr.optJSONArray(r) ?: continue
                val cells = buildList {
                    for (c in 0 until rowArr.length()) {
                        add(rowArr.optString(c).trim())
                    }
                }
                if (cells.isNotEmpty()) add(cells)
            }
        }
    }
}
