package com.rasaser.free.tinimax

import android.content.Context
import android.content.ContentUris
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject

data class LocalMedia(val uri: Uri, val name: String, val folder: String, val duration: Long, val bytes: Long, val modified: Long=0)

class LocalLibrary(private val context: Context) {
    private val prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)
    fun scan(video: Boolean): List<LocalMedia> {
        val volume = if (Build.VERSION.SDK_INT >= 29) MediaStore.VOLUME_EXTERNAL else "external"
        val base = if (video) MediaStore.Video.Media.getContentUri(volume) else MediaStore.Audio.Media.getContentUri(volume)
        val folderColumn = if (Build.VERSION.SDK_INT >= 29) "relative_path" else "_data"
        val result = mutableListOf<LocalMedia>()
        context.contentResolver.query(base, arrayOf("_id","_display_name",folderColumn,"duration","_size","date_modified"), null,null,"_display_name ASC")?.use { c ->
            while (c.moveToNext()) {
                val folder = c.getString(2).orEmpty().let { if (Build.VERSION.SDK_INT >= 29) it.trimEnd('/') else it.substringBeforeLast('/', "") }
                result.add(LocalMedia(ContentUris.withAppendedId(base,c.getLong(0)),c.getString(1) ?: "Media",folder,c.getLong(3),c.getLong(4),c.getLong(5)))
            }
        }
        return result.sortedBy { it.name.lowercase() }
    }
    fun favorites(): List<Uri> = readUris(prefs.getString("favorites","[]").orEmpty())
    fun toggleFavorite(uri: Uri): Boolean {
        val list = favorites().toMutableList()
        val added = if (list.remove(uri)) false else { list.add(uri); true }
        prefs.edit().putString("favorites",encode(list)).apply()
        return added
    }
    fun playlists(): Map<String,List<Uri>> {
        val json = runCatching { JSONObject(prefs.getString("playlists","{}").orEmpty()) }.getOrElse { JSONObject() }
        return json.keys().asSequence().associateWith { readUris(json.optJSONArray(it)?.toString() ?: "[]") }
    }
    fun addToPlaylist(name: String, uri: Uri) {
        val normalized = name.trim().take(80)
        require(normalized.isNotBlank())
        val lists = playlists().toMutableMap()
        lists[normalized] = (lists[normalized].orEmpty() + uri).distinct()
        saveLists(lists)
    }
    fun replaceUri(old:Uri,new:Uri?){
        fun replace(list:List<Uri>)=list.mapNotNull{if(it==old)new else it}.distinct()
        prefs.edit().putString("favorites",encode(replace(favorites()))).apply()
        saveLists(playlists().mapValues{replace(it.value)})
    }
    fun deletePlaylist(name: String) { saveLists(playlists().filterKeys { it != name }) }
    private fun saveLists(lists: Map<String,List<Uri>>) {
        val json = JSONObject()
        lists.forEach { (k,v) -> json.put(k,JSONArray(encode(v))) }
        prefs.edit().putString("playlists",json.toString()).apply()
    }
    private fun readUris(raw: String): List<Uri> = runCatching {
        val a = JSONArray(raw)
        (0 until a.length()).map { Uri.parse(a.getString(it)) }.filter { it.scheme == "content" || it.scheme == "file" }
    }.getOrDefault(emptyList())
    private fun encode(list: List<Uri>) = JSONArray(list.map { it.toString() }).toString()
}
