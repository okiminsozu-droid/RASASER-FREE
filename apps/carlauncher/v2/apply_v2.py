#!/usr/bin/env python3
"""Apply additive v2 dashboard features to the extracted, unchanged original ZIP sources.
The source-packed archive and original baseline branch remain immutable.
"""
from pathlib import Path
import shutil
import sys

HERE = Path(__file__).resolve().parent
PROJECT = HERE.parent / "original"
JAVA = PROJECT / "app/src/main/java/com/rasaser/launcher"
MAIN = JAVA / "MainActivity.kt"
GRADLE = PROJECT / "app/build.gradle.kts"
MANIFEST = PROJECT / "app/src/main/AndroidManifest.xml"

def replace(source, before, after, description):
    n = source.count(before)
    if n != 1:
        raise SystemExit(f"Patch anchor {description} expected 1, found {n}")
    return source.replace(before, after, 1)

s = MAIN.read_text(encoding="utf-8")
s = replace(s, 'import android.content.Intent\n',
'''import android.content.Intent
import android.net.Uri
import android.location.Geocoder
import android.os.SystemClock
''', "imports Android")
s = replace(s, 'import androidx.compose.foundation.clickable\n',
'''import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
''', "imports gestures")
s = replace(s, 'import androidx.compose.material3.Surface\n',
'''import androidx.compose.material3.Surface
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
''', "imports dialogs")
s = replace(s, 'import androidx.compose.ui.platform.LocalContext\n',
'''import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
''', "imports pointer")
s = replace(s, 'import kotlinx.coroutines.withContext\n',
'''import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
''', "imports coroutine")

s = replace(s, '''    var lang by remember { mutableStateOf("tr") }
    fun t(k: String): String = STR[lang]?.get(k) ?: STR["en"]!![k] ?: k
''', '''    val prefs = remember { act.getSharedPreferences("rasaser_dashboard", Context.MODE_PRIVATE) }
    var lang by remember { mutableStateOf(prefs.getString("language", "tr") ?: "tr") }
    fun t(k: String): String = uiText(lang, k)
    LaunchedEffect(lang) { prefs.edit().putString("language", lang).apply() }
''', "language selection and persistence")
s = replace(s, '''    var prepared by remember { mutableStateOf(false) }

    val mapView''', '''    var prepared by remember { mutableStateOf(false) }
    var drivingMode by remember { mutableStateOf(true) }
    var musicOpen by remember { mutableStateOf(false) }
    var mapChoiceOpen by remember { mutableStateOf(false) }
    var selectedMap by remember { mutableStateOf(prefs.getString("selected_map", "internal") ?: "internal") }
    fun openChosenMap(pkg: String) {
        if (pkg == "internal") {
            drivingMode = true
        } else {
            val intent = act.packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) act.tryStart(intent)
            else act.toast("Harita uygulaması yüklü değil")
        }
    }
    val initialPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { prefs.edit().putBoolean("initial_permissions_requested_v32", true).apply() }
    LaunchedEffect(Unit) {
        drivingMode = true
        if (!prefs.getBoolean("initial_permissions_requested_v32", false)) {
            val declared = runCatching { act.packageManager.getPackageInfo(act.packageName, android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toSet() }.getOrDefault(emptySet())
            val wanted = mutableListOf("android.permission.ACCESS_FINE_LOCATION","android.permission.ACCESS_COARSE_LOCATION","android.permission.RECORD_AUDIO")
            if (android.os.Build.VERSION.SDK_INT >= 33) wanted.addAll(listOf("android.permission.READ_MEDIA_AUDIO","android.permission.POST_NOTIFICATIONS","android.permission.READ_MEDIA_IMAGES","android.permission.READ_MEDIA_VIDEO"))
            else wanted.add("android.permission.READ_EXTERNAL_STORAGE")
            if (android.os.Build.VERSION.SDK_INT >= 31) wanted.addAll(listOf("android.permission.BLUETOOTH_CONNECT","android.permission.BLUETOOTH_SCAN"))
            val missing = wanted.filter { it in declared && act.checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
            if (missing.isNotEmpty()) initialPermissionLauncher.launch(missing.toTypedArray())
            else prefs.edit().putBoolean("initial_permissions_requested_v32", true).apply()
        }
    }
    DisposableEffect(Unit) {
        var engine: android.speech.tts.TextToSpeech? = null
        engine = android.speech.tts.TextToSpeech(act.applicationContext) { status ->
            if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                engine?.language = java.util.Locale("tr", "TR")
                engine?.speak("Hoş geldiniz. Allah’ın rahmeti üzerinize olsun.", android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "welcome")
            }
        }
        onDispose { engine?.stop(); engine?.shutdown() }
    }
    var radioSearchOpen by remember { mutableStateOf(false) }
    var radioSearch by remember { mutableStateOf("") }
    var radioFavorites by remember { mutableStateOf(prefs.getStringSet("radio_favorites", emptySet()).orEmpty().toSet()) }
    var radioOnlyFavorites by remember { mutableStateOf(false) }
    var favoriteRadios by remember { mutableStateOf(readRadioFavorites(act.applicationContext)) }
    var radioReload by remember { mutableIntStateOf(0) }
    var radioFirstLoad by remember { mutableStateOf(true) }
    var radioGroup by remember { mutableStateOf("Tümü") }
    var loadedRadioCountry by remember { mutableStateOf("") }
    val mediaNetworkEpoch = rememberMediaNetworkEpoch()
    var worldDirectoryRevision by remember { mutableIntStateOf(0) }
    LaunchedEffect(mediaNetworkEpoch, radioReload) {
        if(mediaNetworkEpoch > 0 || radioReload > 0) {
            kotlinx.coroutines.coroutineScope {
                launch(Dispatchers.IO) { fetchWorldRadio("XX",act.applicationContext) }
                launch(Dispatchers.IO) { loadInternetTV("XX",act.applicationContext) }
            }
            worldDirectoryRevision++
        }
    }
    var placeName by remember { mutableStateOf("") }
    var lastFixAt by remember { mutableLongStateOf(0L) }
    var radioCountry by remember { mutableStateOf(prefs.getString("last_radio_country", prefs.getString("radio_country", "TR")) ?: "TR") }
    var stations by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var stationIndex by remember { mutableIntStateOf(0) }
    var radioLoading by remember { mutableStateOf(false) }
    var tvOpen by remember { mutableStateOf(false) }
    var widgetsOpen by remember { mutableStateOf(false) }
    var addingShortcut by remember { mutableStateOf(false) }
    var shortcutOptions by remember { mutableStateOf<String?>(null) }
    val baseShortcuts = listOf(
        "com.google.android.apps.maps", "com.google.android.youtube",
        "com.spotify.music", "com.android.chrome"
    )
    var shortcutPkgs by remember {
        mutableStateOf(prefs.getString("shortcuts", null)?.split("|")?.filter { it.isNotEmpty() } ?: baseShortcuts)
    }
    fun persistShortcuts(list: List<String>) {
        shortcutPkgs = list.distinct()
        prefs.edit().putString("shortcuts", shortcutPkgs.joinToString("|")).apply()
    }
    var cameras by remember { mutableStateOf<List<CameraPoint>>(emptyList()) }
    var nearbyCamera by remember { mutableStateOf<CameraPoint?>(null) }
    val radarSpeaker = remember { CameraVoice(act) }
    DisposableEffect(radarSpeaker) { onDispose { radarSpeaker.stop() } }

    val mapView''', "new saved dashboard state")

s = replace(s, '''                if (p0.hasSpeed()) speed = (p0.speed * 3.6f).roundToInt()
''', '''                if (p0.hasSpeed()) speed = (p0.speed * 3.6f).roundToInt()
                lastFixAt = SystemClock.elapsedRealtime()
                if (drivingMode) {
                    mapView.controller.setCenter(GeoPoint(p0.latitude, p0.longitude))
                    if (p0.hasBearing() && p0.hasSpeed() && p0.speed > 0.5f)
                        mapView.mapOrientation = -p0.bearing
                }
''', "follow car and GPS heading")

s = replace(s, '''    // İlk konum gelince haritayı ortala
    LaunchedEffect(loc != null) { loc?.let { mapView.controller.animateTo(it) } }

    // Saat''', '''    // Araç hareketini canlı takip et; büyük yön oku harita üzerinde ayrıca gösterilir.
    LaunchedEffect(loc, drivingMode) {
        if (drivingMode) loc?.let { mapView.controller.setCenter(it) }
        else mapView.mapOrientation = 0f
    }

    val latestPoint by rememberUpdatedState(loc)
    val latestLanguage by rememberUpdatedState(lang)
    // Android Geocoder'ın sağladığı mahalle, sokak ve şehir adlarını göster.
    LaunchedEffect(Unit) {
        while (true) {
            latestPoint?.let { point ->
                val label = withContext(Dispatchers.IO) {
                    try {
                        @Suppress("DEPRECATION")
                        val a = Geocoder(act, Locale.forLanguageTag(latestLanguage))
                            .getFromLocation(point.latitude, point.longitude, 1)?.firstOrNull()
                        listOfNotNull(a?.thoroughfare, a?.subLocality, a?.locality, a?.adminArea)
                            .distinct().joinToString(" · ")
                    } catch (_: Exception) { "" }
                }
                if (label.isNotBlank()) placeName = label
            }
            delay(20_000L)
        }
    }
    // Topluluk kaynaklı OSM kameraları: dünya genelinde eksiksiz olduğu iddia edilmez.
    LaunchedEffect(hasLoc) {
        while (hasLoc) {
            val point = latestPoint
            if (point != null) cameras = withContext(Dispatchers.IO) {
                try { queryOSMSpeedCameras(point.latitude, point.longitude) }
                catch (_: Exception) { emptyList() }
            }
            delay(if (point == null) 5_000L else 180_000L)
        }
    }
    LaunchedEffect(loc, cameras) {
        val point = loc
        val nearest = if (point == null) null else cameras.minByOrNull {
            distanceToCameraMetres(point.latitude, point.longitude, it)
        }
        val dist = if (point != null && nearest != null)
            distanceToCameraMetres(point.latitude, point.longitude, nearest) else Float.MAX_VALUE
        nearbyCamera = if (dist <= 500f) nearest else null
        if (speed > 2 && nearest != null && dist <= 500f) radarSpeaker.announce(nearest, lang)
    }

    // Saat''', "drive geocoding and camera feed")

s = replace(s, '''            now = Date()
            netOn''', '''            now = Date()
            if (lastFixAt > 0 && SystemClock.elapsedRealtime() - lastFixAt > 12_000L) speed = 0
            netOn''', "GPS stale speed")

s = replace(s, '''    fun togglePlay() {
        if (STREAM_URL.isBlank()) { act.toast("Radyo adresi tanımlı değil"); return }
        try {
            if (playing) { player.pause(); playing = false }
            else if (!prepared) {
                player.setDataSource(STREAM_URL)
                player.setOnPreparedListener { it.start(); playing = true }
                player.setOnErrorListener { _, _, _ -> playing = false; prepared = false; player.reset(); true }
                player.prepareAsync()
                prepared = true
            } else { player.start(); playing = true }
        } catch (e: Exception) { act.toast(t("error")) }
    }

    val clock''', '''    var radioWanted by remember { mutableStateOf(false) }
    var radioRetry by remember { mutableIntStateOf(0) }
    var radioAttempt by remember { mutableIntStateOf(0) }
    fun playStation(index: Int) {
        val station = stations.getOrNull(index) ?: return
        radioWanted = true
        radioAttempt++
        try {
            player.reset()
            prepared = false
            playing = false
            stationIndex = index
            player.setDataSource(station.url)
            player.setOnPreparedListener { it.start(); prepared = true; playing = true; radioRetry = 0; prefs.edit().putString("last_radio_url",station.url).putString("last_radio_title",station.title).putString("last_radio_country",radioCountry).apply() }
            player.setOnErrorListener { _, _, _ ->
                playing = false; prepared = false
                runCatching { player.reset() }
                true
            }
            player.prepareAsync()
        } catch (_: Exception) { playing = false; prepared = false; act.toast(t("streamError")) }
    }
    fun togglePlay() {
        if (radioWanted) { radioWanted = false; runCatching { player.reset() }; playing = false; prepared = false }
        else if (stations.isEmpty()) act.toast(t("noStations"))
        else if (prepared) { runCatching { player.start(); playing = true } }
        else playStation(stationIndex)
    }
    LaunchedEffect(radioWanted, radioAttempt) {
        if (radioWanted) {
            delay(25000L)
            if (!playing && radioRetry < 6) { radioRetry++; playStation(stationIndex) }
            else if (!playing) radioWanted = false
        }
    }

    fun nextStation(step: Int) {
        radioRetry = 0
        if (stations.isNotEmpty()) playStation((stationIndex + step + stations.size) % stations.size)
    }
    LaunchedEffect(radioCountry, radioReload, worldDirectoryRevision) {
        prefs.edit().putString("radio_country", radioCountry).apply()
        radioLoading = true
        val countryChanged = loadedRadioCountry != radioCountry
        if(countryChanged) {
            loadedRadioCountry = radioCountry
            radioWanted = false
            radioRetry = 0
            runCatching { player.reset() }
            playing = false
            prepared = false
        }
        val savedUrl = prefs.getString("last_radio_url", null)
        val savedTitle = prefs.getString("last_radio_title", "Radyo") ?: "Radyo"
        val resume = radioFirstLoad && savedUrl != null
        radioFirstLoad = false
        if(countryChanged) {
            stations = withContext(Dispatchers.IO) { fetchWorldRadio(radioCountry,act.applicationContext,true) }
            if(resume && savedUrl != null && stations.none { it.url == savedUrl }) stations = listOf(RadioStation(savedTitle,savedUrl,"saved")) + stations
            stationIndex = stations.indexOfFirst { it.url == savedUrl }.coerceAtLeast(0)
            if(resume && stations.isNotEmpty()) playStation(stationIndex)
        }
        val fresh = withContext(Dispatchers.IO) { fetchWorldRadio(radioCountry,act.applicationContext) }
        if(fresh.isNotEmpty()) {
            val active = stations.getOrNull(stationIndex)
            stations = if(active != null && radioWanted && fresh.none { it.url == active.url }) listOf(active) + fresh else fresh
            stationIndex = stations.indexOfFirst { it.url == active?.url }.coerceAtLeast(0)
        }
        val merged = (favoriteRadios + stations.filter { it.url in radioFavorites }).distinctBy { it.url }
        if(merged != favoriteRadios) { favoriteRadios = merged; saveRadioFavorites(act.applicationContext,merged) }
        radioLoading = false
    }

    val clock''', "world radio playback state")

s = replace(s, '''                    // Harita
                    Card2(Modifier.weight(2f).fillMaxHeight(), accent) {''', '''                    // Harita, mevcut yerleşim korunur; sürüş katmanı üstüne eklenir.
                    Card2(Modifier.weight(2f).fillMaxHeight(), accent) {''', "map comment")

s = replace(s, '''                        Box(Modifier.align(Alignment.TopEnd).padding(10.dp)) { MapBtn("🧭") { mapView.mapOrientation = 0f } }
''', '''                        Row(Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                            MapBtn("🚗") {
                                drivingMode = true
                                mapView.controller.setZoom(17.0)
                                loc?.let { mapView.controller.setCenter(it) }
                            }
                            Spacer(Modifier.width(6.dp))
                            MapBtn("G") { openChosenMap(selectedMap) }
                            Spacer(Modifier.width(6.dp))
                            MapBtn("🧭") { mapChoiceOpen = true }
                        }
                        if (drivingMode && loc != null) {
                            Box(Modifier.align(Alignment.Center).size(68.dp)
                                .background(Color(0xBB0D141A), RoundedCornerShape(35.dp))
                                .border(2.dp, accent, RoundedCornerShape(35.dp)),
                                contentAlignment = Alignment.Center) {
                                CarUiIcon("drive", accent, Modifier.size(54.dp))
                            }
                        }
                        if (placeName.isNotBlank()) {
                            Box(Modifier.align(Alignment.BottomCenter).padding(7.dp)
                                .background(Color(0xE0111111), RoundedCornerShape(10.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)) {
                                T("📍 $placeName", 12, Color.White, maxLines = 1)
                            }
                        }
''', "driving arrow and neighborhood overlay")

s = replace(s, '''                                T("✔ " + t("inactive"), 15)
                                T(t("source"), 11, Color.LightGray)
''', '''                                T(if (nearbyCamera == null) "○ " + t("inactive")
                                  else "⚠ " + t("radarDistance"), 15,
                                  if (nearbyCamera == null) Color.White else accent)
                                T(t("source"), 11, Color.LightGray)
''', "radar status truthful")

start = s.index('                    // Müzik\n                    Card2(')
end = s.index('                    // Hava durumu\n', start)
s = s[:start] + '''                    // Online radyo: ülke araması ve ileri/geri, aynı kartta görünür.
                    Card2(Modifier.weight(1.6f).fillMaxHeight(), accent) {
                        Column(Modifier.fillMaxSize().padding(8.dp),
                            verticalArrangement = Arrangement.SpaceBetween) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(50.dp).clip(RoundedCornerShape(10.dp))
                                    .background(Brush.verticalGradient(listOf(
                                        Color(0xFF39280C), Color(0xFF15110B))))
                                    .border(1.dp, accent, RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center) {
                                    CarUiIcon("radio", accent, Modifier.size(38.dp))
                                }
                                Spacer(Modifier.width(9.dp))
                                Column(Modifier.weight(1f)) {
                                    CountryMenu(lang, radioCountry, accent) { radioCountry = it }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        T(t("radio"), 16, bold = true, maxLines = 1)
                                        Text("  🔎", color=accent, modifier=Modifier.clickable { radioSearchOpen=true })
                                    }
                                    T(if (radioLoading) t("loading")
                                      else stations.getOrNull(stationIndex)?.title ?: t("noStations"),
                                      12, Color.LightGray, maxLines = 1)
                                }
                            }
                            Row(Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(40.dp).clip(CircleShape)
                                    .border(1.dp, accent, CircleShape)
                                    .clickable { nextStation(-1) },
                                    contentAlignment = Alignment.Center) { T("⏮", 23, accent) }
                                Box(Modifier.size(46.dp).clip(CircleShape)
                                    .border(2.dp, accent, CircleShape)
                                    .clickable { togglePlay() },
                                    contentAlignment = Alignment.Center) {
                                    T(if (playing) "⏸" else "▶", 24, accent)
                                }
                                Box(Modifier.size(40.dp).clip(CircleShape)
                                    .border(1.dp, accent, CircleShape)
                                    .clickable { nextStation(1) },
                                    contentAlignment = Alignment.Center) { T("⏭", 23, accent) }
                                T(if (playing) "●" else "○", 14, accent)
                            }
                        }
                    }
''' + s[end:]

start = s.index('            // Kısayollar\n')
end = s.index('        // Alt araç çubuğu\n', start)
s = s[:start] + '''            // Aynı sağ kartı koru; artık dikey kaydırılabilir ve + ile eklenebilir.
            Card2(Modifier.width(170.dp).fillMaxHeight(), accent) {
                Column(Modifier.fillMaxSize().padding(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { T("★ " + t("shortcuts"), 15, accent, true) }
                        Box(Modifier.clickable { addingShortcut = true; showApps = true }) {
                            T("＋", 24, accent, true)
                        }
                    }
                    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        shortcutPkgs.forEach { pkg ->
                            val name = when (pkg) {
                                "com.google.android.apps.maps" -> t("maps")
                                "com.google.android.youtube" -> "YouTube"
                                "com.spotify.music" -> "Spotify"
                                "com.android.chrome" -> "Chrome"
                                else -> try {
                                    val info = act.packageManager.getApplicationInfo(pkg, 0)
                                    act.packageManager.getApplicationLabel(info).toString()
                                } catch (_: Exception) { pkg.substringAfterLast('.') }
                            }
                            val icon = when (pkg) {
                                "com.google.android.apps.maps" -> "📍"
                                "com.google.android.youtube" -> "▶"
                                "com.spotify.music" -> "🎧"
                                "com.android.chrome" -> "🌐"
                                else -> "▦"
                            }
                            val color = when (pkg) {
                                "com.google.android.apps.maps" -> Color(0xFF34A853)
                                "com.google.android.youtube" -> Color(0xFFE62117)
                                "com.spotify.music" -> Color(0xFF1DB954)
                                "com.android.chrome" -> Color(0xFF4285F4)
                                else -> Color(0xFF333333)
                            }
                            Shortcut(icon, name, color, { act.launchPkg(pkg) }, { shortcutOptions = pkg })
                        }
                        Shortcut("＋", t("addapp"), Color(0xFF333333),
                            { addingShortcut = true; showApps = true })
                    }
                }
            }
        }

''' + s[end:]

start=s.index('        // Alt araç çubuğu\n')
end=s.index('\n    if (showApps) AppsDialog(', start)
s=s[:start]+'''        // Önceki alt çubuk düzeni ve görünümü korunuyor; istenen tuş değişiklikleri.
        val tools: List<Triple<String, String, () -> Unit>> = listOf(
            Triple("🛒", t("playstore")) { act.launchPkg("com.android.vending") },
            Triple("APP_ICON", t("apps")) { addingShortcut = false; showApps = true },
            Triple("📺", t("tv")) { tvOpen = !tvOpen },
            Triple("📁", t("files")) { act.tryStart(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) },
            Triple("📷", t("camera")) { act.tryStart(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) },
            Triple("🎙", t("rec")) { act.tryStart(Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION)) },
            Triple("ᛒ", t("bt")) { act.tryStart(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
            Triple("＋", t("addapp")) { addingShortcut = true; showApps = true },
            Triple("🎨", t("themes")) { accentIdx = (accentIdx + 1) % accents.size },
            Triple("WIDGET_ICON", t("widget")) { widgetsOpen = true },
            Triple("POWER_ICON", t("close")) { act.moveTaskToBack(true) }
        )
        Row(Modifier.fillMaxWidth().height(62.dp)) {
            tools.forEach { (emoji, label, action) ->
                val touch = if (emoji == "📺") Modifier.pointerInput(tvOpen) {
                    detectTapGestures(onPress = {
                        val released = withTimeoutOrNull(3000L) { tryAwaitRelease() }
                        if (released == null) tvOpen = false else if (released) tvOpen = !tvOpen
                    })
                } else Modifier.clickable { action() }
                Card2(Modifier.weight(1f).fillMaxHeight().then(touch), accent) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        if (emoji == "APP_ICON") CarUiIcon("apps", accent, Modifier.size(28.dp))
                        else if (emoji == "WIDGET_ICON") CarUiIcon("widget", accent, Modifier.size(28.dp))
                        else if (emoji == "POWER_ICON") CarUiIcon("power", accent, Modifier.size(28.dp))
                        else T(emoji, 20)
                        T(label, 10, maxLines = 1)
                    }
                }
            }
        }
    }
''' + s[end:]
s=replace(s, '''    if (showApps) AppsDialog(act, accent) { showApps = false }
}''', '''    if (showApps) AppsDialog(
        act, accent, { showApps = false }, lang,
        if (addingShortcut) { item ->
            persistShortcuts(shortcutPkgs + item.pkg)
            addingShortcut = false
            showApps = false
        } else null
    )
    shortcutOptions?.let { pkg ->
        AlertDialog(
            onDismissRequest = { shortcutOptions = null },
            title = { Text(t("apps")) },
            text = { Text(pkg.substringAfterLast(".")) },
            confirmButton = {
                TextButton(onClick = {
                    persistShortcuts(shortcutPkgs - pkg)
                    shortcutOptions = null
                }) { Text(t("remove")) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        act.tryStart(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")))
                        shortcutOptions = null
                    }) { Text(t("uninstall")) }
                    TextButton(onClick = { shortcutOptions = null }) { Text(t("cancel")) }
                }
            }
        )
    }
    if (tvOpen) TelevisionWindow(
        radioCountry, lang, speed,
        loc != null && lastFixAt > 0L &&
            SystemClock.elapsedRealtime() - lastFixAt < 15_000L && speed < 5,
        accent
    ) { tvOpen = false }
    LocalMusicPanel(musicOpen, accent, { musicOpen = false }) {
        radioWanted = false
        runCatching { player.reset() }
        playing = false
        prepared = false
    }
    if (radioSearchOpen) androidx.compose.ui.window.Dialog(
        onDismissRequest = { radioSearchOpen=false },
        properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)
    ) {
        Surface(modifier=Modifier.fillMaxWidth(.92f).fillMaxHeight(.86f),color=Color(0xFF15110B),shape=RoundedCornerShape(24.dp)) {
            Column(Modifier.fillMaxSize().padding(10.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Dünya Radyoları",color=accent,modifier=Modifier.weight(1f))
                    CountryMenu(lang, radioCountry, accent) { radioCountry=it; radioOnlyFavorites=false }
                    TextButton(onClick={radioOnlyFavorites=!radioOnlyFavorites}) { Text(if(radioOnlyFavorites) "★ Favoriler" else "☆ Favoriler",color=accent) }
                    TextButton(onClick={radioReload++}) { Text("⟳",color=accent) }
                    TextButton(onClick={radioSearchOpen=false}) { Text("✕",color=accent) }
                }
                androidx.compose.material3.OutlinedTextField(radioSearch,{radioSearch=it},singleLine=true,placeholder={Text("İstasyon ara")},modifier=Modifier.fillMaxWidth())
                MediaGroupBar(radioGroup,accent) { radioGroup=it }
                val filteredRadio = remember(stations, favoriteRadios, radioSearch, radioOnlyFavorites, radioGroup) { (if(radioOnlyFavorites) favoriteRadios else stations).filter { (it.title.contains(radioSearch,true) || it.tags.contains(radioSearch,true)) && (radioGroup=="Tümü" || radioGroup in mediaGroups(it.title,it.tags)) } }
                Text(if(radioLoading) "Yükleniyor… · ${filteredRadio.size}" else if(filteredRadio.isEmpty()) "İstasyon bulunamadı · Yenile" else "${filteredRadio.size} radyo",color=Color.LightGray)
                LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                    items(filteredRadio,key={it.url}) { station ->
                        Row(Modifier.fillMaxWidth().padding(vertical=2.dp).background(Color(0xFF28241E),RoundedCornerShape(12.dp)),verticalAlignment=Alignment.CenterVertically) {
                            Text(station.title,color=accent,modifier=Modifier.weight(1f).clickable {
                                var index=stations.indexOfFirst { it.url == station.url }
                                if(index<0) { stations=stations+station; index=stations.lastIndex }
                                radioSearchOpen=false;radioRetry=0;playStation(index)
                            }.padding(8.dp))
                            Text(if(station.url in radioFavorites) "★" else "☆",color=accent,modifier=Modifier.clickable {
                                radioFavorites=if(station.url in radioFavorites) radioFavorites-station.url else radioFavorites+station.url
                                favoriteRadios=if(station.url in radioFavorites) (favoriteRadios+station).distinctBy { it.url } else favoriteRadios.filterNot { it.url == station.url }
                                saveRadioFavorites(act.applicationContext,favoriteRadios)
                                prefs.edit().putStringSet("radio_favorites",radioFavorites).apply()
                            }.padding(10.dp))
                        }
                    }
                }
            }
        }
    }
    if (mapChoiceOpen) AlertDialog(
        onDismissRequest = { mapChoiceOpen = false },
        title = { Text("Harita seç") },
        text = {
            val installed = remember {
                val pm = act.packageManager
                val known = listOf("com.google.android.apps.maps", "com.waze", "net.osmand",
                    "net.osmand.plus", "com.sygic.aura", "ru.yandex.yandexnavi", "ru.yandex.yandexmaps")
                val geoApps = pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0")), 0)
                    .map { it.activityInfo.packageName }
                val allApps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                    .map { it.activityInfo.packageName }
                (known + geoApps + allApps).distinct().filter {
                    it != act.packageName && pm.getLaunchIntentForPackage(it) != null
                }.map { pkg ->
                    pkg to (if (pkg == "ru.yandex.yandexnavi") "Yandex Navigator" else
                        runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg))
                }.sortedBy { it.second.lowercase() }
            }
            var mapSearch by remember { mutableStateOf("") }
            Column(Modifier.heightIn(max = 320.dp)) {
                androidx.compose.material3.OutlinedTextField(mapSearch, { mapSearch = it },
                    label = { Text("Yüklü uygulamalarda ara") }, singleLine = true)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                (listOf("internal" to "RaSaSeR / OSM") + installed).filter {
                    it.second.contains(mapSearch, true) || it.first.contains(mapSearch, true)
                }.forEach { (pkg, name) ->
                    TextButton(onClick = {
                        if (pkg == "internal" || act.packageManager.getLaunchIntentForPackage(pkg) != null) {
                            selectedMap = pkg
                            prefs.edit().putString("selected_map", pkg).apply()
                            mapChoiceOpen = false
                            openChosenMap(pkg)
                        } else act.toast("Harita uygulaması yüklü değil")
                    }) { Text((if (selectedMap == pkg) "✓ " else "") + name) }
                }
                }
            }
        },
        confirmButton = { TextButton(onClick = { mapChoiceOpen = false }) { Text(t("cancel")) } }
    )
    if (widgetsOpen) DashboardWidgets(act, lang, accent) { widgetsOpen = false }
}''', "dialogs overlay")

