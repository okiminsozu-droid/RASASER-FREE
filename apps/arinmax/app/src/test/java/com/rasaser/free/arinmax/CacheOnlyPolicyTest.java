package com.rasaser.free.arinmax;

import org.junit.Test;
import static org.junit.Assert.*;

public class CacheOnlyPolicyTest {
    @Test public void requiresExplicitCacheOnlyHelp(){
        assertTrue(CacheOnlyPolicy.supports(33,"Package manager commands:\n  clear [--user USER_ID] [--cache-only] PACKAGE\n"));
        assertFalse(CacheOnlyPolicy.supports(33,"  clear [--user USER_ID] PACKAGE\n"));
        assertFalse(CacheOnlyPolicy.supports(33,"Unknown option: --cache-only"));
    }
    @Test public void fixedArgumentsAndCurrentProfile(){
        assertArrayEquals(new String[]{"/system/bin/pm","clear","--user","10","--cache-only","com.example.app"},
            CacheOnlyPolicy.command(33,1010001,"com.example.app"));
    }
    @Test public void oldAndroidIsAlwaysBlocked(){
        String advertised="  clear [--user USER_ID] [--cache-only] PACKAGE\n";
        for(int sdk:new int[]{26,30,31,32}){
            assertFalse(CacheOnlyPolicy.supports(sdk,advertised));
            assertNull(CacheOnlyPolicy.command(sdk,10001,"com.example.app"));
        }
        assertTrue(CacheOnlyPolicy.supports(33,advertised));
        assertTrue(CacheOnlyPolicy.supports(36,advertised));
    }
    @Test public void rejectsUnsafeInput(){
        for(String pkg:new String[]{null,"android","--user","com.app;id","com.app\n","com.app --user 0","com.app/../other"})
            assertNull(CacheOnlyPolicy.command(33,10001,pkg));
        assertNull(CacheOnlyPolicy.command(33,2000,"com.example.app"));
        assertNull(CacheOnlyPolicy.command(33,0,"com.example.app"));
    }
}
