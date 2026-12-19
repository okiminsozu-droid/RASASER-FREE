package com.rasaser.launcher

fun main(){
    val lat=38.0
    fun pt(id:Long,m:Double,e:Double=0.0)=SafetyPoint(id,lat+m/111320.0,29.0+e/(111320.0*kotlin.math.cos(Math.toRadians(lat))))
    val a=pt(1,0.0);val b=pt(2,300.0);val c=pt(3,550.0);val d=pt(4,850.0)
    fun way(id:Long,points:List<SafetyPoint>,vararg tags:Pair<String,String>)=SafetyWay(id,points,mapOf("highway" to "primary","name" to "Test road")+tags)
    fun fix(m:Double=50.0,e:Double=0.0,bearing:Float?=0f,accuracy:Float=5f,speed:Float=72f)=pt(999,m,e).let{SafetyFix(it.lat,it.lon,accuracy,speed,bearing)}
    val w1=way(10,listOf(a,b,c),"maxspeed" to "90","urban" to "no")
    val w2=way(20,listOf(c,d),"maxspeed" to "50","hazard" to "school_zone","urban" to "yes")
    val network=RoadSafetyNetwork(listOf(w1,w2),mapOf(b.id to mapOf("hazard" to "curve"),c.id to mapOf("hazard" to "dangerous_junction")))
    val events=network.upcoming(fix(60.0))!!
    check(events.any{it.kind==SafetyKind.LIMIT && it.limit==50 && it.distance in 480.0..500.0})
    check(events.any{it.kind==SafetyKind.SCHOOL && it.distance in 480.0..500.0})
    check(events.any{it.kind==SafetyKind.CURVE && it.distance in 230.0..250.0})
    check(events.any{it.kind==SafetyKind.JUNCTION && it.distance in 480.0..500.0})
    check(events.any{it.kind==SafetyKind.URBAN && it.distance in 480.0..500.0})
    check(network.upcoming(fix(60.0,bearing=180f))!!.isEmpty())
    check(network.upcoming(fix(bearing=null))==null)
    check(network.upcoming(fix(accuracy=35f))==null)
    check(network.upcoming(fix(speed=0f))==null)
    check(network.upcoming(fix(0.0))!!.none{it.kind==SafetyKind.LIMIT}) // outside 500 m
    val parallel=way(30,listOf(pt(6,0.0,7.0),pt(7,850.0,7.0)),"maxspeed" to "30","hazard" to "curve")
    check(RoadSafetyNetwork(listOf(w1,w2,parallel),emptyMap()).upcoming(fix(60.0,e=3.5))==null)
    val conditional=w2.copy(tags=w2.tags+("maxspeed:conditional" to "30 @ (Mo-Fr)"))
    check(RoadSafetyNetwork(listOf(w1,conditional),emptyMap()).upcoming(fix(60.0))!!.none{it.kind==SafetyKind.LIMIT})
    // At an ambiguous fork do not report a branch-only speed limit or school warning.
    val branch=SafetyWay(31,listOf(c,pt(8,850.0,55.0)),mapOf("highway" to "primary","name" to "Test road","maxspeed" to "30","hazard" to "school_zone"))
    val fork=RoadSafetyNetwork(listOf(w1,w2,branch),mapOf(c.id to mapOf("hazard" to "dangerous_junction")))
    val f=fork.upcoming(fix(60.0))!!
    check(f.any{it.kind==SafetyKind.JUNCTION} && f.none{it.kind==SafetyKind.LIMIT||it.kind==SafetyKind.SCHOOL})
    val one=w1.copy(tags=w1.tags+("oneway" to "yes"))
    check(RoadSafetyNetwork(listOf(one),emptyMap()).upcoming(fix(bearing=180f))==null)
    val directional=RoadSafetyNetwork(listOf(w1),mapOf(b.id to mapOf("hazard" to "curve","direction" to "backward")))
    check(directional.upcoming(fix(60.0))!!.none{it.kind==SafetyKind.CURVE})
    check(directional.upcoming(fix(400.0,bearing=180f))!!.any{it.kind==SafetyKind.CURVE})
    val city=RoadSafetyNetwork(listOf(one),mapOf(b.id to mapOf("traffic_sign" to "city_limit","city_limit" to "begin")))
    check(city.upcoming(fix(60.0))!!.any{it.kind==SafetyKind.URBAN})
    val wrongCity=RoadSafetyNetwork(listOf(w1),mapOf(b.id to mapOf("traffic_sign" to "city_limit","city_limit" to "begin")))
    check(wrongCity.upcoming(fix(60.0))!!.none{it.kind==SafetyKind.URBAN})
    val lower=events.first{it.kind==SafetyKind.LIMIT}
    val gate=SafetyAlertGate()
    check(gate.candidate(listOf(lower),1000L,1000L)==null)
    check(gate.candidate(listOf(lower),1000L,1100L)==null)
    val advancing=lower.copy(distance=450.0)
    check(gate.candidate(listOf(advancing),2000L,2000L)==advancing)
    gate.spoken(advancing,2000L)
    check(gate.candidate(listOf(advancing),3000L,3000L)==null)
    val other=lower.copy(key="other",distance=100.0)
    check(gate.candidate(listOf(other),4000L,4000L)==null)
    check(gate.candidate(listOf(other.copy(distance=300.0)),5000L,5000L)==null)
    gate.resetCandidates()
    check(gate.candidate(listOf(other),6000L,6000L)==null)
    println("Road safety: directional matching, topology, five look-ahead event types, no false parallel/fork alert, conditional limit and confirmation checks passed")
}
