package com.rasaser.free.basirtv

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.util.Locale

data class TvCountry(val code: String, val name: String, val flag: String)
data class TvCategory(val id: String, val name: String)
data class TvChannel(val id: String, val name: String, val country: String,
    val categories: Set<String>, val logo: String?, val website: String?, val sources: List<TvSource>, val languages: Set<String> = emptySet())
data class TvSource(val url: String, val quality: String, val height: Int, val feed: String)
data class TvCatalog(val countries: List<TvCountry>, val categories: List<TvCategory>,
    val channels: List<TvChannel>, val saved: Boolean = false)

object CatalogParser {
    private fun JSONArray.objects() = (0 until length()).mapNotNull { optJSONObject(it) }
    private fun JSONObject.strings(key: String): List<String> {
        val a = optJSONArray(key) ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optString(it).takeIf(String::isNotBlank) }
    }
    private fun JSONObject.value(key: String): String? =
        if (isNull(key)) null else optString(key).trim().takeIf(String::isNotEmpty)
    fun secure(value: String?): String? = value?.takeIf {
        val u = Uri.parse(it)
        u.scheme.equals("https", true) && !u.host.isNullOrBlank() && u.userInfo == null
    }
    fun flag(code: String): String = if (code.matches(Regex("[A-Z]{2}")))
        String(code.map { 0x1F1E6 + (it - 'A') }.toIntArray(), 0, 2) else "🌐"
    private fun height(value: String): Int = Regex("([0-9]{3,4})[pi]", RegexOption.IGNORE_CASE)
        .find(value)?.groupValues?.get(1)?.toIntOrNull() ?: 0

    fun parse(data: JSONObject, saved: Boolean = false): TvCatalog {
        fun arr(k: String) = (data.optJSONArray(k) ?: JSONArray()).objects()
        val countries = arr("countries").mapNotNull { c ->
            val code = c.value("code")?.uppercase(Locale.ROOT) ?: return@mapNotNull null
            TvCountry(code, Locale("", code).getDisplayCountry(Locale.getDefault())
                .takeIf { it.isNotBlank() && it != code } ?: c.optString("name", code),
                c.value("flag") ?: flag(code))
        }.distinctBy { it.code }
        val local = Locale.getISOCountries().map { code ->
            TvCountry(code, Locale("",code).getDisplayCountry(Locale.getDefault()), flag(code))
        }
        val categoryNames = mapOf("general" to "Genel", "news" to "Haber", "sports" to "Spor",
            "music" to "Müzik", "movies" to "Sinema", "series" to "Dizi", "documentary" to "Belgesel",
            "kids" to "Çocuk", "education" to "Eğitim", "religious" to "Dini", "culture" to "Kültür",
            "entertainment" to "Eğlence", "lifestyle" to "Yaşam", "science" to "Bilim",
            "business" to "Ekonomi", "weather" to "Hava durumu", "other" to "Diğer")
        val categories = (arr("categories").mapNotNull { c -> c.value("id")?.let {
            TvCategory(it, categoryNames[it] ?: c.optString("name",it))
        }} + categoryNames.map { TvCategory(it.key,it.value) }).distinctBy { it.id }.sortedBy { it.name }
        val blocked = arr("blocklist").mapNotNull { it.value("channel") }.toSet()
        val logos = arr("logos").filter { it.optBoolean("in_use",true) &&
            it.optString("format").uppercase(Locale.ROOT) in setOf("PNG","JPEG","WEBP","SVG","GIF","AVIF","APNG") &&
            secure(it.value("url")) != null }
            .groupBy { it.optString("channel") }
            .mapValues { (_, rows) -> rows.sortedWith(compareBy<JSONObject> { !it.isNull("feed") }
                .thenByDescending { it.optInt("width") }).first().optString("url") }
        val streams = arr("streams").mapNotNull { s ->
            val id = s.value("channel") ?: return@mapNotNull null
            val url = secure(s.value("url")) ?: return@mapNotNull null
            // Do not bypass geographic restrictions, access headers or paywalls.
            if ((s.strings("labels") + s.optString("title")).any { it.contains("geo",true) || it.contains("paid",true) } ||
                s.value("referrer") != null || s.value("user_agent") != null) return@mapNotNull null
            val q = s.value("quality") ?: ""
            id to TvSource(url,q,height(q),s.value("feed") ?: "")
        }.groupBy({it.first},{it.second}).mapValues { (_, v) ->
            v.distinctBy { it.url }.sortedByDescending { it.height }
        }
        val feedLanguages = arr("feeds").groupBy { it.optString("channel") }
        val channels = arr("channels").mapNotNull { c ->
            val id = c.value("id") ?: return@mapNotNull null
            if (id in blocked || c.optBoolean("is_nsfw",false) || c.value("closed") != null)
                return@mapNotNull null
            val name = c.value("name") ?: return@mapNotNull null
            val groups = c.strings("categories").toSet().ifEmpty { setOf("other") }
            TvChannel(id,name,c.optString("country").uppercase(Locale.ROOT),groups,
                logos[id],secure(c.value("website")),streams[id].orEmpty(),
                (feedLanguages[id].orEmpty().flatMap { it.strings("languages") } + c.strings("languages")).toSet())
        }.distinctBy { it.id }.sortedBy { it.name.lowercase(Locale.ROOT) }
        return TvCatalog((countries + local).distinctBy { it.code }.sortedBy { it.name }, categories, channels,saved)
    }
}

