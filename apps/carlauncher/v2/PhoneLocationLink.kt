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
class PhoneLocationLink(private val context:Context){
    private val prefs=context.getSharedPreferences("phone_link_v513",Context.MODE_PRIVATE)
    var mode by mutableStateOf(if(PhoneGpsShareService.activeKey.isNotBlank()) "share" else if(prefs.getBoolean("receive",false)) "receive" else "off")
    var host by mutableStateOf(prefs.getString("host","").orEmpty())
    var key by mutableStateOf(prefs.getString("key","").orEmpty())
    var shareKey by mutableStateOf(PhoneGpsShareService.activeKey)
    var status by mutableStateOf("")
    var received by mutableStateOf<RoadFix?>(null)
    var open by mutableStateOf(false)
    fun receive(){if(decodeKey(key)==null || host.isNotBlank() && !privateIp(host.trim())){status="Invalid local IP / key";return};context.stopService(android.content.Intent(context,PhoneGpsShareService::class.java));host=host.trim();key=key.trim();prefs.edit().putBoolean("receive",true).putString("host",host).putString("key",key).apply();mode="receive"}
    fun share(){
        if(androidx.core.content.ContextCompat.checkSelfPermission(context,android.Manifest.permission.ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            status="Precise GPS permission required";return
        }
        if(PhoneGpsShareService.activeKey.isNotBlank()){shareKey=PhoneGpsShareService.activeKey;mode="share";return}
        val nextKey=newKey()
        val intent=android.content.Intent(context,PhoneGpsShareService::class.java).putExtra("key",nextKey)
        try {
            androidx.core.content.ContextCompat.startForegroundService(context,intent)
            prefs.edit().putBoolean("receive",false).apply();shareKey=nextKey;received=null;mode="share";status="Starting GPS share…"
        }catch(e:Exception){status="GPS sharing unavailable"}
    }
    fun stop(){context.stopService(android.content.Intent(context,PhoneGpsShareService::class.java));prefs.edit().putBoolean("receive",false).apply();mode="off";shareKey="";received=null;status=""}
}
@Composable
fun rememberPhoneLocationLink(context:Context,foreground:Boolean,localFix:RoadFix?):PhoneLocationLink {
    val app=context.applicationContext
    val link=remember(app){PhoneLocationLink(app)}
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
                delay(if(result.isFailure)3000 else 1000)
            }
        }else if(link.mode=="share"){
            delay(2000)
            while(isActive && link.mode=="share"){
                link.status=PhoneGpsShareService.state
                if(PhoneGpsShareService.activeKey.isBlank()){link.mode="off";link.shareKey="";break}
                delay(1000)
            }
        }
    }
    return link
}
@Composable
fun PhoneLocationDialog(link:PhoneLocationLink,context:Context,lang:String,accent:Color){
    val tr=lang=="tr"
    ProSettingsDialog({link.open=false},if(tr)"Telefon konumu" else "Phone location",accent,content={
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(if(tr)"Telefonda hassas GPS iznini ver ve konumu paylaş. Araçta aynı Wi-Fi veya telefon erişim noktası üzerinden anahtarı bir kez gir. Telefon ekranı kapalıyken de bildirimle paylaşım sürer. İstediğinde durdurabilirsin." else "Grant precise GPS permission and share on the phone. Enter its key on the car over the same Wi-Fi or hotspot. The notification keeps sharing active with the screen off; stop anytime.",color=Color.White)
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

/** Explicit user-started foreground GPS share. Local AES-GCM only. */
class PhoneGpsShareService: android.app.Service() {
    companion object {
        @Volatile var activeKey=""
            private set
        @Volatile var state=""
            private set
    }
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    @Volatile private var fix:RoadFix?=null
    @Volatile private var server:ServerSocket?=null
    private var worker:Job?=null
    private var lm:android.location.LocationManager?=null
    private val listener=object:android.location.LocationListener {
        override fun onLocationChanged(location:android.location.Location){
            val at=location.elapsedRealtimeNanos/1000000L
            val age=SystemClock.elapsedRealtime()-at
            if(age !in 0L..10000L || !location.hasAccuracy() || location.accuracy !in .1f..50f)return
            val candidate=RoadFix(location.latitude,location.longitude,location.accuracy,
                if(location.hasSpeed())location.speed*3.6f else Float.NaN,
                if(location.hasBearing())location.bearing else null,at)
            val previous=fix
            if(previous!=null && previous.at>=candidate.at)return
            if(location.provider==android.location.LocationManager.NETWORK_PROVIDER && previous!=null && at-previous.at<6000L && previous.accuracy<candidate.accuracy)return
            fix=candidate;state="GPS share active · ±${location.accuracy.toInt()} m"
        }
        override fun onProviderEnabled(provider:String){}
        override fun onProviderDisabled(provider:String){}
        @Suppress("DEPRECATION") override fun onStatusChanged(provider:String?,status:Int,extras:android.os.Bundle?){}
    }
    override fun onBind(intent:android.content.Intent?) : android.os.IBinder? = null
    override fun onStartCommand(intent:android.content.Intent?,flags:Int,startId:Int):Int {
        if(intent?.action=="stop"){stopSelf();return START_NOT_STICKY}
        val keyString=intent?.getStringExtra("key").orEmpty()
        val secret=decodeKey(keyString)
        if(secret==null){stopSelf();return START_NOT_STICKY}
        if(androidx.core.content.ContextCompat.checkSelfPermission(this,android.Manifest.permission.ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED){state="Precise GPS permission required";stopSelf();return START_NOT_STICKY}
        try{
            val manager=getSystemService(android.app.NotificationManager::class.java) ?: throw IllegalStateException("Notifications")
            manager.createNotificationChannel(android.app.NotificationChannel("phone_gps_share","RaSaSeR GPS sharing",android.app.NotificationManager.IMPORTANCE_LOW))
            val stop=android.app.PendingIntent.getService(this,1,android.content.Intent(this,PhoneGpsShareService::class.java).setAction("stop"),android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
            val notification=android.app.Notification.Builder(this,"phone_gps_share").setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle("RaSaSeR · GPS").setContentText("Konum yerel ağda şifreli paylaşılıyor / Local GPS sharing")
                .setOngoing(true).addAction(android.R.drawable.ic_menu_close_clear_cancel,"Durdur / Stop",stop).build()
            if(android.os.Build.VERSION.SDK_INT>=29)startForeground(48765,notification,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) else startForeground(48765,notification)
            activeKey=keyString;state="Waiting for phone GPS";fix=null
            worker?.cancel();runCatching{server?.close()};lm?.removeUpdates(listener)
            lm=getSystemService(android.location.LocationManager::class.java)
            val managerLocation=lm ?: throw IllegalStateException("Location manager")
            val providers=listOf(android.location.LocationManager.GPS_PROVIDER,android.location.LocationManager.NETWORK_PROVIDER).filter{it in managerLocation.allProviders}
            for(provider in providers)runCatching{managerLocation.requestLocationUpdates(provider,1000L,0f,listener,android.os.Looper.getMainLooper())}
            worker=scope.launch {
                try {
                    ServerSocket().use{socket->
                        server=socket;socket.reuseAddress=true;socket.bind(InetSocketAddress(PORT));socket.soTimeout=1000
                        while(isActive){
                            val peer=try{socket.accept()}catch(_:SocketTimeoutException){continue}
                            peer.use{s->runCatching{
                                if(!privateIp(s.inetAddress.hostAddress.orEmpty()))return@runCatching
                                s.soTimeout=1200
                                val challenge=ByteArray(16);DataInputStream(s.getInputStream()).readFully(challenge)
                                val iv=randomBytes(12)
                                val body=crypt(Cipher.ENCRYPT_MODE,secret,iv,challenge,encodeFix(fix))
                                DataOutputStream(s.getOutputStream()).apply{write(iv);writeInt(body.size);write(body);flush()}
                            }}
                        }
                    }
                }catch(e:CancellationException){throw e}catch(_:Exception){if(isActive){state="Local GPS sharing unavailable";stopSelf()}}
            }
        }catch(_:Exception){state="GPS sharing unavailable";stopSelf()}
        return START_NOT_STICKY
    }
    override fun onDestroy(){
        activeKey="";state="GPS sharing stopped";fix=null
        worker?.cancel();scope.cancel();runCatching{server?.close()};runCatching{lm?.removeUpdates(listener)}
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy()
    }
}
