package com.rasaser.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ProjectionReceiverApp(val packageName:String,val label:String,val suggested:Boolean)

object ProjectionReceivers {
    private fun langIndex(lang:String)=when(lang){"tr"->0;"de"->2;"es"->3;"ar"->4;"ja"->5;else->1}
    fun text(lang:String,key:String):String {
        val values=when(key) {
            "choose"->listOf("Alıcı uygulamasını seç","Choose receiver app","Empfänger-App auswählen","Elegir receptor","اختر تطبيق الاستقبال","受信アプリを選択")
            "explain"->listOf("Araç üreticinizin uyumlu alıcı uygulamasını seçin. Öneriler yalnızca ada dayanır; bağlantıyı alıcı yönetir.","Choose the compatible app supplied by your head unit vendor. Suggestions are name-based; the receiver manages the connection.","Wählen Sie die kompatible App Ihres Geräteherstellers. Vorschläge basieren auf Namen; die Verbindung verwaltet der Empfänger.","Elige la aplicación compatible del fabricante. Las sugerencias se basan en el nombre; el receptor gestiona la conexión.","اختر التطبيق المتوافق الذي توفره الشركة المصنعة. الاقتراحات حسب الاسم؛ يتولى المستقبل الاتصال.","車載機メーカーの対応アプリを選択してください。候補は名称によるもので、接続は受信機が管理します。")
            "search"->listOf("Uygulama ara","Search apps","Apps suchen","Buscar apps","ابحث عن تطبيق","アプリを検索")
            "candidate"->listOf("Olası alıcı · doğrulanmadı","Possible receiver · unverified","Möglicher Empfänger · ungeprüft","Posible receptor · no verificado","مستقبل محتمل · غير مؤكد","受信候補・未確認")
            "noapps"->listOf("Açılabilir uygulama bulunamadı.","No launchable apps found.","Keine startbaren Apps gefunden.","No se encontraron apps que se puedan abrir.","لم يتم العثور على تطبيقات قابلة للتشغيل.","起動可能なアプリがありません。")
            "nomatch"->listOf("Eşleşen uygulama yok.","No matching apps.","Keine passenden Apps.","No hay coincidencias.","لا توجد تطبيقات مطابقة.","一致するアプリはありません。")
            "save"->listOf("Seçimi kaydet","Save selection","Auswahl speichern","Guardar selección","حفظ الاختيار","選択を保存")
            "remove"->listOf("Eşlemeyi kaldır","Remove selection","Zuordnung löschen","Quitar selección","إزالة الاختيار","選択を解除")
            "close"->listOf("Kapat","Close","Schließen","Cerrar","إغلاق","閉じる")
            "loading"->listOf("Uygulamalar taranıyor…","Finding apps…","Apps werden gesucht…","Buscando apps…","جارٍ البحث عن التطبيقات…","アプリを検索中…")
            "unavailable"->listOf("Seçili uygulama açılamadı. Yeniden seçin.","Selected app unavailable. Choose again.","Gewählte App nicht verfügbar. Erneut auswählen.","App no disponible. Elige de nuevo.","التطبيق غير متاح. اختر مجددًا.","選択したアプリを開けません。再選択してください。")
            "park"->listOf("Bağlantı ayarlarını park halindeyken yapın.","Set up the connection while parked.","Verbindung im Stand einrichten.","Configura la conexión con el vehículo estacionado.","اضبط الاتصال أثناء توقف السيارة.","停車中に接続設定を行ってください。")
            else->listOf("Bağlantı alıcısı","Receiver","Empfänger","Receptor","المستقبل","受信機")
        }
        return values[langIndex(lang)]
    }
    fun label(context:Context,packageName:String):String? = runCatching {
        if(!ProjectionReceiverRules.eligible(packageName,context.packageName)) return@runCatching null
        val pm=context.packageManager
        if(pm.getLaunchIntentForPackage(packageName)==null) return@runCatching null
        pm.getApplicationLabel(pm.getApplicationInfo(packageName,0)).toString()
    }.getOrNull()
    fun apps(context:Context):List<ProjectionReceiverApp> = runCatching {
        val pm=context.packageManager
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
            .mapNotNull { info ->
                val pkg=info.activityInfo?.packageName ?: return@mapNotNull null
                if(!ProjectionReceiverRules.eligible(pkg,context.packageName)) return@mapNotNull null
                val appLabel=label(context,pkg) ?: return@mapNotNull null
                ProjectionReceiverApp(pkg,appLabel,ProjectionReceiverRules.suggested(appLabel,pkg))
            }.distinctBy { it.packageName }
            .sortedWith(compareByDescending<ProjectionReceiverApp> { it.suggested }.thenBy { it.label.lowercase() })
    }.getOrDefault(emptyList())
    fun open(activity:Activity,packageName:String):Boolean = runCatching {
        if(!ProjectionReceiverRules.eligible(packageName,activity.packageName)) return@runCatching false
        val launch=activity.packageManager.getLaunchIntentForPackage(packageName) ?: return@runCatching false
        activity.startActivity(launch)
        true
    }.getOrDefault(false)
}

