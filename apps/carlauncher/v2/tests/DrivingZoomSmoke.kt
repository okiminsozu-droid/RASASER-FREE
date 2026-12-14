package com.rasaser.launcher
fun main(){
    check(drivingZoom(0f,17.0)==18.0)
    check(drivingZoom(30f,18.0)==17.0)
    check(drivingZoom(65f,17.0)==16.0)
    check(drivingZoom(110f,16.0)==15.0)
    check(drivingZoom(16f,18.0)==18.0)
    check(drivingZoom(14f,17.0)==17.0)
    check(drivingZoom(44f,16.0)==16.0)
    check(drivingZoom(Float.NaN,16.0)==16.0)
    println("Driving zoom: 8 assertions passed")
}
