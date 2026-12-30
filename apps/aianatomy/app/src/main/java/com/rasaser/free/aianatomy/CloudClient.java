package com.rasaser.free.aianatomy;

import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Transport for an explicitly configured, user-authorized HTTPS service. */
final class CloudClient {
    static JSONObject call(String base,String credential,String path,String method,JSONObject request,String requestId) throws Exception {
        if(credential.length()<32 || credential.length()>480 || credential.contains("\n") || credential.contains("\r")) throw new IOException("Geçerli istemci erişim anahtarı girin.");
        HttpURLConnection c=(HttpURLConnection)new URL(StudioRules.endpoint(base)+path).openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setUseCaches(false);
            c.setRequestMethod(method);c.setRequestProperty("Authorization","Bearer "+credential);c.setRequestProperty("Accept","application/json");
            if(requestId!=null)c.setRequestProperty("Idempotency-Key",requestId);
            if(request!=null){
                byte[] payload=request.toString().getBytes(StandardCharsets.UTF_8);
                c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");c.setFixedLengthStreamingMode(payload.length);
                try(OutputStream out=c.getOutputStream()){out.write(payload);}
            }
            int code=c.getResponseCode();
            if(code<200||code>=300){
                if(code==401||code==403)throw new IOException("Erişim reddedildi. İstemci anahtarını kontrol edin.");
                if(code>=300&&code<400)throw new IOException("Güvenlik nedeniyle yönlendirme izlenmedi.");
                if(code==429)throw new IOException("Sunucu sınırına ulaşıldı. Bir süre sonra tekrar deneyin.");
                throw new IOException("Sunucu yanıtı: HTTP "+code);
            }
            ByteArrayOutputStream data=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){
                byte[] buffer=new byte[8192];int n;
                while((n=in.read(buffer))!=-1){if(data.size()+n>524288)throw new IOException("Sunucu yanıtı çok büyük.");data.write(buffer,0,n);}
            }
            return new JSONObject(data.toString("UTF-8"));
        } finally { c.disconnect(); }
    }
}
