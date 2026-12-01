package com.rasaser.free.tinimax

import android.content.Context
import android.content.ContentValues
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.security.MessageDigest

class MediaFiles(private val context:Context) {
    private val resolver=context.contentResolver
    data class Document(val uri:Uri,val name:String,val mime:String,val bytes:Long,val modified:Long){
        val folder get()=mime==DocumentsContract.Document.MIME_TYPE_DIR
        val media get()=mime.startsWith("audio/")||mime.startsWith("video/")||name.substringAfterLast('.',"").lowercase() in extensions
    }
    companion object {
        private val extensions=setOf("mp4","mkv","avi","mov","flv","wmv","webm","3gp","rmvb","m4v","mpeg","mpg","ts","mts","m2ts","vob","ogv","asf","f4v","mp3","flac","wav","aac","m4a","ogg","opus","wma","ape","alac","aiff","amr","ac3","eac3","dts","dsf","dff","mid","midi")
        fun safeName(name:String):Boolean = name.isNotBlank()&&name.length<=240&&name!="."&&name!=".."&&name.none{it=='/'||it=='\\'||it.code<32}
    }
    private fun checkUri(uri:Uri){require(uri.scheme=="content"&&uri.authority!=context.packageName+".vault"){"Private or unsupported URI"}}
    fun name(uri:Uri):String{
        checkUri(uri)
        return resolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{if(it.moveToFirst())it.getString(0)else null}?: "Media"
    }
    fun root(tree:Uri):Uri=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree))
    fun children(tree:Uri,parent:Uri):List<Document>{
        checkUri(tree);checkUri(parent)
        val uri=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getDocumentId(parent))
        val columns=arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE,DocumentsContract.Document.COLUMN_SIZE,DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        val entries=mutableListOf<Document>()
        resolver.query(uri,columns,null,null,null)?.use{c->
            while(c.moveToNext()){
                val item=Document(DocumentsContract.buildDocumentUriUsingTree(tree,c.getString(0)),c.getString(1)?:"Media",c.getString(2)?:"application/octet-stream",c.getLong(3),c.getLong(4))
                if(item.folder||item.media)entries.add(item)
            }
        }
        return entries.sortedWith(compareBy<Document>{!it.folder}.thenBy{it.name.lowercase()})
    }
    fun details(uri:Uri):String{
        checkUri(uri)
        val result=mutableListOf(name(uri))
        resolver.query(uri,arrayOf(OpenableColumns.SIZE),null,null,null)?.use{if(it.moveToFirst()&&!it.isNull(0))result.add(UiLanguage.text(context,"Boyut / Size")+": "+android.text.format.Formatter.formatFileSize(context,it.getLong(0)))}
        resolver.getType(uri)?.let{result.add("MIME: "+it)}
        val metadata=MediaMetadataRetriever()
        try{
            metadata.setDataSource(context,uri)
            fun add(label:String,key:Int,suffix:String=""){metadata.extractMetadata(key)?.let{result.add(UiLanguage.text(context,label)+": "+it+suffix)}}
            add("Title",MediaMetadataRetriever.METADATA_KEY_TITLE)
            add("Artist",MediaMetadataRetriever.METADATA_KEY_ARTIST)
            add("Album",MediaMetadataRetriever.METADATA_KEY_ALBUM)
            add("Duration",MediaMetadataRetriever.METADATA_KEY_DURATION," ms")
            add("Bitrate",MediaMetadataRetriever.METADATA_KEY_BITRATE," bit/s")
            add("Width",MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH," px")
            add("Height",MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT," px")
            add("Rotation",MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION,"°")
        }catch(_:Exception){result.add(UiLanguage.text(context,"Some metadata unavailable"))}finally{runCatching{metadata.release()}}
        val extractor=MediaExtractor()
        try{
            extractor.setDataSource(context,uri,null)
            for(i in 0 until extractor.trackCount){
                val format=extractor.getTrackFormat(i)
                result.add(UiLanguage.text(context,"Track")+" "+(i+1)+": "+format.getString(MediaFormat.KEY_MIME))
                for(key in listOf(MediaFormat.KEY_WIDTH,MediaFormat.KEY_HEIGHT,MediaFormat.KEY_FRAME_RATE,MediaFormat.KEY_SAMPLE_RATE,MediaFormat.KEY_CHANNEL_COUNT,MediaFormat.KEY_BIT_RATE)){
                    if(format.containsKey(key))runCatching{result.add("  "+key+": "+format.getInteger(key))}
                }
            }
        }catch(_:Exception){result.add(UiLanguage.text(context,"Codec inspection unavailable for this format"))}finally{extractor.release()}
        return result.joinToString("\n")
    }
    fun rename(uri:Uri,newName:String):Uri{
        checkUri(uri);require(safeName(newName))
        if(DocumentsContract.isDocumentUri(context,uri))return DocumentsContract.renameDocument(resolver,uri,newName)?:error("Rename unsupported")
        require(uri.authority=="media"&&Build.VERSION.SDK_INT>=29){"Select file through folder browser to rename"}
        val count=resolver.update(uri,ContentValues().apply{put(MediaStore.MediaColumns.DISPLAY_NAME,newName)},null,null)
        check(count>0){"Rename failed"};return uri
    }
    fun delete(uri:Uri){
        checkUri(uri)
        if(DocumentsContract.isDocumentUri(context,uri)){check(DocumentsContract.deleteDocument(resolver,uri));return}
        require(uri.authority=="media")
        check(resolver.delete(uri,null,null)>0){"Delete failed"}
    }
    fun copy(source:Uri,tree:Uri):Uri{
        checkUri(source);checkUri(tree)
        val parent=root(tree)
        val mime=resolver.getType(source)?:"application/octet-stream"
        val filename=name(source)
        require(safeName(filename))
        // Never overwrite: SAF provider allocates a new document, or reports a failure.
        val dest=DocumentsContract.createDocument(resolver,parent,mime,filename)?:error("Destination unavailable")
        check(dest!=source && DocumentsContract.getDocumentId(dest)!=runCatching{DocumentsContract.getDocumentId(source)}.getOrNull()){"Source and destination are identical"}
        try{
            val hash=MessageDigest.getInstance("SHA-256")
            var written=0L
            resolver.openInputStream(source)?.use{input->
                resolver.openOutputStream(dest,"w")?.use{out->
                    val buffer=ByteArray(256*1024)
                    while(true){if(Thread.currentThread().isInterrupted)throw java.io.InterruptedIOException();val n=input.read(buffer);if(n<0)break;if(n==0)continue;out.write(buffer,0,n);hash.update(buffer,0,n);written+=n}
                }?:error("Cannot write destination")
            }?:error("Cannot read source")
            check(written>0){"Empty source"}
            val expected=hash.digest();hash.reset()
            var checked=0L
            resolver.openInputStream(dest)?.use{input->
                val buffer=ByteArray(256*1024)
                while(true){if(Thread.currentThread().isInterrupted)throw java.io.InterruptedIOException();val n=input.read(buffer);if(n<0)break;if(n==0)continue;hash.update(buffer,0,n);checked+=n}
            }?:error("Cannot verify destination")
            check(written==checked&&MessageDigest.isEqual(expected,hash.digest())){"Copy verification failed"}
            return dest
        }catch(e:Exception){runCatching{DocumentsContract.deleteDocument(resolver,dest)};throw e}
    }
}