s=replace(s, '''fun Shortcut(icon: String, label: String, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF1E1A10)).clickable { onClick() }.padding(8.dp),''', '''fun Shortcut(
    icon: String, label: String, tint: Color, onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF1E1A10))
            .pointerInput(onClick, onLongClick) {
                detectTapGestures(onTap = { onClick() }, onLongPress = { onLongClick() })
            }.padding(8.dp),''', "long press shortcuts")

s=replace(s, '''fun AppsDialog(ctx: Context, accent: Color, onDismiss: () -> Unit) {''', '''fun AppsDialog(
    ctx: Context, accent: Color, onDismiss: () -> Unit,
    lang: String = "tr", onSelect: ((AppItem) -> Unit)? = null
) {
    var longPressed by remember { mutableStateOf<AppItem?>(null) }
    longPressed?.let { app ->
        AlertDialog(
            onDismissRequest = { longPressed = null },
            title = { Text(app.label) },
            text = { Text(app.pkg) },
            confirmButton = {
                TextButton(onClick = {
                    if (onSelect != null) onSelect(app)
                    longPressed = null
                }) { Text(uiText(lang, "addShortcut")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    ctx.tryStart(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}")))
                    longPressed = null
                }) { Text(uiText(lang, "uninstall")) }
            }
        )
    }''', "apps dialog signature")
s=replace(s, '''                        Modifier.clickable { ctx.launchPkg(a.pkg); onDismiss() }.padding(8.dp),''', '''                        Modifier.pointerInput(a.pkg, onSelect) {
                            detectTapGestures(
                                onTap = { if (onSelect != null) onSelect(a) else { ctx.launchPkg(a.pkg); onDismiss() } },
                                onLongPress = { longPressed = a }
                            )
                        }.padding(8.dp),''', "apps pick and long press")
# Keep original shortcut tiles, but show the actual icon of user-added applications.
s = replace(s, '''                            Shortcut(icon, name, color, { act.launchPkg(pkg) }, { shortcutOptions = pkg })''', '''                            val appIcon = remember(pkg) {
                                if (pkg in baseShortcuts) null
                                else runCatching {
                                    act.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap()
                                }.getOrNull()
                            }
                            Shortcut(icon, name, color, { act.launchPkg(pkg) },
                                { shortcutOptions = pkg }, appIcon)''', "real app icons")
s = replace(s, '''    onLongClick: () -> Unit = {}
) {
    Row(''', '''    onLongClick: () -> Unit = {},
    appIcon: androidx.compose.ui.graphics.ImageBitmap? = null
) {
    Row(''', "optional shortcut artwork")
s = replace(s, '''        Box(Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(tint), contentAlignment = Alignment.Center) { T(icon, 18) }''',
'''        Box(Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(tint),
            contentAlignment = Alignment.Center) {
            if (appIcon != null) Image(appIcon, null, Modifier.size(34.dp))
            else T(icon, 18)
        }''', "show shortcut artwork")

# Keep the live TV overlay within the original dashboard (not a blocking system Dialog).
# The bottom TV button stays visible and can be held for three seconds to close it.
s = replace(s, '''    // ---------- UI ----------
    Column(Modifier.fillMaxSize().background(Bg).padding(6.dp)) {''',
'''    // ---------- UI ----------
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(Bg).padding(6.dp)) {''', "non-modal parent layout")
s = replace(s, '''    }

    if (showApps) AppsDialog(''',
'''    }
    if (tvOpen) TelevisionWindow(
        radioCountry, lang, speed,
        loc != null && lastFixAt > 0L &&
            SystemClock.elapsedRealtime() - lastFixAt < 15_000L && speed < 5,
        accent, Modifier.align(Alignment.Center), worldDirectoryRevision
    ) { tvOpen = false }
    }

    if (showApps) AppsDialog(''', "live TV over existing content")
s = replace(s, '''    if (tvOpen) TelevisionWindow(
        radioCountry, lang, speed,
        loc != null && lastFixAt > 0L &&
            SystemClock.elapsedRealtime() - lastFixAt < 15_000L && speed < 5,
        accent
    ) { tvOpen = false }
    LocalMusicPanel(musicOpen, accent, { musicOpen = false })''',
'''    LocalMusicPanel(musicOpen, accent, { musicOpen = false })''', "remove prior modal TV placement")
# Weather labels and missing-GPS text must follow the selected language too.
s = replace(s, '''T(w?.let { wDesc(it.code, lang == "tr") } ?: "", 14)''',
'''T(w?.let { weatherText(it.code, lang) } ?: "", 14)''', "all-language weather")
s = replace(s, '''T("📍 " + if (loc == null) "Uşak / Banaz" else t("me"), 14)''',
'''T("📍 " + if (loc == null) t("gpsMissing") else placeName.ifBlank { t("me") }, 14,
                                        maxLines = 1)''', "real locality instead of fixed test coordinates")

# System-approved default-home role is the reliable Android 15 automatic boot flow.
# Never force-launch an Activity from BOOT_COMPLETED in the background.
s = replace(s, '''import android.annotation.SuppressLint''',
'''import android.annotation.SuppressLint
import android.app.role.RoleManager''', "HOME role imports")
s = replace(s, '''    val accents = listOf(Gold, Color(0xFF4DA3FF), Color(0xFF3DDC84))''',
'''    val homeRoleRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    fun requestHomeRoleIfNeeded() {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            val roles = act.getSystemService(RoleManager::class.java)
            if (roles?.isRoleAvailable(RoleManager.ROLE_HOME) == true &&
                !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
                homeRoleRequest.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
            }
        } else {
            act.tryStart(Intent(Settings.ACTION_HOME_SETTINGS))
        }
    }

    LaunchedEffect(Unit) {
        if (!prefs.getBoolean("home_prompted", false)) {
            prefs.edit().putBoolean("home_prompted", true).apply()
            requestHomeRoleIfNeeded()
        }
    }
    val accents = listOf(Gold, Color(0xFF4DA3FF), Color(0xFF3DDC84))''', "default home selection consent")
s = replace(s, '''NavItem("🏠", t("home"), navSel == "home", accent) { navSel = "home" }''',
'''NavItem("🏠", t("home"), navSel == "home", accent) {
                        navSel = "home"
                        requestHomeRoleIfNeeded()
                    }''', "HOME item selects default launcher role")

# Render the long-press action dialog above the app chooser, not behind it.
apps_start = s.index("fun AppsDialog(")
alert_start = s.index("    longPressed?.let { app ->", apps_start)
alert_end = s.index("    val apps = remember {", alert_start)
alert_code = s[alert_start:alert_end]
s = s[:alert_start] + s[alert_end:]
last_close = s.rfind("\n}")
if last_close < apps_start:
    raise SystemExit("Cannot locate AppsDialog closing brace")
s = s[:last_close] + "\n" + alert_code + s[last_close:]

# Nav entry must keep driving inside the existing embedded MapView.
s = replace(s,
'''NavItem("🧭", t("route"), navSel == "route", accent) { navSel = "route"; loc?.let { mapView.controller.animateTo(it) } }''',
'''NavItem("🧭", t("route"), navSel == "route", accent) {
                        navSel = "route"
                        drivingMode = true
                        mapView.controller.setZoom(17.0)
                        loc?.let { mapView.controller.setCenter(it) }
                    }''', "in-panel driving map entry")

import re
music_pattern = r'NavItem\([^\n]*t\("music"\)[^\n]*\)\s*\{[^\n]*\}'
s, music_count = re.subn(music_pattern, 'NavItem("🎵", t("music"), musicOpen, accent) { musicOpen = true }', s, count=1)
if music_count == 0:
    anchor = 'NavItem("🧭", t("route"), navSel == "route", accent)'
    if anchor not in s:
        raise SystemExit("Music navigation anchor missing")
    s = s.replace(anchor, 'NavItem("🎵", "Music", musicOpen, accent) { musicOpen = true }\n                    ' + anchor, 1)
# Softer rounded dashboard panels while retaining the original navigation and actions.
import re
s = re.sub(r'RoundedCornerShape\((?:10|12|14|16|18)\.dp\)', 'RoundedCornerShape(22.dp)', s)
s = replace(s, "    var hasLoc by remember {\n        mutableStateOf(\n            ContextCompat.checkSelfPermission(act, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED\n        )\n    }\n    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->\n        hasLoc = r.values.any { it }\n    }\n    LaunchedEffect(Unit) {\n        if (!hasLoc) permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))\n    }\n\n    // Konum + hız\n    DisposableEffect(hasLoc) {\n        val lm = act.getSystemService(Context.LOCATION_SERVICE) as LocationManager\n        val listener = object : LocationListener {\n            override fun onLocationChanged(p0: Location) {\n                loc = GeoPoint(p0.latitude, p0.longitude)\n                if (p0.hasSpeed()) speed = (p0.speed * 3.6f).roundToInt()\n                lastFixAt = SystemClock.elapsedRealtime()\n                if (drivingMode) {\n                    mapView.controller.setCenter(GeoPoint(p0.latitude, p0.longitude))\n                    if (p0.hasBearing() && p0.hasSpeed() && p0.speed > 0.5f)\n                        mapView.mapOrientation = -p0.bearing\n                }\n            }\n            override fun onProviderEnabled(provider: String) {}\n            override fun onProviderDisabled(provider: String) {}\n            @Deprecated(\"Eski API'ler için\")\n            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}\n        }\n        if (hasLoc) {\n            try {\n                lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { loc = GeoPoint(it.latitude, it.longitude) }\n                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener)\n                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000L, 0f, listener)\n            } catch (e: Exception) { }\n        }\n        onDispose { lm.removeUpdates(listener) }\n    }\n\n    // Araç hareketini canlı takip et; büyük yön oku harita üzerinde ayrıca gösterilir.\n    LaunchedEffect(loc, drivingMode) {\n        if (drivingMode) loc?.let { mapView.controller.setCenter(it) }\n        else mapView.mapOrientation = 0f\n    }\n\n", "    // Keep the one initial permission request; recheck after grant or settings changes.\n    DisposableEffect(hasLoc) {\n        val lm = act.getSystemService(Context.LOCATION_SERVICE) as LocationManager\n        var lastGpsFix = 0L\n        val listener = object : LocationListener {\n            override fun onLocationChanged(p0: Location) {\n                val timestamp = SystemClock.elapsedRealtime()\n                if (p0.provider == LocationManager.GPS_PROVIDER) lastGpsFix = timestamp\n                else if (lastGpsFix > 0 && timestamp - lastGpsFix < 12000L) return\n                loc = GeoPoint(p0.latitude,p0.longitude)\n                lastFixAt = timestamp\n                speed = if (p0.hasSpeed()) (p0.speed * 3.6f).roundToInt() else 0\n                if (drivingMode) {\n                    mapView.controller.setCenter(loc!!)\n                    if (p0.hasBearing() && p0.hasSpeed() && p0.speed > 0.5f)\n                        mapView.mapOrientation = -p0.bearing\n                    mapView.invalidate()\n                }\n            }\n            override fun onProviderEnabled(provider: String) {}\n            override fun onProviderDisabled(provider: String) {}\n            @Deprecated(\"Legacy API\")\n            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}\n        }\n        if (hasLoc) {\n            for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {\n                runCatching {\n                    lm.getLastKnownLocation(provider)?.takeIf {\n                        SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos in 0L..20_000_000_000L\n                    }?.let { listener.onLocationChanged(it) }\n                    lm.requestLocationUpdates(provider, if(provider==LocationManager.GPS_PROVIDER) 1000L else 5000L, 0f, listener)\n                }\n            }\n        }\n        onDispose { runCatching { lm.removeUpdates(listener) } }\n    }\n\n    LaunchedEffect(loc, drivingMode) {\n        if (drivingMode) loc?.let { mapView.controller.setCenter(it) }\n        else mapView.mapOrientation = 0f\n    }\n    LaunchedEffect(mediaNetworkEpoch) {\n        mapView.setUseDataConnection(true)\n        mapView.invalidate()\n    }\n\n", "GPS permission and live location listener")
s = replace(s, "    var loc by remember { mutableStateOf<GeoPoint?>(null) }", "    var loc by remember { mutableStateOf<GeoPoint?>(null) }\n    fun locationAllowed() = ContextCompat.checkSelfPermission(act, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(act, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED\n    var hasLoc by remember { mutableStateOf(locationAllowed()) }\n    var destination by remember { mutableStateOf<GeoPoint?>(null) }\n    var destinationLabel by remember { mutableStateOf(\"\") }\n    var routeRevision by remember { mutableIntStateOf(0) }\n    var routePending by remember { mutableStateOf(false) }\n    var searchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }\n    var routeMetres by remember { mutableDoubleStateOf(0.0) }\n    var routeSeconds by remember { mutableDoubleStateOf(0.0) }", "navigation state")
s = replace(s, ") { prefs.edit().putBoolean(\"initial_permissions_requested_v32\", true).apply() }", ") { hasLoc = locationAllowed(); prefs.edit().putBoolean(\"initial_permissions_requested_v32\", true).apply() }", "activate granted GPS immediately")
s = replace(s, "            now = Date()\n            if (lastFixAt > 0", "            now = Date()\n            hasLoc = locationAllowed()\n            if (lastFixAt > 0", "refresh GPS permission state")
s = replace(s, "    fun runSearch(q: String) {\n        if (q.isBlank()) return\n        scope.launch {\n            try {\n                val dest = withContext(Dispatchers.IO) {\n                    val arr = JSONArray(httpGet(\"https://nominatim.openstreetmap.org/search?q=${URLEncoder.encode(q, \"UTF-8\")}&format=json&limit=1\"))\n                    if (arr.length() == 0) null\n                    else arr.getJSONObject(0).let { GeoPoint(it.getString(\"lat\").toDouble(), it.getString(\"lon\").toDouble()) }\n                }\n                if (dest == null) { act.toast(t(\"notfound\")); return@launch }\n                val from = loc ?: DEFAULT_POINT\n                val res = withContext(Dispatchers.IO) {\n                    JSONObject(\n                        httpGet(\n                            \"https://router.project-osrm.org/route/v1/driving/\" +\n                                \"${from.longitude},${from.latitude};${dest.longitude},${dest.latitude}?overview=full&geometries=geojson\"\n                        )\n                    ).getJSONArray(\"routes\").getJSONObject(0)\n                }\n                val coords = res.getJSONObject(\"geometry\").getJSONArray(\"coordinates\")\n                val pts = ArrayList<GeoPoint>()\n                for (i in 0 until coords.length()) {\n                    val c = coords.getJSONArray(i)\n                    pts.add(GeoPoint(c.getDouble(1), c.getDouble(0)))\n                }\n                route = pts\n                routeInfo = \"${(res.getDouble(\"distance\") / 1000).roundToInt()} km  •  ${(res.getDouble(\"duration\") / 60).roundToInt()} dk\"\n                mapView.controller.animateTo(dest)\n            } catch (e: Exception) { act.toast(t(\"error\")) }\n        }\n    }\n\n", "    fun cleanDestination(raw: String): String {\n        return raw.trim()\n            .replace(Regex(\"(?i)^(?:rasaser\\\\s+)?(?:beni\\\\s+)?(?:navigasyon\\\\s+|rota\\\\s+|hedef\\\\s+|navigate to\\\\s+|go to\\\\s+|koordinat(?:lar)?\\\\s*[:;]?\\\\s*)\"), \"\")\n            .replace(Regex(\"(?i)(?:['’]?[ae]\\\\s+git|\\\\s+(?:git|götür|götürür müsün|rotasını başlat|rota oluştur|navigasyonu başlat|yol tarifi))$\"), \"\")\n            .replace(Regex(\"(?i)[’\\u0027](?:a|e|ya|ye)$\"), \"\")\n            .trim()\n    }\n    fun parseDestinationCoordinates(raw: String): GeoPoint? {\n        val normalized = raw.lowercase(Locale.ROOT).replace(Regex(\"(?<=\\\\d\\\\.\\\\d{1,12}),(?=\\\\d)\"), \" \")\n            .replace(Regex(\"\\\\s*(?:virgül|nokta|point|comma)\\\\s*\"), \".\")\n            .replace(Regex(\"(?<=\\\\d),(?=\\\\d)\"), \".\")\n            .replace(Regex(\"\\\\b(?:enlem|boylam|latitude|longitude|ve|and)\\\\b\"), \" \")\n        val values = Regex(\"[-+]?\\\\d+(?:\\\\.\\\\d+)?\").findAll(normalized).mapNotNull { it.value.toDoubleOrNull() }.toList()\n        if(values.size != 2 || !normalized.matches(Regex(\"[\\\\s,;:°()\\\\-+0-9.]+\"))) return null\n        val lat=values[0]\n        val lon=values[1]\n        return if(lat in -90.0..90.0 && lon in -180.0..180.0) GeoPoint(lat,lon) else null\n    }\n    fun runSearch(q: String) {\n        val cleaned=cleanDestination(q)\n        if(cleaned.isBlank()) return\n        searchJob?.cancel()\n        query=cleaned\n        routePending=true\n        routeInfo=\"Hedef aranıyor…\"\n        searchJob=scope.launch {\n            try {\n                val direct=parseDestinationCoordinates(cleaned)\n                val dest=direct ?: withContext(Dispatchers.IO) {\n                    val resolved=runCatching {\n                        val arr=JSONArray(httpGet(\"https://nominatim.openstreetmap.org/search?q=${URLEncoder.encode(cleaned,\"UTF-8\")}&format=json&limit=1&accept-language=${URLEncoder.encode(lang,\"UTF-8\")}\"))\n                        if(arr.length()==0) null else arr.getJSONObject(0).let { GeoPoint(it.getDouble(\"lat\"),it.getDouble(\"lon\")) }\n                    }.getOrNull()\n                    resolved ?: runCatching {\n                        @Suppress(\"DEPRECATION\")\n                        Geocoder(act,Locale.forLanguageTag(lang)).getFromLocationName(cleaned,1)?.firstOrNull()?.let { GeoPoint(it.latitude,it.longitude) }\n                    }.getOrNull()\n                }\n                if(dest==null) { routePending=false; routeInfo=\"Hedef bulunamadı\"; act.toast(t(\"notfound\")); return@launch }\n                destination=dest\n                destinationLabel=cleaned\n                route=emptyList()\n                routeInfo=\"GPS bekleniyor\"\n                drivingMode=true\n                navSel=\"route\"\n                mapView.controller.setZoom(17.0)\n                loc?.let { mapView.controller.setCenter(it) }\n                routeRevision++\n            } catch(e: kotlinx.coroutines.CancellationException) { throw e }\n            catch(_: Exception) { routePending=false; act.toast(t(\"error\")) }\n        }\n    }\n\n    val gpsReady = hasLoc && loc != null && lastFixAt > 0L && SystemClock.elapsedRealtime()-lastFixAt <= 20000L\n    LaunchedEffect(destination, routeRevision, gpsReady, mediaNetworkEpoch) {\n        val dest=destination ?: return@LaunchedEffect\n        if(!gpsReady) { if(route.isEmpty()) routeInfo=\"GPS bekleniyor\"; return@LaunchedEffect }\n        if(route.isNotEmpty() && !routePending) return@LaunchedEffect\n        val from=loc ?: return@LaunchedEffect\n        routePending=true\n        routeInfo=\"Rota hazırlanıyor\"\n        try {\n            val res=withContext(Dispatchers.IO) {\n                val request=\"${from.longitude},${from.latitude};${dest.longitude},${dest.latitude}?overview=full&geometries=geojson\"\n                val primary=runCatching { JSONObject(httpGet(\"https://router.project-osrm.org/route/v1/driving/\"+request)).getJSONArray(\"routes\").getJSONObject(0) }.getOrNull()\n                primary ?: JSONObject(httpGet(\"https://routing.openstreetmap.de/routed-car/route/v1/driving/\"+request)).getJSONArray(\"routes\").getJSONObject(0)\n            }\n            val coords=res.getJSONObject(\"geometry\").getJSONArray(\"coordinates\")\n            val pts=List(coords.length()) { i -> coords.getJSONArray(i).let { GeoPoint(it.getDouble(1),it.getDouble(0)) } }\n            if(pts.isEmpty()) throw IllegalStateException(\"Empty route\")\n            routeMetres=res.getDouble(\"distance\")\n            routeSeconds=res.getDouble(\"duration\")\n            route=pts\n            routeInfo=\"${(routeMetres/1000).roundToInt()} km  •  ${(routeSeconds/60).roundToInt()} dk\"\n            drivingMode=true\n            navSel=\"route\"\n            mapView.controller.setZoom(17.0)\n            loc?.let { mapView.controller.setCenter(it) }\n            mapView.invalidate()\n            routePending=false\n        } catch(e: kotlinx.coroutines.CancellationException) { throw e }\n        catch(_: Exception) { routePending=false; routeInfo=\"Rota alınamadı · 🚗 tekrar dene\"; act.toast(t(\"error\")) }\n    }\n\n", "voice coordinate and automatic route from GPS")
s = replace(s, "        if (text != null) { query = text; runSearch(text) }", "        if (!text.isNullOrBlank()) runSearch(text)", "voice auto start")
s = replace(s, "            overlayManager.tilesOverlay.setColorFilter(TilesOverlay.INVERT_COLORS) // koyu harita", "            setUseDataConnection(true)\n            overlayManager.tilesOverlay.setLoadingBackgroundColor(android.graphics.Color.rgb(40,45,50))\n            overlayManager.tilesOverlay.setLoadingLineColor(android.graphics.Color.rgb(55,60,65))", "visible map tiles")
s = replace(s, "            userAgentValue = packageName\n            osmdroidBasePath = File(cacheDir, \"osmdroid\")\n            osmdroidTileCache = File(cacheDir, \"osmdroid/tiles\")", "            load(this@MainActivity, getSharedPreferences(\"osm_config\", Context.MODE_PRIVATE))\n            userAgentValue = \"RaSaSeR-CarLauncher/1.3.5 (https://github.com/okiminsozu-droid/RASASER-FREE)\"\n            osmdroidBasePath = File(filesDir, \"osmdroid\").apply { mkdirs() }\n            osmdroidTileCache = File(filesDir, \"osmdroid/tiles\").apply { mkdirs() }", "persistent map tiles and identifiable user agent")
s = replace(s, "        loc?.let { p -> mapView.overlays.add(Marker(mapView).apply { position = p; title = \"RaSaSeR\" }) }", "        if(!drivingMode) loc?.let { p -> mapView.overlays.add(Marker(mapView).apply { position = p; title = \"RaSaSeR\" }) }\n        destination?.let { p -> mapView.overlays.add(Marker(mapView).apply { position=p; title=destinationLabel }) }", "destination marker and no duplicate car marker")
s = replace(s, "    LaunchedEffect(route, loc) {", "    LaunchedEffect(route, loc, destination, drivingMode) {", "refresh map overlays")
s = replace(s, "                                loc?.let { mapView.controller.setCenter(it) }\n                            }\n                            Spacer(Modifier.width(6.dp))\n                            MapBtn(\"G\")", "                                loc?.let { mapView.controller.setCenter(it) }\n                                if(destination!=null && route.isEmpty()) { routePending=true; routeRevision++ }\n                            }\n                            Spacer(Modifier.width(6.dp))\n                            MapBtn(\"G\")", "drive button recenter and route retry")
s = replace(s, "                            T(\"🔍\", 16)\n                            Box(Modifier.weight(1f)", "                            Box(Modifier.clickable { runSearch(query) }) { T(\"🔍\", 16) }\n                            Box(Modifier.weight(1f)", "search button")
s = replace(s, "                        Column(Modifier.align(Alignment.CenterStart).padding(10.dp)) {\n                            MapBtn(\"+\") { mapView.controller.zoomIn() }\n                            Spacer(Modifier.height(6.dp))\n                            MapBtn(\"−\") { mapView.controller.zoomOut() }\n                            Spacer(Modifier.height(6.dp))\n                            MapBtn(\"◎\") { loc?.let { mapView.controller.animateTo(it) } }\n                        }", "                        Row(Modifier.align(Alignment.BottomStart).padding(start=8.dp,bottom=26.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) {\n                            MapBtn(\"+\") { mapView.controller.zoomIn() }\n                            MapBtn(\"−\") { mapView.controller.zoomOut() }\n                            MapBtn(\"◎\") { drivingMode=true; loc?.let { mapView.controller.setCenter(it) } }\n                        }", "avoid search zoom overlap")
s = replace(s, "                            Modifier.align(Alignment.TopStart).padding(10.dp).fillMaxWidth(0.62f).height(44.dp)", "                            Modifier.align(Alignment.TopStart).padding(8.dp).fillMaxWidth(0.55f).height(40.dp)", "compact map search")
s = replace(s, "                        if (drivingMode && loc != null) {", "                        if (drivingMode && gpsReady) {", "show car on valid GPS")
s = replace(s, "    c.connectTimeout = 8000\n    c.readTimeout = 8000\n    return c.inputStream.bufferedReader().use { it.readText() }", "    c.connectTimeout = 12000\n    c.readTimeout = 20000\n    return try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }", "route network resource cleanup")
s = replace(s, "    var drivingMode by remember { mutableStateOf(true) }", "    var drivingMode by remember { mutableStateOf(true) }\n    var drive3D by remember { mutableStateOf(true) }\n    var drive3DReady by remember { mutableStateOf(false) }\n    var driveHeading by remember { mutableFloatStateOf(0f) }\n    var driveZoom by remember { mutableDoubleStateOf(17.0) }", "default 3D driving state")
s = replace(s, "                        mapView.mapOrientation = -p0.bearing", "                        { driveHeading = p0.bearing; mapView.mapOrientation = -p0.bearing }", "sync 3D bearing")
s = replace(s, "            controller.setZoom(15.0)", "            controller.setZoom(17.0)", "startup driving zoom")
s = replace(s, "                        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())", "                        DriveMap3D(act, drive3D && drivingMode, loc, DEFAULT_POINT, destination, route, driveHeading, driveZoom, mediaNetworkEpoch, { drive3DReady=it }) {\n                            AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())\n                        }", "render actual 3D map")
s = replace(s, "                            MapBtn(\"+\") { mapView.controller.zoomIn() }", "                            MapBtn(\"+\") { driveZoom=(driveZoom+1.0).coerceAtMost(20.0); mapView.controller.setZoom(driveZoom) }", "3D zoom in")
s = replace(s, "                            MapBtn(\"−\") { mapView.controller.zoomOut() }", "                            MapBtn(\"−\") { driveZoom=(driveZoom-1.0).coerceAtLeast(3.0); mapView.controller.setZoom(driveZoom) }", "3D zoom out")
s = replace(s, "                            MapBtn(\"◎\") { drivingMode=true; loc?.let { mapView.controller.setCenter(it) } }", "                            MapBtn(\"◎\") { drivingMode=true; driveZoom=17.0; mapView.controller.setZoom(17.0); loc?.let { mapView.controller.setCenter(it) } }\n                            MapBtn(if(drive3DReady) \"3D\" else \"2D\") { drive3D=!drive3D }", "recenter and fallback toggle")
s = replace(s, "                                drivingMode = true\n                                mapView.controller.setZoom(17.0)", "                                drivingMode = true\n                                drive3D = true\n                                driveZoom = 17.0\n                                mapView.controller.setZoom(17.0)", "car button re-enable 3D")
s = replace(s, "                        navSel = \"route\"\n                        drivingMode = true\n                        mapView.controller.setZoom(17.0)", "                        navSel = \"route\"\n                        drivingMode = true\n                        drive3D = true\n                        driveZoom = 17.0\n                        mapView.controller.setZoom(17.0)", "route menu re-enable 3D")
s = replace(s, "                navSel=\"route\"\n                mapView.controller.setZoom(17.0)", "                navSel=\"route\"\n                drive3D=true\n                driveZoom=17.0\n                mapView.controller.setZoom(17.0)", "voice target starts 3D")
s = replace(s, "            navSel=\"route\"\n            mapView.controller.setZoom(17.0)", "            navSel=\"route\"\n            drive3D=true\n            driveZoom=17.0\n            mapView.controller.setZoom(17.0)", "route starts 3D")
s = replace(s, "    val player = remember { MediaPlayer() }", "    val player = remember { RadioStreamPlayer(act.applicationContext) }", "radio Media3 engine")
s = replace(s, "    var drive3D by remember { mutableStateOf(true) }", "    var drive3D by remember { mutableStateOf(canStartDrive3D(act)) }", "head unit compatible default")
s = replace(s, "    var drive3DReady by remember { mutableStateOf(false) }", "    var drive3DReady by remember { mutableStateOf(false) }\n    var gpsRequestEpoch by remember { mutableIntStateOf(0) }\n    val native3DSupported = remember { canStartDrive3D(act) }", "GPS refresh and graphics capability")
s = replace(s, "    DisposableEffect(hasLoc) {", "    DisposableEffect(hasLoc, gpsRequestEpoch) {", "restart GPS request on demand")
s = replace(s, "    LaunchedEffect(radioWanted, radioAttempt) {\n        if (radioWanted) {\n            delay(25000L)\n            if (!playing && radioRetry < 6) { radioRetry++; playStation(stationIndex) }\n            else if (!playing) radioWanted = false\n        }\n    }", "    LaunchedEffect(radioWanted, radioAttempt, playing) {\n        if (radioWanted && !playing) {\n            delay(18000L)\n            if (!playing && radioRetry < 2) { radioRetry++; playStation(stationIndex) }\n            else if (!playing) { radioWanted = false; runCatching { player.reset() }; act.toast(\"Radyo bağlanamadı · Tekrar dene\") }\n        }\n    }", "bounded radio connection attempts")
s = replace(s, "MapBtn(\"◎\") { drivingMode=true; driveZoom=17.0; mapView.controller.setZoom(17.0); loc?.let { mapView.controller.setCenter(it) } }", "MapBtn(\"◎\") { drivingMode=true; driveZoom=17.0; mapView.controller.setZoom(17.0); gpsRequestEpoch++; hasLoc=locationAllowed(); if(!hasLoc) act.tryStart(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) else if(loc==null) act.toast(\"GPS konumu aranıyor\"); loc?.let { mapView.controller.setCenter(it) } }", "GPS locate button")
s = replace(s, "MapBtn(if(drive3DReady) \"3D\" else \"2D\") { drive3D=!drive3D }", "MapBtn(if(drive3DReady) \"3D\" else \"2D\") { if(native3DSupported) drive3D=!drive3D else act.toast(\"Bu cihazda uyumlu 2D sürüş modu kullanılıyor\") }", "guard 3D button")
s = replace(s, "drive3D = true\n                                driveZoom", "drive3D = native3DSupported\n                                driveZoom", "guard car button")
s = replace(s, "drive3D = true\n                        driveZoom", "drive3D = native3DSupported\n                        driveZoom", "guard route menu")
s = replace(s, "drive3D=true\n                driveZoom", "drive3D=native3DSupported\n                driveZoom", "guard voice target")
s = replace(s, "drive3D=true\n            driveZoom", "drive3D=native3DSupported\n            driveZoom", "guard route result")
s = replace(s, "DriveMap3D(act, drive3D && drivingMode, loc, DEFAULT_POINT, destination, route, driveHeading, driveZoom, mediaNetworkEpoch, { drive3DReady=it })", "DriveMap3D(act, drive3D && drivingMode, loc, DEFAULT_POINT, destination, route, driveHeading, driveZoom, mediaNetworkEpoch, gpsReady, { drive3DReady=it })", "use valid GPS for map-bound arrow")
s = replace(s, "                        if (drivingMode && gpsReady) {", "                        if (drivingMode && gpsReady && !drive3DReady) {", "retain old arrow only in 2D fallback")
s = replace(s, "    var radioSearch by remember { mutableStateOf(\"\") }", "    var radioSearch by remember { mutableStateOf(\"\") }\n    var radioOnlyNew by remember { mutableStateOf(false) }\n    var radioFreshKeys by remember { mutableStateOf(newMediaKeys(act.applicationContext,\"radio\")) }", "radio new filter state")
s = replace(s, "    var radioLoading by remember { mutableStateOf(false) }", "    var radioLoading by remember { mutableStateOf(false) }\n    var radioStatus by remember { mutableStateOf(\"\") }", "radio playback status")
s = replace(s, "                                    CarUiIcon(\"radio\", accent, Modifier.size(38.dp))", "                                    Box(Modifier.clickable { radioOnlyFavorites=false; radioOnlyNew=false; radioGroup=\"Tümü\"; radioSearch=\"\"; radioSearchOpen=true }) { CarUiIcon(\"radio\", accent, Modifier.size(38.dp)) }", "radio icon action")
s = replace(s, "                                    CountryMenu(lang, radioCountry, accent) { radioCountry = it }\n                                    Row(verticalAlignment = Alignment.CenterVertically) {\n                                        T(t(\"radio\"), 16, bold = true, maxLines = 1)\n                                        Text(\"  🔎\", color=accent, modifier=Modifier.clickable { radioSearchOpen=true })\n                                    }\n                                    T(if (radioLoading) t(\"loading\")\n                                      else stations.getOrNull(stationIndex)?.title ?: t(\"noStations\"),", "                                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically) {\n                                        item { CountryMenu(lang,radioCountry,accent) { radioCountry=it; radioOnlyFavorites=false; radioOnlyNew=false; radioSearchOpen=true } }\n                                        item { MediaAction(\"★\",accent) { radioOnlyFavorites=true; radioOnlyNew=false; radioGroup=\"Tümü\"; radioSearch=\"\"; radioSearchOpen=true } }\n                                        item { MediaAction(\"✦\",accent) { radioOnlyNew=true; radioOnlyFavorites=false; radioGroup=\"Tümü\"; radioSearch=\"\"; radioSearchOpen=true } }\n                                    }\n                                    Row(verticalAlignment=Alignment.CenterVertically) { T(t(\"radio\"),14,bold=true,maxLines=1,modifier=Modifier.weight(1f).clickable { radioOnlyFavorites=false; radioOnlyNew=false; radioSearchOpen=true }); Text(\"🔎\",color=accent,modifier=Modifier.clickable { radioSearchOpen=true }) }\n                                    T(if(radioStatus.isNotBlank()) radioStatus else stations.getOrNull(stationIndex)?.title ?: if(radioLoading) t(\"loading\") else t(\"noStations\"),", "dashboard radio countries favorites new actions")
s = replace(s, "                    Text(\"Dünya Radyoları\",color=accent,modifier=Modifier.weight(1f))\n                    CountryMenu(lang, radioCountry, accent) { radioCountry=it; radioOnlyFavorites=false }\n                    TextButton(onClick={radioOnlyFavorites=!radioOnlyFavorites}) { Text(if(radioOnlyFavorites) \"★ Favoriler\" else \"☆ Favoriler\",color=accent) }\n                    TextButton(onClick={radioReload++}) { Text(\"⟳\",color=accent) }", "                    Text(\"📻 Radyolar\",color=accent)\n                    androidx.compose.foundation.lazy.LazyRow(Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.CenterVertically) {\n                        item { CountryMenu(lang,radioCountry,accent) { radioCountry=it; radioOnlyFavorites=false; radioOnlyNew=false } }\n                        item { MediaAction(\"🌍 Dünya\",accent,radioCountry==\"XX\" && !radioOnlyFavorites && !radioOnlyNew) { radioCountry=\"XX\"; radioOnlyFavorites=false; radioOnlyNew=false } }\n                        item { MediaAction(\"🇹🇷 Türkiye\",accent,radioCountry==\"TR\" && !radioOnlyFavorites && !radioOnlyNew) { radioCountry=\"TR\"; radioOnlyFavorites=false; radioOnlyNew=false } }\n                        item { MediaAction(\"★ Favoriler\",accent,radioOnlyFavorites) { radioOnlyFavorites=!radioOnlyFavorites; radioOnlyNew=false } }\n                        item { MediaAction(\"✦ Yeniler\",accent,radioOnlyNew) { radioOnlyNew=!radioOnlyNew; radioOnlyFavorites=false } }\n                        item { MediaAction(\"⟳\",accent) { radioReload++ } }\n                    }", "radio window quick menu")
s = replace(s, "remember(stations, favoriteRadios, radioSearch, radioOnlyFavorites, radioGroup)", "remember(stations, favoriteRadios, radioSearch, radioOnlyFavorites, radioOnlyNew, radioFreshKeys, radioGroup)", "radio filter state")
s = replace(s, "&& (radioGroup==\"Tümü\" || radioGroup in mediaGroups(it.title,it.tags))", "&& (!radioOnlyNew || it.mediaKey() in radioFreshKeys) && (radioGroup==\"Tümü\" || radioGroup in mediaGroups(it.title,it.tags))", "radio new filter")
s = replace(s, "                LazyColumn(Modifier.fillMaxWidth().weight(1f)) {\n                    items(filteredRadio,key={it.url})", "                LazyColumn(Modifier.fillMaxWidth().weight(1f)) {\n                    if(filteredRadio.isEmpty()) item { Text(if(radioLoading) \"Radyolar yükleniyor…\" else if(radioOnlyNew) \"Henüz yeni radyo yok\" else if(radioOnlyFavorites) \"☆ ile favori ekleyin\" else \"İstasyon bulunamadı · ⟳\",color=accent,modifier=Modifier.padding(12.dp)) }\n                    items(filteredRadio,key={it.url})", "radio list empty guidance")
s = replace(s, ".background(Color(0xFF28241E),RoundedCornerShape(22.dp)),verticalAlignment=Alignment.CenterVertically) {\n                            Text(station.title,color=accent,", ".background(mediaRowColor(station.title,station.tags),RoundedCornerShape(22.dp)),verticalAlignment=Alignment.CenterVertically) {\n                            Text((if(station.mediaKey() in radioFreshKeys) \"✦ \" else \"\")+station.title,color=Color.White,", "radio category colors")
s = replace(s, "        radioLoading = false\n    }\n\n    val clock", "        radioFreshKeys=newMediaKeys(act.applicationContext,\"radio\")\n        radioLoading = false\n    }\n\n    val clock", "refresh new station markers")
s = replace(s, "            player.reset()\n            prepared = false\n            playing = false\n            stationIndex = index\n            player.setDataSource(station.url)", "            prepared = false\n            playing = false\n            player.reset()\n            stationIndex = index\n            radioStatus=\"Bağlanıyor…\"\n            val alternate=station.backupUrl.takeIf { (it.startsWith(\"http://\") || it.startsWith(\"https://\")) && it!=station.url }\n            val source=if(radioRetry%2==1 && alternate!=null) alternate else station.url\n            player.setDataSource(source,radioRetry>=2 && !source.contains(\".m3u8\",true))\n            player.setOnBufferingListener { waiting -> if(radioWanted && prepared) { playing=!waiting; radioStatus=if(waiting) \"Yeniden bağlanıyor…\" else \"\" } }", "radio alternative source and buffer tracking")
s = replace(s, "it.start(); prepared = true; playing = true; radioRetry = 0;", "it.start(); prepared = true; playing = true; radioStatus=\"\";", "radio successful connect")
s = replace(s, "                playing = false; prepared = false\n                runCatching { player.reset() }\n                true", "                playing = false; prepared = false; radioStatus=\"Bağlantı kesildi · Tekrar deneniyor\"\n                runCatching { player.reset() }\n                true", "radio error status")
s = replace(s, "if (radioWanted) { radioWanted = false; runCatching { player.reset() }; playing = false; prepared = false }", "if (radioWanted) { radioWanted = false; radioStatus=\"\"; runCatching { player.reset() }; playing = false; prepared = false }", "user stop clears status")
s = replace(s, "            delay(18000L)\n            if (!playing && radioRetry < 2) { radioRetry++; playStation(stationIndex) }\n            else if (!playing) { radioWanted = false; runCatching { player.reset() }; act.toast(\"Radyo bağlanamadı · Tekrar dene\") }", "            delay(14000L)\n            if (!playing && radioRetry < 3) { radioRetry++; playStation(stationIndex) }\n            else if (!playing) { prepared=false; runCatching { player.reset() }; radioStatus=\"Yayın açılamadı · ▶ tekrar dene\" }", "radio reconnect limited")
s = replace(s, "    fun nextStation(step: Int) {", "    LaunchedEffect(mediaNetworkEpoch) { if(mediaNetworkEpoch>0 && radioWanted && !playing && stations.isNotEmpty()) { radioRetry=0; playStation(stationIndex) } }\n\n    fun nextStation(step: Int) {", "radio reconnect on internet restoration")
s = replace(s, "    var routePending by remember { mutableStateOf(false) }", "    var routePending by remember { mutableStateOf(false) }\n    var autoRouteRetry by remember { mutableIntStateOf(0) }", "route retry state")
s = replace(s, "        searchJob?.cancel()\n        query=cleaned", "        searchJob?.cancel()\n        autoRouteRetry=0\n        query=cleaned", "reset route retries")
s = replace(s, "    val speech = rememberLauncherForActivityResult", "    LaunchedEffect(destination,routeInfo,gpsReady) {\n        if(destination!=null && gpsReady && route.isEmpty() && routeInfo.startsWith(\"Rota alınamadı\") && autoRouteRetry<2) {\n            delay(2500L*(autoRouteRetry+1)); autoRouteRetry++; routePending=true; routeRevision++\n        }\n    }\n\n    val speech = rememberLauncherForActivityResult", "automatic route retry")
s = replace(s, "        if (radioWanted) { radioWanted = false; radioStatus=\"\";", "        if(radioWanted && radioRetry>=3 && !playing) { radioRetry=0; playStation(stationIndex); return }\n        if (radioWanted) { radioWanted = false; radioStatus=\"\";", "retry failed station on play")
s = replace(s, "        super.onCreate(savedInstanceState)\n        Configuration.getInstance().apply {", "        super.onCreate(savedInstanceState)\n        StartupHealth.install(applicationContext)\n        Configuration.getInstance().apply {", "install crash diagnostics")
s = replace(s, "    val scope = rememberCoroutineScope()", "    val scope = rememberCoroutineScope()\n    val conservativeStartup = remember { StartupHealth.conservative(act) }\n    var dashboardStarted by remember { mutableStateOf(false) }\n    LaunchedEffect(Unit) { delay(1800L); dashboardStarted=true; delay(18000L); StartupHealth.stable(act) }", "stagger heavy startup")
s = replace(s, "    var drive3D by remember { mutableStateOf(canStartDrive3D(act)) }", "    var drive3D by remember { mutableStateOf(false) }", "initial 2D map")
s = replace(s, "    val native3DSupported = remember { canStartDrive3D(act) }", "    val native3DSupported = remember { canStartDrive3D(act) }\n    LaunchedEffect(dashboardStarted) { if(dashboardStarted && native3DSupported) drive3D=true }", "defer supported 3D")
s = replace(s, "    DisposableEffect(Unit) {\n        var engine: android.speech.tts.TextToSpeech? = null", "    DisposableEffect(dashboardStarted) {\n        var engine: android.speech.tts.TextToSpeech? = null", "defer welcome voice")
s = replace(s, "        engine = android.speech.tts.TextToSpeech(act.applicationContext) { status ->", "        if(dashboardStarted) engine = runCatching { android.speech.tts.TextToSpeech(act.applicationContext) { status ->", "guard optional speech")
s = replace(s, "                engine?.language = java.util.Locale(\"tr\", \"TR\")\n                engine?.speak(\"Hoş geldiniz. Allah’ın rahmeti üzerinize olsun.\", android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, \"welcome\")\n            }\n        }\n        onDispose { engine?.stop(); engine?.shutdown() }", "                runCatching { engine?.language = java.util.Locale(\"tr\", \"TR\"); engine?.speak(\"Hoş geldiniz. Allah’ın rahmeti üzerinize olsun.\", android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, \"welcome\") }\n            }\n        } }.getOrNull()\n        onDispose { runCatching { engine?.stop(); engine?.shutdown() } }", "safe TTS lifecycle")
s = replace(s, "    LaunchedEffect(mediaNetworkEpoch, radioReload) {\n        if(mediaNetworkEpoch > 0 || radioReload > 0) {\n            kotlinx.coroutines.coroutineScope {\n                launch(Dispatchers.IO) { fetchWorldRadio(\"XX\",act.applicationContext) }\n                launch(Dispatchers.IO) { loadInternetTV(\"XX\",act.applicationContext) }\n            }\n            worldDirectoryRevision++\n        }\n    }", "    LaunchedEffect(mediaNetworkEpoch, radioReload, dashboardStarted) {\n        if(dashboardStarted && (mediaNetworkEpoch > 0 || radioReload > 0)) {\n            if(!conservativeStartup) {\n                withContext(Dispatchers.IO) { fetchWorldRadio(\"XX\",act.applicationContext) }\n                withContext(Dispatchers.IO) { loadInternetTV(\"XX\",act.applicationContext) }\n            }\n            worldDirectoryRevision++\n        }\n    }", "avoid parallel worldwide memory spikes")
s = replace(s, "    LaunchedEffect(radioCountry, radioReload, worldDirectoryRevision) {", "    LaunchedEffect(radioCountry, radioReload, worldDirectoryRevision, dashboardStarted) {\n        if(!dashboardStarted) return@LaunchedEffect", "delay initial radio load")
s = replace(s, "        val fresh = withContext(Dispatchers.IO) { fetchWorldRadio(radioCountry,act.applicationContext) }", "        val fresh = withContext(Dispatchers.IO) { fetchWorldRadio(radioCountry,act.applicationContext,preferWorldCache=!conservativeStartup) }", "refresh country directly in compatible mode")
s = replace(s, "modifier.padding(3.dp).clip(RoundedCornerShape(22.dp)).background(Panel)\n            .border(1.5.dp, Brush.verticalGradient(listOf(accent, GoldDeep)), RoundedCornerShape(22.dp)),", "modifier.padding(3.dp).clip(RoundedCornerShape(22.dp)).dashboardDepth(accent)\n            .border(1.dp, Brush.verticalGradient(listOf(accent.copy(alpha=.85f), GoldDeep)), RoundedCornerShape(22.dp)),", "all cards embossed")
s = replace(s, ".background(if (selected) accent.copy(alpha = 0.25f) else Color.Transparent)", " .dashboardDepth(accent,20f,selected)", "navigation raised buttons")
s = replace(s, "Modifier.size(40.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xEE101010))", "Modifier.size(40.dp).clip(RoundedCornerShape(22.dp)).dashboardDepth(Gold,22f)", "map controls raised")
s = replace(s, "Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFF1E1A10))", "Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).dashboardDepth(tint,18f)", "shortcut tile raised")
s = replace(s, "Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(tint)", "Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(Brush.verticalGradient(listOf(tint.copy(alpha=.85f),tint,Color(0xFF15120D))))", "shortcut icon depth")
s = replace(s, "Modifier.padding(horizontal = 3.dp).clip(RoundedCornerShape(8.dp))", "Modifier.padding(horizontal = 3.dp).clip(RoundedCornerShape(8.dp)).dashboardDepth(accent,8f,lang==code)", "flag buttons raised")
s = replace(s, "Text(\"RaSaSeR\", color = accent, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic)", "Text(\"RaSaSeR\", color = accent, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic, modifier=Modifier.pointerInput(Unit) { detectTapGestures(onLongPress={ StartupHealth.report(act) }) })", "local diagnostics from logo")

