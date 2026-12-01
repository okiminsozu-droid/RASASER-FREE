package com.rasaser.free.tinimax
import org.junit.Assert.*
import org.junit.Test
import java.nio.charset.Charset

class SubtitleFilesTest {
    @Test fun matchingLocalFiles(){
        assertTrue(SubtitleFiles.matches("Film.MKV","film.srt"))
        assertTrue(SubtitleFiles.matches("Film.MKV","Film.tr.ass"))
        assertTrue(SubtitleFiles.matches("Film.MKV","Film.en.VTT"))
        assertFalse(SubtitleFiles.matches("Film.MKV","Film2.srt"))
        assertFalse(SubtitleFiles.matches("Film.MKV","Film.mp4"))
    }
    @Test fun turkishUtf8AndLegacy(){
        val text="İstanbul, çığ, öğüt, şükür"
        assertEquals(text,SubtitleFiles.decode(text.toByteArray(Charsets.UTF_8)))
        assertEquals(text,SubtitleFiles.decode(text.toByteArray(Charset.forName("windows-1254"))))
        assertEquals(text,SubtitleFiles.decode(text.toByteArray(Charsets.UTF_16)))
    }
}
