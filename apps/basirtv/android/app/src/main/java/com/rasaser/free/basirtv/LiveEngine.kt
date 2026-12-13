package com.rasaser.free.basirtv

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy

@UnstableApi
class LiveEngine(context: Context) {
    private val app = context.applicationContext
    private val health = HealthStore(app)
    var healthRevision by mutableStateOf(0)
        private set
    private var waitingSince = 0L
    private var stableSince = 0L
    private var lastPosition = -1L
    private var lastAdvance = 0L
    private var rendered = false
    var videoReady by mutableStateOf(false)
        private set
    var active by mutableStateOf(false)
        private set
    private var noFrameSince = 0L
    private var reducedQuality = false
    private var preferredHeight: Int? = null
    private val handler = Handler(Looper.getMainLooper())
    private val http = DefaultHttpDataSource.Factory()
        .setConnectTimeoutMs(10000).setReadTimeoutMs(15000)
        .setAllowCrossProtocolRedirects(false)
        .setUserAgent("BASIR-TV/0.8")
    val player = ExoPlayer.Builder(context, DefaultRenderersFactory(context).setEnableDecoderFallback(true))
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
    private var generation = 0
    private var failureQueued = false
    var sourceInfo by mutableStateOf("")
        private set
    private val retryTask = object : Runnable {
        override fun run() {
            if (!running || released) return
            if (!hasNetwork(app)) {
                if (waitingSince == 0L) waitingSince = SystemClock.elapsedRealtime()
                status = "İnternet bağlantısı bekleniyor"
                handler.postDelayed(this, 3000L)
                return
            }
            waitingSince = 0L; pending = false; load()
        }
    }
    private val watchdog = object : Runnable {
        override fun run() {
            if (!running || released) return
            val now = SystemClock.elapsedRealtime()
            if (pending && waitingSince > 0L && now - waitingSince >= 120_000L) {
                stop(); status = "Bağlantı bekleme süresi doldu"
                return
            }
            if (!pending && player.playWhenReady) {
                if (player.isPlaying) {
                    if (!rendered) {
                        if (noFrameSince == 0L) noFrameSince = now
                        if (now - noFrameSince >= 15_000L) {
                            if (!reducedQuality) {
                                reducedQuality = true
                                applyQualityLimit(minOf(preferredHeight ?: 720,720))
                            }
                            recover("Video görüntüsü alınamadı")
                        }
                    } else noFrameSince = 0L
                    val position = player.currentPosition
                    if (position != lastPosition) {
                        lastPosition = position; lastAdvance = now
                    } else if (lastAdvance > 0 && now - lastAdvance > 25_000L) {
                        recover("Yayın ilerlemiyor")
                    }
                    if (rendered && stableSince > 0 && now - stableSince >= 60_000L) {
                        retries = 0; stableSince = now
                    }
                } else { lastPosition = -1L; lastAdvance = now }
            }
            if (running) handler.postDelayed(this, 5000L)
        }
    }
    private val stallTask = Runnable {
        if (running && player.playWhenReady && player.playbackState == Player.STATE_BUFFERING)
            recover("Yayın yanıt vermiyor")
    }

