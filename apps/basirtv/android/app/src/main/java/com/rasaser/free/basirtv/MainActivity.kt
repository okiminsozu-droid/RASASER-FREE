package com.rasaser.free.basirtv

import android.os.Bundle
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.provider.Settings
import android.util.Rational
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.framework.CastButtonFactory
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.media3.ui.AspectRatioFrameLayout
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import android.view.WindowManager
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import coil.ImageLoader
import coil.compose.SubcomposeAsyncImage
import coil.decode.SvgDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import java.util.Locale

private val Gold = Color(0xFFD4AF37)
private val Oled = Color(0xFF09090B)

@UnstableApi
class MainActivity : FragmentActivity() {
    private lateinit var engine: LiveEngine
    private var foreground by mutableStateOf(false)
    private var pip by mutableStateOf(false)
    fun enterSmallScreen(): Boolean = runCatching {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) ||
            engine.currentUrl()==null) false
        else enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16,9)).build())
    }.getOrDefault(false)
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode,newConfig)
        pip=isInPictureInPictureMode
        if(!pip && !foreground) engine.pauseForBackground()
    }
    fun setImmersive(enabled: Boolean) {
        val controller=WindowCompat.getInsetsController(window,window.decorView)
        if(enabled) {
            controller.systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else controller.show(WindowInsetsCompat.Type.systemBars())
    }
    fun setScreenBrightness(value: Float) {
        window.attributes=window.attributes.apply { screenBrightness=value.coerceIn(0.05f,1f) }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        engine = LiveEngine(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Oled,
                surface = Color(0xFF121216))) { Screen(engine, foreground, pip, this@MainActivity) }
        }
    }
    override fun onStart() { super.onStart(); foreground = true }
    override fun onStop() { foreground = false; if (!isInPictureInPictureMode) engine.pauseForBackground(); super.onStop() }
    override fun onDestroy() { engine.release(); super.onDestroy() }
}

