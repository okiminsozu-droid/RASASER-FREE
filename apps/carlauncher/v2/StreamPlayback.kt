package com.rasaser.launcher

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import kotlinx.coroutines.*
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

@androidx.annotation.OptIn(UnstableApi::class)
fun newLivePlayer(context: Context, audioOnly: Boolean = false, television: Boolean = false): ExoPlayer {
    val http=DefaultHttpDataSource.Factory()
        .setUserAgent("RaSaSeR-Car/3.7")
        .setConnectTimeoutMs(if(television) 6500 else 10000)
        .setReadTimeoutMs(if(television) 12000 else 15000)
        .setAllowCrossProtocolRedirects(true)
    val buffer=DefaultLoadControl.Builder()
        .setBufferDurationsMs(if(television) 6000 else 12000,if(television) 30000 else 40000,if(television) 500 else 750,if(television) 1800 else 2500).build()
    return ExoPlayer.Builder(context.applicationContext,androidx.media3.exoplayer.DefaultRenderersFactory(context.applicationContext).setEnableDecoderFallback(television))
        .setMediaSourceFactory(DefaultMediaSourceFactory(http).setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(2)))
        .setLoadControl(buffer)
        .build().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                .setContentType(if(audioOnly) C.AUDIO_CONTENT_TYPE_MUSIC else C.AUDIO_CONTENT_TYPE_MOVIE).build(),true)
            setHandleAudioBecomingNoisy(true)
            trackSelectionParameters=trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO,audioOnly).setMaxVideoSize(if(television)1920 else 1280,if(television)1080 else 720).setMaxVideoBitrate(if(television)7500000 else 3500000).build()
        }
}

private fun isWebUrl(value: String) = value.startsWith("https://",true) || value.startsWith("http://",true)

// Resolve radio playlist containers, not the continuous audio body. Never bypass TLS or DRM.
suspend fun liveItem(url: String, television: Boolean = false, forceHls: Boolean = false): MediaItem = withContext(Dispatchers.IO) {
    var target=url
    var hls=false
    var dash=false
    val path=runCatching { URL(url).path.lowercase(Locale.ROOT) }.getOrDefault(url.lowercase(Locale.ROOT))
    if(path.endsWith(".m3u8")) hls=true
    if(path.endsWith(".mpd")) dash=true
    if(path.endsWith(".m3u") || path.endsWith(".pls")) {
        val c=URL(url).openConnection() as HttpURLConnection
        c.connectTimeout=if(television)4000 else 5000
        c.readTimeout=if(television)4000 else 5000
        c.setRequestProperty("User-Agent","RaSaSeR-Car/3.7")
        try {
            val lines=c.inputStream.bufferedReader().use { reader ->
                val text=StringBuilder()
                val chars=CharArray(2048)
                while(text.length<65536) {
                    val n=reader.read(chars,0,minOf(chars.size,65536-text.length))
                    if(n<0)break
                    text.append(chars,0,n)
                }
                text.lineSequence().take(120).map{it.trim()}.toList()
            }
            hls=lines.any { it.startsWith("#EXT-X-") }
            if(!hls) {
                val entry=lines.firstOrNull { isWebUrl(it) } ?: lines.firstOrNull { it.startsWith("File1=",true) }?.substringAfter("=")
                if(entry!=null && isWebUrl(entry)) target=entry
            }
        } catch(_:Exception) { } finally { c.disconnect() }
    }
    val builder=MediaItem.Builder().setUri(target)
    if(dash) builder.setMimeType(MimeTypes.APPLICATION_MPD)
    else if(hls || forceHls || runCatching { URL(target).path.endsWith(".m3u8",true) }.getOrDefault(false)) builder.setMimeType(MimeTypes.APPLICATION_M3U8)
    builder.build()
}

@androidx.annotation.OptIn(UnstableApi::class)
suspend fun prepareTvSource(player: ExoPlayer, channel: TvChannel, forceHls: Boolean) {
    val item=liveItem(channel.url,true,forceHls)
    val factory=DefaultHttpDataSource.Factory()
        .setUserAgent(channel.userAgent.ifBlank { "RaSaSeR-Car/3.9" })
        .setConnectTimeoutMs(6500).setReadTimeoutMs(12000).setAllowCrossProtocolRedirects(true)
    if(channel.referrer.startsWith("https://") || channel.referrer.startsWith("http://")) factory.setDefaultRequestProperties(mapOf("Referer" to channel.referrer))
    player.setMediaSource(DefaultMediaSourceFactory(factory).setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(1)).createMediaSource(item))
    player.prepare()
    player.playWhenReady=true
}

