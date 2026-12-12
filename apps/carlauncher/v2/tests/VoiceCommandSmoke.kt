package com.rasaser.launcher
fun main() {
    val cases=listOf(
        Triple("RaSaSeR radyo aç","radio",""),Triple("Google Maps aç","google",""),
        Triple("Uşak'a git","route","Uşak"),Triple("navigate to London","route","London"),
        Triple("fahre nach Berlin","route","Berlin"),Triple("navegar a Málaga","route","Málaga"),
        Triple("اذهب إلى القاهرة","route","القاهرة"),Triple("目的地 東京","route","東京"),
        Triple("حد السرعة","radar",""),Triple("制限速度","radar",""),
        Triple("Límite de velocidad","radar",""),Triple("Radio ausschalten","radioStop",""),
        Triple("أغلق التلفاز","tvStop",""),Triple("青いテーマ","theme","0"),
        Triple("nächster sender","next",""),Triple("Hava durumu","weather","")
    )
    cases.forEach{(raw,action,arg)->val actual=CarVoiceCommands.parse(raw);check(actual==CarCommand(action,arg)){"$raw => $actual expected $action/$arg"}}
    println("Voice command tests passed: "+cases.size)
}
