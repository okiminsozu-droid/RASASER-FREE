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
    return try { c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() } } finally { c.disconnect() }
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

data class RadioStation(val title: String, val url: String, val stationId: String, val tags: String = "", val countryCode: String = "")
data class TvChannel(val title: String, val url: String, val category: String = "", val id: String = "", val countryCode: String = "")
data class CountryEntry(val iso: String, val name: String, val flag: String)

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
fun MediaGroupBar(selected: String, accent: Color, onSelect: (String) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
        items(mediaGroupNames) { name ->
            Surface(color=if(name==selected) accent else Color(0xFF28241E),shape=RoundedCornerShape(18.dp),modifier=Modifier.clickable { onSelect(name) }) {
                Text(name,color=if(name==selected) Color.Black else Color.White,fontSize=12.sp,modifier=Modifier.padding(horizontal=12.dp,vertical=7.dp))
            }
        }
    }
}

@Composable
fun rememberMediaNetworkEpoch(): Int {
    val context=LocalContext.current.applicationContext
    var epoch by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val cm=context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val handler=android.os.Handler(android.os.Looper.getMainLooper())
        var last: android.net.Network? = null
        var disposed=false
        val callback=object: android.net.ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) {
                handler.post {
                    if(!disposed) {
                        if(caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                            if(last!=network) { last=network; epoch++ }
                        } else if(last==network) last=null
                    }
                }
            }
            override fun onLost(network: android.net.Network) { handler.post { if(last==network) last=null } }
        }
        val registered=runCatching { cm.registerDefaultNetworkCallback(callback); true }.getOrDefault(false)
        onDispose { disposed=true; if(registered) runCatching { cm.unregisterNetworkCallback(callback) } }
    }
    return epoch
}


