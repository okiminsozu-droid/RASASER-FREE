package com.rasaser.free.arinmax;
import org.junit.Test;
import static org.junit.Assert.*;
public class SettingsCachePolicyTest {
 @Test public void onlyExplicitCacheButton(){
  assertTrue(SettingsCachePolicy.clear("Önbelleği temizle","com.android.settings:id/button2",true,true,true));
  assertTrue(SettingsCachePolicy.clear("Clear cache","com.android.settings:id/clear_cache_button",true,true,true));
  for(String s:new String[]{"Clear data","Clear storage","Verileri sil","Tüm verileri temizle","OK","Clear cache and data","Daten löschen","Borrar datos"})assertFalse(SettingsCachePolicy.clear(s,"com.android.settings:id/button2",true,true,true));
  assertFalse(SettingsCachePolicy.clear("Clear cache","com.android.settings:id/button1",true,true,true));
  assertFalse(SettingsCachePolicy.clear("Clear cache","other:id/button2",true,true,true));
  assertFalse(SettingsCachePolicy.clear("Clear cache","com.android.settings:id/button2",true,true,false));
 }
 @Test public void storageAndHeader(){
  assertTrue(SettingsCachePolicy.storage("Storage & cache","android:id/title"));
  assertFalse(SettingsCachePolicy.storage("Clear storage","android:id/title"));
  assertTrue(SettingsCachePolicy.header("Example","com.android.settings:id/entity_header_title","Example"));
  assertFalse(SettingsCachePolicy.header("Other","com.android.settings:id/entity_header_title","Example"));
 }
}