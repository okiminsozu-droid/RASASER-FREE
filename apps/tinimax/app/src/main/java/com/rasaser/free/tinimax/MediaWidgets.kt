package com.rasaser.free.tinimax

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import java.util.concurrent.Executors

open class MediaWidget : AppWidgetProvider(){
    override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray){
        WidgetState.render(context,javaClass,ids)
        WidgetState.ensureArtwork(context.applicationContext)
    }
    override fun onAppWidgetOptionsChanged(context:Context,manager:AppWidgetManager,id:Int,options:android.os.Bundle){
        WidgetState.render(context,javaClass,intArrayOf(id))
    }
}
class MiniWidget:MediaWidget()
class SquareWidget:MediaWidget()
class WideWidget:MediaWidget()
class LargeWidget:MediaWidget()

object WidgetState {
    private val types=listOf(MiniWidget::class.java,SquareWidget::class.java,WideWidget::class.java,LargeWidget::class.java)
    private val layouts=listOf(R.layout.widget_mini,R.layout.widget_square,R.layout.widget_wide,R.layout.widget_large)
    private val worker=Executors.newSingleThreadExecutor()
    private val main=Handler(Looper.getMainLooper())
    private var media:Uri?=null
    private var title=""
    private var playing=false
    private var artwork:Bitmap?=null
    private var generation=0L
    private var attemptedArt=-1L
    private fun prefs(context:Context)=context.getSharedPreferences("widget_theme",Context.MODE_PRIVATE)
    fun theme(context:Context)=prefs(context).getInt("theme",0).coerceIn(0,2)
    fun setTheme(context:Context,theme:Int){prefs(context).edit().putInt("theme",theme.coerceIn(0,2)).apply();refresh(context)}
    fun hasWidgets(context:Context):Boolean{
        val manager=AppWidgetManager.getInstance(context)
        return types.any{manager.getAppWidgetIds(ComponentName(context,it)).isNotEmpty()}
    }
    fun publish(context:Context,uri:Uri?,name:String,isPlaying:Boolean){
        val app=context.applicationContext
        val safe=uri?.takeIf{it.scheme=="content"&&it.authority!=app.packageName+".vault"}
        val nextTitle=if(safe==null)"" else name.take(120)
        val changed=media!=safe
        if(!changed&&title==nextTitle&&playing==(safe!=null&&isPlaying)){ensureArtwork(app);return}
        media=safe;title=nextTitle;playing=safe!=null&&isPlaying
        if(changed){generation++;artwork=null}
        refresh(app)
        ensureArtwork(app)
    }
    fun ensureArtwork(context:Context){
        val uri=media?:return
        if(attemptedArt==generation||!hasWidgets(context))return
        attemptedArt=generation;loadArt(context.applicationContext,uri,generation)
    }
    private fun loadArt(context:Context,uri:Uri,token:Long){
        worker.execute{
            val art=runCatching{
                val retriever=MediaMetadataRetriever()
                val bytes=try{retriever.setDataSource(context,uri);retriever.embeddedPicture}finally{runCatching{retriever.release()}}
                if(bytes==null||bytes.size>8*1024*1024)null else{
                    val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                    BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
                    var sample=1
                    while(maxOf(bounds.outWidth,bounds.outHeight)/sample>256)sample*=2
                    BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply{inSampleSize=sample})
                }
            }.getOrNull()
            main.post{if(token==generation&&media==uri){artwork=art;refresh(context)}else art?.recycle()}
        }
    }
    fun refresh(context:Context){
        val manager=AppWidgetManager.getInstance(context)
        types.forEach{type->render(context,type,manager.getAppWidgetIds(ComponentName(context,type)))}
    }
    private fun launch(context:Context):PendingIntent=PendingIntent.getActivity(context,401,Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun control(context:Context,action:String):PendingIntent{
        if(media==null)return launch(context)
        return PendingIntent.getService(context,action.hashCode(),Intent(context,PlaybackService::class.java).setAction("widget_"+action),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    fun render(context:Context,type:Class<*>,ids:IntArray){
        val index=types.indexOf(type)
        if(index<0||ids.isEmpty())return
        val manager=AppWidgetManager.getInstance(context)
        fun loc(key:String)=UiLanguage.text(context,key)
        val color=when(theme(context)){1->0xFF231544.toInt();2->0xAA101421.toInt();else->0xFF101421.toInt()}
        val accent=if(theme(context)==1)0xFFD8B4FE.toInt() else 0xFF67E8F9.toInt()
        ids.forEach{id->
            val view=RemoteViews(context.packageName,layouts[index])
            view.setInt(R.id.widget_root,"setBackgroundColor",color)
            view.setImageViewResource(R.id.widget_toggle,if(playing)android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
            view.setOnClickPendingIntent(R.id.widget_toggle,control(context,"toggle"))
            view.setContentDescription(R.id.widget_toggle,loc(if(playing)"Pause" else "Play"))
            if(index>0){
                view.setTextViewText(R.id.widget_title,title.ifBlank{"TINIMAX"})
                val status=loc(if(media==null)"Select media" else if(playing)"Playing" else "Paused")
                view.setTextViewText(R.id.widget_status,status)
                view.setTextColor(R.id.widget_status,accent)
                view.setContentDescription(R.id.widget_previous,loc("Previous"))
                view.setContentDescription(R.id.widget_next,loc("Next"))
                view.setOnClickPendingIntent(R.id.widget_title,launch(context))
                view.setOnClickPendingIntent(R.id.widget_previous,control(context,"previous"))
                view.setOnClickPendingIntent(R.id.widget_next,control(context,"next"))
                if(artwork!=null)view.setImageViewBitmap(R.id.widget_art,artwork) else view.setImageViewResource(R.id.widget_art,android.R.drawable.ic_media_play)
                view.setOnClickPendingIntent(R.id.widget_art,launch(context))
            }
            manager.updateAppWidget(id,view)
        }
    }
}
