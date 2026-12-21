package com.example.data.notebook

import android.graphics.Bitmap

/** One recognized word with its bounding box in source-image coordinates. */
data class OcrWord(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val confidence: Int
)

/** Result of one recognition run. */
data class OcrResult(
    val text: String,
    /** 0..100, or -1 when the engine provides no confidence value. */
    val meanConfidence: Int,
    val words: List<OcrWord> = emptyList(),
    val engineId: String,
    /** true when the text was produced on-device without any network call. */
    val isOffline: Boolean
) {
    val isLowConfidence: Boolean get() = meanConfidence in 0..59
}

/**
 * Modular OCR engine: implementations can be swapped (offline Tesseract today,
 * optional cloud vision later) without touching the pipeline or the UI.
 * Implementations must be safe to call from a background worker thread.
 */
interface OcrEngine {
    val id: String
    /** Human-readable label shown in the UI (offline vs cloud). */
    val displayName: String
    fun isAvailable(): Boolean
    /**
     * @param language one of "guj", "hin", "eng" or a "+"-joined combination;
     *                 "guj+hin+eng" is used for auto/mixed pages.
     */
    fun recognize(bitmap: Bitmap, language: String): OcrResult
    fun close() {}
}

/** Maps notebook language hints to Tesseract language strings. */
object OcrLanguages {
    const val AUTO = "auto"
    const val GUJ = "guj"
    const val HIN = "hin"
    const val ENG = "eng"

    val ALL = listOf(AUTO, GUJ, HIN, ENG)

    fun displayName(code: String): String = when (code) {
        GUJ -> "ગુજરાતી"
        HIN -> "हिन्दी"
        ENG -> "English"
        else -> "Auto (ગુજરાતી + हिन्दी + English)"
    }

    /** Tesseract init string for a notebook/page language hint. */
    fun tessLanguage(code: String): String = when (code) {
        GUJ -> GUJ
        HIN -> HIN
        ENG -> ENG
        else -> "$GUJ+$HIN+$ENG"
    }

    /** Rough script detection over extracted text (used for TTS voice choice). */
    fun detectScript(text: String): String {
        var guj = 0
        var dev = 0
        var lat = 0
        for (ch in text) {
            val c = ch.code
            when {
                c in 0x0A80..0x0AFF -> guj++
                c in 0x0900..0x097F -> dev++
                c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code -> lat++
            }
        }
        return when {
            guj >= dev && guj >= lat && guj > 0 -> GUJ
            dev > guj && dev >= lat && dev > 0 -> HIN
            else -> ENG
        }
    }
}
