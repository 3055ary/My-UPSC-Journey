package com.example.data.notebook

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.ResultIterator
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.io.FileOutputStream

/**
 * Offline OCR engine backed by Tesseract 5 (tesseract4android).
 *
 * Gujarati (`guj`), Hindi (`hin`) and English (`eng`) LSTM models ship inside
 * APK assets (tessdata_fast, Apache-2.0) and are copied to the app-private
 * files directory on first use — no network access is ever required.
 *
 * NOTE: printed-text models are used as the offline baseline. Handwritten
 * pages often score low confidence; the UI surfaces that warning and lets the
 * user correct text side-by-side. This engine is never instantiated in unit
 * tests (it loads native libraries).
 */
class TesseractOcrEngine(private val context: Context) : OcrEngine {

    override val id: String = ID
    override val displayName: String = "Offline OCR (Tesseract · ફ્રી · ઓફલાઇન)"

    private var tess: TessBaseAPI? = null
    private var initializedLanguage: String? = null

    @Synchronized
    override fun isAvailable(): Boolean = runCatching { ensureDataFiles(); true }.getOrDefault(false)

    @Synchronized
    override fun recognize(bitmap: Bitmap, language: String): OcrResult {
        val api = engineFor(language)
        return try {
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
            api.setVariable("preserve_interword_spaces", "1")
            api.setImage(bitmap)
            val text = api.getUTF8Text() ?: ""
            val mean = api.meanConfidence()
            val words = runCatching { collectWords(api) }.getOrDefault(emptyList())
            OcrResult(
                text = text,
                meanConfidence = if (text.isBlank()) -1 else mean.coerceIn(0, 100),
                words = words,
                engineId = id,
                isOffline = true
            )
        } catch (t: Throwable) {
            // Native init/decode failures must not crash the worker; the page
            // is marked FAILED and the user can retry.
            throw OcrEngineException("OCR engine શરૂ થઈ શક્યું નથી: ${t.message}", t)
        }
    }

    @Synchronized
    override fun close() {
        runCatching { tess?.recycle() }
        tess = null
        initializedLanguage = null
    }

    private fun engineFor(language: String): TessBaseAPI {
        ensureDataFiles()
        val current = tess
        if (current != null && initializedLanguage == language) return current
        runCatching { current?.recycle() }
        val api = TessBaseAPI()
        val ok = api.init(dataPath().absolutePath, language)
        if (!ok) {
            api.recycle()
            throw OcrEngineException("Tesseract init નિષ્ફળ (language=$language)")
        }
        tess = api
        initializedLanguage = language
        return api
    }

    private fun collectWords(api: TessBaseAPI): List<OcrWord> {
        val iterator: ResultIterator = api.getResultIterator() ?: return emptyList()
        val words = ArrayList<OcrWord>(256)
        try {
            iterator.begin()
            val level = TessBaseAPI.PageIteratorLevel.RIL_WORD
            while (!iterator.isAtBeginningOf(level)) {
                if (!iterator.next(level)) return words
            }
            while (true) {
                if (iterator.isAtBeginningOf(level)) {
                    val word = iterator.getUTF8Text(level)
                    if (!word.isNullOrBlank()) {
                        val rect = iterator.getBoundingRect(level)
                        words.add(
                            OcrWord(
                                text = word,
                                left = rect.left,
                                top = rect.top,
                                right = rect.right,
                                bottom = rect.bottom,
                                confidence = iterator.confidence(level).toInt().coerceIn(0, 100)
                            )
                        )
                    }
                }
                if (!iterator.next(level)) break
            }
        } finally {
            runCatching { iterator.delete() }
        }
        return words
    }

    private fun dataPath(): File = File(context.filesDir, "tesseract").apply { mkdirs() }

    /** Copies bundled tessdata into the private files dir (idempotent). */
    @Synchronized
    private fun ensureDataFiles() {
        val tessdata = File(dataPath(), "tessdata").apply { mkdirs() }
        for (lang in listOf("guj", "hin", "eng")) {
            val target = File(tessdata, "$lang.traineddata")
            if (target.exists() && target.length() > 0L) continue
            val assetPath = "tessdata/$lang.traineddata"
            runCatching {
                context.assets.open(assetPath).use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
            }.onFailure {
                if (target.exists()) target.delete()
                throw OcrEngineException("ભાષા ડેટા ($lang) લોડ થઈ શક્યો નહીં", it)
            }
        }
    }

    companion object {
        const val ID = "tesseract5-offline"
    }
}

class OcrEngineException(message: String, cause: Throwable? = null) : Exception(message, cause)
