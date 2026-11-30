package com.rasaser.free.tinimax
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random
class PlaybackQueueTest {
    @Test fun nextPreviousAndEnd() {
        val q=PlaybackQueue<String>()
        q.replace(listOf("a","b","c"),"b")
        assertEquals("c",q.next())
        assertNull(q.next())
        assertEquals("b",q.previous())
    }
    @Test fun repeatModes() {
        val q=PlaybackQueue<String>()
        q.replace(listOf("a","b"),"b")
        q.cycleRepeat()
        assertEquals("a",q.next(true))
        q.cycleRepeat()
        assertEquals("a",q.next(true))
        assertEquals("b",q.next(false))
    }
    @Test fun shuffleKeepsCurrentAndRestoresOrder() {
        val q=PlaybackQueue<String>(Random(7))
        q.replace(listOf("a","b","c","d"),"c")
        q.toggleShuffle()
        assertEquals("c",q.current)
        val seen=mutableSetOf("c")
        repeat(3) { seen.add(q.next()!!) }
        assertEquals(setOf("a","b","c","d"),seen)
        val selected=q.current
        q.toggleShuffle()
        assertEquals(selected,q.current)
    }
    @Test fun emptyQueueAndDuplicates() {
        val q=PlaybackQueue<String>()
        assertNull(q.next())
        q.toggleShuffle()
        q.replace(listOf("a","a","b"),"a")
        assertEquals("b",q.next())
        assertNull(q.next())
    }
}
