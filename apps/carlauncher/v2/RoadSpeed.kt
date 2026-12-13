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
data class RoadLimit(val way:Long,val kmh:Int,val estimated:Boolean,val name:String)
private data class Pt(val lat:Double,val lon:Double)
private data class Way(val id:Long,val tags:JSONObject,val points:List<Pt>)
private data class Match(val way:Way,val distance:Double,val score:Double,val forward:Boolean?)
private data class RoadBatch(val origin:Pt,val at:Long,val ways:List<Way>)

private fun metres(a:Pt,b:Pt):Double {
    val y=(a.lat-b.lat)*111320
    val x=(a.lon-b.lon)*111320*cos(Math.toRadians((a.lat+b.lat)/2))
    return hypot(x,y)
}
private fun loadRoads(f:RoadFix):RoadBatch {
    val query="[out:json][timeout:12];way(around:1100,${f.lat},${f.lon})[\"highway\"~\"^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street|service|motorway_link|trunk_link|primary_link|secondary_link|tertiary_link|road)$\"];out geom;"
    val data=JSONObject(httpGet("https://overpass-api.de/api/interpreter?data="+URLEncoder.encode(query,"UTF-8")))
    val arr=data.getJSONArray("elements")
    val ways=(0 until arr.length()).mapNotNull { i ->
        val o=arr.optJSONObject(i) ?: return@mapNotNull null
        val tags=o.optJSONObject("tags") ?: return@mapNotNull null
        val geo=o.optJSONArray("geometry") ?: return@mapNotNull null
        val points=(0 until geo.length()).mapNotNull { j->geo.optJSONObject(j)?.let { p->Pt(p.optDouble("lat"),p.optDouble("lon")) }.takeIf { it!=null && it.lat.isFinite() && it.lon.isFinite() } }
        if(points.size<2) null else Way(o.optLong("id"),tags,points)
    }
    return RoadBatch(Pt(f.lat,f.lon),SystemClock.elapsedRealtime(),ways)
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
private data class RoadReading(val limit:RoadLimit,val fix:RoadFix,val batchAt:Long)
@Composable
fun rememberRoadLimit(fix:RoadFix?,online:Boolean):RoadLimit? {
    val latest by rememberUpdatedState(fix)
    var batch by remember { mutableStateOf<RoadBatch?>(null) }
    var reading by remember { mutableStateOf<RoadReading?>(null) }
    LaunchedEffect(online) {
        var lastAttempt=0L
        var failures=0
        while(true) {
            val f=latest
            val now=SystemClock.elapsedRealtime()
            val old=batch
            if(f!=null && now-f.at in 0L..12000L && online) {
                val need=old==null||now-old.at>120000L||metres(old.origin,Pt(f.lat,f.lon))>550
                if(need&&(lastAttempt==0L||now-lastAttempt>=if(failures==0)30000L else (30000L*failures).coerceAtMost(180000L))) {
                    lastAttempt=now
                    try {batch=withContext(Dispatchers.IO){loadRoads(f)};failures=0}
                    catch(e:CancellationException){throw e}
                    catch(_:Exception){failures=(failures+1).coerceAtMost(6)}
                }
            }
            delay(2000L)
        }
    }
    LaunchedEffect(fix,batch) {
        val f=fix
        val b=batch
        if(f==null || b==null || SystemClock.elapsedRealtime()-f.at !in 0L..12000L) {reading=null;return@LaunchedEffect}
        val selected=withContext(Dispatchers.Default){select(b,f)}
        reading=selected?.let {RoadReading(it,f,b.at)}
    }
    val r=reading ?: return null
    val f=fix ?: return null
    val now=SystemClock.elapsedRealtime()
    if(now-f.at !in 0L..12000L || now-r.batchAt !in 0L..180000L || f.at-r.fix.at !in 0L..3500L ||
        metres(Pt(f.lat,f.lon),Pt(r.fix.lat,r.fix.lon))>18.0 ||
        (f.bearing!=null && r.fix.bearing!=null && f.speed>=8f && angle(f.bearing.toDouble(),r.fix.bearing.toDouble())>25.0))return null
    return r.limit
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
            Text(when(lang){"tr"->"HIZ SINIRI / RADAR";"de"->"TEMPOLIMIT";"es"->"LÍMITE";"ar"->"حد السرعة";"ja"->"制限速度";else->"SPEED LIMIT"},fontSize=11.sp,fontWeight=FontWeight.Bold,color=accent,maxLines=1)
            val alert=if(gps && fix!=null && limit!=null && SystemClock.elapsedRealtime()-fix.at in 0L..12000L) roadWarningLevel(fix.speed,limit.kmh,limit.estimated) else 0
            Text(when {alert>0->roadAlertLabel(lang,alert);camera->uiText(lang,"radarDistance");limit!=null->(if(limit.estimated)"~ " else "")+"OSM · "+mediaLabel(lang,"signs");!gps->uiText(lang,"gpsMissing");!online->mediaLabel(lang,"offline");else->mediaLabel(lang,"noLimit")},fontSize=11.sp,color=when(alert){2->Color(0xFFFF8888);1->Color(0xFFFFC66A);else->Color.White},maxLines=1)
        }
    }
}
