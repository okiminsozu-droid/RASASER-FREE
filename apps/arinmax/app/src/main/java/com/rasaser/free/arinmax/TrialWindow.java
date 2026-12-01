package com.rasaser.free.arinmax;
final class TrialWindow {
 static final long DAY=86400000L, DURATION=15L*DAY;
 static int daysLeft(long start,long now){
  if(start<=0||now<start)return 0;
  long elapsed=now-start;
  return elapsed>=DURATION?0:(int)((DURATION-elapsed+DAY-1)/DAY);
 }
 private TrialWindow(){}
}