# V4.1: keep original archive, preferences, navigation and handlers untouched.
# The dashboard is always embossed; native GL starts only by explicit map action.
s = replace(s, "    LaunchedEffect(dashboardStarted) { if(dashboardStarted && native3DSupported) drive3D=true }", "    // Native 3D is opt-in after the stable 2D dashboard appears.", "avoid automatic native GL startup")
s = replace(s, "val resume = radioFirstLoad && savedUrl != null", "val resume = radioFirstLoad && savedUrl != null && !conservativeStartup", "avoid saved stream auto-start in recovery")
s = replace(s, "    LaunchedEffect(Unit) { delay(1800L); dashboardStarted=true; delay(18000L); StartupHealth.stable(act) }", "    LaunchedEffect(Unit) { delay(2500L); dashboardStarted=true; delay(18000L); StartupHealth.stable(act) }", "allow first frame before media startup")
s = replace(s, "        if(dashboardStarted) engine = runCatching", "        if(dashboardStarted && !StartupHealth.recovery) engine = runCatching", "skip greeting only after interrupted startup")
# Every circular transport control retains its original click handler and size.
s = s.replace(".clip(CircleShape)", ".clip(CircleShape).dashboardDepth(accent,50f)")
# Preserve category colors and make radio list tiles embossed.
s = s.replace(".background(mediaRowColor(station.title,station.tags),RoundedCornerShape(22.dp))", ".clip(RoundedCornerShape(22.dp)).dashboardDepth(mediaRowColor(station.title,station.tags),22f)")

# V4.2: network-aware recovery, safe cache use and narrow layout change.
s = replace(s, "    val mediaNetworkEpoch = rememberMediaNetworkEpoch()", "    val carNetwork = rememberCarNetwork()\n    val mediaNetworkEpoch = carNetwork.epoch\n    val internetAvailable = carNetwork.online", "single observable network status")
s = replace(s, "    LaunchedEffect(mediaNetworkEpoch) {\n        mapView.setUseDataConnection(true)\n        mapView.invalidate()\n    }", "    LaunchedEffect(internetAvailable, mediaNetworkEpoch) {\n        runCatching { mapView.setUseDataConnection(internetAvailable); mapView.invalidate() }\n    }\n    DisposableEffect(mapView) {\n        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->\n            when(event) {\n                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> runCatching { mapView.onResume(); mapView.invalidate(); gpsRequestEpoch++ }\n                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> runCatching { mapView.onPause() }\n                else -> Unit\n            }\n        }\n        act.lifecycle.addObserver(observer)\n        onDispose { act.lifecycle.removeObserver(observer) }\n    }\n    LaunchedEffect(hasLoc) {\n        while(hasLoc) {\n            delay(30000L)\n            if(act.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) && (lastFixAt==0L || SystemClock.elapsedRealtime()-lastFixAt>30000L)) gpsRequestEpoch++\n        }\n    }", "map online/offline and resume GPS")
s = replace(s, "                val timestamp = SystemClock.elapsedRealtime()\n                if (p0.provider", "                val timestamp = SystemClock.elapsedRealtime()\n                if(!p0.latitude.isFinite() || !p0.longitude.isFinite() || p0.latitude !in -90.0..90.0 || p0.longitude !in -180.0..180.0) return\n                if(SystemClock.elapsedRealtimeNanos()-p0.elapsedRealtimeNanos !in 0L..30000000000L) return\n                if (p0.provider", "reject invalid or stale GPS")
s = replace(s, "    LaunchedEffect(destination, routeRevision, gpsReady, mediaNetworkEpoch) {", "    LaunchedEffect(destination, routeRevision, gpsReady, mediaNetworkEpoch, internetAvailable) {", "route reconnect")
s = replace(s, "        if(route.isNotEmpty() && !routePending) return@LaunchedEffect\n        val from=loc ?: return@LaunchedEffect", "        if(route.isNotEmpty() && !routePending) return@LaunchedEffect\n        if(!internetAvailable) { routePending=true; if(route.isEmpty()) routeInfo=\"İnternet bekleniyor\"; return@LaunchedEffect }\n        val from=loc ?: return@LaunchedEffect", "wait for internet without discarding route")
s = replace(s, "    LaunchedEffect(destination,routeInfo,gpsReady) {", "    LaunchedEffect(destination,routeInfo,gpsReady,internetAvailable) {", "gate route retry")
s = replace(s, "if(destination!=null && gpsReady && route.isEmpty() && routeInfo.startsWith(\"Rota alınamadı\")", "if(internetAvailable && destination!=null && gpsReady && route.isEmpty() && routeInfo.startsWith(\"Rota alınamadı\")", "no offline route retries")
s = replace(s, "    LaunchedEffect(hasLoc) {\n        while (hasLoc) {", "    LaunchedEffect(hasLoc, internetAvailable) {\n        while (hasLoc && internetAvailable) {", "camera feed only online")
s = replace(s, "            if (point != null) cameras = withContext(Dispatchers.IO) {\n                try { queryOSMSpeedCameras(point.latitude, point.longitude) }\n                catch (_: Exception) { emptyList() }\n            }", "            if (point != null) {\n                val fresh = withContext(Dispatchers.IO) {\n                    try { queryOSMSpeedCameras(point.latitude, point.longitude) }\n                    catch(e: kotlinx.coroutines.CancellationException) { throw e }\n                    catch (_: Exception) { null }\n                }\n                if(fresh!=null) cameras=fresh\n            }", "keep last successful camera feed")
s = replace(s, "        radioWanted = true\n        radioAttempt++", "        radioWanted = true\n        if(!internetAvailable) { radioStatus=\"İnternet bekleniyor\"; stationIndex=index; return }\n        radioAttempt++", "radio wait offline")
s = replace(s, "    LaunchedEffect(radioWanted, radioAttempt, playing) {\n        if (radioWanted && !playing) {\n            delay(14000L)", "    LaunchedEffect(radioWanted, radioAttempt, playing, internetAvailable) {\n        if (radioWanted && !playing && internetAvailable) {\n            delay(14000L + radioRetry*5000L)", "radio backoff")
s = replace(s, "    LaunchedEffect(mediaNetworkEpoch) { if(mediaNetworkEpoch>0 && radioWanted && !playing && stations.isNotEmpty()) { radioRetry=0; playStation(stationIndex) } }", "    LaunchedEffect(mediaNetworkEpoch,internetAvailable) {\n        if(!internetAvailable && radioWanted) { runCatching { player.reset() }; playing=false; prepared=false; radioStatus=\"İnternet bekleniyor\" }\n        else if(internetAvailable && radioWanted && !playing && stations.isNotEmpty()) { radioRetry=0; playStation(stationIndex) }\n    }", "radio resume when internet returns")
s = replace(s, "    LaunchedEffect(mediaNetworkEpoch, radioReload, dashboardStarted) {\n        if(dashboardStarted && (mediaNetworkEpoch > 0 || radioReload > 0)) {\n            if(!conservativeStartup) {\n                withContext(Dispatchers.IO) { fetchWorldRadio(\"XX\",act.applicationContext) }\n                withContext(Dispatchers.IO) { loadInternetTV(\"XX\",act.applicationContext) }\n            }\n            worldDirectoryRevision++\n        }\n    }", "    // Load worldwide directories only on demand; do not block country updates.\n    LaunchedEffect(mediaNetworkEpoch, radioReload, dashboardStarted, internetAvailable) {\n        if(dashboardStarted && internetAvailable) worldDirectoryRevision++\n    }", "avoid massive worldwide startup download")
s = replace(s, "    LaunchedEffect(radioCountry, radioReload, worldDirectoryRevision, dashboardStarted) {", "    LaunchedEffect(radioCountry, radioReload, worldDirectoryRevision, dashboardStarted, internetAvailable) {", "refresh selected country directly")
s = replace(s, "        val fresh = withContext(Dispatchers.IO) { fetchWorldRadio(radioCountry,act.applicationContext,preferWorldCache=!conservativeStartup) }", "        val fresh = if(internetAvailable) withContext(Dispatchers.IO) { fetchWorldRadio(radioCountry,act.applicationContext,preferWorldCache=false) } else emptyList()", "fresh country directory online")
s = replace(s, "                            AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())\n                        }", "                            AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())\n                        }\n                        if(!internetAvailable) Box(Modifier.align(Alignment.TopCenter).padding(top=46.dp).background(Color(0xD9192026),RoundedCornerShape(8.dp)).padding(6.dp)) { T(\"○ Offline · Cache\",11,Color.White) }", "visible offline map status")
s = replace(s, "            Card2(Modifier.width(170.dp).fillMaxHeight(), accent) {", "            Card2(Modifier.width(145.dp).fillMaxHeight(), accent) {", "widen central dashboard")
s = replace(s, "T(\"📍 \" + if (loc == null) t(\"gpsMissing\") else placeName.ifBlank { t(\"me\") }, 14,", "T(\"📍 \" + if (!gpsReady) t(\"gpsMissing\") else placeName.ifBlank { t(\"me\") }, 14,", "GPS label reflects valid fix")
# V4.3: retain every action; improve toolbar readability and recovery.
s = replace(s, "        val tools: List<Triple<String, String, () -> Unit>> = listOf(", "        var moreToolsOpen by remember { mutableStateOf(false) }\n        val tools: List<Triple<String, String, () -> Unit>> = listOf(", "secondary toolbar state")
s = replace(s, "        Row(Modifier.fillMaxWidth().height(62.dp)) {\n            tools.forEach { (emoji, label, action) ->", "        val primaryTools = tools.filter { it.first in setOf(\"APP_ICON\",\"📺\",\"ᛒ\",\"＋\",\"POWER_ICON\") }\n        val secondaryTools = tools.filterNot { it in primaryTools }\n        val moreLabel = when(lang) { \"tr\"->\"Diğer\"; \"de\"->\"Mehr\"; \"es\"->\"Más\"; \"ar\"->\"المزيد\"; \"ja\"->\"その他\"; else->\"More\" }\n        Row(Modifier.fillMaxWidth().height(62.dp)) {\n            (primaryTools + Triple(\"⋯\",moreLabel,{moreToolsOpen=true})).forEach { (emoji, label, action) ->", "six large primary controls")
s = replace(s, "                        T(label, 10, maxLines = 1)", "                        T(label, 12, maxLines = 1)", "larger toolbar labels")
s = replace(s, "        }\n    }\n    if (tvOpen) TelevisionWindow(", "        }\n        if(moreToolsOpen) AlertDialog(\n            onDismissRequest={moreToolsOpen=false},\n            title={Text(moreLabel)},\n            text={ Column(Modifier.fillMaxWidth().heightIn(max=230.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(5.dp)) {\n                secondaryTools.forEach { (emoji,label,action) ->\n                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).dashboardDepth(accent,12f).clickable { moreToolsOpen=false; action() }.padding(12.dp),verticalAlignment=Alignment.CenterVertically) {\n                        if(emoji==\"WIDGET_ICON\") CarUiIcon(\"widget\",accent,Modifier.size(26.dp)) else T(emoji,22,accent)\n                        Spacer(Modifier.width(12.dp)); T(label,15,Color.White)\n                    }\n                }\n            } },\n            confirmButton={TextButton(onClick={moreToolsOpen=false}){Text(t(\"close\"))}}\n        )\n    }\n    if (tvOpen) TelevisionWindow(", "preserve all secondary actions in dialog")
s = replace(s, "    LaunchedEffect(destination,routeInfo,gpsReady,internetAvailable) {", "    LaunchedEffect(mediaNetworkEpoch) { if(internetAvailable) autoRouteRetry=0 }\n    LaunchedEffect(destination,routeInfo,gpsReady,internetAvailable,autoRouteRetry) {", "allow bounded repeated retry after connectivity restoration")
s = replace(s, "    LaunchedEffect(hasLoc, internetAvailable) {\n        while (hasLoc && internetAvailable) {", "    LaunchedEffect(hasLoc, internetAvailable) {\n        var failures=0\n        while (hasLoc && internetAvailable) {", "radar retry state")
s = replace(s, "                if(fresh!=null) cameras=fresh\n            }\n            delay(if (point == null) 5_000L else 180_000L)", "                if(fresh!=null) { cameras=fresh; failures=0 } else failures=(failures+1).coerceAtMost(4)\n            }\n            delay(if(point==null) 5_000L else if(failures>0) 15000L*(1L shl (failures-1)) else 180_000L)", "radar bounded exponential retry")
s = replace(s, "    val mediaNetworkEpoch = carNetwork.epoch\n    val internetAvailable = carNetwork.online", "    val mediaNetworkEpoch = carNetwork.epoch\n    val internetAvailable = carNetwork.online", "verify connection state")
# V4.4 weather cache and map reconnection
s = replace(s, "            overlayManager.tilesOverlay.setLoadingBackgroundColor(android.graphics.Color.rgb(40,45,50))", "            setBackgroundColor(android.graphics.Color.rgb(27,33,38))\n            overlayManager.tilesOverlay.setLoadingBackgroundColor(android.graphics.Color.rgb(40,45,50))", "dark map loading surface")
s = replace(s, "        runCatching { mapView.setUseDataConnection(internetAvailable); mapView.invalidate() }", "        runCatching {\n            mapView.setUseDataConnection(internetAvailable)\n            if(internetAvailable) mapView.tileProvider.clearTileCache()\n            mapView.invalidate()\n        }", "refresh in-memory map tiles on network transition")
s = replace(s, "T(w?.let { weatherText(it.code, lang) } ?: \"\", 14)", "T(w?.let { weatherText(it.code, lang) + WeatherCache.badge(lang, internetAvailable) } ?: \"\", 14)", "mark cached weather")

