package com.rasaser.free.arinmax;

import android.os.Binder;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** Shizuku UserService. No arbitrary shell, file access or full-data clear. */
public final class CacheOnlyService extends ICacheOnlyService.Stub {
    static final int OK=0, UNSUPPORTED=1, FAILED=2, TIMEOUT=3;
    private static final Pattern PACKAGE=Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+");
    private Integer supported;
    @Override public synchronized int capability(){
        if(supported==null){
            Result r=run("/system/bin/pm","help");
            supported=r.code==OK && r.output.contains("--cache-only") ? OK : (r.code==TIMEOUT?TIMEOUT:UNSUPPORTED);
        }
        return supported;
    }
    @Override public synchronized int clearCache(String pkg){
        int caller=Binder.getCallingUid();
        // Only the requesting Android application user, never another profile.
        if(caller%100000<10000 || pkg==null || pkg.length()>255 || !PACKAGE.matcher(pkg).matches())return FAILED;
        int available=capability(); if(available!=OK)return available;
        Result r=run("/system/bin/pm","clear","--user",Integer.toString(caller/100000),"--cache-only",pkg);
        if(r.code!=OK)return r.code;
        return r.output.trim().equals("Success")?OK:FAILED;
    }
    @Override public void destroy(){System.exit(0);}
    private static final class Result {
        final int code; final String output;
        Result(int c,String s){code=c;output=s;}
    }
    private static Result run(String... args){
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
            if(!p.waitFor(12,TimeUnit.SECONDS)){p.destroyForcibly();return new Result(TIMEOUT,"");}
            drain.join(1500);
            if(drain.isAlive())return new Result(FAILED,"");
            return new Result(p.exitValue()==0?OK:FAILED,new String(out.toByteArray(),StandardCharsets.UTF_8));
        }catch(InterruptedException e){Thread.currentThread().interrupt();return new Result(TIMEOUT,"");}
        catch(Exception e){return new Result(FAILED,"");}
        finally{if(process!=null&&process.isAlive())process.destroyForcibly();}
    }
}
