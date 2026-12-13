package com.rasaser.launcher
fun main(){
    check(derivedMotionKmh(100f,3f,3f,10000L)==36f)
    check(derivedMotionKmh(5f,3f,3f,10000L)==null)
    check(derivedMotionKmh(100f,20f,3f,10000L)==null)
    check(derivedMotionKmh(100f,3f,3f,1000L)==null)
    check(derivedMotionKmh(100f,3f,3f,16000L)==null)
    check(derivedMotionKmh(Float.NaN,3f,3f,10000L)==null)
    check(derivedMotionKmh(100f,15f,15f,10000L)==null)
    println("GPS motion rules: 7 assertions passed")
}
