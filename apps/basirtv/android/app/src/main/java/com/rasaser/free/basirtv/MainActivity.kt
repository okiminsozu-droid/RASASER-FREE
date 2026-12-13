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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.ui.graphics.vector.ImageVector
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
    var favoriteCategories by remember { mutableStateOf(favorites.categories()) }
    var showCategories by remember { mutableStateOf(false) }
    var favoriteCategoriesOnly by remember { mutableStateOf(false) }
    var contentLanguage by remember { mutableStateOf("all") }
    var previewOn by remember { mutableStateOf(guidePrefs.getBoolean("preview",true)) }
    var mobilePreview by remember { mutableStateOf(guidePrefs.getBoolean("mobilePreview",false)) }
    val gridState=rememberLazyGridState()
    val frames=remember { mutableStateMapOf<String,PreviewFrame>() }
    val attempts=remember { mutableMapOf<String,Long>() }
    var previewId by remember { mutableStateOf<String?>(null) }
    val isoLanguage=mapOf("tr" to setOf("tur","tr"),"en" to setOf("eng","en"),"de" to setOf("deu","ger","de"),
        "es" to setOf("spa","es"),"ja" to setOf("jpn","ja"),"ar" to setOf("ara","ar"))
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
    var manual by remember { mutableStateOf(false) }
    var url by remember { mutableStateOf("") }
    var backup by remember { mutableStateOf("") }
    var cap by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(refresh, foreground, pip) {
        if (!foreground || pip) { loading = false; return@LaunchedEffect }
        loading = true
        notice = ""
        try {
            if(catalog?.channels.orEmpty().size <= 6) {
                withContext(Dispatchers.IO) { repository.cached()?.takeIf { it.channels.any { ch -> ch.languages.isNotEmpty() } } ?: repository.bundled() ?: repository.cached() }?.let { catalog = it }
            }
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
    val filtered = remember(catalog,country,category,query,hdOnly,favoritesOnly,favoriteChannels,searchIndex,contentLanguage) {
        val terms = searchKey(query).split(' ').filter(String::isNotBlank)
        catalog?.channels.orEmpty().filter {
            (it.sources.isNotEmpty() || it.id in favoriteChannels) &&
            (contentLanguage=="all" || it.languages.isEmpty() || it.languages.any { lang -> lang in isoLanguage[contentLanguage].orEmpty() } ||
                it.id in favoriteChannels && favoritesOnly) &&
            (country == "ALL" || country == it.country) &&
            (category == "all" || category in it.categories) &&
            (terms.all { term -> searchIndex[it.id].orEmpty().contains(term) }) &&
            (!favoritesOnly || it.id in favoriteChannels) &&
            (!hdOnly || it.sources.any { source -> source.height >= 720 })
        }
    }
    val countryName = countries.firstOrNull { it.code == country }?.let { "${it.flag} ${it.name}" } ?: L("🌍 Tüm ülkeler")

    fun selectChannel(ch: TvChannel) {
        previewId=null
        val source=ch.sources.firstOrNull() ?: return
        val alternatives=ch.sources.filter { it.feed==source.feed }.take(5)
        val ranked=alternatives.sortedBy { when(health.read(it.url).state) { StreamHealth.VIDEO_OK->0; StreamHealth.UNKNOWN->1; StreamHealth.FAILED->2 } }
        chosen=ch; lastId=ch.id; lastPrefs.edit().putString("id",ch.id).apply()
        tab=0
        engine.start(ranked.map { it.url })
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
    val visibleChannels=remember(filtered){filtered.associateBy{it.id}}
    LaunchedEffect(foreground,pip,playing,full,tab,previewOn,mobilePreview,visibleChannels) {
        previewId=null
        try {
            while(foreground && !pip && !playing && !full && tab!=3 && previewOn) {
                if(unmeteredConnection(context) || mobilePreview && hasNetwork(context)) {
                    val at=System.currentTimeMillis()
                    val next=gridState.layoutInfo.visibleItemsInfo.mapNotNull{it.key as? String}
                        .firstOrNull { id -> visibleChannels[id]?.sources?.isNotEmpty()==true && at-(attempts[id]?:0L)>120_000L }
                    if(next!=null) {
                        if(attempts.size>=256) attempts.clear()
                        attempts[next]=at;previewId=next;delay(10_000);previewId=null
                    }
                }
                delay(2500)
            }
        } finally { previewId=null }
    }
    val cardShape = RoundedCornerShape(13.dp)
    Column(Modifier.fillMaxSize().background(Oled).then(
        if(viewingOnly) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing))) {
        if(!viewingOnly) {
            Row(Modifier.fillMaxWidth().padding(horizontal=8.dp,vertical=3.dp),verticalAlignment=Alignment.CenterVertically) {
                Image(painterResource(R.drawable.basir_logo),"BASİR TV",Modifier.size(34.dp))
                Text("BASİR TV",color=Gold,style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f),maxLines=1)
                IconButton(onClick={tab=0;country="ALL";category="all";query="";contentLanguage="all";favoritesOnly=false}) {
                    Icon(Icons.Default.Apps,L("Tümü"),tint=Gold)
                }
                IconButton(onClick={showSearch=!showSearch;tab=0;favoritesOnly=false}) {
                    Icon(Icons.Default.Search,L("Kanal, ülke, kategori veya program ara"),tint=Gold)
                }
                IconButton(onClick={tab=3}) { Icon(Icons.Default.Settings,L("Ayarlar"),tint=Gold) }
                Box {
                    OutlinedButton(onClick={showLanguage=true},contentPadding=PaddingValues(horizontal=8.dp)) {
                        Text(CatalogParser.flag(AppLanguage.flagCode()),color=Gold)
                        Icon(Icons.Default.ArrowDropDown,L("Dil"),tint=Gold,modifier=Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded=showLanguage,onDismissRequest={showLanguage=false}) {
                        AppLanguage.options.forEach { (code,name) ->
                            DropdownMenuItem(text={Text(name)},onClick={
                                AppLanguage.select(context,code);contentLanguage=code;audio=code;engine.selectAudio(code)
                                country="ALL";category="all";query="";tab=0;favoritesOnly=false;showLanguage=false
                            },trailingIcon={if(language==code) Icon(Icons.Default.Check,null,tint=Gold)})
                        }
                    }
                }
            }
            if(tab==0) {
                Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Icon(Icons.Default.Public,null,tint=Gold,modifier=Modifier.size(20.dp))
                    Text(L("Ülkeler"),color=Color.White,modifier=Modifier.weight(1f).padding(start=6.dp))
                    IconButton(onClick={favoriteCountriesOnly=false;showCountries=true},modifier=Modifier.size(40.dp)){
                        Icon(Icons.Default.List,L("Ülkeler"),tint=Gold)
                    }
                }
                LazyRow(Modifier.fillMaxWidth().padding(horizontal=12.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    item { FilterChip(selected=country=="ALL",onClick={country="ALL"},label={Text(L("Tümü"))}) }
                    items(countries.sortedWith(compareBy<TvCountry>{it.code !in favoriteCountries}.thenBy{it.code!="TR"}.thenByDescending{counts[it.code]?:0}.thenBy{it.name}),key={it.code}) { c ->
                        Row(Modifier.clip(RoundedCornerShape(18.dp)).background(if(country==c.code) Color(0xFF362B15) else Color(0xFF19191D))
                            .border(1.dp,if(country==c.code) Gold else Color(0xFF47474D),RoundedCornerShape(18.dp)),verticalAlignment=Alignment.CenterVertically) {
                            Text("${c.flag} ${c.name}",color=if(country==c.code) Gold else Color.White,
                                modifier=Modifier.clickable{country=c.code;contentLanguage="all"}.padding(start=10.dp,top=10.dp,bottom=10.dp))
                            FavoriteStar(c.code in favoriteCountries,L("Ülke favorisi")) { favoriteCountries=favorites.toggleCountry(c.code) }
                        }
                    }
                }
            }
        }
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
                    if(!engine.videoReady && !pip) Text(L("Bağlanıyor…"),color=Color.White,
                        modifier=Modifier.align(Alignment.TopStart).background(Color(0xB0000000)).padding(8.dp),
                        style=MaterialTheme.typography.labelSmall)
                }
                if(!pip) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(start=4.dp)) {
                        Text(chosen?.name ?: "BASİR TV",color=Gold,maxLines=1,overflow=TextOverflow.Ellipsis)
                        val p=chosen?.let{guide.now(it.id,now)}
                        Text(listOfNotNull(p?.title,engine.quality.takeIf{engine.videoReady}).joinToString(" • ").ifBlank{""},
                            color=Color.White,maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick={stepChannel(-1)}) { Icon(Icons.Default.ChevronLeft,null,tint=Gold) }
                    IconButton(onClick={stepChannel(1)}) { Icon(Icons.Default.ChevronRight,null,tint=Gold) }
                    IconButton(onClick={settings=true}) { Icon(Icons.Default.Settings,L("Ayarlar"),tint=Gold) }
                    IconButton(onClick={full=!full}) { Icon(if(full) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,L("Tam ekran"),tint=Gold) }
                }
            }
        }
        if(!viewingOnly) {
            if(showSearch) OutlinedTextField(value=query,onValueChange={query=it},singleLine=true,
                label={Text(L("Kanal, ülke, kategori veya program ara"))},
                modifier=Modifier.fillMaxWidth().padding(horizontal=12.dp))
            if(tab==3) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text("BASİR TV PREMIUM",color=Gold,style=MaterialTheme.typography.titleLarge)
                    TextButton(onClick={settings=true}) { Text(L("Oynatıcı ayarları")) }
                    Row(verticalAlignment=Alignment.CenterVertically) { Text(L("Canlı önizleme"),modifier=Modifier.weight(1f)); Switch(checked=previewOn,onCheckedChange={previewOn=it;guidePrefs.edit().putBoolean("preview",it).apply()}) }
                    Row(verticalAlignment=Alignment.CenterVertically) { Text(L("Mobil veri ile önizleme"),modifier=Modifier.weight(1f)); Switch(checked=mobilePreview,onCheckedChange={mobilePreview=it;guidePrefs.edit().putBoolean("mobilePreview",it).apply()}) }
                    if(chosen?.website!=null) TextButton(onClick={chosen?.website?.let { address -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(address))) } }}) { Text("Resmi yayıncı sitesi") }
                    if(android.os.Build.VERSION.SDK_INT>=30) {
                        val exit=remember { runCatching { context.getSystemService(android.app.ActivityManager::class.java)?.getHistoricalProcessExitReasons(null,0,1)?.firstOrNull() }.getOrNull() }
                        if(exit!=null) Text("Son işlem kapanışı: ${exit.reason} • ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(exit.timestamp))}",color=Color.LightGray,style=MaterialTheme.typography.bodySmall)
                    }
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
            LazyVerticalGrid(columns=GridCells.Adaptive(150.dp),state=gridState,modifier=Modifier.weight(1f),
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
                                Text(if(chosen!=null) L("Yayın açılamadı") else "",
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
                        TextButton(onClick={favoriteCountriesOnly=true;showCountries=true}) { Icon(Icons.Default.Public,L("Favori ülkeler"),tint=Gold) }
                        TextButton(onClick={favoriteCategoriesOnly=true;showCategories=true}) { Icon(Icons.Default.Category,L("Favori konular"),tint=Gold) }
                    }
                }
                if(tab==0) item(span={GridItemSpan(maxLineSpan)}) {
                    Column {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Icon(Icons.Default.Category,null,tint=Gold,modifier=Modifier.size(20.dp))
                            Text(L("Konular"),modifier=Modifier.weight(1f).padding(start=6.dp))
                            IconButton(onClick={favoriteCategoriesOnly=false;showCategories=true},modifier=Modifier.size(40.dp)) { Icon(Icons.Default.List,L("Konular"),tint=Gold) }
                        }
                        LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            item { FilterChip(selected=category=="all",onClick={category="all"},label={Text(L("Tümü"))}) }
                            items(catalog?.categories.orEmpty().sortedWith(compareBy<TvCategory>{it.id !in favoriteCategories}.thenBy{L(it.name)}),key={it.id}) { c ->
                                Row(Modifier.clip(RoundedCornerShape(18.dp)).background(if(category==c.id) Color(0xFF362B15) else Color(0xFF19191D))
                                    .border(1.dp,if(category==c.id) Gold else Color(0xFF47474D),RoundedCornerShape(18.dp)),verticalAlignment=Alignment.CenterVertically) {
                                    Text(L(c.name),modifier=Modifier.clickable{category=c.id}.padding(start=10.dp,top=10.dp,bottom=10.dp))
                                    FavoriteStar(c.id in favoriteCategories,L("Favori konular")) { favoriteCategories=favorites.toggleCategory(c.id) }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
                            Icon(Icons.Default.LiveTv,null,tint=Gold,modifier=Modifier.size(20.dp))
                            Text(L("Canlı TV").uppercase(AppLanguage.locale()),color=Color.White,
                                style=MaterialTheme.typography.titleSmall,modifier=Modifier.weight(1f))
                            Text("${filtered.size} ${L("kanal")}",color=Color.LightGray,style=MaterialTheme.typography.labelSmall)
                        }
                        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top=4.dp),color=Gold)
                        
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
                        val frame=frames[ch.id]?.takeIf { System.currentTimeMillis()-it.at<180_000L }
                        if(previewId==ch.id && !playing && foreground && !pip && !full) {
                            ch.sources.firstOrNull()?.let { source ->
                                LiveCardPreview(source.url,Modifier.fillMaxSize()) { bitmap ->
                                    if(frames.size>=24 && ch.id !in frames) frames.keys.firstOrNull()?.let{frames.remove(it)}
                                    frames[ch.id]=PreviewFrame(bitmap,System.currentTimeMillis());previewId=null
                                }
                            }
                        } else if(frame!=null) Image(frame.bitmap.asImageBitmap(),ch.name,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                        else if(programme?.image!=null || ch.logo!=null) coil.compose.AsyncImage(model=programme?.image ?: ch.logo,imageLoader=imageLoader,
                            contentDescription=ch.name,modifier=if(programme?.image!=null) Modifier.fillMaxSize() else Modifier.fillMaxSize().padding(24.dp),
                            contentScale=if(programme?.image!=null) ContentScale.Crop else ContentScale.Fit)
                        else Icon(Icons.Default.LiveTv,ch.name,tint=Gold,modifier=Modifier.align(Alignment.Center).size(40.dp))
                        if((frame!=null || programme?.image!=null || previewId==ch.id) && ch.logo!=null)
                            coil.compose.AsyncImage(model=ch.logo,imageLoader=imageLoader,contentDescription=ch.name,
                                modifier=Modifier.align(Alignment.TopStart).padding(5.dp).size(40.dp).background(Color(0xAA09090B),RoundedCornerShape(6.dp)),contentScale=ContentScale.Fit)
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Transparent,Color(0xE6000000)))))
                        IconButton(onClick={favoriteChannels=favorites.toggleChannel(ch.id)},modifier=Modifier.align(Alignment.TopEnd).size(40.dp)) {
                            Icon(if(ch.id in favoriteChannels) Icons.Default.Star else Icons.Outlined.StarBorder,L("Kanal favorisi"),tint=Gold)
                        }
                        if(ch.logo==null || (frame==null && programme?.image==null && previewId!=ch.id)) Text(CatalogParser.flag(ch.country),modifier=Modifier.align(Alignment.TopStart).padding(7.dp))
                        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(9.dp)) {
                            Text(ch.name,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleSmall)
                            if(programme!=null) Text(programme.title,color=Color.LightGray,maxLines=1,overflow=TextOverflow.Ellipsis,
                                style=MaterialTheme.typography.labelSmall)
                            if(programme!=null) LinearProgressIndicator(progress={((now-programme.start).toFloat()/(programme.end-programme.start)).coerceIn(0f,1f)},
                                modifier=Modifier.fillMaxWidth().padding(top=3.dp),color=Gold)
                        }
                    }
                }
            }
            }
            NavigationBar(containerColor=Color(0xFF16161A)) {
                listOf(Icons.Default.LiveTv to L("Canlı TV"),Icons.Default.DateRange to L("Yayın akışı"),Icons.Default.Star to L("Favoriler"),Icons.Default.Person to L("Profil")).forEachIndexed { i,p ->
                    NavigationBarItem(selected=tab==i,onClick={
                        if(i==1) showGuide=true else {tab=i;favoritesOnly=i==2;country="ALL";category="all";query="";if(i==2) contentLanguage="all"}
                    },icon={Icon(p.first,p.second,tint=if(tab==i) Gold else Color.LightGray)},
                    label={Text(p.second,maxLines=1,style=MaterialTheme.typography.labelSmall)},
                    colors=NavigationBarItemDefaults.colors(indicatorColor=Color(0xFF33291A),selectedTextColor=Gold,unselectedTextColor=Color.LightGray))
                }
            }
        }
    }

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
                    if(!favoriteCountriesOnly) item { TextButton(onClick={country="ALL";tab=0;favoritesOnly=false;showCountries=false}) { Text(L("🌍 Tüm ülkeler")) } }
                    items(countries.filter { (!favoriteCountriesOnly || it.code in favoriteCountries) &&
                        searchMatches(countryQuery,it.name+" "+it.code) },key={it.code}) { c ->
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            TextButton(onClick={country=c.code;contentLanguage="all";tab=0;favoritesOnly=false;showCountries=false;countryQuery=""},modifier=Modifier.weight(1f)) {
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

    if(showCategories && !pip) AlertDialog(onDismissRequest={showCategories=false},title={Text(L(if(favoriteCategoriesOnly) "Favori konular" else "Konular"))},text={
        Column(Modifier.heightIn(max=420.dp)) {
            FilterChip(selected=favoriteCategoriesOnly,onClick={favoriteCategoriesOnly=!favoriteCategoriesOnly},label={Text(L("Sadece favoriler"))})
            androidx.compose.foundation.lazy.LazyColumn {
                item { TextButton(onClick={category="all";tab=0;favoritesOnly=false;showCategories=false}) { Text(L("Tümü")) } }
                items(catalog?.categories.orEmpty().filter{!favoriteCategoriesOnly || it.id in favoriteCategories},key={it.id}) { c ->
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        TextButton(onClick={category=c.id;tab=0;favoritesOnly=false;showCategories=false},modifier=Modifier.weight(1f)) { Text(L(c.name)) }
                        FavoriteStar(c.id in favoriteCategories,L("Favori konular")) { favoriteCategories=favorites.toggleCategory(c.id) }
                    }
                }
            }
        }
    },confirmButton={TextButton(onClick={showCategories=false}){Text(L("Kapat"))}})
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
        Icon(if(selected) Icons.Default.Star else Icons.Outlined.StarBorder,label,tint=if(selected) Gold else Color.LightGray,modifier=Modifier.size(20.dp))
    }
}
