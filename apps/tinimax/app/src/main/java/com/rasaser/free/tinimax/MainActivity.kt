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
import android.view.ViewGroup
import android.view.SurfaceView
import android.view.TextureView
import android.view.PixelCopy
import android.view.Gravity
import android.view.WindowInsetsController
import android.view.WindowManager
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.media.AudioManager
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
    private fun loc(key:String)=UiLanguage.text(this,key)
    override fun attachBaseContext(base:Context){super.attachBaseContext(UiLanguage.localized(base))}
    private fun selectLanguage(){
        val options=listOf(loc("System language"))+UiLanguage.names
        val selected=UiLanguage.codes.indexOf(UiLanguage.selected(this))+1
        AlertDialog.Builder(this).setTitle(loc("Language")).setSingleChoiceItems(options.toTypedArray(),selected){dialog,index->
            val code=if(index==0)"" else UiLanguage.codes[index-1]
            dialog.dismiss()
            if(code!=UiLanguage.selected(this)){UiLanguage.set(this,code);playback?.refreshLanguage();WidgetState.refresh(this);recreate()}
        }.setNegativeButton(loc("Kapat / Close"),null).show()
    }
    private fun dp(value:Int)=(value*resources.displayMetrics.density+.5f).toInt()
    private fun rounded(fill:Int,stroke:Int=0,radius:Int=12)=android.graphics.drawable.GradientDrawable().apply{
        setColor(fill);cornerRadius=dp(radius).toFloat()
        if(stroke!=0)setStroke(dp(1),stroke)
    }
    private lateinit var sourceRow:LinearLayout
    private lateinit var toolsRow:LinearLayout
    private lateinit var electric:ElectricMusicView
    private lateinit var trackClock:TextView
    private var landscapeLayout=false
    private var landscapeControls=true
    private var audioOnly=false
    private var classifiedUri:Uri?=null
    private var lastToolAudio:Boolean?=null
    private var premiumAllowed=false
    private var premiumDays=0
    private var premiumOwner=false
    private var lastPremiumCheck=0L
    private val uiPrefs by lazy {getSharedPreferences("player_ui",MODE_PRIVATE)}
    private var landscapeHideArmed=false
    private val hideLandscapeControls=Runnable {
        landscapeHideArmed=false
        if(!settingsOpen&&landscapeLayout&&!audioOnly&&!dragging&&playback?.playing()==true&&!locked&&!fullscreen&&!isInPictureInPictureMode){
            landscapeControls=false;applyChrome()
        }
    }
    private lateinit var brandHeader:LinearLayout
    private lateinit var brandFooter:TextView
    private lateinit var idleLogo:ImageView
    private lateinit var root: LinearLayout
    private lateinit var video: FrameLayout
    private lateinit var exoView: PlayerView
    private lateinit var vlcView: VLCVideoLayout
    private lateinit var status: TextView
    private lateinit var controls: LinearLayout
    private lateinit var pictureLayer: FrameLayout
    private lateinit var shade: View
    private lateinit var feedbackLabel: TextView
    private lateinit var unlock: Button
    private var zoom = 1f
    private var mirrored = false
    private var night = false
    private var locked = false
    private var fullscreen = false
    private var fitMode = 0
    private var lastVisualEngine = -1
    private var pendingSnapshot: Bitmap? = null
    private val audio by lazy { requireNotNull(getSystemService(AudioManager::class.java)) }
    private val hideFeedback = Runnable { feedbackLabel.visibility=View.GONE }
    private lateinit var seek: SeekBar
    private lateinit var toggle: Button
    private var playback: PlaybackService? = null
    private val fileManager by lazy { FileManagerUi(this,{uri->start(uri)},{uri->playback?.stopIfActive(uri)},{old,new->local.replaceUri(old,new);playback?.queue?.replaceReference(old,new)}) }
    private var pendingFileResult:Triple<Int,Int,Intent?>?=null
    private val vault by lazy { VaultUi(this,{uri->start(uri)},{playback?.stopPrivate()}) }
    private var bound = false
    private var pendingUri: Uri? = null
    private var subtitleTarget: Uri? = null
    private var pendingSubtitle: Pair<Int,Uri>? = null
    private val subtitleFolder by lazy {getSharedPreferences("subtitle_folder",MODE_PRIVATE)}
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
            pendingFileResult?.let{(code,result,data)->pendingFileResult=null;fileManager.result(code,result,data)}
            pendingSubtitle?.let{(code,uri)->pendingSubtitle=null;subtitleResult(code,uri)}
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
            if(android.os.SystemClock.elapsedRealtime()-lastPremiumCheck>=60000L)refreshPremium()
            if(service!=null){
                val uri=service.active
                if(classifiedUri!=uri){
                    classifiedUri=uri
                    audioOnly=uri?.let{u->
                        val mime=runCatching{contentResolver.getType(u)}.getOrNull()
                        val ext=service.title(u).substringAfterLast('.',"").lowercase(java.util.Locale.ROOT)
                        mime?.startsWith("audio/")==true||(!mime.orEmpty().startsWith("video/")&&ext in setOf("mp3","wav","flac","ogg","opus","aac","m4a","wma","ape","alac","aiff","amr","dsf","dff","mid","midi","ac3","dts"))
                    }?:false
                    landscapeControls=true;armLandscapeHide()
                    applyChrome()
                }
                idleLogo.visibility=if(uri==null)View.VISIBLE else View.GONE
                electric.visibility=if(uri!=null&&audioOnly&&uiPrefs.getBoolean("electric",true)&&!isInPictureInPictureMode)View.VISIBLE else View.GONE
                electric.setPlaying(electric.visibility==View.VISIBLE&&service.playing())
                electric.setAdvanced(premiumAllowed)
                if(lastToolAudio!=audioOnly){lastToolAudio=audioOnly;rebuildTools()}
                if(landscapeLayout&&!audioOnly&&uri!=null&&landscapeControls&&service.playing()&&!landscapeHideArmed&&!dragging)armLandscapeHide()
                trackClock.text=formatTime(position())+" / "+formatTime(duration())
                val engine=when(service.engine){0->"Media3";1->"VLC HW";else->"VLC SW"}
                val remaining=service.sleepRemaining()
                val label=if(uri==null)loc("TINIMAX • Offline") else engine+" • "+service.title(uri)+"  "+formatTime(position())+" / "+formatTime(duration())
                status.text=label+(if(remaining>0)"  ⏱ "+formatTime(remaining) else "")+(if(service.message.isNotBlank())"\n"+service.message else "")
            }
            if(service!=null && lastVisualEngine!=service.engine){lastVisualEngine=service.engine;applyTransform();applyFit()}
            toggle.text = if (service?.wantsPlay()==true) "❚❚" else "▶"
            toggle.contentDescription=loc(if(service?.wantsPlay()==true)"Pause" else "Play")
            handler.postDelayed(this, if(service?.active!=null)300L else 1000L)
        }
    }
    override fun onCreate(state: Bundle?) {
        setTheme(R.style.TinimaxTheme)
        super.onCreate(state)
        refreshPremium()
        root = LinearLayout(this).apply { tag="tinimax_root";orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(9,11,18)) }
        brandHeader=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(12),dp(6),dp(12),dp(6))
            addView(ImageView(this@MainActivity).apply{setImageResource(R.drawable.tinimax_logo);contentDescription="TINIMAX";scaleType=ImageView.ScaleType.FIT_CENTER},LinearLayout.LayoutParams(dp(56),dp(56)))
            val copy=LinearLayout(this@MainActivity).apply{orientation=LinearLayout.VERTICAL;setPaddingRelative(dp(12),0,0,0)}
            val heading=LinearLayout(this@MainActivity).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
            heading.addView(TextView(this@MainActivity).apply{text="TINIMAX";textSize=23f;setTypeface(null,android.graphics.Typeface.BOLD);setTextColor(0xFF67E8F9.toInt())},LinearLayout.LayoutParams(0,-2,1f))
            heading.addView(Button(this@MainActivity).apply{
                text="🌐 "+UiLanguage.code(this@MainActivity).uppercase(java.util.Locale.ROOT)+" ▾"
                tag="tinimax_language";contentDescription=loc("Language");isAllCaps=false;textSize=11f
                setPadding(dp(5),0,dp(5),0);minWidth=0;minimumWidth=0;minHeight=0;minimumHeight=0
                setTextColor(0xFF67E8F9.toInt());background=rounded(0xFF171F30.toInt(),0xFF29364A.toInt())
                setOnClickListener{selectLanguage()}
            },LinearLayout.LayoutParams(dp(66),dp(40)))
            copy.addView(heading)
            copy.addView(TextView(this@MainActivity).apply{text=loc("Gördüklerin ve duydukların ruhunu etkiler.");textSize=12f;maxLines=2;setTextColor(0xFFE2E8F0.toInt())})
            addView(copy,LinearLayout.LayoutParams(0,-2,1f))
        }
        root.addView(brandHeader)
        val source = LinearLayout(this)
        sourceRow=source
        button(source,loc("Dosya / File")) { openFile() }
        button(source,loc("Müzik / Music")) { library(false) }
        button(source,loc("Video")) { library(true) }
        button(source,"SD / USB"){fileManager.browse()}
        root.addView(source)
        status = TextView(this).apply { setTextColor(0xFF67E8F9.toInt()); text = loc("TINIMAX • Offline"); gravity = 17; textSize=12f;maxLines=2;ellipsize=android.text.TextUtils.TruncateAt.END;setPadding(dp(8),dp(3),dp(8),dp(3)) }
        root.addView(status)
        video = FrameLayout(this).apply { tag="tinimax_video";setBackgroundColor(Color.BLACK) }
        pictureLayer=FrameLayout(this).apply{clipChildren=true;clipToPadding=true}
        exoView=layoutInflater.inflate(R.layout.tinimax_player,pictureLayer,false) as PlayerView
        vlcView=VLCVideoLayout(this).apply{visibility=View.GONE}
        pictureLayer.addView(exoView,FrameLayout.LayoutParams(-1,-1))
        pictureLayer.addView(vlcView,FrameLayout.LayoutParams(-1,-1))
        video.addView(pictureLayer,FrameLayout.LayoutParams(-1,-1,Gravity.CENTER))
        idleLogo=ImageView(this).apply{setImageResource(R.drawable.tinimax_logo);scaleType=ImageView.ScaleType.FIT_CENTER;contentDescription="TINIMAX"}
        video.addView(idleLogo,FrameLayout.LayoutParams(dp(96),dp(96),Gravity.CENTER))
        electric=ElectricMusicView(this).apply{tag="tinimax_electric";visibility=View.GONE;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO}
        video.addView(electric,FrameLayout.LayoutParams(-1,-1))
        shade=View(this).apply{setBackgroundColor(0x55000000);visibility=View.GONE}
        video.addView(shade,FrameLayout.LayoutParams(-1,-1))
        val touch=View(this).apply{contentDescription=loc("Video gestures")}
        video.addView(touch,FrameLayout.LayoutParams(-1,-1))
        touch.setOnTouchListener(VideoGestures(this,object:VideoGestures.Actions{
            override fun position()=this@MainActivity.position()
            override fun duration()=this@MainActivity.duration()
            override fun seek(ms:Long)=seekTo(ms)
            override fun volume()=audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            override fun maxVolume()=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            override fun setVolume(value:Int){runCatching{audio.setStreamVolume(AudioManager.STREAM_MUSIC,value,0)}}
            override fun brightness():Float=window.attributes.screenBrightness.takeIf{it>=0f}?:runCatching{android.provider.Settings.System.getInt(contentResolver,android.provider.Settings.System.SCREEN_BRIGHTNESS)/255f}.getOrDefault(.5f)
            override fun setBrightness(value:Float){window.attributes=window.attributes.apply{screenBrightness=value}}
            override fun zoom(factor:Float){this@MainActivity.zoom=(this@MainActivity.zoom*factor).coerceIn(1f,4f);applyTransform();feedback(loc("Zoom")+" "+(this@MainActivity.zoom*100).toInt()+"%")}
            override fun feedback(value:String)=showFeedback(value)
            override fun tap(){if(landscapeLayout&&!fullscreen&&!locked){landscapeControls=!landscapeControls;applyChrome();armLandscapeHide()}else if(active!=null)toggleFullscreen()}
            override fun locked()=this@MainActivity.locked
        }))
        feedbackLabel=TextView(this).apply{setTextColor(Color.WHITE);setBackgroundColor(0xCC161B2B.toInt());textSize=20f;gravity=Gravity.CENTER;setPadding(24,14,24,14);visibility=View.GONE}
        video.addView(feedbackLabel,FrameLayout.LayoutParams(-2,-2,Gravity.CENTER))
        unlock=Button(this).apply{text=loc("🔒 Kilidi aç / Unlock");visibility=View.GONE;setOnClickListener{setLocked(false)}}
        video.addView(unlock,FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.END))
        video.addOnLayoutChangeListener{_,l,t,r,b,ol,ot,orr,ob->if(r-l!=orr-ol||b-t!=ob-ot)applyFit()}
        root.addView(video, LinearLayout.LayoutParams(-1,0,1f))
        controls = LinearLayout(this).apply { tag="tinimax_controls";orientation = LinearLayout.VERTICAL }
        seek = SeekBar(this).apply { max = 1000; setOnSeekBarChangeListener(object: SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(s: SeekBar) { dragging = true;handler.removeCallbacks(hideLandscapeControls);landscapeHideArmed=false }
            override fun onStopTrackingTouch(s: SeekBar) { if(duration()>0) seekTo(duration()*s.progress/1000); dragging=false;armLandscapeHide() }
            override fun onProgressChanged(s: SeekBar,p:Int,user:Boolean) {}
        }) }
        trackClock=TextView(this).apply{gravity=Gravity.CENTER;textSize=11f;setTextColor(0xFFE2E8F0.toInt());text="0:00 / 0:00"}
        controls.addView(trackClock)
        controls.addView(seek)
        val row=LinearLayout(this)
        button(row,"|◀"){playback?.previous()}.contentDescription=loc("Previous")
        button(row,"−10s"){seekTo((position()-10000).coerceAtLeast(0))}
        toggle=button(row,"▶"){if(playback?.wantsPlay()==true)pause()else play()}
        toggle.background=rounded(0xFF155E75.toInt(),0xFF67E8F9.toInt())
        toggle.textSize=19f
        button(row,"+10s"){seekTo(position()+10000)}
        button(row,"▶|"){playback?.next()}.contentDescription=loc("Next")
        controls.addView(row)
        toolsRow=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        controls.addView(toolsRow)
        rebuildTools()
        root.addView(controls)
        brandFooter=TextView(this).apply{text="RaSaSeR APPS & TECHNOLOGY";gravity=17;textSize=10f;setTextColor(0xFF94A3B8.toInt());setPadding(0,dp(4),0,dp(4))}
        root.addView(brandFooter)
        root.layoutDirection=if(UiLanguage.code(this)=="ar")View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        setContentView(root)
        root.addOnLayoutChangeListener{_,l,t,r,b,ol,ot,orr,ob->if(r-l!=orr-ol||b-t!=ob-ot)root.post{updateResponsiveLayout()}}
        root.post{updateResponsiveLayout()}
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(bars.left,bars.top,bars.right,bars.bottom)
            }
            insets
        }
        pendingUri=intent.data?.takeIf{(it.scheme=="content"||it.scheme=="file")&&it.authority!=packageName+".vault"}
        if(state!=null)pendingUri=null
    }
    override fun onStart(){
        super.onStart()
        refreshPremium()
        if(!bound)bound=bindService(Intent(this,PlaybackService::class.java),connection,Context.BIND_AUTO_CREATE)
        handler.removeCallbacks(tick);handler.post(tick)
    }
    override fun onNewIntent(intent:Intent){
        super.onNewIntent(intent);setIntent(intent)
        intent.data?.takeIf{(it.scheme=="content"||it.scheme=="file")&&it.authority!=packageName+".vault"}?.let{start(it)}
    }
    private fun button(row: LinearLayout, label: String, action: () -> Unit): Button =
        Button(this).apply {
            text=label;contentDescription=label;isAllCaps=false;textSize=11f
            setTextColor(0xFFE2E8F0.toInt());maxLines=2;gravity=Gravity.CENTER
            setPadding(dp(3),dp(2),dp(3),dp(2));minimumHeight=0;minHeight=0;minimumWidth=0;minWidth=0
            background=android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x3367E8F9),rounded(0xFF171F30.toInt(),0xFF29364A.toInt()),null)
            setOnClickListener{action();armLandscapeHide()}
            row.addView(this,LinearLayout.LayoutParams(0,dp(48),1f).apply{setMargins(dp(2),dp(2),dp(2),dp(2))})
        }
    private data class Tool(val id:String,val icon:String,val label:String,val action:()->Unit)
    private fun musicTools()=listOf(
        Tool("eq","≋",loc("Ekolayzer / Equalizer")){equalizer()},
        Tool("shuffle","⇄",loc("Karıştır")){playback?.queue?.let{it.toggleShuffle();toast(loc(if(it.shuffled)"Shuffle ON" else "Shuffle OFF"))}},
        Tool("repeat","↻",loc("Tekrar")){playback?.queue?.let{it.cycleRepeat();toast(loc("Repeat: ")+loc(it.repeat.name))}},
        Tool("sleep","◷",loc("Uyku zamanlayıcısı / Sleep timer")){selectSleep()},
        Tool("audio_track","♫",loc("Ses kanalı / Audio track")){selectAudioTrack()},
        Tool("audio_sync","±",loc("Ses gecikmesi / Audio sync")){audioSync()},
        Tool("music_speed","×",loc("Hız / Speed")){selectSpeed()},
        Tool("electric","ϟ",loc("Blue electricity")){uiPrefs.edit().putBoolean("electric",!uiPrefs.getBoolean("electric",true)).apply()}
    )
    private fun videoTools()=listOf(
        Tool("fullscreen","⛶",loc("Tam ekran / Fullscreen")){toggleFullscreen()},
        Tool("ratio","▣",loc("Ekran oranı / Aspect ratio")){selectFit()},
        Tool("subtitles","CC",loc("Altyazı / Subtitles")){subtitleOptions()},
        Tool("subtitle_sync","±",loc("Altyazı senkronu / Subtitle sync")){subtitleSync()},
        Tool("subtitle_style","Aa",loc("Altyazı görünümü / Subtitle appearance")){subtitleAppearance()},
        Tool("orientation","↷",loc("Ekran yönü / Orientation")){selectOrientation()},
        Tool("speed","×",loc("Hız / Speed")){selectSpeed()},
        Tool("ab","A-B","A-B"){loopPoint()},
        Tool("pip","▱","PiP"){if(active!=null&&playback?.isPrivate()!=true)runCatching{enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16,9)).build())}},
        Tool("mirror","⇋",loc("Aynala / Mirror")){mirrored=!mirrored;applyTransform();showFeedback(loc(if(mirrored)"Mirror ON" else "Mirror OFF"))},
        Tool("zoom","⊕",loc("Yakınlaştırmayı sıfırla / Reset zoom")){zoom=1f;applyTransform()},
        Tool("lock","🔒",loc("Ekranı kilitle / Lock")){setLocked(true)},
        Tool("night","☾",loc("Gece modu / Night")){night=!night;shade.visibility=if(night)View.VISIBLE else View.GONE},
        Tool("mute","♪",loc("Sessiz / Mute")){playback?.let{showFeedback(loc(if(it.toggleMute())"Mute ON" else "Mute OFF"))}},
        Tool("frame","▧",loc("Video karesi kaydet / Save frame")){captureFrame()},
        Tool("brightness","☀",loc("Parlaklığı sıfırla / Reset brightness")){window.attributes=window.attributes.apply{screenBrightness=-1f}},
        Tool("video_audio","≋",loc("Ses / Sound")){soundOptions()}
    )
    private fun generalTools()=listOf(
        Tool("file","▤",loc("Dosya / File")){openFile()},
        Tool("music","♫",loc("Müzik / Music")){library(false)},
        Tool("video","▣",loc("Video")){library(true)},
        Tool("storage","▥","SD / USB"){fileManager.browse()},
        Tool("favorites","♥",loc("Favoriler")){showSaved(local.favorites(),loc("Favoriler"))},
        Tool("favorite_add","♡+",loc("♥ Favoriler")){active?.takeUnless{it.authority==packageName+".vault"}?.let{toast(loc(if(local.toggleFavorite(it))"Favoriye eklendi" else "Favoriden çıkarıldı"))}},
        Tool("playlists","☷",loc("Listeler / Playlists")){showPlaylists()},
        Tool("playlist_add","＋",loc("Listeye ekle / Add to playlist")){addPlaylist()},
        Tool("vault","🔒",loc("🔒 Kasa")){vault.open()},
        Tool("engine","⚙",loc("Motor / Engine")){selectEngine()},
        Tool("file_actions","▤",loc("Dosya işlemleri / File actions")){active?.let{fileManager.menu(it)}?:toast(loc("Önce medya seç / Select media"))},
        Tool("widget","▦",loc("Widget tema / Theme")){widgetTheme()},
        Tool("language","◎",loc("Language")){selectLanguage()}
    )
    private fun isPremium(tool:Tool)=tool.id in setOf("eq","shuffle","repeat","sleep","audio_sync","music_speed","electric","speed","ab","pip","mirror","night","frame","video_audio","playlist_add","file_actions","widget","engine","favorite_add","subtitle_sync","subtitle_style")
    private fun selected(tool:Tool):Boolean=when(tool.id){
        "eq"->playback?.sound?.enabled==true
        "shuffle"->playback?.queue?.shuffled==true
        "repeat"->playback?.queue?.repeat?.name?.let{it!="OFF"}==true
        "electric"->uiPrefs.getBoolean("electric",true)
        "mirror"->mirrored
        "night"->night
        "fullscreen"->fullscreen
        "lock"->locked
        else->false
    }
    private fun refreshPremium(){
        val old=premiumAllowed
        val status=TrialAccess.status(this)
        premiumDays=status.remainingDays
        premiumOwner=OwnerPremium.active(this)
        premiumAllowed=premiumOwner||!status.expired
        lastPremiumCheck=android.os.SystemClock.elapsedRealtime()
        if(old!=premiumAllowed&&::toolsRow.isInitialized)rebuildTools()
        if(old&&!premiumAllowed){
            mirrored=false;zoom=1f;night=false
            if(::shade.isInitialized){shade.visibility=View.GONE;applyTransform()}
            if(locked)setLocked(false)
        }
    }
    private fun invokeTool(tool:Tool){
        refreshPremium()
        if(isPremium(tool)&&!premiumAllowed){premiumDialog();return}
        tool.action()
        handler.post{if(!isDestroyed&&!settingsOpen)rebuildTools()}
    }
    private fun rebuildTools(){
        if(!::toolsRow.isInitialized)return
        val previousScroll=(toolsRow.getChildAt(0) as? HorizontalScrollView)?.scrollX?:0
        toolsRow.removeAllViews()
        val horizontal=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false;isFillViewport=false}
        val icons=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        val items=(if(audioOnly)musicTools()+videoTools() else videoTools()+musicTools())+generalTools()
        items.forEach{tool->
            val restricted=isPremium(tool)&&!premiumAllowed
            val v=button(icons,tool.icon+(if(restricted)" 🔒" else "")){invokeTool(tool)}
            v.tag="tool_"+tool.id
            v.layoutParams=LinearLayout.LayoutParams(dp(53),dp(48)).apply{setMargins(dp(2),dp(2),dp(2),dp(2))}
            v.textSize=if(restricted)13f else 19f
            v.contentDescription=tool.label+(if(restricted)" · Premium" else "")
            v.tooltipText=v.contentDescription
            if(selected(tool)&&!restricted)v.background=rounded(0xFF155E75.toInt(),0xFF67E8F9.toInt())
            if(restricted)v.alpha=.6f
        }
        horizontal.addView(icons)
        toolsRow.addView(horizontal,LinearLayout.LayoutParams(0,-2,1f))
        horizontal.post{horizontal.scrollTo(previousScroll,0)}
        val settings=button(toolsRow,"⚙"){moreOptions()}
        settings.layoutParams=LinearLayout.LayoutParams(dp(52),dp(48)).apply{setMargins(dp(2),dp(2),dp(2),dp(2))}
        settings.textSize=23f;settings.contentDescription=loc("Settings");settings.tooltipText=loc("Settings")
    }
    private fun selectAudioTrack(){
        val choices=playback?.audioChoices().orEmpty()
        if(choices.isEmpty())toast(loc("Ses kanalı bulunamadı / No audio tracks"))
        else AlertDialog.Builder(this).setTitle(loc("Audio track")).setItems(choices.map{it.label}.toTypedArray()){_,i->choices[i].select()}.show()
    }
    private var settingsOpen=false
    private fun moreOptions(){premiumDialog()}
    private fun premiumDialog(){
        if(settingsOpen||isFinishing||isDestroyed)return
        refreshPremium()
        settingsOpen=true
        handler.removeCallbacks(hideLandscapeControls);landscapeHideArmed=false
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(20),dp(12),dp(20),dp(8))}
        val status=TextView(this).apply{
            text=if(premiumOwner)loc("Premium active") else if(premiumAllowed)loc("Trial days remaining")+": "+premiumDays else loc("Trial expired")
            textSize=20f;setTextColor(0xFF67E8F9.toInt())
        }
        panel.addView(status)
        panel.addView(TextView(this).apply{text=loc("Trial explanation");setPadding(0,dp(8),0,dp(14))})
        val input=EditText(this).apply{
            hint=loc("Promo code");setSingleLine(true);inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            filters=arrayOf(android.text.InputFilter.LengthFilter(64))
        }
        if(!premiumOwner)panel.addView(input)
        val notice=TextView(this).apply{text=loc("Activation internet");textSize=12f;setPadding(0,dp(8),0,dp(8))}
        panel.addView(notice)
        val dialog=AlertDialog.Builder(this).setTitle("⚙ "+loc("Settings")+" · Premium")
            .setView(ScrollView(this).apply{addView(panel)})
            .setNegativeButton(loc("Kapat / Close"),null)
            .apply{if(!premiumOwner)setPositiveButton(loc("Activate"),null)}.create()
        dialog.setOnDismissListener{settingsOpen=false;if(!isDestroyed)rebuildTools();armLandscapeHide()}
        dialog.show()
        if(!premiumOwner)dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
            val code=input.text.toString()
            if(code.isBlank()){notice.text=loc("Promo code");return@setOnClickListener}
            val button=dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            button.isEnabled=false;input.isEnabled=false;notice.text=loc("Checking code")
            val app=applicationContext
            Thread{
                val result=OwnerPremium.redeem(app,code)
                runOnUiThread{
                    if(!isDestroyed&&!isFinishing){
                        refreshPremium();playback?.refreshPremiumAccess()
                        if(dialog.isShowing){
                            input.text.clear();input.isEnabled=true;button.isEnabled=true
                            notice.text=loc(if(result.granted)"Premium active" else result.message)
                            if(result.granted){status.text=loc("Premium active");button.isEnabled=false;input.visibility=View.GONE}
                        }
                    }
                }
            }.start()
        }
    }
    private fun armLandscapeHide(){
        handler.removeCallbacks(hideLandscapeControls)
        landscapeHideArmed=!settingsOpen&&landscapeLayout&&!audioOnly&&active!=null&&landscapeControls
        if(landscapeHideArmed)handler.postDelayed(hideLandscapeControls,4000)
    }
    private fun updateResponsiveLayout(){
        if(!::brandFooter.isInitialized||root.width<=0||root.height<=0)return
        val next=root.width>root.height
        if(next!=landscapeLayout){
            landscapeLayout=next;landscapeControls=true
            (controls.parent as? ViewGroup)?.removeView(controls)
            if(next){
                controls.background=rounded(0xD9090B12.toInt(),0x553B82F6,12)
                video.addView(controls,FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM))
            }else{
                controls.background=null
                root.addView(controls,root.indexOfChild(brandFooter),LinearLayout.LayoutParams(-1,-2))
            }
            armLandscapeHide()
        }
        applyChrome()
    }
    private fun applyChrome(){
        if(!::brandFooter.isInitialized)return
        val hidden=locked||fullscreen||isInPictureInPictureMode
        val small=root.height>0&&root.height<dp(480)
        val mainVisible=!hidden&&!landscapeLayout
        brandHeader.visibility=if(mainVisible)View.VISIBLE else View.GONE
        sourceRow.visibility=if(mainVisible)View.VISIBLE else View.GONE
        status.visibility=if(mainVisible)View.VISIBLE else View.GONE
        brandFooter.visibility=if(mainVisible&&!small)View.VISIBLE else View.GONE
        controls.visibility=if(!hidden&&(!landscapeLayout||landscapeControls||audioOnly))View.VISIBLE else View.GONE
        unlock.visibility=if(locked&&!isInPictureInPictureMode)View.VISIBLE else View.GONE
        if(unlock.visibility==View.VISIBLE)unlock.bringToFront()
    }
    override fun onConfigurationChanged(newConfig:android.content.res.Configuration){
        super.onConfigurationChanged(newConfig)
        root.post{updateResponsiveLayout();applyFit()}
    }
    private fun openFile() {
        val i=Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type="*/*"; addCategory(Intent.CATEGORY_OPENABLE); putExtra(Intent.EXTRA_MIME_TYPES,arrayOf("audio/*","video/*")); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) }
        startActivityForResult(i,10)
    }
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode in 41..44){
            if(playback==null)pendingFileResult=Triple(requestCode,resultCode,data) else fileManager.result(requestCode,resultCode,data)
            return
        }
        if(requestCode==31||requestCode==32){vault.result(requestCode,resultCode,data?.data);return}
        if(requestCode==13||requestCode==14){
            if(resultCode==RESULT_OK)data?.data?.let{uri->
                runCatching{contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)}
                if(playback==null)pendingSubtitle=requestCode to uri else subtitleResult(requestCode,uri)
            }
            return
        }
        if(requestCode==12){
            val bitmap=pendingSnapshot;pendingSnapshot=null
            if(bitmap!=null){
                val uri=data?.data
                if(resultCode==RESULT_OK&&uri!=null){
                    scanner.execute{
                        val saved=runCatching{contentResolver.openOutputStream(uri)?.use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}==true}.getOrDefault(false)
                        bitmap.recycle()
                        runOnUiThread{if(!isDestroyed)toast(if(saved)loc("Kare kaydedildi / Saved") else loc("Kayıt başarısız / Save failed"))}
                    }
                }else bitmap.recycle()
            }
            return
        }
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
        status.text=loc("Medya taranıyor / Scanning")
        scanner.execute {
            val result=runCatching { local.scan(isVideo) }
            runOnUiThread {
                if (!isFinishing && !isDestroyed && generation==scanGeneration) {
                    status.text=active?.let { name(it) } ?: loc("TINIMAX • Offline")
                    result.onSuccess { items -> showLibrary(items,if(isVideo) loc("Video") else loc("Müzik / Music")) }
                        .onFailure { toast(loc("Media access")+": "+it.message) }
                }
            }
        }
    }
    private fun toast(text: String) = Toast.makeText(this,text,Toast.LENGTH_SHORT).show()
    private fun showLibrary(items: List<LocalMedia>, title: String) {
        if(items.isEmpty()) { toast(loc("Medya yok / No media")); return }
        val panel=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(16,8,16,8) }
        val search=EditText(this).apply { hint=loc("Ara / Search"); setSingleLine() }
        val folders=Spinner(this)
        val folderNames=listOf(loc("Tümü / All"))+items.map { it.folder }.distinct().sorted()
        folders.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,folderNames)
        val list=ListView(this)
        val sort=Spinner(this)
        sort.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,arrayOf(loc("Ad A–Z / Name"),loc("Ad Z–A"),loc("En yeni / Newest"),loc("En eski / Oldest"),loc("En büyük / Largest"),loc("En uzun / Longest")))
        panel.addView(search);panel.addView(folders);panel.addView(sort);panel.addView(list,LinearLayout.LayoutParams(-1,0,1f))
        var filtered=items
        fun filter() {
            val q=search.text.toString()
            val folder=folders.selectedItemPosition
            filtered=items.filter { (folder<=0 || it.folder==folderNames[folder]) && (it.name.contains(q,true)||it.folder.contains(q,true)) }
            filtered=when(sort.selectedItemPosition){
                1->filtered.sortedByDescending{it.name.lowercase()}
                2->filtered.sortedByDescending{it.modified}
                3->filtered.sortedBy{it.modified}
                4->filtered.sortedByDescending{it.bytes}
                5->filtered.sortedByDescending{it.duration}
                else->filtered.sortedBy{it.name.lowercase()}
            }
            list.adapter=ArrayAdapter(this,android.R.layout.simple_list_item_1,filtered.map { it.name+"  ·  "+formatTime(it.duration)+"  ·  "+android.text.format.Formatter.formatFileSize(this,it.bytes) })
        }
        val dialog=AlertDialog.Builder(this).setTitle(title).setView(panel).setNegativeButton(loc("Kapat / Close"),null).create()
        search.addTextChangedListener(object:TextWatcher {
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){filter()}
            override fun afterTextChanged(s:Editable?){}
        })
        folders.onItemSelectedListener=object:AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent:AdapterView<*>?,view:View?,position:Int,id:Long){filter()}
            override fun onNothingSelected(parent:AdapterView<*>?){}
        }
        sort.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{
            override fun onItemSelected(parent:AdapterView<*>?,view:View?,position:Int,id:Long){filter()}
            override fun onNothingSelected(parent:AdapterView<*>?){}
        }
        list.setOnItemLongClickListener{_,_,i,_->val chosen=filtered[i].uri;dialog.dismiss();fileManager.menu(chosen);true}
        list.setOnItemClickListener { _,_,i,_-> val chosen=filtered[i].uri;playback?.queue?.replace(filtered.map{it.uri},chosen);dialog.dismiss();start(chosen,false) }
        filter()
        dialog.show()
        dialog.window?.setLayout(-1,(resources.displayMetrics.heightPixels*.75f).toInt())
    }
    private fun showSaved(uris:List<Uri>,title:String) {
        if(uris.isEmpty()){toast(loc("Liste boş / Empty"));return}
        AlertDialog.Builder(this).setTitle(title).setItems(uris.map { name(it) }.toTypedArray()){_,i->playback?.queue?.replace(uris,uris[i]);start(uris[i],false)}.setNegativeButton(loc("Kapat / Close"),null).show()
    }
    private fun showPlaylists(){
        val names=local.playlists().keys.sorted()
        if(names.isEmpty()){toast(loc("Liste yok / No playlists"));return}
        AlertDialog.Builder(this).setTitle(loc("Listeler / Playlists")).setItems(names.toTypedArray()){_,i->
            val n=names[i]
            AlertDialog.Builder(this).setTitle(n).setItems(arrayOf(loc("Oynat / Play"),loc("Sil / Delete"))){_,action->
                if(action==0)showSaved(local.playlists()[n].orEmpty(),n)
                else AlertDialog.Builder(this).setMessage(loc("Liste silinsin mi? / Delete playlist?")).setPositiveButton(loc("Sil / Delete")){_,_->local.deletePlaylist(n)}.setNegativeButton(loc("İptal / Cancel"),null).show()
            }.show()
        }.show()
    }
    private fun addPlaylist(){
        val uri=active?:return
        if(uri.authority==packageName+".vault"){toast(loc("Özel dosya / Private media"));return}
        val input=EditText(this).apply{hint=loc("Liste adı / Playlist name");setSingleLine()}
        AlertDialog.Builder(this).setTitle(loc("Listeye ekle / Add to playlist")).setView(input).setPositiveButton(loc("Kaydet / Save")){_,_->if(input.text.isNotBlank()){local.addToPlaylist(input.text.toString(),uri);toast(loc("Kaydedildi / Saved"))}}.setNegativeButton(loc("İptal / Cancel"),null).show()
    }
    private fun formatTime(ms:Long):String {val sec=ms.coerceAtLeast(0)/1000;return "%d:%02d".format(sec/60,sec%60)}
    override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray) {
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        if(requestCode==11 && grantResults.firstOrNull()==PackageManager.PERMISSION_GRANTED) library(requestedVideo)
    }
    private fun name(uri:Uri):String = runCatching {
        contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment ?: loc("Media")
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
        AlertDialog.Builder(this).setTitle(loc("Motor / Engine")).setItems(arrayOf(loc("Auto / Media3"),"LibVLC HW","LibVLC SW")){_,i->playback?.chooseEngine(i)}.show()
    }
    private fun selectSpeed(){
        val rates=floatArrayOf(.25f,.5f,.75f,1f,1.25f,1.5f,2f,3f,4f)
        AlertDialog.Builder(this).setTitle(loc("Speed")).setItems(rates.map{it.toString()+"x"}.toTypedArray()){_,i->runCatching{playback?.changeSpeed(rates[i])}}.show()
    }
    private fun loopPoint(){playback?.let{toast(it.loopPoint())}}
    private fun showFeedback(value:String){
        feedbackLabel.text=value;feedbackLabel.visibility=View.VISIBLE
        handler.removeCallbacks(hideFeedback);handler.postDelayed(hideFeedback,1100)
    }
    private fun selectFit(){
        AlertDialog.Builder(this).setTitle(loc("Ekran oranı / Aspect ratio")).setSingleChoiceItems(arrayOf(loc("Sığdır / Fit"),loc("Kırp / Crop"),loc("Doldur / Fill"),"16:9","4:3"),fitMode){dialog,index->
            fitMode=index;zoom=1f;applyFit();applyTransform();dialog.dismiss()
        }.setNegativeButton(loc("Kapat / Close"),null).show()
    }
    private fun applyFit(){
        if(!::pictureLayer.isInitialized)return
        val vlc=playback?.engine?.let{it!=0}?:false
        val ratio=if(!vlc&&fitMode==3)16f/9 else if(!vlc&&fitMode==4)4f/3 else 0f
        val w=video.width;val h=video.height
        if(w>0&&h>0){
            val targetW=if(ratio>0)minOf(w,(h*ratio).toInt()) else -1
            val targetH=if(ratio>0)minOf(h,(w/ratio).toInt()) else -1
            val old=pictureLayer.layoutParams as FrameLayout.LayoutParams
            if(old.width!=targetW||old.height!=targetH)pictureLayer.layoutParams=FrameLayout.LayoutParams(targetW,targetH,Gravity.CENTER)
        }
        playback?.setVideoFit(if(ratio>0)2 else fitMode)
    }
    private fun findSurface(view:View):View?{
        if(view is TextureView || view is SurfaceView)return view
        if(view is ViewGroup)for(i in 0 until view.childCount){findSurface(view.getChildAt(i))?.let{return it}}
        return null
    }
    private fun applyTransform(){
        val sign=if(mirrored)-1f else 1f
        exoView.videoSurfaceView?.let{it.scaleX=sign*zoom;it.scaleY=zoom}
        vlcView.scaleX=sign*zoom;vlcView.scaleY=zoom
    }
    private fun toggleFullscreen(){
        fullscreen=!fullscreen;updateChrome()
    }
    private fun setLocked(value:Boolean){
        locked=value
        if(value)fullscreen=true
        else fullscreen=false
        updateChrome()
    }
    @Suppress("DEPRECATION")
    private fun updateChrome(){
        val hidden=locked||fullscreen||isInPictureInPictureMode
        applyChrome()
        if(Build.VERSION.SDK_INT>=30){
            window.insetsController?.let{controller->
                if(hidden){controller.systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE;controller.hide(WindowInsets.Type.systemBars())}
                else controller.show(WindowInsets.Type.systemBars())
            }
        }else window.decorView.systemUiVisibility=if(hidden)5894 else 0
    }
    override fun onBackPressed(){
        if(locked)setLocked(false)
        else if(fullscreen)toggleFullscreen()
        else if(landscapeLayout&&!landscapeControls){landscapeControls=true;applyChrome();armLandscapeHide()}
        else super.onBackPressed()
    }
    private fun videoOptions(){
        val labels=arrayOf(loc("Tam ekran / Fullscreen"),loc("Aynala / Mirror"),loc("Yakınlaştırmayı sıfırla / Reset zoom"),loc("Ekranı kilitle / Lock"),loc("Gece modu / Night"),loc("Sessiz / Mute"),loc("Video karesi kaydet / Save frame"),loc("Ekran yönü / Orientation"),loc("Parlaklığı sıfırla / Reset brightness"))
        AlertDialog.Builder(this).setTitle(loc("Video")).setItems(labels){_,i->when(i){
            0->toggleFullscreen()
            1->{mirrored=!mirrored;applyTransform();showFeedback(if(mirrored)loc("Mirror ON") else loc("Mirror OFF"))}
            2->{zoom=1f;applyTransform()}
            3->setLocked(true)
            4->{night=!night;shade.visibility=if(night)View.VISIBLE else View.GONE}
            5->playback?.let{showFeedback(if(it.toggleMute())loc("Mute ON") else loc("Mute OFF"))}
            6->captureFrame()
            7->selectOrientation()
            8->{window.attributes=window.attributes.apply{screenBrightness=-1f}}
        }}.show()
    }
    private fun selectOrientation(){
        val values=intArrayOf(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT)
        AlertDialog.Builder(this).setTitle(loc("Ekran yönü / Orientation")).setItems(arrayOf(loc("Otomatik / Auto"),loc("Yatay / Landscape"),loc("Dikey / Portrait"))){_,i->requestedOrientation=values[i]}.show()
    }
    private fun captureFrame(){
        if(playback?.isPrivate()==true){toast(loc("Özel medya korunuyor / Private media protected"));return}
        if(active==null){toast(loc("Video yok / No video"));return}
        val surface=if(playback?.engine==0)exoView.videoSurfaceView else findSurface(vlcView)
        if(surface==null||surface.width<=0||surface.height<=0){toast(loc("Video karesi yok / No frame"));return}
        fun ready(bitmap:Bitmap?){
            if(bitmap==null||isFinishing||isDestroyed){bitmap?.recycle();if(!isFinishing&&!isDestroyed)toast(loc("Kare alınamadı / Capture failed"));return}
            pendingSnapshot?.recycle();pendingSnapshot=bitmap
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply{type="image/png";addCategory(Intent.CATEGORY_OPENABLE);putExtra(Intent.EXTRA_TITLE,"TINIMAX-"+System.currentTimeMillis()+".png")},12)
        }
        when(surface){
            is TextureView->ready(runCatching{surface.bitmap}.getOrNull())
            is SurfaceView->{
                val scale=minOf(1f,1920f/maxOf(surface.width,surface.height))
                val bitmap=Bitmap.createBitmap((surface.width*scale).toInt().coerceAtLeast(1),(surface.height*scale).toInt().coerceAtLeast(1),Bitmap.Config.ARGB_8888)
                try{PixelCopy.request(surface,bitmap,{result->if(result==PixelCopy.SUCCESS)ready(bitmap)else{bitmap.recycle();ready(null)}},handler)}
                catch(e:Exception){bitmap.recycle();ready(null)}
            }
            else->ready(null)
        }
    }
    private fun subtitleOptions(){
        val service=playback?:return
        if(service.isPrivate()){toast(loc("Özel medya / Private media"));return}
        if(service.active==null||audioOnly){toast(loc("Önce video seç / Select video"));return}
        val choices=service.subtitleChoices()
        val labels=arrayOf(loc("Altyazı dili / Track")+(if(choices.size>1)" ("+(choices.size-1)+")" else " · "+loc("No subtitle track")),loc("Add subtitle file"),loc("Klasörde eşleştir / Find in folder"),loc("Zaman kaydırma / Sync"),loc("Görünüm / Appearance"))
        AlertDialog.Builder(this).setTitle(loc("Altyazı / Subtitles")).setItems(labels){_,i->
            when(i){
                0->chooseSubtitleTrack()
                1->pickSubtitleFile()
                2->{subtitleTarget=service.active;if(subtitleTarget==null){toast(loc("Önce video seç / Select video"));return@setItems}
                    val saved=subtitleFolder.getString("tree",null)
                    AlertDialog.Builder(this).setItems(if(saved!=null)arrayOf(loc("Kayıtlı klasör / Saved folder"),loc("Klasör seç / Choose folder")) else arrayOf(loc("Klasör seç / Choose folder"))){_,n->
                        if(saved!=null&&n==0)subtitleResult(14,Uri.parse(saved))
                        else startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),14)
                    }.show()}
                3->{refreshPremium();if(premiumAllowed)subtitleSync()else premiumDialog()}
                4->{refreshPremium();if(premiumAllowed)subtitleAppearance()else premiumDialog()}
            }
        }.show()
    }
    private fun pickSubtitleFile(){
        subtitleTarget=playback?.active?:return
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{
            type="*/*";addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        },13)
    }
    private fun chooseSubtitleTrack(){
        val service=playback?:return
        val choices=service.subtitleChoices()
        if(choices.size<=1){
            AlertDialog.Builder(this).setTitle(loc("Subtitles")).setMessage(loc("No embedded subtitles. Add a local subtitle file."))
                .setPositiveButton(loc("Add subtitle file")){_,_->pickSubtitleFile()}
                .setNeutralButton(loc("Klasörde eşleştir / Find in folder")){_,_->
                    subtitleTarget=service.active
                    startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),14)
                }.setNegativeButton(loc("Kapat / Close"),null).show()
        }else AlertDialog.Builder(this).setTitle(loc("Subtitles")).setItems(choices.map{it.label}.toTypedArray()){_,n->choices[n].select()}
            .setNeutralButton(loc("Add subtitle file")){_,_->pickSubtitleFile()}.show()
    }
    private fun subtitleResult(code:Int,uri:Uri){
        val target=subtitleTarget?:playback?.active?:return
        if(playback?.active!=target){toast(loc("Medya değişti / Media changed"));return}
        if(code==14){
            subtitleFolder.edit().putString("tree",uri.toString()).apply()
            val filename=playback?.title(target)?:return
            scanner.execute{
                val result=runCatching{SubtitleFiles.list(this,uri,filename)}
                runOnUiThread{
                    if(isDestroyed||playback?.active!=target)return@runOnUiThread
                    result.onSuccess{entries->
                        when(entries.size){
                            0->toast(loc("Eşleşen altyazı yok / No matching subtitle"))
                            1->importSubtitle(entries[0].uri,target)
                            else->AlertDialog.Builder(this).setTitle(loc("Altyazılar / Subtitles")).setItems(entries.map{it.name}.toTypedArray()){_,i->importSubtitle(entries[i].uri,target)}.show()
                        }
                    }.onFailure{toast(loc("Klasör okunamadı / Folder unavailable"))}
                }
            }
        }else importSubtitle(uri,target)
    }
    private fun importSubtitle(uri:Uri,target:Uri){
        scanner.execute{
            val result=runCatching{SubtitleFiles.import(this,uri)}
            runOnUiThread{
                result.onSuccess{file->
                    val service=playback
                    if(isDestroyed||service?.active!=target||!service.attachSubtitle(file)){file.delete();if(!isDestroyed)toast(loc("Medya değişti / Media changed"))}
                    else toast(loc("Altyazı eklendi / Subtitle attached"))
                }.onFailure{if(!isDestroyed)toast(it.message?:loc("Subtitle import failed"))}
            }
        }
    }
    private fun subtitleSync(){
        val service=playback?:return
        if(service.active==null)return
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(24,12,24,12)}
        val label=TextView(this)
        val seek=SeekBar(this).apply{max=400;progress=(service.subtitleDelay()/50+200).toInt()}
        fun refresh(){label.text=((seek.progress-200)*50).toString()+" ms"}
        seek.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onStartTrackingTouch(s:SeekBar){}
            override fun onStopTrackingTouch(s:SeekBar){}
            override fun onProgressChanged(s:SeekBar,p:Int,fromUser:Boolean){refresh()}
        })
        refresh();panel.addView(label);panel.addView(seek)
        panel.addView(TextView(this).apply{text=loc("±10 s · 50 ms. LibVLC required for nonzero delay.")})
        AlertDialog.Builder(this).setTitle(loc("Altyazı senkronu / Subtitle sync")).setView(panel)
            .setPositiveButton(loc("Uygula / Apply")){_,_->if(!service.setSubtitleDelay((seek.progress-200)*50L))toast(loc("Sync unavailable"))}
            .setNeutralButton(loc("Sıfırla / Reset")){_,_->service.setSubtitleDelay(0)}
            .setNegativeButton(loc("İptal / Cancel"),null).show()
    }
    private fun subtitleAppearance(){
        val service=playback?:return
        val prefs=service.subtitlePrefs
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(24,12,24,12)}
        fun choice(label:String,names:Array<String>,index:Int):Spinner{
            panel.addView(TextView(this).apply{text=label})
            return Spinner(this).apply{adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,names);setSelection(index.coerceAtLeast(0));panel.addView(this)}
        }
        fun slider(label:String,maxValue:Int,current:Int):SeekBar{
            panel.addView(TextView(this).apply{text=label})
            return SeekBar(this).apply{max=maxValue;progress=current;panel.addView(this)}
        }
        val colors=intArrayOf(Color.WHITE,Color.YELLOW,Color.CYAN,Color.GREEN)
        val backgrounds=intArrayOf(0xB0000000.toInt(),Color.BLACK,Color.TRANSPARENT)
        val fonts=arrayOf("sans-serif","serif","monospace")
        val color=choice(loc("Renk / Color"),arrayOf(loc("White"),loc("Yellow"),loc("Cyan"),loc("Green")),colors.indexOf(prefs.getInt("color",Color.WHITE)))
        val background=choice(loc("Arka plan / Background"),arrayOf(loc("Translucent"),loc("Black"),loc("Transparent")),backgrounds.indexOf(prefs.getInt("background",backgrounds[0])))
        val font=choice(loc("Yazı tipi / Font"),arrayOf(loc("Modern font"),loc("Classic font"),loc("Monospace font")),fonts.indexOf(prefs.getString("font","sans-serif")))
        val size=slider(loc("Boyut / Size"),75,((prefs.getFloat("size",.0533f)-.025f)*1000).toInt())
        val bottom=slider(loc("Alt boşluk / Bottom position"),43,((prefs.getFloat("bottom",.08f)-.02f)*100).toInt())
        val custom=CheckBox(this).apply{text=loc("Dosya biçimini geçersiz kıl / Override embedded style");isChecked=prefs.getBoolean("custom",false)}
        panel.addView(custom)
        panel.addView(TextView(this).apply{text=loc("Media3 text subtitles; VLC preserves native ASS/SSA styling.")})
        AlertDialog.Builder(this).setTitle(loc("Altyazı görünümü / Subtitle appearance")).setView(ScrollView(this).apply{addView(panel)})
            .setPositiveButton(loc("Kaydet / Save")){_,_->
                prefs.edit().putInt("color",colors[color.selectedItemPosition]).putInt("background",backgrounds[background.selectedItemPosition])
                    .putString("font",fonts[font.selectedItemPosition]).putFloat("size",.025f+size.progress/1000f)
                    .putFloat("bottom",.02f+bottom.progress/100f).putBoolean("custom",custom.isChecked).apply()
                service.applySubtitleStyle()
                if(service.engine!=0)toast(loc("Görünüm Media3 için kaydedildi / Style saved for Media3"))
            }.setNegativeButton(loc("İptal / Cancel"),null).show()
    }
    private fun soundOptions(){
        val service=playback?:return
        AlertDialog.Builder(this).setTitle(loc("Ses / Sound")).setItems(arrayOf(loc("Ekolayzer / Equalizer"),loc("Ses kanalı / Audio track"),loc("Ses gecikmesi / Audio sync"))){_,i->
            when(i){0->equalizer();1->{
                val choices=service.audioChoices()
                if(choices.isEmpty())toast(loc("Ses kanalı bulunamadı / No audio tracks"))
                else AlertDialog.Builder(this).setTitle(loc("Audio track")).setItems(choices.map{it.label}.toTypedArray()){_,n->choices[n].select()}.show()
            };2->audioSync()}
        }.show()
    }
    private fun audioSync(){
        val service=playback?:return
        if(service.active==null){toast(loc("Önce medya seç / Select media first"));return}
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(24,12,24,12)}
        val value=TextView(this)
        val slider=SeekBar(this).apply{max=200;progress=(service.currentAudioDelay()/50+100).toInt()}
        fun update(){value.text=((slider.progress-100)*50).toString()+" ms"}
        slider.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onStartTrackingTouch(s:SeekBar){}
            override fun onStopTrackingTouch(s:SeekBar){}
            override fun onProgressChanged(s:SeekBar,p:Int,fromUser:Boolean){update()}
        })
        update();panel.addView(value);panel.addView(slider)
        panel.addView(TextView(this).apply{text=loc("±5000 ms · 50 ms steps. Media3 → LibVLC when needed.")})
        AlertDialog.Builder(this).setTitle(loc("Ses senkronu / Audio sync")).setView(panel)
            .setPositiveButton(loc("Uygula / Apply")){_,_->if(!service.setAudioDelay((slider.progress-100)*50L))toast(loc("Audio sync unavailable"))}
            .setNeutralButton(loc("Sıfırla / Reset")){_,_->service.setAudioDelay(0)}
            .setNegativeButton(loc("İptal / Cancel"),null).show()
    }
    private fun equalizer(){
        val service=playback?:return
        val profile=service.sound
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(24,8,24,8)}
        val scroll=ScrollView(this).apply{addView(panel)}
        val info=TextView(this)
        val enabled=Switch(this).apply{text=loc("Ekolayzer / Equalizer");isChecked=profile.enabled}
        panel.addView(enabled);panel.addView(info)
        val presetNames=SoundProfile.PRESETS.keys.toList()
        val presetButton=Button(this).apply{text=loc("Hazır profiller / Presets")}
        panel.addView(presetButton)
        val sliders=mutableListOf<SeekBar>()
        val labels=mutableListOf<TextView>()
        var updating=false
        fun apply(){service.applySound();info.text=service.soundStatus}
        fun addSlider(title:String,maxValue:Int,current:Int,onChange:(Int)->Unit){
            val label=TextView(this).apply{text=title+": "+current}
            val seek=SeekBar(this).apply{max=maxValue;progress=current}
            labels.add(label);sliders.add(seek);panel.addView(label);panel.addView(seek)
            seek.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                override fun onStartTrackingTouch(s:SeekBar){}
                override fun onStopTrackingTouch(s:SeekBar){if(!updating)apply()}
                override fun onProgressChanged(s:SeekBar,p:Int,fromUser:Boolean){
                    label.text=title+": "+if(sliders.indexOf(s)<10)(p-12).toString()+" dB" else if(title==loc("Tiz / Treble"))(p-6).toString()+" dB" else p.toString()+"%"
                    if(fromUser&&!updating)onChange(p)
                }
            })
            label.text=title+": "+if(sliders.size<=10)(current-12).toString()+" dB" else if(title==loc("Tiz / Treble"))(current-6).toString()+" dB" else current.toString()+"%"
        }
        SoundProfile.FREQUENCIES.forEachIndexed{i,hz->
            val title=if(hz>=1000)(hz/1000).toInt().toString()+" kHz" else hz.toInt().toString()+" Hz"
            addSlider(title,24,profile.gains[i].toInt()+12){profile.gains[i]=(it-12).toFloat()}
        }
        addSlider(loc("Bas / Bass"),100,profile.bass){profile.bass=it}
        addSlider(loc("Tiz / Treble"),12,profile.treble+6){profile.treble=it-6}
        addSlider(loc("Sanal ses / Spatial"),100,profile.spatial){profile.spatial=it}
        fun refresh(){
            updating=true;enabled.isChecked=profile.enabled
            profile.gains.forEachIndexed{i,v->sliders[i].progress=v.toInt()+12}
            sliders[10].progress=profile.bass;sliders[11].progress=profile.treble+6;sliders[12].progress=profile.spatial
            updating=false;apply()
        }
        enabled.setOnCheckedChangeListener{_,checked->if(!updating){profile.enabled=checked;apply()}}
        presetButton.setOnClickListener{AlertDialog.Builder(this).setTitle(loc("Presets")).setItems(presetNames.map{loc(it)}.toTypedArray()){_,i->profile.preset(presetNames[i]);refresh()}.show()}
        panel.addView(Button(this).apply{text=loc("Profili kaydet / Save profile");setOnClickListener{
            val input=EditText(this@MainActivity).apply{hint=loc("Profile name");setSingleLine()}
            AlertDialog.Builder(this@MainActivity).setView(input).setPositiveButton(loc("Kaydet / Save")){_,_->profile.save(input.text.toString());toast(loc("Kaydedildi / Saved"))}.setNegativeButton(loc("İptal / Cancel"),null).show()
        }})
        panel.addView(Button(this).apply{text=loc("Profillerim / My profiles");setOnClickListener{
            val names=profile.customNames()
            if(names.isEmpty())toast(loc("Profil yok / No profiles"))
            else AlertDialog.Builder(this@MainActivity).setItems(names.toTypedArray()){_,i->
                val name=names[i]
                AlertDialog.Builder(this@MainActivity).setTitle(name).setItems(arrayOf(loc("Yükle / Load"),loc("Sil / Delete"))){_,action->if(action==0){profile.load(name);refresh()}else profile.delete(name)}.show()
            }.show()
        }})
        apply()
        AlertDialog.Builder(this).setTitle(loc("TINIMAX • Equalizer")).setView(scroll).setPositiveButton(loc("Tamam / OK")){_,_->apply()}.show()
    }
    private fun widgetTheme(){
        AlertDialog.Builder(this).setTitle(loc("Widget tema / Theme"))
            .setSingleChoiceItems(arrayOf(loc("Siyah / Black"),loc("Neon"),loc("Şeffaf / Transparent")),WidgetState.theme(this)){dialog,index->
                WidgetState.setTheme(this,index);dialog.dismiss()
            }.setNegativeButton(loc("Kapat / Close"),null).show()
    }
    private fun selectSleep(){
        val minutes=intArrayOf(0,5,10,15,30,45,60,90,120)
        AlertDialog.Builder(this).setTitle(loc("Uyku zamanlayıcısı / Sleep timer")).setItems(minutes.map{if(it==0)loc("Kapalı / Off") else it.toString()+" "+loc("min")}.toTypedArray()){_,i->
            playback?.setSleep(minutes[i]);toast(if(minutes[i]==0)loc("Timer off") else loc("Timer: ")+minutes[i]+" "+loc("min"))
        }.show()
    }
    override fun onStop(){
        vault.lock()
        electric.setPlaying(false)
        handler.removeCallbacks(hideLandscapeControls);landscapeHideArmed=false
        handler.removeCallbacks(tick)
        if(bound){playback?.detach();unbindService(connection);bound=false;playback=null}
        super.onStop()
    }
    override fun onPictureInPictureModeChanged(inPip:Boolean,config:android.content.res.Configuration){
        super.onPictureInPictureModeChanged(inPip,config);updateChrome()
    }
    override fun onDestroy(){ fileManager.close();vault.destroy();pendingSnapshot?.recycle();pendingSnapshot=null;scanGeneration++; scanner.shutdownNow(); handler.removeCallbacksAndMessages(null); super.onDestroy() }
}
