package com.example

import com.example.data.tts.GlobalTtsManager
import com.example.ui.components.layoutSentences
import com.example.ui.components.structureDisplayText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TextSentenceLayoutTest {

    // The stored shape of the user's actual question (statements + ask-line
    // already on their own lines) — must survive rendering byte-for-byte.
    private val storedStructured = """
ગોતમબુદ્ધના જીવન વિશે નીચેના વિધાનોને ધ્યાને લો:

1. તેમના પ્રથમ ઉપદેશને 'ધમ્મચક્કપવત્તન' કહેવામાં આવે છે.
2. વૈભવી જીવન ત્યાગીને ભટકતા સંન્યાસી બનવાના તેમના કાર્યને 'મહાભિનિષ્ક્રમણ' કહેવાય છે.

ઉપર પૈકી કયું/કયાં વિધાન/વિધાનો સાચું/સાચાં છે?
""".trimIndent()

    @Test
    fun layoutSentencesKeepsLineStructureOfStoredQuestion() {
        val layout = layoutSentences(storedStructured)

        // Line structure survives (the old UI flattened this to one paragraph).
        assertTrue(layout.display.contains("લો:\n"))
        assertTrue(layout.display.contains("\n1."))
        assertTrue(layout.display.contains("\n2."))
        assertTrue(layout.display.contains("\n\nઉપર પૈકી"))

        // Display is exactly the structured text — TTS playback fed with it
        // splits into the very same sentences the screen indexes.
        assertEquals(structureDisplayText(storedStructured), layout.display)
        assertEquals(layout.sentences, GlobalTtsManager.sentencesOf(layout.display))

        // Every sentence maps back to its exact slice of the display string.
        assertEquals(layout.sentences.size, layout.ranges.size)
        layout.ranges.forEachIndexed { i, r ->
            assertEquals(layout.sentences[i], layout.display.substring(r))
        }
    }

    @Test
    fun structureDisplayTextSplitsFlatStatementsAndAskLine() {
        val flat = "ગોતમબુદ્ધના જીવન વિશે નીચેના વિધાનોને ધ્યાને લો: 1. પ્રથમ વિધાન સાચું છે. 2. બીજું વિધાન ખોટું છે. ઉપર પૈકી કયું સાચું છે?"
        val out = structureDisplayText(flat)

        assertTrue(out.contains("લો:\n1."))
        assertTrue(out.contains("\n2."))
        assertTrue(out.contains("\nઉપર પૈકી"))
        assertFalse(out.contains("લો: 1."))
        // Content is untouched — only line breaks were added.
        assertEquals(
            flat.replace(Regex("\\s"), ""),
            out.replace(Regex("\\s"), "")
        )
    }

    @Test
    fun structureDisplayTextIsIdempotentOnStructuredText() {
        val once = structureDisplayText(storedStructured)
        assertEquals(once, structureDisplayText(once))
        // Already-structured input passes through unchanged.
        assertEquals(storedStructured, once)
    }

    @Test
    fun structureDisplayTextIgnoresNumbersThatAreNotStatementMarkers() {
        val prose = "વર્ષ 1985. ના અહેવાલ મુજબ 42. કરતાં વધુ ગુણ મળ્યા. (1.5) ગુણાકાર પણ છે."
        assertEquals(prose, structureDisplayText(prose))
    }

    @Test
    fun layoutSentencesHandlesBlankAndFlatText() {
        val blank = layoutSentences("   ")
        assertTrue(blank.sentences.isEmpty())
        assertTrue(blank.ranges.isEmpty())

        val flat = layoutSentences("One line statement question. Second sentence here?")
        assertEquals(structureDisplayText("One line statement question. Second sentence here?"), flat.display)
        assertEquals(flat.sentences, GlobalTtsManager.sentencesOf(flat.display))
    }
}
