package com.rasaser.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

private val gold=Color(0xFFE9C15B)
private val muted=Color(0xFFABB0BE)
private val teal=Color(0xFF48D5B0)
private val edge=Color(0xFF3B414D)
private val bg=Color(0xFF101217)
private val darkPanel=Color(0xFF181B23)

object CockpitWords {
    fun text(lang:String,key:String):String {
        val i=when(lang){"tr"->0;"de"->2;"es"->3;"ar"->4;"ja"->5;else->1}
        return when(key) {
            "connection"->listOf("BAĞLANTI ALGILAMA","CONNECTION DETECTION","VERBINDUNGSERKENNUNG","DETECCIÓN DE CONEXIÓN","اكتشاف الاتصال","接続検出")
            "scan"->listOf("Alıcı uygulamaları kontrol ediliyor…","Checking receiver apps…","Empfänger werden geprüft…","Comprobando receptores…","جارٍ فحص المستقبلات…","受信アプリを確認中…")
            "candidates"->listOf("Alıcı adayları","Receiver candidates","Empfängerkandidaten","Receptores posibles","المستقبلات المحتملة","受信候補")
            "select"->listOf("Alıcı uygulamasını seç","Choose receiver app","Empfänger auswählen","Elegir receptor","اختر المستقبل","受信アプリを選択")
            "ready"->listOf("HAZIR","READY","BEREIT","LISTO","جاهز","準備完了")
            "receiverReady"->listOf("ALICI HAZIR","RECEIVER READY","EMPFÄNGER BEREIT","RECEPTOR LISTO","المستقبل جاهز","受信準備完了")
            "choose"->listOf("SEÇ","SELECT","WÄHLEN","ELEGIR","اختر","選択")
            "standaloneDesc"->listOf("Yerleşik sürüş ekranı","Built-in driving screen","Integrierte Fahransicht","Pantalla de conducción","شاشة القيادة المدمجة","内蔵ドライブ画面")
            "separate"->listOf("Telefon konumu ve ekran paylaşımı ayrı bağlantılardır.","Phone GPS and screen sharing are separate connections.","Telefonortung und Bildschirmfreigabe sind getrennte Verbindungen.","GPS del teléfono y pantalla son conexiones distintas.","موقع الهاتف ومشاركة الشاشة اتصالان منفصلان.","端末の位置情報と画面共有は別接続です。")
            "phoneGps"->listOf("TELEFON GPS","PHONE GPS","TELEFON-GPS","GPS TELÉFONO","GPS الهاتف","端末 GPS")
            "gpsSpeed"->listOf("GPS HIZ","GPS SPEED","GPS TEMPO","VELOCIDAD GPS","سرعة GPS","GPS 速度")
            "speedLimit"->listOf("HIZ SINIRI","SPEED LIMIT","TEMPOLIMIT","LÍMITE DE VELOCIDAD","حد السرعة","制限速度")
            "noLimit"->listOf("Limit verisi yok","No limit data","Keine Limitdaten","Sin datos de límite","لا توجد بيانات حد السرعة","制限速度データなし")
            "cached"->listOf("Kayıtlı harita verisi","Cached map data","Gespeicherte Kartendaten","Datos guardados","بيانات خريطة محفوظة","保存済み地図データ")
            "voiceReady"->listOf("KOMUT İÇİN DOKUN","TAP TO SPEAK","ANTIPPEN ZUM SPRECHEN","TOCA PARA HABLAR","اضغط للتحدث","タップして話す")
            "voiceRequested"->listOf("SES TANIMA AÇILIYOR","OPENING SPEECH RECOGNITION","SPRACHERKENNUNG ÖFFNET","ABRIENDO RECONOCIMIENTO","فتح التعرف على الكلام","音声認識を起動中")
            "example"->listOf("Müziği aç, sonra eve rota çiz","Open music, then navigate home","Musik öffnen, dann nach Hause","Abre música, luego llévame a casa","افتح الموسيقى ثم توجه إلى المنزل","音楽を開いて、その後家へ")
            "exampleLabel"->listOf("Örnek komut","Example command","Beispielbefehl","Comando de ejemplo","أمر مثالي","コマンド例")
            "speed"->listOf("Hız sınırı","Speed limit","Tempolimit","Límite de velocidad","حد السرعة","制限速度")
            "traffic"->listOf("Yoğun trafik","Heavy traffic","Stau","Tráfico intenso","ازدحام السير","渋滞")
            "noData"->listOf("Veri yok","No data","Keine Daten","Sin datos","لا بيانات","データなし")
            "junction"->listOf("Kavşak & ışık","Junctions & lights","Kreuzung & Ampel","Cruces y semáforos","تقاطع وإشارة","交差点・信号")
            "highway"->listOf("Karayolları","Highways","Straßen","Carreteras","الطرق","道路")
            "map"->listOf("Harita & Rota","Map & Route","Karte & Route","Mapa y ruta","الخريطة والمسار","地図・ルート")
            "navigation"->listOf("Navigasyon","Navigation","Navigation","Navegación","الملاحة","ナビ")
            "localMusic"->listOf("Yerel müzik","Local music","Lokale Musik","Música local","موسيقى محلية","ローカル音楽")
            "live"->listOf("Canlı yayın","Live streams","Live-Sender","En directo","بث مباشر","ライブ配信")
            "assistant"->listOf("Sesli asistan","Voice assistant","Sprachassistent","Asistente de voz","مساعد صوتي","音声アシスタント")
            "weather"->listOf("Hava durumu","Weather","Wetter","Tiempo","الطقس","天気")
            "settings"->listOf("Ayarlar","Settings","Einstellungen","Ajustes","الإعدادات","設定")
            "phone"->listOf("Telefon","Phone","Telefon","Teléfono","الهاتف","電話")
            else->listOf("RaSaSeR","RaSaSeR","RaSaSeR","RaSaSeR","RaSaSeR","RaSaSeR")
        }[i]
    }
}

@Immutable
data class CockpitState(
    val lang:String,val speed:Int,val speedValid:Boolean,val estimatedSpeed:Boolean,val gps:Boolean,val phoneGps:Boolean,val net:Boolean,
    val limit:Int?,val limitEstimated:Boolean,val limitCached:Boolean,val safetySummary:String,
    val carPlay:String?,val androidAuto:String?,val scanning:Boolean,val receiverCandidates:Int,
    val voiceActive:Boolean,val transcript:String,val response:String,val voiceFlags:Set<String>,
    val musicTitle:String,val radioTitle:String,val station:String,val tvTitle:String,val homeTitle:String,val appsTitle:String,val vehicleTitle:String,
    val clock:String="",val weatherValue:String="",val radioActive:Boolean=false,val radioFavorite:Boolean=false,
    val radioReady:Boolean=false,val radioStatus:String="",val tvHome:TvHomeState=TvHomeState(),
    val dockApps:List<AppItem> = emptyList()
)

@Composable
private fun CockpitText(text:String,size:Float,color:Color=Color.White,bold:Boolean=false,modifier:Modifier=Modifier,lines:Int=1,align:TextAlign=TextAlign.Start) {
    Text(text,modifier=modifier,color=color,fontSize=size.coerceAtLeast(9f).sp,lineHeight=(size.coerceAtLeast(9f)*1.15f).sp,fontWeight=if(bold)FontWeight.Bold else FontWeight.Medium,
        maxLines=lines,overflow=TextOverflow.Ellipsis,textAlign=align)
}

