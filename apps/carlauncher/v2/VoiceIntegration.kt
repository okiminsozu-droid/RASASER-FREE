package com.rasaser.launcher

import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Only explicitly saved addresses and warning preferences; no location-history storage. */
class VoiceIntegrationPrefs(private val prefs:SharedPreferences) {
    companion object { val keys=listOf("alertAll","alertSpeed","alertTraffic","alertJunction","alertHighway") }
    fun enabled():Set<String> = keys.filter{prefs.getBoolean("voice_"+it,true)}.toSet()
    fun toggle(key:String,value:Boolean):Set<String> {
        if(key in keys)prefs.edit().putBoolean("voice_"+key,value).apply()
        return enabled()
    }
    fun address(key:String):String = prefs.getString(if(key=="home")"addr_home" else "addr_work","").orEmpty()
    fun save(home:String,work:String) { prefs.edit().putString("addr_home",home.trim().take(300)).putString("addr_work",work.trim().take(300)).apply() }
}

fun voiceFlagLabel(lang:String,key:String):String=when(key){
    "alertAll"->if(lang=="tr")"Tüm sesli yol uyarıları" else "All spoken road alerts"
    "alertSpeed"->if(lang=="tr")"Hız sınırı" else "Speed limit"
    "alertTraffic"->if(lang=="tr")"Canlı trafik (veri kaynağı yok)" else "Live traffic (no provider)"
    "alertJunction"->if(lang=="tr")"Kavşak, ışık, yaya geçidi" else "Junctions, lights and crossings"
    "alertHighway"->if(lang=="tr")"Karayolu, okul, viraj, yerleşim" else "Road, school, curve and built-up areas"
    else->key
}
fun safetyFlag(kind:SafetyKind):String=when(kind){
    SafetyKind.LIMIT->"alertSpeed"
    SafetyKind.JUNCTION,SafetyKind.INTERSECTION,SafetyKind.TRAFFIC_LIGHT,SafetyKind.CROSSING->"alertJunction"
    else->"alertHighway"
}
fun filterVoiceNotices(data:ConnectedRoadData,flags:Set<String>)=data.copy(
    notices=data.notices?.filter{"alertAll" in flags && safetyFlag(it.kind) in flags}
)
fun voiceTrafficUnavailable(lang:String):String=when(lang){
    "tr"->"Canlı trafik yoğunluğu verisi mevcut değil. Google Maps'te trafiği kontrol edebilirsiniz."
    "de"->"Keine Live-Verkehrsdaten verfügbar. Prüfen Sie den Verkehr in Google Maps."
    "es"->"No hay datos de tráfico en directo. Consulte el tráfico en Google Maps."
    "ar"->"بيانات الازدحام المباشرة غير متاحة. تحقق من حركة المرور في خرائط Google."
    "ja"->"リアルタイムの交通量データはありません。Google マップで交通状況を確認できます。"
    else->"Live traffic congestion data is unavailable. Check traffic in Google Maps."
}
fun voiceRoadReport(data:ConnectedRoadData,gps:Boolean,online:Boolean,lang:String,category:String,detail:String,speedText:String):String {
    val status=roadSafetyStatus(data,gps,online,lang)
    val fresh=gps && online && !data.cached && data.dataReady && data.notices!=null &&
        SystemClock.elapsedRealtime()-data.observedAt in 0L..4000L
    val matches=if(fresh)data.notices.orEmpty().filter{n->when(category){
        "junctionInfo"->when(detail){"light"->n.kind==SafetyKind.TRAFFIC_LIGHT;"crossing"->n.kind==SafetyKind.CROSSING;"junction"->n.kind in setOf(SafetyKind.JUNCTION,SafetyKind.INTERSECTION,SafetyKind.TRAFFIC_LIGHT);else->safetyFlag(n.kind)=="alertJunction"}
        "highwayInfo"->when(detail){"toll"->n.kind==SafetyKind.TOLL;"tunnel"->n.kind==SafetyKind.TUNNEL;else->n.kind in setOf(SafetyKind.TOLL,SafetyKind.TUNNEL,SafetyKind.URBAN)}
        else->true
    }}else emptyList()
    val ahead=if(!fresh) {
        if(gps && online && data.dataReady && !data.cached && data.notices!=null)roadSafetyText(lang,"direction") else status
    } else if(matches.isNotEmpty()) matches.take(if(category=="roadSummary")3 else 2).joinToString(" "){safetyNoticeSpeech(it,lang)}
    else if(lang=="tr")"İleride bu tür harita kaydı bulunmadı. Trafik levhalarını takip edin." else "No matching mapped feature ahead. Follow road signs."
    if(category!="roadSummary")return ahead
    val limit=if(gps && online && !data.cached)data.limit?.let{roadLimitMessage(it,lang)} else null
    return listOf(speedText,limit?:if(lang=="tr")"Güncel hız sınırı verisi yok." else "No current speed limit data.",ahead,voiceTrafficUnavailable(lang)).joinToString(" ")
}
@Composable
fun VoiceIntegrationDialog(owner:VoiceIntegrationPrefs,flags:Set<String>,lang:String,accent:Color,onFlag:(String,Boolean)->Unit,onClose:()->Unit){
    var home by remember{mutableStateOf(owner.address("home"))}
    var work by remember{mutableStateOf(owner.address("work"))}
    ProSettingsDialog(onClose,if(lang=="tr")"RaSaSeR AI · Adresler ve yol uyarıları" else "RaSaSeR AI · Places and alerts",accent,{
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(5.dp)){
            OutlinedTextField(home,{home=it.take(300)},label={Text(if(lang=="tr")"Ev adresi" else "Home address")},singleLine=true,modifier=Modifier.fillMaxWidth())
            OutlinedTextField(work,{work=it.take(300)},label={Text(if(lang=="tr")"İş adresi" else "Work address")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Text(if(lang=="tr")"Adresler yalnızca bu cihazda saklanır; rota istendiğinde harita uygulamasına gönderilir." else "Addresses are saved only on this device and passed to the map app when requested.",color=Color.LightGray)
            VoiceIntegrationPrefs.keys.forEach{key->
                Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                    Text(voiceFlagLabel(lang,key),color=Color.White,modifier=Modifier.weight(1f))
                    Switch(checked=key in flags,onCheckedChange={onFlag(key,it)})
                }
            }
            Text(voiceTrafficUnavailable(lang),color=Color.LightGray)
        }
        Button(onClick={owner.save(home,work);onClose()},modifier=Modifier.fillMaxWidth()){Text(if(lang=="tr")"Adresleri kaydet" else "Save addresses")}
    },if(lang=="tr")"Kapat" else "Close")
}
