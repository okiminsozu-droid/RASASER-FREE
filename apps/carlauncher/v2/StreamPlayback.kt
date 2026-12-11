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
import kotlinx.coroutines.*
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

@androidx.annotation.OptIn(UnstableApi::class)
fun newLivePlayer(context: Context, audioOnly: Boolean = false): ExoPlayer {
    val http=DefaultHttpDataSource.Factory()
        .setUserAgent("RaSaSeR-Car/3.7")
        .setConnectTimeoutMs(10000)
        .setReadTimeoutMs(15000)
        .setAllowCrossProtocolRedirects(true)
    val buffer=DefaultLoadControl.Builder()
        .setBufferDurationsMs(10000,30000,750,1800).build()
    return ExoPlayer.Builder(context.applicationContext)
        .setMediaSourceFactory(DefaultMediaSourceFactory(http))
        .setLoadControl(buffer)
        .build().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                .setContentType(if(audioOnly) C.AUDIO_CONTENT_TYPE_MUSIC else C.AUDIO_CONTENT_TYPE_MOVIE).build(),true)
            setHandleAudioBecomingNoisy(true)
        }
}

private fun isWebUrl(value: String) = value.startsWith("https://",true) || value.startsWith("http://",true)

// Resolve radio playlist containers, not the continuous audio body. Never bypass TLS or DRM.
suspend fun liveItem(url: String, television: Boolean = false): MediaItem = withContext(Dispatchers.IO) {
    var target=url
    var hls=false
    val path=runCatching { URL(url).path.lowercase(Locale.ROOT) }.getOrDefault(url.lowercase(Locale.ROOT))
    if(path.endsWith(".m3u8")) hls=true
    if(path.endsWith(".m3u") || path.endsWith(".pls")) {
        val c=URL(url).openConnection() as HttpURLConnection
        c.connectTimeout=5000
        c.readTimeout=5000
        c.setRequestProperty("User-Agent","RaSaSeR-Car/3.7")
        try {
            val lines=c.inputStream.bufferedReader().use { reader ->
                generateSequence { reader.readLine() }.take(120).map { it.trim() }.toList()
            }
            hls=lines.any { it.startsWith("#EXT-X-") }
            if(!hls) {
                val entry=lines.firstOrNull { isWebUrl(it) } ?: lines.firstOrNull { it.startsWith("File1=",true) }?.substringAfter("=")
                if(entry!=null && isWebUrl(entry)) target=entry
            }
        } catch(_:Exception) { } finally { c.disconnect() }
    }
    if(!hls && television && !path.endsWith(".mp4") && !path.endsWith(".ts")) {
        runCatching {
            val c=URL(target).openConnection() as HttpURLConnection
            c.requestMethod="HEAD"
            c.connectTimeout=3500
            c.readTimeout=3500
            c.setRequestProperty("User-Agent","RaSaSeR-Car/3.7")
            try {
                val type=c.contentType.orEmpty().lowercase(Locale.ROOT)
                hls=type.contains("mpegurl") || c.url.path.endsWith(".m3u8",true)
            } finally { c.disconnect() }
        }
    }
    val builder=MediaItem.Builder().setUri(target)
    if(hls || runCatching { URL(target).path.endsWith(".m3u8",true) }.getOrDefault(false)) builder.setMimeType(MimeTypes.APPLICATION_M3U8)
    builder.build()
}

// Small adapter retains existing dashboard controls and saved station behavior.
class RadioStreamPlayer(context: Context) {
    private val engine=newLivePlayer(context,true)
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var task: Job?=null
    private var source=""
    private var notified=false
    private var prepared: ((RadioStreamPlayer)->Unit)?=null
    private var error: ((RadioStreamPlayer,Int,Int)->Boolean)?=null
    private val listener=object:Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            if(state==Player.STATE_READY && !notified) {
                notified=true
                prepared?.invoke(this@RadioStreamPlayer)
            }
        }
        override fun onPlayerError(e:PlaybackException) { error?.invoke(this@RadioStreamPlayer,e.errorCode,0) }
    }
    init { engine.addListener(listener) }
    fun setDataSource(url: String) { source=url }
    fun setOnPreparedListener(callback:(RadioStreamPlayer)->Unit) { prepared=callback }
    fun setOnErrorListener(callback:(RadioStreamPlayer,Int,Int)->Boolean) { error=callback }
    fun prepareAsync() {
        task?.cancel()
        notified=false
        val url=source
        task=scope.launch {
            try {
                val item=liveItem(url)
                engine.setMediaItem(item)
                engine.prepare()
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { error?.invoke(this@RadioStreamPlayer,-1,0) }
        }
    }
    fun start() { engine.play() }
    fun pause() { engine.pause() }
    fun reset() { task?.cancel(); notified=false; engine.stop(); engine.clearMediaItems() }
    fun release() { scope.cancel(); engine.removeListener(listener); engine.release() }
}
