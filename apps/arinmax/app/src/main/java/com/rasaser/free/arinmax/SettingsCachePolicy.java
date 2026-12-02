package com.rasaser.free.arinmax;
import java.util.*;
/** Closed set of labels. Never substring-match a destructive action. */
final class SettingsCachePolicy {
 static final String SETTINGS="com.android.settings";
 private static final Set<String> CLEAR=new HashSet<>(Arrays.asList("clear cache","önbelleği temizle","önbelleği sil","cache leeren","cache löschen","borrar caché","limpiar caché","مسح ذاكرة التخزين المؤقت","محو ذاكرة التخزين المؤقت","キャッシュを削除","キャッシュを消去","キャッシュをクリア"));
 private static final Set<String> STORAGE=new HashSet<>(Arrays.asList("storage","storage & cache","storage and cache","depolama","depolama alanı","depolama ve önbellek","speicher","speicher und cache","speicher & cache","almacenamiento","almacenamiento y caché","التخزين","التخزين وذاكرة التخزين المؤقت","ストレージ","ストレージとキャッシュ"));
 static String norm(CharSequence s){return s==null?"":s.toString().trim().replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);}
 static boolean clear(CharSequence label,String id,boolean button,boolean clickable,boolean enabled){
  if(!button||!clickable||!enabled||!CLEAR.contains(norm(label)))return false;
  return id!=null&&(id.equals(SETTINGS+":id/button2")||id.equals(SETTINGS+":id/clear_cache_button")||id.equals(SETTINGS+":id/clear_cache")||id.equals(SETTINGS+":id/btn_clear_cache"));
 }
 static boolean storage(CharSequence label,String id){
  return STORAGE.contains(norm(label))&&("android:id/title".equals(id)||(SETTINGS+":id/title").equals(id)||(SETTINGS+":id/storage_settings").equals(id));
 }
 static boolean header(CharSequence label,String id,String expected){
  return expected!=null&&!expected.isEmpty()&&expected.equals(label==null?"":label.toString().trim())&&((SETTINGS+":id/entity_header_title").equals(id)||(SETTINGS+":id/app_name").equals(id)||(SETTINGS+":id/app_name_text").equals(id));
 }
 private SettingsCachePolicy(){}
}
