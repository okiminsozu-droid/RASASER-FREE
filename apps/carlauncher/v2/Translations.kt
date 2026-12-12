package com.rasaser.launcher

/**
 * Complete interface labels for the five existing flag buttons.
 * App/brand names and external service names stay unchanged.
 */
private val translations: Map<String, Map<String, String>> = mapOf(
    "tr" to mapOf(
        "home" to "Ana Ekran", "route" to "Harita & Rota", "music" to "Müzik",
        "phone" to "Telefon", "apps" to "Uygulamalar", "settings" to "Ayarlar",
        "search" to "Nereye gitmek istersiniz?", "shortcuts" to "KISAYOLLAR",
        "maps" to "Haritalar", "addapp" to "Uygulama Ekle",
        "radar" to "RADAR BİLGİSİ", "inactive" to "Veri Bekleniyor",
        "source" to "© OpenStreetMap • doğrulanmış radar verisi gerekli",
        "gpsspeed" to "GPS HIZ", "navi" to "Navigasyon", "radio" to "Online Radyo",
        "video" to "Video", "tv" to "Canlı TV", "files" to "Dosyalar",
        "camera" to "Kamera", "rec" to "Ses Kayıt", "cast" to "Ekran Yansıt",
        "bt" to "Bluetooth", "car" to "Araç Bilgisi", "obd" to "OBD",
        "themes" to "Temalar", "widget" to "Widget", "close" to "Kapat",
        "notfound" to "Adres bulunamadı", "soon" to "Bu modül yakında eklenecek",
        "error" to "Bağlantı hatası", "me" to "Konumum", "playstore" to "Play Store",
        "selectChannel" to "Kanal seçin", "tvUnavailable" to "Kanal listesine ulaşılamıyor",
        "streamError" to "Yayın açılamadı", "tvParked" to "TV yalnızca park hâlindeyken izlenebilir",
        "noStations" to "Radyo bulunamadı", "loading" to "Yükleniyor...",
        "save" to "Kaydet", "remove" to "Kısayolu kaldır", "uninstall" to "Uygulamayı kaldır",
        "cancel" to "İptal", "widgetChoose" to "Widget seçin", "noWidget" to "Widget bulunamadı",
        "driving" to "Sürüş Modu", "gpsMissing" to "GPS bekleniyor",
        "radarDistance" to "Yakında hız kamerası", "country" to "Ülkeler",
        "addShortcut" to "+ Uygulama", "chooseApp" to "Uygulama seç"
    ),
    "en" to mapOf(
        "home" to "Home", "route" to "Map & Route", "music" to "Music",
        "phone" to "Phone", "apps" to "Apps", "settings" to "Settings",
        "search" to "Where to?", "shortcuts" to "SHORTCUTS",
        "maps" to "Maps", "addapp" to "Add App",
        "radar" to "SPEED CAMERA", "inactive" to "Awaiting Data",
        "source" to "© OpenStreetMap • verified camera data required",
        "gpsspeed" to "GPS SPEED", "navi" to "Navigation", "radio" to "Online Radio",
        "video" to "Video", "tv" to "Live TV", "files" to "Files",
        "camera" to "Camera", "rec" to "Recorder", "cast" to "Cast",
        "bt" to "Bluetooth", "car" to "Vehicle", "obd" to "OBD",
        "themes" to "Themes", "widget" to "Widgets", "close" to "Close",
        "notfound" to "Address not found", "soon" to "Coming soon",
        "error" to "Connection error", "me" to "My Location", "playstore" to "Play Store",
        "selectChannel" to "Select channel", "tvUnavailable" to "Channel list unavailable",
        "streamError" to "Unable to play stream", "tvParked" to "TV is only available while parked",
        "noStations" to "No stations found", "loading" to "Loading...",
        "save" to "Save", "remove" to "Remove shortcut", "uninstall" to "Uninstall app",
        "cancel" to "Cancel", "widgetChoose" to "Choose a widget", "noWidget" to "No widgets found",
        "driving" to "Driving Mode", "gpsMissing" to "Waiting for GPS",
        "radarDistance" to "Nearby speed camera", "country" to "Countries",
        "addShortcut" to "+ App", "chooseApp" to "Choose app"
    ),
    "de" to mapOf(
        "home" to "Startseite", "route" to "Karte & Route", "music" to "Musik",
        "phone" to "Telefon", "apps" to "Apps", "settings" to "Einstellungen",
        "search" to "Wohin möchten Sie fahren?", "shortcuts" to "KURZWAHL",
        "maps" to "Karten", "addapp" to "App hinzufügen",
        "radar" to "BLITZERINFO", "inactive" to "Warte auf Daten",
        "source" to "© OpenStreetMap • geprüfte Blitzerdaten nötig",
        "gpsspeed" to "GPS-TEMPO", "navi" to "Navigation", "radio" to "Online-Radio",
        "video" to "Video", "tv" to "Live-TV", "files" to "Dateien",
        "camera" to "Kamera", "rec" to "Aufnahme", "cast" to "Bildschirm übertragen",
        "bt" to "Bluetooth", "car" to "Fahrzeug", "obd" to "OBD",
        "themes" to "Designs", "widget" to "Widgets", "close" to "Schließen",
        "notfound" to "Adresse nicht gefunden", "soon" to "Demnächst verfügbar",
        "error" to "Verbindungsfehler", "me" to "Mein Standort", "playstore" to "Play Store",
        "selectChannel" to "Sender auswählen", "tvUnavailable" to "Keine Senderliste",
        "streamError" to "Stream kann nicht abgespielt werden", "tvParked" to "TV nur bei geparktem Fahrzeug",
        "noStations" to "Keine Radiosender", "loading" to "Wird geladen...",
        "save" to "Speichern", "remove" to "Verknüpfung entfernen", "uninstall" to "App deinstallieren",
        "cancel" to "Abbrechen", "widgetChoose" to "Widget auswählen", "noWidget" to "Keine Widgets",
        "driving" to "Fahrmodus", "gpsMissing" to "Warte auf GPS",
        "radarDistance" to "Blitzer in der Nähe", "country" to "Länder",
        "addShortcut" to "+ App", "chooseApp" to "App auswählen"
    ),
    "es" to mapOf(
        "home" to "Inicio", "route" to "Mapa y ruta", "music" to "Música",
        "phone" to "Teléfono", "apps" to "Aplicaciones", "settings" to "Ajustes",
        "search" to "¿Adónde quieres ir?", "shortcuts" to "ACCESOS DIRECTOS",
        "maps" to "Mapas", "addapp" to "Añadir aplicación",
        "radar" to "RADARES", "inactive" to "Esperando datos",
        "source" to "© OpenStreetMap • se requieren radares verificados",
        "gpsspeed" to "VELOCIDAD GPS", "navi" to "Navegación", "radio" to "Radio en línea",
        "video" to "Vídeo", "tv" to "TV en directo", "files" to "Archivos",
        "camera" to "Cámara", "rec" to "Grabadora", "cast" to "Transmitir pantalla",
        "bt" to "Bluetooth", "car" to "Vehículo", "obd" to "OBD",
        "themes" to "Temas", "widget" to "Widgets", "close" to "Cerrar",
        "notfound" to "Dirección no encontrada", "soon" to "Próximamente",
        "error" to "Error de conexión", "me" to "Mi ubicación", "playstore" to "Play Store",
        "selectChannel" to "Elegir canal", "tvUnavailable" to "Lista de canales no disponible",
        "streamError" to "Error al reproducir", "tvParked" to "TV solo con vehículo estacionado",
        "noStations" to "No hay emisoras", "loading" to "Cargando...",
        "save" to "Guardar", "remove" to "Quitar acceso directo", "uninstall" to "Desinstalar aplicación",
        "cancel" to "Cancelar", "widgetChoose" to "Elegir widget", "noWidget" to "Sin widgets",
        "driving" to "Modo conducción", "gpsMissing" to "Esperando GPS",
        "radarDistance" to "Radar cercano", "country" to "Países",
        "addShortcut" to "+ Aplicación", "chooseApp" to "Elegir aplicación"
    ),
    "ar" to mapOf(
        "home" to "الرئيسية", "route" to "الخريطة والمسار", "music" to "الموسيقى", "phone" to "الهاتف", "apps" to "التطبيقات", "settings" to "الإعدادات", "search" to "إلى أين؟", "shortcuts" to "الاختصارات", "maps" to "الخرائط", "addapp" to "إضافة تطبيق", "radar" to "كاميرات السرعة", "inactive" to "بانتظار البيانات", "source" to "© OpenStreetMap", "gpsspeed" to "سرعة GPS", "navi" to "الملاحة", "radio" to "راديو الإنترنت", "video" to "الفيديو", "tv" to "البث المباشر", "files" to "الملفات", "camera" to "الكاميرا", "rec" to "التسجيل", "cast" to "عرض الشاشة", "bt" to "بلوتوث", "car" to "معلومات السيارة", "obd" to "OBD", "themes" to "السمات", "widget" to "الأدوات", "close" to "إغلاق", "notfound" to "العنوان غير موجود", "soon" to "قريباً", "error" to "خطأ في الاتصال", "me" to "موقعي", "playstore" to "Play Store", "selectChannel" to "اختر قناة", "tvUnavailable" to "القنوات غير متاحة", "streamError" to "تعذر تشغيل البث", "tvParked" to "التلفاز متاح عند التوقف فقط", "noStations" to "لا توجد محطات", "loading" to "جار التحميل", "save" to "حفظ", "remove" to "إزالة الاختصار", "uninstall" to "إلغاء تثبيت التطبيق", "cancel" to "إلغاء", "widgetChoose" to "اختر أداة", "noWidget" to "لا توجد أدوات", "driving" to "وضع القيادة", "gpsMissing" to "بانتظار GPS", "radarDistance" to "كاميرا سرعة قريبة", "country" to "البلدان", "addShortcut" to "+ تطبيق", "chooseApp" to "اختر تطبيقاً"
    ),
    "ja" to mapOf(
        "home" to "ホーム", "route" to "地図とルート", "music" to "音楽",
        "phone" to "電話", "apps" to "アプリ", "settings" to "設定",
        "search" to "目的地はどこですか？", "shortcuts" to "ショートカット",
        "maps" to "地図", "addapp" to "アプリを追加",
        "radar" to "速度カメラ情報", "inactive" to "データ待機中",
        "source" to "© OpenStreetMap • 確認済みカメラデータが必要",
        "gpsspeed" to "GPS速度", "navi" to "ナビ", "radio" to "ネットラジオ",
        "video" to "動画", "tv" to "ライブTV", "files" to "ファイル",
        "camera" to "カメラ", "rec" to "録音", "cast" to "画面共有",
        "bt" to "Bluetooth", "car" to "車両", "obd" to "OBD",
        "themes" to "テーマ", "widget" to "ウィジェット", "close" to "閉じる",
        "notfound" to "住所が見つかりません", "soon" to "準備中",
        "error" to "接続エラー", "me" to "現在地", "playstore" to "Play Store",
        "selectChannel" to "チャンネルを選択", "tvUnavailable" to "チャンネル一覧を取得できません",
        "streamError" to "再生できません", "tvParked" to "テレビは駐車中のみ視聴可能",
        "noStations" to "ラジオ局がありません", "loading" to "読み込み中...",
        "save" to "保存", "remove" to "ショートカットを削除", "uninstall" to "アプリをアンインストール",
        "cancel" to "キャンセル", "widgetChoose" to "ウィジェットを選択", "noWidget" to "ウィジェットなし",
        "driving" to "運転モード", "gpsMissing" to "GPS待機中",
        "radarDistance" to "付近に速度カメラ", "country" to "国",
        "addShortcut" to "+ アプリ", "chooseApp" to "アプリを選択"
    )
)