// Store favorite names together with URLs so they survive country changes and restarts.
fun readRadioFavorites(context: Context): List<RadioStation> {
    val raw = context.getSharedPreferences("media_favorites_v33", Context.MODE_PRIVATE).getString("radio", "[]")
    return runCatching {
        val a = JSONArray(raw ?: "[]")
        List(a.length()) { i ->
            val x = a.getJSONObject(i)
            RadioStation(x.getString("title"), x.getString("url"), x.optString("id"), x.optString("tags"), x.optString("country"))
        }.filter { streamUrl(it.url) }.distinctBy { it.url }
    }.getOrDefault(emptyList())
}
fun saveRadioFavorites(context: Context, stations: List<RadioStation>) {
    val a = JSONArray()
    stations.distinctBy { it.url }.forEach { a.put(JSONObject().put("title",it.title).put("url",it.url).put("id",it.stationId).put("tags",it.tags).put("country",it.countryCode)) }
    context.getSharedPreferences("media_favorites_v33", Context.MODE_PRIVATE).edit().putString("radio",a.toString()).apply()
}
private fun readTvFavorites(context: Context): List<TvChannel> {
    val raw = context.getSharedPreferences("media_favorites_v33", Context.MODE_PRIVATE).getString("tv", "[]")
    return runCatching {
        val a = JSONArray(raw ?: "[]")
        List(a.length()) { i ->
            val x = a.getJSONObject(i)
            TvChannel(x.getString("title"),x.getString("url"),x.optString("category"),x.optString("id"),x.optString("country"))
        }.filter { streamUrl(it.url) }.distinctBy { it.url }
    }.getOrDefault(emptyList())
}
private fun saveTvFavorites(context: Context, channels: List<TvChannel>) {
    val a = JSONArray()
    channels.distinctBy { it.url }.forEach { a.put(JSONObject().put("title",it.title).put("url",it.url).put("category",it.category).put("id",it.id).put("country",it.countryCode)) }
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

fun fetchWorldRadio(code: String, context: Context? = null, cachedOnly: Boolean = false): List<RadioStation> {
    val country = code.uppercase(Locale.ROOT).takeIf { it.length == 2 && it.all { c -> c in 'A'..'Z' } } ?: return emptyList()
    fun parse(response: String): List<RadioStation> {
        val array = JSONArray(response)
        val result = mutableListOf<RadioStation>()
        for (i in 0 until array.length()) {
            val station = array.optJSONObject(i) ?: continue
            val url = station.optString("url_resolved").ifBlank { station.optString("url") }
            val name = station.optString("name").trim()
            if (streamUrl(url) && name.isNotBlank()) result += RadioStation(name, url, station.optString("stationuuid"), station.optString("tags"), station.optString("countrycode"))
        }
        return result.distinctBy { it.url }
    }
    val key = "radio_$country"
    fun cached() = runCatching { parse(readDirectoryCache(context,key) ?: "[]") }.getOrDefault(emptyList())
    if(country != "XX") {
        val global = runCatching { parse(readDirectoryCache(context,"radio_XX") ?: "[]").filter { it.countryCode.equals(country,true) } }.getOrDefault(emptyList())
        if(global.isNotEmpty()) return global
    }
    if(cachedOnly) return cached()
    val servers = listOf("https://all.api.radio-browser.info", "https://de1.api.radio-browser.info")
    for (server in servers) {
        try {
            val endpoint = if(country == "XX") "stations" else "stations/bycountrycodeexact/$country"
            val response = mediaGet("$server/json/$endpoint?hidebroken=true&order=clickcount&reverse=true&limit=100000")
            val result = parse(response)
            if(result.isNotEmpty()) {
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
    val metadataRaw=if(country=="xx" && !cachedOnly) {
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
        fun attribute(line: String, key: String): String =
            line.substringAfter(key + "=\"", "").substringBefore('"')
        for(line in playlist.lineSequence()) {
            val value=line.trim()
            if(value.startsWith("#EXTINF:",true)) {
                title=value.substringAfterLast(',').trim()
                category=attribute(value,"group-title")
                id=attribute(value,"tvg-id")
            } else if(streamUrl(value)) {
                if(title.isNotEmpty()) {
                    val meta=metadata[id]
                    val previous=found[value]
                    val categories=listOf(previous?.category.orEmpty(),category,meta?.second.orEmpty()).flatMap { it.split(",") }.map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(",")
                    found[value]=TvChannel(title,value,categories,id,meta?.first.orEmpty())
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
    if(result.isNotEmpty() && fresh!=null) { writeDirectoryCache(context,key,fresh); return result }
    return parse(cached)
}

@Composable
fun CountryMenu(lang: String, selected: String, accent: Color, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    val countries = remember(lang) { listOf(CountryEntry("XX","Dünya","🌍")) + worldCountries(lang) }
    val current = remember(countries, selected) { countries.find { it.iso == selected } }
    // A LazyColumn inside DropdownMenu crashes on some Compose versions because it
    // requests SubcomposeLayout intrinsic measurements. A separate, in-app Dialog
    // is layout-safe and keeps the dashboard visible behind it.
    Text(
        text = "${current?.flag ?: "🌍"} ${current?.name ?: selected}  ▾",
        color = accent, fontSize = 12.sp, maxLines = 1,
        modifier = Modifier.clickable { search = ""; expanded = true }.padding(vertical = 3.dp)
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
                color = Color(0xFF15110B),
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

@Composable
fun TelevisionWindow(
    country: String, lang: String, speedKmh: Int, parkedVerified: Boolean, accent: Color,
    modifier: Modifier = Modifier, directoryRevision: Int = 0, onClose: () -> Unit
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
    var favorites by remember { mutableStateOf(tvPrefs.getStringSet("favorites", emptySet()).orEmpty().toSet()) }
    var onlyFavorites by remember { mutableStateOf(false) }
    var favoriteChannels by remember { mutableStateOf(readTvFavorites(context)) }
    var autoRetry by remember { mutableIntStateOf(0) }
    var channels by remember { mutableStateOf<List<TvChannel>>(emptyList()) }
    var chosen by remember { mutableStateOf<TvChannel?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val player = remember(context) { newLivePlayer(context) }
    var buffering by remember { mutableStateOf(false) }

    DisposableEffect(player) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering=state==androidx.media3.common.Player.STATE_BUFFERING
                if(state==androidx.media3.common.Player.STATE_READY) { error=""; autoRetry=0 }
            }
            override fun onPlayerError(e: androidx.media3.common.PlaybackException) { buffering=false; error="Yayın açılamadı · ${e.errorCodeName}"; autoRetry++ }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.stop(); player.release() }
    }

    LaunchedEffect(autoRetry) { if(autoRetry in 1..2 && chosen != null) { kotlinx.coroutines.delay(2000L * autoRetry); retry++ } }
    LaunchedEffect(selectedCountry, reload, directoryRevision) {
        if(loadedCountry != selectedCountry) {
            loadedCountry=selectedCountry
            chosen=null
            player.stop()
            channels = withContext(Dispatchers.IO) { loadInternetTV(selectedCountry,context,true) }
        }
        loading = true
        error = ""
        val manualRefresh=lastReload!=reload
        lastReload=reload
        val fresh = try { withContext(Dispatchers.IO) { loadInternetTV(selectedCountry,context,preferWorldCache=!manualRefresh) } }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { error = uiText(lang, "tvUnavailable"); emptyList() }
        if(fresh.isNotEmpty()) channels=fresh
        if(channels.isEmpty() && error.isEmpty()) error = "Kanal bulunamadı · Yenile"
        loading = false
    }
    LaunchedEffect(channels) {
        val merged = (favoriteChannels + channels.filter { it.url in favorites }).distinctBy { it.url }
        if(merged != favoriteChannels) { favoriteChannels = merged; saveTvFavorites(context,merged) }
    }
    LaunchedEffect(chosen, retry) {
        if (chosen != null) error = ""
        if (chosen == null) {
            player.pause()
        } else {
            try {
                val ch = chosen!!
                player.stop()
                buffering=true
                player.setMediaItem(liveItem(ch.url,true))
                player.prepare()
                player.playWhenReady = true
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { buffering=false; error=uiText(lang,"streamError"); autoRetry++ }
        }
    }
    LaunchedEffect(chosen,retry,buffering) {
        if(chosen!=null && buffering) {
            kotlinx.coroutines.delay(20000L)
            if(buffering) {
                player.stop(); buffering=false
                error="Yayın zaman aşımına uğradı · Tekrar dene"
                if(autoRetry<2) autoRetry++
            }
        }
    }

    Surface(
            modifier = modifier.fillMaxWidth(0.94f).fillMaxHeight(0.88f),
            color = Color(0xFF15110B),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(2.dp, accent)
        ) {
            Column(Modifier.fillMaxSize().padding(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(uiText(lang, "tv"), color = accent)
                    Spacer(Modifier.width(12.dp))
                    CountryMenu(lang, selectedCountry, accent) { selectedCountry = it }
                    Text("🌍 Dünya",color=accent,modifier=Modifier.clickable { selectedCountry="XX" }.padding(8.dp))
                    Text("⟳",color=accent,modifier=Modifier.clickable { reload++ }.padding(8.dp))
                    Spacer(Modifier.weight(1f))
                    Text("✕", color = Color.White, fontSize = 22.sp,
                        modifier = Modifier.clickable(onClick = onClose).padding(5.dp))
                }
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(2f).fillMaxHeight().background(Color.Black), contentAlignment = Alignment.Center) {
                        if (chosen == null) {
                            Text(uiText(lang, "selectChannel"), color = Color.LightGray)
                        } else {
                            AndroidView(factory = { PlayerView(it).apply {
                                useController = true
                                this.player = player
                            } }, update = { it.player = player }, modifier = Modifier.fillMaxSize())
                        }
                        if(buffering) Column(horizontalAlignment=Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color=accent)
                            Text("Yayın bağlanıyor…",color=Color.White,fontSize=12.sp)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        if (loading) CircularProgressIndicator(color = accent)
                        if (error.isNotEmpty()) Text("$error · ⟳", color = Color.Yellow, fontSize = 12.sp, modifier=Modifier.clickable { if(chosen!=null) retry++ else reload++ })
                        Text("${if(onlyFavorites) favoriteChannels.size else channels.size} kanal · ${if(onlyFavorites) "★" else "☆"}",color=accent,modifier=Modifier.clickable { onlyFavorites=!onlyFavorites }.padding(4.dp))
                        androidx.compose.material3.OutlinedTextField(channelSearch,{channelSearch=it},singleLine=true,label={Text("Kanal ara")},modifier=Modifier.fillMaxWidth())
                        MediaGroupBar(tvGroup,accent) { tvGroup=it }
                        val filtered = remember(channels,favoriteChannels,onlyFavorites,channelSearch,tvGroup) { (if(onlyFavorites) favoriteChannels else channels).filter { (it.title.contains(channelSearch,true) || it.category.contains(channelSearch,true) || it.id.contains(channelSearch,true)) && (tvGroup=="Tümü" || tvGroup in mediaGroups(it.title,it.category)) } }
                        LazyColumn(Modifier.weight(1f)) {
                            items(filtered,key={it.url}) { ch ->
                                Row(Modifier.fillMaxWidth().padding(vertical=2.dp).background(Color(0xFF28241E),RoundedCornerShape(12.dp)),verticalAlignment=Alignment.CenterVertically) {
                                Text(ch.title, color = if (chosen == ch) accent else Color.White,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f).clickable { autoRetry=0; chosen = ch; retry++ }.padding(8.dp))
                                Text(if(ch.url in favorites) "★" else "☆",color=accent,modifier=Modifier.clickable { favorites=if(ch.url in favorites) favorites-ch.url else favorites+ch.url; favoriteChannels=if(ch.url in favorites) (favoriteChannels+ch).distinctBy { it.url } else favoriteChannels.filterNot { it.url == ch.url }; saveTvFavorites(context,favoriteChannels); tvPrefs.edit().putStringSet("favorites",favorites).apply() }.padding(8.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
}
