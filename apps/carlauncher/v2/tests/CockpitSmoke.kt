package com.rasaser.launcher
fun main(){
    listOf(680f to 335f,800f to 360f,1024f to 480f,1280f to 720f,1600f to 900f).forEach{(w,h)->
        val m=CockpitLayoutRules.measure(w,h)
        check(m.wide)
        check(m.main>=150f)
        check(m.padding*2+m.gap*3+m.header+m.dock+m.shortcuts+m.main<=h+.05f)
        check(m.dock>=44f && m.shortcuts>=64f)
    }
    check(!CockpitLayoutRules.measure(360f,800f).wide)
    check(!CockpitLayoutRules.measure(640f,320f).wide)
    check(CockpitLayoutRules.gaugeFraction(120,true)==.5f)
    check(CockpitLayoutRules.gaugeFraction(300,true)==1f)
    check(CockpitLayoutRules.gaugeFraction(120,false)==0f)
    check(CockpitLayoutRules.gaugeFraction(-20,true)==0f)
    check(CockpitLayoutRules.warningEnabled(setOf("alertAll","alertSpeed"),"alertSpeed"))
    check(!CockpitLayoutRules.warningEnabled(setOf("alertSpeed"),"alertSpeed"))
    check(!CockpitLayoutRules.warningEnabled(setOf("alertAll","alertTraffic"),"alertTraffic"))
    println("Cockpit responsive metrics, speed dial and alert truthfulness passed")
}
