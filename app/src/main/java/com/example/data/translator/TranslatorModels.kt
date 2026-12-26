package com.example.data.translator

import kotlinx.serialization.Serializable

/** Increment whenever saved translated PDFs must be regenerated with a new renderer/validator. */
const val TRANSLATED_PDF_GENERATOR_VERSION = 4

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
    val usedVisionOcr: Boolean = false,
    /** Source page geometry in PDF points. Zero means an older record without geometry. */
    val sourceWidth: Float = 0f,
    val sourceHeight: Float = 0f,
    val sourceRotation: Int = 0,
    /** Printed folio when it can be read reliably; pageNumber remains the PDF index fallback. */
    val printedPageNumber: String = ""
)

/**
 * An image occurrence extracted from a source PDF page. Bounds are normalized to the source
 * page (0..1), which lets the exporter retain landscape/portrait geometry without depending on
 * a particular Android screen density. Background candidates are decorative page assets; inline
 * assets are maps, charts, diagrams, photographs, and other meaningful figures.
 */
@Serializable
data class TranslatedVisualAsset(
    val pageNumber: Int,
    val path: String,
    val x: Float = 0f,
    val y: Float = 0f,
    val width: Float = 0f,
    val height: Float = 0f,
    val backgroundCandidate: Boolean = false,
    val decorative: Boolean = false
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
    /** Legacy single-figure path retained so previously saved records remain readable. */
    val pageVisualPaths: Map<Int, String> = emptyMap(),
    /** Complete image occurrence list; new exports use this instead of pageVisualPaths. */
    val pageVisualAssets: List<TranslatedVisualAsset> = emptyList(),
    /** Non-fatal quality observations produced by translation/PDF validation. */
    val validationWarnings: List<String> = emptyList(),
    /** Exact requested PDF page indices; empty for legacy/image/text records. */
    val expectedPageNumbers: List<Int> = emptyList(),
    /** Bump when the renderer changes so old saved PDFs are regenerated instead of reused. */
    val pdfGeneratorVersion: Int = 0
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

/**
 * Best-effort source-language guess by dominant script, for the on-device
 * ML Kit fallback (gu / hi / en). Pure function of the text only.
 */
internal fun detectTranslationSourceCode(text: String): String {
    var gujarati = 0
    var devanagari = 0
    var latin = 0
    for (ch in text) {
        when (ch) {
            in '\u0A80'..'\u0AFF' -> gujarati++
            in '\u0900'..'\u097F' -> devanagari++
            in 'A'..'Z', in 'a'..'z' -> latin++
        }
    }
    return when {
        gujarati == 0 && devanagari == 0 && latin == 0 -> "en"
        gujarati >= devanagari && gujarati >= latin -> "gu"
        devanagari >= latin -> "hi"
        else -> "en"
    }
}
