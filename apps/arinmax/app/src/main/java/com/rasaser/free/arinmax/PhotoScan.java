package com.rasaser.free.arinmax;
import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.os.Build;
import java.io.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

final class PhotoScan {
 static final int LIMIT=2000;
 static class Entry {
  final LocalInventory.Item item;final PhotoMetrics metrics;final boolean screenshot;
  Entry(LocalInventory.Item i,PhotoMetrics m){item=i;metrics=m;String name=i.name.toLowerCase(Locale.ROOT);screenshot=name.startsWith("screenshot")||name.startsWith("screen_shot")||name.startsWith("screen shot")||name.startsWith("ekran görüntüsü");}
 }
 static class Result {
  int scanned,skipped;boolean partial;
  final List<Entry> dark=new ArrayList<>(),bright=new ArrayList<>(),soft=new ArrayList<>(),screenshots=new ArrayList<>();
  final List<List<Entry>> similar=new ArrayList<>();
 }
 static Bitmap decode(Context c,Uri uri,int limit)throws Exception{
  if(limit<1||limit>1024||!"media".equals(uri.getAuthority()))throw new IllegalArgumentException();
  if(Build.VERSION.SDK_INT>=28){
   return ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(),uri),(decoder,info,source)->{
    int w=info.getSize().getWidth(),h=info.getSize().getHeight();
    if(w<=0||h<=0)throw new IllegalArgumentException();
    double scale=Math.min(1.0,limit/(double)Math.max(w,h));
    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
    decoder.setTargetSize(Math.max(1,(int)Math.round(w*scale)),Math.max(1,(int)Math.round(h*scale)));
   });
  }
  BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
  try(InputStream in=c.getContentResolver().openInputStream(uri)){if(in==null)throw new IOException();BitmapFactory.decodeStream(in,null,bounds);}
  if(bounds.outWidth<=0||bounds.outHeight<=0)throw new IOException();
  BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=1;options.inPreferredConfig=Bitmap.Config.ARGB_8888;
  while(Math.max(bounds.outWidth,bounds.outHeight)/(long)options.inSampleSize>limit&&options.inSampleSize<(1<<29))options.inSampleSize*=2;
  try(InputStream in=c.getContentResolver().openInputStream(uri)){if(in==null)throw new IOException();Bitmap b=BitmapFactory.decodeStream(in,null,options);if(b==null)throw new IOException();return b;}
 }
 static Result run(Context c,BooleanSupplier stop){
  if(!PremiumAccess.allowed(c))throw new SecurityException();
  LocalInventory.Result inventory=LocalInventory.media(c,stop,true);
  Result result=new Result();result.skipped=inventory.skipped;result.partial=inventory.truncated||inventory.items.size()>LIMIT;
  List<Entry> usable=new ArrayList<>();int attempted=0;
  for(LocalInventory.Item item:inventory.items){
   LocalInventory.check(stop);if(attempted++>=LIMIT)break;
   if(attempted%25==1&&!PremiumAccess.allowed(c))throw new CancellationException();
   Bitmap b=null,small=null;
   try{
    // GIF and other explicitly animated formats are not analyzed.
    if(item.mime.equals("image/gif")||item.mime.equals("image/svg+xml")){result.skipped++;continue;}
    b=decode(c,item.uri,256);
    if(b.getWidth()<16||b.getHeight()<16){result.skipped++;continue;}
    small=Bitmap.createScaledBitmap(b,PhotoMetrics.N,PhotoMetrics.N,true);
    int[] pixels=new int[PhotoMetrics.N*PhotoMetrics.N];small.getPixels(pixels,0,PhotoMetrics.N,0,0,PhotoMetrics.N,PhotoMetrics.N);
    Entry e=new Entry(item,PhotoMetrics.analyze(pixels,b.getWidth()/(double)b.getHeight()));usable.add(e);result.scanned++;
    if(e.metrics.dark)result.dark.add(e);if(e.metrics.bright)result.bright.add(e);if(e.metrics.soft)result.soft.add(e);if(e.screenshot)result.screenshots.add(e);
   }catch(CancellationException e){throw e;}catch(Exception|OutOfMemoryError e){result.skipped++;}
   finally{if(small!=null&&small!=b)small.recycle();if(b!=null)b.recycle();}
  }
  // Each member is compared with the representative; no transitive merging.
  boolean[] used=new boolean[usable.size()];
  for(int i=0;i<usable.size();i++){
   LocalInventory.check(stop);if(used[i])continue;
   Entry first=usable.get(i);List<Entry> group=new ArrayList<>();group.add(first);
   for(int j=i+1;j<usable.size();j++){
    if((j&127)==0)LocalInventory.check(stop);
    if(!used[j]&&first.metrics.resembles(usable.get(j).metrics)){used[j]=true;group.add(usable.get(j));}
   }
   if(group.size()>1)result.similar.add(group);
  }
  return result;
 }
 private PhotoScan(){}
}
