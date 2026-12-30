package com.rasaser.free.aianatomy;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

/** Independent, public client-side input checks. No credentials or service installation. */
final class StudioRules {
    private StudioRules() {}
    static String endpoint(String raw) {
        String value=raw.trim().replaceAll("/+$", "");
        URI parsed;
        try { parsed=URI.create(value); } catch (RuntimeException ex) { throw new IllegalArgumentException("Geçerli HTTPS adresi yazın."); }
        if (!"https".equalsIgnoreCase(parsed.getScheme()) || parsed.getHost()==null || parsed.getRawUserInfo()!=null || parsed.getRawQuery()!=null || parsed.getRawFragment()!=null || parsed.getPort()==0)
            throw new IllegalArgumentException("HTTPS adresi gerekli; sorgu veya kullanıcı bilgisi kullanmayın.");
        return value;
    }
    static String jobId(String value) {
        if (value==null || !value.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")) throw new IllegalArgumentException("Geçersiz proje kimliği.");
        return UUID.fromString(value).toString();
    }
    static int characters(String text){return text.codePointCount(0,text.length());}
    static final class PasteResult {
        final String text; final int cursor;
        PasteResult(String value,int position){text=value;cursor=position;}
    }
    static String mergeText(String current,int selectionStart,int selectionEnd,String pasted,int limit){return pasteEdit(current,selectionStart,selectionEnd,pasted,limit).text;}
    static PasteResult pasteEdit(String current,int selectionStart,int selectionEnd,String pasted,int limit){
        if(current==null||pasted==null||pasted.isEmpty()||limit<1)throw new IllegalArgumentException("Geçerli bir metin gerekli.");
        int a=current.length(),b=current.length();
        if(selectionStart>=0&&selectionEnd>=0){a=Math.min(current.length(),Math.min(selectionStart,selectionEnd));b=Math.min(current.length(),Math.max(selectionStart,selectionEnd));}
        if(a==b&&insidePair(current,a)){a++;b++;}
        else{if(insidePair(current,a))a--;if(insidePair(current,b))b++;}
        String merged=current.substring(0,a)+pasted+current.substring(b);
        if(characters(merged)>limit)throw new IllegalArgumentException("Metin "+limit+" karakter sınırını aşıyor. Önce bir bölümünü kısaltın.");
        return new PasteResult(merged,a+pasted.length());
    }
    private static boolean insidePair(String s,int i){return i>0&&i<s.length()&&Character.isLowSurrogate(s.charAt(i))&&Character.isHighSurrogate(s.charAt(i-1));}
    static void validate(String prompt, boolean voiced, String speech, double seconds, boolean chain) {
        if (prompt==null || prompt.trim().isEmpty() || prompt.codePointCount(0,prompt.length())>4000) throw new IllegalArgumentException("Sahne metni 1–4000 karakter olmalı.");
        if (voiced) {
            if (speech==null || speech.trim().isEmpty() || speech.codePointCount(0,speech.length())>40000) throw new IllegalArgumentException("Seslendirme metni 1–40000 karakter olmalı.");
        } else if (!Double.isFinite(seconds) || seconds<1 || seconds>120 || (chain && seconds<=4)) {
            throw new IllegalArgumentException("1–120 saniye seçin; referans zinciri için 4 saniyeden uzun olmalı.");
        }
    }
    static void checkCapabilities(int aspect,int output,int refs,boolean tts,int lang,int gender){
        if(output!=1)throw new IllegalArgumentException("Resim üretimi mevcut bulut motorunda henüz desteklenmiyor. Taslağınız korundu.");
        if(aspect!=0)throw new IllegalArgumentException("16:9 yatay üretim mevcut bulut motorunda henüz desteklenmiyor. 9:16 seçin.");
        if(refs>0)throw new IllegalArgumentException("Referans görseller cihazda kayıtlı; mevcut GPU sunucusu görsel yükleme kabul etmiyor. Görselleri kaldırmadan üretim başlatılmaz.");
        if(tts&&lang==0&&gender==1)throw new IllegalArgumentException("Türkçe erkek sesi mevcut bulut motorunda henüz yok. Türkçe kadın veya İngilizce seçin.");
    }
    static String clean(String raw){return raw==null||"null".equalsIgnoreCase(raw.trim())?"":raw.trim();}
    static int productionProgress(String state,int completed,int total){
        if("completed".equals(state))return 100;
        if("queued".equals(state))return 0;
        if("reported_completed".equals(state))return 99;
        if(total>0)return Math.min(99,progress(completed,total));
        return -1;
    }
    static String voice(String language, boolean male) {
        if ("tr".equals(language)) {if(male)throw new IllegalArgumentException("Türkçe erkek sesi henüz desteklenmiyor.");return "ema";}
        if ("en".equals(language)) return male?"kokoro_male":"kokoro_female";
        throw new IllegalArgumentException("Desteklenmeyen ses dili.");
    }
    static String status(String state) {
        switch(state) {
            case "queued":return "GPU bekleniyor";
            case "running":return "Üretim sürüyor";
            case "interrupted":return "Kesildi · devam edilebilir";
            case "failed":return "Üretim başarısız";
            case "reported_completed":return "Dosya doğrulaması bekleniyor";
            case "completed":return "Çıktı doğrulandı";
            default:return "Durum: "+state;
        }
    }
    static String hash(String value) {
        try {
            byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder b=new StringBuilder();for (byte v:bytes) b.append(String.format(java.util.Locale.ROOT,"%02x",v&255));return b.toString();
        } catch(Exception ex){throw new IllegalStateException("SHA-256 kullanılamıyor",ex);}
    }
    static int progress(int done,int count) { return count<=0?0:(int)Math.max(0,Math.min(100,100L*done/count)); }
}
