package com.rasaser.launcher

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import btools.router.RoutingContext
import btools.router.RoutingEngine
import btools.router.RoutingParamCollector
import btools.mapaccess.PhysicalFile
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.mapsforge.MapsForgeTileSource
import org.osmdroid.mapsforge.MapsForgeTileProvider
import org.osmdroid.tileprovider.util.SimpleRegisterReceiver
import org.osmdroid.views.MapView
import org.osmdroid.util.GeoPoint

private val trSegments=(25..40 step 5).flatMap { lon -> listOf(35,40).map { lat -> "E${lon}_N${lat}.rd5" } }
private const val MAP_URL="https://download.mapsforge.org/maps/v5/europe/turkey.map"
private const val ROUTE_URL="https://brouter.de/brouter/segments4/"
private fun trRoot(c:Context)=File(c.filesDir,"turkey_offline_v1").apply{mkdirs()}
private fun trRouteDir(c:Context)=File(trRoot(c),"segments4").apply{mkdirs()}
private fun trMap(c:Context)=File(trRoot(c),"turkey.map")
private fun trProfile(c:Context):File {
    val dir=File(trRoot(c),"profiles2").apply{mkdirs()}
    for(name in listOf("car-vario.brf","lookups.dat","BRouter-LICENSE.txt")){
        val dest=File(dir,name)
        if(!dest.isFile) c.assets.open("turkey_router/"+name).use{input->dest.outputStream().use{input.copyTo(it)}}
    }
    return File(dir,"car-vario.brf")
}
fun trRouteCount(c:Context)=trSegments.count{File(trRouteDir(c),it).length()>200L}
fun trMapReady(c:Context)=trMap(c).length()>1024L
private fun trContains(p:GeoPoint)=p.latitude in 35.0..42.5 && p.longitude in 25.0..45.0
// Route calculation and the data installer are mutually exclusive.
private val trEngineMutex=kotlinx.coroutines.sync.Mutex()
suspend fun turkeyOfflineRoute(c:Context,from:GeoPoint,to:GeoPoint):JSONObject? {
    if(trRouteCount(c)!=trSegments.size || !trContains(from) || !trContains(to))return null
    trEngineMutex.lock()
    try {
        return withContext(Dispatchers.IO){
            val rc=RoutingContext().apply{localFunction=trProfile(c).absolutePath;memoryclass=48}
            val points=RoutingParamCollector().readPositions(doubleArrayOf(from.longitude,to.longitude),doubleArrayOf(from.latitude,to.latitude))
            val engine=RoutingEngine(null,null,trRouteDir(c),points,rc,RoutingEngine.BROUTER_ENGINEMODE_ROUTING)
            engine.quite=true
            engine.doRun(45000L)
            if(engine.errorMessage!=null)throw IOException(engine.errorMessage)
            val track=engine.foundTrack?:throw IOException("No offline route")
            if(track.nodes.size<2 || track.distance<=0 || track.nodes.size>300000)throw IOException("Invalid route")
            val coords=JSONArray()
            track.nodes.forEach{node->coords.put(JSONArray().put(node.iLon/1000000.0-180.0).put(node.iLat/1000000.0-90.0))}
            JSONObject().put("distance",track.distance).put("duration",track.totalSeconds)
                .put("geometry",JSONObject().put("coordinates",coords)).put("offline",true)
        }
    } finally{trEngineMutex.unlock()}
}
// One pack file at a time, no cleartext, no unbounded writes, no replacing an active file.
private suspend fun downloadTrFile(url:String,dest:File,limit:Long,validate:(File)->Unit,onProgress:(String)->Unit){
    withContext(Dispatchers.IO){
        val temp=File(dest.parentFile,dest.name+".part")
        if(dest.isFile)return@withContext
        val conn=URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout=15000;conn.readTimeout=30000;conn.instanceFollowRedirects=false
        conn.setRequestProperty("User-Agent","RaSaSeR-TurkeyOffline/1.0")
        try{
            if(conn.responseCode!=200)throw IOException("HTTP "+conn.responseCode)
            val length=conn.contentLengthLong
            if(length<=0L || length>limit || dest.parentFile!!.usableSpace<length+32L*1024*1024)throw IOException("File size / storage")
            var total=0L;var last=0L
            conn.inputStream.use{input->temp.outputStream().buffered().use{output->
                val buf=ByteArray(65536)
                while(true){
                    ensureActive()
                    val n=input.read(buf);if(n<0)break
                    total+=n;if(total>length || total>limit)throw IOException("Size mismatch")
                    output.write(buf,0,n)
                    if(total-last>=1024L*1024){last=total;withContext(Dispatchers.Main){onProgress(dest.name+" · "+(100*total/length)+"%")}}
                }
            }}
            if(total!=length)throw IOException("Incomplete file")
            validate(temp)
            if(!temp.renameTo(dest))throw IOException("Install failed")
        }finally{conn.disconnect();if(temp.exists())temp.delete()}
    }
}
fun installTurkeyMapProvider(c:Context,map:MapView):Boolean {
    if(!trMapReady(c))return false
    return runCatching{
        MapsForgeTileSource.createInstance(c.applicationContext as Application)
        val source=MapsForgeTileSource.createFromFiles(arrayOf(trMap(c)))
        map.setTileProvider(MapsForgeTileProvider(SimpleRegisterReceiver(c),source,null))
        map.setUseDataConnection(false)
        map.invalidate()
        true
    }.getOrDefault(false)
}
fun offlineText(lang:String,key:String):String {
    val labels=when(key){
        "title"->listOf("Türkiye çevrimdışı","Türkiye offline","Türkei offline","Turquía sin conexión","تركيا دون اتصال","トルコ オフライン")
        "map"->listOf("Vektör harita indir","Download vector map","Vektorkarte laden","Descargar mapa vectorial","تنزيل الخريطة المتجهة","ベクトル地図を取得")
        "route"->listOf("Rota verisini indir","Download routing data","Routendaten laden","Descargar rutas","تنزيل بيانات المسار","経路データを取得")
        "auto"->listOf("Otomatik sürüş yakınlaştırması","Auto driving zoom","Automatischer Fahrzoom","Zoom automático","تكبير تلقائي","自動ズーム")
        else->listOf("Kapat","Close","Schließen","Cerrar","إغلاق","閉じる")
    }
    return labels[listOf("tr","en","de","es","ar","ja").indexOf(lang).let{if(it<0)1 else it}]
}
@Composable
fun TurkeyOfflineDialog(c:Context,lang:String,accent:Color,revision:Int,autoZoom:Boolean,onAutoZoom:(Boolean)->Unit,onChanged:()->Unit,onClose:()->Unit){
    val tr=lang=="tr"
    val scope=rememberCoroutineScope()
    var job by remember{mutableStateOf<Job?>(null)}
    var progress by remember{mutableStateOf("")}
    val count=remember(revision,progress){trRouteCount(c)}
    val mapReady=remember(revision,progress){trMapReady(c)}
    fun install(map:Boolean){
        if(job?.isActive==true)return
        job=scope.launch{
            try{
                trEngineMutex.lock()
                try{
                    if(map){
                        downloadTrFile(MAP_URL,trMap(c),1200L*1024*1024,{file->
                            org.mapsforge.map.reader.MapFile(file).close()
                        }){progress=it}
                    }else{
                        trProfile(c)
                        for(name in trSegments){
                            downloadTrFile(ROUTE_URL+name,File(trRouteDir(c),name),200L*1024*1024,{file->
                                val error=PhysicalFile.checkFileIntegrity(file)
                                if(error!=null)throw IOException(error)
                            }){progress=it}
                        }
                    }
                }finally{trEngineMutex.unlock()}
                progress=if(tr)"Kurulum tamamlandı" else "Installed"
            }catch(e:CancellationException){throw e}catch(e:Exception){progress=e.message?:e.javaClass.simpleName}
            finally{onChanged();job=null}
        }
    }
    ProSettingsDialog(onClose,offlineText(lang,"title"),accent,content={
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(if(tr)"Türkiye başlangıç paketi • internet yalnızca indirme için gerekir." else "Türkiye starter pack • internet required for download only.",color=Color.White)
            Text("Mapsforge • "+if(mapReady)"OK" else "586 MiB",color=accent)
            Text("BRouter • "+count+"/8 • ~211 MB",color=accent)
            TextButton(enabled=job==null && !mapReady,onClick={install(true)}){Text(offlineText(lang,"map"),color=accent)}
            TextButton(enabled=job==null && count<8,onClick={install(false)}){Text(offlineText(lang,"route"),color=accent)}
            Row{Checkbox(checked=autoZoom,onCheckedChange=onAutoZoom);Text(offlineText(lang,"auto"),color=Color.White)}
            if(job!=null){LinearProgressIndicator(Modifier.fillMaxWidth());TextButton(onClick={job?.cancel()}){Text(if(tr)"İptal" else "Cancel")}}
            Text(progress,color=Color.White)
            Text("© OpenStreetMap contributors · ODbL\nopenstreetmap.org/copyright\nBRouter v1.7.10 · MIT\nMapsforge · LGPL-3.0",color=Color.LightGray)
            Text(if(tr)"İlk sürümde adres araması çevrimiçi; koordinatla çevrimdışı rota. Harita yerel 2D. Yol verisi eksikse rota hesaplanmaz." else "Initial version: online address lookup, offline routing by coordinates. Local map is 2D. Missing road data prevents offline routing.",color=Color.LightGray)
        }
    },closeLabel=offlineText(lang,"close"))
}
