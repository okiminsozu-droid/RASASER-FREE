package com.rasaser.free.arinmax;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import rikka.shizuku.Shizuku;

/** Foreground, user-confirmed cache-only session. */
final class ShizukuCache {
    static final int REQUEST=1901;
    static boolean running(){
        try{return Shizuku.pingBinder()&&!Shizuku.isPreV11()&&Shizuku.getVersion()>=13;}catch(RuntimeException e){return false;}
    }
    static boolean authorized(){
        try{return running()&&Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED;}
        catch(RuntimeException e){return false;}
    }
    static final class Report {
        int ok,failed,skipped; boolean unsupported,disconnected;
    }
    static int trim(Context context,long bytes,BooleanSupplier stop){
        if(!authorized()||stop.getAsBoolean())return CacheOnlyService.FAILED;
        try{
            if(Shizuku.checkRemotePermission("android.permission.CLEAR_APP_CACHE")!=PackageManager.PERMISSION_GRANTED)
                return CacheOnlyService.UNSUPPORTED;
        }catch(RuntimeException e){return CacheOnlyService.FAILED;}
        Shizuku.UserServiceArgs args=new Shizuku.UserServiceArgs(new ComponentName(context,CacheOnlyService.class))
            .processNameSuffix("cacheonly").daemon(false).version(25);
        AtomicReference<ICacheOnlyService> remote=new AtomicReference<>();
        CountDownLatch ready=new CountDownLatch(1);
        ServiceConnection connection=new ServiceConnection(){
            @Override public void onServiceConnected(ComponentName name,IBinder service){remote.set(ICacheOnlyService.Stub.asInterface(service));ready.countDown();}
            @Override public void onServiceDisconnected(ComponentName name){remote.set(null);ready.countDown();}
        };
        boolean bound=false;
        try{
            Shizuku.bindUserService(args,connection);bound=true;
            if(!ready.await(15,TimeUnit.SECONDS)||remote.get()==null)return CacheOnlyService.TIMEOUT;
            if(stop.getAsBoolean()||!authorized())return CacheOnlyService.FAILED;
            ICacheOnlyService svc=remote.get();
            return svc==null?CacheOnlyService.FAILED:svc.trimCache(bytes);
        }catch(InterruptedException e){Thread.currentThread().interrupt();return CacheOnlyService.TIMEOUT;}
        catch(Exception e){return CacheOnlyService.FAILED;}
        finally{if(bound)try{Shizuku.unbindUserService(args,connection,true);}catch(RuntimeException ignored){}}
    }
    static Report clean(Context context,List<String> packages,BooleanSupplier stop){
        Report result=new Report();
        if(!authorized()){result.disconnected=true;result.skipped=packages.size();return result;}
        // AOSP may advertise the command but silently ignore shell calls without this permission.
        try {
            if(Shizuku.checkRemotePermission("android.permission.INTERNAL_DELETE_CACHE_FILES")
                    !=PackageManager.PERMISSION_GRANTED){
                result.unsupported=true;result.skipped=packages.size();return result;
            }
        }catch(RuntimeException e){result.disconnected=true;result.skipped=packages.size();return result;}
        if(stop.getAsBoolean()){result.skipped=packages.size();return result;}
        Shizuku.UserServiceArgs args=new Shizuku.UserServiceArgs(new ComponentName(context,CacheOnlyService.class))
            .processNameSuffix("cacheonly").daemon(false).version(25);
        AtomicReference<ICacheOnlyService> remote=new AtomicReference<>();
        CountDownLatch connected=new CountDownLatch(1);
        ServiceConnection connection=new ServiceConnection(){
            @Override public void onServiceConnected(ComponentName name,IBinder service){
                remote.set(ICacheOnlyService.Stub.asInterface(service));connected.countDown();
            }
            @Override public void onServiceDisconnected(ComponentName name){remote.set(null);connected.countDown();}
        };
        boolean bound=false;
        try{
            Shizuku.bindUserService(args,connection);bound=true;
            if(!connected.await(15,TimeUnit.SECONDS)||remote.get()==null){result.disconnected=true;return result;}
            int capability=remote.get().capability();
            if(capability!=CacheOnlyService.OK){result.unsupported=capability==CacheOnlyService.UNSUPPORTED;result.disconnected=!result.unsupported;return result;}
            for(String pkg:packages){
                if(stop.getAsBoolean()||Thread.currentThread().isInterrupted())break;
                ICacheOnlyService service=remote.get();
                if(!authorized()||service==null){result.disconnected=true;break;}
                int status=service.clearCache(pkg);
                if(status==CacheOnlyService.OK)result.ok++;
                else if(status==CacheOnlyService.UNSUPPORTED){result.unsupported=true;break;}
                else {result.failed++;if(status==CacheOnlyService.TIMEOUT){result.disconnected=true;break;}}
            }
        }catch(InterruptedException e){Thread.currentThread().interrupt();result.disconnected=true;}
        catch(Exception e){result.disconnected=true;}
        finally{
            result.skipped=packages.size()-result.ok-result.failed;
            if(bound)try{Shizuku.unbindUserService(args,connection,true);}catch(RuntimeException ignored){}
        }
        return result;
    }
}
