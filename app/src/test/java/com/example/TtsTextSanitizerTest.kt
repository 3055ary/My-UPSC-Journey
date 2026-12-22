package com.example

import com.example.data.tts.TtsTextSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TTS text sanitizer: only real words/sentences must be spoken —
 * markers, links, emoji and symbols are stripped; matras stay intact.
 */
class TtsTextSanitizerTest {

    @Test
    fun stripsHeadingBulletAndOrderedMarkers() {
        val out = TtsTextSanitizer.sanitize(
            "# શીર્ષક\n- બુલેટ **જરૂરી**\n1. પ્રથમ મુદ્દો"
        )
        assertEquals("શીર્ષક બુલેટ જરૂરી પ્રથમ મુદ્દો", out)
        assertFalse(out.contains("#"))
        assertFalse(out.contains("**"))
    }

    @Test
    fun stripsLinksHtmlEmojiAndSymbols() {
        val out = TtsTextSanitizer.sanitize(
            "નમસ્તે 🙏 <b>મિત્રો</b> [લિંક](https://x.com) ₹500 | ટેબલ |"
        )
        assertEquals("નમસ્તે મિત્રો લિંક 500 ટેબલ", out)
        assertFalse(out.contains("http"))
        assertFalse(out.contains("₹"))
    }

    @Test
    fun keepsGujaratiHindiMatrasAndDanda() {
        val out = TtsTextSanitizer.sanitize("ગુજરાતી માત્રા ચિહ્નો वाक्य।")
        assertEquals("ગુજરાતી માત્રા ચિહ્નો वाक्य।", out)
        assertTrue(out.contains("માત્રા"))
        assertTrue(out.endsWith("।"))
    }

    @Test
    fun stripsCheckboxQuoteAndRules() {
        val out = TtsTextSanitizer.sanitize("- [x] પૂર્ણ\n> ટિપ્પણી\n---")
        assertEquals("પૂર્ણ ટિપ્પણી", out)
    }

    @Test
    fun collapsesRepeatedPunctuationAndWhitespace() {
        val out = TtsTextSanitizer.sanitize("શું છે!!!   સરળ   વાક્ય...")
        assertEquals("શું છે! સરળ વાક્ય.", out)
    }
}
