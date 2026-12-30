package com.rasaser.free.aianatomy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.content.ContentResolver;
import java.io.*;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public class MainActivity extends Activity {
    private static final int BG=0xff0B111B,CARD=0xff142131,FIELD=0xff0D1826,LINE=0xff2B4055,INK=0xffEDF4FC,MUTED=0xffA6B9CC,BLUE=0xff76BFFF,GREEN=0xff7DE3B5;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService executor=Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private LinearLayout shell,content,nav,projectList,jobPanel;
    private FrameLayout page;
    private TextView connection,noticeView,metrics,jobState;
    private EditText prompt,speech,server,credential,archive;
    
    private CheckBox remember;
    private ImageView brandImage;
    private LinearLayout referencesPanel,productionPanel;
    private ProgressBar productionProgress;
    private TextView productionPercent,productionState;
    private LinearLayout playbackPanel;
    private VideoView player;
    private final LinkedHashSet<String> referenceUris=new LinkedHashSet<>();
    private int refPage=0;
    private static final int PICK_REFS=1201,PICK_LOGO=1202,PICK_RESULT=1203,SAVE_RESULT=1204;
    private int draftAspect=0,draftOutput=1;
    private boolean fileBusy=false,autoAttempted=false;
    private String playbackFingerprint="",pendingResultJob="",pendingResultHash="",pendingResultName="";
    private long pendingResultBytes=0;
    private File verifiedFile,exportSource;
    private String verifiedJob="",verifiedHash="";
    private long verifiedBytes=0;
    private Switch chain,upscale;
    private String draftPrompt="",draftSpeech="",host="",key="",selected="",message="";
    private int draftDuration=1,draftRes=0,draftAudio=0,draftLang=0,draftVoice=0,tab=0;
    private boolean draftPhysics=true,draftChain=true,draftUpscale=false,busy=false,active=false,destroyed=false;
    private JSONArray jobs=new JSONArray();
    private JSONObject detail,monitor;
    private String cursor="";
    private final Runnable tick=new Runnable(){public void run(){if(active&&(tab==0||tab==1)&&linked()&&!busy&&!selected.isEmpty())readJob(selected,true);if(active)ui.postDelayed(this,15000);}};

    @Override public void onCreate(Bundle state){
        super.onCreate(state);prefs=getSharedPreferences("studio_private_local",MODE_PRIVATE);loadDraft();
        shell=new LinearLayout(this);shell.setOrientation(LinearLayout.VERTICAL);shell.setBackgroundColor(BG);
        shell.setOnApplyWindowInsetsListener((v,i)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());android.graphics.Insets ime=i.getInsets(WindowInsets.Type.ime());v.setPadding(bars.left,bars.top,bars.right,Math.max(bars.bottom,ime.bottom));}else{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());}return i;});
        setContentView(shell);
        LinearLayout header=vertical();header.setPadding(dp(20),dp(16),dp(20),dp(9));
        LinearLayout brand=new LinearLayout(this);brand.setGravity(Gravity.CENTER_VERTICAL);
        brandImage=new ImageView(this);brandImage.setScaleType(ImageView.ScaleType.FIT_CENTER);brandImage.setContentDescription("AIANATOMY logosu");
        LinearLayout.LayoutParams logoSize=new LinearLayout.LayoutParams(dp(53),dp(53));logoSize.rightMargin=dp(12);brand.addView(brandImage,logoSize);refreshLogo();
        LinearLayout brandText=vertical();TextView title=label("AIANATOMY",25,INK,true);title.setLetterSpacing(.035f);brandText.addView(title);
        TextView subtitle=label("STUDIO PRO  /  MOBILE",10,BLUE,true);subtitle.setLetterSpacing(.12f);brandText.addView(subtitle);brand.addView(brandText);header.addView(brand);
        connection=label("Çevrimdışı · taslak düzenleyebilirsiniz",12,MUTED,false);header.addView(connection);shell.addView(header);
        page=new FrameLayout(this);shell.addView(page,new LinearLayout.LayoutParams(-1,0,1));
        noticeView=label("",12,BLUE,false);noticeView.setPadding(dp(20),dp(5),dp(20),dp(5));noticeView.setVisibility(View.GONE);shell.addView(noticeView);
        nav=new LinearLayout(this);nav.setOrientation(LinearLayout.HORIZONTAL);nav.setPadding(dp(10),dp(5),dp(10),dp(8));nav.setBackgroundColor(CARD);shell.addView(nav,new LinearLayout.LayoutParams(-1,-2));
        render(0);
        if(SecureSettings.saved(prefs)&&prefs.getBoolean("auto_connect",false)){
            ui.post(()->{if(autoAttempted||busy||destroyed)return;autoAttempted=true;String h=prefs.getString(SecureSettings.ENDPOINT,"");
                try{connectStored(h,SecureSettings.read(prefs,h),true,false);}catch(Exception e){announce("Kayıtlı anahtar açılamadı. Ayarlar'dan tekrar girin.");}});
        }
    }
    @Override protected void onStart(){super.onStart();active=true;ui.removeCallbacks(tick);ui.postDelayed(tick,15000);}
    @Override protected void onPause(){capture();storeDraft();if(player!=null&&player.isPlaying())player.pause();super.onPause();}
    @Override protected void onStop(){active=false;ui.removeCallbacks(tick);super.onStop();}
    @Override protected void onDestroy(){destroyed=true;key="";ui.removeCallbacksAndMessages(null);executor.shutdownNow();super.onDestroy();}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private TextView label(String s,float size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setIncludeFontPadding(true);return t;}
    private GradientDrawable bg(int fill,int stroke,int radius){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    private void space(LinearLayout l,int n){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(-1,dp(n)));}
    private void section(LinearLayout l,String name,String sub){l.addView(label(name,20,INK,true));if(!sub.isEmpty())l.addView(label(sub,13,MUTED,false));space(l,10);}
    private LinearLayout card(LinearLayout l){LinearLayout c=vertical();c.setPadding(dp(16),dp(14),dp(16),dp(16));c.setBackground(bg(CARD,LINE,20));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);l.addView(c,p);return c;}
    private void fieldLabel(LinearLayout l,String name){TextView t=label(name,13,MUTED,true);l.addView(t);space(l,4);}
    private EditText edit(LinearLayout l,String hint,String value,int lines,int type){EditText e=new EditText(this);e.setTextColor(INK);e.setHintTextColor(MUTED);e.setTextSize(15);e.setBackground(bg(FIELD,LINE,12));e.setPadding(dp(12),dp(12),dp(12),dp(12));e.setInputType(type);e.setMinLines(lines);e.setGravity(lines>1?Gravity.TOP:Gravity.CENTER_VERTICAL);e.setHint(hint);e.setText(value);e.setSaveEnabled(false);l.addView(e,new LinearLayout.LayoutParams(-1,-2));space(l,10);return e;}
    private Spinner choose(LinearLayout l,String[] choices,int selection){Spinner s=new Spinner(this,Spinner.MODE_DROPDOWN);ArrayAdapter<String>a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,choices);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setSelection(Math.max(0,Math.min(selection,choices.length-1)));s.setBackground(bg(FIELD,LINE,12));s.setPadding(dp(10),0,dp(10),0);l.addView(s,new LinearLayout.LayoutParams(-1,dp(50)));space(l,10);return s;}
    private Switch toggle(LinearLayout l,String text,boolean checked){Switch s=new Switch(this);s.setText(text);s.setTextColor(INK);s.setTextSize(14);s.setChecked(checked);s.setMinHeight(dp(48));l.addView(s,new LinearLayout.LayoutParams(-1,-2));return s;}
    private TextView button(LinearLayout l,String text,boolean primary,Runnable click){Button b=new Button(this);b.setText(text);b.setTextColor(primary?BG:INK);b.setTextSize(15);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setAllCaps(false);b.setStateListAnimator(null);b.setGravity(Gravity.CENTER);b.setPadding(dp(12),dp(11),dp(12),dp(11));b.setMinHeight(dp(48));b.setBackground(bg(primary?BLUE:FIELD,primary?0:LINE,14));b.setClickable(true);b.setFocusable(true);b.setOnClickListener(v->click.run());LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(7);l.addView(b,p);return b;}
    private void render(int next){capture();storeDraft();if(player!=null){player.stopPlayback();player=null;}tab=next;prompt=speech=null;server=credential=archive=null;jobPanel=projectList=null;metrics=jobState=null;
        referencesPanel=productionPanel=playbackPanel=null;productionPercent=productionState=null;productionProgress=null;playbackFingerprint="";
        page.removeAllViews();ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);content=vertical();content.setPadding(dp(18),dp(7),dp(18),dp(20));scroll.addView(content,new ScrollView.LayoutParams(-1,-2));page.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        nav.removeAllViews();String[] names={"Stüdyo","Projeler","Ayarlar"};for(int i=0;i<3;i++){final int n=i;TextView item=label(names[i],14,i==tab?BG:MUTED,true);item.setGravity(Gravity.CENTER);item.setMinHeight(dp(50));item.setBackground(bg(i==tab?BLUE:CARD,0,13));item.setOnClickListener(v->{capture();render(n);if(n==1&&linked()&&!busy)loadProjects(false);});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(50),1);lp.setMargins(dp(3),0,dp(3),0);nav.addView(item,lp);}
        updateConnection();if(next==0)studio();if(next==1)projects();if(next==2)settings();
    }
    private LinearLayout row(LinearLayout parent){
        LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);parent.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;
    }
    private void chipStyle(TextView v,boolean checked){v.setBackground(bg(checked?BLUE:FIELD,checked?0:LINE,12));v.setTextColor(checked?BG:INK);v.setSelected(checked);}
    private void chips(LinearLayout parent,String[] names,int initial,Consumer<Integer> select){
        LinearLayout r=row(parent);List<TextView> views=new ArrayList<>();
        for(int i=0;i<names.length;i++){final int n=i;TextView v=label(names[i],13,INK,true);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(49));v.setPadding(dp(4),dp(6),dp(4),dp(6));v.setFocusable(true);v.setClickable(true);v.setContentDescription(names[i]);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),dp(3),dp(3),dp(3));r.addView(v,lp);views.add(v);chipStyle(v,i==initial);
            v.setOnClickListener(w->{for(int j=0;j<views.size();j++)chipStyle(views.get(j),j==n);select.accept(n);capture();storeDraft();});
        }
    }
    private void studio(){
        section(content,"Yeni üretim","");
        LinearLayout a=card(content);fieldLabel(a,"ANLATIM METNİ");
        speech=edit(a,"Seslendirilecek metni yazın veya yapıştırın…",draftSpeech,4,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        characterCounter(a,speech,40000);button(a,"Panodan yapıştır",false,()->{if(pasteInto(speech,40000)){capture();storeDraft();}});
        fieldLabel(a,"SES DİLİ");
        chips(a,new String[]{"TR  Türkçe","EN  İngilizce"},draftLang,i->draftLang=i);
        fieldLabel(a,"SES TÜRÜ");
        chips(a,new String[]{"♀  Kadın","♂  Erkek","♪  Sessiz"},draftAudio==0?2:draftVoice,i->{draftAudio=i==2?0:1;if(i!=2)draftVoice=i;});
        a.addView(label("Türkçe kadın EMA • İngilizce kadın/erkek Kokoro. Türkçe erkek sesi mevcut motorda henüz yok.",11,MUTED,false));
        LinearLayout c=card(content);fieldLabel(c,"SAHNE PROMPTU");
        prompt=edit(c,"Sahneyi, karakterleri, hareketi, ortamı ve kamerayı tarif edin…",draftPrompt,5,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        characterCounter(c,prompt,4000);
        LinearLayout actions=row(c);TextView paste=button(actions,"Yapıştır",false,()->{if(pasteInto(prompt,4000)){capture();storeDraft();}});
        TextView expand=button(actions,"Geniş düzenle",false,this::openPromptEditor);
        for(TextView b:new TextView[]{paste,expand}){LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(0,-2,1);l.setMargins(dp(3),dp(5),dp(3),dp(6));b.setLayoutParams(l);}
        fieldLabel(c,"SÜRE");
        chips(c,new String[]{"30 sn","60 sn","120 sn"},Math.max(0,draftDuration-1),i->draftDuration=i+1);
        fieldLabel(c,"ÇÖZÜNÜRLÜK");
        chips(c,new String[]{"1080p","2K","4K"},draftRes,i->draftRes=i);
        fieldLabel(c,"GÖRSEL STİL");
        chips(c,new String[]{"🎬 Sinematik","Gerçekçi fizik"},draftPhysics?1:0,i->draftPhysics=i==1);
        fieldLabel(c,"GÖRÜNTÜ FORMATI");
        chips(c,new String[]{"▯  9:16","▭  16:9"},draftAspect,i->draftAspect=i);
        fieldLabel(c,"REFERANS GÖRSELLER");
        button(c,"＋  Resim ekle",false,()->pickImages(false));
        referencesPanel=vertical();c.addView(referencesPanel);paintReferences();
        fieldLabel(c,"ÇIKTI TÜRÜ");
        chips(c,new String[]{"▧  Resim","▷  Video"},draftOutput,i->draftOutput=i);
        c.addView(label("16:9, resim üretimi ve görsel referans aktarımı sunucu güncellemesi gerektirir. Anlatımlı video süresi sesle belirlenir; 4K hedefi GPU'ya bağlıdır.",11,MUTED,false));
        LinearLayout advanced=card(content);
        TextView exp=label("Gelişmiş ayarlar  ▾",14,INK,true);advanced.addView(exp);LinearLayout choices=vertical();advanced.addView(choices);chain=toggle(choices,"Karakter ve sahne sürekliliği",draftChain);upscale=toggle(choices,"Yapay zekâ çözünürlük artırma (GPU)",draftUpscale);
        choices.setVisibility(View.GONE);exp.setMinHeight(dp(36));exp.setOnClickListener(v->choices.setVisibility(choices.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));
        button(content,"OLUŞTUR",true,this::submit);
        productionPanel=card(content);
        productionState=label("Henüz üretim yok",15,INK,true);productionPanel.addView(productionState);
        productionPercent=label("—%",26,BLUE,true);productionPanel.addView(productionPercent);
        productionProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);productionProgress.setMax(100);productionProgress.setProgressTintList(ColorStateList.valueOf(BLUE));productionPanel.addView(productionProgress,new LinearLayout.LayoutParams(-1,dp(12)));space(productionPanel,9);
        playbackPanel=vertical();productionPanel.addView(playbackPanel);paintProduction();
        button(content,"Taslağı kaydet",false,()->{capture();storeDraft();announce("Taslak kaydedildi.");});
        if(!linked())content.addView(label("Gerçek üretim için Ayarlar'dan bağlanın.",12,MUTED,false));
    }
    private void pickImages(boolean logo){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,!logo);
        try{startActivityForResult(i,logo?PICK_LOGO:PICK_REFS);}catch(Exception e){announce("Cihazda görsel seçici bulunamadı.");}
    }
    private String fileName(Uri uri){
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0)){String name=c.getString(0);return name.length()>120?name.substring(0,120)+"…":name;}
        }catch(Exception ignored){}
        return "Görsel";
    }
    private void paintReferences(){
        if(referencesPanel==null)return;referencesPanel.removeAllViews();
        if(referenceUris.isEmpty()){referencesPanel.addView(label("Henüz görsel eklenmedi.",12,MUTED,false));return;}
        referencesPanel.addView(label(referenceUris.size()+" görsel · cihazda saklanır",13,BLUE,true));
        List<String> all=new ArrayList<>(referenceUris);int pages=Math.max(1,(all.size()+7)/8);refPage=Math.min(refPage,pages-1);
        for(int i=refPage*8;i<Math.min(all.size(),refPage*8+8);i++){
            final String u=all.get(i);LinearLayout r=row(referencesPanel);
            TextView name=label(fileName(Uri.parse(u)),12,INK,false);name.setMaxLines(2);name.setGravity(Gravity.CENTER_VERTICAL);r.addView(name,new LinearLayout.LayoutParams(0,dp(42),1));
            TextView remove=label("×",22,MUTED,true);remove.setGravity(Gravity.CENTER);remove.setContentDescription("Görseli kaldır");r.addView(remove,new LinearLayout.LayoutParams(dp(46),dp(42)));remove.setOnClickListener(v->{referenceUris.remove(u);try{getContentResolver().releasePersistableUriPermission(Uri.parse(u),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}storeDraft();paintReferences();});
        }
        if(pages>1){LinearLayout r=row(referencesPanel);TextView prev=button(r,"‹",false,()->{if(refPage>0){refPage--;paintReferences();}});TextView next=button(r,"›",false,()->{if(refPage<pages-1){refPage++;paintReferences();}});prev.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));next.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));}
    }
    private void refreshLogo(){
        if(brandImage==null)return;brandImage.setImageResource(R.drawable.ic_studio);
        File f=new File(getFilesDir(),"brand_logo.png");if(f.isFile()){Bitmap bmp=BitmapFactory.decodeFile(f.getAbsolutePath());if(bmp!=null)brandImage.setImageBitmap(bmp);}
    }
    private void pinBrandShortcut(){
        try{
            android.content.pm.ShortcutManager sm=getSystemService(android.content.pm.ShortcutManager.class);
            if(sm==null||!sm.isRequestPinShortcutSupported()){announce("Bu başlatıcı özel kısayolu desteklemiyor.");return;}
            Bitmap bmp=BitmapFactory.decodeFile(new File(getFilesDir(),"brand_logo.png").getAbsolutePath());
            android.graphics.drawable.Icon icon=bmp==null?android.graphics.drawable.Icon.createWithResource(this,R.drawable.ic_studio):android.graphics.drawable.Icon.createWithBitmap(bmp);
            Intent launch=new Intent(this,MainActivity.class).setAction(Intent.ACTION_VIEW);
            android.content.pm.ShortcutInfo item=new android.content.pm.ShortcutInfo.Builder(this,"aianatomy_studio_logo").setShortLabel("AIANATOMY").setIcon(icon).setIntent(launch).build();
            if(sm.requestPinShortcut(item,null))announce("Ana ekran kısayolu için cihazın onayını verin.");else announce("Kısayol oluşturulamadı.");
        }catch(Exception e){announce("Kısayol oluşturulamadı.");}
    }
    private void saveLogo(Uri u)throws Exception{
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
        try(InputStream in=getContentResolver().openInputStream(u)){if(in==null)throw new IOException();BitmapFactory.decodeStream(in,null,o);}
        if(o.outWidth<=0||o.outHeight<=0)throw new IOException();o.inSampleSize=1;
        while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>768)o.inSampleSize*=2;
        o.inJustDecodeBounds=false;Bitmap bmp;
        try(InputStream in=getContentResolver().openInputStream(u)){bmp=BitmapFactory.decodeStream(in,null,o);}
        if(bmp==null)throw new IOException();
        File temp=File.createTempFile("brand-",".partial",getFilesDir());
        try{try(FileOutputStream out=new FileOutputStream(temp)){if(!bmp.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();}
            File target=new File(getFilesDir(),"brand_logo.png");if(!temp.renameTo(target))throw new IOException();
        }finally{temp.delete();bmp.recycle();}
    }

    private void characterCounter(LinearLayout panel,EditText field,int limit){
        TextView count=label("",12,MUTED,false);count.setGravity(Gravity.END);panel.addView(count);
        Consumer<CharSequence> update=value->{int n=StudioRules.characters(value.toString());count.setText(n+" / "+limit+" karakter"+(n>limit?" · sınırı aşıyor":""));count.setTextColor(n>limit?0xffFFB4A9:MUTED);};
        update.accept(field.getText());field.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence text,int start,int count,int after){}
            public void onTextChanged(CharSequence text,int start,int before,int count){update.accept(text);}
            public void afterTextChanged(Editable text){}
        });
    }
    private boolean pasteInto(EditText target,int limit){
        try{
            ClipboardManager clipboard=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            ClipData clip=clipboard==null?null:clipboard.getPrimaryClip();
            CharSequence value=clip==null||clip.getItemCount()==0?null:clip.getItemAt(0).getText();
            if(value==null||value.length()==0)throw new IllegalArgumentException("Panoda yazılı bir metin yok. Önce promptu veya metni kopyalayın.");
            String current=target.getText().toString();int a=target.getSelectionStart(),b=target.getSelectionEnd();
            StudioRules.PasteResult merged=StudioRules.pasteEdit(current,a,b,value.toString(),limit);
            target.setText(merged.text);target.setSelection(merged.cursor);target.setError(null);return true;
        }catch(Exception e){String msg=e instanceof IllegalArgumentException?e.getMessage():"Pano okunamadı.";target.setError(msg);Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();return false;}
    }
    private void openPromptEditor(){
        final EditText inline=prompt;
        if(inline==null)return;
        LinearLayout panel=vertical();panel.setPadding(dp(16),dp(8),dp(16),dp(8));
        panel.addView(label("Kendi sahne promptunuzu yazın ya da kopyaladığınız metni yapıştırın.",14,MUTED,false));space(panel,8);
        EditText editor=edit(panel,"Sahne promptunuz…",inline.getText().toString(),6,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editor.setMaxLines(10);editor.setSelection(editor.length());editor.setVerticalScrollBarEnabled(true);
        characterCounter(panel,editor,4000);
        button(panel,"Panodan yapıştır",false,()->pasteInto(editor,4000));
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);scroll.setFillViewport(false);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Sahne promptunu düzenle").setView(scroll).setNegativeButton("Vazgeç",null).setPositiveButton("Uygula",null).create();
        dialog.show();
        if(dialog.getWindow()!=null)dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String text=editor.getText().toString();if(StudioRules.characters(text)>4000){editor.setError("Sahne promptu en fazla 4000 karakter olabilir.");return;}
            inline.setText(text);inline.setSelection(inline.length());capture();storeDraft();dialog.dismiss();announce("Sahne promptu güncellendi.");
        });
    }
    private void loadDraft(){draftPrompt=prefs.getString("prompt","");draftSpeech=prefs.getString("speech","");draftDuration=Math.max(1,Math.min(3,prefs.getInt("duration",1)));draftRes=Math.max(0,Math.min(2,prefs.getInt("res",0)));draftAudio=prefs.getInt("audio",0);draftLang=prefs.getInt("lang",0);draftVoice=prefs.getInt("voice",0);draftPhysics=prefs.getBoolean("physics",true);draftChain=prefs.getBoolean("chain",true);draftUpscale=prefs.getBoolean("upscale",false);draftAspect=prefs.getInt("aspect",0);draftOutput=prefs.getInt("output",1);
        try{JSONArray items=new JSONArray(prefs.getString("references","[]"));for(int n=0;n<items.length();n++){String u=items.optString(n);if("content".equals(Uri.parse(u).getScheme()))referenceUris.add(u);}}catch(Exception ignored){}
    }
    private void capture(){if(tab==0&&prompt!=null&&speech!=null){draftPrompt=prompt.getText().toString();draftSpeech=speech.getText().toString();if(chain!=null)draftChain=chain.isChecked();if(upscale!=null)draftUpscale=upscale.isChecked();}}
    private void storeDraft(){if(prefs!=null){JSONArray refs=new JSONArray();for(String u:referenceUris)refs.put(u);prefs.edit().putString("prompt",draftPrompt).putString("speech",draftSpeech).putInt("duration",draftDuration).putInt("res",draftRes).putInt("audio",draftAudio).putInt("lang",draftLang).putInt("voice",draftVoice).putBoolean("physics",draftPhysics).putBoolean("chain",draftChain).putBoolean("upscale",draftUpscale).putInt("aspect",draftAspect).putInt("output",draftOutput).putString("references",refs.toString()).apply();}}
    private int seconds(){return new int[]{15,30,60,120}[Math.max(1,Math.min(3,draftDuration))];}

    private void plan(){capture();try{StudioRules.validate(draftPrompt,draftAudio==1,draftSpeech,seconds(),draftChain);String plan="1. Sahneyi kur: "+draftPrompt+"\n\n2. Hareket ve nesne temasını kontrol et.\n3. Işık, kamera ve görsel sürekliliği koru.\n4. "+(draftAudio==1?"Seslendirme zamanına göre altyazı ve kurgu oluştur.":seconds()+" saniyelik sessiz montajı doğrula.")+"\n5. Çıktıyı, kare sayısını ve kalite raporunu incele.";new AlertDialog.Builder(this).setTitle("Yerel çekim kontrol listesi").setMessage(plan).setNegativeButton("Kapat",null).setPositiveButton("Kopyala",(d,w)->copy(plan)).show();}catch(Exception e){announce(e.getMessage());}}
    private boolean linked(){return !host.isEmpty()&&!key.isEmpty();}
    private void updateConnection(){connection.setText(linked()?"Bulut bağlantısı doğrulandı · GPU ayrı kaynak":"Çevrimdışı · yerel taslak modu");connection.setTextColor(linked()?GREEN:MUTED);}
    private void announce(String text){message=text==null?"İşlem tamamlanamadı.":text;noticeView.setText(message);noticeView.setVisibility(View.VISIBLE);}
    private void settings(){
        section(content,"Ayarlar","");LinearLayout c=card(content);
        fieldLabel(c,"HTTPS SUNUCU ADRESİ");server=edit(c,"https://sunucunuz.example",linked()?host:prefs.getString(SecureSettings.ENDPOINT,prefs.getString("endpoint","")),1,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        fieldLabel(c,"İSTEMCİ ERİŞİM ANAHTARI");credential=edit(c,SecureSettings.saved(prefs)?"Kayıtlı anahtar • değişiklik için yazın":"Gizli erişim anahtarı","",1,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        credential.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);credential.setSaveEnabled(false);
        remember=new CheckBox(this);remember.setText("Anahtarı bu cihazda güvenli kaydet");remember.setTextColor(INK);remember.setChecked(true);c.addView(remember);
        c.addView(label("Anahtar Android Keystore ile şifrelenir; kaynak koda, taslağa veya başka sunucuya gönderilmez.",11,MUTED,false));
        button(c,"Kaydet ve bağlantıyı doğrula",true,this::connect);
        button(c,"Bağlantıyı kes",false,()->{if(busy||fileBusy){announce("Devam eden işlem tamamlanmalı.");return;}key="";host="";selected="";detail=null;jobs=new JSONArray();monitor=null;prefs.edit().putBoolean("auto_connect",false).apply();credential.setText("");updateConnection();announce("Bağlantı kesildi. Kayıtlı anahtar ve bulut projeleri korunur.");});
        button(c,"Kayıtlı anahtarı unut",false,()->{if(busy)return;new AlertDialog.Builder(this).setMessage("Bu cihazdaki şifreli anahtar silinsin mi? Bulut işleri değişmez.").setNegativeButton("Vazgeç",null).setPositiveButton("Sil",(d,w)->{SecureSettings.forget(prefs);key="";host="";selected="";detail=null;jobs=new JSONArray();monitor=null;credential.setText("");credential.setHint("Gizli erişim anahtarı");updateConnection();announce("Kayıtlı anahtar silindi.");}).show();});
        LinearLayout file=card(content);fieldLabel(file,"ÖZEL ÇIKTI ARŞİVİ");archive=edit(file,"https://drive.google.com/…",prefs.getString("archive",""),1,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);button(file,"Arşiv adresini kaydet",false,()->{try{String a=archive.getText().toString().trim();if(!a.isEmpty())a=StudioRules.endpoint(a);prefs.edit().putString("archive",a).apply();announce("Arşiv ayarı kaydedildi.");}catch(Exception e){announce(e.getMessage());}});
        LinearLayout branding=card(content);fieldLabel(branding,"STÜDYO LOGOSU");button(branding,"Kendi logonu seç",false,()->pickImages(true));button(branding,"Logolu ana ekran kısayolu",false,this::pinBrandShortcut);button(branding,"Varsayılan simgeye dön",false,()->{new File(getFilesDir(),"brand_logo.png").delete();refreshLogo();announce("Varsayılan logo kullanılıyor.");});
        LinearLayout info=card(content);info.addView(label("Sürüm 1.10 · Test",17,INK,true));info.addView(label("Video üretimi ayrı GPU sunucusunda yapılır. Mevcut işler ve özel arşiv korunur.",12,MUTED,false));
        button(info,"Yerel taslağı temizle",false,()->new AlertDialog.Builder(this).setMessage("Yalnızca cihazdaki metin ve referans seçimleri silinsin mi?").setNegativeButton("Vazgeç",null).setPositiveButton("Temizle",(d,w)->{draftPrompt="";draftSpeech="";for(String u:referenceUris){try{getContentResolver().releasePersistableUriPermission(Uri.parse(u),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}}referenceUris.clear();storeDraft();announce("Taslak temizlendi. Bulut projelerine dokunulmadı.");}).show());
    }

    private interface Work{JSONObject run()throws Exception;}
    private void task(Work w,Consumer<JSONObject> done,boolean quiet){if(busy){if(!quiet)announce("Bir işlem sürüyor; lütfen bekleyin.");return;}busy=true;executor.execute(()->{try{JSONObject result=w.run();ui.post(()->{if(destroyed)return;busy=false;try{done.accept(result);}catch(Exception e){announce("Beklenmeyen sunucu yanıtı.");}});}catch(Exception ex){ui.post(()->{if(destroyed)return;busy=false;String m=ex.getMessage();if(ex instanceof java.net.SocketTimeoutException)m="Bağlantı zaman aşımı. Aynı istekle yeniden deneyin.";else if(ex instanceof java.net.UnknownHostException||ex instanceof javax.net.ssl.SSLException)m="Sunucu adresi veya güvenli bağlantı doğrulanamadı.";else if(!(ex instanceof java.io.IOException||ex instanceof IllegalArgumentException))m="İşlem tamamlanamadı; sunucu yanıtı geçersiz.";announce(m);});}});}
    private void connect(){
        if(busy){announce("İşlem sürüyor.");return;}
        try{final String h=StudioRules.endpoint(server.getText().toString());String input=credential.getText().toString().trim();
            if(input.isEmpty())input=SecureSettings.read(prefs,h);
            if(input.length()<32||input.length()>480||input.contains("\n")||input.contains("\r"))throw new IllegalArgumentException("Geçerli istemci anahtarı girin.");
            final String k=input;boolean persist=remember.isChecked();
            new AlertDialog.Builder(this).setTitle("Sunucuyu doğrula").setMessage("Anahtar yalnız bu HTTPS adresine gönderilecek:\n"+h).setNegativeButton("Vazgeç",null).setPositiveButton("Bağlan",(d,i)->connectStored(h,k,persist,true)).show();
        }catch(Exception e){announce(e.getMessage());}
    }
    private void connectStored(String h,String k,boolean persist,boolean manual){
        announce("Bağlantı doğrulanıyor…");
        task(()->CloudClient.call(h,k,"/health","GET",null,null),j->{
            if(!"online".equals(j.optString("status"))){announce("Uyumlu çevrimiçi kontrol sunucusu doğrulanamadı.");return;}
            host=h;key=k;prefs.edit().putString("endpoint",h).apply();
            boolean savedOk=true;if(manual){try{if(persist){SecureSettings.save(prefs,h,k);prefs.edit().putBoolean("auto_connect",true).apply();}else{SecureSettings.forget(prefs);}}catch(Exception e){savedOk=false;}}
            selected=h.equals(prefs.getString("job_host",""))?prefs.getString("last_job",""):"";detail=null;jobs=new JSONArray();monitor=null;cursor="";if(credential!=null){credential.setText("");credential.setHint(persist&&savedOk?"Kayıtlı anahtar • değişiklik için yazın":"Oturum anahtarı");}
            updateConnection();announce(savedOk?"Bulut bağlantısı kuruldu. GPU ayrıca izlenir.":"Bağlantı kuruldu ancak anahtar güvenli kaydedilemedi.");
            if(tab==0)paintProduction();if(!selected.isEmpty())readJob(selected,true);else loadProjects(false);
        },false);
    }

    private JSONObject payload()throws Exception{capture();storeDraft();boolean tts=draftAudio==1;StudioRules.checkCapabilities(draftAspect,draftOutput,referenceUris.size(),tts,draftLang,draftVoice);StudioRules.validate(draftPrompt,tts,draftSpeech,seconds(),draftChain);JSONObject b=new JSONObject();b.put("prompt",draftPrompt.trim());b.put("vertical",true);b.put("fps",24);b.put("resolution",new String[]{"1080p","2k","4k"}[draftRes]);b.put("audio_mode",tts?"tts":"silent");b.put("direction_profile",draftPhysics?"physics":"creative");b.put("continuity_mode",draftChain?"chain":"none");b.put("neural_upscale",draftUpscale);String lang=draftLang==0?"tr":"en";b.put("language",lang);b.put("subtitles",tts);if(tts){b.put("speech_text",draftSpeech.trim());b.put("voice",StudioRules.voice(lang,draftVoice==1));}else b.put("duration_seconds",seconds());return b;}
    private void submit(){try{JSONObject body=payload();if(!linked()){announce("Önce Ayarlar'dan bulut sunucusuna bağlanın; taslak korundu.");render(2);return;}if(busy){announce("İşlem sürüyor.");return;}String hash=StudioRules.hash(host+"\n"+body.toString()),old=prefs.getString("pending_hash",""),pending=hash.equals(old)?prefs.getString("pending_id",""):"";final String rid=pending.isEmpty()?UUID.randomUUID().toString():pending;final String h=host,k=key;
        new AlertDialog.Builder(this).setTitle("Üretimi kuyruğa ekle").setMessage((draftAudio==1?"Anlatımlı video (süre sesle belirlenir)":seconds()+" saniye")+" · "+new String[]{"1080p","2K","4K"}[draftRes]+"\nGPU yoksa iş bekler. Bu işlem yeni bir üretim isteği gönderir.").setNegativeButton("Vazgeç",null).setPositiveButton("Kuyruğa ekle",(d,w)->{prefs.edit().putString("pending_hash",hash).putString("pending_id",rid).apply();announce("Üretim isteği gönderiliyor…");task(()->CloudClient.call(h,k,"/jobs","POST",body,rid),j->{String id=StudioRules.jobId(j.optString("id"));prefs.edit().remove("pending_hash").remove("pending_id").putString("last_job",id).putString("job_host",h).apply();selected=id;detail=j;jobs=new JSONArray();if(tab==0)paintProduction();else if(tab==1){paintDetail();loadProjects(false);}announce("İstek alındı. Gerçek durum sunucudan izlenir.");},false);}).show();}catch(Exception e){announce(e.getMessage());}}
    private void projects(){section(content,"Projeler","İş kuyruğu, üretim ilerlemesi ve kalite raporu.");LinearLayout summary=card(content);metrics=label("Sunucuya bağlanıldığında proje sayıları görünür.",13,MUTED,false);summary.addView(metrics);button(summary,"Projeleri yenile",true,()->loadProjects(false));button(summary,"Proje kimliğiyle aç",false,()->{EditText input=new EditText(this);input.setSingleLine(true);input.setHint("UUID");new AlertDialog.Builder(this).setTitle("Proje kimliği").setView(input).setNegativeButton("Vazgeç",null).setPositiveButton("Aç",(d,w)->{try{readJob(StudioRules.jobId(input.getText().toString().trim()),false);}catch(Exception e){announce(e.getMessage());}}).show();});jobPanel=card(content);projectList=vertical();content.addView(projectList);paintProjects();paintDetail();}
    private void loadProjects(boolean append){if(!linked()){announce("Projeleri görmek için önce sunucuya bağlanın.");return;}final String h=host,k=key,after=append?cursor:"";task(()->{JSONObject result=new JSONObject();result.put("list",CloudClient.call(h,k,"/jobs?limit=30"+(after.isEmpty()?"":"&before="+Uri.encode(after)),"GET",null,null));try{result.put("monitor",CloudClient.call(h,k,"/monitor","GET",null,null));}catch(Exception ignored){}return result;},all->{JSONObject list=all.optJSONObject("list");if(list==null)throw new IllegalArgumentException();JSONArray a=list.optJSONArray("jobs");if(!append)jobs=new JSONArray();if(a!=null)for(int i=0;i<a.length();i++)jobs.put(a.optJSONObject(i));cursor=list.optString("next_before","");if("null".equals(cursor))cursor="";monitor=all.optJSONObject("monitor");if(tab==1)paintProjects();if(selected.isEmpty()&&jobs.length()>0){JSONObject latest=jobs.optJSONObject(0);if(latest!=null)selected=StudioRules.jobId(latest.optString("id"));}if(!selected.isEmpty()&&(tab==0||tab==1))readJob(selected,true);},false);}
    private void paintProjects(){if(projectList==null||metrics==null)return;if(monitor!=null){JSONObject c=monitor.optJSONObject("project_counts");if(c!=null)metrics.setText("Bekleyen  "+c.optInt("queued")+"     Üretim  "+c.optInt("running")+"     Tamamlanan  "+c.optInt("completed"));}else metrics.setText(linked()?"Canlı sayaç henüz alınmadı.":"Sunucu bağlantısı gerekli.");projectList.removeAllViews();if(jobs.length()==0){projectList.addView(label(linked()?"Henüz gösterilecek proje yok.":"Çevrimdışı: bulut arşivi gösterilmiyor.",14,MUTED,false));}for(int i=0;i<jobs.length();i++){JSONObject j=jobs.optJSONObject(i);if(j==null)continue;String id=j.optString("id");String p=j.optString("prompt","Video");if(p.length()>100)p=p.substring(0,100)+"…";LinearLayout item=card(projectList);item.addView(label(StudioRules.status(j.optString("status")),12,BLUE,true));item.addView(label(p,16,INK,true));button(item,"Projeyi aç",false,()->readJob(id,false));}if(!cursor.isEmpty())button(projectList,"Daha fazla proje",false,()->loadProjects(true));}
    private void readJob(String id,boolean quiet){if(!linked()){if(!quiet)announce("Önce bağlanın.");return;}try{final String job=StudioRules.jobId(id),h=host,k=key;task(()->CloudClient.call(h,k,"/jobs/"+job,"GET",null,null),j->{selected=job;detail=j;prefs.edit().putString("last_job",job).putString("job_host",h).apply();if(tab==1)paintDetail();if(tab==0)paintProduction();},quiet);}catch(Exception e){if(!quiet)announce(e.getMessage());}}
    private void paintDetail(){if(jobPanel==null)return;jobPanel.removeAllViews();if(detail==null){jobPanel.addView(label("Proje seçilmedi",15,MUTED,true));return;}JSONObject j=detail;String state=j.optString("status");jobState=label(StudioRules.status(state),18,"completed".equals(state)?GREEN:BLUE,true);jobPanel.addView(jobState);jobPanel.addView(label(selected,11,MUTED,false));String reason=StudioRules.clean(j.optString("reason",""));if(!reason.isEmpty())jobPanel.addView(label(reason,12,MUTED,false));JSONObject progress=j.optJSONObject("sequence_progress");if(progress!=null){int done=progress.optInt("completed"),total=progress.optInt("total");if(total>0){ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgress(StudioRules.progress(done,total));bar.setProgressTintList(ColorStateList.valueOf(BLUE));jobPanel.addView(bar,new LinearLayout.LayoutParams(-1,dp(14)));jobPanel.addView(label("Sahne: "+done+" / "+total,13,MUTED,false));}}JSONObject review=j.optJSONObject("visual_review");if(review!=null)jobPanel.addView(label("Teknik kalite: "+review.optString("technical_status","raporlandı")+" · Görsel doğruluk ayrıca incelenmelidir.",13,MUTED,false));if("failed".equals(state)||"interrupted".equals(state))button(jobPanel,"Kayıtlı sahnelerden devam et",false,this::resume);JSONObject output=j.optJSONObject("result");if("completed".equals(state)&&output!=null&&!output.optString("file").isEmpty()){String file=output.optString("file");jobPanel.addView(label(file,14,INK,true));jobPanel.addView(label("Süre: "+output.optDouble("seconds",0)+" sn · Özel arşivde",12,MUTED,false));button(jobPanel,"Özel arşivi aç",true,this::openArchive);button(jobPanel,"Dosya adını kopyala",false,()->copy(file));}button(jobPanel,"Kimliği kopyala",false,()->copy(selected));}
    private void paintProduction(){
        if(productionPanel==null||productionState==null||playbackPanel==null)return;
        if(detail==null){productionState.setText(selected.isEmpty()?"Henüz üretim yok":"Proje durumu alınıyor");productionPercent.setText("—%");productionProgress.setIndeterminate(false);productionProgress.setProgress(0);showPlayback("empty");return;}
        String status=detail.optString("status");productionState.setText(StudioRules.status(status));
        JSONObject p=detail.optJSONObject("sequence_progress");int done=p==null?0:p.optInt("completed"),total=p==null?0:p.optInt("total");
        int percent=StudioRules.productionProgress(status,done,total);
        productionPercent.setText(percent<0?"—%":percent+"%"+(total>0?"  ·  "+done+"/"+total+" sahne":""));
        productionProgress.setIndeterminate(percent<0&&"running".equals(status));productionProgress.setProgress(Math.max(0,percent));
        JSONObject receipt=detail.optJSONObject("result");
        if("completed".equals(status)&&receipt!=null&&"independent_private_verifier".equals(receipt.optString("verification"))&&receipt.optString("sha256").matches("[0-9a-f]{64}")&&receipt.optLong("bytes")>0){
            showPlayback(selected+":"+receipt.optString("sha256")+":"+((verifiedFile!=null&&verifiedFile.isFile()&&selected.equals(verifiedJob)&&receipt.optString("sha256").equals(verifiedHash))?"local":"remote"));
        }else showPlayback("state:"+status);
    }
    private void showPlayback(String fingerprint){
        if(fingerprint.equals(playbackFingerprint))return;
        playbackFingerprint=fingerprint;
        if(player!=null){player.stopPlayback();player=null;}playbackPanel.removeAllViews();
        JSONObject receipt=detail==null?null:detail.optJSONObject("result");
        if(receipt==null||!fingerprint.startsWith(selected+":")||selected.isEmpty()){
            playbackPanel.addView(label("▷  Video önizleme",15,MUTED,true));TextView empty=label("Üretim tamamlandığında doğrulanmış çıktı burada açılabilir.",12,MUTED,false);empty.setGravity(Gravity.CENTER);empty.setMinHeight(dp(80));empty.setBackground(bg(FIELD,LINE,12));playbackPanel.addView(empty);return;
        }
        playbackPanel.addView(label("DOĞRULANMIŞ ÇIKTI",13,GREEN,true));
        playbackPanel.addView(label(receipt.optString("file"),12,MUTED,false));
        boolean available=verifiedFile!=null&&verifiedFile.isFile()&&selected.equals(verifiedJob)&&receipt.optString("sha256").equals(verifiedHash);
        if(available){
            player=new VideoView(this);player.setBackgroundColor(Color.BLACK);player.setVideoPath(verifiedFile.getAbsolutePath());player.setContentDescription("Doğrulanmış video oynatıcı");
            MediaController ctrl=new MediaController(this);ctrl.setAnchorView(player);player.setMediaController(ctrl);playbackPanel.addView(player,new LinearLayout.LayoutParams(-1,dp(250)));
            player.setOnErrorListener((mp,w,e)->{announce("Bu video cihaz oynatıcısında açılamadı.");return true;});
            button(playbackPanel,"▷ Oynat / Duraklat",false,()->{if(player!=null){if(player.isPlaying())player.pause();else player.start();}});
            button(playbackPanel,"↓ Kaydet",true,()->exportVideo(receipt.optString("file")));
        }else{
            TextView empty=label("▷  Özel Drive çıktısı hazır",15,INK,true);empty.setGravity(Gravity.CENTER);empty.setMinHeight(dp(100));empty.setBackground(bg(FIELD,LINE,12));playbackPanel.addView(empty);
            playbackPanel.addView(label("Sunucu özel arşive kaydeder. Videoyu cihazınızdan veya Drive dosya seçicisinden açın; SHA-256 doğrulandıktan sonra oynatılır.",12,MUTED,false));
            button(playbackPanel,"Özel arşivi aç",false,this::openArchive);
            button(playbackPanel,"Videoyu seç ve oynat",true,this::chooseResult);
            button(playbackPanel,"↓ Kaydet",false,this::chooseResult);
        }
    }
    private void chooseResult(){
        if(fileBusy||detail==null)return;JSONObject result=detail.optJSONObject("result");
        if(!"completed".equals(detail.optString("status"))||result==null||!"independent_private_verifier".equals(result.optString("verification")))return;
        pendingResultJob=selected;pendingResultHash=result.optString("sha256");pendingResultBytes=result.optLong("bytes");pendingResultName=result.optString("file");
        if(!pendingResultHash.matches("[0-9a-f]{64}")||pendingResultBytes<=0){announce("Doğrulanmış dosya bilgisi yok.");return;}
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("video/mp4");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(i,PICK_RESULT);}catch(Exception e){announce("Video dosyası seçilemiyor.");}
    }
    private void exportVideo(String name){
        if(fileBusy||verifiedFile==null||!verifiedFile.isFile()||!selected.equals(verifiedJob))return;
        exportSource=verifiedFile;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("video/mp4");i.putExtra(Intent.EXTRA_TITLE,name.endsWith(".mp4")?name:"AIANATOMY-video.mp4");
        try{startActivityForResult(i,SAVE_RESULT);}catch(Exception e){announce("Kaydetme ekranı açılamadı.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null)return;
        if(request==PICK_REFS){
            List<Uri> picked=new ArrayList<>();if(data.getClipData()!=null){for(int i=0;i<data.getClipData().getItemCount();i++)picked.add(data.getClipData().getItemAt(i).getUri());}else if(data.getData()!=null)picked.add(data.getData());
            int added=0,denied=0;for(Uri u:picked){if(u==null||!"content".equals(u.getScheme())){denied++;continue;}if(referenceUris.contains(u.toString()))continue;
                try{getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);referenceUris.add(u.toString());added++;}catch(Exception e){denied++;}}
            capture();storeDraft();paintReferences();announce(added+" görsel eklendi"+(denied>0?" · "+denied+" görsele kalıcı erişim alınamadı":"")+".");return;
        }
        if(request==PICK_LOGO&&data.getData()!=null){Uri u=data.getData();if(fileBusy)return;fileBusy=true;executor.execute(()->{try{saveLogo(u);ui.post(()->{if(!destroyed){fileBusy=false;refreshLogo();announce("Stüdyo logosu kaydedildi.");}});}catch(Exception ex){ui.post(()->{if(!destroyed){fileBusy=false;announce("Logo okunamadı.");}});}});return;}
        if(request==PICK_RESULT&&data.getData()!=null&&!fileBusy){final Uri u=data.getData();final String job=pendingResultJob,hash=pendingResultHash;final long bytes=pendingResultBytes;fileBusy=true;announce("Video dosyası doğrulanıyor…");
            executor.execute(()->{try(InputStream in=getContentResolver().openInputStream(u)){if(in==null)throw new IOException("Dosya okunamadı.");File f=MediaFiles.importVerified(in,new File(getCacheDir(),"verified_media"),job,bytes,hash);
                ui.post(()->{if(destroyed)return;fileBusy=false;verifiedFile=f;verifiedJob=job;verifiedHash=hash;verifiedBytes=bytes;playbackFingerprint="";if(tab==0)paintProduction();announce("Video doğrulandı. Oynatma ve kaydetme hazır.");});
            }catch(Exception e){ui.post(()->{if(!destroyed){fileBusy=false;announce(e instanceof IOException?e.getMessage():"Video doğrulanamadı.");}});}});return;}
        if(request==SAVE_RESULT&&data.getData()!=null&&exportSource!=null&&!fileBusy){Uri u=data.getData();File f=exportSource;final long bytes=verifiedBytes;final String hash=verifiedHash;fileBusy=true;announce("Video kaydediliyor…");
            executor.execute(()->{try{if(f.length()!=bytes||!hash.equals(MediaFiles.sha256(f)))throw new IOException("Kaynak video artık doğrulanamıyor.");
                try(InputStream in=new FileInputStream(f);OutputStream out=getContentResolver().openOutputStream(u,"wt")){if(out==null)throw new IOException("Hedef dosya açılamadı.");if(!MediaFiles.matches(MediaFiles.digest(in,out,bytes),bytes,hash))throw new IOException("Dosya kopyalama doğrulanamadı.");}
                ui.post(()->{if(!destroyed){fileBusy=false;announce("Video cihazınıza kaydedildi.");}});
            }catch(Exception e){ui.post(()->{if(!destroyed){fileBusy=false;announce("Video kaydedilemedi. Hedef dosyayı kontrol edin.");}});}});}
    }
    private void resume(){if(!linked()||selected.isEmpty()||busy)return;new AlertDialog.Builder(this).setTitle("GPU işlemi gerçekten durdu mu?").setMessage("Önceki çalışanın durduğunu doğruladıysanız aynı iş kimliğiyle devam edin. Bu işlem yeni bir video oluşturmaz.").setNegativeButton("Vazgeç",null).setPositiveButton("Durdu, devam et",(d,w)->{String id=StudioRules.jobId(selected),h=host,k=key;task(()->CloudClient.call(h,k,"/jobs/"+id+"/resume?confirm_stopped=true","POST",null,null),j->{detail=j;if(tab==1)paintDetail();announce("Devam isteği alındı.");},false);}).show();}
    private void copy(String s){((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("AIANATOMY",s));announce("Panoya kopyalandı.");}
    private void openArchive(){try{String url=prefs.getString("archive","");if(url.isEmpty()){render(2);announce("Önce özel arşiv adresinizi ayarlayın.");return;}startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(StudioRules.endpoint(url))));}catch(Exception e){announce("Arşiv adresi açılamadı.");}}
}
