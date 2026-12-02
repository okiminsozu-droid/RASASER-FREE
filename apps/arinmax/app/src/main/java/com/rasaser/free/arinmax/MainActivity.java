package com.rasaser.free.arinmax;

import android.Manifest;
import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.format.Formatter;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private static final String[] LANGS={"tr","en","de","es","ar","ja"};
    private static final String[] NAMES={"Türkçe","English","Deutsch","Español","العربية","日本語"};
    private static final String[] FLAGS={"🇹🇷","🇬🇧","🇩🇪","🇪🇸","🇸🇦","🇯🇵"};
    private List<UnifiedScan.App> beforeCache=Collections.emptyList();private boolean cacheBusy=false;
    private long localRemoved;private boolean localPartial;private int cacheStatus;
    private boolean permissionPending,trimPermissionPending,accessBusy;
    private final rikka.shizuku.Shizuku.OnRequestPermissionResultListener cachePermission=(request,grant)->{
        if(request!=ShizukuCache.REQUEST)return;
        runOnUiThread(()->{if(!permissionPending||isDestroyed()||isFinishing())return;permissionPending=false;
            cacheBusy=false;boolean trim=trimPermissionPending;trimPermissionPending=false;
            if(trim){if(grant==PackageManager.PERMISSION_GRANTED)beginDeepTrim();else toast(R.string.deep_trim_permission);}else beginCacheClean(grant==PackageManager.PERMISSION_GRANTED);});
    };
    private static final int BG=0xff071914, PANEL=0xff102b24, GREEN=0xff34d399, TEXT=0xffe7f5ee, MUTED=0xffa8c7bd;
    private LinearLayout body; private boolean setup,requesting;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Future<?> job; private volatile int generation=0;
    private boolean scanAfterFolder=false;
    private int setupStep=-1;private volatile int screenSerial=0;
    private UnifiedScan.Result unified;
    private boolean phoneSource=true,usbSource=false,sdSource=false,cacheOnly=false;
    private String usbId="",sdId="";
    private Runnable backRoute;
    private LinearLayout resultGridRow;private int resultGridCount;
    private final LinkedHashMap<String,UnifiedScan.App> selectedApps=new LinkedHashMap<>();
    private final LinkedHashMap<Uri,UnifiedScan.Row> selectedRows=new LinkedHashMap<>();
    private List<UnifiedScan.Row> bulkQueue;
    private int bulkMode,bulkOffset,bulkApproved,bulkSkipped,bulkCurrent,bulkDocDone;
    private final LinkedHashMap<String,DocumentTrash.Record> selectedDocs=new LinkedHashMap<>();
    private boolean bulkPending=false;
    private final ExecutorService thumbs=Executors.newSingleThreadExecutor();
    private boolean maintenanceScreen=false;
    private Uri fileTree;private boolean fileWritable;
    private LocalInventory.Result fileInventory;
    private final LinkedHashMap<Uri,LocalInventory.Item> archiveSelection=new LinkedHashMap<>();
    private List<LocalInventory.Item> pendingFiles;private int pendingFileOp;
    private boolean atHome=false,trashPending=false,restorePending=false,trashLaunched=false;
    private boolean premiumDialogOpen=false,activating=false,advancedScreen=false;
    private final Handler premiumHandler=new Handler(Looper.getMainLooper());
    private final Runnable premiumTick=new Runnable(){public void run(){Maintenance.stopIfExpired(MainActivity.this);if(advancedScreen&&!PremiumAccess.allowed(MainActivity.this)){cancelJob();home();toast(R.string.trial_expired);}premiumHandler.postDelayed(this,60000L);}};
    private android.content.SharedPreferences prefs(){return getSharedPreferences("local_setup",MODE_PRIVATE);}
    @Override protected void attachBaseContext(Context base){
        if(Build.VERSION.SDK_INT<33){
            String lang=base.getSharedPreferences("local_setup",MODE_PRIVATE).getString("language","");
            if(!lang.isEmpty()){
                Configuration cfg=new Configuration(base.getResources().getConfiguration());
                cfg.setLocale(Locale.forLanguageTag(lang));base=base.createConfigurationContext(cfg);
            }
        }
        super.attachBaseContext(base);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        rikka.shizuku.Shizuku.addRequestPermissionResultListener(cachePermission);
        PremiumAccess.days(this);
        phoneSource=prefs().getBoolean("source_phone",true);usbSource=prefs().getBoolean("source_usb",false);sdSource=prefs().getBoolean("source_sd",false);usbId=prefs().getString("usb_id","");sdId=prefs().getString("sd_id","");
        Object retained=getLastNonConfigurationInstance();if(retained instanceof UnifiedScan.Result)unified=(UnifiedScan.Result)retained;
        if(state!=null){trashPending=state.getBoolean("trashPending");trashLaunched=trashPending;restorePending=state.getBoolean("restorePending");}
        setup=state!=null?state.getBoolean("setup"):!prefs().getBoolean("setup_done",false);
        if(setup)showSetup();else home();
        QuickCleanWidget.refresh(this);if(state==null)handleWidget(getIntent());
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);handleWidget(intent);}
    private void handleWidget(Intent intent){
        if(intent==null||!QuickCleanWidget.ACTION.equals(intent.getAction()))return;
        intent.setAction(null);if(setup){showSetup();return;}
        if(cacheBusy||bulkPending||bulkQueue!=null||trashPending||activating){toast(R.string.bulk_busy);return;}
        if(job!=null&&!job.isDone()){toast(R.string.bulk_busy);return;}
        quickClean();
    }
    private void pinQuickWidget(){
        android.appwidget.AppWidgetManager manager=android.appwidget.AppWidgetManager.getInstance(this);
        if(manager.isRequestPinAppWidgetSupported()){
            if(!manager.requestPinAppWidget(new ComponentName(this,QuickCleanWidget.class),null,null))toast(R.string.widget_manual);
        }else toast(R.string.widget_manual);
    }
    @Override protected void onSaveInstanceState(Bundle out){out.putBoolean("setup",setup);out.putBoolean("trashPending",trashLaunched);out.putBoolean("restorePending",restorePending);super.onSaveInstanceState(out);}
    @Override protected void onResume(){super.onResume();Maintenance.stopIfExpired(this);if(setup&&!requesting)showSetup();if(advancedScreen&&!PremiumAccess.allowed(this)){cancelJob();home();}premiumHandler.removeCallbacks(premiumTick);premiumHandler.postDelayed(premiumTick,60000L);}
    @Override protected void onPause(){premiumHandler.removeCallbacks(premiumTick);super.onPause();}
    @Override protected void onDestroy(){if(accessBusy)SettingsCacheService.cancel();rikka.shizuku.Shizuku.removeRequestPermissionResultListener(cachePermission);premiumHandler.removeCallbacks(premiumTick);cancelJob();worker.shutdownNow();thumbs.shutdownNow();super.onDestroy();}
    @Override public Object onRetainNonConfigurationInstance(){return unified;}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable rounded(int c){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(22));return d;}
    private GradientDrawable raised(boolean accent){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,accent?new int[]{0xff237d60,0xff104c3a}:new int[]{0xff23453d,0xff102b24,0xff0b201b});d.setCornerRadius(dp(22));d.setStroke(dp(1),accent?0xff48b28b:0xff35574d);return d;}
    private TextView text(String s,int sp,int color){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);t.setPadding(0,dp(5),0,dp(5));return t;
    }
    private void label(int res){body.addView(text(getString(res),14,MUTED));}
    private Button button(String s,Runnable action){
        Button v=new Button(this);v.setText(s);v.setAllCaps(false);v.setTextColor(TEXT);v.setTextSize(15);
        v.setMinHeight(dp(52));v.setPadding(dp(12),dp(6),dp(12),dp(6));v.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff),raised(false),null));v.setElevation(dp(3));v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        v.setOnClickListener(w->action.run());return v;
    }
    private void action(int res,Runnable f){
        Button v=button(getString(res),f);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(8);body.addView(v,p);
    }
    private void screen(){
        screenSerial++;backRoute=null;
        maintenanceScreen=false;
        atHome=false;
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(18),dp(14),dp(18),dp(18));body.setLayoutDirection(getResources().getConfiguration().getLayoutDirection());
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));setContentView(scroll);
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30){android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(i.left,i.top,i.right,i.bottom);}
            else v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });scroll.requestApplyInsets();
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark=new ImageView(this);mark.setImageResource(R.drawable.arinmax_wordmark);mark.setScaleType(ImageView.ScaleType.FIT_START);mark.setContentDescription("ARINMAX");header.addView(mark,new LinearLayout.LayoutParams(0,dp(66),1));
        String code=getResources().getConfiguration().getLocales().get(0).getLanguage();int flagIndex=Arrays.asList(LANGS).indexOf(code);if(flagIndex<0)flagIndex=1;
        Button lang=button(FLAGS[flagIndex]+" "+code.toUpperCase(Locale.ROOT)+" ▾",this::chooseLanguage);lang.setContentDescription(getString(R.string.language));header.addView(lang,new LinearLayout.LayoutParams(-2,-2));body.addView(header);
    }
    private void footer(){TextView t=text("RaSaSeR APPS & TECHNOLOGY",12,MUTED);t.setGravity(Gravity.CENTER);body.addView(t);}
    private void chooseLanguage(){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(12),dp(6),dp(12),dp(10));panel.setBackgroundColor(BG);
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.language).setView(scroll).setNegativeButton(R.string.cancel,null).create();
        String current=getResources().getConfiguration().getLocales().get(0).getLanguage();
        for(int i=0;i<LANGS.length;i++){
            final int index=i;
            Button choice=button(FLAGS[i]+"   "+NAMES[i]+(LANGS[i].equals(current)?"  ✓":""),()->{
                dialog.dismiss();if(LANGS[index].equals(current))return;
                cancelJob();prefs().edit().putString("language",LANGS[index]).apply();
                if(Build.VERSION.SDK_INT>=33)getSystemService(LocaleManager.class).setApplicationLocales(LocaleList.forLanguageTags(LANGS[index]));else recreate();
            });
            choice.setTextSize(19);choice.setMinHeight(dp(62));choice.setBackground(raised(LANGS[i].equals(current)));
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(dp(4),dp(4),dp(4),dp(6));panel.addView(choice,p);
        }
        dialog.show();
    }

    private boolean has(String p){return checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED;}
    private boolean fullMedia(){return Build.VERSION.SDK_INT>=33?has(Manifest.permission.READ_MEDIA_IMAGES)&&has(Manifest.permission.READ_MEDIA_VIDEO)&&has(Manifest.permission.READ_MEDIA_AUDIO):has(Manifest.permission.READ_EXTERNAL_STORAGE);}
    private boolean anyMedia(){
        if(Build.VERSION.SDK_INT<33)return has(Manifest.permission.READ_EXTERNAL_STORAGE);
        return has(Manifest.permission.READ_MEDIA_IMAGES)||has(Manifest.permission.READ_MEDIA_VIDEO)||has(Manifest.permission.READ_MEDIA_AUDIO)||(Build.VERSION.SDK_INT>=34&&has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED));
    }
    private boolean usageAllowed(){
        AppOpsManager a=getSystemService(AppOpsManager.class);
        return a!=null&&a.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),getPackageName())==AppOpsManager.MODE_ALLOWED;
    }
    private Uri folderUri(){
        String value=prefs().getString("folder","");
        if(value.isEmpty())return null;Uri u=Uri.parse(value);
        for(UriPermission p:getContentResolver().getPersistedUriPermissions())if(p.isReadPermission()&&p.getUri().equals(u)&&LocalInventory.LOCAL_DOCUMENTS.equals(u.getAuthority()))return u;
        return null;
    }
    private List<Uri> scanTrees(){
        List<Uri> trees=new ArrayList<>();for(UriPermission grant:getContentResolver().getPersistedUriPermissions())if(grant.isReadPermission()&&LocalInventory.LOCAL_DOCUMENTS.equals(grant.getUri().getAuthority())&&android.provider.DocumentsContract.isTreeUri(grant.getUri()))trees.add(grant.getUri());return trees;
    }
    private void requestSharedAccess(){
        if(Build.VERSION.SDK_INT<30){if(!fullMedia())requestMedia();else toast(R.string.shared_legacy);return;}
        if(SharedStorage.allowed()){if(setupStep>=0)continueSetup();else home();return;}
        new AlertDialog.Builder(this).setTitle(R.string.shared_access).setMessage(R.string.shared_access_note)
          .setNegativeButton(R.string.cancel,(d,w)->{if(setupStep>=0)continueSetup();})
          .setOnCancelListener(d->{if(setupStep>=0)continueSetup();})
          .setPositiveButton(android.R.string.ok,(d,w)->{
              try{startActivityForResult(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName())),14);}
              catch(Exception e){try{startActivityForResult(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),14);}catch(Exception ignored){toast(R.string.shared_legacy);if(setupStep>=0)continueSetup();}}
          }).show();
    }
    private boolean storageReady(){return Build.VERSION.SDK_INT>=30?SharedStorage.allowed():fullMedia();}
    private void requestMedia(){
        ArrayList<String> p=new ArrayList<>();
        if(Build.VERSION.SDK_INT>=33){
            p.add(Manifest.permission.READ_MEDIA_IMAGES);p.add(Manifest.permission.READ_MEDIA_VIDEO);p.add(Manifest.permission.READ_MEDIA_AUDIO);
            if(Build.VERSION.SDK_INT>=34)p.add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
        }else p.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        requesting=true;requestPermissions(p.toArray(new String[0]),10);
    }
    @Override public void onRequestPermissionsResult(int request,String[] p,int[] g){super.onRequestPermissionsResult(request,p,g);requesting=false;if(setupStep>=0&&(request==10||request==12)){continueSetup();return;}if(setup)showSetup();else if(request==12&&maintenanceScreen)maintenancePage();}
    private void usageSettings(){try{startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));}catch(Exception e){error();}}
    private void appSettings(){startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
    private void pickFolder(){
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),11);}catch(Exception e){error();}
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req==51){bulkPending=false;if(bulkQueue==null){trashCenter();return;}if(result==RESULT_OK){bulkApproved+=bulkCurrent;nextBulk();}else finishBulk();return;}
        if(req==14){if(setupStep>=0)continueSetup();else home();return;}
        if(req==16){if(!setup&&SharedStorage.allowed()&&PremiumAccess.allowed(this))confirmSystemCaches();else toast(R.string.cache_grant_needed);return;}
        if(req==15){cacheBusy=false;refreshCacheResult(result==RESULT_OK,true);return;}
        if(req==13&&setupStep>=0){continueSetup();return;}
        if(req==11&&setupStep>=0){if(result==RESULT_OK&&data!=null&&data.getData()!=null)saveSetupFolder(data.getData(),data.getFlags());continueSetup();return;}
        if(req==41||req==42){filePickerResult(req,result,data);return;}
        if(req==30){trashPending=false;trashLaunched=false;if(result==RESULT_OK){prefs().edit().putLong("last_media_action",System.currentTimeMillis()).putBoolean("last_restore",restorePending).apply();toast(R.string.os_approved);}else toast(R.string.cancelled);if(restorePending)scanTrash();else home();return;}
        if(req!=11)return;
        boolean rescan=scanAfterFolder;scanAfterFolder=false;
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        saveSetupFolder(data.getData(),data.getFlags());
        if(setup)showSetup();else if(rescan)scanUnified();else home();
    }
    private void permissionLine(int name,boolean ok,Runnable action){
        TextView t=text(getString(name)+" · "+getString(ok?R.string.granted:R.string.limited),15,ok?GREEN:TEXT);body.addView(t);
        if(!ok)action(R.string.grant,action);
    }
    private void saveSetupFolder(Uri u,int flags){
        if(!LocalInventory.LOCAL_DOCUMENTS.equals(u.getAuthority())||!android.provider.DocumentsContract.isTreeUri(u)){toast(R.string.local_only);return;}
        try{
            int granted=flags&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);if((granted&Intent.FLAG_GRANT_READ_URI_PERMISSION)==0){toast(R.string.limited);return;}getContentResolver().takePersistableUriPermission(u,granted);
            prefs().edit().putString("folder",u.toString()).apply();
        }catch(Exception e){error();}
    }
    private void continueSetup(){
        try{
            while(setupStep>=0&&setupStep<4){
                int step=setupStep++;
                if(step==0&&!fullMedia()){requestMedia();return;}
                if(step==1&&!usageAllowed()){startActivityForResult(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),13);return;}
                if(step==2&&Build.VERSION.SDK_INT>=30&&!SharedStorage.allowed()){requestSharedAccess();return;}
                if(step==3&&Build.VERSION.SDK_INT>=33&&!has(Manifest.permission.POST_NOTIFICATIONS)){requestMaintenanceNotifications();return;}
            }
        }catch(Exception e){error();}
        setupStep=-1;requesting=false;showSetup();
        if(fullMedia()&&usageAllowed()&&storageReady())finishSetup();
    }
    private void showSetup(){
        advancedScreen=false;setup=true;screen();body.addView(text(getString(R.string.setup),23,GREEN));
        for(int i=0;i<4;i++){
            int[] labels={R.string.media,R.string.usage,R.string.shared_access,R.string.maint_notification};
            boolean[] granted={fullMedia(),usageAllowed(),storageReady(),Maintenance.notifications(this)};
            body.addView(text((granted[i]?"✓  ":"○  ")+getString(labels[i]),15,granted[i]?GREEN:TEXT));
        }
        action(R.string.one_permission,()->{if(setupStep<0){setupStep=0;continueSetup();}});
        action(fullMedia()&&usageAllowed()&&storageReady()?R.string.begin:R.string.limited_start,this::finishSetup);
        footer();
    }
    private void finishSetup(){prefs().edit().putBoolean("setup_done",true).apply();setup=false;home();}
    private static class DashItem {
        final int title,icon;final boolean premium;final Runnable run;
        DashItem(int title,int icon,boolean premium,Runnable run){this.title=title;this.icon=icon;this.premium=premium;this.run=run;}
    }
    private DashItem tile(int title,int icon,boolean premium,Runnable run){return new DashItem(title,icon,premium,run);}
    private void dashSection(int title,DashItem... tiles){
        TextView heading=text(getString(title),17,GREEN);heading.setTypeface(null,Typeface.BOLD);heading.setPadding(0,dp(14),0,dp(6));body.addView(heading);
        Configuration cfg=getResources().getConfiguration();
        int columns=cfg.fontScale>1.25f?1:cfg.screenWidthDp>=600?4:cfg.screenWidthDp>=390&&cfg.fontScale<=1.1f?3:2;
        boolean unlocked=PremiumAccess.allowed(this);
        for(int from=0;from<tiles.length;from+=columns){
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.TOP);
            for(int col=0;col<columns;col++){
                int index=from+col;LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1f);p.setMargins(dp(3),dp(3),dp(3),dp(3));
                if(index>=tiles.length){row.addView(new Space(this),p);continue;}
                DashItem item=tiles[index];boolean locked=item.premium&&!unlocked;
                String label=getString(item.title)+(locked?"  🔒":"");
                Button v=button(label,()->{if(item.premium&&!PremiumAccess.allowed(this)){premiumDialog();return;}item.run.run();});
                v.setMinHeight(dp(104));v.setMinimumWidth(0);v.setMinWidth(0);v.setGravity(Gravity.CENTER);
                v.setTextSize(14);v.setSingleLine(false);v.setPadding(dp(6),dp(10),dp(6),dp(10));
                android.graphics.drawable.Drawable drawable=getDrawable(item.icon);
                if(drawable!=null){drawable.setBounds(0,0,dp(30),dp(30));v.setCompoundDrawables(null,drawable,null,null);v.setCompoundDrawablePadding(dp(8));}
                v.setContentDescription(getString(item.title)+(locked?" · "+getString(R.string.trial_expired):""));
                v.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x3334d399),rounded(PANEL),null));
                row.addView(v,p);
            }
            body.addView(row,new LinearLayout.LayoutParams(-1,-2));
        }
    }
    private void saveSources(){
        prefs().edit().putBoolean("source_phone",phoneSource).putBoolean("source_usb",usbSource).putBoolean("source_sd",sdSource).putString("usb_id",usbId).putString("sd_id",sdId).apply();
    }
    private Map<String,String> removableVolumes(){
        Map<String,String> found=new LinkedHashMap<>();
        android.os.storage.StorageManager sm=getSystemService(android.os.storage.StorageManager.class);
        if(sm!=null)for(android.os.storage.StorageVolume v:sm.getStorageVolumes()){
            if(v.isPrimary()||!v.isRemovable()||!(android.os.Environment.MEDIA_MOUNTED.equals(v.getState())||android.os.Environment.MEDIA_MOUNTED_READ_ONLY.equals(v.getState())))continue;
            String id=v.getUuid();if(id!=null&&!id.isEmpty())found.put(id.toLowerCase(Locale.ROOT),v.getDescription(this));
        }
        return found;
    }
    private void chooseRemovable(boolean usb){
        Map<String,String> volumes=removableVolumes();
        if(volumes.isEmpty()){toast(R.string.source_missing);home();return;}
        List<String> ids=new ArrayList<>(volumes.keySet());if(ids.size()==1){assignRemovable(usb,ids.get(0));return;}String[] labels=new String[ids.size()];
        for(int i=0;i<ids.size();i++)labels[i]=volumes.get(ids.get(i))+" · "+ids.get(i);
        new AlertDialog.Builder(this).setTitle(usb?R.string.source_usb:R.string.source_sd).setItems(labels,(d,i)->{
            assignRemovable(usb,ids.get(i));
        }).setNegativeButton(R.string.cancel,(d,w)->home()).show();
    }
    private void assignRemovable(boolean usb,String id){
        if(usb){usbId=id;usbSource=true;if(id.equals(sdId))sdSource=false;}else{sdId=id;sdSource=true;if(id.equals(usbId))usbSource=false;}saveSources();home();
    }
    private void sourceCard(LinearLayout row,int title,int icon,boolean checked,Runnable toggle){
        Button v=button(getString(title)+"\n"+(checked?"✓":"○"),toggle);v.setBackground(raised(checked));v.setElevation(dp(4));v.setMinWidth(0);v.setTextSize(12);v.setMinHeight(dp(90));v.setPadding(dp(3),dp(8),dp(3),dp(8));
        android.graphics.drawable.Drawable d=getDrawable(icon);if(d!=null){d.setBounds(0,0,dp(26),dp(26));v.setCompoundDrawables(null,d,null,null);v.setCompoundDrawablePadding(dp(5));}
        v.setContentDescription(getString(title)+" · "+getString(checked?R.string.source_selected:R.string.source_unselected));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),dp(4),dp(3),dp(4));row.addView(v,p);
    }
    private void home(){
        advancedScreen=false;setup=false;screen();atHome=true;
        StatFs fs=new StatFs(getFilesDir().getAbsolutePath());long total=fs.getTotalBytes(),free=fs.getAvailableBytes();
        LinearLayout storage=new LinearLayout(this);storage.setGravity(Gravity.CENTER_VERTICAL);storage.setPadding(dp(12),dp(10),dp(12),dp(10));storage.setBackground(raised(false));storage.setElevation(dp(4));
        StorageGauge ring=new StorageGauge(this,MaintenancePolicy.percent(total,free));storage.addView(ring,new LinearLayout.LayoutParams(dp(94),dp(94)));
        LinearLayout details=new LinearLayout(this);details.setOrientation(LinearLayout.VERTICAL);details.setPadding(dp(10),0,0,0);details.addView(text(getString(R.string.storage),18,TEXT));details.addView(text(getString(R.string.free)+": "+size(free),15,GREEN));details.addView(text(getString(R.string.total)+": "+size(total),14,MUTED));storage.addView(details,new LinearLayout.LayoutParams(0,-2,1));body.addView(storage);
        Button clean=button(getString(R.string.quick_clean),this::quickClean);clean.setMinHeight(dp(64));clean.setBackground(raised(true));body.addView(clean,new LinearLayout.LayoutParams(-1,-2));
        Map<String,String> mounted=removableVolumes();
        LinearLayout sources=new LinearLayout(this);sources.setGravity(Gravity.TOP);
        sourceCard(sources,R.string.source_phone,R.drawable.dash_device,phoneSource,()->{phoneSource=!phoneSource;saveSources();home();});
        sourceCard(sources,R.string.source_usb,R.drawable.dash_usb,usbSource&&mounted.containsKey(usbId),()->{if(usbSource&&mounted.containsKey(usbId)){usbSource=false;saveSources();home();}else chooseRemovable(true);});
        sourceCard(sources,R.string.source_sd,R.drawable.dash_sd,sdSource&&mounted.containsKey(sdId),()->{if(sdSource&&mounted.containsKey(sdId)){sdSource=false;saveSources();home();}else chooseRemovable(false);});
        body.addView(sources);
        if(usbSource&&mounted.containsKey(usbId))body.addView(text(getString(R.string.source_usb)+": "+mounted.get(usbId),12,MUTED));
        if(sdSource&&mounted.containsKey(sdId))body.addView(text(getString(R.string.source_sd)+": "+mounted.get(sdId),12,MUTED));
        Button scan=button(getString(R.string.scan_all),this::scanUnified);scan.setMinHeight(dp(56));scan.setBackground(raised(true));body.addView(scan,new LinearLayout.LayoutParams(-1,-2));
        resultGridRow=null;resultGridCount=0;
        if(unified!=null)renderResults();else renderEmptyResults();
        if(!storageReady())action(R.string.shared_access,this::requestSharedAccess);
        action(R.string.recycle,this::trashCenter);
        Button gear=button("⚙ "+getString(R.string.settings),this::toolsPage);gear.setContentDescription(getString(R.string.settings));body.addView(gear);footer();
    }
    private void renderEmptyResults(){
        for(int[] pair:new int[][]{{R.string.all_accessible_files,R.drawable.dash_files},{R.string.folder_groups,R.drawable.dash_folder},{R.string.social_images,R.drawable.dash_media},{R.string.social_videos,R.drawable.dash_video},{R.string.social_documents,R.drawable.dash_files},{R.string.social_audio,R.drawable.dash_audio},{R.string.apps,R.drawable.dash_apps},{R.string.cache_label,R.drawable.dash_clean}})addResultTile(pair[0],pair[1],"—",()->toast(R.string.scan_first));
    }
    private Set<String> chosenSources(){
        Set<String> ids=new HashSet<>();if(phoneSource)ids.add("primary");Map<String,String> mounted=removableVolumes();
        if(usbSource&&mounted.containsKey(usbId))ids.add(usbId);if(sdSource&&mounted.containsKey(sdId))ids.add(sdId);return ids;
    }
    private void scanUnified(){
        Set<String> sources=chosenSources();if(sources.isEmpty()){toast(R.string.source_choose);return;}
        advancedScreen=false;cancelJob();int token=generation;screen();label(R.string.scanning);
        ProgressBar spinner=new ProgressBar(this);body.addView(spinner,new LinearLayout.LayoutParams(-1,dp(48)));
        action(R.string.cancel,()->{cancelJob();home();});
        List<Uri> trees=new ArrayList<>();for(Uri tree:scanTrees())if(sources.contains(UnifiedScan.volumeId(android.provider.DocumentsContract.getTreeDocumentId(tree))))trees.add(tree);boolean usage=usageAllowed();
        job=worker.submit(()->{try{
            UnifiedScan.Result result=UnifiedScan.scan(this,trees,sources,usage,()->Thread.currentThread().isInterrupted());
            runOnUiThread(()->{if(token==generation&&!isDestroyed()&&!isFinishing()){unified=result;home();}});
        }catch(CancellationException ignored){}catch(Exception e){compressionError(token,R.string.error);}});
    }
    private int kindTitle(UnifiedScan.Kind k){
        switch(k){case IMAGE:return R.string.social_images;case VIDEO:return R.string.social_videos;case AUDIO:return R.string.social_audio;case DOCUMENT:return R.string.social_documents;default:return R.string.other_files;}
    }
    private int kindIcon(UnifiedScan.Kind k){
        switch(k){case IMAGE:return R.drawable.dash_media;case VIDEO:return R.drawable.dash_video;case AUDIO:return R.drawable.dash_audio;default:return R.drawable.dash_files;}
    }
    private void unifiedSummary(){
        home();
    }
    private void renderResults(){
        body.addView(text(getString(R.string.scan_results),22,GREEN));
        body.addView(text(unified.rows.size()+" · "+size(unified.bytes(unified.rows)),18,TEXT));
        if((!SharedStorage.allowed()&&(!fullMedia()||scanTrees().isEmpty()))||unified.partial||unified.skipped>0)label(R.string.shared_scope);
        if(!unified.sources.isEmpty()&&!unified.sources.equals(chosenSources()))label(R.string.previous_scan);
        addResultTile(R.string.all_accessible_files,R.drawable.dash_files,unified.rows.size()+" · "+size(unified.bytes(unified.rows)),()->unifiedList(getString(R.string.all_accessible_files),unified.rows,0,false,true));
        for(UnifiedScan.Kind k:UnifiedScan.Kind.values()){
            List<UnifiedScan.Row> list=new ArrayList<>();for(UnifiedScan.Row row:unified.rows)if(row.kind==k)list.add(row);
            addResultTile(kindTitle(k),kindIcon(k),list.size()+" · "+size(unified.bytes(list)),()->unifiedList(getString(kindTitle(k)),list,0,false,true));
        }
        Map<String,List<UnifiedScan.Row>> groups=new TreeMap<>();
        for(UnifiedScan.Row row:unified.rows)groups.computeIfAbsent(row.folder,k->new ArrayList<>()).add(row);
        addResultTile(R.string.folder_groups,R.drawable.dash_folder,groups.size()+" · "+size(unified.bytes(unified.rows)),()->folderGroups(groups,0));
        long appBytes=0;int known=0;Set<String> groupsSeen=new HashSet<>();
        for(UnifiedScan.App app:unified.apps)if(app.bytes>=0&&groupsSeen.add(app.key)){appBytes+=app.bytes;known++;}
        CacheReport.Totals caches=CacheReport.totals(unified.apps);
        addResultTile(R.string.apps,R.drawable.dash_apps,unified.apps.size()+" · "+(known>0?size(appBytes):getString(R.string.unknown)),()->{cacheOnly=false;selectedApps.clear();appList(0);});
        addResultTile(R.string.cache_label,R.drawable.dash_clean,caches.known>0?size(caches.total):getString(R.string.unknown),()->{cacheOnly=true;selectedApps.clear();appList(0);});

    }
    private void addResultTile(int title,int icon,String stats,Runnable run){
        int columns=getResources().getConfiguration().fontScale>1.3f?1:2;
        if(resultGridRow==null||resultGridCount%columns==0){resultGridRow=new LinearLayout(this);resultGridRow.setGravity(Gravity.TOP);body.addView(resultGridRow,new LinearLayout.LayoutParams(-1,-2));}
        Button v=button(getString(title)+"\n"+stats,run);v.setBackground(raised(false));v.setMinWidth(0);v.setMinimumWidth(0);v.setTextSize(13);v.setMinHeight(dp(102));v.setPadding(dp(6),dp(10),dp(6),dp(10));v.setGravity(Gravity.CENTER);
        android.graphics.drawable.Drawable d=getDrawable(icon);if(d!=null){d.setBounds(0,0,dp(28),dp(28));v.setCompoundDrawables(null,d,null,null);v.setCompoundDrawablePadding(dp(7));}
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(4),dp(4),dp(4),dp(4));resultGridRow.addView(v,p);resultGridCount++;
    }
    private void folderGroups(Map<String,List<UnifiedScan.Row>> groups,int page){
        screen();backRoute=this::home;body.addView(text(getString(R.string.folder_groups),22,GREEN));
        List<String> paths=new ArrayList<>(groups.keySet());int from=page*30,to=Math.min(paths.size(),from+30);
        for(int i=from;i<to;i++){String path=paths.get(i);List<UnifiedScan.Row> list=groups.get(path);body.addView(button(path+"\n"+list.size()+" · "+size(unified.bytes(list)),()->unifiedList(path,list,0,false,true)));}
        if(page>0)action(R.string.prev_page,()->folderGroups(groups,page-1));if(to<paths.size())action(R.string.next_page,()->folderGroups(groups,page+1));action(R.string.back,this::unifiedSummary);footer();
    }
    private void appList(int page){
        screen();backRoute=this::home;body.addView(text(getString(cacheOnly?R.string.cache_label:R.string.apps),22,GREEN));
        CacheReport.Totals totals=CacheReport.totals(unified.apps);
        body.addView(text(getString(R.string.cache_label)+": "+(totals.known>0?size(totals.total):getString(R.string.unknown)),15,MUTED));
        if(cacheOnly){body.addView(text(getString(R.string.cache_external)+": "+(totals.externalKnown>0?size(totals.external):getString(R.string.unknown)),14,GREEN));action(R.string.cache_all_system,this::confirmSystemCaches);label(R.string.deep_trim_scope);action(R.string.deep_trim_button,this::requestDeepTrim);action(R.string.access_title,this::requestSettingsCache);}
        CheckBox all=new CheckBox(this);all.setText(R.string.select_all);all.setChecked(!unified.apps.isEmpty()&&selectedApps.size()==unified.apps.size());if(!cacheOnly)body.addView(all);
        TextView count=text(getString(R.string.file_select)+": "+selectedApps.size(),14,GREEN);if(!cacheOnly)body.addView(count);
        if(!cacheOnly)action(R.string.app_manage_selected,()->{
            if(selectedApps.isEmpty()){toast(R.string.file_select);return;}
            List<UnifiedScan.App> chosen=new ArrayList<>(selectedApps.values());
            if(chosen.size()==1){openAppDetails(chosen.get(0));return;}
            String[] names=new String[chosen.size()];for(int i=0;i<names.length;i++)names[i]=chosen.get(i).name;
            new AlertDialog.Builder(this).setTitle(R.string.app_manage_selected).setItems(names,(d,i)->openAppDetails(chosen.get(i))).setNegativeButton(R.string.cancel,null).show();
        });
        final boolean[] changing={false};List<CheckBox> checks=new ArrayList<>();
        int from=page*25,to=Math.min(unified.apps.size(),from+25);
        List<UnifiedScan.App> displayed=new ArrayList<>(unified.apps);
        if(cacheOnly)displayed.sort((a,b)->Long.compare(b.cache,a.cache));
        for(int i=from;i<to;i++){
            UnifiedScan.App app=displayed.get(i);
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
            CheckBox check=new CheckBox(this);check.setContentDescription(app.name);check.setChecked(selectedApps.containsKey(app.pkg));if(!cacheOnly)row.addView(check);checks.add(check);
            ImageView icon=new ImageView(this);try{icon.setImageDrawable(getPackageManager().getApplicationIcon(app.pkg));}catch(Exception ignored){}
            row.addView(icon,new LinearLayout.LayoutParams(dp(42),dp(42)));
            Button v=button(app.name+" · "+size(app.bytes)+"\n"+getString(R.string.cache_label)+": "+size(app.cache)+(cacheOnly&&app.external>=0?"\n"+getString(R.string.cache_external)+": "+size(app.external):""),()->openAppDetails(app));row.addView(v,new LinearLayout.LayoutParams(0,-2,1));body.addView(row);
            check.setOnCheckedChangeListener((view,on)->{
                if(on)selectedApps.put(app.pkg,app);else selectedApps.remove(app.pkg);
                count.setText(getString(R.string.file_select)+": "+selectedApps.size());
                if(!changing[0]){changing[0]=true;all.setChecked(!unified.apps.isEmpty()&&selectedApps.size()==unified.apps.size());changing[0]=false;}
            });
        }
        all.setOnCheckedChangeListener((v,on)->{
            if(changing[0])return;changing[0]=true;selectedApps.clear();if(on)for(UnifiedScan.App app:unified.apps)selectedApps.put(app.pkg,app);
            for(CheckBox check:checks)check.setChecked(on);count.setText(getString(R.string.file_select)+": "+selectedApps.size());changing[0]=false;
        });
        if(page>0)action(R.string.prev_page,()->appList(page-1));if(to<unified.apps.size())action(R.string.next_page,()->appList(page+1));
        if(!cacheOnly)action(R.string.system_storage,this::systemStorage);action(R.string.back,this::unifiedSummary);footer();
    }
    private void openAppDetails(UnifiedScan.App app){
        try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+app.pkg)));}catch(Exception e){error();}
    }
    private void confirmSystemCaches(){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        if(cacheBusy||bulkPending||bulkQueue!=null||trashPending||activating||(job!=null&&!job.isDone())){toast(R.string.bulk_busy);return;}
        if(ShizukuCache.running()&&!ShizukuCache.authorized()){
            try{
                if(!rikka.shizuku.Shizuku.shouldShowRequestPermissionRationale()){
                    trimPermissionPending=false;permissionPending=true;cacheBusy=true;
                    rikka.shizuku.Shizuku.requestPermission(ShizukuCache.REQUEST);return;
                }
            }catch(RuntimeException ignored){permissionPending=false;cacheBusy=false;}
        }
        beginCacheClean(ShizukuCache.authorized());
    }
    private void beginCacheClean(boolean useShizuku){
        if(!PremiumAccess.allowed(this)||cacheBusy)return;
        cacheBusy=true;cancelJob();int token=generation;screen();label(R.string.cache_measuring);
        job=worker.submit(()->{
            try{
                List<UnifiedScan.App> before=UnifiedScan.readApps(this,usageAllowed(),()->Thread.currentThread().isInterrupted());
                if(token!=generation||Thread.currentThread().isInterrupted()||!PremiumAccess.allowed(this))return;
                WidgetCacheCleaner.Result local=WidgetCacheCleaner.clean(this,SystemClock.elapsedRealtime()+8000L);
                Set<String> pkgs=new LinkedHashSet<>();
                for(UnifiedScan.App app:before)if(!getPackageName().equals(app.pkg)&&app.cache!=0)pkgs.add(app.pkg);
                ShizukuCache.Report r=null;
                if(useShizuku&&!pkgs.isEmpty())r=ShizukuCache.clean(getApplicationContext(),new ArrayList<>(pkgs),
                    ()->Thread.currentThread().isInterrupted()||token!=generation||!PremiumAccess.allowed(this));
                if(Thread.currentThread().isInterrupted()||token!=generation)return;
                List<UnifiedScan.App> after=UnifiedScan.readApps(this,usageAllowed(),()->Thread.currentThread().isInterrupted());
                long delta=CacheReport.reduction(before,after);
                boolean complete=useShizuku&&(pkgs.isEmpty()||(r!=null&&!r.unsupported&&!r.disconnected&&r.failed==0&&r.skipped==0));
                // A successful command alone is not evidence that bytes were removed.
                long[] pair=CacheReport.paired(before,after);
                if(complete&&!pkgs.isEmpty()&&(delta<=0||pair[1]>0)){
                    SystemClock.sleep(700);
                    after=UnifiedScan.readApps(this,usageAllowed(),()->Thread.currentThread().isInterrupted());
                    pair=CacheReport.paired(before,after);
                    complete=pair[0]>=0&&pair[1]==0;
                }
                final List<UnifiedScan.App> measured=after;
                final boolean fallback=!complete;
                final int status=complete?0:(r!=null&&r.unsupported?1:(r!=null&&r.disconnected?2:3));
                runOnUiThread(()->{
                    if(token!=generation||isDestroyed()||isFinishing()){cacheBusy=false;return;}
                    if(!PremiumAccess.allowed(this)){cacheBusy=false;home();toast(R.string.trial_expired);return;}
                    beforeCache=before;localRemoved=local.bytes;localPartial=local.partial;cacheStatus=status;
                    if(fallback&&Build.VERSION.SDK_INT>=30&&SharedStorage.allowed()){
                        try{startActivityForResult(new Intent(android.os.storage.StorageManager.ACTION_CLEAR_APP_CACHE),15);return;}
                        catch(Exception ignored){}
                    }
                    showCacheMeasurement(before,measured,false,false);
                });
            }catch(Exception e){runOnUiThread(()->{cacheBusy=false;if(token==generation&&!isDestroyed()){home();toast(R.string.error);}});}
        });
    }
    private void requestSettingsCache(){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        if(cacheBusy||bulkPending||bulkQueue!=null||trashPending||activating||(job!=null&&!job.isDone())){toast(R.string.bulk_busy);return;}
        if(!usageAllowed()){toast(R.string.clean_no_measure);return;}
        if(!prefs().getBoolean("settings_cache_consent_v1",false)){
            new AlertDialog.Builder(this).setTitle(R.string.access_title).setMessage(R.string.access_disclosure)
                .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.access_agree,(d,w)->{prefs().edit().putBoolean("settings_cache_consent_v1",true).apply();requestSettingsCache();}).show();return;
        }
        if(!SettingsCacheService.ready()){
            try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}catch(Exception e){toast(R.string.access_unavailable);}return;
        }
        cacheBusy=true;accessBusy=true;cancelJob();int token=generation;screen();label(R.string.cache_measuring);
        job=worker.submit(()->{
            try{
                List<UnifiedScan.App> before=UnifiedScan.readApps(this,usageAllowed(),()->Thread.currentThread().isInterrupted());
                Map<String,Integer> names=new HashMap<>();for(UnifiedScan.App a:before)names.put(a.name,names.getOrDefault(a.name,0)+1);
                List<UnifiedScan.App> candidates=new ArrayList<>();
                for(UnifiedScan.App a:before){
                    if(a.cache<=0||a.pkg.equals(getPackageName())||names.get(a.name)!=1)continue;
                    try{android.content.pm.ApplicationInfo info=getPackageManager().getApplicationInfo(a.pkg,0);if((info.flags&android.content.pm.ApplicationInfo.FLAG_SYSTEM)!=0)continue;}catch(Exception e){continue;}
                    candidates.add(a);
                }
                candidates.sort((a,b)->Long.compare(b.cache,a.cache));
                runOnUiThread(()->{
                    if(token!=generation||isDestroyed()||isFinishing()||!PremiumAccess.allowed(this)){cacheBusy=false;accessBusy=false;return;}
                    screen();label(R.string.access_running);action(R.string.cancel,()->SettingsCacheService.cancel());
                    if(!SettingsCacheService.start(candidates,()->finishSettingsCache(before,token))){
                        accessBusy=false;cacheBusy=false;home();toast(candidates.isEmpty()?R.string.access_no_targets:R.string.access_unavailable);
                    }
                });
            }catch(Exception e){runOnUiThread(()->{accessBusy=false;cacheBusy=false;if(!isDestroyed()){home();toast(R.string.error);}});}
        });
    }
    private void finishSettingsCache(List<UnifiedScan.App> before,int token){
        accessBusy=false;
        if(token!=generation||isDestroyed()||isFinishing()){cacheBusy=false;return;}
        job=worker.submit(()->{
            try{
                SystemClock.sleep(1000);
                List<UnifiedScan.App> after=UnifiedScan.readApps(this,usageAllowed(),()->Thread.currentThread().isInterrupted());
                runOnUiThread(()->{if(token!=generation||isDestroyed()||isFinishing()){cacheBusy=false;return;}localRemoved=0;localPartial=false;cacheStatus=8;showCacheMeasurement(before,after,false,false);});
            }catch(Exception e){runOnUiThread(()->{cacheBusy=false;if(!isDestroyed()){home();toast(R.string.error);}});}
        });
    }
    private void requestDeepTrim(){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        if(cacheBusy||bulkPending||bulkQueue!=null||trashPending||activating||(job!=null&&!job.isDone())){toast(R.string.bulk_busy);return;}
        if(!ShizukuCache.running()){toast(R.string.deep_trim_permission);return;}
        if(!ShizukuCache.authorized()){
            try{
                if(rikka.shizuku.Shizuku.shouldShowRequestPermissionRationale()){toast(R.string.deep_trim_permission);return;}
                trimPermissionPending=true;permissionPending=true;cacheBusy=true;
                rikka.shizuku.Shizuku.requestPermission(ShizukuCache.REQUEST);
            }catch(RuntimeException e){trimPermissionPending=false;permissionPending=false;cacheBusy=false;toast(R.string.deep_trim_permission);}
            return;
        }
        beginDeepTrim();
    }
    private void beginDeepTrim(){
        if(!PremiumAccess.allowed(this)||cacheBusy)return;
        cacheBusy=true;cancelJob();int token=generation;screen();label(R.string.cache_measuring);
        job=worker.submit(()->{
            try{
                List<UnifiedScan.App> before=UnifiedScan.readApps(this,usageAllowed(),()->Thread.currentThread().isInterrupted());
                if(token!=generation||Thread.currentThread().isInterrupted()||!PremiumAccess.allowed(this))return;
                CacheReport.Totals totals=CacheReport.totals(before);
                WidgetCacheCleaner.Result local=WidgetCacheCleaner.clean(this,SystemClock.elapsedRealtime()+8000L);
                int status=6;
                if(!local.partial&&totals.known>0&&totals.total>0&&token==generation&&!Thread.currentThread().isInterrupted()&&PremiumAccess.allowed(this)){
                    int code=ShizukuCache.trim(getApplicationContext(),totals.total,()->Thread.currentThread().isInterrupted()||token!=generation||!PremiumAccess.allowed(this));
                    status=code==CacheOnlyService.OK?4:code==CacheOnlyService.UNSUPPORTED?5:7;
                }
                if(token!=generation||Thread.currentThread().isInterrupted())return;
                SystemClock.sleep(900);
                List<UnifiedScan.App> after=UnifiedScan.readApps(this,usageAllowed(),()->Thread.currentThread().isInterrupted());
                final int result=status;
                runOnUiThread(()->{
                    if(token!=generation||isDestroyed()||isFinishing()){cacheBusy=false;return;}
                    localRemoved=local.bytes;localPartial=local.partial;cacheStatus=result;
                    showCacheMeasurement(before,after,false,false);
                });
            }catch(Exception e){runOnUiThread(()->{cacheBusy=false;if(token==generation&&!isDestroyed()){home();toast(R.string.error);}});}
        });
    }
    private void showCacheMeasurement(List<UnifiedScan.App> before,List<UnifiedScan.App> after,boolean system,boolean approved){
        cacheBusy=false;beforeCache=Collections.emptyList();
        if(unified!=null&&unified.sources.contains("primary")){unified.apps.clear();unified.apps.addAll(after);}
        long[] pair=CacheReport.paired(before,after);
        home();
        String report=getString(R.string.clean_before)+": "+(pair[0]<0?getString(R.string.unknown):size(pair[0]))
            +"\n"+getString(R.string.clean_after)+": "+(pair[1]<0?getString(R.string.unknown):size(pair[1]))
            +"\n"+getString(R.string.cache_net_reduction)+": "+(pair[0]<0?getString(R.string.unknown):size(Math.max(0,pair[0]-pair[1])))
            +"\n"+getString(R.string.clean_local)+": "+size(localRemoved);
        if(pair[0]<0)report+="\n"+getString(R.string.clean_no_measure);
        if(cacheStatus!=0)report+="\n"+getString(cacheStatus==1?R.string.clean_no_privilege:cacheStatus==2?R.string.clean_disconnected:cacheStatus==4?R.string.deep_trim_returned:cacheStatus==5?R.string.deep_trim_blocked:cacheStatus==6?R.string.deep_trim_guard:cacheStatus==7?R.string.deep_trim_failed:cacheStatus==8?R.string.access_result:R.string.clean_incomplete);
        if(localPartial)report+="\n"+getString(R.string.widget_clean_partial);
        if(system)report+="\n"+getString(approved?R.string.cache_external_result:R.string.cache_system_cancel);
        body.addView(text(report,15,GREEN),0);
        if(pair[1]>0&&cacheStatus<4){
            body.addView(text(getString(R.string.deep_trim_scope),13,MUTED),1);
            body.addView(button(getString(R.string.deep_trim_button),this::requestDeepTrim),2);
        }
        if(pair[1]>0&&unified!=null&&unified.sources.contains("primary")){
            int index=cacheStatus<4?3:1;
            body.addView(button(getString(R.string.cache_label),()->{cacheOnly=true;selectedApps.clear();appList(0);}),index);
            body.addView(button(getString(R.string.access_title),this::requestSettingsCache),index+1);
        }
    }
    private void refreshCacheResult(boolean approved,boolean system){
        final List<UnifiedScan.App> before=new ArrayList<>(beforeCache);
        cancelJob();int token=generation;screen();label(R.string.cache_measuring);cacheBusy=true;
        job=worker.submit(()->{
            try{
                SystemClock.sleep(700);
                List<UnifiedScan.App> after=UnifiedScan.readApps(this,usageAllowed(),()->Thread.currentThread().isInterrupted());
                runOnUiThread(()->{if(token!=generation||isDestroyed()||isFinishing()){cacheBusy=false;return;}showCacheMeasurement(before,after,system,approved);});
            }catch(Exception e){runOnUiThread(()->{cacheBusy=false;if(token==generation&&!isDestroyed()){home();toast(R.string.error);}});}
        });
    }

    private void systemStorage(){
        try{startActivity(new Intent(android.os.storage.StorageManager.ACTION_MANAGE_STORAGE));}
        catch(Exception e){try{startActivity(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));}catch(Exception ignored){error();}}
    }
    private void quickClean(){
        if(!PremiumAccess.allowed(this)){toast(R.string.trial_expired);return;}
        if(cacheBusy||bulkPending||bulkQueue!=null||trashPending||activating||(job!=null&&!job.isDone())){toast(R.string.bulk_busy);return;}
        confirmSystemCaches();
    }
    private void runLocalQuickClean(){
        if(!PremiumAccess.allowed(this)){toast(R.string.trial_expired);return;}
        if(cacheBusy||bulkPending||bulkQueue!=null||trashPending||activating){toast(R.string.bulk_busy);return;}
        cacheBusy=true;cancelJob();int token=generation;screen();
        label(R.string.widget_clean_running);
        body.addView(new ProgressBar(this),new LinearLayout.LayoutParams(-1,dp(48)));
        job=worker.submit(()->{
            try{
                WidgetCacheCleaner.Result result=WidgetCacheCleaner.clean(this,android.os.SystemClock.elapsedRealtime()+8000L);
                runOnUiThread(()->{
                    cacheBusy=false;if(token!=generation||isDestroyed()||isFinishing())return;
                    unified=null;home();
                    Toast.makeText(this,getString(result.partial?R.string.widget_clean_partial:R.string.cache_removed)+": "+size(result.bytes),Toast.LENGTH_LONG).show();
                });
            }catch(Exception e){runOnUiThread(()->{cacheBusy=false;if(token==generation&&!isDestroyed()&&!isFinishing()){home();toast(R.string.error);}});}
        });
    }
    private void reviewTemporaryFiles(){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        if(unified==null){scanUnified();return;}
        List<UnifiedScan.Row> candidates=new ArrayList<>();
        for(UnifiedScan.Row row:unified.rows){CleanClassifier.Kind k=CleanClassifier.classify(row.item.name,row.item.bytes);if(k==CleanClassifier.Kind.TEMPORARY||k==CleanClassifier.Kind.LOG)candidates.add(row);}
        unifiedList(getString(R.string.quick_clean),candidates,0,false,true);
        action(R.string.cache_all_system,this::confirmSystemCaches);
    }
    private void confirmTemporaryCleanup(){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        if(selectedRows.isEmpty()){toast(R.string.file_select);return;}
        List<UnifiedScan.Row> rows=new ArrayList<>(selectedRows.values());
        new AlertDialog.Builder(this).setTitle(R.string.permanent_confirm)
          .setMessage(rows.size()+" · "+getString(R.string.temp_permanent_note))
          .setNegativeButton(R.string.cancel,null).setPositiveButton(android.R.string.ok,(d,w)->{
              cancelJob();int token=generation;screen();label(R.string.file_working);
              job=worker.submit(()->{
                  TemporaryCleanup.Result result=TemporaryCleanup.clean(this,rows,()->Thread.currentThread().isInterrupted()||token!=generation);
                  runOnUiThread(()->{if(token!=generation||isDestroyed()||isFinishing())return;
                      selectedRows.clear();
                      new AlertDialog.Builder(this).setTitle(R.string.bulk_result)
                        .setMessage(getString(R.string.doc_completed)+": "+result.removed+"\n"+getString(R.string.cache_removed)+": "+size(result.bytes)+"\n"+getString(R.string.skipped)+": "+result.skipped)
                        .setPositiveButton(android.R.string.ok,(di,wi)->scanUnified()).setCancelable(false).show();
                  });
              });
          }).show();
    }
    private void unifiedList(String title,List<UnifiedScan.Row> rows,int page,boolean trash,boolean reset){
        if(reset)selectedRows.clear();
        advancedScreen=false;screen();backRoute=trash?this::trashCenter:this::home;final int serial=screenSerial;body.addView(text(title,22,GREEN));
        body.addView(text(rows.size()+" · "+(unified!=null?size(unified.bytes(rows)):size(new UnifiedScan.Result().bytes(rows))),15,MUTED));
        CheckBox all=new CheckBox(this);all.setText(R.string.select_all);all.setChecked(!rows.isEmpty()&&selectedRows.size()==rows.size());body.addView(all);
        LinearLayout toolbar=new LinearLayout(this);
        toolbar.addView(button("🗑 "+getString(R.string.delete_label),()->confirmBulk(trash?BulkMedia.PURGE:BulkMedia.TRASH)),new LinearLayout.LayoutParams(0,-2,1));
        if(trash)toolbar.addView(button("↶ "+getString(R.string.restore),()->confirmBulk(BulkMedia.RESTORE)),new LinearLayout.LayoutParams(0,-2,1));
        else{
            toolbar.addView(button("↗ "+getString(R.string.file_move),()->selectedFileAction(2)),new LinearLayout.LayoutParams(0,-2,1));
            toolbar.addView(button("ZIP",()->selectedFileAction(3)),new LinearLayout.LayoutParams(0,-2,1));
        }
        body.addView(toolbar);
        if(!trash&&title.equals(getString(R.string.quick_clean)))action(R.string.temp_permanent,this::confirmTemporaryCleanup);
        TextView count=text(getString(R.string.file_select)+": "+selectedRows.size(),14,GREEN);body.addView(count);
        final boolean[] changingAll={false};List<CheckBox> visible=new ArrayList<>();int from=page*25,to=Math.min(rows.size(),from+25);
        for(int i=from;i<to;i++){
            UnifiedScan.Row entry=rows.get(i);LocalInventory.Item item=entry.item;
            LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);line.setPadding(dp(6),dp(6),dp(8),dp(6));line.setBackground(raised(false));
            CheckBox check=new CheckBox(this);check.setChecked(selectedRows.containsKey(item.uri));check.setContentDescription(item.name);line.addView(check,new LinearLayout.LayoutParams(-2,-2));visible.add(check);
            ImageView image=new ImageView(this);image.setImageResource(kindIcon(entry.kind));image.setScaleType(ImageView.ScaleType.CENTER_CROP);line.addView(image,new LinearLayout.LayoutParams(dp(48),dp(48)));
            if(Build.VERSION.SDK_INT>=29&&(entry.kind==UnifiedScan.Kind.IMAGE||entry.kind==UnifiedScan.Kind.VIDEO)){
                thumbs.submit(()->{if(serial!=screenSerial)return;try{
                    android.graphics.Bitmap bm=getContentResolver().loadThumbnail(item.uri,new android.util.Size(96,96),null);
                    runOnUiThread(()->{if(serial==screenSerial&&!isDestroyed())image.setImageBitmap(bm);else bm.recycle();});
                }catch(Exception|OutOfMemoryError ignored){}});
            }
            TextView label=text(item.name+"\n"+size(item.bytes),14,TEXT);line.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            check.setOnCheckedChangeListener((v,on)->{if(on)selectedRows.put(item.uri,entry);else selectedRows.remove(item.uri);count.setText(getString(R.string.file_select)+": "+selectedRows.size());if(!changingAll[0]){changingAll[0]=true;all.setChecked(!rows.isEmpty()&&selectedRows.size()==rows.size());changingAll[0]=false;}});
            line.setOnClickListener(v->check.setChecked(!check.isChecked()));LinearLayout.LayoutParams lineParams=new LinearLayout.LayoutParams(-1,-2);lineParams.bottomMargin=dp(6);body.addView(line,lineParams);
        }
        all.setOnCheckedChangeListener((v,on)->{
            if(changingAll[0])return;changingAll[0]=true;
            selectedRows.clear();if(on)for(UnifiedScan.Row entry:rows)selectedRows.put(entry.item.uri,entry);
            for(CheckBox check:visible)check.setChecked(on);
            count.setText(getString(R.string.file_select)+": "+selectedRows.size());changingAll[0]=false;
        });
        if(page>0)action(R.string.prev_page,()->unifiedList(title,rows,page-1,trash,false));
        if(to<rows.size())action(R.string.next_page,()->unifiedList(title,rows,page+1,trash,false));
        action(R.string.back,()->{if(trash)trashCenter();else if(unified!=null)unifiedSummary();else home();});footer();
    }
    private void selectedFileAction(int op){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        if(selectedRows.isEmpty()){toast(R.string.file_select);return;}
        List<LocalInventory.Item> items=new ArrayList<>();
        for(UnifiedScan.Row row:selectedRows.values()){
            if(row.direct()&&op!=3){toast(R.string.direct_readonly);return;}
            if(op==2&&row.media()){if(row.localAlias==null){toast(R.string.move_folder_only);return;}items.add(row.localAlias);}
            else items.add(row.item);
        }
        if(op==2&&items.size()>100){toast(R.string.file_limits);return;}
        if(op==2){for(LocalInventory.Item item:items){boolean writable=false;String id=android.provider.DocumentsContract.getTreeDocumentId(item.uri);for(UriPermission grant:getContentResolver().getPersistedUriPermissions())if(grant.isWritePermission()&&LocalInventory.LOCAL_DOCUMENTS.equals(grant.getUri().getAuthority())&&android.provider.DocumentsContract.isTreeUri(grant.getUri())&&id.equals(android.provider.DocumentsContract.getTreeDocumentId(grant.getUri())))writable=true;if(!writable){toast(R.string.move_folder_only);return;}}}
        if(op==3&&Build.VERSION.SDK_INT>=29){
            if(items.size()>FilePolicy.MAX_ZIP_FILES){toast(R.string.file_limits);return;}
            long total=0;for(LocalInventory.Item item:items){if(item.bytes<0||item.bytes>FilePolicy.MAX_ZIP-total){toast(R.string.file_limits);return;}total+=item.bytes;}
            new AlertDialog.Builder(this).setTitle(R.string.file_zip).setMessage("Download/ARINMAX/").setNegativeButton(R.string.cancel,null).setPositiveButton(android.R.string.ok,(d,w)->runFileOperation(3,items,null,null)).show();
        }else selectTarget(op,items);
    }
    private void trashCenter(){
        advancedScreen=false;screen();body.addView(text(getString(R.string.recycle),22,GREEN));
        action(R.string.system_media_trash,this::scanUnifiedTrash);
        action(R.string.doc_recovery,this::scanDocTrash);
        action(R.string.back,()->{if(unified!=null)unifiedSummary();else home();});footer();
    }
    private void scanDocTrash(){
        advancedScreen=false;cancelJob();int token=generation;screen();label(R.string.scanning);
        job=worker.submit(()->{try{
            List<DocumentTrash.Record> records=DocumentTrash.list(this);
            runOnUiThread(()->{if(token==generation&&!isDestroyed()){selectedDocs.clear();docTrashPage(records,0);}});
        }catch(Exception e){compressionError(token,R.string.error);}});
    }
    private void docTrashPage(List<DocumentTrash.Record> records,int page){
        advancedScreen=false;screen();body.addView(text(getString(R.string.doc_recovery),22,GREEN));
        label(R.string.doc_trash_note);
        long bytes=0;for(DocumentTrash.Record r:records)bytes+=r.bytes;
        body.addView(text(records.size()+" · "+size(bytes),16,TEXT));
        CheckBox all=new CheckBox(this);all.setText(R.string.select_all);all.setChecked(!records.isEmpty()&&selectedDocs.size()==records.size());body.addView(all);
        LinearLayout actions=new LinearLayout(this);
        actions.addView(button("🗑 "+getString(R.string.delete_label),()->confirmDocAction(false)),new LinearLayout.LayoutParams(0,-2,1));
        actions.addView(button("↶ "+getString(R.string.restore),()->confirmDocAction(true)),new LinearLayout.LayoutParams(0,-2,1));body.addView(actions);
        List<CheckBox> checks=new ArrayList<>();int from=page*30,to=Math.min(records.size(),from+30);
        for(int i=from;i<to;i++){
            DocumentTrash.Record record=records.get(i);CheckBox check=new CheckBox(this);
            check.setText(record.name+" · "+size(record.bytes)+("trashed".equals(record.state)?"":" · "+getString(R.string.doc_prepared)));
            check.setChecked(selectedDocs.containsKey(record.id));
            check.setOnCheckedChangeListener((v,on)->{if(on)selectedDocs.put(record.id,record);else selectedDocs.remove(record.id);});
            checks.add(check);body.addView(check);
        }
        all.setOnCheckedChangeListener((v,on)->{selectedDocs.clear();if(on)for(DocumentTrash.Record record:records)selectedDocs.put(record.id,record);for(CheckBox check:checks)check.setChecked(on);});
        if(page>0)action(R.string.prev_page,()->docTrashPage(records,page-1));
        if(to<records.size())action(R.string.next_page,()->docTrashPage(records,page+1));
        action(R.string.back,this::trashCenter);footer();
    }
    private void confirmDocAction(boolean restore){
        if(selectedDocs.isEmpty()){toast(R.string.file_select);return;}
        List<DocumentTrash.Record> records=new ArrayList<>(selectedDocs.values());
        new AlertDialog.Builder(this).setTitle(restore?R.string.restore:R.string.permanent_confirm)
          .setMessage(records.size()+" · "+getString(restore?R.string.doc_restore_note:R.string.doc_purge_note))
          .setNegativeButton(R.string.cancel,null).setPositiveButton(android.R.string.ok,(d,w)->{
            cancelJob();int token=generation;screen();label(R.string.file_working);
            job=worker.submit(()->{
                int done=0,failed=0;
                for(DocumentTrash.Record record:records){
                    if(Thread.currentThread().isInterrupted())break;
                    try{if(restore)DocumentTrash.restore(this,record,()->Thread.currentThread().isInterrupted());else DocumentTrash.purge(this,record);done++;}
                    catch(Exception e){failed++;}
                }
                final int completed=done,skipped=failed;
                runOnUiThread(()->{if(token==generation&&!isDestroyed()){
                    new AlertDialog.Builder(this).setTitle(R.string.bulk_result).setMessage(getString(R.string.doc_completed)+": "+completed+"\n"+getString(R.string.skipped)+": "+skipped)
                      .setPositiveButton(android.R.string.ok,(di,wi)->scanDocTrash()).setCancelable(false).show();
                }});
            });
          }).show();
    }
    private void scanUnifiedTrash(){
        if(Build.VERSION.SDK_INT<30){toast(R.string.trash_unsupported);return;}
        advancedScreen=false;cancelJob();int token=generation;screen();label(R.string.scanning);
        job=worker.submit(()->{try{
            LocalInventory.Result result=MediaTrash.trashed(this,()->Thread.currentThread().isInterrupted());List<UnifiedScan.Row> rows=new ArrayList<>();
            for(LocalInventory.Item item:result.items)rows.add(new UnifiedScan.Row(item,"",-1));
            runOnUiThread(()->{if(token==generation&&!isDestroyed())unifiedList(getString(R.string.recycle),rows,0,true,true);});
        }catch(Exception e){compressionError(token,R.string.error);}});
    }
    private void confirmBulk(int mode){
        if(Build.VERSION.SDK_INT<30&&mode!=BulkMedia.TRASH){toast(R.string.trash_unsupported);return;}
        if(mode==BulkMedia.TRASH&&!PremiumAccess.allowed(this)){premiumDialog();return;}
        if(selectedRows.isEmpty()||bulkPending||bulkQueue!=null){toast(R.string.file_select);return;}
        List<UnifiedScan.Row> list=new ArrayList<>(selectedRows.values());
        new AlertDialog.Builder(this).setTitle(mode==BulkMedia.RESTORE?R.string.restore:mode==BulkMedia.PURGE?R.string.permanent_confirm:R.string.delete_confirm)
          .setMessage(list.size()+" · "+getString(R.string.bulk_scope))
          .setNegativeButton(R.string.cancel,null).setPositiveButton(android.R.string.ok,(d,w)->{
            bulkQueue=list;bulkMode=mode;bulkOffset=bulkApproved=bulkSkipped=bulkDocDone=0;nextBulk();
          }).show();
    }
    private void nextBulk(){
        if(bulkQueue==null)return;
        if(bulkOffset>=bulkQueue.size()||(bulkMode==BulkMedia.TRASH&&!PremiumAccess.allowed(this))){finishBulk();return;}
        final int token=generation;int end=Math.min(bulkQueue.size(),bulkOffset+BulkMedia.MAX_BATCH);
        List<UnifiedScan.Row> chunk=new ArrayList<>(bulkQueue.subList(bulkOffset,end));bulkOffset=end;int mode=bulkMode;
        bulkPending=true;
        worker.submit(()->{
            try{
                List<UnifiedScan.Row> media=new ArrayList<>();int localDone=0,localSkipped=0;
                for(UnifiedScan.Row row:chunk){
                    if(row.media()){media.add(row);continue;}
                    if(row.direct()&&!SharedStorage.directTrashEligible(row.item)){localSkipped++;continue;}
                    if(mode!=BulkMedia.TRASH||!PremiumAccess.allowed(this)){localSkipped++;continue;}
                    try{if(DocumentTrash.trash(this,row.item,()->Thread.currentThread().isInterrupted()||token!=generation))localDone++;else localSkipped++;}
                    catch(Exception e){localSkipped++;}
                }
                BulkMedia.Prepared prepared;if(media.isEmpty()||Build.VERSION.SDK_INT<30){prepared=new BulkMedia.Prepared();prepared.skipped=media.size();}else prepared=BulkMedia.prepare(this,media,mode,()->Thread.currentThread().isInterrupted());
                final int docDone=localDone,docSkipped=localSkipped;
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing()||bulkQueue==null||token!=generation){bulkQueue=null;bulkPending=false;return;}
                    bulkDocDone+=docDone;bulkSkipped+=prepared.skipped+docSkipped;bulkCurrent=prepared.uris.size();
                    if(bulkCurrent==0){bulkPending=false;nextBulk();return;}
                    if(mode==BulkMedia.TRASH&&!PremiumAccess.allowed(this)){bulkPending=false;finishBulk();return;}
                    try{PendingIntent request=BulkMedia.request(this,prepared.uris,mode);startIntentSenderForResult(request.getIntentSender(),51,null,0,0,0);}
                    catch(Exception e){bulkSkipped+=bulkCurrent;bulkPending=false;finishBulk();}
                });
            }catch(Exception e){runOnUiThread(()->{bulkPending=false;finishBulk();});}
        });
    }
    private void finishBulk(){
        int mode=bulkMode,approved=bulkApproved,documents=bulkDocDone,skipped=bulkQueue==null?bulkSkipped:Math.max(bulkSkipped,bulkQueue.size()-approved-documents);bulkQueue=null;bulkPending=false;selectedRows.clear();
        new AlertDialog.Builder(this).setTitle(R.string.bulk_result).setMessage(getString(R.string.bulk_approved)+": "+approved+"\n"+getString(R.string.doc_recovery)+": "+documents+"\n"+getString(R.string.skipped)+": "+skipped+(mode==BulkMedia.TRASH?"\n\n"+getString(R.string.trash_space_note):""))
          .setPositiveButton(android.R.string.ok,(d,w)->{if(mode==BulkMedia.TRASH)scanUnified();else scanUnifiedTrash();}).setCancelable(false).show();
    }
    private void toolsPage(){
        advancedScreen=false;setup=false;screen();backRoute=this::home;
        body.addView(text(getString(R.string.settings),22,GREEN));
        boolean owner=PremiumAccess.owner(this);int days=PremiumAccess.days(this);
        Button status=button(owner?getString(R.string.premium_active):days>0?getString(R.string.trial_remaining)+": "+days:getString(R.string.trial_expired),this::premiumDialog);
        status.setTextColor(GREEN);status.setMinHeight(dp(48));
        LinearLayout.LayoutParams statusParams=new LinearLayout.LayoutParams(-1,-2);statusParams.topMargin=dp(10);body.addView(status,statusParams);action(R.string.promo_code,this::premiumDialog);action(R.string.widget_add,this::pinQuickWidget);
        dashSection(R.string.dash_clean,
            tile(R.string.clean_review,R.drawable.dash_clean,true,this::reviewTemporaryFiles),
            tile(R.string.media_review,R.drawable.dash_media,true,this::scanMediaReview),
            tile(R.string.duplicates,R.drawable.dash_duplicate,true,()->{
                if(folderUri()!=null)new AlertDialog.Builder(this).setTitle(R.string.duplicates).setItems(new String[]{getString(R.string.scope_media),getString(R.string.scope_folder)},(d,i)->startScan(true,i==0?null:folderUri())).show();
                else startScan(true,null);}),
            tile(R.string.folder_scan,R.drawable.dash_folder,true,()->{if(SharedStorage.allowed())scanUnified();else requestSharedAccess();}),
            tile(R.string.social_review,R.drawable.dash_social,true,this::chooseSocialSource),
            tile(R.string.recycle,R.drawable.dash_trash,false,this::trashCenter));
        dashSection(R.string.dash_media,
            tile(R.string.photo_analysis,R.drawable.dash_media,true,this::scanPhotos),
            tile(R.string.compress_photo,R.drawable.dash_photo,true,this::chooseCompressionPhoto),
            tile(R.string.compress_video,R.drawable.dash_video,true,()->chooseAv(true)),
            tile(R.string.compress_audio,R.drawable.dash_audio,true,()->chooseAv(false)));
        dashSection(R.string.dash_device,
            tile(R.string.file_manager,R.drawable.dash_files,true,this::chooseFileTree),
            tile(R.string.device,R.drawable.dash_device,false,this::device),
            tile(R.string.apps,R.drawable.dash_apps,true,this::apps),
            tile(R.string.maintenance,R.drawable.dash_calendar,false,this::maintenancePage));
        dashSection(R.string.dash_settings,
            tile(R.string.permissions,R.drawable.dash_shield,false,this::showSetup),
            tile(R.string.shared_access,R.drawable.dash_folder,false,this::requestSharedAccess),
            tile(R.string.premium_settings,R.drawable.dash_premium,false,this::premiumDialog));
        label(R.string.offline);footer();
    }
    private void premiumAction(int res,Runnable f){
        boolean unlocked=PremiumAccess.allowed(this);
        Button v=button(getString(res)+(unlocked?"":"  🔒"),()->{if(PremiumAccess.allowed(this))f.run();else premiumDialog();});
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(8);body.addView(v,p);
    }
    private void premiumDialog(){
        if(premiumDialogOpen||isFinishing()||isDestroyed())return;
        premiumDialogOpen=true;
        boolean owner=PremiumAccess.owner(this);int days=PremiumAccess.days(this);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(20),dp(12),dp(20),dp(12));
        TextView state=text(owner?getString(R.string.premium_active):days>0?getString(R.string.trial_remaining)+": "+days:getString(R.string.trial_expired),20,GREEN);
        panel.addView(state);panel.addView(text(getString(R.string.trial_explanation),14,TEXT));
        EditText code=new EditText(this);code.setSingleLine(true);code.setHint(R.string.promo_code);
        code.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        code.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(64)});
        code.setSaveEnabled(false);
        if(!owner)panel.addView(code);
        TextView notice=text(getString(R.string.promo_notice),13,MUTED);panel.addView(notice);
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(R.string.premium_settings).setView(panel).setNegativeButton(R.string.back,null);
        if(!owner)builder.setPositiveButton(R.string.activate,null);
        AlertDialog dialog=builder.create();dialog.setOnDismissListener(d->{premiumDialogOpen=false;code.getText().clear();});
        dialog.show();
        if(!owner)dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(activating)return;
            String value=code.getText().toString();code.getText().clear();
            if(value.trim().isEmpty()){notice.setText(R.string.promo_invalid);return;}
            activating=true;v.setEnabled(false);code.setEnabled(false);notice.setText(R.string.promo_checking);
            Context app=getApplicationContext();
            new Thread(()->{
                int result=PremiumAccess.redeem(app,value);
                runOnUiThread(()->{
                    activating=false;if(isDestroyed()||isFinishing())return;
                    if(result==R.string.premium_active){if(dialog.isShowing())dialog.dismiss();home();toast(R.string.premium_active);}
                    else if(dialog.isShowing()){notice.setText(result);v.setEnabled(true);code.setEnabled(true);}
                });
            },"arinmax-owner-activation").start();
        });
    }
    private String size(long n){return n<0?getString(R.string.unknown):Formatter.formatFileSize(this,n);}
    private void toast(int r){Toast.makeText(this,r,Toast.LENGTH_SHORT).show();}
    private void error(){toast(R.string.error);}
    private void cancelJob(){generation++;if(job!=null){job.cancel(true);job=null;}}
    private void startScan(boolean duplicate,Uri u){
        final boolean advanced=duplicate||u!=null;
        if(advanced&&!PremiumAccess.allowed(this)){premiumDialog();return;}
        advancedScreen=advanced;
        if(u==null&&!anyMedia()){toast(R.string.limited);showSetup();return;}
        cancelJob();int token=generation;screen();label(R.string.scanning);label(u==null?R.string.scope_media:R.string.scope_folder);
        ProgressBar spinner=new ProgressBar(this);body.addView(spinner,new LinearLayout.LayoutParams(-1,dp(48)));
        action(R.string.cancel,()->{cancelJob();toast(R.string.cancelled);home();});
        job=worker.submit(()->{
            try{
                java.util.function.BooleanSupplier stop=()->Thread.currentThread().isInterrupted();
                LocalInventory.Result result=u==null?LocalInventory.media(this,stop):LocalInventory.folder(this,u,stop);
                if(advanced&&!PremiumAccess.allowed(this)){runOnUiThread(()->{if(token==generation&&!isDestroyed()){home();toast(R.string.trial_expired);}});return;}
                if(duplicate)LocalInventory.duplicates(this,result,stop);
                runOnUiThread(()->{if(token==generation&&!isFinishing()&&!isDestroyed()){if(advanced&&!PremiumAccess.allowed(this)){home();toast(R.string.trial_expired);}else showResults(result,duplicate,u!=null);}});
            }catch(CancellationException ignored){}catch(Exception e){runOnUiThread(()->{if(token==generation&&!isDestroyed()){error();home();}});}
        });
    }
    private void scanCleaning(Uri u){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        advancedScreen=true;cancelJob();int token=generation;
        screen();label(R.string.scanning);label(R.string.scope_folder);
        action(R.string.cancel,()->{cancelJob();home();});
        job=worker.submit(()->{
            try{
                LocalInventory.Result result=LocalInventory.folder(this,u,()->Thread.currentThread().isInterrupted());
                runOnUiThread(()->{if(token!=generation||isDestroyed()||isFinishing())return;if(!PremiumAccess.allowed(this)){home();return;}cleanResults(result);});
            }catch(CancellationException ignored){}catch(Exception e){runOnUiThread(()->{if(token==generation&&!isDestroyed()){error();home();}});}
        });
    }
    private int kindLabel(CleanClassifier.Kind k){
        switch(k){case TEMPORARY:return R.string.temp_files;case LOG:return R.string.log_files;case APK:return R.string.apk_files;case LARGE:return R.string.large_files;default:return R.string.other_files;}
    }
    private void cleanResults(LocalInventory.Result r){
        screen();body.addView(text(getString(R.string.clean_review),22,GREEN));label(R.string.review_only);
        body.addView(text(getString(R.string.count)+": "+r.items.size(),15,TEXT));
        body.addView(text(getString(R.string.skipped)+": "+r.skipped,14,MUTED));if(r.truncated)label(R.string.cap);
        EnumMap<CleanClassifier.Kind,List<LocalInventory.Item>> groups=new EnumMap<>(CleanClassifier.Kind.class);
        for(CleanClassifier.Kind k:CleanClassifier.Kind.values())groups.put(k,new ArrayList<>());
        for(LocalInventory.Item i:r.items)groups.get(CleanClassifier.classify(i.name,i.bytes)).add(i);
        for(CleanClassifier.Kind k:CleanClassifier.Kind.values()){
            List<LocalInventory.Item> items=groups.get(k);long bytes=0;for(LocalInventory.Item i:items)if(i.bytes>=0&&Long.MAX_VALUE-bytes>=i.bytes)bytes+=i.bytes;
            body.addView(text(getString(kindLabel(k))+" · "+items.size()+" · "+size(bytes),17,GREEN));
            if(k!=CleanClassifier.Kind.OTHER){items.sort((a,b)->Long.compare(b.bytes,a.bytes));for(int j=0;j<Math.min(30,items.size());j++)body.addView(text(items.get(j).name+" · "+size(items.get(j).bytes),14,TEXT));}
        }
        body.addView(text(getString(R.string.empty_folders)+" · "+r.emptyFolders.size(),17,GREEN));
        for(int i=0;i<Math.min(30,r.emptyFolders.size());i++)body.addView(text(r.emptyFolders.get(i),13,MUTED));
        label(R.string.review_limit);action(R.string.back,this::home);footer();
    }
    private boolean photoPermission(){
        if(Build.VERSION.SDK_INT<33)return has(Manifest.permission.READ_EXTERNAL_STORAGE);
        return has(Manifest.permission.READ_MEDIA_IMAGES)||(Build.VERSION.SDK_INT>=34&&has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED));
    }
    private void scanPhotos(){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        if(!photoPermission()){toast(R.string.limited);showSetup();return;}
        advancedScreen=true;cancelJob();int token=generation;screen();
        body.addView(text(getString(R.string.photo_analysis),22,GREEN));label(R.string.scanning);label(R.string.photo_hint);
        ProgressBar spinner=new ProgressBar(this);body.addView(spinner,new LinearLayout.LayoutParams(-1,dp(48)));
        action(R.string.cancel,()->{cancelJob();home();});
        job=worker.submit(()->{
            try{
                PhotoScan.Result result=PhotoScan.run(this,()->Thread.currentThread().isInterrupted());
                runOnUiThread(()->{if(token!=generation||isDestroyed()||isFinishing())return;if(!PremiumAccess.allowed(this)){home();return;}photoResults(result);});
            }catch(CancellationException ignored){runOnUiThread(()->{if(token==generation&&!isDestroyed()){home();toast(R.string.cancelled);}});}
            catch(Exception e){runOnUiThread(()->{if(token==generation&&!isDestroyed()){error();home();}});}
        });
    }
    private void photoResults(PhotoScan.Result r){
        advancedScreen=true;screen();body.addView(text(getString(R.string.photo_analysis),22,GREEN));label(R.string.photo_hint);
        body.addView(text(getString(R.string.count)+": "+r.scanned,15,TEXT));body.addView(text(getString(R.string.skipped)+": "+r.skipped,14,MUTED));
        if(r.partial)label(R.string.photo_cap);
        if(!fullMedia())label(R.string.partial);
        photoCategory(R.string.dark_photos,r.dark);
        photoCategory(R.string.bright_photos,r.bright);
        photoCategory(R.string.soft_photos,r.soft);
        photoCategory(R.string.screenshot_photos,r.screenshots);
        body.addView(text(getString(R.string.similar_photos)+" · "+r.similar.size(),17,GREEN));
        for(int i=0;i<Math.min(25,r.similar.size());i++){
            List<PhotoScan.Entry> group=r.similar.get(i);
            final List<PhotoScan.Entry> selected=group;
            Button v=button(getString(R.string.photo_group)+" "+(i+1)+" · "+group.size(),()->showPhotoGroup(selected,r));
            body.addView(v);
        }
        if(r.similar.size()>25)label(R.string.review_limit);
        action(R.string.back,this::home);footer();
    }
    private void photoCategory(int title,List<PhotoScan.Entry> items){
        body.addView(text(getString(title)+" · "+items.size(),17,GREEN));
        for(int i=0;i<Math.min(10,items.size());i++){
            PhotoScan.Entry entry=items.get(i);
            body.addView(button(entry.item.name+" · "+size(entry.item.bytes),()->previewPhoto(entry)));
        }
        if(items.size()>10)label(R.string.review_limit);
    }
    private void showPhotoGroup(List<PhotoScan.Entry> group,PhotoScan.Result result){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        advancedScreen=true;screen();body.addView(text(getString(R.string.similar_photos),22,GREEN));label(R.string.photo_hint);
        for(int i=0;i<Math.min(30,group.size());i++){
            PhotoScan.Entry entry=group.get(i);
            body.addView(button(entry.item.name+" · "+size(entry.item.bytes),()->previewPhoto(entry)));
        }
        if(group.size()>30)label(R.string.review_limit);
        action(R.string.back,()->photoResults(result));footer();
    }
    private void previewPhoto(PhotoScan.Entry entry){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        final int token=generation;
        worker.submit(()->{
            android.graphics.Bitmap bitmap=null;
            try{
                bitmap=PhotoScan.decode(this,entry.item.uri,768);
                final android.graphics.Bitmap image=bitmap;
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing()||token!=generation||!advancedScreen||!PremiumAccess.allowed(this)){image.recycle();return;}
                    ImageView view=new ImageView(this);view.setImageBitmap(image);view.setAdjustViewBounds(true);view.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    view.setMaxHeight(dp(400));view.setContentDescription(entry.item.name);
                    AlertDialog dialog=new AlertDialog.Builder(this).setTitle(entry.item.name).setView(view).setPositiveButton(R.string.back,null).create();
                    dialog.setOnDismissListener(d->{view.setImageDrawable(null);image.recycle();});
                    dialog.show();
                });
            }catch(Exception|OutOfMemoryError e){if(bitmap!=null)bitmap.recycle();runOnUiThread(()->{if(!isDestroyed()&&token==generation)error();});}
        });
    }
    private void requestMaintenanceNotifications(){
        if(Build.VERSION.SDK_INT>=33&&!has(Manifest.permission.POST_NOTIFICATIONS)){
            requesting=true;requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},12);
        }else{
            try{startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}
            catch(Exception e){error();}
        }
    }
    private void maintenancePage(){
        Maintenance.stopIfExpired(this);advancedScreen=false;setup=false;screen();maintenanceScreen=true;
        body.addView(text(getString(R.string.maintenance),22,GREEN));label(R.string.maint_scope);
        boolean premium=PremiumAccess.allowed(this);
        int days=Maintenance.days(this);
        String schedule=days==1?getString(R.string.maint_daily):days==7?getString(R.string.maint_weekly):days==30?getString(R.string.maint_monthly):getString(R.string.maint_off);
        body.addView(text(getString(R.string.maint_schedule)+": "+schedule,16,TEXT));
        if(days!=0&&!Maintenance.scheduled(this))label(R.string.maint_schedule_missing);
        body.addView(text(getString(R.string.maint_threshold)+": "+Maintenance.threshold(this)+"%",15,TEXT));
        body.addView(text(getString(R.string.maint_notification)+": "+getString(Maintenance.notifications(this)&&Maintenance.alerts(this)?R.string.maint_on:R.string.maint_off),15,TEXT));
        if(!Maintenance.notifications(this))action(R.string.maint_notification,this::requestMaintenanceNotifications);
        if(premium){
            action(R.string.maint_settings,this::maintenanceSettings);
            action(R.string.maint_now,this::manualMaintenance);
        }else{
            label(R.string.trial_expired);action(R.string.premium_settings,this::premiumDialog);
        }
        if(days!=0)action(R.string.maint_disable,()->{if(Maintenance.configure(this,0,Maintenance.threshold(this),Maintenance.alerts(this)))maintenancePage();else error();});
        body.addView(text(getString(R.string.maint_history),19,GREEN));
        org.json.JSONArray history=Maintenance.history(this);
        if(history.length()==0)label(R.string.maint_empty);
        for(int i=0;i<history.length();i++){
            org.json.JSONObject row=history.optJSONObject(i);if(row==null)continue;
            String date=java.text.DateFormat.getDateTimeInstance().format(new Date(row.optLong("time",0)));
            body.addView(text(date+" · "+getString(row.optBoolean("automatic")?R.string.maint_auto:R.string.maint_manual),14,GREEN));
            body.addView(text(getString(R.string.maint_used)+": "+row.optInt("used")+"% · "+getString(R.string.free)+": "+size(row.optLong("free")),15,TEXT));
            if(row.optBoolean("media")){
                body.addView(text(getString(R.string.count)+": "+row.optInt("count")+" · "+size(row.optLong("bytes")),14,TEXT));
                if(row.optInt("unknown")>0)body.addView(text(getString(R.string.maint_unknown)+": "+row.optInt("unknown"),12,MUTED));
                if(row.optInt("skipped")>0)body.addView(text(getString(R.string.skipped)+": "+row.optInt("skipped"),12,MUTED));
                if(row.optBoolean("partial"))label(R.string.partial);
            }else label(R.string.maint_storage_only);
        }
        if(history.length()>0)action(R.string.maint_clear,()->new AlertDialog.Builder(this).setTitle(R.string.maint_clear).setMessage(R.string.maint_clear_info).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.maint_clear,(d,w)->{Maintenance.clear(this);maintenancePage();}).show());
        action(R.string.back,this::home);footer();
    }
    private void maintenanceSettings(){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(20),dp(8),dp(20),dp(8));
        panel.addView(text(getString(R.string.maint_schedule),16,GREEN));
        Spinner interval=new Spinner(this);ArrayAdapter<String> options=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new String[]{getString(R.string.maint_off),getString(R.string.maint_daily),getString(R.string.maint_weekly),getString(R.string.maint_monthly)});
        options.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);interval.setAdapter(options);
        int current=Maintenance.days(this);interval.setSelection(current==1?1:current==7?2:current==30?3:0);panel.addView(interval);
        panel.addView(text(getString(R.string.maint_threshold),16,GREEN));
        Spinner threshold=new Spinner(this);ArrayAdapter<String> limits=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new String[]{"80%","90%","95%"});
        limits.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);threshold.setAdapter(limits);
        threshold.setSelection(Maintenance.threshold(this)==80?0:Maintenance.threshold(this)==95?2:1);panel.addView(threshold);
        CheckBox notify=new CheckBox(this);notify.setText(R.string.maint_notify_results);notify.setChecked(Maintenance.alerts(this));panel.addView(notify);
        panel.addView(text(getString(R.string.maint_timing),13,MUTED));
        new AlertDialog.Builder(this).setTitle(R.string.maint_settings).setView(panel).setNegativeButton(R.string.cancel,null)
          .setPositiveButton(R.string.maint_save,(d,w)->{
            int days=new int[]{0,1,7,30}[interval.getSelectedItemPosition()];
            int percent=new int[]{80,90,95}[threshold.getSelectedItemPosition()];
            if(Maintenance.configure(this,days,percent,notify.isChecked())){toast(R.string.maint_saved);maintenancePage();}
            else{toast(R.string.maint_schedule_error);maintenancePage();}
          }).show();
    }
    private void manualMaintenance(){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        advancedScreen=true;cancelJob();int token=generation;screen();
        body.addView(text(getString(R.string.maintenance),22,GREEN));label(R.string.scanning);
        ProgressBar spinner=new ProgressBar(this);body.addView(spinner,new LinearLayout.LayoutParams(-1,dp(48)));
        action(R.string.cancel,()->{cancelJob();maintenancePage();});
        job=worker.submit(()->{
            try{
                java.util.function.BooleanSupplier stop=()->Thread.currentThread().isInterrupted();
                org.json.JSONObject row=Maintenance.scan(this,false,stop);
                if(!Maintenance.record(this,row,false,0,stop))throw new java.io.IOException();
                runOnUiThread(()->{if(token==generation&&!isDestroyed()&&!isFinishing()){maintenancePage();toast(R.string.maint_done);}});
            }catch(CancellationException e){compressionError(token,R.string.cancelled);}
            catch(Exception e){compressionError(token,R.string.error);}
        });
    }
    private void chooseFileTree(){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        new AlertDialog.Builder(this).setTitle(R.string.file_manager).setMessage(R.string.file_scope)
          .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.folder,(d,w)->openFilePicker(41)).show();
    }
    private void openFilePicker(int request){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        try{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivityForResult(i,request);
        }catch(Exception e){pendingFiles=null;error();}
    }
    private void filePickerResult(int req,int result,Intent data){
        List<LocalInventory.Item> files=pendingFiles;int op=pendingFileOp;pendingFiles=null;
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        if(!PremiumAccess.allowed(this)){home();premiumDialog();return;}
        Uri uri=data.getData();
        if(!LocalInventory.LOCAL_DOCUMENTS.equals(uri.getAuthority())||!android.provider.DocumentsContract.isTreeUri(uri)){toast(R.string.local_only);return;}
        boolean read=(data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0,write=(data.getFlags()&Intent.FLAG_GRANT_WRITE_URI_PERMISSION)!=0;
        if(!read){toast(R.string.limited);return;}
        if(req==41){fileTree=uri;fileWritable=write;scanFileTree();return;}
        if(!write||files==null||files.isEmpty()){toast(R.string.file_write_needed);return;}
        if(op==2){
            new AlertDialog.Builder(this).setTitle(R.string.file_move).setMessage(files.size()+" · "+getString(R.string.file_move_info))
              .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.file_move,(d,w)->runFileOperation(op,files,uri,null)).show();
        }else runFileOperation(op,files,uri,null);
    }
    private void scanFileTree(){
        if(!PremiumAccess.allowed(this)){home();premiumDialog();return;}
        if(fileTree==null){chooseFileTree();return;}
        Uri selected=fileTree;archiveSelection.clear();fileInventory=null;
        advancedScreen=true;cancelJob();int token=generation;screen();
        body.addView(text(getString(R.string.file_manager),22,GREEN));label(R.string.scanning);
        action(R.string.cancel,()->{cancelJob();home();});
        job=worker.submit(()->{
            try{
                LocalInventory.Result r=LocalInventory.folder(this,selected,()->Thread.currentThread().isInterrupted());
                r.items.sort((a,b)->{int order=a.name.compareToIgnoreCase(b.name);return order!=0?order:a.uri.toString().compareTo(b.uri.toString());});
                runOnUiThread(()->{if(token!=generation||isDestroyed()||isFinishing())return;if(!PremiumAccess.allowed(this)){home();return;}fileInventory=r;filePage("",0);});
            }catch(CancellationException ignored){}catch(Exception e){compressionError(token,R.string.error);}
        });
    }
    private void filePage(String query,int page){
        if(!PremiumAccess.allowed(this)){home();premiumDialog();return;}
        if(fileInventory==null){scanFileTree();return;}
        advancedScreen=true;screen();body.addView(text(getString(R.string.file_manager),22,GREEN));label(R.string.file_scope);
        body.addView(text(android.provider.DocumentsContract.getTreeDocumentId(fileTree),13,MUTED));
        if(!fileWritable)label(R.string.file_readonly);
        List<LocalInventory.Item> items=new ArrayList<>();
        String q=query.trim().toLowerCase(Locale.ROOT);
        for(LocalInventory.Item item:fileInventory.items)if(q.isEmpty()||item.name.toLowerCase(Locale.ROOT).contains(q))items.add(item);
        body.addView(text(getString(R.string.count)+": "+items.size()+" / "+fileInventory.items.size(),15,TEXT));
        body.addView(text(getString(R.string.skipped)+": "+fileInventory.skipped,14,MUTED));
        if(fileInventory.truncated)label(R.string.cap);
        action(R.string.file_search,()->{
            EditText field=new EditText(this);field.setSingleLine(true);field.setText(query);field.setHint(R.string.file_search);
            new AlertDialog.Builder(this).setTitle(R.string.file_search).setView(field).setNegativeButton(R.string.cancel,null)
              .setPositiveButton(R.string.file_search,(d,w)->filePage(field.getText().toString(),0)).show();
        });
        action(R.string.file_zip,()->{
            if(archiveSelection.isEmpty()){toast(R.string.file_select);return;}
            selectTarget(3,new ArrayList<>(archiveSelection.values()));
        });
        TextView count=text(getString(R.string.file_selected)+": "+archiveSelection.size()+" / 100",14,GREEN);body.addView(count);
        int from=page*30,to=Math.min(items.size(),from+30);
        if(to>from)body.addView(text((from+1)+"–"+to+" / "+items.size(),14,MUTED));
        for(int i=from;i<to;i++){
            LocalInventory.Item item=items.get(i);
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
            CheckBox check=new CheckBox(this);check.setContentDescription(getString(R.string.file_select)+" "+item.name);check.setChecked(archiveSelection.containsKey(item.uri));check.setEnabled(item.bytes>=0&&item.bytes<=FilePolicy.MAX_ZIP);
            check.setOnCheckedChangeListener((v,checked)->{
                if(checked&&archiveSelection.size()>=FilePolicy.MAX_ZIP_FILES&&!archiveSelection.containsKey(item.uri)){v.setChecked(false);toast(R.string.file_limits);return;}
                if(checked)archiveSelection.put(item.uri,item);else archiveSelection.remove(item.uri);
                count.setText(getString(R.string.file_selected)+": "+archiveSelection.size()+" / 100");
            });
            row.addView(check,new LinearLayout.LayoutParams(-2,-2));
            Button file=button(item.name+" · "+size(item.bytes),()->fileActions(item));row.addView(file,new LinearLayout.LayoutParams(0,-2,1));
            body.addView(row);
        }
        if(page>0)action(R.string.prev_page,()->filePage(query,page-1));
        if(to<items.size())action(R.string.next_page,()->filePage(query,page+1));
        action(R.string.folder,this::chooseFileTree);action(R.string.back,this::home);footer();
    }
    private void fileActions(LocalInventory.Item item){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        ArrayList<String> labels=new ArrayList<>();ArrayList<Integer> ops=new ArrayList<>();
        labels.add(getString(R.string.file_copy));ops.add(1);
        if(fileWritable){labels.add(getString(R.string.file_move));ops.add(2);labels.add(getString(R.string.file_rename));ops.add(4);}
        labels.add(getString(R.string.file_share));ops.add(5);
        new AlertDialog.Builder(this).setTitle(item.name+" · "+size(item.bytes)).setItems(labels.toArray(new String[0]),(d,i)->{
            int op=ops.get(i);
            if(op==4)renameFile(item);else if(op==5)shareFile(item);else selectTarget(op,Collections.singletonList(item));
        }).show();
    }
    private void selectTarget(int op,List<LocalInventory.Item> items){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        long total=0;
        long max=op==3?FilePolicy.MAX_ZIP:FilePolicy.MAX_COPY;
        for(LocalInventory.Item item:items){if(item.bytes<0||item.bytes>max-total){toast(R.string.file_limits);return;}total+=item.bytes;}
        new AlertDialog.Builder(this).setTitle(R.string.file_destination).setMessage(getString(R.string.file_target_info))
          .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.folder,(d,w)->{pendingFiles=new ArrayList<>(items);pendingFileOp=op;openFilePicker(42);}).show();
    }
    private void renameFile(LocalInventory.Item item){
        if(!fileWritable||!PremiumAccess.allowed(this)){toast(R.string.file_write_needed);return;}
        EditText name=new EditText(this);name.setSingleLine(true);name.setText(item.name);name.setSelectAllOnFocus(true);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});
        new AlertDialog.Builder(this).setTitle(R.string.file_rename).setView(name).setMessage(R.string.file_rename_info).setNegativeButton(R.string.cancel,null)
          .setPositiveButton(R.string.file_rename,(d,w)->{
            String n=name.getText().toString();if(!FilePolicy.safeName(n)){toast(R.string.file_name_invalid);return;}
            runFileOperation(4,Collections.singletonList(item),null,n);
          }).show();
    }
    private void shareFile(LocalInventory.Item item){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        new AlertDialog.Builder(this).setTitle(R.string.file_share).setMessage(R.string.file_share_info).setNegativeButton(R.string.cancel,null)
          .setPositiveButton(R.string.file_share,(d,w)->{
            if(!PremiumAccess.allowed(this)){premiumDialog();return;}
            try{
                Intent send=new Intent(Intent.ACTION_SEND);send.setType(item.mime.isEmpty()?"application/octet-stream":item.mime);
                send.putExtra(Intent.EXTRA_STREAM,item.uri);send.setClipData(ClipData.newRawUri(item.name,item.uri));send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(send,getString(R.string.file_share)));
            }catch(Exception e){error();}
          }).show();
    }
    private void runFileOperation(int op,List<LocalInventory.Item> items,Uri target,String rename){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        advancedScreen=true;cancelJob();int token=generation;screen();
        label(R.string.file_working);ProgressBar spinner=new ProgressBar(this);body.addView(spinner,new LinearLayout.LayoutParams(-1,dp(48)));
        if(op==1||op==3)action(R.string.cancel,()->{cancelJob();home();});
        job=worker.submit(()->{
            try{
                java.util.function.BooleanSupplier stop=()->Thread.currentThread().isInterrupted();
                String output;
                switch(op){
                    case 1:output=LocalFileManager.copy(this,items.get(0),target,stop);break;
                    case 2:{int done=0,failed=0;for(LocalInventory.Item item:items){if(stop.getAsBoolean()||!PremiumAccess.allowed(this))break;try{LocalFileManager.move(this,item,target,stop);done++;}catch(CancellationException e){break;}catch(Exception e){failed++;}}output=getString(R.string.doc_completed)+": "+done+" / "+items.size()+" · "+getString(R.string.skipped)+": "+failed;break;}
                    case 3:output=LocalFileManager.zip(this,items,target,stop);break;
                    case 4:output=LocalFileManager.rename(this,items.get(0),rename,stop);break;
                    default:throw new IllegalArgumentException();
                }
                runOnUiThread(()->{
                    if(token!=generation||isDestroyed()||isFinishing())return;
                    screen();body.addView(text(getString(R.string.file_done),22,GREEN));body.addView(text(output,16,TEXT));
                    label(op==1||op==3?R.string.file_original_kept:op==2?R.string.file_check_locations_short:R.string.file_provider_changed);
                    action(R.string.file_manager,this::scanFileTree);action(R.string.scan_all,this::scanUnified);action(R.string.back,this::home);footer();
                });
            }catch(CancellationException ignored){compressionError(token,R.string.cancelled);}
            catch(LocalFileManager.Conflict e){compressionError(token,R.string.file_conflict);}
            catch(LocalFileManager.Unsupported|SecurityException e){compressionError(token,R.string.file_unavailable);}
            catch(Exception|OutOfMemoryError e){compressionError(token,op==2||op==4?R.string.file_check_locations:R.string.file_failed);}
        });
    }
    private boolean avPermission(boolean video){
        if(Build.VERSION.SDK_INT<33)return has(Manifest.permission.READ_EXTERNAL_STORAGE);
        return video?(has(Manifest.permission.READ_MEDIA_VIDEO)||(Build.VERSION.SDK_INT>=34&&has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))):has(Manifest.permission.READ_MEDIA_AUDIO);
    }
    private void chooseAv(boolean video){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        if(Build.VERSION.SDK_INT<29){toast(R.string.av_android);return;}
        if(!avPermission(video)){toast(R.string.limited);showSetup();return;}
        advancedScreen=true;cancelJob();int token=generation;screen();
        body.addView(text(getString(video?R.string.compress_video:R.string.compress_audio),22,GREEN));label(R.string.scanning);
        action(R.string.cancel,()->{cancelJob();home();});
        job=worker.submit(()->{
            try{
                LocalInventory.Result inventory=LocalInventory.media(this,()->Thread.currentThread().isInterrupted());
                List<LocalInventory.Item> items=new ArrayList<>();
                for(LocalInventory.Item i:inventory.items)if(i.bytes>0&&i.mime.startsWith(video?"video/":"audio/"))items.add(i);
                items.sort((a,b)->Long.compare(b.bytes,a.bytes));
                runOnUiThread(()->{if(token!=generation||isDestroyed()||isFinishing())return;if(!PremiumAccess.allowed(this)){home();return;}avPage(video,items,inventory,0);});
            }catch(CancellationException ignored){}catch(Exception e){compressionError(token,R.string.error);}
        });
    }
    private void avPage(boolean video,List<LocalInventory.Item> items,LocalInventory.Result inventory,int page){
        if(!PremiumAccess.allowed(this)){home();premiumDialog();return;}
        advancedScreen=true;screen();body.addView(text(getString(video?R.string.compress_video:R.string.compress_audio),22,GREEN));
        label(R.string.av_info);label(R.string.av_limits);
        body.addView(text(getString(R.string.count)+": "+items.size(),15,TEXT));
        body.addView(text(getString(R.string.skipped)+": "+inventory.skipped,14,MUTED));
        if(inventory.truncated)label(R.string.cap);if(!fullMedia())label(R.string.partial);
        int from=page*30,to=Math.min(items.size(),from+30);
        if(to>from)body.addView(text((from+1)+"–"+to+" / "+items.size(),14,MUTED));
        for(int i=from;i<to;i++){LocalInventory.Item item=items.get(i);body.addView(button(item.name+" · "+size(item.bytes),()->avOptions(item,video)));}
        if(page>0)action(R.string.prev_page,()->avPage(video,items,inventory,page-1));
        if(to<items.size())action(R.string.next_page,()->avPage(video,items,inventory,page+1));
        action(R.string.back,this::home);footer();
    }
    private void avOptions(LocalInventory.Item item,boolean video){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        String[] presets=video?new String[]{getString(R.string.compress_high)+" · 1920 px / 4 Mb/s",getString(R.string.compress_balanced)+" · 1280 px / 2 Mb/s",getString(R.string.compress_small)+" · 854 px / 0.9 Mb/s"}:new String[]{getString(R.string.compress_high)+" · 128 kb/s",getString(R.string.compress_balanced)+" · 96 kb/s",getString(R.string.compress_small)+" · 64 kb/s"};
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(20),dp(10),dp(20),dp(10));
        panel.addView(text(item.name+" · "+size(item.bytes),16,TEXT));panel.addView(text(getString(R.string.compress_quality),14,GREEN));
        Spinner spinner=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,presets);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);spinner.setAdapter(adapter);spinner.setSelection(1);panel.addView(spinner);
        panel.addView(text(getString(R.string.av_info),13,MUTED));panel.addView(text(getString(R.string.av_limits),13,MUTED));
        new AlertDialog.Builder(this).setTitle(video?R.string.compress_video:R.string.compress_audio).setView(panel).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.compress_save,(d,w)->runAv(item,video,spinner.getSelectedItemPosition())).show();
    }
    private void runAv(LocalInventory.Item item,boolean video,int preset){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        advancedScreen=true;cancelJob();int token=generation;screen();label(R.string.compress_working);
        ProgressBar spinner=new ProgressBar(this);body.addView(spinner,new LinearLayout.LayoutParams(-1,dp(48)));
        action(R.string.cancel,()->{cancelJob();home();});
        job=worker.submit(()->{
            try{
                AvCompression.Result result=AvCompression.compress(this,item,video,preset,()->Thread.currentThread().isInterrupted());
                runOnUiThread(()->{if(token!=generation||isDestroyed()||isFinishing())return;if(!PremiumAccess.allowed(this)){home();return;}avResult(result,video);});
            }catch(CancellationException e){compressionError(token,R.string.cancelled);}
            catch(AvCompression.NotSmaller e){compressionError(token,R.string.av_not_smaller);}
            catch(AvCompression.UnsupportedMedia e){compressionError(token,R.string.av_unsupported);}
            catch(Exception|OutOfMemoryError e){compressionError(token,R.string.av_failed);}
        });
    }
    private void avResult(AvCompression.Result result,boolean video){
        if(!PremiumAccess.allowed(this)){home();return;}
        advancedScreen=true;screen();body.addView(text(getString(R.string.compress_complete),22,GREEN));
        body.addView(text(getString(R.string.compress_original)+": "+size(result.before),17,TEXT));
        body.addView(text(getString(R.string.compress_output)+": "+size(result.after),17,TEXT));
        body.addView(text(getString(R.string.compress_reduction)+": "+CompressionOptions.savingPercent(result.before,result.after)+"%",22,GREEN));
        long seconds=result.duration/1000000L;
        body.addView(text(getString(R.string.av_duration)+": "+String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60),14,MUTED));
        if(video)body.addView(text(result.width+" × "+result.height+" px",14,MUTED));
        body.addView(text(result.path,14,TEXT));label(R.string.av_preserved);
        action(video?R.string.compress_video:R.string.compress_audio,()->chooseAv(video));action(R.string.back,this::home);footer();
    }
    private void chooseCompressionPhoto(){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        if(Build.VERSION.SDK_INT<29){toast(R.string.compress_unsupported);return;}
        if(!photoPermission()){toast(R.string.limited);showSetup();return;}
        advancedScreen=true;cancelJob();int token=generation;screen();
        body.addView(text(getString(R.string.compress_photo),22,GREEN));label(R.string.scanning);
        action(R.string.cancel,()->{cancelJob();home();});
        job=worker.submit(()->{
            try{
                LocalInventory.Result inventory=LocalInventory.media(this,()->Thread.currentThread().isInterrupted(),true);
                List<LocalInventory.Item> items=new ArrayList<>();
                for(LocalInventory.Item i:inventory.items)if(i.bytes>0&&CompressionOptions.supported(i.mime))items.add(i);
                items.sort((a,b)->Long.compare(b.bytes,a.bytes));
                runOnUiThread(()->{
                    if(token!=generation||isDestroyed()||isFinishing())return;
                    if(!PremiumAccess.allowed(this)){home();return;}
                    compressionPage(items,inventory,0);
                });
            }catch(CancellationException ignored){}catch(Exception e){runOnUiThread(()->{if(token==generation&&!isDestroyed()){error();home();}});}
        });
    }
    private void compressionPage(List<LocalInventory.Item> items,LocalInventory.Result inventory,int page){
        if(!PremiumAccess.allowed(this)){home();premiumDialog();return;}
        advancedScreen=true;screen();body.addView(text(getString(R.string.compress_photo),22,GREEN));label(R.string.compress_info);
        body.addView(text(getString(R.string.count)+": "+items.size(),15,TEXT));
        body.addView(text(getString(R.string.skipped)+": "+inventory.skipped,14,MUTED));
        if(inventory.truncated)label(R.string.cap);
        if(!fullMedia())label(R.string.partial);
        if(items.isEmpty())label(R.string.compress_no_images);
        int from=page*30,to=Math.min(items.size(),from+30);
        if(to>from)body.addView(text((from+1)+"–"+to+" / "+items.size(),14,MUTED));
        for(int i=from;i<to;i++){
            LocalInventory.Item item=items.get(i);
            body.addView(button(item.name+" · "+size(item.bytes),()->compressionOptions(item)));
        }
        if(page>0)action(R.string.prev_page,()->compressionPage(items,inventory,page-1));
        if(to<items.size())action(R.string.next_page,()->compressionPage(items,inventory,page+1));
        action(R.string.back,this::home);footer();
    }
    private void compressionOptions(LocalInventory.Item item){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(20),dp(8),dp(20),dp(12));
        panel.addView(text(item.name+" · "+size(item.bytes),16,TEXT));
        panel.addView(text(getString(R.string.compress_quality),15,GREEN));
        Spinner qualities=new Spinner(this);
        ArrayAdapter<String> qualityAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new String[]{getString(R.string.compress_high)+" (90)",getString(R.string.compress_balanced)+" (75)",getString(R.string.compress_small)+" (55)"});
        qualityAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);qualities.setAdapter(qualityAdapter);qualities.setSelection(1);panel.addView(qualities);
        panel.addView(text(getString(R.string.compress_resolution),15,GREEN));
        Spinner dimensions=new Spinner(this);ArrayAdapter<String> dimAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new String[]{"3072 px","2048 px","1280 px"});
        dimAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);dimensions.setAdapter(dimAdapter);dimensions.setSelection(1);panel.addView(dimensions);
        panel.addView(text(getString(R.string.compress_format),15,GREEN));
        Spinner formats=new Spinner(this);ArrayAdapter<String> formatAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new String[]{"WebP","JPEG"});
        formatAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);formats.setAdapter(formatAdapter);panel.addView(formats);
        panel.addView(text(getString(R.string.compress_info),13,MUTED));
        panel.addView(text(getString(R.string.compress_metadata),13,MUTED));
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        new AlertDialog.Builder(this).setTitle(R.string.compress_photo).setView(scroll).setNegativeButton(R.string.cancel,null)
          .setPositiveButton(R.string.compress_save,(d,w)->{
            int quality=new int[]{90,75,55}[qualities.getSelectedItemPosition()];
            int limit=new int[]{3072,2048,1280}[dimensions.getSelectedItemPosition()];
            runCompression(item,quality,limit,formats.getSelectedItemPosition()==0);
          }).show();
    }
    private void runCompression(LocalInventory.Item item,int quality,int limit,boolean webp){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        advancedScreen=true;cancelJob();int token=generation;screen();label(R.string.compress_working);
        ProgressBar spinner=new ProgressBar(this);body.addView(spinner,new LinearLayout.LayoutParams(-1,dp(48)));
        action(R.string.cancel,()->{cancelJob();home();});
        job=worker.submit(()->{
            try{
                PhotoCompression.Result result=PhotoCompression.compress(this,item,quality,limit,webp,()->Thread.currentThread().isInterrupted());
                runOnUiThread(()->{if(token!=generation||isDestroyed()||isFinishing())return;if(!PremiumAccess.allowed(this)){home();return;}compressionResult(result);});
            }catch(CancellationException ignored){runOnUiThread(()->{if(token==generation&&!isDestroyed()){home();toast(R.string.cancelled);}});}
            catch(PhotoCompression.NotSmaller e){compressionError(token,R.string.compress_not_smaller);}
            catch(PhotoCompression.UnsupportedImage|IllegalArgumentException e){compressionError(token,R.string.compress_invalid);}
            catch(Exception|OutOfMemoryError e){compressionError(token,R.string.error);}
        });
    }
    private void compressionError(int token,int message){
        runOnUiThread(()->{if(token==generation&&!isDestroyed()&&!isFinishing()){toast(message);home();}});
    }
    private void compressionResult(PhotoCompression.Result result){
        if(!PremiumAccess.allowed(this)){home();return;}
        advancedScreen=true;screen();body.addView(text(getString(R.string.compress_complete),22,GREEN));
        body.addView(text(getString(R.string.compress_original)+": "+size(result.before),17,TEXT));
        body.addView(text(getString(R.string.compress_output)+": "+size(result.after),17,TEXT));
        body.addView(text(getString(R.string.compress_reduction)+": "+CompressionOptions.savingPercent(result.before,result.after)+"%",22,GREEN));
        body.addView(text(result.width+" × "+result.height+" px",14,MUTED));
        body.addView(text("Pictures/ARINMAX/"+result.name,14,TEXT));label(R.string.compress_preserved);label(R.string.compress_metadata);
        action(R.string.compress_compare,()->compareCompression(result));
        action(R.string.compress_photo,this::chooseCompressionPhoto);action(R.string.back,this::home);footer();
    }
    private void compareCompression(PhotoCompression.Result result){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        int token=generation;
        worker.submit(()->{
            android.graphics.Bitmap first=null,second=null;
            try{
                first=PhotoScan.decode(this,result.original,512);second=PhotoScan.decode(this,result.output,512);
                final android.graphics.Bitmap original=first,output=second;
                runOnUiThread(()->{
                    if(token!=generation||isDestroyed()||isFinishing()||!advancedScreen||!PremiumAccess.allowed(this)){original.recycle();output.recycle();return;}
                    LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(12),dp(8),dp(12),dp(8));
                    ImageView a=new ImageView(this),b=new ImageView(this);
                    a.setImageBitmap(original);b.setImageBitmap(output);
                    for(ImageView v:new ImageView[]{a,b}){v.setAdjustViewBounds(true);v.setScaleType(ImageView.ScaleType.FIT_CENTER);}
                    panel.addView(text(getString(R.string.compress_original)+" · "+size(result.before),14,TEXT));panel.addView(a,new LinearLayout.LayoutParams(-1,dp(180)));
                    panel.addView(text(getString(R.string.compress_output)+" · "+size(result.after),14,TEXT));panel.addView(b,new LinearLayout.LayoutParams(-1,dp(180)));
                    ScrollView scroll=new ScrollView(this);scroll.addView(panel);
                    AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.compress_compare).setView(scroll).setPositiveButton(R.string.back,null).create();
                    dialog.setOnDismissListener(d->{a.setImageDrawable(null);b.setImageDrawable(null);original.recycle();output.recycle();});dialog.show();
                });
            }catch(Exception|OutOfMemoryError e){if(first!=null)first.recycle();if(second!=null)second.recycle();runOnUiThread(()->{if(token==generation&&!isDestroyed())error();});}
        });
    }
    private void chooseSocialSource(){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        if(Build.VERSION.SDK_INT<29){chooseSocialFolder();return;}
        new AlertDialog.Builder(this).setTitle(R.string.social_review)
          .setItems(new String[]{getString(R.string.scope_media),getString(R.string.scope_folder)},(d,i)->{if(i==0)scanSocial(null);else chooseSocialFolder();}).show();
    }
    private void chooseSocialFolder(){
        Uri u=folderUri();if(u==null){toast(R.string.no_folder);pickFolder();}else scanSocial(u);
    }
    private void scanSocial(Uri folder){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        if(folder==null&&!anyMedia()){toast(R.string.limited);showSetup();return;}
        advancedScreen=true;cancelJob();int token=generation;screen();
        body.addView(text(getString(R.string.social_review),22,GREEN));
        label(folder==null?R.string.scope_media:R.string.scope_folder);label(R.string.scanning);
        ProgressBar spinner=new ProgressBar(this);body.addView(spinner,new LinearLayout.LayoutParams(-1,dp(48)));
        action(R.string.cancel,()->{cancelJob();home();});
        job=worker.submit(()->{
            try{
                SocialScan.Result result=SocialScan.scan(this,folder,()->Thread.currentThread().isInterrupted());
                for(List<SocialScan.Entry> list:result.groups.values())list.sort((a,b)->Long.compare(b.item.bytes,a.item.bytes));
                runOnUiThread(()->{if(token!=generation||isDestroyed()||isFinishing())return;if(!PremiumAccess.allowed(this)){home();return;}socialResults(result);});
            }catch(CancellationException e){runOnUiThread(()->{if(token==generation&&!isDestroyed()){home();toast(R.string.cancelled);}});}
            catch(Exception e){runOnUiThread(()->{if(token==generation&&!isDestroyed()){error();home();}});}
        });
    }
    private int socialKind(SocialClassifier.Kind k){
        switch(k){case IMAGE:return R.string.social_images;case VIDEO:return R.string.social_videos;case AUDIO:return R.string.social_audio;case DOCUMENT:return R.string.social_documents;default:return R.string.other_files;}
    }
    private long socialBytes(List<SocialScan.Entry> entries){
        long n=0;for(SocialScan.Entry e:entries)if(e.item.bytes>=0&&Long.MAX_VALUE-n>=e.item.bytes)n+=e.item.bytes;return n;
    }
    private void socialResults(SocialScan.Result result){
        if(!PremiumAccess.allowed(this)){home();premiumDialog();return;}
        advancedScreen=true;screen();body.addView(text(getString(R.string.social_review),22,GREEN));
        label(result.folderSource?R.string.scope_folder:R.string.scope_media);label(R.string.social_hint);
        if(result.folderSource)label(R.string.social_folder_readonly);else if(!fullMedia())label(R.string.partial);
        body.addView(text(getString(R.string.count)+": "+result.examined,15,TEXT));
        body.addView(text(getString(R.string.social_matched)+": "+result.count()+" · "+size(result.bytes()),17,GREEN));
        body.addView(text(getString(R.string.social_unmatched)+": "+result.unmatched,14,MUTED));
        body.addView(text(getString(R.string.skipped)+": "+result.skipped,14,MUTED));
        if(result.partial)label(R.string.cap);
        if(result.count()==0)label(R.string.social_no_match);
        for(SocialClassifier.Brand brand:SocialClassifier.Brand.values()){
            List<SocialScan.Entry> list=result.groups.get(brand);
            if(!list.isEmpty())body.addView(button(brand.label+" · "+list.size()+" · "+size(socialBytes(list)),()->socialBrand(result,brand)));
        }
        action(R.string.back,this::home);footer();
    }
    private void socialBrand(SocialScan.Result result,SocialClassifier.Brand brand){
        if(!PremiumAccess.allowed(this)){home();premiumDialog();return;}
        advancedScreen=true;screen();body.addView(text(brand.label,22,GREEN));label(R.string.social_hint);
        List<SocialScan.Entry> entries=result.groups.get(brand);
        for(SocialClassifier.Kind kind:SocialClassifier.Kind.values()){
            List<SocialScan.Entry> group=new ArrayList<>();for(SocialScan.Entry e:entries)if(e.kind==kind)group.add(e);
            if(!group.isEmpty())body.addView(button(getString(socialKind(kind))+" · "+group.size()+" · "+size(socialBytes(group)),()->socialPage(result,brand,kind,group,0)));
        }
        action(R.string.back,()->socialResults(result));footer();
    }
    private void socialPage(SocialScan.Result result,SocialClassifier.Brand brand,SocialClassifier.Kind kind,List<SocialScan.Entry> entries,int page){
        if(!PremiumAccess.allowed(this)){home();premiumDialog();return;}
        advancedScreen=true;screen();body.addView(text(brand.label+" · "+getString(socialKind(kind)),20,GREEN));
        label(result.folderSource?R.string.social_folder_readonly:R.string.media_review_info);
        int from=page*30,to=Math.min(entries.size(),from+30);
        body.addView(text((from+1)+"–"+to+" / "+entries.size(),14,MUTED));
        for(int i=from;i<to;i++){
            SocialScan.Entry entry=entries.get(i);LocalInventory.Item item=entry.item;
            body.addView(text(item.name+" · "+size(item.bytes),15,TEXT));body.addView(text(entry.folder,12,MUTED));
            if(!result.folderSource&&Build.VERSION.SDK_INT>=30&&item.bytes>=0)action(R.string.move_trash,()->confirmMedia(item,false));
        }
        if(!result.folderSource&&Build.VERSION.SDK_INT<30)label(R.string.trash_unsupported);
        if(page>0)action(R.string.prev_page,()->socialPage(result,brand,kind,entries,page-1));
        if(to<entries.size())action(R.string.next_page,()->socialPage(result,brand,kind,entries,page+1));
        action(R.string.back,()->socialBrand(result,brand));footer();
    }
    private void scanMediaReview(){scanRecoverable(false);}
    private void scanTrash(){scanRecoverable(true);}
    private void scanRecoverable(boolean restore){
        if(!restore&&!PremiumAccess.allowed(this)){premiumDialog();return;}
        if(Build.VERSION.SDK_INT<30){toast(R.string.trash_unsupported);return;}
        if(!anyMedia()){toast(R.string.limited);showSetup();return;}
        advancedScreen=!restore;cancelJob();int token=generation;screen();label(R.string.scanning);
        action(R.string.cancel,()->{cancelJob();home();});
        job=worker.submit(()->{
            try{
                java.util.function.BooleanSupplier stop=()->Thread.currentThread().isInterrupted();
                LocalInventory.Result result=restore?MediaTrash.trashed(this,stop):LocalInventory.media(this,stop);
                result.items.sort((a,b)->Long.compare(b.bytes,a.bytes));
                runOnUiThread(()->{if(token!=generation||isDestroyed()||isFinishing())return;if(!restore&&!PremiumAccess.allowed(this)){home();return;}recoverableResults(result,restore);});
            }catch(CancellationException ignored){}catch(Exception e){runOnUiThread(()->{if(token==generation&&!isDestroyed()){error();home();}});}
        });
    }
    private void recoverableResults(LocalInventory.Result r,boolean restore){
        screen();body.addView(text(getString(restore?R.string.recycle:R.string.media_review),22,GREEN));
        label(restore?R.string.trash_limit:R.string.media_review_info);if(!fullMedia())label(R.string.partial);
        body.addView(text(getString(R.string.count)+": "+r.items.size(),15,TEXT));body.addView(text(getString(R.string.skipped)+": "+r.skipped,14,MUTED));
        if(r.truncated)label(R.string.cap);
        long last=prefs().getLong("last_media_action",0);
        if(last>0)body.addView(text(getString(R.string.last_operation)+": "+getString(prefs().getBoolean("last_restore",false)?R.string.restore:R.string.move_trash)+" · "+java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT,getResources().getConfiguration().getLocales().get(0)).format(new Date(last)),13,MUTED));
        for(int i=0;i<Math.min(100,r.items.size());i++){
            LocalInventory.Item item=r.items.get(i);
            body.addView(text(item.name+" · "+size(item.bytes),14,TEXT));
            if(item.bytes>=0)action(restore?R.string.restore:R.string.move_trash,()->confirmMedia(item,restore));
        }
        if(r.items.size()>100)label(R.string.review_limit);
        action(R.string.back,this::home);footer();
    }
    private void confirmMedia(LocalInventory.Item item,boolean restore){
        if(trashPending)return;
        if(!restore&&!PremiumAccess.allowed(this)){premiumDialog();return;}
        new AlertDialog.Builder(this).setTitle(restore?R.string.restore:R.string.move_trash)
          .setMessage(item.name+" · "+size(item.bytes)+"\n\n"+getString(restore?R.string.trash_limit:R.string.media_review_info))
          .setNegativeButton(R.string.cancel,null).setPositiveButton(restore?R.string.restore:R.string.move_trash,(d,w)->{
            if(trashPending)return;
            if(!restore&&!PremiumAccess.allowed(this)){premiumDialog();return;}
            trashPending=true;restorePending=restore;int token=generation;
            worker.submit(()->{
                try{
                    PendingIntent request=MediaTrash.request(this,item,!restore);
                    runOnUiThread(()->{
                        if(isDestroyed()||isFinishing()||token!=generation){trashPending=false;return;}
                        if(!restore&&!PremiumAccess.allowed(this)){trashPending=false;premiumDialog();return;}
                        try{startIntentSenderForResult(request.getIntentSender(),30,null,0,0,0);trashLaunched=true;}catch(Exception e){trashPending=false;trashLaunched=false;toast(R.string.trash_changed);}
                    });
                }catch(Exception e){runOnUiThread(()->{trashPending=false;if(!isDestroyed())toast(R.string.trash_changed);});}
            });
          }).show();
    }
    private void showResults(LocalInventory.Result r,boolean duplicate,boolean folder){
        screen();body.addView(text(getString(R.string.results),22,GREEN));label(folder?R.string.scope_folder:R.string.scope_media);
        if(!folder&&!fullMedia())label(R.string.partial);
        body.addView(text(getString(R.string.count)+": "+r.items.size(),16,TEXT));
        body.addView(text(getString(R.string.size)+": "+size(r.bytes()),16,TEXT));
        body.addView(text(getString(R.string.skipped)+": "+r.skipped,14,MUTED));
        if(r.truncated)label(R.string.cap);label(R.string.readonly);
        if(duplicate){
            body.addView(text(getString(R.string.groups)+": "+r.duplicates.size(),18,GREEN));
            int displayed=0;for(List<LocalInventory.Item> group:r.duplicates){
                if(displayed++>=100)break;
                body.addView(text("• "+size(group.get(0).bytes)+" × "+group.size(),15,GREEN));
                int n=0;for(LocalInventory.Item i:group){if(n++>=20)break;body.addView(text(i.name,14,TEXT));}
            }
        }else{
            body.addView(text(getString(R.string.largest)+" (50)",18,GREEN));
            r.items.sort((a,b)->Long.compare(b.bytes,a.bytes));
            for(int i=0;i<Math.min(50,r.items.size());i++){LocalInventory.Item item=r.items.get(i);body.addView(text(item.name+" · "+size(item.bytes),14,TEXT));}
        }
        action(R.string.back,this::home);footer();
    }
    private void device(){
        advancedScreen=false;screen();body.addView(text(getString(R.string.device),22,GREEN));
        Intent battery=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if(battery!=null){
            int level=battery.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=battery.getIntExtra(BatteryManager.EXTRA_SCALE,-1);
            int temp=battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,Integer.MIN_VALUE),volts=battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE,-1);
            body.addView(text(getString(R.string.battery)+": "+(level>=0&&scale>0?Math.round(100f*level/scale)+"%":getString(R.string.unknown)),17,TEXT));
            body.addView(text(getString(R.string.temperature)+": "+(temp!=Integer.MIN_VALUE?String.format(getResources().getConfiguration().getLocales().get(0),"%.1f °C",temp/10f):getString(R.string.unknown)),16,TEXT));
            body.addView(text(getString(R.string.voltage)+": "+(volts>0?volts+" mV":getString(R.string.unknown)),16,TEXT));
        }
        ActivityManager am=getSystemService(ActivityManager.class);ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();if(am!=null){am.getMemoryInfo(m);body.addView(text(getString(R.string.ram)+": "+size(m.availMem)+" / "+size(m.totalMem),16,TEXT));}
        body.addView(text(Build.MANUFACTURER+" "+Build.MODEL,16,TEXT));body.addView(text(getString(R.string.android)+": "+Build.VERSION.RELEASE,16,TEXT));body.addView(text(String.join(", ",Build.SUPPORTED_ABIS),14,MUTED));
        action(R.string.back,this::home);footer();
    }
    private void apps(){
        if(!PremiumAccess.allowed(this)){premiumDialog();return;}
        advancedScreen=true;
        if(!usageAllowed()){toast(R.string.limited);showSetup();return;}
        screen();body.addView(text(getString(R.string.apps),22,GREEN));label(R.string.seven_days);
        try{
            UsageStatsManager m=getSystemService(UsageStatsManager.class);long now=System.currentTimeMillis();
            Map<String,UsageStats> map=m.queryAndAggregateUsageStats(now-7L*24*60*60*1000,now);
            ArrayList<UsageStats> list=new ArrayList<>(map.values());list.sort((a,b)->Long.compare(b.getTotalTimeInForeground(),a.getTotalTimeInForeground()));
            for(int i=0;i<Math.min(100,list.size());i++){UsageStats x=list.get(i);body.addView(text(x.getPackageName()+" · "+x.getTotalTimeInForeground()/60000+" "+getString(R.string.minutes),14,TEXT));}
        }catch(Exception e){label(R.string.error);}
        action(R.string.back,this::home);footer();
    }
    @Override public void onBackPressed(){if(cacheBusy||bulkPending||bulkQueue!=null){toast(R.string.bulk_busy);return;}Runnable route=backRoute;cancelJob();if(route!=null){route.run();return;}if(setup&&!prefs().getBoolean("setup_done",false))super.onBackPressed();else if(setup||!atHome){home();}else super.onBackPressed();}
}
