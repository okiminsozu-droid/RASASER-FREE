package com.rasaser.launcher

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.ContentUris
import android.content.pm.PackageManager
import android.media.audiofx.Equalizer
import android.media.audiofx.BassBoost
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray

data class LocalSong(val uri: String, val title: String)

private fun scanSongs(ctx: Context): List<LocalSong> {
    val out = mutableListOf<LocalSong>()
    val volumes = if (Build.VERSION.SDK_INT >= 29) MediaStore.getExternalVolumeNames(ctx) else setOf("external")
    for (volume in volumes) runCatching {
        val base = MediaStore.Audio.Media.getContentUri(volume)
        ctx.contentResolver.query(base, arrayOf("_id", "title"), "is_music=1", null, "title ASC")?.use { c ->
            while (c.moveToNext()) out += LocalSong(ContentUris.withAppendedId(base,c.getLong(0)).toString(), c.getString(1) ?: "Audio")
        }
    }
    return out.distinctBy { it.uri }
}

@Composable
fun LocalMusicPanel(open: Boolean, accent: Color, onClose: () -> Unit, control: Array<(String)->Boolean>, onPlay: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("local_music_v3", Context.MODE_PRIVATE) }
    val player = remember { ExoPlayer.Builder(ctx.applicationContext).build().apply {
        setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
        setHandleAudioBecomingNoisy(true)
    } }
    var scanned by remember { mutableStateOf<List<LocalSong>>(emptyList()) }
    var added by remember { mutableStateOf(prefs.getStringSet("added", emptySet()).orEmpty().map { LocalSong(it, Uri.parse(it).lastPathSegment ?: "Audio") }) }
    val songs = remember(scanned,added) { (scanned + added).distinctBy { it.uri } }
    var refresh by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var title by remember { mutableStateOf("") }
    var playing by remember { mutableStateOf(false) }
    var eq by remember { mutableStateOf<Equalizer?>(null) }
    var bass by remember { mutableStateOf<BassBoost?>(null) }
    var bands by remember { mutableStateOf<List<Int>>(emptyList()) }
    var bassValue by remember { mutableIntStateOf(prefs.getInt("bass",0)) }
    var restored by remember { mutableStateOf(false) }
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val accepted = uris.mapNotNull { uri ->
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val name = ctx.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) it.getString(0) else null }
                LocalSong(uri.toString(),name ?: uri.lastPathSegment ?: "Audio")
            }.getOrNull()
        }
        added = (added + accepted).distinctBy { it.uri }
        prefs.edit().putStringSet("added",added.map { it.uri }.toSet()).apply()
    }
    fun start(song: LocalSong) {
        onPlay()
        val queue = songs.ifEmpty { listOf(song) }
        player.setMediaItems(queue.map { MediaItem.Builder().setUri(it.uri).setMediaId(it.uri).setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).build()).build() },queue.indexOf(song).coerceAtLeast(0),0L)
        player.prepare()
        player.play()
    }
    SideEffect {
        control[0]={ action ->
            runCatching {
                when(action){
                    "active" -> player.playWhenReady && player.mediaItemCount>0
                    "hasMedia" -> player.mediaItemCount>0
                    "next" -> if(player.hasNextMediaItem()){player.seekToNextMediaItem();true}else false
                    "previous" -> if(player.hasPreviousMediaItem()){player.seekToPreviousMediaItem();true}else false
                    "pause" -> if(player.mediaItemCount>0){player.pause();true}else false
                    "play" -> if(player.mediaItemCount>0){onPlay();player.play();true}else songs.firstOrNull()?.let{start(it);true}?:false
                    else -> false
                }
            }.getOrDefault(false)
        }
    }
    DisposableEffect(player) {
        onDispose {
            control[0]={false}
            runCatching { player.currentMediaItem?.let { prefs.edit().putString("last",it.mediaId).putLong("position",player.currentPosition.coerceAtLeast(0L)).apply() } }
            runCatching { eq?.release() }; runCatching { bass?.release() }; runCatching { player.release() }
        }
    }

    LaunchedEffect(refresh,open) {
        if(!open) return@LaunchedEffect
        scanned = withContext(Dispatchers.IO) { scanSongs(ctx) }
        if (!restored && (scanned + added).isNotEmpty()) {
            restored = true
            val saved = prefs.getString("last",null)
            val queue = (scanned + added).distinctBy { it.uri }
            val index = queue.indexOfFirst { it.uri == saved }
            if(index >= 0 && player.mediaItemCount == 0) {
                player.setMediaItems(queue.map { MediaItem.Builder().setUri(it.uri).setMediaId(it.uri).setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).build()).build() },index,prefs.getLong("position",0L))
                player.prepare()
            }
        }
    }
    LaunchedEffect(player,open) {
        var lastSaveAt=0L
        var lastSavedId:String?=null
        while(true) {
            playing = player.isPlaying
            position = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.coerceAtLeast(0L)
            title = player.mediaMetadata.title?.toString().orEmpty()
            player.currentMediaItem?.let {
                val now=android.os.SystemClock.elapsedRealtime()
                if(player.playbackState==Player.STATE_READY && (it.mediaId!=lastSavedId || now-lastSaveAt>=10000L)) {
                    prefs.edit().putString("last",it.mediaId).putLong("position",position).apply()
                    lastSavedId=it.mediaId; lastSaveAt=now
                }
            }
            if(eq == null && player.audioSessionId > 0) {
                eq = runCatching { Equalizer(0,player.audioSessionId).apply { enabled = true } }.getOrNull()
                eq?.let { e -> bands = List(e.numberOfBands.toInt()) { i ->
                    val level = prefs.getInt("band"+i,0).coerceIn(e.bandLevelRange[0].toInt(),e.bandLevelRange[1].toInt())
                    runCatching { e.setBandLevel(i.toShort(),level.toShort()) }; level
                } }
                bass = runCatching { BassBoost(0,player.audioSessionId).apply { enabled = true; setStrength(bassValue.toShort()) } }.getOrNull()
            }
            delay(if(open || playing) 1000L else 5000L)
        }
    }
    var preset by remember { mutableIntStateOf(prefs.getInt("preset",0)) }
    if(open) Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        MaterialTheme(colorScheme=darkColorScheme(primary=accent, onPrimary=Color.Black, secondary=accent, surface=Color(0xFF15110B))) {
        Surface(Modifier.fillMaxWidth(.92f).fillMaxHeight(.9f),color=Color(0xFF15110B)) {
            Column(Modifier.fillMaxSize().padding(8.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("RaSaSeR Music",color=accent,fontSize=15.sp,modifier=Modifier.weight(1f))
                    Text("✕",color=accent,fontSize=20.sp,modifier=Modifier.clickable(onClick=onClose).padding(6.dp))
                }
                Row(Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text("⟳ Tara",color=accent,fontSize=13.sp,modifier=Modifier.clickable { if(ctx.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED) refresh++ else request.launch(permission) }.padding(6.dp))
                            Text("＋ Dosya",color=accent,fontSize=13.sp,modifier=Modifier.clickable { picker.launch(arrayOf("audio/*")) }.padding(6.dp))
                            Text("${songs.size}",color=Color.LightGray,fontSize=12.sp)
                        }
                        OutlinedTextField(search,{search=it},placeholder={Text("Müzik ara",fontSize=12.sp)},singleLine=true,modifier=Modifier.fillMaxWidth(),textStyle=LocalTextStyle.current.copy(fontSize=12.sp))
                        LazyColumn(Modifier.weight(1f)) { items(songs.filter{it.title.contains(search,true)},key={it.uri}) { song ->
                            Text(song.title,color=if(title==song.title) accent else Color.White,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.fillMaxWidth().clickable { start(song) }.padding(vertical=7.dp))
                        } }
                    }
                    LazyColumn(Modifier.weight(1f).fillMaxHeight()) {
                        item { Text("Ekolayzır",color=accent,fontSize=13.sp) }
                        item {
                            Column {
                                listOf(listOf("🔊 Bas" to 1,"♫ Tiz" to 2,"◉ Normal" to 0),listOf("▣ Ev sinema" to 3,"♪ Pop" to 4)).forEach { group ->
                                    Row { group.forEach { (name,mode) ->
                                        TextButton(contentPadding=PaddingValues(horizontal=4.dp,vertical=0.dp),onClick={
                                            preset=mode
                                            prefs.edit().putInt("preset",mode).apply()
                                            eq?.let { e -> bands=bands.mapIndexed { i,_ ->
                                                val v=(when(mode) {
                                                    1 -> if(i<2) 600 else 0
                                                    2 -> if(i>=bands.size-2) 600 else 0
                                                    3 -> if(i==0 || i==bands.lastIndex) 450 else -100
                                                    4 -> if(i==bands.size/2) 350 else 150
                                                    else -> 0
                                                }).coerceIn(e.bandLevelRange[0].toInt(),e.bandLevelRange[1].toInt())
                                                runCatching { e.setBandLevel(i.toShort(),v.toShort()) }
                                                prefs.edit().putInt("band"+i,v).apply()
                                                v
                                            } }
                                        }) { Text((if(preset==mode) "✓ " else "")+name,color=accent,fontSize=11.sp) }
                                    } }
                                }
                            }
                        }
                        items(bands.size) { i -> eq?.let { e ->
                            Text("${e.getCenterFreq(i.toShort())/1000} Hz · ${bands[i]/100f} dB",color=Color.White,fontSize=11.sp)
                            Slider(bands[i].toFloat(),{v->runCatching { e.setBandLevel(i.toShort(),v.toInt().toShort()) };bands=bands.toMutableList().also{it[i]=v.toInt()};prefs.edit().putInt("band"+i,v.toInt()).apply()},valueRange=e.bandLevelRange[0].toFloat()..e.bandLevelRange[1].toFloat(),modifier=Modifier.height(30.dp))
                        } }
                        item { Text("Bass Boost",color=accent);Slider(bassValue.toFloat(),{bassValue=it.toInt();runCatching{bass?.setStrength(bassValue.toShort())};prefs.edit().putInt("bass",bassValue).apply()},valueRange=0f..1000f) }
                    }
                }
                Text(title.ifBlank { "Müzik seç" },color=Color.White,fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                Row(verticalAlignment=Alignment.CenterVertically) {
                    listOf("⏮","▶","⏭","⇄","↻").forEachIndexed { i, label ->
                        Text(if(i==1 && playing) "⏸" else label,color=accent,fontSize=18.sp,modifier=Modifier.clickable {
                            when(i) {
                                0 -> player.seekToPreviousMediaItem()
                                1 -> if(player.isPlaying) player.pause() else { onPlay(); if(player.mediaItemCount==0) songs.firstOrNull()?.let { start(it) } else player.play() }
                                2 -> player.seekToNextMediaItem()
                                3 -> player.shuffleModeEnabled=!player.shuffleModeEnabled
                                4 -> player.repeatMode=if(player.repeatMode==Player.REPEAT_MODE_OFF) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
                            }
                        }.padding(8.dp))
                    }
                    Slider(position.toFloat().coerceIn(0f,duration.coerceAtLeast(1).toFloat()),{player.seekTo(it.toLong());position=it.toLong()},valueRange=0f..duration.coerceAtLeast(1).toFloat(),modifier=Modifier.weight(1f).height(32.dp))
                }
            }
        }
    }
}
}
