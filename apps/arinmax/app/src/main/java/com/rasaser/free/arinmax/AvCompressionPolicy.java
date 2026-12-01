package com.rasaser.free.arinmax;
final class AvCompressionPolicy {
 static final long MAX_DURATION_US=30L*60*1000000L,MAX_BYTES=2L*1024*1024*1024;
 static boolean durationMatches(long before,long after){
  return before>0&&after>0&&Math.abs(before-after)<=Math.max(500000L,before/100);
 }
 static int targetHeight(int w,int h,int edge){
  if(w<=0||h<=0||edge<2)throw new IllegalArgumentException();
  return Math.max(2,((int)Math.floor(Math.min(1.0,edge/(double)Math.max(w,h))*h))&~1);
 }
 static int[] videoRates(){return new int[]{4000000,2000000,900000};}
 static int[] audioRates(){return new int[]{128000,96000,64000};}
 private AvCompressionPolicy(){}
}
