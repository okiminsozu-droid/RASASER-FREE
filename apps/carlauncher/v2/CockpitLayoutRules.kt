package com.rasaser.launcher

/** All dimensions are density-independent. The landscape cockpit fits without scrolling. */
data class CockpitMetrics(val wide:Boolean,val padding:Float,val gap:Float,val header:Float,val dock:Float,val shortcuts:Float,val main:Float,val scale:Float)
object CockpitLayoutRules {
    fun measure(width:Float,height:Float):CockpitMetrics {
        val w=width.takeIf{it.isFinite() && it>0f}?:360f
        val h=height.takeIf{it.isFinite() && it>0f}?:640f
        val wide=w>=680f && h>=335f && w/h>=1.35f
        val pad=(minOf(w,h)*.019f).coerceIn(6f,14f)
        val gap=(h*.016f).coerceIn(5f,12f)
        val header=if(wide)(h*.112f).coerceIn(42f,86f) else 58f
        val dock=if(wide)(h*.109f).coerceIn(44f,80f) else 60f
        val shortcuts=if(wide)(h*.187f).coerceIn(64f,144f) else 100f
        val main=if(wide)(h-pad*2f-header-dock-shortcuts-gap*3f).coerceAtLeast(0f) else 0f
        val scale=if(wide)minOf(w/980f,main/275f).coerceIn(.72f,1.45f) else .94f
        return CockpitMetrics(wide,pad,gap,header,dock,shortcuts,main,scale)
    }
    fun gaugeFraction(speed:Int,valid:Boolean):Float=if(valid)speed.coerceIn(0,240)/240f else 0f
    fun warningEnabled(flags:Set<String>,key:String):Boolean="alertAll" in flags && key in flags && key!="alertTraffic"
}
