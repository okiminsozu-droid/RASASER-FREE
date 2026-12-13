package com.rasaser.free.basirtv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import coil.ImageLoader
import coil.compose.SubcomposeAsyncImage
import coil.decode.SvgDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import java.util.Locale

private val Gold = Color(0xFFD4AF37)
private val Oled = Color(0xFF09090B)

@UnstableApi
class MainActivity : ComponentActivity() {
    private lateinit var engine: LiveEngine
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        engine = LiveEngine(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Oled,
                surface = Color(0xFF121216))) { Screen(engine) }
        }
    }
    override fun onStop() { super.onStop(); engine.pauseForBackground() }
    override fun onDestroy() { engine.release(); super.onDestroy() }
}

@UnstableApi
@Composable
private fun Screen(engine: LiveEngine) {
    val context = LocalContext.current
    val imageLoader = remember(context) { ImageLoader.Builder(context.applicationContext)
        .components { add(SvgDecoder.Factory()) }.build() }
    val repository = remember { CatalogRepository(context.applicationContext) }
    var catalog by remember { mutableStateOf<TvCatalog?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var notice by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("ALL") }
    var category by remember { mutableStateOf("all") }
    var query by remember { mutableStateOf("") }
    var countryQuery by remember { mutableStateOf("") }
    var showCountries by remember { mutableStateOf(false) }
    var hdOnly by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<TvChannel?>(null) }
    var pending by remember { mutableStateOf<TvChannel?>(null) }
    var selectedSource by remember { mutableStateOf<TvSource?>(null) }
    var manual by remember { mutableStateOf(false) }
    var url by remember { mutableStateOf("") }
    var backup by remember { mutableStateOf("") }
    var cap by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(refresh) {
        loading = true
        notice = ""
        try {
            if (catalog == null) catalog = withContext(Dispatchers.IO) { repository.cached() }
            catalog = withContext(Dispatchers.IO) { repository.refresh() }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            notice = if (catalog != null) "Son kaydedilen kanal listesi gösteriliyor."
                else "Kanal listesi alınamadı. İnterneti kontrol edip yenileyin."
        } finally { loading = false }
    }

    val countries = remember(catalog) {
        catalog?.countries ?: Locale.getISOCountries().map {
            TvCountry(it, Locale("",it).getDisplayCountry(Locale.getDefault()),CatalogParser.flag(it))
        }.sortedBy { it.name }
    }
    val counts = remember(catalog) { catalog?.channels.orEmpty().groupingBy { it.country }.eachCount() }
    val filtered = remember(catalog,country,category,query,hdOnly) {
        catalog?.channels.orEmpty().filter {
            (country == "ALL" || country == it.country) &&
            (category == "all" || category in it.categories) &&
            (query.isBlank() || it.name.contains(query.trim(),true)) &&
            (!hdOnly || it.sources.any { source -> source.height >= 720 })
        }
    }
    val countryName = countries.firstOrNull { it.code == country }?.let { "${it.flag} ${it.name}" } ?: "🌍 Tüm ülkeler"

    Column(Modifier.fillMaxSize().background(Oled).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical=8.dp), verticalAlignment=Alignment.CenterVertically) {
            Text("BASİR TV", color=Gold, style=MaterialTheme.typography.headlineSmall, modifier=Modifier.weight(1f))
            TextButton(onClick={ refresh++ }, enabled=!loading) { Text("Yenile") }
            TextButton(onClick={ manual=true }) { Text("URL") }
        }
        AndroidView(factory={ ctx -> PlayerView(ctx).apply {
            player=engine.player
            useController=true
            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
        } }, modifier=Modifier.fillMaxWidth().aspectRatio(16f/9f), update={ it.player=engine.player })
        Text(chosen?.name ?: "Yayın seçin", style=MaterialTheme.typography.titleMedium, color=Gold)
        Text("${engine.status} • ${engine.quality}", style=MaterialTheme.typography.bodySmall)
        LazyVerticalGrid(columns=GridCells.Adaptive(145.dp), modifier=Modifier.weight(1f),
            horizontalArrangement=Arrangement.spacedBy(8.dp), verticalArrangement=Arrangement.spacedBy(8.dp),
            contentPadding=PaddingValues(bottom=12.dp)) {
            item(span={ GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    LazyRow(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        items(listOf<Int?>(null,720,1080,2160)) { q ->
                            FilterChip(selected=cap==q,onClick={cap=q;engine.setQualityLimit(q)},
                                label={Text(q?.let{"${it}p sınır"} ?: "Otomatik")})
                        }
                    }
                    OutlinedTextField(value=query,onValueChange={query=it},singleLine=true,
                        label={Text("Kanal ara")},modifier=Modifier.fillMaxWidth())
                    OutlinedButton(onClick={showCountries=true},modifier=Modifier.fillMaxWidth()) {
                        Text(countryName,modifier=Modifier.weight(1f)); Text("▾")
                    }
                    LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        item { FilterChip(selected=category=="all",onClick={category="all"},label={Text("Tümü")}) }
                        items(catalog?.categories.orEmpty(),key={it.id}) { c ->
                            FilterChip(selected=category==c.id,onClick={category=c.id},label={Text(c.name)})
                        }
                    }
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        FilterChip(selected=hdOnly,onClick={hdOnly=!hdOnly},label={Text("HD kaynak önceliği")})
                        Spacer(Modifier.weight(1f))
                        Text("${filtered.size} kanal")
                    }
                    if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(notice.isNotBlank()) Text(notice,style=MaterialTheme.typography.bodySmall)
                    if(!loading && filtered.isEmpty()) Text("Bu seçimde kanal bulunamadı.")
                }
            }
            items(filtered,key={it.id}) { ch ->
                Card(Modifier.fillMaxWidth().clickable { pending=ch;selectedSource=ch.sources.firstOrNull() },
                    shape=RoundedCornerShape(12.dp)) {
                    Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.fillMaxWidth().height(64.dp).background(Color(0xFF09090B)),
                            contentAlignment=Alignment.Center) {
                            if(ch.logo==null) Text(ch.name.take(2).uppercase(),color=Gold)
                            else SubcomposeAsyncImage(model=ch.logo,imageLoader=imageLoader,contentDescription=ch.name,
                                modifier=Modifier.fillMaxSize().padding(5.dp),contentScale=ContentScale.Fit,
                                loading={ Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){Text(ch.name.take(2).uppercase(),color=Gold)} },
                                error={ Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){Text(ch.name.take(2).uppercase(),color=Gold)} })
                        }
                        Text(ch.name,maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleSmall)
                        Text("${CatalogParser.flag(ch.country)} ${ch.country} • ${if(ch.sources.isEmpty()) "Kaynak yok" else "Kaynak mevcut"}",
                            style=MaterialTheme.typography.bodySmall)
                        val q=ch.sources.firstOrNull()?.quality.orEmpty()
                        if(q.isNotBlank()) Text("Kaynak bilgisi: $q",color=Gold,style=MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }

    if(showCountries) AlertDialog(onDismissRequest={showCountries=false},
        title={Text("Ülkeler")},text={
            Column(Modifier.heightIn(max=420.dp)) {
                OutlinedTextField(value=countryQuery,onValueChange={countryQuery=it},singleLine=true,label={Text("Ülke ara")})
                androidx.compose.foundation.lazy.LazyColumn {
                    item { TextButton(onClick={country="ALL";showCountries=false}) { Text("🌍 Tüm ülkeler") } }
                    items(countries.filter { it.name.contains(countryQuery,true)||it.code.contains(countryQuery,true) },key={it.code}) { c ->
                        TextButton(onClick={country=c.code;showCountries=false}) {
                            Text("${c.flag} ${c.name} (${counts[c.code]?:0})")
                        }
                    }
                }
            }
        },confirmButton={TextButton(onClick={showCountries=false}){Text("Kapat")}})

    pending?.let { ch ->
        AlertDialog(onDismissRequest={pending=null},title={Text(ch.name)},text={
            Column(Modifier.heightIn(max=380.dp)) {
                Text("Dizin bilgisi yayın izni veya çalışırlık garantisi değildir. Yalnızca izleme yetkiniz olan kaynağı açın.")
                if(ch.sources.isEmpty()) Text("Uygun HTTPS adresi bulunamadı. Yetkili adresi URL bölümünden ekleyebilirsiniz.")
                androidx.compose.foundation.lazy.LazyColumn {
                    items(ch.sources,key={it.url}) { source ->
                        Row(Modifier.fillMaxWidth().clickable{selectedSource=source},verticalAlignment=Alignment.CenterVertically) {
                            RadioButton(selected=selectedSource==source,onClick={selectedSource=source})
                            Text("${source.quality.ifBlank{"Kalite bilinmiyor"}} • ${source.feed.ifBlank{"Ana kaynak"}}")
                        }
                    }
                }
            }
        },confirmButton={
            TextButton(enabled=selectedSource!=null,onClick={
                val source=selectedSource
                if(source!=null) {
                    chosen=ch
                    // Only use the explicitly selected source; authorization for other URLs is not assumed.
                    engine.start(listOf(source.url))
                }
                pending=null
            }){Text("Yetkili yayını izle")}
        },dismissButton={TextButton(onClick={pending=null}){Text("Vazgeç")}})
    }
    if(manual) AlertDialog(onDismissRequest={manual=false},title={Text("Yetkili yayın adresi")},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value=url,onValueChange={url=it},singleLine=true,label={Text("HTTPS yayın adresi")})
            OutlinedTextField(value=backup,onValueChange={backup=it},singleLine=true,label={Text("Yetkili yedek adres")})
        }
    },confirmButton={TextButton(onClick={chosen=null;engine.start(listOf(url,backup));manual=false}){Text("Oynat")}},
        dismissButton={TextButton(onClick={manual=false}){Text("Vazgeç")}})
}
