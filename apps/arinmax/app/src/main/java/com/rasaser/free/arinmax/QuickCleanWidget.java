package com.rasaser.free.arinmax;
import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
public final class QuickCleanWidget extends AppWidgetProvider {
 static final String ACTION="com.rasaser.free.arinmax.QUICK_CLEAN";
 @Override public void onUpdate(Context c,AppWidgetManager manager,int[] ids){
  Context localized=Maintenance.localized(c);
  for(int id:ids){
   RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.quick_clean_widget);
   v.setTextViewText(R.id.widget_title,localized.getString(R.string.widget_quick_clean));
   Intent launch=new Intent(c,MainActivity.class).setAction(ACTION).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
   v.setOnClickPendingIntent(R.id.widget_root,PendingIntent.getActivity(c,id,launch,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
   manager.updateAppWidget(id,v);
  }
 }
 static void refresh(Context c){AppWidgetManager manager=AppWidgetManager.getInstance(c);new QuickCleanWidget().onUpdate(c,manager,manager.getAppWidgetIds(new ComponentName(c,QuickCleanWidget.class)));}
}
