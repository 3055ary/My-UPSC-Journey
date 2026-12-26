package com.example.data.tts

/**
 * Pure playback rules shared by the manager and the tap-to-read UI.
 *
 * Kept free of Android types so the "start exactly where the finger landed" and "resume where it
 * stopped" behaviour can be pinned by tests.
 */
object TtsPlaybackRules {

    /** Characters that are never the first thing to speak when a tap lands on/next to them. */
    private const val LEADING_SKIP = "\"'“”‘’«»()[]{}<>—–-•·,;:.!?।॥/*#|"

    /**
     * Index of the word that a tap at [offsetInSentence] belongs to.
     *
     * Tapping the middle of "સંસદ" must start at the beginning of "સંસદ" (not at the start of the
     * sentence and not mid-word), and tapping on the space between two words starts the following
     * word. Returns 0 when the whole sentence should be spoken.
     */
    fun wordStart(sentence: String, offsetInSentence: Int): Int {
        if (sentence.isEmpty() || offsetInSentence <= 0) return 0
        val last = sentence.length - 1
        var pos = offsetInSentence.coerceAtMost(last)
        if (sentence[pos].isWhitespace() || sentence[pos] in LEADING_SKIP) {
            // Finger on a space/punctuation: speak the word that follows it.
            while (pos <= last && (sentence[pos].isWhitespace() || sentence[pos] in LEADING_SKIP)) pos++
            return if (pos > last) 0 else pos
        }
        // Finger inside a word: back up to its first character.
        while (pos > 0 && !sentence[pos - 1].isWhitespace()) pos--
        while (pos <= last && sentence[pos] in LEADING_SKIP) pos++
        return if (pos > last) 0 else pos
    }

    /**
     * The text to speak for a tap at [offsetInSentence]: the tail of the sentence from that word
     * on. Empty when the tap is at the beginning (speak the whole sentence).
     */
    fun fromWord(sentence: String, offsetInSentence: Int): String {
        val start = wordStart(sentence, offsetInSentence)
        return if (start <= 0 || start >= sentence.length) "" else sentence.substring(start)
    }

    /**
     * Where a fresh reading of [text] should start.
     *
     * [rememberedIndex] is the sentence this content key was stopped at. It is trusted only when
     * the remembered text is the *same reading* as [text] — identical, or one is the visible part
     * of the other (the PYQ card reads "question + options + explanation" while the tappable stem
     * shows only the question, and both must share one position). Edited content never resumes
     * into the middle of old text, and "શરૂઆતથી ચાલુ" ([fromStart]) always starts at the top.
     */
    fun resumeIndex(
        text: String,
        rememberedHash: Int?,
        rememberedText: String?,
        rememberedIndex: Int,
        sentenceCount: Int,
        fromStart: Boolean = false
    ): Int {
        if (sentenceCount <= 0 || fromStart) return 0
        val lastIndex = sentenceCount - 1
        val sameReading = rememberedHash != null && rememberedHash == text.hashCode()
        val overlap = !rememberedText.isNullOrEmpty() &&
            (text.startsWith(rememberedText) || rememberedText.startsWith(text))
        if (!sameReading && !overlap) return 0
        return rememberedIndex.coerceIn(0, lastIndex)
    }
}
