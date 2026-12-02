package com.rasaser.free.arinmax;
import org.junit.Test;
import static org.junit.Assert.*;
public class WidgetCacheCleanerTest {
 @Test public void onlyOldExports(){
  long now=200000000L,old=now-WidgetCacheCleaner.MIN_AGE;
  assertTrue(WidgetCacheCleaner.eligible("arinmax-compress-123.jpg",old,now));
  assertTrue(WidgetCacheCleaner.eligible("arinmax-av-123.mp4",old,now));
  assertTrue(WidgetCacheCleaner.eligible("arinmax-archive-123.zip",old,now));
  assertFalse(WidgetCacheCleaner.eligible("arinmax-av-active.mp4",now-1000,now));
  assertFalse(WidgetCacheCleaner.eligible("document.pdf",old,now));
  assertFalse(WidgetCacheCleaner.eligible("recovery_v1",old,now));
  assertFalse(WidgetCacheCleaner.eligible("arinmax-av-123.mp4",now+1,now));
 }
 @Test public void manualFreshCacheButNotActiveExports(){
  long now=200000000L;
  assertFalse(WidgetCacheCleaner.cacheEligible("ordinary.tmp",now-10,now));
  assertTrue(WidgetCacheCleaner.manualEligible("ordinary.tmp",now-10,now));
  assertFalse(WidgetCacheCleaner.manualEligible("arinmax-av-active.mp4",now-10,now));
  assertFalse(WidgetCacheCleaner.manualEligible("arinmax-compress-active.jpg",now-10,now));
  assertFalse(WidgetCacheCleaner.manualEligible("arinmax-archive-active.zip",now-10,now));
  assertTrue(WidgetCacheCleaner.manualEligible("arinmax-av-old.mp4",now-WidgetCacheCleaner.MIN_AGE,now));
  assertFalse(WidgetCacheCleaner.manualEligible("ordinary.tmp",now+1,now));
 }
}
