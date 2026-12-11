package com.example.data.omr

import com.example.data.db.OmrSheetEntity
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.roundToInt

data class OmrEvaluationSummary(
    val totalQuestions: Int,
    val attemptedCount: Int,
    val correctCount: Int,
    val incorrectCount: Int,
    val unattemptedCount: Int,
    val cancelledCount: Int,
    val marksObtained: Double,
    val maxMarks: Double,
    val accuracyPercent: Double
)

object OmrCodecAndScorer {
    private val json = Json { ignoreUnknownKeys = true }
    private val mapSerializer = MapSerializer(Int.serializer(), String.serializer())
    private val setSerializer = ListSerializer(Int.serializer())

    fun encodeOptionMap(map: Map<Int, String>): String {
        val cleaned = map.filterValues { it.isNotBlank() }.toSortedMap()
        return json.encodeToString(mapSerializer, cleaned)
    }

    fun decodeOptionMap(raw: String): Map<Int, String> {
        if (raw.isBlank() || raw == "{}") return emptyMap()
        return runCatching { json.decodeFromString(mapSerializer, raw) }.getOrDefault(emptyMap())
    }

    fun encodeFlaggedSet(set: Set<Int>): String {
        return json.encodeToString(setSerializer, set.sorted())
    }

    fun decodeFlaggedSet(raw: String): Set<Int> {
        if (raw.isBlank() || raw == "[]") return emptySet()
        return runCatching { json.decodeFromString(setSerializer, raw).toSet() }.getOrDefault(emptySet())
    }

    fun optionLabels(includeOptionE: Boolean): List<String> =
        if (includeOptionE) listOf("A", "B", "C", "D", "E") else listOf("A", "B", "C", "D")

    /**
     * Parses pasted answer keys in multiple common formats:
     * 1) Numbered pairs: "1:A 2:B 3:C", "1. A, 2-D, 3) *", etc.
     * 2) Sequential letters: "ABCDABCDE..." or "A B C D *" starting at [startNo].
     */
    fun parseBulkAnswerKey(
        rawInput: String,
        startNo: Int,
        questionCount: Int,
        includeOptionE: Boolean
    ): Map<Int, String> {
        val validLetters = if (includeOptionE) setOf("A", "B", "C", "D", "E", "*") else setOf("A", "B", "C", "D", "*")
        val endNo = startNo + questionCount - 1
        val upper = rawInput.uppercase(Locale.US)

        // Check for explicit numbered pairs like 1:A, 12. B, 45-C, 50) D
        val pairRegex = Regex("""(\d{1,4})\s*[:.\-)\s]\s*([ABCDE*])(?![A-Z])""")
        val pairMatches = pairRegex.findAll(upper).toList()
        if (pairMatches.isNotEmpty()) {
            val result = linkedMapOf<Int, String>()
            pairMatches.forEach { m ->
                val qNum = m.groupValues[1].toIntOrNull()
                val ans = m.groupValues[2]
                if (qNum != null && qNum in startNo..endNo && ans in validLetters) {
                    result[qNum] = ans
                }
            }
            if (result.isNotEmpty()) return result
        }

        // Fallback: sequential letters/stars
        val tokens = upper.mapNotNull { ch ->
            val s = ch.toString()
            if (s in validLetters) s else null
        }
        val result = linkedMapOf<Int, String>()
        tokens.take(questionCount).forEachIndexed { idx, ans ->
            result[startNo + idx] = ans
        }
        return result
    }

    fun evaluate(
        sheet: OmrSheetEntity,
        responses: Map<Int, String>,
        answerKey: Map<Int, String>
    ): OmrEvaluationSummary {
        var attempted = 0
        var correct = 0
        var incorrect = 0
        var unattempted = 0
        var cancelled = 0

        val endNo = sheet.startQuestionNumber + sheet.questionCount - 1
        for (qNo in sheet.startQuestionNumber..endNo) {
            val official = answerKey[qNo].orEmpty().uppercase(Locale.US)
            if (official == "*") {
                cancelled++
                continue
            }
            val chosen = responses[qNo].orEmpty().uppercase(Locale.US)
            val isSkippedByE = sheet.includeOptionE && sheet.treatEAsUnattempted && chosen == "E"
            if (chosen.isBlank() || isSkippedByE) {
                unattempted++
                continue
            }
            attempted++
            if (official.isNotBlank()) {
                if (chosen == official) {
                    correct++
                } else {
                    incorrect++
                }
            }
        }

        val rawMarks = (correct * sheet.marksPerCorrect) - (incorrect * sheet.negativeMarksPerWrong)
        val marks = (rawMarks * 100.0).roundToInt() / 100.0
        val effectiveTotal = (sheet.questionCount - cancelled).coerceAtLeast(0)
        val maxMarks = ((effectiveTotal * sheet.marksPerCorrect) * 100.0).roundToInt() / 100.0
        val gradedAttempts = correct + incorrect
        val accuracy = if (gradedAttempts > 0) (correct * 100.0) / gradedAttempts else 0.0

        return OmrEvaluationSummary(
            totalQuestions = sheet.questionCount,
            attemptedCount = attempted,
            correctCount = correct,
            incorrectCount = incorrect,
            unattemptedCount = unattempted,
            cancelledCount = cancelled,
            marksObtained = marks,
            maxMarks = maxMarks,
            accuracyPercent = accuracy
        )
    }

    fun applyEvaluation(
        sheet: OmrSheetEntity,
        responses: Map<Int, String>,
        answerKey: Map<Int, String>,
        flagged: Set<Int>,
        markEvaluatedIfKeyPresent: Boolean = true
    ): OmrSheetEntity {
        val summary = evaluate(sheet, responses, answerKey)
        val hasAnyKey = answerKey.values.any { it.isNotBlank() }
        val newStatus = when {
            hasAnyKey && markEvaluatedIfKeyPresent -> "EVALUATED"
            sheet.status == "IN_PROGRESS" -> "IN_PROGRESS"
            else -> "SUBMITTED"
        }
        return sheet.copy(
            responsesJson = encodeOptionMap(responses),
            answerKeyJson = encodeOptionMap(answerKey),
            flaggedQuestionsJson = encodeFlaggedSet(flagged),
            status = newStatus,
            correctCount = summary.correctCount,
            incorrectCount = summary.incorrectCount,
            unattemptedCount = summary.unattemptedCount,
            marksObtained = summary.marksObtained,
            maxMarks = summary.maxMarks,
            accuracyPercent = summary.accuracyPercent
        )
    }

    fun formatDurationClock(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hrs = safe / 3600L
        val mins = (safe % 3600L) / 60L
        val secs = safe % 60L
        return if (hrs > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }
}