fun uiText(lang: String, key: String): String =
    translations[lang]?.get(key) ?: translations["en"]?.get(key) ?: key

/** Five-language weather conditions used by the existing weather card. */
fun weatherText(code: Int, lang: String): String {
    val kind = when (code) {
        0 -> 0
        1, 2 -> 1
        3 -> 2
        in 45..48 -> 3
        in 51..67, in 80..82 -> 4
        in 71..77 -> 5
        in 95..99 -> 6
        else -> 7
    }
    val words = mapOf(
        "tr" to listOf("Açık", "Parçalı Bulutlu", "Kapalı", "Sisli", "Yağmurlu", "Karlı", "Fırtına", "Bilinmiyor"),
        "en" to listOf("Clear", "Partly Cloudy", "Overcast", "Fog", "Rain", "Snow", "Storm", "Unknown"),
        "de" to listOf("Klar", "Teilweise bewölkt", "Bedeckt", "Nebel", "Regen", "Schnee", "Gewitter", "Unbekannt"),
        "es" to listOf("Despejado", "Parcialmente nublado", "Cubierto", "Niebla", "Lluvia", "Nieve", "Tormenta", "Desconocido"),
        "ar" to listOf("صحو", "غائم جزئياً", "غائم", "ضباب", "مطر", "ثلج", "عاصفة", "غير معروف"),
        "ja" to listOf("晴れ", "晴れ時々曇り", "曇り", "霧", "雨", "雪", "嵐", "不明")
    )
    return (words[lang] ?: words.getValue("en"))[kind]
}
