package com.rasaser.free.arinmax;
final class CompressionOptions {
 static int[] fit(int w,int h,int limit){
  if(w<=0||h<=0||limit<=0||limit>3072)throw new IllegalArgumentException();
  double scale=Math.min(1.0,limit/(double)Math.max(w,h));
  return new int[]{Math.max(1,(int)Math.round(w*scale)),Math.max(1,(int)Math.round(h*scale))};
 }
 static int savingPercent(long before,long after){
  if(before<=0||after<=0||after>=before)return 0;
  return (int)Math.floor(100.0*(before-after)/before);
 }
 static boolean supported(String mime){return "image/jpeg".equals(mime)||"image/png".equals(mime)||"image/webp".equals(mime);}
 private CompressionOptions(){}
}
