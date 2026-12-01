package com.rasaser.free.tinimax
import org.junit.Assert.*
import org.junit.Test

class MediaFilesTest {
    @Test fun filenames(){
        assertTrue(MediaFiles.safeName("Türkçe müzik 01.mp3"))
        listOf("",".","..","a/b","a\\b","a\n.mp4","x".repeat(241)).forEach{assertFalse(MediaFiles.safeName(it))}
    }
    @Test fun replaceQueueReference(){
        val q=PlaybackQueue<String>()
        q.replace(listOf("a","b","c"),"b")
        q.replaceReference("b","new")
        assertEquals("new",q.current)
        assertEquals("c",q.next())
        q.replaceReference("new",null)
        assertEquals("a",q.previous())
    }
}
