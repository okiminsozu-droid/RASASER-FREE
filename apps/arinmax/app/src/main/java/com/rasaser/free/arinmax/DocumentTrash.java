package com.rasaser.free.arinmax;

import android.content.*;
import android.net.Uri;
import android.os.StatFs;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import org.json.JSONObject;

/** Recoverable local SAF deletion. A verified durable backup is created before touching the source. */
final class DocumentTrash {
 static final long MAX_BYTES=2L*1024*1024*1024;
 static final int MAX_RECORDS=5000;
 static final class Record {
  final String id,name,mime,hash,state;final Uri source,parent;final long bytes,time;
  Record(String id,JSONObject j)throws Exception{
   if(!id.matches("[0-9a-f-]{36}"))throw new IOException();
   this.id=id;name=j.getString("name");mime=j.getString("mime");hash=j.getString("sha256");state=j.getString("state");
   source=Uri.parse(j.getString("source"));parent=Uri.parse(j.getString("parent"));bytes=j.getLong("bytes");time=j.getLong("time");
   if("file".equals(source.getScheme())){
    if(!"file".equals(parent.getScheme())||source.getPath()==null||parent.getPath()==null||!FilePolicy.safeName(name)||!new File(source.getPath()).getName().equals(name)||!new File(source.getPath()).getParent().equals(parent.getPath()))throw new IOException();
   }else{LocalFileManager.local(source);LocalFileManager.local(parent);}
   if(!hash.matches("[0-9a-f]{64}")||bytes<0||bytes>MAX_BYTES)throw new IOException();
  }
  JSONObject json(String status)throws Exception{return new JSONObject().put("name",name).put("mime",mime).put("sha256",hash).put("state",status).put("source",source.toString()).put("parent",parent.toString()).put("bytes",bytes).put("time",time);}
 }
 private static File root(Context c)throws IOException{
  File dir=new File(c.getFilesDir(),"recovery_v1");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();return dir;
 }
 private static File data(Context c,String id)throws IOException{return new File(root(c),id+".data");}
 private static AtomicFile journal(Context c,String id)throws IOException{return new AtomicFile(new File(root(c),id+".json"));}
 private static void save(Context c,Record record,String status)throws Exception{
  AtomicFile a=journal(c,record.id);FileOutputStream out=null;
  try{out=a.startWrite();out.write(record.json(status).toString().getBytes(StandardCharsets.UTF_8));out.getFD().sync();a.finishWrite(out);}
  catch(Exception e){if(out!=null)a.failWrite(out);throw e;}
 }
 private static Record read(Context c,String id)throws Exception{
  byte[] bytes=journal(c,id).readFully();if(bytes.length>16384)throw new IOException();
  Record r=new Record(id,new JSONObject(new String(bytes,StandardCharsets.UTF_8)));
  if(!data(c,id).isFile()||data(c,id).length()!=r.bytes)throw new IOException();return r;
 }
 static synchronized List<Record> list(Context c)throws IOException{
  List<Record> result=new ArrayList<>();File[] files=root(c).listFiles();
  Set<String> ids=new HashSet<>();if(files!=null)for(File f:files){String n=f.getName();if(n.matches("[0-9a-f-]{36}\\.json(\\.bak)?"))ids.add(n.substring(0,36));}
  for(String id:ids)try{result.add(read(c,id));}catch(Exception ignored){}
  result.sort((a,b)->Long.compare(b.time,a.time));return result;
 }
 private static String digest(File f,BooleanSupplier stop)throws Exception{
  try(InputStream in=new FileInputStream(f)){return Hashing.sha256(in,stop);}
 }
 private static boolean writeGrant(Context c,Uri u){
  if(!DocumentsContract.isTreeUri(u))return false;
  String treeId=DocumentsContract.getTreeDocumentId(u);
  for(UriPermission p:c.getContentResolver().getPersistedUriPermissions()){
   if(p.isWritePermission()&&p.isReadPermission()&&LocalInventory.LOCAL_DOCUMENTS.equals(p.getUri().getAuthority())&&DocumentsContract.isTreeUri(p.getUri())&&treeId.equals(DocumentsContract.getTreeDocumentId(p.getUri())))return true;
  }
  return false;
 }
 static synchronized boolean trash(Context c,LocalInventory.Item item,BooleanSupplier stop)throws Exception{
  LocalFileManager.guard(c,stop);if("file".equals(item.uri.getScheme()))return trashDirect(c,item,stop);LocalFileManager.local(item.uri);
  if(!writeGrant(c,item.uri)||list(c).size()>=MAX_RECORDS)throw new LocalFileManager.Unsupported();
  LocalFileManager.Meta before=LocalFileManager.original(c,item,MAX_BYTES);
  if((before.flags&Document.FLAG_SUPPORTS_DELETE)==0||!FilePolicy.safeName(before.name))throw new LocalFileManager.Unsupported();
  StatFs fs=new StatFs(root(c).getAbsolutePath());
  if(before.size>Math.max(0,fs.getAvailableBytes()-16L*1024*1024))throw new IOException("Insufficient backup storage");
  Uri parent=DocumentsContract.buildDocumentUriUsingTree(item.uri,FilePolicy.parentId(DocumentsContract.getDocumentId(item.uri)));
  // Refuse items whose parent cannot be verified inside the selected tree.
  if(!Document.MIME_TYPE_DIR.equals(LocalFileManager.meta(c,parent).mime))throw new IOException();
  String id=UUID.randomUUID().toString();File backup=data(c,id);boolean recorded=false;
  try{
   if(!backup.createNewFile())throw new IOException();
   String hash;
   try(InputStream in=c.getContentResolver().openInputStream(item.uri);FileOutputStream out=new FileOutputStream(backup)){
    hash=LocalFileManager.transfer(in,out,before.size,stop);out.getFD().sync();
   }
   if(backup.length()!=before.size||!hash.equals(digest(backup,stop))||!hash.equals(LocalFileManager.digest(c,item.uri,stop)))throw new LocalFileManager.VerifyFailed();
   LocalFileManager.unchanged(c,item,before,MAX_BYTES);LocalFileManager.guard(c,stop);
   JSONObject json=new JSONObject().put("name",before.name).put("mime",before.mime).put("sha256",hash).put("state","prepared").put("source",item.uri.toString()).put("parent",parent.toString()).put("bytes",before.size).put("time",System.currentTimeMillis());
   Record record=new Record(id,json);save(c,record,"prepared");recorded=true;
   // If interrupted after the durable journal, keep the backup and show it for review.
   LocalFileManager.guard(c,stop);LocalFileManager.unchanged(c,item,before,MAX_BYTES);
   if(!DocumentsContract.deleteDocument(c.getContentResolver(),item.uri))return false;
   save(c,record,"trashed");return true;
  }finally{if(!recorded)backup.delete();}
 }
 private static boolean trashDirect(Context c,LocalInventory.Item item,BooleanSupplier stop)throws Exception{
  if(!SharedStorage.directTrashEligible(item)||!FilePolicy.safeName(item.name)||list(c).size()>=MAX_RECORDS)throw new LocalFileManager.Unsupported();
  File src=SharedStorage.checked(c,item.uri,false);
  LocalFileManager.Meta before=SharedStorage.directMeta(c,item,MAX_BYTES);
  android.system.StructStat identity=android.system.Os.lstat(src.getPath());
  if(!android.system.OsConstants.S_ISREG(identity.st_mode)||identity.st_nlink!=1)throw new IOException();
  File parent=SharedStorage.checked(c,Uri.fromFile(src.getParentFile()),true);
  if(!parent.canWrite()||before.size>Math.max(0,new StatFs(root(c).getAbsolutePath()).getAvailableBytes()-16L*1024*1024))throw new IOException();
  String id=UUID.randomUUID().toString();File backup=data(c,id);boolean recorded=false;
  try{
   if(!backup.createNewFile())throw new IOException();
   String hash;try(InputStream in=new FileInputStream(src);FileOutputStream out=new FileOutputStream(backup)){
    hash=LocalFileManager.transfer(in,out,before.size,stop);out.getFD().sync();
   }
   if(backup.length()!=before.size||!hash.equals(digest(backup,stop))||!hash.equals(digest(src,stop)))throw new LocalFileManager.VerifyFailed();
   verifyDirect(c,item,before,identity);
   LocalFileManager.guard(c,stop);
   JSONObject json=new JSONObject().put("name",before.name).put("mime",before.mime).put("sha256",hash).put("state","prepared").put("source",item.uri.toString()).put("parent",Uri.fromFile(parent).toString()).put("bytes",before.size).put("time",System.currentTimeMillis());
   Record record=new Record(id,json);save(c,record,"prepared");recorded=true;
   LocalFileManager.guard(c,stop);verifyDirect(c,item,before,identity);
   if(!src.delete())return false;
   save(c,record,"trashed");return true;
  }finally{if(!recorded)backup.delete();}
 }
 private static void verifyDirect(Context c,LocalInventory.Item item,LocalFileManager.Meta before,android.system.StructStat identity)throws Exception{
  File f=SharedStorage.checked(c,item.uri,false);LocalFileManager.Meta now=SharedStorage.directMeta(c,item,MAX_BYTES);
  android.system.StructStat stat=android.system.Os.lstat(f.getPath());
  if(now.modified!=before.modified||stat.st_ino!=identity.st_ino||stat.st_dev!=identity.st_dev||stat.st_ctime!=identity.st_ctime||stat.st_mtime!=identity.st_mtime||stat.st_size!=identity.st_size||stat.st_nlink!=1||!android.system.OsConstants.S_ISREG(stat.st_mode))throw new LocalFileManager.Changed();
 }
 private static void restoreDirect(Context c,Record r,BooleanSupplier stop)throws Exception{
  File parent=SharedStorage.checked(c,r.parent,true),backup=data(c,r.id);
  if(!r.hash.equals(digest(backup,stop))||!FilePolicy.safeName(r.name))throw new LocalFileManager.VerifyFailed();
  File out=new File(parent,r.name);if(!out.getCanonicalPath().equals(out.getAbsolutePath()))throw new IOException();
  // O_EXCL prevents overwriting an existing file. Leave an incomplete copy for review on failure.
  java.io.FileDescriptor fd=android.system.Os.open(out.getPath(),android.system.OsConstants.O_WRONLY|android.system.OsConstants.O_CREAT|android.system.OsConstants.O_EXCL|android.system.OsConstants.O_NOFOLLOW,0600);
  try(FileOutputStream dest=new FileOutputStream(fd);InputStream in=new FileInputStream(backup)){
   if(!r.hash.equals(LocalFileManager.transfer(in,dest,r.bytes,stop)))throw new LocalFileManager.VerifyFailed();dest.getFD().sync();
  }
  SharedStorage.checked(c,Uri.fromFile(out),false);
  if(out.length()!=r.bytes||!r.hash.equals(digest(out,stop)))throw new LocalFileManager.VerifyFailed();
  if(backup.delete())journal(c,r.id).delete();
  android.media.MediaScannerConnection.scanFile(c,new String[]{out.getPath()},null,null);
 }
 static synchronized void restore(Context c,Record requested,BooleanSupplier stop)throws Exception{
  LocalInventory.check(stop);Record r=read(c,requested.id);
  if("file".equals(r.source.getScheme())){restoreDirect(c,r,stop);return;}
  if(!writeGrant(c,r.parent))throw new LocalFileManager.Unsupported();
  File backup=data(c,r.id);
  if(!r.hash.equals(digest(backup,stop)))throw new LocalFileManager.VerifyFailed();
  // Never overwrite an existing original. The provider creates a new file only after collision check.
  Uri output=null;boolean verified=false;
  try{
   output=LocalFileManager.create(c,r.parent,r.mime,r.name);
   try(InputStream in=new FileInputStream(backup);OutputStream out=c.getContentResolver().openOutputStream(output,"w")){
    if(!r.hash.equals(LocalFileManager.transfer(in,out,r.bytes,stop)))throw new LocalFileManager.VerifyFailed();
   }
   if(LocalFileManager.meta(c,output).size!=r.bytes||!r.hash.equals(LocalFileManager.digest(c,output,stop)))throw new LocalFileManager.VerifyFailed();
   verified=true;
   // Recovery copy is removed only after verified restored content. Failure leaves it available.
   if(backup.delete())journal(c,r.id).delete();
  }finally{if(!verified&&output!=null)try{DocumentsContract.deleteDocument(c.getContentResolver(),output);}catch(Exception ignored){}}
 }
 static synchronized void purge(Context c,Record requested)throws Exception{
  Record r=read(c,requested.id);File backup=data(c,r.id);
  if(!backup.delete())throw new IOException();journal(c,r.id).delete();
 }
 private DocumentTrash(){}
}
