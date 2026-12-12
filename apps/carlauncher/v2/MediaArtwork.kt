package com.rasaser.launcher

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.ByteArrayOutputStream
import java.net.URL
import java.net.InetAddress
import javax.net.ssl.HttpsURLConnection

// Artwork is optional, never blocks playback, and is loaded only for composed rows.
// No credentials, cookies, redirects or insecure HTTP artwork requests.
private object MediaArtCache {
    private val images=object:LruCache<String,Bitmap>(4*1024*1024) {
        override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount
    }
    private val failures=object:LruCache<String,Long>(250){}
    private val slots=Semaphore(2)
    private const val maxBytes=512*1024
    suspend fun get(raw:String,online:Boolean):Bitmap? {
        if(raw.isBlank()||raw.length>2048)return null
        images.get(raw)?.let{return it}
        if(!online)return null
        if(SystemClock.elapsedRealtime()-(failures.get(raw)?:-600000L)<300000L)return null
        return slots.withPermit {
            images.get(raw)?.let{return@withPermit it}
            val bitmap=withContext(Dispatchers.IO) {
                try {
                    val u=URL(raw)
                    if(u.protocol!="https"||u.userInfo!=null||u.host.isBlank()||(u.port!=-1&&u.port!=443))return@withContext null
                    val addresses=InetAddress.getAllByName(u.host)
                    if(addresses.isEmpty()||addresses.any{it.isAnyLocalAddress||it.isLoopbackAddress||it.isLinkLocalAddress||it.isSiteLocalAddress||it.isMulticastAddress})return@withContext null
                    val c=u.openConnection() as HttpsURLConnection
                    try {
                        c.instanceFollowRedirects=false;c.connectTimeout=3500;c.readTimeout=3500
                        if(c.responseCode!=200||c.contentLength>maxBytes||!c.contentType.orEmpty().startsWith("image/",true))return@withContext null
                        val bytes=c.inputStream.use { input->
                            val out=ByteArrayOutputStream()
                            val buffer=ByteArray(8192)
                            while(true){val n=input.read(buffer);if(n<0)break;if(out.size()+n>maxBytes)return@withContext null;out.write(buffer,0,n)}
                            out.toByteArray()
                        }
                        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                        BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
                        if(bounds.outWidth !in 1..4096||bounds.outHeight !in 1..4096)return@withContext null
                        val opts=BitmapFactory.Options().apply{inSampleSize=1}
                        while(maxOf(bounds.outWidth,bounds.outHeight)/opts.inSampleSize>192)opts.inSampleSize*=2
                        BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
                    } finally {c.disconnect()}
                }catch(e:CancellationException){throw e}catch(_:Exception){null}
            }
            if(bitmap!=null)images.put(raw,bitmap) else failures.put(raw,SystemClock.elapsedRealtime())
            bitmap
        }
    }
}
@Composable
fun MediaArtwork(url:String,kind:String,accent:Color,online:Boolean,modifier:Modifier=Modifier){
    var art by remember(url){mutableStateOf<Bitmap?>(null)}
    LaunchedEffect(url,online){art=MediaArtCache.get(url,online)}
    Box(modifier.clip(RoundedCornerShape(7.dp)).background(Color(0xFF253646)),contentAlignment=Alignment.Center){
        val bitmap=art
        if(bitmap!=null)Image(bitmap.asImageBitmap(),contentDescription=null,modifier=Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
        else CarUiIcon(kind,accent,Modifier.fillMaxSize())
    }
}
@Composable
fun MediaSearchField(value:String,onChange:(String)->Unit,label:String,accent:Color,modifier:Modifier=Modifier){
    OutlinedTextField(value,onChange,modifier=modifier,singleLine=true,
        placeholder={Text(label,color=Color(0xFFB4C6D7))},
        colors=OutlinedTextFieldDefaults.colors(focusedTextColor=Color.White,unfocusedTextColor=Color.White,
            focusedBorderColor=accent,unfocusedBorderColor=Color(0xFF60758A),cursorColor=accent))
}
fun mediaLabel(lang:String,key:String):String{
    val words=when(key){
        "stationSearch"->listOf("İstasyon ara","Search station","Sender suchen","Buscar emisora","ابحث عن محطة","ラジオ局を検索")
        "channelSearch"->listOf("Kanal ara","Search channel","Kanal suchen","Buscar canal","ابحث عن قناة","チャンネルを検索")
        "world"->listOf("Dünya","World","Welt","Mundo","العالم","世界")
        else->return key
    }
    return words[listOf("tr","en","de","es","ar","ja").indexOf(lang).let{if(it<0)1 else it}]
}
