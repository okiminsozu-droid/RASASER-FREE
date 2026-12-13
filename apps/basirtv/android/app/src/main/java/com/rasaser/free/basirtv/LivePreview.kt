package com.rasaser.free.basirtv

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.view.TextureView
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.delay

data class PreviewFrame(val bitmap: Bitmap, val at: Long)

fun unmeteredConnection(context: Context): Boolean =
    runCatching { context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered == false && hasNetwork(context) }.getOrDefault(false)

// Only one visible card may instantiate this composable at a time.
@UnstableApi
@Composable
fun LiveCardPreview(url: String, modifier: Modifier, onFrame: (Bitmap) -> Unit) {
    val context=LocalContext.current
    var texture by remember(url) { mutableStateOf<TextureView?>(null) }
    var ready by remember(url) { mutableStateOf(false) }
    val callback by rememberUpdatedState(onFrame)
    val player=remember(url) {
        runCatching {
            val http=DefaultHttpDataSource.Factory().setConnectTimeoutMs(4000).setReadTimeoutMs(6000)
                .setAllowCrossProtocolRedirects(false).setUserAgent("BASIR-TV/0.9")
            ExoPlayer.Builder(context.applicationContext,DefaultRenderersFactory(context).setEnableDecoderFallback(true))
                .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(http))
                .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(2000,5000,800,1000).build())
                .build().apply {
                    volume=0f
                    trackSelectionParameters=trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO,true)
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT,true)
                        .setMaxVideoSize(640,360).build()
                }
        }.getOrNull()
    }
    DisposableEffect(player,url) {
        val listener=object: Player.Listener {
            override fun onRenderedFirstFrame() { ready=true }
        }
        if(player!=null) {
            player.addListener(listener)
            runCatching { player.setMediaItem(MediaItem.fromUri(url));player.prepare();player.play() }
        }
        onDispose {
            if(player!=null) { runCatching { player.removeListener(listener);player.clearVideoSurface();player.release() } }
        }
    }
    AndroidView(factory={ctx -> TextureView(ctx).also { view ->
        texture=view; runCatching { player?.setVideoTextureView(view) }
    }}, modifier=modifier, onRelease={view -> runCatching { player?.clearVideoTextureView(view) }},update={})
    LaunchedEffect(ready,texture) {
        if(ready) {
            delay(500)
            val bitmap=runCatching { texture?.takeIf{it.isAvailable}?.getBitmap(320,180) }.getOrNull()
            if(bitmap!=null) callback(bitmap)
        }
    }
}
