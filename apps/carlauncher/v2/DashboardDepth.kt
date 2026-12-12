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

// Static bevel, light and recessed lower edge. No GL scene, blur or extra surface.
fun Modifier.dashboardDepth(accent: Color, radius: Float=20f, selected: Boolean=false): Modifier = drawBehind {
    val inset=1.dp.toPx()
    val edge=3.dp.toPx().coerceAtMost(size.height/5)
    val r=radius.dp.toPx().coerceAtMost(minOf(size.width,size.height)/2)
    if(size.width<=2*inset || size.height<=2*inset+edge) return@drawBehind
    drawRoundRect(Color(0xFF080705),cornerRadius=CornerRadius(r,r))
    val top=if(selected) accent.copy(alpha=.38f) else Color(0xFF3A3328)
    val middle=if(selected) Color(0xFF372815) else Color(0xFF191816)
    val bottom=Color(0xFF100E0B)
    drawRoundRect(Brush.verticalGradient(listOf(top,middle,bottom)),topLeft=Offset(inset,inset),
        size=Size(size.width-2*inset,size.height-edge-inset),cornerRadius=CornerRadius(r,r))
    drawRoundRect(Brush.verticalGradient(listOf(accent.copy(alpha=.65f),Color(0xFF30261B),Color(0xFF15120D))),
        topLeft=Offset(inset,inset),size=Size(size.width-2*inset,size.height-edge-inset),
        cornerRadius=CornerRadius(r,r),style=Stroke(1.dp.toPx()))
}
