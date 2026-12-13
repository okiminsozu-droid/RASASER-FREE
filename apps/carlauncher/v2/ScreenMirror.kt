package com.rasaser.launcher

import android.app.*
import android.content.*
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.*
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.*
import java.net.*
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private const val MIRROR_TYPE="_rasaser-mirror._tcp."
private const val FRAME_LIMIT=600000
private val secureRandom=SecureRandom()
private fun randomData(n:Int)=ByteArray(n).also{secureRandom.nextBytes(it)}
private fun keyString()=randomData(16).joinToString(""){"%02x".format(it.toInt() and 255)}
private fun mirrorKey(s:String)=s.trim().takeIf{it.matches(Regex("[0-9a-fA-F]{32}"))}?.chunked(2)?.map{it.toInt(16).toByte()}?.toByteArray()
private fun localAddress(s:String):Boolean {
    val p=s.split(".").map{it.toIntOrNull()?:-1}
    return p.size==4 && p.all{it in 0..255} && (p[0]==10 || p[0]==192 && p[1]==168 || p[0]==172 && p[1] in 16..31)
}
private fun frameCrypt(mode:Int,key:ByteArray,iv:ByteArray,challenge:ByteArray,seq:Int,body:ByteArray):ByteArray =
    Cipher.getInstance("AES/GCM/NoPadding").apply{
        init(mode,SecretKeySpec(key,"AES"),GCMParameterSpec(128,iv))
        updateAAD(challenge);updateAAD(java.nio.ByteBuffer.allocate(4).putInt(seq).array())
    }.doFinal(body)
private fun localAddresses():String=runCatching{
    java.util.Collections.list(NetworkInterface.getNetworkInterfaces()).flatMap{java.util.Collections.list(it.inetAddresses)}
        .mapNotNull{it.hostAddress}.filter(::localAddress).distinct().joinToString(" / ")
}.getOrDefault("")
fun mirrorText(lang:String,key:String):String {
    val words=when(key){
        "title"->listOf("Ekran yansıtma","Screen mirroring","Bildschirmspiegelung","Duplicar pantalla","انعكاس الشاشة","画面ミラーリング")
        "receive"->listOf("Yolcu ekranı · Alıcı","Passenger screen · Receive","Fahrgastbildschirm · Empfangen","Pantalla del pasajero · Recibir","شاشة الركاب · استقبال","乗客画面・受信")
        "send"->listOf("Telefon · Paylaş","Phone · Share","Telefon · Teilen","Teléfono · Compartir","الهاتف · مشاركة","スマートフォン・共有")
        "native"->listOf("Sistem ekran yansıtma","System casting","Systemübertragung","Emisión del sistema","البث من النظام","システムキャスト")
        else->listOf("Kapat","Close","Schließen","Cerrar","إغلاق","閉じる")
    }
    return words[listOf("tr","en","de","es","ar","ja").indexOf(lang).coerceAtLeast(0)]
}
private data class MirrorPeer(val name:String,val ip:String,val port:Int)
private data class NativeReceiver(val label:String,val pkg:String)
private fun nativeReceivers(context:Context):List<NativeReceiver> {
    val pm=context.packageManager
    val query=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return runCatching{pm.queryIntentActivities(query,0).mapNotNull{
        val pkg=it.activityInfo.packageName
        val label=it.loadLabel(pm).toString()
        val n=(label+" "+pkg).lowercase(java.util.Locale.ROOT)
        if(pkg!=context.packageName && listOf("miracast","wireless display","screen mirroring","screen cast","screen share","zlink","tlink","easyconnection","carbitlink","autolink","speedplay").any{n.contains(it)}) NativeReceiver(label,pkg) else null
    }.distinctBy{it.pkg}}.getOrDefault(emptyList())
}

