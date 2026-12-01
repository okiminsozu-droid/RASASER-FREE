package com.rasaser.free.tinimax

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.ProxyFileDescriptorCallback
import android.os.storage.StorageManager
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.OsConstants
import java.io.FileNotFoundException

class VaultProvider:ContentProvider(){
    private val worker by lazy{HandlerThread("VaultReader").apply{start()}}
    private fun store()=VaultStore(requireNotNull(context))
    private fun id(uri:Uri)=uri.pathSegments.single()
    override fun onCreate()=true
    override fun getType(uri:Uri):String?=runCatching{store().entry(id(uri),VaultKeys.epoch()).mime}.getOrNull()
    override fun query(uri:Uri,projection:Array<out String>?,selection:String?,selectionArgs:Array<out String>?,sortOrder:String?):Cursor?{
        val entry=runCatching{store().entry(id(uri),VaultKeys.epoch())}.getOrNull()?:return null
        val columns=projection?.map{it}?.toTypedArray()?:arrayOf(OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE)
        return MatrixCursor(columns).apply{addRow(columns.map{when(it){OpenableColumns.DISPLAY_NAME->"Private media";OpenableColumns.SIZE->entry.size;else->null}})}
    }
    override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor{
        if(mode!="r"||!VaultKeys.unlocked())throw FileNotFoundException("Vault locked or read-only")
        val epoch=VaultKeys.epoch();val store=store()
        val entry=try{store.entry(id(uri),epoch)}catch(e:Exception){throw FileNotFoundException("Private media unavailable")}
        val file=try{store.open(entry)}catch(e:Exception){throw FileNotFoundException("Private media unavailable")}
        val callback=object:ProxyFileDescriptorCallback(){
            override fun onGetSize():Long=entry.size
            override fun onRead(offset:Long,size:Int,data:ByteArray):Int{
                if(offset<0||size<0||size>data.size)throw ErrnoException("read",OsConstants.EINVAL)
                if(!VaultKeys.unlocked()||VaultKeys.epoch()!=epoch)throw ErrnoException("read",OsConstants.EACCES)
                if(offset>=entry.size)return 0
                val count=minOf(size.toLong(),entry.size-offset).toInt()
                var copied=0
                try{
                    while(copied<count){
                        val pos=offset+copied
                        val chunk=store.readChunk(file,entry,pos/VaultStore.CHUNK,epoch)
                        try{
                            val from=(pos%VaultStore.CHUNK).toInt()
                            val n=minOf(count-copied,chunk.size-from)
                            VaultKeys.withKey(epoch){System.arraycopy(chunk,from,data,copied,n)}
                            copied+=n
                        }finally{chunk.fill(0)}
                    }
                    return copied
                }catch(e:Exception){data.fill(0);throw ErrnoException("read",OsConstants.EIO)}
            }
            override fun onRelease(){runCatching{file.close()}}
        }
        return try{requireNotNull(requireNotNull(context).getSystemService(StorageManager::class.java)).openProxyFileDescriptor(ParcelFileDescriptor.MODE_READ_ONLY,callback,Handler(worker.looper))}
        catch(e:Exception){file.close();throw FileNotFoundException("Private media descriptor unavailable")}
    }
    override fun insert(uri:Uri,values:ContentValues?):Uri?=throw UnsupportedOperationException()
    override fun update(uri:Uri,values:ContentValues?,selection:String?,selectionArgs:Array<out String>?):Int=throw UnsupportedOperationException()
    override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?):Int=throw UnsupportedOperationException()
}
