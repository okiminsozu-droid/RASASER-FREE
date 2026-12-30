package com.rasaser.free.aianatomy;

import java.io.*;
import java.security.MessageDigest;
import java.util.Locale;
/** Verified completed media only. Source and target use the device's authorized document provider. */
final class MediaFiles {
    private MediaFiles(){}
    static String sha256(File f)throws Exception{
        try(InputStream in=new FileInputStream(f)){return digest(in,null,Long.MAX_VALUE).hash;}
    }
    static final class CountedHash {
        final long count;final String hash;
        CountedHash(long n,String h){count=n;hash=h;}
    }
    static CountedHash digest(InputStream in,OutputStream out,long max)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        byte[] buffer=new byte[65536];long n=0;int size;
        while((size=in.read(buffer))!=-1){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("İşlem kesildi.");
            if(size>max-n)throw new IOException("Dosya doğrulanmış boyutu aşıyor.");
            md.update(buffer,0,size);if(out!=null)out.write(buffer,0,size);n+=size;
        }
        StringBuilder hex=new StringBuilder(64);for(byte b:md.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
        return new CountedHash(n,hex.toString());
    }
    static boolean matches(CountedHash actual,long bytes,String hash){return bytes>0&&actual.count==bytes&&hash!=null&&hash.matches("[0-9a-f]{64}")&&hash.equals(actual.hash);}
    static File importVerified(InputStream in,File directory,String job,long bytes,String hash)throws Exception{
        StudioRules.jobId(job);
        if(bytes<=0||hash==null||!hash.matches("[0-9a-f]{64}"))throw new IOException("Geçerli dosya doğrulaması yok.");
        if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Önbellek açılamadı.");
        if(directory.getUsableSpace()<bytes)throw new IOException("Cihazda yeterli boş alan yok.");
        File target=new File(directory,job+"-"+hash+".mp4");
        File temp=File.createTempFile("media-",".partial",directory);
        boolean success=false;
        try{
            CountedHash actual;
            try(FileOutputStream out=new FileOutputStream(temp)){actual=digest(in,out,bytes);}
            if(!matches(actual,bytes,hash))throw new IOException("Bu dosya seçili projenin doğrulanmış videosu değil.");
            if(target.exists()&&!target.delete())throw new IOException("Önbellek güncellenemedi.");
            if(!temp.renameTo(target))throw new IOException("Dosya önbelleğe alınamadı.");
            success=true;return target;
        }finally{if(!success)temp.delete();}
    }
}
