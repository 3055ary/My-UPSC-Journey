package com.example.data.firebase

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

class AppCheckFailureException(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

/**
 * Handles:
 * 1. Detecting & force-refreshing stale Firebase App Check tokens.
 * 2. Optional user-supplied Google AI Studio Gemini API key fallback stored strictly
 *    locally in MODE_PRIVATE SharedPreferences (no key is ever bundled in source control).
 */
object GeminiDirectFallbackClient {
    private const val PREFS_NAME = "ai_direct_api_prefs"
    private const val KEY_USER_GEMINI_API_KEY = "user_gemini_api_key"
    private const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta/models"

    fun getUserApiKey(context: Context?): String {
        if (context == null) return ""
        return runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_USER_GEMINI_API_KEY, "")
                ?.trim()
                .orEmpty()
        }.getOrDefault("")
    }

    fun hasUserApiKey(context: Context?): Boolean = getUserApiKey(context).isNotBlank()

    fun setUserApiKey(context: Context, apiKey: String) {
        val cleaned = apiKey.trim()
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_USER_GEMINI_API_KEY, cleaned)
            .apply()
    }

    fun isAppCheckError(throwable: Throwable?): Boolean {
        if (throwable == null) return false
        var cur: Throwable? = throwable
        var depth = 0
        while (cur != null && depth < 6) {
            val msg = cur.message.orEmpty().lowercase()
            if ("app check" in msg || "appcheck" in msg || "attestation" in msg) return true
            cur = cur.cause
            depth++
        }
        return false
    }

    suspend fun forceRefreshAppCheckToken(): Boolean {
        return try {
            val token = FirebaseAppCheck.getInstance().getAppCheckToken(true).await()
            token.token.isNotBlank()
        } catch (c: CancellationException) {
            throw c
        } catch (_: Exception) {
            false
        }
    }

    fun friendlyAppCheckMessage(): String =
        "Firebase App Check ટોકન અમાન્ય છે (સંભવતઃ Firebase Console માં App Check / reCAPTCHA અથવા release SHA-256 કન્ફિગર નથી). " +
            "ત્વરિત ચાલુ કરવા નીચે 'Gemini API Key ઉમેરો' પર ટૅપ કરીને તમારી Google AI Studio API Key સેવ કરો."

    suspend fun generateJson(
        apiKey: String,
        modelName: String,
        systemPrompt: String,
        promptText: String,
        bitmap: Bitmap? = null,
        temperature: Float = 0.1f,
        timeoutMs: Long = 120_000L
    ): Result<String> = generateContent(
        apiKey = apiKey,
        modelName = modelName,
        systemPrompt = systemPrompt,
        promptText = promptText,
        bitmaps = if (bitmap != null) listOf(bitmap) else emptyList(),
        temperature = temperature,
        maxOutputTokens = 8192,
        responseMimeType = "application/json",
        timeoutMs = timeoutMs
    )

    suspend fun generateContent(
        apiKey: String,
        modelName: String,
        systemPrompt: String,
        promptText: String,
        bitmaps: List<Bitmap> = emptyList(),
        temperature: Float = 0.1f,
        maxOutputTokens: Int = 8192,
        responseMimeType: String? = "application/json",
        timeoutMs: Long = 120_000L
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Gemini API Key ખાલી છે."))
        }
        runCatching {
            withTimeout(timeoutMs) {
                val url = URL("$GEMINI_API_BASE/$modelName:generateContent?key=$cleanKey")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20_000
                    readTimeout = timeoutMs.toInt().coerceIn(30_000, 150_000)
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }
                try {
                    val parts = JSONArray()
                    bitmaps.forEachIndexed { idx, bitmap ->
                        if (!bitmap.isRecycled) {
                            if (bitmaps.size > 1) {
                                parts.put(JSONObject().put("text", "--- PAGE ${idx + 1} OF ${bitmaps.size} ---"))
                            }
                            val b64 = encodeBitmapJpegBase64(bitmap)
                            parts.put(
                                JSONObject().put(
                                    "inline_data",
                                    JSONObject()
                                        .put("mime_type", "image/jpeg")
                                        .put("data", b64)
                                )
                            )
                        }
                    }
                    parts.put(JSONObject().put("text", promptText))

                    val genConfig = JSONObject()
                        .put("temperature", temperature.toDouble())
                        .put("maxOutputTokens", maxOutputTokens)
                    if (!responseMimeType.isNullOrBlank()) {
                        genConfig.put("responseMimeType", responseMimeType)
                    }

                    val body = JSONObject().apply {
                        if (systemPrompt.isNotBlank()) {
                            put(
                                "system_instruction",
                                JSONObject().put(
                                    "parts",
                                    JSONArray().put(JSONObject().put("text", systemPrompt))
                                )
                            )
                        }
                        put(
                            "contents",
                            JSONArray().put(JSONObject().put("role", "user").put("parts", parts))
                        )
                        put("generationConfig", genConfig)
                    }

                    conn.outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
                        writer.write(body.toString())
                        writer.flush()
                    }

                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val rawResp = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                    if (code !in 200..299) {
                        val errMsg = runCatching {
                            JSONObject(rawResp).optJSONObject("error")?.optString("message").orEmpty()
                        }.getOrDefault("").ifBlank { "HTTP $code" }
                        throw IllegalStateException("Gemini API ભૂલ ($code): $errMsg")
                    }

                    val root = JSONObject(rawResp)
                    val candidates = root.optJSONArray("candidates")
                        ?: throw IllegalStateException("Gemini API એ ખાલી પ્રતિસાદ આપ્યો.")
                    val text = candidates.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text")
                        ?.trim()
                        .orEmpty()
                    if (text.isBlank()) {
                        throw IllegalStateException("Gemini API માંથી કોઈ ટેક્સ્ટ મળ્યું નથી.")
                    }
                    text
                } finally {
                    conn.disconnect()
                }
            }
        }
    }

    private fun encodeBitmapJpegBase64(bitmap: Bitmap): String {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }
}