class CatalogRepository(private val context: Context) {
    private val cache = AtomicFile(File(context.filesDir,"world_catalog_v1.json"))
    private val endpoints = listOf("countries","categories","channels","logos","streams","blocklist")
    // Call only on a worker thread. Last good snapshot remains usable if refresh fails.
    @Synchronized
    fun cached(): TvCatalog? = runCatching {
        CatalogParser.parse(JSONObject(String(cache.readFully(),Charsets.UTF_8)),true)
    }.getOrNull()
    @Synchronized
    fun freshCache(): TvCatalog? {
        val age = System.currentTimeMillis() - cache.baseFile.lastModified()
        return if (age in 0L..1_800_000L) cached() else null
    }
    fun bundled(): TvCatalog? = runCatching {
        context.assets.open("world_catalog.json").bufferedReader().use { CatalogParser.parse(JSONObject(it.readText()),true) }
            .takeIf { it.channels.any { ch -> ch.sources.isNotEmpty() } }
    }.getOrNull()
    fun initial(): TvCatalog {
        val seed = JSONObject("""{"countries":[],"categories":[],"blocklist":[],"logos":[],"channels":[{"id":"TRTWorld.tr","name":"TRT World","country":"TR","categories":["news"],"website":"https://www.trtworld.com/"},{"id":"TRTBelgesel.tr","name":"TRT Belgesel","country":"TR","categories":["documentary"],"website":"https://www.trtbelgesel.com.tr/"},{"id":"TRTSpor.tr","name":"TRT Spor","country":"TR","categories":["sports"],"website":"https://www.trtspor.com.tr/"},{"id":"France24English.fr","name":"France 24 English","country":"FR","categories":["news"],"website":"https://www.france24.com/en/"},{"id":"DWEnglish.de","name":"DW English","country":"DE","categories":["news"],"website":"https://www.dw.com/"},{"id":"NHKWorldJapan.jp","name":"NHK WORLD-JAPAN","country":"JP","categories":["news"],"website":"https://www3.nhk.or.jp/nhkworld/"}],"streams":[{"channel":"TRTWorld.tr","url":"https://tv-trtworld.medya.trt.com.tr/master.m3u8"},{"channel":"TRTBelgesel.tr","url":"https://tv-trtbelgesel.medya.trt.com.tr/master.m3u8"},{"channel":"TRTSpor.tr","url":"https://tv-trtspor1.medya.trt.com.tr/master.m3u8"},{"channel":"France24English.fr","url":"https://live.france24.com/hls/live/2037218/F24_EN_HI_HLS/master_5000.m3u8"},{"channel":"DWEnglish.de","url":"https://dwamdstream102.akamaized.net/hls/live/2015525/dwstream102/master.m3u8"},{"channel":"NHKWorldJapan.jp","url":"https://nhk.lls.pbs.org/index.m3u8"}]}""")
        return CatalogParser.parse(seed)
    }
    @Synchronized
    fun refresh(): TvCatalog {
        val data = JSONObject()
        // Essential metadata first; a failed logo or country endpoint must not erase channels.
        for (key in listOf("blocklist","streams","channels")) data.put(key, download(key))
        val previous = runCatching { JSONObject(String(cache.readFully(),Charsets.UTF_8)) }.getOrNull()
        compact(data)
        for (key in listOf("countries","categories","logos","feeds")) {
            data.put(key, runCatching { download(key) }.getOrElse { previous?.optJSONArray(key) ?: JSONArray() })
            if(key=="logos" || key=="feeds") compact(data)
        }
        val catalog = CatalogParser.parse(data)
        check(catalog.countries.isNotEmpty() && catalog.channels.any { it.sources.isNotEmpty() }) { "Boş kanal listesi" }
        val output = cache.startWrite()
        try { output.write(data.toString().toByteArray(Charsets.UTF_8)); cache.finishWrite(output) }
        catch (e: Exception) { cache.failWrite(output); throw e }
        return catalog
    }
    private fun compact(data: JSONObject) {
        val blocked = data.optJSONArray("blocklist") ?: JSONArray()
        val denied = (0 until blocked.length()).mapNotNull { blocked.optJSONObject(it)?.optString("channel") }.toSet()
        val streams = data.optJSONArray("streams") ?: JSONArray()
        val good = JSONArray()
        val ids = mutableSetOf<String>()
        for(i in 0 until streams.length()) {
            val row=streams.optJSONObject(i) ?: continue
            val id=row.optString("channel")
            if(id.isBlank() || id=="null" || id in denied || CatalogParser.secure(row.optString("url"))==null) continue
            if(!row.isNull("referrer") && row.optString("referrer").isNotBlank()) continue
            if(!row.isNull("user_agent") && row.optString("user_agent").isNotBlank()) continue
            val label=row.optString("labels")+" "+row.optString("title")
            if(label.contains("Geo-blocked",true) || label.contains("paid",true)) continue
            ids.add(id); good.put(row)
        }
        data.put("streams",good)
        for(key in listOf("channels","logos","feeds")) {
            val rows=data.optJSONArray(key) ?: continue
            val kept=JSONArray()
            for(i in 0 until rows.length()) {
                val row=rows.optJSONObject(i) ?: continue
                if(row.optString(if(key=="channels") "id" else "channel") in ids) kept.put(row)
            }
            data.put(key,kept)
        }
    }

    private fun download(key: String): JSONArray {
        val bases=listOf("https://iptv-org.github.io/api/","https://raw.githubusercontent.com/iptv-org/api/refs/heads/gh-pages/")
        var last: Exception?=null
        for(base in bases) {
            try { return downloadFrom(base+key+".json") }
            catch(e:Exception) { last=e }
        }
        throw java.io.IOException("Katalog $key alınamadı",last)
    }
    private fun downloadFrom(address: String): JSONArray {
        val c = URL(address).openConnection() as HttpsURLConnection
        try {
            c.connectTimeout = 5000; c.readTimeout = 8000; c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent","BASIR-TV/0.8")
            c.setRequestProperty("Accept","application/json")
            check(c.responseCode == 200 && c.url.protocol == "https") { "Katalog HTTP ${c.responseCode}" }
            val out = java.io.ByteArrayOutputStream()
            c.inputStream.use { input ->
                val buffer = ByteArray(16384)
                while (true) {
                    val n = input.read(buffer); if (n < 0) break
                    check(out.size() + n <= 48 * 1024 * 1024) { "Katalog boyut sınırı" }
                    out.write(buffer,0,n)
                }
            }
            return JSONArray(out.toString("UTF-8"))
        } finally { c.disconnect() }
    }
}
