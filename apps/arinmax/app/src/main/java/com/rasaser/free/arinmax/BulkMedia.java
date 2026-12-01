package com.rasaser.free.arinmax;
import android.app.PendingIntent;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Explicit OS-confirmed operations on selected MediaStore items only. */
final class BulkMedia {
 static final int MAX_BATCH=500;
 static final int TRASH=1,RESTORE=2,PURGE=3;
 static class Prepared {
  final List<Uri> uris=new ArrayList<>();int skipped;
 }
 static Prepared prepare(Context c,List<UnifiedScan.Row> rows,int mode,BooleanSupplier stop){
  if(Build.VERSION.SDK_INT<30||rows.isEmpty()||rows.size()>MAX_BATCH)throw new IllegalArgumentException();
  Prepared p=new Prepared();Set<Uri> seen=new HashSet<>();
  for(UnifiedScan.Row row:rows){
   LocalInventory.check(stop);LocalInventory.Item item=row.item;
   if(!row.media()||item.bytes<0||!seen.add(item.uri)){p.skipped++;continue;}
   Bundle args=new Bundle();args.putInt(MediaStore.QUERY_ARG_MATCH_TRASHED,mode==TRASH?MediaStore.MATCH_EXCLUDE:MediaStore.MATCH_ONLY);
   try(Cursor q=c.getContentResolver().query(item.uri,new String[]{"_display_name","_size","is_trashed","is_favorite","date_modified"},args,null)){
    if(q==null||!q.moveToFirst()||!Objects.equals(item.name,q.getString(0))||q.isNull(1)||item.bytes!=q.getLong(1)||(q.getInt(2)!=0)!=(mode!=TRASH)||((mode==TRASH||mode==PURGE)&&q.getInt(3)!=0)||(row.modified>=0&&row.modified!=q.getLong(4))){p.skipped++;continue;}
    p.uris.add(item.uri);
   }catch(Exception e){p.skipped++;}
  }
  return p;
 }
 static PendingIntent request(Context c,List<Uri> uris,int mode){
  if(Build.VERSION.SDK_INT<30||uris.isEmpty()||uris.size()>MAX_BATCH)throw new IllegalArgumentException();
  if(mode==PURGE)return MediaStore.createDeleteRequest(c.getContentResolver(),uris);
  return MediaStore.createTrashRequest(c.getContentResolver(),uris,mode==TRASH);
 }
 private BulkMedia(){}
}
