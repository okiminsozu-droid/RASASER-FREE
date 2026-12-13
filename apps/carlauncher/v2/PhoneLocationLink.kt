package com.rasaser.launcher

import android.content.Context
import android.net.ConnectivityManager
import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.*
import java.net.*
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private const val PORT=48765
private val random=SecureRandom()
private fun randomBytes(n:Int)=ByteArray(n).also{random.nextBytes(it)}
private fun newKey()=randomBytes(16).joinToString(""){"%02x".format(it.toInt() and 255)}
private fun decodeKey(s:String):ByteArray?=s.trim().takeIf{it.matches(Regex("[0-9a-fA-F]{32}"))}?.chunked(2)?.map{it.toInt(16).toByte()}?.toByteArray()
private fun privateIp(s:String):Boolean {
    val p=s.split(".").map{it.toIntOrNull()?:-1}
    return p.size==4 && p.all{it in 0..255} && (p[0]==10 || p[0]==192 && p[1]==168 || p[0]==172 && p[1] in 16..31)
}
private fun gateway(context:Context):String=runCatching{
    val cm=context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    cm.getLinkProperties(cm.activeNetwork)?.routes?.firstOrNull{it.isDefaultRoute && it.gateway is Inet4Address}?.gateway?.hostAddress.orEmpty()
}.getOrDefault("").takeIf(::privateIp).orEmpty()
private fun localIps():String=runCatching {
    java.util.Collections.list(NetworkInterface.getNetworkInterfaces()).flatMap{java.util.Collections.list(it.inetAddresses)}.mapNotNull{it.hostAddress}.filter(::privateIp).distinct().joinToString(" / ")
}.getOrDefault("")
private fun crypt(mode:Int,key:ByteArray,iv:ByteArray,challenge:ByteArray,body:ByteArray):ByteArray =
    Cipher.getInstance("AES/GCM/NoPadding").apply{
        init(mode,SecretKeySpec(key,"AES"),GCMParameterSpec(128,iv));updateAAD(challenge)
    }.doFinal(body)
