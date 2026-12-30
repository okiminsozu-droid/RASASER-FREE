package com.rasaser.free.aianatomy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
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
    private Spinner duration,resolution,audio,language,voice;
    private Switch physics,chain,upscale;
    private String draftPrompt="",draftSpeech="",host="",key="",selected="",message="";
    private int draftDuration=1,draftRes=0,draftAudio=0,draftLang=0,draftVoice=0,tab=0;
    private boolean draftPhysics=true,draftChain=true,draftUpscale=false,busy=false,active=false,destroyed=false;
    private JSONArray jobs=new JSONArray();
    private JSONObject detail,monitor;
    private String cursor="";
    private final Runnable tick=new Runnable(){public void run(){if(active&&tab==1&&linked()&&!busy&&!selected.isEmpty())readJob(selected,true);if(active)ui.postDelayed(this,15000);}};

    @Override public void onCreate(Bundle state){
        super.onCreate(state);prefs=getSharedPreferences("studio_private_local",MODE_PRIVATE);loadDraft();
        shell=new LinearLayout(this);shell.setOrientation(LinearLayout.VERTICAL);shell.setBackgroundColor(BG);
        shell.setOnApplyWindowInsetsListener((v,i)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());android.graphics.Insets ime=i.getInsets(WindowInsets.Type.ime());v.setPadding(bars.left,bars.top,bars.right,Math.max(bars.bottom,ime.bottom));}else{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());}return i;});
        setContentView(shell);
        LinearLayout header=vertical();header.setPadding(dp(20),dp(16),dp(20),dp(9));
        TextView title=label("AIANATOMY",27,INK,true);title.setLetterSpacing(.045f);header.addView(title);
        TextView subtitle=label("STUDIO PRO  /  MOBILE",11,BLUE,true);subtitle.setLetterSpacing(.12f);header.addView(subtitle);
        connection=label("Çevrimdışı · taslak düzenleyebilirsiniz",12,MUTED,false);header.addView(connection);shell.addView(header);
        page=new FrameLayout(this);shell.addView(page,new LinearLayout.LayoutParams(-1,0,1));
        noticeView=label("",12,BLUE,false);noticeView.setPadding(dp(20),dp(5),dp(20),dp(5));noticeView.setVisibility(View.GONE);shell.addView(noticeView);
        nav=new LinearLayout(this);nav.setOrientation(LinearLayout.HORIZONTAL);nav.setPadding(dp(10),dp(5),dp(10),dp(8));nav.setBackgroundColor(CARD);shell.addView(nav,new LinearLayout.LayoutParams(-1,-2));
        render(0);
    }
    @Override protected void onStart(){super.onStart();active=true;ui.removeCallbacks(tick);ui.postDelayed(tick,15000);}
    @Override protected void onPause(){capture();storeDraft();super.onPause();}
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
    private void render(int next){capture();storeDraft();tab=next;prompt=speech=null;server=credential=archive=null;jobPanel=projectList=null;metrics=jobState=null;
        page.removeAllViews();ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);content=vertical();content.setPadding(dp(18),dp(7),dp(18),dp(20));scroll.addView(content,new ScrollView.LayoutParams(-1,-2));page.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        nav.removeAllViews();String[] names={"Stüdyo","Projeler","Ayarlar"};for(int i=0;i<3;i++){final int n=i;TextView item=label(names[i],14,i==tab?BG:MUTED,true);item.setGravity(Gravity.CENTER);item.setMinHeight(dp(50));item.setBackground(bg(i==tab?BLUE:CARD,0,13));item.setOnClickListener(v->{capture();render(n);if(n==1&&linked()&&!busy)loadProjects(false);});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(50),1);lp.setMargins(dp(3),0,dp(3),0);nav.addView(item,lp);}
        updateConnection();if(next==0)studio();if(next==1)projects();if(next==2)settings();
    }
    private void studio(){
        section(content,"Yeni video","Görüntü promptunuzu ve seslendirme metninizi ayrı hazırlayın.");
        LinearLayout c=card(content);fieldLabel(c,"SAHNE PROMPTU");prompt=edit(c,"Sahneyi, karakterleri, hareketi ve kamerayı burada tarif edin. Kendi promptunuzu yazın ya da yapıştırın.",draftPrompt,5,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        characterCounter(c,prompt,4000);
        LinearLayout promptActions=new LinearLayout(this);promptActions.setOrientation(LinearLayout.HORIZONTAL);c.addView(promptActions);
        TextView paste=button(promptActions,"Panodan yapıştır",false,()->{if(pasteInto(prompt,4000)){capture();storeDraft();announce("Sahne promptu yapıştırıldı.");}});
        TextView expand=button(promptActions,"Geniş düzenle",false,this::openPromptEditor);
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-2,1);left.setMargins(0,dp(7),dp(5),0);paste.setLayoutParams(left);
        LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(0,-2,1);right.setMargins(dp(5),dp(7),0,0);expand.setLayoutParams(right);
        c.addView(label("Bu alan videonun görüntü talimatıdır. Okunacak anlatım metni aşağıda ayrıdır.",12,MUTED,false));
        LinearLayout q=card(content);fieldLabel(q,"SÜRE • ÇIKIŞ KALİTESİ");duration=choose(q,new String[]{"15 saniye","30 saniye","60 saniye","120 saniye"},draftDuration);resolution=choose(q,new String[]{"1080p · Full HD","2K · Yüksek çözünürlük","4K · Hedef çıktı"},draftRes);q.addView(label("Dikey 9:16 · 24 FPS. 4K hedefi, yerel GPU ve yükseltme motoruna bağlıdır.",12,MUTED,false));
        LinearLayout a=card(content);fieldLabel(a,"SES VE ALTYAZI");audio=choose(a,new String[]{"Sessiz video","Doğal seslendirme + altyazı"},draftAudio);LinearLayout narr=vertical();a.addView(narr);fieldLabel(narr,"SESLENDİRME METNİ");speech=edit(narr,"Videoda sesle okunacak senaryoyu buraya yazın veya yapıştırın.",draftSpeech,4,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);characterCounter(narr,speech,40000);button(narr,"Anlatım metnini yapıştır",false,()->{if(pasteInto(speech,40000)){capture();storeDraft();announce("Anlatım metni yapıştırıldı.");}});language=choose(narr,new String[]{"Türkçe","İngilizce"},draftLang);voice=choose(narr,new String[]{"Kadın sesi","Erkek sesi (İngilizce)"},draftVoice);narr.addView(label("Türkçe EMA; İngilizce Kokoro. Anlatımlı videonun süresi sesle belirlenir.",12,MUTED,false));audio.setOnItemSelectedListener(new Selection(){public void change(int i){narr.setVisibility(i==0?View.GONE:View.VISIBLE);duration.setEnabled(i==0);}});narr.setVisibility(draftAudio==0?View.GONE:View.VISIBLE);duration.setEnabled(draftAudio==0);
        LinearLayout advanced=card(content);TextView exp=label("Gelişmiş yönetmen ayarları",15,INK,true);advanced.addView(exp);LinearLayout choices=vertical();advanced.addView(choices);physics=toggle(choices,"Gerçekçi fizik ve hareket yönlendirmesi",draftPhysics);chain=toggle(choices,"Karakter ve sahne sürekliliği",draftChain);upscale=toggle(choices,"Yapay zekâ çözünürlük artırma (GPU)",draftUpscale);choices.addView(label("Bu tercihler üretim motoruna gönderilir; kusursuz fizik veya kimlik garantisi değildir.",12,MUTED,false));
        choices.setVisibility(View.GONE);exp.setMinHeight(dp(40));exp.setOnClickListener(v->choices.setVisibility(choices.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));
        button(content,"Video üret",true,this::submit);button(content,"Taslağı kaydet",false,()->{capture();storeDraft();announce("Taslak cihazınıza kaydedildi.");});
        button(content,"Sahne planını göster",false,this::plan);
        if(!linked())content.addView(label("Görüntü oluşturmak için Ayarlar bölümünde kendinize ait GPU sunucusuna bağlanın. Taslak oluşturmak için bağlantı gerekmez.",12,MUTED,false));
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
    private abstract static class Selection implements android.widget.AdapterView.OnItemSelectedListener{public abstract void change(int i);public void onItemSelected(AdapterView<?> p,View v,int i,long id){change(i);}public void onNothingSelected(AdapterView<?> p){}}
    private void loadDraft(){draftPrompt=prefs.getString("prompt","");draftSpeech=prefs.getString("speech","");draftDuration=prefs.getInt("duration",1);draftRes=prefs.getInt("res",0);draftAudio=prefs.getInt("audio",0);draftLang=prefs.getInt("lang",0);draftVoice=prefs.getInt("voice",0);draftPhysics=prefs.getBoolean("physics",true);draftChain=prefs.getBoolean("chain",true);draftUpscale=prefs.getBoolean("upscale",false);}
    private void capture(){if(tab==0&&prompt!=null&&duration!=null){draftPrompt=prompt.getText().toString();draftSpeech=speech.getText().toString();draftDuration=duration.getSelectedItemPosition();draftRes=resolution.getSelectedItemPosition();draftAudio=audio.getSelectedItemPosition();draftLang=language.getSelectedItemPosition();draftVoice=voice.getSelectedItemPosition();draftPhysics=physics.isChecked();draftChain=chain.isChecked();draftUpscale=upscale.isChecked();}}
    private void storeDraft(){if(prefs!=null)prefs.edit().putString("prompt",draftPrompt).putString("speech",draftSpeech).putInt("duration",draftDuration).putInt("res",draftRes).putInt("audio",draftAudio).putInt("lang",draftLang).putInt("voice",draftVoice).putBoolean("physics",draftPhysics).putBoolean("chain",draftChain).putBoolean("upscale",draftUpscale).apply();}
    private int seconds(){return new int[]{15,30,60,120}[Math.max(0,Math.min(3,draftDuration))];}
    private void plan(){capture();try{StudioRules.validate(draftPrompt,draftAudio==1,draftSpeech,seconds(),draftChain);String plan="1. Sahneyi kur: "+draftPrompt+"\n\n2. Hareket ve nesne temasını kontrol et.\n3. Işık, kamera ve görsel sürekliliği koru.\n4. "+(draftAudio==1?"Seslendirme zamanına göre altyazı ve kurgu oluştur.":seconds()+" saniyelik sessiz montajı doğrula.")+"\n5. Çıktıyı, kare sayısını ve kalite raporunu incele.";new AlertDialog.Builder(this).setTitle("Yerel çekim kontrol listesi").setMessage(plan).setNegativeButton("Kapat",null).setPositiveButton("Kopyala",(d,w)->copy(plan)).show();}catch(Exception e){announce(e.getMessage());}}
    private boolean linked(){return !host.isEmpty()&&!key.isEmpty();}
    private void updateConnection(){connection.setText(linked()?"Bulut bağlantısı doğrulandı · GPU ayrı kaynak":"Çevrimdışı · yerel taslak modu");connection.setTextColor(linked()?GREEN:MUTED);}
    private void announce(String text){message=text==null?"İşlem tamamlanamadı.":text;noticeView.setText(message);noticeView.setVisibility(View.VISIBLE);}
    private void settings(){section(content,"Bağlantı","Yalnızca size ait veya kullanmaya yetkili olduğunuz sunucuyu girin.");LinearLayout c=card(content);fieldLabel(c,"HTTPS kontrol sunucusu");server=edit(c,"https://sunucunuz.example",linked()?host:prefs.getString("endpoint",""),1,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);fieldLabel(c,"İstemci erişim anahtarı");credential=edit(c,"Gizli erişim anahtarı","",1,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);credential.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);credential.setSaveEnabled(false);c.addView(label("Anahtar yalnız uygulama oturumunda tutulur; kaynak kodda ve taslaklarda bulunmaz.",12,MUTED,false));button(c,"Bağlantıyı doğrula",true,this::connect);button(c,"Bağlantıyı kes",false,()->{if(busy){announce("Devam eden istek tamamlandıktan sonra çıkın.");return;}key="";host="";selected="";detail=null;jobs=new JSONArray();monitor=null;credential.setText("");updateConnection();announce("Oturum kapatıldı. Sunucudaki projeler korunur.");});LinearLayout file=card(content);fieldLabel(file,"Özel çıktı arşiv adresi (isteğe bağlı)");archive=edit(file,"https://drive.google.com/…",prefs.getString("archive",""),1,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);button(file,"Arşiv adresini kaydet",false,()->{try{String a=archive.getText().toString().trim();if(!a.isEmpty())a=StudioRules.endpoint(a);prefs.edit().putString("archive",a).apply();announce("Arşiv ayarı kaydedildi.");}catch(Exception e){announce(e.getMessage());}});LinearLayout info=card(content);info.addView(label("Sürüm 1.09 · Test",17,INK,true));info.addView(label("Bağımsız Android kontrol istemcisi. GPU, model veya ücretli servis içermez. Gerçek üretim, ses, altyazı ve kalite ölçümü uyumlu sunucuda yapılır. Yayın imzası değildir.",13,MUTED,false));button(info,"Yerel taslağı temizle",false,()->new AlertDialog.Builder(this).setMessage("Yalnızca cihazdaki sahne ve anlatım taslağı silinsin mi?").setNegativeButton("Vazgeç",null).setPositiveButton("Temizle",(d,w)->{draftPrompt="";draftSpeech="";storeDraft();announce("Taslak temizlendi. Bulut projelerine dokunulmadı.");}).show());}
    private interface Work{JSONObject run()throws Exception;}
    private void task(Work w,Consumer<JSONObject> done,boolean quiet){if(busy){if(!quiet)announce("Bir işlem sürüyor; lütfen bekleyin.");return;}busy=true;executor.execute(()->{try{JSONObject result=w.run();ui.post(()->{if(destroyed)return;busy=false;try{done.accept(result);}catch(Exception e){announce("Beklenmeyen sunucu yanıtı.");}});}catch(Exception ex){ui.post(()->{if(destroyed)return;busy=false;String m=ex.getMessage();if(ex instanceof java.net.SocketTimeoutException)m="Bağlantı zaman aşımı. Aynı istekle yeniden deneyin.";else if(ex instanceof java.net.UnknownHostException||ex instanceof javax.net.ssl.SSLException)m="Sunucu adresi veya güvenli bağlantı doğrulanamadı.";else if(!(ex instanceof java.io.IOException||ex instanceof IllegalArgumentException))m="İşlem tamamlanamadı; sunucu yanıtı geçersiz.";announce(m);});}});}
    private void connect(){if(busy){announce("İşlem sürüyor.");return;}try{final String h=StudioRules.endpoint(server.getText().toString());final String k=credential.getText().toString().trim();if(k.length()<32||k.length()>480)throw new IllegalArgumentException("Geçerli istemci anahtarı girin.");new AlertDialog.Builder(this).setTitle("Sunucuyu doğrula").setMessage("Erişim anahtarı yalnız bu HTTPS adresine gönderilecek:\n"+h).setNegativeButton("Vazgeç",null).setPositiveButton("Bağlan",(d,i)->{announce("Bağlantı doğrulanıyor…");task(()->CloudClient.call(h,k,"/health","GET",null,null),j->{if(!"online".equals(j.optString("status"))){announce("Uyumlu çevrimiçi kontrol sunucusu doğrulanamadı.");return;}host=h;key=k;prefs.edit().putString("endpoint",h).apply();selected=h.equals(prefs.getString("job_host",""))?prefs.getString("last_job",""):"";detail=null;jobs=new JSONArray();monitor=null;cursor="";if(credential!=null)credential.setText("");updateConnection();announce("Bağlantı kuruldu. GPU çalışırlığı ayrıca izlenir.");},false);}).show();}catch(Exception e){announce(e.getMessage());}}
    private JSONObject payload()throws Exception{capture();storeDraft();boolean tts=draftAudio==1;StudioRules.validate(draftPrompt,tts,draftSpeech,seconds(),draftChain);JSONObject b=new JSONObject();b.put("prompt",draftPrompt.trim());b.put("vertical",true);b.put("fps",24);b.put("resolution",new String[]{"1080p","2k","4k"}[draftRes]);b.put("audio_mode",tts?"tts":"silent");b.put("direction_profile",draftPhysics?"physics":"creative");b.put("continuity_mode",draftChain?"chain":"none");b.put("neural_upscale",draftUpscale);String lang=draftLang==0?"tr":"en";b.put("language",lang);b.put("subtitles",tts);if(tts){b.put("speech_text",draftSpeech.trim());b.put("voice",StudioRules.voice(lang,draftVoice==1));}else b.put("duration_seconds",seconds());return b;}
    private void submit(){try{JSONObject body=payload();if(!linked()){announce("Önce Ayarlar'dan bulut sunucusuna bağlanın; taslak korundu.");render(2);return;}if(busy){announce("İşlem sürüyor.");return;}String hash=StudioRules.hash(host+"\n"+body.toString()),old=prefs.getString("pending_hash",""),pending=hash.equals(old)?prefs.getString("pending_id",""):"";final String rid=pending.isEmpty()?UUID.randomUUID().toString():pending;final String h=host,k=key;
        new AlertDialog.Builder(this).setTitle("Üretimi kuyruğa ekle").setMessage((draftAudio==1?"Anlatımlı video (süre sesle belirlenir)":seconds()+" saniye")+" · "+new String[]{"1080p","2K","4K"}[draftRes]+"\nGPU yoksa iş bekler. Bu işlem yeni bir üretim isteği gönderir.").setNegativeButton("Vazgeç",null).setPositiveButton("Kuyruğa ekle",(d,w)->{prefs.edit().putString("pending_hash",hash).putString("pending_id",rid).apply();announce("Üretim isteği gönderiliyor…");task(()->CloudClient.call(h,k,"/jobs","POST",body,rid),j->{String id=StudioRules.jobId(j.optString("id"));prefs.edit().remove("pending_hash").remove("pending_id").putString("last_job",id).putString("job_host",h).apply();selected=id;detail=j;jobs=new JSONArray();render(1);announce("İstek alındı. Gerçek durum sunucudan izlenir.");loadProjects(false);},false);}).show();}catch(Exception e){announce(e.getMessage());}}
    private void projects(){section(content,"Projeler","İş kuyruğu, üretim ilerlemesi ve kalite raporu.");LinearLayout summary=card(content);metrics=label("Sunucuya bağlanıldığında proje sayıları görünür.",13,MUTED,false);summary.addView(metrics);button(summary,"Projeleri yenile",true,()->loadProjects(false));button(summary,"Proje kimliğiyle aç",false,()->{EditText input=new EditText(this);input.setSingleLine(true);input.setHint("UUID");new AlertDialog.Builder(this).setTitle("Proje kimliği").setView(input).setNegativeButton("Vazgeç",null).setPositiveButton("Aç",(d,w)->{try{readJob(StudioRules.jobId(input.getText().toString().trim()),false);}catch(Exception e){announce(e.getMessage());}}).show();});jobPanel=card(content);projectList=vertical();content.addView(projectList);paintProjects();paintDetail();}
    private void loadProjects(boolean append){if(!linked()){announce("Projeleri görmek için önce sunucuya bağlanın.");return;}final String h=host,k=key,after=append?cursor:"";task(()->{JSONObject result=new JSONObject();result.put("list",CloudClient.call(h,k,"/jobs?limit=30"+(after.isEmpty()?"":"&before="+Uri.encode(after)),"GET",null,null));try{result.put("monitor",CloudClient.call(h,k,"/monitor","GET",null,null));}catch(Exception ignored){}return result;},all->{JSONObject list=all.optJSONObject("list");if(list==null)throw new IllegalArgumentException();JSONArray a=list.optJSONArray("jobs");if(!append)jobs=new JSONArray();if(a!=null)for(int i=0;i<a.length();i++)jobs.put(a.optJSONObject(i));cursor=list.optString("next_before","");if("null".equals(cursor))cursor="";monitor=all.optJSONObject("monitor");if(tab==1){paintProjects();if(!selected.isEmpty())readJob(selected,true);}},false);}
    private void paintProjects(){if(projectList==null||metrics==null)return;if(monitor!=null){JSONObject c=monitor.optJSONObject("project_counts");if(c!=null)metrics.setText("Bekleyen  "+c.optInt("queued")+"     Üretim  "+c.optInt("running")+"     Tamamlanan  "+c.optInt("completed"));}else metrics.setText(linked()?"Canlı sayaç henüz alınmadı.":"Sunucu bağlantısı gerekli.");projectList.removeAllViews();if(jobs.length()==0){projectList.addView(label(linked()?"Henüz gösterilecek proje yok.":"Çevrimdışı: bulut arşivi gösterilmiyor.",14,MUTED,false));}for(int i=0;i<jobs.length();i++){JSONObject j=jobs.optJSONObject(i);if(j==null)continue;String id=j.optString("id");String p=j.optString("prompt","Video");if(p.length()>100)p=p.substring(0,100)+"…";LinearLayout item=card(projectList);item.addView(label(StudioRules.status(j.optString("status")),12,BLUE,true));item.addView(label(p,16,INK,true));button(item,"Projeyi aç",false,()->readJob(id,false));}if(!cursor.isEmpty())button(projectList,"Daha fazla proje",false,()->loadProjects(true));}
    private void readJob(String id,boolean quiet){if(!linked()){if(!quiet)announce("Önce bağlanın.");return;}try{final String job=StudioRules.jobId(id),h=host,k=key;task(()->CloudClient.call(h,k,"/jobs/"+job,"GET",null,null),j->{selected=job;detail=j;prefs.edit().putString("last_job",job).putString("job_host",h).apply();if(tab==1)paintDetail();},quiet);}catch(Exception e){if(!quiet)announce(e.getMessage());}}
    private void paintDetail(){if(jobPanel==null)return;jobPanel.removeAllViews();if(detail==null){jobPanel.addView(label("Proje seçilmedi",15,MUTED,true));return;}JSONObject j=detail;String state=j.optString("status");jobState=label(StudioRules.status(state),18,"completed".equals(state)?GREEN:BLUE,true);jobPanel.addView(jobState);jobPanel.addView(label(selected,11,MUTED,false));String reason=j.optString("reason","");if(!reason.isEmpty())jobPanel.addView(label(reason,12,MUTED,false));JSONObject progress=j.optJSONObject("sequence_progress");if(progress!=null){int done=progress.optInt("completed"),total=progress.optInt("total");if(total>0){ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgress(StudioRules.progress(done,total));bar.setProgressTintList(ColorStateList.valueOf(BLUE));jobPanel.addView(bar,new LinearLayout.LayoutParams(-1,dp(14)));jobPanel.addView(label("Sahne: "+done+" / "+total,13,MUTED,false));}}JSONObject review=j.optJSONObject("visual_review");if(review!=null)jobPanel.addView(label("Teknik kalite: "+review.optString("technical_status","raporlandı")+" · Görsel doğruluk ayrıca incelenmelidir.",13,MUTED,false));if("failed".equals(state)||"interrupted".equals(state))button(jobPanel,"Kayıtlı sahnelerden devam et",false,this::resume);JSONObject output=j.optJSONObject("result");if("completed".equals(state)&&output!=null&&!output.optString("file").isEmpty()){String file=output.optString("file");jobPanel.addView(label(file,14,INK,true));jobPanel.addView(label("Süre: "+output.optDouble("seconds",0)+" sn · Özel arşivde",12,MUTED,false));button(jobPanel,"Özel arşivi aç",true,this::openArchive);button(jobPanel,"Dosya adını kopyala",false,()->copy(file));}button(jobPanel,"Kimliği kopyala",false,()->copy(selected));}
    private void resume(){if(!linked()||selected.isEmpty()||busy)return;new AlertDialog.Builder(this).setTitle("GPU işlemi gerçekten durdu mu?").setMessage("Önceki çalışanın durduğunu doğruladıysanız aynı iş kimliğiyle devam edin. Bu işlem yeni bir video oluşturmaz.").setNegativeButton("Vazgeç",null).setPositiveButton("Durdu, devam et",(d,w)->{String id=StudioRules.jobId(selected),h=host,k=key;task(()->CloudClient.call(h,k,"/jobs/"+id+"/resume?confirm_stopped=true","POST",null,null),j->{detail=j;if(tab==1)paintDetail();announce("Devam isteği alındı.");},false);}).show();}
    private void copy(String s){((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("AIANATOMY",s));announce("Panoya kopyalandı.");}
    private void openArchive(){try{String url=prefs.getString("archive","");if(url.isEmpty()){render(2);announce("Önce özel arşiv adresinizi ayarlayın.");return;}startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(StudioRules.endpoint(url))));}catch(Exception e){announce("Arşiv adresi açılamadı.");}}
}
