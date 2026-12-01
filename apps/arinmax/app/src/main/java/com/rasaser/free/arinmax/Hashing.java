package com.rasaser.free.arinmax;
import java.io.*;
import java.security.MessageDigest;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
final class Hashing {
    static String sha256(InputStream in, BooleanSupplier cancelled) throws Exception {
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        byte[] buf=new byte[65536];
        for(int n;(n=in.read(buf))!=-1;){
            if(cancelled.getAsBoolean())throw new CancellationException();
            if(n>0)digest.update(buf,0,n);
        }
        StringBuilder s=new StringBuilder(64);
        for(byte b:digest.digest())s.append(Character.forDigit((b>>>4)&15,16)).append(Character.forDigit(b&15,16));
        return s.toString();
    }
    private Hashing(){}
}
