package com.rasaser.free.arinmax;
import android.content.Context;
import android.os.SystemClock;
import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

/** Bounded user-initiated cleanup of app-owned abandoned export cache only. */
final class WidgetCacheCleaner {
 static final long MIN_AGE=24L*60*60*1000;
 static final long CACHE_AGE=60L*60*1000;
 static final int MAX_ENTRIES=4096;
 static final class Result {long bytes;int removed;boolean partial;}
 static boolean eligible(String name,long modified,long now){
  return (name.startsWith("arinmax-compress-")||name.startsWith("arinmax-av-")||name.startsWith("arinmax-archive-"))
    &&modified>0&&now>=modified&&now-modified>=MIN_AGE;
 }
 static boolean cacheEligible(String name,long modified,long now){
  if(name==null||modified<=0||now<modified)return false;
  if(name.startsWith("arinmax-compress-")||name.startsWith("arinmax-av-")||name.startsWith("arinmax-archive-"))return eligible(name,modified,now);
  return now-modified>=CACHE_AGE;
 }
 static synchronized Result clean(Context c,long deadline){return cleanInternal(c,deadline,false);}
 static synchronized Result cleanManual(Context c,long deadline){return cleanInternal(c,deadline,true);}
 static boolean manualEligible(String name,long modified,long now){
  if(name==null||modified<=0||now<modified)return false;
  if(name.startsWith("arinmax-compress-")||name.startsWith("arinmax-av-")||name.startsWith("arinmax-archive-"))return eligible(name,modified,now);
  return true;
 }
 private static Result cleanInternal(Context c,long deadline,boolean manual){
  Result result=new Result();Set<Path> seen=new HashSet<>();
  List<File> roots=new ArrayList<>();roots.add(c.getCacheDir());roots.addAll(Arrays.asList(c.getExternalCacheDirs()));
  int visited=0;long now=System.currentTimeMillis();
  for(File root:roots){
   if(root==null)continue;
   try{
    Path dir=root.toPath().toRealPath();
    if(!seen.add(dir))continue;
    ArrayDeque<Path> pending=new ArrayDeque<>();pending.add(dir);
    while(!pending.isEmpty()){
    Path current=pending.removeFirst();if(!current.toRealPath().equals(current)||!current.startsWith(dir))continue;
    try(DirectoryStream<Path> files=Files.newDirectoryStream(current)){
     for(Path file:files){
      if(++visited>MAX_ENTRIES||SystemClock.elapsedRealtime()>=deadline||Thread.currentThread().isInterrupted()){result.partial=true;return result;}
      try{
       BasicFileAttributes before=Files.readAttributes(file,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
       if(before.isSymbolicLink())continue;
       if(!file.toRealPath().getParent().equals(current))continue;
       if(before.isDirectory()){if(pending.size()<MAX_ENTRIES)pending.addLast(file);else result.partial=true;continue;}
       if(!before.isRegularFile()||!(manual?manualEligible(file.getFileName().toString(),before.lastModifiedTime().toMillis(),now):cacheEligible(file.getFileName().toString(),before.lastModifiedTime().toMillis(),now)))continue;
       BasicFileAttributes after=Files.readAttributes(file,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
       if(!after.isRegularFile()||before.size()!=after.size()||!before.lastModifiedTime().equals(after.lastModifiedTime())||!Objects.equals(before.fileKey(),after.fileKey()))continue;
       if(!PremiumAccess.allowed(c)){result.partial=true;return result;}
       if(Files.deleteIfExists(file)){result.bytes+=after.size();result.removed++;}
      }catch(IOException|SecurityException e){result.partial=true;}
     }
    }
    }
   }catch(IOException|SecurityException|DirectoryIteratorException e){result.partial=true;}
  }
  return result;
 }
 private WidgetCacheCleaner(){}
}
