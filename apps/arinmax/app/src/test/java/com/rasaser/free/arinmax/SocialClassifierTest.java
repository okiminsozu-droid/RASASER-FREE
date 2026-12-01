package com.rasaser.free.arinmax;
import org.junit.Test;
import static org.junit.Assert.*;
public class SocialClassifierTest {
 @Test public void recognizedFolders(){
  assertEquals(SocialClassifier.Brand.WHATSAPP,SocialClassifier.brand("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/"));
  assertEquals(SocialClassifier.Brand.WHATSAPP_BUSINESS,SocialClassifier.brand("Android/media/com.whatsapp.w4b/WhatsApp Business/Media/"));
  assertEquals(SocialClassifier.Brand.TELEGRAM,SocialClassifier.brand("Telegram/Telegram Video/"));
  assertEquals(SocialClassifier.Brand.INSTAGRAM,SocialClassifier.brand("Pictures/Instagram/"));
 }
 @Test public void noFalsePrefix(){
  assertNull(SocialClassifier.brand("Android/data/com.whatsapp/"));
  assertNull(SocialClassifier.brand("Android/media/com.whatsapp.fake/"));
  assertNull(SocialClassifier.brand("Pictures/InstagramBackup/"));
  assertNull(SocialClassifier.brand("Unknown/Telegram/"));
  assertNull(SocialClassifier.brand("WhatsApp/../private/"));
  assertNull(SocialClassifier.brand(null));
 }
 @Test public void localDocuments(){
  assertEquals("Android/media/org.telegram.messenger/Telegram/",SocialClassifier.documentFolder("primary:Android/media/org.telegram.messenger/Telegram/example.pdf"));
  assertEquals("",SocialClassifier.documentFolder("primary:sample.pdf"));
  assertEquals(SocialClassifier.Kind.DOCUMENT,SocialClassifier.kind("application/octet-stream","a.PDF"));
  assertEquals(SocialClassifier.Kind.IMAGE,SocialClassifier.kind("image/jpeg","a.jpg"));
  assertEquals(SocialClassifier.Kind.OTHER,SocialClassifier.kind(null,"a.zip"));
 }
}
