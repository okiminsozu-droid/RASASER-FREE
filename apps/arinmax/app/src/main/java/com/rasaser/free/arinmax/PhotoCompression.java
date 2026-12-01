package com.rasaser.free.arinmax;

import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import java.io.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Re-encode a selected local image into a new verified file. Never edits the source. */
final class PhotoCompression {
 static final class NotSmaller extends IOException {}
 static final class UnsupportedImage extends IOException {}
 static final class Result {
  final Uri original,output;final long before,after;final int width,height;final String name;
  Result(Uri original,Uri output,long before,long after,int width,int height,String name){
   this.original=original;this.output=output;this.before=before;this.after=after;this.width=width;this.height=height;this.name=name;
  }
 }
 static void guard(Context c,BooleanSupplier stop){
  LocalInventory.check(stop);if(!PremiumAccess.allowed(c))throw new CancellationException();
 }
 private static long sourceSize(Context c,LocalInventory.Item item)throws Exception{
  try(Cursor q=c.getContentResolver().query(item.uri,new String[]{"_display_name","_size","mime_type"},null,null,null)){
   if(q==null||!q.moveToFirst()||q.isNull(1)||!Objects.equals(item.name,q.getString(0))||q.getLong(1)!=item.bytes||!Objects.equals(item.mime,q.getString(2)))throw new IOException();
   return q.getLong(1);
  }
 }
 static Result compress(Context c,LocalInventory.Item item,int quality,int maxSide,boolean webp,BooleanSupplier stop)throws Exception{
  if(Build.VERSION.SDK_INT<29||!"media".equals(item.uri.getAuthority())||!CompressionOptions.supported(item.mime)||quality<1||quality>100)throw new UnsupportedImage();
  guard(c,stop);long before=sourceSize(c,item);if(before<=0)throw new IOException();
  ContentResolver resolver=c.getContentResolver();File temp=null;Uri created=null;Bitmap bitmap=null;boolean published=false;
  try{
   bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,item.uri),(decoder,info,src)->{
    if(info.isAnimated()||!CompressionOptions.supported(info.getMimeType()))throw new IllegalArgumentException("Unsupported image");
    int[] dims=CompressionOptions.fit(info.getSize().getWidth(),info.getSize().getHeight(),maxSide);
    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
    decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
    decoder.setTargetSize(dims[0],dims[1]);
   });
   guard(c,stop);
   // PNG and WebP with alpha must not silently lose transparency.
   if(!webp&&bitmap.hasAlpha())throw new UnsupportedImage();
   int width=bitmap.getWidth(),height=bitmap.getHeight();
   temp=File.createTempFile("arinmax-compress-",webp?".webp":".jpg",c.getCacheDir());
   Bitmap.CompressFormat format=webp?(Build.VERSION.SDK_INT>=30?Bitmap.CompressFormat.WEBP_LOSSY:Bitmap.CompressFormat.WEBP):Bitmap.CompressFormat.JPEG;
   try(FileOutputStream out=new FileOutputStream(temp)){if(!bitmap.compress(format,quality,out))throw new IOException();out.getFD().sync();}
   bitmap.recycle();bitmap=null;
   long after=temp.length();if(after<=0||after>=before)throw new NotSmaller();
   BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeFile(temp.getAbsolutePath(),bounds);
   if(bounds.outWidth!=width||bounds.outHeight!=height)throw new IOException();
   BitmapFactory.Options sampled=new BitmapFactory.Options();sampled.inSampleSize=8;
   Bitmap check=BitmapFactory.decodeFile(temp.getAbsolutePath(),sampled);if(check==null)throw new IOException();check.recycle();
   guard(c,stop);sourceSize(c,item);
   String digest;try(InputStream in=new FileInputStream(temp)){digest=Hashing.sha256(in,stop);}
   String name="ARINMAX_"+UUID.randomUUID().toString().substring(0,12)+(webp?".webp":".jpg");
   ContentValues values=new ContentValues();
   values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);values.put(MediaStore.MediaColumns.MIME_TYPE,webp?"image/webp":"image/jpeg");
   values.put(MediaStore.MediaColumns.RELATIVE_PATH,"Pictures/ARINMAX/");values.put(MediaStore.MediaColumns.IS_PENDING,1);
   created=resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),values);
   if(created==null)throw new IOException();
   long written=0;
   try(InputStream in=new FileInputStream(temp);OutputStream out=resolver.openOutputStream(created,"w")){
    if(out==null)throw new IOException();
    byte[] buf=new byte[65536];for(int n;(n=in.read(buf))!=-1;){LocalInventory.check(stop);out.write(buf,0,n);written+=n;}
   }
   if(written!=after)throw new IOException();
   try(InputStream in=resolver.openInputStream(created)){if(in==null||!digest.equals(Hashing.sha256(in,stop)))throw new IOException();}
   guard(c,stop);
   ContentValues ready=new ContentValues();ready.put(MediaStore.MediaColumns.IS_PENDING,0);
   if(resolver.update(created,ready,null,null)!=1)throw new IOException();
   published=true;return new Result(item.uri,created,before,after,width,height,name);
  }finally{
   if(bitmap!=null)bitmap.recycle();
   if(!published&&created!=null)try{resolver.delete(created,null,null);}catch(Exception ignored){}
   if(temp!=null)temp.delete();
  }
 }
 private PhotoCompression(){}
}
