package com.rasaser.free.tinimax

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.app.RecoverableSecurityException
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.EditText
import android.widget.Toast
import java.util.concurrent.Executors

class FileManagerUi(private val activity:Activity,
    private val play:(Uri)->Unit,
    private val stop:(Uri)->Unit,
    private val changed:(Uri,Uri?)->Unit){
    private fun loc(key:String)=UiLanguage.text(activity,key)
    private val files=MediaFiles(activity)
    private val worker=Executors.newSingleThreadExecutor()
    private var closed=false
    private var busy=false
    private var generation=0
    private val prefs=activity.getSharedPreferences("file_manager",Activity.MODE_PRIVATE)
    private var pendingSource:Uri?=null
    private var pendingMove=false
    private var retry:(()->Unit)?=null
    private var approvedDelete:(()->Unit)?=null
    private fun toast(s:String){if(!closed&&!activity.isFinishing)Toast.makeText(activity,s,Toast.LENGTH_LONG).show()}
    private fun <T> task(action:()->T,complete:(T)->Unit,failed:(Throwable)->Unit={toast(it.message?:loc("File operation failed"))}){
        if(closed||busy){toast(loc("İşlem sürüyor / Operation in progress"));return}
        busy=true
        worker.execute{
            val result=runCatching(action)
            activity.runOnUiThread{
                busy=false
                if(!closed&&!activity.isFinishing)result.onSuccess(complete).onFailure(failed)
            }
        }
    }
    fun browse(){
        val saved=prefs.getString("tree",null)
        val options=if(saved==null)arrayOf(loc("Klasör seç / Choose folder"))else arrayOf(loc("Kayıtlı klasör / Saved folder"),loc("Yeni klasör / Choose folder"))
        AlertDialog.Builder(activity).setTitle(loc("Dosyalar • SD / USB")).setItems(options){_,i->
            if(saved!=null&&i==0){val tree=Uri.parse(saved);runCatching{folder(tree,files.root(tree),emptyList())}.onFailure{toast(loc("Choose folder again"))}}
            else picker(41)
        }.setNegativeButton(loc("Kapat / Close"),null).show()
    }
    private fun picker(code:Int){
        activity.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),code)
    }
    private fun folder(tree:Uri,parent:Uri,ancestors:List<Uri>){
        val seq=++generation
        task({files.children(tree,parent)},{entries->
            if(seq!=generation)return@task
            val labels=entries.map{(if(it.folder)"📁 "else "♪ ")+it.name}
            val dialog=AlertDialog.Builder(activity).setTitle(loc("Dosyalar / Files"))
                .setItems(labels.toTypedArray()){_,i->
                    val e=entries[i]
                    if(e.folder)folder(tree,e.uri,ancestors+parent)
                    else menu(e.uri){folder(tree,parent,ancestors)}
                }.setNegativeButton(loc("Kapat / Close"),null)
            if(ancestors.isNotEmpty())dialog.setNeutralButton(loc("Üst klasör / Up")){_,_->folder(tree,ancestors.last(),ancestors.dropLast(1))}
            dialog.show()
        })
    }
    fun menu(uri:Uri,back:(()->Unit)?=null){
        if(uri.scheme!="content"||uri.authority==activity.packageName+".vault"){toast(loc("Private or unsupported file"));return}
        val builder=AlertDialog.Builder(activity).setTitle(loc("Dosya işlemleri / File actions"))
            .setItems(arrayOf(loc("Oynat / Play"),loc("Bilgiler / Details"),loc("Paylaş / Share"),loc("Yeniden adlandır / Rename"),loc("Kopyala / Copy"),loc("Taşı / Move"),loc("Sil / Delete"))){_,i->
                when(i){
                    0->play(uri)
                    1->task({files.details(uri)},{details->AlertDialog.Builder(activity).setTitle(loc("Medya bilgileri / Media details")).setMessage(details).setPositiveButton(loc("Tamam / OK"),null).show()})
                    2->share(uri)
                    3->rename(uri,back)
                    4,5->{if(busy)return@setItems;pendingSource=uri;pendingMove=i==5;picker(42)}
                    6->confirmDelete(uri,back)
                }
            }.setNegativeButton(loc("Kapat / Close"),null)
        if(back!=null)builder.setNeutralButton(loc("Geri / Back")){_,_->back()}
        builder.show()
    }
    private fun share(uri:Uri){
        val intent=Intent(Intent.ACTION_SEND).apply{
            type=activity.contentResolver.getType(uri)?:"application/octet-stream"
            putExtra(Intent.EXTRA_STREAM,uri)
            clipData=ClipData.newUri(activity.contentResolver,"TINIMAX",uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching{activity.startActivity(Intent.createChooser(intent,loc("Paylaş / Share")))}.onFailure{toast(loc("Sharing unavailable"))}
    }
    private fun rename(uri:Uri,back:(()->Unit)?){
        task({files.name(uri)},{old->
            val input=EditText(activity).apply{setSingleLine();setText(old);selectAll()}
            AlertDialog.Builder(activity).setTitle(loc("Yeni ad / New name")).setView(input).setNegativeButton(loc("İptal / Cancel"),null)
                .setPositiveButton(loc("Kaydet / Save")){_,_->
                    val name=input.text.toString().trim()
                    if(!MediaFiles.safeName(name)){toast(loc("Invalid filename"));return@setPositiveButton}
                    if(name==old)return@setPositiveButton
                    stop(uri);performRename(uri,name,back,true)
                }.show()
        })
    }
    private fun performRename(uri:Uri,name:String,back:(()->Unit)?,ask:Boolean){
        task({files.rename(uri,name)},{newUri->changed(uri,newUri);toast(loc("Ad değiştirildi / Renamed"));back?.invoke()},{error->
            if(ask&&error is SecurityException){
                val action:PendingIntent?=when{
                    Build.VERSION.SDK_INT>=30&&uri.authority=="media"->runCatching{MediaStore.createWriteRequest(activity.contentResolver,listOf(uri))}.getOrNull()
                    Build.VERSION.SDK_INT==29&&error is RecoverableSecurityException->error.userAction.actionIntent
                    else->null
                }
                if(action!=null){retry={performRename(uri,name,back,false)};request(action,43)}
                else toast(loc("Write permission unavailable; choose a writable folder"))
            }else toast(error.message?:loc("Rename failed"))
        })
    }
    private fun confirmDelete(uri:Uri,back:(()->Unit)?){
        AlertDialog.Builder(activity).setTitle(loc("Sil / Delete")).setMessage(loc("Bu dosya kalıcı olarak silinsin mi? / Permanently delete this file?"))
            .setNegativeButton(loc("İptal / Cancel"),null).setPositiveButton(loc("Sil / Delete")){_,_->stop(uri);performDelete(uri,back,true)}.show()
    }
    private fun performDelete(uri:Uri,back:(()->Unit)?,ask:Boolean,replacement:Uri?=null){
        task({files.delete(uri)},{changed(uri,replacement);toast(loc("Silindi / Deleted"));back?.invoke()},{error->
            if(ask&&error is SecurityException&&uri.authority=="media"){
                if(Build.VERSION.SDK_INT>=30){
                    val action=runCatching{MediaStore.createDeleteRequest(activity.contentResolver,listOf(uri))}.getOrNull()
                    if(action!=null){
                        approvedDelete={changed(uri,replacement);toast(loc("Silindi / Deleted"));back?.invoke()}
                        request(action,44)
                    }else toast(loc("Delete permission unavailable"))
                }else if(Build.VERSION.SDK_INT==29&&error is RecoverableSecurityException){
                    retry={performDelete(uri,back,false,replacement)};request(error.userAction.actionIntent,43)
                }else toast(loc("Delete permission unavailable"))
            }else toast(error.message?:loc("Delete failed"))
        })
    }
    private fun request(action:PendingIntent,code:Int){
        runCatching{activity.startIntentSenderForResult(action.intentSender,code,null,0,0,0)}
            .onFailure{retry=null;approvedDelete=null;toast(loc("Permission request failed"))}
    }
    fun result(code:Int,result:Int,data:Intent?){
        if(code==43){val resume=retry;retry=null;if(result==Activity.RESULT_OK)resume?.invoke();return}
        if(code==44){val resume=approvedDelete;approvedDelete=null;if(result==Activity.RESULT_OK)resume?.invoke();return}
        val source=pendingSource;val move=pendingMove
        if(code==42){pendingSource=null;pendingMove=false}
        if(result!=Activity.RESULT_OK)return
        val tree=data?.data?:return
        val flags=data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        runCatching{activity.contentResolver.takePersistableUriPermission(tree,flags)}
        if(code==41){
            prefs.edit().putString("tree",tree.toString()).apply()
            runCatching{folder(tree,files.root(tree),emptyList())}.onFailure{toast(loc("Folder unavailable"))}
        }else if(code==42&&source!=null){
            toast(loc("Kopyalanıyor ve doğrulanıyor / Copying and verifying"))
            task({files.copy(source,tree)},{destination->
                if(!move){toast(loc("Doğrulanmış kopya oluşturuldu / Verified copy created"));return@task}
                AlertDialog.Builder(activity).setTitle(loc("Taşıma / Move"))
                    .setMessage(loc("Kopya SHA-256 ile doğrulandı. Taşımayı tamamlamak için kaynak dosyayı silmek ister misiniz? / Verified copy exists. Delete original to finish move?"))
                    .setNegativeButton(loc("İki kopyayı koru / Keep both"),null)
                    .setPositiveButton(loc("Kaynağı sil / Delete source")){_,_->stop(source);performDelete(source,null,true,destination)}.show()
            })
        }
    }
    fun close(){closed=true;generation++;worker.shutdownNow()}
}
