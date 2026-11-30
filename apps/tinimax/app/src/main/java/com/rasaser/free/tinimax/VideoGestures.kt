package com.rasaser.free.tinimax

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs

class VideoGestures(context:Context, private val actions:Actions):View.OnTouchListener {
    interface Actions {
        fun position():Long
        fun duration():Long
        fun seek(ms:Long)
        fun volume():Int
        fun maxVolume():Int
        fun setVolume(value:Int)
        fun brightness():Float
        fun setBrightness(value:Float)
        fun zoom(factor:Float)
        fun feedback(value:String)
        fun tap()
        fun locked():Boolean
    }
    private val slop=ViewConfiguration.get(context).scaledTouchSlop
    private var startX=0f
    private var startY=0f
    private var startPosition=0L
    private var startVolume=0
    private var startBrightness=.5f
    private var axis=0
    private var multi=false
    private var pendingSeek:Long?=null
    private var width=1
    private val pinch=ScaleGestureDetector(context,object:ScaleGestureDetector.SimpleOnScaleGestureListener(){
        override fun onScale(detector:ScaleGestureDetector):Boolean {
            if(!actions.locked())actions.zoom(detector.scaleFactor)
            return true
        }
    })
    private val taps=GestureDetector(context,object:GestureDetector.SimpleOnGestureListener(){
        override fun onDown(e:MotionEvent)=true
        override fun onSingleTapConfirmed(e:MotionEvent):Boolean{
            if(!actions.locked())actions.tap()
            return true
        }
        override fun onDoubleTap(e:MotionEvent):Boolean{
            if(!actions.locked()){
                val delta=if(e.x<width/2f)-10000L else 10000L
                actions.seek((actions.position()+delta).coerceIn(0L,actions.duration().coerceAtLeast(0)))
                actions.feedback(if(delta<0)"−10 s" else "+10 s")
            }
            return true
        }
    })
    override fun onTouch(v:View,event:MotionEvent):Boolean{
        if(actions.locked())return true
        width=v.width.coerceAtLeast(1)
        if(event.actionMasked==MotionEvent.ACTION_DOWN){
            startX=event.x;startY=event.y;startPosition=actions.position()
            startVolume=actions.volume();startBrightness=actions.brightness()
            axis=0;multi=false;pendingSeek=null
        }
        if(event.pointerCount>1||event.actionMasked==MotionEvent.ACTION_POINTER_DOWN){
            multi=true;pendingSeek=null
            val cancel=MotionEvent.obtain(event).apply{action=MotionEvent.ACTION_CANCEL}
            taps.onTouchEvent(cancel);cancel.recycle()
        }
        pinch.onTouchEvent(event)
        if(!multi){
            if(event.actionMasked==MotionEvent.ACTION_MOVE){
                val dx=event.x-startX;val dy=event.y-startY
                if(axis==0&&maxOf(abs(dx),abs(dy))>slop){
                    axis=if(abs(dx)>abs(dy))1 else if(startX<width/2f)2 else 3
                    val cancel=MotionEvent.obtain(event).apply{action=MotionEvent.ACTION_CANCEL}
                    taps.onTouchEvent(cancel);cancel.recycle()
                }
                val vertical=-dy/v.height.coerceAtLeast(1)
                when(axis){
                    1->{val d=actions.duration();if(d>0){
                        val window=minOf(d,120000L)
                        val target=(startPosition+(dx/width*window).toLong()).coerceIn(0L,d)
                        pendingSeek=target;actions.feedback(format(target)+" / "+format(d))
                    }}
                    2->{val value=(startBrightness+vertical).coerceIn(.02f,1f);actions.setBrightness(value);actions.feedback("☀ "+(value*100).toInt()+"%")}
                    3->{val max=actions.maxVolume().coerceAtLeast(1);val value=(startVolume+vertical*max).toInt().coerceIn(0,max);actions.setVolume(value);actions.feedback("♪ "+(value*100/max)+"%")}
                }
            }
            if(axis==0)taps.onTouchEvent(event)
            if(event.actionMasked==MotionEvent.ACTION_UP)pendingSeek?.let{actions.seek(it)}
        }
        if(event.actionMasked==MotionEvent.ACTION_UP||event.actionMasked==MotionEvent.ACTION_CANCEL)pendingSeek=null
        return true
    }
    private fun format(ms:Long):String{val sec=ms/1000;return "%d:%02d".format(sec/60,sec%60)}
}
