package com.example.data.translator

import kotlinx.serialization.Serializable

enum class TranslatorSourceMode(val labelGu: String) {
    PDF("PDF"),
    IMAGE("ફોટા"),
    TEXT("ટેક્સ્ટ")
}

enum class TranslationTargetLanguage(
    val code: String,
    val labelGu: String,
    val promptName: String,
    val nativeName: String
) {
    GU("GU", "English → ગુજરાતી", "Gujarati", "ગુજરાતી"),
    HI("HI", "English → हिन्दी", "Hindi", "हिन्दी"),
    EN("EN", "GU/HI → English", "English", "English")
}

@Serializable
data class TranslationGlossaryItem(
    val term: String,
    val translation: String,
    val contextNote: String = ""
)

@Serializable
data class TranslatedPageBlock(
    val pageNumber: Int,
    val sourceText: String = "",
    val translatedText: String = "",
    val usedVisionOcr: Boolean = false
)

@Serializable
data class DocumentTranslationRecord(
    val id: String,
    val title: String,
    val sourceType: String, // PDF, IMAGE, TEXT
    val sourceLanguage: String = "EN",
    val targetLanguage: String = "GU",
    val pages: List<TranslatedPageBlock> = emptyList(),
    val glossary: List<TranslationGlossaryItem> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val failedPages: List<Int> = emptyList(),
    val savedPdfPath: String = "",
    /** Extracted maps/figures from the original PDF, keyed by 1-based PDF page number. */
    val pageVisualPaths: Map<Int, String> = emptyMap()
) {
    val combinedTranslatedText: String
        get() = pages.joinToString("\n\n") { block ->
            if (pages.size > 1) "— પૃષ્ઠ ${block.pageNumber} —\n${block.translatedText}" else block.translatedText
        }

    val combinedSourceText: String
        get() = pages.joinToString("\n\n") { block ->
            if (pages.size > 1) "— Page ${block.pageNumber} —\n${block.sourceText}" else block.sourceText
        }
}
