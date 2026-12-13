package com.rasaser.launcher

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.android.style.sources.GeoJsonSource
import org.osmdroid.util.GeoPoint
import kotlin.math.*

// Avoid loading native GL on older/low-memory head units or after an interrupted initialization.
fun canStartDrive3D(activity: ComponentActivity): Boolean = runCatching {
    val manager=activity.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
    val prefs=activity.getSharedPreferences("drive3d_health", android.content.Context.MODE_PRIVATE)
    val gl=manager.deviceConfigurationInfo.reqGlEsVersion
    val abi=android.os.Process.is64Bit() && android.os.Build.SUPPORTED_ABIS.any { it=="arm64-v8a" || it=="x86_64" }
    val info=android.app.ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }
    !StartupHealth.conservative(activity) && gl>=0x30000 && abi && !manager.isLowRamDevice && info.totalMem>=1800000000L && !prefs.getBoolean("initializing",false)
}.getOrDefault(false)

private const val DRIVE_STYLE = "https://tiles.openfreemap.org/styles/liberty"
private const val ROUTE_SOURCE = "rasaser-drive-route"
private const val DEST_SOURCE = "rasaser-drive-destination"
private const val VEHICLE_SOURCE = "rasaser-drive-vehicle"
private const val EMPTY_FEATURES = "{\"type\":\"FeatureCollection\",\"features\":[]}"

private fun routeJson(points: List<GeoPoint>): String {
    if(points.size<2) return EMPTY_FEATURES
    val coords=JSONArray()
    points.forEach { coords.put(JSONArray().put(it.longitude).put(it.latitude)) }
    return JSONObject().put("type","Feature").put("properties",JSONObject())
        .put("geometry",JSONObject().put("type","LineString").put("coordinates",coords)).toString()
}
private fun destinationJson(point: GeoPoint?): String {
    if(point==null) return EMPTY_FEATURES
    return JSONObject().put("type","Feature").put("properties",JSONObject())
        .put("geometry",JSONObject().put("type","Point").put("coordinates",JSONArray().put(point.longitude).put(point.latitude))).toString()
}

// The arrow is a geographical polygon, not an overlay in screen pixels.
// In the pitched camera it is projected onto the map plane with the roads.
private fun vehicleGroundJson(point: GeoPoint?, heading: Float, zoom: Double, route: List<GeoPoint>): String {
    if(point==null || !point.latitude.isFinite() || !point.longitude.isFinite()) return EMPTY_FEATURES
    val latitude=point.latitude.coerceIn(-85.0,85.0)
    val metresLat=111320.0
    val metresLon=metresLat*cos(Math.toRadians(latitude)).coerceAtLeast(0.087)
    val angle=Math.toRadians(heading.takeIf { it.isFinite() }?.toDouble() ?: 0.0)
    val sinHeading=sin(angle)
    val cosHeading=cos(angle)
    // Display-only snap to a nearby, heading-compatible active route segment.
    // Never change the real GPS location or route calculations.
    var east=0.0
    var north=0.0
    var nearest=12.0*12.0
    for(i in 0 until (route.size-1)) {
        val a=route[i]
        val b=route[i+1]
        val ax=(a.longitude-point.longitude)*metresLon
        val ay=(a.latitude-point.latitude)*metresLat
        val bx=(b.longitude-point.longitude)*metresLon
        val by=(b.latitude-point.latitude)*metresLat
        if(min(ax,bx)>12 || max(ax,bx)<-12 || min(ay,by)>12 || max(ay,by)<-12) continue
        val dx=bx-ax
        val dy=by-ay
        val len2=dx*dx+dy*dy
        if(len2<0.25) continue
        if((dx*sinHeading+dy*cosHeading)/sqrt(len2)<0.5) continue
        val t=(-(ax*dx+ay*dy)/len2).coerceIn(0.0,1.0)
        val x=ax+t*dx
        val y=ay+t*dy
        val distance2=x*x+y*y
        if(distance2<nearest) { nearest=distance2; east=x; north=y }
    }
    val scale=2.0.pow(17.0-zoom.coerceIn(3.0,20.0)).coerceIn(0.45,4.0)
    // Forward, right (metres). The notch makes the heading immediately recognizable.
    val shape=listOf(10.0 to 0.0,-6.0 to 5.5,-3.0 to 0.0,-6.0 to -5.5,10.0 to 0.0)
    val ring=JSONArray()
    for((forward,right) in shape) {
        val x=east+scale*(forward*sinHeading+right*cosHeading)
        val y=north+scale*(forward*cosHeading-right*sinHeading)
        val lon=((point.longitude+x/metresLon+540.0)%360.0)-180.0
        ring.put(JSONArray().put(lon).put((latitude+y/metresLat).coerceIn(-85.0,85.0)))
    }
    return JSONObject().put("type","Feature").put("properties",JSONObject())
        .put("geometry",JSONObject().put("type","Polygon").put("coordinates",JSONArray().put(ring))).toString()
}

