package com.rasaser.free.tinimax

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.Context
import android.content.ComponentName
import android.content.ServiceConnection
import android.os.IBinder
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
    private var playback: PlaybackService? = null
    private var bound = false
    private var pendingUri: Uri? = null
    private val active get() = playback?.active
    private val local by lazy { LocalLibrary(this) }
    private val scanner = Executors.newSingleThreadExecutor()
    private var scanGeneration = 0
    private var dragging = false
    private val handler = Handler(Looper.getMainLooper())
    private val connection = object: ServiceConnection {
        override fun onServiceConnected(name:ComponentName?,binder:IBinder?){
            playback=(binder as? PlaybackService.LocalBinder)?.service
            playback?.attach(exoView,vlcView)
            pendingUri?.let{uri->pendingUri=null;start(uri)}
        }
        override fun onServiceDisconnected(name:ComponentName?){playback=null}
    }
    private val tick = object : Runnable {
        override fun run() {
            if (!dragging) {
                val d = duration()
                seek.progress = if (d > 0) ((position().coerceIn(0,d) * 1000) / d).toInt() else 0
            }
            val service=playback
            if(service!=null){
                val uri=service.active
                val engine=when(service.engine){0->"Media3";1->"VLC HW";else->"VLC SW"}
                val remaining=service.sleepRemaining()
                val label=if(uri==null)"TINIMAX • Offline" else engine+" • "+service.title(uri)+"  "+formatTime(position())+" / "+formatTime(duration())
                status.text=label+(if(remaining>0)"  ⏱ "+formatTime(remaining) else "")+(if(service.message.isNotBlank())"\n"+service.message else "")
            }
            toggle.text = if (service?.wantsPlay()==true) "❚❚" else "▶"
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
        toggle = button(row,"▶"){ if(playback?.wantsPlay()==true) pause() else play() }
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
        button(queueRow,"|◀"){ playback?.previous() }
        button(queueRow,"▶|"){ playback?.next() }
        button(queueRow,"Karıştır"){ playback?.queue?.let{it.toggleShuffle();toast(if(it.shuffled) "Shuffle ON" else "Shuffle OFF")} }
        button(queueRow,"Tekrar"){ playback?.queue?.let{it.cycleRepeat();toast("Repeat: "+it.repeat.name)} }
        button(queueRow,"Liste +"){ addPlaylist() }
        controls.addView(queueRow)
        val sleepRow=LinearLayout(this)
        button(sleepRow,"⏱ Uyku / Sleep"){selectSleep()}
        controls.addView(sleepRow)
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
        pendingUri=intent.data?.takeIf{it.scheme=="content"||it.scheme=="file"}
        if(state!=null)pendingUri=null
    }
    override fun onStart(){
        super.onStart()
        if(!bound)bound=bindService(Intent(this,PlaybackService::class.java),connection,Context.BIND_AUTO_CREATE)
        handler.removeCallbacks(tick);handler.post(tick)
    }
    override fun onNewIntent(intent:Intent){
        super.onNewIntent(intent);setIntent(intent)
        intent.data?.takeIf{it.scheme=="content"||it.scheme=="file"}?.let{start(it)}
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
        list.setOnItemClickListener { _,_,i,_-> val chosen=filtered[i].uri;playback?.queue?.replace(filtered.map{it.uri},chosen);dialog.dismiss();start(chosen,false) }
        filter()
        dialog.show()
        dialog.window?.setLayout(-1,(resources.displayMetrics.heightPixels*.75f).toInt())
    }
    private fun showSaved(uris:List<Uri>,title:String) {
        if(uris.isEmpty()){toast("Liste boş / Empty");return}
        AlertDialog.Builder(this).setTitle(title).setItems(uris.map { name(it) }.toTypedArray()){_,i->playback?.queue?.replace(uris,uris[i]);start(uris[i],false)}.setNegativeButton("Kapat / Close",null).show()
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
    override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray) {
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        if(requestCode==11 && grantResults.firstOrNull()==PackageManager.PERMISSION_GRANTED) library(requestedVideo)
    }
    private fun name(uri:Uri):String = runCatching {
        contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment ?: "Media"
    private fun start(uri:Uri,resetQueue:Boolean=true){
        val service=playback
        if(service==null){pendingUri=uri;return}
        service.open(uri,resetQueue)
    }
    private fun position():Long=playback?.position()?:0
    private fun duration():Long=playback?.duration()?:0
    private fun play(){playback?.play()}
    private fun pause(){playback?.pause()}
    private fun seekTo(ms:Long){playback?.seekTo(ms)}
    private fun selectEngine(){
        if(active==null)return
        AlertDialog.Builder(this).setTitle("Motor / Engine").setItems(arrayOf("Auto / Media3","LibVLC HW","LibVLC SW")){_,i->playback?.chooseEngine(i)}.show()
    }
    private fun selectSpeed(){
        val rates=floatArrayOf(.25f,.5f,.75f,1f,1.25f,1.5f,2f,3f,4f)
        AlertDialog.Builder(this).setTitle("Speed").setItems(rates.map{it.toString()+"x"}.toTypedArray()){_,i->runCatching{playback?.changeSpeed(rates[i])}}.show()
    }
    private fun loopPoint(){playback?.let{toast(it.loopPoint())}}
    private fun selectSleep(){
        val minutes=intArrayOf(0,5,10,15,30,45,60,90,120)
        AlertDialog.Builder(this).setTitle("Uyku zamanlayıcısı / Sleep timer").setItems(minutes.map{if(it==0)"Kapalı / Off" else it.toString()+" min"}.toTypedArray()){_,i->
            playback?.setSleep(minutes[i]);toast(if(minutes[i]==0)"Timer off" else "Timer: "+minutes[i]+" min")
        }.show()
    }
    override fun onStop(){
        handler.removeCallbacks(tick)
        if(bound){playback?.detach();unbindService(connection);bound=false;playback=null}
        super.onStop()
    }
    override fun onPictureInPictureModeChanged(inPip:Boolean,config:android.content.res.Configuration){ super.onPictureInPictureModeChanged(inPip,config); for(i in 0 until root.childCount){ val child=root.getChildAt(i); if(child!==video)child.visibility=if(inPip)View.GONE else View.VISIBLE } }
    override fun onDestroy(){ scanGeneration++; scanner.shutdownNow(); handler.removeCallbacksAndMessages(null); super.onDestroy() }
}
