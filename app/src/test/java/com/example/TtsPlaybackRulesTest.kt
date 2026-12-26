package com.example

import com.example.data.tts.TtsPlaybackRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the two rules the reading controls must obey:
 *  - a tap starts at **the word that was touched** (never snapping to the sentence start),
 *  - a fresh play continues **where it stopped**, and only "શરૂઆતથી ચાલુ" starts at the top.
 */
class TtsPlaybackRulesTest {

    private val sentence = "સંસદ એ ભારતનું સર્વોચ્ચ વિધાયક અંગ છે."

    @Test
    fun tapInsideWordStartsAtThatWord() {
        val start = sentence.indexOf("ભારતનું")
        // Tap on the third character of the word.
        assertEquals(start, TtsPlaybackRules.wordStart(sentence, start + 3))
        assertEquals("ભારતનું સર્વોચ્ચ વિધાયક અંગ છે.", TtsPlaybackRules.fromWord(sentence, start + 3))
    }

    @Test
    fun tapOnFirstWordSpeaksWholeSentence() {
        assertEquals(0, TtsPlaybackRules.wordStart(sentence, 2))
        assertEquals("", TtsPlaybackRules.fromWord(sentence, 2))
    }

    @Test
    fun tapOnSpaceStartsTheNextWord() {
        val space = sentence.indexOf(' ')
        assertEquals(space + 1, TtsPlaybackRules.wordStart(sentence, space))
    }

    @Test
    fun tapAfterPunctuationSkipsIt() {
        val text = "(ક) સંસદ"
        val word = text.indexOf("સંસદ")
        assertEquals(word, TtsPlaybackRules.wordStart(text, word + 1))
        assertEquals("સંસદ", TtsPlaybackRules.fromWord("ક, સંસદ", 2))
    }

    @Test
    fun tapOnLastWordSpeaksFromThatWord() {
        val last = sentence.indexOf("અંગ")
        assertEquals(last, TtsPlaybackRules.wordStart(sentence, last + 1))
        assertEquals("અંગ છે.", TtsPlaybackRules.fromWord(sentence, last + 1))
    }

    @Test
    fun tapOnTrailingFullStopSpeaksWholeSentence() {
        assertEquals(0, TtsPlaybackRules.wordStart(sentence, sentence.length - 1))
    }

    @Test
    fun outOfRangeOffsetsAreSafe() {
        assertEquals(0, TtsPlaybackRules.wordStart("", 5))
        assertEquals(0, TtsPlaybackRules.wordStart(sentence, -3))
        assertEquals(0, TtsPlaybackRules.wordStart(sentence, sentence.length + 40))
        assertTrue(TtsPlaybackRules.fromWord(sentence, sentence.length + 40).isEmpty())
    }

    @Test
    fun resumeUsesStoredPositionOnlyForTheSameText() {
        val hash = sentence.hashCode()
        assertEquals(2, TtsPlaybackRules.resumeIndex(sentence, hash, sentence, 2, 5))
        // Edited content must not resume into the middle of old text.
        assertEquals(0, TtsPlaybackRules.resumeIndex("બીજું લખાણ", hash, sentence, 2, 5))
        // No memory at all → from the start.
        assertEquals(0, TtsPlaybackRules.resumeIndex(sentence, null, null, 2, 5))
        // "શરૂઆતથી ચાલુ" always wins.
        assertEquals(0, TtsPlaybackRules.resumeIndex(sentence, hash, sentence, 3, 5, fromStart = true))
        // Stale indices clamp inside the current text.
        assertEquals(4, TtsPlaybackRules.resumeIndex(sentence, hash, sentence, 99, 5))
    }

    @Test
    fun longerCardTextKeepsThePositionOfTheVisibleBlock() {
        val stem = "સંસદ એ ભારતનું સર્વોચ્ચ અંગ છે."
        val card = stem + "\n(A) કાર્યપાલિકા\n(B) ન્યાયપાલિકા"
        // Stopped at sentence 0 of the stem, then the speaker reads the whole card: same place.
        assertEquals(0, TtsPlaybackRules.resumeIndex(card, stem.hashCode(), stem, 0, 6))
        // A completely unrelated text for the same key starts over.
        assertEquals(0, TtsPlaybackRules.resumeIndex(card, "છુટું".hashCode(), "છુટું", 3, 6))
    }
}
