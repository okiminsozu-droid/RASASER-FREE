package com.rasaser.launcher

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.net.HttpURLConnection
import androidx.compose.foundation.shape.CircleShape
import java.util.Locale

private fun mediaGet(address: String): String {
    val c = URL(address).openConnection() as HttpURLConnection
    c.connectTimeout = 12000
    c.readTimeout = 25000
    c.instanceFollowRedirects = true
    c.setRequestProperty("User-Agent", "RaSaSeR-Car/3.3")
    c.setRequestProperty("Accept", "*/*")
    // Bound decompressed catalog size, retaining the last valid cache on oversized or failed responses.
    return try {
        val maxChars=24*1024*1024
        c.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            val out=StringBuilder()
            val buf=CharArray(8192)
            while(true) {
                val n=reader.read(buf)
                if(n<0)break
                if(out.length+n>maxChars)throw java.io.IOException("Media directory exceeds size limit")
                out.append(buf,0,n)
            }
            out.toString()
        }
    } finally { c.disconnect() }
}

private fun readDirectoryCache(context: Context?, key: String): String? =
    runCatching { context?.filesDir?.resolve("directory_$key.json")?.takeIf { it.isFile }?.readText() }.getOrNull()

@Synchronized
private fun writeDirectoryCache(context: Context?, key: String, data: String) {
    if (data.isBlank()) return
    runCatching {
        val file = context?.filesDir?.resolve("directory_$key.json") ?: return
        val tmp = file.resolveSibling(file.name + ".tmp")
        tmp.writeText(data)
        if (!tmp.renameTo(file)) { file.writeText(data); tmp.delete() }
    }
}

private fun streamUrl(url: String) = url.startsWith("https://", true) || url.startsWith("http://", true)

data class RadioStation(val title: String, val url: String, val stationId: String, val tags: String = "", val countryCode: String = "", val backupUrl: String = "", val logo:String = "")
data class TvChannel(val title: String, val url: String, val category: String = "", val id: String = "", val countryCode: String = "", val referrer: String = "", val userAgent: String = "", val logo:String = "")
data class CountryEntry(val iso: String, val name: String, val flag: String)

fun RadioStation.mediaKey() = stationId.takeIf { it.isNotBlank() && it!="saved" } ?: url
fun TvChannel.mediaKey() = id.ifBlank { url }

@Synchronized
private fun trackNewMedia(context: Context?, kind: String, old: Set<String>, current: Set<String>) {
    if(context==null || old.isEmpty() || current.isEmpty()) return
    val prefs=context.getSharedPreferences("new_media_v39",Context.MODE_PRIVATE)
    val now=System.currentTimeMillis()
    val cutoff=now-14L*86400000L
    val previous=runCatching { JSONObject(prefs.getString(kind,"{}") ?: "{}") }.getOrDefault(JSONObject())
    val data=JSONObject()
    previous.keys().asSequence().filter { previous.optLong(it)>=cutoff }.take(5000).forEach { data.put(it,previous.optLong(it)) }
    (current-old).take(5000).forEach { data.put(it,now) }
    prefs.edit().putString(kind,data.toString()).apply()
}
fun newMediaKeys(context: Context, kind: String): Set<String> {
    val raw=context.getSharedPreferences("new_media_v39",Context.MODE_PRIVATE).getString(kind,"{}")
    return runCatching {
        val obj=JSONObject(raw ?: "{}")
        val cutoff=System.currentTimeMillis()-14L*86400000L
        obj.keys().asSequence().filter { obj.optLong(it)>=cutoff }.toSet()
    }.getOrDefault(emptySet())
}
fun mediaRowColor(title: String, metadata: String): Color {
    return when(mediaGroups(title,metadata).firstOrNull()) {
        "Haber" -> Color(0xFF273C52)
        "Müzik" -> Color(0xFF3E3154)
        "Çocuk" -> Color(0xFF4B3949)
        "Belgesel" -> Color(0xFF29463C)
        "Spor" -> Color(0xFF334C33)
        "Film / Dizi" -> Color(0xFF44364D)
        "Dini" -> Color(0xFF35483B)
        else -> Color(0xFF24303D)
    }
}

@Composable
fun MediaAction(label:String, accent:Color, selected:Boolean=false, onClick:()->Unit) {
    Surface(color=Color.Transparent,shape=RoundedCornerShape(16.dp),modifier=Modifier.dashboardDepth(accent,16f,selected).clickable(onClick=onClick)) {
        Text(label,color=if(selected)accent else Color.White,fontSize=11.sp,maxLines=1,modifier=Modifier.padding(horizontal=8.dp,vertical=7.dp))
    }
}

