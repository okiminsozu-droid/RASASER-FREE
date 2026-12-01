package com.rasaser.free.arinmax;
final class MaintenancePolicy {
 static final long DAY=86400000L;
 static final int HISTORY_LIMIT=30;
 static boolean validDays(int d){return d==0||d==1||d==7||d==30;}
 static boolean validThreshold(int p){return p==80||p==90||p==95;}
 static long interval(int d){if(!validDays(d)||d==0)throw new IllegalArgumentException();return d*DAY;}
 static int percent(long total,long free){
  if(total<=0||free<0||free>total)return -1;
  return (int)Math.floor(100.0*(total-free)/total);
 }
 private MaintenancePolicy(){}
}
