package com.rasaser.launcher

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun rememberProWeather(lat:Double?,lon:Double?,online:Boolean):WeatherCache.Observation? {
    val latitude=lat?.let { (it*100).roundToInt()/100.0 }
    val longitude=lon?.let { (it*100).roundToInt()/100.0 }
    var state by remember(latitude,longitude) { mutableStateOf<WeatherCache.Observation?>(null) }
    LaunchedEffect(latitude,longitude,online) {
        if(latitude==null || longitude==null) {state=null;return@LaunchedEffect}
        while(true) {
            state=withContext(Dispatchers.IO) { WeatherCache.observation(latitude,longitude,online) }
            delay(10000L)
        }
    }
    return state
}

@Composable
fun ProWeatherPanel(w:WeatherCache.Observation?,place:String,lang:String,accent:Color,modifier:Modifier) {
    Row(modifier.padding(horizontal=7.dp,vertical=3.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        val icon=when(w?.code){0,1->"☀";2,3,45,48->"☁";null->"—";else->"☂"}
        Text(icon,color=accent,fontSize=25.sp)
        Column(Modifier.weight(1f)) {
            Text(w?.let {"${it.temperature.roundToInt()}°C"} ?: "— °C",color=Color.White,fontSize=18.sp,fontWeight=FontWeight.Bold,maxLines=1)
            Text(w?.let {weatherText(it.code,lang)+(if(it.cached) " · "+if(lang=="tr") "Kayıtlı" else "Cached" else "")} ?: if(lang=="tr") "Hava verisi bekleniyor" else "Weather unavailable",color=Color(0xFFB6C8D7),fontSize=11.sp,maxLines=1)
            if(place.isNotBlank()) Text(place,color=Color(0xFF9AAABD),fontSize=10.sp,maxLines=1)
        }
    }
}

@Composable
fun rememberProSpeaker(context:Context,lang:String,enabled:Boolean=true):(String)->Boolean {
    var engine by remember { mutableStateOf<TextToSpeech?>(null) }
    var ready by remember { mutableStateOf(false) }
    DisposableEffect(context,enabled) {
        var active=true
        val tts=if(enabled) runCatching {TextToSpeech(context.applicationContext){if(active) ready=it==TextToSpeech.SUCCESS}}.getOrNull() else null
        engine=tts
        onDispose {active=false;ready=false;engine=null;runCatching {tts?.stop();tts?.shutdown()}}
    }
    // Report acceptance by TTS, not successful playback. Missing languages are never marked spoken.
    return { text->
        val tts=engine
        if(!ready || tts==null || text.isBlank()) false
        else runCatching {
            val availability=tts.setLanguage(Locale.forLanguageTag(lang))
            availability>=TextToSpeech.LANG_AVAILABLE &&
                tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"rasaser-command")==TextToSpeech.SUCCESS
        }.getOrDefault(false)
    }
}

@Composable
fun ProSettingsDialog(onDismissRequest:()->Unit,heading:String,accent:Color,content:@Composable ColumnScope.()->Unit,closeLabel:String) {
    Dialog(onDismissRequest=onDismissRequest,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        MaterialTheme(colorScheme=darkColorScheme(primary=accent,surface=Color(0xFF14212E),onSurface=Color.White)) {
            Surface(Modifier.fillMaxWidth(.86f).fillMaxHeight(.89f),color=Color(0xFF111B27),shape=RoundedCornerShape(18.dp),border=androidx.compose.foundation.BorderStroke(1.dp,accent.copy(alpha=.7f))) {
                Column(Modifier.fillMaxSize().padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(heading,color=accent,fontSize=19.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                        TextButton(onClick=onDismissRequest){Text(closeLabel,color=accent)}
                    }
                    content()
                }
            }
        }
    }
}

@Composable
fun ProMenuTile(label:String,accent:Color,modifier:Modifier=Modifier,kind:String="settings",action:()->Unit) {
    val shape=RoundedCornerShape(10.dp)
    Row(modifier.heightIn(min=42.dp).background(Color(0xFF243343),shape).clickable(onClick=action).padding(8.dp),verticalAlignment=Alignment.CenterVertically) {
        CarUiIcon(kind,accent,Modifier.size(26.dp));Spacer(Modifier.width(7.dp))
        Text(label,color=Color.White,fontSize=13.sp,maxLines=2)
    }
}

@Composable
fun ProLanguageRow(selected:String,accent:Color,onSelect:(String)->Unit) {
    val choices=listOf("tr" to "Türkçe","en" to "English","de" to "Deutsch","es" to "Español","ar" to "العربية","ja" to "日本語")
    choices.chunked(3).forEach { group ->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            group.forEach { (code,name) ->
                Surface(Modifier.weight(1f).height(38.dp).clickable {onSelect(code)},color=if(selected==code) accent.copy(alpha=.28f) else Color(0xFF243343),shape=RoundedCornerShape(9.dp),border=androidx.compose.foundation.BorderStroke(1.dp,if(selected==code) accent else Color(0xFF42576A))) {
                    Box(contentAlignment=Alignment.Center){Text(name,color=Color.White,fontSize=12.sp,maxLines=1)}
                }
            }
        }
    }
}

@Composable
fun ProVoicePanel(lang:String,accent:Color,transcript:String,message:String,onListen:()->Unit,onCommand:(String)->Unit,onClose:()->Unit) {
    var typed by remember {mutableStateOf("")}
    var showCommands by remember {mutableStateOf(false)}
    val tr=lang=="tr"
    ProSettingsDialog(onClose,"RaSaSeR AI",accent,content={
        Row(Modifier.weight(1f).fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(.7f),horizontalAlignment=Alignment.CenterHorizontally) {
                CarUiIcon("mic",accent,Modifier.size(67.dp).clickable(onClick=onListen))
                TextButton(onClick=onListen){Text(VoiceUi.word(lang,"listen"),color=accent)}
                Text(VoiceUi.word(lang,"voice"),color=Color(0xFFB6C8D7),fontSize=11.sp)
            }
            Column(Modifier.weight(1.5f).fillMaxHeight().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Text(message.ifBlank {VoiceUi.word(lang,"help")},color=Color.White,fontSize=16.sp)
                if(transcript.isNotBlank()) Text(transcript,color=accent,fontSize=13.sp)
                OutlinedTextField(typed,{typed=it},singleLine=true,label={Text(VoiceUi.word(lang,"type"))},modifier=Modifier.fillMaxWidth())
                Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    Button(onClick={if(typed.isNotBlank()){onCommand(typed);typed=""}},enabled=typed.isNotBlank()){Text(VoiceUi.word(lang,"run"))}
                    TextButton(onClick={showCommands=!showCommands}){Text(VoiceUi.word(lang,"commands"))}
                }
                if(showCommands) Text(CarVoiceCommands.help(lang),color=Color(0xFFB6C8D7),fontSize=12.sp)
            }
        }
    },closeLabel=uiText(lang,"close"))
}

fun menuIcon(label:String,lang:String,classic:String):String=when(label){
    classic->"apps"
    uiText(lang,"home")->"apps"
    uiText(lang,"maps")->"navigation"
    "Google Maps"->"google"
    uiText(lang,"music")->"music"
    uiText(lang,"themes")->"widget"
    "RaSaSeR AI"->"mic"
    uiText(lang,"radio")->"radio"
    uiText(lang,"addapp")->"plus"
    uiText(lang,"widget")->"widget"
    uiText(lang,"close")->"power"
    else->"settings"
}
