package com.rasaser.free.basirtv

import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    @Test fun turkishSearchNormalizesCharacters() {
        assertTrue(searchMatches("istanbul spor", "İstanbul SPOR TV"))
        assertTrue(searchMatches("cocuk muzik", "Çocuk Müzik"))
        assertTrue(searchMatches("isik", "Işık"))
        assertFalse(searchMatches("haber", "Müzik TV"))
    }
    @Test fun guideReturnsCurrentAndNextProgramme() {
        val first=Programme("a","Morning",100,200)
        val second=Programme("a","News",200,300)
        val guide=ProgrammeGuide(mapOf("a" to listOf(first,second)))
        assertEquals(first,guide.now("a",150))
        assertEquals(second,guide.next("a",150))
        assertEquals(second,guide.now("a",200))
        assertNull(guide.now("a",300))
        assertNull(guide.now("b",150))
        assertEquals(listOf(second),guide.upcoming("a",200))
    }
    @Test fun countryFlagEncoding() {
        assertEquals("🇹🇷",CatalogParser.flag("TR"))
        assertEquals("🇯🇵",CatalogParser.flag("JP"))
        assertEquals("🌐",CatalogParser.flag("ALL"))
    }
}
