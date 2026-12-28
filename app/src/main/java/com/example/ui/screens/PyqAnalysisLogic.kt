package com.example.ui.screens

import com.example.data.db.ExamEntity
import com.example.data.db.LatestQuestionAttemptRow
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.SubjectEntity
import com.example.data.db.isMainsSyllabusId
import com.example.data.mains.MainsPyqRecord

data class MicrothemePyqStat(
    val microtheme: MicrothemeEntity,
    val subjectName: String,
    val subjectColor: String,
    val pyqCount: Int,
    val attemptedCount: Int,
    val correctCount: Int,
    /** year -> question count (desc, then year asc); only years > 0. */
    val yearCounts: List<Pair<Int, Int>> = emptyList(),
    /** exam name -> question count (desc). */
    val examCounts: List<Pair<String, Int>> = emptyList(),
    /** source PDF/book -> question count (desc); blank source lands under "અન્ય". */
    val sourceCounts: List<Pair<String, Int>> = emptyList(),
    /** questionType (MCQ/STATEMENT/…) -> count (desc). */
    val typeCounts: List<Pair<String, Int>> = emptyList(),
    /** Distinct question ids behind this stat — used for coverage math. */
    val distinctQuestionIds: Set<Long> = emptySet(),
    /**
     * exam label -> its years (year desc) with question counts — the multi-exam
     * year display: each exam keeps its own chronological run so the UI can
     * colour the groups differently.
     */
    val examYearCounts: List<Pair<String, List<Pair<Int, Int>>>> = emptyList()
)

/**
 * Pure computation behind PyqMicrothemeAnalysisScreen: per-microtheme stats
 * (with year/exam/source/type breakdowns for side-by-side comparison), the
 * Top-N filter, syllabus coverage, exam-scope coverage for the top-N box and
 * the year-wise distribution. Free of Compose so unit tests can pin it — counts
 * always reflect the questions actually linked under the current exam/year
 * selection, never the historical PDF metadata.
 */
/**
 * Prelims / Mains selection. Both stages live in the PYQ bank (`pyq_questions.stage`).
 * Subjects and microthemes are shared: they are derived from whichever questions
 * the selection matches, so Prelims shows the Prelims subjects/microthemes, Mains
 * the Mains ones, and both together one merged list. Empty selection = both.
 */
object PyqStage {
    const val PRELIMS = "PRELIMS"
    const val MAINS = "MAINS"

    /** True when a question with [stage] belongs to the [selected] stages (empty = all). */
    fun matches(stage: String, selected: Set<String>): Boolean {
        if (selected.isEmpty()) return true
        val key = if (stage == MAINS) MAINS else PRELIMS
        return key in selected
    }

    /** Questions of the selected stages; empty selection keeps everything. */
    fun questionsFor(selected: Set<String>, questions: List<PyqQuestionEntity>): List<PyqQuestionEntity> =
        if (selected.isEmpty()) questions else questions.filter { matches(it.stage, selected) }
}

/**
 * One row of the subject × year table: the subject's questions per exam year, plus the
 * static/mix split the analysis card shows. Nothing here is estimated — every count comes
 * from the questions the screen was given, so moving a question to another subject in the
 * app immediately moves the count.
 */
data class SubjectYearRow(
    /** Canonical (Prelims) subject id; null for questions that carry no known subject. */
    val subjectId: Long?,
    val name: String,
    /** year -> questions of that subject in that year (years > 0 only). */
    val byYear: Map<Int, Int>,
    /** સ્થિર: સિદ્ધાંત/તથ્ય આધારિત પ્રશ્ન (NCERT-સ્ટાન્ડર્ડ બુકનો ભાગ). */
    val staticCount: Int,
    /** મિક્સ: કરંટ અફેર્સ સાથે જોડાયેલો પ્રશ્ન. */
    val mixCount: Int,
    /** અનિશ્ચિત: હજી ચકાસાયેલો નથી — કોઈ આંકડામાં ભેળવાતો નથી. */
    val unknownCount: Int,
    /** Questions of this subject with no exam year — shown as the leftover line. */
    val noYearCount: Int
) {
    val total: Int get() = staticCount + mixCount + unknownCount
}

