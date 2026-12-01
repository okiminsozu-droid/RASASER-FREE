package com.rasaser.free.tinimax

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object VaultKeys {
    private const val DEVICE="tinimax.vault.device.v1"
    private const val BIO="tinimax.vault.biometric.v1"
    private var master:ByteArray?=null
    private var generation=0L
    private val random=SecureRandom()
    private fun prefs(c:Context)=c.getSharedPreferences("vault_keys",Context.MODE_PRIVATE)
    private fun enc(a:ByteArray)=Base64.encodeToString(a,Base64.NO_WRAP)
    private fun dec(s:String)=Base64.decode(s,Base64.NO_WRAP)
    fun configured(c:Context)=prefs(c).contains("wrapped")
    fun biometricEnabled(c:Context)=prefs(c).contains("bio")
    @Synchronized fun unlocked()=master!=null
    @Synchronized fun epoch()=generation
    @Synchronized fun lock(){master?.fill(0);master=null;generation++}
    @Synchronized private fun install(bytes:ByteArray){require(bytes.size==32);master?.fill(0);master=bytes.copyOf();generation++}
    @Synchronized fun <T> withKey(expected:Long,block:(SecretKey)->T):T{
        check(generation==expected){"Vault locked"}
        val raw=master?:error("Vault locked")
        return block(SecretKeySpec(raw,"AES"))
    }
    private fun store()=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
    private fun key(alias:String,auth:Boolean,create:Boolean):SecretKey{
        val ks=store()
        (ks.getKey(alias,null) as? SecretKey)?.let{return it}
        check(create){"Vault key unavailable"}
        val builder=KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        if(auth){
            builder.setUserAuthenticationRequired(true)
            if(Build.VERSION.SDK_INT>=30)builder.setUserAuthenticationParameters(0,KeyProperties.AUTH_BIOMETRIC_STRONG)
            else builder.setUserAuthenticationValidityDurationSeconds(-1)
            builder.setInvalidatedByBiometricEnrollment(true)
        }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{init(builder.build())}.generateKey()
    }
    private fun pinKey(pin:CharArray,salt:ByteArray):SecretKey{
        val spec=PBEKeySpec(pin,salt,600000,256)
        val raw=try{SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded}finally{spec.clearPassword()}
        return SecretKeySpec(raw,"AES").also{raw.fill(0)}
    }
    fun seal(key:SecretKey,plain:ByteArray,aad:ByteArray):ByteArray{
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key);cipher.updateAAD(aad)
        return cipher.iv+cipher.doFinal(plain)
    }
    fun unseal(key:SecretKey,packed:ByteArray,aad:ByteArray):ByteArray{
        require(packed.size>=28)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,packed.copyOfRange(0,12)));cipher.updateAAD(aad)
        return cipher.doFinal(packed,12,packed.size-12)
    }
    fun create(c:Context,pin:CharArray,expected:Long){
        require(!configured(c)&&pin.size in 6..12&&pin.all{it in '0'..'9'})
        val raw=ByteArray(32).also{random.nextBytes(it)}
        val salt=ByteArray(32).also{random.nextBytes(it)}
        try{
            val inner=seal(pinKey(pin,salt),raw,"pin-v1".toByteArray())
            val outer=seal(key(DEVICE,false,true),inner,"device-v1".toByteArray())
            synchronized(this){
                check(epoch()==expected){"Vault locked"}
                check(prefs(c).edit().putString("salt",enc(salt)).putString("wrapped",enc(outer)).commit())
                install(raw)
            }
        }finally{raw.fill(0);pin.fill('0')}
    }
    fun unlock(c:Context,pin:CharArray,expected:Long){
        val p=prefs(c);val now=System.currentTimeMillis()
        try{
            check(now>=p.getLong("retry",0L)){"Too many attempts; try later"}
            val salt=dec(p.getString("salt",null)?:error("Vault not configured"))
            val outer=dec(p.getString("wrapped",null)?:error("Vault not configured"))
            val inner=unseal(key(DEVICE,false,false),outer,"device-v1".toByteArray())
            val raw=try{unseal(pinKey(pin,salt),inner,"pin-v1".toByteArray())}catch(e:Exception){
                val n=(p.getInt("failures",0)+1).coerceAtMost(20)
                p.edit().putInt("failures",n).putLong("retry",now+if(n>=5)minOf(300000L,(n-4)*30000L)else 0).commit()
                error("Incorrect PIN")
            }finally{inner.fill(0)}
            try{synchronized(this){check(epoch()==expected){"Vault locked"};install(raw);p.edit().remove("failures").remove("retry").apply()}}finally{raw.fill(0)}
        }finally{pin.fill('0')}
    }
    fun biometricCipher(c:Context,enroll:Boolean):Cipher{
        require(Build.VERSION.SDK_INT>=28)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        if(enroll){
            check(unlocked())
            store().deleteEntry(BIO);prefs(c).edit().remove("bio").remove("bio_iv").commit()
            cipher.init(Cipher.ENCRYPT_MODE,key(BIO,true,true))
        }else{
            val iv=dec(prefs(c).getString("bio_iv",null)?:error("Biometric not configured"))
            cipher.init(Cipher.DECRYPT_MODE,key(BIO,true,false),GCMParameterSpec(128,iv))
        }
        return cipher
    }
    @Synchronized fun completeBiometric(c:Context,cipher:Cipher,enroll:Boolean,expected:Long){
        check(epoch()==expected){"Vault locked"}
        if(enroll){
            val raw=master?:error("Vault locked")
            val packed=cipher.doFinal(raw)
            check(prefs(c).edit().putString("bio",enc(packed)).putString("bio_iv",enc(cipher.iv)).commit())
        }else{
            val raw=cipher.doFinal(dec(prefs(c).getString("bio",null)?:error("Biometric not configured")))
            try{install(raw)}finally{raw.fill(0)}
        }
    }
}
