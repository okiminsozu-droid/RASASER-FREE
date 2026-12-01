package com.rasaser.free.tinimax

import android.app.*
import android.content.*
import android.media.*
import android.media.audiofx.Equalizer
import android.media.audiofx.BassBoost
import android.media.audiofx.Virtualizer
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.*
import android.provider.OpenableColumns
import android.view.View
import android.graphics.Color
import android.graphics.Typeface
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.common.MimeTypes
import java.io.File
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
class PlaybackService : Service() {
    private fun loc(key:String)=UiLanguage.text(this,key)
    inner class LocalBinder : Binder() { val service get() = this@PlaybackService }
    private val binder = LocalBinder()
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("positions", MODE_PRIVATE) }
    val sound by lazy { SoundProfile(this) }
    private var androidEq: Equalizer? = null
    private var androidBass: BassBoost? = null
    private var androidSpatial: Virtualizer? = null
    private var effectSession = -1
    private var audioDelayMs = 0L
    private var subtitleDelayMs = 0L
    private var externalSubtitle: File? = null
    private var subtitleApplied = false
    private var subtitlesOff = false
    val subtitlePrefs by lazy { getSharedPreferences("subtitle_style",MODE_PRIVATE) }
    var soundStatus = ""
        private set
    private lateinit var exo: ExoPlayer
    private lateinit var session: MediaSession
    private lateinit var audio: AudioManager
    private lateinit var focus: AudioFocusRequest
    private lateinit var wake: PowerManager.WakeLock
    private var lib: LibVLC? = null
    private var vlc: MediaPlayer? = null
    private var exoView: PlayerView? = null
    private var vlcView: VLCVideoLayout? = null
    private var attachedVlc = false
    private var foreground = false
    private var hasFocus = false
    private var requestedPlay = false
    private var resumeAfterFocus = false
    private var lastPosition = 0L
    private var pendingSeek: Long? = null
    private var lastNotification = ""
    private var cachedUri: Uri? = null
    private var cachedTitle = ""
    private var lastSavedAt = 0L
    private var lastPublishedAt = 0L
    private var premiumCheckAt=0L
    private var premiumCached=false
    private fun premiumAccess():Boolean{
        val now=SystemClock.elapsedRealtime()
        if(premiumCheckAt==0L||now-premiumCheckAt>=30000){premiumCached=OwnerPremium.active(this)||!TrialAccess.status(this).expired;premiumCheckAt=now}
        return premiumCached
    }
    fun refreshPremiumAccess(){premiumCheckAt=0L;if(active!=null&&premiumAccess())applySound()}
    private fun enforceFreeMode(){
        if(premiumAccess())return
        if(speed!=1f){speed=1f;runCatching{if(engine==0)exo.setPlaybackSpeed(1f)else vlc?.setRate(1f)}}
        a=null;b=null;sleepUntil=0
        if(queue.shuffled)queue.toggleShuffle()
        queue.repeat=PlaybackQueue.Repeat.OFF
        if(audioDelayMs!=0L){audioDelayMs=0;vlc?.setAudioDelay(0)}
        if(subtitleDelayMs!=0L){subtitleDelayMs=0;vlc?.setSpuDelay(0)}
        if(effectSession!=-1||nativePremiumEffect){releaseEffects();runCatching{vlc?.setEqualizer(null)};nativePremiumEffect=false}
    }
    private var nativePremiumEffect=false
    private var switchGeneration = 0L
    private var sleepUntil = 0L
    private var pausedSince = 0L
    private var a: Long? = null
    private var b: Long? = null
    val queue = PlaybackQueue<Uri>()
    var active: Uri? = null
        private set
    var engine = 0
        private set
    private var muted = false
    private var videoFit = 0
    var speed = 1f
        private set
    var message = ""
        private set

    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) { pause() }
    }
    override fun onCreate() {
        super.onCreate()
        audio = requireNotNull(getSystemService(AudioManager::class.java))
        wake = requireNotNull(getSystemService(PowerManager::class.java)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"TINIMAX:Playback").apply { setReferenceCounted(false) }
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setOnAudioFocusChangeListener({ change ->
                when(change) {
                    AudioManager.AUDIOFOCUS_LOSS -> { resumeAfterFocus=false; pause() }
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                        resumeAfterFocus=requestedPlay; pauseInternal(false)
                    }
                    AudioManager.AUDIOFOCUS_GAIN -> { hasFocus=true; if(resumeAfterFocus){resumeAfterFocus=false;play()} }
                }
            },handler).setWillPauseWhenDucked(true).build()
        val filter=IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if(Build.VERSION.SDK_INT>=33)registerReceiver(noisy,filter,Context.RECEIVER_NOT_EXPORTED) else registerReceiver(noisy,filter)
        exo = ExoPlayer.Builder(this, DefaultRenderersFactory(this).setEnableDecoderFallback(true)).build()
        exo.setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT,false)
        exo.addListener(object:Player.Listener{
            override fun onAudioSessionIdChanged(audioSessionId:Int){if(engine==0)applySound()}
            override fun onPlayerError(error:PlaybackException){
                val uri=active?:return
                val generation=switchGeneration
                if(engine==0)handler.post{
                    if(engine==0&&active==uri&&switchGeneration==generation)switch(uri,1,maxOf(position(),lastPosition))
                }
            }
            override fun onPlaybackStateChanged(state:Int){if(engine==0 && state==Player.STATE_ENDED)ended()}
        })
        val manager=requireNotNull(getSystemService(NotificationManager::class.java))
        manager.createNotificationChannel(NotificationChannel(CHANNEL,loc("TINIMAX playback"),NotificationManager.IMPORTANCE_LOW))
        session=MediaSession(this,"TINIMAX").apply {
            setCallback(object:MediaSession.Callback(){
                override fun onPlay(){play()}
                override fun onPause(){pause()}
                override fun onStop(){stopPlayback()}
                override fun onSkipToNext(){next()}
                override fun onSkipToPrevious(){previous()}
                override fun onSeekTo(pos:Long){seekTo(pos)}
            },handler)
            setSessionActivity(openApp())
            isActive=true
        }
        WidgetState.publish(this,null,"",false);WidgetState.refresh(this)
    }
    override fun onBind(intent:Intent?):IBinder=binder
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        when(intent?.action){
            "start" -> if(active!=null) promote()
            "play" -> play()
            "pause" -> pause()
            "next" -> next()
            "previous" -> previous()
            "stop" -> stopPlayback()
            "widget_toggle" -> if(active!=null&&!isPrivate()){if(requestedPlay)pause()else play()}
            "widget_previous" -> if(active!=null&&!isPrivate())previous()
            "widget_next" -> if(active!=null&&!isPrivate())next()
        }
        if(active==null){WidgetState.publish(this,null,"",false);WidgetState.refresh(this);stopSelf()}
        return START_NOT_STICKY
    }
    private fun promote(){
        if(active==null)return
        if(!foreground){
            startForeground(ID,notification())
            foreground=true
        }
        publish(true)
    }
    fun refreshLanguage(){
        val manager=getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(NotificationChannel(CHANNEL,loc("TINIMAX playback"),NotificationManager.IMPORTANCE_LOW))
        if(active!=null&&sound.enabled)applySound()
        publish(true)
    }
    fun isPrivate(uri:Uri?=active)=uri?.authority==packageName+".vault"
    fun stopPrivate(){if(isPrivate())stopPlayback()}
    fun stopIfActive(uri:Uri){if(active==uri)stopPlayback()}
    fun open(uri:Uri,resetQueue:Boolean=true){
        if(uri.scheme!="content" && uri.scheme!="file")return
        if(isPrivate(uri)&&!VaultKeys.unlocked())return
        enforceFreeMode()
        save()
        if(resetQueue||isPrivate(uri))queue.replace(listOf(uri),uri)
        val oldSubtitle=externalSubtitle;externalSubtitle=null;subtitleDelayMs=0;subtitlesOff=false
        active=uri; a=null;b=null;speed=1f;lastPosition=0;pausedSince=0;audioDelayMs=0
        requestedPlay=true
        try {
            if(!foreground)startService(Intent(this,PlaybackService::class.java).setAction("start"))
            promote()
        } catch(e:Exception){ requestedPlay=false;message="Foreground playback: "+e.message }
        if(requestedPlay && !requestFocus()){requestedPlay=false;message=loc("Audio focus unavailable")}
        val failure=message
        switch(uri,0,if(isPrivate(uri))0 else prefs.getLong(uri.toString(),0))
        oldSubtitle?.delete()
        scheduleTick()
        if(!requestedPlay){pausedSince=SystemClock.elapsedRealtime();if(failure.isNotBlank())message=failure}
    }
    private fun requestFocus():Boolean{
        if(hasFocus)return true
        hasFocus=audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return hasFocus
    }
    fun chooseEngine(value:Int){active?.let{switch(it,value,position())}}
    private fun switch(uri:Uri,mode:Int,at:Long){
        switchGeneration++;engine=mode;lastPosition=at;pendingSeek=null;message="";subtitleApplied=false;releaseEffects();exo.stop();releaseVlc()
        if(mode==0){
            val item=MediaItem.Builder().setUri(uri)
            externalSubtitle?.let{file->
                val mime=when(file.extension.lowercase()){
                    "srt"->MimeTypes.APPLICATION_SUBRIP
                    "vtt"->MimeTypes.TEXT_VTT
                    else->MimeTypes.TEXT_SSA
                }
                item.setSubtitleConfigurations(listOf(MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(file))
                    .setMimeType(mime).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()))
            }
            exo.trackSelectionParameters=exo.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT,subtitlesOff).build()
            exo.setMediaItem(item.build(),at.coerceAtLeast(0))
            exo.setPlaybackSpeed(speed)
            exo.prepare();exo.playWhenReady=requestedPlay
        }else{
            try{
                val core=LibVLC(this,arrayListOf<String>());lib=core
                val player=MediaPlayer(core);vlc=player
                pendingSeek=at
                player.setEventListener{event->
                    if(vlc===player)when(event.type){
                        MediaPlayer.Event.Playing->{pendingSeek?.let{if(it>0)player.setTime(it)};pendingSeek=null;player.setRate(speed);player.setAudioDelay(audioDelayMs*1000);applyNativeSubtitle(player);applySound();if(!requestedPlay)player.pause()}
                        MediaPlayer.Event.EncounteredError->handler.post{if(vlc===player){if(mode==1)switch(uri,2,maxOf(lastPosition,position()))else fail(loc("Cannot decode media"))}}
                        MediaPlayer.Event.EndReached->handler.post{if(vlc===player)ended()}
                        else->Unit
                    }
                }
                syncViews()
                val media=Media(core,uri)
                try{media.setHWDecoderEnabled(mode==1,false);player.media=media}finally{media.release()}
                if(requestedPlay)player.play()
            }catch(e:Exception){releaseVlc();fail("VLC: "+e.message)}
        }
        syncViews();applyMute();applyVideoFit();applySubtitleStyle();applySound();publish(true)
    }
    private fun fail(reason:String){message=reason;pause()}
    fun attach(exoSurface:PlayerView,vlcSurface:VLCVideoLayout){
        detach();exoView=exoSurface;vlcView=vlcSurface;syncViews();applyVideoFit();applySubtitleStyle()
    }
    fun detach(){
        detachVlc()
        exoView?.player=null;exoView=null;vlcView=null
    }
    private fun syncViews(){
        exoView?.let{it.player=if(engine==0)exo else null;it.visibility=if(engine==0)View.VISIBLE else View.GONE}
        vlcView?.let{view->
            view.visibility=if(engine==0)View.GONE else View.VISIBLE
            if(engine!=0 && !attachedVlc)vlc?.let{it.attachViews(view,null,true,false);attachedVlc=true}
        }
    }
    private fun detachVlc(){if(attachedVlc){runCatching{vlc?.detachViews()};attachedVlc=false}}
    private fun releaseVlc(){
        detachVlc();val old=vlc;vlc=null
        old?.let{runCatching{it.setEventListener(null);it.stop();it.release()}}
        lib?.release();lib=null
    }
    fun position():Long=if(engine==0)exo.currentPosition.coerceAtLeast(0) else pendingSeek?:vlc?.time?.coerceAtLeast(0)?:lastPosition
    fun duration():Long=if(engine==0)exo.duration.coerceAtLeast(0) else vlc?.length?.coerceAtLeast(0)?:0
    fun playing():Boolean=if(engine==0)exo.isPlaying else vlc?.isPlaying==true
    fun wantsPlay():Boolean=requestedPlay
    fun seekTo(ms:Long){
        val value=if(duration()>0)ms.coerceIn(0,duration()) else ms.coerceAtLeast(0)
        lastPosition=value
        if(engine==0)exo.seekTo(value)else if(pendingSeek!=null)pendingSeek=value else vlc?.setTime(value)
        publish()
    }
    private fun releaseEffects(){
        runCatching{androidEq?.release()};androidEq=null
        runCatching{androidBass?.release()};androidBass=null
        runCatching{androidSpatial?.release()};androidSpatial=null
        effectSession=-1
    }
    fun applySound(){
        sound.persist()
        if(!premiumAccess()||!sound.enabled){releaseEffects();nativePremiumEffect=false;if(engine!=0)runCatching{vlc?.setEqualizer(null)};soundStatus=loc("Kapalı / Off");return}
        if(engine==0){
            val id=exo.audioSessionId
            if(id<=0){soundStatus=loc("Waiting for audio session");return}
            if(effectSession!=id){releaseEffects();effectSession=id
                androidEq=runCatching{Equalizer(0,id)}.getOrNull()
                androidBass=runCatching{BassBoost(0,id)}.getOrNull()
                androidSpatial=runCatching{Virtualizer(0,id)}.getOrNull()
            }
            val eqOk=runCatching{
                val eq=androidEq?:return@runCatching false
                val limits=eq.bandLevelRange
                val levels=FloatArray(eq.numberOfBands.toInt()){i->sound.gainAt(eq.getCenterFreq(i.toShort())/1000f,androidBass==null)}
                val headroom=levels.maxOrNull()?.coerceAtLeast(0f)?:0f
                for(i in levels.indices)eq.setBandLevel(i.toShort(),((levels[i]-headroom)*100).toInt().coerceIn(limits[0].toInt(),limits[1].toInt()).toShort())
                eq.enabled=sound.enabled;true
            }.getOrDefault(false)
            val bassOk=runCatching{val effect=androidBass?:return@runCatching false;effect.setStrength((sound.bass*10).toShort());effect.enabled=sound.enabled&&sound.bass>0;true}.getOrDefault(false)
            val spatialOk=runCatching{val effect=androidSpatial?:return@runCatching false;effect.setStrength((sound.spatial*10).toShort());effect.enabled=sound.enabled&&sound.spatial>0;true}.getOrDefault(false)
            soundStatus="Media3: "+(if(eqOk)androidEq?.numberOfBands.toString()+" "+loc("Native bands") else loc("EQ unavailable"))+"; "+loc("Bass")+" "+(if(bassOk)"OK" else loc("EQ fallback"))+"; "+loc("Spatial")+" "+(if(spatialOk)"OK" else loc("Unavailable"))
        }else{
            releaseEffects()
            val p=vlc?:return
            val ok=runCatching{
                if(!sound.enabled)p.setEqualizer(null)
                else{
                    val eq=MediaPlayer.Equalizer.create()
                    val count=MediaPlayer.Equalizer.getBandCount()
                    val gains=FloatArray(count){i->sound.gainAt(MediaPlayer.Equalizer.getBandFrequency(i),true)}
                    eq.setPreAmp(-(gains.maxOrNull()?.coerceAtLeast(0f)?:0f))
                    gains.forEachIndexed{i,value->eq.setAmp(i,value)}
                    p.setEqualizer(eq)
                }
            }.getOrDefault(false)
            nativePremiumEffect=ok&&sound.enabled
            soundStatus=if(ok)loc("VLC native EQ / bass / treble; spatial unavailable") else loc("VLC EQ unavailable")
        }
    }
    private fun applyNativeSubtitle(player:MediaPlayer){
        if(!subtitleApplied){
            subtitleApplied=true
            externalSubtitle?.let{file->
                val ok=player.addSlave(0,Uri.fromFile(file),!subtitlesOff)
                if(!ok)message=loc("External subtitle could not be loaded")
            }
        }
        if(subtitlesOff)player.setSpuTrack(-1)
        player.setSpuDelay(subtitleDelayMs*1000)
    }
    fun attachSubtitle(file:File):Boolean{
        val uri=active?:return false
        val old=externalSubtitle;externalSubtitle=file;subtitlesOff=false
        val mode=if(file.extension.lowercase() in setOf("ass","ssa")||subtitleDelayMs!=0L||audioDelayMs!=0L)1 else engine
        switch(uri,mode,position())
        old?.delete()
        return true
    }
    fun subtitleDelay():Long=subtitleDelayMs
    fun setSubtitleDelay(ms:Long):Boolean{
        if(ms!=0L&&!premiumAccess())return false
        if(active==null)return false
        subtitleDelayMs=ms.coerceIn(-10000,10000)
        if(engine==0&&subtitleDelayMs!=0L){chooseEngine(1);return true}
        return if(engine!=0)vlc?.setSpuDelay(subtitleDelayMs*1000)==true else true
    }
    fun subtitleChoices():List<AudioChoice>{
        val result=mutableListOf(AudioChoice((if(subtitlesOff)"✓ " else "")+loc("Kapalı / Off")){
            subtitlesOff=true
            if(engine==0)exo.trackSelectionParameters=exo.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT,true).build()
            else vlc?.setSpuTrack(-1)
        })
        if(engine!=0){
            val p=vlc?:return result
            p.spuTracks?.filter{it.id>=0}?.forEach{track->
                result.add(AudioChoice(track.name?:(loc("Subtitle")+" "+track.id)){subtitlesOff=false;p.setSpuTrack(track.id);Unit})
            }
        }else for(group in exo.currentTracks.groups){
            if(group.type!=C.TRACK_TYPE_TEXT)continue
            for(i in 0 until group.length){
                if(!group.isTrackSupported(i))continue
                val format=group.getTrackFormat(i)
                val label=listOfNotNull(format.label,format.language,format.sampleMimeType).joinToString(" · ").ifBlank{loc("Subtitle")+" "+result.size}
                result.add(AudioChoice((if(group.isTrackSelected(i))"✓ " else "")+label){
                    subtitlesOff=false
                    exo.trackSelectionParameters=exo.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT,false)
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup,i)).build()
                })
            }
        }
        return result
    }
    fun applySubtitleStyle(){
        val view=exoView?.subtitleView?:return
        val p=subtitlePrefs
        val color=p.getInt("color",Color.WHITE)
        val background=p.getInt("background",0xB0000000.toInt())
        val font=p.getString("font","sans-serif")?:"sans-serif"
        view.setApplyEmbeddedStyles(!p.getBoolean("custom",false))
        view.setApplyEmbeddedFontSizes(!p.getBoolean("custom",false))
        view.setStyle(CaptionStyleCompat(color,background,Color.TRANSPARENT,CaptionStyleCompat.EDGE_TYPE_OUTLINE,Color.BLACK,Typeface.create(font,Typeface.NORMAL)))
        view.setFractionalTextSize(p.getFloat("size",.0533f).coerceIn(.025f,.10f))
        view.setBottomPaddingFraction(p.getFloat("bottom",.08f).coerceIn(.02f,.45f))
    }
    fun currentAudioDelay():Long=audioDelayMs
    fun setAudioDelay(ms:Long):Boolean{
        if(ms!=0L&&!premiumAccess())return false
        audioDelayMs=ms.coerceIn(-5000,5000)
        if(active==null)return false
        if(engine==0&&audioDelayMs!=0L){chooseEngine(1);return true}
        return if(engine!=0)vlc?.setAudioDelay(audioDelayMs*1000)==true else true
    }
    data class AudioChoice(val label:String,val select:()->Unit)
    fun audioChoices():List<AudioChoice>{
        if(engine!=0){
            val player=vlc?:return emptyList()
            return player.audioTracks?.filter{it.id>=0}?.map{track->
                AudioChoice(track.name?:(loc("Audio")+" "+track.id)){player.setAudioTrack(track.id);Unit}
            }.orEmpty()
        }
        val items=mutableListOf<AudioChoice>()
        for(group in exo.currentTracks.groups){
            if(group.type!=C.TRACK_TYPE_AUDIO)continue
            for(i in 0 until group.length){
                if(!group.isTrackSupported(i))continue
                val format=group.getTrackFormat(i)
                val label=listOfNotNull(format.label,format.language,format.sampleMimeType).joinToString(" · ").ifBlank{loc("Audio")+" "+(items.size+1)}
                items.add(AudioChoice((if(group.isTrackSelected(i))"✓ " else "")+label){
                    exo.trackSelectionParameters=exo.trackSelectionParameters.buildUpon()
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup,i)).build()
                })
            }
        }
        return items
    }
    fun toggleMute():Boolean{muted=!muted;applyMute();return muted}
    private fun applyMute(){exo.volume=if(muted)0f else 1f;vlc?.setVolume(if(muted)0 else 100)}
    fun setVideoFit(mode:Int){videoFit=mode.coerceIn(0,4);applyVideoFit()}
    private fun applyVideoFit(){
        exoView?.resizeMode=when(videoFit){1->androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM;2->androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL;else->androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT}
        val type=when(videoFit){
            1->MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
            2->MediaPlayer.ScaleType.SURFACE_FILL
            3->MediaPlayer.ScaleType.SURFACE_16_9
            4->MediaPlayer.ScaleType.SURFACE_4_3
            else->MediaPlayer.ScaleType.SURFACE_BEST_FIT
        }
        vlc?.setVideoScale(type)
    }
    fun changeSpeed(value:Float){if(value!=1f&&!premiumAccess())return;speed=value;if(engine==0)exo.setPlaybackSpeed(value)else vlc?.setRate(value);publish()}
    fun loopPoint():String{
        if(!premiumAccess())return loc("Trial expired")
        when{a==null->a=position();b==null&&position()>(a?:0)->b=position();else->{a=null;b=null}}
        scheduleTick()
        return "A: "+(a?:"—")+" B: "+(b?:"—")
    }
    fun play(){
        if(active==null)return
        if(!foreground){
            try{startService(Intent(this,PlaybackService::class.java).setAction("start"));promote()}catch(e:Exception){message=loc("Open TINIMAX to resume");return}
        }
        if(!requestFocus()){message=loc("Audio focus unavailable");return}
        requestedPlay=true;pausedSince=0;resumeAfterFocus=false
        if(engine==0)exo.play()else vlc?.play()
        scheduleTick();publish(true)
    }
    fun pause(){resumeAfterFocus=false;pauseInternal(true)}
    private fun pauseInternal(abandon:Boolean){
        requestedPlay=false;pausedSince=SystemClock.elapsedRealtime()
        exo.pause();vlc?.pause()
        if(wake.isHeld)wake.release()
        if(abandon&&hasFocus){audio.abandonAudioFocusRequest(focus);hasFocus=false}
        save();publish(true)
    }
    fun next(){queue.next()?.let{open(it,false)}}
    fun previous(){queue.previous()?.let{open(it,false)}}
    private fun ended(){
        val uri=active?:return
        if(isPrivate(uri)){stopPlayback();return}
        prefs.edit().remove(uri.toString()).apply()
        enforceFreeMode()
        val next=queue.next(true)
        if(next==null){stopPlayback();return}
        active=null;prefs.edit().remove(next.toString()).apply();open(next,false)
    }
    fun setSleep(minutes:Int){if(minutes>0&&!premiumAccess())return;sleepUntil=if(minutes>0)SystemClock.elapsedRealtime()+minutes*60000L else 0}
    fun sleepRemaining():Long=if(sleepUntil>0)(sleepUntil-SystemClock.elapsedRealtime()).coerceAtLeast(0)else 0
    private fun save(){
        if(isPrivate())return
        active?.let{uri->val d=duration();val p=position();val e=prefs.edit();if(d>0&&p>=d-1000)e.remove(uri.toString())else e.putLong(uri.toString(),p);e.apply()}
    }
    private fun stopPlayback(){
        save();requestedPlay=false;resumeAfterFocus=false;sleepUntil=0;active=null;switchGeneration++
        handler.removeCallbacks(tick)
        releaseEffects();exo.stop();exo.clearMediaItems();releaseVlc();externalSubtitle?.delete();externalSubtitle=null
        if(hasFocus){audio.abandonAudioFocusRequest(focus);hasFocus=false}
        lastNotification="";cachedUri=null
        WidgetState.publish(this,null,"",false)
        if(wake.isHeld)wake.release()
        foreground=false;stopForeground(STOP_FOREGROUND_REMOVE);session.setMetadata(null);session.isActive=false;stopSelf()
    }
    private fun scheduleTick(){handler.removeCallbacks(tick);if(active!=null)handler.post(tick)}
    private val tick=object:Runnable{
        override fun run(){
            val now=SystemClock.elapsedRealtime()
            if(active!=null){
                enforceFreeMode()
                if(playing())lastPosition=position()
                if(requestedPlay && !wake.isHeld)wake.acquire()
                if(!requestedPlay&&wake.isHeld)wake.release()
                val start=a;val end=b;if(start!=null&&end!=null&&position()>=end)seekTo(start)
                if(sleepUntil>0&&now>=sleepUntil){sleepUntil=0;pause()}
                if(now-lastSavedAt>=15000){save();lastSavedAt=now}
                if(!requestedPlay&&pausedSince>0&&now-pausedSince>=600000){stopPlayback()}
                if(active!=null&&now-lastPublishedAt>=1000){publish();lastPublishedAt=now}
            }
            if(active!=null)handler.postDelayed(this,if(requestedPlay&&a!=null&&b!=null)200L else 1000L)
        }
    }
    fun title(uri:Uri):String {
        if(isPrivate(uri))return loc("Private media")
        if(cachedUri==uri)return cachedTitle
        val value=runCatching{
            contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{if(it.moveToFirst())it.getString(0)else null}
        }.getOrNull()?:uri.lastPathSegment?:loc("Media")
        cachedUri=uri;cachedTitle=value
        return value
    }
    private fun openApp():PendingIntent=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun action(name:String):PendingIntent=PendingIntent.getService(this,name.hashCode(),Intent(this,PlaybackService::class.java).setAction(name),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun notification():Notification{
        val play=requestedPlay
        return Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.tinimax_notification)
            .setContentTitle(active?.let{title(it)}?:"TINIMAX").setContentText(loc("TINIMAX • Offline"))
            .setContentIntent(openApp()).setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT).setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(android.R.drawable.ic_media_previous,loc("Previous"),action("previous")).build())
            .addAction(Notification.Action.Builder(if(play)android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,if(play)loc("Pause") else loc("Play"),action(if(play)"pause" else "play")).build())
            .addAction(Notification.Action.Builder(android.R.drawable.ic_media_next,loc("Next"),action("next")).build())
            .addAction(Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,loc("Stop"),action("stop")).build())
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0,1,2))
            .build()
    }
    private fun publish(force:Boolean=false){
        val uri=active?:return
        WidgetState.publish(this,uri,if(isPrivate(uri))"" else title(uri),requestedPlay)
        session.isActive=true
        val state=if(playing())PlaybackState.STATE_PLAYING else if(requestedPlay)PlaybackState.STATE_BUFFERING else PlaybackState.STATE_PAUSED
        val actions=PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO
        session.setPlaybackState(PlaybackState.Builder().setActions(actions).setState(state,position(),if(playing())speed else 0f).build())
        val key=uri.toString()+"|"+state+"|"+requestedPlay+"|"+duration()
        if(force||lastNotification!=key){
            lastNotification=key
            session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,title(uri)).putLong(MediaMetadata.METADATA_KEY_DURATION,duration()).build())
            if(foreground)getSystemService(NotificationManager::class.java)?.notify(ID,notification())
        }
    }
    override fun onDestroy(){
        handler.removeCallbacksAndMessages(null);save();detach();releaseEffects();releaseVlc();exo.release();externalSubtitle?.delete()
        if(hasFocus)audio.abandonAudioFocusRequest(focus)
        if(wake.isHeld)wake.release()
        WidgetState.publish(this,null,"",false)
        unregisterReceiver(noisy);session.release();super.onDestroy()
    }
    companion object {private const val CHANNEL="tinimax_playback";private const val ID=1401}
}
