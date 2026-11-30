package com.rasaser.free.tinimax

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.ContentUris
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Rational
import android.view.View
import android.widget.*
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.ui.PlayerView
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class MainActivity : Activity() {
    private lateinit var root: LinearLayout
    private lateinit var video: FrameLayout
    private lateinit var exoView: PlayerView
    private lateinit var vlcView: VLCVideoLayout
    private lateinit var status: TextView
    private lateinit var controls: LinearLayout
    private lateinit var seek: SeekBar
    private lateinit var toggle: Button
    private lateinit var exo: ExoPlayer
    private var lib: LibVLC? = null
    private var vlc: MediaPlayer? = null
    private var active: Uri? = null
    private var usingVlc = false
    private var software = false
    private var speed = 1f
    private var dragging = false
    private var resumePending: Long? = null
    private var aPoint: Long? = null
    private var bPoint: Long? = null
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("positions", MODE_PRIVATE) }
    private val tick = object : Runnable {
        override fun run() {
            if (!dragging) {
                val d = duration()
                seek.progress = if (d > 0) ((position().coerceIn(0,d) * 1000) / d).toInt() else 0
            }
            val a = aPoint; val b = bPoint
            if (a != null && b != null && position() >= b) seekTo(a)
            toggle.text = if (playing()) "❚❚" else "▶"
            handler.postDelayed(this, 300)
        }
    }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(12,15,24)) }
        val title = TextView(this).apply { text = "TINIMAX"; textSize = 28f; gravity = 17; setTextColor(Color.CYAN) }
        root.addView(title)
        root.addView(TextView(this).apply {
            text = if (resources.configuration.locales[0].language == "tr") "Gördüklerin ve duydukların ruhunu etkiler." else "What you see and hear affects your soul."
            gravity = 17; setTextColor(Color.WHITE)
        })
        val source = LinearLayout(this)
        button(source,"Dosya / File") { openFile() }
        button(source,"Müzik / Music") { library(false) }
        button(source,"Video") { library(true) }
        root.addView(source)
        status = TextView(this).apply { setTextColor(Color.CYAN); text = "TINIMAX • Offline"; gravity = 17 }
        root.addView(status)
        video = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        exoView = PlayerView(this).apply { useController = false }
        vlcView = VLCVideoLayout(this).apply { visibility = View.GONE }
        video.addView(exoView, FrameLayout.LayoutParams(-1,-1))
        video.addView(vlcView, FrameLayout.LayoutParams(-1,-1))
        root.addView(video, LinearLayout.LayoutParams(-1,0,1f))
        controls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        seek = SeekBar(this).apply { max = 1000; setOnSeekBarChangeListener(object: SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(s: SeekBar) { dragging = true }
            override fun onStopTrackingTouch(s: SeekBar) { if(duration()>0) seekTo(duration()*s.progress/1000); dragging=false }
            override fun onProgressChanged(s: SeekBar,p:Int,user:Boolean) {}
        }) }
        controls.addView(seek)
        val row = LinearLayout(this)
        button(row,"−10s"){ seekTo((position()-10000).coerceAtLeast(0)) }
        toggle = button(row,"▶"){ if(playing()) pause() else play() }
        button(row,"+10s"){ seekTo(position()+10000) }
        button(row,"PiP"){ if(active!=null) runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16,9)).build()) } }
        controls.addView(row)
        val row2 = LinearLayout(this)
        button(row2,"Motor"){ selectEngine() }
        button(row2,"Hız / Speed"){ selectSpeed() }
        button(row2,"A-B"){ loopPoint() }
        button(row2,"Fit"){ exoView.resizeMode = (exoView.resizeMode + 1) % 5 }
        controls.addView(row2)
        root.addView(controls)
        root.addView(TextView(this).apply { text="RaSaSeR APPS & TECHNOLOGY"; gravity=17; setTextColor(Color.LTGRAY) })
        setContentView(root)
        exo = ExoPlayer.Builder(this, DefaultRenderersFactory(this).setEnableDecoderFallback(true)).build()
        exoView.player=exo
        exo.addListener(object: Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if(!usingVlc) active?.let { startVlc(it,position(),false) }
            }
        })
        handler.post(tick)
        val incoming = intent.data ?: state?.getString("uri")?.let(Uri::parse)
        incoming?.takeIf { it.scheme == "content" || it.scheme == "file" }?.let { start(it) }
    }
    private fun button(row: LinearLayout, label: String, action: () -> Unit): Button =
        Button(this).apply { text=label; isAllCaps=false; textSize=12f; setOnClickListener { action() }; row.addView(this,LinearLayout.LayoutParams(0,-2,1f)) }
    private fun openFile() {
        val i=Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type="*/*"; addCategory(Intent.CATEGORY_OPENABLE); putExtra(Intent.EXTRA_MIME_TYPES,arrayOf("audio/*","video/*")); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) }
        startActivityForResult(i,10)
    }
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==10 && resultCode==RESULT_OK) data?.data?.let {
            runCatching { contentResolver.takePersistableUriPermission(it,Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            start(it)
        }
    }
    private var requestedVideo=false
    private fun library(isVideo:Boolean) {
        val permission=if(Build.VERSION.SDK_INT>=33) if(isVideo) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        if(checkSelfPermission(permission)!=PackageManager.PERMISSION_GRANTED) {
            requestedVideo=isVideo; requestPermissions(arrayOf(permission),11); return
        }
        val base=if(isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val names=ArrayList<String>(); val uris=ArrayList<Uri>()
        try {
            contentResolver.query(base,arrayOf("_id","_display_name"),null,null,"_display_name ASC")?.use { c ->
                while(c.moveToNext()){ uris.add(ContentUris.withAppendedId(base,c.getLong(0))); names.add(c.getString(1) ?: "Media") }
            }
            if(names.isEmpty()) Toast.makeText(this,"Medya yok / No media",Toast.LENGTH_SHORT).show()
            else AlertDialog.Builder(this).setTitle(if(isVideo)"Video" else "Music").setItems(names.toTypedArray()){_,n->start(uris[n])}.show()
        } catch(e:Exception){ status.text="Media access: "+e.message }
    }
    override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray) {
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        if(requestCode==11 && grantResults.firstOrNull()==PackageManager.PERMISSION_GRANTED) library(requestedVideo)
    }
    private fun name(uri:Uri):String = runCatching {
        contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment ?: "Media"
    private fun start(uri:Uri) {
        save(); active=uri; aPoint=null; bPoint=null; speed=1f
        startExo(uri,prefs.getLong(uri.toString(),0))
    }
    private fun startExo(uri:Uri,at:Long) {
        usingVlc=false; software=false; releaseVlc(); exoView.visibility=View.VISIBLE; vlcView.visibility=View.GONE
        status.text="HW • "+name(uri)
        exo.setMediaItem(MediaItem.fromUri(uri),at.coerceAtLeast(0)); exo.setPlaybackSpeed(speed); exo.prepare(); exo.play()
    }
    private fun startVlc(uri:Uri,at:Long,sw:Boolean) {
        usingVlc=true; software=sw; exo.stop(); releaseVlc()
        exoView.visibility=View.GONE; vlcView.visibility=View.VISIBLE
        status.text=(if(sw) "SW" else "VLC") + " • "+name(uri)
        try {
            val core=LibVLC(this,arrayListOf<String>()); lib=core
            val p=MediaPlayer(core); vlc=p
            p.attachViews(vlcView,null,true,false)
            resumePending=at
            p.setEventListener { e ->
                if(vlc===p) when(e.type) {
                    MediaPlayer.Event.Playing -> { resumePending?.let { if(it>0)p.setTime(it) }; resumePending=null; p.setRate(speed) }
                    MediaPlayer.Event.EncounteredError -> { if(!sw) handler.post { if(vlc===p)startVlc(uri,at,true) } else status.text="Desteklenmeyen medya / Cannot decode" }
                    else -> Unit
                }
            }
            val media=Media(core,uri)
            try { media.setHWDecoderEnabled(!sw,false); p.media=media } finally { media.release() }
            p.play()
        } catch(e:Exception){ releaseVlc(); status.text="VLC error: "+e.message }
    }
    private fun releaseVlc() {
        vlc?.let { p -> runCatching { p.setEventListener(null); p.stop(); p.detachViews(); p.release() } }; vlc=null
        lib?.release(); lib=null
    }
    private fun position():Long=if(usingVlc) vlc?.time?.coerceAtLeast(0) ?: 0 else exo.currentPosition.coerceAtLeast(0)
    private fun duration():Long=if(usingVlc) vlc?.length?.coerceAtLeast(0) ?: 0 else exo.duration.coerceAtLeast(0)
    private fun playing():Boolean=if(usingVlc) vlc?.isPlaying==true else exo.isPlaying
    private fun play(){ if(usingVlc)vlc?.play() else exo.play() }
    private fun pause(){ if(usingVlc)vlc?.pause() else exo.pause() }
    private fun seekTo(ms:Long){ val t=if(duration()>0)ms.coerceIn(0,duration()) else ms.coerceAtLeast(0); if(usingVlc)vlc?.setTime(t) else exo.seekTo(t) }
    private fun selectEngine(){ val uri=active?:return; val at=position(); AlertDialog.Builder(this).setTitle("Motor / Engine").setItems(arrayOf("Auto / Media3","LibVLC HW","LibVLC SW")){_,i->if(i==0)startExo(uri,at) else startVlc(uri,at,i==2)}.show() }
    private fun selectSpeed(){ val rates=floatArrayOf(.25f,.5f,.75f,1f,1.25f,1.5f,2f,3f,4f); AlertDialog.Builder(this).setTitle("Speed").setItems(rates.map { "${it}x" }.toTypedArray()){_,i->speed=rates[i]; runCatching { if(usingVlc)vlc?.setRate(speed) else exo.setPlaybackSpeed(speed) }}.show() }
    private fun loopPoint(){ when { aPoint==null -> aPoint=position(); bPoint==null && position()>(aPoint?:0) -> bPoint=position(); else -> { aPoint=null;bPoint=null } }; Toast.makeText(this,"A: ${aPoint ?: "—"} B: ${bPoint ?: "—"}",Toast.LENGTH_SHORT).show() }
    private fun save(){ active?.let { prefs.edit().putLong(it.toString(),position()).apply() } }
    override fun onSaveInstanceState(outState:Bundle){ super.onSaveInstanceState(outState); active?.let { outState.putString("uri",it.toString()) }; save() }
    override fun onStop(){ save(); if(!isInPictureInPictureMode)pause(); super.onStop() }
    override fun onPictureInPictureModeChanged(inPip:Boolean,config:android.content.res.Configuration){ super.onPictureInPictureModeChanged(inPip,config); for(i in 0 until root.childCount){ val child=root.getChildAt(i); if(child!==video)child.visibility=if(inPip)View.GONE else View.VISIBLE } }
    override fun onDestroy(){ handler.removeCallbacksAndMessages(null); save(); releaseVlc(); exoView.player=null; exo.release(); super.onDestroy() }
}
