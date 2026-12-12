package com.example.data.importengine

import kotlinx.serialization.Serializable

enum class GeneratorType(
    val code: String,
    val labelGu: String,
    val labelEn: String,
    val flashcardCardTypeCode: String,
    val isMcq: Boolean
) {
    QA_FLASHCARD(
        code = "QA_FLASHCARD",
        labelGu = "પ્રશ્ન / જવાબ કાર્ડ્સ",
        labelEn = "Q&A Flashcards",
        flashcardCardTypeCode = FlashcardCardType.QA.code,
        isMcq = false
    ),
    MCQ(
        code = "MCQ",
        labelGu = "મલ્ટિપલ ચોઇસ (MCQ)",
        labelEn = "Multiple Choice (MCQ)",
        flashcardCardTypeCode = FlashcardCardType.QA.code,
        isMcq = true
    ),
    SHORT_NOTES(
        code = "SHORT_NOTES",
        labelGu = "ટૂંકી નોંધ (Short Notes)",
        labelEn = "Short Notes",
        flashcardCardTypeCode = FlashcardCardType.CONCEPT_BASED.code,
        isMcq = false
    ),
    IMPORTANT_FACTS(
        code = "IMPORTANT_FACTS",
        labelGu = "મહત્વના તથ્યો",
        labelEn = "Important Facts",
        flashcardCardTypeCode = FlashcardCardType.IMPORTANT_FACTS.code,
        isMcq = false
    ),
    DEFINITIONS(
        code = "DEFINITIONS",
        labelGu = "વ્યાખ્યાઓ",
        labelEn = "Definitions",
        flashcardCardTypeCode = FlashcardCardType.DEFINITION.code,
        isMcq = false
    ),
    REVISION_CARDS(
        code = "REVISION_CARDS",
        labelGu = "રિવિઝન કાર્ડ્સ",
        labelEn = "Revision Cards",
        flashcardCardTypeCode = FlashcardCardType.ONE_LINE_REVISION.code,
        isMcq = false
    ),
    QUESTION_EXPLANATION(
        code = "QUESTION_EXPLANATION",
        labelGu = "પ્રશ્ન & સમજૂતી કાર્ડ્સ",
        labelEn = "Question & Explanation",
        flashcardCardTypeCode = FlashcardCardType.CONCEPT_BASED.code,
        isMcq = false
    );

    companion object {
        fun fromCode(code: String): GeneratorType =
            entries.find { it.code.equals(code, ignoreCase = true) } ?: QA_FLASHCARD
    }
}

enum class GeneratorDifficulty(
    val code: String,
    val labelGu: String,
    val labelEn: String
) {
    EASY("EASY", "સરળ (Easy)", "Easy"),
    MEDIUM("MEDIUM", "મધ્યમ (Medium)", "Medium"),
    HARD("HARD", "કઠિન / UPSC (Hard)", "Hard");

    companion object {
        fun fromCode(code: String): GeneratorDifficulty =
            entries.find { it.code.equals(code, ignoreCase = true) } ?: MEDIUM
    }
}

enum class GeneratorTier(
    val code: String,
    val labelGu: String,
    val descGu: String
) {
    STANDARD(
        code = "STANDARD",
        labelGu = "Standard મોડ",
        descGu = "ઝડપી & સચોટ જનરેશન (કોઈ Token નહીં)"
    ),
    ADVANCED(
        code = "ADVANCED",
        labelGu = "Advanced મોડ",
        descGu = "ઊંડાણપૂર્વક UPSC સ્તર & ક્રોસ-ચેક (કોઈ Token નહીં)"
    );

    companion object {
        fun fromCode(code: String): GeneratorTier =
            entries.find { it.code.equals(code, ignoreCase = true) } ?: STANDARD
    }
}

enum class GeneratorOutputLang(val code: String, val label: String) {
    GUJARATI("GU", "ગુજરાતી"),
    HINDI("HI", "हिन्दी"),
    ENGLISH("EN", "English");

    companion object {
        fun fromCode(code: String): GeneratorOutputLang =
            entries.find { it.code.equals(code, ignoreCase = true) } ?: GUJARATI
    }
}

@Serializable
data class GeneratorSourceDescriptor(
    val id: String,
    val uriString: String,
    val fileName: String,
    val fileType: String, // TXT, PDF, IMAGE
    val totalPages: Int = 1,
    val fileSizeBytes: Long = 0L,
    val detectedLanguageHint: String = "AUTO",
    val localPath: String = ""
) {
    val formattedSize: String
        get() = when {
            fileSizeBytes >= 1_048_576L -> String.format("%.1f MB", fileSizeBytes / 1_048_576.0)
            fileSizeBytes >= 1024L -> "${fileSizeBytes / 1024L} KB"
            else -> "$fileSizeBytes B"
        }
}

@Serializable
data class GeneratedItemDraft(
    val tempId: String,
    val generatorType: String = GeneratorType.QA_FLASHCARD.code,
    val isMcq: Boolean = false,
    val frontText: String,
    val backText: String,
    val optionA: String = "",
    val optionB: String = "",
    val optionC: String = "",
    val optionD: String = "",
    val correctOption: String = "",
    val explanation: String = "",
    val shortRevisionText: String = "",
    val originalExcerpt: String = "",
    val difficulty: String = GeneratorDifficulty.MEDIUM.code,
    val outputLanguage: String = GeneratorOutputLang.GUJARATI.code,
    val subjectId: Long? = null,
    val topicName: String = "",
    val microthemeId: Long? = null,
    val sourceFileName: String = "Direct Input",
    val sourcePageNumber: Int = 1,
    val extractionMode: String = ExtractionMode.AUTO.name,
    val generationTier: String = GeneratorTier.STANDARD.code,
    val confidenceLevel: String = "HIGH",
    val unclearText: String = "",
    val needsReview: Boolean = false,
    val isBookmarked: Boolean = false,
    val selected: Boolean = true,
    val isSaved: Boolean = false
)

data class AiGeneratorProgressState(
    val jobId: Long = 0L,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isCancelled: Boolean = false,
    val totalUnits: Int = 0,
    val completedUnits: Int = 0,
    val currentLabel: String = "",
    val statusMessage: String = "",
    val errorMessage: String? = null,
    val failedUnits: List<Int> = emptyList(),
    val canResume: Boolean = false
) {
    val remainingUnits: Int get() = (totalUnits - completedUnits).coerceAtLeast(0)
    val progressFraction: Float get() = if (totalUnits <= 0) 0f else (completedUnits.toFloat() / totalUnits).coerceIn(0f, 1f)
}