@UnstableApi
@Composable
private fun Screen(engine: LiveEngine, foreground: Boolean, pip: Boolean, activity: MainActivity) {
    val context = LocalContext.current
    val imageLoader = remember(context) { ImageLoader.Builder(context.applicationContext)
        .components { add(SvgDecoder.Factory()) }.build() }
    val scope = rememberCoroutineScope()
    val guideStore = remember { GuideStore(context.applicationContext) }
    var guide by remember { mutableStateOf(ProgrammeGuide()) }
    var guideBusy by remember { mutableStateOf(true) }
    var guideNotice by remember { mutableStateOf("") }
    var showGuide by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lastPrefs=remember { context.getSharedPreferences("basir_last_channel",android.content.Context.MODE_PRIVATE) }
    var lastId by remember { mutableStateOf(lastPrefs.getString("id",null)) }
    var full by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var castNotice by remember { mutableStateOf("") }
    var castDialog by remember { mutableStateOf(false) }
    var resize by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var volume by remember { mutableFloatStateOf(1f) }
    var brightness by remember { mutableFloatStateOf(0.5f) }
    var audio by remember { mutableStateOf<String?>(null) }
    var subtitles by remember { mutableStateOf("off") }
    val guidePicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) {
            guideBusy=true; guideNotice=""
            scope.launch {
                try {
                    guide=withContext(Dispatchers.IO) { guideStore.import(uri) }
                    guideNotice="Yayın akışı içe aktarıldı"
                } catch(e:CancellationException) { throw e }
                catch(_:Exception) { guideNotice="XMLTV dosyası okunamadı; önceki kayıt korundu" }
                finally { guideBusy=false }
            }
        }
    }
    LaunchedEffect(Unit) {
        engine.selectSubtitle(null,false)
        guide=withContext(Dispatchers.IO) { guideStore.cached() }
        guideBusy=false
    }
    LaunchedEffect(foreground,pip) {
        while(foreground && !pip) { now=System.currentTimeMillis(); delay(60_000) }
    }
    LaunchedEffect(full,pip) { activity.setImmersive(full && !pip) }
    BackHandler(enabled=full && !pip) { full=false }
    val repository = remember { CatalogRepository(context.applicationContext) }
    val favorites = remember { Favorites(context.applicationContext) }
    val health = remember { HealthStore(context.applicationContext) }
    var favoriteCountries by remember { mutableStateOf(favorites.countries()) }
    var favoriteChannels by remember { mutableStateOf(favorites.channels()) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var favoriteCountriesOnly by remember { mutableStateOf(false) }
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

    LaunchedEffect(refresh, foreground, pip) {
        if (!foreground || pip) { loading = false; return@LaunchedEffect }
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

    // Refresh automatically while the screen is active; no continuous broadcaster probing.
    LaunchedEffect(refresh, loading, foreground, pip) {
        if (foreground && !loading && !pip) {
            delay(if (notice.isBlank()) 6 * 60 * 60 * 1000L else 15 * 60 * 1000L)
            refresh++
        }
    }
    val countries = remember(catalog) {
        catalog?.countries ?: Locale.getISOCountries().map {
            TvCountry(it, Locale("",it).getDisplayCountry(Locale.getDefault()),CatalogParser.flag(it))
        }.sortedBy { it.name }
    }
    val counts = remember(catalog) { catalog?.channels.orEmpty().groupingBy { it.country }.eachCount() }
    val countryNames = remember(countries) { countries.associate { it.code to it.name } }
    val categoryNames = remember(catalog) { catalog?.categories.orEmpty().associate { it.id to it.name } }
    val searchIndex = remember(catalog,countryNames,categoryNames,guide,now) {
        catalog?.channels.orEmpty().associate { ch ->
            ch.id to searchKey(listOf(ch.name,ch.country,countryNames[ch.country].orEmpty(),
                ch.categories.joinToString(" ") { categoryNames[it].orEmpty() + " " + it }, guide.now(ch.id,now)?.title.orEmpty(), guide.next(ch.id,now)?.title.orEmpty()).joinToString(" "))
        }
    }
    val filtered = remember(catalog,country,category,query,hdOnly,favoritesOnly,favoriteChannels,searchIndex) {
        val terms = searchKey(query).split(' ').filter(String::isNotBlank)
        catalog?.channels.orEmpty().filter {
            (country == "ALL" || country == it.country) &&
            (category == "all" || category in it.categories) &&
            (terms.all { term -> searchIndex[it.id].orEmpty().contains(term) }) &&
            (!favoritesOnly || it.id in favoriteChannels) &&
            (!hdOnly || it.sources.any { source -> source.height >= 720 })
        }
    }
    val countryName = countries.firstOrNull { it.code == country }?.let { "${it.flag} ${it.name}" } ?: "🌍 Tüm ülkeler"

    fun selectChannel(ch: TvChannel) { pending=ch; selectedSource=ch.sources.firstOrNull() }
    fun stepChannel(direction: Int) {
        val playable=filtered.filter { it.sources.isNotEmpty() }
        if(playable.isEmpty()) return
        val index=playable.indexOfFirst { it.id==chosen?.id }
        val target=if(index<0) { if(direction>0) 0 else playable.lastIndex }
            else (index+direction+playable.size)%playable.size
        selectChannel(playable[target])
    }
    val swipeThreshold=with(LocalDensity.current) { 72.dp.toPx() }
    val viewingOnly=full || pip
    Column(Modifier.fillMaxSize().background(Oled).then(
        if(viewingOnly) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 12.dp))) {
        if(!viewingOnly) Row(Modifier.fillMaxWidth().padding(vertical=8.dp), verticalAlignment=Alignment.CenterVertically) {
            Text("BASİR TV", color=Gold, style=MaterialTheme.typography.headlineSmall, modifier=Modifier.weight(1f))
            TextButton(onClick={ refresh++ }, enabled=!loading) { Text("Yenile") }
            TextButton(onClick={ manual=true }) { Text("URL") }
            AndroidView(factory={ ctx -> MediaRouteButton(ctx).apply {
                runCatching { CastButtonFactory.setUpMediaRouteButton(ctx,this) }.onFailure { visibility=View.GONE }
            } },modifier=Modifier.size(44.dp))
        }
        AndroidView(factory={ ctx -> PlayerView(ctx).apply {
            player=engine.player
            useController=true
            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
        } }, modifier=if(viewingOnly) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth().aspectRatio(16f/9f),
            update={ it.player=engine.player; it.resizeMode=resize; it.useController=!pip })
        if(!pip) {
            LazyRow(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                item { TextButton(onClick={full=!full}) { Text(if(full) "Küçült" else "Tam ekran") } }
                item { TextButton(onClick={if(!activity.enterSmallScreen()) castNotice="Küçük ekran desteklenmiyor veya yayın seçilmedi"}) { Text("PiP") } }
                item { TextButton(onClick={settings=true}) { Text("Oynatıcı") } }
                item { TextButton(onClick={castDialog=true}) { Text("TV'ye aktar") } }
            }
            if(castNotice.isNotBlank()) Text(castNotice,style=MaterialTheme.typography.bodySmall)
        }
        if(!viewingOnly) {
        Row(Modifier.fillMaxWidth().pointerInput(filtered,chosen?.id) {
            var total=0f
            detectHorizontalDragGestures(onDragStart={total=0f},onDragEnd={
                if(total>swipeThreshold) stepChannel(-1) else if(total< -swipeThreshold) stepChannel(1)
            }) { change,amount -> change.consume();total+=amount }
        },verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick={stepChannel(-1)}) { Text("◀") }
            Column(Modifier.weight(1f)) {
                Text(chosen?.name ?: "Yayın seçin",style=MaterialTheme.typography.titleMedium,color=Gold)
                Text("${engine.status} • ${engine.quality}",style=MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick={stepChannel(1)}) { Text("▶") }
        }
        LazyVerticalGrid(columns=GridCells.Adaptive(145.dp), modifier=Modifier.weight(1f),
            horizontalArrangement=Arrangement.spacedBy(8.dp), verticalArrangement=Arrangement.spacedBy(8.dp),
            contentPadding=PaddingValues(bottom=12.dp)) {
            item(span={ GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    LazyRow(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        item { TextButton(onClick={showGuide=true}) { Text("Yayın akışı") } }
                        item { TextButton(onClick={catalog?.channels?.firstOrNull{it.id==lastId}?.let{selectChannel(it)}},
                            enabled=catalog?.channels?.any { it.id==lastId }==true) { Text("Son kanal") } }
                    }
                    LazyRow(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        items(listOf<Int?>(null,720,1080,2160)) { q ->
                            FilterChip(selected=cap==q,onClick={cap=q;engine.setQualityLimit(q)},
                                label={Text(q?.let{"${it}p sınır"} ?: "Otomatik")})
                        }
                    }
                    OutlinedTextField(value=query,onValueChange={query=it},singleLine=true,
                        label={Text("Kanal, ülke, kategori veya program ara")},modifier=Modifier.fillMaxWidth())
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        OutlinedButton(onClick={favoriteCountriesOnly=false;showCountries=true},modifier=Modifier.weight(1f)) {
                            Text(countryName,modifier=Modifier.weight(1f)); Text("▾")
                        }
                        if(country!="ALL") FavoriteStar(country in favoriteCountries,"Ülke favorisi") {
                            favoriteCountries=favorites.toggleCountry(country)
                        }
                    }
                    LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        item { FilterChip(selected=!favoritesOnly,onClick={favoritesOnly=false},label={Text("Canlı TV")}) }
                        item { FilterChip(selected=favoritesOnly,onClick={
                            favoritesOnly=true; country="ALL"; category="all"; query=""; hdOnly=false
                        },label={Text("★ Favori kanallar (${favoriteChannels.size})")}) }
                        item { FilterChip(selected=favoriteCountriesOnly,onClick={
                            favoriteCountriesOnly=true; countryQuery=""; showCountries=true
                        },label={Text("★ Favori ülkeler (${favoriteCountries.size})")}) }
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
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text(ch.name,maxLines=2,overflow=TextOverflow.Ellipsis,
                                style=MaterialTheme.typography.titleSmall,modifier=Modifier.weight(1f))
                            FavoriteStar(ch.id in favoriteChannels,"Kanal favorisi") {
                                favoriteChannels=favorites.toggleChannel(ch.id)
                            }
                        }
                        val state = remember(ch, engine.healthRevision) { health.channel(ch) }
                        Text(when(state) {
                            StreamHealth.VIDEO_OK -> "Son denemede görüntü alındı"
                            StreamHealth.FAILED -> "Son denemede yayın açılamadı"
                            StreamHealth.UNKNOWN -> "Henüz doğrulanmadı"
                        },style=MaterialTheme.typography.labelSmall,
                            color=if(state==StreamHealth.VIDEO_OK) Color(0xFF81C784) else Color.LightGray)
                        Text("${CatalogParser.flag(ch.country)} ${ch.country} • ${if(ch.sources.isEmpty()) "Kaynak yok" else "Kaynak mevcut"}",
                            style=MaterialTheme.typography.bodySmall)
                        guide.now(ch.id,now)?.let { programme ->
                            Text("Şimdi: ${programme.title}",maxLines=2,overflow=TextOverflow.Ellipsis,
                                style=MaterialTheme.typography.bodySmall)
                            LinearProgressIndicator(progress={((now-programme.start).toFloat()/(programme.end-programme.start)).coerceIn(0f,1f)},
                                modifier=Modifier.fillMaxWidth())
                        }
                        guide.next(ch.id,now)?.let { Text("Sonra: ${it.title}",maxLines=1,overflow=TextOverflow.Ellipsis,
                            style=MaterialTheme.typography.labelSmall) }
                        val q=ch.sources.firstOrNull()?.quality.orEmpty()
                        if(q.isNotBlank()) Text("Kaynak bilgisi: $q",color=Gold,style=MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        }
    }

    if(showGuide && !pip) {
        val channel=chosen
        val programmes=channel?.let { guide.upcoming(it.id,now) }.orEmpty()
        AlertDialog(onDismissRequest={showGuide=false},title={Text("Yayın akışı (EPG)")},text={
            Column(Modifier.heightIn(max=420.dp)) {
                Text("Yetkili XMLTV veya XMLTV.GZ dosyanızı yükleyin. Kanal kimliği eşleşen gerçek programlar gösterilir.")
                TextButton(enabled=!guideBusy,onClick={guidePicker.launch(arrayOf("*/*"))}){Text("XMLTV dosyası yükle")}
                if(guideBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(guideNotice.isNotBlank()) Text(guideNotice)
                Text(channel?.name ?: "Önce kanal seçin",color=Gold)
                if(programmes.isEmpty()) Text("Bu kanal için güncel program bilgisi bulunamadı.")
                androidx.compose.foundation.lazy.LazyColumn(modifier=Modifier.weight(1f,fill=false)) {
                    items(programmes) { p ->
                        Text("${DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(Date(p.start))} — ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(p.end))}")
                        Text(p.title,color=Gold); HorizontalDivider()
                    }
                }
            }
        },confirmButton={TextButton(onClick={showGuide=false}){Text("Kapat")}})
    }
    if(settings && !pip) AlertDialog(onDismissRequest={settings=false},title={Text("Oynatıcı ayarları")},text={
        Column(Modifier.heightIn(max=440.dp).padding(2.dp)) {
            Text("Ses"); Slider(value=volume,onValueChange={volume=it;engine.setVolume(it)})
            Text("Parlaklık"); Slider(value=brightness,onValueChange={brightness=it;activity.setScreenBrightness(it)})
            Text("Ekran oranı")
            LazyRow { items(listOf("Sığdır" to AspectRatioFrameLayout.RESIZE_MODE_FIT,
                "Doldur" to AspectRatioFrameLayout.RESIZE_MODE_FILL,"Yakınlaştır" to AspectRatioFrameLayout.RESIZE_MODE_ZOOM)) { p ->
                FilterChip(selected=resize==p.second,onClick={resize=p.second},label={Text(p.first)})
            } }
            Text("Ses dili tercihi")
            LazyRow { items(listOf<String?>(null,"tr","en","de","es","ja","ar")) { lang ->
                FilterChip(selected=audio==lang,onClick={audio=lang;engine.selectAudio(lang)},label={Text(lang?:"Oto")})
            } }
            Text("Altyazı tercihi")
            LazyRow { items(listOf("off","auto","tr","en","de","es","ja","ar")) { lang ->
                FilterChip(selected=subtitles==lang,onClick={subtitles=lang;engine.selectSubtitle(lang.takeIf{it!="off"&&it!="auto"},lang!="off")},
                    label={Text(when(lang){"off"->"Kapalı";"auto"->"Oto";else->lang})})
            } }
            Text("Dil ve altyazı yalnızca yayında varsa uygulanır.",style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(onClick={settings=false}){Text("Kapat")}})
    if(castDialog && !pip) AlertDialog(onDismissRequest={castDialog=false},title={Text("Televizyona aktar")},text={
        Column {
            Text("Önce üstteki Cast simgesinden cihazı seçin. Yayın adresi seçilen televizyona gönderilir.")
            TextButton(onClick={
                val active=engine.currentUrl()
                if(active==null) castNotice="Önce yayın açın"
                else CastTransfer.send(context,active,chosen?.name?:"BASİR TV") { success,message ->
                    castNotice=message
                    if(success && engine.currentUrl()==active) engine.stop()
                }
                castDialog=false
            }) { Text("Seçili yayını gönder") }
            TextButton(onClick={
                runCatching { context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS)) }
                    .onFailure { castNotice="Sistem ekran yansıtma ayarı bulunamadı" }
                castDialog=false
            }) { Text("Sistem ekran yansıtma ayarları") }
        }
    },confirmButton={TextButton(onClick={castDialog=false}){Text("Kapat")}})

    if(showCountries && !pip) AlertDialog(onDismissRequest={showCountries=false},
        title={Text(if(favoriteCountriesOnly) "Favori ülkeler" else "Ülkeler")},text={
            Column(Modifier.heightIn(max=420.dp)) {
                OutlinedTextField(value=countryQuery,onValueChange={countryQuery=it},singleLine=true,label={Text("Ülke ara")})
                FilterChip(selected=favoriteCountriesOnly,onClick={favoriteCountriesOnly=!favoriteCountriesOnly},
                    label={Text("Sadece favoriler")})
                androidx.compose.foundation.lazy.LazyColumn {
                    if(!favoriteCountriesOnly) item { TextButton(onClick={country="ALL";showCountries=false}) { Text("🌍 Tüm ülkeler") } }
                    items(countries.filter { (!favoriteCountriesOnly || it.code in favoriteCountries) &&
                        searchMatches(countryQuery,it.name+" "+it.code) },key={it.code}) { c ->
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            TextButton(onClick={country=c.code;favoritesOnly=false;showCountries=false;countryQuery=""},modifier=Modifier.weight(1f)) {
                                Text("${c.flag} ${c.name} (${counts[c.code]?:0})")
                            }
                            FavoriteStar(c.code in favoriteCountries,"Ülke favorisi") {
                                favoriteCountries=favorites.toggleCountry(c.code)
                            }
                        }
                    }
                }
            }
        },confirmButton={TextButton(onClick={showCountries=false}){Text("Kapat")}})

    if(!pip) pending?.let { ch ->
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
                    lastId=ch.id; lastPrefs.edit().putString("id",ch.id).apply()
                    // Only use the explicitly selected source; authorization for other URLs is not assumed.
                    engine.start(listOf(source.url))
                }
                pending=null
            }){Text("Yetkili yayını izle")}
        },dismissButton={TextButton(onClick={pending=null}){Text("Vazgeç")}})
    }
    if(manual && !pip) AlertDialog(onDismissRequest={manual=false},title={Text("Yetkili yayın adresi")},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value=url,onValueChange={url=it},singleLine=true,label={Text("HTTPS yayın adresi")})
            OutlinedTextField(value=backup,onValueChange={backup=it},singleLine=true,label={Text("Yetkili yedek adres")})
        }
    },confirmButton={TextButton(onClick={chosen=null;engine.start(listOf(url,backup));manual=false}){Text("Oynat")}},
        dismissButton={TextButton(onClick={manual=false}){Text("Vazgeç")}})
}

@Composable
private fun FavoriteStar(selected: Boolean, label: String, toggle: () -> Unit) {
    IconButton(onClick=toggle,modifier=Modifier.semantics {
        contentDescription=if(selected) "$label: kaldır" else "$label: ekle"
    }) {
        Text(if(selected) "★" else "☆",color=if(selected) Gold else Color.LightGray,
            style=MaterialTheme.typography.headlineSmall)
    }
}
