package com.rasaser.launcher

// Position-derived speed is used only if displacement clearly exceeds uncertainty.
internal fun derivedMotionKmh(distance:Float,accuracy1:Float,accuracy2:Float,elapsedMs:Long):Float? {
    if(elapsedMs !in 5000L..15000L || !distance.isFinite() || !accuracy1.isFinite() || !accuracy2.isFinite() ||
        accuracy1 !in 0.1f..15f || accuracy2 !in 0.1f..15f)return null
    val seconds=elapsedMs/1000f
    val error=(accuracy1+accuracy2)*3.6f/seconds
    val kmh=distance*3.6f/seconds
    return kmh.takeIf {error<=5f && it-error>=7.2f && it<=200f}
}

// Keep a recent precise satellite/fused fix rather than replacing it with weaker network data.
internal fun retainPreciseFix(ageMs:Long,previousAccuracy:Float,incomingAccuracy:Float,incomingPrecise:Boolean):Boolean =
    ageMs in 0L..6000L && previousAccuracy.isFinite() && previousAccuracy in 0.1f..50f &&
        (!incomingPrecise || !incomingAccuracy.isFinite() || incomingAccuracy>maxOf(previousAccuracy*2f,25f))

// A dedicated rear passenger screen is not a driver-facing display.
internal fun tvVideoAllowed(rearPassengerDisplay:Boolean,parkedVerified:Boolean):Boolean =
    rearPassengerDisplay || parkedVerified

internal fun tvDisplayText(lang:String,key:String):String {
    val entries=when(key){
        "title"->listOf("Ekran türü","Display type","Bildschirmtyp","Tipo de pantalla","نوع الشاشة","画面の種類")
        "rear"->listOf("Arka koltuk","Rear seat","Rücksitz","Asiento trasero","المقعد الخلفي","後部座席")
        "driver"->listOf("Sürücü ekranı","Driver display","Fahrerdisplay","Pantalla del conductor","شاشة السائق","運転席画面")
        else->listOf("Arka koltuk seçeneği yalnızca sürücünün görüş alanı dışındaki yolcu ekranı içindir. Seçim bu cihazda saklanır.","Rear seat is for passenger displays outside the driver's field of view only. The choice is saved on this device.","Rücksitz nur für Fahrgastbildschirme außerhalb des Sichtfelds des Fahrers. Die Auswahl wird gespeichert.","Asiento trasero solo para pantallas fuera del campo visual del conductor. La selección se guarda en el dispositivo.","خيار المقعد الخلفي للشاشات خارج مجال رؤية السائق فقط. يُحفظ الاختيار على الجهاز.","後部座席は運転者の視界外の乗客用画面専用です。設定は端末に保存されます。")
    }
    return entries[listOf("tr","en","de","es","ar","ja").indexOf(lang).let{if(it<0)1 else it}]
}
