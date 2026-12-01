package com.rasaser.free.arinmax;

import android.os.Build;
import android.os.Process;
import io.github.muntashirakon.adb.AbsAdbConnectionManager;
import io.github.muntashirakon.adb.AdbStream;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.Certificate;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/** ARINMAX CORE ENGINE: local, foreground, explicitly confirmed, cache-only.
 * No generic terminal, no remote host, no persistent ADB credentials.
 */
final class CoreCache {
    private static final String HOST="127.0.0.1";
    private static final AtomicBoolean BUSY=new AtomicBoolean();
    private static Session session;
    private static boolean paired;
    static final class Report {
        volatile int ok,failed,skipped;
        volatile boolean unsupported,disconnected;
        Report snapshot(int total){
            Report r=new Report();r.ok=ok;r.failed=failed;r.skipped=Math.max(0,total-r.ok-r.failed);
            r.unsupported=unsupported;r.disconnected=disconnected;return r;
        }
    }
    private static final class Session extends AbsAdbConnectionManager {
        private final PrivateKey key;
        private final Certificate cert;
        Session() throws Exception {
            KeyPairGenerator generator=KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048,new SecureRandom());
            KeyPair pair=generator.generateKeyPair();key=pair.getPrivate();
            long now=System.currentTimeMillis();
            X500Name name=new X500Name("CN=ARINMAX CORE");
            cert=new JcaX509CertificateConverter().getCertificate(
                new JcaX509v3CertificateBuilder(name,new BigInteger(128,new SecureRandom()).add(BigInteger.ONE),
                    new Date(now-60000),new Date(now+30L*86400000),name,pair.getPublic())
                    .build(new JcaContentSignerBuilder("SHA256withRSA").build(key)));
            setApi(Build.VERSION.SDK_INT);
            setHostAddress(HOST);setTimeout(10,TimeUnit.SECONDS);setThrowOnUnauthorised(true);
        }
        @Override protected PrivateKey getPrivateKey(){return key;}
        @Override protected Certificate getCertificate(){return cert;}
        @Override protected String getDeviceName(){return "ARINMAX CORE";}
    }
    private static boolean stopped(BooleanSupplier stop){return Thread.currentThread().isInterrupted()||stop.getAsBoolean();}
    static Report clean(int pairPort,String code,int port,List<String> packages,BooleanSupplier stop){
        Report report=new Report();
        if(!CacheOnlyPolicy.supportedSdk(Build.VERSION.SDK_INT)){report.unsupported=true;return report.snapshot(packages.size());}
        if(port<1||port>65535||pairPort<0||pairPort>65535||(pairPort>0&&(pairPort==port||code==null||!code.matches("[0-9]{6}")))||!BUSY.compareAndSet(false,true)){
            report.disconnected=true;return report.snapshot(packages.size());
        }
        List<String> selected=new ArrayList<>(new LinkedHashSet<>(packages));
        AtomicBoolean cancel=new AtomicBoolean();
        ExecutorService io=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"arinmax-local-cache");t.setDaemon(true);return t;});
        Future<?> task=io.submit(()->{
            try{
                BooleanSupplier halt=()->cancel.get()||stopped(stop);
                if(halt.getAsBoolean())return;
                if(session==null){session=new Session();paired=false;}
                session.disconnect();
                if(pairPort>0){paired=false;paired=session.pair(HOST,pairPort,code);}
                if(!paired){report.disconnected=true;return;}
                if(halt.getAsBoolean())return;
                if(!session.connect(HOST,port)||!session.isConnected()){report.disconnected=true;return;}
                if(halt.getAsBoolean())return;
                if(!"2000".equals(run(session,"id -u").trim())){report.unsupported=true;return;}
                int caller=Process.myUid(),user=caller/100000;
                if(!Integer.toString(user).equals(run(session,"am get-current-user").trim())){report.unsupported=true;return;}
                if(!CacheOnlyPolicy.supports(Build.VERSION.SDK_INT,run(session,"pm help"))){report.unsupported=true;return;}
                for(String pkg:selected){
                    if(halt.getAsBoolean()||!session.isConnected())break;
                    if(!Integer.toString(user).equals(run(session,"am get-current-user").trim())){report.unsupported=true;break;}
                    if(halt.getAsBoolean())break;
                    String[] command=CacheOnlyPolicy.command(Build.VERSION.SDK_INT,caller,pkg);
                    if(command==null){report.failed++;continue;}
                    try{
                        String result=run(session,String.join(" ",command));
                        if("Success".equals(result.trim()))report.ok++;else report.failed++;
                    }catch(IOException e){report.disconnected=true;break;}
                }
            }catch(InterruptedException e){Thread.currentThread().interrupt();report.disconnected=true;}
            catch(Exception|LinkageError e){report.disconnected=true;}
            finally{
                try{if(session!=null)session.disconnect();}catch(Exception ignored){}
                BUSY.set(false);
            }
        });
        try{
            long deadline=android.os.SystemClock.elapsedRealtime()+180000L;
            while(true){
                if(stopped(stop)||android.os.SystemClock.elapsedRealtime()>=deadline){report.disconnected=true;break;}
                try{task.get(500,TimeUnit.MILLISECONDS);return report.snapshot(packages.size());}
                catch(TimeoutException ignored){}
            }
        }catch(InterruptedException e){Thread.currentThread().interrupt();report.disconnected=true;}
        catch(ExecutionException e){report.disconnected=true;}
        finally{cancel.set(true);task.cancel(true);io.shutdownNow();}
        return report.snapshot(packages.size());
    }
    // Only constant internal probes and validated CacheOnlyPolicy commands call this method.
    // The explicit exit marker ensures truncated/failed output never becomes a success.
    private static String run(Session s,String command) throws Exception {
        String marker="ARINMAX_"+UUID.randomUUID().toString().replace("-","")+"=";
        String wrapped=command+"; printf '\\n"+marker+"%s\\n' \"$?\"";
        try(AdbStream stream=s.openStream("shell:"+wrapped);InputStream input=stream.openInputStream()){
            ByteArrayOutputStream buffer=new ByteArrayOutputStream();
            byte[] bytes=new byte[4096];
            while(!Thread.currentThread().isInterrupted()){
                int n=input.read(bytes);if(n<0)break;if(n==0)continue;
                if(buffer.size()+n>262144)throw new IOException("output limit");
                buffer.write(bytes,0,n);
                String text=new String(buffer.toByteArray(),StandardCharsets.UTF_8).replace("\r","");
                String result=CoreResult.parse(text,marker);
                if(result!=null)return result;
            }
            throw new IOException("unconfirmed result");
        }
    }
    private CoreCache(){}
}
