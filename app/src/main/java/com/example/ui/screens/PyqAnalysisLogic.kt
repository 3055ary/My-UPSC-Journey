package com.example.ui.screens

import com.example.data.db.ExamEntity
import com.example.data.db.LatestQuestionAttemptRow
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.SubjectEntity
import com.example.data.db.isMainsSyllabusId
import com.example.data.mains.MainsPyqRecord
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray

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

// Compiled once (these run per question during list/analysis composition).
private val STI_TOKEN_REGEX = Regex("(^|[^A-Z])STI([^A-Z]|$)")
private val CODED_OPTION_PATTERN = Regex("^\\s*[a-d]\\s*[-–—:]\\s*[1-9]")
private val CODED_PERMUTATION_PATTERN = Regex("^\\s*[1-6]\\s*[-–—,;]\\s*[1-6](\\s*[-–—,;]\\s*[1-6]){2,}\\s*$")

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
     * Gujarati display label for a stored questionType code — the 13 types of the
     * "UPSC Prelims MCQ Types (2020–2025)" taxonomy, labelled exactly as the reference
     * PDF. Unknown codes (types the user added themselves in the editor) pass through
     * unchanged so custom types stay readable. Legacy codes from the previous taxonomy
     * map to their closest PDF-type label so old rows still read sensibly until the
     * one-time type backfill (v2) rewrites them.
     */
    fun questionTypeLabel(code: String): String = when (code) {
        "THREE_STATEMENT_ASSERT_REASON" ->
            com.example.data.pyqimport.OfflineQuestionType.THREE_STATEMENT_ASSERT_REASON.labelGu
        "FIVE_OR_MORE_STATEMENTS" ->
            com.example.data.pyqimport.OfflineQuestionType.FIVE_OR_MORE_STATEMENTS.labelGu
        "THREE_COLUMN_HOW_MANY_CORRECT" ->
            com.example.data.pyqimport.OfflineQuestionType.THREE_COLUMN_HOW_MANY_CORRECT.labelGu
        "THREE_COLUMN_ELIMINATION" ->
            com.example.data.pyqimport.OfflineQuestionType.THREE_COLUMN_ELIMINATION.labelGu
        "TWO_COLUMN_HOW_MANY_CORRECT" ->
            com.example.data.pyqimport.OfflineQuestionType.TWO_COLUMN_HOW_MANY_CORRECT.labelGu
        "FOUR_STATEMENT_ELIMINATION" ->
            com.example.data.pyqimport.OfflineQuestionType.FOUR_STATEMENT_ELIMINATION.labelGu
        "THREE_STATEMENT_ELIMINATION" ->
            com.example.data.pyqimport.OfflineQuestionType.THREE_STATEMENT_ELIMINATION.labelGu
        "THREE_STATEMENT_HOW_MANY_CORRECT" ->
            com.example.data.pyqimport.OfflineQuestionType.THREE_STATEMENT_HOW_MANY_CORRECT.labelGu
        "THREE_STATEMENT_PAIR_OPTIONS" ->
            com.example.data.pyqimport.OfflineQuestionType.THREE_STATEMENT_PAIR_OPTIONS.labelGu
        "TWO_STATEMENT_ASSERT_REASON" ->
            com.example.data.pyqimport.OfflineQuestionType.TWO_STATEMENT_ASSERT_REASON.labelGu
        "TWO_STATEMENT_STANDARD" ->
            com.example.data.pyqimport.OfflineQuestionType.TWO_STATEMENT_STANDARD.labelGu
        "DIRECT_SINGLE_STATEMENT" ->
            com.example.data.pyqimport.OfflineQuestionType.DIRECT_SINGLE_STATEMENT.labelGu
        "TWO_COLUMN_ELIMINATION" ->
            com.example.data.pyqimport.OfflineQuestionType.TWO_COLUMN_ELIMINATION.labelGu
        // Legacy aliases (previous taxonomy / plain default) → closest PDF-type labels.
        "STANDARD_MCQ", "MCQ" -> "સીધો એકલું વિધાન (A, B, C, D)"
        "STATEMENT_BASED", "MULTIPLE_STATEMENTS", "CORRECT_INCORRECT_STATEMENTS" ->
            "3 વિધાન એલીમીનેશન"
        "MATCH_FOLLOWING", "CHRONOLOGY_SEQUENCE" -> "2 કોલમ જોડકા — એલીમીનેશન"
        "ASSERTION_REASON" -> "2 વિધાન દાવો-કારણ (વિધાન 1, 2)"
        "CODE_BASED", "MULTIPLE_CORRECT_OPTIONS" -> "3 વિધાન એલીમીનેશન"
        "PASSAGE_BASED" -> "3 વિધાન એલીમીનેશન"
        "MAP_DIAGRAM_BASED", "MAP_BASED", "DIAGRAM_BASED" -> "સીધો એકલું વિધાન (A, B, C, D)"
        "MULTILINGUAL_PYQ" -> "સીધો એકલું વિધાન (A, B, C, D)"
        else -> code
    }

    /** English label of a stored questionType code (for the bilingual analysis table). */
    fun questionTypeLabelEn(code: String): String =
        com.example.data.pyqimport.OfflineQuestionType.entries
            .firstOrNull { it.code == code }?.label ?: code

    /** Subject columns of the GPSC question-pattern table (the reference PDF's six groups). */
    enum class GpscPatternSubjectGroup(val labelGu: String, val labelEn: String) {
        SCIENCE("વિજ્ઞાન", "Sci"),
        ECONOMY("અર્થતંત્ર", "Eco"),
        GEO_ENV("ભૂગોળ & પર્યાવરણ", "Geo & Env"),
        POLITY("બંધારણ", "Polity"),
        HISTORY_CULTURE("ઇતિહાસ & સાંસ્કૃતિક", "His & Cul"),
        MATHS("ગણિત", "Maths"),
        OTHER("અન્ય વિષયો", "Other")
    }

    /**
     * One exam column of the question-pattern table. Every exam present in the selected
     * scope gets its own column (UPSC, GPSC, DySO, STI, ...), keyed by its first name word,
     * so UPSC questions are counted under UPSC instead of a catch-all bucket.
     */
    data class GpscPatternExamBucket(val label: String, val shortLabel: String) {
        companion object {
            val DYSO = GpscPatternExamBucket("DySO", "DySO")
            val STI = GpscPatternExamBucket("STI", "STI")
            val GPSC_OTHER = GpscPatternExamBucket("GPSC", "GPSC")
            val UPSC = GpscPatternExamBucket("UPSC", "UPSC")
            val OTHER = GpscPatternExamBucket("અન્ય", "અન્ય")

            /** Column for a question's exam name: its first word ("UPSC CSE" -> UPSC). */
            fun forExamName(name: String): GpscPatternExamBucket {
                val first = name.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
                    .take(8)
                return if (first.isEmpty()) OTHER else GpscPatternExamBucket(first, first)
            }
        }
    }

    /** One sub-row of the pattern table (e.g. match-question answer "C"). */
    data class GpscPatternRow(
        val groupKey: String,
        val rowKey: String,
        val rowLabel: String,
        /** (subject group, exam bucket) -> classified questions in that cell. */
        val counts: Map<Pair<GpscPatternSubjectGroup, GpscPatternExamBucket>, Int>
    ) {
        fun count(
            subject: GpscPatternSubjectGroup,
            exam: GpscPatternExamBucket
        ): Int = counts[subject to exam] ?: 0

        /** The PDF's "કુલ" cell: this sub-row across every subject, for one exam bucket. */
        fun rowTotal(exam: GpscPatternExamBucket): Int =
            counts.filterKeys { it.second == exam }.values.sum()
    }

    /** One format group of the pattern table (e.g. "3 વિધાનો — વિધાન આધારિત") with its મહાકુલ row. */
    data class GpscPatternGroup(
        val groupKey: String,
        val title: String,
        val rows: List<GpscPatternRow>,
        /** The PDF's "મહાકુલ" per exam bucket: the whole group across rows and subjects. */
        val totalsByExam: Map<GpscPatternExamBucket, Int>
    ) {
        fun total(exam: GpscPatternExamBucket): Int = totalsByExam[exam] ?: 0
    }

    /**
     * The complete GPSC question-pattern ANALYSIS, following the reference PDF
     * "GPSC પરીક્ષા પ્રશ્ન-પ્રકાર અને સાચા વિકલ્પ વિશ્લેષણ ચાર્ટ (DySO 1-8 & STI 1-27)":
     * rows are the PDF's nine question formats with their correct-option sub-rows,
     * columns are subject group × exam series. Unlike the PDF (a static chart of past
     * papers), every number here is recomputed from the questions actually in the app,
     * so editing a question's subject, options or solved answer moves the count here
     * on the next recomposition. [scopedCount] is every question handed in;
     * classified + missing-answer + unclassified always add back up to it, so nothing
     * is silently dropped — the card lists the leftovers under the table.
     */
    data class GpscPatternAnalysis(
        /** The PDF's six subject groups, plus OTHER when any scoped question maps there. */
        val subjectGroups: List<GpscPatternSubjectGroup>,
        /** DySO and STI always (the PDF's columns), then GPSC-other / other exams when present. */
        val examBuckets: List<GpscPatternExamBucket>,
        /** The nine format groups in PDF order, each with all its sub-rows (zero rows kept). */
        val groups: List<GpscPatternGroup>,
        /** Every scoped Prelims question handed to the computation. */
        val scopedCount: Int,
        /** Questions placed into a table cell. */
        val classifiedCount: Int,
        /** Questions with no solved answer stored — they cannot sit in a correct-option row. */
        val missingAnswerCount: Int,
        /** reason key -> count for solved questions whose format row stayed unclear. */
        val unclassifiedCounts: Map<String, Int>
    ) {
        fun cellCount(
            groupKey: String,
            rowKey: String,
            subject: GpscPatternSubjectGroup,
            exam: GpscPatternExamBucket
        ): Int = groups.firstOrNull { it.groupKey == groupKey }
            ?.rows?.firstOrNull { it.rowKey == rowKey }
            ?.count(subject, exam) ?: 0

        fun rowTotal(groupKey: String, rowKey: String, exam: GpscPatternExamBucket): Int =
            groups.firstOrNull { it.groupKey == groupKey }
                ?.rows?.firstOrNull { it.rowKey == rowKey }
                ?.rowTotal(exam) ?: 0

        fun groupTotal(groupKey: String, exam: GpscPatternExamBucket): Int =
            groups.firstOrNull { it.groupKey == groupKey }?.total(exam) ?: 0

        /** Bottom TOTAL row cell: every classified question of one subject × exam column. */
        fun subjectExamTotal(subject: GpscPatternSubjectGroup, exam: GpscPatternExamBucket): Int =
            groups.sumOf { group -> group.rows.sumOf { it.count(subject, exam) } }

        /** Bottom TOTAL row "કુલ" cell: every classified question of one exam bucket. */
        fun examTotal(exam: GpscPatternExamBucket): Int =
            groups.sumOf { it.total(exam) }
    }

    /** Leftover reason for Mains questions, which have no options to classify. */
    const val MAINS_NOT_MCQ = "MAINS_NOT_MCQ"

    /** Gujarati label for a leftover reason of [gpscQuestionPatternAnalysis]. */
    fun gpscPatternUnclassifiedLabel(reason: String): String = when (reason) {
        "MISSING_ANSWER" -> "સાચો વિકલ્પ નથી"
        "EXTRA_OPTION" -> "A–D સિવાયનો સાચો વિકલ્પ (E/F)"
        "ANSWER_LETTER_MISSING" -> "સાચા વિકલ્પનો અક્ષર નથી"
        "CORRECT_OPTION_TEXT_MISSING" -> "સાચા વિકલ્પનું લખાણ ખાલી છે"
        "ASSERTION_OPTION_UNCLEAR" -> "દાવો–કારણનો સાચો વિકલ્પ સ્પષ્ટ નથી"
        "TWO_OPTION_UNCLEAR" -> "2 વિધાનનો સાચો વિકલ્પ સ્પષ્ટ નથી"
        "STATEMENT_OPTION_UNCLEAR" -> "વિધાનોનો સાચો વિકલ્પ સ્પષ્ટ નથી"
        "HOW_MANY_OPTION_UNCLEAR" -> "કેટલા સાચાનો જવાબ સ્પષ્ટ નથી"
        "TRUE_FALSE_OPTION_UNCLEAR" -> "સાચું/ખોટુંનો જવાબ સ્પષ્ટ નથી"
        MAINS_NOT_MCQ -> "મુખ્ય પરીક્ષાના પ્રશ્ન (A–D વિકલ્પ નથી)"
        else -> reason
    }

    private data class GpscPatternRowDef(val rowKey: String, val rowLabel: String)

    private data class GpscPatternGroupDef(
        val groupKey: String,
        val groupTitle: String,
        val rows: List<GpscPatternRowDef>
    )

    /** The nine format groups of the reference PDF, in PDF order, with every sub-row. */
    private val GPSC_PATTERN_GROUP_DEFS: List<GpscPatternGroupDef> = listOf(
        GpscPatternGroupDef(
            "SINGLE_GENERAL", "સિંગલ વિધાન સામાન્ય વિકલ્પ",
            listOf("A", "B", "C", "D").map { GpscPatternRowDef(it, "વિકલ્પ $it") }
        ),
        GpscPatternGroupDef(
            "MATCH", "જોડકા / ક્રમમાં ગોઠવો",
            listOf("A", "B", "C", "D").map { GpscPatternRowDef(it, "વિકલ્પ $it") }
        ),
        GpscPatternGroupDef(
            "TRUE_FALSE", "સિંગલ વિધાન સાચું/ખોટું",
            listOf(
                GpscPatternRowDef("TRUE", "સાચું"),
                GpscPatternRowDef("FALSE", "ખોટું")
            )
        ),
        GpscPatternGroupDef(
            "TWO_STANDARD", "2 વિધાનો સામાન્ય",
            listOf(
                GpscPatternRowDef("ONLY_1", "ફક્ત 1"),
                GpscPatternRowDef("ONLY_2", "ફક્ત 2"),
                GpscPatternRowDef("BOTH", "1 અને 2 બંને"),
                GpscPatternRowDef("NONE", "એકપણ નહીં")
            )
        ),
        GpscPatternGroupDef(
            "ASSERTION", "કારણ & વિધાન",
            listOf(
                GpscPatternRowDef("BOTH_EXPLAIN", "બંને સાચા, સમજૂતી ✓"),
                GpscPatternRowDef("BOTH_NO_EXPLAIN", "બંને સાચા, સમજૂતી ✗"),
                GpscPatternRowDef("ONE_TRUE", "1 સાચું, 2 ખોટું"),
                GpscPatternRowDef("TWO_TRUE", "1 ખોટું, 2 સાચું")
            )
        ),
        GpscPatternGroupDef(
            "THREE_STATEMENT", "3 વિધાનો વિધાન આધારત",
            listOf(
                GpscPatternRowDef("ONE", "એક સાચું"),
                GpscPatternRowDef("TWO", "બે સાચા"),
                GpscPatternRowDef("ALL", "બધા સાચા"),
                GpscPatternRowDef("NONE", "એકપણ નહીં")
            )
        ),
        GpscPatternGroupDef(
            "HOW_MANY", "3 વિધાનો કેટલા સાચા (A, B, C, D)",
            listOf(
                GpscPatternRowDef("A_ONE", "A — એક (ફક્ત એક)"),
                GpscPatternRowDef("B_TWO", "B — બે (ફક્ત બે)"),
                GpscPatternRowDef("C_ALL", "C — બધા (ત્રણેય)"),
                GpscPatternRowDef("D_NONE", "D — એકપણ નહીં")
            )
        ),
        GpscPatternGroupDef(
            "FOUR_STATEMENT", "4 વિધાનોની સંખ્યા",
            listOf(
                GpscPatternRowDef("ONE", "એક સાચું"),
                GpscPatternRowDef("TWO", "બે સાચા"),
                GpscPatternRowDef("THREE", "ત્રણ સાચા"),
                GpscPatternRowDef("ALL", "બધા સાચા"),
                GpscPatternRowDef("NONE", "એકપણ નહીં")
            )
        ),
        GpscPatternGroupDef(
            "FIVE_STATEMENT", "5 વિધાનોની સંખ્યા",
            listOf(
                GpscPatternRowDef("ONE", "એક સાચું"),
                GpscPatternRowDef("TWO", "બે સાચા"),
                GpscPatternRowDef("THREE", "ત્રણ સાચા"),
                GpscPatternRowDef("FOUR", "ચાર સાચા"),
                GpscPatternRowDef("ALL", "બધા સાચા"),
                GpscPatternRowDef("NONE", "એકપણ નહીં")
            )
        )
    )

    /**
     * Builds the GPSC question-pattern table for the scoped Prelims [questions]:
     * every question is placed by its subject group, its exam series and — from its
     * own options and solved answer — into exactly one format sub-row of the PDF.
     * Questions without a solved answer, or whose correct option cannot be read,
     * are reported as leftovers instead of being forced into a wrong cell.
     * App subjects the PDF has no group for are merged openly: કૃષિ → અર્થતંત્ર,
     * શાસન અને આંતરરાષ્ટ્રીય સંબંધો → બંધારણ, તર્ક અને CSAT → ગણિત; કરંટ અફેર્સ,
     * નૈતિકતા અને બાકીના વિષયો land in the "અન્ય વિષયો" group (shown only when used).
     */
    fun gpscQuestionPatternAnalysis(
        questions: List<PyqQuestionEntity>,
        subjects: List<SubjectEntity>,
        exams: List<ExamEntity>
    ): GpscPatternAnalysis {
        val subjectById = subjects.associateBy { it.id }
        val examById = exams.associateBy { it.id }

        val fixedSubjects = listOf(
            GpscPatternSubjectGroup.SCIENCE,
            GpscPatternSubjectGroup.ECONOMY,
            GpscPatternSubjectGroup.GEO_ENV,
            GpscPatternSubjectGroup.POLITY,
            GpscPatternSubjectGroup.HISTORY_CULTURE,
            GpscPatternSubjectGroup.MATHS
        )
        val hasOtherSubject = questions.any {
            gpscPatternSubjectGroup(it, subjectById) == GpscPatternSubjectGroup.OTHER
        }
        val subjectGroups = if (hasOtherSubject) {
            fixedSubjects + GpscPatternSubjectGroup.OTHER
        } else {
            fixedSubjects
        }

        // Only the exams actually in the selected scope become columns: DySO and STI first
        // (the PDF's series), then every other exam alphabetically.
        // Mains questions carry no A–D options, so they never sit in a cell: they are only
        // counted as leftovers. Columns come from the MCQ (non-Mains) questions only.
        val mcqQuestions = questions.filter { it.stage != PyqStage.MAINS }
        val examBuckets = mcqQuestions.map { gpscPatternExamBucket(it, examById) }.toSet()
            .sortedWith(compareBy<GpscPatternExamBucket>({ examColumnPriority(it) }, { it.label }))

        val tallies = mutableMapOf<Pair<GpscPatternSubjectGroup, GpscPatternExamBucket>, MutableMap<Pair<String, String>, Int>>()
        var classified = 0
        var missingAnswer = 0
        val unclassified = mutableMapOf<String, Int>()
        questions.forEach { question ->
            if (question.stage == PyqStage.MAINS) {
                unclassified[MAINS_NOT_MCQ] = (unclassified[MAINS_NOT_MCQ] ?: 0) + 1
                return@forEach
            }
            val result = classifyGpscPattern(question)
            val placement = result.first
            if (placement != null) {
                val key = gpscPatternSubjectGroup(question, subjectById) to
                    gpscPatternExamBucket(question, examById)
                val byRow = tallies.getOrPut(key) { mutableMapOf() }
                val rowKey = placement.first to placement.second
                byRow[rowKey] = (byRow[rowKey] ?: 0) + 1
                classified++
            } else if (result.second == "MISSING_ANSWER") {
                missingAnswer++
            } else {
                val reason = result.second ?: "STATEMENT_OPTION_UNCLEAR"
                unclassified[reason] = (unclassified[reason] ?: 0) + 1
            }
        }

        val allCells = subjectGroups.flatMap { subject ->
            examBuckets.map { exam -> subject to exam }
        }
        val groups = GPSC_PATTERN_GROUP_DEFS.map { def ->
            val rows = def.rows.map { rowDef ->
                GpscPatternRow(
                    groupKey = def.groupKey,
                    rowKey = rowDef.rowKey,
                    rowLabel = rowDef.rowLabel,
                    counts = allCells.associateWith { cell ->
                        tallies[cell]?.get(def.groupKey to rowDef.rowKey) ?: 0
                    }
                )
            }
            GpscPatternGroup(
                groupKey = def.groupKey,
                title = def.groupTitle,
                rows = rows,
                totalsByExam = examBuckets.associateWith { exam ->
                    rows.sumOf { it.rowTotal(exam) }
                }
            )
        }

        return GpscPatternAnalysis(
            subjectGroups = subjectGroups,
            examBuckets = examBuckets,
            groups = groups,
            scopedCount = questions.size,
            classifiedCount = classified,
            missingAnswerCount = missingAnswer,
            unclassifiedCounts = unclassified.toMap()
        )
    }

    /** The PDF subject group an app subject belongs to (see [gpscQuestionPatternAnalysis]). */
    private fun gpscPatternSubjectGroup(
        question: PyqQuestionEntity,
        subjectById: Map<Long, SubjectEntity>
    ): GpscPatternSubjectGroup {
        val subject = question.subjectId
            ?.let { subjectById[it] }
            ?: return GpscPatternSubjectGroup.OTHER
        val hay = listOf(subject.name, subject.gujaratiName, subject.englishAlias, subject.paperTag)
            .joinToString(" ")
            .lowercase()
        fun has(vararg terms: String): Boolean = terms.any { hay.contains(it) }
        return when {
            has("geography", "environment", "ecology", "ભૂગોળ", "પર્યાવરણ", "પરિસ્થિતિકી") ->
                GpscPatternSubjectGroup.GEO_ENV
            has("science", "વિજ્ઞાન", "ટેક્નોલોજી", "ટેકનોલોજી", "technology") ->
                GpscPatternSubjectGroup.SCIENCE
            has("economics", "economy", "agriculture", "અર્થતંત્ર", "કૃષિ") ->
                GpscPatternSubjectGroup.ECONOMY
            has(
                "history", "culture", "ancient", "medieval", "ઇતિહાસ", "સંસ્કૃતિ", "કલા",
                "પુરાતન", "મધ્યકાલીન", "art &", "arts &", "આર્ટ"
            ) -> GpscPatternSubjectGroup.HISTORY_CULTURE
            has(
                "polity", "constitution", "governance", "international relations",
                "બંધારણ", "રાજવ્યવસ્થા", "શાસન", "આંતરરાષ્ટ્રીય"
            ) -> GpscPatternSubjectGroup.POLITY
            has(
                "reasoning", "maths", "mathematics", "quantitative", "aptitude", "csat",
                "ગણિત", "ગણત", "તર્ક", "રિઝનિંગ"
            ) -> GpscPatternSubjectGroup.MATHS
            else -> GpscPatternSubjectGroup.OTHER
        }
    }

    /** The PDF exam series a question belongs to, from its exam label / paper / source text. */
    private fun examColumnPriority(bucket: GpscPatternExamBucket): Int = when (bucket) {
        GpscPatternExamBucket.DYSO -> 0
        GpscPatternExamBucket.STI -> 1
        else -> 2
    }

    private fun gpscPatternExamBucket(
        question: PyqQuestionEntity,
        examById: Map<Long, ExamEntity>
    ): GpscPatternExamBucket {
        val hay = listOf(
            examLabel(question, examById),
            question.examName,
            question.examCategory,
            question.paper,
            question.sourcePdfName
        ).joinToString(" ")
        val upper = hay.uppercase()
        val squished = upper.filter { it.isLetterOrDigit() }
        return when {
            squished.contains("DYSO") -> GpscPatternExamBucket.DYSO
            STI_TOKEN_REGEX.containsMatchIn(upper) ||
                squished.contains("STIADV") -> GpscPatternExamBucket.STI
            // Any other exam: its own column named after the exam (UPSC, GPSC, ...).
            else -> GpscPatternExamBucket.forExamName(examLabel(question, examById))
        }
    }

    private enum class GpscPatternTypeHint {
        MATCH, ASSERTION, DIRECT, TWO, THREE_PAIR, THREE_ELIM, THREE_HOW, FOUR, FIVE, UNKNOWN
    }

    private fun gpscPatternTypeHint(code: String): GpscPatternTypeHint = when (code.trim().uppercase()) {
        "TWO_COLUMN_ELIMINATION", "TWO_COLUMN_HOW_MANY_CORRECT",
        "THREE_COLUMN_ELIMINATION", "THREE_COLUMN_HOW_MANY_CORRECT",
        "MATCH_FOLLOWING", "CHRONOLOGY_SEQUENCE" -> GpscPatternTypeHint.MATCH
        "TWO_STATEMENT_ASSERT_REASON", "THREE_STATEMENT_ASSERT_REASON",
        "ASSERTION_REASON" -> GpscPatternTypeHint.ASSERTION
        "THREE_STATEMENT_PAIR_OPTIONS" -> GpscPatternTypeHint.THREE_PAIR
        "THREE_STATEMENT_ELIMINATION", "STATEMENT_BASED", "MULTIPLE_STATEMENTS",
        "CORRECT_INCORRECT_STATEMENTS", "CODE_BASED" -> GpscPatternTypeHint.THREE_ELIM
        "THREE_STATEMENT_HOW_MANY_CORRECT" -> GpscPatternTypeHint.THREE_HOW
        "FOUR_STATEMENT_ELIMINATION" -> GpscPatternTypeHint.FOUR
        "FIVE_OR_MORE_STATEMENTS" -> GpscPatternTypeHint.FIVE
        "TWO_STATEMENT_STANDARD" -> GpscPatternTypeHint.TWO
        "DIRECT_SINGLE_STATEMENT", "MCQ", "STANDARD_MCQ", "MAP_DIAGRAM_BASED",
        "MAP_BASED", "DIAGRAM_BASED", "MULTILINGUAL_PYQ", "PASSAGE_BASED" -> GpscPatternTypeHint.DIRECT
        else -> GpscPatternTypeHint.UNKNOWN
    }

    private fun gpscPlaced(groupKey: String, rowKey: String): Pair<Pair<String, String>?, String?> =
        (groupKey to rowKey) to null

    private fun gpscNotPlaced(reason: String): Pair<Pair<String, String>?, String?> = null to reason

    /**
     * Places one question into its PDF (group, sub-row) from its own options and solved
     * answer. The stored questionType is only a hint for the format family; the sub-row
     * always comes from the correct option itself (letter, true/false word, statement
     * subset or count), so solving a question differently in the app moves its count.
     * Returns the placement, or (null, reason) when the question must stay unclassified.
     */
    private fun classifyGpscPattern(
        question: PyqQuestionEntity
    ): Pair<Pair<String, String>?, String?> {
        if (question.correctOption.isBlank()) return gpscNotPlaced("MISSING_ANSWER")
        val options = linkedMapOf(
            "A" to question.optionA,
            "B" to question.optionB,
            "C" to question.optionC,
            "D" to question.optionD
        )
        val letter = gpscCorrectLetter(question, options)
        val correctText = letter?.let { options[it].orEmpty().trim() }
            ?.takeIf { it.isNotBlank() }
            ?: question.correctOption.trim().takeIf { letter == null }.orEmpty()
        val hint = gpscPatternTypeHint(question.questionType)

        // સાચું/ખોટું સ્વરૂપ: every written option is itself a true/false word.
        val nonBlankOptions = options.values.filter { it.isNotBlank() }
        if (nonBlankOptions.size >= 2 && nonBlankOptions.all { gpscTrueFalseValue(it) != null }) {
            val value = letter?.let { gpscTrueFalseValue(options[it].orEmpty()) }
                ?: gpscTrueFalseValue(correctText)
            return value?.let { gpscPlaced("TRUE_FALSE", if (it) "TRUE" else "FALSE") }
                ?: gpscNotPlaced("TRUE_FALSE_OPTION_UNCLEAR")
        }

        // જોડકા / ક્રમ: stored match type, or coded/sequence options behind a list stem.
        if (hint == GpscPatternTypeHint.MATCH || gpscLooksLikeMatchOrSequence(question, options)) {
            return when {
                letter == null -> gpscNotPlaced("ANSWER_LETTER_MISSING")
                letter == "E" || letter == "F" -> gpscNotPlaced("EXTRA_OPTION")
                else -> gpscPlaced("MATCH", letter)
            }
        }

        // દાવો–કારણ: the correct option says which of the two statements holds.
        if (hint == GpscPatternTypeHint.ASSERTION ||
            gpscIsAssertionReasonStem(question.questionText.lowercase())
        ) {
            return gpscAssertionRow(correctText)?.let { gpscPlaced("ASSERTION", it) }
                ?: gpscNotPlaced(
                    if (correctText.isBlank()) "CORRECT_OPTION_TEXT_MISSING"
                    else "ASSERTION_OPTION_UNCLEAR"
                )
        }

        val total = gpscStatementCount(question, options, hint)
        val anyStatementLike = options.values.any {
            gpscLooksLikeStatementOption(it, total.coerceAtLeast(1))
        }

        if (hint == GpscPatternTypeHint.TWO || total == 2) {
            val row = gpscTwoStatementRow(correctText)
            return row?.let { gpscPlaced("TWO_STANDARD", it) }
                ?: gpscStatementFallback(letter, correctText, anyStatementLike, "TWO_OPTION_UNCLEAR")
        }

        if (total == 3 &&
            (hint == GpscPatternTypeHint.THREE_HOW || gpscIsHowManyStyle(question, options)) &&
            !gpscIsSubsetStyleOption(correctText, 3)
        ) {
            val row = gpscHowManyRow(correctText)
            return row?.let { gpscPlaced("HOW_MANY", it) }
                ?: gpscStatementFallback(letter, correctText, anyStatementLike, "HOW_MANY_OPTION_UNCLEAR")
        }

        if (hint == GpscPatternTypeHint.THREE_PAIR ||
            hint == GpscPatternTypeHint.THREE_ELIM || total == 3
        ) {
            val count = gpscCorrectCount(correctText, 3)
            val row = count?.let { gpscCountedRowKey(it, 3) }
            return row?.let { gpscPlaced("THREE_STATEMENT", it) }
                ?: gpscStatementFallback(letter, correctText, anyStatementLike, "STATEMENT_OPTION_UNCLEAR")
        }

        if (hint == GpscPatternTypeHint.FOUR || total == 4) {
            val count = gpscCorrectCount(correctText, 4)
            val row = count?.let { gpscCountedRowKey(it, 4) }
            return row?.let { gpscPlaced("FOUR_STATEMENT", it) }
                ?: gpscStatementFallback(letter, correctText, anyStatementLike, "STATEMENT_OPTION_UNCLEAR")
        }

        if (hint == GpscPatternTypeHint.FIVE || total >= 5) {
            val count = gpscCorrectCount(correctText, maxOf(total, 5))
            val row = count?.let { gpscCountedRowKey(it, 5) }
            return row?.let { gpscPlaced("FIVE_STATEMENT", it) }
                ?: gpscStatementFallback(letter, correctText, anyStatementLike, "STATEMENT_OPTION_UNCLEAR")
        }

        return when {
            letter == null -> gpscNotPlaced("ANSWER_LETTER_MISSING")
            letter == "E" || letter == "F" -> gpscNotPlaced("EXTRA_OPTION")
            else -> gpscPlaced("SINGLE_GENERAL", letter)
        }
    }

    /**
     * When a statement-format branch cannot read the correct option, a plain direct
     * answer (no option anywhere looks statement-based) still belongs to the direct
     * row by its letter; anything else stays an honest leftover instead of a guess.
     */
    private fun gpscStatementFallback(
        letter: String?,
        correctText: String,
        anyStatementLike: Boolean,
        reason: String
    ): Pair<Pair<String, String>?, String?> =
        if (letter != null && letter in "ABCD" && correctText.isNotBlank() && !anyStatementLike) {
            gpscPlaced("SINGLE_GENERAL", letter)
        } else {
            gpscNotPlaced(if (correctText.isBlank()) "CORRECT_OPTION_TEXT_MISSING" else reason)
        }

    /** Solved option letter ("A"–"F") of a question, from its key or an exact option-text match. */
    private fun gpscCorrectLetter(
        question: PyqQuestionEntity,
        options: Map<String, String>
    ): String? {
        val raw = question.correctOption.trim()
        if (raw.isBlank()) return null
        if (raw.length == 1) {
            val mapped = com.example.data.pyqimport.OfflinePyqParsers.mapOptionLetter(raw)
            if (mapped.isNotBlank()) return mapped
        }
        val upper = raw.uppercase()
        if (upper.length == 1 && upper[0] in 'A'..'F') return upper
        return options.entries.firstOrNull { (_, text) ->
            text.trim().equals(raw, ignoreCase = true)
        }?.key
    }

    /** True when the solved option itself reads સાચું/ખોટું (or True/False). */
    private fun gpscTrueFalseValue(text: String): Boolean? {
        val t = gpscNormalizePatternText(text)
        return when (t) {
            "સાચું", "સાચુ", "સાચું છે", "સાચા", "સાચું વિધાન", "true", "true statement",
            "statement is true", "yes", "હા", "બરાબર" -> true
            "ખોટું", "ખોટુ", "ખોટું છે", "ખોટા", "ખોટું વિધાન", "false", "false statement",
            "statement is false", "no", "ના", "નહીં" -> false
            else -> null
        }
    }

    /** Match/sequence shape: coded options (a-1, b-2…) or permutations behind a list stem. */
    private fun gpscLooksLikeMatchOrSequence(
        question: PyqQuestionEntity,
        options: Map<String, String>
    ): Boolean {
        val stem = question.questionText.lowercase()
        val listKeyword = listOf(
            "match", "list", "જોડ", "સૂચિ", "ક્રમ", "અનુક્રમ", "ગોઠવ",
            "chronolog", "sequence", "order"
        ).any { stem.contains(it) }
        if (!listKeyword) return false
        val coded = options.values.count { text ->
            val trimmed = text.trim()
            CODED_OPTION_PATTERN.containsMatchIn(trimmed.lowercase()) ||
                CODED_PERMUTATION_PATTERN.matches(trimmed)
        }
        return coded >= 3
    }

    /** Same keywords the import detector uses for an Assertion–Reason question. */
    private fun gpscIsAssertionReasonStem(lower: String): Boolean =
        (lower.contains("assertion") && lower.contains("reason")) ||
            (lower.contains("અભિકથન") && lower.contains("કારણ")) ||
            (lower.contains("कथन (a)") && lower.contains("कारण (r)")) ||
            (lower.contains("assertion (a)") && lower.contains("reason (r)")) ||
            (lower.contains("અભિકથન (a)") && lower.contains("કારણ (r)")) ||
            (lower.contains("અભિકથન") && lower.contains("કારણ ("))

    /**
     * How many numbered statements the question really carries: the editor's saved
     * statement list first, then the stored type hint, then the stem's numbered lines
     * (only when the options read statement-based), then the largest statement number
     * any option refers to. Zero means the direct one-liner shape.
     */
    private fun gpscStatementCount(
        question: PyqQuestionEntity,
        options: Map<String, String>,
        hint: GpscPatternTypeHint
    ): Int {
        val jsonCount = runCatching {
            if (question.statementsJson.isBlank()) 0
            else Json.parseToJsonElement(question.statementsJson).jsonArray.size
        }.getOrDefault(0)
        if (jsonCount > 0) return jsonCount

        val hintCount = when (hint) {
            GpscPatternTypeHint.TWO, GpscPatternTypeHint.ASSERTION -> 2
            GpscPatternTypeHint.THREE_PAIR, GpscPatternTypeHint.THREE_ELIM,
            GpscPatternTypeHint.THREE_HOW -> 3
            GpscPatternTypeHint.FOUR -> 4
            GpscPatternTypeHint.FIVE -> 5
            else -> 0
        }
        if (hintCount > 0) return hintCount

        val anyLike = options.values.any { gpscLooksLikeStatementOption(it, 9) }
        val stemCount = com.example.data.pyqimport.OfflinePyqParsers
            .extractStatementsFromStem(question.questionText).size
        if (stemCount > 0 && anyLike) return stemCount

        val maxRef = options.values
            .flatMap { gpscDigitRefs(gpscNormalizePatternText(it)) }
            .maxOrNull() ?: 0
        if (anyLike && maxRef in 2..9) return maxRef
        if (anyLike && gpscIsHowManyStyleStem(question)) return 3
        return 0
    }

    /** Lowercase, Indic digits → ASCII, punctuation → spaces (letters and marks kept). */
    private fun gpscNormalizePatternText(text: String): String {
        var t = text.lowercase().replace("નહિ", "નહીં")
        t = t.map { ch ->
            when (ch) {
                in '૦'..'૯' -> '0' + (ch - '૦')
                in '०'..'९' -> '0' + (ch - '०')
                else -> ch
            }
        }.joinToString("")
        t = t.replace(Regex("[^\\p{L}\\p{M}0-9]+"), " ")
        return t.replace(Regex("\\s+"), " ").trim()
    }

    /** Standalone statement numbers (1–9) mentioned in an already-normalized text. */
    private fun gpscDigitRefs(normalized: String): List<Int> =
        normalized.split(" ").mapNotNull { it.toIntOrNull() }.filter { it in 1..9 }

    private fun gpscIsNonePhrase(normalized: String): Boolean {
        val tokens = normalized.split(" ").toSet()
        if ("none" in tokens || "neither" in tokens) return true
        return listOf(
            "એકપણ નહીં", "એક પણ નહીં", "કોઈ નહીં", "કોઈપણ નહીં", "એકેય નહીં",
            "કોઈ વિધાન સાચું નથી", "none of the", "not a single"
        ).any { normalized.contains(it) }
    }

    private fun gpscIsAllPhrase(normalized: String): Boolean {
        val tokens = normalized.split(" ").toSet()
        return tokens.contains("all") ||
            listOf("બધા", "બધાં", "ત્રણેય", "ચારેય", "પાંચેય", "તમામ")
                .any { normalized.contains(it) }
    }

    /** True when an option reads like a statement-count answer ("ફક્ત 1 અને 3", "બંને સાચા"…). */
    private fun gpscLooksLikeStatementOption(text: String, total: Int): Boolean {
        val t = gpscNormalizePatternText(text)
        if (t.isBlank()) return false
        if (gpscIsNonePhrase(t)) return true
        val refs = gpscDigitRefs(t).filter { it <= total }
        if (refs.size >= 2) return true
        if (refs.size == 1 && (t.contains("ફક્ત") || t.contains("અને") || t.contains("વિધાન"))) {
            return true
        }
        if (t.contains("ફક્ત") && listOf("એક", "બે", "ત્રણ", "ચાર", "પાંચ", "one", "two", "three")
                .any { t.contains(it) }
        ) {
            return true
        }
        if (t.contains("બંને") &&
            (t.contains("વિધાન") || t.contains("સાચા") || t.contains("સાચું"))
        ) {
            return true
        }
        if (gpscIsAllPhrase(t) &&
            listOf("વિધાન", "સાચા", "ત્રણેય", "ચારેય", "પાંચેય").any { t.contains(it) }
        ) {
            return true
        }
        if (t.contains("only") && listOf("one", "two", "three", "all", "none")
                .any { t.contains(it) }
        ) {
            return true
        }
        return t.contains("all") && (t.contains("statement") || t.contains("correct"))
    }

    /**
     * Number of correct statements a solved option stands for: a none-phrase → 0, an
     * explicit subset ("ફક્ત 1, 3 અને 4") → its size, an all-phrase → [total], a bare
     * count word ("બે", "two") → that count. Null when the option reads none of these.
     */
    private fun gpscCorrectCount(text: String, total: Int): Int? {
        val t = gpscNormalizePatternText(text)
        if (t.isBlank()) return null
        if (gpscIsNonePhrase(t)) return 0
        val refs = gpscDigitRefs(t).filter { it in 1..total }.toSet()
        if (refs.isNotEmpty()) return refs.size
        if (gpscIsAllPhrase(t) && !t.contains("નથી")) return total
        if (t.contains("બંને") || t.split(" ").contains("both")) return minOf(2, total)
        val words = listOf(
            5 to listOf("પાંચ", "five"),
            4 to listOf("ચાર", "four"),
            3 to listOf("ત્રણ", "three"),
            2 to listOf("બે", "two"),
            1 to listOf("એક", "one")
        )
        for ((count, forms) in words) {
            if (forms.any { t.contains(it) }) return minOf(count, total)
        }
        return null
    }

    /** The exact correct statement set of a 2-statement question, or null when unreadable. */
    private fun gpscExactTwoSet(text: String): Set<Int>? {
        val t = gpscNormalizePatternText(text)
        if (t.isBlank()) return null
        if (gpscIsNonePhrase(t)) return emptySet()
        val allRefs = gpscDigitRefs(t)
        if (allRefs.any { it > 2 }) return null
        val refs = allRefs.toSet()
        if (refs.isNotEmpty()) return refs
        if (t.contains("બંને") || t.split(" ").contains("both")) return setOf(1, 2)
        if (gpscIsAllPhrase(t)) return setOf(1, 2)
        if (t.contains("બે") || t.contains("two")) return setOf(1, 2)
        return null
    }

    private fun gpscTwoStatementRow(text: String): String? = when (gpscExactTwoSet(text)) {
        setOf(1) -> "ONLY_1"
        setOf(2) -> "ONLY_2"
        setOf(1, 2) -> "BOTH"
        emptySet<Int>() -> "NONE"
        else -> null
    }

    /** True when a solved option names statements ("ફક્ત 1 અને 2") rather than a count. */
    private fun gpscIsSubsetStyleOption(text: String, total: Int): Boolean {
        val t = gpscNormalizePatternText(text)
        if (t.isBlank() || t.toIntOrNull() != null) return false
        val refs = gpscDigitRefs(t).filter { it in 1..total }
        if (refs.isEmpty()) return false
        if (refs.size >= 2) return true
        return t.contains("ફક્ત") || t.contains("અને") ||
            t.contains("વિધાન") || t.contains("સાચું") || t.contains("સાચા")
    }

    /** Stem asks "how many statements are correct?" in Gujarati, Hindi or English. */
    private fun gpscIsHowManyStyleStem(question: PyqQuestionEntity): Boolean {
        val t = gpscNormalizePatternText(question.questionText)
        val guHowMany = t.contains("કેટલા") &&
            (t.contains("સાચા") || t.contains("વિધાન"))
        val enHowMany = t.contains("how many") &&
            (t.contains("correct") || t.contains("statement"))
        return guHowMany || enHowMany
    }

    /** How-many shape: how-many stem, or every option is a bare count (1 / 2 / all / none). */
    private fun gpscIsHowManyStyle(
        question: PyqQuestionEntity,
        options: Map<String, String>
    ): Boolean {
        if (gpscIsHowManyStyleStem(question)) return true
        val nonBlank = options.values.filter { it.isNotBlank() }
        if (nonBlank.size < 2) return false
        val countStyle = { text: String ->
            gpscParseHowManyCount(text, 3) != null && !gpscIsSubsetStyleOption(text, 3)
        }
        return nonBlank.all(countStyle)
    }

    /**
     * The count a "કેટલા સાચા" solved option stands for: a pure number is a count
     * ("2" → two), a named single statement counts one, an all/none phrase counts
     * three / zero. Null when unreadable.
     */
    private fun gpscParseHowManyCount(text: String, total: Int): Int? {
        val t = gpscNormalizePatternText(text)
        if (t.isBlank()) return null
        if (gpscIsNonePhrase(t)) return 0
        t.toIntOrNull()?.let { return it.coerceIn(0, total) }
        if (gpscIsAllPhrase(t) && !t.contains("નથી")) return total
        val refs = gpscDigitRefs(t).filter { it in 1..total }
        if (refs.isNotEmpty()) {
            if (refs.size > 1) return refs.size
            if (t.contains("વિધાન") || t.contains("સાચું") || t.contains("સાચા")) return 1
            return refs.first()
        }
        val words = listOf(
            3 to listOf("ત્રણ", "three"),
            2 to listOf("બે", "two"),
            1 to listOf("એક", "one")
        )
        for ((count, forms) in words) {
            if (forms.any { t.contains(it) }) return count
        }
        if (t.contains("બંને") || t.split(" ").contains("both")) return 2
        return null
    }

    private fun gpscHowManyRow(text: String): String? = when (gpscParseHowManyCount(text, 3)) {
        1 -> "A_ONE"
        2 -> "B_TWO"
        3 -> "C_ALL"
        0 -> "D_NONE"
        else -> null
    }

    private fun gpscCountedRowKey(count: Int, total: Int): String? = when (total) {
        3 -> when (count) {
            0 -> "NONE"; 1 -> "ONE"; 2 -> "TWO"; 3 -> "ALL"; else -> null
        }
        4 -> when (count) {
            0 -> "NONE"; 1 -> "ONE"; 2 -> "TWO"; 3 -> "THREE"; 4 -> "ALL"; else -> null
        }
        else -> when (count) {
            0 -> "NONE"; 1 -> "ONE"; 2 -> "TWO"; 3 -> "THREE"; 4 -> "FOUR"
            else -> if (count >= 5) "ALL" else null
        }
    }

    /**
     * Reads an Assertion–Reason solved option into the PDF's sub-rows: both true with
     * the reason explaining the assertion (✓), both true without explanation (✗),
     * 1 true / 2 false, or 1 false / 2 true. Null when the option says none of these.
     */
    private fun gpscAssertionRow(text: String): String? {
        var prepared = text
            .replace("✓", " સાચી સમજૂતી છે ")
            .replace("✔", " સાચી સમજૂતી છે ")
            .replace("✗", " ખોટી સમજૂતી છે ")
            .replace("✘", " ખોટી સમજૂતી છે ")
        val t = gpscNormalizePatternText(prepared)
        if (t.isBlank()) return null

        val explainNo = t.contains("સમજૂતી નથી") || t.contains("ખોટી સમજૂતી") ||
            t.contains("not the correct explanation") || t.contains("not correct explanation")
        val explainYes = !explainNo && (
            t.contains("સાચી સમજૂતી") || t.contains("correct explanation") ||
                t.contains("યોગ્ય સમજૂતી") || t.contains("સમજૂતી છે")
            )
        val explainRow = when {
            explainNo -> "BOTH_NO_EXPLAIN"
            explainYes -> "BOTH_EXPLAIN"
            else -> null
        }

        fun anyOf(vararg phrases: String): Boolean = phrases.any { t.contains(it) }
        val firstTrue = anyOf(
            "1 સાચું", "1 સાચા", "વિધાન 1 સાચું", "વિધાન સાચું", "પહેલું સાચું",
            "assertion is true", "statement 1 is true", "a is true", "first is true"
        )
        val firstFalse = anyOf(
            "1 ખોટું", "1 ખોટા", "વિધાન 1 ખોટું", "વિધાન ખોટું", "પહેલું ખોટું",
            "assertion is false", "statement 1 is false", "a is false", "first is false"
        )
        val secondTrue = anyOf(
            "2 સાચું", "2 સાચા", "વિધાન 2 સાચું", "કારણ સાચું", "બીજું સાચું",
            "reason is true", "statement 2 is true", "r is true", "second is true"
        )
        val secondFalse = anyOf(
            "2 ખોટું", "2 ખોટા", "વિધાન 2 ખોટું", "કારણ ખોટું", "બીજું ખોટું",
            "reason is false", "statement 2 is false", "r is false", "second is false"
        )
        val bothTrue = t.contains("બંને સાચા") || t.contains("બંને સાચાં") ||
            t.contains("બંને સાચું") || t.contains("both are true") ||
            t.contains("both true") || (firstTrue && secondTrue)

        if (bothTrue) return explainRow
        if (firstTrue && secondFalse) return "ONE_TRUE"
        if (firstFalse && secondTrue) return "TWO_TRUE"

        // Letter-style options: "A સાચું છે, R ખોટું છે" (tokens a / r).
        val tokens = t.split(" ").toSet()
        val aTrue = "a" in tokens && t.contains("સાચું")
        val aFalse = "a" in tokens && t.contains("ખોટું")
        val rTrue = "r" in tokens && t.contains("સાચું")
        val rFalse = "r" in tokens && t.contains("ખોટું")
        if (aTrue && rFalse) return "ONE_TRUE"
        if (aFalse && rTrue) return "TWO_TRUE"
        return null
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
        // The question's own exam row, or any selected exam with the same name / short code:
        // one exam can exist as more than one row, and each row's questions must still match.
        question.examId?.let { if (it in selectedExamIds) return true }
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
        val subjectById = subjects.associateBy { it.id }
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
     * subjectId and the microthemes it is filed under. Ids are exact: a Mains copy is its own
     * subject, so its questions never count toward the Prelims row (and vice versa).
     */
    fun questionCountsBySubject(
        questions: List<PyqQuestionEntity>,
        links: List<QuestionMicrothemeCrossRef>,
        microthemes: List<MicrothemeEntity>
    ): Map<Long, Int> {
        if (questions.isEmpty()) return emptyMap()
        val subjectByMicrotheme = microthemes.associate { it.id to it.subjectId }
        val microsByQuestion = links.groupBy({ it.questionId }, { it.microthemeId })
        val counts = HashMap<Long, Int>()
        questions.forEach { question ->
            val owners = HashSet<Long>(2)
            question.subjectId?.let { owners.add(it) }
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
