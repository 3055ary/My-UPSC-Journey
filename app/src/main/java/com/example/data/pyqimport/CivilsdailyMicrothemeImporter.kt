package com.example.data.pyqimport

import com.example.data.db.MAINS_SYLLABUS_ID_BASE
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.SubjectEntity
import com.example.data.db.TopicEntity
import java.util.UUID

/**
 * Turns the parsed content of a "Microthemes PYQs Analysis" PDF into [OfflinePyqDraft]s so the
 * user can review them in the existing PYQ Import Center preview and save them exactly like any
 * other import (dedupe, microtheme links, images — all reuse the shipped pipeline).
 *
 * Mapping rules (nothing is invented):
 *  * subject  ← the microtheme named in the PDF header is looked up in the seeded catalogue and the
 *               subject of that catalogue row wins; the PDF's own `[SUBJECT]` tag is only a tie-breaker.
 *  * topic    ← the [TopicEntity] that owns the resolved microtheme.
 *  * question ← verbatim PDF text; statements are split out only when the PDF numbered them.
 *  * year     ← the `[YYYY]` tag of each Prelims block (or `[UPSC 2024 · 15 अंक]` for Mains).
 *  * answer   ← the `उत्तर:` letter; explanation ← the bullets that follow it.
 */
object CivilsdailyMicrothemeImporter {

    private val NUMBERED_SUB = Regex("""^\(?(\d{1,2}|[ivxIVX]{1,4})[).]\s+.+$""")

    data class ImportReport(
        val outcome: PdfExtractionOutcome,
        val parsedTotal: Int,
        val parsedPrelims: Int,
        val parsedMains: Int,
        val unmatchedMicrothemes: List<String>,
        val unknownBlocks: Int,
        /** Descriptive (no A/B/C/D) Mains questions, ready for the Mains stage of the same bank. */
        val mainsEntities: List<Pair<PyqQuestionEntity, List<Long>>> = emptyList(),
        val mainsWithoutMicrotheme: Int = 0
    )

    fun looksLikeMicrothemeDocument(pages: List<Pair<Int, String>>): Boolean =
        CivilsdailyMicrothemeParser.looksLikeMicrothemeDocument(pages)

