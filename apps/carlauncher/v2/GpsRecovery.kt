package com.rasaser.launcher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

fun availableCarProviders(lm:LocationManager):List<String> {
    val known=runCatching{lm.getProviders(true)}.getOrDefault(emptyList())
    return (listOf(LocationManager.GPS_PROVIDER,"fused",LocationManager.NETWORK_PROVIDER)+known)
        .distinct().filter { it!=LocationManager.PASSIVE_PROVIDER && runCatching{lm.isProviderEnabled(it)}.getOrDefault(false) }
}
data class GpsMotion(val kmh:Float,val bearing:Float)
class GpsMotionTracker {
    private var base:Location?=null
    private var baseAt=0L
    fun update(p:Location,at:Long,precise:Boolean):GpsMotion? {
        if(!precise || !p.hasAccuracy() || p.accuracy>15f) {base=null;return null}
        val b=base
        if(b==null || b.provider!=p.provider || at-baseAt>15000L || at<=baseAt) {base=Location(p);baseAt=at;return null}
        val elapsed=at-baseAt
        if(elapsed<5000L)return null
        val v=derivedMotionKmh(b.distanceTo(p),b.accuracy,p.accuracy,elapsed)
        if(v!=null || elapsed>=10000L) {base=Location(p);baseAt=at}
        return v?.let { GpsMotion(it,b.bearingTo(p)) }
    }
}
@Composable
fun GpsRecoveryDialog(context:Context,lang:String,accent:Color,status:String,fix:RoadFix?,moving:Boolean,online:Boolean,road:Boolean,onClose:()->Unit,onPermission:()->Unit,onSettings:()->Unit){
    val tr=lang=="tr"
    val lm=context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val fine=ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
    val providers=availableCarProviders(lm)
    ProSettingsDialog(onClose,if(tr)"GPS ve sürüş kontrolü" else "GPS & driving diagnostics",accent,content={
        Column(Modifier.weight(1f).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(5.dp)){
            Text((if(tr)"Kesin konum izni: " else "Precise permission: ")+if(fine)"OK" else "—",color=if(fine)accent else Color(0xFFFFC66A))
            Text((if(tr)"Etkin sağlayıcılar: " else "Active providers: ")+providers.joinToString().ifBlank{"—"},color=Color.White)
            Text(status,color=Color.White)
            Text((if(tr)"Yol eşleştirme: " else "Road matching: ")+if(road)"OK" else "—",color=Color.White)
            Text((if(tr)"Hız: " else "Speed: ")+(fix?.speed?.takeIf{it.isFinite()}?.let{"%.1f km/h".format(it)}?:"—")+" · "+(if(moving)uiText(lang,"driving") else "—"),color=Color.White)
            Text((if(tr)"İnternet: " else "Internet: ")+if(online)"OK" else "—",color=Color.White)
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                TextButton(onClick=onPermission){Text(if(tr)"Kesin konum izni" else "Precise permission",color=accent)}
                TextButton(onClick=onSettings){Text(if(tr)"Konum ayarları" else "Location settings",color=accent)}
            }
        }
    },closeLabel=uiText(lang,"close"))
}
