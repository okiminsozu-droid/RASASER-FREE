package com.rasaser.free.arinmax;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import java.io.InputStream;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

final class LocalInventory {
    static final int LIMIT=50000;
    static final String LOCAL_DOCUMENTS="com.android.externalstorage.documents";
    static class Item {
        final Uri uri; final String name, mime; final long bytes;
        Item(Uri u,String n,String m,long b){uri=u;name=n==null?"":n;mime=m==null?"":m;bytes=b;}
    }
    static class Result {
        final ArrayList<Item> items=new ArrayList<>();
        final ArrayList<List<Item>> duplicates=new ArrayList<>();
        final ArrayList<String> emptyFolders=new ArrayList<>();
        int skipped;boolean truncated;
        long bytes(){long sum=0;for(Item x:items)if(x.bytes>0&&Long.MAX_VALUE-sum>=x.bytes)sum+=x.bytes;return sum;}
    }
    static void check(BooleanSupplier stop){if(stop.getAsBoolean())throw new CancellationException();}
    static Result media(Context c,BooleanSupplier stop){return media(c,stop,false);}
    static Result media(Context c,BooleanSupplier stop,boolean imagesOnly){
        Result r=new Result();
        Set<String> volumes=Build.VERSION.SDK_INT>=29?MediaStore.getExternalVolumeNames(c):Collections.singleton("external");
        for(String volume:volumes){
            Uri[] collections=imagesOnly?new Uri[]{MediaStore.Images.Media.getContentUri(volume)}:new Uri[]{MediaStore.Images.Media.getContentUri(volume),MediaStore.Video.Media.getContentUri(volume),MediaStore.Audio.Media.getContentUri(volume)};
            for(Uri collection:collections){
                check(stop);
                if(r.items.size()>=LIMIT){r.truncated=true;return r;}
                String[] projection={"_id","_display_name","mime_type","_size"};
                try(Cursor q=c.getContentResolver().query(collection,projection,null,null,null)){
                    if(q==null){r.skipped++;continue;}
                    while(q.moveToNext()){
                        check(stop);
                        if(r.items.size()>=LIMIT){r.truncated=true;return r;}
                        r.items.add(new Item(ContentUris.withAppendedId(collection,q.getLong(0)),q.getString(1),q.getString(2),q.isNull(3)?-1:q.getLong(3)));
                    }
                }catch(CancellationException e){throw e;}catch(Exception e){r.skipped++;}
            }
        }
        return r;
    }
    static Result folder(Context c,Uri tree,BooleanSupplier stop){
        if(!LOCAL_DOCUMENTS.equals(tree.getAuthority())||!DocumentsContract.isTreeUri(tree))throw new IllegalArgumentException("Local folder only");
        Result r=new Result();
        ArrayDeque<String> pending=new ArrayDeque<>();HashSet<String> visited=new HashSet<>();
        pending.add(DocumentsContract.getTreeDocumentId(tree));
        String[] p={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE,DocumentsContract.Document.COLUMN_SIZE};
        while(!pending.isEmpty()){
            check(stop);String id=pending.removeFirst();if(!visited.add(id))continue;
            if(visited.size()>LIMIT){r.truncated=true;break;}
            Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);
            try(Cursor q=c.getContentResolver().query(children,p,null,null,null)){
                if(q==null){r.skipped++;continue;}
                if(q.getCount()==0&&!id.equals(DocumentsContract.getTreeDocumentId(tree)))r.emptyFolders.add(id);
                while(q.moveToNext()){
                    check(stop);
                    if(r.items.size()>=LIMIT||pending.size()>=LIMIT){r.truncated=true;return r;}
                    String child=q.getString(0),mime=q.getString(2);
                    if(child==null){r.skipped++;continue;}
                    if(DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)){pending.add(child);continue;}
                    r.items.add(new Item(DocumentsContract.buildDocumentUriUsingTree(tree,child),q.getString(1),mime,q.isNull(3)?-1:q.getLong(3)));
                }
            }catch(CancellationException e){throw e;}catch(Exception e){r.skipped++;}
        }
        return r;
    }
    static void duplicates(Context c,Result r,BooleanSupplier stop){
        Map<Long,List<Item>> bySize=new HashMap<>();
        for(Item i:r.items)if(i.bytes>0)bySize.computeIfAbsent(i.bytes,k->new ArrayList<>()).add(i);
        for(List<Item> same:bySize.values()){
            if(same.size()<2)continue;Map<String,List<Item>> hashes=new HashMap<>();
            for(Item i:same){
                check(stop);
                try(InputStream in=c.getContentResolver().openInputStream(i.uri)){
                    if(in==null){r.skipped++;continue;}
                    String hash=Hashing.sha256(in,stop);hashes.computeIfAbsent(hash,k->new ArrayList<>()).add(i);
                }catch(CancellationException e){throw e;}catch(Exception e){r.skipped++;}
            }
            for(List<Item> group:hashes.values())if(group.size()>1)r.duplicates.add(group);
        }
    }
    private LocalInventory(){}
}
