package com.rasaser.free.arinmax;
import org.junit.Test;
import static org.junit.Assert.*;

public class CoreResultTest {
    private static final String M="ARINMAX_0123456789abcdef0123456789abcdef=";
    @Test public void exactSuccess() throws Exception {
        assertEquals("Success",CoreResult.parse("Success\n"+M+"0\n",M));
    }
    @Test public void missingOrPartialMarker() throws Exception {
        assertNull(CoreResult.parse("Success\n",M));
        assertNull(CoreResult.parse("Success\n"+M+"0",M));
        assertNull(CoreResult.parse("Success\nARINMAX_aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa=0\n",M));
    }
    @Test public void failedAndMalformedStatusNeverSucceeds() throws Exception {
        for(String s:new String[]{"1\n","00\n","0\nextra","-1\n","\n"}){
            try{CoreResult.parse("Success\n"+M+s,M);fail("Accepted "+s);}catch(java.io.IOException expected){}
        }
    }
}
