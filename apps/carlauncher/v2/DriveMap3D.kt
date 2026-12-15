package com.rasaser.launcher

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.*
import org.osmdroid.util.GeoPoint

internal fun launchGoogleDirections(activity:ComponentActivity,target:String="",internet:Boolean=true):Boolean {
    val q=target.trim()
    val uri=if(q.isEmpty())Uri.parse("geo:0,0") else Uri.parse("google.navigation:q="+Uri.encode(q)+"&mode=d")
    if(runCatching{activity.startActivity(Intent(Intent.ACTION_VIEW,uri).setPackage("com.google.android.apps.maps"))}.isSuccess)return true
    if(!internet)return false
    val web=if(q.isEmpty())Uri.parse("https://www.google.com/maps") else Uri.parse("https://www.google.com/maps/dir/").buildUpon()
        .appendQueryParameter("api","1").appendQueryParameter("destination",q)
        .appendQueryParameter("travelmode","driving").appendQueryParameter("dir_action","navigate").build()
    return runCatching{activity.startActivity(Intent(Intent.ACTION_VIEW,web))}.isSuccess
}
private fun mapsKeyReady(a:ComponentActivity)=runCatching{
    val key=a.packageManager.getApplicationInfo(a.packageName,PackageManager.GET_META_DATA).metaData?.getString("com.google.android.geo.API_KEY").orEmpty()
    key.isNotBlank() && key!="DEFAULT_API_KEY"
}.getOrDefault(false)
fun canStartDrive3D(activity:ComponentActivity)=mapsKeyReady(activity) &&
    GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(activity)==ConnectionResult.SUCCESS

@Composable
fun DriveMap3D(
    activity:ComponentActivity, enabled:Boolean, location:GeoPoint?, initialPoint:GeoPoint,
    destination:GeoPoint?, route:List<GeoPoint>, heading:Float, zoom:Double,
    networkEpoch:Int, showVehicle:Boolean,onReady:(Boolean)->Unit,
    fallback:@Composable ()->Unit
){
    val configured=remember(activity){mapsKeyReady(activity)}
    val supported=remember(activity,networkEpoch){canStartDrive3D(activity)}
    val view=remember(activity,supported,networkEpoch){if(supported)runCatching{MapView(activity).apply{onCreate(null)}}.getOrNull() else null}
    var map by remember(view){mutableStateOf<GoogleMap?>(null)}
    var loaded by remember(view){mutableStateOf(false)}
    var failed by remember(view){mutableStateOf(false)}
    val report by rememberUpdatedState(onReady)
    if(view!=null){
        DisposableEffect(view){
            var disposed=false
            var started=false
            var resumed=false
            val observer=LifecycleEventObserver{_,event->
                runCatching{
                    when(event){
                        Lifecycle.Event.ON_START -> if(!started){view.onStart();started=true}
                        Lifecycle.Event.ON_RESUME -> if(!resumed){view.onResume();resumed=true}
                        Lifecycle.Event.ON_PAUSE -> if(resumed){view.onPause();resumed=false}
                        Lifecycle.Event.ON_STOP -> if(started){view.onStop();started=false}
                        else -> Unit
                    }
                }.onFailure{failed=true}
            }
            activity.lifecycle.addObserver(observer)
            runCatching{view.getMapAsync{g->
                if(!disposed){
                    g.uiSettings.isMapToolbarEnabled=false
                    g.uiSettings.isMyLocationButtonEnabled=false
                    g.uiSettings.isCompassEnabled=true
                    g.setOnMapLoadedCallback{if(!disposed)loaded=true}
                    map=g
                }
            }}.onFailure{failed=true}
            onDispose{
                disposed=true;activity.lifecycle.removeObserver(observer)
                if(resumed)runCatching{view.onPause()}
                if(started)runCatching{view.onStop()}
                runCatching{view.onDestroy()}
            }
        }
        var marker by remember(map){mutableStateOf<Marker?>(null)}
        LaunchedEffect(map,location,showVehicle,heading,zoom,enabled){
            val g=map?:return@LaunchedEffect
            val p=if(showVehicle)location else null
            val centre=p?:initialPoint
            runCatching{
                val target=LatLng(centre.latitude,centre.longitude)
                val camera=CameraPosition.Builder().target(target).zoom(zoom.toFloat().coerceIn(3f,20f))
                    .bearing(if(enabled && heading.isFinite())heading else 0f).tilt(if(enabled)45f else 0f).build()
                g.moveCamera(CameraUpdateFactory.newCameraPosition(camera))
                if(p==null){marker?.remove();marker=null}
                else{
                    val bearing=if(heading.isFinite())heading else 0f
                    if(marker==null)marker=g.addMarker(MarkerOptions().position(target).flat(true).anchor(.5f,.5f).rotation(bearing).icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)))
                    else{marker?.position=target;marker?.rotation=bearing}
                }
            }
        }
    }
    LaunchedEffect(loaded,failed,enabled){report(loaded && !failed && enabled)}
    Box(Modifier.fillMaxSize()){
        if(view!=null && !failed)AndroidView(factory={view},modifier=Modifier.fillMaxSize())
        if(view==null || failed || !loaded){
            Column(Modifier.align(Alignment.Center).padding(12.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Text(if(!configured)"Google Maps API key gerekli" else if(!supported)"Google Play services gerekli" else if(failed)"Google Maps" else "Google Maps • Loading")
                TextButton(onClick={launchGoogleDirections(activity)}){Text("Google Maps")}
            }
        }
    }
}
