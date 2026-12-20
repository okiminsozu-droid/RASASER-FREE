package com.rasaser.launcher

import android.os.SystemClock
import androidx.compose.runtime.*
import kotlin.math.roundToInt

private fun pickRoad(lang:String,choices:List<String>):String=choices[when(lang){
    "tr"->0;"de"->2;"es"->3;"ar"->4;"ja"->5;else->1
}]
fun roadSafetyText(lang:String,key:String):String=pickRoad(lang,when(key){
    "title"->listOf("Yol Güvenliği","Road safety","Verkehrssicherheit","Seguridad vial","سلامة الطريق","道路安全")
    "noGps"->listOf("Güncel GPS bekleniyor","Waiting for current GPS","GPS wird erwartet","Esperando GPS","بانتظار GPS","GPS待機中")
    "offline"->listOf("Güncel internet verisi yok","No current online data","Keine aktuellen Online-Daten","Sin datos actuales en línea","لا توجد بيانات مباشرة","最新オンライン情報なし")
    "waiting"->listOf("Yol verisi bekleniyor","Waiting for road data","Warte auf Straßendaten","Esperando datos viales","بانتظار بيانات الطريق","道路情報待機中")
    "direction"->listOf("Güvenilir yol / yön bekleniyor","Waiting for reliable road and direction","Warte auf sichere Straßen- und Richtungserkennung","Esperando vía y dirección fiables","بانتظار طريق واتجاه موثوقين","道路と進行方向を確認中")
    "clear"->listOf("İleride haritalanmış uyarı yok","No mapped warnings ahead","Keine erfasste Warnung voraus","Sin avisos cartografiados delante","لا تحذيرات مسجلة أمامك","前方に地図上の警告なし")
    "note"->listOf("OpenStreetMap kayıtları eksik veya eski olabilir. Her zaman trafik levhalarına uyun.","OpenStreetMap records may be incomplete or outdated. Always obey road signs.","OpenStreetMap-Daten können unvollständig oder veraltet sein. Beachten Sie Verkehrszeichen.","Los datos de OpenStreetMap pueden faltar o estar desactualizados. Respete siempre las señales.","قد تكون بيانات OpenStreetMap ناقصة أو قديمة. التزم دائمًا بالإشارات.","OpenStreetMapの情報は不完全・古い場合があります。道路標識に従ってください。")
    "radarOff"->listOf("Radar konumu uyarısı devre dışı. Yol güvenliği etkin.","Radar location alerts disabled. Road safety active.","Radarwarnungen deaktiviert. Verkehrssicherheit aktiv.","Avisos de radares desactivados. Seguridad vial activa.","تنبيهات مواقع الرادار متوقفة. سلامة الطريق مفعلة.","取締地点の警告は無効です。道路安全は有効です。")
    else->listOf("Yol Güvenliği","Road safety","Verkehrssicherheit","Seguridad vial","سلامة الطريق","道路安全")
})
private fun safetyLabel(n:SafetyNotice,lang:String):String=pickRoad(lang,when(n.kind){
    SafetyKind.LIMIT->listOf("Hız sınırı ${n.limit} km/sa","Speed limit ${n.limit} km/h","Tempolimit ${n.limit} km/h","Límite ${n.limit} km/h","حد السرعة ${n.limit} كم/س","制限速度 ${n.limit} km/h")
    SafetyKind.SCHOOL->listOf("Okul bölgesi","School zone","Schulzone","Zona escolar","منطقة مدرسة","スクールゾーン")
    SafetyKind.CURVE->listOf("Tehlikeli viraj","Dangerous curve","Gefährliche Kurve","Curva peligrosa","منعطف خطر","危険なカーブ")
    SafetyKind.JUNCTION->listOf("Tehlikeli kavşak","Dangerous junction","Gefährliche Kreuzung","Cruce peligroso","تقاطع خطر","危険な交差点")
    SafetyKind.INTERSECTION->listOf("Kavşak","Junction","Kreuzung","Cruce","تقاطع","交差点")
    SafetyKind.TRAFFIC_LIGHT->listOf("Trafik ışığı","Traffic lights","Ampel","Semáforo","إشارة مرور","信号")
    SafetyKind.CROSSING->listOf("Yaya geçidi","Pedestrian crossing","Fußgängerüberweg","Paso peatonal","معبر مشاة","横断歩道")
    SafetyKind.TOLL->listOf("Gişe","Toll booth","Mautstelle","Peaje","بوابة رسوم","料金所")
    SafetyKind.TUNNEL->listOf("Tünel","Tunnel","Tunnel","Túnel","نفق","トンネル")
    SafetyKind.URBAN->listOf("Yerleşim alanı","Built-up area","Geschlossene Ortschaft","Zona poblada","منطقة سكنية","市街地")
})
private fun roadDistance(n:SafetyNotice):Int = ((n.distance/50.0).roundToInt()*50).coerceIn(50,500)
fun safetyNoticeLabel(n:SafetyNotice,lang:String):String =
    if(n.distance<25.0)safetyLabel(n,lang) else "${roadDistance(n)} m · "+safetyLabel(n,lang)
fun safetyNoticeSpeech(n:SafetyNotice,lang:String):String {
    val label=safetyLabel(n,lang)
    val m=roadDistance(n)
    if(n.distance<25.0)return pickRoad(lang,listOf("$label. Dikkat edin.","$label. Take care.","$label. Vorsicht.","$label. Precaución.","$label. انتبه.","$label。注意してください。"))
    return pickRoad(lang,listOf("Yaklaşık $m metre ileride $label.","$label approximately $m metres ahead.","In ungefähr $m Metern: $label.",
        "A unos $m metros: $label.","على بعد نحو $m متر: $label.","約 $m メートル先：$label。"))
}
fun roadSafetyStatus(data:ConnectedRoadData,gps:Boolean,online:Boolean,lang:String):String=when{
    !gps->roadSafetyText(lang,"noGps")
    !online || data.cached->roadSafetyText(lang,"offline")
    !data.dataReady->roadSafetyText(lang,"waiting")
    data.notices==null->roadSafetyText(lang,"direction")
    data.notices.isEmpty()->roadSafetyText(lang,"clear")
    else->safetyNoticeLabel(data.notices.first(),lang)
}
@Composable
fun RoadSafetyAlerts(data:ConnectedRoadData,lang:String,speak:(String)->Boolean){
    val gate=remember{SafetyAlertGate()}
    val latestSpeak by rememberUpdatedState(speak)
    LaunchedEffect(data.observedAt,data.cached,lang){
        if(data.cached){gate.resetCandidates();return@LaunchedEffect}
        if(data.observedAt<=0L)return@LaunchedEffect
        val now=SystemClock.elapsedRealtime()
        val notices=data.notices
        if(notices==null || now-data.observedAt !in 0L..4000L){gate.resetCandidates();return@LaunchedEffect}
        val warning=gate.candidate(notices,data.observedAt,now)?:return@LaunchedEffect
        if(latestSpeak(safetyNoticeSpeech(warning,lang)))gate.spoken(warning,now)
    }
}
