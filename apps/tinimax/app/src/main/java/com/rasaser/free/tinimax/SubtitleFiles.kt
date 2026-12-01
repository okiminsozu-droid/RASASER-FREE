package com.rasaser.free.tinimax

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale

object SubtitleFiles {
    private const val LIMIT=8*1024*1024
    private val extensions=setOf("srt","ass","ssa","vtt")
    data class Entry(val uri:Uri,val name:String)
    fun extension(name:String)=name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    fun supported(name:String)=extension(name) in extensions
    fun matches(video:String,subtitle:String):Boolean{
        if(!supported(subtitle))return false
        val base=video.substringBeforeLast('.').lowercase(Locale.ROOT)
        val sub=subtitle.substringBeforeLast('.').lowercase(Locale.ROOT)
        return base.isNotBlank()&&(sub==base||sub.startsWith(base+"."))
    }
    fun list(context:Context,tree:Uri,video:String):List<Entry>{
        val id=DocumentsContract.getTreeDocumentId(tree)
        val children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id)
        val columns=arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val results=mutableListOf<Entry>()
        context.contentResolver.query(children,columns,null,null,null)?.use{cursor->
            while(cursor.moveToNext()){
                val name=cursor.getString(1)?:continue
                if(matches(video,name))results.add(Entry(DocumentsContract.buildDocumentUriUsingTree(tree,cursor.getString(0)),name))
            }
        }
        return results.sortedWith(compareBy<Entry>{it.name.substringBeforeLast('.')!=video.substringBeforeLast('.')}.thenBy{it.name.lowercase(Locale.ROOT)})
    }
    fun name(context:Context,uri:Uri):String=context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{if(it.moveToFirst())it.getString(0)else null}?:uri.lastPathSegment.orEmpty()
    fun decode(bytes:ByteArray):String{
        if(bytes.size>=2&&((bytes[0]==0xFF.toByte()&&bytes[1]==0xFE.toByte())||(bytes[0]==0xFE.toByte()&&bytes[1]==0xFF.toByte())))return String(bytes,Charsets.UTF_16)
        return try{Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")}
        catch(_:Exception){String(bytes,Charset.forName("windows-1254"))}
    }
    fun import(context:Context,uri:Uri):File{
        val ext=extension(name(context,uri))
        require(ext in extensions){"Unsupported subtitle format"}
        val bytes=context.contentResolver.openInputStream(uri)?.use{input->
            val output=java.io.ByteArrayOutputStream()
            val buffer=ByteArray(8192)
            while(true){val n=input.read(buffer);if(n<0)break;require(output.size()+n<=LIMIT){"Subtitle exceeds 8 MB"};output.write(buffer,0,n)}
            output.toByteArray()
        }?:error("Cannot open subtitle")
        require(bytes.isNotEmpty()){"Empty subtitle"}
        val folder=File(context.cacheDir,"subtitles").apply{mkdirs()}
        return File.createTempFile("caption-","."+ext,folder).apply{
            try{writeText(decode(bytes),Charsets.UTF_8)}catch(e:Exception){delete();throw e}
        }
    }
}