@Composable
fun ScreenMirrorDialog(context:Context,lang:String,accent:Color,foreground:Boolean,onClose:()->Unit){
    val tr=lang=="tr"
    val app=context.applicationContext
    // Video receiver is only for a dedicated rear passenger installation.
    val rear=remember{context.getSharedPreferences("tv_v31",Context.MODE_PRIVATE).getBoolean("rear_passenger_display",false)}
    var mode by remember{mutableStateOf("menu")}
    var peerList by remember{mutableStateOf<List<MirrorPeer>>(emptyList())}
    var ip by remember{mutableStateOf("")}
    var port by remember{mutableStateOf("")}
    var code by remember{mutableStateOf("")}
    var receiverCode by remember{mutableStateOf(keyString())}
    var receiverPort by remember{mutableIntStateOf(0)}
    var status by remember{mutableStateOf("")}
    var frame by remember{mutableStateOf<Bitmap?>(null)}
    var discoveredName by remember{mutableStateOf("RaSaSeR CAR")}
    val natives=remember{nativeReceivers(context)}
    val manager=remember{app.getSystemService(Context.NSD_SERVICE) as NsdManager}
    val projectionManager=remember{context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager}
    val capture=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){result->
        val consent=result.data
        if(result.resultCode==Activity.RESULT_OK && consent!=null && localAddress(ip) && (port.toIntOrNull()?:0) in 1024..65535 && mirrorKey(code)!=null){
            val intent=Intent(context,ScreenShareService::class.java).putExtra("consent",consent)
                .putExtra("result",result.resultCode).putExtra("ip",ip).putExtra("port",port.toInt()).putExtra("code",code)
            runCatching{androidx.core.content.ContextCompat.startForegroundService(context,intent)}
                .onSuccess{status=if(tr)"Paylaşım başlatıldı" else "Sharing started"}
                .onFailure{status=it.javaClass.simpleName}
        }
    }
    DisposableEffect(mode,foreground){
        if(mode!="send" || !foreground){onDispose{}}else{
            val handler=Handler(Looper.getMainLooper())
            var active=true
            var resolving=false
            val pending=java.util.ArrayDeque<NsdServiceInfo>()
            fun resolveNext(){
                if(!active || resolving || pending.isEmpty())return
                val info=pending.removeFirst();resolving=true
                val resolver=object:NsdManager.ResolveListener{
                    override fun onResolveFailed(serviceInfo:NsdServiceInfo,errorCode:Int){handler.post{resolving=false;resolveNext()}}
                    override fun onServiceResolved(serviceInfo:NsdServiceInfo){handler.post{
                        if(active){
                            val address=serviceInfo.host?.hostAddress.orEmpty()
                            if(localAddress(address))peerList=(peerList.filterNot{it.name==serviceInfo.serviceName}+MirrorPeer(serviceInfo.serviceName,address,serviceInfo.port))
                        }
                        resolving=false;resolveNext()
                    }}
                }
                runCatching{manager.resolveService(info,resolver)}.onFailure{resolving=false}
            }
            val listener=object:NsdManager.DiscoveryListener{
                override fun onDiscoveryStarted(serviceType:String){}
                override fun onDiscoveryStopped(serviceType:String){}
                override fun onStartDiscoveryFailed(serviceType:String,errorCode:Int){handler.post{if(active)status="Discovery: "+errorCode}}
                override fun onStopDiscoveryFailed(serviceType:String,errorCode:Int){}
                override fun onServiceFound(serviceInfo:NsdServiceInfo){handler.post{if(active && serviceInfo.serviceType.startsWith("_rasaser-mirror.")){pending.add(serviceInfo);resolveNext()}}}
                override fun onServiceLost(serviceInfo:NsdServiceInfo){handler.post{if(active)peerList=peerList.filterNot{it.name==serviceInfo.serviceName}}}
            }
            val registered=runCatching{manager.discoverServices(MIRROR_TYPE,NsdManager.PROTOCOL_DNS_SD,listener)}.isSuccess
            onDispose{active=false;if(registered)runCatching{manager.stopServiceDiscovery(listener)}}
        }
    }
    LaunchedEffect(mode,foreground,rear){
        if(mode!="receive" || !foreground || !rear){frame=null;receiverPort=0;return@LaunchedEffect}
        val server=runCatching{ServerSocket(0).apply{soTimeout=1000}}.getOrElse{status=it.javaClass.simpleName;return@LaunchedEffect}
        val handler=Handler(Looper.getMainLooper())
        var active=true
        val registration=object:NsdManager.RegistrationListener{
            override fun onServiceRegistered(info:NsdServiceInfo){handler.post{if(active)discoveredName=info.serviceName}}
            override fun onRegistrationFailed(info:NsdServiceInfo,errorCode:Int){handler.post{if(active)status="Discovery: "+errorCode}}
            override fun onServiceUnregistered(info:NsdServiceInfo){}
            override fun onUnregistrationFailed(info:NsdServiceInfo,errorCode:Int){}
        }
        receiverPort=server.localPort
        val registered=runCatching{
            manager.registerService(NsdServiceInfo().apply{serviceName="RaSaSeR CAR";serviceType=MIRROR_TYPE;this.port=server.localPort},NsdManager.PROTOCOL_DNS_SD,registration)
        }.isSuccess
        val key=mirrorKey(receiverCode)!!
        status=if(tr)"Telefon bekleniyor" else "Waiting for phone"
        try{
            withContext(Dispatchers.IO){
                while(isActive){
                    val socket=try{server.accept()}catch(_:SocketTimeoutException){continue}
                    socket.use{s->
                        if(!localAddress(s.inetAddress.hostAddress.orEmpty()))return@use
                        s.soTimeout=5000
                        try{
                            val challenge=randomData(16)
                            s.getOutputStream().write(challenge);s.getOutputStream().flush()
                            val input=DataInputStream(BufferedInputStream(s.getInputStream()))
                            var seq=0
                            while(isActive){
                                val iv=ByteArray(12);input.readFully(iv)
                                val len=input.readInt();require(len in 17..FRAME_LIMIT)
                                val encrypted=ByteArray(len);input.readFully(encrypted)
                                val jpeg=frameCrypt(Cipher.DECRYPT_MODE,key,iv,challenge,seq++,encrypted)
                                val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                                BitmapFactory.decodeByteArray(jpeg,0,jpeg.size,bounds)
                                require(bounds.outWidth in 1..1600 && bounds.outHeight in 1..1600)
                                val bmp=BitmapFactory.decodeByteArray(jpeg,0,jpeg.size)?:continue
                                withContext(Dispatchers.Main){frame=bmp;status=if(tr)"Telefon bağlı" else "Phone connected"}
                            }
                        }catch(e:CancellationException){throw e}catch(_:Exception){withContext(Dispatchers.Main){frame=null;status=if(tr)"Telefon bekleniyor" else "Waiting for phone"}}
                    }
                }
            }
        }finally{active=false;runCatching{server.close()};if(registered)runCatching{manager.unregisterService(registration)};frame=null;receiverPort=0}
    }
    ProSettingsDialog(onClose,mirrorText(lang,"title"),accent,content={
        if(mode=="receive" && frame!=null){
            Image(frame!!.asImageBitmap(),contentDescription=mirrorText(lang,"title"),modifier=Modifier.weight(1f).fillMaxWidth(),contentScale=ContentScale.Fit)
            Text(status,color=accent)
            TextButton(onClick={mode="menu";frame=null}){Text(mirrorText(lang,"close"))}
        }else Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            if(mode=="menu"){
                Text(if(tr)"Yerleşik sistem yansıtma alıcısı varsa telefonun kendi yansıtma menüsünde görünür. Yoksa RaSaSeR üzerinden yerel ağla paylaş." else "System casting requires a compatible built-in receiver. Otherwise use RaSaSeR local sharing.",color=Color.White)
                TextButton(onClick={runCatching{context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS))}.onFailure{status=it.javaClass.simpleName}}){Text(mirrorText(lang,"native"),color=accent)}
                if(rear){
                    natives.forEach{n->TextButton(onClick={runCatching{context.packageManager.getLaunchIntentForPackage(n.pkg)?.let{context.startActivity(it)}}.onFailure{status=it.javaClass.simpleName}}){Text(n.label,color=accent)}}
                    TextButton(onClick={receiverCode=keyString();mode="receive"}){Text(mirrorText(lang,"receive"),color=accent)}
                }else Text(if(tr)"Alıcı modu yalnızca sürücünün görüş alanı dışındaki arka koltuk profili içindir." else "Receiving is for rear passenger screens outside the driver's view.",color=Color.LightGray)
                TextButton(onClick={peerList=emptyList();mode="send"}){Text(mirrorText(lang,"send"),color=accent)}
            }else if(mode=="receive"){
                Text(discoveredName,color=accent)
                Text(localAddresses()+" : "+receiverPort,color=Color.White)
                Text(receiverCode,color=accent)
                Text(if(tr)"Telefonda RaSaSeR > Ekran yansıtma > Telefon · Paylaş. Cihazı seç ve anahtarı gir." else "On the phone open RaSaSeR screen mirroring, choose Share, select this device and enter the key.",color=Color.White)
                TextButton(onClick={mode="menu"}){Text(mirrorText(lang,"close"))}
            }else{
                Text(if(tr)"Aynı Wi-Fi ağındaki RaSaSeR alıcıları:" else "RaSaSeR receivers on this Wi-Fi:",color=Color.White)
                peerList.forEach{peer->TextButton(onClick={ip=peer.ip;port=peer.port.toString()}){Text(peer.name+" · "+peer.ip,color=accent)}}
                OutlinedTextField(value=ip,onValueChange={ip=it.take(15)},singleLine=true,label={Text("IP")})
                OutlinedTextField(value=port,onValueChange={port=it.filter(Char::isDigit).take(5)},singleLine=true,label={Text("Port")})
                OutlinedTextField(value=code,onValueChange={code=it.take(32)},singleLine=true,label={Text(if(tr)"Eşleme anahtarı" else "Pairing key")})
                TextButton(enabled=localAddress(ip) && (port.toIntOrNull()?:0) in 1024..65535 && mirrorKey(code)!=null,onClick={capture.launch(projectionManager.createScreenCaptureIntent())}){Text(if(tr)"Ekranı paylaş" else "Share screen",color=accent)}
                TextButton(onClick={context.stopService(Intent(context,ScreenShareService::class.java));status=if(tr)"Paylaşım kapatıldı" else "Sharing stopped"}){Text(if(tr)"Paylaşımı durdur" else "Stop sharing")}
                TextButton(onClick={mode="menu"}){Text(mirrorText(lang,"close"))}
            }
            if(status.isNotBlank())Text(status,color=accent)
        }
    },closeLabel=mirrorText(lang,"close"))
}

