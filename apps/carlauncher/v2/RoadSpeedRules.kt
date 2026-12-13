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

internal fun canRetrySpeech(lastAttempt:Long,now:Long):Boolean =
    lastAttempt==0L || now-lastAttempt>=3000L

internal fun shouldAnnounceLimitChange(previous:Int,current:Int,speed:Float,elapsed:Long,warningLevel:Int):Boolean =
    previous in 5..160 && current in 5..160 && previous!=current && speed.isFinite() && speed>=7.2f &&
        elapsed>=25000L && warningLevel==0

internal fun roadAlertLabel(lang:String,level:Int):String {
    val labels=if(level==2) listOf("Sınır aşıldı · OSM","Limit exceeded · OSM","Limit überschritten","Límite superado","تجاوز الحد","制限速度超過")
        else listOf("Sınıra yaklaşıldı","Approaching limit","Tempolimit nahe","Cerca del límite","اقتراب من الحد","制限速度に接近")
    return labels[listOf("tr","en","de","es","ar","ja").indexOf(lang).let{if(it<0)1 else it}]
}

// Keep public endpoint usage bounded across reconnects; consecutive failures back off.
internal fun roadFetchDue(now:Long,last:Long,failures:Int):Boolean =
    last==0L || now-last >= (30000L*(failures.coerceIn(0,6)+1)).coerceAtMost(180000L)
