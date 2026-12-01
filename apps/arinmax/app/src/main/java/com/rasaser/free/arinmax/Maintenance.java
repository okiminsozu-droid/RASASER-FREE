package com.rasaser.free.arinmax;
import android.Manifest;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.*;
import android.text.format.Formatter;
import org.json.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Read-only local summaries; no file names, URIs, or automatic deletion. */
final class Maintenance {
 static final int JOB_ID=901,NOTICE_ID=902;
 static final String CHANNEL="arinmax_maintenance";
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("maintenance_v1",Context.MODE_PRIVATE);}
 static int days(Context c){int d=prefs(c).getInt("days",0);return MaintenancePolicy.validDays(d)?d:0;}
 static int threshold(Context c){int p=prefs(c).getInt("threshold",90);return MaintenancePolicy.validThreshold(p)?p:90;}
 static boolean alerts(Context c){return prefs(c).getBoolean("alerts",true);}
 static long revision(Context c){return prefs(c).getLong("revision",0);}
 static boolean notifications(Context c){
  NotificationManager n=c.getSystemService(NotificationManager.class);
  if(n==null||!n.areNotificationsEnabled())return false;
  if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false;
  NotificationChannel channel=n.getNotificationChannel(CHANNEL);return channel==null||channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
 }
 static boolean scheduled(Context c){JobScheduler j=c.getSystemService(JobScheduler.class);return j!=null&&j.getPendingJob(JOB_ID)!=null;}
 static synchronized boolean configure(Context c,int days,int threshold,boolean alerts){
  if(!MaintenancePolicy.validDays(days)||!MaintenancePolicy.validThreshold(threshold))return false;
  if(days!=0&&!PremiumAccess.allowed(c))return false;
  JobScheduler scheduler=c.getSystemService(JobScheduler.class);
  if(scheduler==null)return false;
  long rev=revision(c)+1;
  scheduler.cancel(JOB_ID);
  NotificationManager notifications=c.getSystemService(NotificationManager.class);if(notifications!=null)notifications.cancel(NOTICE_ID);
  if(!prefs(c).edit().putInt("days",days).putInt("threshold",threshold).putBoolean("alerts",alerts).putLong("revision",rev).commit())return false;
  if(days==0)return true;
  try{
   PersistableBundle extras=new PersistableBundle();extras.putLong("revision",rev);
   JobInfo job=new JobInfo.Builder(JOB_ID,new ComponentName(c,MaintenanceJob.class))
    .setPeriodic(MaintenancePolicy.interval(days)).setPersisted(true).setRequiresBatteryNotLow(true).setExtras(extras).build();
   if(scheduler.schedule(job)==JobScheduler.RESULT_SUCCESS)return true;
  }catch(Exception ignored){}
  prefs(c).edit().putInt("days",0).commit();return false;
 }
 static synchronized void stopIfExpired(Context c){
  if(days(c)!=0&&!PremiumAccess.allowed(c))configure(c,0,threshold(c),alerts(c));
 }
 static boolean has(Context c,String p){return c.checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED;}
 static boolean anyMedia(Context c){
  if(Build.VERSION.SDK_INT<33)return has(c,Manifest.permission.READ_EXTERNAL_STORAGE);
  return has(c,Manifest.permission.READ_MEDIA_IMAGES)||has(c,Manifest.permission.READ_MEDIA_VIDEO)||has(c,Manifest.permission.READ_MEDIA_AUDIO)||(Build.VERSION.SDK_INT>=34&&has(c,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED));
 }
 static boolean fullMedia(Context c){
  return Build.VERSION.SDK_INT<33?has(c,Manifest.permission.READ_EXTERNAL_STORAGE):has(c,Manifest.permission.READ_MEDIA_IMAGES)&&has(c,Manifest.permission.READ_MEDIA_VIDEO)&&has(c,Manifest.permission.READ_MEDIA_AUDIO);
 }
 static JSONObject scan(Context c,boolean automatic,BooleanSupplier stop)throws Exception{
  LocalInventory.check(stop);if(!PremiumAccess.allowed(c))throw new CancellationException();
  StatFs fs=new StatFs(c.getFilesDir().getAbsolutePath());long total=fs.getTotalBytes(),free=fs.getAvailableBytes();int used=MaintenancePolicy.percent(total,free);
  if(used<0)throw new java.io.IOException("Invalid storage measurement");
  int count=0,skipped=0,unknown=0;long bytes=0;boolean accessed=anyMedia(c),partial=!fullMedia(c);
  if(accessed){
   LocalInventory.Result result=LocalInventory.media(c,stop);
   count=result.items.size();bytes=result.bytes();skipped=result.skipped;partial|=result.truncated||skipped>0;
   for(LocalInventory.Item i:result.items){LocalInventory.check(stop);if(i.bytes<0)unknown++;}
  }
  LocalInventory.check(stop);if(!PremiumAccess.allowed(c))throw new CancellationException();
  return new JSONObject().put("time",System.currentTimeMillis()).put("automatic",automatic).put("total",total).put("free",free).put("used",used)
   .put("media",accessed).put("partial",partial).put("count",count).put("bytes",bytes).put("skipped",skipped).put("unknown",unknown);
 }
 static synchronized JSONArray history(Context c){
  try{return new JSONArray(prefs(c).getString("history","[]"));}catch(Exception e){return new JSONArray();}
 }
 static synchronized boolean record(Context c,JSONObject result,boolean automatic,long rev,BooleanSupplier stop)throws Exception{
  LocalInventory.check(stop);if(!PremiumAccess.allowed(c))return false;
  if(automatic&&(days(c)==0||revision(c)!=rev))return false;
  JSONArray before=history(c),next=new JSONArray().put(result);
  for(int i=0;i<Math.min(before.length(),MaintenancePolicy.HISTORY_LIMIT-1);i++){JSONObject row=before.optJSONObject(i);if(row!=null)next.put(row);}
  return prefs(c).edit().putString("history",next.toString()).commit();
 }
 static synchronized void clear(Context c){prefs(c).edit().remove("history").apply();}
 static Context localized(Context c){
  if(Build.VERSION.SDK_INT>=33)return c;
  String lang=c.getSharedPreferences("local_setup",Context.MODE_PRIVATE).getString("language","");
  if(lang.isEmpty())return c;
  Configuration cfg=new Configuration(c.getResources().getConfiguration());cfg.setLocale(Locale.forLanguageTag(lang));return c.createConfigurationContext(cfg);
 }
 static synchronized void notifyResult(Context c,JSONObject row,long rev){
  if(days(c)==0||revision(c)!=rev||!alerts(c)||!PremiumAccess.allowed(c)||!notifications(c))return;
  Context l=localized(c);NotificationManager manager=c.getSystemService(NotificationManager.class);if(manager==null)return;
  manager.createNotificationChannel(new NotificationChannel(CHANNEL,l.getString(R.string.maintenance),NotificationManager.IMPORTANCE_DEFAULT));
  int used=row.optInt("used",-1);boolean high=used>=threshold(c);
  String title=l.getString(high?R.string.maint_warning:R.string.maint_done);
  String content=l.getString(R.string.maint_used)+": "+used+"% · "+l.getString(R.string.free)+": "+Formatter.formatFileSize(l,row.optLong("free",0));
  Intent open=new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
  PendingIntent pending=PendingIntent.getActivity(c,NOTICE_ID,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  Notification notice=new Notification.Builder(l,CHANNEL).setSmallIcon(R.drawable.maintenance_notice).setContentTitle(title).setContentText(content)
   .setContentIntent(pending).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).build();
  try{manager.notify(NOTICE_ID,notice);}catch(SecurityException ignored){}
 }
 private Maintenance(){}
}
