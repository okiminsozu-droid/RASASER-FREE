package com.rasaser.free.arinmax;
import java.util.Locale;
final class FilePolicy {
 static final long MAX_COPY=2L*1024*1024*1024, MAX_ZIP=512L*1024*1024;
 static final int MAX_ZIP_FILES=100;
 static boolean safeName(String n){
  if(n==null||n.isEmpty()||n.length()>120||!n.equals(n.trim())||n.equals(".")||n.equals("..")||n.endsWith(".")||n.endsWith(" "))return false;
  for(int i=0;i<n.length();i++){char c=n.charAt(i);if(Character.isISOControl(c)||"/\\:*?\"<>|".indexOf(c)>=0||Character.getType(c)==Character.FORMAT)return false;}
  return true;
 }
 static String archiveName(String name,int index){
  String cleaned=name==null?"file":name.replaceAll("[^\\p{L}\\p{N}._ -]","_");
  if(cleaned.length()>90)cleaned=cleaned.substring(0,90);
  if(!safeName(cleaned))cleaned="file";
  return String.format(Locale.ROOT,"%03d_%s",index,cleaned);
 }
 static String parentId(String id){
  int colon=id.indexOf(':');if(colon<=0||colon==id.length()-1)throw new IllegalArgumentException();
  int slash=id.lastIndexOf('/');
  return slash>colon?id.substring(0,slash):id.substring(0,colon+1);
 }
 static boolean sameVolume(String a,String b){
  int x=a.indexOf(':'),y=b.indexOf(':');return x>0&&y>0&&a.substring(0,x).equals(b.substring(0,y));
 }
 private FilePolicy(){}
}
