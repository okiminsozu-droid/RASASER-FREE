package com.rasaser.free.arinmax;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.zip.*;

final class LocalFileManager {
 static final class Changed extends IOException {}
 static final class Unsupported extends IOException {}
 static final class Conflict extends IOException {}
 static final class VerifyFailed extends IOException {}
 static class Meta {
  final String name,mime;final long size,modified;final int flags;
  Meta(String n,String m,long s,long t,int f){name=n;mime=m;size=s;modified=t;flags=f;}
 }
 static void guard(Context c,BooleanSupplier stop){LocalInventory.check(stop);if(!PremiumAccess.allowed(c))throw new CancellationException();}
 static void local(Uri u){if(u==null||!LocalInventory.LOCAL_DOCUMENTS.equals(u.getAuthority()))throw new SecurityException();}
 static Uri directory(Uri tree){local(tree);if(!DocumentsContract.isTreeUri(tree))throw new SecurityException();return DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));}
 static Meta meta(Context c,Uri u)throws Exception{
  local(u);try(Cursor q=c.getContentResolver().query(u,new String[]{Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_SIZE,Document.COLUMN_LAST_MODIFIED,Document.COLUMN_FLAGS},null,null,null)){
   if(q==null||!q.moveToFirst())throw new Changed();
   return new Meta(q.getString(0),q.getString(1),q.isNull(2)?-1:q.getLong(2),q.isNull(3)?-1:q.getLong(3),q.getInt(4));
  }
 }
 static Meta original(Context c,LocalInventory.Item item,long max)throws Exception{
  Meta m=meta(c,item.uri);
  if(m.size<0||m.size>max||m.size!=item.bytes||!Objects.equals(m.name,item.name)||!Objects.equals(m.mime,item.mime)||Document.MIME_TYPE_DIR.equals(m.mime)||(m.flags&Document.FLAG_VIRTUAL_DOCUMENT)!=0)throw new Changed();
  return m;
 }
 static void unchanged(Context c,LocalInventory.Item item,Meta before,long max)throws Exception{
  Meta now=original(c,item,max);if(before.modified!=now.modified)throw new Changed();
 }
 static String digest(Context c,Uri u,BooleanSupplier stop)throws Exception{
  local(u);try(InputStream in=c.getContentResolver().openInputStream(u)){if(in==null)throw new IOException();return Hashing.sha256(in,stop);}
 }
 static String transfer(InputStream in,OutputStream out,long expected,BooleanSupplier stop)throws Exception{
  if(in==null||out==null||expected<0)throw new IOException();
  MessageDigest hash=MessageDigest.getInstance("SHA-256");byte[] buffer=new byte[65536];long total=0;
  for(int n;(n=in.read(buffer))!=-1;){LocalInventory.check(stop);if(n==0)continue;total+=n;if(total>expected)throw new Changed();hash.update(buffer,0,n);out.write(buffer,0,n);}
  if(total!=expected)throw new Changed();
  StringBuilder h=new StringBuilder(64);for(byte b:hash.digest())h.append(Character.forDigit((b>>>4)&15,16)).append(Character.forDigit(b&15,16));return h.toString();
 }
 static void noCollision(Context c,Uri dir,String name)throws Exception{
  local(dir);Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(dir,DocumentsContract.getDocumentId(dir));
  try(Cursor q=c.getContentResolver().query(children,new String[]{Document.COLUMN_DISPLAY_NAME},null,null,null)){
   if(q==null)throw new Unsupported();
   while(q.moveToNext())if(name.equalsIgnoreCase(q.getString(0)))throw new Conflict();
  }
 }
 static Uri create(Context c,Uri dir,String mime,String name)throws Exception{
  if(!FilePolicy.safeName(name))throw new Unsupported();
  Meta m=meta(c,dir);if(!Document.MIME_TYPE_DIR.equals(m.mime)||(m.flags&Document.FLAG_DIR_SUPPORTS_CREATE)==0)throw new Unsupported();
  noCollision(c,dir,name);Uri out=DocumentsContract.createDocument(c.getContentResolver(),dir,mime,name);
  if(out==null)throw new IOException();local(out);return out;
 }
 static String copy(Context c,LocalInventory.Item item,Uri target,BooleanSupplier stop)throws Exception{
  guard(c,stop);Meta before=original(c,item,FilePolicy.MAX_COPY);
  Uri dest=directory(target);String name="ARINMAX_"+UUID.randomUUID().toString().substring(0,8)+"_"+FilePolicy.archiveName(item.name,1);
  Uri out=null;boolean ok=false;
  try{
   out=create(c,dest,item.mime.isEmpty()?"application/octet-stream":item.mime,name);
   if(out.equals(item.uri)){out=null;throw new Conflict();}
   String hash;
   try(InputStream in=c.getContentResolver().openInputStream(item.uri);OutputStream os=c.getContentResolver().openOutputStream(out,"w")){hash=transfer(in,os,before.size,stop);}
   guard(c,stop);unchanged(c,item,before,FilePolicy.MAX_COPY);
   if(!hash.equals(digest(c,item.uri,stop))||!hash.equals(digest(c,out,stop)))throw new VerifyFailed();
   Meta output=meta(c,out);if(output.size!=before.size)throw new VerifyFailed();
   guard(c,stop);ok=true;return output.name;
  }finally{if(!ok&&out!=null)try{DocumentsContract.deleteDocument(c.getContentResolver(),out);}catch(Exception ignored){}}
 }
 static Meta archiveSource(Context c,LocalInventory.Item item)throws Exception{
  if("file".equals(item.uri.getScheme()))return SharedStorage.directMeta(c,item,FilePolicy.MAX_ZIP);
  if(!"media".equals(item.uri.getAuthority()))return original(c,item,FilePolicy.MAX_ZIP);
  try(Cursor q=c.getContentResolver().query(item.uri,new String[]{"_display_name","mime_type","_size","date_modified"},null,null,null)){
   if(q==null||!q.moveToFirst()||q.isNull(2)||q.getLong(2)!=item.bytes||item.bytes<0||item.bytes>FilePolicy.MAX_ZIP||!Objects.equals(q.getString(0),item.name)||!Objects.equals(q.getString(1),item.mime))throw new Changed();
   return new Meta(q.getString(0),q.getString(1),q.getLong(2),q.isNull(3)?-1:q.getLong(3),0);
  }
 }
 static String zip(Context c,List<LocalInventory.Item> items,Uri target,BooleanSupplier stop)throws Exception{
  if(items.isEmpty()||items.size()>FilePolicy.MAX_ZIP_FILES)throw new Unsupported();
  long total=0;for(LocalInventory.Item item:items){if(item.bytes<0||item.bytes>FilePolicy.MAX_ZIP-total)throw new Unsupported();total+=item.bytes;}
  guard(c,stop);File temp=File.createTempFile("arinmax-archive-",".zip",c.getCacheDir());Uri out=null;boolean ok=false;
  try{
   Map<String,String> hashes=new LinkedHashMap<>();
   try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(temp)))){
    int index=0;
    for(LocalInventory.Item item:items){
     guard(c,stop);Meta before=archiveSource(c,item);String name=FilePolicy.archiveName(item.name,++index);
     zip.putNextEntry(new ZipEntry(name));
     String hash;try(InputStream in="file".equals(item.uri.getScheme())?new FileInputStream(SharedStorage.checked(c,item.uri,false)):c.getContentResolver().openInputStream(item.uri)){hash=transfer(in,zip,before.size,stop);}
     zip.closeEntry();if(archiveSource(c,item).modified!=before.modified)throw new Changed();hashes.put(name,hash);
    }
   }
   try(ZipFile check=new ZipFile(temp)){if(check.size()!=hashes.size())throw new VerifyFailed();for(Map.Entry<String,String> h:hashes.entrySet()){LocalInventory.check(stop);ZipEntry entry=check.getEntry(h.getKey());if(entry==null)throw new VerifyFailed();try(InputStream in=check.getInputStream(entry)){if(!h.getValue().equals(Hashing.sha256(in,stop)))throw new VerifyFailed();}}}
   guard(c,stop);String name="ARINMAX_"+UUID.randomUUID().toString().substring(0,12)+".zip";
   if(target==null){
    if(android.os.Build.VERSION.SDK_INT<29)throw new Unsupported();
    ContentValues values=new ContentValues();values.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME,name);
    values.put(android.provider.MediaStore.MediaColumns.MIME_TYPE,"application/zip");
    values.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,"Download/ARINMAX/");
    values.put(android.provider.MediaStore.MediaColumns.IS_PENDING,1);
    out=c.getContentResolver().insert(android.provider.MediaStore.Downloads.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY),values);
    if(out==null)throw new IOException();
   }else out=create(c,directory(target),"application/zip",name);
   String hash;
   try(InputStream in=new FileInputStream(temp);OutputStream os=c.getContentResolver().openOutputStream(out,"w")){hash=transfer(in,os,temp.length(),stop);}
   if(target==null){
    try(InputStream in=c.getContentResolver().openInputStream(out)){if(in==null||!hash.equals(Hashing.sha256(in,stop)))throw new VerifyFailed();}
    guard(c,stop);String actual;
    try(Cursor q=c.getContentResolver().query(out,new String[]{"_display_name","_size"},null,null,null)){
     if(q==null||!q.moveToFirst()||q.getLong(1)!=temp.length())throw new VerifyFailed();actual=q.getString(0);
    }
    ContentValues ready=new ContentValues();ready.put(android.provider.MediaStore.MediaColumns.IS_PENDING,0);
    if(c.getContentResolver().update(out,ready,null,null)!=1)throw new IOException();ok=true;return "Download/ARINMAX/"+actual;
   }
   if(!hash.equals(digest(c,out,stop))||meta(c,out).size!=temp.length())throw new VerifyFailed();
   guard(c,stop);String actual=meta(c,out).name;ok=true;return actual;
  }finally{if(!ok&&out!=null)try{if(target==null)c.getContentResolver().delete(out,null,null);else DocumentsContract.deleteDocument(c.getContentResolver(),out);}catch(Exception ignored){}temp.delete();}
 }
 static String rename(Context c,LocalInventory.Item item,String name,BooleanSupplier stop)throws Exception{
  if(!FilePolicy.safeName(name)||name.equalsIgnoreCase(item.name))throw new Unsupported();
  guard(c,stop);Meta before=original(c,item,FilePolicy.MAX_COPY);
  if((before.flags&Document.FLAG_SUPPORTS_RENAME)==0)throw new Unsupported();
  Uri parent=DocumentsContract.buildDocumentUriUsingTree(item.uri,FilePolicy.parentId(DocumentsContract.getDocumentId(item.uri)));
  noCollision(c,parent,name);String hash=digest(c,item.uri,stop);unchanged(c,item,before,FilePolicy.MAX_COPY);guard(c,stop);
  Uri renamed=DocumentsContract.renameDocument(c.getContentResolver(),item.uri,name);
  if(renamed==null)throw new IOException();local(renamed);
  // After provider mutation, finish verification even if the UI is closed.
  Meta result=meta(c,renamed);
  if(result.size!=before.size||!hash.equals(digest(c,renamed,()->false)))throw new VerifyFailed();
  return result.name;
 }
 static String move(Context c,LocalInventory.Item item,Uri target,BooleanSupplier stop)throws Exception{
  guard(c,stop);Meta before=original(c,item,FilePolicy.MAX_COPY);
  if((before.flags&Document.FLAG_SUPPORTS_MOVE)==0)throw new Unsupported();
  String id=DocumentsContract.getDocumentId(item.uri),parentId=FilePolicy.parentId(id);
  Uri dest=directory(target);String destId=DocumentsContract.getDocumentId(dest);
  if(parentId.equals(destId)||!FilePolicy.sameVolume(id,destId))throw new Unsupported();
  Meta destination=meta(c,dest);if((destination.flags&Document.FLAG_DIR_SUPPORTS_CREATE)==0)throw new Unsupported();
  Uri parent=DocumentsContract.buildDocumentUriUsingTree(item.uri,parentId);
  noCollision(c,dest,item.name);String hash=digest(c,item.uri,stop);unchanged(c,item,before,FilePolicy.MAX_COPY);guard(c,stop);
  Uri moved=DocumentsContract.moveDocument(c.getContentResolver(),item.uri,parent,dest);
  if(moved==null)throw new IOException();local(moved);
  // The provider performs the move; no copy-then-delete fallback is ever attempted.
  Uri targetUri=DocumentsContract.buildDocumentUriUsingTree(target,DocumentsContract.getDocumentId(moved));
  Meta result=meta(c,targetUri);
  if(result.size!=before.size||!hash.equals(digest(c,targetUri,()->false)))throw new VerifyFailed();
  return result.name;
 }
 private LocalFileManager(){}
}
