package com.rasaser.free.arinmax;
import android.content.*;
import android.content.pm.*;
import android.app.usage.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

final class UnifiedScan {
 enum Kind { IMAGE, VIDEO, AUDIO, DOCUMENT, OTHER }
 static final class Row {
  final LocalInventory.Item item;final String folder;final Kind kind;final long modified;LocalInventory.Item localAlias;
  Row(LocalInventory.Item i,String f,long m){item=i;folder=f;modified=m;kind=kind(i.mime,i.name);}
  boolean media(){return "media".equals(item.uri.getAuthority());}
  boolean direct(){return "file".equals(item.uri.getScheme());}
 }
 static Kind kind(String mime,String name){
  switch(SocialClassifier.kind(mime,name)){case IMAGE:return Kind.IMAGE;case VIDEO:return Kind.VIDEO;case AUDIO:return Kind.AUDIO;case DOCUMENT:return Kind.DOCUMENT;default:return Kind.OTHER;}
 }
 static final class App {
  final String pkg,name,key;final long bytes,cache,external;
  App(String p,String n,long b,long c,long e,String k){pkg=p;name=n;bytes=b;cache=c;external=e;key=k;}
 }
 static final class Result {
  final List<Row> rows=new ArrayList<>();final List<App> apps=new ArrayList<>();
  int skipped;boolean partial;final Set<String> sources=new HashSet<>();
  long bytes(Collection<Row> list){long n=0;for(Row r:list)if(r.item.bytes>=0&&Long.MAX_VALUE-n>=r.item.bytes)n+=r.item.bytes;return n;}
 }
 static Result scan(Context c,List<Uri> trees,Set<String> sources,boolean usage,BooleanSupplier stop){
  Result r=new Result();r.sources.addAll(sources);Map<String,Row> paths=new HashMap<>();Set<Uri> seen=new HashSet<>();
  Set<String> volumes=Build.VERSION.SDK_INT>=29?MediaStore.getExternalVolumeNames(c):Collections.singleton("external");
  for(String volume:volumes){
   if(!sources.contains(volume.equals("external_primary")||volume.equals("external")?"primary":volume.toLowerCase(Locale.ROOT)))continue;
   Uri[] collections={MediaStore.Images.Media.getContentUri(volume),MediaStore.Video.Media.getContentUri(volume),MediaStore.Audio.Media.getContentUri(volume)};
   for(Uri collection:collections){
    LocalInventory.check(stop);
    String[] projection=Build.VERSION.SDK_INT>=29?new String[]{"_id","_display_name","mime_type","_size","relative_path","date_modified"}:new String[]{"_id","_display_name","mime_type","_size","_data","date_modified"};
    try(Cursor q=c.getContentResolver().query(collection,projection,null,null,null)){
     if(q==null){r.skipped++;continue;}
     while(q.moveToNext()){
      LocalInventory.check(stop);if(r.rows.size()>=LocalInventory.LIMIT){r.partial=true;break;}
      Uri u=ContentUris.withAppendedId(collection,q.getLong(0));if(!seen.add(u))continue;
      String name=q.getString(1),path=q.getString(4);
      if(Build.VERSION.SDK_INT<29&&path!=null){int slash=path.lastIndexOf('/');path=slash<0?"":path.substring(0,slash+1);}
      String vol=volume.equals("external_primary")||volume.equals("external")?"primary":volume.toLowerCase(Locale.ROOT);
      String folder=vol+":"+(path==null?"":path);
      Row row=new Row(new LocalInventory.Item(u,name,q.getString(2),q.isNull(3)?-1:q.getLong(3)),folder,q.isNull(5)?-1:q.getLong(5));
      if(Build.VERSION.SDK_INT>=29&&path!=null&&name!=null)paths.put(folder+name,row);
      r.rows.add(row);
     }
    }catch(CancellationException e){throw e;}catch(Exception e){r.skipped++;}
   }
  }
  Set<String> documentIds=new HashSet<>();
  for(Uri tree:trees){
   if(r.rows.size()>=LocalInventory.LIMIT){r.partial=true;break;}
   try{
    LocalInventory.Result local=LocalInventory.folder(c,tree,stop);r.skipped+=local.skipped;r.partial|=local.truncated;
    for(LocalInventory.Item item:local.items){
     LocalInventory.check(stop);if(r.rows.size()>=LocalInventory.LIMIT){r.partial=true;break;}
     String id=DocumentsContract.getDocumentId(item.uri);if(!sources.contains(volumeId(id))||!documentIds.add(id))continue;Kind k=kind(item.mime,item.name);
     Row matched=paths.get(volumeId(id)+id.substring(id.indexOf(':')));if(matched!=null){if(matched.item.bytes==item.bytes&&matched.item.name.equals(item.name))matched.localAlias=item;continue;}
     // On older Android the same media may lack a reliable cross-provider path; keep the sources disjoint.
     if(Build.VERSION.SDK_INT<29&&sources.contains("primary")&&volumeId(id).equals("primary")&&(k==Kind.IMAGE||k==Kind.VIDEO||k==Kind.AUDIO))continue;
     if(!seen.add(item.uri))continue;
     int slash=id.lastIndexOf('/'),colon=id.indexOf(':');
     String folder=slash>colon?id.substring(0,slash+1):colon>=0?id.substring(0,colon+1):id;
     Row localRow=new Row(item,folder,-1);r.rows.add(localRow);paths.put(volumeId(id)+id.substring(id.indexOf(':')),localRow);
    }
   }catch(CancellationException e){throw e;}catch(Exception e){r.skipped++;}
  }
  SharedStorage.append(c,sources,paths,r,stop);
  if(!sources.contains("primary")){r.rows.sort((a,b)->Long.compare(b.item.bytes,a.item.bytes));return r;}
  r.apps.addAll(readApps(c,usage,stop));
  r.rows.sort((a,b)->Long.compare(b.item.bytes,a.item.bytes));return r;
 }
 static List<App> readApps(Context c,boolean usage,BooleanSupplier stop){
  List<App> apps=new ArrayList<>();PackageManager pm=c.getPackageManager();
  Map<String,ApplicationInfo> visible=new LinkedHashMap<>();
  try{
   for(ResolveInfo info:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
    if(info.activityInfo!=null)visible.put(info.activityInfo.packageName,info.activityInfo.applicationInfo);
   }
   StorageStatsManager stats=c.getSystemService(StorageStatsManager.class);
   for(ApplicationInfo app:visible.values()){
    LocalInventory.check(stop);long bytes=-1,cache=-1,external=-1;
    if(usage&&stats!=null)try{
     StorageStats s=stats.queryStatsForPackage(app.storageUuid,app.packageName,android.os.Process.myUserHandle());
     bytes=s.getAppBytes()+s.getDataBytes();cache=s.getCacheBytes();if(Build.VERSION.SDK_INT>=31)external=s.getExternalCacheBytes();
    }catch(Exception ignored){}
    apps.add(new App(app.packageName,pm.getApplicationLabel(app).toString(),bytes,cache,external,app.uid+":"+app.storageUuid));
   }
  }catch(CancellationException e){throw e;}catch(Exception e){}
  apps.sort((a,b)->a.name.compareToIgnoreCase(b.name));return apps;
 }
 static String volumeId(String id){int colon=id.indexOf(':');return colon<=0?"":id.substring(0,colon).toLowerCase(Locale.ROOT);}
 private UnifiedScan(){}
}
