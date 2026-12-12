package com.rasaser.launcher

import kotlin.math.roundToInt

internal fun numericRoadSpeed(raw:String):Int? {
    val m=Regex("^([0-9]{1,3})(?:\\s*(mph|km/h|kmh|kph))?$",RegexOption.IGNORE_CASE).matchEntire(raw.trim())?:return null
    val n=m.groupValues[1].toInt()
    return (if(m.groupValues[2].equals("mph",true)) (n*1.609344).roundToInt() else n).takeIf { it in 5..160 }
}
// Advisory only: estimates or invalid speed never trigger an audible limit warning.
internal fun roadWarningLevel(speed:Float,limit:Int,estimated:Boolean):Int {
    if(estimated || !speed.isFinite() || speed<0f || limit !in 5..160 || speed<2f)return 0
    return if(speed>limit+1)2 else if(speed>=limit-5)1 else 0
}
internal fun canWarnRoad(next:Int,previous:Int,elapsed:Long):Boolean =
    next>previous && (elapsed>=25000L || (next==2 && previous==1 && elapsed>=5000L))