/**
 * The whole table: [years] newest first, real subjects in [rows] (busiest first, empty
 * subjects last) and the questions without a known subject in [unassigned] so they are
 * never silently dropped. [totalQuestions] is the row sum, i.e. everything passed in.
 */
data class SubjectYearTable(
    val years: List<Int>,
    val rows: List<SubjectYearRow>,
    val unassigned: SubjectYearRow?,
    val totalQuestions: Int
) {
    val staticTotal: Int get() = rows.sumOf { it.staticCount } + (unassigned?.staticCount ?: 0)
    val mixTotal: Int get() = rows.sumOf { it.mixCount } + (unassigned?.mixCount ?: 0)
    val unknownTotal: Int get() = rows.sumOf { it.unknownCount } + (unassigned?.unknownCount ?: 0)
    val noYearTotal: Int get() = rows.sumOf { it.noYearCount } + (unassigned?.noYearCount ?: 0)
}

/** Mutable tally used while [PyqAnalysisLogic.subjectYearTable] walks the questions. */
private class SubjectYearAcc {
    var statics: Int = 0
    var mix: Int = 0
    var unknown: Int = 0
    var noYear: Int = 0
    val byYear: MutableMap<Int, Int> = mutableMapOf()
}

object PyqAnalysisLogic {

    /** Display name for a question's exam: linked exam's name, else the row's label. */
    fun examLabel(question: PyqQuestionEntity, examById: Map<Long, ExamEntity>): String =
        question.examId?.let { examById[it]?.name }?.takeIf { it.isNotBlank() }
            ?: question.examName.ifBlank { "UPSC" }

    /**
     * Gujarati display label for a stored questionType code. Unknown codes (types the
     * user added themselves in the editor) pass through unchanged so custom types stay
     * readable. Legacy aliases (MCQ/STATEMENT/…) map alongside the current enum codes.
     */
    fun questionTypeLabel(code: String): String = when (code) {
        "STANDARD_MCQ", "MCQ" -> "સામાન્ય MCQ"
        "STATEMENT_BASED", "STATEMENT" -> "નિવેદન આધારિત"
        "MULTIPLE_STATEMENTS" -> "અનેક નિવેદનો"
        "CORRECT_INCORRECT_STATEMENTS" -> "સાચા/ખોટા નિવેદનો"
        "MATCH_FOLLOWING" -> "જોડાણ (Match)"
        "CHRONOLOGY_SEQUENCE" -> "કાલક્રમ"
        "ASSERTION_REASON" -> "દાવો-કારણ"
        "CODE_BASED" -> "કોડ આધારિત"
        "MULTIPLE_CORRECT_OPTIONS" -> "અનેક સાચા વિકલ્પ"
        "PASSAGE_BASED" -> "ગદ્યાંશ આધારિત"
        "MAP_DIAGRAM_BASED" -> "નકશો/આકૃતિ"
        "MAP_BASED" -> "નકશા આધારિત"
        "DIAGRAM_BASED" -> "આકૃતિ આધારિત"
        "MULTILINGUAL_PYQ" -> "બહુભાષી PYQ"
        else -> code
    }

    /**
     * A question's source bucket for the analysis charts.
     *
     * It must be the source the question **shows** (written book/chapter or citation, else the
     * પેપર label, else the explicit "સોર્સ ખાલી" bucket) — see [com.example.data.db.paperSourceBucket].
     * The imported file name (`sourcePdfName`) is no longer a source here: it is never displayed
     * as a question's સોર્સ, and charting it attributed questions to sources that are empty.
     */
    fun sourcesOf(question: PyqQuestionEntity): List<String> =
        listOf(com.example.data.db.paperSourceBucket(question))

