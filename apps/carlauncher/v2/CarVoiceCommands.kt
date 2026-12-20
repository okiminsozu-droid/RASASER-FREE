package com.rasaser.launcher

import java.text.Normalizer
import java.util.Locale

data class CarCommand(val action:String,val arg:String="")
object CarVoiceCommands {
    fun norm(text:String):String=Normalizer.normalize(text.lowercase(Locale.ROOT).replace('ı','i'),Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"),"").replace(Regex("[^\\p{L}\\p{N} .,+-]+")," ").trim().replace(Regex("\\s+")," ")
    private val extra=mapOf(
"hilfe" to CarCommand("help"),
"ayuda" to CarCommand("help"),
"comandos" to CarCommand("help"),
"مساعدة" to CarCommand("help"),
"الأوامر" to CarCommand("help"),
"ヘルプ" to CarCommand("help"),
"radio öffnen" to CarCommand("radio"),
"radio einschalten" to CarCommand("radio"),
"abrir radio" to CarCommand("radio"),
"افتح الراديو" to CarCommand("radio"),
"شغل الراديو" to CarCommand("radio"),
"ラジオを開いて" to CarCommand("radio"),
"radio ausschalten" to CarCommand("radioStop"),
"radio stoppen" to CarCommand("radioStop"),
"apagar radio" to CarCommand("radioStop"),
"أوقف الراديو" to CarCommand("radioStop"),
"ラジオを停止" to CarCommand("radioStop"),
"radio abspielen" to CarCommand("radioPlay"),
"reproducir radio" to CarCommand("radioPlay"),
"استئناف الراديو" to CarCommand("radioPlay"),
"ラジオを再生" to CarCommand("radioPlay"),
"nächster sender" to CarCommand("next"),
"siguiente emisora" to CarCommand("next"),
"المحطة التالية" to CarCommand("next"),
"次の局" to CarCommand("next"),
"vorheriger sender" to CarCommand("previous"),
"emisora anterior" to CarCommand("previous"),
"المحطة السابقة" to CarCommand("previous"),
"前の局" to CarCommand("previous"),
"fernsehen öffnen" to CarCommand("tv"),
"tv öffnen" to CarCommand("tv"),
"abrir televisión" to CarCommand("tv"),
"abrir tv" to CarCommand("tv"),
"افتح التلفاز" to CarCommand("tv"),
"テレビを開いて" to CarCommand("tv"),
"fernsehen schließen" to CarCommand("tvStop"),
"tv schließen" to CarCommand("tvStop"),
"cerrar tv" to CarCommand("tvStop"),
"أغلق التلفاز" to CarCommand("tvStop"),
"テレビを閉じて" to CarCommand("tvStop"),
"google maps öffnen" to CarCommand("google"),
"abrir google maps" to CarCommand("google"),
"افتح خرائط جوجل" to CarCommand("google"),
"グーグルマップを開いて" to CarCommand("google"),
"karte öffnen" to CarCommand("map"),
"navigation öffnen" to CarCommand("map"),
"abrir mapa" to CarCommand("map"),
"افتح الخريطة" to CarCommand("map"),
"地図を開いて" to CarCommand("map"),
"mein standort" to CarCommand("gps"),
"mi ubicación" to CarCommand("gps"),
"موقعي" to CarCommand("gps"),
"現在地" to CarCommand("gps"),
"konumumu göster" to CarCommand("gps"),
"3d karte" to CarCommand("3d"),
"mapa 3d" to CarCommand("3d"),
"خريطة ثلاثية الأبعاد" to CarCommand("3d"),
"3d 地図" to CarCommand("3d"),
"3d map" to CarCommand("3d"),
"2d karte" to CarCommand("2d"),
"mapa 2d" to CarCommand("2d"),
"خريطة ثنائية الأبعاد" to CarCommand("2d"),
"2d 地図" to CarCommand("2d"),
"2d map" to CarCommand("2d"),
"vergrößern" to CarCommand("zoomIn"),
"acercar" to CarCommand("zoomIn"),
"تكبير" to CarCommand("zoomIn"),
"拡大" to CarCommand("zoomIn"),
"verkleinern" to CarCommand("zoomOut"),
"alejar" to CarCommand("zoomOut"),
"تصغير" to CarCommand("zoomOut"),
"縮小" to CarCommand("zoomOut"),
"musik öffnen" to CarCommand("music"),
"abrir música" to CarCommand("music"),
"افتح الموسيقى" to CarCommand("music"),
"音楽を開いて" to CarCommand("music"),
"apps öffnen" to CarCommand("apps"),
"abrir aplicaciones" to CarCommand("apps"),
"افتح التطبيقات" to CarCommand("apps"),
"アプリを開いて" to CarCommand("apps"),
"app hinzufügen" to CarCommand("add"),
"añadir aplicación" to CarCommand("add"),
"إضافة تطبيق" to CarCommand("add"),
"アプリを追加" to CarCommand("add"),
"widgets öffnen" to CarCommand("widget"),
"abrir widgets" to CarCommand("widget"),
"افتح الأدوات" to CarCommand("widget"),
"ウィジェット" to CarCommand("widget"),
"bluetooth öffnen" to CarCommand("bluetooth"),
"abrir bluetooth" to CarCommand("bluetooth"),
"افتح البلوتوث" to CarCommand("bluetooth"),
"ブルートゥース" to CarCommand("bluetooth"),
"telefon öffnen" to CarCommand("phone"),
"abrir teléfono" to CarCommand("phone"),
"افتح الهاتف" to CarCommand("phone"),
"電話を開いて" to CarCommand("phone"),
"youtube öffnen" to CarCommand("youtube"),
"abrir youtube" to CarCommand("youtube"),
"افتح يوتيوب" to CarCommand("youtube"),
"ユーチューブを開いて" to CarCommand("youtube"),
"spotify öffnen" to CarCommand("spotify"),
"abrir spotify" to CarCommand("spotify"),
"افتح سبوتيفاي" to CarCommand("spotify"),
"スポティファイ" to CarCommand("spotify"),
"chrome öffnen" to CarCommand("chrome"),
"abrir chrome" to CarCommand("chrome"),
"افتح كروم" to CarCommand("chrome"),
"クローム" to CarCommand("chrome"),
"play store öffnen" to CarCommand("store"),
"abrir play store" to CarCommand("store"),
"افتح متجر بلاي" to CarCommand("store"),
"プレイストア" to CarCommand("store"),
"dateien öffnen" to CarCommand("files"),
"abrir archivos" to CarCommand("files"),
"افتح الملفات" to CarCommand("files"),
"ファイルを開いて" to CarCommand("files"),
"kamera öffnen" to CarCommand("camera"),
"abrir cámara" to CarCommand("camera"),
"افتح الكاميرا" to CarCommand("camera"),
"カメラを開いて" to CarCommand("camera"),
"aufnahme öffnen" to CarCommand("rec"),
"abrir grabadora" to CarCommand("rec"),
"افتح التسجيل" to CarCommand("rec"),
"録音" to CarCommand("rec"),
"einstellungen öffnen" to CarCommand("settings"),
"abrir ajustes" to CarCommand("settings"),
"افتح الإعدادات" to CarCommand("settings"),
"設定を開いて" to CarCommand("settings"),
"startseite" to CarCommand("home"),
"volver al inicio" to CarCommand("home"),
"العودة للرئيسية" to CarCommand("home"),
"ホームに戻って" to CarCommand("home"),
"wetter" to CarCommand("weather"),
"wie ist das wetter" to CarCommand("weather"),
"clima" to CarCommand("weather"),
"حالة الطقس" to CarCommand("weather"),
"天気" to CarCommand("weather"),
"hava nasıl" to CarCommand("weather"),
"geschwindigkeit" to CarCommand("speed"),
"velocidad" to CarCommand("speed"),
"سرعتي" to CarCommand("speed"),
"現在の速度" to CarCommand("speed"),
"tempolimit" to CarCommand("radar"),
"límite de velocidad" to CarCommand("radar"),
"حد السرعة" to CarCommand("radar"),
"制限速度" to CarCommand("radar"),
"hız sınırı" to CarCommand("radar"),
"hız limiti" to CarCommand("radar"),
"bu yolda hız sınırı kaç" to CarCommand("radar"),
"speed limit" to CarCommand("radar"),
"klassische ansicht" to CarCommand("classic"),
"vista clásica" to CarCommand("classic"),
"الوضع الكلاسيكي" to CarCommand("classic"),
"クラシック表示" to CarCommand("classic"),
"pro ansicht" to CarCommand("pro"),
"vista pro" to CarCommand("pro"),
"الوضع الاحترافي" to CarCommand("pro"),
"プロ表示" to CarCommand("pro"),
"design wechseln" to CarCommand("theme"),
"cambiar tema" to CarCommand("theme"),
"غيّر السمة" to CarCommand("theme"),
"テーマを変更" to CarCommand("theme"),
"blaues design" to CarCommand("theme","0"),
"tema azul" to CarCommand("theme","0"),
"السمة الزرقاء" to CarCommand("theme","0"),
"青いテーマ" to CarCommand("theme","0"),
"goldenes design" to CarCommand("theme","1"),
"tema dorado" to CarCommand("theme","1"),
"السمة الذهبية" to CarCommand("theme","1"),
"金色のテーマ" to CarCommand("theme","1"),
"grünes design" to CarCommand("theme","2"),
"tema verde" to CarCommand("theme","2"),
"السمة الخضراء" to CarCommand("theme","2"),
"緑のテーマ" to CarCommand("theme","2"),
"violettes design" to CarCommand("theme","3"),
"tema morado" to CarCommand("theme","3"),
"السمة البنفسجية" to CarCommand("theme","3"),
"紫のテーマ" to CarCommand("theme","3")
    ).mapKeys { norm(it.key) }
    private val connected=mapOf(
        "roadSafety" to listOf("yol güvenliği","akıllı yol güvenliği","yol uyarıları","ileride ne var","yol durumu","road safety","road warnings","verkehrssicherheit","straßenwarnungen","seguridad vial","avisos de carretera","سلامة الطريق","تحذيرات الطريق","道路安全","道路警告"),
        "limit" to listOf("hız sınırı","hız limiti","bu yolda hız sınırı kaç","hız sınırı kaç","speed limit","tempolimit","límite de velocidad","حد السرعة","制限速度"),
        "radar" to listOf("radar","radar bilgisi","radar var mı","speed cameras","radar status","blitzer","radares","كاميرات السرعة","速度カメラ"),
        "vehicle" to listOf("araç bilgisi","araç durumu","vehicle information","vehicle status","fahrzeuginformation","información del vehículo","معلومات السيارة","車両情報"),
        "carplay" to listOf("apple carplay","carplay aç","apple carplay aç","open carplay","carplay öffnen","abrir carplay","افتح كاربلاي","カープレイ"),
        "androidAuto" to listOf("android auto","android auto aç","open android auto","android auto öffnen","abrir android auto","افتح أندرويد أوتو","アンドロイドオート"),
        "connections" to listOf("bağımsız android","bağlantılar","bağlantıları aç","connections","standalone android","verbindungen","conexiones","الاتصالات","接続"),
        "phoneGps" to listOf("telefon konumu","telefon gps","telefonun gpsini kullan","telefon gps aç","phone location","phone gps","telefonstandort","ubicación del teléfono","موقع الهاتف","電話の位置"),
        "mirror" to listOf("ekran paylaşımı","ekran yansıtma","screen mirroring","screen sharing","bildschirmfreigabe","compartir pantalla","مشاركة الشاشة","画面共有"),
        "volumeUp" to listOf("sesi yükselt","sesi aç","ses artır","volume up","lauter","subir volumen","ارفع الصوت","音量を上げて"),
        "volumeDown" to listOf("sesi kıs","sesi azalt","volume down","leiser","bajar volumen","اخفض الصوت","音量を下げて"),
        "wifi" to listOf("wifi aç","wi fi aç","internet ayarları","open wi fi","wifi settings","wlan öffnen","abrir wifi","افتح واي فاي","wifi設定"),
        "gps" to listOf("gps bilgisi","gps durumu","konum bilgisi","gps status","gps info","gps status anzeigen","estado gps","حالة الموقع","gps情報"),
        "map" to listOf("harita ve rota","harita rota","haritayı aç","navigasyonu başlat","map and route","open navigation","navigation öffnen","abrir navegación","افتح الملاحة","ナビを開いて")
    ).flatMap{(action,aliases)->aliases.map{norm(it) to CarCommand(action)}}.toMap()
    private val integrated=mapOf(
        "müziği aç" to CarCommand("music"),
        "şarkı aç" to CarCommand("music"),
        "şarkıyı aç" to CarCommand("music"),
        "open music" to CarCommand("music"),
        "radyoyu aç" to CarCommand("radio"),
        "canlı tv'yi aç" to CarCommand("tv"),
        "canlı tv aç" to CarCommand("tv"),
        "televizyonu aç" to CarCommand("tv"),
        "tv'yi aç" to CarCommand("tv"),
        "carplay'i aç" to CarCommand("carplay"),
        "apple carplay'i aç" to CarCommand("carplay"),
        "carplayi aç" to CarCommand("carplay"),
        "android auto'yu aç" to CarCommand("androidAuto"),
        "android autoyu aç" to CarCommand("androidAuto"),
        "bağımsız android'i aç" to CarCommand("home"),
        "bağımsız androidi aç" to CarCommand("home"),
        "bağımsız android aç" to CarCommand("home"),
        "ana ekrana git" to CarCommand("home"),
        "ana ekrana dön" to CarCommand("home"),
        "araç bilgisini aç" to CarCommand("vehicle"),
        "telefonu aç" to CarCommand("phone"),
        "hızım kaç" to CarCommand("speed"),
        "hızım kaç km" to CarCommand("speed"),
        "how fast am i" to CarCommand("speed"),
        "hız sınırı ne" to CarCommand("limit"),
        "hız limiti ne" to CarCommand("limit"),
        "trafik nasıl" to CarCommand("traffic"),
        "yoğun mu" to CarCommand("traffic"),
        "trafik yoğun mu" to CarCommand("traffic"),
        "trafik durumu" to CarCommand("traffic"),
        "how is traffic" to CarCommand("traffic"),
        "traffic status" to CarCommand("traffic"),
        "önümde kavşak var mı" to CarCommand("junctionInfo","junction"),
        "kavşak var mı" to CarCommand("junctionInfo","junction"),
        "ışık var mı" to CarCommand("junctionInfo","light"),
        "trafik ışığı var mı" to CarCommand("junctionInfo","light"),
        "yaya geçidi var mı" to CarCommand("junctionInfo","crossing"),
        "junction ahead" to CarCommand("junctionInfo","junction"),
        "traffic lights ahead" to CarCommand("junctionInfo","light"),
        "karayolu durumu ne" to CarCommand("highwayInfo"),
        "gişe var mı" to CarCommand("highwayInfo","toll"),
        "tünel var mı" to CarCommand("highwayInfo","tunnel"),
        "karayolu bilgisi" to CarCommand("highwayInfo"),
        "highway status" to CarCommand("highwayInfo"),
        "toll booth ahead" to CarCommand("highwayInfo","toll"),
        "tunnel ahead" to CarCommand("highwayInfo","tunnel"),
        "yol bilgisi ver" to CarCommand("roadSummary"),
        "özet geç" to CarCommand("roadSummary"),
        "yol özeti" to CarCommand("roadSummary"),
        "road summary" to CarCommand("roadSummary"),
        "ev adresi" to CarCommand("savedPlaces"),
        "iş adresi" to CarCommand("savedPlaces"),
        "ev adresini ayarla" to CarCommand("savedPlaces"),
        "iş adresini ayarla" to CarCommand("savedPlaces"),
        "adresleri ayarla" to CarCommand("savedPlaces"),
        "saved places" to CarCommand("savedPlaces"),
        "sonraki şarkı" to CarCommand("mediaNext"),
        "sonraki parça" to CarCommand("mediaNext"),
        "next song" to CarCommand("mediaNext"),
        "next track" to CarCommand("mediaNext"),
        "önceki şarkı" to CarCommand("mediaPrevious"),
        "önceki parça" to CarCommand("mediaPrevious"),
        "previous song" to CarCommand("mediaPrevious"),
        "previous track" to CarCommand("mediaPrevious"),
        "durdur" to CarCommand("mediaPause"),
        "duraklat" to CarCommand("mediaPause"),
        "müziği durdur" to CarCommand("mediaPause","music"),
        "müziği duraklat" to CarCommand("mediaPause","music"),
        "pause" to CarCommand("mediaPause"),
        "pause music" to CarCommand("mediaPause","music"),
        "devam et" to CarCommand("mediaPlay"),
        "oynat" to CarCommand("mediaPlay"),
        "müziği oynat" to CarCommand("mediaPlay","music"),
        "resume" to CarCommand("mediaPlay"),
        "play music" to CarCommand("mediaPlay","music"),
        "eve git" to CarCommand("routeSaved","home"),
        "eve rota çiz" to CarCommand("routeSaved","home"),
        "eve götür" to CarCommand("routeSaved","home"),
        "evime git" to CarCommand("routeSaved","home"),
        "go home" to CarCommand("routeSaved","home"),
        "navigate home" to CarCommand("routeSaved","home"),
        "işe git" to CarCommand("routeSaved","work"),
        "işe rota çiz" to CarCommand("routeSaved","work"),
        "işe götür" to CarCommand("routeSaved","work"),
        "iş yerime git" to CarCommand("routeSaved","work"),
        "go to work" to CarCommand("routeSaved","work"),
        "navigate to work" to CarCommand("routeSaved","work"),
        "sesli uyarıları aç" to CarCommand("alertAll","on"),
        "sesli uyarıları kapat" to CarCommand("alertAll","off"),
        "hız sınırı uyarısını aç" to CarCommand("alertSpeed","on"),
        "hız sınırı uyarısını kapat" to CarCommand("alertSpeed","off"),
        "hız uyarılarını aç" to CarCommand("alertSpeed","on"),
        "hız uyarılarını kapat" to CarCommand("alertSpeed","off"),
        "trafik uyarılarını aç" to CarCommand("alertTraffic","on"),
        "trafik uyarılarını kapat" to CarCommand("alertTraffic","off"),
        "kavşak uyarılarını aç" to CarCommand("alertJunction","on"),
        "kavşak uyarılarını kapat" to CarCommand("alertJunction","off"),
        "karayolu uyarılarını aç" to CarCommand("alertHighway","on"),
        "karayolu uyarılarını kapat" to CarCommand("alertHighway","off"),
        "yol uyarılarını aç" to CarCommand("alertHighway","on"),
        "yol uyarılarını kapat" to CarCommand("alertHighway","off"),
        "hız sınırını söyleme" to CarCommand("alertSpeed","off"),
        "hız sınırını söyle" to CarCommand("alertSpeed","on"),
        "kral fm aç" to CarCommand("radio","KRAL FM")
    ).mapKeys { norm(it.key) }
    // A comma in a place name is preserved unless the following text is a complete command.
    fun parts(raw:String):List<String> {
        val clean=raw.trim().replace(Regex("^(?i:(?:hey\\s+)?rasaser)(?:\\s+ai)?[\\s,.:!?-]*"),"").trim()
        val groups=clean.split(Regex("(?i)\\s+(?:ve\\s+)?(?:sonra|ardından|ardindan|and then|then)\\s+"))
        val result=mutableListOf<String>()
        for(group in groups) {
            val segments=group.trim().trimEnd(',').split(',')
            var current=segments.firstOrNull().orEmpty().trim()
            for(next in segments.drop(1)) {
                val following=next.trim()
                if(following.isNotBlank() && parse(following).action!="unknown" && parse(current).action!="unknown") {
                    if(current.isNotBlank())result.add(current)
                    current=following
                } else current+=", "+following
            }
            if(current.isNotBlank())result.add(current)
        }
        return result
    }
    // Ignore quality suffixes only for matching live stations; never auto-select ambiguous names.
    fun mediaName(value:String):String=norm(value).replace(Regex("\\b(?:fhd|uhd|hd|sd|4k|1080p|720p|480p)\\b"),"").replace(Regex("\\s+")," ").trim()
    fun mediaMatch(query:String,titles:List<String>):Int {
        val q=mediaName(query)
        if(q.isBlank())return -1
        val exact=titles.indices.filter{mediaName(titles[it])==q}
        if(exact.isNotEmpty())return exact.first()
        val matches=titles.indices.filter{mediaName(titles[it]).startsWith(q+" ")}
        return if(matches.map{mediaName(titles[it])}.distinct().size==1)matches.firstOrNull()?:-1 else -1
    }
    private val prefixes=listOf(
        "kanal" to "tv","tv kanalı" to "tv","watch channel" to "tv","kanal aç" to "tv","open channel" to "tv","radyo dinle" to "radio",

        "reproducir radio" to "radio","spiele radio" to "radio","شغل راديو" to "radio","ラジオ" to "radio",
        "شغل قناة" to "tv","قناة" to "tv","テレビ" to "tv","canal" to "tv",
        "navigate to" to "route","go to" to "route","fahre nach" to "route","route nach" to "route","navegar a" to "route","llévame a" to "route","ir a" to "route","اذهب إلى" to "route","خذني إلى" to "route","目的地" to "route"
    ).sortedByDescending { it.first.length }
    fun parse(raw:String):CarCommand {
        val input=raw.trim().replace(Regex("^(?i:(?:hey\\s+)?rasaser)(?:\\s+ai)?[\\s,.:!?-]*"),"").trim()
        val q=norm(input).trimEnd('.', '!', '?').trim()
        integrated[q]?.let{return it}
        val routeSuffix=Regex("(?i)\\s+(?:için|icin)\\s+rota\\s+(?:çiz|ciz|oluştur|olustur)[.!?]*$")
        if(routeSuffix.containsMatchIn(input)) {
            val target=input.replace(routeSuffix,"").trim()
            if(target.isNotBlank())return CarCommand("route",target)
        }
        val fm=Regex("(?i)^(.+\\s+FM)\\s+(?:aç|ac|çal|cal)[.!?]*$").matchEntire(input)
        if(fm!=null)return CarCommand("radio",fm.groupValues[1])
        connected[q]?.let{return it}
        extra[q]?.let{return it}
        for((prefix,action) in prefixes) {
            if(input.length>prefix.length && norm(input.take(prefix.length))==norm(prefix) &&
                (input[prefix.length].isWhitespace() || prefix.last().code>=0x3000)) {
                val arg=input.drop(prefix.length).trim().replace(Regex("(?i)\\s+(?:aç|ac|oynat|izle|dinle)$"),"").trim()
                if(arg.isNotBlank())return CarCommand(action,arg)
            }
        }
        val old=parseLegacy(input)
        if(old.action=="route" && Regex("(?i)\\s+(git|götür|gotur)$").containsMatchIn(input)) {
            return CarCommand("route",input.replace(Regex("(?i)\\s+(git|götür|gotur)$"),"").replace(Regex("['’](?:a|e|ya|ye)$",RegexOption.IGNORE_CASE),"").trim())
        }
        return old
    }
    private fun parseLegacy(raw:String):CarCommand {
        val q=norm(raw).removePrefix("rasaser ai ").removePrefix("rasaser ").trim()
        fun eq(vararg s:String)=s.any { q==norm(it) }
        fun has(vararg s:String)=s.any { q.contains(norm(it)) }
        fun tail(prefix:String)=q.removePrefix(prefix).trim().removePrefix("ac ").removePrefix("oynat ").removeSuffix(" ac").removeSuffix(" oynat").trim()
        if(eq("yardım","komutlar","ne yapabilirsin","help","commands")) return CarCommand("help")
        if(has("google maps","google haritalar")) {
            val target=if(q.startsWith("google maps")) tail("google maps") else if(q.startsWith("google haritalar")) tail("google haritalar") else ""
            return CarCommand("google",target.takeUnless { it in listOf("ac","open","") }?:"")
        }
        if(eq("radyo kapat","radyoyu kapat","radyoyu durdur","stop radio","radio stop")) return CarCommand("radioStop")
        if(eq("radyo çal","radyoyu başlat","play radio","radyo oynat")) return CarCommand("radioPlay")
        if(eq("sonraki","sonraki radyo","ileri","next station","next")) return CarCommand("next")
        if(eq("önceki","önceki radyo","geri","previous station","previous")) return CarCommand("previous")
        if(eq("tv kapat","televizyonu kapat","stop tv","close tv")) return CarCommand("tvStop")
        if(eq("tv","tv aç","televizyon","televizyon aç","online tv","open tv","canlı tv")) return CarCommand("tv")
        if(q.startsWith("tv ")||q.startsWith("televizyon ")) return CarCommand("tv",tail(if(q.startsWith("tv ")) "tv " else "televizyon "))
        if(eq("radyo","radyo aç","radyolar","online radyo","open radio","radio","radio open")) return CarCommand("radio")
        if(q.startsWith("radyo ")||q.startsWith("radio ")) return CarCommand("radio",tail(if(q.startsWith("radyo ")) "radyo " else "radio "))
        if(eq("harita seç","harita seçimi","map choice")) return CarCommand("mapChoice")
        if(eq("harita","harita aç","navigasyon","navigasyonu aç","map","open map")) return CarCommand("map")
        if(eq("3d","3d harita","üç boyutlu harita")) return CarCommand("3d")
        if(eq("2d","2d harita")) return CarCommand("2d")
        if(eq("konumum","konum","gps","gps aç","konumu ortala","my location")) return CarCommand("gps")
        if(eq("yakınlaştır","zoom in")) return CarCommand("zoomIn")
        if(eq("uzaklaştır","zoom out")) return CarCommand("zoomOut")
        if(eq("klasik tema","klasik görünüm","classic layout")) return CarCommand("classic")
        if(eq("pro tema","pro görünüm","pro layout")) return CarCommand("pro")
        if(eq("mavi tema","blue theme")) return CarCommand("theme","0")
        if(eq("altın tema","gold theme")) return CarCommand("theme","1")
        if(eq("yeşil tema","green theme")) return CarCommand("theme","2")
        if(eq("mor tema","purple theme")) return CarCommand("theme","3")
        if(eq("tema değiştir","temalar","change theme")) return CarCommand("theme")
        val languages=mapOf("türkçe" to "tr","ingilizce" to "en","almanca" to "de","ispanyolca" to "es","arapça" to "ar","japonca" to "ja","english" to "en","deutsch" to "de")
        languages.entries.firstOrNull { q==norm(it.key)||q==norm("dil "+it.key) }?.let { return CarCommand("language",it.value) }
        val commands=mapOf("music" to listOf("müzik","müzik aç","music","open music"),"apps" to listOf("uygulamalar","uygulamaları aç","apps"),"add" to listOf("uygulama ekle","kısayol ekle","add app"),"widget" to listOf("widget","widget aç"),"bluetooth" to listOf("bluetooth","bluetooth aç"),"phone" to listOf("telefon","telefon aç","phone"),"youtube" to listOf("youtube","youtube aç"),"spotify" to listOf("spotify","spotify aç"),"chrome" to listOf("chrome","chrome aç"),"store" to listOf("play store","play store aç"),"files" to listOf("dosyalar","dosyaları aç","files"),"camera" to listOf("kamera","kamera aç","camera"),"rec" to listOf("ses kayıt","ses kaydı","recorder"),"settings" to listOf("ayarlar","ayarları aç","settings"),"home" to listOf("ana ekran","ana ekrana dön","home"),"weather" to listOf("hava durumu","weather"),"speed" to listOf("hızım","hız","speed"),"radar" to listOf("radar","radar bilgisi"),"close" to listOf("launcher kapat","uygulamayı kapat","close launcher"))
        commands.entries.firstOrNull { (_,v)->v.any { norm(it)==q } }?.let { return CarCommand(it.key) }
        if(has("rota","navigasyon ","navigate to","go to"," götür"," git")) {
            val target=q.removePrefix("navigate to ").removePrefix("go to ").removePrefix("navigasyon ").removePrefix("rota ").removeSuffix(" rota olustur").removeSuffix(" gotur").removeSuffix(" git").trim()
            return CarCommand("route",target)
        }
        return CarCommand("unknown",q.removeSuffix(" ac").removePrefix("open ").trim())
    }
    fun help(lang:String):String=when(lang){
        "tr"->"Müziği aç • Sonraki şarkı • Duraklat • KRAL FM aç • Canlı TV aç • Eve git • İşe rota çiz • Hızım kaç • Hız sınırı ne • Yol bilgisi ver • Işık var mı • Gişe var mı • Trafik nasıl • Sesli uyarıları kapat • Ev adresi • CarPlay • Android Auto • Sesi kıs • Müziği aç, sonra eve rota çiz"
        "de"->"Radio öffnen • Nächster Sender • TV öffnen • Fahre nach Berlin • Tempolimit • Wetter • Verkehrssicherheit • Fahrzeuginformation • Telefonstandort • Einstellungen öffnen"
        "es"->"Abrir radio • Siguiente emisora • Abrir TV • Navegar a Madrid • Límite de velocidad • Clima • Seguridad vial • Información del vehículo • Ubicación del teléfono • Abrir ajustes"
        "ar"->"افتح الراديو • المحطة التالية • افتح التلفاز • اذهب إلى القاهرة • حد السرعة • حالة الطقس • سلامة الطريق • معلومات السيارة • موقع الهاتف • افتح الإعدادات"
        "ja"->"ラジオを開いて • 次の局 • テレビを開いて • 目的地 東京 • 制限速度 • 天気 • 道路安全 • 車両情報 • 電話の位置 • 設定を開いて"
        else->"Open radio • Radio BBC • Next station • Open TV • Navigate to London • Speed limit • Weather • Road safety • Vehicle information • Phone GPS • CarPlay • Android Auto • Volume up • Settings"
    }
}

object VoiceUi {
    private val words=mapOf(
        "listen" to listOf("Tekrar dinle","Listen again","Erneut hören","Escuchar de nuevo","استمع مجدداً","もう一度聞く"),
        "type" to listOf("Komut yazın","Type a command","Befehl eingeben","Escribe un comando","اكتب أمراً","コマンドを入力"),
        "run" to listOf("Uygula","Run","Ausführen","Ejecutar","تنفيذ","実行"),
        "commands" to listOf("Komutlar","Commands","Befehle","Comandos","الأوامر","コマンド"),
        "voice" to listOf("Sesli komut","Voice command","Sprachbefehl","Comando de voz","أمر صوتي","音声コマンド"),
        "help" to listOf("Nasıl yardımcı olabilirim?","How can I help?","Wie kann ich helfen?","¿Cómo puedo ayudar?","كيف أساعدك؟","何をしますか？"),
        "unknown" to listOf("Komut anlaşılmadı.","Command not recognized.","Befehl nicht erkannt.","Comando no reconocido.","لم أفهم الأمر.","コマンドを認識できません。"),
        "received" to listOf("Komut alındı.","Command received.","Befehl empfangen.","Comando recibido.","تم استلام الأمر.","コマンドを受信しました。"),
        "radio" to listOf("Radyo isteği alındı.","Radio request received.","Radio-Anfrage empfangen.","Solicitud de radio recibida.","تم استلام طلب الراديو.","ラジオの要求を受信しました。"),
        "route" to listOf("Rota aranıyor.","Searching for a route.","Route wird gesucht.","Buscando ruta.","جار البحث عن المسار.","ルートを検索します。")
    )
    fun word(lang:String,key:String):String=words[key]?.get(listOf("tr","en","de","es","ar","ja").indexOf(lang).let{if(it<0)1 else it}).orEmpty()
    fun acknowledge(lang:String,action:String)=word(lang,action).ifBlank{word(lang,"received")}
}
