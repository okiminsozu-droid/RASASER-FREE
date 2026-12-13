package com.rasaser.free.basirtv

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy

@UnstableApi
class LiveEngine(context: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private val http = DefaultHttpDataSource.Factory()
        .setConnectTimeoutMs(10000).setReadTimeoutMs(15000)
        .setAllowCrossProtocolRedirects(false)
        .setUserAgent("BASIR-TV/0.1")
    val player = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(context)
            .setDataSourceFactory(http)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(2)))
        .setLoadControl(DefaultLoadControl.Builder()
            .setBufferDurationsMs(15000, 50000, 1500, 4000)
            .setPrioritizeTimeOverSizeThresholds(true).build())
        .build()

    var status by mutableStateOf("Yayın seçin")
        private set
    var quality by mutableStateOf("—")
        private set
    private var sources = emptyList<String>()
    private var sourceIndex = 0
    private var retries = 0
    private var running = false
    private var released = false
    private var pending = false
    private val retryTask = Runnable { pending = false; if (running && !released) load() }
    private val stallTask = Runnable {
        if (running && player.playWhenReady && player.playbackState == Player.STATE_BUFFERING)
            recover("Yayın yanıt vermiyor")
    }

    init {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                handler.removeCallbacks(stallTask)
                if (!running) return
                when (state) {
                    Player.STATE_BUFFERING -> {
                        status = "Yayın yükleniyor…"
                        if (player.playWhenReady) handler.postDelayed(stallTask, 30000)
                    }
                    Player.STATE_READY -> status = "Yayın hazır"
                    Player.STATE_ENDED -> recover("Yayın sona erdi")
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (running && isPlaying) status = "Oynatılıyor"
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                val h = videoSize.height
                quality = if (h > 0) { val label = when { h >= 2160 -> "4K"; h >= 1080 -> "Full HD"; h >= 720 -> "HD"; else -> "SD" }; "$label • ${videoSize.width} × $h" } else "—"
            }
            override fun onPlayerError(error: PlaybackException) {
                if (running) recover("Yayın hatası: ${error.errorCodeName}")
            }
        })
    }

    fun start(urls: List<String>) {
        if (released) return
        stop()
        sources = urls.map(String::trim).filter { value ->
            val uri = Uri.parse(value)
            uri.scheme.equals("https", true) && !uri.host.isNullOrBlank()
        }.distinct()
        if (sources.isEmpty()) { status = "Geçerli HTTPS yayın adresi gerekli"; return }
        sourceIndex = 0; retries = 0; running = true
        load()
    }

    fun setQualityLimit(height: Int?) {
        val builder = player.trackSelectionParameters.buildUpon()
            .setForceHighestSupportedBitrate(false)
        if (height == null) builder.setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
        else builder.setMaxVideoSize((height * 16 / 9), height)
        player.trackSelectionParameters = builder.build()
    }

    private fun load() {
        quality = "—"
        val url = sources[sourceIndex]
        val path = Uri.parse(url).path.orEmpty().lowercase()
        val item = MediaItem.Builder().setUri(url)
        when {
            path.endsWith(".m3u8") -> item.setMimeType(MimeTypes.APPLICATION_M3U8)
            path.endsWith(".mpd") -> item.setMimeType(MimeTypes.APPLICATION_MPD)
        }
        status = "Bağlanıyor…"
        player.setMediaItem(item.build())
        player.playWhenReady = true
        player.prepare()
    }

    private fun recover(reason: String) {
        if (!running || pending || released) return
        handler.removeCallbacks(stallTask)
        val delay = if (retries < 2) {
            retries++
            1500L * retries
        } else if (sourceIndex + 1 < sources.size) {
            sourceIndex++; retries = 0
            1000L
        } else {
            stop()
            status = "$reason — yeniden oynatmayı deneyin"
            return
        }
        pending = true
        player.stop()
        status = "$reason — yeniden bağlanılıyor"
        handler.postDelayed(retryTask, delay)
    }

    fun stop() {
        running = false; pending = false
        handler.removeCallbacks(retryTask)
        handler.removeCallbacks(stallTask)
        if (!released) { player.stop(); player.clearMediaItems() }
        quality = "—"; status = "Yayın durduruldu"
    }

    fun pauseForBackground() { stop() }
    fun release() {
        if (released) return
        stop(); released = true; player.release()
    }
}
