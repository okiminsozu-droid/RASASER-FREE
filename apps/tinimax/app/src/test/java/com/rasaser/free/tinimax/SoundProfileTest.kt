package com.rasaser.free.tinimax

import org.junit.Assert.*
import org.junit.Test

class SoundProfileTest {
    @Test fun exactBandCenters(){
        val values=FloatArray(10){it.toFloat()-5f}
        SoundProfile.FREQUENCIES.forEachIndexed{i,hz->
            assertEquals(values[i],SoundProfile.interpolate(hz,values),0.001f)
        }
    }
    @Test fun outsideBandLimits(){
        val values=FloatArray(10){it.toFloat()}
        assertEquals(0f,SoundProfile.interpolate(10f,values),0.001f)
        assertEquals(9f,SoundProfile.interpolate(40000f,values),0.001f)
    }
    @Test fun logarithmicMidpoint(){
        val values=FloatArray(10){0f}
        values[6]=10f
        assertEquals(5f,SoundProfile.interpolate(kotlin.math.sqrt(1000f*2000f),values),0.001f)
    }
    @Test fun presetsAreTenBandAndSafe(){
        assertEquals(9,SoundProfile.PRESETS.size)
        SoundProfile.PRESETS.values.forEach{values->
            assertEquals(10,values.size)
            assertTrue(values.all{it in -12f..12f})
        }
    }
}