val mediaGroupNames = listOf("Tümü","Haber","Müzik","Çocuk","Belgesel","Spor","Film / Dizi","Dini","Eğlence","Diğer")
private val mediaPatterns = linkedMapOf(
    "Haber" to listOf("news","haber","actualités","nachrichten","noticias","talk","current affairs","أخبار","新闻","ニュース"),
    "Müzik" to listOf("music","müzik","muzik","pop","rock","jazz","classical","dance","hip hop","hip-hop","oldies","hits","country music","electronic","folk","arabesk","türkçe","radio music","musica","musik","音楽","音乐","موسيقى"),
    "Çocuk" to listOf("kids","children","child","çocuk","cocuk","cartoon","animation","infantil","kinder","أطفال","儿童","キッズ"),
    "Belgesel" to listOf("documentary","documentaries","belgesel","science","history","nature","dokumentation","documental","وثائقي","纪录片"),
    "Spor" to listOf("sport","sports","spor","football","soccer","basketball","deportes","رياضة"),
    "Film / Dizi" to listOf("movies","movie","film","cinema","series","drama","dizi"),
    "Dini" to listOf("religious","religion","islam","quran","kur'an","kuran","christian","gospel","dini"),
    "Eğlence" to listOf("entertainment","eğlence","comedy","variety","lifestyle","culture","general")
).mapValues { (_, terms) ->
    Regex("(?<![\\p{L}\\p{N}])(?:" + terms.joinToString("|") { Regex.escape(it) } + ")(?![\\p{L}\\p{N}])")
}

fun mediaGroups(title: String, metadata: String): Set<String> {
    val words=(metadata+" "+title).lowercase(Locale.ROOT)
    val result=mediaPatterns.filterValues { it.containsMatchIn(words) }.keys
    return if(result.isEmpty()) setOf("Diğer") else result
}

@Composable
fun MediaGroupBar(selected: String, accent: Color, lang:String="tr", onSelect: (String) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
        items(mediaGroupNames) { name ->
            Surface(color=if(name==selected) accent else Color(0xFF202D3B),shape=RoundedCornerShape(18.dp),modifier=Modifier.clickable { onSelect(name) }) {
                Text(mediaLabel(lang,name),color=if(name==selected) Color.Black else Color.White,fontSize=12.sp,modifier=Modifier.padding(horizontal=12.dp,vertical=7.dp))
            }
        }
    }
}

data class CarNetwork(val online:Boolean, val epoch:Int)

private fun networkSnapshot(context: Context): Pair<android.net.Network?, Boolean> = runCatching {
    val cm=context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
    val network=cm.activeNetwork
    val caps=cm.getNetworkCapabilities(network)
    // Some aftermarket head units do not implement Android's validation probe.
    // INTERNET capability is permission to attempt a connection, not proof of server availability.
    // OEM Android builds may omit capabilities but still expose a connected default network.
    val connected=caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)==true ||
        (caps==null && runCatching{cm.activeNetworkInfo?.isConnected==true}.getOrDefault(false))
    network to connected
}.getOrDefault(null to false)

@Composable
fun rememberCarNetwork(): CarNetwork {
    val context=LocalContext.current.applicationContext
    var status by remember(context) { mutableStateOf(CarNetwork(networkSnapshot(context).second,0)) }
    var revision by remember(context) { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val cm=context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val handler=android.os.Handler(android.os.Looper.getMainLooper())
        val signal=Runnable { revision++ }
        val cb=object:android.net.ConnectivityManager.NetworkCallback() {
            private fun update(){handler.removeCallbacks(signal);handler.postDelayed(signal,200L)}
            override fun onAvailable(network:android.net.Network){update()}
            override fun onLost(network:android.net.Network){update()}
            override fun onCapabilitiesChanged(network:android.net.Network,caps:android.net.NetworkCapabilities){update()}
        }
        val registered=runCatching {cm.registerDefaultNetworkCallback(cb);true}.getOrDefault(false)
        onDispose {if(registered)runCatching{cm.unregisterNetworkCallback(cb)};handler.removeCallbacks(signal)}
    }
    var previous by remember(context){mutableStateOf(networkSnapshot(context))}
    LaunchedEffect(context,revision) {
        while(true) {
            val next=networkSnapshot(context)
            if(next!=previous) {status=CarNetwork(next.second,status.epoch+1);previous=next}
            kotlinx.coroutines.delay(5000L)
        }
    }
    return status
}

@Composable
fun rememberMediaNetworkEpoch(): Int = rememberCarNetwork().epoch

