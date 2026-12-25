package com.example

import com.example.data.pyqimport.QuestionSourceExtractor
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pins [QuestionSourceExtractor]'s written-source detection.
 *
 * A source is only returned when the question text/explanation actually
 * cites one — via an explicit marker ("Source: …", "સ્રોત: …") or a bare
 * publication citation ("NCERT 11th Class", "BOOK …"). A publication/
 * organisation name that merely appears inside the question's own topic
 * (e.g. "IUCN" in an environment question) must NOT be stamped as a source.
 */
class QuestionSourceExtractorTest {

    @Test
    fun explicitEnglishMarkerIsDetected() {
        val q = "Which of the following is correct?"
        val ex = "Source: NCERT 12th MACRO ECONOMY"
        assertEquals("NCERT 12th MACRO ECONOMY", QuestionSourceExtractor.extractSource(q, ex))
    }

    @Test
    fun explicitIndicMarkerIsDetected() {
        val q = "આ પ્રશ્નનો જવાબ આપો"
        val ex = "સ્રોત: ભારતનો ઇતિહાસ"
        assertEquals("ભારતનો ઇતિહાસ", QuestionSourceExtractor.extractSource(q, ex))
    }

    @Test
    fun barePublicationCitationIsDetected() {
        val q = "This question is based on the following passage."
        val ex = "Taken from NCERT 11th Class, Chapter 3."
        assertEquals("NCERT 11th Class, Chapter 3", QuestionSourceExtractor.extractSource(q, ex))
    }

    @Test
    fun iucnInQuestionTopicIsNotASource() {
        // IUCN is an organisation name that appears inside the question's own
        // topic — it is not a source citation and must not produce a label.
        val q = "ભારતમાં નીચેનામાંથી કઈ પ્રજાતિને IUCN ગ્રીન પ્રજાતિના દરજ્જામાં સમાવિષ્ટ કરવામાં આવી છે?"
        assertEquals("", QuestionSourceExtractor.extractSource(q, ""))
    }

    @Test
    fun questionWithNoCitationHasNoSource() {
        val q = "ભારતની સ્વાતંત્ર્ય સંઘર્ષ કાળની ઘટના કઈ હતી?"
        val ex = "૧૯૪૨ માં ભારત અંગ્રેજોની ગાદી છોડી દીધી હતી."
        assertEquals("", QuestionSourceExtractor.extractSource(q, ex))
    }

    @Test
    fun markerInQuestionTextAlsoDetected() {
        val q = "Resources - Encyclopedia Britannica, 2024 edition"
        assertEquals("Encyclopedia Britannica, 2024 edition", QuestionSourceExtractor.extractSource(q, ""))
    }
}
