package com.rasaser.free.arinmax;
import android.app.job.*;
import android.os.*;
import java.util.concurrent.*;
import org.json.JSONObject;

/** Android schedules this read-only job; no network or foreground service required. */
public final class MaintenanceJob extends JobService {
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final Handler main=new Handler(Looper.getMainLooper());
 private Future<?> running;private int generation;
 @Override public boolean onStartJob(JobParameters params){
  if(running!=null)running.cancel(true);
  final int token=++generation;final long revision=params.getExtras().getLong("revision",-1);
  running=worker.submit(()->{
   try{
    if(Maintenance.days(this)==0||Maintenance.revision(this)!=revision)return;
    if(!PremiumAccess.allowed(this)){
     main.post(()->{if(token==generation)Maintenance.stopIfExpired(this);});return;
    }
    java.util.function.BooleanSupplier stop=()->Thread.currentThread().isInterrupted()||Maintenance.revision(this)!=revision;
    JSONObject row=Maintenance.scan(this,true,stop);
    if(Maintenance.record(this,row,true,revision,stop))Maintenance.notifyResult(this,row,revision);
   }catch(Exception ignored){}
   finally{main.post(()->{if(token==generation){running=null;jobFinished(params,false);}});}
  });
  return true;
 }
 @Override public boolean onStopJob(JobParameters params){
  generation++;if(running!=null){running.cancel(true);running=null;}return false;
 }
 @Override public void onDestroy(){
  generation++;if(running!=null)running.cancel(true);worker.shutdownNow();super.onDestroy();
 }
}
