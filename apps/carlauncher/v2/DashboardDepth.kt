package com.rasaser.launcher

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

// Reuse geometry and brushes while dimensions and accent stay unchanged.
fun Modifier.dashboardDepth(accent: Color, radius: Float=20f, selected: Boolean=false): Modifier = drawWithCache {
    val w=size.width
    val h=size.height
    if(!w.isFinite() || !h.isFinite() || w<=2f || h<=2f) return@drawWithCache onDrawBehind {}
    val inset=1.dp.toPx().coerceAtMost(minOf(w,h)/10f)
    val edge=4.dp.toPx().coerceAtMost(h/6f)
    val faceW=w-2*inset
    val faceH=h-edge-2*inset
    if(faceW<=0f || faceH<=0f) return@drawWithCache onDrawBehind {}
    val r=radius.dp.toPx().coerceIn(0f,minOf(faceW,faceH)/2f)
    val corner=CornerRadius(r,r)
    val faceSize=Size(faceW,faceH)
    val faceOffset=Offset(inset,inset)
    val lowerOffset=Offset(inset,inset+edge)
    val top=if(selected) accent.copy(alpha=.48f) else Color(0xFF35312A)
    val middle=if(selected) Color(0xFF44321A) else Color(0xFF24201A)
    val face=Brush.verticalGradient(listOf(top,middle,Color(0xFF14110D)),startY=inset,endY=inset+faceH)
    val rim=Brush.verticalGradient(listOf(accent.copy(alpha=.55f),Color(0xFF40372B),Color(0xFF20170E)),startY=inset,endY=inset+faceH)
    val rimStroke=Stroke(inset)
    onDrawBehind {
        drawRoundRect(Color(0xFF070605),cornerRadius=corner)
        drawRoundRect(Color(0xFF090807),topLeft=lowerOffset,size=faceSize,cornerRadius=corner)
        drawRoundRect(face,topLeft=faceOffset,size=faceSize,cornerRadius=corner)
        drawRoundRect(rim,topLeft=faceOffset,size=faceSize,cornerRadius=corner,style=rimStroke)
    }
}