@Composable
fun ProjectionReceiverDialog(activity:Activity,lang:String,title:String,currentPackage:String,
    onSave:(String)->Unit,onDismiss:()->Unit) {
    var apps by remember { mutableStateOf<List<ProjectionReceiverApp>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var filter by remember { mutableStateOf("") }
    var selected by remember(currentPackage) { mutableStateOf(currentPackage) }
    LaunchedEffect(activity) {
        apps=withContext(Dispatchers.IO) { ProjectionReceivers.apps(activity) }
        loading=false
    }
    val visible=remember(apps,filter) {
        apps.filter { filter.isBlank() || it.label.contains(filter.trim(),true) || it.packageName.contains(filter.trim(),true) }
    }
    AlertDialog(
        onDismissRequest=onDismiss,
        title={Text(title+" · "+ProjectionReceivers.text(lang,"choose"))},
        text={
            Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(ProjectionReceivers.text(lang,"explain"),fontSize=13.sp)
                Text(ProjectionReceivers.text(lang,"park"),fontSize=12.sp)
                OutlinedTextField(value=filter,onValueChange={filter=it},modifier=Modifier.fillMaxWidth(),
                    label={Text(ProjectionReceivers.text(lang,"search"))},singleLine=true)
                when {
                    loading -> Text(ProjectionReceivers.text(lang,"loading"))
                    apps.isEmpty() -> Text(ProjectionReceivers.text(lang,"noapps"))
                    visible.isEmpty() -> Text(ProjectionReceivers.text(lang,"nomatch"))
                    else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max=230.dp)) {
                        items(visible,key={it.packageName}) { item ->
                            Row(Modifier.fillMaxWidth().clickable { selected=item.packageName }.padding(vertical=7.dp),
                                verticalAlignment=Alignment.CenterVertically) {
                                RadioButton(selected=selected==item.packageName,onClick=null)
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.label,style=MaterialTheme.typography.bodyLarge)
                                    Text(item.packageName,fontSize=11.sp)
                                    if(item.suggested) Text(ProjectionReceivers.text(lang,"candidate"),
                                        color=MaterialTheme.colorScheme.primary,fontSize=11.sp)
                                }
                            }
                        }
                    }
                }
                if(currentPackage.isNotBlank()) TextButton(onClick={onSave("")}) {
                    Text(ProjectionReceivers.text(lang,"remove"))
                }
            }
        },
        confirmButton={TextButton(enabled=!loading && apps.any { it.packageName==selected },
            onClick={onSave(selected)}) { Text(ProjectionReceivers.text(lang,"save")) }},
        dismissButton={TextButton(onClick=onDismiss) { Text(ProjectionReceivers.text(lang,"close")) }}
    )
}
