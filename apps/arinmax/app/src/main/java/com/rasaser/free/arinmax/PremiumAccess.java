package com.rasaser.free.arinmax;
import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Locale;
import javax.crypto.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

final class PremiumAccess {
 private static final String PREF="arinmax_entitlement_v1";
 private static final String TRIAL_KEY="rasaser.arinmax.trial.hmac.v1", OWNER_KEY="rasaser.arinmax.owner.hmac.v1";
 private static final String ENDPOINT="https://rasaser-bagimsiz-kullanici-girisi.okiminsozu.workers.dev/v1/promo/redeem";
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
 private static synchronized byte[] seal(String alias,String data)throws Exception{
  KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
  Key key=ks.getKey(alias,null);
  if(key==null){
   KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256,"AndroidKeyStore");
   g.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY).setDigests(KeyProperties.DIGEST_SHA256).build());
   key=g.generateKey();
  }
  Mac mac=Mac.getInstance("HmacSHA256");mac.init(key);return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
 }
 private static String encoded(String alias,String body)throws Exception{return Base64.encodeToString(seal(alias,body),Base64.NO_WRAP);}
 private static boolean valid(String alias,String body,String hmac)throws Exception{return body!=null&&hmac!=null&&MessageDigest.isEqual(seal(alias,body),Base64.decode(hmac,Base64.NO_WRAP));}
 private static synchronized void saveTrial(SharedPreferences p,long start,long last)throws Exception{
  String body=start+"|"+last;
  if(!p.edit().putString("trial",body).putString("trial_seal",encoded(TRIAL_KEY,body)).commit())throw new IOException();
 }
 static synchronized int days(Context c){
  try{
   SharedPreferences p=prefs(c);long now=System.currentTimeMillis();
   String body=p.getString("trial",null),sig=p.getString("trial_seal",null);
   if(body==null){if(sig!=null||now<=0)return 0;saveTrial(p,now,now);return 15;}
   if(!valid(TRIAL_KEY,body,sig))return 0;
   String[] fields=body.split("\\|",-1);if(fields.length!=2)return 0;
   long start=Long.parseLong(fields[0]),last=Long.parseLong(fields[1]);
   if(start<=0||last<start||now<last-120000L)return 0;
   long observed=Math.max(now,last);if(observed>last)saveTrial(p,start,observed);
   return TrialWindow.daysLeft(start,observed);
  }catch(Exception e){return 0;}
 }
 private static synchronized String installation(Context c)throws Exception{
  SharedPreferences p=prefs(c);String id=p.getString("install",null);if(id!=null)return id;
  byte[] bytes=new byte[24];new SecureRandom().nextBytes(bytes);
  id=Base64.encodeToString(bytes,Base64.URL_SAFE|Base64.NO_WRAP|Base64.NO_PADDING);
  if(!p.edit().putString("install",id).commit())throw new IOException();return id;
 }
 static synchronized boolean owner(Context c){
  try{
   SharedPreferences p=prefs(c);String body=p.getString("receipt",null),id=p.getString("install",null);
   return id!=null&&body!=null&&body.startsWith(c.getPackageName()+"|"+id+"|")&&body.endsWith("|owner_lifetime")&&valid(OWNER_KEY,body,p.getString("receipt_seal",null));
  }catch(Exception e){return false;}
 }
 static boolean allowed(Context c){return owner(c)||days(c)>0;}
 // Network is used only for this explicit owner activation; never sends media, file names or usage data.
 static int redeem(Context c,String input){
  String code=input.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+","");
  if(code.length()<15||code.length()>64)return R.string.promo_invalid;
  HttpsURLConnection conn=null;
  try{
   String id=installation(c);
   byte[] request=new JSONObject().put("packageName",c.getPackageName()).put("installationId",id).put("code",code).toString().getBytes(StandardCharsets.UTF_8);
   conn=(HttpsURLConnection)new URL(ENDPOINT).openConnection();
   conn.setRequestMethod("POST");conn.setConnectTimeout(12000);conn.setReadTimeout(12000);conn.setInstanceFollowRedirects(false);conn.setDoOutput(true);
   conn.setRequestProperty("Content-Type","application/json; charset=utf-8");conn.setRequestProperty("Accept","application/json");conn.setFixedLengthStreamingMode(request.length);
   try(OutputStream out=conn.getOutputStream()){out.write(request);}
   int status=conn.getResponseCode();
   InputStream stream=status>=200&&status<300?conn.getInputStream():conn.getErrorStream();
   if(stream==null)return R.string.promo_failed;
   ByteArrayOutputStream bytes=new ByteArrayOutputStream();
   try(InputStream in=stream){byte[] buf=new byte[1024];for(int n;(n=in.read(buf))!=-1;){if(bytes.size()+n>4096)return R.string.promo_failed;bytes.write(buf,0,n);}}
   JSONObject json=new JSONObject(new String(bytes.toByteArray(),StandardCharsets.UTF_8));
   boolean accepted=status==200&&json.optBoolean("ok",false)&&json.optBoolean("active",false)&&"owner_lifetime".equals(json.optString("scope"))&&c.getPackageName().equals(json.optString("packageName"))&&id.equals(json.optString("installationId"))&&!json.optBoolean("renewalRequired",true);
   if(!accepted)return R.string.promo_failed;
   String body=c.getPackageName()+"|"+id+"|"+json.getLong("issuedAt")+"|owner_lifetime";
   if(!prefs(c).edit().putString("receipt",body).putString("receipt_seal",encoded(OWNER_KEY,body)).commit())return R.string.promo_failed;
   return R.string.premium_active;
  }catch(Exception e){return R.string.promo_connection;}finally{if(conn!=null)conn.disconnect();}
 }
 private PremiumAccess(){}
}
