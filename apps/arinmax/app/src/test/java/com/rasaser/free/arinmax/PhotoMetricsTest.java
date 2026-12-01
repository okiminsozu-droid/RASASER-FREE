package com.rasaser.free.arinmax;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;
public class PhotoMetricsTest {
 private int[] solid(int c){int[] p=new int[4096];Arrays.fill(p,c);return p;}
 @Test public void exposure(){assertTrue(PhotoMetrics.analyze(solid(0xff101010),1).dark);assertTrue(PhotoMetrics.analyze(solid(0xfffafafa),1).bright);assertFalse(PhotoMetrics.analyze(solid(0xff808080),1).dark);}
 @Test public void noFlatMatch(){PhotoMetrics a=PhotoMetrics.analyze(solid(0xff202020),1);assertFalse(a.resembles(a));}
 @Test public void matchingAndAspect(){
  int[] p=new int[4096];for(int y=0;y<64;y++)for(int x=0;x<64;x++){int q=x*4;p[y*64+x]=0xff000000|(q<<16)|(q<<8)|q;}
  PhotoMetrics a=PhotoMetrics.analyze(p,1);assertTrue(a.resembles(PhotoMetrics.analyze(p,1)));assertFalse(a.resembles(PhotoMetrics.analyze(p,2)));assertTrue(a.soft);
  for(int i=0;i<p.length;i++)p[i]=((i+(i/64))%2==0)?0xff000000:0xffffffff;
  assertFalse(PhotoMetrics.analyze(p,1).soft);
 }
}
