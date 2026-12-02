package com.rasaser.free.arinmax;

import java.util.regex.Pattern;

final class CacheOnlyPolicy {
    private static final Pattern PACKAGE=Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+");
    private static final Pattern HELP=Pattern.compile("(?m)^\\s*clear\\s+[^\\r\\n]*--cache-only[^\\r\\n]*PACKAGE\\s*$");
    static boolean supports(String output){return output!=null&&HELP.matcher(output).find();}
    static String[] command(int caller,String pkg){
        if(caller<0||caller%100000<10000||pkg==null||pkg.length()>255||!PACKAGE.matcher(pkg).matches())return null;
        return new String[]{"/system/bin/pm","clear","--user",Integer.toString(caller/100000),"--cache-only",pkg};
    }
    // A free-space target, not a request to delete that many bytes. Never exceed volume size.
    static final long MAX_TRIM_BYTES=4L*1024*1024*1024;
    static String[] trimCommand(int caller,long free,long total,long requested){
        if(caller<10000||caller>=100000||free<0||total<=free||requested<=0)return null;
        long extra=Math.min(Math.min(requested,MAX_TRIM_BYTES),total-free);
        if(extra<=0)return null;
        return new String[]{"/system/bin/pm","trim-caches",Long.toString(free+extra),"internal"};
    }
    static boolean singleOwner(String output){
        if(output==null)return false;
        java.util.regex.Matcher m=Pattern.compile("UserInfo\\{(\\d+):").matcher(output);
        return m.find()&&"0".equals(m.group(1))&&!m.find();
    }
    private CacheOnlyPolicy(){}
}
