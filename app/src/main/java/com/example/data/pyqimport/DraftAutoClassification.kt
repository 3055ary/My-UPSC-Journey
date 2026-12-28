package com.example.data.pyqimport

import com.example.data.db.MicrothemeEntity
import com.example.data.db.SubjectEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * One AI answer for exactly one question: which subject, which microthemes, which topic and which
 * question type it belongs to. Names are copied from the catalog the prompt supplied; the app maps
 * them back to real ids itself ([DraftAutoClassification.merge]) so a hallucinated name can only be
 * ignored, never stored.
 */
internal data class DraftAssignment(
    val index: Int = 0,
    val subject: String = "",
    val microthemes: List<String> = emptyList(),
    val topic: String = "",
    val questionType: String = ""
)

/**
 * "AI ઓટો વિષય અને પ્રશ્ન પ્રકાર" — the content-aware half.
 *
 * The keyword-only pass ([VerbatimAutoClassifier]) cannot recognise a Gujarati ICT/computer paper
 * (none of its rule tables contain "કમ્પ્યુટર"), which is why switching the toggle on appeared to
 * do nothing for subject and microtheme. Here the questions themselves are sent to the AI together
 * with the app's **real** subject/microtheme catalog, and the AI is required to copy names from that
 * catalog; the answer is then mapped to ids locally. Anything the AI leaves empty (or fails on)
 * falls back to the old keyword pass, per question, so the toggle always fills something sensible.
 */
internal object DraftAutoClassification {

    /** Questions per request: small enough to stay fast, big enough to keep the cost tiny. */
    const val BATCH_SIZE = 20

    /** Upper bound for one question's text inside the prompt (the stem is what matters). */
    private const val MAX_QUESTION_CHARS = 700

    private val questionTypes: List<String> = OfflineQuestionType.entries.map { it.code }

    /** Prompt for one batch. Indices restart at 1 for every batch (the answer mirrors them). */
    fun promptFor(
        batch: List<OfflinePyqDraft>,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>
    ): String = buildString {
        appendLine("You are tagging Indian civil-services exam questions (UPSC / GPSC / State PCS) that were just extracted from a paper.")
        appendLine("For EVERY question below choose: the subject, 0-3 microthemes, a short topic label and the question type — decided from the question's CONTENT (what it is about), not from its wording alone.")
        appendLine()
        appendLine("SUBJECTS — copy ONE name EXACTLY as written, or leave empty when nothing fits:")
        subjects.forEach { s ->
            val alias = s.englishAlias.trim()
            appendLine(if (alias.isNotBlank()) "- ${s.name} ($alias)" else "- ${s.name}")
        }
        appendLine()
        appendLine("MICROTHEMES — copy names EXACTLY as written, only from the group of the subject you chose, best match first, at most 3:")
        subjects.forEach { s ->
            val group = microthemes.filter { it.subjectId == s.id }
            if (group.isNotEmpty()) {
                appendLine("[${s.name}] " + group.joinToString(" | ") { it.name })
            }
        }
        if (microthemes.any { m -> subjects.none { it.id == m.subjectId } }) {
            val orphans = microthemes.filter { m -> subjects.none { it.id == m.subjectId } }
            if (orphans.isNotEmpty()) {
                appendLine("[અન્ય] " + orphans.joinToString(" | ") { it.name })
            }
        }
        appendLine()
        appendLine("QUESTION TYPES — copy ONE of these codes exactly: " + questionTypes.joinToString(", "))
        appendLine()
        appendLine("QUESTIONS:")
        batch.forEachIndexed { i, d ->
            val body = buildString {
                append(d.questionText.trim().replace(Regex("\\s+"), " ").take(MAX_QUESTION_CHARS))
                if (d.statements.isNotEmpty()) {
                    append(" ⏐ વિધાનો: ")
                    append(d.statements.joinToString(" ; ") { it.trim() }.take(200))
                }
                val options = listOf(d.optionA, d.optionB, d.optionC, d.optionD)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                if (options.isNotEmpty()) {
                    append(" ⏐ વિકલ્પો: ")
                    append(options.joinToString(" ; ") { it.take(80) }.take(320))
                }
                if (d.paper.isNotBlank()) append(" ⏐ પેપર: ${d.paper}")
            }
            appendLine("[${i + 1}] $body")
        }
        appendLine()
        appendLine("RULES:")
        appendLine("1. Answer with JSON only: {\"assignments\":[{\"index\":1,\"subject\":\"\",\"microthemes\":[\"\"],\"topic\":\"\",\"questionType\":\"\"}]} — one entry per question, index exactly as given above.")
        appendLine("2. subject / microthemes MUST be copied character-for-character from the lists above. NEVER invent, translate or shorten a name. Use \"\" / [] when nothing in the list fits.")
        appendLine("3. topic: a short topic label in the SAME language as the question (2-5 words), e.g. \"બંધારણીય કલમો\".")
        appendLine("4. questionType MUST be one of the codes above (DIRECT_SINGLE_STATEMENT when the question has no special structure).")
        appendLine("5. Judge only from the question's content. Never use the file name, page number or exam name to pick a subject.")
    }

