package com.rasaser.launcher

import kotlin.math.*

/** Pure, direction-aware path logic. No Android, network or enforcement-camera data. */
data class SafetyPoint(val id:Long,val lat:Double,val lon:Double)
data class SafetyWay(val id:Long,val points:List<SafetyPoint>,val tags:Map<String,String>)
data class SafetyFix(val lat:Double,val lon:Double,val accuracy:Float,val speedKmh:Float,val bearing:Float?)
enum class SafetyKind { LIMIT, SCHOOL, CURVE, JUNCTION, URBAN, INTERSECTION, TRAFFIC_LIGHT, CROSSING, TOLL, TUNNEL }
data class SafetyNotice(val kind:SafetyKind,val distance:Double,val key:String,val limit:Int?=null)

private fun safetyDistance(a:SafetyPoint,b:SafetyPoint):Double =
    hypot((b.lat-a.lat)*111320.0,(b.lon-a.lon)*111320.0*cos(Math.toRadians((a.lat+b.lat)/2)))
private fun heading(a:SafetyPoint,b:SafetyPoint):Double =
    (Math.toDegrees(atan2((b.lon-a.lon)*cos(Math.toRadians((a.lat+b.lat)/2)),b.lat-a.lat))+360.0)%360.0
private fun turn(a:Double,b:Double)=abs((a-b+540.0)%360.0-180.0)
private fun allowed(w:SafetyWay,forward:Boolean):Boolean {
    if(w.tags["access"] in setOf("no","private") || w.tags["motor_vehicle"] in setOf("no","private") ||
        w.tags["motorcar"] in setOf("no","private") || w.tags.containsKey("oneway:conditional"))return false
    return when(w.tags["oneway"]?.lowercase()){
        "yes","1","true" -> forward
        "-1","reverse" -> !forward
        "no","0","false" -> true
        null,"" -> if(w.tags["junction"]=="roundabout" || w.tags["highway"]=="motorway")forward else true
        else -> false // reversible, alternating or unknown
    }
}
private fun postedLimit(w:SafetyWay,forward:Boolean):Int? {
    val t=w.tags
    if(t.keys.any{it.startsWith("maxspeed") && (it.contains("conditional")||it.contains("variable")||it.contains("lanes"))})return null
    val dir=if(forward)"forward" else "backward"
    val raw=listOf("maxspeed:motorcar:$dir","maxspeed:motorcar","maxspeed:motor_vehicle:$dir",
        "maxspeed:motor_vehicle","maxspeed:$dir","maxspeed").firstNotNullOfOrNull { t[it]?.takeIf{v->v.isNotBlank()} }
    return raw?.let(::numericRoadSpeed)
}
private fun urban(w:SafetyWay):Boolean? {
    return when(w.tags["urban"]){
        "yes"->true;"no"->false
        else -> listOf("zone:traffic","maxspeed:type","source:maxspeed","maxspeed").mapNotNull{w.tags[it]}.firstNotNullOfOrNull{
            val v=it.lowercase()
            if(v.endsWith(":urban"))true else if(v.endsWith(":rural"))false else null
        }
    }
}
private fun directedTags(tags:Map<String,String>,forward:Boolean):Boolean {
    return when(tags["direction"]?.lowercase()){
        null,"","both"->true
        "forward"->forward
        "backward"->!forward
        else->false // unknown compass/sign-facing semantics: suppress, do not guess
    }
}
private fun hazards(tags:Map<String,String>,forward:Boolean):Set<SafetyKind> {
    if(!directedTags(tags,forward))return emptySet()
    val d=if(forward)"forward" else "backward"
    return listOfNotNull(tags["hazard"],tags["hazard:$d"]).flatMap{it.lowercase().split(';')}.mapNotNull{
        when(it.trim()){
            "school_zone"->SafetyKind.SCHOOL
            "turn","turns","curve","curves"->SafetyKind.CURVE
            "dangerous_junction"->SafetyKind.JUNCTION
            else->null
        }
    }.toSet()
}
class RoadSafetyNetwork(private val ways:List<SafetyWay>,private val nodeTags:Map<Long,Map<String,String>>) {
    private data class Edge(val way:SafetyWay,val i:Int,val forward:Boolean) {
        val from=if(forward)way.points[i] else way.points[i+1]
        val to=if(forward)way.points[i+1] else way.points[i]
        val length=safetyDistance(from,to)
        val bearing=heading(from,to)
        fun identity()=Triple(way.id,i,forward)
    }
    private data class Match(val edge:Edge,val fraction:Double,val distance:Double,val score:Double)
    private val edges=ways.flatMap{w->(0 until w.points.lastIndex).flatMap{i->
        listOf(true,false).mapNotNull{forward->if(allowed(w,forward) && safetyDistance(w.points[i],w.points[i+1])>=1.0) Edge(w,i,forward) else null}
    }}
    private val outgoing=edges.groupBy{it.from.id}
    private val neighbors=ways.flatMap{w->w.points.zipWithNext().flatMap{(a,b)->listOf(a.id to b.id,b.id to a.id)}}.groupBy({it.first},{it.second}).mapValues{it.value.toSet()}
    private fun match(f:SafetyFix,e:Edge):Match? {
        val head=f.bearing?.toDouble()?:return null
        val deviation=turn(head,e.bearing)
        if(deviation>35.0)return null
        val scale=111320.0*cos(Math.toRadians(f.lat))
        val ax=(e.from.lon-f.lon)*scale;val ay=(e.from.lat-f.lat)*111320.0
        val bx=(e.to.lon-f.lon)*scale;val by=(e.to.lat-f.lat)*111320.0
        val dx=bx-ax;val dy=by-ay;val sq=dx*dx+dy*dy
        if(sq<1.0)return null
        val t=(-(ax*dx+ay*dy)/sq).coerceIn(0.0,1.0)
        val d=hypot(ax+t*dx,ay+t*dy)
        if(d>min(18.0,max(5.0,f.accuracy.toDouble()+2.0)))return null
        return Match(e,t,d,d+deviation*.25)
    }
    private fun sameContinuation(a:Edge,b:Edge):Boolean =
        a.way.id==b.way.id && a.forward==b.forward && abs(a.i-b.i)==1
    private fun sameNamedRoad(a:Edge,b:Edge):Boolean =
        listOf("ref","name").any{key->a.way.tags[key]?.takeIf{it.isNotBlank()}?.let{it==b.way.tags[key]}==true}
    private fun next(e:Edge):Edge? {
        val candidates=outgoing[e.to.id].orEmpty().filter{it.to.id!=e.from.id && it.identity()!=e.identity()}
        if(candidates.isEmpty())return null
        if(candidates.size==1){
            val only=candidates.first()
            return only.takeIf{sameContinuation(e,it) || sameNamedRoad(e,it) || turn(e.bearing,it.bearing)<=50.0}
        }
        // At a fork continue only if the physical road has a distinct, very clear continuation.
        val existing=candidates.filter{sameContinuation(e,it)}
        val named=candidates.filter{sameNamedRoad(e,it) && turn(e.bearing,it.bearing)<=45.0}
        val preferred=existing.singleOrNull()?:named.singleOrNull()?:return null
        val a=turn(e.bearing,preferred.bearing)
        if(a>55.0)return null
        if(candidates.any{it.identity()!=preferred.identity() && turn(e.bearing,it.bearing)<max(45.0,a+20.0)})return null
        return preferred
    }
    /** Null means no trusted, directionally matched road; empty means no mapped events on the path. */
    fun upcoming(f:SafetyFix,maximum:Double=500.0):List<SafetyNotice>? {
        if(!f.lat.isFinite()||!f.lon.isFinite()||f.lat !in -90.0..90.0||f.lon !in -180.0..180.0||
            f.accuracy !in .1f..25f || !f.speedKmh.isFinite()||f.speedKmh<7.2f||
            f.bearing==null || !f.bearing.isFinite()||f.bearing !in 0f..360f)return null
        val range=maximum.coerceIn(0.0,500.0)
        val matches=edges.mapNotNull{match(f,it)}.sortedBy{it.score}
        val best=matches.firstOrNull()?:return null
        // Never transfer an alert from an equally plausible parallel road or self-crossing.
        if(matches.drop(1).takeWhile{it.score-best.score<7.0}.any{
            it.edge.identity()!=best.edge.identity() && !sameContinuation(it.edge,best.edge)
        })return null
        val notices=linkedMapOf<String,SafetyNotice>()
        fun add(kind:SafetyKind,d:Double,key:String,limit:Int?=null){
            if(d in 0.0..range && key !in notices)notices[key]=SafetyNotice(kind,d,key,limit)
        }
        var e=best.edge
        var along=(1.0-best.fraction)*e.length
        var lastLimit=postedLimit(e.way,e.forward)
        var lastUrban=urban(e.way)
        var previousHazards=hazards(e.way.tags,e.forward)
        for(h in previousHazards)add(h,0.0,"way-${e.way.id}-$h")
        val visited=mutableSetOf(e.identity())
        var steps=0
        while(along<=range && steps++<1500){
            val t=nodeTags[e.to.id].orEmpty()
            for(h in hazards(t,e.forward))if(h !in previousHazards)add(h,along,"node-${e.to.id}-$h")
            if(along<=300.0 && directedTags(t,e.forward)) {
                val signalDir=t["traffic_signals:direction"]?.lowercase()
                val signalApplies=signalDir==null || signalDir=="both" || signalDir==(if(e.forward)"forward" else "backward")
                if(t["highway"]=="traffic_signals" && signalApplies)add(SafetyKind.TRAFFIC_LIGHT,along,"light-${e.to.id}")
                else if(t["highway"]=="crossing" && t["crossing"]!="no")add(SafetyKind.CROSSING,along,"crossing-${e.to.id}")
                else if(t["highway"]=="motorway_junction" || (neighbors[e.to.id]?.size?:0)>=3)
                    add(SafetyKind.INTERSECTION,along,"intersection-${e.to.id}")
            }
            if(t["barrier"]=="toll_booth" && directedTags(t,e.forward))add(SafetyKind.TOLL,along,"toll-${e.to.id}")
            if(t["traffic_sign"]=="city_limit" && t["city_limit"]=="begin" &&
                directedTags(t,e.forward) && !allowed(e.way,!e.forward))
                add(SafetyKind.URBAN,along,"urban-node-${e.to.id}")
            val n=next(e)?:break
            if(!visited.add(n.identity()))break
            if(n.way.id!=e.way.id || n.forward!=e.forward){
                if(e.way.tags["tunnel"]!="yes" && n.way.tags["tunnel"]=="yes")
                    add(SafetyKind.TUNNEL,along,"tunnel-${n.way.id}")
                val newLimit=postedLimit(n.way,n.forward)
                if(newLimit!=null && lastLimit!=null && newLimit<lastLimit)
                    add(SafetyKind.LIMIT,along,"limit-${e.to.id}-$newLimit",newLimit)
                lastLimit=newLimit
                val inside=urban(n.way)
                if(lastUrban==false && inside==true)add(SafetyKind.URBAN,along,"urban-node-${e.to.id}")
                lastUrban=inside
                val nextHazards=hazards(n.way.tags,n.forward)
                for(h in nextHazards-previousHazards)add(h,along,"way-${n.way.id}-$h")
                previousHazards=nextHazards
            }
            e=n
            along+=n.length
        }
        return notices.values.sortedWith(compareBy<SafetyNotice>{it.distance}.thenBy{it.kind.ordinal})
    }
}

