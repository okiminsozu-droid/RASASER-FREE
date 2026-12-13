package com.rasaser.free.basirtv

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

object AppLanguage {
    val options = linkedMapOf("tr" to "🇹🇷 Türkçe", "en" to "🇬🇧 English", "de" to "🇩🇪 Deutsch", "es" to "🇪🇸 Español", "ja" to "🇯🇵 日本語", "ar" to "🇸🇦 العربية")
    var code by mutableStateOf("tr")
        private set
    fun load(context: Context) {
        code = context.getSharedPreferences("basir_settings",Context.MODE_PRIVATE)
            .getString("language",null)?.takeIf { it in options }
            ?: Locale.getDefault().language.takeIf { it in options } ?: "tr"
    }
    fun select(context: Context, value: String) {
        if(value !in options) return
        code=value
        context.getSharedPreferences("basir_settings",Context.MODE_PRIVATE).edit().putString("language",value).apply()
    }
    fun locale(): Locale = Locale.forLanguageTag(code)
    fun flagCode(): String = mapOf("tr" to "TR","en" to "GB","de" to "DE","es" to "ES","ja" to "JP","ar" to "SA")[code] ?: "TR"
    private val translations = mapOf(
        "Mobil veri ile önizleme" to listOf("Preview over mobile data","Vorschau über Mobilfunk","Vista previa con datos móviles","モバイルデータでプレビュー","معاينة عبر بيانات الهاتف"),
        "Ayarlar" to listOf("Settings", "Einstellungen", "Ajustes", "設定", "الإعدادات"),
        "Konular" to listOf("Categories", "Kategorien", "Categorías", "カテゴリ", "الفئات"),
        "Favoriler" to listOf("Favorites", "Favoriten", "Favoritos", "お気に入り", "المفضلة"),
        "Favori konular" to listOf("Favorite categories", "Lieblingskategorien", "Categorías favoritas", "お気に入りのカテゴリ", "الفئات المفضلة"),
        "Profil" to listOf("Profile", "Profil", "Perfil", "プロフィール", "الملف الشخصي"),
        "Canlı" to listOf("Live", "Live", "En directo", "ライブ", "مباشر"),
        "Canlı önizleme" to listOf("Live preview", "Live-Vorschau", "Vista previa en directo", "ライブプレビュー", "معاينة مباشرة"),
        "Yayın açılamadı" to listOf("Stream unavailable", "Stream nicht verfügbar", "Emisión no disponible", "配信を開けません", "البث غير متاح"),
        "Kanal dili" to listOf("Channel language", "Sendersprache", "Idioma del canal", "チャンネル言語", "لغة القناة"),
        "Tüm diller" to listOf("All languages", "Alle Sprachen", "Todos los idiomas", "すべての言語", "كل اللغات"),

        "Yenile" to listOf("Refresh", "Aktualisieren", "Actualizar", "更新", "تحديث"),
        "Küçült" to listOf("Exit full screen", "Vollbild verlassen", "Salir de pantalla completa", "全画面解除", "خروج من ملء الشاشة"),
        "Tam ekran" to listOf("Full screen", "Vollbild", "Pantalla completa", "全画面", "ملء الشاشة"),
        "Oynatıcı" to listOf("Player", "Player", "Reproductor", "プレーヤー", "المشغل"),
        "TV'ye aktar" to listOf("Cast to TV", "An TV senden", "Enviar al TV", "テレビにキャスト", "البث إلى التلفاز"),
        "Yayın seçin" to listOf("Choose a stream", "Sender wählen", "Selecciona una emisión", "配信を選択", "اختر بثًا"),
        "Yayın akışı" to listOf("TV guide", "Programm", "Guía TV", "番組表", "دليل البرامج"),
        "Son kanal" to listOf("Last channel", "Letzter Sender", "Último canal", "最後のチャンネル", "آخر قناة"),
        "Otomatik" to listOf("Auto", "Automatisch", "Automático", "自動", "تلقائي"),
        "sınır" to listOf("limit", "Limit", "límite", "上限", "حد"),
        "Kanal, ülke, kategori veya program ara" to listOf("Search channel, country, category or programme", "Sender, Land, Kategorie oder Sendung suchen", "Buscar canal, país, categoría o programa", "チャンネル・国・ジャンル・番組を検索", "ابحث عن قناة أو بلد أو فئة أو برنامج"),
        "Ülke favorisi" to listOf("Country favorite", "Landfavorit", "País favorito", "国のお気に入り", "بلد مفضل"),
        "Kanal favorisi" to listOf("Channel favorite", "Senderfavorit", "Canal favorito", "チャンネルのお気に入り", "قناة مفضلة"),
        "Canlı TV" to listOf("Live TV", "Live-TV", "TV en directo", "ライブTV", "تلفاز مباشر"),
        "Favori kanallar" to listOf("Favorite channels", "Lieblingssender", "Canales favoritos", "お気に入りチャンネル", "القنوات المفضلة"),
        "Favori ülkeler" to listOf("Favorite countries", "Lieblingsländer", "Países favoritos", "お気に入りの国", "البلدان المفضلة"),
        "Tümü" to listOf("All", "Alle", "Todos", "すべて", "الكل"),
        "HD kaynak önceliği" to listOf("HD sources only", "Nur HD-Quellen", "Solo fuentes HD", "HDソースのみ", "مصادر HD فقط"),
        "kanal" to listOf("channels", "Sender", "canales", "チャンネル", "قناة"),
        "Bu seçimde kanal bulunamadı." to listOf("No matching channels.", "Keine passenden Sender.", "No hay canales coincidentes.", "該当するチャンネルがありません。", "لا توجد قنوات مطابقة."),
        "Son denemede görüntü alındı" to listOf("Video received on last attempt", "Letzter Versuch mit Bild", "Vídeo recibido en el último intento", "前回の試行で映像を受信", "تم استقبال الفيديو في المحاولة الأخيرة"),
        "Son denemede yayın açılamadı" to listOf("Last playback attempt failed", "Letzter Versuch fehlgeschlagen", "Falló el último intento", "前回の再生に失敗", "فشلت محاولة التشغيل الأخيرة"),
        "Henüz doğrulanmadı" to listOf("Not yet verified", "Noch nicht geprüft", "Aún sin verificar", "未確認", "لم يتم التحقق بعد"),
        "Kaynak yok" to listOf("No source", "Keine Quelle", "Sin fuente", "ソースなし", "لا يوجد مصدر"),
        "Kaynak mevcut" to listOf("Source available", "Quelle vorhanden", "Fuente disponible", "ソースあり", "المصدر متاح"),
        "Şimdi" to listOf("Now", "Jetzt", "Ahora", "現在", "الآن"),
        "Sonra" to listOf("Next", "Danach", "Después", "次", "التالي"),
        "Kaynak bilgisi" to listOf("Source info", "Quelleninfo", "Información de fuente", "ソース情報", "معلومات المصدر"),
        "Yayın akışı (EPG)" to listOf("TV guide (EPG)", "Programm (EPG)", "Guía TV (EPG)", "番組表 (EPG)", "دليل البرامج (EPG)"),
        "Yetkili XMLTV veya XMLTV.GZ dosyanızı yükleyin. Kanal kimliği eşleşen gerçek programlar gösterilir." to listOf("Import an authorized XMLTV or XMLTV.GZ file. Programmes appear when channel IDs match.", "Autorisierte XMLTV- oder XMLTV.GZ-Datei importieren. Sendungen mit passender Sender-ID werden angezeigt.", "Importa un archivo XMLTV o XMLTV.GZ autorizado. Se muestran programas con ID de canal coincidente.", "許可されたXMLTV/XMLTV.GZファイルを読み込むと、IDが一致する番組が表示されます。", "استورد ملف XMLTV أو XMLTV.GZ مصرحًا به. تظهر البرامج المطابقة لمعرف القناة."),
        "XMLTV dosyası yükle" to listOf("Import XMLTV", "XMLTV importieren", "Importar XMLTV", "XMLTVを読み込む", "استيراد XMLTV"),
        "Önce kanal seçin" to listOf("Choose a channel first", "Zuerst Sender wählen", "Elige primero un canal", "先にチャンネルを選択", "اختر قناة أولًا"),
        "Bu kanal için güncel program bilgisi bulunamadı." to listOf("No current programme data for this channel.", "Keine aktuellen Programmdaten.", "Sin datos actuales del programa.", "このチャンネルの番組情報がありません。", "لا تتوفر معلومات البرامج الحالية لهذه القناة."),
        "Kapat" to listOf("Close", "Schließen", "Cerrar", "閉じる", "إغلاق"),
        "Oynatıcı ayarları" to listOf("Player settings", "Player-Einstellungen", "Ajustes del reproductor", "プレーヤー設定", "إعدادات المشغل"),
        "Ses" to listOf("Volume", "Lautstärke", "Volumen", "音量", "الصوت"),
        "Parlaklık" to listOf("Brightness", "Helligkeit", "Brillo", "明るさ", "السطوع"),
        "Ekran oranı" to listOf("Aspect ratio", "Seitenverhältnis", "Relación de aspecto", "画面比率", "نسبة العرض"),
        "Sığdır" to listOf("Fit", "Einpassen", "Ajustar", "フィット", "ملاءمة"),
        "Doldur" to listOf("Fill", "Füllen", "Rellenar", "全体表示", "ملء"),
        "Yakınlaştır" to listOf("Zoom", "Zoom", "Zoom", "ズーム", "تكبير"),
        "Ses dili tercihi" to listOf("Audio language", "Audiosprache", "Idioma de audio", "音声言語", "لغة الصوت"),
        "Altyazı tercihi" to listOf("Subtitle language", "Untertitelsprache", "Idioma de subtítulos", "字幕言語", "لغة الترجمة"),
        "Kapalı" to listOf("Off", "Aus", "Desactivado", "オフ", "إيقاف"),
        "Oto" to listOf("Auto", "Auto", "Auto", "自動", "تلقائي"),
        "Dil ve altyazı yalnızca yayında varsa uygulanır." to listOf("Audio and subtitles depend on the stream.", "Audio und Untertitel sind vom Stream abhängig.", "El audio y los subtítulos dependen de la emisión.", "音声と字幕は配信に依存します。", "يعتمد الصوت والترجمة على البث."),
        "Televizyona aktar" to listOf("Cast to television", "An Fernseher senden", "Enviar al televisor", "テレビへキャスト", "البث إلى التلفاز"),
        "Önce üstteki Cast simgesinden cihazı seçin. Yayın adresi seçilen televizyona gönderilir." to listOf("Select a device using the Cast icon above. The stream URL is sent to that television.", "Gerät über das Cast-Symbol auswählen. Die Stream-URL wird an den Fernseher gesendet.", "Selecciona un dispositivo con el icono Cast. La URL se enviará al televisor.", "上のキャストアイコンで機器を選択すると、配信URLがテレビに送られます。", "اختر جهازًا من أيقونة Cast أعلاه لإرسال عنوان البث إلى التلفاز."),
        "Önce yayın açın" to listOf("Start playback first", "Zuerst Wiedergabe starten", "Inicia primero la reproducción", "先に再生を開始", "ابدأ التشغيل أولًا"),
        "Seçili yayını gönder" to listOf("Send selected stream", "Ausgewählten Stream senden", "Enviar emisión seleccionada", "選択した配信を送信", "إرسال البث المحدد"),
        "Sistem ekran yansıtma ayarları" to listOf("System screen casting settings", "System-Bildschirmübertragung", "Ajustes de duplicación de pantalla", "画面ミラーリング設定", "إعدادات عرض الشاشة"),
        "Sistem ekran yansıtma ayarı bulunamadı" to listOf("Screen casting settings unavailable", "Bildschirmübertragung nicht verfügbar", "Duplicación de pantalla no disponible", "画面ミラーリング設定がありません", "إعدادات عرض الشاشة غير متاحة"),
        "Ülkeler" to listOf("Countries", "Länder", "Países", "国・地域", "البلدان"),
        "Ülke ara" to listOf("Search countries", "Länder suchen", "Buscar países", "国を検索", "ابحث عن بلد"),
        "Sadece favoriler" to listOf("Favorites only", "Nur Favoriten", "Solo favoritos", "お気に入りのみ", "المفضلة فقط"),
        "🌍 Tüm ülkeler" to listOf("🌍 All countries", "🌍 Alle Länder", "🌍 Todos los países", "🌍 すべての国", "🌍 كل البلدان"),
        "Dizin bilgisi yayın izni veya çalışırlık garantisi değildir. Yalnızca izleme yetkiniz olan kaynağı açın." to listOf("Directory metadata does not guarantee rights or availability. Open only sources you are authorized to view.", "Verzeichnisdaten garantieren weder Rechte noch Verfügbarkeit. Nur berechtigte Quellen öffnen.", "El directorio no garantiza derechos ni disponibilidad. Abre solo fuentes autorizadas.", "一覧は配信権や利用可能性を保証しません。視聴権のあるソースのみ開いてください。", "لا يضمن الدليل حقوق البث أو توفره. افتح فقط المصادر المصرح لك بمشاهدتها."),
        "Uygun HTTPS adresi bulunamadı. Yetkili adresi URL bölümünden ekleyebilirsiniz." to listOf("No suitable HTTPS source. Add an authorized URL manually.", "Keine passende HTTPS-Quelle. Autorisierte URL manuell hinzufügen.", "No hay fuente HTTPS adecuada. Añade una URL autorizada.", "有効なHTTPSソースがありません。許可されたURLを追加してください。", "لا يوجد مصدر HTTPS مناسب. أضف عنوانًا مصرحًا به."),
        "Kalite bilinmiyor" to listOf("Unknown quality", "Qualität unbekannt", "Calidad desconocida", "画質不明", "الجودة غير معروفة"),
        "Ana kaynak" to listOf("Main source", "Hauptquelle", "Fuente principal", "メインソース", "المصدر الرئيسي"),
        "Yetkili yayını izle" to listOf("Watch authorized stream", "Autorisierte Wiedergabe", "Ver emisión autorizada", "許可された配信を視聴", "شاهد البث المصرح به"),
        "Vazgeç" to listOf("Cancel", "Abbrechen", "Cancelar", "キャンセル", "إلغاء"),
        "Yetkili yayın adresi" to listOf("Authorized stream URL", "Autorisierte Stream-URL", "URL de emisión autorizada", "許可された配信URL", "عنوان البث المصرح به"),
        "HTTPS yayın adresi" to listOf("HTTPS stream URL", "HTTPS-Stream-URL", "URL HTTPS de emisión", "HTTPS配信URL", "عنوان بث HTTPS"),
        "Yetkili yedek adres" to listOf("Authorized backup URL", "Autorisierte Ersatz-URL", "URL de respaldo autorizada", "許可された予備URL", "عنوان احتياطي مصرح به"),
        "Oynat" to listOf("Play", "Abspielen", "Reproducir", "再生", "تشغيل"),
        "ekle" to listOf("add", "hinzufügen", "añadir", "追加", "إضافة"),
        "kaldır" to listOf("remove", "entfernen", "eliminar", "削除", "إزالة"),
        "Yayın akışı içe aktarıldı" to listOf("Guide imported", "Programm importiert", "Guía importada", "番組表を読み込みました", "تم استيراد دليل البرامج"),
        "XMLTV dosyası okunamadı; önceki kayıt korundu" to listOf("XMLTV could not be read; previous data retained", "XMLTV nicht lesbar; alte Daten bleiben erhalten", "No se pudo leer XMLTV; se conservan los datos anteriores", "XMLTVを読めません。以前のデータを保持しました。", "تعذر قراءة XMLTV؛ تم الاحتفاظ بالبيانات السابقة"),
        "Son kaydedilen kanal listesi gösteriliyor." to listOf("Showing the last saved channel list.", "Letzte gespeicherte Senderliste wird angezeigt.", "Mostrando la última lista guardada.", "最後に保存したチャンネル一覧を表示中。", "يتم عرض قائمة القنوات المحفوظة."),
        "Kanal listesi alınamadı. İnterneti kontrol edip yenileyin." to listOf("Could not load channels. Check internet and refresh.", "Senderliste nicht verfügbar. Internet prüfen und aktualisieren.", "No se pudo cargar la lista. Comprueba internet y actualiza.", "一覧を取得できません。接続を確認して更新してください。", "تعذر تحميل القنوات. تحقق من الإنترنت وحدّث القائمة."),
        "Küçük ekran desteklenmiyor veya yayın seçilmedi" to listOf("PiP unavailable or no stream selected", "PiP nicht verfügbar oder kein Stream gewählt", "PiP no disponible o sin emisión seleccionada", "PiP未対応または配信未選択", "وضع الصورة داخل الصورة غير متاح أو لم يتم اختيار بث"),
        "İnternet bağlantısı bekleniyor" to listOf("Waiting for internet", "Warte auf Internet", "Esperando conexión", "接続を待機中", "في انتظار اتصال الإنترنت"),
        "Bağlantı bekleme süresi doldu" to listOf("Connection timed out", "Verbindungstimeout", "Tiempo de conexión agotado", "接続タイムアウト", "انتهت مهلة الاتصال"),
        "Yayın ilerlemiyor" to listOf("Stream stalled", "Stream stockt", "Emisión bloqueada", "配信が停止しています", "البث متوقف"),
        "Yayın yanıt vermiyor" to listOf("Stream not responding", "Stream antwortet nicht", "La emisión no responde", "配信が応答しません", "البث لا يستجيب"),
        "Yayın yükleniyor…" to listOf("Buffering…", "Puffern…", "Cargando…", "バッファリング中…", "جارٍ التحميل…"),
        "Yayın hazır" to listOf("Stream ready", "Stream bereit", "Emisión lista", "配信準備完了", "البث جاهز"),
        "Yayın sona erdi" to listOf("Stream ended", "Stream beendet", "Emisión finalizada", "配信終了", "انتهى البث"),
        "Oynatılıyor" to listOf("Playing", "Wiedergabe", "Reproduciendo", "再生中", "قيد التشغيل"),
        "Yayın hatası" to listOf("Playback error", "Wiedergabefehler", "Error de reproducción", "再生エラー", "خطأ في التشغيل"),
        "Geçerli HTTPS yayın adresi gerekli" to listOf("Valid HTTPS stream URL required", "Gültige HTTPS-Stream-URL nötig", "Se requiere una URL HTTPS válida", "有効なHTTPS配信URLが必要", "يلزم عنوان بث HTTPS صالح"),
        "Bağlanıyor…" to listOf("Connecting…", "Verbinden…", "Conectando…", "接続中…", "جارٍ الاتصال…"),
        "yeniden oynatmayı deneyin" to listOf("try playback again", "erneut abspielen", "intenta reproducir de nuevo", "再生をやり直してください", "حاول التشغيل مرة أخرى"),
        "yeniden bağlanılıyor" to listOf("reconnecting", "verbinde erneut", "reconectando", "再接続中", "جارٍ إعادة الاتصال"),
        "Yayın durduruldu" to listOf("Playback stopped", "Wiedergabe gestoppt", "Reproducción detenida", "再生停止", "تم إيقاف التشغيل"),
        "Geçerli yayın seçin" to listOf("Select a valid stream", "Gültigen Stream wählen", "Selecciona una emisión válida", "有効な配信を選択", "اختر بثًا صالحًا"),
        "Önce Cast simgesinden televizyonu seçin" to listOf("Choose your TV with the Cast icon first", "Zuerst TV über Cast auswählen", "Elige primero el televisor con Cast", "先にキャストアイコンでテレビを選択", "اختر التلفاز من أيقونة Cast أولًا"),
        "Bu adresin Cast medya türü belirlenemedi" to listOf("Unknown Cast media type", "Cast-Medientyp unbekannt", "Tipo de medio Cast desconocido", "キャスト形式不明", "نوع وسائط Cast غير معروف"),
        "Yayın TV'ye gönderildi" to listOf("Stream sent to TV", "Stream an TV gesendet", "Emisión enviada al TV", "テレビに配信を送信しました", "تم إرسال البث إلى التلفاز"),
        "TV yayını kabul etmedi" to listOf("TV rejected the stream", "TV hat Stream abgelehnt", "El TV rechazó la emisión", "テレビが配信を拒否しました", "رفض التلفاز البث"),
        "Cast bu cihazda kullanılamıyor" to listOf("Cast unavailable on this device", "Cast auf diesem Gerät nicht verfügbar", "Cast no disponible en este dispositivo", "この端末でキャスト不可", "Cast غير متاح على هذا الجهاز"),
        "Genel" to listOf("General", "Allgemein", "General", "総合", "عام"),
        "Haber" to listOf("News", "Nachrichten", "Noticias", "ニュース", "أخبار"),
        "Spor" to listOf("Sports", "Sport", "Deportes", "スポーツ", "رياضة"),
        "Müzik" to listOf("Music", "Musik", "Música", "音楽", "موسيقى"),
        "Sinema" to listOf("Movies", "Filme", "Cine", "映画", "أفلام"),
        "Dizi" to listOf("Series", "Serien", "Series", "ドラマ", "مسلسلات"),
        "Belgesel" to listOf("Documentary", "Dokumentation", "Documentales", "ドキュメンタリー", "وثائقي"),
        "Çocuk" to listOf("Kids", "Kinder", "Infantil", "子ども", "أطفال"),
        "Eğitim" to listOf("Education", "Bildung", "Educación", "教育", "تعليم"),
        "Dini" to listOf("Religion", "Religion", "Religión", "宗教", "ديني"),
        "Kültür" to listOf("Culture", "Kultur", "Cultura", "文化", "ثقافة"),
        "Eğlence" to listOf("Entertainment", "Unterhaltung", "Entretenimiento", "娯楽", "ترفيه"),
        "Yaşam" to listOf("Lifestyle", "Lifestyle", "Estilo de vida", "ライフスタイル", "نمط الحياة"),
        "Bilim" to listOf("Science", "Wissenschaft", "Ciencia", "科学", "علوم"),
        "Ekonomi" to listOf("Business", "Wirtschaft", "Economía", "経済", "اقتصاد"),
        "Hava durumu" to listOf("Weather", "Wetter", "El tiempo", "天気", "الطقس"),
        "Diğer" to listOf("Other", "Sonstige", "Otros", "その他", "أخرى"),
        "Dil" to listOf("Language", "Sprache", "Idioma", "言語", "اللغة"),
        "Gizlilik" to listOf("Privacy", "Datenschutz", "Privacidad", "プライバシー", "الخصوصية"),
        "Favoriler ve son kanal cihazda saklanır. Yayın ve logo sunucuları ile katalog sağlayıcısı bağlantı bilgilerini kendi kurallarına göre işleyebilir. Cast kullanıldığında yayın adresi seçilen cihaza gönderilir." to listOf("Favorites and last channel stay on this device. Stream, logo and catalog providers may process connection data under their own policies. Cast sends the stream URL to the selected device.", "Favoriten und letzter Sender bleiben lokal. Stream-, Logo- und Kataloganbieter können Verbindungsdaten verarbeiten. Cast sendet die Stream-URL an das gewählte Gerät.", "Los favoritos y el último canal se guardan localmente. Los proveedores pueden procesar datos de conexión. Cast envía la URL al dispositivo seleccionado.", "お気に入りと最後のチャンネルは端末に保存されます。配信・ロゴ・一覧の提供元は接続情報を処理する場合があります。キャストは選択端末にURLを送信します。", "تُحفظ المفضلة وآخر قناة على الجهاز. قد يعالج مزودو البث والشعارات والدليل بيانات الاتصال. يرسل Cast عنوان البث إلى الجهاز المحدد.")
    )
    fun text(key: String): String {
        val index=options.keys.indexOf(code)-1
        if(index<0) return key
        translations[key]?.getOrNull(index)?.let { return it }
        if(key.contains(" — ")) return key.split(" — ").joinToString(" — ") { text(it) }
        if(key.startsWith("Yayın hatası: ")) return text("Yayın hatası")+key.substring("Yayın hatası".length)
        return key
    }
}
fun L(key: String): String = AppLanguage.text(key)
