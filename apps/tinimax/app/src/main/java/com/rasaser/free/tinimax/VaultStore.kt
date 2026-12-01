package com.rasaser.free.tinimax

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID

class VaultStore(private val context:Context){
    data class Entry(val id:String,val name:String,val mime:String,val size:Long)
    private val root=File(context.filesDir,"private_media").apply{mkdirs()}
    private fun valid(id:String)=UUID.fromString(id).toString().also{require(it==id)}
    private fun meta(id:String)=File(root,valid(id)+".meta")
    private fun data(id:String)=File(root,valid(id)+".enc")
    private fun aad(id:String,index:Long)="TINIMAX-v1:$id:$index".toByteArray()
    fun uri(id:String)=Uri.parse("content://"+context.packageName+".vault/"+valid(id))
    fun entry(id:String,epoch:Long):Entry{
        val packed=meta(id).readBytes()
        require(packed.size<=65536)
        val json=VaultKeys.withKey(epoch){JSONObject(String(VaultKeys.unseal(it,packed,aad(id,-1)),Charsets.UTF_8))}
        return Entry(id,json.getString("name"),json.getString("mime"),json.getLong("size").also{require(it>0)})
    }
    fun entries(epoch:Long):List<Entry> = root.listFiles().orEmpty().filter{it.extension=="meta"}.mapNotNull{
        runCatching{entry(it.nameWithoutExtension,epoch)}.getOrNull()
    }.sortedBy{it.name.lowercase()}
    fun import(uri:Uri,epoch:Long):Entry{
        require(uri.authority!=context.packageName+".vault")
        val name=context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{if(it.moveToFirst())it.getString(0)else null}?: "Media"
        val mime=context.contentResolver.getType(uri)?:error("Unknown media type")
        require(mime.startsWith("audio/")||mime.startsWith("video/")){"Only audio and video"}
        val id=UUID.randomUUID().toString()
        val temp=File(root,id+".part");val tempMeta=File(root,id+".mtemp")
        var total=0L;var index=0L
        try{
            context.contentResolver.openInputStream(uri)?.use{input->
                temp.outputStream().buffered().use{out->
                    val buffer=ByteArray(CHUNK)
                    try{
                        while(true){
                            var used=0
                            while(used<CHUNK){val n=input.read(buffer,used,CHUNK-used);if(n<0)break;if(n==0)continue;used+=n}
                            if(used==0)break
                            val plain=buffer.copyOf(used)
                            try{out.write(VaultKeys.withKey(epoch){VaultKeys.seal(it,plain,aad(id,index))})}finally{plain.fill(0)}
                            total+=used;index++
                            if(used<CHUNK)break
                        }
                    }finally{buffer.fill(0)}
                }
            }?:error("Cannot open media")
            require(total>0){"Empty media"}
            val entry=Entry(id,name.take(512),mime,total)
            val json=JSONObject().put("name",entry.name).put("mime",mime).put("size",total).toString().toByteArray()
            tempMeta.writeBytes(VaultKeys.withKey(epoch){VaultKeys.seal(it,json,aad(id,-1))})
            VaultKeys.withKey(epoch){
                check(temp.renameTo(data(id)))
                check(tempMeta.renameTo(meta(id)))
            }
            return entry
        }catch(e:Exception){temp.delete();tempMeta.delete();data(id).delete();meta(id).delete();throw e}
    }
    fun open(entry:Entry)=RandomAccessFile(data(entry.id),"r").apply{
        val chunks=(entry.size+CHUNK-1)/CHUNK
        if(length()!=entry.size+chunks*28){close();error("Invalid encrypted file size")}
    }
    fun readChunk(file:RandomAccessFile,entry:Entry,index:Long,epoch:Long):ByteArray{
        val start=index*CHUNK
        require(start>=0&&start<entry.size)
        val count=minOf(CHUNK.toLong(),entry.size-start).toInt()
        val packed=ByteArray(count+28)
        file.seek(index*(CHUNK+28L));file.readFully(packed)
        return VaultKeys.withKey(epoch){VaultKeys.unseal(it,packed,aad(entry.id,index))}
    }
    fun export(id:String,uri:Uri,epoch:Long){
        require(uri.authority!=context.packageName+".vault")
        val entry=entry(id,epoch)
        open(entry).use{file->
            context.contentResolver.openOutputStream(uri,"w")?.use{out->
                var index=0L
                while(index*CHUNK<entry.size){
                    val plain=readChunk(file,entry,index++,epoch)
                    try{VaultKeys.withKey(epoch){out.write(plain)}}finally{plain.fill(0)}
                }
            }?:error("Cannot export")
        }
    }
    fun delete(id:String,epoch:Long){VaultKeys.withKey(epoch){check(meta(id).delete());check(data(id).delete())}}
    companion object{const val CHUNK=256*1024}
}
