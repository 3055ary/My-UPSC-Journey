package com.example.data.mains

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.serialization.Serializable

const val MAINS_EVAL_PROMPT_VERSION = "v3.2-aspect-review-2026"
const val UNLIMITED_AI_EVALUATIONS = true
const val DEFAULT_DAILY_AI_LIMIT = 30
const val ADMIN_PRIMARY_EMAIL = "3055ary@gmail.com"

// Temporary during the account migration to 3055ary@gmail.com: the old admin
// sign-in keeps working until Firebase ownership transfer is complete and
// verified, then this line (and its check below) can be removed.
const val ADMIN_LEGACY_EMAIL = "vairuajaykumar@gmail.com"
const val MAX_EVAL_PDF_BYTES = 50L * 1024L * 1024L // 50 MB PDF limit

enum class EvaluationExamType(val code: String, val label: String) {
    UPSC("UPSC", "UPSC"),
    GPSC("GPSC", "GPSC"),
    OTHER("OTHER", "State PCS / Other");

    companion object {
        fun fromCode(code: String?): EvaluationExamType =
            entries.find { it.code.equals(code, ignoreCase = true) } ?: UPSC
    }
}

enum class PaperCategory(val code: String, val label: String) {
    GS("GS", "General Studies"),
    ESSAY("ESSAY", "Essay"),
    OPTIONAL("OPTIONAL", "Optional"),
    LANGUAGE("LANGUAGE", "Language Paper");

    companion object {
        fun fromCode(code: String?): PaperCategory =
            entries.find { it.code.equals(code, ignoreCase = true) } ?: GS
    }
}

enum class EvaluationScope(val code: String, val label: String, val pillLabel: String) {
    SINGLE("SINGLE", "One Question", "Single Answer"),
    MULTIPLE("MULTIPLE", "Multiple Questions", "Multiple Questions"),
    FULL_PAPER("FULL_PAPER", "Full Paper", "Full Paper");

    companion object {
        fun fromCode(code: String?): EvaluationScope =
            entries.find { it.code.equals(code, ignoreCase = true) } ?: SINGLE
    }
}

