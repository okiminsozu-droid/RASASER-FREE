package com.rasaser.launcher

import java.text.Normalizer
import java.util.Locale

data class CarCommand(val action:String,val arg:String="")
object CarVoiceCommands {
    fun norm(text:String):String=Normalizer.normalize(text.lowercase(Locale.ROOT).replace('ı','i'),Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"),"").replace(Regex("[^\\p{L}\\p{N} .,+-]+")," ").trim().replace(Regex("\\s+")," ")
    fun parse(raw:String):CarCommand {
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
    fun help(lang:String):String=if(lang=="tr") "Radyo aç • Radyo TRT FM • Sonraki radyo • TV aç • TV TRT 1 • Google Maps • Uşak'a git • 3D harita • GPS • Müzik aç • Uygulamalar • Bluetooth • Telefon • YouTube • Spotify • Hava durumu • Radar • Mavi tema • Klasik tema • Ana ekran • Ayarlar" else "Open radio • radio BBC • next station • open TV • Google Maps • navigate to London • 3D • GPS • music • apps • Bluetooth • phone • YouTube • Spotify • weather • speed • blue theme • classic layout • home • settings"
}