// Store favorite names together with URLs so they survive country changes and restarts.
fun readRadioFavorites(context: Context): List<RadioStation> {
    val raw = context.getSharedPreferences("media_favorites_v33", Context.MODE_PRIVATE).getString("radio", "[]")
    return runCatching {
        val a = JSONArray(raw ?: "[]")
        List(a.length()) { i ->
            val x = a.getJSONObject(i)
            RadioStation(x.getString("title"), x.getString("url"), x.optString("id"), x.optString("tags"), x.optString("country"),x.optString("backup"),x.optString("logo"))
        }.filter { streamUrl(it.url) }.distinctBy { it.url }
    }.getOrDefault(emptyList())
}
fun saveRadioFavorites(context: Context, stations: List<RadioStation>) {
    val a = JSONArray()
    stations.distinctBy { it.url }.forEach { a.put(JSONObject().put("title",it.title).put("url",it.url).put("id",it.stationId).put("tags",it.tags).put("country",it.countryCode).put("backup",it.backupUrl).put("logo",it.logo)) }
    context.getSharedPreferences("media_favorites_v33", Context.MODE_PRIVATE).edit().putString("radio",a.toString()).apply()
}
private fun readTvFavorites(context: Context): List<TvChannel> {
    val raw = context.getSharedPreferences("media_favorites_v33", Context.MODE_PRIVATE).getString("tv", "[]")
    return runCatching {
        val a = JSONArray(raw ?: "[]")
        List(a.length()) { i ->
            val x = a.getJSONObject(i)
            TvChannel(x.getString("title"),x.getString("url"),x.optString("category"),x.optString("id"),x.optString("country"),x.optString("referrer"),x.optString("agent"),x.optString("logo"))
        }.filter { streamUrl(it.url) }.distinctBy { it.url }
    }.getOrDefault(emptyList())
}
private fun saveTvFavorites(context: Context, channels: List<TvChannel>) {
    val a = JSONArray()
    channels.distinctBy { it.url }.forEach { a.put(JSONObject().put("title",it.title).put("url",it.url).put("category",it.category).put("id",it.id).put("country",it.countryCode).put("referrer",it.referrer).put("agent",it.userAgent).put("logo",it.logo)) }
    context.getSharedPreferences("media_favorites_v33", Context.MODE_PRIVATE).edit().putString("tv",a.toString()).apply()
}


fun worldCountries(lang: String): List<CountryEntry> {
    val locale = Locale.forLanguageTag(lang)
    return Locale.getISOCountries().mapNotNull { iso ->
        if (iso.length != 2) return@mapNotNull null
        val region = Locale("", iso)
        val name = region.getDisplayCountry(locale).ifBlank { iso }
        val flag = iso.uppercase(Locale.ROOT).map { letter ->
            String(Character.toChars(0x1F1E6 + (letter.code - 'A'.code)))
        }.joinToString("")
        CountryEntry(iso, name, flag)
    }.sortedBy { it.name.lowercase(locale) }
}

fun fetchWorldRadio(code: String, context: Context? = null, cachedOnly: Boolean = false, preferWorldCache: Boolean = true): List<RadioStation> {
    val country = code.uppercase(Locale.ROOT).takeIf { it.length == 2 && it.all { c -> c in 'A'..'Z' } } ?: return emptyList()
    fun parse(response: String): List<RadioStation> {
        val array = JSONArray(response)
        val result = mutableListOf<RadioStation>()
        for (i in 0 until array.length()) {
            val station = array.optJSONObject(i) ?: continue
            val url = station.optString("url_resolved").trim().ifBlank { station.optString("url").trim() }
            val name = station.optString("name").trim()
            if (streamUrl(url) && name.isNotBlank()) result += RadioStation(name, url, station.optString("stationuuid"), station.optString("tags"), station.optString("countrycode"),station.optString("url"),station.optString("favicon"))
        }
        return result.distinctBy { it.url }
    }
    val key = "radio_$country"
    fun cached() = runCatching { parse(readDirectoryCache(context,key) ?: "[]") }.getOrDefault(emptyList())
    if(country != "XX" && preferWorldCache) {
        val global = runCatching { parse(readDirectoryCache(context,"radio_XX") ?: "[]").filter { it.countryCode.equals(country,true) } }.getOrDefault(emptyList())
        if(global.isNotEmpty()) return global
    }
    if(cachedOnly) return cached()
    val servers = listOf("https://de1.api.radio-browser.info", "https://all.api.radio-browser.info")
    for (server in servers) {
        try {
            val endpoint = if(country == "XX") "stations" else "stations/bycountrycodeexact/$country"
            val response = mediaGet("$server/json/$endpoint?hidebroken=true&order=clickcount&reverse=true&limit=100000")
            val result = parse(response)
            if(result.isNotEmpty()) {
                trackNewMedia(context,"radio",cached().map { it.mediaKey() }.toSet(),result.map { it.mediaKey() }.toSet())
                writeDirectoryCache(context,key,response)
                return result
            }
        } catch (_: Exception) { }
    }
    return cached()
}

