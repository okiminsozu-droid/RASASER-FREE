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
    val categories: Set<String>, val logo: String?, val website: String?, val sources: List<TvSource>)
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
        fun arr(k: String) = data.getJSONArray(k).objects()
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
        val logos = arr("logos").filter { it.optBoolean("in_use",false) &&
            it.optString("format").uppercase(Locale.ROOT) in setOf("PNG","JPEG","WEBP","SVG","GIF","AVIF","APNG") &&
            secure(it.value("url")) != null }
            .groupBy { it.optString("channel") }
            .mapValues { (_, rows) -> rows.sortedWith(compareBy<JSONObject> { !it.isNull("feed") }
                .thenByDescending { it.optInt("width") }).first().optString("url") }
        val streams = arr("streams").mapNotNull { s ->
            val id = s.value("channel") ?: return@mapNotNull null
            val url = secure(s.value("url")) ?: return@mapNotNull null
            // Do not bypass geographic restrictions, access headers or paywalls.
            if (s.strings("labels").any { it.contains("geo",true) || it.contains("paid",true) } ||
                s.value("referrer") != null || s.value("user_agent") != null) return@mapNotNull null
            val q = s.value("quality") ?: ""
            id to TvSource(url,q,height(q),s.value("feed") ?: "")
        }.groupBy({it.first},{it.second}).mapValues { (_, v) ->
            v.distinctBy { it.url }.sortedByDescending { it.height }
        }
        val channels = arr("channels").mapNotNull { c ->
            val id = c.value("id") ?: return@mapNotNull null
            if (id in blocked || c.optBoolean("is_nsfw",false) || c.value("closed") != null)
                return@mapNotNull null
            val name = c.value("name") ?: return@mapNotNull null
            val groups = c.strings("categories").toSet().ifEmpty { setOf("other") }
            TvChannel(id,name,c.optString("country").uppercase(Locale.ROOT),groups,
                logos[id],secure(c.value("website")),streams[id].orEmpty())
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
        return if (age in 0L..21_600_000L) cached() else null
    }
    @Synchronized
    fun refresh(): TvCatalog {
        val data = JSONObject()
        for (key in endpoints) data.put(key, download(key))
        val catalog = CatalogParser.parse(data)
        check(catalog.countries.isNotEmpty() && catalog.channels.isNotEmpty()) { "Boş kanal listesi" }
        val output = cache.startWrite()
        try { output.write(data.toString().toByteArray(Charsets.UTF_8)); cache.finishWrite(output) }
        catch (e: Exception) { cache.failWrite(output); throw e }
        return catalog
    }
    private fun download(key: String): JSONArray {
        val c = URL("https://iptv-org.github.io/api/$key.json").openConnection() as HttpsURLConnection
        try {
            c.connectTimeout = 10000; c.readTimeout = 20000; c.instanceFollowRedirects = false
            check(c.responseCode == 200) { "Katalog HTTP ${c.responseCode}" }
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
