package com.rasaser.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ProCard(modifier:Modifier,accent:Color,content:@Composable BoxScope.()->Unit) {
    val shape=RoundedCornerShape(14.dp)
    Box(modifier.clip(shape).background(Brush.verticalGradient(listOf(Color(0xFF1C2A3A),Color(0xFF111A27),Color(0xFF101720))))
        .border(1.dp,Color(0xFF35475A),shape),content=content)
}

@Composable
fun ProButton(label:String,accent:Color,action:()->Unit) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Brush.verticalGradient(listOf(Color(0xFF30475E),Color(0xFF172536))))
        .border(1.dp,Color(0xFF425C73),RoundedCornerShape(10.dp)).clickable(onClick=action),contentAlignment=Alignment.Center) {
        Text(label,color=accent,fontSize=18.sp,fontWeight=FontWeight.Bold)
    }
}

@Composable
fun ProDockItem(icon:String,label:String,accent:Color,modifier:Modifier,action:()->Unit) {
    Row(modifier.fillMaxHeight().padding(vertical=4.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF213146))
        .clickable(onClick=action).padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center) {
        Text(icon,color=accent,fontSize=17.sp,fontWeight=FontWeight.Bold,maxLines=1)
        Spacer(Modifier.width(4.dp))
        Text(label,color=Color.White,fontSize=11.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

@Composable
fun ProSpeedGauge(speed:Int,valid:Boolean,accent:Color,modifier:Modifier=Modifier) {
    BoxWithConstraints(modifier,contentAlignment=Alignment.Center) {
        val dialSize=minOf(maxWidth,maxHeight)*.96f
        val speedTextSize=(dialSize.value*.27f).coerceIn(24f,76f).sp
        Canvas(Modifier.size(dialSize)) {
            val r=size.minDimension*.42f
            val center=Offset(size.width/2,size.height/2)
            val top=Offset(center.x-r,center.y-r)
            val bounds=Size(r*2,r*2)
            val stroke=(r*.10f).coerceAtLeast(1f)
            drawCircle(Brush.radialGradient(listOf(Color(0xFF1D3349),Color(0xFF0C131E)),center,r),radius=r,center=center)
            drawCircle(Color(0xFF526578),radius=r*1.05f,center=center,style=Stroke(2.dp.toPx()))
            drawArc(Color(0xFF34465A),135f,270f,false,top,bounds,style=Stroke(stroke,cap=StrokeCap.Round))
            if(valid) drawArc(accent,135f,270f*(speed.coerceIn(0,180)/180f),false,top,bounds,style=Stroke(stroke,cap=StrokeCap.Round))
            for(i in 0..36) {
                val rad=Math.toRadians((135+i*7.5))
                val inner=if(i%4==0) r*.76f else r*.84f
                val outer=r*.93f
                drawLine(if(i%4==0) Color(0xFFD3E2EE) else Color(0xFF64798D),
                    Offset(center.x+cos(rad).toFloat()*inner,center.y+sin(rad).toFloat()*inner),
                    Offset(center.x+cos(rad).toFloat()*outer,center.y+sin(rad).toFloat()*outer),if(i%4==0) 2.dp.toPx() else 1.dp.toPx())
            }
        }
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            Text(if(valid) "● GPS" else "○ GPS",color=if(valid) accent else Color(0xFF9AAABD),fontSize=11.sp,fontWeight=FontWeight.Bold)
            Text(if(valid) speed.coerceAtLeast(0).toString() else "—",color=Color.White,fontSize=speedTextSize,fontWeight=FontWeight.Bold,maxLines=1)
            Text("km/h",color=Color(0xFF9AAABD),fontSize=14.sp)
        }
    }
}
