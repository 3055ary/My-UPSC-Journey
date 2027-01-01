package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardLinksTest {
    @Test
    fun cardLinkRoundTrips() {
        val link = cardLink("pyq", 42L)
        assertEquals("upsc://card/pyq/42", link)
        assertEquals(CardLinkRef("pyq", 42L), parseCardLink(link))
    }

    @Test
    fun rejectsUnknownKindsAndBadIds() {
        assertNull(parseCardLink("upsc://card/unknown/3"))
        assertNull(parseCardLink("upsc://card/pyq/abc"))
        assertNull(parseCardLink("upsc://card/pyq/0"))
        assertNull(parseCardLink("https://example.com/card/pyq/3"))
    }

    @Test
    fun screenLinkRoundTrips() {
        val link = screenLink("previous_papers")
        assertEquals("upsc://screen/previous_papers", link)
        assertEquals("previous_papers", parseScreenLink(link))
        assertTrue(isInAppLink(link))
        assertNull(parseScreenLink("upsc://screen/"))
        assertNull(parseScreenLink("upsc://screen/bad key"))
    }

    @Test
    fun inAppLinksAreAcceptedAsTileLinks() {
        assertEquals("upsc://card/deck/7", normalizeWebLink("upsc://card/deck/7"))
        assertEquals("upsc://screen/library", normalizeWebLink("upsc://screen/library"))
        assertNull(normalizeWebLink("upsc://card/deck/x"))
    }
}