# Wrap only weather HTTP requests; all other services retain the existing network code.
import re
weather_http = re.search(r'\bfun\s+httpGet\s*\(\s*(\w+)\s*:\s*String\s*\)\s*:\s*String\s*\{', s)
if weather_http is None:
    raise SystemExit("Expected httpGet signature for weather cache")
http_arg=weather_http.group(1)
header=weather_http.group(0)
s=replace(s, header, "fun httpGet("+http_arg+": String): String {\n    if(WeatherCache.isWeather("+http_arg+")) return WeatherCache.get("+http_arg+") { rawHttpGet("+http_arg+") }\n    return rawHttpGet("+http_arg+")\n}\n\nprivate fun rawHttpGet("+http_arg+": String): String {", "weather HTTP cache wrapper")
# Re-key the existing weather effect if it has a simple argument list, without
# rewriting its loop or spawning a competing request.
weather_calls=list(re.finditer(r'\bfetchWeather\s*\(', s))
weather_calls=[m for m in weather_calls if not re.search(r'\bfun\s*$',s[max(0,m.start()-20):m.start()])]
if len(weather_calls)==1:
    candidates=list(re.finditer(r'\bLaunchedEffect\(([^()\n]*)\)\s*\{',s[:weather_calls[0].start()]))
    if candidates and weather_calls[0].start()-candidates[-1].end()<2500:
        m=candidates[-1]
        keys=m.group(1).strip()
        s=s[:m.start()]+("LaunchedEffect("+keys+(", " if keys else "")+"internetAvailable, mediaNetworkEpoch) {")+s[m.end():]
        print("Existing weather refresh restarts on network changes")
    else:
        print("Existing weather polling retained (effect not safely identified)")
else:
    print("Existing weather polling retained (weather call not unique)")

# V4.5: foreground GPS and explicit offline navigation handoff
s = replace(s, "    var gpsRequestEpoch by remember { mutableIntStateOf(0) }", "    var gpsRequestEpoch by remember { mutableIntStateOf(0) }\n    var gpsForeground by remember { mutableStateOf(act.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) }", "track foreground for GPS")
s = replace(s, "    DisposableEffect(hasLoc, gpsRequestEpoch) {", "    DisposableEffect(hasLoc, gpsRequestEpoch, gpsForeground) {", "stop listener in background")
s = replace(s, "        if (hasLoc) {\n            for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {", "        if (hasLoc && gpsForeground) {\n            for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {", "register GPS only in foreground")
s = replace(s, "androidx.lifecycle.Lifecycle.Event.ON_RESUME -> runCatching { mapView.onResume(); mapView.invalidate(); gpsRequestEpoch++ }", "androidx.lifecycle.Lifecycle.Event.ON_RESUME -> { gpsForeground=true; hasLoc=locationAllowed(); gpsRequestEpoch++; runCatching { mapView.onResume(); mapView.invalidate() } }", "resume location independently of map")
s = replace(s, "androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> runCatching { mapView.onPause() }", "androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> { gpsForeground=false; runCatching { mapView.onPause() } }", "pause location independently of map")
s = replace(s, "if(!hasLoc) act.tryStart(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) else if(loc==null)", "if(!hasLoc) initialPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION)) else if(loc==null)", "allow GPS permission request again from locate control")
s = replace(s, "    var searchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }", "    var searchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }\n    var pendingOfflineAddress by remember { mutableStateOf<String?>(null) }", "queue address only in memory")
s = replace(s, "        searchJob?.cancel()\n        autoRouteRetry=0\n        query=cleaned", "        searchJob?.cancel()\n        pendingOfflineAddress=null\n        autoRouteRetry=0\n        query=cleaned\n        if(!internetAvailable && parseDestinationCoordinates(cleaned)==null) {\n            pendingOfflineAddress=cleaned\n            routePending=false\n            routeInfo=\"İnternet bekleniyor · \"+cleaned\n            return\n        }", "defer address lookup offline")
s = replace(s, "    val gpsReady = hasLoc && loc != null && lastFixAt > 0L", "    LaunchedEffect(internetAvailable,pendingOfflineAddress) {\n        if(internetAvailable) pendingOfflineAddress?.let { runSearch(it) }\n    }\n    val gpsReady = hasLoc && loc != null && lastFixAt > 0L", "resume pending address search on reconnect")
s = replace(s, "                    \"net.osmand.plus\", \"com.sygic.aura\", \"ru.yandex.yandexnavi\", \"ru.yandex.yandexmaps\")", "                    \"net.osmand.plus\", \"com.sygic.aura\", \"ru.yandex.yandexnavi\", \"ru.yandex.yandexmaps\", \"com.rasaser.free.navigasyon\", \"com.rasaser.free.navigasyon.fieldtest14\")", "include separate offline navigation app")
s = replace(s, "pkg to (if (pkg == \"ru.yandex.yandexnavi\") \"Yandex Navigator\" else", "pkg to (if (pkg.startsWith(\"com.rasaser.free.navigasyon\")) \"RaSaSeR Navigasyon\" else if (pkg == \"ru.yandex.yandexnavi\") \"Yandex Navigator\" else", "clear navigation label")
s = replace(s, "                        if(!internetAvailable) Box(Modifier.align(Alignment.TopCenter).padding(top=46.dp).background(Color(0xD9192026),RoundedCornerShape(8.dp)).padding(6.dp)) { T(\"○ Offline · Cache\",11,Color.White) }", "                        if(!internetAvailable) Box(Modifier.align(Alignment.TopCenter).padding(top=46.dp).background(Color(0xD9192026),RoundedCornerShape(8.dp)).padding(6.dp)) { T(if(route.isNotEmpty()) (if(lang==\"tr\") \"○ Kayıtlı rota\" else \"○ Saved route\") else \"○ Offline · Cache\",11,Color.White) }", "distinguish prior route from fresh offline calculation")
# V4.6: lazy player allocation and map disposal; retain all controls
s = replace(s, "    var musicOpen by remember { mutableStateOf(false) }", "    var musicOpen by remember { mutableStateOf(false) }\n    var musicUsed by remember { mutableStateOf(false) }\n    LaunchedEffect(musicOpen) { if(musicOpen) musicUsed=true }", "lazy music initialization")
s = replace(s, "    LocalMusicPanel(musicOpen, accent, { musicOpen = false }) {", "    if(musicOpen || musicUsed) LocalMusicPanel(musicOpen, accent, { musicOpen = false }) {", "do not allocate music decoder before first use")
s = replace(s, "        onDispose { act.lifecycle.removeObserver(observer) }", "        onDispose { act.lifecycle.removeObserver(observer); runCatching { mapView.onDetach() } }", "release map resources on dashboard disposal")

# V4.7: Native reference-style dashboard. Keep the full previous layout as a fallback.
# The existing embedded map, live weather, dialog actions and service states are reused.
def dashboard_card(marker, modifier):
    begin=s.index(marker)
    start=s.index("Card2(",begin)
    line=s.rfind("\n",0,start)+1
    indent=s[line:start]
    if indent.strip():
        raise SystemExit("Unexpected dashboard card indent: "+marker)
    close=re.search(r"(?m)^"+re.escape(indent)+r"\}[ \t]*$",s[start:])
    if close is None:
        raise SystemExit("Cannot locate card close: "+marker)
    card=s[start:start+close.end()]
    first=card.index(", accent) {")
    return "ProCard("+modifier+card[first:]
map_card=dashboard_card("// Harita, mevcut yerleşim", "Modifier.weight(1f).fillMaxWidth()")
weather_card=r'''ProCard(Modifier.fillMaxWidth().height(58.dp),accent) {
                        ProWeatherPanel(proWeather,placeName,lang,accent,Modifier.fillMaxSize())
                    }'''
modern=r'''
    else {
        val accent=Color(0xFF48BDF8)
        var proMenu by remember { mutableStateOf(false) }
        val menuLabel=when(lang){"tr"->"Diğer";"de"->"Mehr";"es"->"Más";"ar"->"المزيد";"ja"->"その他";else->"More"}
        val switchLabel=when(lang){"tr"->"Klasik görünüm";"de"->"Klassisch";"es"->"Clásico";"ar"->"كلاسيكي";"ja"->"クラシック";else->"Classic layout"}
        Column(Modifier.fillMaxSize().background(Color(0xFF090F19)).padding(5.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            ProCard(Modifier.fillMaxWidth().height(47.dp),accent) {
                Row(Modifier.fillMaxSize().padding(horizontal=9.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    T(java.text.SimpleDateFormat("HH:mm",Locale.forLanguageTag(lang)).format(now),23,Color.White,true)
                    T(java.text.SimpleDateFormat("EEE, d MMM",Locale.forLanguageTag(lang)).format(now),12,Color(0xFF9AAABD),maxLines=1)
                    Spacer(Modifier.weight(1f))
                    T(if(gpsReady) "● GPS" else "○ GPS",12,if(gpsReady) Color(0xFF56D6AA) else Color(0xFF9AAABD),true)
                    T(if(internetAvailable) "● NET" else "○ NET",12,if(internetAvailable) Color(0xFF56D6AA) else Color(0xFF9AAABD),true)
                    ProButton("ᛒ",accent) { act.tryStart(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                    T("RaSaSeR",14,accent,true)
                    ProButton("⚙",accent) { proMenu=true }
                }
            }
            Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1.02f).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    ProCard(Modifier.weight(1f).fillMaxWidth(),accent) { ProSpeedGauge(speed,gpsReady,accent,Modifier.fillMaxSize()) }
                    ProCard(Modifier.fillMaxWidth().height(54.dp),accent) {
                        Column(Modifier.fillMaxSize().padding(7.dp),verticalArrangement=Arrangement.Center) {
                            T(t("radar"),12,accent,true,maxLines=1)
                            T(if(nearbyCamera==null) "○ "+t("inactive") else "⚠ "+t("radarDistance"),12,Color.White,maxLines=1)
                        }
                    }
                    ProCard(Modifier.fillMaxWidth().height(43.dp),accent) {
                        Row(Modifier.fillMaxSize().padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceEvenly) {
                            T("OBD  —",12,Color(0xFF9AAABD),maxLines=1)
                            T("TPMS  —",12,Color(0xFF9AAABD),maxLines=1)
                        }
                    }
                }
                Column(Modifier.weight(1.35f).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    ProCard(Modifier.fillMaxWidth().height(45.dp),accent) {
                        Row(Modifier.fillMaxSize().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
                            T("➤",23,accent,true)
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) {
                                T(destinationLabel.ifBlank { t("navi") },13,Color.White,true,maxLines=1)
                                T(routeInfo.ifBlank { if(gpsReady) t("search") else t("gpsMissing") },11,Color(0xFF9AAABD),maxLines=1)
                            }
                        }
                    }
                    __MAP_CARD__
                }
                Column(Modifier.weight(1.12f).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    ProCard(Modifier.weight(1.45f).fillMaxWidth(),accent) {
                        Column(Modifier.fillMaxSize().padding(8.dp),verticalArrangement=Arrangement.SpaceBetween) {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF18354C)),contentAlignment=Alignment.Center) { CarUiIcon("radio",accent,Modifier.size(32.dp)) }
                                Spacer(Modifier.width(7.dp))
                                Column(Modifier.weight(1f)) {
                                    T(t("radio"),12,accent,true,maxLines=1)
                                    T(stations.getOrNull(stationIndex)?.title ?: t("noStations"),14,Color.White,true,maxLines=1)
                                    T(radioStatus.ifBlank { if(playing) "● LIVE" else "○" },11,Color(0xFF9AAABD),maxLines=1)
                                }
                            }
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
                                ProButton("⏮",accent) { nextStation(-1) }
                                ProButton(if(playing) "Ⅱ" else "▶",accent) { togglePlay() }
                                ProButton("⏭",accent) { nextStation(1) }
                                ProButton("⌕",accent) { radioSearchOpen=true }
                            }
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                                CountryMenu(lang,radioCountry,accent) { radioCountry=it }
                                Text(t("music"),color=accent,fontSize=12.sp,modifier=Modifier.clickable { musicOpen=true }.padding(5.dp))
                            }
                        }
                    }
                    ProCard(Modifier.fillMaxWidth().height(49.dp),accent) {
                        Row(Modifier.fillMaxSize().padding(horizontal=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                            ProButton("☎",accent) { act.tryStart(Intent(Intent.ACTION_DIAL)) }
                            T(t("phone"),14,Color.White,true,maxLines=1)
                            Spacer(Modifier.weight(1f))
                            ProButton("ᛒ",accent) { act.tryStart(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                        }
                    }
                    __WEATHER_CARD__
                }
            }
            ProCard(Modifier.fillMaxWidth().height(50.dp),accent) {
                Row(Modifier.fillMaxSize().padding(horizontal=6.dp),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.CenterVertically) {
                    ProDockItem("▦",t("apps"),accent,Modifier.weight(1f)) { addingShortcut=false; showApps=true }
                    ProDockItem("TV",t("tv"),accent,Modifier.weight(1f)) { tvOpen=!tvOpen }
                    ProDockItem("♫",t("music"),accent,Modifier.weight(1f)) { musicOpen=true }
                    ProDockItem("▶","YouTube",accent,Modifier.weight(1f)) { act.launchPkg("com.google.android.youtube") }
                    ProDockItem("＋",menuLabel,accent,Modifier.weight(1f)) { proMenu=true }
                    ProDockItem("🎙","RaSaSeR AI",accent,Modifier.weight(1.45f)) {
                        runCatching {
                            speech.launch(Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE,lang))
                        }.onFailure { act.toast(t("error")) }
                    }
                }
            }
        }
        if(proMenu) AlertDialog(
            onDismissRequest={proMenu=false},
            title={Text("RaSaSeR • "+menuLabel)},
            text={Column(Modifier.fillMaxWidth().heightIn(max=300.dp).verticalScroll(rememberScrollState())) {
                val actions: List<Pair<String,()->Unit>> = listOf(
                    switchLabel to { prefs.edit().putBoolean("pro_dashboard_v47",false).apply(); act.recreate() },
                    t("home") to { requestHomeRoleIfNeeded() },
                    t("maps") to { mapChoiceOpen=true },
                    t("radio") to { radioSearchOpen=true },
                    t("addapp") to { addingShortcut=true; showApps=true },
                    t("widget") to { widgetsOpen=true },
                    t("playstore") to { act.launchPkg("com.android.vending") },
                    t("files") to { act.tryStart(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) },
                    t("camera") to { act.tryStart(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) },
                    t("rec") to { act.tryStart(Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION)) },
                    t("settings") to { act.tryStart(Intent(Settings.ACTION_SETTINGS)) },
                    t("close") to { act.moveTaskToBack(true) }
                )
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                    listOf("tr","en","de","es","ar","ja").forEach { code -> TextButton(onClick={lang=code}) { Text(code.uppercase(),color=if(lang==code) accent else Color.White) } }
                }
                actions.forEach { (label,action) -> TextButton(onClick={proMenu=false; action()}) { Text(label) } }
                shortcutPkgs.forEach { pkg -> TextButton(onClick={proMenu=false; act.launchPkg(pkg)}) { Text(runCatching { act.packageManager.getApplicationLabel(act.packageManager.getApplicationInfo(pkg,0)).toString() }.getOrDefault(pkg)) } }
            }},
            confirmButton={TextButton(onClick={proMenu=false}){Text(t("cancel"))}}
        )
    }
'''
modern=modern.replace("__MAP_CARD__",map_card).replace("__WEATHER_CARD__",weather_card)
s=replace(s,"    // ---------- UI ----------\n    Box(Modifier.fillMaxSize()) {\n    Column(Modifier.fillMaxSize().background(Bg).padding(6.dp)) {",
"    // ---------- UI ----------\n    val proDashboard=remember { prefs.getBoolean(\"pro_dashboard_v47\",true) }\n    Box(Modifier.fillMaxSize()) {\n    if(!proDashboard) Column(Modifier.fillMaxSize().background(Bg).padding(6.dp)) {\n        Text(\"PRO UI\", color=accent, fontSize=11.sp, modifier=Modifier.fillMaxWidth().clickable { prefs.edit().putBoolean(\"pro_dashboard_v47\",true).apply(); act.recreate() })","classic fallback toggle")
s=replace(s,"    }\n    if (tvOpen) TelevisionWindow(\n        radioCountry, lang, speed,","    }\n"+modern+"\n    if (tvOpen) TelevisionWindow(\n        radioCountry, lang, speed,","insert modern native layout without changing shared dialogs")

# V4.8: connect native controls and voice commands to existing engines
s = replace(s, "    val speech = rememberLauncherForActivityResult", "    val voiceHandler = remember { arrayOf<(String)->Unit>({ runSearch(it) }) }\n    var voiceHelp by remember { mutableStateOf(false) }\n    var tvVoiceQuery by remember { mutableStateOf(\"\") }\n    var tvVoiceRevision by remember { mutableIntStateOf(0) }\n    var proTheme by remember { mutableIntStateOf(prefs.getInt(\"pro_theme_v48\",0)) }\n    val speech = rememberLauncherForActivityResult", "shared command routing state")
s = replace(s, "        if (!text.isNullOrBlank()) runSearch(text)", "        if (!text.isNullOrBlank()) voiceHandler[0](text)", "all recognition results route through dispatcher")
s = replace(s, "    // ---------- UI ----------", "    // ---------- UI ----------\n    fun openGoogleMaps(target:String=\"\") {\n        val uri=if(target.isBlank()) Uri.parse(\"geo:0,0\") else Uri.parse(\"google.navigation:q=\"+Uri.encode(target))\n        val intent=Intent(Intent.ACTION_VIEW,uri).setPackage(\"com.google.android.apps.maps\")\n        try { act.startActivity(intent) } catch(_:Exception) {\n            val url=if(target.isBlank()) \"https://www.google.com/maps\" else \"https://www.google.com/maps/dir/?api=1&destination=\"+Uri.encode(target)\n            if(internetAvailable) act.tryStart(Intent(Intent.ACTION_VIEW,Uri.parse(url))) else act.toast(t(\"error\"))\n        }\n    }\n    fun openRadioDirectory(q:String=\"\") { radioOnlyFavorites=false; radioOnlyNew=false; radioGroup=\"Tümü\"; radioSearch=q; radioSearchOpen=true }\n    fun setProTheme(index:Int) { proTheme=index.coerceIn(0,3); prefs.edit().putInt(\"pro_theme_v48\",proTheme).apply() }\n    SideEffect {\n        voiceHandler[0]={ raw ->\n            val cmd=CarVoiceCommands.parse(raw)\n            when(cmd.action) {\n                \"radio\" -> { if(cmd.arg.isBlank()) openRadioDirectory() else { val match=stations.indexOfFirst { CarVoiceCommands.norm(it.title)==CarVoiceCommands.norm(cmd.arg) }; if(match>=0) { radioRetry=0; playStation(match) } else openRadioDirectory(cmd.arg) } }\n                \"radioPlay\" -> if(!playing) togglePlay()\n                \"radioStop\" -> if(radioWanted) { radioWanted=false; runCatching { player.reset() }; playing=false; prepared=false; radioStatus=\"\" }\n                \"next\" -> nextStation(1)\n                \"previous\" -> nextStation(-1)\n                \"tv\" -> { tvVoiceQuery=cmd.arg; tvVoiceRevision++; tvOpen=true }\n                \"tvStop\" -> { tvOpen=false }\n                \"google\" -> openGoogleMaps(cmd.arg)\n                \"map\" -> { drivingMode=true; navSel=\"route\"; loc?.let { mapView.controller.setCenter(it) } }\n                \"mapChoice\" -> { mapChoiceOpen=true }\n                \"route\" -> if(cmd.arg.isNotBlank()) runSearch(cmd.arg) else { navSel=\"route\"; drivingMode=true }\n                \"3d\" -> { if(native3DSupported) { drive3D=true; drivingMode=true } else act.toast(\"2D\") }\n                \"2d\" -> { drive3D=false }\n                \"gps\" -> { gpsRequestEpoch++; hasLoc=locationAllowed(); if(!hasLoc) initialPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION)); loc?.let { mapView.controller.setCenter(it) } }\n                \"zoomIn\" -> { driveZoom=(driveZoom+1).coerceAtMost(20.0); mapView.controller.setZoom(driveZoom) }\n                \"zoomOut\" -> { driveZoom=(driveZoom-1).coerceAtLeast(3.0); mapView.controller.setZoom(driveZoom) }\n                \"music\" -> { musicOpen=true }\n                \"apps\" -> { addingShortcut=false; showApps=true }\n                \"add\" -> { addingShortcut=true; showApps=true }\n                \"widget\" -> { widgetsOpen=true }\n                \"bluetooth\" -> act.tryStart(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))\n                \"phone\" -> act.tryStart(Intent(Intent.ACTION_DIAL))\n                \"youtube\" -> act.launchPkg(\"com.google.android.youtube\")\n                \"spotify\" -> act.launchPkg(\"com.spotify.music\")\n                \"chrome\" -> act.launchPkg(\"com.android.chrome\")\n                \"store\" -> act.launchPkg(\"com.android.vending\")\n                \"files\" -> act.tryStart(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))\n                \"camera\" -> act.tryStart(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))\n                \"rec\" -> act.tryStart(Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION))\n                \"settings\" -> act.tryStart(Intent(Settings.ACTION_SETTINGS))\n                \"home\" -> { navSel=\"home\"; tvOpen=false; musicOpen=false; radioSearchOpen=false; showApps=false; mapChoiceOpen=false; widgetsOpen=false }\n                \"theme\" -> setProTheme(if(cmd.arg.isBlank()) (proTheme+1)%4 else cmd.arg.toIntOrNull()?:0)\n                \"classic\" -> { prefs.edit().putBoolean(\"pro_dashboard_v47\",false).apply(); act.recreate() }\n                \"pro\" -> { prefs.edit().putBoolean(\"pro_dashboard_v47\",true).apply(); act.recreate() }\n                \"language\" -> { if(cmd.arg in listOf(\"tr\",\"en\",\"de\",\"es\",\"ar\",\"ja\")) lang=cmd.arg }\n                \"weather\" -> act.toast(w?.let { weatherText(it.code,lang)+WeatherCache.badge(lang,internetAvailable) } ?: t(\"loading\"))\n                \"speed\" -> act.toast(if(gpsReady) \"$speed km/h\" else t(\"gpsMissing\"))\n                \"radar\" -> act.toast(if(nearbyCamera==null) t(\"inactive\") else t(\"radarDistance\"))\n                \"help\" -> { voiceHelp=true }\n                \"close\" -> act.moveTaskToBack(true)\n                else -> { val installed=shortcutPkgs.firstOrNull { pkg -> runCatching { CarVoiceCommands.norm(act.packageManager.getApplicationLabel(act.packageManager.getApplicationInfo(pkg,0)).toString())==CarVoiceCommands.norm(cmd.arg) }.getOrDefault(false) }; if(installed!=null) act.launchPkg(installed) else { voiceHelp=true; act.toast(t(\"notfound\")) } }\n            }\n        }\n    }\n    if(voiceHelp) AlertDialog(onDismissRequest={voiceHelp=false},title={Text(\"RaSaSeR AI\")},text={Text(CarVoiceCommands.help(lang))},confirmButton={TextButton(onClick={voiceHelp=false}){Text(t(\"close\"))}})", "voice dispatcher uses existing functions and states")
s = replace(s, "        val accent=Color(0xFF48BDF8)", "        val accent=listOf(Color(0xFF48BDF8),Color(0xFFD4B996),Color(0xFF3DDC84),Color(0xFFC29BFF))[proTheme.coerceIn(0,3)]", "four accent themes")
s = replace(s, "                    ProButton(\"⚙\",accent) { proMenu=true }", "                    ProButton(\"G\",accent) { openGoogleMaps() }\n                    ProButton(\"⚙\",accent) { proMenu=true }", "Google Maps top shortcut")
s = replace(s, "Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF18354C)),contentAlignment=Alignment.Center)", "Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF18354C)).clickable { openRadioDirectory() },contentAlignment=Alignment.Center)", "radio icon opens online stations")
s = replace(s, "ProDockItem(\"TV\",t(\"tv\"),accent,Modifier.weight(1f)) { tvOpen=!tvOpen }", "ProDockItem(\"TV\",t(\"tv\"),accent,Modifier.weight(1f)) { tvVoiceQuery=\"\"; tvOpen=!tvOpen }", "TV button opens online directory")
s = replace(s, "ProDockItem(\"♫\",t(\"music\"),accent,Modifier.weight(1f)) { musicOpen=true }", "ProDockItem(\"♫\",t(\"radio\"),accent,Modifier.weight(1f)) { openRadioDirectory() }", "dedicated online radio dock button")
s = replace(s, "                    t(\"maps\") to { mapChoiceOpen=true },", "                    t(\"maps\") to { mapChoiceOpen=true },\n                    \"Google Maps\" to { openGoogleMaps() },\n                    t(\"music\") to { musicOpen=true },\n                    t(\"themes\") to { setProTheme((proTheme+1)%4) },\n                    \"RaSaSeR AI\" to { voiceHelp=true },", "all shared features in menu")
s = replace(s, "accent, Modifier.align(Alignment.Center), worldDirectoryRevision\n    ) { tvOpen = false }", "accent, Modifier.align(Alignment.Center), worldDirectoryRevision, tvVoiceQuery, tvVoiceRevision\n    ) { tvOpen = false }", "pass TV voice selection")

# V4.8 build fix: the weather card's local w is not visible in the voice dispatcher.
# Publish the current weather description from either layout after composition.
s=replace(s, "    val voiceHandler = remember { arrayOf<(String)->Unit>({ runSearch(it) }) }",
    "    val weatherVoiceSnapshot = remember { arrayOf(\"\") }\n    val voiceHandler = remember { arrayOf<(String)->Unit>({ runSearch(it) }) }", "shared live weather description")
