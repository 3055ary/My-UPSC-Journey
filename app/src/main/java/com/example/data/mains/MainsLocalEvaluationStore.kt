package com.example.data.mains

import android.content.Context
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.File
import java.util.Date

/**
 * Lightweight local JSON persistence for Mains AI evaluations so offline users keep full
 * Evaluated Copies (plus timestamps, saved page paths, fairness ratings, and model answers)
 * across app restarts without requiring Firebase sign-in.
 */
object MainsLocalEvaluationStore {
    private const val FILE_NAME = "mains_local_evaluations_v1.json"
    private const val MAX_STORED = 50
    private val mutex = Mutex()

    @Serializable
    private data class StoredEvalDto(
        val id: String = "",
        val userId: String = "",
        val paperType: String = "GS1",
        val examType: String = "UPSC",
        val paperCategory: String = "GS",
        val optionalSubject: String = "",
        val evalScope: String = "SINGLE",
        val questionText: String = "",
        val topicTag: String = "",
        val maxMarks: Double = 15.0,
        val wordLimit: Int = 250,
        val wordCount: Int = 0,
        val language: String = "EN",
        val answerLanguageCode: String = "EN",
        val answerText: String = "",
        val inputMode: String = "IMAGE_VISION",
        val ocrConfidenceNote: String = "",
        val scoreOutOf100: Double = 0.0,
        val scaledMarks: Double = 0.0,
        val breakdownJson: String = "{}",
        val rubricJson: String = "[]",
        val demandAnswered: List<String> = emptyList(),
        val demandMissed: List<String> = emptyList(),
        val introJson: String = "{}",
        val bodyJson: String = "{}",
        val conclusionJson: String = "{}",
        val annotationsJson: String = "[]",
        val pageAnnotationsJson: String = "[]",
        val aspectReviewsJson: String = "[]",
        val analysisJson: String = "{}",
        val strengths: List<String> = emptyList(),
        val gaps: List<String> = emptyList(),
        val topImprovements: List<String> = emptyList(),
        val doubtfulClaims: List<String> = emptyList(),
        val modelAnswer: String = "",
        val summaryVerdict: String = "",
        val structureScore: Int = 0,
        val structureFeedback: String = "",
        val contentScore: Int = 0,
        val contentFeedback: String = "",
        val keywordsScore: Int = 0,
        val keywordsFeedback: String = "",
        val keywordsUsed: List<String> = emptyList(),
        val keywordsMissing: List<String> = emptyList(),
        val fairnessVote: String = "",
        val fairnessStars: Int = 0,
        val localPagePathsJson: String = "[]",
        val questionGroupId: String = "",
        val questionNumber: Int = 1,
        val promptVersion: String = MAINS_EVAL_PROMPT_VERSION,
        val modelUsed: String = "",
        val promptTokens: Int = 0,
        val outputTokens: Int = 0,
        val workStatus: String = EvaluationWorkStatus.COMPLETED.code,
        val errorMessage: String = "",
        val parentEvalId: String = "",
        val pyqId: String = "",
        val createdAtMillis: Long = 0L,
        val updatedAtMillis: Long = 0L
    )

    private fun MainsEvaluationRecord.toDto(): StoredEvalDto = StoredEvalDto(
        id = id,
        userId = userId,
        paperType = paperType,
        examType = examType,
        paperCategory = paperCategory,
        optionalSubject = optionalSubject,
        evalScope = evalScope,
        questionText = questionText,
        topicTag = topicTag,
        maxMarks = maxMarks,
        wordLimit = wordLimit,
        wordCount = wordCount,
        language = language,
        answerLanguageCode = answerLanguageCode.ifBlank { language },
        answerText = answerText,
        inputMode = inputMode,
        ocrConfidenceNote = ocrConfidenceNote,
        scoreOutOf100 = scoreOutOf100,
        scaledMarks = scaledMarks,
        breakdownJson = breakdownJson,
        rubricJson = rubricJson,
        demandAnswered = demandAnswered,
        demandMissed = demandMissed,
        introJson = introJson,
        bodyJson = bodyJson,
        conclusionJson = conclusionJson,
        annotationsJson = annotationsJson,
        pageAnnotationsJson = pageAnnotationsJson,
        aspectReviewsJson = aspectReviewsJson,
        analysisJson = analysisJson,
        strengths = strengths,
        gaps = gaps,
        topImprovements = topImprovements,
        doubtfulClaims = doubtfulClaims,
        modelAnswer = modelAnswer,
        summaryVerdict = summaryVerdict,
        structureScore = structureScore,
        structureFeedback = structureFeedback,
        contentScore = contentScore,
        contentFeedback = contentFeedback,
        keywordsScore = keywordsScore,
        keywordsFeedback = keywordsFeedback,
        keywordsUsed = keywordsUsed,
        keywordsMissing = keywordsMissing,
        fairnessVote = fairnessVote,
        fairnessStars = fairnessStars,
        localPagePathsJson = localPagePathsJson,
        questionGroupId = questionGroupId,
        questionNumber = questionNumber,
        promptVersion = promptVersion,
        modelUsed = modelUsed,
        promptTokens = promptTokens,
        outputTokens = outputTokens,
        workStatus = workStatus,
        errorMessage = errorMessage,
        parentEvalId = parentEvalId,
        pyqId = pyqId,
        createdAtMillis = createdAt?.toDate()?.time ?: 0L,
        updatedAtMillis = updatedAt?.toDate()?.time ?: 0L
    )

