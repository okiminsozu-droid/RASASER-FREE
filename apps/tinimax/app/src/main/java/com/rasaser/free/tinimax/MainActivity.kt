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
import android.text.TextWatcher
import android.text.Editable
import android.view.WindowInsets
import java.util.concurrent.Executors
import androidx.media3.common.AudioAttributes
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
    private val local by lazy { LocalLibrary(this) }
    private val queue = PlaybackQueue<Uri>()
    private val scanner = Executors.newSingleThreadExecutor()
    private var scanGeneration = 0
    private var lastPosition = 0L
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
            if (playing()) lastPosition = position()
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
        val libraryRow = LinearLayout(this)
        button(libraryRow,"♥ Favoriler") { showSaved(local.favorites(),"Favoriler") }
        button(libraryRow,"Listeler / Lists") { showPlaylists() }
        button(libraryRow,"♥ +") { active?.let { toast(if(local.toggleFavorite(it)) "Favoriye eklendi" else "Favoriden çıkarıldı") } }
        root.addView(libraryRow)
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
        val queueRow = LinearLayout(this)
        button(queueRow,"|◀"){ queue.previous()?.let { start(it,false) } }
        button(queueRow,"▶|"){ queue.next()?.let { start(it,false) } }
        button(queueRow,"Karıştır"){ queue.toggleShuffle(); toast(if(queue.shuffled) "Shuffle ON" else "Shuffle OFF") }
        button(queueRow,"Tekrar"){ queue.cycleRepeat(); toast("Repeat: "+queue.repeat.name) }
        button(queueRow,"Liste +"){ addPlaylist() }
        controls.addView(queueRow)
        root.addView(controls)
        root.addView(TextView(this).apply { text="RaSaSeR APPS & TECHNOLOGY"; gravity=17; setTextColor(Color.LTGRAY) })
        setContentView(root)
        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(bars.left,bars.top,bars.right,bars.bottom)
            }
            insets
        }
        exo = ExoPlayer.Builder(this, DefaultRenderersFactory(this).setEnableDecoderFallback(true)).build()
        exo.setAudioAttributes(AudioAttributes.DEFAULT,true)
        exo.setHandleAudioBecomingNoisy(true)
        exoView.player=exo
        exo.addListener(object: Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if(!usingVlc) active?.let { startVlc(it,maxOf(position(),lastPosition),false) }
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (!usingVlc && state == Player.STATE_ENDED) onEnded()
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
        val generation=++scanGeneration
        status.text="Medya taranıyor / Scanning"
        scanner.execute {
            val result=runCatching { local.scan(isVideo) }
            runOnUiThread {
                if (!isFinishing && !isDestroyed && generation==scanGeneration) {
                    status.text=active?.let { name(it) } ?: "TINIMAX • Offline"
                    result.onSuccess { items -> showLibrary(items,if(isVideo) "Video" else "Müzik / Music") }
                        .onFailure { toast("Media access: "+it.message) }
                }
            }
        }
    }
    private fun toast(text: String) = Toast.makeText(this,text,Toast.LENGTH_SHORT).show()
    private fun showLibrary(items: List<LocalMedia>, title: String) {
        if(items.isEmpty()) { toast("Medya yok / No media"); return }
        val panel=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(16,8,16,8) }
        val search=EditText(this).apply { hint="Ara / Search"; setSingleLine() }
        val folders=Spinner(this)
        val folderNames=listOf("Tümü / All")+items.map { it.folder }.distinct().sorted()
        folders.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,folderNames)
        val list=ListView(this)
        panel.addView(search);panel.addView(folders);panel.addView(list,LinearLayout.LayoutParams(-1,0,1f))
        var filtered=items
        fun filter() {
            val q=search.text.toString()
            val folder=folders.selectedItemPosition
            filtered=items.filter { (folder<=0 || it.folder==folderNames[folder]) && (it.name.contains(q,true)||it.folder.contains(q,true)) }
            list.adapter=ArrayAdapter(this,android.R.layout.simple_list_item_1,filtered.map { it.name+"  ·  "+formatTime(it.duration) })
        }
        val dialog=AlertDialog.Builder(this).setTitle(title).setView(panel).setNegativeButton("Kapat / Close",null).create()
        search.addTextChangedListener(object:TextWatcher {
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){filter()}
            override fun afterTextChanged(s:Editable?){}
        })
        folders.onItemSelectedListener=object:AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent:AdapterView<*>?,view:View?,position:Int,id:Long){filter()}
            override fun onNothingSelected(parent:AdapterView<*>?){}
        }
        list.setOnItemClickListener { _,_,i,_-> val chosen=filtered[i].uri;queue.replace(filtered.map{it.uri},chosen);dialog.dismiss();start(chosen,false) }
        filter()
        dialog.show()
        dialog.window?.setLayout(-1,(resources.displayMetrics.heightPixels*.75f).toInt())
    }
    private fun showSaved(uris:List<Uri>,title:String) {
        if(uris.isEmpty()){toast("Liste boş / Empty");return}
        AlertDialog.Builder(this).setTitle(title).setItems(uris.map { name(it) }.toTypedArray()){_,i->queue.replace(uris,uris[i]);start(uris[i],false)}.setNegativeButton("Kapat / Close",null).show()
    }
    private fun showPlaylists(){
        val names=local.playlists().keys.sorted()
        if(names.isEmpty()){toast("Liste yok / No playlists");return}
        AlertDialog.Builder(this).setTitle("Listeler / Playlists").setItems(names.toTypedArray()){_,i->
            val n=names[i]
            AlertDialog.Builder(this).setTitle(n).setItems(arrayOf("Oynat / Play","Sil / Delete")){_,action->
                if(action==0)showSaved(local.playlists()[n].orEmpty(),n)
                else AlertDialog.Builder(this).setMessage("Liste silinsin mi? / Delete playlist?").setPositiveButton("Sil / Delete"){_,_->local.deletePlaylist(n)}.setNegativeButton("İptal / Cancel",null).show()
            }.show()
        }.show()
    }
    private fun addPlaylist(){
        val uri=active?:return
        val input=EditText(this).apply{hint="Liste adı / Playlist name";setSingleLine()}
        AlertDialog.Builder(this).setTitle("Listeye ekle / Add to playlist").setView(input).setPositiveButton("Kaydet / Save"){_,_->if(input.text.isNotBlank()){local.addToPlaylist(input.text.toString(),uri);toast("Kaydedildi / Saved")}}.setNegativeButton("İptal / Cancel",null).show()
    }
    private fun formatTime(ms:Long):String {val sec=ms.coerceAtLeast(0)/1000;return "%d:%02d".format(sec/60,sec%60)}
    private fun onEnded(){
        val uri=active?:return
        prefs.edit().remove(uri.toString()).apply()
        val next=queue.next(true) ?: return
        active=null
        prefs.edit().remove(next.toString()).apply()
        start(next,false)
    }
    override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray) {
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        if(requestCode==11 && grantResults.firstOrNull()==PackageManager.PERMISSION_GRANTED) library(requestedVideo)
    }
    private fun name(uri:Uri):String = runCatching {
        contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment ?: "Media"
    private fun start(uri:Uri, resetQueue:Boolean=true) {
        save()
        if(resetQueue)queue.replace(listOf(uri),uri)
        active=uri; aPoint=null; bPoint=null; speed=1f;lastPosition=0
        startExo(uri,prefs.getLong(uri.toString(),0))
    }
    private fun startExo(uri:Uri,at:Long) {
        usingVlc=false; software=false; releaseVlc(); exoView.visibility=View.VISIBLE; vlcView.visibility=View.GONE
        lastPosition=at
        status.text="Media3 • "+name(uri)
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
            resumePending=at; lastPosition=at
            p.setEventListener { e ->
                if(vlc===p) when(e.type) {
                    MediaPlayer.Event.Playing -> { resumePending?.let { if(it>0)p.setTime(it) }; resumePending=null; p.setRate(speed) }
                    MediaPlayer.Event.EncounteredError -> { if(!sw) handler.post { if(vlc===p)startVlc(uri,maxOf(lastPosition,position()),true) } else status.text="Desteklenmeyen medya / Cannot decode" }
                    MediaPlayer.Event.EndReached -> handler.post { if(vlc===p)onEnded() }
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
    private fun seekTo(ms:Long){ val t=if(duration()>0)ms.coerceIn(0,duration()) else ms.coerceAtLeast(0); lastPosition=t; if(usingVlc)vlc?.setTime(t) else exo.seekTo(t) }
    private fun selectEngine(){ val uri=active?:return; val at=position(); AlertDialog.Builder(this).setTitle("Motor / Engine").setItems(arrayOf("Auto / Media3","LibVLC HW","LibVLC SW")){_,i->if(i==0)startExo(uri,at) else startVlc(uri,at,i==2)}.show() }
    private fun selectSpeed(){ val rates=floatArrayOf(.25f,.5f,.75f,1f,1.25f,1.5f,2f,3f,4f); AlertDialog.Builder(this).setTitle("Speed").setItems(rates.map { "${it}x" }.toTypedArray()){_,i->speed=rates[i]; runCatching { if(usingVlc)vlc?.setRate(speed) else exo.setPlaybackSpeed(speed) }}.show() }
    private fun loopPoint(){ when { aPoint==null -> aPoint=position(); bPoint==null && position()>(aPoint?:0) -> bPoint=position(); else -> { aPoint=null;bPoint=null } }; Toast.makeText(this,"A: ${aPoint ?: "—"} B: ${bPoint ?: "—"}",Toast.LENGTH_SHORT).show() }
    private fun save(){ active?.let { val at=position(); val d=duration(); val e=prefs.edit(); if(d>0 && at>=d-1000) e.remove(it.toString()) else e.putLong(it.toString(),at); e.apply() } }
    override fun onSaveInstanceState(outState:Bundle){ super.onSaveInstanceState(outState); active?.let { outState.putString("uri",it.toString()) }; save() }
    override fun onStop(){ save(); if(!isInPictureInPictureMode)pause(); super.onStop() }
    override fun onPictureInPictureModeChanged(inPip:Boolean,config:android.content.res.Configuration){ super.onPictureInPictureModeChanged(inPip,config); for(i in 0 until root.childCount){ val child=root.getChildAt(i); if(child!==video)child.visibility=if(inPip)View.GONE else View.VISIBLE } }
    override fun onDestroy(){ scanGeneration++; scanner.shutdownNow(); handler.removeCallbacksAndMessages(null); save(); releaseVlc(); exoView.player=null; exo.release(); super.onDestroy() }
}
