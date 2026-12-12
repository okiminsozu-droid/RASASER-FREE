package com.rasaser.launcher

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

// CPU-friendly bevel: bounded geometry, no blur, bitmap allocation or separate GL surface.
fun Modifier.dashboardDepth(accent: Color, radius: Float=20f, selected: Boolean=false): Modifier = drawBehind {
    val w=size.width
    val h=size.height
    if(!w.isFinite() || !h.isFinite() || w<=2f || h<=2f) return@drawBehind
    val inset=1.dp.toPx().coerceAtMost(minOf(w,h)/10f)
    val edge=4.dp.toPx().coerceAtMost(h/6f)
    val faceW=w-2*inset
    val faceH=h-edge-2*inset
    if(faceW<=0f || faceH<=0f) return@drawBehind
    val r=radius.dp.toPx().coerceIn(0f,minOf(faceW,faceH)/2f)
    val corner=CornerRadius(r,r)
    drawRoundRect(Color(0xFF070605),cornerRadius=corner)
    drawRoundRect(Color(0xFF090807),topLeft=Offset(inset,inset+edge),size=Size(faceW,faceH),cornerRadius=corner)
    val top=if(selected) accent.copy(alpha=.48f) else Color(0xFF35312A)
    val middle=if(selected) Color(0xFF44321A) else Color(0xFF24201A)
    val bottom=Color(0xFF14110D)
    drawRoundRect(Brush.verticalGradient(listOf(top,middle,bottom),startY=inset,endY=inset+faceH),
        topLeft=Offset(inset,inset),size=Size(faceW,faceH),cornerRadius=corner)
    drawRoundRect(Brush.verticalGradient(listOf(accent.copy(alpha=.55f),Color(0xFF40372B),Color(0xFF20170E)),startY=inset,endY=inset+faceH),
        topLeft=Offset(inset,inset),size=Size(faceW,faceH),cornerRadius=corner,style=Stroke(inset))
}
