package com.example.data.notebook

import android.graphics.Bitmap
import com.example.data.mains.MainsAiService
import kotlinx.coroutines.runBlocking

/**
 * Optional cloud OCR on the app's EXISTING free-tier AI path
 * ([MainsAiService.extractHandwrittenText]): uses Firebase AI (App Check
 * protected, no API key in the APK) or the user's own optional key — the same
 * infrastructure the Mains evaluator already uses.
 *
 * Never selected implicitly: the worker only constructs this engine when the
 * user explicitly ticks the cloud-consent checkbox for a processing run.
 * When the network or the model is unavailable the worker falls back to the
 * offline engine, so imported documents are never lost.
 */
class CloudVisionOcrEngine(private val aiService: MainsAiService) : OcrEngine {

    override val id: String = "firebase-ai-cloud"
    override val displayName: String = "Free cloud AI (Gemini · Firebase · વૈકલ્પિક)"

    override fun isAvailable(): Boolean = true

    override fun recognize(bitmap: Bitmap, language: String): OcrResult {
        // Worker-thread context: blocking on the existing suspend service is
        // intentional and bounded by the service's own timeout handling.
        return runBlocking {
            val result = aiService.extractHandwrittenText(listOf(bitmap), null)
            val extraction = result.getOrNull()
                ?: throw OcrEngineException(
                    result.exceptionOrNull()?.message ?: "ક્લાઉડ OCR નિષ્ફળ"
                )
            val unclear = extraction.unclearMarkerCount
            OcrResult(
                text = extraction.extractedText,
                // Numeric confidence is unavailable from the model; doubtful
                // words flagged as [unclear] map to a low-confidence warning.
                meanConfidence = if (unclear > 0) 45 else -1,
                words = emptyList(),
                engineId = id,
                isOffline = false
            )
        }
    }
}
