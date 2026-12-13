package com.rasaser.launcher

// Position-derived speed is used only if displacement clearly exceeds uncertainty.
internal fun derivedMotionKmh(distance:Float,accuracy1:Float,accuracy2:Float,elapsedMs:Long):Float? {
    if(elapsedMs !in 5000L..15000L || !distance.isFinite() || !accuracy1.isFinite() || !accuracy2.isFinite() ||
        accuracy1 !in 0.1f..15f || accuracy2 !in 0.1f..15f)return null
    val seconds=elapsedMs/1000f
    val error=(accuracy1+accuracy2)*3.6f/seconds
    val kmh=distance*3.6f/seconds
    return kmh.takeIf {error<=5f && it-error>=7.2f && it<=200f}
}

// Keep a recent precise satellite/fused fix rather than replacing it with weaker network data.
internal fun retainPreciseFix(ageMs:Long,previousAccuracy:Float,incomingAccuracy:Float,incomingPrecise:Boolean):Boolean =
    ageMs in 0L..6000L && previousAccuracy.isFinite() && previousAccuracy in 0.1f..50f &&
        (!incomingPrecise || !incomingAccuracy.isFinite() || incomingAccuracy>maxOf(previousAccuracy*2f,25f))
