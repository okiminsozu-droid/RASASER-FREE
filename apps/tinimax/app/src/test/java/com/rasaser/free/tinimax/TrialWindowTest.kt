package com.rasaser.free.tinimax

import org.junit.Test
import org.junit.Assert.assertEquals

class TrialWindowTest {
    private val start=1_800_000_000_000L
    @Test fun exactBoundary(){
        assertEquals(15,TrialWindow.daysLeft(start,start))
        assertEquals(14,TrialWindow.daysLeft(start,start+TrialWindow.DAY_MS))
        assertEquals(1,TrialWindow.daysLeft(start,start+TrialWindow.DURATION_MS-1))
        assertEquals(0,TrialWindow.daysLeft(start,start+TrialWindow.DURATION_MS))
        assertEquals(0,TrialWindow.daysLeft(start,start+TrialWindow.DURATION_MS+1))
    }
    @Test fun invalidTime(){
        assertEquals(0,TrialWindow.daysLeft(start,start-1))
        assertEquals(0,TrialWindow.daysLeft(0,start))
    }
}