s=replace(s, '                "weather" -> act.toast(w?.let { weatherText(it.code,lang)+WeatherCache.badge(lang,internetAvailable) } ?: t("loading"))',
    '                "weather" -> act.toast(weatherVoiceSnapshot[0].ifBlank { t("loading") })', "weather command scope fix")
weather_line='T(w?.let { weatherText(it.code, lang) + WeatherCache.badge(lang, internetAvailable) } ?: "", 14)'
print("Weather card description matches:", s.count(weather_line))
# Layouts can reuse or omit this exact description. Never block a build on the count.
s=s.replace(weather_line, 'SideEffect { weatherVoiceSnapshot[0] = w?.let { weatherText(it.code, lang) + WeatherCache.badge(lang, internetAvailable) } ?: "" }\n                                '+weather_line)

# V4.9 visual-only: modern local vector icon for the navigation header.
s=replace(s,'T("➤",23,accent,true)','CarUiIcon("navigation",accent,Modifier.size(32.dp))',"premium navigation header icon")
# V5.0: screenshot regression fixes; no replacement of media/GPS engines
s = replace(s, "    val weatherVoiceSnapshot = remember { arrayOf(\"\") }", "    val weatherVoiceSnapshot = remember { arrayOf(\"\") }\n    var voiceTranscript by remember { mutableStateOf(\"\") }\n    var voiceMessage by remember { mutableStateOf(\"\") }", "assistant panel state")
s = replace(s, "        if (!text.isNullOrBlank()) voiceHandler[0](text)", "        if (!text.isNullOrBlank()) { voiceTranscript=text; voiceHandler[0](text) } else { voiceMessage=if(lang==\"tr\") \"Ses algılanmadı. Tekrar deneyin.\" else \"No speech detected. Try again.\"; voiceHelp=true }", "recognition result")
s = replace(s, "    fun openGoogleMaps(target:String=\"\") {", "    val proWeather=rememberProWeather(loc?.latitude,loc?.longitude,internetAvailable)\n    val proAccent=listOf(Color(0xFF48BDF8),Color(0xFFD4B996),Color(0xFF3DDC84),Color(0xFFC29BFF))[proTheme.coerceIn(0,3)]\n    SideEffect { weatherVoiceSnapshot[0]=proWeather?.let { \"${it.temperature.roundToInt()}°C · \"+weatherText(it.code,lang)+if(it.cached) \" · \"+(if(lang==\"tr\") \"Kayıtlı\" else \"Cached\") else \"\" } ?: \"\" }\n    val commandSpeaker=rememberProSpeaker(act,lang)\n    fun startProVoice() {\n        voiceMessage=if(lang==\"tr\") \"Dinleme başlatılıyor…\" else \"Starting speech recognition…\"\n        runCatching { speech.launch(Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE,when(lang){\"tr\"->\"tr-TR\";\"de\"->\"de-DE\";\"es\"->\"es-ES\";\"ar\"->\"ar\";\"ja\"->\"ja-JP\";else->\"en-US\"})) }.onFailure { voiceMessage=if(lang==\"tr\") \"Ses tanıma hizmeti bulunamadı. Komutu yazabilirsiniz.\" else \"Speech service unavailable. Type a command.\"; voiceHelp=true }\n    }\n    fun openGoogleMaps(target:String=\"\") {", "real weather and voice entry")
s = replace(s, "            val cmd=CarVoiceCommands.parse(raw)\n            when(cmd.action) {", "            val cmd=CarVoiceCommands.parse(raw)\n            voiceTranscript=raw\n            voiceHelp=cmd.action in listOf(\"help\",\"unknown\",\"weather\",\"speed\",\"radar\")\n            voiceMessage=when(cmd.action) {\n                \"weather\" -> weatherVoiceSnapshot[0].ifBlank { t(\"loading\") }\n                \"speed\" -> if(gpsReady) \"$speed km/h\" else t(\"gpsMissing\")\n                \"radar\" -> if(nearbyCamera==null) t(\"inactive\") else t(\"radarDistance\")\n                \"unknown\" -> if(lang==\"tr\") \"Komut anlaşılmadı. Tekrar söyleyin veya yazın.\" else \"Command not recognized. Try again.\"\n                \"help\" -> if(lang==\"tr\") \"Bir komut söyleyin veya yazın.\" else \"Say or type a command.\"\n                else -> if(lang==\"tr\") \"Komut alındı.\" else \"Command received.\"\n            }\n            if(cmd.action in listOf(\"weather\",\"speed\",\"radar\",\"unknown\")) commandSpeaker(voiceMessage)\n            when(cmd.action) {", "truthful command feedback")
s = replace(s, "    if(voiceHelp) AlertDialog(onDismissRequest={voiceHelp=false},title={Text(\"RaSaSeR AI\")},text={Text(CarVoiceCommands.help(lang))},confirmButton={TextButton(onClick={voiceHelp=false}){Text(t(\"close\"))}})", "    if(voiceHelp) ProVoicePanel(lang,proAccent,voiceTranscript,voiceMessage,{startProVoice()},{voiceHandler[0](it)},{voiceHelp=false})", "dark interactive voice panel")
s = replace(s, "        val accent=listOf(Color(0xFF48BDF8),Color(0xFFD4B996),Color(0xFF3DDC84),Color(0xFFC29BFF))[proTheme.coerceIn(0,3)]", "        val accent=proAccent", "shared selected accent")
s = replace(s, "ProCard(Modifier.weight(1.45f).fillMaxWidth(),accent)", "ProCard(Modifier.weight(1f).fillMaxWidth(),accent)", "radio adaptive card")
s = replace(s, "Column(Modifier.fillMaxSize().padding(8.dp),verticalArrangement=Arrangement.SpaceBetween) {\n                            Row(verticalAlignment=Alignment.CenterVertically) {", "Column(Modifier.fillMaxSize().padding(horizontal=6.dp,vertical=4.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {\n                            Row(Modifier.weight(1f).fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {", "radio reserve fixed controls and country")
s = replace(s, "Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF18354C)).clickable { openRadioDirectory() }", "Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF18354C)).clickable { openRadioDirectory() }", "smaller radio artwork")
s = replace(s, "                                CountryMenu(lang,radioCountry,accent) { radioCountry=it }\n                                Text(t(\"music\"),color=accent,fontSize=12.sp,modifier=Modifier.clickable { musicOpen=true }.padding(5.dp))", "                                Box(Modifier.weight(1f)) { CountryMenu(lang,radioCountry,accent) { radioCountry=it } }\n                                Text(t(\"music\"),color=accent,fontSize=12.sp,maxLines=1,modifier=Modifier.clickable { musicOpen=true }.padding(horizontal=4.dp,vertical=2.dp))", "avoid clipped radio footer")
s = replace(s, "ProCard(Modifier.fillMaxWidth().height(49.dp),accent)", "ProCard(Modifier.fillMaxWidth().height(44.dp),accent)", "compact phone row")
s = replace(s, "                        runCatching {\n                            speech.launch(Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE,lang))\n                        }.onFailure { act.toast(t(\"error\")) }", "                        voiceMessage=\"\"; voiceHelp=true; startProVoice()", "voice dock opens interactive panel and speech")
s = replace(s, "        if(proMenu) AlertDialog(", "        if(proMenu) ProSettingsDialog(", "wide dark settings dialog")
s = replace(s, "            title={Text(\"RaSaSeR • \"+menuLabel)},\n            text={Column(Modifier.fillMaxWidth().heightIn(max=300.dp).verticalScroll(rememberScrollState())) {", "            heading=\"RaSaSeR • \"+menuLabel,accent=accent,\n            content={Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(5.dp)) {", "settings scroll with bounded height")
s = replace(s, "                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {\n                    listOf(\"tr\",\"en\",\"de\",\"es\",\"ar\",\"ja\").forEach { code -> TextButton(onClick={lang=code}) { Text(code.uppercase(),color=if(lang==code) accent else Color.White) } }\n                }\n                actions.forEach { (label,action) -> TextButton(onClick={proMenu=false; action()}) { Text(label) } }", "                ProLanguageRow(lang,accent) { lang=it }\n                actions.chunked(2).forEach { pair -> Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) { pair.forEach { (label,action) -> ProMenuTile(label,accent,Modifier.weight(1f)) { proMenu=false; action() } }; if(pair.size==1) Spacer(Modifier.weight(1f)) } }", "readable six-language and two-column actions")
s = replace(s, "            confirmButton={TextButton(onClick={proMenu=false}){Text(t(\"cancel\"))}}", "            closeLabel=t(\"cancel\")", "settings close")
s = replace(s, "accent, Modifier.align(Alignment.Center), worldDirectoryRevision, tvVoiceQuery, tvVoiceRevision", "(if(proDashboard) proAccent else accent), Modifier.align(Alignment.Center), worldDirectoryRevision, tvVoiceQuery, tvVoiceRevision", "TV receives selected pro theme")
s = replace(s, "    val proDashboard=remember { prefs.getBoolean(\"pro_dashboard_v47\",true) }", "    val proDashboard=remember { prefs.getBoolean(\"pro_dashboard_v47\",true) }\n    LaunchedEffect(proDashboard,mapView) { if(proDashboard) mapView.overlayManager.tilesOverlay.setColorFilter(org.osmdroid.views.overlay.TilesOverlay.INVERT_COLORS); mapView.invalidate() }", "dark 2D map tiles")
# V5.1: road speed assistance and automatic driving
s=replace(s,"    var lastFixAt by remember { mutableLongStateOf(0L) }","    var lastFixAt by remember { mutableLongStateOf(0L) }\n    var roadFix by remember { mutableStateOf<RoadFix?>(null) }\n    var motionActive by remember { mutableStateOf(false) }\n    var stopSince by remember { mutableLongStateOf(0L) }","GPS quality and driving state")
s=replace(s,"                lastFixAt = timestamp\n                speed = if (p0.hasSpeed()) (p0.speed * 3.6f).roundToInt() else 0","                lastFixAt = timestamp\n                speed = if (p0.hasSpeed()) (p0.speed * 3.6f).roundToInt() else 0\n                if(p0.provider==LocationManager.GPS_PROVIDER && p0.hasAccuracy() && p0.accuracy<=25f && p0.hasSpeed() && timestamp-p0.elapsedRealtimeNanos/1_000_000L in 0L..12000L) {\n                    roadFix=RoadFix(p0.latitude,p0.longitude,p0.accuracy,p0.speed*3.6f,if(p0.hasBearing()) p0.bearing else null,timestamp)\n                    if(p0.speed>=2f) { stopSince=0L; if(!motionActive) { motionActive=true; drivingMode=true; if(native3DSupported) drive3D=true } }\n                    else if(p0.speed<.5f) { if(stopSince==0L) stopSince=timestamp; if(timestamp-stopSince>=20000L) motionActive=false }\n                    else stopSince=0L\n                } else { roadFix=null; stopSince=0L }","automatic movement detection and trustworthy speed")
s=replace(s,"    LaunchedEffect(loc, drivingMode) {\n        if (drivingMode) loc?.let { mapView.controller.setCenter(it) }\n        else mapView.mapOrientation = 0f\n    }","    LaunchedEffect(loc, drivingMode) {\n        if (drivingMode) loc?.let { mapView.controller.setCenter(it) }\n        else mapView.mapOrientation = 0f\n    }\n    LaunchedEffect(motionActive) { if(motionActive) tvOpen=false }","close TV on motion")
s=replace(s,"    val commandSpeaker=rememberProSpeaker(act,lang)","    val commandSpeaker=rememberProSpeaker(act,lang)\n    val roadLimit=rememberRoadLimit(if(gpsReady && gpsForeground) roadFix else null,internetAvailable)\n    RoadLimitAlerts(roadLimit,if(gpsReady && gpsForeground) roadFix else null,lang,commandSpeaker)","live road match and warning engine")
s=replace(s,"                            T(t(\"radar\"),12,accent,true,maxLines=1)\n                            T(if(nearbyCamera==null) \"○ \"+t(\"inactive\") else \"⚠ \"+t(\"radarDistance\"),12,Color.White,maxLines=1)","                            RoadLimitPanel(roadLimit,roadFix,gpsReady,internetAvailable,nearbyCamera!=null,lang,accent,Modifier.fillMaxSize())","speed limit in radar panel")
s=replace(s,"                \"radar\" -> if(nearbyCamera==null) t(\"inactive\") else t(\"radarDistance\")","                \"radar\" -> roadLimit?.let { roadLimitMessage(it,lang) } ?: if(nearbyCamera==null) t(\"inactive\") else t(\"radarDistance\")","assistant speed limit information")
s=replace(s,"                            T(\"OBD  —\",12,Color(0xFF9AAABD),maxLines=1)\n                            T(\"TPMS  —\",12,Color(0xFF9AAABD),maxLines=1)","                            T(\"OBD  —\",12,Color(0xFF9AAABD),maxLines=1)\n                            T(\"TPMS  —\",12,Color(0xFF9AAABD),maxLines=1)","retain truthful unavailable vehicle data")
s=replace(s,"        loc != null && lastFixAt > 0L &&\n            SystemClock.elapsedRealtime() - lastFixAt < 15_000L && speed < 5,","        gpsReady && roadFix?.let { SystemClock.elapsedRealtime()-it.at in 0L..12000L && it.speed<.5f*3.6f }==true && stopSince>0L && SystemClock.elapsedRealtime()-stopSince>=20000L && !motionActive,","conservative stationary TV safety")
# V5.2: bounded artwork loading and consistent media panels
s=replace(s,"    if (radioSearchOpen) androidx.compose.ui.window.Dialog(","    if (radioSearchOpen) androidx.compose.ui.window.Dialog(","radio dialog anchor")
s=replace(s,"        Surface(modifier=Modifier.fillMaxWidth(.92f).fillMaxHeight(.86f),color=Color(0xFF15110B),shape=RoundedCornerShape(24.dp)) {","        Surface(modifier=Modifier.fillMaxWidth(.92f).fillMaxHeight(.86f),color=Color(0xFF111B27),shape=RoundedCornerShape(18.dp),border=androidx.compose.foundation.BorderStroke(1.dp,if(proDashboard) proAccent else accent)) {\n            val accent=if(proDashboard) proAccent else accent","radio selected theme")
s=replace(s,"                androidx.compose.material3.OutlinedTextField(radioSearch,{radioSearch=it},singleLine=true,placeholder={Text(\"İstasyon ara\")},modifier=Modifier.fillMaxWidth())","                MediaSearchField(radioSearch,{radioSearch=it},mediaLabel(lang,\"stationSearch\"),accent,Modifier.fillMaxWidth())","readable radio search")
s=replace(s,"                            Text((if(station.mediaKey() in radioFreshKeys) \"✦ \" else \"\")+station.title,color=Color.White,","                            MediaArtwork(station.logo,\"radio\",accent,internetAvailable,Modifier.padding(start=6.dp).size(32.dp))\n                            Text((if(station.mediaKey() in radioFreshKeys) \"✦ \" else \"\")+station.title,color=Color.White,","radio list logo")
s=replace(s,"CarUiIcon(\"radio\",accent,Modifier.size(32.dp))","MediaArtwork(stations.getOrNull(stationIndex)?.logo.orEmpty(),\"radio\",accent,internetAvailable,Modifier.size(32.dp))","now playing logo")
s=replace(s,"ProMenuTile(label,accent,Modifier.weight(1f))","ProMenuTile(label,accent,Modifier.weight(1f),menuIcon(label,lang,switchLabel))","distinct menu icons")
# V5.3: six-language assistant
s=replace(s,"            voiceHelp=cmd.action in listOf(\"help\",\"unknown\",\"weather\",\"speed\",\"radar\")","            voiceHelp=!motionActive && cmd.action in listOf(\"help\",\"unknown\",\"weather\",\"speed\",\"radar\")","no driving modal")
s=replace(s,"                \"unknown\" -> if(lang==\"tr\") \"Komut anlaşılmadı. Tekrar söyleyin veya yazın.\" else \"Command not recognized. Try again.\"","                \"unknown\" -> VoiceUi.word(lang,\"unknown\")","localized unknown")
s=replace(s,"                \"help\" -> if(lang==\"tr\") \"Bir komut söyleyin veya yazın.\" else \"Say or type a command.\"","                \"help\" -> VoiceUi.word(lang,\"help\")","localized help")
s=replace(s,"                else -> if(lang==\"tr\") \"Komut alındı.\" else \"Command received.\"","                else -> VoiceUi.acknowledge(lang,cmd.action)","localized feedback")
s=replace(s,"            if(cmd.action in listOf(\"weather\",\"speed\",\"radar\",\"unknown\")) commandSpeaker(voiceMessage)","            if(cmd.action==\"tv\" && motionActive) { voiceHelp=false; voiceMessage=t(\"tvParked\"); commandSpeaker(voiceMessage); return@voiceAction }\n            if(cmd.action !in listOf(\"help\",\"classic\",\"pro\",\"language\",\"close\")) commandSpeaker(voiceMessage)","voice feedback and TV safety")
s=replace(s,"        voiceHandler[0]={ raw ->","        voiceHandler[0]=voiceAction@{ raw ->","label")
s=replace(s,"                \"help\" -> { voiceHelp=true }","                \"help\" -> { voiceHelp=!motionActive }","driving help")
s=replace(s,"                        voiceMessage=\"\"; voiceHelp=true; startProVoice()","                        voiceMessage=\"\"; voiceHelp=!motionActive; startProVoice()","driving voice")
# V5.4: stale GPS protection, road snapshot freshness, network and memory guardrails
s=replace(s,"                val timestamp = SystemClock.elapsedRealtime()\n                if(!p0.latitude.isFinite() || !p0.longitude.isFinite() || p0.latitude !in -90.0..90.0 || p0.longitude !in -180.0..180.0) return\n                if(SystemClock.elapsedRealtimeNanos()-p0.elapsedRealtimeNanos !in 0L..30000000000L) return\n                if (p0.provider == LocationManager.GPS_PROVIDER) lastGpsFix = timestamp","                val timestamp = SystemClock.elapsedRealtime()\n                val measuredAt=p0.elapsedRealtimeNanos/1_000_000L\n                if(timestamp-measuredAt !in 0L..12000L || measuredAt<=lastFixAt || !p0.latitude.isFinite() || !p0.longitude.isFinite() || p0.latitude !in -90.0..90.0 || p0.longitude !in -180.0..180.0) return\n                if(!p0.hasAccuracy() || !p0.accuracy.isFinite() || p0.accuracy>150f) return\n                if (p0.provider == LocationManager.GPS_PROVIDER) lastGpsFix = timestamp","reject stale and invalid locations")
s=replace(s,"                lastFixAt = timestamp\n                speed = if (p0.hasSpeed()) (p0.speed * 3.6f).roundToInt() else 0","                lastFixAt = measuredAt\n                speed = if (p0.hasSpeed() && p0.speed.isFinite() && p0.speed>=0f) (p0.speed * 3.6f).roundToInt() else 0","use measurement age")
s=replace(s,"p0.accuracy<=25f && p0.hasSpeed() && timestamp-p0.elapsedRealtimeNanos/1_000_000L in 0L..12000L","p0.accuracy<=25f && p0.hasSpeed() && p0.speed.isFinite() && p0.speed>=0f && timestamp-measuredAt in 0L..12000L","valid speed")
s=replace(s,"if(p0.hasBearing()) p0.bearing else null,timestamp)","if(p0.hasBearing() && p0.bearing.isFinite()) p0.bearing else null,measuredAt)","accurate road fix timestamp")
s=replace(s,"androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> { gpsForeground=false; runCatching { mapView.onPause() } }","androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> { gpsForeground=false; roadFix=null; stopSince=0L; runCatching { mapView.onPause() } }","discard stationary evidence on pause")
s=replace(s,"    LaunchedEffect(proDashboard,mapView) { if(proDashboard) mapView.overlayManager.tilesOverlay.setColorFilter(org.osmdroid.views.overlay.TilesOverlay.INVERT_COLORS); mapView.invalidate() }","    LaunchedEffect(proDashboard,mapView) { mapView.overlayManager.tilesOverlay.setColorFilter(if(proDashboard) org.osmdroid.views.overlay.TilesOverlay.INVERT_COLORS else null); mapView.invalidate() }","restore classic map tint")
# V5.5: localized media controls and road warning regression rules
s=replace(s,"MediaGroupBar(radioGroup,accent) {","MediaGroupBar(radioGroup,accent,lang) {","localized radio categories")
s=replace(s,"MediaAction(\"🌍 Dünya\",","MediaAction(\"🌍 \"+mediaLabel(lang,\"world\"),","radio language MediaAction(\"🌍 Dünya\",")
s=replace(s,"MediaAction(\"🇹🇷 Türkiye\",","MediaAction(\"🇹🇷 \"+mediaLabel(lang,\"turkey\"),","radio language MediaAction(\"🇹🇷 Türkiye")
s=replace(s,"MediaAction(\"★ Favoriler\",","MediaAction(\"★ \"+mediaLabel(lang,\"favorites\"),","radio language MediaAction(\"★ Favoriler\"")
s=replace(s,"MediaAction(\"✦ Yeniler\",","MediaAction(\"✦ \"+mediaLabel(lang,\"new\"),","radio language MediaAction(\"✦ Yeniler\",")
s=replace(s,"if(radioLoading) \"Radyolar yükleniyor…\" else if(radioOnlyNew) \"Henüz yeni radyo yok\" else if(radioOnlyFavorites) \"☆ ile favori ekleyin\" else \"İstasyon bulunamadı · ⟳\"","if(radioLoading) t(\"loading\") else if(radioOnlyNew) mediaLabel(lang,\"noNew\") else if(radioOnlyFavorites) mediaLabel(lang,\"addFavorite\") else mediaLabel(lang,\"noResults\")","radio language if(radioLoading) \"Radyola")
# V5.7: automotive GPS provider recovery and diagnostics
s=replace(s,"    var stopSince by remember { mutableLongStateOf(0L) }","    var stopSince by remember { mutableLongStateOf(0L) }\n    var gpsStatus by remember { mutableStateOf(\"GPS\") }\n    var gpsDetails by remember { mutableStateOf(false) }\n    var gpsDirectSpeed by remember { mutableStateOf(false) }","GPS diagnostic state")
s=replace(s,"        var lastGpsFix = 0L","        var lastGpsFix = 0L\n        val motionTracker=GpsMotionTracker()\n        val fine=ContextCompat.checkSelfPermission(act,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED","multi-provider tracking")
s=replace(s,"                if(!p0.hasAccuracy() || !p0.accuracy.isFinite() || p0.accuracy>150f) return\n                if (p0.provider == LocationManager.GPS_PROVIDER) lastGpsFix = timestamp\n                else if (lastGpsFix > 0 && timestamp - lastGpsFix < 12000L) return","                if(p0.hasAccuracy() && (!p0.accuracy.isFinite() || p0.accuracy<0f)) return\n                val quality=p0.accuracy.takeIf { p0.hasAccuracy() && it.isFinite() && it>0f } ?: Float.POSITIVE_INFINITY\n                if(p0.provider==LocationManager.GPS_PROVIDER && quality<=50f) lastGpsFix=timestamp\n                else if(p0.provider!=LocationManager.GPS_PROVIDER && lastGpsFix>0 && timestamp-lastGpsFix<6000L && quality>25f) return\n                gpsStatus=\"${p0.provider ?: \"?\"} · \"+if(quality.isFinite()) \"±${quality.roundToInt()} m\" else \"± ? m\"","avoid losing approximate and OEM fixes")
s=replace(s,"                speed = if (p0.hasSpeed() && p0.speed.isFinite() && p0.speed>=0f) (p0.speed * 3.6f).roundToInt() else 0\n                if(p0.provider==LocationManager.GPS_PROVIDER && p0.hasAccuracy() && p0.accuracy<=25f && p0.hasSpeed() && p0.speed.isFinite() && p0.speed>=0f && timestamp-measuredAt in 0L..12000L) {\n                    roadFix=RoadFix(p0.latitude,p0.longitude,p0.accuracy,p0.speed*3.6f,if(p0.hasBearing() && p0.bearing.isFinite()) p0.bearing else null,measuredAt)\n                    if(p0.speed>=2f) { stopSince=0L; if(!motionActive) { motionActive=true; drivingMode=true; if(native3DSupported) drive3D=true } }\n                    else if(p0.speed<.5f) { if(stopSince==0L) stopSince=timestamp; if(timestamp-stopSince>=20000L) motionActive=false }\n                    else stopSince=0L\n                } else { roadFix=null; stopSince=0L }","                val precise=fine && quality<=50f && p0.provider!=LocationManager.NETWORK_PROVIDER\n                val direct=if(precise && p0.hasSpeed() && p0.speed.isFinite() && p0.speed in 0f..100f && (!p0.hasSpeedAccuracy() || p0.speedAccuracyMetersPerSecond<=2f)) p0.speed*3.6f else null\n                val motion=motionTracker.update(p0,measuredAt,precise)\n                gpsDirectSpeed=direct!=null\n                val knownSpeed=direct ?: motion?.kmh\n                speed=knownSpeed?.roundToInt() ?: 0\n                if(precise) {\n                    val heading=if(p0.hasBearing() && p0.bearing.isFinite()) p0.bearing else motion?.bearing\n                    roadFix=RoadFix(p0.latitude,p0.longitude,quality,knownSpeed ?: Float.NaN,heading,measuredAt)\n                    if(knownSpeed!=null && knownSpeed>=7.2f) {\n                        stopSince=0L\n                        if(!motionActive) { motionActive=true; drivingMode=true }\n                    } else if(direct!=null && direct<1.8f) {\n                        if(stopSince==0L) stopSince=timestamp\n                        if(timestamp-stopSince>=20000L) motionActive=false\n                    } else stopSince=0L\n                    if(heading!=null && knownSpeed!=null && knownSpeed>=7.2f) { driveHeading=heading; mapView.mapOrientation=-heading }\n                } else { roadFix=null; stopSince=0L; gpsDirectSpeed=false }\n                if(!gpsDirectSpeed && knownSpeed!=null) gpsStatus+=\" · ~km/h\"","location independent of speed; conservative motion fallback")
s=replace(s,"            for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {","            val providers=availableCarProviders(lm)\n            gpsStatus=if(providers.isEmpty()) \"GPS OFF\" else providers.joinToString(\"/\")+\" …\"\n            for (provider in providers) {","discover available providers")
s=replace(s,"                    lm.requestLocationUpdates(provider, if(provider==LocationManager.GPS_PROVIDER) 1000L else 5000L, 0f, listener)\n                }","                    lm.requestLocationUpdates(provider, if(provider==LocationManager.NETWORK_PROVIDER) 5000L else 1000L, 0f, listener,android.os.Looper.getMainLooper())\n                }.onFailure { gpsStatus=\"$provider · ${it.javaClass.simpleName}\" }","provider errors visible")
s=replace(s,"            delay(30000L)\n            if(act.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) && (lastFixAt==0L || SystemClock.elapsedRealtime()-lastFixAt>30000L)) gpsRequestEpoch++","            delay(120000L)\n            if(act.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) && (lastFixAt==0L || SystemClock.elapsedRealtime()-lastFixAt>120000L)) gpsRequestEpoch++","allow cold satellite acquisition")
s=replace(s,"    val gpsReady = hasLoc && loc != null && lastFixAt > 0L","    val gpsReady = hasLoc && gpsForeground && loc != null && lastFixAt > 0L && SystemClock.elapsedRealtime()-lastFixAt in 0L..12000L","fresh GPS indicator")
s=replace(s,"gpsReady && roadFix?.let { SystemClock.elapsedRealtime()-it.at in 0L..12000L && it.speed<.5f*3.6f }==true","gpsReady && gpsDirectSpeed && roadFix?.let { SystemClock.elapsedRealtime()-it.at in 0L..12000L && it.speed<.5f*3.6f }==true","TV never unlocks on inferred speed")
s=replace(s,"ProSpeedGauge(speed,gpsReady,accent,Modifier.fillMaxSize())","ProSpeedGauge(speed,gpsReady && roadFix?.speed?.isFinite()==true,accent,Modifier.fillMaxSize().clickable { gpsDetails=true })","tap speedometer to diagnose")
s=replace(s,"    if(voiceHelp) ProVoicePanel(","    if(gpsDetails) GpsRecoveryDialog(act,lang,proAccent,gpsStatus,roadFix,motionActive,internetAvailable,roadLimit!=null,{gpsDetails=false},{gpsRequestEpoch++;hasLoc=locationAllowed();initialPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))},{act.tryStart(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))})\n    if(voiceHelp) ProVoicePanel(","GPS diagnostic dialog")
s=replace(s,"    val roadLimit=rememberRoadLimit(if(gpsReady && gpsForeground) roadFix else null,internetAvailable)","    val roadLimit=rememberRoadLimit(if(gpsReady && gpsForeground) roadFix else null,internetAvailable)","keep road lookup with no speed")
# V5.8: automatically use internet when available; preserve offline GPS
s=replace(s,"    val roadLimit=rememberRoadLimit(if(gpsReady && gpsForeground) roadFix else null,internetAvailable)","    val roadLimit=rememberRoadLimit(if(gpsReady && gpsForeground) roadFix else null,internetAvailable,mediaNetworkEpoch)","refresh road data on network transition")
s=replace(s,"    LaunchedEffect(internetAvailable,pendingOfflineAddress) {","    LaunchedEffect(internetAvailable,mediaNetworkEpoch) {\n        if(internetAvailable && hasLoc && gpsForeground && (lastFixAt==0L || SystemClock.elapsedRealtime()-lastFixAt>12000L)) gpsRequestEpoch++\n    }\n    LaunchedEffect(internetAvailable,pendingOfflineAddress) {","reacquire enabled network location automatically")
# V5.9: media recovery, audio-only TV independent of GPS, provider diagnostics
s=replace(s,"    LaunchedEffect(motionActive) { if(motionActive) tvOpen=false }","    // TV audio remains available; video tracks and surface are disabled until stationary evidence is valid.","audio access independent of GPS")
s=replace(s,"            if(cmd.action==\"tv\" && motionActive) { voiceHelp=false; voiceMessage=t(\"tvParked\"); commandSpeaker(voiceMessage); return@voiceAction }\n","","allow audio TV command")
s=replace(s,"            player.setDataSource(source,radioRetry>=2 && !source.contains(\".m3u8\",true))","            player.setDataSource(source,radioRetry>=3 && !source.contains(\".m3u8\",true) && !source.contains(\".mpd\",true),radioRetry)","alternate radio engines and last format fallback")
s=replace(s,"            delay(14000L + radioRetry*5000L)","            delay(25000L + radioRetry*5000L)","allow slow buffers to finish")
s=replace(s,"    DisposableEffect(hasLoc, gpsRequestEpoch, gpsForeground) {","    val gpsFine=ContextCompat.checkSelfPermission(act,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED\n    DisposableEffect(hasLoc, gpsFine, gpsRequestEpoch, gpsForeground) {","restart provider after precise permission upgrade")
s=replace(s,"    LaunchedEffect(hasLoc) {\n        while(hasLoc) {\n            delay(120000L)","    LaunchedEffect(hasLoc,gpsForeground) {\n        var lastProviders=availableCarProviders(act.getSystemService(Context.LOCATION_SERVICE) as LocationManager)\n        var nextRestart=SystemClock.elapsedRealtime()+120000L\n        while(hasLoc && gpsForeground) {\n            delay(5000L)\n            val providers=availableCarProviders(act.getSystemService(Context.LOCATION_SERVICE) as LocationManager)\n            if(providers!=lastProviders){lastProviders=providers;gpsRequestEpoch++;nextRestart=SystemClock.elapsedRealtime()+120000L}\n            if(SystemClock.elapsedRealtime()<nextRestart) continue\n            nextRestart=SystemClock.elapsedRealtime()+120000L","watch GPS provider enabled changes without repeated cold starts")
# V5.10: local diagnostic signals and stream completion recovery
s=replace(s,"            player.setOnErrorListener { _, _, _ ->\n                playing = false; prepared = false; radioStatus=\"Bağlantı kesildi · Tekrar deneniyor\"","            player.setOnErrorListener { _, what, extra ->\n                playing = false; prepared = false; radioStatus=\"${player.engineLabel} · ${player.lastErrorCode.ifBlank { \"$what/$extra\" }} \"","show radio decoder or transport error")
s=replace(s,"else if (!playing) { prepared=false; runCatching { player.reset() }; radioStatus=\"Yayın açılamadı · ▶ tekrar dene\" }","else if (!playing) { prepared=false; runCatching { player.reset() }; radioStatus=(player.lastErrorCode.ifBlank { \"TIMEOUT\" })+\" · ▶\" }","preserve final error code")
# V5.11: preserve precise measurements; recover maps and TV video after verified stop
s=replace(s,"                if(p0.provider==LocationManager.GPS_PROVIDER && quality<=50f) lastGpsFix=timestamp\n                else if(p0.provider!=LocationManager.GPS_PROVIDER && lastGpsFix>0 && timestamp-lastGpsFix<6000L && quality>25f) return","                val incomingPrecise=fine && quality<=50f && p0.provider!=LocationManager.NETWORK_PROVIDER\n                val previous=roadFix\n                if(previous!=null && retainPreciseFix(timestamp-previous.at,previous.accuracy,quality,incomingPrecise)) return\n                if(p0.provider==LocationManager.GPS_PROVIDER && quality<=50f) lastGpsFix=timestamp","prevent weak network fixes overwriting precise fix")
s=replace(s,"                val precise=fine && quality<=50f && p0.provider!=LocationManager.NETWORK_PROVIDER","                val precise=incomingPrecise","share precision classification")
s=replace(s,"                if(!gpsDirectSpeed && knownSpeed!=null) gpsStatus+=\" · ~km/h\"","                if(!gpsDirectSpeed && knownSpeed!=null) gpsStatus+=\" · ~km/h\"\n                if(knownSpeed!=null && knownSpeed>=7.2f && !drivingMode) drivingMode=true","resume automatic follow on measured motion")
s=replace(s,"            if (lastFixAt > 0 && SystemClock.elapsedRealtime() - lastFixAt > 12_000L) speed = 0","            if (lastFixAt > 0 && SystemClock.elapsedRealtime() - lastFixAt > 12_000L) { speed=0; roadFix=null; gpsDirectSpeed=false; stopSince=0L }","clear stale speed and parking evidence")
# V5.13: Google network location, explicit encrypted phone link and default Google Maps
s=replace(s,"    var selectedMap by remember { mutableStateOf(prefs.getString(\"selected_map\", \"internal\") ?: \"internal\") }","    var selectedMap by remember { mutableStateOf(prefs.getString(\"selected_map_v513\", \"com.google.android.apps.maps\") ?: \"com.google.android.apps.maps\") }","Google Maps default selection")
s=replace(s,"prefs.edit().putString(\"selected_map\", pkg).apply()","prefs.edit().putString(\"selected_map_v513\", pkg).apply()","preserve new map selection")
s=replace(s,"        onDispose { runCatching { lm.removeUpdates(listener) } }","        val stopGoogle=if(hasLoc && gpsForeground) startGoogleNetworkLocation(act){listener.onLocationChanged(it)} else ({})\n        onDispose { stopGoogle(); runCatching { lm.removeUpdates(listener) } }","parallel Google network-assisted provider")
s=replace(s,"    var gpsDirectSpeed by remember { mutableStateOf(false) }","    var gpsDirectSpeed by remember { mutableStateOf(false) }\n    var phoneSourceActive by remember { mutableStateOf(false) }","distinguish remote source from local measurement")
s=replace(s,"                if(previous!=null && retainPreciseFix(timestamp-previous.at,previous.accuracy,quality,incomingPrecise)) return","                if(previous!=null && !phoneSourceActive && retainPreciseFix(timestamp-previous.at,previous.accuracy,quality,incomingPrecise)) return\n                if(phoneSourceActive && !incomingPrecise && previous!=null && timestamp-previous.at in 0L..10000L) return\n                phoneSourceActive=false","prefer usable local measurements without overwriting fresh linked fix")
s=replace(s,"    // TV audio remains available; video tracks and surface are disabled until stationary evidence is valid.","    val phoneLink=rememberPhoneLocationLink(act,gpsForeground,if(phoneSourceActive) null else roadFix)\n    LaunchedEffect(phoneLink.received,phoneLink.mode,gpsForeground) {\n        val f=phoneLink.received\n        if(phoneLink.mode!=\"receive\") {\n            if(phoneSourceActive){roadFix=null;lastFixAt=0L;speed=0;phoneSourceActive=false;gpsDirectSpeed=false;stopSince=0L}\n            return@LaunchedEffect\n        }\n        if(!gpsForeground || f==null || SystemClock.elapsedRealtime()-f.at !in 0L..12000L) return@LaunchedEffect\n        val local=roadFix\n        if(!phoneSourceActive && local!=null && SystemClock.elapsedRealtime()-local.at in 0L..6000L) return@LaunchedEffect\n        phoneSourceActive=true;gpsDirectSpeed=false;stopSince=0L\n        loc=GeoPoint(f.lat,f.lon);lastFixAt=f.at;roadFix=f\n        gpsStatus=\"PHONE · ±${f.accuracy.roundToInt()} m\"\n        speed=f.speed.takeIf{it.isFinite()}?.roundToInt()?:0\n        if(f.speed.isFinite() && f.speed>=7.2f){motionActive=true;drivingMode=true;f.bearing?.let{driveHeading=it;mapView.mapOrientation=-it}}\n    }\n    // Phone data is never used to unlock a driver-facing video display.","authenticated phone position fallback")
s=replace(s,"val gpsReady = hasLoc && gpsForeground && loc != null","val gpsReady = (hasLoc || phoneSourceActive) && gpsForeground && loc != null","accept explicitly paired phone fix")
s=replace(s,"        val uri=if(target.isBlank()) Uri.parse(\"geo:0,0\") else Uri.parse(\"google.navigation:q=\"+Uri.encode(target))","        val uri=if(target.isBlank()) Uri.parse(loc?.let{\"geo:${it.latitude},${it.longitude}?z=16\"} ?: \"geo:0,0\") else Uri.parse(\"google.navigation:q=\"+Uri.encode(target))","open Google Maps at known position if available")
s=replace(s,"            val url=if(target.isBlank()) \"https://www.google.com/maps\" else \"https://www.google.com/maps/dir/?api=1&destination=\"+Uri.encode(target)","            val url=if(target.isBlank()) loc?.let{\"https://www.google.com/maps/@?api=1&map_action=map&center=${it.latitude},${it.longitude}&zoom=16\"} ?: \"https://www.google.com/maps\" else \"https://www.google.com/maps/dir/?api=1&destination=\"+Uri.encode(target)","official Maps URL fallback")
s=replace(s,"    fun openRadioDirectory(q:String=\"\")","    var autoGoogleOpened by remember { mutableStateOf(false) }\n    LaunchedEffect(internetAvailable,gpsForeground,selectedMap,tvOpen,musicOpen,radioSearchOpen,gpsDetails,phoneLink.open,phoneLink.mode) {\n        if(internetAvailable && gpsForeground && selectedMap==\"com.google.android.apps.maps\" && !autoGoogleOpened && !tvOpen && !musicOpen && !radioSearchOpen && !gpsDetails && !phoneLink.open && phoneLink.mode==\"off\") {\n            delay(1500L);autoGoogleOpened=true;openGoogleMaps()\n        }\n    }\n    fun openRadioDirectory(q:String=\"\")","automatic Google Maps once on internet, avoid interrupting active media or link")
s=replace(s,"                    \"Google Maps\" to { openGoogleMaps() },","                    \"Google Maps\" to { openGoogleMaps() },\n                    (if(lang==\"tr\") \"Telefon konumu\" else \"Phone location\") to { phoneLink.open=true },","phone link settings entry")
s=replace(s,"    if(gpsDetails) GpsRecoveryDialog(act,lang,proAccent,gpsStatus,roadFix,motionActive,internetAvailable,roadLimit!=null,{gpsDetails=false},{gpsRequestEpoch++;hasLoc=locationAllowed();initialPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))},{act.tryStart(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))})","    if(phoneLink.open) PhoneLocationDialog(phoneLink,act,lang,proAccent)\n    if(gpsDetails) GpsRecoveryDialog(act,lang,proAccent,gpsStatus,roadFix,motionActive,internetAvailable,roadLimit!=null,{gpsDetails=false},{gpsRequestEpoch++;hasLoc=locationAllowed();initialPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))},{act.tryStart(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))},{gpsDetails=false;phoneLink.open=true})","pair from GPS diagnostics")
s=replace(s,"                    T(if(gpsReady) \"● GPS\" else \"○ GPS\",12,","                    T(if(phoneSourceActive && gpsReady) \"● PHONE\" else if(gpsReady) \"● LOC\" else if(internetAvailable) \"● NET · ○ LOC\" else \"○ LOC\",12,","distinguish actual location from connected internet")
s=replace(s,"T(routeInfo.ifBlank { if(gpsReady) t(\"search\") else t(\"gpsMissing\") },11,","T(routeInfo.ifBlank { if(gpsReady) t(\"search\") else if(internetAvailable) (if(lang==\"tr\") \"İnternet bağlı · konum yok\" else \"Online · no location\") else t(\"gpsMissing\") },11,","accurate online status")
# V5.14: radio startup, manual Maps, native receiver and explicit local screen sharing
s=replace(s,"    var autoGoogleOpened by remember { mutableStateOf(false) }\n    LaunchedEffect(internetAvailable,gpsForeground,selectedMap,tvOpen,musicOpen,radioSearchOpen,gpsDetails,phoneLink.open,phoneLink.mode) {\n        if(internetAvailable && gpsForeground && selectedMap==\"com.google.android.apps.maps\" && !autoGoogleOpened && !tvOpen && !musicOpen && !radioSearchOpen && !gpsDetails && !phoneLink.open && phoneLink.mode==\"off\") {\n            delay(1500L);autoGoogleOpened=true;openGoogleMaps()\n        }\n    }","    var mirrorOpen by remember { mutableStateOf(false) }","disable Google Maps automatic launch")
s=replace(s,"val resume = radioFirstLoad && savedUrl != null && !conservativeStartup","val resume = radioFirstLoad && savedUrl != null && (savedUrl.startsWith(\"https://\") || savedUrl.startsWith(\"http://\"))","resume last radio on all compatible dashboards")
s=replace(s,"        if(countryChanged) {\n            stations = withContext(Dispatchers.IO) { fetchWorldRadio(radioCountry,act.applicationContext,true) }\n            if(resume && savedUrl != null && stations.none { it.url == savedUrl }) stations = listOf(RadioStation(savedTitle,savedUrl,\"saved\")) + stations\n            stationIndex = stations.indexOfFirst { it.url == savedUrl }.coerceAtLeast(0)\n            if(resume && stations.isNotEmpty()) playStation(stationIndex)\n        }","        if(countryChanged) {\n            // Restore immediately, before any directory I/O can be cancelled by reconnect.\n            if(resume && savedUrl!=null) {\n                stations=listOf(RadioStation(savedTitle,savedUrl,\"saved\"))\n                stationIndex=0\n                radioRetry=0\n                playStation(0)\n            }\n            val cached=withContext(Dispatchers.IO) { fetchWorldRadio(radioCountry,act.applicationContext,true) }\n            val active=stations.getOrNull(stationIndex)\n            if(cached.isNotEmpty()) {\n                stations=if(active!=null && radioWanted && cached.none{it.url==active.url}) listOf(active)+cached else cached\n                stationIndex=stations.indexOfFirst{it.url==active?.url}.coerceAtLeast(0)\n            }\n        }","restore saved stream before directory refresh")
s=replace(s,"                    (if(lang==\"tr\") \"Telefon konumu\" else \"Phone location\") to { phoneLink.open=true },","                    (if(lang==\"tr\") \"Telefon konumu\" else \"Phone location\") to { phoneLink.open=true },\n                    mirrorText(lang,\"title\") to { mirrorOpen=true },","screen mirroring menu")
s=replace(s,"    if(phoneLink.open) PhoneLocationDialog(phoneLink,act,lang,proAccent)","    if(mirrorOpen) ScreenMirrorDialog(act,lang,proAccent,gpsForeground,{mirrorOpen=false})\n    if(phoneLink.open) PhoneLocationDialog(phoneLink,act,lang,proAccent)","screen mirroring dialog")
# V5.19: Google-only display + official external directions. No bundled map.
def replace_top_level_local(source, marker, body):
    start = source.index(marker)
    end = source.index("\n    }\n", start) + len("\n    }")
    if source.count(marker) != 1:
        raise SystemExit("Ambiguous local block: "+marker)
    return source[:start] + body + source[end:]

