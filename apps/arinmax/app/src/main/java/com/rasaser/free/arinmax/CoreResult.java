package com.rasaser.free.arinmax;

import java.io.IOException;

/** Parse only a complete, exact command-specific status line; partial output never succeeds. */
final class CoreResult {
    static String parse(String output,String marker) throws IOException {
        if(output==null||marker==null||!marker.matches("ARINMAX_[a-f0-9]{32}="))throw new IOException("invalid marker");
        int start=output.lastIndexOf("\n"+marker);
        if(start<0)return null;
        int end=output.indexOf('\n',start+1);
        if(end<0)return null;
        if(end!=output.length()-1||!"0".equals(output.substring(start+1+marker.length(),end)))throw new IOException("command refused or malformed result");
        return output.substring(0,start);
    }
    private CoreResult(){}
}
