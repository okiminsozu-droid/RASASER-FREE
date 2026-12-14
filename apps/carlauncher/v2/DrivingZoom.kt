package com.rasaser.launcher

// Speed-adaptive zoom with hysteresis, no dependency on network or GPS provider type.
internal fun drivingZoom(kmh:Float,previous:Double):Double {
    if(!kmh.isFinite() || kmh<0f)return previous
    val target=when{kmh<15f->18.0;kmh<45f->17.0;kmh<85f->16.0;else->15.0}
    val boundaries=when(previous){18.0->15f;17.0->if(target>previous)15f else 45f;16.0->if(target>previous)45f else 85f;15.0->85f;else->-100f}
    return if(kotlin.math.abs(target-previous)==1.0 && kotlin.math.abs(kmh-boundaries)<5f)previous else target
}
