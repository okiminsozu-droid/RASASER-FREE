package com.rasaser.free.arinmax;
import org.junit.Test;
import static org.junit.Assert.*;
public class CacheOnlyPolicyTest {
 @Test public void cacheOnlyAndCurrentUser(){
  assertArrayEquals(new String[]{"/system/bin/pm","clear","--user","0","--cache-only","com.example.test"},CacheOnlyPolicy.command(10001,"com.example.test"));
  assertNull(CacheOnlyPolicy.command(10001,"com.example.test;rm"));
  assertNull(CacheOnlyPolicy.command(2000,"com.example.test"));
  assertFalse(CacheOnlyPolicy.supports("clear PACKAGE"));
 }
}
