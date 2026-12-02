package com.rasaser.free.arinmax;
import org.junit.Test;
import static org.junit.Assert.*;
public class CacheOnlyPolicyTest {
 @Test public void boundedTrimTarget(){
  assertArrayEquals(new String[]{"/system/bin/pm","trim-caches","150","internal"},CacheOnlyPolicy.trimCommand(10001,100,1000,50));
  assertArrayEquals(new String[]{"/system/bin/pm","trim-caches","1000","internal"},CacheOnlyPolicy.trimCommand(10001,100,1000,5000));
  assertNull(CacheOnlyPolicy.trimCommand(110001,100,1000,50));
  assertNull(CacheOnlyPolicy.trimCommand(10001,100,1000,0));
  assertTrue(CacheOnlyPolicy.singleOwner("Users:\n UserInfo{0:Owner:13} running"));
  assertFalse(CacheOnlyPolicy.singleOwner("Users:\n UserInfo{0:Owner:13}\n UserInfo{10:Work:30}"));
  assertFalse(CacheOnlyPolicy.singleOwner("Error"));
 }
 @Test public void cacheOnlyAndCurrentUser(){
  assertArrayEquals(new String[]{"/system/bin/pm","clear","--user","0","--cache-only","com.example.test"},CacheOnlyPolicy.command(10001,"com.example.test"));
  assertNull(CacheOnlyPolicy.command(10001,"com.example.test;rm"));
  assertNull(CacheOnlyPolicy.command(2000,"com.example.test"));
  assertFalse(CacheOnlyPolicy.supports("clear PACKAGE"));
 }
}
