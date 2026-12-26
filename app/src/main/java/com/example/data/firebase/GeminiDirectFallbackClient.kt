package com.example.data.firebase

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

class AppCheckFailureException(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

class GeminiApiHttpException(
    val statusCode: Int,
    val rawMessage: String,
    displayMessage: String = "Gemini API ભૂલ ($statusCode): $rawMessage"
) : IllegalStateException(displayMessage)

data class DirectApiResult(
    val text: String,
    val modelUsed: String
)

/**
 * Handles:
 * 1. Detecting & force-refreshing stale Firebase App Check tokens.
 * 2. Optional user-supplied Google AI Studio Gemini API key fallback stored strictly
 *    locally in MODE_PRIVATE SharedPreferences (no key is ever bundled in source control).
 * 3. Resilient multi-model failover with backoff when a Gemini model returns 503/429/404.
 */
object GeminiDirectFallbackClient {
    private const val PREFS_NAME = "ai_direct_api_prefs"
    private const val KEY_USER_GEMINI_API_KEY = "user_gemini_api_key"
    private const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta/models"

    /**
     * Verified Google AI Studio production multimodal models ordered by quality/speed/free-tier priority.
     * Distinct serving pools survive single-model 503 "high demand" spikes.
     */
    val DEFAULT_FALLBACK_MODELS: List<String> = listOf(
        "gemini-4-hydrogen",
        "gemini-3.5-flash-lite",
        "gemini-3.8-flash",
        "gemini-3.6-flash",
        "gemini-3.1-flash-lite",
        "gemini-2.5-flash-lite"
    )

    private const val COOLDOWN_404_MS = 10L * 60_000L
    private const val COOLDOWN_429_MS = 90_000L
    private const val COOLDOWN_TRANSIENT_MS = 45_000L

    private val modelCooldownUntilMs = ConcurrentHashMap<String, Long>()
    @Volatile
    private var lastHealthyModel: String? = null

    fun resetModelHealthForTesting() {
        modelCooldownUntilMs.clear()
        lastHealthyModel = null
    }

    fun recordModelSuccess(modelName: String) {
        if (modelName.isBlank()) return
        modelCooldownUntilMs.remove(modelName)
        lastHealthyModel = modelName
    }

    fun recordModelFailure(modelName: String, statusCode: Int? = null, message: String = "", nowMs: Long = System.currentTimeMillis()) {
        if (modelName.isBlank()) return
        val lower = message.lowercase()
        val cooldown = when {
            statusCode == 404 || "not found" in lower -> COOLDOWN_404_MS
            statusCode == 429 || "rate limit" in lower || "quota" in lower -> COOLDOWN_429_MS
            statusCode != null && isTransientHttpStatus(statusCode) -> COOLDOWN_TRANSIENT_MS
            "timeout" in lower || "high demand" in lower || "overloaded" in lower || "unavailable" in lower -> COOLDOWN_TRANSIENT_MS
            else -> return
        }
        modelCooldownUntilMs[modelName] = nowMs + cooldown
        if (lastHealthyModel == modelName) {
            lastHealthyModel = null
        }
    }

    /**
     * Orders candidate models so:
     * 1. The most recently healthy model runs first (zero wasted dead-model timeouts across multi-page PDFs).
     * 2. Models NOT in cooldown run before models currently in cooldown.
     * 3. Models still in cooldown stay at the tail (sorted by earliest expiry) as a last resort.
     */
    fun orderModelsWithHealth(models: List<String>, nowMs: Long = System.currentTimeMillis()): List<String> {
        val unique = models.distinct().ifEmpty { DEFAULT_FALLBACK_MODELS }
        val healthy = mutableListOf<String>()
        val cooling = mutableListOf<Pair<String, Long>>()
        for (m in unique) {
            val until = modelCooldownUntilMs[m] ?: 0L
            if (until > nowMs) cooling.add(m to until) else healthy.add(m)
        }
        val sticky = lastHealthyModel
        if (sticky != null && sticky in healthy && healthy.firstOrNull() != sticky) {
            healthy.remove(sticky)
            healthy.add(0, sticky)
        }
        cooling.sortBy { it.second }
        return healthy + cooling.map { it.first }
    }

    /**
     * Strips markdown code fences (```json ... ```) and extracts the outer JSON object {...}
     * safely so JSONObject(...) never crashes on fenced or slightly padded AI responses.
     */
    fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
        val unfenced = if (trimmed.startsWith("```")) {
            trimmed
                .removePrefix("```json")
                .removePrefix("```JSON")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
        } else {
            trimmed
        }
        val start = unfenced.indexOf('{')
        val end = unfenced.lastIndexOf('}')
        return if (start >= 0 && end > start) unfenced.substring(start, end + 1) else unfenced
    }

    fun isTransientHttpStatus(code: Int): Boolean =
        code == 429 || code == 500 || code == 502 || code == 503 || code == 504

    fun isFatalKeyHttpError(code: Int, message: String): Boolean {
        if (code == 401 || code == 403) return true
        if (code == 400) {
            val lower = message.lowercase()
            return "api key" in lower || "api_key" in lower || "invalid key" in lower || "key expired" in lower
        }
        return false
    }

    fun shouldOmitSamplingTemperature(modelName: String): Boolean {
        val m = modelName.lowercase()
        return m.startsWith("gemini-4") ||
            m.startsWith("gemini-3.8") ||
            m.startsWith("gemini-3.6") ||
            m.startsWith("gemini-3.5")
    }

    fun formatDirectApiErrorMessage(lastError: Throwable?, triedModelsCount: Int): String {
        val http = lastError as? GeminiApiHttpException
        if (http != null) {
            val lower = http.rawMessage.lowercase()
            return when {
                http.statusCode == 503 || "high demand" in lower || "overloaded" in lower || "unavailable" in lower ->
                    "Google Gemini સર્વર અત્યારે અત્યંત વ્યસ્ત છે (503 High Demand). અમે $triedModelsCount અલગ AI મોડેલથી પ્રયાસ કર્યો — કૃપા કરીને 15–30 સેકન્ડ પછી ફરી પ્રયાસ કરો."
                http.statusCode == 429 || "quota" in lower || "rate limit" in lower ->
                    "Google Gemini API ની મર્યાદા (429 Rate Limit) અત્યારે પૂરી થઈ છે. કૃપા કરીને થોડી વાર પછી ફરી પ્રયાસ કરો અથવા બીજી API Key વાપરો."
                isFatalKeyHttpError(http.statusCode, http.rawMessage) ->
                    "તમારી Gemini API Key અમાન્ય અથવા પ્રતિબંધિત છે (${http.statusCode}). કૃપા કરીને ઉપરના 🔑 આઇકનથી Google AI Studio ની સાચી Key ફરી સેવ કરો."
                else -> http.message ?: "Gemini API ભૂલ (${http.statusCode})"
            }
        }
        return lastError?.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "Gemini API કૉલ નિષ્ફળ ગયો."
    }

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
            .commit()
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

    suspend fun generateContentWithFallback(
        apiKey: String,
        systemPrompt: String,
        promptText: String,
        bitmaps: List<Bitmap> = emptyList(),
        models: List<String> = DEFAULT_FALLBACK_MODELS,
        temperature: Float = 0.1f,
        maxOutputTokens: Int = 8192,
        responseMimeType: String? = "application/json",
        timeoutMs: Long = 70_000L,
        onStatusProgress: (String) -> Unit = {}
    ): Result<DirectApiResult> = executeModelFallback(
        models = models,
        retryDelayMs = 1_500L,
        onStatusProgress = onStatusProgress
    ) { modelName ->
        generateContent(
            apiKey = apiKey,
            modelName = modelName,
            systemPrompt = systemPrompt,
            promptText = promptText,
            bitmaps = bitmaps,
            temperature = temperature,
            maxOutputTokens = maxOutputTokens,
            responseMimeType = responseMimeType,
            timeoutMs = timeoutMs
        )
    }

    internal suspend fun executeModelFallback(
        models: List<String> = DEFAULT_FALLBACK_MODELS,
        retryDelayMs: Long = 1_500L,
        onStatusProgress: (String) -> Unit = {},
        invoke: suspend (modelName: String) -> Result<String>
    ): Result<DirectApiResult> {
        val uniqueModels = orderModelsWithHealth(models)
        var lastError: Throwable? = null
        val transientCandidates = mutableListOf<String>()
        var triedCount = 0

        // Round 1: fail over fast across distinct model serving pools (healthy model first).
        for ((idx, modelName) in uniqueModels.withIndex()) {
            triedCount++
            val res = try {
                invoke(modelName)
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                Result.failure(t)
            }
            if (res.isSuccess) {
                recordModelSuccess(modelName)
                return Result.success(DirectApiResult(text = res.getOrThrow(), modelUsed = modelName))
            }
            val err = res.exceptionOrNull()
            lastError = err
            if (err is GeminiApiHttpException) {
                if (isFatalKeyHttpError(err.statusCode, err.rawMessage)) {
                    return Result.failure(
                        IllegalStateException(formatDirectApiErrorMessage(err, triedCount), err)
                    )
                }
                recordModelFailure(modelName, err.statusCode, err.rawMessage)
                if (err.statusCode == 404) {
                    continue
                }
                if (isTransientHttpStatus(err.statusCode)) {
                    transientCandidates.add(modelName)
                    val nextModel = uniqueModels.getOrNull(idx + 1)
                    if (nextModel != null) {
                        onStatusProgress("મોડેલ $modelName વ્યસ્ત છે (${err.statusCode}) — $nextModel થી પ્રયાસ ચાલુ...")
                    }
                    continue
                }
            }
            // Treat timeouts / transient errors as eligible for failover
            val lower = err?.message.orEmpty().lowercase()
            if ("timeout" in lower || "high demand" in lower || "unavailable" in lower || "overloaded" in lower) {
                recordModelFailure(modelName, message = lower)
                transientCandidates.add(modelName)
            }
        }

        // Round 2: brief backoff retry on top transient models if every pool spiked at once.
        val retryTargets = transientCandidates.take(3)
        if (retryTargets.isNotEmpty() && retryDelayMs > 0L) {
            onStatusProgress("બધા મોડેલ વ્યસ્ત છે — થોડી સેકન્ડમાં ફરી પ્રયાસ થઈ રહ્યો છે...")
            delay(retryDelayMs)
            for (modelName in retryTargets) {
                val res = try {
                    invoke(modelName)
                } catch (c: CancellationException) {
                    throw c
                } catch (t: Throwable) {
                    Result.failure(t)
                }
                if (res.isSuccess) {
                    recordModelSuccess(modelName)
                    return Result.success(DirectApiResult(text = res.getOrThrow(), modelUsed = modelName))
                }
                val err = res.exceptionOrNull()
                lastError = err
                if (err is GeminiApiHttpException && isFatalKeyHttpError(err.statusCode, err.rawMessage)) {
                    return Result.failure(
                        IllegalStateException(formatDirectApiErrorMessage(err, triedCount), err)
                    )
                }
            }
        }

        return Result.failure(
            IllegalStateException(formatDirectApiErrorMessage(lastError, triedCount), lastError)
        )
    }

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
                    connectTimeout = 12_000
                    readTimeout = timeoutMs.toInt().coerceIn(25_000, 95_000)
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
                        .put("maxOutputTokens", maxOutputTokens)
                    if (!shouldOmitSamplingTemperature(modelName)) {
                        genConfig.put("temperature", temperature.toDouble())
                    }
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
                        throw GeminiApiHttpException(statusCode = code, rawMessage = errMsg)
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
