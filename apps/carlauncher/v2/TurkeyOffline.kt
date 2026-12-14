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
private fun trRoot(c:Context)=File(c.filesDir,"turkey_offline_v2")
private fun trRouteDir(c:Context)=File(trRoot(c),"segments4")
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
// Only a user-selected, versioned local package is installed. No network request.
private fun trAddress(c:Context)=File(trRoot(c),"places.sqlite")
fun trAddressReady(c:Context)=trAddress(c).isFile
private fun normAddress(s:String)=s.trim().lowercase(java.util.Locale.forLanguageTag("tr")).replace(Regex("\\s+")," ")
fun turkeyAddress(c:Context,q:String):GeoPoint? {
    if(!trAddressReady(c))return null
    return runCatching {
        android.database.sqlite.SQLiteDatabase.openDatabase(trAddress(c).absolutePath,null,android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use{db->
            db.rawQuery("SELECT lat,lon FROM places WHERE search_name=? LIMIT 2",arrayOf(normAddress(q))).use{rows->
                if(!rows.moveToFirst())return@use null
                val p=GeoPoint(rows.getDouble(0),rows.getDouble(1))
                if(rows.moveToNext() || !trContains(p))null else p
            }
        }
    }.getOrNull()
}
private val allowedTrFiles=(listOf("turkey.map","places.sqlite")+trSegments.map{"segments4/"+it}).toSet()
private suspend fun importTurkeyPack(c:Context,uri:android.net.Uri,onProgress:(String)->Unit){
    trEngineMutex.lock()
    try{
        withContext(Dispatchers.IO){
            val root=trRoot(c)
            require(!root.exists()){ "Existing package; remove through app settings before replacement" }
            val stage=File(c.filesDir,"turkey_import_stage")
            if(stage.exists())stage.deleteRecursively()
            stage.mkdirs()
            try{
                val input=c.contentResolver.openInputStream(uri)?:throw IOException("Cannot read package")
                java.util.zip.ZipInputStream(input.buffered()).use{zip->
                    require(zip.nextEntry?.name=="manifest.json"){"Invalid manifest"}
                    val manifestBytes=java.io.ByteArrayOutputStream()
                    val buf=ByteArray(65536)
                    while(true){val n=zip.read(buf);if(n<0)break;require(manifestBytes.size()+n<=32768);manifestBytes.write(buf,0,n)}
                    val manifest=JSONObject(manifestBytes.toString("UTF-8"))
                    require(manifest.getInt("format")==1 && manifest.getString("country")=="TR" && manifest.getString("router")=="brouter-1.7.10")
                    val entries=manifest.getJSONObject("files")
                    val names=entries.keys().asSequence().toSet()
                    require(names==allowedTrFiles){"Incomplete package"}
                    var totalExpected=0L
                    for(name in names){
                        val item=entries.getJSONObject(name)
                        val limit=if(name=="turkey.map") 1200L*1024*1024 else 300L*1024*1024
                        val size=item.getLong("size")
                        require(size in 201L..limit && item.getString("sha256").matches(Regex("[0-9a-f]{64}")))
                        totalExpected+=size
                    }
                    require(stage.usableSpace>totalExpected+64L*1024*1024){"Insufficient storage"}
                    val seen=mutableSetOf<String>()
                    while(true){
                        ensureActive()
                        val entry=zip.nextEntry?:break
                        val name=entry.name
                        require(!entry.isDirectory && name in names && seen.add(name)){"Unexpected or duplicate file"}
                        val spec=entries.getJSONObject(name);val expected=spec.getLong("size")
                        val dest=File(stage,name);dest.parentFile!!.mkdirs()
                        val digest=java.security.MessageDigest.getInstance("SHA-256")
                        var size=0L;var last=0L
                        dest.outputStream().buffered().use{out->
                            while(true){
                                ensureActive()
                                val n=zip.read(buf);if(n<0)break
                                size+=n;require(size<=expected){"Invalid file size"}
                                out.write(buf,0,n);digest.update(buf,0,n)
                                if(size-last>=4L*1024*1024){last=size;withContext(Dispatchers.Main){onProgress(name+" · "+(100*size/expected)+"%")}}
                            }
                        }
                        require(size==expected && digest.digest().joinToString(""){"%02x".format(it.toInt() and 255)}==spec.getString("sha256")){"Checksum mismatch"}
                        if(name.endsWith(".rd5"))require(PhysicalFile.checkFileIntegrity(dest)==null){"Routing data invalid"}
                        if(name=="turkey.map")org.mapsforge.map.reader.MapFile(dest).close()
                        if(name=="places.sqlite")android.database.sqlite.SQLiteDatabase.openDatabase(dest.absolutePath,null,android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use{db->
                            db.rawQuery("PRAGMA quick_check",null).use{r->require(r.moveToFirst() && r.getString(0)=="ok")}
                            db.rawQuery("SELECT search_name,lat,lon FROM places LIMIT 1",null).close()
                        }
                    }
                    require(seen==names){"Incomplete package"}
                    require(stage.renameTo(root)){"Installation failed"}
                }
            }finally{if(stage.exists())stage.deleteRecursively()}
        }
    }finally{trEngineMutex.unlock()}
}
// A version-specific, published and independently checked package. No online routing API.
private const val TR_PACKAGE_URL="https://github.com/okiminsozu-droid/RASASER-FREE/releases/download/rasaser-tr-20261214-v1/RaSaSeR-TR.zip"
private const val TR_PACKAGE_BYTES=679684031L
private const val TR_PACKAGE_SHA="8695af0fa2897e04c7f24f1762ad5ab5100b902facd3184837a62315e48459d1"
private fun trPartial(c:Context)=File(c.filesDir,"turkey_rasaser-tr-20261214-v1.part")
private fun trTrustedUrl(url:URL):Boolean {
    val host=url.host.lowercase(java.util.Locale.ROOT)
    return url.protocol=="https" && (host=="github.com" || host=="release-assets.githubusercontent.com" || host=="objects.githubusercontent.com")
}
private suspend fun fetchTurkeyRelease(c:Context,onProgress:(String)->Unit):File=withContext(Dispatchers.IO){
    val dest=trPartial(c)
    if(dest.length()>TR_PACKAGE_BYTES)dest.delete()
    var offset=dest.length()
    if(c.filesDir.usableSpace<TR_PACKAGE_BYTES-offset+64L*1024*1024)throw IOException("Insufficient download storage")
    if(offset<TR_PACKAGE_BYTES){
        var url=URL(TR_PACKAGE_URL)
        var conn:HttpURLConnection?=null
        try {
            var redirects=0
            while(true){
                ensureActive()
                require(trTrustedUrl(url)){"Unexpected download host"}
                val request=url.openConnection() as HttpURLConnection
                conn=request
                request.connectTimeout=20000
                request.readTimeout=45000
                request.instanceFollowRedirects=false
                request.setRequestProperty("Accept-Encoding","identity")
                if(offset>0)request.setRequestProperty("Range","bytes="+offset+"-")
                val response=request.responseCode
                if(response in listOf(301,302,303,307,308)){
                    val location=request.getHeaderField("Location")?:throw IOException("Missing redirect")
                    url=URL(url,location)
                    request.disconnect();conn=null
                    if(++redirects>8)throw IOException("Redirect loop")
                    continue
                }
                if(response==200 && offset>0){dest.delete();offset=0L}
                else if(response==206){
                    val range=request.getHeaderField("Content-Range").orEmpty()
                    require(range=="bytes "+offset+"-"+(TR_PACKAGE_BYTES-1)+"/"+TR_PACKAGE_BYTES){"Invalid resume response"}
                }else if(response!=200)throw IOException("HTTP "+response)
                val length=request.contentLengthLong
                if(length>=0 && length!=TR_PACKAGE_BYTES-offset)throw IOException("Unexpected download length")
                var total=offset
                var last=offset
                request.inputStream.use{input->java.io.FileOutputStream(dest,offset>0).buffered().use{out->
                    val buf=ByteArray(65536)
                    while(true){
                        ensureActive()
                        val n=input.read(buf);if(n<0)break
                        if(total+n>TR_PACKAGE_BYTES)throw IOException("Unexpected extra data")
                        out.write(buf,0,n);total+=n
                        if(total-last>=1024L*1024){last=total;withContext(Dispatchers.Main){onProgress("Türkiye · "+(100*total/TR_PACKAGE_BYTES)+"%")}}
                    }
                }}
                if(total!=TR_PACKAGE_BYTES)throw IOException("Incomplete download; resume available")
                break
            }
        }finally{conn?.disconnect()}
    }
    withContext(Dispatchers.Main){onProgress("SHA-256")}
    val digest=java.security.MessageDigest.getInstance("SHA-256")
    dest.inputStream().buffered().use{input->
        val buf=ByteArray(65536)
        while(true){ensureActive();val n=input.read(buf);if(n<0)break;digest.update(buf,0,n)}
    }
    val hash=digest.digest().joinToString(""){"%02x".format(it.toInt() and 255)}
    if(dest.length()!=TR_PACKAGE_BYTES || hash!=TR_PACKAGE_SHA){dest.delete();throw IOException("Package checksum mismatch")}
    dest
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
        "download"->listOf("Türkiye haritasını indir · 680 MB","Download Türkiye map · 680 MB","Türkei-Karte laden · 680 MB","Descargar Turquía · 680 MB","تنزيل خريطة تركيا · 680 MB","トルコ地図を取得 · 680 MB")
        "resume"->listOf("İndirmeye devam et","Resume download","Download fortsetzen","Reanudar descarga","استئناف التنزيل","ダウンロードを再開")
        "installed"->listOf("Türkiye paketi kuruldu","Türkiye pack installed","Türkei-Paket installiert","Paquete instalado","تم تثبيت حزمة تركيا","トルコパックをインストール済み")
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
    val picker=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null && job?.isActive!=true)job=scope.launch{
            try{importTurkeyPack(c,uri){progress=it};progress=if(tr)"Yerel paket kuruldu" else "Local package installed"}
            catch(e:CancellationException){throw e}catch(e:Exception){progress=e.message?:e.javaClass.simpleName}
            finally{onChanged();job=null}
        }
    }
    fun downloadAndInstall(){
        if(job?.isActive==true || trMapReady(c))return
        job=scope.launch{
            try{
                val file=fetchTurkeyRelease(c){progress=it}
                importTurkeyPack(c,android.net.Uri.fromFile(file)){progress=it}
                withContext(Dispatchers.IO){file.delete()}
                progress=offlineText(lang,"installed")
            }catch(e:CancellationException){throw e}catch(e:Exception){progress=e.message?:e.javaClass.simpleName}
            finally{onChanged();job=null}
        }
    }
    ProSettingsDialog(onClose,offlineText(lang,"title"),accent,content={
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(if(tr)"Türkiye • bağımsız yerel harita paketi" else "Türkiye • independent local map pack",color=Color.White)
            Text("Vector map • "+if(mapReady)"OK" else "—",color=accent)
            Text("Routing • "+count+"/8",color=accent)
            Text("Offline names • "+if(trAddressReady(c))"OK" else "—",color=accent)
            TextButton(enabled=job==null && !mapReady,onClick={downloadAndInstall()}){Text(offlineText(lang,if(trPartial(c).length()>0L)"resume" else "download"),color=accent)}
            TextButton(enabled=job==null && !mapReady,onClick={picker.launch(arrayOf("application/zip","application/octet-stream","*/*"))}){Text(if(tr)"USB / cihazdan Türkiye paketi kur" else "Install Türkiye pack from USB / device",color=accent)}
            Row{Checkbox(checked=autoZoom,onCheckedChange=onAutoZoom);Text(offlineText(lang,"auto"),color=Color.White)}
            if(job!=null){LinearProgressIndicator(Modifier.fillMaxWidth());TextButton(onClick={job?.cancel()}){Text(if(tr)"İptal" else "Cancel")}}
            Text(progress,color=Color.White)
            Text("© OpenStreetMap contributors · ODbL\nopenstreetmap.org/copyright\nBRouter v1.7.10 · MIT\nMapsforge · LGPL-3.0",color=Color.LightGray)
            Text(if(tr)"Koordinat veya benzersiz kayıtlı adla çevrimdışı rota. Harita yerel 2D. Eksik yol verisinde internet kullanılmaz." else "Offline routing by coordinates or a unique indexed name. Local map is 2D. No online routing fallback after installation.",color=Color.LightGray)
        }
    },closeLabel=offlineText(lang,"close"))
}
