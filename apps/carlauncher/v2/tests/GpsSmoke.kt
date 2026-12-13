package com.rasaser.launcher
fun main(){
    check(derivedMotionKmh(100f,3f,3f,10000L)==36f)
    check(derivedMotionKmh(5f,3f,3f,10000L)==null)
    check(derivedMotionKmh(100f,20f,3f,10000L)==null)
    check(derivedMotionKmh(100f,3f,3f,1000L)==null)
    check(derivedMotionKmh(100f,3f,3f,16000L)==null)
    check(derivedMotionKmh(Float.NaN,3f,3f,10000L)==null)
    check(derivedMotionKmh(100f,15f,15f,10000L)==null)
    check(retainPreciseFix(2000,8f,150f,false))
    check(retainPreciseFix(2000,8f,45f,true))
    check(!retainPreciseFix(2000,8f,10f,true))
    check(!retainPreciseFix(6001,8f,150f,false))
    check(!retainPreciseFix(2000,80f,150f,false))
    println("GPS motion rules: 12 assertions passed")
}
