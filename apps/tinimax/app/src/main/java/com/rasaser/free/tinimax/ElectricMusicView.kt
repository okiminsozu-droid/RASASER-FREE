package com.rasaser.free.tinimax
import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import kotlin.math.*

/** Procedural visual effect; no microphone permission or audio recording. */
class ElectricMusicView(context:Context):View(context){
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val path=Path()
    private var running=false
    private var advanced=true
    private var phase=0.0
    private var halo:RadialGradient?=null
    fun setPlaying(value:Boolean){if(running!=value){running=value;invalidate()}}
    fun setAdvanced(value:Boolean){if(advanced!=value){advanced=value;invalidate()}}
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
        super.onSizeChanged(w,h,oldw,oldh)
        halo=if(w>0&&h>0)RadialGradient(w*.5f,h*.5f,max(w,h)*.65f,intArrayOf(0xFF102E61.toInt(),0xFF030914.toInt()),null,Shader.TileMode.CLAMP)else null
    }
    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas)
        if(width<=0||height<=0)return
        val w=width.toFloat();val h=height.toFloat();val cy=h*.5f
        val d=resources.displayMetrics.density
        if(running)phase=SystemClock.elapsedRealtime()/820.0
        paint.style=Paint.Style.FILL;paint.alpha=255
        paint.shader=if(advanced)halo else null
        paint.color=0xFF030914.toInt();canvas.drawRect(0f,0f,w,h,paint);paint.shader=null
        if(advanced){
            paint.color=0x20278BFF
            for(i in 1..8)canvas.drawLine(w*i/9f,h*.1f,w*i/9f,h*.9f,paint)
            for(i in 1..5)canvas.drawLine(0f,h*i/6f,w,h*i/6f,paint)
            for(i in 0..47){
                val x=w*(i+1)/49f
                val height=(.05f+.25f*abs(sin(i*.43+phase*1.8)*sin(i*.19-phase*.8)).toFloat())*h
                paint.color=0x553B82F6
                canvas.drawRoundRect(x-d,cy-height,x+d,cy+height,d,d,paint)
            }
        }
        val layers=if(advanced)5 else 1
        paint.style=Paint.Style.STROKE;paint.strokeCap=Paint.Cap.ROUND;paint.strokeJoin=Paint.Join.ROUND
        for(layer in 0 until layers){
            path.reset()
            for(i in 0..120){
                val x=w*i/120f
                val envelope=sin(PI*i/120.0).toFloat()
                val wave=(sin(i*.21+phase*2.7+layer*.7)*.6+sin(i*.49-phase*1.8)*.24+sin(i*1.37+phase*3.2)*.12).toFloat()
                val y=cy+envelope*wave*h*(.16f+layer*.022f)
                if(i==0)path.moveTo(x,y)else path.lineTo(x,y)
            }
            paint.color=if(!advanced)0xFF60A5FA.toInt()else when(layer){0->0x332D6BFF;1->0x773B82F6;2->0xAA168CFF.toInt();3->0xFF67E8F9.toInt();else->0xFFE0F7FF.toInt()}
            paint.strokeWidth=(if(!advanced)2f else when(layer){0->14f;1->8f;2->4f;3->2f;else->1.2f})*d
            canvas.drawPath(path,paint)
        }
        if(advanced){
            paint.style=Paint.Style.FILL
            for(i in 0..24){
                val x=w*((i*.137+phase*.025)%1.0).toFloat()
                val y=cy+sin(phase*1.5+i*2.1).toFloat()*h*.28f
                paint.color=0xFF67E8F9.toInt();paint.alpha=(80+90*(1+sin(phase*2+i))/2).toInt()
                canvas.drawCircle(x,y,d*(1f+i%3*.45f),paint)
            }
        }
        paint.alpha=255;paint.shader=null
        if(running&&isShown&&windowVisibility==VISIBLE)postInvalidateDelayed(if(advanced)33L else 50L)
    }
    override fun onAttachedToWindow(){super.onAttachedToWindow();invalidate()}
    override fun onWindowVisibilityChanged(visibility:Int){super.onWindowVisibilityChanged(visibility);if(visibility==VISIBLE)invalidate()}
}
