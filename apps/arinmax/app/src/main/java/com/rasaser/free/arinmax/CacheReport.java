package com.rasaser.free.arinmax;
import java.util.*;
final class CacheReport {
 static final class Totals {
  long total,external;int known,externalKnown;
 }
 static Totals totals(List<UnifiedScan.App> apps){
  Totals t=new Totals();Set<String> seen=new HashSet<>();
  for(UnifiedScan.App a:apps)if(a.cache>=0&&seen.add(a.key)){t.total+=a.cache;t.known++;if(a.external>=0){t.external+=a.external;t.externalKnown++;}}
  return t;
 }
 static long reduction(List<UnifiedScan.App> before,List<UnifiedScan.App> after){
  Map<String,Long> previous=new HashMap<>();for(UnifiedScan.App a:before)if(a.cache>=0)previous.put(a.key,a.cache);
  Set<String> seen=new HashSet<>();long delta=0;int matched=0;
  for(UnifiedScan.App a:after)if(a.cache>=0&&previous.containsKey(a.key)&&seen.add(a.key)){delta+=previous.get(a.key)-a.cache;matched++;}
  return matched==0?-1:Math.max(0,delta);
 }
 static long[] paired(List<UnifiedScan.App> before,List<UnifiedScan.App> after){
  Map<String,Long> previous=new HashMap<>();for(UnifiedScan.App a:before)if(a.cache>=0)previous.put(a.key,a.cache);
  Set<String> seen=new HashSet<>();long b=0,c=0;int matched=0;
  for(UnifiedScan.App a:after)if(a.cache>=0&&previous.containsKey(a.key)&&seen.add(a.key)){b+=previous.get(a.key);c+=a.cache;matched++;}
  return matched==0?new long[]{-1,-1,0}:new long[]{b,c,matched};
 }
 private CacheReport(){}
}