@Composable
private fun CockpitSurface(modifier:Modifier=Modifier,highlight:Boolean=false,content:@Composable BoxScope.()->Unit) {
    val shape=RoundedCornerShape(15.dp)
    Box(modifier.shadow(5.dp,shape,clip=false).clip(shape)
        .background(Brush.verticalGradient(listOf(Color(0xFF252932),Color(0xFF1A1D25),Color(0xFF15171E))))
        .border(1.dp,if(highlight)gold.copy(alpha=.72f) else edge,shape),content=content)
}

/** Hand-drawn, scalable line icons in the user's black/gold cockpit style. */
@Composable
private fun CockpitIcon(kind:String,color:Color=gold,modifier:Modifier=Modifier) {
    Canvas(modifier) {
        val u=size.minDimension/64f
        if(u<=0f)return@Canvas
        val o=Offset(center.x-32*u,center.y-32*u)
        fun p(x:Float,y:Float)=o+Offset(x*u,y*u)
        fun ln(x:Float,y:Float,x2:Float,y2:Float,w:Float=3.5f){drawLine(color,p(x,y),p(x2,y2),w*u,StrokeCap.Round)}
        fun circ(x:Float,y:Float,r:Float,w:Float=3.4f){drawCircle(color,r*u,p(x,y),style=Stroke(w*u))}
        fun rect(x:Float,y:Float,w:Float,h:Float,r:Float=4f){drawRoundRect(color,p(x,y),Size(w*u,h*u),CornerRadius(r*u),style=Stroke(3.5f*u))}
        fun poly(vararg points:Pair<Float,Float>,closed:Boolean=false) {
            if(points.isEmpty())return
            val path=Path().apply{
                moveTo(p(points[0].first,points[0].second).x,p(points[0].first,points[0].second).y)
                points.drop(1).forEach{(x,y)->lineTo(p(x,y).x,p(x,y).y)}
                if(closed)close()
            }
            drawPath(path,color,style=Stroke(3.5f*u,cap=StrokeCap.Round,join=StrokeJoin.Round))
        }
        when(kind){
            "map"->{poly(7f to 15f,24f to 9f,40f to 15f,57f to 9f,50f to 47f,34f to 54f,18f to 48f,7f to 53f,closed=true);ln(24f,9f,18f,48f);ln(40f,15f,34f,54f)}
            "navigation"->poly(32f to 6f,56f to 55f,32f to 42f,8f to 55f,closed=true)
            "music"->{ln(25f,12f,25f,45f);ln(25f,12f,53f,7f);ln(53f,7f,53f,38f);circ(16f,47f,9f);circ(44f,40f,9f)}
            "radio"->{rect(7f,22f,50f,31f,5f);ln(9f,22f,47f,9f);ln(15f,32f,29f,32f);ln(15f,40f,27f,40f);circ(43f,38f,7f)}
            "tv"->{rect(6f,9f,52f,37f,4f);poly(26f to 20f,39f to 27f,26f to 34f,closed=true);ln(32f,47f,32f,55f);ln(20f,55f,44f,55f)}
            "plus"->{ln(32f,12f,32f,52f,4f);ln(12f,32f,52f,32f,4f)}
            "mic"->{rect(23f,6f,18f,32f,9f);drawArc(color,0f,180f,false,p(15f,20f),Size(34*u,28*u),style=Stroke(3.5f*u,cap=StrokeCap.Round));ln(32f,49f,32f,57f);ln(21f,57f,43f,57f)}
            "wave"->{listOf(15f,26f,39f,24f,14f).forEachIndexed{i,h->ln(8f+i*12f,32f-h/2,8f+i*12f,32f+h/2,5f)}}
            "phone"->{val path=Path().apply{
                moveTo(p(16f,6f).x,p(16f,6f).y);lineTo(p(25f,6f).x,p(25f,6f).y);lineTo(p(29f,20f).x,p(29f,20f).y)
                lineTo(p(21f,26f).x,p(21f,26f).y)
                cubicTo(p(25f,36f).x,p(25f,36f).y,p(32f,41f).x,p(32f,41f).y,p(39f,43f).x,p(39f,43f).y)
                lineTo(p(45f,36f).x,p(45f,36f).y);lineTo(p(58f,42f).x,p(58f,42f).y);lineTo(p(58f,53f).x,p(58f,53f).y)
                cubicTo(p(48f,64f).x,p(48f,64f).y,p(23f,54f).x,p(23f,54f).y,p(13f,36f).x,p(13f,36f).y)
                cubicTo(p(4f,21f).x,p(4f,21f).y,p(5f,6f).x,p(5f,6f).y,p(16f,6f).x,p(16f,6f).y);close()
            };drawPath(path,color,style=Stroke(3.7f*u,cap=StrokeCap.Round,join=StrokeJoin.Round))}
            "bluetooth"->{poly(19f to 19f,46f to 44f,31f to 58f,31f to 6f,46f to 20f,19f to 45f)}
            "sun"->{circ(32f,32f,11f);for(i in 0..7){val a=i*Math.PI/4;ln(32f+cos(a).toFloat()*19,32f+sin(a).toFloat()*19,32f+cos(a).toFloat()*28,32f+sin(a).toFloat()*28)}}
            "settings"->{circ(32f,32f,17f);circ(32f,32f,7f);for(i in 0..7){val a=i*Math.PI/4;ln(32f+cos(a).toFloat()*18,32f+sin(a).toFloat()*18,32f+cos(a).toFloat()*26,32f+sin(a).toFloat()*26,5f)}}
            "apps","home"->{for(y in 0..1)for(x in 0..1)rect(10f+x*25,10f+y*25,19f,19f,4f)}
            "speaker"->{poly(7f to 25f,16f to 25f,29f to 14f,29f to 50f,16f to 39f,7f to 39f,closed=true);drawArc(color,-60f,120f,false,p(19f,13f),Size(35*u,38*u),style=Stroke(3.3f*u,cap=StrokeCap.Round))}
            "mute"->{poly(7f to 25f,16f to 25f,29f to 14f,29f to 50f,16f to 39f,7f to 39f,closed=true);ln(40f,24f,54f,40f);ln(54f,24f,40f,40f)}
            "prev"->{poly(48f to 13f,20f to 32f,48f to 51f,closed=true);ln(13f,13f,13f,51f)}
            "next"->{poly(16f to 13f,44f to 32f,16f to 51f,closed=true);ln(51f,13f,51f,51f)}
            "play"->poly(22f to 12f,52f to 32f,22f to 52f,closed=true)
            "pause"->{ln(23f,12f,23f,52f,8f);ln(41f,12f,41f,52f,8f)}
            "star","starFilled"->{
                val path=Path()
                for(i in 0..9){
                    val a=Math.PI*(i/5.0-.5);val r=if(i%2==0)27f else 12f
                    val pt=p(32f+cos(a).toFloat()*r,32f+sin(a).toFloat()*r)
                    if(i==0)path.moveTo(pt.x,pt.y)else path.lineTo(pt.x,pt.y)
                }
                path.close()
                if(kind=="starFilled")drawPath(path,color)else drawPath(path,color,style=Stroke(3.5f*u,join=StrokeJoin.Round))
            }
            "car"->{poly(7f to 32f,15f to 17f,49f to 17f,57f to 32f,57f to 47f,7f to 47f,closed=true);ln(7f,32f,57f,32f);ln(17f,43f,22f,43f,5f);ln(42f,43f,47f,43f,5f)}
            "link"->{rect(8f,14f,19f,36f,5f);rect(37f,14f,19f,36f,5f);ln(23f,32f,41f,32f)}
            "safety"->{poly(32f to 6f,58f to 53f,6f to 53f,closed=true);ln(32f,22f,32f,38f);circ(32f,45f,1.6f,2f)}
            else->rect(10f,10f,44f,44f,7f)
        }
    }
}