s=replace_top_level_local(s, "    fun runSearch(q: String) {", """    fun runSearch(q: String) {
        val cleaned=cleanDestination(q)
        if(cleaned.isBlank()) return
        searchJob?.cancel()
        pendingOfflineAddress=null
        query=cleaned
        routePending=false
        routeInfo=if(launchGoogleDirections(act,cleaned,internetAvailable)) "Google Maps" else t("error")
    }""")
s=replace_top_level_local(s, "    LaunchedEffect(destination, routeRevision, gpsReady, mediaNetworkEpoch, internetAvailable) {", """    // Directions are calculated by the Google Maps app, not a remote routing API.""")
s=replace_top_level_local(s, '    fun openGoogleMaps(target:String="") {', """    fun openGoogleMaps(target:String="") {
        if(!launchGoogleDirections(act,target,internetAvailable)) act.toast(t("error"))
    }""")
s=replace(s, '            mapView.setUseDataConnection(internetAvailable)\n            if(internetAvailable) mapView.tileProvider.clearTileCache()', '            mapView.setUseDataConnection(false)', 'disable unused legacy tile provider')
s=replace(s, '    var selectedMap by remember { mutableStateOf(prefs.getString("selected_map_v513", "com.google.android.apps.maps") ?: "com.google.android.apps.maps") }', '    var selectedMap by remember { mutableStateOf("com.google.android.apps.maps") }', 'Google Maps default')
s=replace_top_level_local(s, "    fun openChosenMap(pkg: String) {", """    fun openChosenMap(pkg: String) {
        if(pkg=="internal") { drivingMode=true }
        else if(pkg=="com.google.android.apps.maps") { if(!launchGoogleDirections(act,"",true))act.toast("Google Maps") }
        else { val intent=act.packageManager.getLaunchIntentForPackage(pkg); if(intent!=null)act.tryStart(intent) else act.toast("Harita uygulaması yüklü değil") }
    }""")
s=replace(s, '(listOf("internal" to "RaSaSeR / OSM") + installed)', '(listOf("internal" to "Google Maps (RaSaSeR)", "com.google.android.apps.maps" to "Google Maps") + installed.filter { it.first!="com.google.android.apps.maps" })', 'map choice names')
s=replace(s, 'if (pkg == "internal" || act.packageManager.getLaunchIntentForPackage(pkg) != null)', 'if (pkg == "internal" || pkg=="com.google.android.apps.maps" || act.packageManager.getLaunchIntentForPackage(pkg) != null)', 'Google Maps URL fallback even if app missing')
# Premium layout may already have removed this legacy label; normalize every remaining occurrence.
s=s.replace('"○ Offline · Cache"', '"○ Offline"')
assert '"○ Offline · Cache"' not in s
# Prevent the retained legacy controller from fetching map tiles even at startup.
s=s.replace('setUseDataConnection(true)', 'setUseDataConnection(false)')
assert 'setUseDataConnection(true)' not in s
# Preserve speed-based camera zoom but not the independent map engine.
s=replace(s, "    // ---------- UI ----------", """    LaunchedEffect(roadFix?.speed,drivingMode) {
        val kmh=roadFix?.speed
        if(drivingMode && kmh!=null && kmh.isFinite())driveZoom=drivingZoom(kmh,driveZoom)
    }
    // ---------- UI ----------""", "speed-adaptive Google camera")

# V5.20: direct Google Maps, no map SDK or API key.
needle='gpsReady, { drive3DReady=it })'
assert s.count(needle)==2, "Both dashboard navigation panels"
s=s.replace(needle,'gpsReady, { drive3DReady=it },lang,internetAvailable)')
# No controls pretending to operate an embedded map. Retain GPS locate.
s="\n".join(line for line in s.split("\n") if not any(x in line for x in ['MapBtn("+")','MapBtn("−")','MapBtn(if(drive3DReady)']))
s=s.replace('if (drivingMode && gpsReady && !drive3DReady) {','if (false && drivingMode && gpsReady && !drive3DReady) {')
# No attribution for a map that is not drawn; independent OSM camera/road data remains.
s=s.replace('© OpenStreetMap','').replace('©OpenStreetMap','')
s=s.replace('"Google Maps (RaSaSeR)"','"RaSaSeR"')
s=s.replace('MapBtn("G") { openChosenMap(selectedMap) }','MapBtn("G") { openGoogleMaps() }')
s=s.replace('Bu cihazda uyumlu 2D sürüş modu kullanılıyor','3D görünüm Google Maps uygulamasında')


# V5.21: reference dashboard uses shared live state and original action callbacks.
# Keep the entire former pro dashboard as a selectable driving view.
premium_tiles=r'''
        var projectionInfo by remember { mutableStateOf("") }
        var carPlayPackage by remember { mutableStateOf(prefs.getString("carplay_receiver_pkg","").orEmpty()) }
        var androidAutoPackage by remember { mutableStateOf(prefs.getString("android_auto_receiver_pkg","").orEmpty()) }
        val carPlayLabel=remember(carPlayPackage,gpsForeground) { ProjectionReceivers.label(act,carPlayPackage) }
        val androidAutoLabel=remember(androidAutoPackage,gpsForeground) { ProjectionReceivers.label(act,androidAutoPackage) }
        fun chooseProjection(title:String) {
            if(motionActive) act.toast(ProjectionReceivers.text(lang,"park"))
            else { proMenu=false; projectionInfo=title }
        }
        fun openProjection(title:String) {
            if(motionActive) { act.toast(ProjectionReceivers.text(lang,"park"));return }
            val pkg=if(title=="Apple CarPlay") carPlayPackage else androidAutoPackage
            if(pkg.isNotBlank() && ProjectionReceivers.open(act,pkg)) return
            if(pkg.isNotBlank()) act.toast(ProjectionReceivers.text(lang,"unavailable"))
            chooseProjection(title)
        }
        fun saveProjection(title:String,pkg:String) {
            if(title=="Apple CarPlay") {
                carPlayPackage=pkg
                prefs.edit().putString("carplay_receiver_pkg",pkg).apply()
            } else {
                androidAutoPackage=pkg
                prefs.edit().putString("android_auto_receiver_pkg",pkg).apply()
            }
            projectionInfo=""
        }
        LaunchedEffect(motionActive) {
            if(motionActive && projectionInfo in listOf("Apple CarPlay","Android Auto","connections")) projectionInfo=""
        }
        val leftScroll=rememberScrollState()
        val rightScroll=rememberScrollState()
        val singleScroll=rememberScrollState()
        fun setTileHome(value:Boolean) {
            if(value) { projectionInfo=""; scope.launch { leftScroll.scrollTo(0);rightScroll.scrollTo(0);singleScroll.scrollTo(0) } }
        }
        val radarSummary=when {
            !gpsReady -> t("gpsMissing")
            !internetAvailable -> mediaLabel(lang,"offline")
            nearbyCamera!=null -> t("radarDistance")
            cameras.isEmpty() -> PremiumUiRules.label(lang,"radarMissing")
            else -> PremiumUiRules.label(lang,"radarNearNone")
        }
        if(proDashboard) {
            val gold=Color(0xFFE5C158)
            val muted=Color(0xFFB7B9BE)
            @Composable
            fun PremiumTile(title:String,description:String,kind:String,modifier:Modifier,onTap:()->Unit) {
                val shape=RoundedCornerShape(14.dp)
                Column(modifier.clip(shape).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF292C30),Color(0xFF15171A))))
                    .border(1.dp,Color(0xFF77736A),shape).clickable(onClick=onTap).padding(5.dp),
                    verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                    if(kind=="limit") {
                        Box(Modifier.size(31.dp).background(Color(0xFFF2F5F6),androidx.compose.foundation.shape.CircleShape)
                            .border(3.dp,Color(0xFFE44444),androidx.compose.foundation.shape.CircleShape),contentAlignment=Alignment.Center) {
                            Text(roadLimit?.let{(if(it.estimated)"~" else "")+it.kmh} ?: "—",fontSize=13.sp,fontWeight=androidx.compose.ui.text.font.FontWeight.Bold,color=Color(0xFF14202A))
                        }
                    } else CarUiIcon(kind,gold,Modifier.size(27.dp))
                    Spacer(Modifier.height(3.dp))
                    Text(title,color=Color.White,fontWeight=androidx.compose.ui.text.font.FontWeight.Bold,fontSize=13.sp,maxLines=2,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                    if(description.isNotBlank()) Text(description,color=muted,fontSize=10.sp,maxLines=2,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            @Composable
            fun PremiumGrid(across:Int,tileHeight:androidx.compose.ui.unit.Dp,tiles:List<@Composable (Modifier)->Unit>) {
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    tiles.chunked(across).forEach { group ->
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                            group.forEach { tile -> tile(Modifier.weight(1f).heightIn(min=tileHeight)) }
                        }
                    }
                }
            }
            @Composable
            fun PremiumStatusAndProjection(tileHeight:androidx.compose.ui.unit.Dp) {
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        PremiumTile(t("gpsspeed"),if(gpsReady && roadFix?.speed?.isFinite()==true) (if(gpsDirectSpeed) "" else "~")+speed+" km/h" else t("gpsMissing"),"locate",Modifier.weight(1f).heightIn(min=tileHeight)) { gpsDetails=true }
                        PremiumTile(PremiumUiRules.label(lang,"limit"),roadLimit?.let{"OSM · "+(if(it.cached)mediaLabel(lang,"offline") else mediaLabel(lang,"signs"))} ?: mediaLabel(lang,"noLimit"),"limit",Modifier.weight(1f).heightIn(min=tileHeight)) { projectionInfo="limit" }
                        PremiumTile(t("route"),destinationLabel.ifBlank { routeInfo.ifBlank { "Google Maps" } },"navigation",Modifier.weight(1f).heightIn(min=tileHeight)) { openGoogleMaps() }
                    }
                    Text((if(gpsReady) "● GPS" else "○ GPS")+"  •  "+(if(internetAvailable) "● NET" else "○ NET"),color=gold,fontSize=11.sp,modifier=Modifier.align(Alignment.CenterHorizontally))
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        PremiumTile("Apple CarPlay",carPlayLabel ?: ProjectionReceivers.text(lang,"choose"),"phone",Modifier.weight(1f).heightIn(min=tileHeight)) { openProjection("Apple CarPlay") }
                        PremiumTile("Android Auto",androidAutoLabel ?: ProjectionReceivers.text(lang,"choose"),"navigation",Modifier.weight(1f).heightIn(min=tileHeight)) { openProjection("Android Auto") }
                        PremiumTile(PremiumUiRules.label(lang,"standalone"),PremiumUiRules.label(lang,"connections"),"apps",Modifier.weight(1f).heightIn(min=tileHeight)) { if(!motionActive){projectionInfo="connections"}else act.toast(ProjectionReceivers.text(lang,"park")) }
                    }
                }
            }
            @Composable
            fun PremiumMediaAndUtilities(across:Int,tileHeight:androidx.compose.ui.unit.Dp) {
                PremiumGrid(across,tileHeight,listOf(
                    { tileModifier -> PremiumTile(t("music"),when(lang){"tr"->"Yerel müzik";"de"->"Lokale Musik";"es"->"Música local";"ar"->"موسيقى محلية";"ja"->"ローカル音楽";else->"Local music"},"music",tileModifier) { musicOpen=true } },
                    { tileModifier -> PremiumTile(t("radio"),radioStatus.ifBlank{stations.getOrNull(stationIndex)?.title ?: t("noStations")},"radio",tileModifier) { openRadioDirectory() } },
                    { tileModifier -> PremiumTile(t("tv"),when(lang){"tr"->"Canlı yayın";"de"->"Live-Sender";"es"->"Emisiones en directo";"ar"->"بث مباشر";"ja"->"ライブ配信";else->"Live streams"},"tv",tileModifier) { tvVoiceQuery=""; tvOpen=true } },
                    { tileModifier -> PremiumTile(t("radar"),radarSummary,"radar",tileModifier) { projectionInfo="radar" } },
                    { tileModifier -> PremiumTile(when(lang){"tr"->"Hava Durumu";"de"->"Wetter";"es"->"Tiempo";"ar"->"الطقس";"ja"->"天気";else->"Weather"},proWeather?.let { "${it.temperature.roundToInt()}°C · "+weatherText(it.code,lang) } ?: t("loading"),"weather",tileModifier) { projectionInfo="weather" } }
                ))
            }
            Column(Modifier.fillMaxSize().background(Color(0xFF0B0C0E)).padding(7.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    ProButton("☎",gold) { act.tryStart(Intent(Intent.ACTION_DIAL)) }
                    Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                        T("RaSaSeR",23,gold,true)
                        T("CAR LAUNCHER PREMIUM",10,gold,true)
                    }
                    ProButton("ᛒ",gold) { act.tryStart(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                    ProButton("⚙",gold) { proMenu=true }
                }
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    if(maxWidth>=760.dp) {
                        val tileHeight=PremiumUiRules.landscapeTileDp(maxHeight.value).dp
                        Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(leftScroll),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                PremiumStatusAndProjection(tileHeight)
                            }
                            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rightScroll),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                PremiumMediaAndUtilities(3,tileHeight)
                            }
                        }
                    } else {
                        val compactColumns=if(maxWidth<480.dp)2 else 3
                        Column(Modifier.fillMaxSize().verticalScroll(singleScroll),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            PremiumStatusAndProjection(100.dp)
                            PremiumMediaAndUtilities(compactColumns,100.dp)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().height(49.dp),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    ProDockItem("home",t("home"),gold,Modifier.weight(1f)) { setTileHome(true) }
                    ProDockItem("🎙","RaSaSeR AI",gold,Modifier.weight(1f)) { voiceMessage=""; voiceHelp=!motionActive; startProVoice() }
                    ProDockItem("▦",t("apps"),gold,Modifier.weight(1f)) { addingShortcut=false; showApps=true }
                    ProDockItem("🚗",PremiumUiRules.label(lang,"vehicle"),gold,Modifier.weight(1f)) { projectionInfo="vehicle" }
                }
            }
        } else '''
