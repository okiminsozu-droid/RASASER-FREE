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
    static void validate(String prompt, boolean voiced, String speech, double seconds, boolean chain) {
        if (prompt==null || prompt.trim().isEmpty() || prompt.codePointCount(0,prompt.length())>4000) throw new IllegalArgumentException("Sahne metni 1–4000 karakter olmalı.");
        if (voiced) {
            if (speech==null || speech.trim().isEmpty() || speech.codePointCount(0,speech.length())>40000) throw new IllegalArgumentException("Seslendirme metni 1–40000 karakter olmalı.");
        } else if (!Double.isFinite(seconds) || seconds<1 || seconds>120 || (chain && seconds<=4)) {
            throw new IllegalArgumentException("1–120 saniye seçin; referans zinciri için 4 saniyeden uzun olmalı.");
        }
    }
    static String voice(String language, boolean male) {
        if ("tr".equals(language)) return "ema";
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