@Composable
private fun CockpitBackdrop(modifier:Modifier){
    Canvas(modifier){
        drawRect(bg)
        drawRect(Brush.radialGradient(listOf(Color(0xFF302617),Color(0xFF171615),Color(0xFF08090C)),center=Offset(size.width*.51f,size.height*.38f),radius=size.width*.60f))
        val y=size.height*.83f
        drawOval(Brush.verticalGradient(listOf(Color(0xFF202129),Color(0xFF090A0E)),y,size.height),topLeft=Offset(-size.width*.08f,y),size=Size(size.width*1.16f,size.height*.42f))
        drawOval(gold.copy(alpha=.25f),topLeft=Offset(-size.width*.08f,y),size=Size(size.width*1.16f,size.height*.42f),style=Stroke(1.4.dp.toPx()))
        for(i in 1..14){val x=size.width*i/15f;drawLine(gold.copy(alpha=.065f),Offset(x,y+size.height*.045f),Offset(x,size.height),1.dp.toPx())}
    }
}

@Composable
private fun HeaderButton(kind:String,label:String,side:Float,color:Color=gold,onClick:()->Unit){
    CockpitSurface(Modifier.size(side.dp).clickable(onClick=onClick).semantics{contentDescription=label}){
        CockpitIcon(kind,color,Modifier.align(Alignment.Center).size((side*.51f).dp))
    }
}
@Composable
private fun CockpitHeader(lang:String,s:Float,compact:Boolean,onAction:(String)->Unit,modifier:Modifier){
    Row(modifier,verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
        val side=if(compact)40f else (46f*s).coerceIn(40f,69f)
        HeaderButton("phone",CockpitWords.text(lang,"phone"),side){onAction("phone")}
        Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
            Text("RaSaSeR",color=gold,fontSize=(if(compact)27f else (36*s).coerceIn(24f,54f)).sp,fontWeight=FontWeight.Black,
                letterSpacing=(if(compact)1f else 2.7f).sp,maxLines=1,overflow=TextOverflow.Ellipsis,
                style=TextStyle(lineHeight=(if(compact)27f else (36*s).coerceIn(24f,54f)).sp,shadow=Shadow(Color(0xFF866321),Offset(0f,2.7f*s),1.5f*s)))
            Text("CAR LAUNCHER PREMIUM",color=gold,fontSize=(if(compact)8f else (12.4f*s).coerceAtLeast(9f)).sp,
                fontWeight=FontWeight.Bold,lineHeight=(if(compact)9f else (12.4f*s).coerceAtLeast(9f)).sp,letterSpacing=(if(compact).4f else 1.8f).sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        HeaderButton("bluetooth","Bluetooth",side,Color(0xFF65ABFF)){onAction("bluetooth")}
        if(!compact)HeaderButton("sun",CockpitWords.text(lang,"weather"),side){onAction("weather")}
        HeaderButton("settings",CockpitWords.text(lang,"settings"),side){onAction("settings")}
    }
}

@Composable
private fun ConnectionRow(title:String,detail:String,status:String,kind:String,ready:Boolean,s:Float,modifier:Modifier,onClick:()->Unit){
    val shape=RoundedCornerShape(10.dp)
    Row(modifier.fillMaxWidth().clip(shape).background(if(ready)Color(0xFF101E1A) else Color(0xFF101319))
        .border(1.dp,if(ready)teal.copy(alpha=.5f) else edge,shape).clickable(onClick=onClick).padding(horizontal=(8*s).dp,vertical=2.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy((6*s).dp)){
        CockpitIcon(kind,if(ready)teal else gold,Modifier.size((28*s).coerceAtLeast(20f).dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.Center){
            CockpitText(title,16*s,Color.White,true)
            CockpitText(detail,12*s,muted)
        }
        val tone=if(ready)teal else gold
        Box(Modifier.clip(RoundedCornerShape(20.dp)).border(1.dp,tone.copy(alpha=.50f),RoundedCornerShape(20.dp)).padding(horizontal=(6*s).dp,vertical=3.dp)){
            CockpitText(status,10*s,tone,true)
        }
    }
}
@Composable
private fun ConnectionsPanel(m:CockpitState,s:Float,onAction:(String)->Unit,modifier:Modifier){
    val w:(String)->String={CockpitWords.text(m.lang,it)}
    CockpitSurface(modifier){
        Column(Modifier.fillMaxSize().padding((10*s).coerceAtLeast(6f).dp),verticalArrangement=Arrangement.spacedBy((5*s).coerceAtLeast(3f).dp)){
            CockpitText(w("connection"),15*s,gold,true)
            CockpitText(if(m.scanning)w("scan") else if(m.receiverCandidates>0)w("candidates")+" · "+m.receiverCandidates else w("select"),12*s,muted)
            Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFF30343D),RoundedCornerShape(4.dp))){
                Box(Modifier.fillMaxWidth(if(m.scanning).27f else 1f).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color(0xFF8D6A2B),gold)),RoundedCornerShape(4.dp)))
            }
            ConnectionRow("Apple CarPlay",m.carPlay?:w("select"),if(m.carPlay!=null)w("receiverReady") else w("choose"),"phone",m.carPlay!=null,s,Modifier.weight(1f)){onAction("carplay")}
            ConnectionRow("Android Auto",m.androidAuto?:w("select"),if(m.androidAuto!=null)w("receiverReady") else w("choose"),"navigation",m.androidAuto!=null,s,Modifier.weight(1f)){onAction("androidAuto")}
            ConnectionRow(PremiumUiRules.label(m.lang,"standalone"),w("standaloneDesc"),w("ready"),"apps",true,s,Modifier.weight(1f)){onAction("connections")}
            CockpitText(if(m.phoneGps)w("phoneGps")+" · "+w("ready") else w("separate"),11*s,muted,modifier=Modifier.fillMaxWidth().clickable{onAction("connections")}.padding(top=1.dp),lines=2)
        }
    }
}

