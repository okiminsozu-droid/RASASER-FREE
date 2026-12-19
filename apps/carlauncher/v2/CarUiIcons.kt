package com.rasaser.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale

/** Local, density-independent satin-metal / glass icon family. No emoji fonts or network assets. */
@Composable
fun CarUiIcon(kind:String,tint:Color,modifier:Modifier=Modifier) {
    Canvas(modifier) {
        val factor=size.minDimension/100f
        if(factor<=0f) return@Canvas
        scale(factor,factor,pivot=center) {
            val o=Offset(center.x-50f,center.y-50f)
            fun p(x:Float,y:Float)=o+Offset(x,y)
            val silver=Brush.verticalGradient(listOf(Color(0xFFF5FAFF),Color(0xFFBAC9D6),Color(0xFF647A91)),o.y+12,o.y+90)
            val glass=Brush.verticalGradient(listOf(tint.copy(alpha=.95f),Color(0xFF29465B),Color(0xFF111D2D)),o.y+18,o.y+90)
            val dark=Color(0xFF101B29)
            val light=Color(0xFFE1EDF7)
            fun rr(x:Float,y:Float,w:Float,h:Float,r:Float,b:Brush) {
                drawRoundRect(Color.Black.copy(alpha=.38f),p(x,y+4),Size(w,h),CornerRadius(r))
                drawRoundRect(b,p(x,y),Size(w,h),CornerRadius(r))
                drawRoundRect(light.copy(alpha=.42f),p(x,y),Size(w,h),CornerRadius(r),style=Stroke(1.5f))
            }
            fun line(x:Float,y:Float,x2:Float,y2:Float,c:Color=light,width:Float=5f) {
                drawLine(c,p(x,y),p(x2,y2),width,StrokeCap.Round)
            }
            fun circle(x:Float,y:Float,r:Float,c:Color) { drawCircle(c,r,p(x,y)) }
            fun poly(vararg v:Pair<Float,Float>, b:Brush=silver) {
                val path=Path().apply { moveTo(o.x+v[0].first,o.y+v[0].second); v.drop(1).forEach { lineTo(o.x+it.first,o.y+it.second) }; close() }
                drawPath(path,b)
            }
            when(kind) {
                "radio" -> {
                    line(26f,27f,77f,9f,light,4f)
                    rr(8f,28f,84f,60f,13f,silver)
                    rr(15f,35f,47f,45f,7f,glass)
                    for(y in 0..3) for(x in 0..4) circle(21f+x*8f,41f+y*9f,2.4f,dark)
                    circle(76f,52f,11f,dark); drawCircle(silver,8f,p(76f,52f))
                    line(76f,46f,78f,51f,dark,2f)
                    rr(68f,68f,16f,6f,3f,glass)
                }
                "apps","widget" -> {
                    for(y in 0..1) for(x in 0..1) rr(12f+x*42f,12f+y*42f,34f,34f,10f,if((x+y)%2==0)glass else silver)
                }
                "drive","navigation","map" -> {
                    rr(12f,15f,76f,72f,14f,glass)
                    line(19f,68f,78f,26f,Color(0xFF8BA5B7),5f)
                    line(29f,19f,72f,82f,Color(0xFF6B899F),4f)
                    poly(50f to 22f,75f to 76f,50f to 64f,25f to 76f)
                }
                "google" -> {
                    rr(12f,17f,76f,67f,13f,silver)
                    line(19f,70f,79f,31f,Color(0xFF34A853),12f)
                    line(26f,24f,70f,78f,Color(0xFF4285F4),8f)
                    poly(50f to 82f,31f to 49f,69f to 49f,b=Brush.verticalGradient(listOf(Color(0xFFFF7365),Color(0xFFC82126))))
                    circle(50f,40f,19f,Color(0xFFEA4335));circle(50f,40f,8f,Color.White)
                }
                "tv" -> {
                    rr(8f,14f,84f,62f,11f,silver)
                    rr(14f,20f,72f,50f,6f,glass)
                    poly(41f to 32f,41f to 59f,64f to 45f)
                    line(50f,76f,50f,85f,light,5f);line(33f,87f,67f,87f,light,5f)
                }
                "youtube" -> {
                    rr(9f,22f,82f,56f,15f,Brush.verticalGradient(listOf(Color(0xFFFF5555),Color(0xFFB80714)),o.y+20,o.y+80))
                    poly(42f to 35f,42f to 65f,66f to 50f,b=Brush.verticalGradient(listOf(Color.White,Color(0xFFDFE9F0))))
                }
                "mic" -> {
                    rr(36f,10f,28f,54f,14f,silver)
                    for(i in 0..3) line(41f,20f+i*7f,59f,20f+i*7f,dark,2.4f)
                    drawArc(tint,0f,180f,false,p(24f,35f),Size(52f,40f),style=Stroke(6f,cap=StrokeCap.Round))
                    line(50f,75f,50f,88f);line(35f,89f,65f,89f)
                }
                "phone" -> {
                    val path=Path().apply {
                        moveTo(o.x+26,o.y+12);cubicTo(o.x+4,o.y+25,o.x+14,o.y+58,o.x+39,o.y+81)
                        cubicTo(o.x+58,o.y+98,o.x+79,o.y+92,o.x+88,o.y+76)
                        lineTo(o.x+68,o.y+59);lineTo(o.x+56,o.y+71)
                        cubicTo(o.x+40,o.y+64,o.x+29,o.y+50,o.x+29,o.y+39)
                        lineTo(o.x+42,o.y+31);close()
                    }
                    drawPath(path,glass);drawPath(path,light,style=Stroke(2f))
                }
                "bluetooth" -> {
                    rr(20f,7f,60f,86f,22f,Brush.verticalGradient(listOf(Color(0xFF5EB8FF),Color(0xFF164BB0)),o.y+7,o.y+93))
                    line(47f,20f,47f,80f);line(47f,20f,68f,38f);line(68f,38f,31f,67f)
                    line(47f,80f,68f,62f);line(68f,62f,31f,32f)
                }
                "settings" -> {
                    for(i in 0..7) {
                        val rad=i*Math.PI/4
                        val x=50f+kotlin.math.cos(rad).toFloat()*31f
                        val y=50f+kotlin.math.sin(rad).toFloat()*31f
                        drawCircle(silver,9f,p(x,y))
                    }
                    drawCircle(silver,31f,p(50f,50f));circle(50f,50f,15f,dark)
                    drawCircle(tint,12f,p(50f,50f),style=Stroke(3f))
                }
                "weather" -> {
                    circle(70f,30f,15f,tint)
                    for(i in 0..7) {
                        val a=i*Math.PI/4
                        val dx=kotlin.math.cos(a).toFloat()
                        val dy=kotlin.math.sin(a).toFloat()
                        line(70f+dx*20f,30f+dy*20f,70f+dx*26f,30f+dy*26f,tint,3f)
                    }
                    drawCircle(silver,19f,p(35f,56f))
                    drawCircle(silver,25f,p(54f,53f))
                    rr(12f,55f,76f,25f,12f,silver)
                }
                "safety" -> {
                    poly(50f to 8f,94f to 86f,6f to 86f,b=Brush.verticalGradient(listOf(Color(0xFFFFE4A0),tint,Color(0xFF9A702B)),o.y+10,o.y+90))
                    poly(50f to 20f,82f to 78f,18f to 78f,b=Brush.verticalGradient(listOf(Color(0xFF1C2732),dark),o.y+20,o.y+80))
                    line(50f,39f,50f,57f,Color(0xFFFFD77A),7f)
                    circle(50f,68f,4.2f,Color(0xFFFFD77A))
                }
                "radar" -> {
                    for(r in listOf(13f,25f,39f)) drawCircle(tint,r,p(50f,50f),style=Stroke(3f))
                    line(11f,50f,89f,50f,tint,2f);line(50f,11f,50f,89f,tint,2f)
                    drawArc(glass,270f,55f,true,p(11f,11f),Size(78f,78f))
                    line(50f,50f,81f,28f,tint,4f);circle(72f,34f,4f,light)
                }
                "home" -> {
                    poly(9f to 44f,50f to 10f,91f to 44f,b=silver)
                    rr(20f,40f,60f,47f,7f,glass)
                    rr(41f,58f,18f,29f,4f,silver)
                }
                "search" -> { drawCircle(silver,25f,p(43f,43f),style=Stroke(9f));line(61f,62f,86f,86f,light,10f) }
                "play","pause","next","previous" -> {
                    drawCircle(glass,42f,p(50f,50f));drawCircle(tint.copy(alpha=.65f),41f,p(50f,50f),style=Stroke(2f))
                    when(kind) {
                        "pause" -> {rr(35f,28f,10f,44f,3f,silver);rr(55f,28f,10f,44f,3f,silver)}
                        "previous" -> {poly(65f to 28f,65f to 72f,31f to 50f);line(28f,30f,28f,70f)}
                        "next" -> {poly(34f to 28f,34f to 72f,68f to 50f);line(72f,30f,72f,70f)}
                        else -> poly(39f to 26f,39f to 74f,72f to 50f)
                    }
                }
                "power" -> {drawArc(silver, -50f,280f,false,p(16f,16f),Size(68f,68f),style=Stroke(8f,cap=StrokeCap.Round));line(50f,10f,50f,48f,tint,8f)}
                "plus","minus" -> {rr(13f,13f,74f,74f,16f,glass);line(29f,50f,71f,50f);if(kind=="plus") line(50f,29f,50f,71f)}
                "locate" -> {drawCircle(silver,30f,p(50f,50f),style=Stroke(5f));circle(50f,50f,13f,tint);line(50f,9f,50f,23f);line(50f,77f,50f,91f);line(9f,50f,23f,50f);line(77f,50f,91f,50f)}
                "music" -> {line(42f,26f,42f,73f);line(42f,26f,78f,17f);line(78f,17f,78f,62f);drawOval(silver,p(22f,65f),Size(24f,18f));drawOval(silver,p(58f,55f),Size(24f,18f))}
                else -> {rr(15f,15f,70f,70f,16f,glass);for(i in 0..2) circle(30f+i*20f,50f,4f,light)}
            }
        }
    }
}

fun proIconKind(glyph:String)=when(glyph) {
    "ᛒ"->"bluetooth"; "⚙"->"settings"; "G"->"google"; "⏮"->"previous"; "⏭"->"next"
    "Ⅱ","⏸"->"pause";"▶"->"play";"⌕"->"search";"☎"->"phone";"▦"->"apps"
    "TV"->"tv";"♫"->"music";"＋","+"->"plus";"−"->"minus";"🎙"->"mic";"◎"->"locate";"🧭","🚗"->"navigation"
    else->glyph
}
