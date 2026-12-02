package com.rasaser.free.arinmax;
import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.accessibility.*;
import java.util.*;

/** User-started, foreground Settings-only session; no data collection or arbitrary clicks. */
public final class SettingsCacheService extends AccessibilityService {
 static final int MAX_APPS=80;
 private static SettingsCacheService instance;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final ArrayDeque<UnifiedScan.App> queue=new ArrayDeque<>();
 private UnifiedScan.App target;
 private Runnable completed;
 private long sessionEnd,opened,stepAt;
 private int stage,attempts;
 private boolean sawSettings;
 static boolean ready(){return instance!=null;}
 static boolean start(List<UnifiedScan.App> apps,Runnable done){
  SettingsCacheService s=instance;
  if(s==null||s.completed!=null||apps.isEmpty())return false;
  s.queue.clear();for(UnifiedScan.App a:apps){if(s.queue.size()>=MAX_APPS)break;s.queue.add(a);}
  s.completed=done;s.sessionEnd=SystemClock.elapsedRealtime()+240000L;s.next();return true;
 }
 static void cancel(){if(instance!=null)instance.finish(false);}
 @Override protected void onServiceConnected(){super.onServiceConnected();instance=this;}
 @Override public void onAccessibilityEvent(AccessibilityEvent e){}
 @Override public void onInterrupt(){finish(false);}
 @Override public void onDestroy(){finish(false);if(instance==this)instance=null;super.onDestroy();}
 private final Runnable tick=this::step;
 private void schedule(){handler.removeCallbacks(tick);if(completed!=null)handler.postDelayed(tick,450);}
 private void next(){
  if(completed==null)return;
  if(SystemClock.elapsedRealtime()>=sessionEnd||!PremiumAccess.allowed(this)){finish(true);return;}
  target=queue.poll();if(target==null){finish(true);return;}
  stage=0;attempts=0;sawSettings=false;opened=stepAt=SystemClock.elapsedRealtime();
  try{
   Intent intent=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+target.pkg)).setPackage(SettingsCachePolicy.SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   ResolveInfo r=getPackageManager().resolveActivity(intent,0);
   if(r==null||r.activityInfo==null||!SettingsCachePolicy.SETTINGS.equals(r.activityInfo.packageName)||(r.activityInfo.applicationInfo.flags&ApplicationInfo.FLAG_SYSTEM)==0){finish(false);return;}
   startActivity(intent);schedule();
  }catch(Exception e){finish(false);}
 }
 private void finish(boolean returnHome){
  handler.removeCallbacks(tick);queue.clear();target=null;
  Runnable callback=completed;completed=null;if(callback==null)return;
  if(returnHome)try{startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));}catch(Exception ignored){}
  callback.run();
 }
 private void step(){
  if(completed==null||target==null)return;
  long now=SystemClock.elapsedRealtime();
  if(now>=sessionEnd||!PremiumAccess.allowed(this)){finish(true);return;}
  AccessibilityNodeInfo root=getRootInActiveWindow();
  if(root==null){if(now-opened>9000)finish(false);else schedule();return;}
  ArrayList<AccessibilityNodeInfo> nodes=new ArrayList<>();
  try{
   if(!SettingsCachePolicy.SETTINGS.contentEquals(root.getPackageName()==null?"":root.getPackageName())){
    if(sawSettings||now-opened>4000){finish(false);return;}schedule();return;
   }
   sawSettings=true;nodes.add(root);
   for(int i=0;i<nodes.size()&&nodes.size()<1000;i++){AccessibilityNodeInfo n=nodes.get(i);for(int j=0;j<n.getChildCount()&&nodes.size()<1000;j++){AccessibilityNodeInfo child=n.getChild(j);if(child!=null)nodes.add(child);}}
   boolean identity=false;ArrayList<AccessibilityNodeInfo> clear=new ArrayList<>(),storage=new ArrayList<>();
   for(AccessibilityNodeInfo n:nodes){
    if(!SettingsCachePolicy.SETTINGS.contentEquals(n.getPackageName()==null?"":n.getPackageName())||!n.isVisibleToUser())continue;
    String id=n.getViewIdResourceName();
    if(SettingsCachePolicy.header(n.getText(),id,target.name))identity=true;
    if(SettingsCachePolicy.clear(n.getText(),id,"android.widget.Button".contentEquals(n.getClassName()==null?"":n.getClassName()),n.isClickable(),n.isEnabled()))clear.add(n);
    if(SettingsCachePolicy.storage(n.getText(),id)&&n.isEnabled())storage.add(n);
   }
   if(!identity){if(now-opened>9000)finish(false);else schedule();return;}
   if(stage==2){if(now-stepAt>=1400){next();return;}schedule();return;}
   if(clear.size()==1){
    if(clear.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK)){stage=2;stepAt=now;schedule();return;}
   }else if(clear.size()>1){finish(false);return;}
   else if(stage==0&&storage.size()==1){
    AccessibilityNodeInfo candidate=storage.get(0);AccessibilityNodeInfo parent=null;
    try{
     if(!candidate.isClickable()){parent=candidate.getParent();candidate=parent;}
     if(candidate!=null&&candidate.isClickable()&&candidate.isEnabled()&&SettingsCachePolicy.SETTINGS.contentEquals(candidate.getPackageName()==null?"":candidate.getPackageName())&&candidate.performAction(AccessibilityNodeInfo.ACTION_CLICK)){stage=1;stepAt=now;schedule();return;}
    }finally{if(parent!=null)parent.recycle();}
   }
   if(++attempts>=18||now-opened>12000){finish(false);return;}
   schedule();
  }finally{if(nodes.isEmpty())root.recycle();else for(AccessibilityNodeInfo n:nodes)n.recycle();}
 }
}