@Composable
private fun SpeedDial(m:CockpitState,onAction:(String)->Unit,modifier:Modifier){
    BoxWithConstraints(modifier.clickable{onAction("gps")}.semantics{contentDescription=CockpitWords.text(m.lang,"gpsSpeed")},contentAlignment=Alignment.Center){
        val dial=(minOf(maxWidth,maxHeight)*.99f)
        val d=dial.value
        Canvas(Modifier.size(dial)){
            val r=size.minDimension*.47f
            val c=center
            drawCircle(Brush.radialGradient(listOf(Color(0xFF252A34),Color(0xFF171A22),Color(0xFF101218)),c,r),r,c)
            drawCircle(gold.copy(alpha=.46f),r,c,style=Stroke(2.2.dp.toPx()))
            drawCircle(gold.copy(alpha=.18f),r*.96f,c,style=Stroke(1.dp.toPx()))
            val arcR=r*.79f
            val tl=Offset(c.x-arcR,c.y-arcR)
            val sz=Size(arcR*2,arcR*2)
            val stroke=r*.105f
            drawArc(Color(0xFF303540),135f,270f,false,tl,sz,style=Stroke(stroke,cap=StrokeCap.Round))
            if(m.speedValid){
                val fraction=CockpitLayoutRules.gaugeFraction(m.speed,true)
                drawArc(Brush.sweepGradient(listOf(Color(0xFFC79536),gold,Color(0xFFBF943F),gold),c),135f,270*fraction.coerceAtLeast(.009f),false,tl,sz,style=Stroke(stroke,cap=StrokeCap.Round))
            }
            for(i in 0..48){
                val a=Math.toRadians(135.0+i*270.0/48.0)
                val inner=r*(if(i%12==0).60f else .65f)
                val outer=r*.72f
                val co=cos(a).toFloat();val si=sin(a).toFloat()
                drawLine(gold.copy(alpha=if(m.speedValid && i/48f<=CockpitLayoutRules.gaugeFraction(m.speed,true))1f else .54f),Offset(c.x+co*inner,c.y+si*inner),Offset(c.x+co*outer,c.y+si*outer),if(i%12==0)1.8.dp.toPx() else 1.dp.toPx())
            }
            val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{
                color=android.graphics.Color.rgb(171,176,190);textAlign=android.graphics.Paint.Align.CENTER
                textSize=r*.108f;typeface=android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL)
            }
            for(i in 0..4){
                val a=Math.toRadians(135.0+i*67.5)
                val x=c.x+cos(a).toFloat()*r*.90f
                val y=c.y+sin(a).toFloat()*r*.90f-(paint.ascent()+paint.descent())/2
                drawContext.canvas.nativeCanvas.drawText((i*60).toString(),x,y,paint)
            }
        }
        Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
            CockpitText(CockpitWords.text(m.lang,"gpsSpeed"),(d*.067f).coerceIn(10f,25f),gold,true)
            Text(if(m.speedValid)(if(m.estimatedSpeed)"~" else "")+m.speed.coerceAtLeast(0) else "—",color=Color.White,fontWeight=FontWeight.Black,fontSize=(d*.285f).coerceIn(35f,104f).sp,
                maxLines=1,style=TextStyle(lineHeight=(d*.30f).sp),textAlign=TextAlign.Center)
            CockpitText("km/h",(d*.077f).coerceIn(11f,28f),muted,true)
            Spacer(Modifier.height((d*.024f).dp))
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                CockpitText((if(m.gps)"● " else "○ ")+(if(m.phoneGps)"PHONE GPS" else "GPS"),(d*.047f).coerceIn(9f,17f),if(m.gps)gold else muted,true)
                CockpitText((if(m.net)"● " else "○ ")+"NET",(d*.047f).coerceIn(9f,17f),if(m.net)gold else muted,true)
            }
        }
    }
}
@Composable
private fun LimitCard(m:CockpitState,s:Float,onClick:()->Unit,modifier:Modifier){
    CockpitSurface(modifier.clickable(onClick=onClick)){
        Row(Modifier.fillMaxSize().padding(horizontal=(10*s).coerceAtLeast(6f).dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy((10*s).dp)){
            val sign=(51*s).coerceIn(34f,74f)
            Box(Modifier.size(sign.dp).clip(CircleShape).background(Color(0xFFFDFDFD)).border((sign*.09f).dp,Color(0xFFE83C40),CircleShape),contentAlignment=Alignment.Center){
                Text(m.limit?.let{(if(m.limitEstimated)"~" else "")+it} ?: "—",color=Color(0xFF15181E),fontWeight=FontWeight.Black,fontSize=(sign*.38f).sp,maxLines=1)
            }
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.Center){
                CockpitText(CockpitWords.text(m.lang,"speedLimit"),15*s,gold,true)
                CockpitText(m.limit?.let{(if(m.limitEstimated)"~" else "")+it+" km/h"}?:CockpitWords.text(m.lang,"noLimit"),20*s,Color.White,true)
                if(m.limitCached)CockpitText(CockpitWords.text(m.lang,"cached"),10*s,muted)
            }
        }
    }
}

@Composable
private fun AlertChip(label:String,enabled:Boolean,available:Boolean,s:Float,modifier:Modifier,onClick:()->Unit){
    val tone=if(enabled && available)teal else muted
    val shape=RoundedCornerShape(8.dp)
    Row(modifier.clip(shape).background(if(enabled && available)Color(0xFF101F1B)else Color(0xFF13161D)).border(1.dp,tone.copy(alpha=.44f),shape).clickable(onClick=onClick)
        .padding(horizontal=(7*s).coerceAtLeast(4f).dp,vertical=2.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
        CockpitIcon(if(enabled && available)"speaker" else "mute",tone,Modifier.size((19*s).coerceAtLeast(14f).dp))
        CockpitText(label,12.5f*s,if(available)Color.White else muted,true,modifier=Modifier.weight(1f),lines=2)
    }
}

@Composable
private fun VoiceCard(m:CockpitState,s:Float,onAction:(String)->Unit,modifier:Modifier){
    val w:(String)->String={CockpitWords.text(m.lang,it)}
    CockpitSurface(modifier){
      BoxWithConstraints(Modifier.fillMaxSize()){
        val compact=maxHeight<135.dp
        Column(Modifier.fillMaxSize().padding((9*s).coerceAtLeast(5f).dp),verticalArrangement=Arrangement.spacedBy((5*s).coerceAtLeast(3f).dp)){
            Row(Modifier.fillMaxWidth().clickable{onAction("voice")},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
                CockpitIcon("wave",gold,Modifier.size((23*s).coerceAtLeast(16f).dp))
                CockpitText("RaSaSeR AI · "+w(if(m.voiceActive)"voiceRequested" else "voiceReady"),13.7f*s,gold,true,modifier=Modifier.weight(1f))
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF101319)).border(1.dp,edge,RoundedCornerShape(8.dp)).clickable{onAction("voice")}.padding(horizontal=(7*s).dp,vertical=3.dp)){
                CockpitText(if(m.transcript.isBlank())"“"+w("example")+"”" else "“"+m.transcript+"”",14*s,Color.White,true)
                if(!compact)CockpitText(if(m.response.isNotBlank())m.response else w("exampleLabel"),11*s,muted)
            }
            Row(Modifier.fillMaxWidth().weight(1f),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                AlertChip(w("speed"),CockpitLayoutRules.warningEnabled(m.voiceFlags,"alertSpeed"),true,s,Modifier.weight(1f).fillMaxHeight()){onAction("alertSpeed")}
                AlertChip(w("traffic")+" · "+w("noData"),false,false,s,Modifier.weight(1f).fillMaxHeight()){onAction("alertTraffic")}
            }
            Row(Modifier.fillMaxWidth().weight(1f),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                AlertChip(w("junction"),CockpitLayoutRules.warningEnabled(m.voiceFlags,"alertJunction"),true,s,Modifier.weight(1f).fillMaxHeight()){onAction("alertJunction")}
                AlertChip(w("highway"),CockpitLayoutRules.warningEnabled(m.voiceFlags,"alertHighway"),true,s,Modifier.weight(1f).fillMaxHeight()){onAction("alertHighway")}
            }
        }
      }
    }
}

