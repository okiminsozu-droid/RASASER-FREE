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
        Triple("kanal TRT Haber izle","tv","TRT Haber"),Triple("phone location","phoneGps",""),Triple("información del vehículo","vehicle","")
    )
    cases.forEach{(raw,action,arg)->val actual=CarVoiceCommands.parse(raw);check(actual==CarCommand(action,arg)){"$raw => $actual expected $action/$arg"}}
    check(CarVoiceCommands.mediaMatch("TRT Haber",listOf("TRT Haber HD","TRT 1"))==0)
    check(CarVoiceCommands.mediaMatch("TRT",listOf("TRT Haber","TRT 1"))==-1)
    check(CarVoiceCommands.mediaMatch("Kral FM",listOf("KRAL FM","Radyo 7"))==0)
    println("Voice command tests passed: "+(cases.size+3))
}
