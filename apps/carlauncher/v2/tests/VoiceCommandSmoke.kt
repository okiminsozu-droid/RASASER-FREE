package com.rasaser.launcher
fun main() {
    val cases=listOf(
        Triple("RaSaSeR radyo aç","radio",""),Triple("Google Maps aç","google",""),
        Triple("Uşak'a git","route","Uşak"),Triple("navigate to London","route","London"),
        Triple("fahre nach Berlin","route","Berlin"),Triple("navegar a Málaga","route","Málaga"),
        Triple("اذهب إلى القاهرة","route","القاهرة"),Triple("目的地 東京","route","東京"),
        Triple("حد السرعة","limit",""),Triple("制限速度","limit",""),
        Triple("Límite de velocidad","limit",""),Triple("Radio ausschalten","radioStop",""),
        Triple("أغلق التلفاز","tvStop",""),Triple("青いテーマ","theme","0"),
        Triple("nächster sender","next",""),Triple("Hava durumu","weather",""),
        Triple("RaSaSeR hız limiti","limit",""),Triple("radar bilgisi","radar",""),Triple("yol güvenliği","roadSafety",""),Triple("road safety","roadSafety",""),Triple("seguridad vial","roadSafety",""),
        Triple("Telefon GPS","phoneGps",""),Triple("CarPlay aç","carplay",""),Triple("Android Auto aç","androidAuto",""),
        Triple("araç bilgisi","vehicle",""),Triple("ekran paylaşımı","mirror",""),Triple("sesi yükselt","volumeUp",""),
        Triple("Hey RaSaSeR Müziği aç","music",""),Triple("Radyoyu aç","radio",""),Triple("KRAL FM aç","radio","KRAL FM"),
        Triple("Canlı TV'yi aç","tv",""),Triple("CarPlay'i aç","carplay",""),Triple("Android Auto'yu aç","androidAuto",""),
        Triple("Bağımsız Android'i aç","home",""),Triple("Telefonu aç","phone",""),Triple("Araç bilgisini aç","vehicle",""),
        Triple("Eve rota çiz","routeSaved","home"),Triple("İşe git","routeSaved","work"),Triple("Atatürk Havalimanı için rota çiz","route","Atatürk Havalimanı"),
        Triple("Hızım kaç?","speed",""),Triple("Hız sınırı ne?","limit",""),Triple("Trafik nasıl?","traffic",""),
        Triple("Işık var mı?","junctionInfo","light"),Triple("Tünel var mı?","highwayInfo","tunnel"),Triple("Gişe var mı?","highwayInfo","toll"),
        Triple("Yol bilgisi ver","roadSummary",""),Triple("Hız sınırını söyleme","alertSpeed","off"),Triple("Sesli uyarıları aç","alertAll","on"),
        Triple("Trafik uyarılarını aç","alertTraffic","on"),Triple("Kavşak uyarılarını kapat","alertJunction","off"),Triple("Karayolu uyarılarını aç","alertHighway","on"),
        Triple("Sonraki şarkı","mediaNext",""),Triple("Önceki şarkı","mediaPrevious",""),Triple("Durdur","mediaPause",""),Triple("Devam et","mediaPlay",""),
        Triple("Müziği oynat","mediaPlay","music"),Triple("Sesi kıs","volumeDown",""),
        Triple("kanal TRT Haber izle","tv","TRT Haber"),Triple("phone location","phoneGps",""),Triple("información del vehículo","vehicle","")
    )
    cases.forEach{(raw,action,arg)->val actual=CarVoiceCommands.parse(raw);check(actual==CarCommand(action,arg)){"$raw => $actual expected $action/$arg"}}
    check(CarVoiceCommands.mediaMatch("TRT Haber",listOf("TRT Haber HD","TRT 1"))==0)
    check(CarVoiceCommands.mediaMatch("TRT",listOf("TRT Haber","TRT 1"))==-1)
    check(CarVoiceCommands.mediaMatch("Kral FM",listOf("KRAL FM","Radyo 7"))==0)
    check(CarVoiceCommands.parts("Hey RaSaSeR Müziği aç, sonra eve rota çiz").map{CarVoiceCommands.parse(it)}==listOf(CarCommand("music"),CarCommand("routeSaved","home")))
    check(CarVoiceCommands.parts("Haritayı aç ve ardından trafik nasıl").map{CarVoiceCommands.parse(it).action}==listOf("map","traffic"))
    check(CarVoiceCommands.parts("Müziği aç, sesi kıs, yol bilgisi ver").map{CarVoiceCommands.parse(it).action}==listOf("music","volumeDown","roadSummary"))
    check(CarVoiceCommands.parts("Kadıköy, İstanbul'a git").size==1)
    println("Voice command tests passed: "+(cases.size+7))
}
