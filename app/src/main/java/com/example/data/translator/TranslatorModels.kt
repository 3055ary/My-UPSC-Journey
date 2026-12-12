package com.example.data.translator

import kotlinx.serialization.Serializable

enum class TranslatorExtractionMode(val labelGu: String, val labelEn: String) {
    OCR("OCR મોડ (Scanned -> Text -> AI)", "OCR Mode"),
    WITHOUT_OCR("OCR વગર (Direct AI Vision)", "Without OCR (AI Vision)"),
    AUTO("ઓટો મોડ (Smart Auto)", "Auto Mode")
}

enum class TranslatorInputLang(val code: String, val label: String) {
    AUTO_DETECT("AUTO", "ઓટો ઓળખ (Auto Detect)"),
    ENGLISH("EN", "English"),
    HINDI("HI", "हिन्दी (Hindi)"),
    GUJARATI("GU", "ગુજરાતી (Gujarati)"),
    SANSKRIT("SA", "संस्कृतम् (Sanskrit)"),
    OTHER("OTHER", "અન્ય ભાષા (Other)")
}

enum class TranslatorOutputLang(val code: String, val label: String) {
    GUJARATI("GU", "ગુજરાતી (Gujarati Default)"),
    ENGLISH("EN", "English"),
    HINDI("HI", "हिन्दी (Hindi)"),
    OTHER("OTHER", "અન્ય ભાષા (Other)")
}

enum class LayoutPreservationMode(val labelGu: String, val descGu: String) {
    HIGH_FIDELITY(
        "High-Fidelity Layout",
        "મૂળ પેજ સાઇઝ, હેડિંગ્સ, ટેબલ અને ચિત્રોનું સ્થાન શક્ય તેટલું જાળવે છે"
    ),
    REFLOW(
        "Readable Reflow Layout",
        "લાંબા ગુજરાતી લખાણ માટે વાંચવામાં સરળ અને કપાયા વગરનું ઓટો-પેજ લેઆઉટ"
    )
}

enum class TranslationQualityStatus(val labelGu: String, val isWarning: Boolean) {
    VERIFIED_BY_CHECKS("Verified by checks ✓", false),
    NEEDS_REVIEW("Needs Review", true),
    UNCLEAR_SOURCE_TEXT("Unclear Source Text", true),
    LAYOUT_WARNING("Layout Adjusted / Overflow", true);

    companion object {
        fun fromName(name: String): TranslationQualityStatus =
            entries.find { it.name.equals(name, ignoreCase = true) } ?: NEEDS_REVIEW
    }
}

@Serializable
data class VisualLabelAnnotation(
    val originalLabel: String,
    val translatedLabel: String,
    val note: String = ""
)

@Serializable
data class TranslatedPageBlock(
    val blockType: String = "PARAGRAPH", // HEADING, SUBHEADING, PARAGRAPH, BULLET, TABLE, FOOTNOTE, CAPTION, HEADER_FOOTER
    val originalText: String = "",
    val translatedText: String = "",
    val rowsOriginal: List<List<String>> = emptyList(),
    val rowsTranslated: List<List<String>> = emptyList(),
    val isUnclear: Boolean = false
)

@Serializable
data class TranslatorSourceDescriptor(
    val id: String,
    val uriString: String,
    val fileName: String,
    val fileType: String, // PDF, IMAGE, or TXT
    val totalPages: Int,
    val fileSizeBytes: Long,
    val detectedLanguageHint: String = "AUTO",
    val localOriginalPath: String = ""
) {
    val formattedSize: String
        get() = when {
            fileSizeBytes >= 1_048_576L -> String.format("%.1f MB", fileSizeBytes / 1_048_576.0)
            fileSizeBytes >= 1024L -> "${fileSizeBytes / 1024L} KB"
            else -> "$fileSizeBytes B"
        }
}

data class TranslatorProgressState(
    val documentId: Long = 0L,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isCancelled: Boolean = false,
    val totalPages: Int = 0,
    val completedPages: Int = 0,
    val currentFileName: String = "",
    val currentPageNumber: Int = 0,
    val currentModeUsed: String = "",
    val statusMessage: String = "",
    val errorMessage: String? = null,
    val failedPages: List<Int> = emptyList(),
    val canResume: Boolean = false
) {
    val remainingPages: Int get() = (totalPages - completedPages).coerceAtLeast(0)
    val progressFraction: Float get() = if (totalPages <= 0) 0f else (completedPages.toFloat() / totalPages).coerceIn(0f, 1f)
}
