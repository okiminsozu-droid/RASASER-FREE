package com.rasaser.free.arinmax;
import java.util.Locale;
/** Names provide review hints, never permission to delete. */
final class CleanClassifier {
 enum Kind { TEMPORARY, LOG, APK, LARGE, OTHER }
 static Kind classify(String name,long bytes){
  String n=name==null?"":name.toLowerCase(Locale.ROOT);
  if(n.endsWith(".tmp")||n.endsWith(".temp")||n.endsWith(".part")||n.endsWith(".crdownload")||n.endsWith(".download"))return Kind.TEMPORARY;
  if(n.endsWith(".log"))return Kind.LOG;
  if(n.endsWith(".apk"))return Kind.APK;
  if(bytes>=100L*1024*1024)return Kind.LARGE;
  return Kind.OTHER;
 }
 private CleanClassifier(){}
}
