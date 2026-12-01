package com.rasaser.free.arinmax;
import android.app.PendingIntent;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import java.util.*;
import java.util.function.BooleanSupplier;
/** Only Android's recoverable MediaStore operation. Never falls back to permanent deletion. */
final class MediaTrash {
 static LocalInventory.Result trashed(Context c,BooleanSupplier stop){
  if(Build.VERSION.SDK_INT<30)throw new UnsupportedOperationException();
  LocalInventory.Result result=new LocalInventory.Result();
  for(String volume:MediaStore.getExternalVolumeNames(c)){
   Uri[] collections={MediaStore.Images.Media.getContentUri(volume),MediaStore.Video.Media.getContentUri(volume),MediaStore.Audio.Media.getContentUri(volume)};
   for(Uri collection:collections){
    LocalInventory.check(stop);
    Bundle args=new Bundle();args.putInt(MediaStore.QUERY_ARG_MATCH_TRASHED,MediaStore.MATCH_ONLY);
    try(Cursor cursor=c.getContentResolver().query(collection,new String[]{"_id","_display_name","mime_type","_size"},args,null)){
     if(cursor==null){result.skipped++;continue;}
     while(cursor.moveToNext()){
      LocalInventory.check(stop);
      if(result.items.size()>=LocalInventory.LIMIT){result.truncated=true;return result;}
      result.items.add(new LocalInventory.Item(ContentUris.withAppendedId(collection,cursor.getLong(0)),cursor.getString(1),cursor.getString(2),cursor.isNull(3)?-1:cursor.getLong(3)));
     }
    }catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){result.skipped++;}
   }
  }
  return result;
 }
 static PendingIntent request(Context c,LocalInventory.Item item,boolean trash)throws Exception{
  if(Build.VERSION.SDK_INT<30||!"media".equals(item.uri.getAuthority()))throw new UnsupportedOperationException();
  // Re-read metadata and state before launching the OS prompt. Protect favorites.
  Bundle args=new Bundle();args.putInt(MediaStore.QUERY_ARG_MATCH_TRASHED,trash?MediaStore.MATCH_EXCLUDE:MediaStore.MATCH_ONLY);
  String[] projection={"_display_name","_size",MediaStore.MediaColumns.IS_TRASHED,MediaStore.MediaColumns.IS_FAVORITE};
  try(Cursor cursor=c.getContentResolver().query(item.uri,projection,args,null)){
   if(cursor==null||!cursor.moveToFirst())throw new IllegalStateException();
   if(!Objects.equals(item.name,cursor.getString(0))||item.bytes<0||cursor.isNull(1)||item.bytes!=cursor.getLong(1))throw new IllegalStateException();
   if((cursor.getInt(2)!=0)==trash)throw new IllegalStateException();
   if(trash&&cursor.getInt(3)!=0)throw new IllegalStateException();
  }
  return MediaStore.createTrashRequest(c.getContentResolver(),Collections.singletonList(item.uri),trash);
 }
 private MediaTrash(){}
}
