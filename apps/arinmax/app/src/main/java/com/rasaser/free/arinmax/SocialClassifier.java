package com.rasaser.free.arinmax;
import java.util.*;
/** Folder-name hints only. Does not establish file ownership or app installation. */
final class SocialClassifier {
 enum Brand {
  WHATSAPP("WhatsApp"), WHATSAPP_BUSINESS("WhatsApp Business"), TELEGRAM("Telegram"),
  INSTAGRAM("Instagram"), FACEBOOK("Facebook"), MESSENGER("Messenger"),
  TIKTOK("TikTok"), SIGNAL("Signal"), VIBER("Viber"), SNAPCHAT("Snapchat");
  final String label; Brand(String label){this.label=label;}
 }
 enum Kind { IMAGE, VIDEO, AUDIO, DOCUMENT, OTHER }
 private static final Map<String,Brand> PACKAGES=new HashMap<>(), FOLDERS=new HashMap<>();
 static {
  PACKAGES.put("com.whatsapp",Brand.WHATSAPP);PACKAGES.put("com.whatsapp.w4b",Brand.WHATSAPP_BUSINESS);
  PACKAGES.put("org.telegram.messenger",Brand.TELEGRAM);PACKAGES.put("org.telegram.messenger.web",Brand.TELEGRAM);
  PACKAGES.put("com.instagram.android",Brand.INSTAGRAM);PACKAGES.put("com.facebook.katana",Brand.FACEBOOK);
  PACKAGES.put("com.facebook.orca",Brand.MESSENGER);PACKAGES.put("com.zhiliaoapp.musically",Brand.TIKTOK);
  PACKAGES.put("com.ss.android.ugc.trill",Brand.TIKTOK);PACKAGES.put("org.thoughtcrime.securesms",Brand.SIGNAL);
  PACKAGES.put("com.viber.voip",Brand.VIBER);PACKAGES.put("com.snapchat.android",Brand.SNAPCHAT);
  for(Brand b:Brand.values())FOLDERS.put(b.label.toLowerCase(Locale.ROOT),b);
  FOLDERS.put("viber media",Brand.VIBER);
 }
 static Brand brand(String relative){
  if(relative==null||relative.isEmpty())return null;
  String[] parts=relative.toLowerCase(Locale.ROOT).split("/");
  for(String p:parts)if(p.equals("..")||p.equals("."))return null;
  if(parts.length==0||parts[0].isEmpty())return null;
  if(parts[0].equals("android")){
   if(parts.length>=3&&parts[1].equals("media"))return PACKAGES.get(parts[2]);
   return null;
  }
  Brand direct=FOLDERS.get(parts[0]);if(direct!=null)return direct;
  if(parts.length>=2&&Arrays.asList("pictures","movies","music","download","downloads","documents","dcim","recordings").contains(parts[0]))return FOLDERS.get(parts[1]);
  return null;
 }
 static String documentFolder(String documentId){
  if(documentId==null)return "";
  int colon=documentId.indexOf(':');if(colon<=0)return "";
  String path=documentId.substring(colon+1);int slash=path.lastIndexOf('/');
  return slash<0?"":path.substring(0,slash+1);
 }
 static Kind kind(String mime,String name){
  String m=mime==null?"":mime.toLowerCase(Locale.ROOT),n=name==null?"":name.toLowerCase(Locale.ROOT);
  if(m.startsWith("image/"))return Kind.IMAGE;
  if(m.startsWith("video/"))return Kind.VIDEO;
  if(m.startsWith("audio/"))return Kind.AUDIO;
  if(m.equals("application/pdf")||m.startsWith("text/")||n.matches(".*\\.(pdf|docx?|xlsx?|pptx?|txt|csv|odt|ods|rtf)$"))return Kind.DOCUMENT;
  return Kind.OTHER;
 }
 private SocialClassifier(){}
}