@Composable
fun DriveMap3D(
    activity: ComponentActivity,
    enabled: Boolean,
    location: GeoPoint?,
    initialPoint: GeoPoint,
    destination: GeoPoint?,
    route: List<GeoPoint>,
    heading: Float,
    zoom: Double,
    networkEpoch: Int,
    showVehicle: Boolean,
    onReady: (Boolean) -> Unit,
    fallback: @Composable () -> Unit
) {
    if(!enabled) {
        LaunchedEffect(Unit) { onReady(false) }
        fallback()
        return
    }
    val health=remember(activity) { activity.getSharedPreferences("drive3d_health",android.content.Context.MODE_PRIVATE) }
    val view=remember(activity) {
        health.edit().putBoolean("initializing",true).commit()
        runCatching {
            MapLibre.getInstance(activity.applicationContext)
            MapView(activity, MapLibreMapOptions.createFromAttributes(activity).textureMode(true)).apply { onCreate(null) }
        }.getOrNull()
    }
    if(view==null) {
        LaunchedEffect(Unit) { onReady(false) }
        fallback()
        return
    }
    var map by remember(view) { mutableStateOf<MapLibreMap?>(null) }
    var ready by remember(view) { mutableStateOf(false) }
    var failed by remember(view) { mutableStateOf(false) }
    val reportReady by rememberUpdatedState(onReady)
    DisposableEffect(view) {
        var disposed=false
        val observer=LifecycleEventObserver { _,event ->
            runCatching {
                when(event) {
                    Lifecycle.Event.ON_START -> view.onStart()
                    Lifecycle.Event.ON_RESUME -> view.onResume()
                    Lifecycle.Event.ON_PAUSE -> view.onPause()
                    Lifecycle.Event.ON_STOP -> view.onStop()
                    else -> Unit
                }
            }.onFailure { failed=true; ready=false; reportReady(false) }
        }
        activity.lifecycle.addObserver(observer)
        runCatching { view.getMapAsync { result ->
            if(!disposed) {
                result.uiSettings.isTiltGesturesEnabled=false
                result.uiSettings.isRotateGesturesEnabled=false
                result.uiSettings.isScrollGesturesEnabled=false
                result.uiSettings.isZoomGesturesEnabled=false
                map=result
            }
        } }.onFailure { failed=true; ready=false; reportReady(false) }
        onDispose {
            disposed=true
            activity.lifecycle.removeObserver(observer)
            if(activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) runCatching { view.onPause() }
            if(activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) runCatching { view.onStop() }
            runCatching { view.onDestroy() }
        }
    }
    LaunchedEffect(map,networkEpoch) {
        if(failed) failed=false
        val engine=map ?: return@LaunchedEffect
        // Refresh style on a real network epoch, including after an offline first load.
        ready=false
        runCatching {
            engine.setStyle(Style.Builder().fromUri(DRIVE_STYLE)) { style ->
                runCatching {
                    if(style.getSource(ROUTE_SOURCE)==null) {
                        style.addSource(GeoJsonSource(ROUTE_SOURCE))
                        style.addLayer(LineLayer("rasaser-route-border",ROUTE_SOURCE).withProperties(lineColor("#17345A"),lineWidth(10f),lineCap("round"),lineJoin("round")))
                        style.addLayer(LineLayer("rasaser-route-line",ROUTE_SOURCE).withProperties(lineColor("#338CFF"),lineWidth(6f),lineCap("round"),lineJoin("round")))
                    }
                    if(style.getSource(DEST_SOURCE)==null) {
                        style.addSource(GeoJsonSource(DEST_SOURCE))
                        style.addLayer(CircleLayer("rasaser-target",DEST_SOURCE).withProperties(circleColor("#E6B04A"),circleRadius(7f),circleStrokeColor("#FFFFFF"),circleStrokeWidth(2f)))
                    }
                    if(style.getSource(VEHICLE_SOURCE)==null) {
                        style.addSource(GeoJsonSource(VEHICLE_SOURCE))
                        style.addLayer(FillLayer("rasaser-vehicle-ground",VEHICLE_SOURCE).withProperties(fillColor("#E6B04A"),fillOutlineColor("#FFFFFF"),fillAntialias(true)))
                        style.addLayer(LineLayer("rasaser-vehicle-outline",VEHICLE_SOURCE).withProperties(lineColor("#FFFFFF"),lineWidth(1.5f),lineJoin("round")))
                    }
                    ready=true
                }
            }
        }
    }
    LaunchedEffect(ready) { reportReady(ready); if(ready) { delay(3500); health.edit().putBoolean("initializing",false).apply() } }
    LaunchedEffect(view,networkEpoch) { delay(18000); if(!ready) { failed=true; health.edit().putBoolean("initializing",false).apply(); reportReady(false) } }
    LaunchedEffect(map,ready,location,heading,zoom) {
        val engine=map ?: return@LaunchedEffect
        if(!ready) return@LaunchedEffect
        val p=location ?: initialPoint
        val angle=((heading.toDouble()%360)+360)%360
        runCatching {
            val camera=CameraPosition.Builder().target(LatLng(p.latitude,p.longitude))
                .zoom(zoom.coerceIn(3.0,20.0)).bearing(angle).tilt(55.0).build()
            engine.easeCamera(CameraUpdateFactory.newCameraPosition(camera),350)
        }
    }
    LaunchedEffect(map,ready,route,destination) {
        if(!ready) return@LaunchedEffect
        val style=map?.style ?: return@LaunchedEffect
        runCatching {
            style.getSourceAs<GeoJsonSource>(ROUTE_SOURCE)?.setGeoJson(routeJson(route))
            style.getSourceAs<GeoJsonSource>(DEST_SOURCE)?.setGeoJson(destinationJson(destination))
        }
    }
    LaunchedEffect(map,ready,location,heading,zoom,route,showVehicle) {
        if(!ready) return@LaunchedEffect
        runCatching {
            map?.style?.getSourceAs<GeoJsonSource>(VEHICLE_SOURCE)
                ?.setGeoJson(vehicleGroundJson(if(showVehicle) location else null,heading,zoom,route))
        }
    }
    Box(Modifier.fillMaxSize()) {
        fallback()
        if(!failed) AndroidView(factory={view},modifier=Modifier.fillMaxSize().alpha(if(ready)1f else 0f))
    }
}
