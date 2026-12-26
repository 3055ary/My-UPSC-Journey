package com.example

import com.example.data.mains.visionScaledSize
import com.example.data.translator.detectTranslationSourceCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeAccuracyImprovementsTest {

    @Test
    fun detectorFindsDominantScript() {
        assertEquals("gu", detectTranslationSourceCode("આ પ્રશ્નનું ભાષાંતર કરો"))
        assertEquals("hi", detectTranslationSourceCode("इस प्रश्न का अनुवाद कीजिए"))
        assertEquals("en", detectTranslationSourceCode("Translate this question please"))
        assertEquals("en", detectTranslationSourceCode(""))
        assertEquals("en", detectTranslationSourceCode("12345"))
        Unit
    }

    @Test
    fun detectorPrefersDominantScriptInMixedText() {
        val mixed = "GPSC પરીક્ષા માટે આ મહત્વનો પ્રશ્ન છે અને તેને ધ્યાનથી વાંચો"
        assertEquals("gu", detectTranslationSourceCode(mixed))
        Unit
    }

    @Test
    fun visionScalingLeavesSmallBitmapsUntouched() {
        assertEquals(1200 to 1600, visionScaledSize(1200, 1600))
        assertEquals(1650 to 2200, visionScaledSize(1650, 2200))
        Unit
    }

    @Test
    fun visionScalingCapsLargeBitmapsWithinEnvelope() {
        val (w, h) = visionScaledSize(4000, 3000)
        assertTrue(w <= 1650 && h <= 2200)
        assertTrue(w > 0 && h > 0)
        // Aspect ratio preserved (4:3 -> 1650x1237 or 2200 height bound)
        assertEquals(1650, w)
        Unit
    }
}
