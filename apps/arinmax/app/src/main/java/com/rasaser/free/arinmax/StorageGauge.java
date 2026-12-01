package com.rasaser.free.arinmax;
import android.content.Context;
import android.graphics.*;
import android.view.View;
/** Decorative gauge. Real accessible percentage is separately displayed as text. */
final class StorageGauge extends View {
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final int used;
 StorageGauge(Context context,int value){super(context);used=value;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
 @Override protected void onDraw(Canvas canvas){
  super.onDraw(canvas);
  float d=Math.min(getWidth(),getHeight()),stroke=Math.max(2,d*.085f),r=(d-stroke)/2f-stroke*.35f;
  if(r<=0)return;
  float x=getWidth()/2f,y=getHeight()/2f;
  RectF rect=new RectF(x-r,y-r,x+r,y+r);
  paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(stroke);paint.setStrokeCap(Paint.Cap.ROUND);paint.setColor(0xff245043);
  canvas.drawCircle(x,y,r,paint);
  if(used>=0){paint.setColor(used>=90?0xffffc47d:0xff34d399);canvas.drawArc(rect,-90,Math.min(100,used)*3.6f,false,paint);}
  paint.setStyle(Paint.Style.FILL);paint.setColor(0xffe7f5ee);paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(d*.23f);
  String label=used<0?"—":used+"%";canvas.drawText(label,x,y-(paint.ascent()+paint.descent())/2,paint);
 }
}
