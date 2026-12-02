package com.rasaser.free.arinmax;

import android.os.Binder;
import android.os.Build;
import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** Shizuku UserService. No arbitrary shell, file access or full-data clear. */
public final class CacheOnlyService extends ICacheOnlyService.Stub {
    static final int OK=0, UNSUPPORTED=1, FAILED=2, TIMEOUT=3;
    private final int ownerUid;
    private Integer supported;
    public CacheOnlyService(){ownerUid=-1;}
    public CacheOnlyService(Context context){ownerUid=context==null?-1:context.getApplicationInfo().uid;}
    private boolean authorizedCaller(){return ownerUid>=10000&&Binder.getCallingUid()==ownerUid;}
    @Override public synchronized int capability(){
        if(!authorizedCaller())return FAILED;
        if(Build.VERSION.SDK_INT<33)return UNSUPPORTED;
        if(supported==null){
            Result r=run("/system/bin/pm","help");
            supported=r.code==OK && CacheOnlyPolicy.supports(r.output) ? OK : (r.code==TIMEOUT?TIMEOUT:UNSUPPORTED);
        }
        return supported;
    }
    @Override public synchronized int clearCache(String pkg){
        if(!authorizedCaller())return FAILED;
        int caller=Binder.getCallingUid();
        // Only the requesting Android application user, never another profile.
        String[] command=CacheOnlyPolicy.command(caller,pkg);if(command==null)return FAILED;
        int available=capability(); if(available!=OK)return available;
        Result r=run(command);
        if(r.code!=OK)return r.code;
        return r.output.trim().equals("Success")?OK:FAILED;
    }
    @Override public synchronized int trimCache(long requested){
        if(!authorizedCaller())return FAILED;
        // Global Android trim cannot restrict profiles. Decline on multi-user devices.
        Result users=run("/system/bin/pm","list","users");
        if(users.code!=OK||!CacheOnlyPolicy.singleOwner(users.output))return UNSUPPORTED;
        java.io.File data=android.os.Environment.getDataDirectory();
        String[] command=CacheOnlyPolicy.trimCommand(Binder.getCallingUid(),data.getUsableSpace(),data.getTotalSpace(),requested);
        if(command==null)return FAILED;
        Result result=runTimed(60,command);
        // No output means only that the request returned; caller must remeasure.
        return result.code==OK&&result.output.trim().isEmpty()?OK:(result.code==OK?FAILED:result.code);
    }
    @Override public void destroy(){int uid=Binder.getCallingUid();if(uid==0||uid==2000||authorizedCaller())System.exit(0);}
    private static final class Result {
        final int code; final String output;
        Result(int c,String s){code=c;output=s;}
    }
    private static Result run(String... args){return runTimed(12,args);}
    private static Result runTimed(long seconds,String... args){
        Process process=null;
        try{
            process=new ProcessBuilder(args).redirectErrorStream(true).start();
            final Process p=process;
            final ByteArrayOutputStream out=new ByteArrayOutputStream();
            Thread drain=new Thread(()->{
                try(InputStream in=p.getInputStream()){
                    byte[] b=new byte[4096];int n;
                    while((n=in.read(b))!=-1){if(out.size()<131072)out.write(b,0,Math.min(n,131072-out.size()));}
                }catch(Exception ignored){}
            },"cache-command-output");
            drain.setDaemon(true);drain.start();
            if(!p.waitFor(seconds,TimeUnit.SECONDS)){p.destroyForcibly();return new Result(TIMEOUT,"");}
            drain.join(1500);
            if(drain.isAlive())return new Result(FAILED,"");
            return new Result(p.exitValue()==0?OK:FAILED,new String(out.toByteArray(),StandardCharsets.UTF_8));
        }catch(InterruptedException e){Thread.currentThread().interrupt();return new Result(TIMEOUT,"");}
        catch(Exception e){return new Result(FAILED,"");}
        finally{if(process!=null&&process.isAlive())process.destroyForcibly();}
    }
}
