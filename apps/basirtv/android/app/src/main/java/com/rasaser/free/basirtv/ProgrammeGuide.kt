package com.rasaser.free.basirtv

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.GZIPInputStream

data class Programme(val channel: String, val title: String, val start: Long, val end: Long, val image: String? = null)
class ProgrammeGuide(val programmes: Map<String,List<Programme>> = emptyMap()) {
    fun now(id: String, at: Long) = programmes[id]?.firstOrNull { at in it.start until it.end }
    fun next(id: String, at: Long) = programmes[id]?.firstOrNull { it.start > at }
    fun upcoming(id: String, at: Long) = programmes[id].orEmpty().filter { it.end > at }.take(30)
}
class GuideStore(private val context: Context) {
    private val file = AtomicFile(File(context.filesDir,"guide.xml"))
    private val format = DateTimeFormatter.ofPattern("yyyyMMddHHmmss XX")
    private fun time(text: String?): Long? = runCatching {
        val value = text.orEmpty().trim().replace(Regex("\\s+")," ")
        OffsetDateTime.parse(value, format).toInstant().toEpochMilli()
    }.getOrNull()
    private fun parse(input: InputStream): ProgrammeGuide {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false)
        parser.setInput(input,null)
        val rows = mutableListOf<Programme>()
        var event = parser.eventType
        var id: String? = null; var start: Long? = null; var end: Long? = null; var title = ""; var artwork: String? = null
        while(event != XmlPullParser.END_DOCUMENT) {
            if(event == XmlPullParser.DOCDECL && parser.text.orEmpty().contains("<!ENTITY",true)) error("XML varlık tanımları desteklenmiyor")
            if(event == XmlPullParser.START_TAG) when(parser.name) {
                "programme" -> {
                    id=parser.getAttributeValue(null,"channel")
                    start=time(parser.getAttributeValue(null,"start")); end=time(parser.getAttributeValue(null,"stop")); title=""; artwork=null
                }
                "title" -> if(id!=null && title.isEmpty()) title=parser.nextText().trim().take(300)
                "icon" -> if(id!=null && artwork==null) artwork=CatalogParser.secure(parser.getAttributeValue(null,"src"))
            }
            if(event==XmlPullParser.END_TAG && parser.name=="programme") {
                val a=start; val b=end; val channel=id
                if(channel!=null && a!=null && b!=null && b>a && title.isNotBlank()) {
                    check(rows.size<200_000) { "Program sınırı aşıldı" }
                    rows.add(Programme(channel,title,a,b,artwork))
                }
                id=null
            }
            event=parser.nextToken()
        }
        check(rows.isNotEmpty()) { "Geçerli XMLTV programı bulunamadı" }
        return ProgrammeGuide(rows.groupBy { it.channel }.mapValues { (_,p)->p.sortedBy { it.start } })
    }
    @Synchronized fun cached(): ProgrammeGuide = runCatching {
        file.openRead().use { parse(it) }
    }.getOrDefault(ProgrammeGuide())
    @Synchronized fun import(uri: Uri): ProgrammeGuide {
        val raw=context.contentResolver.openInputStream(uri) ?: error("Dosya açılamadı")
        return readAndSave(raw)
    }
    @Synchronized fun download(url: String): ProgrammeGuide {
        val safe=CatalogParser.secure(url) ?: error("HTTPS URL gerekli")
        val connection=URL(safe).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout=8000; connection.readTimeout=15000
            connection.instanceFollowRedirects=false
            check(connection.responseCode==200) { "XMLTV HTTP ${connection.responseCode}" }
            return readAndSave(connection.inputStream)
        } finally { connection.disconnect() }
    }
    private fun readAndSave(raw: InputStream): ProgrammeGuide {
        val buffer=raw.buffered()
        val temp=File(context.cacheDir,"guide-import.xml")
        try {
            buffer.mark(2); val a=buffer.read(); val b=buffer.read(); buffer.reset()
            val decoded=if(a==0x1f && b==0x8b) GZIPInputStream(buffer) else buffer
            decoded.use { input -> temp.outputStream().use { output ->
                val chunk=ByteArray(16384); var total=0L
                while(true) {
                    val n=input.read(chunk); if(n<0) break
                    total+=n; check(total<=48L*1024*1024) { "XMLTV dosyası çok büyük" }
                    output.write(chunk,0,n)
                }
            }}
            val guide=temp.inputStream().use { parse(it) }
            val output=file.startWrite()
            try { temp.inputStream().use { it.copyTo(output) }; file.finishWrite(output) }
            catch(e:Exception) { file.failWrite(output); throw e }
            return guide
        } finally { buffer.close(); temp.delete() }
    }
}