    /** Reads the AI answer very tolerantly: fenced JSON, a bare array, `type` instead of `questionType`. */
    fun parseAssignments(rawJson: String): List<DraftAssignment> {
        if (rawJson.isBlank()) return emptyList()
        val cleaned = stripFences(rawJson)
        val array = runCatching {
            when {
                cleaned.startsWith("[") -> JSONArray(cleaned)
                else -> {
                    val root = JSONObject(cleaned)
                    val list = root.optJSONArray("assignments")
                        ?: root.optJSONArray("questions")
                        ?: root.optJSONArray("results")
                    list ?: JSONArray()
                }
            }
        }.getOrElse {
            // Salvage: keep every complete {...} object we can still parse.
            val items = JSONArray()
            Regex("\\{[^{}]*}").findAll(cleaned).forEach { match ->
                runCatching { items.put(JSONObject(match.value)) }
            }
            items
        }
        val out = mutableListOf<DraftAssignment>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val micro = mutableListOf<String>()
            when (val raw = obj.opt("microthemes") ?: obj.opt("microtheme")) {
                is JSONArray -> for (j in 0 until raw.length()) {
                    val name = raw.optString(j).trim()
                    if (name.isNotEmpty()) micro.add(name)
                }
                is String -> raw.split(",", "|", ";").forEach { part ->
                    val name = part.trim()
                    if (name.isNotEmpty()) micro.add(name)
                }
            }
            out.add(
                DraftAssignment(
                    index = obj.optInt("index", i + 1),
                    subject = obj.optString("subject").trim(),
                    microthemes = micro.distinct(),
                    topic = obj.optString("topic").ifBlank { obj.optString("topicName") }.trim(),
                    questionType = obj.optString("questionType").ifBlank { obj.optString("type") }.trim()
                )
            )
        }
        return out
    }

    /**
     * Applies the AI answer and fills whatever it left empty with the keyword pass.
     * Pure: every field is either mapped to a real catalog row or left exactly as it was.
     */
    fun merge(
        batch: List<OfflinePyqDraft>,
        assignments: List<DraftAssignment>,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>
    ): List<OfflinePyqDraft> {
        if (batch.isEmpty()) return batch
        val byIndex = assignments.associateBy { it.index }
        return batch.mapIndexed { position, draft ->
            val assignment = byIndex[position + 1] ?: assignments.getOrNull(position)
            val aiSubject = assignment?.subject?.let { matchSubject(it, subjects) }
            val scopedMicros = when {
                aiSubject != null -> microthemes.filter { it.subjectId == aiSubject.id }
                else -> microthemes
            }
            val aiMicroIds = assignment?.microthemes.orEmpty()
                .mapNotNull { name -> matchMicrotheme(name, scopedMicros) ?: matchMicrotheme(name, microthemes) }
                .distinct()
                .take(3)
            val aiType = assignment?.questionType.orEmpty().trim().let { code ->
                if (questionTypes.any { it.equals(code, ignoreCase = true) }) {
                    questionTypes.first { it.equals(code, ignoreCase = true) }
                } else {
                    ""
                }
            }
            val aiTopic = assignment?.topic.orEmpty().trim().take(80)

            // Whatever the AI could not place falls back to the keyword pass for this question.
            val local = VerbatimAutoClassifier.classify(draft, subjects, microthemes)
            val subjectId = aiSubject?.id ?: local.subjectId
            val subjectName = aiSubject?.name ?: local.subjectName
            draft.copy(
                subjectId = subjectId,
                subjectName = subjectName,
                topicName = aiTopic.ifBlank { local.topicName },
                suggestedMicrothemeIds = aiMicroIds.map { it.id }.ifEmpty { local.suggestedMicrothemeIds },
                questionType = aiType.ifBlank { local.questionType }
            )
        }
    }

    /** Maps a copied name back to a real subject row (exact → alias → contains). */
    fun matchSubject(name: String, subjects: List<SubjectEntity>): SubjectEntity? {
        val wanted = cleanName(name)
        if (wanted.isEmpty()) return null
        subjects.firstOrNull { sameName(it.name, wanted) || sameName(it.gujaratiName, wanted) }?.let { return it }
        subjects.firstOrNull { s -> aliases(s.englishAlias).any { sameName(it, wanted) } }?.let { return it }
        subjects.firstOrNull { s -> s.matchesSearch(wanted) }?.let { return it }
        return subjects.firstOrNull { s ->
            val candidates = listOf(s.name, s.gujaratiName) + aliases(s.englishAlias)
            candidates.any { c ->
                val cleaned = cleanName(c)
                cleaned.length >= 4 && (wanted.contains(cleaned) || cleaned.contains(wanted))
            }
        }
    }

    /** Maps a copied microtheme name back to a real row (exact → base name without "(…)" → alias → contains). */
    fun matchMicrotheme(name: String, microthemes: List<MicrothemeEntity>): MicrothemeEntity? {
        val wanted = cleanName(name)
        if (wanted.isEmpty()) return null
        microthemes.firstOrNull { sameName(it.name, wanted) }?.let { return it }
        microthemes.firstOrNull { sameName(baseName(it.name), wanted) }?.let { return it }
        microthemes.firstOrNull { m -> aliases(m.englishAlias).any { sameName(it, wanted) } }?.let { return it }
        return microthemes.firstOrNull { m ->
            val candidates = listOf(baseName(m.name), m.name) + aliases(m.englishAlias)
            candidates.any { c -> c.isNotBlank() && cleanName(c).length >= 4 && (wanted.contains(cleanName(c)) || cleanName(c).contains(wanted)) }
        }
    }

    private fun stripFences(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("```")) {
            s = s.removePrefix("```json").removePrefix("```JSON").removePrefix("```")
            if (s.endsWith("```")) s = s.dropLast(3)
        }
        val start = s.indexOf('{')
        val arrayStart = s.indexOf('[')
        return when {
            start >= 0 && (arrayStart < 0 || start < arrayStart) ->
                s.substring(start).let { body -> body.substring(0, body.lastIndexOf('}') + 1) }
            arrayStart >= 0 -> s.substring(arrayStart).let { body -> body.substring(0, body.lastIndexOf(']') + 1) }
            else -> s
        }.trim()
    }

    private fun aliases(raw: String): List<String> =
        raw.split(",", "|", "/").map { it.trim() }.filter { it.isNotEmpty() }

    private fun cleanName(raw: String): String =
        raw.replace("\"", " ").replace(Regex("\\s+"), " ").trim().lowercase()

    private fun baseName(raw: String): String =
        raw.replace(Regex("\\s*\\([^()]*\\)\\s*$"), " ").replace(Regex("\\s+"), " ").trim()

    private fun sameName(a: String, cleanedWanted: String): Boolean =
        cleanName(a).isNotEmpty() && cleanName(a) == cleanedWanted
}