// Small adapter retains existing dashboard controls and saved station behavior.
class RadioStreamPlayer(context: Context) {
    private val appContext=context.applicationContext
    private var engine: ExoPlayer?=null
    private var legacy: android.media.MediaPlayer?=null
    private fun modernPlayer(): ExoPlayer = engine ?: newLivePlayer(appContext,true).also { it.addListener(listener); engine=it }
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var task: Job?=null
    private var source=""
    private var notified=false
    private var forceHls=false
    private var useLegacy=false
    var lastErrorCode:String=""
        private set
    var engineLabel:String=""
        private set
    private var stalled: ((Boolean)->Unit)?=null
    private var prepared: ((RadioStreamPlayer)->Unit)?=null
    private var error: ((RadioStreamPlayer,Int,Int)->Boolean)?=null
    private val listener=object:Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            stalled?.invoke(state==Player.STATE_BUFFERING)
            if(state==Player.STATE_READY && !notified) {
                notified=true
                prepared?.invoke(this@RadioStreamPlayer)
            } else if(state==Player.STATE_ENDED && notified) {
                notified=false; lastErrorCode="STREAM_ENDED"; error?.invoke(this@RadioStreamPlayer,-2,0)
            }
        }
        override fun onPlayerError(e:PlaybackException) { lastErrorCode=e.errorCodeName; error?.invoke(this@RadioStreamPlayer,e.errorCode,0) }
    }
    fun setDataSource(url: String, tryHls: Boolean = false, attempt:Int=0) { source=url; forceHls=tryHls; useLegacy=StartupHealth.conservative(appContext) xor (attempt%2==1) }
    fun setOnBufferingListener(callback:(Boolean)->Unit) { stalled=callback }
    fun setOnPreparedListener(callback:(RadioStreamPlayer)->Unit) { prepared=callback }
    fun setOnErrorListener(callback:(RadioStreamPlayer,Int,Int)->Boolean) { error=callback }
    fun prepareAsync() {
        task?.cancel()
        notified=false
        val url=source
        lastErrorCode=""
        task=scope.launch {
            try {
                val item=liveItem(url,forceHls=forceHls)
                if(useLegacy && !forceHls && !url.contains(".m3u8",true) && !url.contains(".mpd",true)) {
                    engineLabel="Android MediaPlayer"
                    val p=android.media.MediaPlayer()
                    legacy=p
                    p.setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    p.setOnPreparedListener { if(legacy===p) { notified=true; prepared?.invoke(this@RadioStreamPlayer) } }
                    p.setOnErrorListener { _,what,extra -> if(legacy===p) {lastErrorCode="MEDIA $what/$extra"; error?.invoke(this@RadioStreamPlayer,what,extra)}; true }
                    p.setOnCompletionListener { if(legacy===p) {lastErrorCode="STREAM_ENDED"; error?.invoke(this@RadioStreamPlayer,-2,0)} }
                    p.setOnInfoListener { _,what,_ -> if(legacy===p) { if(what==701) stalled?.invoke(true); if(what==702) stalled?.invoke(false) }; true }
                    p.setDataSource(appContext,item.localConfiguration!!.uri,mapOf("User-Agent" to "RaSaSeR-Car/4.0"))
                    p.prepareAsync()
                } else {
                    engineLabel="Media3"
                    modernPlayer().apply { setMediaItem(item); prepare() }
                }
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) { lastErrorCode=e.javaClass.simpleName; error?.invoke(this@RadioStreamPlayer,-1,0) }
        }
    }
    fun start() { legacy?.start() ?: engine?.play() }
    fun pause() { legacy?.pause() ?: engine?.pause() }
    fun reset() { task?.cancel(); notified=false; val p=legacy; legacy=null; runCatching { p?.release() }; engine?.let { it.stop(); it.clearMediaItems() } }
    fun release() { scope.cancel(); reset(); engine?.let { it.removeListener(listener); it.release() }; engine=null }
}
