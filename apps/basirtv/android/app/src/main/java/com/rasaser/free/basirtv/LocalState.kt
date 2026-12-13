package com.rasaser.free.basirtv

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.text.Normalizer
import java.util.Locale

class Favorites(context: Context) {
    private val prefs = context.getSharedPreferences("basir_favorites", Context.MODE_PRIVATE)
    fun countries(): Set<String> = prefs.getStringSet("countries", emptySet())?.toSet().orEmpty()
    fun channels(): Set<String> = prefs.getStringSet("channels", emptySet())?.toSet().orEmpty()
    fun categories(): Set<String> = prefs.getStringSet("categories", emptySet())?.toSet().orEmpty()
    fun toggleCategory(id: String): Set<String> = toggle("categories", id)
    fun toggleCountry(id: String): Set<String> = toggle("countries", id)
    fun toggleChannel(id: String): Set<String> = toggle("channels", id)
    private fun toggle(key: String, id: String): Set<String> {
        val next = prefs.getStringSet(key, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (!next.add(id)) next.remove(id)
        prefs.edit().putStringSet(key, next.toSet()).apply()
        return next.toSet()
    }
}

enum class StreamHealth { UNKNOWN, VIDEO_OK, FAILED }
data class HealthRecord(val state: StreamHealth, val checkedAt: Long)

class HealthStore(context: Context) {
    private val prefs = context.getSharedPreferences("basir_health", Context.MODE_PRIVATE)
    private fun key(url: String): String = java.security.MessageDigest.getInstance("SHA-256")
        .digest(url.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }
    fun record(url: String, state: StreamHealth) {
        val k = key(url)
        val editor = prefs.edit()
        // Bound storage; no URLs or personal identifiers are persisted.
        if (prefs.all.size >= 2048 && !prefs.contains(k)) editor.clear()
        editor.putString(k, "${state.name}:${System.currentTimeMillis()}").apply()
    }
    fun read(url: String): HealthRecord {
        val parts = prefs.getString(key(url), null)?.split(':') ?: return HealthRecord(StreamHealth.UNKNOWN,0)
        val at = parts.getOrNull(1)?.toLongOrNull() ?: 0
        if (System.currentTimeMillis() - at !in 0L..86_400_000L) return HealthRecord(StreamHealth.UNKNOWN,at)
        val state = runCatching { StreamHealth.valueOf(parts[0]) }.getOrDefault(StreamHealth.UNKNOWN)
        return HealthRecord(state,at)
    }
    fun channel(ch: TvChannel): StreamHealth {
        val states = ch.sources.map { read(it.url).state }
        return when {
            states.any { it == StreamHealth.VIDEO_OK } -> StreamHealth.VIDEO_OK
            states.isNotEmpty() && states.all { it == StreamHealth.FAILED } -> StreamHealth.FAILED
            else -> StreamHealth.UNKNOWN
        }
    }
}

fun searchKey(value: String): String = Normalizer.normalize(value.lowercase(Locale.ROOT)
    .replace('ı','i'), Normalizer.Form.NFKD).replace(Regex("\\p{M}+"), "")
    .replace(Regex("[^\\p{L}\\p{N}]+")," ").trim()

fun searchMatches(query: String, text: String): Boolean {
    val haystack = searchKey(text)
    return searchKey(query).split(' ').filter(String::isNotBlank).all { haystack.contains(it) }
}

fun hasNetwork(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
