package com.rasaser.free.tinimax

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.View
import kotlin.math.sin
import kotlin.math.PI

/** Decorative animated waveform, not an audio spectrum. No microphone or PCM access. */
class ElectricMusicView(context:Context):View(context){
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val path=Path()
    private var running=false
    private var phase=0.0
    fun setPlaying(value:Boolean){
        if(running==value)return
        running=value
        invalidate()
    }
    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas)
        if(width<=0||height<=0)return
        canvas.drawColor(0xFF030914.toInt())
        if(running)phase=SystemClock.elapsedRealtime()/850.0
        val w=width.toFloat();val h=height.toFloat();val center=h*.5f
        val density=resources.displayMetrics.density
        paint.style=Paint.Style.STROKE;paint.strokeCap=Paint.Cap.ROUND;paint.strokeJoin=Paint.Join.ROUND
        for(layer in 0..2){
            path.reset()
            for(i in 0..96){
                val x=w*i/96f
                val envelope=sin(PI*i/96.0).toFloat()
                val wave=(sin(i*.24+phase*2.7+layer*.8)*.60+sin(i*.53-phase*1.8)*.23+sin(i*1.39+phase*3.2)*.11).toFloat()
                val y=center+envelope*wave*h*(.18f+layer*.045f)
                if(i==0)path.moveTo(x,y)else path.lineTo(x,y)
            }
            paint.color=when(layer){0->0x553B82F6;1->0xAA168CFF.toInt();else->0xFFE0F7FF.toInt()}
            paint.strokeWidth=when(layer){0->12f;1->4f;else->1.5f}*density
            canvas.drawPath(path,paint)
        }
        paint.style=Paint.Style.FILL
        paint.color=0xFF67E8F9.toInt()
        for(i in 0..10){
            val x=w*(i+1)/12f
            val y=center+sin(phase*1.5+i*2.1).toFloat()*h*.22f
            paint.alpha=(90+80*(1+sin(phase*2+i)).toInt()).coerceIn(60,200)
            canvas.drawCircle(x,y,density*1.5f,paint)
        }
        paint.alpha=255
        if(running&&isShown&&windowVisibility==VISIBLE)postInvalidateDelayed(33)
    }
    override fun onAttachedToWindow(){super.onAttachedToWindow();invalidate()}
    override fun onWindowVisibilityChanged(visibility:Int){super.onWindowVisibilityChanged(visibility);if(visibility==VISIBLE)invalidate()}
}