s=replace(s,"        Column(Modifier.fillMaxSize().background(Color(0xFF090F19)).padding(5.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {",
premium_tiles+"Column(Modifier.fillMaxSize().background(Color(0xFF090F19)).padding(5.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {","premium connected tiles")
s=replace(s,'                    T("RaSaSeR",14,accent,true)',
'''                    Text("RaSaSeR",color=accent,fontSize=14.sp,modifier=Modifier.clickable { setTileHome(true) }.padding(5.dp))''',"return to tile dashboard")
s=replace(s,'        if(proMenu) ProSettingsDialog(',
'''        if(projectionInfo.isNotBlank()) {
            val premiumGold=Color(0xFFE5C158)
            androidx.compose.material3.MaterialTheme(colorScheme=androidx.compose.material3.darkColorScheme(
                primary=premiumGold,surface=Color(0xFF17191C),onSurface=Color.White,surfaceVariant=Color(0xFF25282D),onSurfaceVariant=Color(0xFFCED0D3))) {
                if(projectionInfo in listOf("Apple CarPlay","Android Auto") && !motionActive) {
                    val title=projectionInfo
                    ProjectionReceiverDialog(act,lang,title,if(title=="Apple CarPlay")carPlayPackage else androidAutoPackage,
                        { pkg -> saveProjection(title,pkg) },{projectionInfo=""})
                } else if(projectionInfo in listOf("weather","radar","limit","vehicle","connections")) {
                    val title=when(projectionInfo) {
                        "weather" -> when(lang){"tr"->"Hava Durumu";"de"->"Wetter";"es"->"Tiempo";"ar"->"الطقس";"ja"->"天気";else->"Weather"}
                        "radar" -> t("radar")
                        "limit" -> PremiumUiRules.label(lang,"limit")
                        "vehicle" -> PremiumUiRules.label(lang,"vehicle")
                        else -> PremiumUiRules.label(lang,"connections")
                    }
                    AlertDialog(onDismissRequest={projectionInfo=""},containerColor=Color(0xFF17191C),
                        title={Text(title,color=premiumGold)},
                        text={
                            Column(Modifier.fillMaxWidth().heightIn(max=260.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                                when(projectionInfo) {
                                    "weather" -> ProWeatherPanel(proWeather,placeName,lang,premiumGold,Modifier.fillMaxWidth())
                                    "radar" -> {
                                        Text(radarSummary,color=Color.White)
                                        Text(PremiumUiRules.label(lang,"radarNote"),color=Color(0xFFB7B9BE),fontSize=12.sp)
                                        Text((if(gpsReady)"● GPS" else "○ GPS")+"  •  "+(if(internetAvailable)"● NET" else "○ NET"),color=premiumGold)
                                    }
                                    "limit" -> {
                                        Text(roadLimit?.let{(if(it.estimated)"~" else "")+it.kmh+" km/h"} ?: "—",color=premiumGold,fontSize=32.sp)
                                        Text(roadLimit?.let{roadLimitMessage(it,lang)} ?: when{!gpsReady->t("gpsMissing");!internetAvailable->mediaLabel(lang,"offline");else->mediaLabel(lang,"noLimit")},color=Color.White)
                                    }
                                    "vehicle" -> {
                                        Text(t("gpsspeed")+" · "+(if(gpsReady && roadFix?.speed?.isFinite()==true)"$speed km/h" else "—"),color=Color.White,fontSize=20.sp)
                                        Text(PremiumUiRules.label(lang,"limit")+" · "+(roadLimit?.let{(if(it.estimated)"~" else "")+it.kmh+" km/h"} ?: "—"),color=Color.White)
                                        Text((if(gpsReady)"● GPS" else "○ GPS")+"  •  "+(if(internetAvailable)"● NET" else "○ NET"),color=premiumGold)
                                        Text(PremiumUiRules.label(lang,"obd"),color=Color(0xFFB7B9BE))
                                        TextButton(onClick={projectionInfo="";gpsDetails=true}){Text("GPS")}
                                    }
                                    "connections" -> {
                                        Text(PremiumUiRules.label(lang,"standalone"),color=Color.White)
                                        TextButton(onClick={projectionInfo="";if(!motionActive)phoneLink.open=true else act.toast(ProjectionReceivers.text(lang,"park"))}){Text(PremiumUiRules.label(lang,"phoneLocation"))}
                                        TextButton(onClick={projectionInfo="";if(!motionActive)mirrorOpen=true else act.toast(ProjectionReceivers.text(lang,"park"))}){Text(PremiumUiRules.label(lang,"shareScreen"))}
                                    }
                                    else -> Unit
                                }
                            }
                        },
                        confirmButton={TextButton(onClick={projectionInfo=""}){Text(t("close"),color=premiumGold)}})
                }
            }
        }
        if(proMenu) ProSettingsDialog(''',"projection and live weather dialogs")
s=replace(s,'                    switchLabel to { prefs.edit().putBoolean("pro_dashboard_v47",false).apply(); act.recreate() },',
'''                    ("Apple CarPlay · "+ProjectionReceivers.text(lang,"choose")) to { chooseProjection("Apple CarPlay") },
                    ("Android Auto · "+ProjectionReceivers.text(lang,"choose")) to { chooseProjection("Android Auto") },
                    (when(lang){"tr"->"Premium kutucuklar";"de"->"Premium-Kacheln";"es"->"Mosaicos premium";"ar"->"مربعات مميزة";"ja"->"プレミアムタイル";else->"Premium tiles"}) to { setTileHome(true) },
                    (when(lang){"tr"->"Sürüş ekranı";"de"->"Fahransicht";"es"->"Panel de conducción";"ar"->"لوحة القيادة";"ja"->"走行画面";else->"Driving dashboard"}) to { setTileHome(false) },
                    switchLabel to { prefs.edit().putBoolean("pro_dashboard_v47",false).apply(); act.recreate() },''',"preserve both dashboard layouts")

# V5.24: startup lifecycle, safe restore, explicit HOME role and diagnostics.
s=replace(s,"    LaunchedEffect(Unit) { delay(2500L); dashboardStarted=true; delay(18000L); StartupHealth.stable(act) }","    var startupForeground by remember { mutableStateOf(act.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) }\n    DisposableEffect(act) {\n        val observer=androidx.lifecycle.LifecycleEventObserver { _,event ->\n            when(event) {\n                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> { StartupHealth.foreground(act); startupForeground=true }\n                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> startupForeground=false\n                androidx.lifecycle.Lifecycle.Event.ON_STOP -> StartupHealth.background(act)\n                else -> Unit\n            }\n        }\n        act.lifecycle.addObserver(observer)\n        onDispose { act.lifecycle.removeObserver(observer) }\n    }\n    LaunchedEffect(startupForeground) {\n        if(!startupForeground) return@LaunchedEffect\n        androidx.compose.runtime.withFrameNanos { }\n        if(!dashboardStarted) {\n            delay(StartupRules.warmupMillis(conservativeStartup,StartupHealth.recovery))\n            dashboardStarted=true\n        }\n        delay(StartupRules.HEALTHY_FOREGROUND_MILLIS)\n        if(act.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) StartupHealth.stable(act)\n    }","foreground-only first frame and startup stabilization")
s=replace(s,"    fun requestHomeRoleIfNeeded() {\n        if (android.os.Build.VERSION.SDK_INT >= 29) {\n            val roles = act.getSystemService(RoleManager::class.java)\n            if (roles?.isRoleAvailable(RoleManager.ROLE_HOME) == true &&\n                !roles.isRoleHeld(RoleManager.ROLE_HOME)) {\n                homeRoleRequest.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))\n            }\n        } else {\n            act.tryStart(Intent(Settings.ACTION_HOME_SETTINGS))\n        }\n    }\n\n    LaunchedEffect(Unit) {\n        if (!prefs.getBoolean(\"home_prompted\", false)) {\n            prefs.edit().putBoolean(\"home_prompted\", true).apply()\n            requestHomeRoleIfNeeded()\n        }\n    }","    fun requestHomeRoleIfNeeded() {\n        runCatching {\n            if (android.os.Build.VERSION.SDK_INT >= 29) {\n                val roles=act.getSystemService(RoleManager::class.java)\n                if(roles!=null && roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME))\n                    homeRoleRequest.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))\n                else act.tryStart(Intent(Settings.ACTION_HOME_SETTINGS))\n            } else act.tryStart(Intent(Settings.ACTION_HOME_SETTINGS))\n        }.onFailure { runCatching { act.tryStart(Intent(Settings.ACTION_HOME_SETTINGS)) } }\n    }\n    // Default home is selected explicitly in settings. No first-frame role prompt.","explicit default home with fallback")
s=replace(s,"        if (!prefs.getBoolean(\"initial_permissions_requested_v32\", false)) {","        if (!StartupHealth.recovery && !prefs.getBoolean(\"initial_permissions_requested_v32\", false)) {\n            delay(700L)","guard startup permission dialog")
s=replace(s,"            if (missing.isNotEmpty()) initialPermissionLauncher.launch(missing.toTypedArray())","            if (missing.isNotEmpty()) { runCatching { initialPermissionLauncher.launch(missing.toTypedArray()) } }","permission prompt exception guard")
s=replace(s,"val resume = radioFirstLoad && savedUrl != null && (savedUrl.startsWith(\"https://\") || savedUrl.startsWith(\"http://\"))","val restore = radioFirstLoad && StartupRules.savedStream(savedUrl)\n        val resume = restore && StartupRules.autoResume(prefs.getBoolean(\"radio_auto_resume_v524\",!conservativeStartup),StartupHealth.recovery,savedUrl)","restore last station without autoplay during recovery")
s=replace(s,"            if(resume && savedUrl!=null) {","            if(restore && savedUrl!=null) {","restore saved station metadata")
s=replace(s,"                playStation(0)\n            }\n            val cached=","                if(resume) playStation(0)\n            }\n            val cached=","only play when startup policy allows")
s=replace(s,"if(active!=null && radioWanted && cached.none{it.url==active.url})","if(active!=null && (radioWanted || active.url==savedUrl) && cached.none{it.url==active.url})","preserve paused restored station in cache")
s=replace(s,"if(active != null && radioWanted && fresh.none { it.url == active.url })","if(active != null && (radioWanted || active.url==savedUrl) && fresh.none { it.url == active.url })","preserve paused restored station in live directory")
s=replace(s,"val commandSpeaker=rememberProSpeaker(act,lang)","val commandSpeaker=rememberProSpeaker(act,lang,dashboardStarted)","defer optional TTS engine")
s=replace(s,"                    t(\"home\") to { requestHomeRoleIfNeeded() },","                    StartupHealth.text(lang,\"home\") to { requestHomeRoleIfNeeded() },","label default home accurately")
s=replace(s,"                    (\"Apple CarPlay · \"+ProjectionReceivers.text(lang,\"choose\")) to { chooseProjection(\"Apple CarPlay\") },","                    StartupHealth.text(lang,\"diagnostics\") to { StartupHealth.report(act) },\n                    (StartupHealth.text(lang,\"radio\")+\" · \"+StartupHealth.text(lang,if(prefs.getBoolean(\"radio_auto_resume_v524\",!conservativeStartup))\"on\" else \"off\")) to {\n                        val current=prefs.getBoolean(\"radio_auto_resume_v524\",!conservativeStartup)\n                        prefs.edit().putBoolean(\"radio_auto_resume_v524\",!current).apply()\n                    },\n                    (\"Apple CarPlay · \"+ProjectionReceivers.text(lang,\"choose\")) to { chooseProjection(\"Apple CarPlay\") },","startup settings and explicit radio preference")
s=replace(s,"                    Text((if(gpsReady) \"● GPS\" else \"○ GPS\")+\"  •  \"+(if(internetAvailable) \"● NET\" else \"○ NET\"),color=gold,fontSize=11.sp,modifier=Modifier.align(Alignment.CenterHorizontally))","                    Text((if(gpsReady) \"● GPS\" else \"○ GPS\")+\"  •  \"+(if(internetAvailable) \"● NET\" else \"○ NET\"),color=gold,fontSize=11.sp,modifier=Modifier.align(Alignment.CenterHorizontally))\n                    if(StartupHealth.recovery) Text(StartupHealth.text(lang,\"recovery\"),color=gold,fontSize=11.sp,modifier=Modifier.align(Alignment.CenterHorizontally))","show real recovery state")

# V5.26: premium-only layout; content engines retained from tested V524.
s=replace(s,"    val proDashboard=remember { prefs.getBoolean(\"pro_dashboard_v47\",true) }","    val proDashboard=true\n    LaunchedEffect(Unit) { prefs.edit().putBoolean(\"pro_dashboard_v47\",true).putBoolean(\"premium_tiles_home\",true).putInt(\"pro_theme_v48\",1).apply() }","lock approved premium dashboard regardless of saved preference")
s=replace(s,"                \"classic\" -> { prefs.edit().putBoolean(\"pro_dashboard_v47\",false).apply(); act.recreate() }","                \"classic\" -> { act.toast(PremiumUiRules.label(lang,\"premium\")) }","prevent voice command switching to old theme")
s=replace(s,"                \"pro\" -> { prefs.edit().putBoolean(\"pro_dashboard_v47\",true).apply(); act.recreate() }","                \"pro\" -> { act.toast(PremiumUiRules.label(lang,\"premium\")) }","avoid premium recreation")
s=replace(s,"    val proAccent=listOf(Color(0xFF48BDF8),Color(0xFFD4B996),Color(0xFF3DDC84),Color(0xFFC29BFF))[proTheme.coerceIn(0,3)]","    val proAccent=Color(0xFFE5C158)","lock gold accent for premium panels")
s=replace(s,"    fun setProTheme(index:Int) { proTheme=index.coerceIn(0,3); prefs.edit().putInt(\"pro_theme_v48\",proTheme).apply() }","    fun setProTheme(index:Int) { act.toast(PremiumUiRules.label(lang,\"premium\")) }","prevent theme cycling via voice")
s=replace(s,"                    t(\"themes\") to { setProTheme((proTheme+1)%4) },\n","","remove old theme switch from settings")
s=replace(s,"                    (when(lang){\"tr\"->\"Premium kutucuklar\";\"de\"->\"Premium-Kacheln\";\"es\"->\"Mosaicos premium\";\"ar\"->\"مربعات مميزة\";\"ja\"->\"プレミアムタイル\";else->\"Premium tiles\"}) to { setTileHome(true) },\n","","remove redundant premium mode selection")
s=replace(s,"                    (when(lang){\"tr\"->\"Sürüş ekranı\";\"de\"->\"Fahransicht\";\"es\"->\"Panel de conducción\";\"ar\"->\"لوحة القيادة\";\"ja\"->\"走行画面\";else->\"Driving dashboard\"}) to { setTileHome(false) },\n","","remove old driving view selection")
s=replace(s,"                    switchLabel to { prefs.edit().putBoolean(\"pro_dashboard_v47\",false).apply(); act.recreate() },\n","","remove legacy dashboard menu entry")
assert 'if(tileHome && !motionActive)' not in s
assert 'setTileHome(false)' not in s
assert 'putBoolean("pro_dashboard_v47",false)' not in s


# V5.27: voice connections, unified road snapshot and explicitly paired phone GPS.
s=replace(s,"    var phoneSourceActive by remember { mutableStateOf(false) }","    var phoneSourceActive by remember { mutableStateOf(false) }\n    var linkedPhonePriority by remember { mutableStateOf(false) }","linked phone priority state")
s=replace(s,"                if(phoneSourceActive && !incomingPrecise && previous!=null && timestamp-previous.at in 0L..10000L) return","                if(phoneSourceActive && (linkedPhonePriority || !incomingPrecise) && previous!=null && timestamp-previous.at in 0L..10000L) return","preserve fresh paired phone location")
s=replace(s,"        val f=phoneLink.received\n        if(phoneLink.mode!=\"receive\") {","        val f=phoneLink.received\n        linkedPhonePriority=phoneLink.mode==\"receive\"\n        if(phoneLink.mode!=\"receive\") {","explicit receive preference")
s=replace(s,"        val local=roadFix\n        if(!phoneSourceActive && local!=null && SystemClock.elapsedRealtime()-local.at in 0L..6000L) return@LaunchedEffect","        // A fresh, explicitly paired phone fix is preferred; local GPS recovers when it expires.","phone GPS primary source")
s=replace(s,"launchGoogleDirections(act,cleaned,internetAvailable)","launchGoogleDirections(act,cleaned,internetAvailable,roadFix.takeIf{phoneSourceActive})","linked phone origin for official Maps URL")
s=replace(s,"launchGoogleDirections(act,target,internetAvailable)","launchGoogleDirections(act,target,internetAvailable,roadFix.takeIf{phoneSourceActive})","linked phone map center")
s=replace_top_level_local(s, "    LaunchedEffect(hasLoc, internetAvailable) {", "    // Road and camera data are now fetched together from the current trusted fix.")
s=replace_top_level_local(s, "    LaunchedEffect(loc, cameras) {", "    // Camera selection follows the shared road-data snapshot below.")
s=replace(s,"    val roadLimit=rememberRoadLimit(if(gpsReady && gpsForeground) roadFix else null,internetAvailable,mediaNetworkEpoch)","    val roadData=rememberConnectedRoadData(if(gpsReady && gpsForeground) roadFix else null,internetAvailable,mediaNetworkEpoch)\n    val roadLimit=roadData.limit\n    val radarVoiceText=when {\n        !gpsReady -> t(\"gpsMissing\")\n        roadData.cameras==null -> if(internetAvailable) PremiumUiRules.label(lang,\"radarMissing\") else mediaLabel(lang,\"offline\")\n        nearbyCamera!=null -> PremiumUiRules.label(lang,\"radarNear\")\n        else -> PremiumUiRules.label(lang,\"radarNearNone\")\n    }\n    LaunchedEffect(roadData.cameras,roadFix,gpsReady) {\n        val f=roadFix\n        val available=roadData.cameras\n        cameras=available.orEmpty()\n        val nearest=if(gpsReady && f!=null && available!=null) available.minByOrNull{distanceToCameraMetres(f.lat,f.lon,it)} else null\n        val near=if(nearest!=null && f!=null && distanceToCameraMetres(f.lat,f.lon,nearest)<=500f) nearest else null\n        nearbyCamera=near\n        if(near!=null && f!=null && f.speed.isFinite() && f.speed>2f && !roadData.cached) radarSpeaker.announce(near,lang)\n    }","live joined OSM road and camera feed, including phone fixes")
s=replace(s,"    SideEffect {\n        voiceHandler[0]=voiceAction@{ raw ->","    val premiumAction=remember { arrayOf<(String)->Unit>({}) }\n    SideEffect {\n        voiceHandler[0]=voiceAction@{ raw ->","shared voice to premium callbacks")
s=replace(s,"            val cmd=CarVoiceCommands.parse(raw)\n            voiceTranscript=raw","            val cmd=CarVoiceCommands.parse(raw)\n            val installedMatch=if(cmd.action==\"unknown\") runCatching {\n                val pm=act.packageManager\n                pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)\n                    .filter{CarVoiceCommands.norm(it.loadLabel(pm).toString())==CarVoiceCommands.norm(cmd.arg)}\n                    .map{it.activityInfo.packageName}.distinct().singleOrNull()\n            }.getOrNull() else null\n            voiceTranscript=raw","resolve any exact installed app label")
s=replace(s,"voiceHelp=!motionActive && cmd.action in listOf(\"help\",\"unknown\",\"weather\",\"speed\",\"radar\")","voiceHelp=!motionActive && installedMatch==null && cmd.action in listOf(\"help\",\"unknown\",\"weather\",\"speed\",\"radar\",\"limit\")","voice information on safe screen")
s=replace(s,"                \"radar\" -> roadLimit?.let { roadLimitMessage(it,lang) } ?: if(nearbyCamera==null) t(\"inactive\") else t(\"radarDistance\")","                \"radar\" -> radarVoiceText\n                \"limit\" -> roadLimit?.let{roadLimitMessage(it,lang)} ?: if(gpsReady) mediaLabel(lang,\"noLimit\") else t(\"gpsMissing\")","separate spoken radar and speed limit")
s=replace(s,"                \"unknown\" -> VoiceUi.word(lang,\"unknown\")","                \"unknown\" -> if(installedMatch!=null)VoiceUi.word(lang,\"received\") else VoiceUi.word(lang,\"unknown\")","acknowledge actual installed app")
s=replace(s,"val match=stations.indexOfFirst { CarVoiceCommands.norm(it.title)==CarVoiceCommands.norm(cmd.arg) }","val match=CarVoiceCommands.mediaMatch(cmd.arg,stations.map{it.title})","radio variant matching")
s=replace(s,"                \"map\" -> { drivingMode=true; navSel=\"route\"; loc?.let { mapView.controller.setCenter(it) } }","                \"map\" -> openGoogleMaps()","voice map launches working Google Maps")
s=replace(s,"                \"route\" -> if(cmd.arg.isNotBlank()) runSearch(cmd.arg) else { navSel=\"route\"; drivingMode=true }","                \"route\" -> if(cmd.arg.isNotBlank()) runSearch(cmd.arg) else openGoogleMaps()","voice route uses actual Maps")
s=replace(s,"                \"settings\" -> act.tryStart(Intent(Settings.ACTION_SETTINGS))","                \"settings\",\"vehicle\",\"carplay\",\"androidAuto\",\"connections\",\"phoneGps\",\"mirror\" -> premiumAction[0](cmd.action)\n                \"wifi\" -> if(!motionActive)act.tryStart(Intent(Settings.ACTION_WIFI_SETTINGS)) else act.toast(ProjectionReceivers.text(lang,\"park\"))\n                \"volumeUp\",\"volumeDown\" -> runCatching {\n                    val audio=act.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager\n                    audio.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,if(cmd.action==\"volumeUp\")android.media.AudioManager.ADJUST_RAISE else android.media.AudioManager.ADJUST_LOWER,android.media.AudioManager.FLAG_SHOW_UI)\n                }.let{Unit}","connect assistant to working dashboard actions and media volume")
s=replace(s,"                \"home\" -> { navSel=\"home\"; tvOpen=false; musicOpen=false; radioSearchOpen=false; showApps=false; mapChoiceOpen=false; widgetsOpen=false }","                \"home\" -> { navSel=\"home\"; tvOpen=false; musicOpen=false; radioSearchOpen=false; showApps=false; mapChoiceOpen=false; widgetsOpen=false; premiumAction[0](\"home\") }","voice home resets same premium dashboard")
s=replace(s,"                \"radar\" -> act.toast(if(nearbyCamera==null) t(\"inactive\") else t(\"radarDistance\"))","                \"radar\",\"limit\" -> act.toast(voiceMessage)","consistent actual network status")
s=replace(s,"else -> { val installed=shortcutPkgs.firstOrNull { pkg -> runCatching { CarVoiceCommands.norm(act.packageManager.getApplicationLabel(act.packageManager.getApplicationInfo(pkg,0)).toString())==CarVoiceCommands.norm(cmd.arg) }.getOrDefault(false) }; if(installed!=null) act.launchPkg(installed) else { voiceHelp=true; act.toast(t(\"notfound\")) } }","else -> { if(installedMatch!=null && !motionActive) act.launchPkg(installedMatch) else if(installedMatch!=null) act.toast(ProjectionReceivers.text(lang,\"park\")) else { voiceHelp=!motionActive; act.toast(t(\"notfound\")) } }","open exact installed apps, not only shortcuts")
s=replace(s,"        val radarSummary=when {\n            !gpsReady -> t(\"gpsMissing\")\n            !internetAvailable -> mediaLabel(lang,\"offline\")\n            nearbyCamera!=null -> t(\"radarDistance\")\n            cameras.isEmpty() -> PremiumUiRules.label(lang,\"radarMissing\")\n            else -> PremiumUiRules.label(lang,\"radarNearNone\")\n        }","        val radarSummary=radarVoiceText\n        SideEffect {\n            premiumAction[0]={ action ->\n                when(action){\n                    \"home\" -> {proMenu=false;setTileHome(true)}\n                    \"vehicle\" -> if(!motionActive)projectionInfo=\"vehicle\" else act.toast(ProjectionReceivers.text(lang,\"park\"))\n                    \"settings\" -> if(!motionActive)proMenu=true else act.toast(ProjectionReceivers.text(lang,\"park\"))\n                    \"carplay\" -> openProjection(\"Apple CarPlay\")\n                    \"androidAuto\" -> openProjection(\"Android Auto\")\n                    \"connections\" -> if(!motionActive)projectionInfo=\"connections\" else act.toast(ProjectionReceivers.text(lang,\"park\"))\n                    \"phoneGps\" -> if(!motionActive)phoneLink.open=true else act.toast(ProjectionReceivers.text(lang,\"park\"))\n                    \"mirror\" -> if(!motionActive)mirrorOpen=true else act.toast(ProjectionReceivers.text(lang,\"park\"))\n                    else -> Unit\n                }\n            }\n        }","premium voice controls share button actions")
s=replace(s,"Text((if(gpsReady) \"● GPS\" else \"○ GPS\")+\"  •  \"+(if(internetAvailable) \"● NET\" else \"○ NET\"),color=gold,fontSize=11.sp,modifier=Modifier.align(Alignment.CenterHorizontally))","Text((if(gpsReady && phoneSourceActive) \"● PHONE GPS\" else if(gpsReady) \"● GPS\" else \"○ GPS\")+\"  •  \"+(if(internetAvailable) \"● NET\" else \"○ NET\"),color=gold,fontSize=11.sp,modifier=Modifier.align(Alignment.CenterHorizontally))","show actual source on approved premium layout")
s=replace(s,"Text(PremiumUiRules.label(lang,\"radarNote\"),color=Color(0xFFB7B9BE),fontSize=12.sp)","Text(\"OpenStreetMap · \"+if(roadData.cached)mediaLabel(lang,\"offline\") else mediaLabel(lang,\"signs\"),color=premiumGold,fontSize=12.sp)\n                                        Text(PremiumUiRules.label(lang,\"radarNote\"),color=Color(0xFFB7B9BE),fontSize=12.sp)","show real OSM camera attribution and data caveat")

s=replace(s,"                \"gps\" -> { gpsRequestEpoch++; hasLoc=locationAllowed(); if(!hasLoc) initialPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION)); loc?.let { mapView.controller.setCenter(it) } }","                \"gps\" -> { gpsRequestEpoch++; hasLoc=locationAllowed(); if(!motionActive)gpsDetails=true; if(!hasLoc && !phoneSourceActive && !motionActive)runCatching{initialPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))} }","assistant GPS diagnostics and permission guard")
s=replace(s,"                \"speed\" -> if(gpsReady) \"$speed km/h\" else t(\"gpsMissing\")","                \"speed\" -> if(gpsReady && roadFix?.speed?.isFinite()==true) \"$speed km/h\" else t(\"gpsMissing\")","avoid reporting fake zero speed")


