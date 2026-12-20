package com.rasaser.launcher

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.math.*

data class RoadFix(val lat:Double,val lon:Double,val accuracy:Float,val speed:Float,val bearing:Float?,val at:Long)
data class RoadLimit(val way:Long,val kmh:Int,val estimated:Boolean,val name:String,val cached:Boolean=false)
private data class Pt(val lat:Double,val lon:Double)
private data class Way(val id:Long,val tags:JSONObject,val points:List<Pt>,val safetyPoints:List<SafetyPoint>)
private data class Match(val way:Way,val distance:Double,val score:Double,val forward:Boolean?)
private data class RoadBatch(val origin:Pt,val at:Long,val ways:List<Way>,val safety:RoadSafetyNetwork)
data class ConnectedRoadData(val limit:RoadLimit?=null,val notices:List<SafetyNotice>?=null,val cached:Boolean=false,val observedAt:Long=0L,val dataReady:Boolean=false)

private fun metres(a:Pt,b:Pt):Double {
    val y=(a.lat-b.lat)*111320
    val x=(a.lon-b.lon)*111320*cos(Math.toRadians((a.lat+b.lat)/2))
    return hypot(x,y)
}
private fun loadRoads(f:RoadFix,endpoint:String):RoadBatch {
    // Only road geometry and public traffic-safety signs: no enforcement-camera query.
    val query="[out:json][timeout:15];way(around:1600,${f.lat},${f.lon})[\"highway\"~\"^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street|service|motorway_link|trunk_link|primary_link|secondary_link|tertiary_link|road)$\"]->.roads;.roads out geom;(node(w.roads)[\"hazard\"];node(w.roads)[\"hazard:forward\"];node(w.roads)[\"hazard:backward\"];node(w.roads)[\"traffic_sign\"=\"city_limit\"];node(w.roads)[\"highway\"~\"^(traffic_signals|crossing|motorway_junction)$\"];node(w.roads)[\"barrier\"=\"toll_booth\"];);out body;"
    val data=JSONObject(readRoadResponse(endpoint+"?data="+URLEncoder.encode(query,"UTF-8")))
    if(data.optString("remark").isNotBlank())throw java.io.IOException("Incomplete road response")
    val arr=data.getJSONArray("elements")
    if(arr.length()>8000)throw java.io.IOException("Road response too large")
    val ways=(0 until arr.length()).mapNotNull { i ->
        val o=arr.optJSONObject(i) ?: return@mapNotNull null
        val tags=o.optJSONObject("tags") ?: return@mapNotNull null
        val geo=o.optJSONArray("geometry") ?: return@mapNotNull null
        if(o.optString("type")!="way")return@mapNotNull null
        val nodes=o.optJSONArray("nodes") ?: return@mapNotNull null
        if(nodes.length()!=geo.length() || geo.length()<2)return@mapNotNull null
        val safetyPoints=(0 until geo.length()).mapNotNull { j->
            val p=geo.optJSONObject(j) ?: return@mapNotNull null
            val id=nodes.optLong(j,-1L);val lat=p.optDouble("lat");val lon=p.optDouble("lon")
            if(id>0 && lat in -90.0..90.0 && lon in -180.0..180.0)SafetyPoint(id,lat,lon) else null
        }
        if(safetyPoints.size!=geo.length())null else Way(o.optLong("id"),tags,safetyPoints.map{Pt(it.lat,it.lon)},safetyPoints)
    }
    if(ways.sumOf{it.safetyPoints.size}>60000)throw java.io.IOException("Road geometry too large")
    val nodeTags=buildMap<Long,Map<String,String>>{
        for(i in 0 until arr.length()){
            val o=arr.optJSONObject(i)?:continue
            if(o.optString("type")!="node")continue
            val t=o.optJSONObject("tags")?:continue
            val id=o.optLong("id",0L)
            if(id>0)put(id,t.keys().asSequence().associateWith{t.optString(it)})
        }
    }
    val safety=RoadSafetyNetwork(ways.map{w->SafetyWay(w.id,w.safetyPoints,w.tags.keys().asSequence().associateWith{w.tags.optString(it)})},nodeTags)
    return RoadBatch(Pt(f.lat,f.lon),SystemClock.elapsedRealtime(),ways,safety)
}
// Read-only public OSM services; use a bounded response and no cookies or account identifiers.
private fun readRoadResponse(address:String):String {
    val c=java.net.URL(address).openConnection() as javax.net.ssl.HttpsURLConnection
    c.connectTimeout=7000;c.readTimeout=18000;c.instanceFollowRedirects=false
    c.setRequestProperty("User-Agent","RaSaSeR-Car/5.8")
    c.setRequestProperty("Accept","application/json")
    try {
        if(c.responseCode!=200)throw java.io.IOException("Road HTTP "+c.responseCode)
        return c.inputStream.bufferedReader(Charsets.UTF_8).use {reader->
            val out=StringBuilder()
            val buffer=CharArray(8192)
            while(true){
                val count=reader.read(buffer)
                if(count<0)break
                if(out.length+count>4*1024*1024)throw java.io.IOException("Road response too large")
                out.append(buffer,0,count)
            }
            out.toString()
        }
    } finally {c.disconnect()}
}
private fun angle(a:Double,b:Double)=abs((a-b+540)%360-180)
private fun match(f:RoadFix,w:Way):Match? {
    var best:Match?=null
    val lonScale=111320*cos(Math.toRadians(f.lat))
    for(i in 0 until w.points.size-1) {
        val a=w.points[i];val b=w.points[i+1]
        val ax=(a.lon-f.lon)*lonScale;val ay=(a.lat-f.lat)*111320
        val dx=(b.lon-a.lon)*lonScale;val dy=(b.lat-a.lat)*111320
        val sq=dx*dx+dy*dy
        if(sq<1) continue
        val t=(-(ax*dx+ay*dy)/sq).coerceIn(0.0,1.0)
        val d=hypot(ax+t*dx,ay+t*dy)
        if(d>min(22.0,max(9.0,f.accuracy.toDouble()+4)))continue
        val head=f.bearing?.takeIf { f.speed.isFinite() && f.speed>=8f }
        val az=(Math.toDegrees(atan2(dx,dy))+360)%360
        val fw=head?.let { angle(it.toDouble(),az)<=90 }
        val one=w.tags.optString("oneway")
        if(fw==false && (one=="yes"||one=="1"||(one.isBlank()&&w.tags.optString("highway")=="motorway")))continue
        if(fw==true && one=="-1")continue
        val difference=head?.let { min(angle(it.toDouble(),az),angle(it.toDouble(),(az+180)%360)) } ?:0.0
        if(difference>45)continue
        val m=Match(w,d,d+difference*.3,fw)
        if(best==null||m.score<best.score)best=m
    }
    return best
}
private fun limitFor(m:Match):RoadLimit? {
    val t=m.way.tags
    // Dynamic, conditional and lane-specific rules cannot be resolved safely here.
    if(t.keys().asSequence().any { it.startsWith("maxspeed") && (it.contains("conditional")||it.contains("variable")||it.contains("lanes")) }) return null
    val forward=t.optString("maxspeed:forward");val backward=t.optString("maxspeed:backward")
    if(m.forward==null && (forward.isNotBlank()||backward.isNotBlank()) && forward!=backward)return null
    val directional=when(m.forward){true->forward;false->backward;null->forward}
    val raw=directional.ifBlank { t.optString("maxspeed") }
    val name=t.optString("name",t.optString("ref"))
    val value=numericRoadSpeed(raw)
    if(value!=null)return RoadLimit(m.way.id,value,false,name)
    // Explicit OSM country/context tags only. Not a signed limit; no definitive voice alert.
    val context=listOf(raw,t.optString("maxspeed:type"),t.optString("source:maxspeed")).firstOrNull { it.startsWith("TR:",true) }?.lowercase()
    val estimate=when(context){"tr:urban"->50;"tr:rural"->90;else->null}
    return estimate?.let { RoadLimit(m.way.id,it,true,name) }
}
private fun select(batch:RoadBatch,f:RoadFix):RoadLimit? {
    if(SystemClock.elapsedRealtime()-batch.at>180000L||metres(batch.origin,Pt(f.lat,f.lon))>950)return null
    val matches=batch.ways.mapNotNull { match(f,it) }.sortedBy { it.score }
    val first=matches.firstOrNull()?:return null
    val limit=limitFor(first)?:return null
    // At junctions or parallel carriageways do not transfer another road's limit.
    if(matches.drop(1).takeWhile { it.score-first.score<8 }.any { other->val x=limitFor(other);x==null||x.kmh!=limit.kmh||x.estimated!=limit.estimated })return null
    return limit
}
private data class RoadReading(val limit:RoadLimit?,val notices:List<SafetyNotice>?,val fix:RoadFix,val batchAt:Long)
@Composable
fun rememberConnectedRoadData(fix:RoadFix?,online:Boolean,networkEpoch:Int=0):ConnectedRoadData {
    val latest by rememberUpdatedState(fix)
    var batches by remember { mutableStateOf<List<RoadBatch>>(emptyList()) }
    var reading by remember { mutableStateOf<RoadReading?>(null) }
    var lastAttempt by remember {mutableLongStateOf(0L)}
    var lastSuccessEpoch by remember {mutableIntStateOf(-1)}
    var failures by remember {mutableIntStateOf(0)}
    val endpoints=remember {listOf("https://overpass-api.de/api/interpreter","https://overpass.private.coffee/api/interpreter")}
    // Reconnect or Wi-Fi/cellular handover refreshes road data automatically, with a shared retry budget.
    LaunchedEffect(online,networkEpoch) {
        while(online) {
            val f=latest
            val now=SystemClock.elapsedRealtime()
            if(f!=null && now-f.at in 0L..12000L) {
                val old=batches.firstOrNull {now-it.at in 0L..120000L && metres(it.origin,Pt(f.lat,f.lon))<=650}
                if((old==null || lastSuccessEpoch!=networkEpoch) && roadFetchDue(now,lastAttempt,failures)) {
                    lastAttempt=now
                    val endpoint=endpoints[failures%endpoints.size]
                    try {
                        val downloaded=withContext(Dispatchers.IO){loadRoads(f,endpoint)}
                        // Keep at most three recent geographic batches in RAM, not a persistent travel history.
                        batches=(listOf(downloaded)+batches.filter {metres(it.origin,downloaded.origin)>250 && now-it.at<=180000L}).take(3)
                        failures=0;lastSuccessEpoch=networkEpoch
                    } catch(e:CancellationException){throw e}
                    catch(_:Exception){failures=(failures+1).coerceAtMost(6)}
                }
            }
            delay(1500L)
        }
    }
    LaunchedEffect(fix,batches) {
        val f=fix
        if(f==null || SystemClock.elapsedRealtime()-f.at !in 0L..12000L) {reading=null;return@LaunchedEffect}
        // Use only a recent nearby batch, never a limit from an unrelated road.
        val now=SystemClock.elapsedRealtime()
        val b=batches.firstOrNull {now-it.at in 0L..180000L && metres(it.origin,Pt(f.lat,f.lon))<=950}
        if(b==null){reading=null;return@LaunchedEffect}
        reading=withContext(Dispatchers.Default){RoadReading(select(b,f),b.safety.upcoming(SafetyFix(f.lat,f.lon,f.accuracy,f.speed,f.bearing)),f,b.at)}
    }
    val f=fix ?: return ConnectedRoadData()
    val now=SystemClock.elapsedRealtime()
    if(now-f.at !in 0L..12000L)return ConnectedRoadData()
    val batch=batches.firstOrNull { now-it.at in 0L..180000L && metres(it.origin,Pt(f.lat,f.lon))<=950 }
    val cached=!online || lastSuccessEpoch!=networkEpoch || failures>0
    val r=reading
    val trusted=r!=null && now-r.batchAt in 0L..180000L && f.at-r.fix.at in 0L..3500L &&
        metres(Pt(f.lat,f.lon),Pt(r.fix.lat,r.fix.lon))<=18.0 &&
        !(f.bearing!=null && r.fix.bearing!=null && f.speed>=8f && angle(f.bearing.toDouble(),r.fix.bearing.toDouble())>25.0)
    val limit=if(trusted)r?.limit?.copy(cached=cached) else null
    return ConnectedRoadData(limit,if(trusted)r?.notices else null,cached,if(trusted)r?.fix?.at?:0L else 0L,batch!=null)

}
fun roadLimitMessage(l:RoadLimit,lang:String):String=when(lang){
    "tr"->if(l.estimated) "Tahmini sınır ${l.kmh}. Trafik levhasını kontrol edin." else "Harita verisine göre bu yolda hız sınırı ${l.kmh} kilometre saat."
    "de"->"Laut Kartendaten: ${l.kmh} km/h."; "es"->"Según el mapa: ${l.kmh} km/h."; "ar"->"حسب الخريطة، الحد ${l.kmh} كيلومتر في الساعة."; "ja"->"地図上の制限速度は時速${l.kmh}キロです。";else->"Map speed limit: ${l.kmh} kilometres per hour."
}
private fun warning(l:RoadLimit,lang:String,over:Boolean):String=when(lang){
    "tr"->(if(over)"Harita hız sınırını aştınız. " else "Hız sınırına yaklaştınız. ")+roadLimitMessage(l,lang)
    "de"->(if(over)"Tempolimit überschritten. " else "Tempolimit nähert sich. ")+roadLimitMessage(l,lang)
    "es"->(if(over)"Límite superado. " else "Se acerca al límite de velocidad. ")+roadLimitMessage(l,lang)
    "ar"->(if(over)"تجاوزت حد السرعة. " else "تقترب من حد السرعة. ")+roadLimitMessage(l,lang)
    "ja"->(if(over)"制限速度を超えています。" else "制限速度に近づいています。")+roadLimitMessage(l,lang)
    else->(if(over)"Speed limit exceeded. " else "Approaching the speed limit. ")+roadLimitMessage(l,lang)
}
@Composable
fun RoadLimitAlerts(limit:RoadLimit?,fix:RoadFix?,lang:String,speak:(String)->Boolean) {
    var lastLimit by remember {mutableIntStateOf(-1)}
    var level by remember {mutableIntStateOf(0)}
    var lastAt by remember {mutableLongStateOf(0L)}
    var lastAttemptAt by remember {mutableLongStateOf(0L)}
    var lastAnnouncedLimit by remember {mutableIntStateOf(-1)}
    var candidateAt by remember {mutableLongStateOf(0L)}
    var candidate by remember {mutableStateOf<RoadLimit?>(null)}
    val latestSpeak by rememberUpdatedState(speak)
    LaunchedEffect(limit,fix,lang) {
        val f=fix?:run {candidate=null;return@LaunchedEffect}
        val l=limit?:run {candidate=null;return@LaunchedEffect}
        if(l.estimated||SystemClock.elapsedRealtime()-f.at !in 0L..12000L){candidate=null;return@LaunchedEffect}
        val now=SystemClock.elapsedRealtime()
        if(candidate?.way!=l.way||candidate?.kmh!=l.kmh){candidate=l;candidateAt=now;return@LaunchedEffect}
        if(now-candidateAt<2500)return@LaunchedEffect
        if(lastLimit!=l.kmh){lastLimit=l.kmh;level=0}
        if(f.speed<l.kmh-10)level=0
        val next=roadWarningLevel(f.speed,l.kmh,l.estimated)
        val elapsed=if(lastAt==0L)Long.MAX_VALUE else now-lastAt
        if(!canRetrySpeech(lastAttemptAt,now))return@LaunchedEffect
        if(canWarnRoad(next,level,elapsed)){
            lastAttemptAt=now
            if(latestSpeak(warning(l,lang,next==2))){
                level=next;lastAt=now;lastAnnouncedLimit=l.kmh
            }
        } else if(lastAnnouncedLimit==-1) {
            // Do not announce every initial GPS fix.
            lastAnnouncedLimit=l.kmh
        } else if(shouldAnnounceLimitChange(lastAnnouncedLimit,l.kmh,f.speed,elapsed,next)) {
            lastAttemptAt=now
            if(latestSpeak(roadLimitMessage(l,lang))){
                lastAt=now;lastAnnouncedLimit=l.kmh
            }
        }
    }
}
@Composable
fun RoadLimitPanel(limit:RoadLimit?,fix:RoadFix?,gps:Boolean,online:Boolean,camera:Boolean,lang:String,accent:Color,modifier:Modifier) {
    Row(modifier,verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        Box(Modifier.size(39.dp).background(Color(0xFFF2F5F6),CircleShape).border(3.dp,Color(0xFFE44444),CircleShape),contentAlignment=Alignment.Center) {
            Text(limit?.let{(if(it.estimated)"~" else "")+it.kmh} ?: "—",fontSize=16.sp,fontWeight=FontWeight.Bold,color=Color(0xFF14202A))
        }
        Column(Modifier.weight(1f)) {
            Text(when(lang){"tr"->"HIZ SINIRI";"de"->"TEMPOLIMIT";"es"->"LÍMITE";"ar"->"حد السرعة";"ja"->"制限速度";else->"SPEED LIMIT"},fontSize=11.sp,fontWeight=FontWeight.Bold,color=accent,maxLines=1)
            val alert=if(gps && fix!=null && limit!=null && SystemClock.elapsedRealtime()-fix.at in 0L..12000L) roadWarningLevel(fix.speed,limit.kmh,limit.estimated) else 0
            Text(when {alert>0->roadAlertLabel(lang,alert);limit!=null->(if(limit.estimated)"~ " else "")+"OSM · "+if(limit.cached)mediaLabel(lang,"offline") else mediaLabel(lang,"signs");!gps->uiText(lang,"gpsMissing");!online->mediaLabel(lang,"offline");else->mediaLabel(lang,"noLimit")},fontSize=11.sp,color=when(alert){2->Color(0xFFFF8888);1->Color(0xFFFFC66A);else->Color.White},maxLines=1)
        }
    }
}