    init {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                handler.removeCallbacks(stallTask)
                if (!running || pending) return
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
                if (running && !pending && isPlaying) {
                    status = "Oynatılıyor"; stableSince = SystemClock.elapsedRealtime()
                    lastAdvance = stableSince; lastPosition = -1L
                } else stableSince = 0L
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                handler.removeCallbacks(stallTask)
                if (running && !pending && playWhenReady && player.playbackState == Player.STATE_BUFFERING)
                    handler.postDelayed(stallTask, 30000)
            }
            override fun onRenderedFirstFrame() {
                if (running && !pending && !rendered && sources.isNotEmpty()) {
                    rendered = true; videoReady = true; noFrameSince = 0L
                    health.record(sources[sourceIndex], StreamHealth.VIDEO_OK)
                    healthRevision++
                }
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                val h = videoSize.height
                quality = if (h > 0) { val label = when { h >= 2160 -> "4K"; h >= 1440 -> "QHD"; h >= 1080 -> "Full HD"; h >= 720 -> "HD"; else -> "SD" }; "$label • ${videoSize.width} × $h" } else "—"
            }
            override fun onPlayerError(error: PlaybackException) {
                if (!running || pending || released || failureQueued) return
                val httpCode=generateSequence<Throwable>(error){it.cause}.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode
                val message=when(httpCode) {
                    401,403,451 -> "Yayın erişime kapalı (HTTP $httpCode)"
                    404,410 -> "Yayın adresi artık geçerli değil (HTTP $httpCode)"
                    429 -> "Yayın sunucusu yoğun (HTTP 429)"
                    null -> "Yayın hatası: ${error.errorCodeName}"
                    else -> "Yayın sunucusu hatası (HTTP $httpCode)"
                }
                val token=generation
                failureQueued=true
                handler.post {
                    if(token!=generation || !running || released) return@post
                    failureQueued=false
                    if(!reducedQuality && error.errorCodeName.contains("DECOD",true)) {
                        reducedQuality=true; applyQualityLimit(minOf(preferredHeight ?: 720,720))
                    }
                    recover(message, httpCode in setOf(400,401,403,404,410,451), if(httpCode==429) 15_000L else 0L)
                }
            }
        })
    }

    fun start(urls: List<String>) {
        if (released) return
        stop()
        sources = urls.map(String::trim).filter { value ->
            val uri = Uri.parse(value)
            uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && uri.userInfo == null
        }.distinct()
        if (sources.isEmpty()) { status = "Geçerli HTTPS yayın adresi gerekli"; return }
        sourceIndex = 0; retries = 0; running = true; active = true
        reducedQuality = false; applyQualityLimit(preferredHeight)
        handler.postDelayed(watchdog, 5000L)
        if (hasNetwork(app)) load() else waitForNetwork()
    }

    fun currentUrl(): String? = if (running) sources.getOrNull(sourceIndex) else null
    fun setVolume(value: Float) { player.volume = value.coerceIn(0f,1f) }
    fun selectAudio(language: String?) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguage(language).build()
    }
    fun selectSubtitle(language: String?, enabled: Boolean) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT,!enabled)
            .setPreferredTextLanguage(language).build()
    }
    fun setQualityLimit(height: Int?) { preferredHeight=height; applyQualityLimit(height) }
    private fun applyQualityLimit(height: Int?) {
        val builder = player.trackSelectionParameters.buildUpon()
            .setForceHighestSupportedBitrate(false)
            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_VIDEO,false)
        if (height == null) builder.setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
        else builder.setMaxVideoSize((height * 16 / 9), height)
        player.trackSelectionParameters = builder.build()
    }

    private fun load() {
        quality = "—"
        rendered = false; videoReady=false; noFrameSince=0L; stableSince = 0L; lastPosition = -1L; lastAdvance = SystemClock.elapsedRealtime()
        val url = sources[sourceIndex]
        val path = Uri.parse(url).path.orEmpty().lowercase()
        val item = MediaItem.Builder().setUri(url)
        when {
            path.endsWith(".m3u8") -> item.setMimeType(MimeTypes.APPLICATION_M3U8)
            path.endsWith(".mpd") -> item.setMimeType(MimeTypes.APPLICATION_MPD)
        }
        sourceInfo = "${sourceIndex+1}/${sources.size}"
        status = "Bağlanıyor…"
        try {
            player.setMediaItem(item.build())
            player.playWhenReady = true
            player.prepare()
        } catch(e:RuntimeException) { recover("Yayın başlatılamadı") }
    }

    private fun waitForNetwork() {
        pending = true
        waitingSince = SystemClock.elapsedRealtime()
        handler.removeCallbacks(stallTask)
        player.stop()
        status = "İnternet bağlantısı bekleniyor"
        handler.postDelayed(retryTask, 3000L)
    }

    private fun recover(reason: String, permanent: Boolean = false, minimumDelay: Long = 0L) {
        if (!running || pending || released) return
        handler.removeCallbacks(stallTask)
        if (!hasNetwork(app)) { waitForNetwork(); return }
        val delay = if (!permanent && retries < 2) {
            retries++
            maxOf(minimumDelay, 1500L * (1 shl (retries - 1)))
        } else if (sourceIndex + 1 < sources.size) {
            health.record(sources[sourceIndex], StreamHealth.FAILED); healthRevision++
            sourceIndex++; retries = 0
            maxOf(minimumDelay,1000L)
        } else {
            health.record(sources[sourceIndex], StreamHealth.FAILED); healthRevision++
            stop()
            status = "$reason — yeniden oynatmayı deneyin"
            return
        }
        pending = true; waitingSince = 0L; videoReady=false
        player.playWhenReady=false
        player.stop()
        status = "$reason — yeniden bağlanılıyor"
        handler.postDelayed(retryTask, delay)
    }

    fun stop() {
        generation++; failureQueued=false; sourceInfo=""
        running = false; active=false; videoReady=false; noFrameSince=0L; pending = false; waitingSince = 0L
        handler.removeCallbacks(watchdog)
        handler.removeCallbacks(retryTask)
        handler.removeCallbacks(stallTask)
        if (!released) { player.playWhenReady=false; player.stop(); player.clearMediaItems() }
        quality = "—"; status = "Yayın durduruldu"
    }

    fun pauseForBackground() { stop() }
    fun release() {
        if (released) return
        stop(); released = true; player.release()
    }
}
