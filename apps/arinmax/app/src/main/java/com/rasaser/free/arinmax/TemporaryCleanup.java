package com.rasaser.free.arinmax;
import android.content.Context;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import java.io.File;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Explicitly selected stale shared temporary files only; never runs from a widget. */
final class TemporaryCleanup {
 static final long AGE=24L*60*60*1000;
 static boolean staleName(String name,long modified,long now){
  if(name==null||modified<=0||now<modified||now-modified<AGE)return false;
  String n=name.toLowerCase(Locale.ROOT);
  return n.endsWith(".tmp")||n.endsWith(".temp");
 }
 static final class Result {int removed,skipped;long bytes;}
 static Result clean(Context c,List<UnifiedScan.Row> rows,BooleanSupplier stop){
  Result result=new Result();
  Set<String> seen=new HashSet<>();
  for(UnifiedScan.Row row:rows){
   if(stop.getAsBoolean()||!PremiumAccess.allowed(c)){result.skipped+=rows.size()-result.removed-result.skipped;break;}
   try{
    if(!row.direct()||!SharedStorage.directTrashEligible(row.item)||row.modified<=0||row.item.bytes<0){result.skipped++;continue;}
    File f=SharedStorage.checked(c,row.item.uri,false);
    if(!seen.add(f.getPath())||!f.getName().equals(row.item.name)||!staleName(f.getName(),f.lastModified(),System.currentTimeMillis())||f.lastModified()/1000L!=row.modified||f.length()!=row.item.bytes){result.skipped++;continue;}
    StructStat a=Os.lstat(f.getPath());
    if(!OsConstants.S_ISREG(a.st_mode)||a.st_nlink!=1||a.st_size!=row.item.bytes){result.skipped++;continue;}
    if(stop.getAsBoolean()||!PremiumAccess.allowed(c)){result.skipped++;continue;}
    SharedStorage.checked(c,row.item.uri,false);
    StructStat b=Os.lstat(f.getPath());
    if(!OsConstants.S_ISREG(b.st_mode)||a.st_dev!=b.st_dev||a.st_ino!=b.st_ino||a.st_size!=b.st_size||a.st_mtime!=b.st_mtime||a.st_ctime!=b.st_ctime||b.st_nlink!=1){result.skipped++;continue;}
    if(f.delete()){result.removed++;result.bytes+=a.st_size;}else result.skipped++;
   }catch(Exception e){result.skipped++;}
  }
  return result;
 }
 private TemporaryCleanup(){}
}
