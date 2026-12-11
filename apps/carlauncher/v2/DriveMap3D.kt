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
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.android.style.sources.GeoJsonSource
import org.osmdroid.util.GeoPoint

// Avoid loading native GL on older/low-memory head units or after an interrupted initialization.
fun canStartDrive3D(activity: ComponentActivity): Boolean {
    val manager=activity.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
    val prefs=activity.getSharedPreferences("drive3d_health", android.content.Context.MODE_PRIVATE)
    val gl=manager.deviceConfigurationInfo.reqGlEsVersion
    val abi=android.os.Process.is64Bit() && android.os.Build.SUPPORTED_ABIS.any { it=="arm64-v8a" || it=="x86_64" }
    val info=android.app.ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }
    return gl>=0x30000 && abi && !manager.isLowRamDevice && info.totalMem>=1800000000L && !prefs.getBoolean("initializing",false)
}

private const val DRIVE_STYLE = "https://tiles.openfreemap.org/styles/liberty"
private const val ROUTE_SOURCE = "rasaser-drive-route"
private const val DEST_SOURCE = "rasaser-drive-destination"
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
        LaunchedEffect(Unit) { onReady(false); health.edit().putBoolean("initializing",false).apply() }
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
            when(event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        activity.lifecycle.addObserver(observer)
        view.getMapAsync { result ->
            if(!disposed) {
                result.uiSettings.isTiltGesturesEnabled=false
                result.uiSettings.isRotateGesturesEnabled=false
                result.uiSettings.isScrollGesturesEnabled=false
                result.uiSettings.isZoomGesturesEnabled=false
                map=result
            }
        }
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
        if(ready) return@LaunchedEffect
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
                    ready=true
                }
            }
        }
    }
    LaunchedEffect(ready) { reportReady(ready); if(ready) { delay(3500); health.edit().putBoolean("initializing",false).apply() } }
    LaunchedEffect(view) { delay(18000); if(!ready) { failed=true; health.edit().putBoolean("initializing",false).apply(); reportReady(false) } }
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
    Box(Modifier.fillMaxSize()) {
        fallback()
        if(!failed) AndroidView(factory={view},modifier=Modifier.fillMaxSize().alpha(if(ready)1f else 0f))
    }
}
