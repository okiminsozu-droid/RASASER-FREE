package com.rasaser.free.tinimax

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.text.InputType
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import java.util.concurrent.Executors

class VaultUi(private val activity:Activity,private val play:(Uri)->Unit,private val stop:()->Unit){
    private val store=VaultStore(activity)
    private val worker=Executors.newSingleThreadExecutor()
    private var dialog:AlertDialog?=null
    private var biometric:CancellationSignal?=null
    private var exportId:String?=null
    private var destroyed=false
    private fun toast(s:String){if(!destroyed&&!activity.isFinishing)Toast.makeText(activity,s,Toast.LENGTH_LONG).show()}
    private fun protect(){activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)}
    private fun show(builder:AlertDialog.Builder):AlertDialog{
        dialog?.dismiss()
        return builder.show().also{dialog=it;it.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)}
    }
    fun open(){protect();authenticate{menu()}}
    private fun authenticate(next:()->Unit){
        if(VaultKeys.unlocked()){next();return}
        protect()
        if(VaultKeys.configured(activity)&&Build.VERSION.SDK_INT>=28&&VaultKeys.biometricEnabled(activity)){
            show(AlertDialog.Builder(activity).setTitle("Özel kasa / Private vault")
                .setItems(arrayOf("PIN","Biyometrik doğrulama / Biometrics")){_,i->if(i==0)pin(next)else biometric(false,next)}
                .setNegativeButton("İptal / Cancel",null))
        }else pin(next)
    }
    private fun pin(next:()->Unit){
        val setup=!VaultKeys.configured(activity)
        val panel=LinearLayout(activity).apply{orientation=LinearLayout.VERTICAL;setPadding(24,8,24,8)}
        fun field(hint:String)=EditText(activity).apply{this.hint=hint;inputType=InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD;setSingleLine();panel.addView(this)}
        val first=field(if(setup)"6–12 rakam / digits" else "PIN")
        val second=if(setup)field("PIN tekrar / Confirm PIN")else null
        show(AlertDialog.Builder(activity).setTitle(if(setup)"Kasa PIN oluştur / Create PIN" else "Kasa kilidini aç / Unlock")
            .setMessage(if(setup)"PIN kaybolursa erişim kaybedilebilir. / Lost PIN may mean lost access." else "Özel medya / Private media")
            .setView(panel).setNegativeButton("İptal / Cancel",null).setPositiveButton("Tamam / OK"){_,_->
                val value=CharArray(first.text.length){first.text[it]}
                val valid=value.size in 6..12&&value.all{it in '0'..'9'}&&(!setup||(second?.text?.let{it.length==value.size&&value.indices.all{i->it[i]==value[i]}}==true))
                first.text.clear();second?.text?.clear()
                if(!valid){value.fill('0');toast("PIN geçersiz / Invalid PIN");return@setPositiveButton}
                val epoch=VaultKeys.epoch()
                worker.execute{
                    val result=runCatching{if(setup)VaultKeys.create(activity,value,epoch)else VaultKeys.unlock(activity,value,epoch)}
                    activity.runOnUiThread{
                        if(!destroyed&&!activity.isFinishing){
                            result.onSuccess{if(VaultKeys.unlocked())next()}.onFailure{toast(it.message?:"Unlock failed")}
                        }
                    }
                }
            })
    }
    private fun biometric(enroll:Boolean,next:()->Unit){
        if(Build.VERSION.SDK_INT<28){toast("Biometrics requires Android 9+");return}
        try{
            val epoch=VaultKeys.epoch()
            val cipher=VaultKeys.biometricCipher(activity,enroll)
            val signal=CancellationSignal();biometric=signal
            val builder=BiometricPrompt.Builder(activity).setTitle("TINIMAX • Private vault")
                .setNegativeButton("İptal / Cancel",activity.mainExecutor){_,_->signal.cancel()}
            if(Build.VERSION.SDK_INT>=30)builder.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG)
            builder.build().authenticate(BiometricPrompt.CryptoObject(cipher),signal,activity.mainExecutor,object:BiometricPrompt.AuthenticationCallback(){
                override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){
                    biometric=null
                    if(destroyed||activity.isFinishing)return
                    runCatching{VaultKeys.completeBiometric(activity,requireNotNull(result.cryptoObject?.cipher),enroll,epoch)}
                        .onSuccess{next()}.onFailure{toast("Biometric unavailable; use PIN")}
                }
                override fun onAuthenticationError(errorCode:Int,errString:CharSequence){biometric=null;toast(errString.toString())}
            })
        }catch(e:Exception){toast("Biometric unavailable; use PIN")}
    }
    private fun menu(){
        if(!VaultKeys.unlocked())return
        val options=mutableListOf("Dosya ekle / Import copy","Özel dosyalar / Private files","Kilitle / Lock")
        if(Build.VERSION.SDK_INT>=28)options.add("Biyometrik giriş kur / Set up biometrics")
        show(AlertDialog.Builder(activity).setTitle("TINIMAX • Özel kasa").setItems(options.toTypedArray()){_,i->
            when(i){
                0->activity.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="*/*";addCategory(Intent.CATEGORY_OPENABLE);putExtra(Intent.EXTRA_MIME_TYPES,arrayOf("audio/*","video/*"));addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)},31)
                1->list()
                2->lock()
                3->biometric(true){toast("Biometric enabled");menu()}
            }
        }.setNegativeButton("Kapat / Close",null))
    }
    private fun list(){
        val epoch=VaultKeys.epoch()
        worker.execute{
            val result=runCatching{store.entries(epoch)}
            activity.runOnUiThread{
                if(destroyed||activity.isFinishing||!VaultKeys.unlocked()||VaultKeys.epoch()!=epoch)return@runOnUiThread
                result.onSuccess{entries->
                    if(entries.isEmpty()){toast("Kasa boş / Vault empty");return@onSuccess}
                    show(AlertDialog.Builder(activity).setTitle("Özel dosyalar / Private files").setItems(entries.map{it.name}.toTypedArray()){_,i->actions(entries[i])}.setNegativeButton("Kapat / Close",null))
                }.onFailure{toast("Vault unavailable")}
            }
        }
    }
    private fun actions(entry:VaultStore.Entry){
        if(!VaultKeys.unlocked())return
        show(AlertDialog.Builder(activity).setTitle(entry.name).setItems(arrayOf("Oynat / Play","Dışa aktar / Export","Kasadan sil / Delete")){_,i->
            when(i){
                0->{protect();play(store.uri(entry.id))}
                1->{exportId=entry.id;activity.startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply{type=entry.mime;addCategory(Intent.CATEGORY_OPENABLE);putExtra(Intent.EXTRA_TITLE,entry.name)},32)}
                2->show(AlertDialog.Builder(activity).setMessage("Şifreli kopya kalıcı silinsin mi? / Permanently delete encrypted copy?").setNegativeButton("İptal / Cancel",null).setPositiveButton("Sil / Delete"){_,_->
                    stop();val epoch=VaultKeys.epoch()
                    runCatching{store.delete(entry.id,epoch)}.onSuccess{toast("Silindi / Deleted")}.onFailure{toast("Delete failed")}
                })
            }
        }.setNegativeButton("Kapat / Close",null))
    }
    fun result(code:Int,result:Int,uri:Uri?){
        if(code!=31&&code!=32)return
        val id=exportId;exportId=null
        if(result!=Activity.RESULT_OK||uri==null)return
        authenticate{
            val epoch=VaultKeys.epoch()
            if(code==31)toast("Şifreleniyor; ekranı açık tut / Keep app open")
            worker.execute{
                val done=runCatching{if(code==31){store.import(uri,epoch);Unit}else store.export(id?:error("Export selection lost"),uri,epoch)}
                activity.runOnUiThread{
                    if(!destroyed)done.onSuccess{toast(if(code==31)"Şifreli kopya eklendi. Asıl dosya duruyor. / Original retained." else "Dışa aktarıldı / Exported")}
                        .onFailure{toast(if(code==32)"Export failed; destination may be partial" else it.message?:"Import failed")}
                }
            }
        }
    }
    fun lock(){
        biometric?.cancel();biometric=null;dialog?.dismiss();dialog=null
        stop();VaultKeys.lock();activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    fun destroy(){destroyed=true;lock();worker.shutdownNow()}
}
