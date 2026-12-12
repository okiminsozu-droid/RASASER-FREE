package com.rasaser.launcher
fun main(){
    val values=mapOf("50" to 50,"70 km/h" to 70,"30 mph" to 48,"70 mph" to 113,"140" to 140,"none" to null,"signals" to null,"50;70" to null,"50 @ (wet)" to null,"0" to null,"200" to null)
    values.forEach{(raw,expected)->check(numericRoadSpeed(raw)==expected){"Unexpected parse: $raw"}}
    check(roadWarningLevel(64f,70,false)==0)
    check(roadWarningLevel(65f,70,false)==1)
    check(roadWarningLevel(70f,70,false)==1)
    check(roadWarningLevel(72f,70,false)==2)
    check(roadWarningLevel(72f,70,true)==0)
    check(roadWarningLevel(Float.NaN,70,false)==0)
    check(roadWarningLevel(0f,5,false)==0)
    check(!canWarnRoad(1,1,60000))
    check(!canWarnRoad(2,1,4000))
    check(canWarnRoad(2,1,5000))
    check(!canWarnRoad(1,0,24000))
    check(canWarnRoad(1,0,25000))
    println("Road rules: 23 assertions passed")
}
