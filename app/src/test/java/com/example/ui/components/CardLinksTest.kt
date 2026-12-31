package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun cardLinkIsAcceptedAsTileLink() {
        assertEquals("upsc://card/deck/7", normalizeWebLink("upsc://card/deck/7"))
        assertNull(normalizeWebLink("upsc://card/deck/x"))
    }
}
