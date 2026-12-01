package com.rasaser.free.arinmax;
import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.os.*;
import android.text.format.Formatter;
import android.widget.RemoteViews;
import java.util.concurrent.atomic.AtomicBoolean;

public final class QuickCleanWidget extends AppWidgetProvider {
 static final String ACTION="com.rasaser.free.arinmax.QUICK_CLEAN";
 private static final String DIRECT="com.rasaser.free.arinmax.WIDGET_LOCAL_CLEAN";
 private static final AtomicBoolean running=new AtomicBoolean(false);
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences("widget_clean_v1",Context.MODE_PRIVATE);}
 private static String label(Context c){
  Context l=Maintenance.localized(c);
  if(running.get())return l.getString(R.string.widget_clean_running);
  int state=prefs(c).getInt("state",0);
  if(state==1||state==2)return l.getString(R.string.widget_local_cache)+"\n"+l.getString(state==2?R.string.widget_clean_partial:R.string.cache_removed)+": "+Formatter.formatFileSize(l,prefs(c).getLong("bytes",0));
  if(state==3)return l.getString(R.string.trial_expired);
  if(state==4)return l.getString(R.string.setup);
  if(state==5)return l.getString(R.string.error);
  return l.getString(R.string.widget_local_cache);
 }
 @Override public void onUpdate(Context c,AppWidgetManager manager,int[] ids){
  for(int id:ids){
   RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.quick_clean_widget);
   v.setTextViewText(R.id.widget_title,label(c));
   Intent action=new Intent(c,QuickCleanWidget.class).setAction(DIRECT).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id);
   v.setOnClickPendingIntent(R.id.widget_root,PendingIntent.getBroadcast(c,id,action,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
   manager.updateAppWidget(id,v);
  }
 }
 @Override public void onReceive(Context context,Intent intent){
  if(!DIRECT.equals(intent.getAction())){super.onReceive(context,intent);return;}
  Context c=context.getApplicationContext();
  int id=intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);
  boolean valid=false;for(int installed:AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c,QuickCleanWidget.class)))if(installed==id)valid=true;
  if(!valid||!running.compareAndSet(false,true))return;
  PendingResult pending=goAsync();
  long deadline=SystemClock.elapsedRealtime()+4500L;
  new Thread(()->{
   try{
    refresh(c);
    if(!c.getSharedPreferences("local_setup",Context.MODE_PRIVATE).getBoolean("setup_done",false)){prefs(c).edit().putInt("state",4).commit();return;}
    if(!PremiumAccess.allowed(c)){prefs(c).edit().putInt("state",3).commit();return;}
    WidgetCacheCleaner.Result result=WidgetCacheCleaner.clean(c,deadline);
    prefs(c).edit().putInt("state",result.partial?2:1).putLong("bytes",result.bytes).putLong("time",System.currentTimeMillis()).commit();
   }catch(Exception e){prefs(c).edit().putInt("state",5).apply();}
   finally{running.set(false);try{refresh(c);}finally{pending.finish();}}
  },"arinmax-widget-clean").start();
 }
 static void refresh(Context c){AppWidgetManager manager=AppWidgetManager.getInstance(c);new QuickCleanWidget().onUpdate(c,manager,manager.getAppWidgetIds(new ComponentName(c,QuickCleanWidget.class)));}
}
