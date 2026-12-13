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
    private val bases=mutableMapOf<String,Pair<Location,Long>>()
    private val motion=mutableMapOf<String,Pair<GpsMotion,Long>>()
    fun update(p:Location,at:Long,precise:Boolean):GpsMotion? {
        val provider=p.provider ?: return null
        if(!precise || !p.hasAccuracy() || p.accuracy>15f) {bases.remove(provider);motion.remove(provider);return null}
        val base=bases[provider]
        if(base==null || at-base.second>15000L || at<=base.second) {bases[provider]=Location(p) to at;motion.remove(provider);return null}
        val b=base.first
        val elapsed=at-base.second
        if(elapsed<5000L)return motion[provider]?.takeIf{at-it.second in 0L..5000L}?.first
        val v=derivedMotionKmh(b.distanceTo(p),b.accuracy,p.accuracy,elapsed)
        if(v!=null || elapsed>=10000L) {bases[provider]=Location(p) to at}
        if(v!=null) return GpsMotion(v,b.bearingTo(p)).also{motion[provider]=it to at}
        motion.remove(provider)
        return null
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