fun loadInternetTV(countryCode: String, context: Context? = null, cachedOnly: Boolean = false, preferWorldCache: Boolean = true): List<TvChannel> {
    val country = countryCode.lowercase(Locale.ROOT).takeIf { it.length == 2 && it.all { c -> c in 'a'..'z' } } ?: return emptyList()
    // Public link directory: broadcasters control streams and their rights. No channel is packaged or rebroadcast.
    val relative = if(country == "xx") "index.category.m3u" else "countries/$country.m3u"
    val key = "tv_$country"
    // Use the channel directory's country and categories to enrich the playlist.
    val metadataKey="tv_channel_metadata"
    val metadataRaw=if(country=="xx" && !cachedOnly && (context==null || System.currentTimeMillis()-(context.filesDir.resolve("directory_$metadataKey.json").lastModified())>86400000L)) {
        runCatching { mediaGet("https://iptv-org.github.io/api/channels.json") }.getOrNull()?.let { raw ->
            if(runCatching { JSONArray(raw).length()>0 }.getOrDefault(false)) { writeDirectoryCache(context,metadataKey,raw); raw } else null
        } ?: readDirectoryCache(context,metadataKey).orEmpty()
    } else readDirectoryCache(context,metadataKey).orEmpty()
    val metadata=runCatching {
        val array=JSONArray(metadataRaw)
        buildMap<String,Pair<String,String>> {
            for(i in 0 until array.length()) {
                val x=array.optJSONObject(i) ?: continue
                val id=x.optString("id")
                val cats=x.optJSONArray("categories")
                val labels=if(cats==null) "" else (0 until cats.length()).joinToString(",") { cats.optString(it) }
                if(id.isNotBlank()) put(id, x.optString("country") to labels)
            }
        }
    }.getOrDefault(emptyMap())
    fun parse(playlist: String): List<TvChannel> {
        val found=linkedMapOf<String,TvChannel>()
        var title=""
        var category=""
        var id=""
        var referrer=""
        var agent=""
        var logo=""
        fun attribute(line: String, key: String): String =
            line.substringAfter(key + "=\"", "").substringBefore('"')
        for(line in playlist.lineSequence()) {
            val value=line.trim()
            if(value.startsWith("#EXTINF:",true)) {
                title=value.substringAfterLast(',').trim()
                category=attribute(value,"group-title")
                id=attribute(value,"tvg-id")
                logo=attribute(value,"tvg-logo")
                referrer=""; agent=""
            } else if(value.startsWith("#EXTVLCOPT:http-referrer=",true)) {
                referrer=value.substringAfter("=").trim()
            } else if(value.startsWith("#EXTVLCOPT:http-user-agent=",true)) {
                agent=value.substringAfter("=").trim()
            } else if(streamUrl(value)) {
                if(title.isNotEmpty()) {
                    val meta=metadata[id]
                    val previous=found[value]
                    val categories=listOf(previous?.category.orEmpty(),category,meta?.second.orEmpty()).flatMap { it.split(",") }.map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(",")
                    found[value]=TvChannel(title,value,categories,id,meta?.first.orEmpty(),referrer.ifBlank { previous?.referrer.orEmpty() },agent.ifBlank { previous?.userAgent.orEmpty() },logo.ifBlank { previous?.logo.orEmpty() })
                }
                title=""
            }
        }
        return found.values.sortedBy { it.title.lowercase(Locale.ROOT) }
    }
    if(country!="xx" && preferWorldCache) {
        val world=parse(readDirectoryCache(context,"tv_xx").orEmpty()).filter { it.countryCode.equals(country,true) }
        if(world.isNotEmpty()) return world
    }
    val cached=readDirectoryCache(context,key).orEmpty()
    if(cachedOnly) return parse(cached)
    val fresh=runCatching { mediaGet("https://iptv-org.github.io/iptv/$relative") }.getOrNull()
    val result=parse(fresh.orEmpty())
    if(result.isNotEmpty() && fresh!=null) { trackNewMedia(context,"tv",parse(cached).map { it.mediaKey() }.toSet(),result.map { it.mediaKey() }.toSet()); writeDirectoryCache(context,key,fresh); return result }
    return parse(cached)
}

