package com.rasaser.launcher

import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.osmdroid.util.GeoPoint

// Official Google Maps intents and URLs. No SDK, credentials, billing or embedded map.
internal fun launchGoogleDirections(activity:ComponentActivity,target:String="",internet:Boolean=true,phoneOrigin:RoadFix?=null):Boolean {
    val q=target.trim()
    val origin=phoneOrigin?.takeIf{android.os.SystemClock.elapsedRealtime()-it.at in 0L..12000L}?.let{"${it.lat},${it.lon}"}
    val uri=if(q.isEmpty()) Uri.parse(origin?.let{"geo:$it?z=16"} ?: "geo:0,0") else Uri.parse("google.navigation:q="+Uri.encode(q)+"&mode=d")
    // A paired phone fix is a route starting point, not a mock location injected into Maps.
    if(origin==null || q.isEmpty()) {
        if(runCatching{activity.startActivity(Intent(Intent.ACTION_VIEW,uri).setPackage("com.google.android.apps.maps"))}.isSuccess)return true
    }
    if(!internet)return false
    val web=if(q.isEmpty()) {
        if(origin==null)Uri.parse("https://www.google.com/maps") else Uri.parse("https://www.google.com/maps/@").buildUpon().appendQueryParameter("api","1").appendQueryParameter("map_action","map").appendQueryParameter("center",origin).appendQueryParameter("zoom","16").build()
    } else Uri.parse("https://www.google.com/maps/dir/").buildUpon()
        .appendQueryParameter("api","1").appendQueryParameter("destination",q)
        .appendQueryParameter("travelmode","driving").apply {if(origin!=null)appendQueryParameter("origin",origin) else appendQueryParameter("dir_action","navigate")}.build()
    if(runCatching{activity.startActivity(Intent(Intent.ACTION_VIEW,web).setPackage("com.google.android.apps.maps"))}.isSuccess)return true
    return runCatching{activity.startActivity(Intent(Intent.ACTION_VIEW,web))}.isSuccess
}
fun canStartDrive3D(activity:ComponentActivity)=false

private fun directText(lang:String,key:String):String {
    val choices=when(key){
        "open"->listOf("Google Maps'i aç","Open Google Maps","Google Maps öffnen","Abrir Google Maps","فتح خرائط Google","Google マップを開く")
        "hint"->listOf("Sesli veya yazılı hedef gönder","Speak or enter your destination","Ziel sprechen oder eingeben","Dicta o escribe el destino","انطق الوجهة أو اكتبها","目的地を音声または文字で入力")
        "error"->listOf("Google Maps veya internet gerekli","Google Maps or internet required","Google Maps oder Internet erforderlich","Se necesita Google Maps o internet","يلزم خرائط Google أو الإنترنت","Google マップまたはネット接続が必要")
        else->listOf("Navigasyon","Navigation","Navigation","Navegación","الملاحة","ナビゲーション")
    }
    return choices[listOf("tr","en","de","es","ar","ja").indexOf(lang).let{if(it<0)1 else it}]
}

@Composable
fun DriveMap3D(
    activity:ComponentActivity, enabled:Boolean, location:GeoPoint?, initialPoint:GeoPoint,
    destination:GeoPoint?, route:List<GeoPoint>, heading:Float, zoom:Double,
    networkEpoch:Int, showVehicle:Boolean,onReady:(Boolean)->Unit,lang:String,internet:Boolean,
    fallback:@Composable ()->Unit
){
    val report by rememberUpdatedState(onReady)
    LaunchedEffect(Unit){report(false)}
    var error by remember{mutableStateOf(false)}
    Box(Modifier.fillMaxSize()){
        Column(Modifier.align(Alignment.Center).padding(horizontal=12.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Google Maps",color=Color(0xFFECF5FA),fontSize=20.sp,fontWeight=FontWeight.Bold)
            Button(onClick={error=!launchGoogleDirections(activity,"",internet)},shape=RoundedCornerShape(12.dp),
                colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF1875A8),contentColor=Color.White)){
                Text(directText(lang,"open"))
            }
            Text(directText(lang,if(error)"error" else "hint"),color=Color(0xFFB6D0DE),fontSize=12.sp)
        }
    }
}
