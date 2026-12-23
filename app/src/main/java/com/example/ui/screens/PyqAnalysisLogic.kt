package com.example.ui.screens

import com.example.data.db.ExamEntity
import com.example.data.db.LatestQuestionAttemptRow
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.SubjectEntity

data class MicrothemePyqStat(
    val microtheme: MicrothemeEntity,
    val subjectName: String,
    val subjectColor: String,
    val pyqCount: Int,
    val attemptedCount: Int,
    val correctCount: Int
)

/**
 * Pure computation behind PyqMicrothemeAnalysisScreen: per-microtheme stats, the
 * Top-N filter, syllabus coverage and the year-wise distribution. Free of Compose
 * so unit tests can pin the behaviour — in particular that counts reflect the
 * questions actually linked in the bank (never the historical PDF metadata), so
 * the numbers stay accurate as the user adds their own questions.
 */
object PyqAnalysisLogic {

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
     * [selectedExamIds] narrows the linked questions to the chosen exams. pyqCount
     * is always the number of real linked questions — a microtheme with no linked
     * questions reports 0, never the bundled `historicalQuestionCount` metadata.
     */
    fun buildStats(
        microthemes: List<MicrothemeEntity>,
        subjects: List<SubjectEntity>,
        exams: List<ExamEntity>,
        links: List<QuestionMicrothemeCrossRef>,
        questions: List<PyqQuestionEntity>,
        attemptMap: Map<Long, LatestQuestionAttemptRow>,
        selectedExamIds: Set<Long>
    ): List<MicrothemePyqStat> {
        val subjectById = subjects.associateBy { it.id }
        val questionById = questions.associateBy { it.id }
        val linksByMicrotheme = links.groupBy { it.microthemeId }
        return microthemes.map { micro ->
            val linked = linksByMicrotheme[micro.id].orEmpty()
                .mapNotNull { questionById[it.questionId] }
                .filter { matchesExam(it, exams, selectedExamIds) }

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
                correctCount = correct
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
     * examYear → question count for the exam selection, ascending, so the chart
     * shows how the yearly load differs. Rows with no year (0) are excluded.
     */
    fun yearDistribution(
        questions: List<PyqQuestionEntity>,
        exams: List<ExamEntity>,
        selectedExamIds: Set<Long>
    ): List<Pair<Int, Int>> =
        questions
            .filter { it.examYear > 0 && matchesExam(it, exams, selectedExamIds) }
            .groupingBy { it.examYear }
            .eachCount()
            .toList()
            .sortedBy { it.first }
}
