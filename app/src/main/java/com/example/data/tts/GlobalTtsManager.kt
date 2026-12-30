package com.example.data.tts

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class TtsStatus { UNINITIALIZED, READY, ERROR }

/**
 * The app's ONE global native TextToSpeech engine (Module 6).
 *
 * Guarantees:
 *  - single session at a time — starting a new reading always stops the old;
 *  - pause/resume/replay/stop; pause keeps the sentence position so playback
 *    continues after pause;
 *  - speech rate 0.5–2.0 applied live (affects not-yet-spoken sentences
 *    immediately, no restart of the whole content);
 *  - language selection gu-IN / hi-IN / en-IN with explicit voice-missing
 *    state so the UI can show an install prompt (no offline promises);
 *  - sentence-level highlight index exposed as a StateFlow;
 *  - long content is spoken in chunks (batches of sentences), one utterance
 *    per sentence, sequential — nothing repeats or is skipped;
 *  - init failure surfaced as [TtsStatus.ERROR]; requests made before ready
 *    are queued and played once ready.
 */
class GlobalTtsManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private var tts: TextToSpeech? = null
    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    /** Bumped on every (re)start so stale delayed enqueues are ignored. */
    private var requeueSeq = 0

    private val _status = MutableStateFlow(TtsStatus.UNINITIALIZED)
    val status: StateFlow<TtsStatus> = _status

    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused

    /** Global sentence index currently being spoken, -1 when idle. */
    private val _currentSentenceIndex = MutableStateFlow(-1)
    val currentSentenceIndex: StateFlow<Int> = _currentSentenceIndex

    private val _speed = MutableStateFlow(
        prefs.getFloat(KEY_SPEED, 1.0f).coerceIn(MIN_SPEED, MAX_SPEED)
    )
    val speed: StateFlow<Float> = _speed

    /** Selected reading language: "gu" | "hi" | "en". */
    private val _language = MutableStateFlow(
        prefs.getString(KEY_LANGUAGE, LANG_GU) ?: LANG_GU
    )
    val language: StateFlow<String> = _language

    /** True when the selected locale has no voice installed in the TTS engine. */
    private val _voiceMissing = MutableStateFlow(false)
    val voiceMissing: StateFlow<Boolean> = _voiceMissing

    /**
     * When on (default), reading stays visible outside the app via the ongoing
     * notification / media controls ([TtsReadingService]). Master switch in Settings.
     */
    private val _notificationEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_NOTIFICATION, true)
    )
    val notificationEnabled: StateFlow<Boolean> = _notificationEnabled

    /** Master switch for the outside-app reading notification system. */
    fun setNotificationEnabled(enabled: Boolean) {
        synchronized(lock) {
            _notificationEnabled.value = enabled
            prefs.edit().putBoolean(KEY_NOTIFICATION, enabled).apply()
            if (enabled) {
                updateNotificationLocked()
            } else {
                TtsReadingService.hide(appContext)
            }
        }
    }

    /** Content key of the current session (used by speaker buttons to sync). */
    private val _sessionKey = MutableStateFlow<String?>(null)
    val sessionKey: StateFlow<String?> = _sessionKey

    // session state
    private var sentences: List<String> = emptyList()
    private var nextIndex = 0
    private var pendingRead: Triple<String, String, Int>? = null
    private var utteranceSeq = 0L
    private val indexByUtterance = HashMap<String, Int>()
    private var lastFinishedIndex = -1

    /**
     * The exact text the current session was built from. A speaker button and the tappable text
     * of the same card share one content key but not always the same text (the button reads the
     * whole card, a tap reads the block that was touched), so the session must be identified by
     * key **and** text — otherwise pressing the button resumed the wrong reading.
     */
    private var sessionText: String = ""

    /** Set when a tap started reading from inside a sentence: spoken once instead of that sentence. */
    private var firstUtteranceIndex = -1
    private var firstUtteranceText: String? = null

    /** Where each content key was left off, so stopping and pressing play again continues there. */
    private data class ResumePoint(val textHash: Int, val index: Int, val text: String = "")
    private val resumePoints = LinkedHashMap<String, ResumePoint>()

    init {
        // Survive a relaunch: continue the last reading where the user stopped it.
        runCatching {
            val key = prefs.getString(KEY_RESUME_KEY, null)
            val hash = prefs.getInt(KEY_RESUME_HASH, 0)
            val index = prefs.getInt(KEY_RESUME_INDEX, 0)
            if (key != null && hash != 0) resumePoints[key] = ResumePoint(hash, index)
        }
    }

    init {
        initialize()
    }

    private fun initialize() {
        synchronized(lock) {
            if (tts != null) {
                if (_status.value != TtsStatus.ERROR) return
                // Previous init failed: shut it down and try again.
                tts?.shutdown()
                tts = null
            }
            val engine = TextToSpeech(appContext) { status ->
                synchronized(lock) {
                    if (status == TextToSpeech.SUCCESS) {
                        applyLanguageLocked()
                        applySpeedLocked()
                        _status.value = TtsStatus.READY
                        val pending = pendingRead
                        pendingRead = null
                        if (pending != null) {
                            // Play what was requested before we were ready.
                            synchronized(lock) {
                                startSessionLocked(pending.first, pending.second, pending.third)
                            }
                        }
                    } else {
                        _status.value = TtsStatus.ERROR
                    }
                }
            }
            tts = engine
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String) {
                    synchronized(lock) {
                        // Late callback from an utterance killed by pause() — ignore,
                        // otherwise the session flips back to "playing" while stopped.
                        if (_paused.value) return
                        val index = indexByUtterance[utteranceId] ?: return
                        _currentSentenceIndex.value = index
                        _speaking.value = true
                        _paused.value = false
                        rememberPositionLocked()
                        updateNotificationLocked()
                    }
                }

                override fun onDone(utteranceId: String) {
                    synchronized(lock) {
                        if (_paused.value) return
                        val index = indexByUtterance[utteranceId] ?: return
                        lastFinishedIndex = index
                        enqueueUpTo(index + 1)
                        if (lastFinishedIndex >= sentences.lastIndex && nextIndex >= sentences.size) {
                            // Finished: the next play starts a fresh reading from the top.
                            _sessionKey.value?.let { forgetPositionLocked(it) }
                            _speaking.value = false
                            _paused.value = false
                            _currentSentenceIndex.value = -1
                            _sessionKey.value = null
                            TtsReadingService.requestStop(appContext)
                        }
                    }
                }

                @Deprecated("Deprecated in API 21")
                override fun onError(utteranceId: String) {
                    handleError(utteranceId)
                }

                override fun onError(utteranceId: String, errorCode: Int) {
                    handleError(utteranceId)
                }

                private fun handleError(utteranceId: String) {
                    synchronized(lock) {
                        if (_paused.value) return
                        // Skip the broken sentence instead of repeating or stalling.
                        val index = indexByUtterance[utteranceId] ?: return
                        lastFinishedIndex = index
                        enqueueUpTo(index + 1)
                        if (lastFinishedIndex >= sentences.lastIndex && nextIndex >= sentences.size) {
                            _speaking.value = false
                            _currentSentenceIndex.value = -1
                            _sessionKey.value = null
                            TtsReadingService.requestStop(appContext)
                        }
                    }
                }
            })
        }
    }

    // ------------------------------------------------------------- public API

    /**
     * Starts (or restarts) reading [text] for content [key]. If the same key
     * is already playing this toggles pause; if paused it resumes.
     */
    fun toggle(key: String, text: String) {
        synchronized(lock) {
            if (_sessionKey.value == key && sessionText == text) {
                when {
                    _speaking.value && !_paused.value -> pauseLocked()
                    else -> resumeLocked()
                }
                return
            }
            // New content, or the same card with a different text (button vs tapped block):
            // start it, continuing from where this exact text was last stopped.
            startSessionLocked(key, text)
        }
    }

    /** Force-start reading regardless of current session. */
    fun read(key: String, text: String) {
        synchronized(lock) { startSessionLocked(key, text) }
    }

    fun pause() {
        synchronized(lock) { pauseLocked() }
    }

    fun resume() {
        synchronized(lock) { resumeLocked() }
    }

    fun stop() {
        synchronized(lock) {
            tts?.stop()
            val hadSession = _sessionKey.value != null
            rememberPositionLocked()
            clearSessionLocked()
            if (hadSession) TtsReadingService.requestStop(appContext)
        }
    }

    /**
     * Stop called from the notification's Stop action — the service shuts
     * itself down afterwards, so no stop request is sent back to it.
     */
    fun stopFromNotification() {
        synchronized(lock) {
            tts?.stop()
            rememberPositionLocked()
            clearSessionLocked()
        }
    }

    /** Replays the current session from the first sentence. */
    fun replay() {
        synchronized(lock) {
            if (_sessionKey.value == null || sentences.isEmpty()) return
            tts?.stop()
            // The one control that deliberately starts over.
            _sessionKey.value?.let { forgetPositionLocked(it) }
            indexByUtterance.clear()
            firstUtteranceIndex = -1
            firstUtteranceText = null
            nextIndex = 0
            lastFinishedIndex = -1
            _paused.value = false
            _currentSentenceIndex.value = 0
            scheduleEnqueue(0)
            _speaking.value = true
            updateNotificationLocked()
        }
    }

    /**
     * Sets playback speed 0.5–2.0. Takes effect for the current sentence's
     * successors immediately (live, mid-playback) and is persisted.
     */
    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(MIN_SPEED, MAX_SPEED)
        synchronized(lock) {
            _speed.value = clamped
            prefs.edit().putFloat(KEY_SPEED, clamped).apply()
            applySpeedLocked()
            // Live mid-playback change: some engines snapshot the rate when the
            // utterance is enqueued, so re-queue from the current sentence to
            // guarantee the new speed applies right away.
            if (_speaking.value && !_paused.value && sentences.isNotEmpty()) {
                tts?.stop()
                val resumeFrom = _currentSentenceIndex.value.coerceAtLeast(0)
                indexByUtterance.clear()
                nextIndex = resumeFrom
                lastFinishedIndex = resumeFrom - 1
                scheduleEnqueue(resumeFrom)
            }
        }
    }

    /** Selects reading language gu/hi/en; persisted. Missing voice is reported via [voiceMissing]. */
    fun setLanguage(language: String) {
        val normalized = when (language) {
            LANG_HI, LANG_EN -> language
            else -> LANG_GU
        }
        synchronized(lock) {
            _language.value = normalized
            prefs.edit().putString(KEY_LANGUAGE, normalized).apply()
            applyLanguageLocked()
            // Re-apply language to a live session by resuming from current position.
            if (_speaking.value && !_paused.value && sentences.isNotEmpty()) {
                tts?.stop()
                val resumeFrom = (_currentSentenceIndex.value).coerceAtLeast(0)
                indexByUtterance.clear()
                nextIndex = resumeFrom
                lastFinishedIndex = resumeFrom - 1
                scheduleEnqueue(resumeFrom)
            }
        }
    }

    /** Intent that opens the TTS engine's voice-data install screen. */
    fun installVoiceIntent(): Intent =
        Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)

    /** Stops reading when the app no longer wants it (nav away from speaker host). */
    fun stopIf(key: String) {
        synchronized(lock) {
            if (_sessionKey.value == key) {
                tts?.stop()
                rememberPositionLocked()
                clearSessionLocked()
            }
        }
    }

    fun release() {
        synchronized(lock) {
            tts?.stop()
            tts?.shutdown()
            tts = null
            clearSessionLocked()
            _status.value = TtsStatus.UNINITIALIZED
        }
    }

    // -------------------------------------------------------------- internals

    private fun startSessionLocked(
        key: String,
        text: String,
        startIndex: Int = -1,
        wordOffsetInSentence: Int = -1
    ) {
        if (_status.value != TtsStatus.READY) {
            pendingRead = Triple(key, text, if (startIndex >= 0) startIndex else 0)
            initialize() // retry init if it failed earlier
            return
        }
        tts?.stop()
        indexByUtterance.clear()
        firstUtteranceIndex = -1
        firstUtteranceText = null
        // Split the RAW text first (same split the UI taps/highlights use), then
        // sanitize each sentence for speech — sanitizing the whole text first
        // collapses newlines and shifts sentence indices, so taps/highlights
        // landed on the wrong sentence.
        val rawSentences = splitSentences(text)
        sentences = rawSentences.map { TtsTextSanitizer.sanitize(it) }
        if (sentences.isEmpty()) return
        val from = if (startIndex >= 0) {
            startIndex.coerceIn(0, sentences.lastIndex)
        } else {
            // No explicit point (speaker button): continue where this exact text was left off.
            val remembered = resumePoints[key]
            TtsPlaybackRules.resumeIndex(
                text = text,
                rememberedHash = remembered?.textHash,
                rememberedText = remembered?.text,
                rememberedIndex = remembered?.index ?: 0,
                sentenceCount = sentences.size
            )
        }
        if (wordOffsetInSentence > 0 && from in rawSentences.indices) {
            // A tap inside a sentence starts at that exact word, not at the sentence start.
            val tail = TtsPlaybackRules.fromWord(rawSentences[from], wordOffsetInSentence)
            val spokenTail = TtsTextSanitizer.sanitize(tail)
            if (spokenTail.isNotBlank()) {
                firstUtteranceIndex = from
                firstUtteranceText = spokenTail
            }
        }
        sessionText = text
        nextIndex = from
        lastFinishedIndex = from - 1
        _sessionKey.value = key
        _currentSentenceIndex.value = from
        _paused.value = false
        _speaking.value = true
        rememberPositionLocked()
        scheduleEnqueue(from)
        updateNotificationLocked()
    }

    /**
     * Starts (or restarts) reading [text] for [key] **from sentence
     * [sentenceIndex]** — used by tap-to-read so touching a line begins there.
     */
    fun readFrom(key: String, text: String, sentenceIndex: Int) {
        synchronized(lock) { startSessionLocked(key, text, sentenceIndex) }
    }

    /**
     * Tap-to-read: starts speaking at the **word** the finger landed on.
     * [offsetInSentence] is the tapped character offset inside sentence [sentenceIndex].
     */
    fun readFromWord(key: String, text: String, sentenceIndex: Int, offsetInSentence: Int) {
        synchronized(lock) { startSessionLocked(key, text, sentenceIndex, offsetInSentence) }
    }

    /** Shows/refreshes the outside-app reading notification (settings-gated). */
    private fun updateNotificationLocked() {
        if (!_notificationEnabled.value) return
        if (_sessionKey.value == null || sentences.isEmpty()) return
        val index = _currentSentenceIndex.value.coerceAtLeast(0)
        val title = TtsTextSanitizer.sanitize(sentences.first()).take(70)
        val position = "વાક્ય ${index + 1}/${sentences.size} • ${_speed.value}×"
        TtsReadingService.show(appContext, title, position, _paused.value)
    }

    private fun pauseLocked() {
        if (!_speaking.value || _paused.value) return
        tts?.stop()
        rememberPositionLocked()
        _paused.value = true
        _speaking.value = false
        // Keep _currentSentenceIndex so resume continues from the same sentence.
        updateNotificationLocked()
    }

    private fun resumeLocked() {
        if (_sessionKey.value == null || sentences.isEmpty()) return
        // Nothing to do while it is actively speaking; otherwise (paused, or stopped mid-way)
        // continue from the sentence where it stopped.
        if (_speaking.value && !_paused.value) return
        // Flush anything the engine still holds, then continue from the exact
        // sentence where reading was paused.
        tts?.stop()
        val from = _currentSentenceIndex.value.coerceAtLeast(0)
        indexByUtterance.clear()
        firstUtteranceIndex = -1
        firstUtteranceText = null
        nextIndex = from
        lastFinishedIndex = from - 1
        _paused.value = false
        _speaking.value = true
        rememberPositionLocked()
        scheduleEnqueue(from)
        updateNotificationLocked()
    }

    /**
     * Enqueues after a short delay. Google's engine can swallow speak() calls
     * issued immediately after stop() (resume/readFrom used to silently start
     * nothing); posting lets the stop flush land first. [requeueSeq] drops
     * stale posts when another start/resume/stop happens within the delay.
     */
    private fun scheduleEnqueue(from: Int) {
        val seq = ++requeueSeq
        mainHandler.postDelayed({
            synchronized(lock) {
                if (seq != requeueSeq) return@synchronized
                if (_sessionKey.value == null || sentences.isEmpty()) return@synchronized
                if (_paused.value) return@synchronized
                if (indexByUtterance.isNotEmpty()) return@synchronized
                enqueueUpTo(from)
            }
        }, 80L)
    }

    /**
     * Enqueues the next batch of sentences (chunked long-content support).
     * QUEUE_ADD keeps existing utterances; one utterance per sentence gives
     * exact sentence highlighting and sequential order (no skip/repeat).
     */
    private fun enqueueUpTo(from: Int) {
        val engine = tts ?: return
        if (_status.value != TtsStatus.READY) return
        if (from > nextIndex) nextIndex = from
        val batchEnd = minOf(nextIndex + BATCH_SIZE, sentences.size)
        var index = nextIndex
        while (index < batchEnd) {
            val id = "utt_${utteranceSeq++}"
            indexByUtterance[id] = index
            engine.setSpeechRate(_speed.value)
            val spoken = if (index == firstUtteranceIndex) {
                val tail = firstUtteranceText
                // Only the first utterance of a tap-started session is trimmed to the word.
                firstUtteranceIndex = -1
                firstUtteranceText = null
                tail?.takeIf { it.isNotBlank() } ?: sentences[index]
            } else {
                sentences[index]
            }
            engine.speak(
                spoken,
                TextToSpeech.QUEUE_ADD,
                null,
                id
            )
            index++
        }
        nextIndex = index
    }

    /**
     * Remembers "this text was stopped at sentence N" so the next press of the speaker button
     * continues there. Persisted (one entry) so even a relaunch resumes.
     */
    private fun rememberPositionLocked() {
        val key = _sessionKey.value ?: return
        if (sessionText.isEmpty() || sentences.isEmpty()) return
        val index = _currentSentenceIndex.value.takeIf { it >= 0 } ?: lastFinishedIndex
        if (index < 0) return
        val point = ResumePoint(
            textHash = sessionText.hashCode(),
            index = index.coerceAtMost(sentences.lastIndex),
            text = sessionText
        )
        resumePoints.remove(key)
        resumePoints[key] = point
        while (resumePoints.size > MAX_RESUME_POINTS) {
            val oldest = resumePoints.keys.firstOrNull() ?: break
            resumePoints.remove(oldest)
        }
        runCatching {
            prefs.edit()
                .putString(KEY_RESUME_KEY, key)
                .putInt(KEY_RESUME_HASH, point.textHash)
                .putInt(KEY_RESUME_INDEX, point.index)
                .apply()
        }
    }

    private fun forgetPositionLocked(key: String) {
        resumePoints.remove(key)
        runCatching {
            if (prefs.getString(KEY_RESUME_KEY, null) == key) {
                prefs.edit()
                    .remove(KEY_RESUME_KEY)
                    .remove(KEY_RESUME_HASH)
                    .remove(KEY_RESUME_INDEX)
                    .apply()
            }
        }
    }

    private fun clearSessionLocked() {
        requeueSeq++
        firstUtteranceIndex = -1
        firstUtteranceText = null
        sessionText = ""
        sentences = emptyList()
        nextIndex = 0
        lastFinishedIndex = -1
        indexByUtterance.clear()
        pendingRead = null
        _sessionKey.value = null
        _currentSentenceIndex.value = -1
        _speaking.value = false
        _paused.value = false
    }

    private fun applySpeedLocked() {
        tts?.setSpeechRate(_speed.value)
    }

    private fun applyLanguageLocked() {
        val engine = tts ?: return
        val locale = localeFor(_language.value)
        engine.language = locale
        // Pick an installed voice for the locale. When the device is online the
        // natural neural (network) voice — the "AI"-sounding one, e.g. Google's
        // ગુજરાતી voice — is preferred; offline falls back to a local voice.
        val voices = engine.voices
        if (voices != null) {
            val candidates = voices.filter { it.locale.language == locale.language }
            val online = candidates.filter { it.isNetworkConnectionRequired }
            val offline = candidates.filterNot { it.isNetworkConnectionRequired }
            val chosen = if (isNetworkAvailable()) {
                (online + offline).firstOrNull()
            } else {
                (offline + online).firstOrNull()
            }
            if (chosen != null) {
                engine.voice = chosen
                _voiceMissing.value = false
            } else {
                _voiceMissing.value = true
            }
        } else {
            val result = engine.setLanguage(locale)
            _voiceMissing.value = result == TextToSpeech.LANG_MISSING_DATA ||
                result == TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    private fun localeFor(language: String): Locale = when (language) {
        LANG_HI -> Locale("hi", "IN")
        LANG_EN -> Locale("en", "IN")
        else -> Locale("gu", "IN")
    }

    private fun isNetworkAvailable(): Boolean = try {
        @Suppress("DEPRECATION")
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        cm?.activeNetwork != null || cm?.allNetworkInfo?.any { it.isConnected == true } == true
    } catch (e: Exception) {
        false
    }

    private fun splitSentences(text: String): List<String> = sentencesOf(text)

    companion object {
        const val LANG_GU = "gu"
        const val LANG_HI = "hi"
        const val LANG_EN = "en"
        const val MIN_SPEED = 0.5f
        const val MAX_SPEED = 2.0f
        private const val PREFS_NAME = "global_tts"
        private const val KEY_SPEED = "speed"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_NOTIFICATION = "notification_enabled"
        private const val KEY_RESUME_KEY = "resume_key"
        private const val KEY_RESUME_HASH = "resume_text_hash"
        private const val KEY_RESUME_INDEX = "resume_index"
        private const val MAX_RESUME_POINTS = 24
        private const val BATCH_SIZE = 40

        /**
         * Sentence split that keeps Gujarati/Hindi danda (।॥) and Latin
         * terminal punctuation — shared with the UI sentence highlight.
         */
        private val TRAILING_BLANK_BEFORE_NEWLINE = Regex("[ \\t]+\\n")
        private val SENTENCE_BOUNDARY = Regex("(?<=[.!?।॥])\\s+")

        fun sentencesOf(text: String): List<String> {
            val normalized = text.replace(TRAILING_BLANK_BEFORE_NEWLINE, "\n").trim()
            if (normalized.isEmpty()) return emptyList()
            return normalized
                .split(SENTENCE_BOUNDARY)
                .flatMap { chunk ->
                    // Hard-split on newlines too so PDF/notebook text stays chunky.
                    chunk.split("\n").map { it.trim() }
                }
                .filter { it.isNotEmpty() }
        }
    }
}