    private fun StoredEvalDto.toRecord(): MainsEvaluationRecord = MainsEvaluationRecord(
        id = id,
        userId = userId,
        paperType = paperType,
        examType = examType,
        paperCategory = paperCategory,
        optionalSubject = optionalSubject,
        evalScope = evalScope,
        questionText = questionText,
        topicTag = topicTag,
        maxMarks = maxMarks,
        wordLimit = wordLimit,
        wordCount = wordCount,
        language = language,
        answerLanguageCode = answerLanguageCode.ifBlank { language },
        answerText = answerText,
        inputMode = inputMode,
        ocrConfidenceNote = ocrConfidenceNote,
        scoreOutOf100 = scoreOutOf100,
        scaledMarks = scaledMarks,
        breakdownJson = breakdownJson,
        rubricJson = rubricJson,
        demandAnswered = demandAnswered,
        demandMissed = demandMissed,
        introJson = introJson,
        bodyJson = bodyJson,
        conclusionJson = conclusionJson,
        annotationsJson = annotationsJson,
        pageAnnotationsJson = pageAnnotationsJson,
        aspectReviewsJson = aspectReviewsJson,
        analysisJson = analysisJson,
        strengths = strengths,
        gaps = gaps,
        topImprovements = topImprovements,
        doubtfulClaims = doubtfulClaims,
        modelAnswer = modelAnswer,
        summaryVerdict = summaryVerdict,
        structureScore = structureScore,
        structureFeedback = structureFeedback,
        contentScore = contentScore,
        contentFeedback = contentFeedback,
        keywordsScore = keywordsScore,
        keywordsFeedback = keywordsFeedback,
        keywordsUsed = keywordsUsed,
        keywordsMissing = keywordsMissing,
        fairnessVote = fairnessVote,
        fairnessStars = fairnessStars,
        localPagePathsJson = localPagePathsJson,
        questionGroupId = questionGroupId,
        questionNumber = questionNumber,
        promptVersion = promptVersion,
        modelUsed = modelUsed,
        promptTokens = promptTokens,
        outputTokens = outputTokens,
        workStatus = workStatus,
        errorMessage = errorMessage,
        parentEvalId = parentEvalId,
        pyqId = pyqId,
        createdAt = if (createdAtMillis > 0L) Timestamp(Date(createdAtMillis)) else null,
        updatedAt = if (updatedAtMillis > 0L) Timestamp(Date(updatedAtMillis)) else null
    )

    suspend fun loadAll(context: Context): List<MainsEvaluationRecord> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val file = File(context.filesDir, FILE_NAME)
                if (!file.exists()) return@runCatching emptyList()
                val text = file.readText()
                if (text.isBlank()) return@runCatching emptyList()
                MainsScoringMath.json.decodeFromString<List<StoredEvalDto>>(text).map { it.toRecord() }
            }.getOrDefault(emptyList())
        }
    }

    suspend fun saveAll(context: Context, records: List<MainsEvaluationRecord>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val file = File(context.filesDir, FILE_NAME)
                val trimmed = records.distinctBy { it.id }.take(MAX_STORED).map { it.toDto() }
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(MainsScoringMath.json.encodeToString(trimmed))
                if (!tmp.renameTo(file)) {
                    tmp.copyTo(file, overwrite = true)
                    tmp.delete()
                }
            }
        }
    }
}
