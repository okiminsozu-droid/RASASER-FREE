package com.rasaser.free.arinmax;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

final class SocialScan {
 static class Entry {
  final LocalInventory.Item item; final String folder;final SocialClassifier.Kind kind;
  Entry(LocalInventory.Item i,String path){item=i;folder=path;kind=SocialClassifier.kind(i.mime,i.name);}
 }
 static class Result {
  final EnumMap<SocialClassifier.Brand,List<Entry>> groups=new EnumMap<>(SocialClassifier.Brand.class);
  int examined,unmatched,skipped;boolean partial,folderSource;
  Result(boolean folder){folderSource=folder;for(SocialClassifier.Brand b:SocialClassifier.Brand.values())groups.put(b,new ArrayList<>());}
  void add(LocalInventory.Item item,String path){
   examined++;SocialClassifier.Brand brand=SocialClassifier.brand(path);
   if(brand==null){unmatched++;return;}groups.get(brand).add(new Entry(item,path));
  }
  int count(){return examined-unmatched;}
  long bytes(){long sum=0;for(List<Entry> group:groups.values())for(Entry e:group)if(e.item.bytes>=0&&Long.MAX_VALUE-sum>=e.item.bytes)sum+=e.item.bytes;return sum;}
 }
 static Result scan(Context c,Uri folder,BooleanSupplier stop){
  if(!PremiumAccess.allowed(c))throw new SecurityException();
  Result r=new Result(folder!=null);
  if(folder!=null){
   LocalInventory.Result inventory=LocalInventory.folder(c,folder,stop);
   r.skipped=inventory.skipped;r.partial=inventory.truncated;
   for(LocalInventory.Item item:inventory.items){
    LocalInventory.check(stop);
    if(r.examined%200==0&&!PremiumAccess.allowed(c))throw new CancellationException();
    r.add(item,SocialClassifier.documentFolder(DocumentsContract.getDocumentId(item.uri)));
   }
  }else{
   if(Build.VERSION.SDK_INT<29)throw new UnsupportedOperationException();
   Set<Uri> seen=new HashSet<>();
   for(String volume:MediaStore.getExternalVolumeNames(c)){
    Uri[] collections={MediaStore.Images.Media.getContentUri(volume),MediaStore.Video.Media.getContentUri(volume),MediaStore.Audio.Media.getContentUri(volume)};
    for(Uri collection:collections){
     LocalInventory.check(stop);
     String[] projection={"_id","_display_name","mime_type","_size",MediaStore.MediaColumns.RELATIVE_PATH};
     try(Cursor q=c.getContentResolver().query(collection,projection,null,null,null)){
      if(q==null){r.skipped++;continue;}
      while(q.moveToNext()){
       LocalInventory.check(stop);
       if(r.examined>=LocalInventory.LIMIT){r.partial=true;return r;}
       if(r.examined%200==0&&!PremiumAccess.allowed(c))throw new CancellationException();
       Uri u=ContentUris.withAppendedId(collection,q.getLong(0));
       if(!seen.add(u))continue;
       r.add(new LocalInventory.Item(u,q.getString(1),q.getString(2),q.isNull(3)?-1:q.getLong(3)),q.getString(4));
      }
     }catch(CancellationException e){throw e;}catch(Exception e){r.skipped++;}
    }
   }
  }
  return r;
 }
 private SocialScan(){}
}
