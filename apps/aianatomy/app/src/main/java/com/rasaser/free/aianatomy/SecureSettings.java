package com.rasaser.free.aianatomy;

import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Device-local AES-GCM encrypted client credential. Never save plaintext or send it to another origin. */
final class SecureSettings {
    static final String ENDPOINT="secure_endpoint", DATA="secure_ciphertext", IV="secure_iv";
    private static final String ALIAS="aianatomy.private.client.v1";
    private SecureSettings() {}
    private static SecretKey key(boolean create)throws Exception{
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if(store.containsAlias(ALIAS))return (SecretKey)store.getKey(ALIAS,null);
        if(!create)throw new IllegalStateException("Anahtar yeniden girilmeli.");
        KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).setRandomizedEncryptionRequired(true).build());
        return g.generateKey();
    }
    static boolean saved(SharedPreferences p){return p.contains(ENDPOINT)&&p.contains(DATA)&&p.contains(IV);}
    static void save(SharedPreferences p,String host,String token)throws Exception{
        host=StudioRules.endpoint(host);
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key(true));
        c.updateAAD(host.getBytes(StandardCharsets.UTF_8));
        String val=Base64.encodeToString(c.doFinal(token.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
        if(!p.edit().putString(ENDPOINT,host).putString(DATA,val).putString(IV,Base64.encodeToString(c.getIV(),Base64.NO_WRAP)).commit())throw new IllegalStateException("Anahtar kaydedilemedi.");
    }
    static String read(SharedPreferences p,String host)throws Exception{
        if(!saved(p)||!host.equals(p.getString(ENDPOINT,"")))throw new IllegalArgumentException("Bu sunucu için kayıtlı anahtar yok.");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Base64.decode(p.getString(IV,""),Base64.NO_WRAP)));
        c.updateAAD(host.getBytes(StandardCharsets.UTF_8));
        return new String(c.doFinal(Base64.decode(p.getString(DATA,""),Base64.NO_WRAP)),StandardCharsets.UTF_8);
    }
    static void forget(SharedPreferences p){
        p.edit().remove(ENDPOINT).remove(DATA).remove(IV).remove("auto_connect").apply();
        try{KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);store.deleteEntry(ALIAS);}catch(Exception ignored){}
    }
}
