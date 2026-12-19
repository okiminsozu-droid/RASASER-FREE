package com.rasaser.launcher

object PremiumUiRules {
    /** A two-row landscape grid reserves room for GPS/NET status and spacing. */
    fun landscapeTileDp(bodyDp:Float):Float =
        if(bodyDp.isFinite()) ((bodyDp-38f)/2f).coerceIn(80f,120f) else 96f

    fun label(lang:String,key:String):String {
        val i=when(lang){"tr"->0;"de"->2;"es"->3;"ar"->4;"ja"->5;else->1}
        return when(key) {
            "limit"->listOf("Hız sınırı","Speed limit","Tempolimit","Límite de velocidad","حد السرعة","速度制限")
            "radarMissing"->listOf("Kamera bilgisi mevcut değil","Camera data unavailable","Keine Kameradaten","Datos de cámaras no disponibles","بيانات الكاميرات غير متاحة","カメラ情報なし")
            "radarNear"->listOf("Yakında haritada kamera kaydı var","Nearby mapped camera record","Kartierter Kameraeintrag in der Nähe","Registro de cámara cercano","سجل كاميرا قريب على الخريطة","近くに地図上のカメラ記録あり")
            "radarNearNone"->listOf("Yakın kamera kaydı bulunamadı","No nearby camera record found","Kein naher Kameraeintrag","No hay registros de cámaras cercanas","لا يوجد سجل لكاميرا قريبة","近くのカメラ記録なし")
            "radarNote"->listOf("Harita kayıtları canlı radar kontrolü değildir.","Map records are not live radar detection.","Karteneinträge sind keine Live-Radarerkennung.","Los registros del mapa no son detección en vivo.","سجلات الخرائط ليست رصدًا مباشرًا للرادار.","地図記録はリアルタイム検知ではありません。")
            "standalone"->listOf("Bağımsız Android","Standalone Android","Eigenständiges Android","Android independiente","أندرويد مستقل","独立 Android")
            "connections"->listOf("Telefon bağlantıları","Phone connections","Telefonverbindungen","Conexiones del teléfono","اتصالات الهاتف","端末接続")
            "phoneLocation"->listOf("Telefon konumu","Phone location","Telefonstandort","Ubicación del teléfono","موقع الهاتف","スマートフォンの位置情報")
            "shareScreen"->listOf("Ekran paylaşımı","Screen sharing","Bildschirmfreigabe","Compartir pantalla","مشاركة الشاشة","画面共有")
            "vehicle"->listOf("Araç Bilgisi","Vehicle information","Fahrzeuginformation","Información del vehículo","معلومات السيارة","車両情報")
            "obd"->listOf("OBD / TPMS verisi mevcut değil","No OBD / TPMS data","Keine OBD- / TPMS-Daten","Sin datos OBD / TPMS","بيانات OBD / TPMS غير متاحة","OBD / TPMS データなし")
            "premium"->listOf("Premium ana ekran etkin","Premium home active","Premium-Startseite aktiv","Inicio premium activo","الواجهة المميزة نشطة","プレミアムホーム有効")
            else->listOf("RaSaSeR","RaSaSeR","RaSaSeR","RaSaSeR","RaSaSeR","RaSaSeR")
        }[i]
    }
}