/** One fresh GPS fix cannot trigger speech. Confirm on the next advancing fix, then debounce. */
class SafetyAlertGate {
    private var lastFixAt=-1L
    private var previous=emptyMap<String,Double>()
    private var lastSpeech=-1000000L
    private val spoken=linkedMapOf<String,Long>()
    private val kinds=mutableMapOf<SafetyKind,Long>()
    fun resetCandidates(){lastFixAt=-1L;previous=emptyMap()}
    fun candidate(notices:List<SafetyNotice>,fixAt:Long,now:Long):SafetyNotice? {
        if(fixAt==lastFixAt)return null
        if(lastFixAt>=0 && (fixAt<lastFixAt || fixAt-lastFixAt>8000L))previous=emptyMap()
        lastFixAt=fixAt
        spoken.entries.removeAll{now-it.value>600000L}
        while(spoken.size>128)spoken.remove(spoken.keys.first())
        val candidate=notices.firstOrNull{n->
            val older=previous[n.key]
            older!=null && n.distance<=older+12.0 && n.distance in 0.0..500.0 &&
            now-lastSpeech>=5000L && now-(spoken[n.key]?:-1000000L)>=600000L &&
            now-(kinds[n.kind]?:-1000000L)>=(if(n.kind==SafetyKind.LIMIT)7000L else 45000L)
        }
        previous=notices.associate{it.key to it.distance}
        return candidate
    }
    fun spoken(n:SafetyNotice,now:Long){spoken[n.key]=now;kinds[n.kind]=now;lastSpeech=now}
}
