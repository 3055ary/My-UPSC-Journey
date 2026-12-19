package com.example.data.mains

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.serialization.Serializable

const val MAINS_EVAL_PROMPT_VERSION = "v1.0-upsc-2026"
const val DEFAULT_DAILY_AI_LIMIT = 30
const val ADMIN_PRIMARY_EMAIL = "vairuajaykumar@gmail.com"

enum class MainsPaperType(val code: String, val label: String, val defaultMarks: Double, val defaultWordLimit: Int) {
    GS1("GS1", "GS-1 (ઇતિહાસ, સમાજ, ભૂગોળ)", 15.0, 250),
    GS2("GS2", "GS-2 (બંધારણ, શાસન, IR)", 15.0, 250),
    GS3("GS3", "GS-3 (અર્થતંત્ર, ટેક, પર્યાવરણ)", 15.0, 250),
    GS4("GS4", "GS-4 (નૈતિકતા / Case Study)", 20.0, 250),
    ESSAY("ESSAY", "Essay (નિબંધ)", 125.0, 1000)
}

enum class AnswerLanguage(val code: String, val displayLabel: String, val promptName: String) {
    GU("GU", "ગુજરાતી", "Gujarati"),
    HI("HI", "हिन्दी", "Hindi"),
    EN("EN", "English", "English");

    companion object {
        fun fromCode(code: String?): AnswerLanguage =
            entries.find { it.code.equals(code, ignoreCase = true) } ?: EN
    }
}

enum class EvaluationWorkStatus(val code: String) {
    QUEUED("QUEUED"),
    EXTRACTING("EXTRACTING"),
    EVALUATING("EVALUATING"),
    COMPLETED("COMPLETED"),
    FAILED("FAILED")
}

@Serializable
data class RubricItem(
    val criterion: String,
    val maxScore: Int,
    val score: Double,
    val reason: String
)

@Serializable
data class SectionFeedback(
    val score: Int = 0,
    val maxScore: Int = 10,
    val reviewedText: String = "",
    val feedback: String = "",
    val suggestedRewrite: String = ""
)

@Serializable
data class InlineAnnotation(
    val quote: String,
    val type: String, // STRENGTH, WEAKNESS, IMPROVE, FACT_CHECK
    val comment: String
)

@Serializable
data class MainsEvaluationResult(
    val isOffTopicOrBlank: Boolean = false,
    val detectedLanguage: String = "EN",
    val scoreOutOf100: Double = 0.0,
    val scaledMarks: Double = 0.0,
    val rubricItems: List<RubricItem> = emptyList(),
    val demandAnswered: List<String> = emptyList(),
    val demandMissed: List<String> = emptyList(),
    val intro: SectionFeedback = SectionFeedback(maxScore = 15),
    val body: SectionFeedback = SectionFeedback(maxScore = 70),
    val conclusion: SectionFeedback = SectionFeedback(maxScore = 15),
    val annotations: List<InlineAnnotation> = emptyList(),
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
    val promptVersion: String = MAINS_EVAL_PROMPT_VERSION,
    val modelUsed: String = "",
    val promptTokens: Int = 0,
    val outputTokens: Int = 0
)