enum class MainsPaperType(val code: String, val label: String, val defaultMarks: Double, val defaultWordLimit: Int) {
    GS1("GS1", "GS-1 (ઇતિહાસ, સમાજ, ભૂગોળ)", 15.0, 250),
    GS2("GS2", "GS-2 (બંધારણ, શાસન, IR)", 15.0, 250),
    GS3("GS3", "GS-3 (અર્થતંત્ર, ટેક, પર્યાવરણ)", 15.0, 250),
    GS4("GS4", "GS-4 (નૈતિકતા / Case Study)", 20.0, 250),
    ESSAY("ESSAY", "Essay (નિબંધ)", 125.0, 1000),
    LANG_EN("LANG_EN", "Language B • English", 15.0, 250),
    LANG_GU("LANG_GU", "Language A • Gujarati", 15.0, 250)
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

/**
 * All 15 OCR & Evaluation languages shown in the Step-1 setup wizard.
 * `firestoreFallback` keeps older deployed Firestore rules (`['GU','HI','EN']`) satisfied.
 */
data class ScriptLanguageOption(
    val code: String,
    val englishName: String,
    val nativeLabel: String,
    val isPrimary: Boolean = false,
    val firestoreFallback: AnswerLanguage = AnswerLanguage.EN
) {
    companion object {
        val ALL: List<ScriptLanguageOption> = listOf(
            ScriptLanguageOption("EN", "English", "English", isPrimary = true, firestoreFallback = AnswerLanguage.EN),
            ScriptLanguageOption("HI", "Hindi", "हिन्दी", isPrimary = true, firestoreFallback = AnswerLanguage.HI),
            ScriptLanguageOption("GU", "Gujarati", "ગુજરાતી", isPrimary = true, firestoreFallback = AnswerLanguage.GU),
            ScriptLanguageOption("MR", "Marathi", "मराठी", firestoreFallback = AnswerLanguage.HI),
            ScriptLanguageOption("BN", "Bengali", "বাংলা", firestoreFallback = AnswerLanguage.EN),
            ScriptLanguageOption("TA", "Tamil", "தமிழ்", firestoreFallback = AnswerLanguage.EN),
            ScriptLanguageOption("TE", "Telugu", "తెలుగు", firestoreFallback = AnswerLanguage.EN),
            ScriptLanguageOption("KN", "Kannada", "ಕನ್ನಡ", firestoreFallback = AnswerLanguage.EN),
            ScriptLanguageOption("ML", "Malayalam", "മലയാളം", firestoreFallback = AnswerLanguage.EN),
            ScriptLanguageOption("PA", "Punjabi", "ਪੰਜਾਬੀ", firestoreFallback = AnswerLanguage.EN),
            ScriptLanguageOption("OR", "Odia", "ଓଡ଼ିଆ", firestoreFallback = AnswerLanguage.EN),
            ScriptLanguageOption("AS", "Assamese", "অসমীয়া", firestoreFallback = AnswerLanguage.EN),
            ScriptLanguageOption("UR", "Urdu", "اردو", firestoreFallback = AnswerLanguage.EN),
            ScriptLanguageOption("SA", "Sanskrit", "संस्कृतम्", firestoreFallback = AnswerLanguage.HI),
            ScriptLanguageOption("NE", "Nepali", "नेपाली", firestoreFallback = AnswerLanguage.HI)
        )

        val PRIMARY: List<ScriptLanguageOption> = ALL.filter { it.isPrimary }
        val OTHERS: List<ScriptLanguageOption> = ALL.filterNot { it.isPrimary }

        fun fromCode(code: String?): ScriptLanguageOption =
            ALL.find { it.code.equals(code, ignoreCase = true) } ?: ALL.first()

        fun fromAnswerLanguage(lang: AnswerLanguage): ScriptLanguageOption =
            fromCode(lang.code)
    }
}

data class EvaluationSetupConfig(
    val examType: EvaluationExamType = EvaluationExamType.UPSC,
    val paperCategory: PaperCategory = PaperCategory.GS,
    val paperType: MainsPaperType = MainsPaperType.GS1,
    val optionalSubject: String = "",
    val scope: EvaluationScope = EvaluationScope.SINGLE,
    val languageCode: String = "GU"
) {
    val languageOption: ScriptLanguageOption
        get() = when {
            // Language papers evaluate strictly in the paper's own language.
            paperCategory == PaperCategory.LANGUAGE && paperType == MainsPaperType.LANG_EN ->
                ScriptLanguageOption.fromCode("EN")
            paperCategory == PaperCategory.LANGUAGE && paperType == MainsPaperType.LANG_GU ->
                ScriptLanguageOption.fromCode("GU")
            else -> ScriptLanguageOption.fromCode(languageCode)
        }

    val contextBadge: String
        get() {
            val prefix = if (examType == EvaluationExamType.GPSC) "GPSC " else ""
            val paperLabel = when (paperCategory) {
                PaperCategory.ESSAY -> "Essay"
                PaperCategory.OPTIONAL -> optionalSubject.trim().ifBlank { "Optional" }
                PaperCategory.LANGUAGE ->
                    if (paperType == MainsPaperType.LANG_EN) "Language • English" else "Language • Gujarati"
                PaperCategory.GS -> paperType.code
            }
            return "$prefix$paperLabel • ${scope.pillLabel}"
        }

    val effectivePaperTypeForFirestore: MainsPaperType
        get() = when (paperCategory) {
            PaperCategory.ESSAY -> MainsPaperType.ESSAY
            PaperCategory.OPTIONAL -> MainsPaperType.GS1
            PaperCategory.LANGUAGE -> paperType
            PaperCategory.GS -> paperType
        }

    val defaultMarks: Double
        get() = when {
            paperCategory == PaperCategory.ESSAY -> 125.0
            examType == EvaluationExamType.GPSC -> 20.0
            paperType == MainsPaperType.GS4 -> 20.0
            else -> 15.0
        }

    val defaultWordLimit: Int
        get() = when {
            paperCategory == PaperCategory.ESSAY -> 1000
            examType == EvaluationExamType.GPSC -> 300
            else -> 250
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

/**
 * One pinpointed point inside a mentor-style aspect review:
 * kind=CORRECT (what the student got right), IMPROVE / MISSING (a directive
 * carrying the EXACT fact, number or name to add), FACT_CHECK (wrong fact →
 * correct fact). [text] is written in the answer's target language.
 */
@Serializable
data class AspectReviewPoint(
    val kind: String = "IMPROVE", // CORRECT, IMPROVE, MISSING, FACT_CHECK
    val text: String = ""
)

/**
 * Mentor-style, part-wise evaluation of one part of the student's answer
 * exactly as the student organized it (Introduction, Map/Diagram, each
 * subheaded body section, Conclusion, ...) — mirrors a coaching teacher's
 * red-pen review with ✓/✗ points and precise factual directives.
 */
@Serializable
data class AspectReview(
    val aspect: String = "",
    val verdict: String = "PARTIAL", // GOOD, PARTIAL, MISSING
    val points: List<AspectReviewPoint> = emptyList()
)

@Serializable
data class ScoreBreakdown4Part(
    val introScore: Double = 0.0,
    val introMax: Double = 2.0,
    val bodyScore: Double = 0.0,
    val bodyMax: Double = 13.0,
    val structureScore: Double = 0.0,
    val structureMax: Double = 3.0,
    val conclusionScore: Double = 0.0,
    val conclusionMax: Double = 2.0
) {
    val totalScore: Double get() = introScore + bodyScore + structureScore + conclusionScore
    val totalMax: Double get() = introMax + bodyMax + structureMax + conclusionMax
}

@Serializable
data class PageAnnotation(
    val pageNumber: Int = 1,
    val side: String = "RIGHT", // LEFT or RIGHT
    val yStartPct: Float = 0.12f,
    val yEndPct: Float = 0.28f,
    val type: String = "IMPROVE", // STRENGTH, WEAKNESS, IMPROVE, FACT_CHECK
    val label: String = "",
    val comment: String = ""
)

@Serializable
data class AnswerAnalysisSummary(
    val strengthsHighlights: List<String> = emptyList(),
    val weaknessesHighlights: List<String> = emptyList(),
    val valueAdditions: List<String> = emptyList(),
    val wordLimitStatus: String = "OPTIMAL", // EXCEEDED, OPTIMAL, UNDER
    val presentationRating: Int = 60,
    val relevanceRating: Int = 65,
    val hasIntroduction: Boolean = true,
    val hasSubheadings: Boolean = true,
    val hasDataOrArticles: Boolean = false,
    val hasExamplesOrDiagrams: Boolean = false,
    val hasConclusion: Boolean = true,
    val suggestions: List<String> = emptyList(),
    val finalVerdict: String = "",
    // Authentic UPSC Topper-Benchmark Evaluation fields (v3.0 — backward-compatible defaults)
    val directiveWord: String = "",
    val directiveCompliance: String = "", // FULL, PARTIAL, MISSED
    val directiveFeedback: String = "",
    val topperScoreLow: Double = 0.0,
    val topperScoreHigh: Double = 0.0,
    val topperGapNote: String = "",
    val beforeAfterUpgrades: List<String> = emptyList(),
    val diagramSuggestion: String = "",
    val recommendedTimeMinutes: Int = 0
)

@Serializable
data class MainsEvaluationResult(
    val isOffTopicOrBlank: Boolean = false,
    val detectedLanguage: String = "EN",
    val answerLanguageCode: String = "EN",
    val detectedQuestion: String = "",
    val detectedWordCount: Int = 0,
    val detectedMaxMarks: Double = 0.0,
    val questionNumber: Int = 1,
    val extractedAnswerText: String = "",
    val scoreOutOf100: Double = 0.0,
    val scaledMarks: Double = 0.0,
    val breakdown4Part: ScoreBreakdown4Part? = null,
    val rubricItems: List<RubricItem> = emptyList(),
    val demandAnswered: List<String> = emptyList(),
    val demandMissed: List<String> = emptyList(),
    val intro: SectionFeedback = SectionFeedback(maxScore = 15),
    val body: SectionFeedback = SectionFeedback(maxScore = 70),
    val conclusion: SectionFeedback = SectionFeedback(maxScore = 15),
    val annotations: List<InlineAnnotation> = emptyList(),
    val pageAnnotations: List<PageAnnotation> = emptyList(),
    val aspectReviews: List<AspectReview> = emptyList(),
    val analysisSummary: AnswerAnalysisSummary? = null,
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
    val uid: String = "",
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
    val id: String = "",
    val userId: String = "",
    val paperType: String = "GS2",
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
    val answerLanguageCode: String = "",
    val answerText: String = "",
    val inputMode: String = "TYPED",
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
    val fairnessVote: String = "", // TOO_STRICT, JUST_RIGHT, TOO_GENEROUS
    val fairnessStars: Int = 0,    // 1..5
    val localPagePathsJson: String = "[]",
    val questionGroupId: String = "",
    val questionNumber: Int = 1,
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
) {
    fun resolvedLanguageCode(): String =
        answerLanguageCode.ifBlank { language }.ifBlank { "EN" }

    fun resolvedPaperDisplay(): String {
        val prefix = if (examType.equals("GPSC", ignoreCase = true)) "GPSC " else ""
        return when {
            paperCategory.equals("OPTIONAL", ignoreCase = true) ->
                "$prefix${optionalSubject.ifBlank { "Optional" }}"
            paperCategory.equals("ESSAY", ignoreCase = true) ->
                "${prefix}Essay"
            paperCategory.equals("LANGUAGE", ignoreCase = true) ->
                if (paperType.equals("LANG_EN", ignoreCase = true)) "${prefix}Language B (English)"
                else "${prefix}Language A (Gujarati)"
            else -> "$prefix$paperType"
        }
    }

    fun resolvedWordCount(): Int =
        if (wordCount > 0) wordCount else MainsScoringMath.countWords(answerText)
}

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
    val id: String = "",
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
    val id: String = "",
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
    val id: String = "",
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
    val pyqId: String = "",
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
    val id: String = "",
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
