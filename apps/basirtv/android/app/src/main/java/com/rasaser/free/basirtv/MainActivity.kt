package com.rasaser.free.basirtv

import android.os.Bundle
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.provider.Settings
import android.util.Rational
import android.view.View
import android.view.LayoutInflater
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
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import coil.request.ImageRequest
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
    fun setBasirFullscreen(enabled: Boolean) {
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
        AppLanguage.load(this)
        engine = LiveEngine(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Oled,
                surface = Color(0xFF121216), onSurface=Color(0xFFF5F5F5), onBackground=Color.White, onPrimary=Color.Black, secondaryContainer=Color(0xFF302817), onSecondaryContainer=Gold, onSurfaceVariant=Color(0xFFBDBDBD))) {
                CompositionLocalProvider(LocalLayoutDirection provides if(AppLanguage.code=="ar") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                    Screen(engine, foreground, pip, this@MainActivity)
                }
            }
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
    val language = AppLanguage.code
    val configuration = LocalConfiguration.current
    val wide = configuration.screenWidthDp >= 600
    var showLanguage by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    val imageLoader = remember(context) { ImageLoader.Builder(context.applicationContext)
        .components { add(SvgDecoder.Factory()) }.build() }
    val scope = rememberCoroutineScope()
    val guideStore = remember { GuideStore(context.applicationContext) }
    var guide by remember { mutableStateOf(ProgrammeGuide()) }
    var guideBusy by remember { mutableStateOf(true) }
    val guidePrefs=remember { context.getSharedPreferences("basir_guide",android.content.Context.MODE_PRIVATE) }
    var guideUrl by remember { mutableStateOf(guidePrefs.getString("url","").orEmpty()) }
    var guideUrlInput by remember { mutableStateOf(guideUrl) }
    var guideRefresh by remember { mutableIntStateOf(0) }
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
    LaunchedEffect(guideUrl,guideRefresh,foreground,pip) {
        if(foreground && !pip && guideUrl.isNotBlank()) {
            while(true) {
                guideBusy=true
                try { guide=withContext(Dispatchers.IO){guideStore.download(guideUrl)}
                    guideNotice="Yayın akışı içe aktarıldı"
                } catch(e:CancellationException){throw e}
                catch(_:Exception){guideNotice="XMLTV dosyası okunamadı; önceki kayıt korundu"}
                finally { guideBusy=false }
                delay(30*60*1000L)
            }
        }
    }
    LaunchedEffect(foreground,pip) {
        while(foreground && !pip) { now=System.currentTimeMillis(); delay(60_000) }
    }
    LaunchedEffect(full,pip) { activity.setBasirFullscreen(full && !pip) }
    BackHandler(enabled=full && !pip) { full=false }
    val repository = remember { CatalogRepository(context.applicationContext) }
    val favorites = remember { Favorites(context.applicationContext) }
    val health = remember { HealthStore(context.applicationContext) }
    var favoriteCountries by remember { mutableStateOf(favorites.countries()) }
    var favoriteChannels by remember { mutableStateOf(favorites.channels()) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var favoriteCountriesOnly by remember { mutableStateOf(false) }
    var catalog by remember { mutableStateOf<TvCatalog?>(repository.initial()) }
    var tab by remember { mutableIntStateOf(0) }
    var showSearch by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var lastAttempt by remember { mutableIntStateOf(0) }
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
            withContext(Dispatchers.IO) { repository.cached() }?.let { catalog = it }
            val force = refresh != lastAttempt
            lastAttempt = refresh
            catalog = withContext(Dispatchers.IO) {
                if(force) repository.refresh() else repository.freshCache() ?: repository.refresh()
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            notice = if (catalog != null) "Son kaydedilen kanal listesi gösteriliyor."
                else "Kanal listesi alınamadı. İnterneti kontrol edip yenileyin."
        } finally { loading = false }
    }

    // Refresh automatically while the screen is active; no continuous broadcaster probing.
    LaunchedEffect(refresh, loading, foreground, pip) {
        if (foreground && !loading && !pip) {
            delay(if (notice.isBlank()) 30 * 60 * 1000L else 2 * 60 * 1000L)
            refresh++
        }
    }
    val countries = remember(catalog,language) {
        catalog?.countries ?: Locale.getISOCountries().map {
            TvCountry(it, Locale("",it).getDisplayCountry(Locale.getDefault()),CatalogParser.flag(it))
        }.sortedBy { it.name }
    }.let { list -> remember(list,language) { list.map { c -> c.copy(name=Locale("",c.code).getDisplayCountry(AppLanguage.locale())
        .takeIf { it.isNotBlank() && it!=c.code } ?: c.name) }.sortedBy { it.name } } }
    val counts = remember(catalog) { catalog?.channels.orEmpty().groupingBy { it.country }.eachCount() }
    val countryNames = remember(countries) { countries.associate { it.code to it.name } }
    val categoryNames = remember(catalog,language) { catalog?.categories.orEmpty().associate { it.id to L(it.name) } }
    val searchIndex = remember(catalog,countryNames,categoryNames,guide,now) {
        catalog?.channels.orEmpty().associate { ch ->
            ch.id to searchKey(listOf(ch.name,ch.country,countryNames[ch.country].orEmpty(),
                ch.categories.joinToString(" ") { categoryNames[it].orEmpty() + " " + it }, guide.now(ch.id,now)?.title.orEmpty(), guide.next(ch.id,now)?.title.orEmpty()).joinToString(" "))
        }
    }
    val filtered = remember(catalog,country,category,query,hdOnly,favoritesOnly,favoriteChannels,searchIndex) {
        val terms = searchKey(query).split(' ').filter(String::isNotBlank)
        catalog?.channels.orEmpty().filter {
            (it.sources.isNotEmpty() || it.id in favoriteChannels) &&
            (country == "ALL" || country == it.country) &&
            (category == "all" || category in it.categories) &&
            (terms.all { term -> searchIndex[it.id].orEmpty().contains(term) }) &&
            (!favoritesOnly || it.id in favoriteChannels) &&
            (!hdOnly || it.sources.any { source -> source.height >= 720 })
        }
    }
    val countryName = countries.firstOrNull { it.code == country }?.let { "${it.flag} ${it.name}" } ?: L("🌍 Tüm ülkeler")

    fun selectChannel(ch: TvChannel) {
        val source=ch.sources.firstOrNull() ?: return
        chosen=ch; lastId=ch.id; lastPrefs.edit().putString("id",ch.id).apply()
        tab=0
        engine.start(listOf(source.url))
    }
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
    val featured = chosen ?: filtered.firstOrNull()
    val playing = engine.active
    val cardShape = RoundedCornerShape(13.dp)
    Column(Modifier.fillMaxSize().background(Oled).then(
        if(viewingOnly) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing))) {
        if(playing || viewingOnly) {
            Column(modifier=if(viewingOnly) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=4.dp)) {
                Box(modifier=if(viewingOnly) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth()
                    .heightIn(max=260.dp).aspectRatio(16f/9f).clip(cardShape).border(1.dp,Gold,cardShape)) {
                    AndroidView(factory={ ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.basir_player,null) as PlayerView).apply {
                            player=engine.player; setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                        }
                    },modifier=Modifier.fillMaxSize(),onRelease={it.player=null},
                        update={it.player=engine.player;it.resizeMode=resize;it.useController=!pip})
                    if(!engine.videoReady && !pip) Text(L(engine.status),color=Color.White,
                        modifier=Modifier.align(Alignment.TopStart).background(Color(0xB0000000)).padding(8.dp),
                        style=MaterialTheme.typography.labelSmall)
                }
                if(!pip) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(start=4.dp)) {
                        Text(chosen?.name ?: "BASİR TV",color=Gold,maxLines=1,overflow=TextOverflow.Ellipsis)
                        val p=chosen?.let{guide.now(it.id,now)}
                        Text(listOfNotNull(p?.title,engine.quality.takeIf{engine.videoReady}).joinToString(" • ").ifBlank{L(engine.status)},
                            color=Color.White,maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelSmall)
                    }
                    TextButton(onClick={stepChannel(-1)}) { Text("‹") }
                    TextButton(onClick={stepChannel(1)}) { Text("›") }
                    TextButton(onClick={settings=true}) { Text("⚙") }
                    TextButton(onClick={full=!full}) { Text(if(full) "↙" else "⛶") }
                }
            }
        }
        if(!viewingOnly) {
            Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                Image(painterResource(R.drawable.basir_logo),"BASİR TV",Modifier.size(42.dp))
                Text("BASİR TV",color=Gold,style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
                IconButton(onClick={showSearch=!showSearch;tab=0;favoritesOnly=false}) {
                    Text("⌕",color=Color.White,style=MaterialTheme.typography.headlineMedium)
                }
                OutlinedButton(onClick={showLanguage=true},contentPadding=PaddingValues(horizontal=10.dp)) {
                    Text("🌐 ${language.uppercase(Locale.ROOT)} ▾",color=Gold)
                }
            }
            if(showSearch) OutlinedTextField(value=query,onValueChange={query=it},singleLine=true,
                label={Text(L("Kanal, ülke, kategori veya program ara"))},
                modifier=Modifier.fillMaxWidth().padding(horizontal=12.dp))
            if(tab==3) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text("BASİR TV PREMIUM",color=Gold,style=MaterialTheme.typography.titleLarge)
                    TextButton(onClick={settings=true}) { Text(L("Oynatıcı ayarları")) }
                    TextButton(onClick={refresh++},enabled=!loading) { Text(L("Yenile")) }
                    TextButton(onClick={manual=true}) { Text(L("Yetkili yayın adresi")) }
                    TextButton(onClick={showLanguage=true}) { Text(L("Dil")) }
                    TextButton(onClick={showPrivacy=true}) { Text(L("Gizlilik")) }
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        AndroidView(factory={ ctx -> MediaRouteButton(ctx).apply {
                            runCatching { CastButtonFactory.setUpMediaRouteButton(ctx,this) }.onFailure { visibility=View.GONE }
                        } },modifier=Modifier.size(44.dp))
                        TextButton(onClick={castDialog=true}) { Text(L("TV'ye aktar")) }
                    }
                    TextButton(onClick={if(!activity.enterSmallScreen()) castNotice=L("Küçük ekran desteklenmiyor veya yayın seçilmedi")}) { Text("PiP") }
                    TextButton(onClick={catalog?.channels?.firstOrNull{it.id==lastId}?.let{selectChannel(it)}},enabled=lastId!=null) { Text(L("Son kanal")) }
                    if(castNotice.isNotBlank()) Text(L(castNotice),color=Color.LightGray)
                }
            } else {
            LazyVerticalGrid(columns=GridCells.Adaptive(150.dp),modifier=Modifier.weight(1f),
                horizontalArrangement=Arrangement.spacedBy(9.dp),verticalArrangement=Arrangement.spacedBy(9.dp),
                contentPadding=PaddingValues(horizontal=12.dp,vertical=8.dp)) {
                if(tab==0 && !playing) item(span={GridItemSpan(maxLineSpan)}) {
                    Column(Modifier.fillMaxWidth().clip(cardShape).border(1.dp,Gold,cardShape)
                        .background(Color(0xFF16130E))) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1.95f),contentAlignment=Alignment.Center) {
                            if(featured?.logo!=null) coil.compose.AsyncImage(model=featured.logo,imageLoader=imageLoader,
                                contentDescription=featured.name,modifier=Modifier.fillMaxSize().padding(28.dp),contentScale=ContentScale.Fit)
                            else Image(painterResource(R.drawable.basir_logo),"BASİR TV",Modifier.fillMaxSize().padding(12.dp),contentScale=ContentScale.Fit)
                            if(!playing) Box(Modifier.fillMaxSize().background(
                                Brush.verticalGradient(listOf(Color.Transparent,Color(0xCC000000)))))
                            if(!playing) Text(featured?.name ?: L("Yayın seçin"),color=Color.White,
                                style=MaterialTheme.typography.titleLarge,modifier=Modifier.align(Alignment.BottomStart).padding(12.dp))
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=3.dp),verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(chosen?.name ?: featured?.name ?: "BASİR TV",color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis)
                                Text(if(chosen!=null) "${L(engine.status)} • ${engine.quality}" else L("Yayın seçin"),
                                    color=Color.LightGray,style=MaterialTheme.typography.labelSmall)
                            }
                            if(engine.currentUrl()!=null) {
                                TextButton(onClick={settings=true}) { Text("⚙",color=Gold) }
                                TextButton(onClick={full=true}) { Text("⛶",color=Gold) }
                            } else Button(onClick={featured?.let{selectChannel(it)}},enabled=featured!=null,
                                contentPadding=PaddingValues(horizontal=12.dp)) { Text("▶ ${L("Oynat")}") }
                        }
                    }
                }
                if(tab==2) item(span={GridItemSpan(maxLineSpan)}) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(L("Favori kanallar"),color=Gold,modifier=Modifier.weight(1f))
                        TextButton(onClick={favoriteCountriesOnly=true;showCountries=true}) { Text(L("Favori ülkeler")) }
                    }
                }
                if(tab==0) item(span={GridItemSpan(maxLineSpan)}) {
                    Column {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text("🌐  ${L("Ülkeler").uppercase(AppLanguage.locale())}",color=Color.White,
                                style=MaterialTheme.typography.titleSmall,modifier=Modifier.weight(1f))
                            TextButton(onClick={favoriteCountriesOnly=false;showCountries=true}) { Text("› ${L("Tümü")}",color=Color.LightGray) }
                        }
                        LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            item { FilterChip(selected=country=="ALL",onClick={country="ALL"},label={Text(L("Tümü"))}) }
                            items(countries.sortedWith(compareBy<TvCountry>{it.code!="TR"}.thenBy{it.code !in favoriteCountries}.thenBy{it.name}),key={it.code}) { c ->
                                FilterChip(selected=country==c.code,onClick={country=c.code},label={Text("${c.flag} ${c.name}")},
                                    trailingIcon={Text(if(c.code in favoriteCountries) "★" else "☆",color=Gold,
                                        modifier=Modifier.clickable{favoriteCountries=favorites.toggleCountry(c.code)}.padding(4.dp))})
                            }
                        }
                        Text("◇  ${L("Diğer").let { if(language=="tr") "KONULAR" else "Categories" }}",color=Color.White,
                            style=MaterialTheme.typography.titleSmall,modifier=Modifier.padding(top=8.dp,bottom=2.dp))
                        LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            item { FilterChip(selected=category=="all",onClick={category="all"},label={Text(L("Tümü"))}) }
                            items(catalog?.categories.orEmpty(),key={it.id}) { c ->
                                FilterChip(selected=category==c.id,onClick={category=c.id},label={Text(L(c.name))})
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
                            Text("▣  ${L("Canlı TV").uppercase(AppLanguage.locale())}",color=Color.White,
                                style=MaterialTheme.typography.titleSmall,modifier=Modifier.weight(1f))
                            Text("${filtered.size} ${L("kanal")}",color=Color.LightGray,style=MaterialTheme.typography.labelSmall)
                        }
                        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top=4.dp),color=Gold)
                        if(notice.isNotBlank()) Text(L(notice),color=Color.LightGray,style=MaterialTheme.typography.bodySmall)
                    }
                }
                if(filtered.isEmpty()) item(span={GridItemSpan(maxLineSpan)}) {
                    Text(L("Bu seçimde kanal bulunamadı."),color=Color.White)
                }
                items(filtered,key={it.id}) { ch ->
                    val programme=guide.now(ch.id,now)
                    Box(Modifier.fillMaxWidth().aspectRatio(1.42f).clip(cardShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFF302B20),Color(0xFF101014))))
                        .border(1.dp,Color(0xFF49433A),cardShape).clickable { selectChannel(ch) }) {
                        if(programme?.image!=null || ch.logo!=null) coil.compose.AsyncImage(model=programme?.image ?: ch.logo,imageLoader=imageLoader,
                            contentDescription=ch.name,modifier=Modifier.fillMaxSize().padding(start=14.dp,end=14.dp,top=9.dp,bottom=46.dp),contentScale=if(programme?.image!=null) ContentScale.Crop else ContentScale.Fit)
                        else Text(ch.name.take(3).uppercase(),color=Gold,style=MaterialTheme.typography.headlineMedium,
                            modifier=Modifier.align(Alignment.TopCenter).padding(top=18.dp))
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Transparent,Color(0xE6000000)))))
                        IconButton(onClick={favoriteChannels=favorites.toggleChannel(ch.id)},modifier=Modifier.align(Alignment.TopEnd).size(40.dp)) {
                            Text(if(ch.id in favoriteChannels) "★" else "☆",color=Gold,style=MaterialTheme.typography.titleLarge)
                        }
                        Text(CatalogParser.flag(ch.country),modifier=Modifier.align(Alignment.TopStart).padding(7.dp))
                        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(9.dp)) {
                            Text(ch.name,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleSmall)
                            Text(programme?.title ?: L("Bu kanal için güncel program bilgisi bulunamadı."),color=Color.LightGray,maxLines=1,overflow=TextOverflow.Ellipsis,
                                style=MaterialTheme.typography.labelSmall)
                            if(programme!=null) LinearProgressIndicator(progress={((now-programme.start).toFloat()/(programme.end-programme.start)).coerceIn(0f,1f)},
                                modifier=Modifier.fillMaxWidth().padding(top=3.dp),color=Gold)
                        }
                    }
                }
            }
            }
            NavigationBar(containerColor=Color(0xFF16161A)) {
                listOf("▣" to L("Canlı TV"),"▦" to L("Yayın akışı"),"☆" to L("Favori kanallar"),"♙" to "Profil").forEachIndexed { i,p ->
                    NavigationBarItem(selected=tab==i,onClick={
                        if(i==1) showGuide=true else {tab=i;favoritesOnly=i==2;country="ALL";category="all";query=""}
                    },icon={Text(p.first,color=if(tab==i) Gold else Color.LightGray,style=MaterialTheme.typography.titleLarge)},
                    label={Text(if(i==2 && language=="tr") "Favoriler" else p.second,maxLines=1,style=MaterialTheme.typography.labelSmall)},
                    colors=NavigationBarItemDefaults.colors(indicatorColor=Color(0xFF33291A),selectedTextColor=Gold,unselectedTextColor=Color.LightGray))
                }
            }
        }
    }

    if(showLanguage && !pip) AlertDialog(onDismissRequest={showLanguage=false},title={Text(L("Dil"))},text={
        Column {
            AppLanguage.options.forEach { (code,name) ->
                Row(Modifier.fillMaxWidth().clickable { AppLanguage.select(context,code); showLanguage=false },
                    verticalAlignment=Alignment.CenterVertically) {
                    RadioButton(selected=language==code,onClick={AppLanguage.select(context,code);showLanguage=false})
                    Text(name)
                }
            }
        }
    },confirmButton={TextButton(onClick={showLanguage=false}){Text(L("Kapat"))}})
    if(showPrivacy && !pip) AlertDialog(onDismissRequest={showPrivacy=false},title={Text(L("Gizlilik"))},
        text={Text(L("Favoriler ve son kanal cihazda saklanır. Yayın ve logo sunucuları ile katalog sağlayıcısı bağlantı bilgilerini kendi kurallarına göre işleyebilir. Cast kullanıldığında yayın adresi seçilen cihaza gönderilir."))},
        confirmButton={TextButton(onClick={showPrivacy=false}){Text(L("Kapat"))}})
    if(showGuide && !pip) {
        val channel=chosen
        val programmes=channel?.let { guide.upcoming(it.id,now) }.orEmpty()
        AlertDialog(onDismissRequest={showGuide=false},title={Text(L("Yayın akışı (EPG)"))},text={
            Column(Modifier.heightIn(max=420.dp)) {
                Text(L("Yetkili XMLTV veya XMLTV.GZ dosyanızı yükleyin. Kanal kimliği eşleşen gerçek programlar gösterilir."))
                OutlinedTextField(value=guideUrlInput,onValueChange={guideUrlInput=it},singleLine=true,label={Text("XMLTV HTTPS URL")})
                TextButton(onClick={
                    val valid=CatalogParser.secure(guideUrlInput.trim())
                    if(valid!=null || guideUrlInput.isBlank()) {
                        guideUrl=valid.orEmpty();guidePrefs.edit().putString("url",guideUrl).apply();guideRefresh++
                    }
                }) { Text(L("Yenile")) }
                TextButton(enabled=!guideBusy,onClick={guidePicker.launch(arrayOf("*/*"))}){Text(L("XMLTV dosyası yükle"))}
                if(guideBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(guideNotice.isNotBlank()) Text(L(guideNotice))
                Text(channel?.name ?: L("Önce kanal seçin"),color=Gold)
                if(programmes.isEmpty()) Text(L("Bu kanal için güncel program bilgisi bulunamadı."))
                androidx.compose.foundation.lazy.LazyColumn(modifier=Modifier.weight(1f,fill=false)) {
                    items(programmes) { p ->
                        Text("${DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT,AppLanguage.locale()).format(Date(p.start))} — ${DateFormat.getTimeInstance(DateFormat.SHORT,AppLanguage.locale()).format(Date(p.end))}")
                        Text(p.title,color=Gold); HorizontalDivider()
                    }
                }
            }
        },confirmButton={TextButton(onClick={showGuide=false}){Text(L("Kapat"))}})
    }
    if(settings && !pip) AlertDialog(onDismissRequest={settings=false},title={Text(L("Oynatıcı ayarları"))},text={
        Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState()).padding(2.dp)) {
            LazyRow { items(listOf<Int?>(null,720,1080,2160)) { q -> FilterChip(selected=cap==q,onClick={cap=q;engine.setQualityLimit(q)},label={Text(q?.let{"${it}p"} ?: L("Otomatik"))}) } }
            Text(L("Ses")); Slider(value=volume,onValueChange={volume=it;engine.setVolume(it)})
            Text(L("Parlaklık")); Slider(value=brightness,onValueChange={brightness=it;activity.setScreenBrightness(it)})
            Text(L("Ekran oranı"))
            LazyRow { items(listOf(L("Sığdır") to AspectRatioFrameLayout.RESIZE_MODE_FIT,
                L("Doldur") to AspectRatioFrameLayout.RESIZE_MODE_FILL,L("Yakınlaştır") to AspectRatioFrameLayout.RESIZE_MODE_ZOOM)) { p ->
                FilterChip(selected=resize==p.second,onClick={resize=p.second},label={Text(p.first)})
            } }
            Text(L("Ses dili tercihi"))
            LazyRow { items(listOf<String?>(null,"tr","en","de","es","ja","ar")) { lang ->
                FilterChip(selected=audio==lang,onClick={audio=lang;engine.selectAudio(lang)},label={Text(lang?:L("Oto"))})
            } }
            Text(L("Altyazı tercihi"))
            LazyRow { items(listOf("off","auto","tr","en","de","es","ja","ar")) { lang ->
                FilterChip(selected=subtitles==lang,onClick={subtitles=lang;engine.selectSubtitle(lang.takeIf{it!="off"&&it!="auto"},lang!="off")},
                    label={Text(when(lang){"off"->L("Kapalı");"auto"->L("Oto");else->lang})})
            } }
            Text(L("Dil ve altyazı yalnızca yayında varsa uygulanır."),style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(onClick={settings=false}){Text(L("Kapat"))}})
    if(castDialog && !pip) AlertDialog(onDismissRequest={castDialog=false},title={Text(L("Televizyona aktar"))},text={
        Column {
            Text(L("Önce üstteki Cast simgesinden cihazı seçin. Yayın adresi seçilen televizyona gönderilir."))
            TextButton(onClick={
                val active=engine.currentUrl()
                if(active==null) castNotice="Önce yayın açın"
                else CastTransfer.send(context,active,chosen?.name?:"BASİR TV") { success,message ->
                    castNotice=message
                    if(success && engine.currentUrl()==active) engine.stop()
                }
                castDialog=false
            }) { Text(L("Seçili yayını gönder")) }
            TextButton(onClick={
                runCatching { context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS)) }
                    .onFailure { castNotice="Sistem ekran yansıtma ayarı bulunamadı" }
                castDialog=false
            }) { Text(L("Sistem ekran yansıtma ayarları")) }
        }
    },confirmButton={TextButton(onClick={castDialog=false}){Text(L("Kapat"))}})

    if(showCountries && !pip) AlertDialog(onDismissRequest={showCountries=false},
        title={Text(if(favoriteCountriesOnly) L("Favori ülkeler") else L("Ülkeler"))},text={
            Column(Modifier.heightIn(max=420.dp)) {
                OutlinedTextField(value=countryQuery,onValueChange={countryQuery=it},singleLine=true,label={Text(L("Ülke ara"))})
                FilterChip(selected=favoriteCountriesOnly,onClick={favoriteCountriesOnly=!favoriteCountriesOnly},
                    label={Text(L("Sadece favoriler"))})
                androidx.compose.foundation.lazy.LazyColumn {
                    if(!favoriteCountriesOnly) item { TextButton(onClick={country="ALL";showCountries=false}) { Text(L("🌍 Tüm ülkeler")) } }
                    items(countries.filter { (!favoriteCountriesOnly || it.code in favoriteCountries) &&
                        searchMatches(countryQuery,it.name+" "+it.code) },key={it.code}) { c ->
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            TextButton(onClick={country=c.code;favoritesOnly=false;showCountries=false;countryQuery=""},modifier=Modifier.weight(1f)) {
                                Text("${c.flag} ${c.name} (${counts[c.code]?:0})")
                            }
                            FavoriteStar(c.code in favoriteCountries,L("Ülke favorisi")) {
                                favoriteCountries=favorites.toggleCountry(c.code)
                            }
                        }
                    }
                }
            }
        },confirmButton={TextButton(onClick={showCountries=false}){Text(L("Kapat"))}})

    if(!pip) pending?.let { ch ->
        AlertDialog(onDismissRequest={pending=null},title={Text(ch.name)},text={
            Column(Modifier.heightIn(max=380.dp)) {
                Text(L("Dizin bilgisi yayın izni veya çalışırlık garantisi değildir. Yalnızca izleme yetkiniz olan kaynağı açın."))
                if(ch.sources.isEmpty()) Text(L("Uygun HTTPS adresi bulunamadı. Yetkili adresi URL bölümünden ekleyebilirsiniz."))
                androidx.compose.foundation.lazy.LazyColumn {
                    items(ch.sources,key={it.url}) { source ->
                        Row(Modifier.fillMaxWidth().clickable{selectedSource=source},verticalAlignment=Alignment.CenterVertically) {
                            RadioButton(selected=selectedSource==source,onClick={selectedSource=source})
                            Text("${source.quality.ifBlank{L("Kalite bilinmiyor")}} • ${source.feed.ifBlank{L("Ana kaynak")}}")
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
            }){Text(L("Yetkili yayını izle"))}
        },dismissButton={TextButton(onClick={pending=null}){Text(L("Vazgeç"))}})
    }
    if(manual && !pip) AlertDialog(onDismissRequest={manual=false},title={Text(L("Yetkili yayın adresi"))},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value=url,onValueChange={url=it},singleLine=true,label={Text(L("HTTPS yayın adresi"))})
            OutlinedTextField(value=backup,onValueChange={backup=it},singleLine=true,label={Text(L("Yetkili yedek adres"))})
        }
    },confirmButton={TextButton(onClick={chosen=null;engine.start(listOf(url,backup));manual=false}){Text(L("Oynat"))}},
        dismissButton={TextButton(onClick={manual=false}){Text(L("Vazgeç"))}})
}

@Composable
private fun FavoriteStar(selected: Boolean, label: String, toggle: () -> Unit) {
    IconButton(onClick=toggle,modifier=Modifier.semantics {
        contentDescription=if(selected) "$label: ${L("kaldır")}" else "$label: ${L("ekle")}"
    }) {
        Text(if(selected) "★" else "☆",color=if(selected) Gold else Color.LightGray,
            style=MaterialTheme.typography.headlineSmall)
    }
}
