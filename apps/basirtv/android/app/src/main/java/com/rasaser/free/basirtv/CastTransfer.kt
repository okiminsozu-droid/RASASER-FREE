package com.rasaser.free.basirtv

import android.content.Context
import android.net.Uri
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.framework.CastContext

object CastTransfer {
    fun send(context: Context, url: String, title: String, onResult: (Boolean,String)->Unit) {
        if(CatalogParser.secure(url)==null) { onResult(false,"Geçerli yayın seçin"); return }
        try {
            val remote=CastContext.getSharedInstance(context).sessionManager.currentCastSession
                ?.takeIf { it.isConnected }?.remoteMediaClient
            if(remote==null) { onResult(false,"Önce Cast simgesinden televizyonu seçin"); return }
            val path=Uri.parse(url).path.orEmpty().lowercase()
            val mime=when {
                path.endsWith(".m3u8")->"application/x-mpegURL"
                path.endsWith(".mpd")->"application/dash+xml"
                path.endsWith(".mp4")->"video/mp4"
                else->{ onResult(false,"Bu adresin Cast medya türü belirlenemedi"); return }
            }
            val metadata=MediaMetadata(MediaMetadata.MEDIA_TYPE_GENERIC).apply {
                putString(MediaMetadata.KEY_TITLE,title)
            }
            val info=MediaInfo.Builder(url).setContentType(mime)
                .setStreamType(MediaInfo.STREAM_TYPE_LIVE).setMetadata(metadata).build()
            remote.load(MediaLoadRequestData.Builder().setMediaInfo(info).setAutoplay(true).build())
                .setResultCallback { result ->
                    onResult(result.status.isSuccess,if(result.status.isSuccess) "Yayın TV'ye gönderildi" else "TV yayını kabul etmedi")
                }
        } catch(_:Exception) { onResult(false,"Cast bu cihazda kullanılamıyor") }
    }
}