    /**
     * value -> count for the given questions, sorted by count (desc), ties by
     * name (asc) — the aggregation behind every analysis distribution card
     * (exam / subject / question type / source).
     */
    fun countsBy(
        questions: List<PyqQuestionEntity>,
        key: (PyqQuestionEntity) -> String
    ): List<Pair<String, Int>> =
        questions.groupingBy(key).eachCount().toList()
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })

    /**
     * True when [question] belongs to the current multi-exam selection; an empty
     * [selectedExamIds] means "all exams". Rows without an examId fall back to
     * their examName/examCategory labels so legacy imports still match.
     */
    fun matchesExam(
        question: PyqQuestionEntity,
        exams: List<ExamEntity>,
        selectedExamIds: Set<Long>
    ): Boolean {
        if (selectedExamIds.isEmpty()) return true
        question.examId?.let { return it in selectedExamIds }
        return exams.any { exam ->
            exam.id in selectedExamIds &&
                (exam.name.equals(question.examName, ignoreCase = true) ||
                    exam.shortCode.equals(question.examCategory, ignoreCase = true))
        }
    }

    /**
     * One stat per microtheme, sorted by actual linked-question count (descending).
     * [selectedExamIds] and [selectedYears] narrow the linked questions; empty = all.
     * pyqCount is always the number of real linked questions — a microtheme with
     * no linked questions reports 0, never the bundled historical metadata.
     */
    fun buildStats(
        microthemes: List<MicrothemeEntity>,
        subjects: List<SubjectEntity>,
        exams: List<ExamEntity>,
        links: List<QuestionMicrothemeCrossRef>,
        questions: List<PyqQuestionEntity>,
        attemptMap: Map<Long, LatestQuestionAttemptRow>,
        selectedExamIds: Set<Long> = emptySet(),
        selectedYears: Set<Int> = emptySet()
    ): List<MicrothemePyqStat> {
        val subjectById = subjects.associateBy { it.id }
        val questionById = questions.associateBy { it.id }
        val examNameById = exams.associateBy { it.id }
        val linksByMicrotheme = links.groupBy { it.microthemeId }
        return microthemes.map { micro ->
            val linked = linksByMicrotheme[micro.id].orEmpty()
                .mapNotNull { questionById[it.questionId] }
                .filter { matchesExam(it, exams, selectedExamIds) }
                .filter { selectedYears.isEmpty() || it.examYear in selectedYears }

            var attempted = 0
            var correct = 0
            linked.forEach { q ->
                attemptMap[q.id]?.let { att ->
                    attempted++
                    if (att.isCorrect) correct++
                }
            }

            val subject = subjectById[micro.subjectId]
            MicrothemePyqStat(
                microtheme = micro,
                subjectName = subject?.name ?: "General Studies",
                subjectColor = subject?.colorHex ?: "#6366F1",
                pyqCount = linked.size,
                attemptedCount = attempted,
                correctCount = correct,
                yearCounts = linked.filter { it.examYear > 0 }
                    .groupingBy { it.examYear }.eachCount()
                    .toList()
                    .sortedWith(compareByDescending<Pair<Int, Int>> { it.second }.thenBy { it.first }),
                examCounts = linked.groupingBy { examLabel(it, examNameById) }
                    .eachCount().toList().sortedByDescending { it.second },
                sourceCounts = linked.flatMap { sourcesOf(it) }
                    .groupingBy { it }.eachCount().toList().sortedByDescending { it.second },
                typeCounts = linked.groupingBy { it.questionType.ifBlank { "MCQ" } }
                    .eachCount().toList().sortedByDescending { it.second },
                distinctQuestionIds = linked.mapTo(mutableSetOf()) { it.id },
                examYearCounts = linked.filter { it.examYear > 0 }
                    .groupBy { examLabel(it, examNameById) }
                    .map { (exam, qs) ->
                        exam to qs.groupingBy { it.examYear }.eachCount().toList()
                            .sortedByDescending { it.first }
                    }
                    .sortedByDescending { group -> group.second.sumOf { it.second } }
            )
        }.sortedByDescending { it.pyqCount }
    }

    /** Top-N importance filter used by the analysis chips (TOP80 = first 80 themes). */
    fun applyTopFilter(stats: List<MicrothemePyqStat>, filter: String): List<MicrothemePyqStat> =
        when (filter) {
            "TOP10" -> stats.take(10)
            "TOP20" -> stats.take(20)
            "TOP30" -> stats.take(30)
            "TOP80" -> stats.take(80)
            else -> stats
        }

    /** (covered, total, percent): microthemes with at least one actual question. */
    fun coverage(stats: List<MicrothemePyqStat>): Triple<Int, Int, Int> {
        val total = stats.size
        val covered = stats.count { it.pyqCount > 0 }
        val percent = if (total == 0) 0 else (covered * 100 + total / 2) / total
        return Triple(covered, total, percent)
    }

    /**
     * The questions in scope for the current exam + year + subject selection —
     * the denominator for "what % of the selected exams do the top themes cover".
     * Empty sets mean "all" on that axis; subject membership uses question.subjectId.
     */
    fun scopeQuestions(
        questions: List<PyqQuestionEntity>,
        exams: List<ExamEntity>,
        selectedExamIds: Set<Long>,
        selectedSubjectIds: Set<Long> = emptySet(),
        selectedYears: Set<Int> = emptySet(),
        selectedStages: Set<String> = emptySet()
    ): List<PyqQuestionEntity> =
        questions.filter { q ->
            PyqStage.matches(q.stage, selectedStages) &&
                matchesExam(q, exams, selectedExamIds) &&
                (selectedYears.isEmpty() || q.examYear in selectedYears) &&
                (selectedSubjectIds.isEmpty() ||
                    (q.subjectId != null && q.subjectId in selectedSubjectIds))
        }

    /**
     * (distinct questions inside [topStats], total scope questions, covered %):
     * a question linked to several top themes counts once; the share is of the
     * current exam/year/subject scope.
     */
    fun topCovered(topStats: List<MicrothemePyqStat>, scopeCount: Int): Triple<Int, Int, Int> {
        val distinct = topStats.flatMapTo(mutableSetOf()) { it.distinctQuestionIds }.size
        val percent = if (scopeCount == 0) 0 else (distinct * 100 + scopeCount / 2) / scopeCount
        return Triple(distinct, scopeCount, percent)
    }

    /**
     * Which content falls inside the syllabus screens' exam+year scope. When
     * [active] is false (no exam and no year selected) consumers show everything
     * as before; when active, only the ids listed here may be displayed.
     */
    data class SyllabusScope(
        val active: Boolean,
        val questionIds: Set<Long> = emptySet(),
        val microthemeIds: Set<Long> = emptySet(),
        val subjectIds: Set<Long> = emptySet()
    )

    /**
     * Year filter options everywhere: the years present in questions plus the
     * years the user added on the Syllabus screen (remembered in preferences),
     * newest first. An added year shows up as an option even before any
     * question uses it.
     */
    fun mergedYearOptions(questionYears: Collection<Int>, customYears: Collection<Int>): List<Int> =
        (questionYears + customYears).filter { it > 0 }.distinct().sortedDescending()

    /**
     * Whether a question belongs to a subject for practice: either it carries the
     * subject directly, or it is linked to one of the subject's microthemes (i.e.
     * filed under one of its topics). The syllabus tree is વિષય → ટોપિક →
     * માઇક્રોથીમ → પ્રશ્નો, so subject practice must follow the links, not only
     * the question's own subject id.
     */
    fun questionBelongsToSubject(
        questionSubjectId: Long?,
        linkedMicrothemeIds: Collection<Long>,
        subjectMicrothemeIds: Set<Long>,
        subjectId: Long
    ): Boolean =
        questionSubjectId == subjectId || linkedMicrothemeIds.any { it in subjectMicrothemeIds }

    /** Distinct ids of every question belonging to [subjectId] (see [questionBelongsToSubject]). */
    fun subjectPracticeQuestionIds(
        questions: List<PyqQuestionEntity>,
        links: List<QuestionMicrothemeCrossRef>,
        subjectId: Long,
        subjectMicrothemeIds: Set<Long>
    ): Set<Long> {
        val linksByQuestion = links.groupBy({ it.questionId }, { it.microthemeId })
        return questions
            .filter {
                questionBelongsToSubject(
                    it.subjectId,
                    linksByQuestion[it.id].orEmpty(),
                    subjectMicrothemeIds,
                    subjectId
                )
            }
            .map { it.id }
            .toSet()
    }

    /** A Prelims id stays as is; a Mains copy folds onto its Prelims (canonical) id. */
    fun canonicalId(id: Long): Long =
        if (isMainsSyllabusId(id)) id - com.example.data.db.MAINS_SYLLABUS_ID_BASE else id

    /**
     * Builds the subject × year table (the PDF-style કોષ્ટક): per-year counts for every
     * subject plus the સ્થિર / મિક્સ / અનિશ્ચિત split (from each question's stored
     * [PyqQuestionEntity.questionNature]) and the leftovers. Subjects with no questions stay in the table with zeroes — the user asked
     * for every subject of the app, not only the busy ones — and questions without a known
     * subject land in [SubjectYearTable.unassigned] instead of vanishing from the totals.
     */
    fun subjectYearTable(
        questions: List<PyqQuestionEntity>,
        subjects: List<SubjectEntity>
    ): SubjectYearTable {
        val subjectById = subjects.associateBy { canonicalId(it.id) }
        val years = questions.asSequence()
            .map { it.examYear }
            .filter { it > 0 }
            .distinct()
            .sortedDescending()
            .toList()

        val accumulators = LinkedHashMap<Long?, SubjectYearAcc>()
        // Every known subject gets a row, so the table can honestly show a 0.
        subjectById.keys.forEach { accumulators[it] = SubjectYearAcc() }
        questions.forEach { question ->
            val canonicalSubject = question.subjectId
                ?.takeIf { it > 0L }
                ?.let { canonicalId(it) }
                ?.takeIf { subjectById.containsKey(it) }
            val acc = accumulators.getOrPut(canonicalSubject) { SubjectYearAcc() }
            when (question.questionNature) {
                PyqNature.STATIC -> acc.statics++
                PyqNature.MIX -> acc.mix++
                else -> acc.unknown++
            }
            if (question.examYear > 0) acc.byYear[question.examYear] = (acc.byYear[question.examYear] ?: 0) + 1
            else acc.noYear++
        }

        fun rowOf(id: Long?, acc: SubjectYearAcc, fallbackName: String): SubjectYearRow {
            val subject = id?.let { subjectById[it] }
            val name = subject?.let { it.gujaratiName.ifBlank { it.name } }?.takeIf { it.isNotBlank() }
                ?: fallbackName
            return SubjectYearRow(
                subjectId = id,
                name = name,
                byYear = acc.byYear.toSortedMap(compareByDescending { it }),
                staticCount = acc.statics,
                mixCount = acc.mix,
                unknownCount = acc.unknown,
                noYearCount = acc.noYear
            )
        }

        val unassignedAcc = accumulators.remove(null)
        val rows = accumulators
            .map { (id, acc) -> rowOf(id, acc, "અન્ય") }
            .sortedWith(compareByDescending<SubjectYearRow> { it.total }.thenBy { it.name })
        return SubjectYearTable(
            years = years,
            rows = rows,
            unassigned = unassignedAcc?.let { rowOf(null, it, "વિષય વગરના") },
            totalQuestions = questions.size
        )
    }

    /**
     * Questions per subject, counted through both ways a question reaches a subject: its own
     * subjectId and the microthemes it is filed under. Ids fold onto the canonical (Prelims)
     * subject id, so a Mains copy's questions count for the same syllabus subject — this is
     * what the subject cards show ("જોડાયેલ PYQs").
     */
    fun questionCountsBySubject(
        questions: List<PyqQuestionEntity>,
        links: List<QuestionMicrothemeCrossRef>,
        microthemes: List<MicrothemeEntity>
    ): Map<Long, Int> {
        if (questions.isEmpty()) return emptyMap()
        val subjectByMicrotheme = microthemes.associate { it.id to canonicalId(it.subjectId) }
        val microsByQuestion = links.groupBy({ it.questionId }, { it.microthemeId })
        val counts = HashMap<Long, Int>()
        questions.forEach { question ->
            val owners = HashSet<Long>(2)
            question.subjectId?.let { owners.add(canonicalId(it)) }
            microsByQuestion[question.id].orEmpty().forEach { microthemeId ->
                subjectByMicrotheme[microthemeId]?.let { owners.add(it) }
            }
            owners.forEach { counts[it] = (counts[it] ?: 0) + 1 }
        }
        return counts
    }

    /**
     * Derives the syllabus scope from the current selection: the questions that
     * match exam + year, the microthemes linked to those questions, and the
     * subjects that own either of them (a subject stays visible when it has
     * scoped questions even if no microtheme is linked).
     */
    /**
     * Questions that belong to any of [microthemeIds] through the question↔microtheme links. Used by
     * a topic screen so its "PYQ પ્રેક્ટિસ" practises exactly that topic's microthemes.
     */
    fun questionIdsLinkedTo(
        microthemeIds: Collection<Long>,
        links: List<com.example.data.db.QuestionMicrothemeCrossRef>
    ): Set<Long> {
        if (microthemeIds.isEmpty()) return emptySet()
        val wanted = microthemeIds.toSet()
        return links.asSequence()
            .filter { it.microthemeId in wanted }
            .map { it.questionId }
            .toSet()
    }

    fun syllabusScope(
        questions: List<PyqQuestionEntity>,
        links: List<QuestionMicrothemeCrossRef>,
        microthemes: List<MicrothemeEntity>,
        exams: List<ExamEntity>,
        selectedExamIds: Set<Long>,
        selectedYears: Set<Int>,
        selectedStages: Set<String> = emptySet()
    ): SyllabusScope {
        if (selectedExamIds.isEmpty() && selectedYears.isEmpty() && selectedStages.isEmpty()) {
            return SyllabusScope(active = false)
        }
        val qIds = scopeQuestions(
            questions = questions,
            exams = exams,
            selectedExamIds = selectedExamIds,
            selectedYears = selectedYears,
            selectedStages = selectedStages
        ).mapTo(mutableSetOf()) { it.id }
        val mIds = links.filterTo(mutableSetOf()) { it.questionId in qIds }.map { it.microthemeId }.toSet()
        val sIds = mutableSetOf<Long>()
        microthemes.forEach { m -> if (m.id in mIds) sIds.add(m.subjectId) }
        questions.forEach { q -> if (q.id in qIds) q.subjectId?.let { sIds.add(it) } }
    
    return SyllabusScope(
            active = true,
            questionIds = qIds,
            microthemeIds = mIds,
            subjectIds = sIds
        )
    }

    /**
     * Questions per microtheme for the scoped question ids, using
     * (questionId, microthemeId) link pairs; unknown themes are skipped and
     * the result is sorted by count descending (name ascending on ties) —
     * the exact "most → least" order of the analysis table.
     */
    fun themeCounts(
        scopedQuestionIds: Set<Long>,
        links: List<Pair<Long, Long>>,
        themeNameById: Map<Long, String>
    ): List<Pair<String, Int>> {
        val counts = mutableMapOf<String, Int>()
        for ((questionId, themeId) in links) {
            if (questionId !in scopedQuestionIds) continue
            val name = themeNameById[themeId] ?: continue
            counts[name] = (counts[name] ?: 0) + 1
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key to it.value }
    }

    /**
     * Coaching-style auto insights (Gujarati) for the analysis screen — every
     * line carries the figures it is based on (weightage, trends, coverage,
     * accuracy), so the reader sees the complete topper/coaching summary;
     * empty when the selection has no questions.
     */
    fun coachingInsights(
        subjectCounts: List<Pair<String, Int>>,
        yearCounts: List<Pair<Int, Int>>,
        sourceCounts: List<Pair<String, Int>>,
        typeCounts: List<Pair<String, Int>>,
        topThemeName: String?,
        topThemeCount: Int,
        totalQuestions: Int,
        totalMicrothemes: Int,
        coveredThemes: Int,
        attempted: Int,
        correct: Int
    ): List<String> {
        if (totalQuestions == 0) return emptyList()
        fun pct(n: Int): Int = (n * 100 + totalQuestions / 2) / totalQuestions
        val out = mutableListOf<String>()

        if (subjectCounts.isNotEmpty()) {
            val top3 = subjectCounts.take(3)
            val share = pct(top3.sumOf { it.second })
            val names = top3.joinToString(", ") { it.first }
            out += if (subjectCounts.size >= 3)
                "ભારેત્વ: $names = $share% પ્રશ્નો — પહેલા એમને વધુ સમય આપો."
            else
                "વિષય ભારેત્વ: $names = $share% પ્રશ્નો."
        }

        if (yearCounts.isNotEmpty()) {
            val peak = yearCounts.maxBy { it.second }
            val avg = (totalQuestions + yearCounts.size / 2) / yearCounts.size
            out += "વર્ષ ટ્રેન્ડ: ${peak.first}માં સૌથી વધુ ${peak.second} પ્રશ્નો • સરેરાશ $avg/વર્ષ."
        }

        if (sourceCounts.isNotEmpty()) {
            val top = sourceCounts.first()
            out += if (top.first == com.example.data.db.NO_SOURCE_BUCKET) {
                // Honest line when the biggest bucket is "no source written" — the chart must
                // not pretend the questions came from somewhere.
                "સ્રોત: ${pct(top.second)}% પ્રશ્નોમાં સોર્સ/પેપર લખાયેલું નથી — પ્રશ્ન એડિટ કરી સોર્સ ઉમેરો."
            } else {
                "સ્રોત: ${top.first}માંથી ${pct(top.second)}% પ્રશ્નો — અન્ય સ્રોત પણ આવરતા રાખો."
            }
        }

        if (typeCounts.isNotEmpty()) {
            val top = typeCounts.first()
            out += "પ્રકાર: ${questionTypeLabel(top.first)} ${pct(top.second)}% — એ પ્રકારના mock વધુ આપો."
        }

        if (!topThemeName.isNullOrBlank() && topThemeCount > 0) {
            out += "વારંવાર પૂછાતી થીમ: $topThemeName — $topThemeCount પ્રશ્નો."
        }

        if (totalMicrothemes > 0) {
            val cov = (coveredThemes * 100 + totalMicrothemes / 2) / totalMicrothemes
            out += if (cov >= 80)
                "સિલેબસ કવરેજ $cov% — 80% ટાર્ગેટ પૂર્ણ ✓."
            else
                "સિલેબસ કવરેજ $cov% — 80% ટાર્ગેટથી ${80 - cov}% દૂર."
        }

        if (attempted > 0) {
            val acc = (correct * 100 + attempted / 2) / attempted
            out += if (acc >= 80)
                "ચોકસાઈ $acc% — 80%+ ટોપર-સ્તરનું લક્ષ્ય પૂર્ણ ✓."
            else
                "ચોકસાઈ $acc% — 80%+ સુધી પહોંચવા ${80 - acc}% વધારો જરૂરી."
        } else {
            out += "હજુ કોઈ પ્રયાસ નોંધાયો નથી — પ્રેક્ટિસ શરૂ કરો."
        }

        return out
    }

    /**
     * examYear -> question count for the exam (and optional year) selection,
     * ascending, so the chart shows how the yearly load differs. Rows with no
     * year (0) are excluded.
     */
    fun yearDistribution(
        questions: List<PyqQuestionEntity>,
        exams: List<ExamEntity>,
        selectedExamIds: Set<Long>,
        selectedYears: Set<Int> = emptySet()
    ): List<Pair<Int, Int>> =
        questions
            .filter {
                it.examYear > 0 &&
                    matchesExam(it, exams, selectedExamIds) &&
                    (selectedYears.isEmpty() || it.examYear in selectedYears)
            }
            .groupingBy { it.examYear }
            .eachCount()
            .toList()
            .sortedBy { it.first }
}
