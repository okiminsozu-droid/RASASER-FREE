package com.rasaser.free.arinmax;

import org.junit.Test;
import static org.junit.Assert.*;

public class CacheOnlyPolicyTest {
    @Test public void requiresExplicitCacheOnlyHelp(){
        assertTrue(CacheOnlyPolicy.supports("Package manager commands:\n  clear [--user USER_ID] [--cache-only] PACKAGE\n"));
        assertFalse(CacheOnlyPolicy.supports("  clear [--user USER_ID] PACKAGE\n"));
        assertFalse(CacheOnlyPolicy.supports("Unknown option: --cache-only"));
    }
    @Test public void fixedArgumentsAndCurrentProfile(){
        assertArrayEquals(new String[]{"/system/bin/pm","clear","--user","10","--cache-only","com.example.app"},
            CacheOnlyPolicy.command(1010001,"com.example.app"));
    }
    @Test public void rejectsUnsafeInput(){
        for(String pkg:new String[]{null,"android","--user","com.app;id","com.app\n","com.app --user 0","com.app/../other"})
            assertNull(CacheOnlyPolicy.command(10001,pkg));
        assertNull(CacheOnlyPolicy.command(2000,"com.example.app"));
        assertNull(CacheOnlyPolicy.command(0,"com.example.app"));
    }
}