@Composable
fun CountryMenu(lang: String, selected: String, accent: Color, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    val countries = remember(lang) { listOf(CountryEntry("XX",mediaLabel(lang,"world"),"🌍")) + worldCountries(lang) }
    val current = remember(countries, selected) { countries.find { it.iso == selected } }
    // A LazyColumn inside DropdownMenu crashes on some Compose versions because it
    // requests SubcomposeLayout intrinsic measurements. A separate, in-app Dialog
    // is layout-safe and keeps the dashboard visible behind it.
    Text(
        text = "${current?.flag ?: "🌍"} ${current?.name ?: selected}  ▾",
        color = accent, fontSize = 12.sp, maxLines = 1,
        modifier = Modifier.dashboardDepth(accent,12f).clickable { search = ""; expanded = true }.padding(horizontal=5.dp,vertical = 5.dp)
    )
    if (expanded) {
        val filtered = remember(countries, search) {
            if (search.isBlank()) countries
            else countries.filter { it.name.contains(search, ignoreCase = true) ||
                it.iso.contains(search, ignoreCase = true) }
        }
        Dialog(
            onDismissRequest = { expanded = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(0.64f).fillMaxHeight(0.82f),
                color = Color(0xFF111B27),
                border = BorderStroke(1.dp, accent),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(Modifier.fillMaxSize().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(uiText(lang, "country"), color = accent,
                            modifier = Modifier.weight(1f))
                        Text("✕", color = Color.White, fontSize = 22.sp,
                            modifier = Modifier.clickable { expanded = false }.padding(6.dp))
                    }
                    androidx.compose.material3.TextField(
                        value = search,
                        onValueChange = { search = it.take(60) },
                        placeholder = { Text("🔎  ${uiText(lang, "country")}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(filtered, key = { it.iso }) { country ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    expanded = false
                                    onSelect(country.iso)
                                }.padding(vertical = 9.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(country.flag, fontSize = 22.sp)
                                Spacer(Modifier.width(12.dp))
                                Text(country.name, color = Color.White, fontSize = 16.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

data class TvHomeState(val title:String="",val favorite:Boolean=false,val hasChannel:Boolean=false,val active:Boolean=false,val status:String="")
data class TvHomeRequest(val revision:Int,val action:String)

@Composable
fun TelevisionWindow(
    country: String, lang: String, speedKmh: Int, parkedVerified: Boolean, accent: Color,
    modifier: Modifier = Modifier, directoryRevision: Int = 0, voiceQuery: String = "", voiceRevision: Int = 0, voiceControl: Array<(String)->Boolean>,
    visible:Boolean=true,homeRequest:TvHomeRequest?=null,onHomeState:(TvHomeState)->Unit={},onMinimize:(()->Unit)?=null,onClose: () -> Unit
) {
    val context = LocalContext.current
    var selectedCountry by remember { mutableStateOf(country) }
    var channelSearch by remember { mutableStateOf("") }
    var tvGroup by remember { mutableStateOf("Tümü") }
    var loadedCountry by remember { mutableStateOf("") }
    var lastReload by remember { mutableIntStateOf(0) }
    var reload by remember { mutableIntStateOf(0) }
    var retry by remember { mutableIntStateOf(0) }
    val tvPrefs = remember { context.getSharedPreferences("tv_v31", Context.MODE_PRIVATE) }
    // Device-specific installation profile; never treat GPS failure as a parked vehicle.
    var rearPassengerDisplay by remember { mutableStateOf(tvPrefs.getBoolean("rear_passenger_display",false)) }
    var displayProfileOpen by remember { mutableStateOf(false) }
    val allowVideo=visible && tvVideoAllowed(rearPassengerDisplay,parkedVerified)
    fun saveDisplayProfile(rear:Boolean) {
        rearPassengerDisplay=rear
        tvPrefs.edit().putBoolean("rear_passenger_display",rear).apply()
        displayProfileOpen=false
    }
    var favorites by remember { mutableStateOf(tvPrefs.getStringSet("favorites", emptySet()).orEmpty().toSet()) }
    var onlyFavorites by remember { mutableStateOf(false) }
    var onlyNew by remember { mutableStateOf(false) }
    var fullScreen by remember { mutableStateOf(false) }
    var freshKeys by remember { mutableStateOf(newMediaKeys(context,"tv")) }
    var attempt by remember { mutableIntStateOf(0) }
    val tvNetwork=rememberCarNetwork()
    val networkEpoch=tvNetwork.epoch
    val tvOnline=tvNetwork.online
    var favoriteChannels by remember { mutableStateOf(readTvFavorites(context)) }
    var autoRetry by remember { mutableIntStateOf(0) }
    var hadPlayback by remember { mutableStateOf(false) }
    var channels by remember { mutableStateOf<List<TvChannel>>(emptyList()) }
    var chosen by remember { mutableStateOf<TvChannel?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val player = remember(context) { newLivePlayer(context,true,television=true) }
    SideEffect {
        val params=player.trackSelectionParameters
        val disableVideo=!allowVideo
        if((androidx.media3.common.C.TRACK_TYPE_VIDEO in params.disabledTrackTypes)!=disableVideo) {
            player.trackSelectionParameters=params.buildUpon().setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_VIDEO,disableVideo).build()
        }
    }
    var voicePaused by remember { mutableStateOf(false) }
    fun chooseTv(ch:TvChannel) {
        autoRetry=0; attempt=0; hadPlayback=false; voicePaused=false; chosen=ch; retry++
    }
    fun toggleTvFavorite(ch:TvChannel) {
        favorites=if(ch.url in favorites)favorites-ch.url else favorites+ch.url
        favoriteChannels=if(ch.url in favorites)(favoriteChannels+ch).distinctBy{it.url} else favoriteChannels.filterNot{it.url==ch.url}
        saveTvFavorites(context,favoriteChannels)
        tvPrefs.edit().putStringSet("favorites",favorites).apply()
    }
    var handledHome by remember { mutableIntStateOf(-1) }
    LaunchedEffect(homeRequest,channels,favoriteChannels,loading,loadedCountry) {
        val request=homeRequest ?: return@LaunchedEffect
        if(request.revision==handledHome)return@LaunchedEffect
        val ch=chosen
        // Favorite and pause affect the existing player; channel changes use the same directory.
        if(request.action=="favorite" && ch!=null){
            handledHome=request.revision;toggleTvFavorite(ch);return@LaunchedEffect
        }
        if(request.action=="toggle" && ch!=null){
            handledHome=request.revision
            if(player.playWhenReady && !voicePaused){voicePaused=true;player.pause()}
            else {voicePaused=false;autoRetry=0;retry++}
            return@LaunchedEffect
        }
        val list=(if(onlyFavorites)favoriteChannels else channels).distinctBy{it.url}
        if(list.isEmpty()){
            if(!loading && loadedCountry==selectedCountry)handledHome=request.revision
            return@LaunchedEffect
        }
        val pos=list.indexOfFirst{it.url==ch?.url}
        val target=when(request.action){
            "previous"->if(pos<0)list.lastIndex else (pos-1+list.size)%list.size
            "next"->if(pos<0)0 else (pos+1)%list.size
            "toggle"->if(pos<0)0 else pos
            else->-1
        }
        handledHome=request.revision
        list.getOrNull(target)?.let{chooseTv(it)}
    }
    SideEffect {
        voiceControl[0]={ action ->
            if(chosen==null)false else runCatching {
                when(action){
                    "active" -> player.playWhenReady && !voicePaused
                    "hasMedia" -> true
                    "pause" -> {voicePaused=true;player.pause();true}
                    "play" -> {voicePaused=false;autoRetry=0;retry++;true}
                    else -> false
                }
            }.getOrDefault(false)
        }
    }
    var buffering by remember { mutableStateOf(false) }
    var actuallyPlaying by remember { mutableStateOf(false) }
    var videoRendered by remember { mutableStateOf(false) }
    var videoTrack by remember { mutableStateOf(false) }

    DisposableEffect(player) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering=state==androidx.media3.common.Player.STATE_BUFFERING
                if(state==androidx.media3.common.Player.STATE_READY) { error=""; hadPlayback=true }
                if(state==androidx.media3.common.Player.STATE_ENDED) {error="STREAM_ENDED";autoRetry++}
            }
            override fun onIsPlayingChanged(value:Boolean) { actuallyPlaying=value }
            override fun onTracksChanged(tracks:androidx.media3.common.Tracks) {
                videoTrack=tracks.groups.any{it.type==androidx.media3.common.C.TRACK_TYPE_VIDEO && it.isSupported}
            }
            override fun onRenderedFirstFrame(){videoRendered=true}
            override fun onPlayerError(e: androidx.media3.common.PlaybackException) { buffering=false; error="Yayın açılamadı · ${e.errorCodeName}"; autoRetry++ }
        }
        player.addListener(listener)
        onDispose { voiceControl[0]={false}; player.removeListener(listener); player.stop(); player.release() }
    }

    LaunchedEffect(autoRetry,tvOnline,voicePaused) { if(!voicePaused && tvOnline && autoRetry in 1..4 && chosen != null) { kotlinx.coroutines.delay((900L*autoRetry).coerceAtMost(3600L)); attempt++; retry++ } }
    LaunchedEffect(networkEpoch,tvOnline) {
        if(!tvOnline) { runCatching { player.stop() }; buffering=false; if(chosen!=null) error="Offline" }
        else if(networkEpoch>0 && chosen!=null && !player.isPlaying) { autoRetry=0; attempt=0; retry++ }
    }
    LaunchedEffect(selectedCountry, reload, directoryRevision, tvOnline) {
        loading = true
        if(loadedCountry != selectedCountry) {
            loadedCountry=selectedCountry
            // Keep the current playing channel while browsing another country.
            channels = withContext(Dispatchers.IO) { loadInternetTV(selectedCountry,context,true) }
        }
        loading = true
        if(chosen==null)error = ""
        val manualRefresh=lastReload!=reload
        lastReload=reload
        val fresh = try { withContext(Dispatchers.IO) { loadInternetTV(selectedCountry,context,cachedOnly=!tvOnline,preferWorldCache=false) } }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { error = uiText(lang, "tvUnavailable"); emptyList() }
        if(fresh.isNotEmpty()) channels=fresh
        freshKeys=newMediaKeys(context,"tv")
        if(channels.isEmpty() && error.isEmpty()) error = mediaLabel(lang,"noResults")
        loading = false
    }
    var consumedVoice by remember { mutableIntStateOf(-1) }
    LaunchedEffect(voiceRevision, voiceQuery, channels, parkedVerified,loading,tvOnline,selectedCountry) {
        if(voiceQuery.isNotBlank() && consumedVoice!=voiceRevision) {
            channelSearch=voiceQuery; onlyFavorites=false; onlyNew=false; tvGroup="Tümü"
            val exact=channels.getOrNull(CarVoiceCommands.mediaMatch(voiceQuery,channels.map{it.title}))
            if(exact!=null) { consumedVoice=voiceRevision; voicePaused=false; chosen=exact; hadPlayback=false; autoRetry=0; attempt=0; retry++ }
            else if(!loading && tvOnline && selectedCountry!="XX"){selectedCountry="XX"}
        }
    }
    LaunchedEffect(allowVideo) {
        videoRendered=false
        if(!allowVideo) {fullScreen=false; player.clearVideoSurface()}
        else if(chosen!=null && tvOnline) {autoRetry=0;attempt=0;retry++}
    }
    LaunchedEffect(channels) {
        val merged = (favoriteChannels + channels.filter { it.url in favorites }).distinctBy { it.url }
        if(merged != favoriteChannels) { favoriteChannels = merged; saveTvFavorites(context,merged) }
    }
    LaunchedEffect(chosen, retry, tvOnline,voicePaused) {
        if(voicePaused){player.pause();buffering=false;return@LaunchedEffect}
        if(!tvOnline) { if(chosen!=null) error="Offline"; return@LaunchedEffect }
        if (chosen != null) error = ""
        if (chosen == null) {
            player.pause()
        } else {
            try {
                val ch = chosen!!
                val variants=(listOf(ch)+channels.filter { ch.id.isNotBlank() && it.id==ch.id }+favoriteChannels.filter{ch.id.isNotBlank() && it.id==ch.id}).distinctBy { it.url }
                val candidate=variants[attempt % variants.size]
                player.stop()
                videoRendered=false;videoTrack=false
                buffering=true
                prepareTvSource(player,candidate,attempt>=variants.size && !candidate.url.contains(".m3u8",true) && !candidate.url.contains(".mpd",true))
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { buffering=false; error=uiText(lang,"streamError"); autoRetry++ }
        }
    }
    LaunchedEffect(actuallyPlaying,chosen) {
        if(actuallyPlaying && chosen!=null){kotlinx.coroutines.delay(20000L);if(actuallyPlaying)autoRetry=0}
    }
    LaunchedEffect(chosen,retry,buffering,tvOnline) {
        if(tvOnline && chosen!=null && buffering) {
            kotlinx.coroutines.delay(if(hadPlayback) 18000L else 16000L)
            if(buffering) {
                player.stop(); buffering=false
                error="Yayın zaman aşımına uğradı · Tekrar dene"
                if(autoRetry<4) autoRetry++
            }
        }
    }

    SideEffect {
        onHomeState(TvHomeState(
            title=chosen?.title.orEmpty(),favorite=chosen?.url?.let{it in favorites}==true,hasChannel=chosen!=null,
            active=chosen!=null && (actuallyPlaying || buffering || player.playWhenReady) && !voicePaused,
            status=when{loading && chosen==null->uiText(lang,"loading");!tvOnline->mediaLabel(lang,"offline");buffering->mediaLabel(lang,"connecting");error.isNotBlank()->error;else->""}
        ))
    }
    // Home-mode TV audio keeps the very same player and favorite directory.
    // Never create/show a video surface while minimized.
    if(!visible)return
    if(displayProfileOpen) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest={displayProfileOpen=false},
            title={Text(tvDisplayText(lang,"title"))},
            text={
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Text(tvDisplayText(lang,"explain"))
                    MediaAction(tvDisplayText(lang,"driver"),accent,!rearPassengerDisplay){saveDisplayProfile(false)}
                    MediaAction(tvDisplayText(lang,"rear"),accent,rearPassengerDisplay){saveDisplayProfile(true)}
                }
            },
            confirmButton={androidx.compose.material3.TextButton(onClick={displayProfileOpen=false}){Text(uiText(lang,"close"))}}
        )
    }
    Surface(
            modifier = modifier.fillMaxWidth(if(fullScreen) 1f else 0.94f).fillMaxHeight(if(fullScreen) 1f else 0.88f),
            color = Color(0xFF111B27),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(2.dp, accent)
        ) {
            Column(Modifier.fillMaxSize().padding(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("📺 "+uiText(lang,"tv"),color=accent,fontSize=13.sp)
                    Spacer(Modifier.width(6.dp))
                    if(!fullScreen) androidx.compose.foundation.lazy.LazyRow(Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.CenterVertically) {
                        item { CountryMenu(lang,selectedCountry,accent) { selectedCountry=it; onlyFavorites=false; onlyNew=false } }
                        item { MediaAction("🌍 "+mediaLabel(lang,"world"),accent,selectedCountry=="XX" && !onlyFavorites && !onlyNew) { selectedCountry="XX"; onlyFavorites=false; onlyNew=false } }
                        item { MediaAction("🇹🇷 "+mediaLabel(lang,"turkey"),accent,selectedCountry=="TR" && !onlyFavorites && !onlyNew) { selectedCountry="TR"; onlyFavorites=false; onlyNew=false } }
                        item { MediaAction("★ "+mediaLabel(lang,"favorites"),accent,onlyFavorites) { onlyFavorites=!onlyFavorites; onlyNew=false } }
                        item { MediaAction("✦ "+mediaLabel(lang,"new"),accent,onlyNew) { onlyNew=!onlyNew; onlyFavorites=false } }
                        item { MediaAction("⟳",accent) { reload++ } }
                    }
                    if(chosen!=null && allowVideo) MediaAction(if(fullScreen) "⤡" else "⛶",accent,fullScreen) { fullScreen=!fullScreen }
                    if(fullScreen) Spacer(Modifier.weight(1f))
                    MediaAction(if(rearPassengerDisplay) tvDisplayText(lang,"rear") else tvDisplayText(lang,"driver"),accent,rearPassengerDisplay) { displayProfileOpen=true }
                    if(onMinimize!=null) MediaAction("−",accent) { onMinimize() }
                    Text("✕", color = Color.White, fontSize = 22.sp,
                        modifier = Modifier.clickable(onClick = onClose).padding(5.dp))
                }
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(2f).fillMaxHeight().background(Color.Black), contentAlignment = Alignment.Center) {
                        if (chosen == null) {
                            Column(horizontalAlignment=Alignment.CenterHorizontally) { CarUiIcon("tv",accent,Modifier.size(52.dp)); Text(uiText(lang,"selectChannel"),color=accent); Text(listOf("world","turkey","favorites","new").joinToString(" • "){mediaLabel(lang,it)},color=Color.LightGray,fontSize=12.sp) }
                        } else if(!allowVideo) {
                            Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                CarUiIcon("music",accent,Modifier.size(48.dp))
                                Text(chosen?.title.orEmpty(),color=Color.White,fontSize=14.sp)
                                Text(if(lang=="tr") "Sürücü ekranı · Ses yayını" else "Driver display · Audio",color=accent,fontSize=12.sp)
                                MediaAction(if(actuallyPlaying) "Ⅱ" else "▶",accent) { if(actuallyPlaying){voicePaused=true;player.pause()} else {voicePaused=false;player.play()} }
                            }
                        } else {
                            AndroidView(factory = { PlayerView(it).apply {
                                useController = true
                                this.player = player
                            } }, update = { it.player = player }, modifier = Modifier.fillMaxSize())
                        }
                        if(chosen!=null && allowVideo && actuallyPlaying && !videoRendered && !buffering && error.isBlank()) {
                            Text(if(videoTrack) {if(lang=="tr") "Görüntü hazırlanıyor…" else "Preparing video…"} else {if(lang=="tr") "Bu yayında desteklenen görüntü izi bulunamadı" else "No supported video track"},color=Color.White,fontSize=12.sp,modifier=Modifier.align(Alignment.BottomCenter).background(Color.Black.copy(alpha=.8f)).padding(5.dp))
                        }
                        if(chosen!=null && error.isNotBlank() && !buffering) Column(horizontalAlignment=Alignment.CenterHorizontally) { Text(error,color=Color.Yellow,fontSize=12.sp); MediaAction("⟳ "+mediaLabel(lang,"retry"),accent) { autoRetry=0; attempt=0; retry++ } }
                        if(buffering) Column(horizontalAlignment=Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color=accent)
                            Text(mediaLabel(lang,"connecting"),color=Color.White,fontSize=12.sp)
                        }
                    }
                    if(!fullScreen) {
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        if (loading) CircularProgressIndicator(color = accent)
                        if (error.isNotEmpty()) Text("$error · ⟳", color = Color.Yellow, fontSize = 12.sp, modifier=Modifier.clickable { if(chosen!=null) retry++ else reload++ })
                        Text("${if(onlyFavorites) favoriteChannels.size else channels.size} kanal · ${if(onlyFavorites) "★" else "☆"}",color=accent,modifier=Modifier.clickable { onlyFavorites=!onlyFavorites }.padding(4.dp))
                        MediaSearchField(channelSearch,{channelSearch=it},mediaLabel(lang,"channelSearch"),accent,Modifier.fillMaxWidth())
                        MediaGroupBar(tvGroup,accent,lang) { tvGroup=it }
                        val filtered = remember(channels,favoriteChannels,onlyFavorites,onlyNew,freshKeys,channelSearch,tvGroup) { (if(onlyFavorites) favoriteChannels else channels).filter { (it.title.contains(channelSearch,true) || it.category.contains(channelSearch,true) || it.id.contains(channelSearch,true)) && (!onlyNew || it.mediaKey() in freshKeys) && (tvGroup=="Tümü" || tvGroup in mediaGroups(it.title,it.category)) } }
                        LazyColumn(Modifier.weight(1f)) {
                            if(filtered.isEmpty()) item { Text(if(loading) uiText(lang,"loading") else if(onlyNew) mediaLabel(lang,"noNew") else if(onlyFavorites) mediaLabel(lang,"addFavorite") else mediaLabel(lang,"noResults"),color=accent,modifier=Modifier.padding(12.dp)) }
                            items(filtered,key={it.url}) { ch ->
                                Row(Modifier.fillMaxWidth().padding(vertical=2.dp).background(mediaRowColor(ch.title,ch.category),RoundedCornerShape(12.dp)),verticalAlignment=Alignment.CenterVertically) {
                                MediaArtwork(ch.logo,"tv",accent,tvOnline,Modifier.padding(start=6.dp).size(34.dp))
                                Text((if(ch.mediaKey() in freshKeys) "✦ " else "")+ch.title, color = if (chosen == ch) accent else Color.White,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f).clickable { chooseTv(ch) }.padding(8.dp))
                                Text(if(ch.url in favorites) "★" else "☆",color=accent,fontSize=22.sp,modifier=Modifier.clickable { toggleTvFavorite(ch) }.padding(8.dp))
                                }
                            }
                        }
                    }
                    }
                }
            }
        }
}
