package com.rasaser.free.arinmax;

import java.util.regex.Pattern;

final class CacheOnlyPolicy {
    private static final Pattern PACKAGE=Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+");
    private static final Pattern HELP=Pattern.compile("(?m)^\\s*clear\\s+[^\\r\\n]*--cache-only[^\\r\\n]*PACKAGE\\s*$");
    static boolean supportedSdk(int sdk){return sdk>=33;}
    static boolean supports(int sdk,String output){return supportedSdk(sdk)&&supports(output);}
    private static boolean supports(String output){return output!=null&&HELP.matcher(output).find();}
    static String[] command(int sdk,int caller,String pkg){
        if(!supportedSdk(sdk)||caller<0||caller%100000<10000||pkg==null||pkg.length()>255||!PACKAGE.matcher(pkg).matches())return null;
        return new String[]{"/system/bin/pm","clear","--user",Integer.toString(caller/100000),"--cache-only",pkg};
    }
    private CacheOnlyPolicy(){}
}