# V5.28: public road-sign guidance only. No radar location detection or warning.
s=replace(s,"    val roadData=rememberConnectedRoadData(if(gpsReady && gpsForeground) roadFix else null,internetAvailable,mediaNetworkEpoch)\n    val roadLimit=roadData.limit\n    val radarVoiceText=when {\n        !gpsReady -> t(\"gpsMissing\")\n        roadData.cameras==null -> if(internetAvailable) PremiumUiRules.label(lang,\"radarMissing\") else mediaLabel(lang,\"offline\")\n        nearbyCamera!=null -> PremiumUiRules.label(lang,\"radarNear\")\n        else -> PremiumUiRules.label(lang,\"radarNearNone\")\n    }\n    LaunchedEffect(roadData.cameras,roadFix,gpsReady) {\n        val f=roadFix\n        val available=roadData.cameras\n        cameras=available.orEmpty()\n        val nearest=if(gpsReady && f!=null && available!=null) available.minByOrNull{distanceToCameraMetres(f.lat,f.lon,it)} else null\n        val near=if(nearest!=null && f!=null && distanceToCameraMetres(f.lat,f.lon,nearest)<=500f) nearest else null\n        nearbyCamera=near\n        if(near!=null && f!=null && f.speed.isFinite() && f.speed>2f && !roadData.cached) radarSpeaker.announce(near,lang)\n    }","    val roadData=rememberConnectedRoadData(if(gpsReady && gpsForeground) roadFix else null,internetAvailable,mediaNetworkEpoch)\n    val roadLimit=roadData.limit\n    val roadSafetySummary=roadSafetyStatus(roadData,gpsReady,internetAvailable,lang)\n    var lastRoadSpeech by remember { mutableLongStateOf(0L) }\n    val roadSpeaker:(String)->Boolean={message->\n        val nowSpeech=SystemClock.elapsedRealtime()\n        if(lastRoadSpeech>0L && nowSpeech-lastRoadSpeech<4000L)false\n        else commandSpeaker(message).also{if(it)lastRoadSpeech=nowSpeech}\n    }","road-safety-only snapshot, remove active camera queries and voice warnings")
s=replace(s,"    RoadLimitAlerts(roadLimit,if(gpsReady && gpsForeground) roadFix else null,lang,commandSpeaker)","    RoadLimitAlerts(roadLimit,if(gpsReady && gpsForeground) roadFix else null,lang,roadSpeaker)\n    RoadSafetyAlerts(roadData,lang,roadSpeaker)","avoid conflicting speech and add direction-aware safety")
s=replace(s,"voiceHelp=!motionActive && installedMatch==null && cmd.action in listOf(\"help\",\"unknown\",\"weather\",\"speed\",\"radar\",\"limit\")","voiceHelp=!motionActive && installedMatch==null && cmd.action in listOf(\"help\",\"unknown\",\"weather\",\"speed\",\"radar\",\"limit\",\"roadSafety\")","show road safety voice response when parked")
s=replace(s,"                \"radar\" -> radarVoiceText","                \"radar\" -> roadSafetyText(lang,\"radarOff\")\n                \"roadSafety\" -> if(!roadData.cached && internetAvailable)roadData.notices?.firstOrNull()?.let{safetyNoticeSpeech(it,lang)} ?: roadSafetySummary else roadSafetySummary","voice status, no radar location")
s=replace(s,"                \"radar\",\"limit\" -> act.toast(voiceMessage)","                \"radar\",\"limit\",\"roadSafety\" -> act.toast(voiceMessage)","voice feedback for road safety")
s=replace(s,"        val radarSummary=radarVoiceText","        val safetySummary=roadSafetySummary","new panel uses same live source")
s=replace(s,"PremiumTile(t(\"radar\"),radarSummary,\"radar\",tileModifier) { projectionInfo=\"radar\" }","PremiumTile(roadSafetyText(lang,\"title\"),safetySummary,\"safety\",tileModifier) { projectionInfo=\"safety\" }","replace duplicate radar card with road safety while preserving theme")
s=replace(s,"projectionInfo in listOf(\"weather\",\"radar\",\"limit\",\"vehicle\",\"connections\")","projectionInfo in listOf(\"weather\",\"safety\",\"limit\",\"vehicle\",\"connections\")","safety information dialog")
s=replace(s,"                        \"radar\" -> t(\"radar\")","                        \"safety\" -> roadSafetyText(lang,\"title\")","dialog title")
s=replace(s,"                                    \"radar\" -> {\n                                        Text(radarSummary,color=Color.White)\n                                        Text(\"OpenStreetMap · \"+if(roadData.cached)mediaLabel(lang,\"offline\") else mediaLabel(lang,\"signs\"),color=premiumGold,fontSize=12.sp)\n                                        Text(PremiumUiRules.label(lang,\"radarNote\"),color=Color(0xFFB7B9BE),fontSize=12.sp)\n                                        Text((if(gpsReady)\"● GPS\" else \"○ GPS\")+\"  •  \"+(if(internetAvailable)\"● NET\" else \"○ NET\"),color=premiumGold)\n                                    }","                                    \"safety\" -> {\n                                        Text(safetySummary,color=Color.White)\n                                        if(!roadData.cached && internetAvailable) roadData.notices.orEmpty().take(5).forEach{notice->\n                                            Text(safetyNoticeLabel(notice,lang),color=premiumGold)\n                                        }\n                                        Text(\"© OpenStreetMap\",color=premiumGold,fontSize=12.sp)\n                                        Text(roadSafetyText(lang,\"note\"),color=Color(0xFFB7B9BE),fontSize=12.sp)\n                                        Text((if(gpsReady && phoneSourceActive)\"● PHONE GPS\" else if(gpsReady)\"● GPS\" else \"○ GPS\")+\"  •  \"+(if(internetAvailable)\"● NET\" else \"○ NET\"),color=premiumGold)\n                                    }","actual directional warnings, attribution and confidence indication")
assert 'queryOSMSpeedCameras(' not in s
assert 'radarSpeaker.announce(' not in s
assert 'roadData.cameras' not in s
assert 'radarVoiceText' not in s

# V5.2.9 — additive voice integration
s=replace(s,"    val roadData=rememberConnectedRoadData(if(gpsReady && gpsForeground) roadFix else null,internetAvailable,mediaNetworkEpoch)","    val integrationPrefs=remember { VoiceIntegrationPrefs(act.getSharedPreferences(\"rasaser\",android.content.Context.MODE_PRIVATE)) }\n    var voiceFlags by remember { mutableStateOf(integrationPrefs.enabled()) }\n    var voiceSettingsOpen by remember { mutableStateOf(false) }\n    val musicControl=remember { arrayOf<(String)->Boolean>({false}) }\n    val tvControl=remember { arrayOf<(String)->Boolean>({false}) }\n    val lastPausedMedium=remember { arrayOf(\"\") }\n    val voiceBatch=remember { arrayOf<MutableList<String>?>(null) }\n    val voiceChainJob=remember { arrayOf<kotlinx.coroutines.Job?>(null) }\n    val singleVoiceHandler=remember { arrayOf<(String)->Unit>({}) }\n    val roadData=rememberConnectedRoadData(if(gpsReady && gpsForeground) roadFix else null,internetAvailable,mediaNetworkEpoch)","integrated preferences and player callbacks")
s=replace(s,"    RoadLimitAlerts(roadLimit,if(gpsReady && gpsForeground) roadFix else null,lang,roadSpeaker)\n    RoadSafetyAlerts(roadData,lang,roadSpeaker)","    RoadLimitAlerts(if(\"alertAll\" in voiceFlags && \"alertSpeed\" in voiceFlags)roadLimit else null,if(gpsReady && gpsForeground) roadFix else null,lang,roadSpeaker)\n    RoadSafetyAlerts(filterVoiceNotices(roadData,voiceFlags),lang,roadSpeaker)","independent voice switches keep visual safety intact")
s=replace(s,"    SideEffect {\n        voiceHandler[0]=voiceAction@{ raw ->","    fun voiceReply(message:String) {\n        voiceMessage=message\n        val batch=voiceBatch[0]\n        if(batch!=null)batch.add(message) else commandSpeaker(message)\n    }\n    SideEffect {\n        voiceHandler[0]={ raw ->\n            voiceChainJob[0]?.cancel()\n            voiceBatch[0]=null\n            val parts=CarVoiceCommands.parts(raw)\n            if(parts.isNotEmpty()) {\n                val replies=mutableListOf<String>()\n                val multi=parts.size>1\n                if(multi)voiceBatch[0]=replies\n                voiceChainJob[0]=scope.launch {\n                    try {\n                        parts.take(6).forEachIndexed { index,part ->\n                            if(index>0)delay(500L)\n                            singleVoiceHandler[0](part)\n                        }\n                        if(parts.size>6)replies.add(if(lang==\"tr\")\"Bir seferde altı komut uygulanır. Kalan komutları yeniden söyleyin.\" else \"Up to six commands at once. Please repeat the remaining commands.\")\n                        if(multi && replies.isNotEmpty())commandSpeaker(replies.joinToString(\" \"))\n                    } finally {if(voiceBatch[0]===replies)voiceBatch[0]=null}\n                }\n            }\n        }\n        singleVoiceHandler[0]=voiceAction@{ raw ->","ordered voice dispatch with one combined voice reply")
s=replace(s,"voiceHelp=!motionActive && installedMatch==null && cmd.action in listOf(\"help\",\"unknown\",\"weather\",\"speed\",\"radar\",\"limit\",\"roadSafety\")","voiceHelp=!motionActive && installedMatch==null && cmd.action in listOf(\"help\",\"unknown\",\"weather\",\"speed\",\"radar\",\"limit\",\"roadSafety\",\"traffic\",\"junctionInfo\",\"highwayInfo\",\"roadSummary\")","show truthful voice information when safe")
s=replace(s,"                \"limit\" -> roadLimit?.let{roadLimitMessage(it,lang)} ?: if(gpsReady) mediaLabel(lang,\"noLimit\") else t(\"gpsMissing\")","                \"limit\" -> roadLimit?.let{roadLimitMessage(it,lang)} ?: if(gpsReady) mediaLabel(lang,\"noLimit\") else t(\"gpsMissing\")\n                \"traffic\" -> voiceTrafficUnavailable(lang)\n                \"junctionInfo\",\"highwayInfo\",\"roadSummary\" -> voiceRoadReport(roadData,gpsReady,internetAvailable,lang,cmd.action,cmd.arg,if(gpsReady && roadFix?.speed?.isFinite()==true) \"${roadFix?.speed?.toInt()} km/h\" else t(\"gpsMissing\"))","real road report and explicitly unavailable live traffic")
s=replace(s,"            if(cmd.action !in listOf(\"help\",\"classic\",\"pro\",\"language\",\"close\")) commandSpeaker(voiceMessage)","            if(cmd.action !in listOf(\"help\",\"classic\",\"pro\",\"language\",\"close\",\"routeSaved\",\"savedPlaces\",\"mediaNext\",\"mediaPrevious\",\"mediaPause\",\"mediaPlay\",\"alertAll\",\"alertSpeed\",\"alertTraffic\",\"alertJunction\",\"alertHighway\")) {\n                if(voiceBatch[0]==null || cmd.action in listOf(\"weather\",\"speed\",\"radar\",\"limit\",\"roadSafety\",\"traffic\",\"junctionInfo\",\"highwayInfo\",\"roadSummary\",\"unknown\"))voiceReply(voiceMessage)\n            }","avoid acknowledgements obscuring combined results")
s=replace(s,"                \"radar\",\"limit\",\"roadSafety\" -> act.toast(voiceMessage)","                \"radar\",\"limit\",\"roadSafety\",\"traffic\",\"junctionInfo\",\"highwayInfo\",\"roadSummary\" -> act.toast(voiceMessage)\n                \"savedPlaces\" -> if(!motionActive)voiceSettingsOpen=true else voiceReply(ProjectionReceivers.text(lang,\"park\"))\n                \"routeSaved\" -> {\n                    val target=integrationPrefs.address(cmd.arg)\n                    if(target.isBlank()){\n                        voiceReply(if(lang==\"tr\")\"Kayıtlı adres yok. Park halinde adresinizi ayarlayın.\" else \"No saved address. Set it while parked.\")\n                        if(!motionActive)voiceSettingsOpen=true\n                    }else {\n                        voiceReply(if(lang==\"tr\")\"Kayıtlı adrese rota açılıyor.\" else \"Opening route to the saved address.\")\n                        runSearch(target)\n                    }\n                }\n                \"alertAll\",\"alertSpeed\",\"alertTraffic\",\"alertJunction\",\"alertHighway\" -> {\n                    val enabled=cmd.arg==\"on\"\n                    voiceFlags=integrationPrefs.toggle(cmd.action,enabled)\n                    val label=voiceFlagLabel(lang,cmd.action)\n                    voiceReply(label+if(lang==\"tr\"){if(enabled)\" açıldı.\" else \" kapatıldı.\"}else{if(enabled)\" enabled.\" else \" disabled.\"})\n                    if(cmd.action==\"alertTraffic\" && enabled)voiceReply(voiceTrafficUnavailable(lang))\n                }\n                \"mediaNext\",\"mediaPrevious\" -> {\n                    val success=musicControl[0](if(cmd.action==\"mediaNext\")\"next\" else \"previous\")\n                    voiceReply(if(success)VoiceUi.word(lang,\"received\") else if(lang==\"tr\")\"Bu yönde başka kayıtlı şarkı yok. Önce müzik seçin.\" else \"No song in that direction. Select music first.\")\n                }\n                \"mediaPause\" -> {\n                    val medium=when {\n                        cmd.arg==\"music\"->\"music\"\n                        tvOpen && tvControl[0](\"active\")->\"tv\"\n                        musicControl[0](\"active\")->\"music\"\n                        radioWanted->\"radio\"\n                        tvOpen && tvControl[0](\"hasMedia\")->\"tv\"\n                        musicControl[0](\"hasMedia\")->\"music\"\n                        else->\"\"\n                    }\n                    val success=when(medium){\n                        \"tv\"->tvControl[0](\"pause\")\n                        \"music\"->musicControl[0](\"pause\")\n                        \"radio\"->{radioWanted=false;runCatching{player.reset()};playing=false;prepared=false;radioStatus=\"\";true}\n                        else->false\n                    }\n                    if(success)lastPausedMedium[0]=medium\n                    voiceReply(if(success){if(lang==\"tr\")\"Duraklatıldı.\" else \"Paused.\"}else if(lang==\"tr\")\"Duraklatılacak yayın yok.\" else \"No active media to pause.\")\n                }\n                \"mediaPlay\" -> {\n                    val medium=when {\n                        cmd.arg==\"music\"->\"music\"\n                        tvOpen && tvControl[0](\"hasMedia\")->\"tv\"\n                        lastPausedMedium[0].isNotBlank()->lastPausedMedium[0]\n                        musicOpen || musicControl[0](\"active\")->\"music\"\n                        radioWanted || stations.isNotEmpty()->\"radio\"\n                        musicControl[0](\"hasMedia\")->\"music\"\n                        else->\"\"\n                    }\n                    val success=when(medium){\n                        \"tv\"->tvControl[0](\"play\")\n                        \"music\"->musicControl[0](\"play\")\n                        \"radio\"->if(stations.isNotEmpty()){if(!playing){radioRetry=0;playStation(stationIndex)};true}else false\n                        else->false\n                    }\n                    if(!success && medium==\"music\" && !motionActive)musicOpen=true\n                    voiceReply(if(success){if(lang==\"tr\")\"Oynatma isteği alındı.\" else \"Playback requested.\"}else if(lang==\"tr\")\"Önce yayın veya şarkı seçin.\" else \"Select a station or song first.\")\n                }","call existing media, navigation and road preferences without replacing engines")
s=replace(s,"    if(musicOpen || musicUsed) LocalMusicPanel(musicOpen, accent, { musicOpen = false }) {","    if(musicOpen || musicUsed) LocalMusicPanel(musicOpen, accent, { musicOpen = false }, musicControl) {","local music voice control wiring")
s=replace(s,"worldDirectoryRevision, tvVoiceQuery, tvVoiceRevision\n    ) { tvOpen = false }","worldDirectoryRevision, tvVoiceQuery, tvVoiceRevision, tvControl\n    ) { tvOpen = false }","TV voice control wiring")
s=replace(s,"                    (if(lang==\"tr\") \"Telefon konumu\" else \"Phone location\") to { phoneLink.open=true },","                    (if(lang==\"tr\") \"Telefon konumu\" else \"Phone location\") to { phoneLink.open=true },\n                    (if(lang==\"tr\") \"AI · Ev / iş ve uyarılar\" else \"AI · Places and alerts\") to { if(!motionActive)voiceSettingsOpen=true },","add one settings entry, keep dashboard")
s=replace(s,"    if(voiceHelp) ProVoicePanel(","    LaunchedEffect(motionActive){if(motionActive)voiceSettingsOpen=false}\n    if(voiceSettingsOpen && !motionActive) VoiceIntegrationDialog(integrationPrefs,voiceFlags,lang,proAccent,{key,value->voiceFlags=integrationPrefs.toggle(key,value)},{voiceSettingsOpen=false})\n    if(voiceHelp) ProVoicePanel(","parked-only settings")

# V5.3.0 — original black-gold cockpit UI; preserve V529 engines and dialogs.
s=replace(s,"    var voiceTranscript by remember { mutableStateOf(\"\") }","    var voiceTranscript by remember { mutableStateOf(\"\") }\n    var cockpitVoiceRequested by remember { mutableStateOf(false) }","honest speech request state")
s=replace(s,"        if (!text.isNullOrBlank()) { voiceTranscript=text; voiceHandler[0](text) } else { voiceMessage=if(lang==\"tr\") \"Ses algılanmadı. Tekrar deneyin.\" else \"No speech detected. Try again.\"; voiceHelp=true }","        cockpitVoiceRequested=false\n        if (!text.isNullOrBlank()) { voiceTranscript=text; voiceHandler[0](text) } else { voiceMessage=if(lang==\"tr\") \"Ses algılanmadı. Tekrar deneyin.\" else \"No speech detected. Try again.\"; voiceHelp=!motionActive }","recognition completion and safe cancellation")
s=replace(s,"    fun startProVoice() {\n        voiceMessage=if(lang==\"tr\") \"Dinleme başlatılıyor…\" else \"Starting speech recognition…\"","    fun startProVoice() {\n        if(cockpitVoiceRequested)return\n        cockpitVoiceRequested=true\n        voiceMessage=if(lang==\"tr\") \"Dinleme başlatılıyor…\" else \"Starting speech recognition…\"","track recognizer launch without claiming always listening")
s=replace(s,".onFailure { voiceMessage=if(lang==\"tr\") \"Ses tanıma hizmeti bulunamadı. Komutu yazabilirsiniz.\" else \"Speech service unavailable. Type a command.\"; voiceHelp=true }",".onFailure { cockpitVoiceRequested=false; voiceMessage=if(lang==\"tr\") \"Ses tanıma hizmeti bulunamadı. Komutu yazabilirsiniz.\" else \"Speech service unavailable. Type a command.\"; voiceHelp=!motionActive }","clear failed speech request")
s=replace(s,"        val androidAutoLabel=remember(androidAutoPackage,gpsForeground) { ProjectionReceivers.label(act,androidAutoPackage) }","        val androidAutoLabel=remember(androidAutoPackage,gpsForeground) { ProjectionReceivers.label(act,androidAutoPackage) }\n        var cockpitReceiverScanning by remember { mutableStateOf(false) }\n        var cockpitReceiverCandidates by remember { mutableIntStateOf(0) }\n        LaunchedEffect(dashboardStarted,gpsForeground) {\n            if(!dashboardStarted || !gpsForeground) { cockpitReceiverScanning=false;return@LaunchedEffect }\n            cockpitReceiverScanning=true\n            try { cockpitReceiverCandidates=withContext(Dispatchers.IO){ProjectionReceivers.apps(act).count{it.suggested}} }\n            finally { cockpitReceiverScanning=false }\n        }","detect installed receiver candidates, never infer real projection connection")
cockpit_begin="        if(proDashboard) {\n            val gold=Color(0xFFE5C158)\n"
cockpit_end="        } else Column(Modifier.fillMaxSize().background(Color(0xFF090F19)).padding(5.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {"
assert s.count(cockpit_begin)==1, "approved premium cockpit start"
a=s.index(cockpit_begin)
z=s.index(cockpit_end,a)
s=s[:a]+"        if(proDashboard) {\n            PremiumCockpit(CockpitState(\n                lang=lang,speed=speed,speedValid=gpsReady && roadFix?.speed?.isFinite()==true,estimatedSpeed=!gpsDirectSpeed,\n                gps=gpsReady,phoneGps=gpsReady && phoneSourceActive,net=internetAvailable,\n                limit=roadLimit?.kmh,limitEstimated=roadLimit?.estimated==true,limitCached=roadLimit?.cached==true,\n                safetySummary=safetySummary,carPlay=carPlayLabel,androidAuto=androidAutoLabel,\n                scanning=cockpitReceiverScanning,receiverCandidates=cockpitReceiverCandidates,\n                voiceActive=cockpitVoiceRequested,transcript=voiceTranscript,response=voiceMessage,voiceFlags=voiceFlags,\n                musicTitle=t(\"music\"),radioTitle=t(\"radio\"),station=radioStatus.ifBlank{stations.getOrNull(stationIndex)?.title ?: t(\"noStations\")},\n                tvTitle=t(\"tv\"),homeTitle=t(\"home\"),appsTitle=t(\"apps\"),vehicleTitle=PremiumUiRules.label(lang,\"vehicle\")\n            ),singleScroll,{action->\n                when(action){\n                    \"phone\" -> act.tryStart(Intent(Intent.ACTION_DIAL))\n                    \"bluetooth\" -> act.tryStart(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))\n                    \"weather\" -> if(!motionActive)projectionInfo=\"weather\" else act.toast(weatherVoiceSnapshot[0].ifBlank{t(\"loading\")})\n                    \"settings\" -> premiumAction[0](\"settings\")\n                    \"carplay\" -> openProjection(\"Apple CarPlay\")\n                    \"androidAuto\" -> openProjection(\"Android Auto\")\n                    \"connections\" -> premiumAction[0](\"connections\")\n                    \"gps\" -> if(!motionActive)gpsDetails=true else act.toast(if(gpsReady && roadFix?.speed?.isFinite()==true)\"$speed km/h\" else t(\"gpsMissing\"))\n                    \"limit\" -> if(!motionActive)projectionInfo=\"limit\" else act.toast(roadLimit?.let{roadLimitMessage(it,lang)}?:mediaLabel(lang,\"noLimit\"))\n                    \"safety\" -> if(!motionActive)projectionInfo=\"safety\" else act.toast(safetySummary)\n                    \"voice\" -> {voiceMessage=\"\";voiceHelp=!motionActive;startProVoice()}\n                    \"map\",\"navigation\" -> openGoogleMaps()\n                    \"music\" -> musicOpen=true\n                    \"radio\" -> openRadioDirectory()\n                    \"tv\" -> {tvVoiceQuery=\"\";tvOpen=true}\n                    \"home\" -> {proMenu=false;setTileHome(true)}\n                    \"apps\" -> {addingShortcut=false;showApps=true}\n                    \"vehicle\" -> premiumAction[0](\"vehicle\")\n                    \"alertTraffic\" -> act.toast(voiceTrafficUnavailable(lang))\n                    \"alertSpeed\",\"alertJunction\",\"alertHighway\" -> {\n                        if(\"alertAll\" !in voiceFlags){\n                            act.toast(if(lang==\"tr\")\"Tüm sesli uyarılar kapalı. Ayarlardan açabilirsiniz.\" else \"All spoken alerts are disabled. Enable them in settings.\")\n                            if(!motionActive)voiceSettingsOpen=true\n                        }else{\n                            val turnOn=action !in voiceFlags\n                            voiceFlags=integrationPrefs.toggle(action,turnOn)\n                            act.toast(voiceFlagLabel(lang,action)+if(lang==\"tr\"){if(turnOn)\" açıldı.\" else \" kapatıldı.\"}else{if(turnOn)\" enabled.\" else \" disabled.\"})\n                        }\n                    }\n                    else -> Unit\n                }\n            })\n"+s[z:]
s=replace(s,"                    (if(lang==\"tr\") \"AI · Ev / iş ve uyarılar\" else \"AI · Places and alerts\") to { if(!motionActive)voiceSettingsOpen=true },","                    (if(lang==\"tr\") \"AI · Ev / iş ve uyarılar\" else \"AI · Places and alerts\") to { if(!motionActive)voiceSettingsOpen=true },\n                    CockpitWords.text(lang,\"weather\") to { if(!motionActive)projectionInfo=\"weather\" },\n                    roadSafetyText(lang,\"title\") to { if(!motionActive)projectionInfo=\"safety\" },","retain weather and road safety in settings on small screens")

MAIN.write_text(s,encoding="utf-8")

for kotlin in ["Translations.kt", "WorldMedia.kt", "DashboardWidgets.kt", "CameraAlerts.kt", "CarUiIcons.kt", "LocalMusic.kt", "DriveMap3D.kt", "StreamPlayback.kt", "StartupHealth.kt", "DashboardDepth.kt", "WeatherCache.kt", "ProDashboard.kt", "CarVoiceCommands.kt", "ProPanels.kt", "RoadSpeed.kt", "MediaArtwork.kt", "RoadSpeedRules.kt", "RoadSafetyRules.kt", "RoadSafetyUi.kt", "GpsRecovery.kt", "GpsRules.kt", "PhoneLocationLink.kt", "ScreenMirror.kt", "DrivingZoom.kt", "ProjectionReceiverRules.kt", "ProjectionReceivers.kt", "StartupRules.kt", "PremiumUiRules.kt", "VoiceIntegration.kt", "CockpitLayoutRules.kt", "PremiumCockpit.kt"]:
    shutil.copy2(HERE / kotlin, JAVA / kotlin)

g=GRADLE.read_text(encoding="utf-8")
g=replace(g, 'versionCode = 1\n        versionName = "1.0"',
'''versionCode = 54
        versionName = "1.5.30-premium-test"''', "version")
g=replace(g, '    implementation("org.osmdroid:osmdroid-android:6.1.18")',
'''    implementation("org.osmdroid:osmdroid-android:6.1.18")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.4.1")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("androidx.media3:media3-ui:1.4.1")''', "media3")
# Distinct debug package keeps the user's original working test APK installed.
g = replace(g, '''    buildTypes {
        release {''',
'''    buildTypes {
        debug {
            applicationIdSuffix = ".v21tvtest"
            versionNameSuffix = "-test"
        }
        release {''', "isolated v2 debug applicationId")
# No debug signing of publish/release artifacts. The private pipeline will supply upload signing.
g = replace(g, '''            signingConfig = signingConfigs.getByName("debug")''',
'''            // PRIVATE signing only; never use debug key for a production release.''', "release signing isolation")
GRADLE.write_text(g,encoding="utf-8")

m=MANIFEST.read_text(encoding="utf-8")
m=replace(m, '    <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />',
'''    <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
    <uses-permission android:name="android.permission.BIND_APPWIDGET" />
    <uses-permission android:name="android.permission.READ_MEDIA_AUDIO" />
    <uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" android:maxSdkVersion="32" />
    <uses-permission android:name="android.permission.MODIFY_AUDIO_SETTINGS" />''', "widget permission")

# Selected premium black-gold CAR LAUNCHER logo; never modify the original ZIP asset.
from hashlib import sha256
logo_source = HERE / "assets" / "car_launcher_icon.jpg"
if not logo_source.is_file():
    raise SystemExit("Approved launcher icon asset missing")
logo_bytes = logo_source.read_bytes()
if sha256(logo_bytes).hexdigest() != "cf161e4b44f40f099cc12be78d27de5b13f603735ddd2f40a706e9108e5d1707":
    raise SystemExit("Launcher icon SHA-256 mismatch")
logo_dir = PROJECT / "app/src/main/res/drawable-nodpi"
logo_dir.mkdir(parents=True, exist_ok=True)
(logo_dir / "car_launcher_icon.jpg").write_bytes(logo_bytes)
m = replace(m, 'android:icon="@drawable/ic_launcher"',
    'android:icon="@drawable/car_launcher_icon"', "approved launcher icon")

if 'android:usesCleartextTraffic=' not in m:
    m = m.replace("<application", '<application android:usesCleartextTraffic="true"', 1)
else:
    m = m.replace('android:usesCleartextTraffic="false"', 'android:usesCleartextTraffic="true"')
if "android.permission.ACCESS_NETWORK_STATE" not in m:
    m = m.replace("<application", '<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />\n    <application', 1)
# Make the separately installed RaSaSeR navigation app visible without new broad permissions.
nav_queries = '<package android:name="com.rasaser.free.navigasyon" />\n        <package android:name="com.rasaser.free.navigasyon.fieldtest14" />'
if '<queries>' in m:
    m = m.replace('<queries>', '<queries>\n        '+nav_queries, 1)
else:
    m = m.replace('<application', '<queries>\n        '+nav_queries+'\n    </queries>\n    <application', 1)
# Screen sharing uses the platform consent UI and a non-exported foreground service.
for permission in ["android.permission.FOREGROUND_SERVICE","android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION","android.permission.FOREGROUND_SERVICE_LOCATION"]:
    if permission not in m:
        m=m.replace("<application", '<uses-permission android:name="'+permission+'" />\n    <application',1)
m=replace(m,"</application>",'<service android:name=".ScreenShareService" android:exported="false" android:foregroundServiceType="mediaProjection" />\n    <service android:name=".PhoneGpsShareService" android:exported="false" android:foregroundServiceType="location" />\n    </application>',"screen share service")
if "android.intent.category.LAUNCHER" not in m.split("</queries>")[0]:
    m=m.replace("<queries>",'<queries>\n        <intent><action android:name="android.intent.action.MAIN" /><category android:name="android.intent.category.LAUNCHER" /></intent>',1)
if 'android:name="com.google.android.apps.maps"' not in m:
    m=m.replace("<queries>",'<queries>\n        <package android:name="com.google.android.apps.maps" />',1)
MANIFEST.write_text(m,encoding="utf-8")
print(f"Dashboard v2 patch applied to {MAIN}; original packed ZIP remains unchanged")