    fun build(
        pageTexts: List<Pair<Int, String>>,
        sourceName: String,
        examCategory: String = OfflineExamCategory.UPSC.code,
        subjects: List<SubjectEntity> = emptyList(),
        microthemes: List<MicrothemeEntity> = emptyList(),
        topics: List<TopicEntity> = emptyList(),
        existingQuestions: List<PyqQuestionEntity> = emptyList(),
        imagesByPage: Map<Int, List<String>> = emptyMap()
    ): ImportReport {
        val parsed = CivilsdailyMicrothemeParser.parse(pageTexts)
        val topicsById = topics.associateBy { it.id }
        val subjectsById = subjects.associateBy { it.id }
        val existingKeys = existingQuestions.map { normalize(it.questionText) }.toHashSet()

        val drafts = ArrayList<OfflinePyqDraft>(parsed.questions.size)
        val unmatched = LinkedHashSet<String>()

        for (q in parsed.questions) {
            if (q.stage != CivilsdailyMicrothemeParser.STAGE_PRELIMS) continue

            val resolved = resolveMicrotheme(q, microthemes)
            if (resolved == null) {
                val name = q.microthemeEnglish.ifBlank { q.microthemeGujarati }.ifBlank { q.microthemeHindi }
                if (name.isNotBlank()) unmatched.add(name)
            }
            val micro = resolved
            val subject = micro?.let { subjectsById[it.subjectId] }
            val topic = micro?.topicId?.let { topicsById[it] }

            val (stem, statements) = splitStatements(q.questionText)

            val missing = buildList {
                if (q.correctOption.isBlank()) add("જવાબ (उत्तर) મળ્યો નથી")
                if (!q.hasAllOptions) add("ચારેય વિકલ્પ મળ્યા નથી")
                if (micro == null) add("માઇક્રોથીમ કેટલોગમાં મળી નહીં")
            }
            val status = when {
                q.correctOption.isBlank() || !q.hasAllOptions -> DraftStatus.MISSING_OPTIONS
                micro == null -> DraftStatus.NEEDS_REVIEW
                else -> DraftStatus.SUCCESSFULLY_PARSED
            }

            val pageImages = imagesByPage[q.pageNumber].orEmpty()
            val dupKey = normalize(stem)
            val duplicate = dupKey.isNotBlank() && existingKeys.contains(dupKey)

            drafts.add(
                OfflinePyqDraft(
                    tempId = "cd_${q.pageNumber}_${q.year}_${UUID.randomUUID().toString().take(6)}",
                    examCategory = if (q.examName.contains("GPSC", true)) OfflineExamCategory.GPSC.code else examCategory,
                    examName = when {
                        q.examName.contains("GPSC", true) -> "GPSC"
                        q.examName.contains("UPSC", true) -> "UPSC"
                        examCategory == OfflineExamCategory.GPSC.code -> "GPSC"
                        else -> "UPSC"
                    },
                    examYear = q.year,
                    paper = "Prelims GS",
                    sourceLabel = sourceName,
                    sourceFromFile = true,
                    pageNumber = q.pageNumber,
                    questionNumber = q.number,
                    subjectId = subject?.id ?: micro?.subjectId,
                    subjectName = subject?.englishAlias?.ifBlank { subject.name } ?: q.subjectTag,
                    topicName = topic?.englishAlias?.ifBlank { topic.name } ?: "",
                    suggestedMicrothemeIds = listOfNotNull(micro?.id),
                    questionType = if (statements.size >= 2) OfflineQuestionType.STATEMENT_BASED.code
                    else OfflineQuestionType.STANDARD_MCQ.code,
                    questionText = stem,
                    statements = statements
                        .map { it.replace(NUMBERED_SUB, "").trim() }
                        .filter { it.isNotBlank() }
                        .ifEmpty { statements },
                    optionA = q.optionA,
                    optionB = q.optionB,
                    optionC = q.optionC,
                    optionD = q.optionD,
                    correctOption = q.correctOption,
                    explanation = buildString {
                        if (q.answerLabel.isNotBlank()) append(q.answerLabel)
                        if (q.explanation.isNotBlank()) {
                            if (isNotEmpty()) append('\n')
                            append(q.explanation)
                        }
                    },
                    additionalNotes = buildString {
                        if (q.microthemeGujarati.isNotBlank()) append("માઇક્રોથીમ: ${q.microthemeGujarati}")
                        else if (q.microthemeHindi.isNotBlank()) append("માઇક્રોથીમ: ${q.microthemeHindi}")
                        if (q.pageNumber > 0) {
                            if (isNotEmpty()) append(" • ")
                            append("PDF પૃષ્ઠ ${q.pageNumber}")
                        }
                    },
                    detectedLanguage = "AUTO",
                    importMode = "PDF_TEXT",
                    status = status,
                    statusReasons = missing,
                    attachedImagePaths = pageImages,
                    isDuplicate = duplicate,
                    selected = !duplicate,
                    reviewedByUser = false
                )
            )
        }

        // ---- Mains: descriptive questions live in the same bank with stage = "MAINS"; they carry
        // no options, so they are inserted directly (deduped by content hash) instead of going
        // through the MCQ preview that requires four options.
        val mainsEntities = ArrayList<Pair<PyqQuestionEntity, List<Long>>>(parsed.mains.size)
        var mainsUnmatched = 0
        for (q in parsed.mains) {
            val micro = resolveMicrotheme(q, microthemes)
            if (micro == null) {
                mainsUnmatched++
                val name = q.microthemeDisplay
                if (name.isNotBlank()) unmatched.add(name)
                continue
            }
            val mainsMicroId = if (micro.id >= MAINS_SYLLABUS_ID_BASE) micro.id else micro.id + MAINS_SYLLABUS_ID_BASE
            val mainsSubjectId = if (micro.subjectId >= MAINS_SYLLABUS_ID_BASE) micro.subjectId
            else micro.subjectId + MAINS_SYLLABUS_ID_BASE
            val topic = micro.topicId?.let { topicsById[it] }
            val examName = if (q.examName.contains("GPSC", true)) "GPSC" else "UPSC"
            mainsEntities.add(
                PyqQuestionEntity(
                    questionText = q.questionText,
                    optionA = "", optionB = "", optionC = "", optionD = "",
                    correctOption = "",
                    explanation = "",
                    examYear = q.year,
                    subjectId = mainsSubjectId,
                    sourcePdfName = sourceName,
                    sourcePageNumber = q.pageNumber,
                    contentHash = QuestionHashes.compute(q.questionText, "", ""),
                    examName = examName,
                    paper = "Mains GS",
                    topicName = topic?.englishAlias?.ifBlank { topic.name } ?: "",
                    questionType = "MAINS",
                    originalLanguage = "MIXED",
                    originalText = q.questionText,
                    examCategory = if (examName == "GPSC") OfflineExamCategory.GPSC.code else OfflineExamCategory.UPSC.code,
                    imagePathsJson = imagesByPage[q.pageNumber].orEmpty().let { paths ->
                        if (paths.isEmpty()) "[]" else paths.joinToString(",", "[", "]") { "\"" + it.replace("\\", "\\\\") + "\"" }
                    },
                    additionalNotes = buildString {
                        append(if (q.marks > 0) "${q.marks} અંક" else "Mains")
                        if (q.microthemeGujarati.isNotBlank()) append(" • માઇક્રોથીમ: ${q.microthemeGujarati}")
                        append(" • PDF પૃષ્ઠ ${q.pageNumber}")
                    },
                    stage = "MAINS"
                ) to listOf(mainsMicroId)
            )
        }

        val status = buildString {
            append("માઇક્રોથીમ PDF: ${parsed.prelims.size} Prelims પ્રશ્નો, ${parsed.mains.size} Mains પ્રશ્નો મળ્યા")
            if (parsed.microthemeHeadings.isNotEmpty()) append(" • ${parsed.microthemeHeadings.size} માઇક્રોથીમ")
            if (unmatched.isNotEmpty()) append(" • ${unmatched.size} માઇક્રોથીમ કેટલોગમાં ન મળી")
            if (parsed.mains.isNotEmpty()) append(" • ${mainsEntities.size} Mains પ્રશ્નો Mains બેંકમાં")
            if (mainsUnmatched > 0) append(" • $mainsUnmatched Mains પ્રશ્નોની માઇક્રોથીમ મળી નહીં")
            val imageCount = imagesByPage.values.sumOf { it.size }
            if (imageCount > 0) append(" • $imageCount ચિત્ર/ડાયાગ્રામ જોડાયા")
        }

        return ImportReport(
            outcome = PdfExtractionOutcome(
                sourceName = sourceName,
                totalPagesChecked = pageTexts.size,
                drafts = drafts,
                statusMessage = status
            ),
            parsedTotal = parsed.questions.size,
            parsedPrelims = parsed.prelims.size,
            parsedMains = parsed.mains.size,
            unmatchedMicrothemes = unmatched.toList(),
            unknownBlocks = 0,
            mainsEntities = mainsEntities,
            mainsWithoutMicrotheme = mainsUnmatched
        )
    }