private data class Shortcut(val key:String,val icon:String,val title:String,val desc:String)
@Composable
private fun ShortcutTile(tile:Shortcut,s:Float,modifier:Modifier,onAction:(String)->Unit){
    val focused=tile.key=="voice"
    CockpitSurface(modifier.clickable{onAction(tile.key)},focused){
        Column(Modifier.fillMaxSize().padding(4.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
            CockpitIcon(tile.icon,gold,Modifier.size((35*s).coerceIn(24f,54f).dp))
            Spacer(Modifier.height((4*s).dp))
            CockpitText(tile.title,16.5f*s,Color.White,true,lines=2,align=TextAlign.Center)
            CockpitText(tile.desc,12*s,muted,align=TextAlign.Center)
        }
    }
}
@Composable
private fun CockpitDock(m:CockpitState,s:Float,compact:Boolean,modifier:Modifier,onAction:(String)->Unit){
    val items=listOf(Triple("home","home",m.homeTitle),Triple("voice","mic","RaSaSeR AI"),Triple("apps","apps",m.appsTitle),Triple("vehicle","navigation",m.vehicleTitle))
    Row(modifier,horizontalArrangement=Arrangement.spacedBy(6.dp)){
        items.forEach{(key,icon,title)->
            CockpitSurface(Modifier.weight(1f).fillMaxHeight().clickable{onAction(key)},true){
                if(compact){
                    Column(Modifier.fillMaxSize().padding(3.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                        CockpitIcon(icon,gold,Modifier.size(23.dp))
                        CockpitText(title,11f,Color.White,true,lines=2,align=TextAlign.Center)
                    }
                }else Row(Modifier.fillMaxSize().padding(4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
                    CockpitIcon(icon,gold,Modifier.size((26*s).coerceAtLeast(22f).dp))
                    Spacer(Modifier.width(5.dp));CockpitText(title,16*s,Color.White,true,align=TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun LegacyPremiumCockpit(m:CockpitState,scrollState:ScrollState,onAction:(String)->Unit,modifier:Modifier=Modifier){
    BoxWithConstraints(modifier.fillMaxSize()){
        val screenWidth=maxWidth
        val layout=CockpitLayoutRules.measure(screenWidth.value,maxHeight.value)
        val s=layout.scale
        val gap=layout.gap.dp
        val w:(String)->String={CockpitWords.text(m.lang,it)}
        val tiles=listOf(Shortcut("map","map",w("map"),"Google Maps"),Shortcut("navigation","navigation",w("navigation"),"Google Maps"),
            Shortcut("music","music",m.musicTitle,w("localMusic")),Shortcut("radio","radio",m.radioTitle,m.station),Shortcut("tv","tv",m.tvTitle,w("live")),Shortcut("voice","mic","RaSaSeR AI",w("assistant")))
        CockpitBackdrop(Modifier.matchParentSize())
        Column(Modifier.fillMaxSize().padding(layout.padding.dp),verticalArrangement=Arrangement.spacedBy(gap)){
            CockpitHeader(m.lang,s,screenWidth<560.dp,onAction,Modifier.fillMaxWidth().height(layout.header.dp))
            if(layout.wide){
                Row(Modifier.fillMaxWidth().weight(1f),horizontalArrangement=Arrangement.spacedBy(gap)){
                    ConnectionsPanel(m,s,onAction,Modifier.weight(1.04f).fillMaxHeight())
                    Column(Modifier.weight(.94f).fillMaxHeight(),horizontalAlignment=Alignment.CenterHorizontally){
                        SpeedDial(m,onAction,Modifier.weight(1f).fillMaxWidth())
                        Row(Modifier.fillMaxWidth().clickable{onAction("safety")}.padding(1.dp),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
                            CockpitIcon("safety",gold,Modifier.size((17*s).coerceAtLeast(14f).dp));Spacer(Modifier.width(3.dp))
                            CockpitText(m.safetySummary,10.5f*s,muted,modifier=Modifier.weight(1f,false),align=TextAlign.Center)
                        }
                    }
                    Column(Modifier.weight(1.04f).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(gap)){
                        LimitCard(m,s,{onAction("limit")},Modifier.fillMaxWidth().weight(.32f))
                        VoiceCard(m,s,onAction,Modifier.fillMaxWidth().weight(.68f))
                    }
                }
                Row(Modifier.fillMaxWidth().height(layout.shortcuts.dp),horizontalArrangement=Arrangement.spacedBy(gap)){
                    tiles.forEach{tile->ShortcutTile(tile,s,Modifier.weight(1f).fillMaxHeight(),onAction)}
                }
            }else{
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scrollState),verticalArrangement=Arrangement.spacedBy(gap)){
                    SpeedDial(m,onAction,Modifier.fillMaxWidth().height(206.dp))
                    CockpitText(m.safetySummary,12f,gold,true,Modifier.fillMaxWidth().clickable{onAction("safety")}.padding(5.dp),align=TextAlign.Center,lines=2)
                    ConnectionsPanel(m,.95f,onAction,Modifier.fillMaxWidth().height(239.dp))
                    LimitCard(m,.95f,{onAction("limit")},Modifier.fillMaxWidth().height(76.dp))
                    VoiceCard(m,.95f,onAction,Modifier.fillMaxWidth().height(168.dp))
                    tiles.chunked(if(screenWidth>=540.dp)3 else 2).forEach{row->
                        Row(Modifier.fillMaxWidth().height(layout.shortcuts.dp),horizontalArrangement=Arrangement.spacedBy(gap)){
                            row.forEach{tile->ShortcutTile(tile,.95f,Modifier.weight(1f).fillMaxHeight(),onAction)}
                        }
                    }
                }
            }
            CockpitDock(m,s,!layout.wide,Modifier.fillMaxWidth().height(layout.dock.dp),onAction)
        }
    }
}

// V531: high-contrast, native offline 3D artwork; existing engines own every action.
private data class TileTone(val light:Color,val middle:Color,val dark:Color)
private val navyTone=TileTone(Color(0xFF64D5FF),Color(0xFF15447D),Color(0xFF0C1E3A))
private val violetTone=TileTone(Color(0xFFD3A2FF),Color(0xFF50288B),Color(0xFF211337))
private val roseTone=TileTone(Color(0xFFFFA0C7),Color(0xFF88334B),Color(0xFF351525))
private val amberTone=TileTone(Color(0xFFFFD771),Color(0xFF8B5A21),Color(0xFF33230E))
private val aquaTone=TileTone(Color(0xFF76F4DC),Color(0xFF176A65),Color(0xFF0D302F))
private val greenTone=TileTone(Color(0xFFA1F584),Color(0xFF315D35),Color(0xFF152B20))

private fun homeLabel(lang:String,key:String):String{
    val i=when(lang){"tr"->0;"de"->2;"es"->3;"ar"->4;"ja"->5;else->1}
    return when(key){
        "prev"->listOf("Önceki","Previous","Zurück","Anterior","السابق","前へ")
        "next"->listOf("Sonraki","Next","Weiter","Siguiente","التالي","次へ")
        "play"->listOf("Oynat","Play","Abspielen","Reproducir","تشغيل","再生")
        "pause"->listOf("Duraklat","Pause","Pause","Pausa","إيقاف مؤقت","一時停止")
        "favorite"->listOf("Favoriye ekle veya çıkar","Toggle favorite","Favorit umschalten","Alternar favorito","تبديل المفضلة","お気に入り切替")
        "weather"->listOf("Hava durumu","Weather","Wetter","Tiempo","الطقس","天気")
        "connections"->listOf("Bağlantılar","Connections","Verbindungen","Conexiones","الاتصالات","接続")
        "voice"->listOf("Sesli asistan","Voice assistant","Sprachassistent","Asistente de voz","مساعد صوتي","音声アシスタント")
        "addApp"->listOf("Kısayol ekle","Add shortcut","Verknüpfung hinzufügen","Añadir acceso directo","إضافة اختصار","ショートカット追加")
        "apps"->listOf("Uygulamalar","Apps","Apps","Aplicaciones","التطبيقات","アプリ")
        "navigation"->listOf("Navigasyon","Navigation","Navigation","Navegación","الملاحة","ナビ")
        else->listOf(key,key,key,key,key,key)
    }[i]
}

@Composable
private fun VolumeTile(modifier:Modifier,tone:TileTone,content:@Composable BoxScope.()->Unit){
    val shape=RoundedCornerShape(17.dp)
    Box(modifier.shadow(6.dp,shape,clip=false).clip(shape)
        .background(Brush.linearGradient(listOf(tone.middle.copy(alpha=.98f),tone.dark,Color(0xFF10141C))))
        .border(1.dp,Brush.verticalGradient(listOf(tone.light.copy(alpha=.62f),tone.middle,tone.light.copy(alpha=.16f))),shape)){
        Canvas(Modifier.matchParentSize()){
            drawRect(Brush.radialGradient(listOf(tone.light.copy(alpha=.21f),Color.Transparent),Offset(size.width*.17f,0f),size.width*.88f))
            drawLine(Color.White.copy(alpha=.10f),Offset(size.width*.11f,2.dp.toPx()),Offset(size.width*.86f,2.dp.toPx()),1.dp.toPx(),StrokeCap.Round)
        }
        content()
    }
}

/** Dimensional, shaded vector-style artwork drawn locally, no image downloads or emoji glyphs. */
@Composable
private fun DimensionalIcon(kind:String,tone:TileTone,modifier:Modifier=Modifier){
    Canvas(modifier){
        val u=size.minDimension/100f
        if(u<=0f)return@Canvas
        val o=Offset(center.x-50*u,center.y-50*u)
        fun p(x:Float,y:Float)=o+Offset(x*u,y*u)
        fun sz(w:Float,h:Float)=Size(w*u,h*u)
        fun metal(x:Float,y:Float,w:Float,h:Float,r:Float,light:Color,dark:Color){
            drawRoundRect(Color.Black.copy(alpha=.48f),p(x+2,y+5),sz(w,h),CornerRadius(r*u))
            drawRoundRect(Brush.linearGradient(listOf(light,dark,dark),p(x,y),p(x+w,y+h)),p(x,y),sz(w,h),CornerRadius(r*u))
            drawRoundRect(light.copy(alpha=.7f),p(x,y),sz(w,h),CornerRadius(r*u),style=Stroke(1.5f*u))
            drawLine(Color.White.copy(alpha=.55f),p(x+r,y+2),p(x+w-r,y+2),1.6f*u,StrokeCap.Round)
        }
        fun disk(x:Float,y:Float,r:Float,light:Color,dark:Color){
            drawCircle(Color.Black.copy(alpha=.42f),r*u,p(x+1,y+4))
            drawCircle(Brush.radialGradient(listOf(light,dark),p(x-r*.36f,y-r*.40f),r*1.65f*u),r*u,p(x,y))
            drawCircle(light.copy(alpha=.7f),r*u,p(x,y),style=Stroke(u))
        }
        fun path(vararg xy:Pair<Float,Float>):Path=Path().apply{
            moveTo(p(xy[0].first,xy[0].second).x,p(xy[0].first,xy[0].second).y)
            xy.drop(1).forEach{(x,y)->lineTo(p(x,y).x,p(x,y).y)}
            close()
        }
        fun line(x:Float,y:Float,xx:Float,yy:Float,col:Color,width:Float=3f)=drawLine(col,p(x,y),p(xx,yy),width*u,StrokeCap.Round)
        val silver=Color(0xFFF5F7FF)
        val ink=Color(0xFF101724)
        when(kind){
            "tv"->{
                metal(8f,14f,84f,62f,12f,tone.light,Color(0xFF192C64))
                metal(14f,19f,72f,49f,7f,Color(0xFFB7F4FF),Color(0xFF15396E))
                drawRoundRect(Brush.linearGradient(listOf(Color(0xFF0F4997),Color(0xFF193177),Color(0xFF101D3A)),p(17f,22f),p(82f,65f)),p(17f,22f),sz(66f,43f),CornerRadius(6*u))
                val play=path(42f to 30f,62f to 44f,42f to 58f)
                drawPath(play,Brush.linearGradient(listOf(Color.White,tone.light),p(42f,30f),p(62f,58f)))
                metal(41f,74f,18f,9f,3f,silver,Color(0xFF4D5271))
                metal(28f,82f,44f,5f,2f,tone.light,Color(0xFF333B59))
            }
            "radio"->{
                line(18f,33f,62f,9f,silver,3f)
                disk(63f,8f,3.5f,silver,Color(0xFF606C81))
                metal(8f,29f,84f,55f,12f,tone.light,Color(0xFF4E306E))
                metal(15f,36f,45f,15f,4f,Color(0xFFBBEAF0),Color(0xFF203A66))
                for(i in 0..6)line(20f+i*5f,40f,20f+i*5f,46f,Color(0xFFECFCFF),1.1f)
                for(y in 0..2)for(x in 0..6)disk(19f+x*5.3f,60f+y*5f,1.35f,Color(0xFF22213D),Color(0xFF15182A))
                disk(74f,59f,11f,silver,Color(0xFF424463))
                disk(74f,59f,7f,tone.light,tone.dark)
                disk(74f,59f,2f,silver,Color(0xFF8994B5))
            }
            "music"->{
                disk(50f,51f,37f,tone.light,tone.dark)
                disk(50f,51f,29f,Color(0xFF6D274A),Color(0xFF271528))
                drawCircle(Color.White.copy(alpha=.3f),26*u,p(50f,51f),style=Stroke(u))
                val note=path(43f to 25f,72f to 19f,72f to 57f,64f to 57f,64f to 34f,51f to 37f,51f to 68f,43f to 68f)
                drawPath(note,Brush.linearGradient(listOf(silver,tone.light,tone.middle),p(30f,20f),p(80f,80f)))
                disk(42f,69f,11f,silver,tone.middle);disk(64f,57f,10f,silver,tone.middle)
            }
            "weather"->{
                for(i in 0..7){val a=i*Math.PI/4;line(39f+cos(a).toFloat()*28,37f+sin(a).toFloat()*28,39f+cos(a).toFloat()*36,37f+sin(a).toFloat()*36,tone.light,4f)}
                disk(39f,37f,23f,Color(0xFFFFF4AD),Color(0xFFE28D24))
                disk(37f,67f,15f,silver,Color(0xFF9FAED3))
                disk(57f,57f,22f,silver,Color(0xFF7C9DCE))
                disk(76f,68f,14f,silver,Color(0xFF9BB3DA))
                metal(23f,66f,66f,19f,10f,silver,Color(0xFF8FAAD1))
            }
            "apps"->{
                val hues=listOf(Color(0xFF91EDFF),Color(0xFFC7A7FF),Color(0xFFFFCB72),Color(0xFF91F1C0))
                for(y in 0..1)for(x in 0..1){val k=y*2+x;metal(13f+x*40f,12f+y*40f,34f,34f,8f,hues[k],tone.dark)}
            }
            else->{
                metal(10f,12f,80f,76f,19f,Color(0xFFB8F8A4),Color(0xFF124D3E))
                drawRoundRect(Brush.linearGradient(listOf(Color(0xFF216F52),Color(0xFF0B3E39)),p(17f,19f),p(83f,82f)),p(16f,18f),sz(68f,64f),CornerRadius(13*u))
                line(22f,63f,42f,42f,Color(0xFF92B995),6f);line(42f,42f,60f,63f,Color(0xFF92B995),6f)
                line(60f,63f,78f,43f,Color(0xFF92B995),6f)
                val pointer=path(51f to 24f,75f to 73f,51f to 60f,27f to 73f)
                drawPath(pointer,Color.Black.copy(alpha=.5f),style=Stroke(5*u,join=StrokeJoin.Round))
                drawPath(pointer,Brush.linearGradient(listOf(Color.White,Color(0xFF9CFFE0),tone.light),p(35f,27f),p(75f,74f)))
            }
        }
    }
}

@Composable
private fun HomeControl(lang:String,kind:String,action:String,onAction:(String)->Unit,enabled:Boolean=true,selected:Boolean=false,modifier:Modifier=Modifier){
    val shape=RoundedCornerShape(10.dp)
    val label=homeLabel(lang,if(kind=="star"||kind=="starFilled")"favorite" else kind)
    Box(modifier.heightIn(min=44.dp).clip(shape)
        .background(if(selected)gold.copy(alpha=.21f)else Color.Black.copy(alpha=.28f))
        .border(1.dp,if(selected)gold.copy(alpha=.75f)else Color.White.copy(alpha=.14f),shape)
        .clickable(enabled=enabled){onAction(action)}.semantics{contentDescription=label},contentAlignment=Alignment.Center){
        CockpitIcon(kind,if(!enabled)Color(0xFF676D7C) else if(selected)gold else Color.White,Modifier.size(25.dp))
    }
}

@Composable
private fun MediaTile(m:CockpitState,tv:Boolean,modifier:Modifier,onAction:(String)->Unit){
    val tone=if(tv)navyTone else violetTone
    val key=if(tv)"tv" else "radio"
    val title=if(tv)m.tvTitle else m.radioTitle
    val detail=if(tv)m.tvHome.title else m.station
    val active=if(tv)m.tvHome.active else m.radioActive
    val favorite=if(tv)m.tvHome.favorite else m.radioFavorite
    val canFavorite=if(tv)m.tvHome.hasChannel else m.radioReady
    val status=if(tv)m.tvHome.status else m.radioStatus
    VolumeTile(modifier,tone){
        Column(Modifier.fillMaxSize().padding(5.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
            Row(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable{onAction(key)}.padding(horizontal=3.dp),verticalAlignment=Alignment.CenterVertically){
                DimensionalIcon(key,tone,Modifier.weight(.40f).fillMaxHeight())
                Column(Modifier.weight(.60f).padding(start=3.dp),verticalArrangement=Arrangement.Center){
                    CockpitText(title,18f,Color.White,true,lines=1)
                    if(detail.isNotBlank())CockpitText(detail,12.5f,Color(0xFFE4E7F6),lines=1)
                    if(status.isNotBlank())CockpitText(status,10.5f,tone.light,lines=1)
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)){
                HomeControl(m.lang,"prev",key+"Previous",onAction,modifier=Modifier.weight(1f))
                HomeControl(m.lang,if(active)"pause" else "play",key+"Toggle",onAction,modifier=Modifier.weight(1f))
                HomeControl(m.lang,"next",key+"Next",onAction,modifier=Modifier.weight(1f))
                HomeControl(m.lang,if(favorite)"starFilled" else "star",key+"Favorite",onAction,enabled=canFavorite,selected=favorite,modifier=Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AppTile(key:String,title:String,sub:String,tone:TileTone,modifier:Modifier,onAction:(String)->Unit){
    VolumeTile(modifier.clickable{onAction(key)}.semantics{contentDescription=title},tone){
        Column(Modifier.fillMaxSize().padding(4.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
            DimensionalIcon(key,tone,Modifier.weight(1f).fillMaxWidth())
            CockpitText(title,13.5f,Color.White,true,lines=1,align=TextAlign.Center)
            if(sub.isNotBlank())CockpitText(sub,12f,tone.light,true,align=TextAlign.Center)
        }
    }
}

@Composable
private fun LargeDigitalSpeed(m:CockpitState,modifier:Modifier,onAction:(String)->Unit){
    VolumeTile(modifier,TileTone(gold,Color(0xFF4B3A21),Color(0xFF171713))){
        BoxWithConstraints(Modifier.fillMaxSize().padding(7.dp)){
            val displayed=if(m.speedValid)(if(m.estimatedSpeed)"~" else "")+m.speed.coerceAtLeast(0) else "—"
            val digits=minOf(maxWidth.value/(displayed.length.coerceAtLeast(2)*.66f),maxHeight.value*.48f).coerceIn(35f,220f)
            Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.SpaceBetween){
                Row(Modifier.fillMaxWidth().clickable{onAction("gps")}.padding(2.dp),horizontalArrangement=Arrangement.Center){
                    CockpitText((if(m.gps)"● " else "○ ")+(if(m.phoneGps)"PHONE GPS" else "GPS"),11f,if(m.gps)teal else muted,true)
                    Spacer(Modifier.width(7.dp))
                    CockpitText(if(m.net)"● NET" else "○ NET",11f,if(m.net)teal else muted,true)
                }
                Column(Modifier.fillMaxWidth().weight(1f).clickable{onAction("gps")},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                    Text(displayed,color=Color.White,fontSize=digits.sp,lineHeight=(digits*1.04f).sp,fontFamily=FontFamily.Monospace,fontWeight=FontWeight.Black,maxLines=1,overflow=TextOverflow.Clip,
                        style=TextStyle(shadow=Shadow(gold.copy(alpha=.38f),Offset(0f,1f),10f)),textAlign=TextAlign.Center)
                    CockpitText("km/h",(digits*.19f).coerceIn(13f,28f),gold,true)
                    Spacer(Modifier.height(4.dp))
                    Canvas(Modifier.fillMaxWidth(.78f).height(5.dp)){
                        drawRoundRect(Color(0xFF333239),cornerRadius=CornerRadius(5.dp.toPx()))
                        val fraction=CockpitLayoutRules.gaugeFraction(m.speed,m.speedValid)
                        if(fraction>0f)drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFFFD15F),Color(0xFFFFA143))),size=Size(size.width*fraction,size.height),cornerRadius=CornerRadius(5.dp.toPx()))
                    }
                }
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    Box(Modifier.size(35.dp).clip(CircleShape).background(Color.White).border(4.dp,Color(0xFFDC343C),CircleShape).clickable{onAction("limit")},contentAlignment=Alignment.Center){
                        CockpitText(m.limit?.let{(if(m.limitEstimated)"~" else "")+it}?:"—",if(m.limitEstimated)12f else 15f,Color(0xFF141414),true)
                    }
                    Row(Modifier.weight(1f).clickable{onAction("safety")},verticalAlignment=Alignment.CenterVertically){
                        CockpitIcon("safety",gold,Modifier.size(19.dp));Spacer(Modifier.width(3.dp))
                        CockpitText((if(m.limitCached)CockpitWords.text(m.lang,"cached")+" · " else "")+m.safetySummary,10.5f,Color(0xFFE4DFCF),lines=2)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(m:CockpitState,modifier:Modifier,onAction:(String)->Unit){
    Row(modifier,verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
        Text("RaSaSeR",modifier=Modifier.weight(1f).clickable{onAction("home")},color=gold,fontSize=23.sp,fontWeight=FontWeight.Black,maxLines=1,overflow=TextOverflow.Ellipsis)
        if(m.clock.isNotBlank())CockpitText(m.clock,17f,Color.White,true)
        HeaderButton("bluetooth","Bluetooth",40f,Color(0xFF65ABFF)){onAction("bluetooth")}
        HeaderButton("link",homeLabel(m.lang,"connections"),40f){onAction("connections")}
        HeaderButton("settings",CockpitWords.text(m.lang,"settings"),40f){onAction("settings")}
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeDock(m:CockpitState,modifier:Modifier,onAction:(String)->Unit){
    val listState=rememberLazyListState()
    LaunchedEffect(m.dockApps.size){
        if(m.dockApps.isNotEmpty())listState.scrollToItem(m.dockApps.lastIndex)
    }
    Row(modifier,horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.CenterVertically){
        CockpitSurface(Modifier.width(56.dp).fillMaxHeight().clickable{onAction("phone")}
            .semantics{contentDescription=CockpitWords.text(m.lang,"phone")}){
            CockpitIcon("phone",gold,Modifier.align(Alignment.Center).size(26.dp))
        }
        CockpitSurface(Modifier.weight(1f).fillMaxHeight().clickable{onAction("voice")}
            .semantics{contentDescription=homeLabel(m.lang,"voice")},highlight=true){
            BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
                val wideLabel=maxWidth>=112.dp
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
                    CockpitIcon("mic",if(m.voiceActive)teal else gold,Modifier.size(30.dp))
                    if(wideLabel){
                        Spacer(Modifier.width(7.dp))
                        CockpitText("RaSaSeR AI",17f,Color.White,true)
                    }
                }
            }
        }
        if(m.dockApps.isNotEmpty()){
            LazyRow(
                modifier=Modifier.weight(1.15f).fillMaxHeight(),state=listState,
                horizontalArrangement=Arrangement.spacedBy(5.dp),
                verticalAlignment=Alignment.CenterVertically
            ){
                items(m.dockApps,key={it.pkg}){app->
                    CockpitSurface(Modifier.width(54.dp).fillMaxHeight().combinedClickable(
                        onClick={onAction("dockLaunch:"+app.pkg)},
                        onLongClick={onAction("dockRemove:"+app.pkg)}
                    ).semantics{contentDescription=app.label}){
                        Image(app.icon,contentDescription=null,modifier=Modifier.align(Alignment.Center).size(39.dp))
                    }
                }
            }
        }
        CockpitSurface(Modifier.width(56.dp).fillMaxHeight().clickable{onAction("dockAdd")}
            .semantics{contentDescription=homeLabel(m.lang,"addApp")}){
            CockpitIcon("plus",gold,Modifier.align(Alignment.Center).size(30.dp))
        }
    }
}

@Composable
fun PremiumCockpit(m:CockpitState,scrollState:ScrollState,onAction:(String)->Unit,modifier:Modifier=Modifier){
    BoxWithConstraints(modifier.fillMaxSize()){
        val width=maxWidth
        val metrics=CockpitLayoutRules.measure(width.value,maxHeight.value)
        val gap=metrics.gap.dp
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0xFF171B22),Color(0xFF07090D)))))
        Column(Modifier.fillMaxSize().padding(metrics.padding.dp),verticalArrangement=Arrangement.spacedBy(gap)){
            HomeHeader(m,Modifier.fillMaxWidth().height(44.dp),onAction)
            if(metrics.wide){
                Row(Modifier.fillMaxWidth().weight(1f),horizontalArrangement=Arrangement.spacedBy(gap)){
                    LargeDigitalSpeed(m,Modifier.weight(.36f).fillMaxHeight(),onAction)
                    Column(Modifier.weight(.64f).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(gap)){
                        Row(Modifier.fillMaxWidth().weight(.57f),horizontalArrangement=Arrangement.spacedBy(gap)){
                            MediaTile(m,true,Modifier.weight(.53f).fillMaxHeight(),onAction)
                            MediaTile(m,false,Modifier.weight(.47f).fillMaxHeight(),onAction)
                        }
                        Row(Modifier.fillMaxWidth().weight(.43f),horizontalArrangement=Arrangement.spacedBy(gap)){
                            AppTile("music",m.musicTitle,"",roseTone,Modifier.weight(1f).fillMaxHeight(),onAction)
                            AppTile("weather",homeLabel(m.lang,"weather"),m.weatherValue,amberTone,Modifier.weight(1f).fillMaxHeight(),onAction)
                            AppTile("apps",m.appsTitle,"",aquaTone,Modifier.weight(1f).fillMaxHeight(),onAction)
                            AppTile("navigation",homeLabel(m.lang,"navigation"),"",greenTone,Modifier.weight(1f).fillMaxHeight(),onAction)
                        }
                    }
                }
            }else{
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scrollState),verticalArrangement=Arrangement.spacedBy(gap)){
                    LargeDigitalSpeed(m,Modifier.fillMaxWidth().height(230.dp),onAction)
                    MediaTile(m,true,Modifier.fillMaxWidth().height(150.dp),onAction)
                    MediaTile(m,false,Modifier.fillMaxWidth().height(150.dp),onAction)
                    Row(Modifier.fillMaxWidth().height(118.dp),horizontalArrangement=Arrangement.spacedBy(gap)){
                        AppTile("music",m.musicTitle,"",roseTone,Modifier.weight(1f).fillMaxHeight(),onAction)
                        AppTile("weather",homeLabel(m.lang,"weather"),m.weatherValue,amberTone,Modifier.weight(1f).fillMaxHeight(),onAction)
                    }
                    Row(Modifier.fillMaxWidth().height(118.dp),horizontalArrangement=Arrangement.spacedBy(gap)){
                        AppTile("apps",m.appsTitle,"",aquaTone,Modifier.weight(1f).fillMaxHeight(),onAction)
                        AppTile("navigation",homeLabel(m.lang,"navigation"),"",greenTone,Modifier.weight(1f).fillMaxHeight(),onAction)
                    }
                }
            }
            HomeDock(m,Modifier.fillMaxWidth().height(48.dp),onAction)
        }
    }
}
