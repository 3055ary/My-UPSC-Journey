package com.example.data.importengine

import kotlinx.serialization.Serializable

enum class ImportTarget {
    PYQ,
    FLASHCARD
}

enum class ExtractionMode(val labelGu: String, val labelEn: String) {
    OCR("OCR મોડ", "OCR"),
    WITHOUT_OCR("OCR વગર (Direct AI Vision)", "Without OCR (AI Vision)"),
    AUTO("ઓટો મોડ", "Auto Mode")
}

enum class InputLanguage(val code: String, val label: String) {
    AUTO_DETECT("AUTO", "ઓટો ઓળખ (Auto Detect)"),
    GUJARATI("GU", "ગુજરાતી (Gujarati)"),
    ENGLISH("EN", "English"),
    HINDI("HI", "हिन्दी (Hindi)"),
    OTHER("OTHER", "અન્ય (Other)")
}

enum class OutputLanguage(val code: String, val label: String) {
    ORIGINAL("ORIGINAL", "મૂળ ભાષા (Original Language)"),
    GUJARATI("GU", "ગુજરાતી (Gujarati)"),
    ENGLISH("EN", "English"),
    HINDI("HI", "हिन्दी (Hindi)")
}

enum class FlashcardCardType(
    val code: String,
    val labelGu: String,
    val labelEn: String
) {
    QA("QA", "પ્રશ્ન-જવાબ", "Q&A"),
    DEFINITION("DEFINITION", "વ્યાખ્યા", "Definition"),
    IMPORTANT_FACTS("IMPORTANT_FACTS", "મહત્વના તથ્યો", "Important Facts"),
    DATES_EVENTS("DATES_EVENTS", "તારીખ અને ઘટનાઓ", "Dates & Events"),
    HISTORICAL_PERSONALITIES("HISTORICAL_PERSONALITIES", "ઐતિહાસિક વ્યક્તિત્વ", "Historical Personalities"),
    PLACES_LOCATIONS("PLACES_LOCATIONS", "સ્થળ અને લોકેશન", "Places & Locations"),
    CONSTITUTIONAL_ARTICLES("CONSTITUTIONAL_ARTICLES", "બંધારણીય કલમો", "Constitutional Articles"),
    ACTS_AMENDMENTS("ACTS_AMENDMENTS", "અધિનિયમો અને સુધારા", "Acts & Amendments"),
    FEATURES("FEATURES", "લક્ષણો", "Features"),
    DIFFERENCES("DIFFERENCES", "તફાવત અને તુલના", "Differences & Comparisons"),
    CAUSES_CONSEQUENCES("CAUSES_CONSEQUENCES", "કારણો અને પરિણામો", "Causes & Consequences"),
    CHRONOLOGY("CHRONOLOGY", "કાળક્રમ", "Chronology"),
    MATCH_FOLLOWING("MATCH_FOLLOWING", "જોડકાં જોડો", "Match the Following"),
    MAP_BASED("MAP_BASED", "નકશા આધારિત", "Map-Based"),
    DIAGRAM_BASED("DIAGRAM_BASED", "ડાયાગ્રામ આધારિત", "Diagram-Based"),
    ONE_LINE_REVISION("ONE_LINE_REVISION", "એક-લાઇન રિવિઝન", "One-Line Revision"),
    CONCEPT_BASED("CONCEPT_BASED", "કોન્સેપ્ટ આધારિત", "Concept-Based"),
    TERMS_VOCABULARY("TERMS_VOCABULARY", "શબ્દાવલી", "Terms & Vocabulary");

    companion object {
        fun fromCode(code: String): FlashcardCardType =
            entries.find { it.code.equals(code, ignoreCase = true) } ?: QA
    }
}

@Serializable
data class ImportSourceDescriptor(
    val id: String,
    val uriString: String,
    val displayName: String,
    val isPdf: Boolean,
    val pageCount: Int = 1,
    val localMediaPath: String = ""
)

@Serializable
data class UnifiedPyqDraft(
    val tempId: String,
    val examName: String = "UPSC",
    val examYear: Int = 0,
    val paper: String = "Prelims GS",
    val questionNumber: String = "",
    val subjectId: Long? = null,
    val topicName: String = "",
    val suggestedMicrothemeIds: List<Long> = emptyList(),
    val questionType: String = "MCQ",
    val questionText: String,
    val optionA: String = "",
    val optionB: String = "",
    val optionC: String = "",
    val optionD: String = "",
    val officialAnswerOption: String = "", // "" if not officially present in source
    val aiSuggestedOption: String = "",    // Separate from official answer
    val explanation: String = "",
    val sourceBook: String = "",
    val sourceChapter: String = "",
    val sourcePdfName: String,
    val sourcePageNumber: Int = 1,
    val originalLanguage: String = "AUTO",
    val outputLanguage: String = "ORIGINAL",
    val originalText: String = "",
    val translatedText: String = "",
    val extractionMode: String = ExtractionMode.AUTO.name,
    val confidenceLevel: String = "MEDIUM", // HIGH, MEDIUM, LOW
    val unclearSegments: List<String> = emptyList(),
    val previewImagePath: String = "",
    val attachedImagePaths: List<String> = emptyList(),
    val verificationStatus: String = "NEEDS_REVIEW", // VERIFIED, NEEDS_REVIEW, NOT_VERIFIED
    val isDuplicate: Boolean = false,
    val duplicateReason: String = "",
    val selected: Boolean = true,
    val needsReview: Boolean = true
)

@Serializable
data class UnifiedFlashcardDraft(
    val tempId: String,
    val cardType: String = FlashcardCardType.QA.code,
    val frontText: String,
    val backText: String,
    val shortRevisionText: String = "",
    val originalText: String = "",
    val aiExplanation: String = "",
    val sourceLanguage: String = "AUTO",
    val outputLanguage: String = "ORIGINAL",
    val sourceFileName: String = "",
    val sourcePageNumber: Int = 1,
    val extractionMode: String = ExtractionMode.AUTO.name,
    val confidenceLevel: String = "MEDIUM",
    val unclearText: String = "",
    val subjectId: Long? = null,
    val topicName: String = "",
    val microthemeId: Long? = null,
    val examYear: Int = 0,
    val isVerifiedBySource: Boolean = true,
    val hasVisualReference: Boolean = false,
    val previewImagePath: String = "",
    val attachedImagePaths: List<String> = emptyList(),
    val selected: Boolean = true,
    val needsReview: Boolean = false
)

data class ImportProgressState(
    val jobId: Long = 0L,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isCancelled: Boolean = false,
    val totalPages: Int = 0,
    val completedPages: Int = 0,
    val currentFileName: String = "",
    val currentPageNumber: Int = 0,
    val statusMessage: String = "",
    val errorMessage: String? = null,
    val canResume: Boolean = false,
    val failedPages: List<String> = emptyList(),
    val duplicateCount: Int = 0
) {
    val remainingPages: Int get() = (totalPages - completedPages).coerceAtLeast(0)
    val progressFraction: Float get() = if (totalPages <= 0) 0f else (completedPages.toFloat() / totalPages).coerceIn(0f, 1f)
}
