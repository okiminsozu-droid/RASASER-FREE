package com.rasaser.free.arinmax;
import org.junit.Test;
import static org.junit.Assert.*;
public class TemporaryCleanupTest {
 @Test public void onlyStaleTemporaryNames(){
 long now=200000000L,old=now-TemporaryCleanup.AGE;
 assertTrue(TemporaryCleanup.staleName("a.enc.tmp",old,now));
 assertTrue(TemporaryCleanup.staleName("a.TEMP",old,now));
 assertFalse(TemporaryCleanup.staleName("a.tmp",now-1000,now));
 assertFalse(TemporaryCleanup.staleName("a.log",old,now));
 assertFalse(TemporaryCleanup.staleName("a.pdf",old,now));
 assertFalse(TemporaryCleanup.staleName("a.part",old,now));
 }
 @Test public void ownCacheAge(){
 long now=200000000L;
 assertTrue(WidgetCacheCleaner.cacheEligible("thumbnail",now-WidgetCacheCleaner.CACHE_AGE,now));
 assertFalse(WidgetCacheCleaner.cacheEligible("thumbnail",now-1000,now));
 assertFalse(WidgetCacheCleaner.cacheEligible("arinmax-av-active.mp4",now-WidgetCacheCleaner.CACHE_AGE,now));
 }
}
