package com.rasaser.free.arinmax;
import android.content.Context;
import android.os.*;
import android.os.storage.*;
import android.net.Uri;
import android.webkit.MimeTypeMap;
import java.io.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Read-only discovery of shared files, using the user's explicit all-files grant. */
final class SharedStorage {
 static boolean allowed(){return Build.VERSION.SDK_INT>=30&&Environment.isExternalStorageManager();}
 static Map<String,File> roots(Context c){
  Map<String,File> result=new LinkedHashMap<>();
  if(!allowed())return result;
  StorageManager sm=c.getSystemService(StorageManager.class);if(sm==null)return result;
  for(StorageVolume v:sm.getStorageVolumes()){
   if(!Environment.MEDIA_MOUNTED.equals(v.getState())&&!Environment.MEDIA_MOUNTED_READ_ONLY.equals(v.getState()))continue;
   String id=v.isPrimary()?"primary":v.getUuid();
   File dir=v.getDirectory();if(id!=null&&dir!=null)result.put(id.toLowerCase(Locale.ROOT),dir);
  }
  return result;
 }
 static String mime(String name){
  int dot=name.lastIndexOf('.');String ext=dot<0?"":name.substring(dot+1).toLowerCase(Locale.ROOT);
  String m=MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
  return m==null?"application/octet-stream":m;
 }
 static boolean blocked(String relative){
  String p=relative.toLowerCase(Locale.ROOT);
  return p.equals("android/data")||p.startsWith("android/data/")||p.equals("android/obb")||p.startsWith("android/obb/")||p.equals("android/sandbox")||p.startsWith("android/sandbox/");
 }
 static void append(Context c,Set<String> sources,Map<String,UnifiedScan.Row> indexed,UnifiedScan.Result result,BooleanSupplier stop){
  if(!allowed())return;
  for(Map.Entry<String,File> volume:roots(c).entrySet()){
   if(!sources.contains(volume.getKey()))continue;
   try{
    File root=volume.getValue().getCanonicalFile();String prefix=root.getPath()+File.separator;
    ArrayDeque<File> dirs=new ArrayDeque<>();dirs.add(root);int visited=0;
    while(!dirs.isEmpty()){
     LocalInventory.check(stop);if(!allowed()){result.partial=true;return;}
     if(++visited>50000||result.rows.size()>=LocalInventory.LIMIT){result.partial=true;return;}
     File dir=dirs.removeFirst();File[] children=dir.listFiles();
     if(children==null){result.skipped++;continue;}
     for(File f:children){
      LocalInventory.check(stop);
      if(result.rows.size()>=LocalInventory.LIMIT||++visited>100000){result.partial=true;return;}
      try{
       String path=f.getAbsolutePath(),canonical=f.getCanonicalPath();
       if(!path.equals(canonical)||!canonical.startsWith(prefix))continue;
       String relative=canonical.substring(prefix.length());if(blocked(relative))continue;
       if(f.isDirectory()){dirs.addLast(f);continue;}
       if(!f.isFile()||!f.canRead()||f.getName().startsWith(".trashed-")||f.getName().startsWith(".pending-"))continue;
       String key=volume.getKey()+":"+relative;if(indexed.containsKey(key))continue;
       int slash=relative.lastIndexOf('/');String folder=volume.getKey()+":"+(slash<0?"":relative.substring(0,slash+1));
       UnifiedScan.Row row=new UnifiedScan.Row(new LocalInventory.Item(Uri.fromFile(f),f.getName(),mime(f.getName()),f.length()),folder,f.lastModified()/1000L);
       indexed.put(key,row);result.rows.add(row);
      }catch(IOException|SecurityException e){result.skipped++;}
     }
    }
   }catch(IOException|SecurityException e){result.skipped++;}
  }
 }
 /** Clean only our own disposable export files, never other apps or recovery journals. */
 static long cleanOwn(Context c,BooleanSupplier stop){
  long freed=0;List<File> dirs=new ArrayList<>();dirs.add(c.getCacheDir());dirs.addAll(Arrays.asList(c.getExternalCacheDirs()));
  for(File dir:dirs){
   if(dir==null)continue;
   try{
    String root=dir.getCanonicalPath()+File.separator;File[] children=dir.listFiles();if(children==null)continue;
    for(File f:children){
     LocalInventory.check(stop);String n=f.getName();
     if(!n.startsWith("arinmax-compress-")&&!n.startsWith("arinmax-av-")&&!n.startsWith("arinmax-archive-"))continue;
     if(!f.isFile()||!f.getAbsolutePath().equals(f.getCanonicalPath())||!f.getCanonicalPath().startsWith(root)||System.currentTimeMillis()-f.lastModified()<3600000L)continue;
     long bytes=f.length();if(f.delete())freed+=bytes;
    }
   }catch(IOException|SecurityException ignored){}
  }
  return freed;
 }
 static File checked(Context c,Uri uri,boolean directory)throws IOException{
  if(!allowed()||uri==null||!"file".equals(uri.getScheme())||uri.getPath()==null)throw new IOException("Access unavailable");
  File f=new File(uri.getPath());String canonical=f.getCanonicalPath();
  if(!f.isAbsolute()||!canonical.equals(f.getAbsolutePath()))throw new IOException("Unsafe path");
  for(File root:roots(c).values()){
   String base=root.getCanonicalPath(),prefix=base+File.separator;
   if(directory&&canonical.equals(base)&&f.isDirectory())return f;
   if(canonical.startsWith(prefix)&&!blocked(canonical.substring(prefix.length()))){
    if(directory?!f.isDirectory():!f.isFile())throw new IOException("Missing file");
    return f;
   }
  }
  throw new IOException("Outside shared storage");
 }
 static LocalFileManager.Meta directMeta(Context c,LocalInventory.Item item,long max)throws Exception{
  File f=checked(c,item.uri,false);
  if(f.length()!=item.bytes||item.bytes<0||item.bytes>max||!f.getName().equals(item.name))throw new LocalFileManager.Changed();
  return new LocalFileManager.Meta(f.getName(),item.mime,f.length(),f.lastModified(),0);
 }
 static boolean directTrashEligible(LocalInventory.Item item){
  UnifiedScan.Kind k=UnifiedScan.kind(item.mime,item.name);
  return k==UnifiedScan.Kind.DOCUMENT||k==UnifiedScan.Kind.OTHER;
 }
 private SharedStorage(){}
}
