package com.rasaser.free.arinmax;

/** Conservative review hints, not a judgement of photographic quality. */
final class PhotoMetrics {
 static final int N=64;
 final long horizontal,vertical;
 final double mean,lapVariance,red,green,blue,aspect;
 final boolean dark,bright,soft,lowContrast;
 PhotoMetrics(long h,long v,double m,double l,double r,double g,double b,double a,boolean d,boolean e,boolean s,boolean flat){
  horizontal=h;vertical=v;mean=m;lapVariance=l;red=r;green=g;blue=b;aspect=a;dark=d;bright=e;soft=s;lowContrast=flat;
 }
 static PhotoMetrics analyze(int[] pixels,double aspect){
  if(pixels.length!=N*N||!Double.isFinite(aspect)||aspect<=0)throw new IllegalArgumentException();
  double[] y=new double[pixels.length];double sum=0,sum2=0,r=0,g=0,b=0;int shadows=0,highlights=0;
  for(int i=0;i<pixels.length;i++){
   int p=pixels[i],a=p>>>24;
   // Composite transparent pixels over neutral gray for repeatable analysis.
   double rr=(((p>>>16)&255)*a+128*(255-a))/255.0,gg=(((p>>>8)&255)*a+128*(255-a))/255.0,bb=((p&255)*a+128*(255-a))/255.0;
   r+=rr;g+=gg;b+=bb;double l=.2126*rr+.7152*gg+.0722*bb;
   y[i]=l;sum+=l;sum2+=l*l;if(l<32)shadows++;if(l>235)highlights++;
  }
  int count=y.length;double mean=sum/count,contrast=Math.max(0,sum2/count-mean*mean);
  double lap=0,lap2=0;int n=0;
  for(int row=1;row<N-1;row++)for(int col=1;col<N-1;col++){
   int i=row*N+col;double v=4*y[i]-y[i-1]-y[i+1]-y[i-N]-y[i+N];lap+=v;lap2+=v*v;n++;
  }
  double variance=Math.max(0,lap2/n-(lap/n)*(lap/n));
  long h=0,v=0;
  // Average 7x7 cell samples, compare neighboring cells in each direction.
  double[][] cells=new double[9][9];
  for(int row=0;row<9;row++)for(int col=0;col<9;col++){
   double total=0;int samples=0;
   for(int yy=row*N/9;yy<(row+1)*N/9;yy++)for(int xx=col*N/9;xx<(col+1)*N/9;xx++){total+=y[yy*N+xx];samples++;}
   cells[row][col]=total/samples;
  }
  for(int row=0;row<8;row++)for(int col=0;col<8;col++){
   int bit=row*8+col;if(cells[row][col]>cells[row][col+1])h|=1L<<bit;if(cells[row][col]>cells[row+1][col])v|=1L<<bit;
  }
  boolean flat=contrast<100;
  return new PhotoMetrics(h,v,mean,variance,r/count,g/count,b/count,aspect,mean<55&&shadows>count*.50,mean>210&&highlights>count*.50,!flat&&variance<55,flat);
 }
 boolean resembles(PhotoMetrics other){
  if(lowContrast||other.lowContrast)return false;
  if(Math.abs(Math.log(aspect/other.aspect))>.12)return false;
  if(Math.abs(mean-other.mean)>22||Math.abs(red-other.red)>25||Math.abs(green-other.green)>25||Math.abs(blue-other.blue)>25)return false;
  return Long.bitCount(horizontal^other.horizontal)+Long.bitCount(vertical^other.vertical)<=12;
 }
}