private fun encodeFix(fix:RoadFix?):ByteArray {
    val age=fix?.let{SystemClock.elapsedRealtime()-it.at}?:Long.MAX_VALUE
    val valid=fix!=null && age in 0L..10000L && fix.accuracy in .1f..50f
    return ByteArrayOutputStream().also{bytes->DataOutputStream(bytes).use{d->
        d.writeBoolean(valid)
        if(valid && fix!=null){d.writeDouble(fix.lat);d.writeDouble(fix.lon);d.writeFloat(fix.accuracy);d.writeFloat(fix.speed);d.writeFloat(fix.bearing?:Float.NaN);d.writeLong(age)}
    }}.toByteArray()
}
private fun decodeFix(data:ByteArray,trip:Long):RoadFix?=DataInputStream(ByteArrayInputStream(data)).use{d->
    if(!d.readBoolean())return@use null
    val lat=d.readDouble();val lon=d.readDouble();val accuracy=d.readFloat();val speed=d.readFloat();val bearing=d.readFloat();val age=d.readLong()
    if(lat !in -90.0..90.0 || lon !in -180.0..180.0 || accuracy !in .1f..50f || age !in 0L..10000L || trip !in 0L..2000L || age+trip>12000L)return@use null
    RoadFix(lat,lon,accuracy,speed.takeIf{it.isFinite() && it in 0f..360f}?:Float.NaN,bearing.takeIf{it.isFinite() && it in 0f..360f},SystemClock.elapsedRealtime()-age-trip)
}
private fun receiveFix(host:String,key:ByteArray):RoadFix? {
    require(privateIp(host))
    val start=SystemClock.elapsedRealtime()
    return Socket().use{s->
        s.connect(InetSocketAddress(host,PORT),1200);s.soTimeout=1500
        val challenge=randomBytes(16)
        s.getOutputStream().write(challenge);s.getOutputStream().flush()
        val d=DataInputStream(s.getInputStream())
        val iv=ByteArray(12);d.readFully(iv)
        val n=d.readInt();require(n in 17..128)
        val encrypted=ByteArray(n);d.readFully(encrypted)
        decodeFix(crypt(Cipher.DECRYPT_MODE,key,iv,challenge,encrypted),SystemClock.elapsedRealtime()-start)
    }
}
class PhoneLocationLink(context:Context){
    private val prefs=context.getSharedPreferences("phone_link_v513",Context.MODE_PRIVATE)
    var mode by mutableStateOf(if(prefs.getBoolean("receive",false)) "receive" else "off")
    var host by mutableStateOf(prefs.getString("host","").orEmpty())
    var key by mutableStateOf(prefs.getString("key","").orEmpty())
    var shareKey by mutableStateOf("")
    var status by mutableStateOf("")
    var received by mutableStateOf<RoadFix?>(null)
    var open by mutableStateOf(false)
    fun receive(){if(decodeKey(key)==null || host.isNotBlank() && !privateIp(host.trim())){status="Invalid local IP / key";return};host=host.trim();key=key.trim();prefs.edit().putBoolean("receive",true).putString("host",host).putString("key",key).apply();mode="receive"}
    fun share(){prefs.edit().putBoolean("receive",false).apply();shareKey=newKey();received=null;mode="share"}
    fun stop(){prefs.edit().putBoolean("receive",false).apply();mode="off";shareKey="";received=null;status=""}
}
@Composable
fun rememberPhoneLocationLink(context:Context,foreground:Boolean,localFix:RoadFix?):PhoneLocationLink {
    val app=context.applicationContext
    val link=remember(app){PhoneLocationLink(app)}
    val latest=rememberUpdatedState(localFix)
    LaunchedEffect(link.mode,link.host,link.key,link.shareKey,foreground){
        if(!foreground){link.received=null;return@LaunchedEffect}
        if(link.mode=="receive"){
            val key=decodeKey(link.key)?:return@LaunchedEffect
            while(isActive){
                val ip=link.host.ifBlank{gateway(app)}
                if(!privateIp(ip)){link.status="Wi-Fi / IP?";delay(3000);continue}
                val result=withContext(Dispatchers.IO){runCatching{receiveFix(ip,key)}}
                link.received=result.getOrNull()
                link.status=if(result.isFailure)"Phone link unavailable" else if(link.received==null)"Phone location pending" else "Phone location OK"
                delay(if(result.isFailure)3000 else 1500)
            }
        }else if(link.mode=="share"){
            val key=decodeKey(link.shareKey)?:return@LaunchedEffect
            link.status="Sharing on local Wi-Fi"
            try {
                withContext(Dispatchers.IO){
                    ServerSocket().use{server->
                        server.reuseAddress=true;server.bind(InetSocketAddress(PORT));server.soTimeout=1000
                        while(isActive){
                            val peer=try{server.accept()}catch(_:SocketTimeoutException){continue}
                            peer.use{s->runCatching{
                                if(!privateIp(s.inetAddress.hostAddress.orEmpty()))return@runCatching
                                s.soTimeout=1200
                                val challenge=ByteArray(16);DataInputStream(s.getInputStream()).readFully(challenge)
                                val iv=randomBytes(12)
                                val body=crypt(Cipher.ENCRYPT_MODE,key,iv,challenge,encodeFix(latest.value))
                                DataOutputStream(s.getOutputStream()).apply{write(iv);writeInt(body.size);write(body);flush()}
                            }}
                        }
                    }
                }
            }catch(e:CancellationException){throw e}catch(_:Exception){link.status="Local share unavailable"}
        }
    }
    return link
}
@Composable
fun PhoneLocationDialog(link:PhoneLocationLink,context:Context,lang:String,accent:Color){
    val tr=lang=="tr"
    ProSettingsDialog({link.open=false},if(tr)"Telefon konumu" else "Phone location",accent,content={
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(if(tr)"İki cihazda da RaSaSeR açık olmalı. Telefonda konumu paylaş; araçta aynı Wi-Fi üzerinden anahtarı gir. Konum yerel ağda şifreli aktarılır." else "Open RaSaSeR on both devices. Share on the phone and enter its key on the car over the same Wi-Fi. Location is encrypted on the local network.",color=Color.White)
            TextButton(onClick={link.share()}){Text(if(tr)"Bu telefonun konumunu paylaş" else "Share this phone location",color=accent)}
            if(link.mode=="share"){
                Text(localIps().ifBlank{"Wi-Fi?"},color=Color.White)
                Text(link.shareKey,color=accent)
                TextButton(onClick={val c=context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager;c.setPrimaryClip(android.content.ClipData.newPlainText("RaSaSeR",link.shareKey))}){Text(if(tr)"Anahtarı kopyala" else "Copy key",color=accent)}
            }
            if(link.mode!="share"){
                OutlinedTextField(value=link.host,onValueChange={link.host=it.take(15)},singleLine=true,label={Text(if(tr)"Telefon IP (otomatik için boş)" else "Phone IP (blank = automatic)")})
                OutlinedTextField(value=link.key,onValueChange={link.key=it.take(32)},singleLine=true,label={Text(if(tr)"32 karakter eşleme anahtarı" else "32-character pairing key")})
                TextButton(onClick={link.receive()}){Text(if(tr)"Telefon konumunu al" else "Receive phone location",color=accent)}
            }
            Text(link.status,color=Color.White)
            if(link.mode!="off")TextButton(onClick={link.stop()}){Text(if(tr)"Bağlantıyı kapat" else "Disconnect",color=accent)}
        }
    },closeLabel=uiText(lang,"close"))
}
