package com.rasaser.free.arinmax;

import android.content.*;
import android.database.Cursor;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.Effect;
import androidx.media3.effect.Presentation;
import androidx.media3.transformer.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;

/** Local-only, one-file export. Never replaces or deletes an input. */
@androidx.media3.common.util.UnstableApi
final class AvCompression {
 static final class UnsupportedMedia extends IOException {}
 static final class NotSmaller extends IOException {}
 static final class Info {
  long duration; int audio,video,width,height,rotation,extra; boolean hdr;
  String audioMime="",videoMime="";
 }
 static final class Result {
  final Uri output; final String path; final long before,after,duration; final int width,height;
  Result(Uri u,String p,long b,long a,Info info){output=u;path=p;before=b;after=a;duration=info.duration;width=info.width;height=info.height;}
 }
 private static void guard(Context c,BooleanSupplier stop){LocalInventory.check(stop);if(!PremiumAccess.allowed(c))throw new CancellationException();}
 private static int integer(MediaFormat f,String key,int fallback){return f.containsKey(key)?f.getInteger(key):fallback;}
 private static Info inspect(MediaExtractor ex)throws Exception{
  Info info=new Info();
  for(int i=0;i<ex.getTrackCount();i++){
   MediaFormat f=ex.getTrackFormat(i);String mime=f.getString(MediaFormat.KEY_MIME);
   if(mime==null){info.extra++;continue;}
   if(mime.startsWith("audio/")){info.audio++;info.audioMime=mime;}
   else if(mime.startsWith("video/")){
    info.video++;info.videoMime=mime;info.width=integer(f,MediaFormat.KEY_WIDTH,0);info.height=integer(f,MediaFormat.KEY_HEIGHT,0);
    info.rotation=integer(f,MediaFormat.KEY_ROTATION,0);
    int transfer=integer(f,MediaFormat.KEY_COLOR_TRANSFER,0);
    info.hdr=transfer==6||transfer==7||f.containsKey(MediaFormat.KEY_HDR_STATIC_INFO)||mime.equals("video/dolby-vision");
   }else{info.extra++;continue;}
   if(f.containsKey(MediaFormat.KEY_DURATION))info.duration=Math.max(info.duration,f.getLong(MediaFormat.KEY_DURATION));
   ex.selectTrack(i);ex.seekTo(0,MediaExtractor.SEEK_TO_CLOSEST_SYNC);
   if(ex.getSampleTrackIndex()!=i||ex.getSampleTime()<0)throw new IOException("Empty media track");
   ex.unselectTrack(i);
  }
  return info;
 }
 private static Info inputInfo(Context c,Uri uri)throws Exception{
  MediaExtractor ex=new MediaExtractor();try{ex.setDataSource(c,uri,null);return inspect(ex);}finally{ex.release();}
 }
 private static Info outputInfo(File f)throws Exception{
  MediaExtractor ex=new MediaExtractor();try{ex.setDataSource(f.getAbsolutePath());return inspect(ex);}finally{ex.release();}
 }
 private static long sourceSize(Context c,LocalInventory.Item item)throws Exception{
  try(Cursor q=c.getContentResolver().query(item.uri,new String[]{"_display_name","_size","mime_type"},null,null,null)){
   if(q==null||!q.moveToFirst()||q.isNull(1)||!Objects.equals(item.name,q.getString(0))||q.getLong(1)!=item.bytes||!Objects.equals(item.mime,q.getString(2)))throw new IOException("Source changed");
   return q.getLong(1);
  }
 }
 private static void transform(Context c,Uri uri,File target,boolean video,Info source,int edge,int vb,int ab,BooleanSupplier stop)throws Exception{
  HandlerThread thread=new HandlerThread("arinmax-transformer");thread.start();Handler handler=new Handler(thread.getLooper());
  CountDownLatch done=new CountDownLatch(1),cancelled=new CountDownLatch(1);
  AtomicReference<Throwable> failure=new AtomicReference<>();AtomicReference<Transformer> active=new AtomicReference<>();
  AtomicBoolean abort=new AtomicBoolean(false);
  handler.post(()->{
   try{
    if(abort.get()){done.countDown();return;}
    DefaultEncoderFactory encoder=new DefaultEncoderFactory.Builder(c)
      .setRequestedAudioEncoderSettings(new AudioEncoderSettings.Builder().setBitrate(ab).build())
      .setRequestedVideoEncoderSettings(new VideoEncoderSettings.Builder().setBitrate(vb).build())
      .setEnableFallback(true).build();
    Transformer transformer=new Transformer.Builder(c).setEncoderFactory(encoder)
      .setAudioMimeType(MimeTypes.AUDIO_AAC).setVideoMimeType(MimeTypes.VIDEO_H264)
      .setUsePlatformDiagnostics(false)
      .addListener(new Transformer.Listener(){
       @Override public void onCompleted(Composition composition,ExportResult result){done.countDown();}
       @Override public void onError(Composition composition,ExportResult result,ExportException error){failure.set(error);done.countDown();}
      }).build();
    active.set(transformer);
    EditedMediaItem.Builder edited=new EditedMediaItem.Builder(MediaItem.fromUri(uri)).setRemoveVideo(!video);
    if(video){
     boolean rotated=Math.abs(source.rotation)%180==90;
     int w=rotated?source.height:source.width,h=rotated?source.width:source.height;
     if(Math.max(w,h)>edge){
      List<Effect> effects=Collections.singletonList(Presentation.createForHeight(AvCompressionPolicy.targetHeight(w,h,edge)));
      edited.setEffects(new Effects(Collections.emptyList(),effects));
     }
    }
    if(abort.get()){done.countDown();return;}
    transformer.start(edited.build(),target.getAbsolutePath());
   }catch(Throwable e){failure.set(e);done.countDown();}
  });
  boolean complete=false;
  try{
   long deadline=SystemClock.elapsedRealtime()+30L*60*1000;
   while(!done.await(1,TimeUnit.SECONDS)){
    guard(c,stop);
    if(SystemClock.elapsedRealtime()>deadline)throw new IOException("Encoding timed out");
   }
   guard(c,stop);
   if(failure.get()!=null)throw new IOException("Encoder unavailable",failure.get());
   complete=true;
  }catch(InterruptedException e){throw new CancellationException();}
  finally{
   if(!complete){
    abort.set(true);handler.post(()->{try{Transformer t=active.get();if(t!=null)t.cancel();}finally{cancelled.countDown();}});
    // Clear interruption temporarily so cancellation can release the codec before deleting its file.
    boolean interrupted=Thread.interrupted();
    try{cancelled.await(15,TimeUnit.SECONDS);}catch(InterruptedException e){interrupted=true;}
    if(interrupted)Thread.currentThread().interrupt();
   }
   thread.quitSafely();
  }
 }
 static Result compress(Context c,LocalInventory.Item item,boolean video,int preset,BooleanSupplier stop)throws Exception{
  if(Build.VERSION.SDK_INT<29||!"media".equals(item.uri.getAuthority())||preset<0||preset>2||!item.mime.startsWith(video?"video/":"audio/"))throw new UnsupportedMedia();
  guard(c,stop);long before=sourceSize(c,item);
  if(before<=0||before>AvCompressionPolicy.MAX_BYTES)throw new UnsupportedMedia();
  Info in=inputInfo(c,item.uri);
  if(in.duration<=0||in.duration>AvCompressionPolicy.MAX_DURATION_US||in.audio>1||in.video>1||in.extra>0||in.hdr)throw new UnsupportedMedia();
  if(video?(in.video!=1||in.width<2||in.height<2):(in.audio!=1||in.video!=0))throw new UnsupportedMedia();
  File work=File.createTempFile("arinmax-av-",".mp4",c.getCacheDir());Uri created=null;boolean published=false;
  ContentResolver resolver=c.getContentResolver();
  try{
   if(!work.delete())throw new IOException();
   int edge=new int[]{1920,1280,854}[preset];
   transform(c,item.uri,work,video,in,edge,AvCompressionPolicy.videoRates()[preset],AvCompressionPolicy.audioRates()[preset],stop);
   guard(c,stop);long after=work.length();if(after<=0||after>=before)throw new NotSmaller();
   Info out=outputInfo(work);
   if(out.audio!=in.audio||out.video!=in.video||!AvCompressionPolicy.durationMatches(in.duration,out.duration))throw new IOException("Output tracks or duration mismatch");
   if(video&&(!MimeTypes.VIDEO_H264.equals(out.videoMime)||out.width<2||out.height<2))throw new IOException("Invalid video output");
   if(out.audio>0&&!MimeTypes.AUDIO_AAC.equals(out.audioMime))throw new IOException("Invalid audio output");
   String digest;try(InputStream input=new FileInputStream(work)){digest=Hashing.sha256(input,stop);}
   guard(c,stop);sourceSize(c,item);
   String name="ARINMAX_"+UUID.randomUUID().toString().substring(0,12)+(video?".mp4":".m4a");
   String folder=video?"Movies/ARINMAX/":"Music/ARINMAX/";
   ContentValues values=new ContentValues();values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
   values.put(MediaStore.MediaColumns.MIME_TYPE,video?"video/mp4":"audio/mp4");
   values.put(MediaStore.MediaColumns.RELATIVE_PATH,folder);values.put(MediaStore.MediaColumns.IS_PENDING,1);
   Uri collection=video?MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY):MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
   created=resolver.insert(collection,values);if(created==null)throw new IOException();
   long written=0;
   try(InputStream input=new FileInputStream(work);OutputStream output=resolver.openOutputStream(created,"w")){
    if(output==null)throw new IOException();byte[] buffer=new byte[65536];
    for(int n;(n=input.read(buffer))!=-1;){LocalInventory.check(stop);output.write(buffer,0,n);written+=n;}
   }
   if(written!=after)throw new IOException();
   try(InputStream input=resolver.openInputStream(created)){if(input==null||!digest.equals(Hashing.sha256(input,stop)))throw new IOException();}
   guard(c,stop);ContentValues ready=new ContentValues();ready.put(MediaStore.MediaColumns.IS_PENDING,0);
   if(resolver.update(created,ready,null,null)!=1)throw new IOException();
   published=true;return new Result(created,folder+name,before,after,out);
  }finally{
   if(created!=null&&!published)try{resolver.delete(created,null,null);}catch(Exception ignored){}
   if(work.exists())work.delete();
  }
 }
 private AvCompression(){}
}