class ScreenShareService:Service(){
    private var projection:MediaProjection?=null
    private var virtual:VirtualDisplay?=null
    private var reader:ImageReader?=null
    private var thread:HandlerThread?=null
    @Volatile private var running=false
    @Volatile private var socket:Socket?=null
    private val latest=AtomicReference<ByteArray?>(null)
    private var worker:Thread?=null
    override fun onBind(intent:Intent?)=null
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
        if(intent?.action=="STOP"){stopSelf();return START_NOT_STICKY}
        if(running)return START_NOT_STICKY
        val ip=intent?.getStringExtra("ip").orEmpty()
        val port=intent?.getIntExtra("port",0)?:0
        val key=mirrorKey(intent?.getStringExtra("code").orEmpty())
        @Suppress("DEPRECATION") val data=intent?.getParcelableExtra<Intent>("consent")
        if(!localAddress(ip) || port !in 1024..65535 || key==null || data==null){stopSelf();return START_NOT_STICKY}
        try{
            val nm=getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel("rasaser_mirror","RaSaSeR screen sharing",NotificationManager.IMPORTANCE_LOW))
            val stop=PendingIntent.getService(this,1,Intent(this,ScreenShareService::class.java).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val notification=Notification.Builder(this,"rasaser_mirror").setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("RaSaSeR · Screen sharing").setContentText("Local encrypted screen sharing").setOngoing(true).addAction(Notification.Action.Builder(null,"Stop",stop).build()).build()
            startForeground(514,notification)
            running=true
            val manager=getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val mp=manager.getMediaProjection(intent!!.getIntExtra("result",Activity.RESULT_CANCELED),data)?:throw IOException("No projection")
            projection=mp
            mp.registerCallback(object:MediaProjection.Callback(){override fun onStop(){stopSelf()}},Handler(Looper.getMainLooper()))
            val metrics=resources.displayMetrics
            val scale=minOf(1f,960f/maxOf(metrics.widthPixels,metrics.heightPixels))
            val w=(metrics.widthPixels*scale).toInt().coerceAtLeast(2)
            val h=(metrics.heightPixels*scale).toInt().coerceAtLeast(2)
            val t=HandlerThread("RaSaSeR-mirror").also{it.start()};thread=t
            val images=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,2);reader=images
            var previousAt=0L
            images.setOnImageAvailableListener({source->
                val image=runCatching{source.acquireLatestImage()}.getOrNull()?:return@setOnImageAvailableListener
                image.use{
                    val now=SystemClock.elapsedRealtime()
                    if(!running || now-previousAt<220L)return@use
                    previousAt=now
                    runCatching{
                        val plane=image.planes[0];val stride=plane.rowStride/plane.pixelStride
                        val padded=Bitmap.createBitmap(stride,h,Bitmap.Config.ARGB_8888)
                        try{
                            padded.copyPixelsFromBuffer(plane.buffer)
                            val cropped=Bitmap.createBitmap(padded,0,0,w,h)
                            try{
                                val bytes=ByteArrayOutputStream()
                                cropped.compress(Bitmap.CompressFormat.JPEG,65,bytes)
                                val jpeg=bytes.toByteArray();if(jpeg.size<FRAME_LIMIT-16)latest.set(jpeg)
                            }finally{if(cropped!==padded)cropped.recycle()}
                        }finally{padded.recycle()}
                    }
                }
            },Handler(t.looper))
            virtual=mp.createVirtualDisplay("RaSaSeR local share",w,h,metrics.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,images.surface,null,null)
            worker=Thread{
                try{
                    Socket().use{s->
                        socket=s;s.connect(InetSocketAddress(ip,port),3000);s.soTimeout=4000
                        val challenge=ByteArray(16);DataInputStream(s.getInputStream()).readFully(challenge)
                        val out=DataOutputStream(BufferedOutputStream(s.getOutputStream()))
                        var seq=0
                        while(running && !Thread.currentThread().isInterrupted){
                            val jpeg=latest.getAndSet(null)
                            if(jpeg==null){Thread.sleep(50);continue}
                            val iv=randomData(12);val encrypted=frameCrypt(Cipher.ENCRYPT_MODE,key,iv,challenge,seq++,jpeg)
                            out.write(iv);out.writeInt(encrypted.size);out.write(encrypted);out.flush()
                        }
                    }
                }catch(_:Exception){}finally{socket=null;Handler(Looper.getMainLooper()).post{stopSelf()}}
            }.also{it.start()}
        }catch(_:Exception){stopSelf()}
        return START_NOT_STICKY
    }
    override fun onDestroy(){
        running=false
        runCatching{socket?.close()};worker?.interrupt()
        runCatching{virtual?.release()};runCatching{reader?.close()};runCatching{projection?.stop()}
        thread?.quitSafely();latest.set(null)
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy()
    }
}