@Keep
@IgnoreExtraProperties
data class UserQuotaProfile(
    @DocumentId val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val dailyAiLimit: Int = DEFAULT_DAILY_AI_LIMIT,
    val dailyAiUsedCount: Int = 0,
    val dailyUsageDate: String = "",
    val totalEvaluations: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MainsEvaluationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val paperType: String = "GS2",
    val questionText: String = "",
    val topicTag: String = "",
    val maxMarks: Double = 15.0,
    val wordLimit: Int = 250,
    val language: String = "EN",
    val answerText: String = "",
    val inputMode: String = "TYPED",
    val ocrConfidenceNote: String = "",
    val scoreOutOf100: Double = 0.0,
    val scaledMarks: Double = 0.0,
    val rubricJson: String = "[]",
    val demandAnswered: List<String> = emptyList(),
    val demandMissed: List<String> = emptyList(),
    val introJson: String = "{}",
    val bodyJson: String = "{}",
    val conclusionJson: String = "{}",
    val annotationsJson: String = "[]",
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
    val promptVersion: String = MAINS_EVAL_PROMPT_VERSION,
    val modelUsed: String = "",
    val promptTokens: Int = 0,
    val outputTokens: Int = 0,
    val workStatus: String = EvaluationWorkStatus.QUEUED.code,
    val errorMessage: String = "",
    val parentEvalId: String = "",
    val mockSessionId: String = "",
    val pyqId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Serializable
data class MainsMockQuestionItem(
    val questionId: String,
    val paperType: String,
    val topic: String,
    val questionText: String,
    val maxMarks: Double,
    val wordLimit: Int
)

@Keep
@IgnoreExtraProperties
data class MainsMockSessionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val paperType: String = "GS2",
    val mode: String = "TOPIC", // FULL or TOPIC
    val totalQuestions: Int = 0,
    val durationMinutes: Int = 60,
    val remainingSeconds: Int = 3600,
    val status: String = "IN_PROGRESS", // IN_PROGRESS, SUBMITTED, EVALUATED
    val questionsJson: String = "[]",
    val answersJson: String = "{}",
    val evaluationIdsJson: String = "{}",
    val averageScoreOutOf100: Double = 0.0,
    val totalScaledMarks: Double = 0.0,
    val totalMaxMarks: Double = 0.0,
    val weakTopics: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Serializable
data class SmartNoteSource(
    val title: String,
    val url: String
)

@Keep
@IgnoreExtraProperties
data class SmartNoteRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val topic: String = "",
    val language: String = "GU",
    val contentMarkdown: String = "",
    val sourcesJson: String = "[]",
    val tags: List<String> = emptyList(),
    @get:PropertyName("isAiGenerated") @set:PropertyName("isAiGenerated")
    var isAiGenerated: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MainsPyqRecord(
    @DocumentId val id: String = "",
    val year: Int = 2024,
    val paperType: String = "GS2",
    val topic: String = "",
    val microthemeHint: String = "",
    val questionText: String = "",
    val maxMarks: Double = 15.0,
    val wordLimit: Int = 250,
    val source: String = "Source verification pending",
    // Empty is reserved for legacy cloud documents that predate source review metadata.
    // New unverified writes use PENDING; verified writes use VERIFIED explicitly.
    @get:PropertyName("sourceReviewStatus") @set:PropertyName("sourceReviewStatus")
    var sourceReviewStatus: String = "",
    @get:PropertyName("isOfficial") @set:PropertyName("isOfficial")
    // Conservative default: only an explicit admin verification may mark a record official.
    var isOfficial: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

const val MAINS_SOURCE_REVIEW_PENDING = "PENDING"
const val MAINS_SOURCE_REVIEW_VERIFIED = "VERIFIED"
const val MAINS_SOURCE_REVIEW_PRACTICE = "PRACTICE"

/** Only an explicit source review can support a verified label. */
fun MainsPyqRecord.hasVerifiedSource(): Boolean =
    sourceReviewStatus == MAINS_SOURCE_REVIEW_VERIFIED

fun MainsPyqRecord.hasVerifiedOfficialStatus(): Boolean =
    isOfficial && hasVerifiedSource()

/** Legacy cloud flags are preserved in storage but are not presented as verified. */
fun MainsPyqRecord.hasLegacyOfficialFlag(): Boolean =
    isOfficial && sourceReviewStatus.isBlank()

/** Normalize provenance without promoting an unverified record. */
fun MainsPyqRecord.normalizedForStorage(): MainsPyqRecord {
    if (sourceReviewStatus.isBlank()) {
        // Keep a legacy cloud flag intact; it remains visibly review-required.
        return if (isOfficial) this else copy(sourceReviewStatus = MAINS_SOURCE_REVIEW_PENDING)
    }
    return copy(
        sourceReviewStatus = sourceReviewStatus,
        isOfficial = isOfficial && sourceReviewStatus == MAINS_SOURCE_REVIEW_VERIFIED
    )
}

/** Cloud records win by id; bundled records are only a fallback for missing ids. */
fun mergeMainsPyqRecords(
    cloud: List<MainsPyqRecord>,
    bundled: List<MainsPyqRecord>
): List<MainsPyqRecord> {
    val cloudIds = cloud.map { it.id }.toSet()
    return (cloud + bundled.filter { it.id !in cloudIds }).sortedByDescending { it.year }
}

@Keep
@IgnoreExtraProperties
data class PyqModelAnswerRecord(
    @DocumentId val pyqId: String = "",
    val userId: String = "",
    val language: String = "EN",
    val answerText: String = "",
    @get:PropertyName("isAiGenerated") @set:PropertyName("isAiGenerated")
    var isAiGenerated: Boolean = true,
    val modelUsed: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiUsageLogRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateIso: String = "",
    val featureType: String = "EVALUATE",
    val modelUsed: String = "",
    val promptTokens: Int = 0,
    val outputTokens: Int = 0,
    val success: Boolean = true,
    val errorMessage: String = "",
    val latencyMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)