    /** Splits "stem lines" from the numbered statements the PDF itself numbered. */
    internal fun splitStatements(text: String): Pair<String, List<String>> {
        val lines = text.lines()
        val firstStatement = lines.indexOfFirst { NUMBERED_SUB.matches(it.trim()) }
        if (firstStatement <= 0) return text.trim() to emptyList()
        val stem = lines.subList(0, firstStatement).joinToString("\n").trim()
        val statements = lines.subList(firstStatement, lines.size).map { it.trim() }.filter { it.isNotEmpty() }
        return stem to statements
    }

    /**
     * Finds the catalogue microtheme named in the PDF header. The PDF gives the name in up to three
     * languages; the catalogue stores the user's Gujarati/Punjabi-style name plus an English alias,
     * so all of them are compared after normalisation.
     */
    internal fun resolveMicrotheme(
        q: CivilsdailyMicrothemeParser.ParsedQuestion,
        microthemes: List<MicrothemeEntity>
    ): MicrothemeEntity? {
        val candidates = listOf(q.microthemeGujarati, q.microthemeEnglish, q.microthemeHindi)
            .filter { it.isNotBlank() }
            .map { normalize(it) }
        if (candidates.isEmpty() || microthemes.isEmpty()) return null

        for (c in candidates) {
            microthemes.firstOrNull { normalize(it.name) == c || normalize(it.englishAlias) == c }?.let { return it }
        }
        // tolerate the PDF adding a suffix such as "Based", "and", or a trailing year
        for (c in candidates) {
            if (c.length < 6) continue
            microthemes.firstOrNull {
                val n = normalize(it.name)
                val a = normalize(it.englishAlias)
                (n.length >= 6 && (n.contains(c) || c.contains(n))) ||
                    (a.length >= 6 && (a.contains(c) || c.contains(a)))
            }?.let { return it }
        }
        return null
    }

    private fun normalize(s: String): String =
        s.lowercase().filter { it.isLetterOrDigit() }
}
