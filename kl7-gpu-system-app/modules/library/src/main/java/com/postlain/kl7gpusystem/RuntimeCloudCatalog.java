package com.postlain.kl7gpusystem;

import android.os.Build;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.function.Consumer;

/** Read-only advisory catalog. Never downloads, activates or executes driver code. */
final class RuntimeCloudCatalog {
    private static final String BASE="https://postlain-runtime-catalog.postlain-music.workers.dev";
    private RuntimeCloudCatalog() {}

    static void check(ConsoleHost host,Consumer<String> onResult) {
        boolean kl7=String.valueOf(Build.MANUFACTURER).toUpperCase(Locale.ROOT).contains("TECNO") &&
            String.valueOf(Build.MODEL).toUpperCase(Locale.ROOT).equals("KL7");
        new Thread(()->{
            String status="Cloud catalog: unavailable (offline profile retained)";
            HttpURLConnection connection=null;
            try{
                URL endpoint=new URL(BASE+"/v1/catalog?device="+(kl7?"kl7":"generic"));
                connection=(HttpURLConnection)endpoint.openConnection();
                connection.setConnectTimeout(4000);
                connection.setReadTimeout(4000);
                connection.setInstanceFollowRedirects(false);
                if(connection.getResponseCode()!=200)throw new IllegalStateException("Catalog HTTP response");
                if(connection.getContentLengthLong()>16000)throw new IllegalStateException("Oversized catalog");
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                try(InputStream stream=connection.getInputStream()){
                    byte[] buffer=new byte[2048];int n;
                    while((n=stream.read(buffer))!=-1){
                        if(bytes.size()+n>16000)throw new IllegalStateException("Oversized catalog");
                        bytes.write(buffer,0,n);
                    }
                }
                JSONObject body=new JSONObject(new String(bytes.toByteArray(),StandardCharsets.UTF_8));
                if(!"postlain-runtime-catalog-v1".equals(body.optString("protocol")) ||
                   !"gtav".equals(body.optString("runtime")) ||
                   body.optBoolean("gameplayVerified",true) ||
                   body.optBoolean("executableUpdatesAllowed",true))
                    throw new IllegalStateException("Untrusted catalog contract");
                JSONObject profile=body.getJSONObject("defaultProfile");
                status="Cloud catalog: online · "+body.optString("device")+
                    " · "+profile.optString("mode")+
                    " · PanVK gameplay unqualified";
            }catch(Exception failure){
                PostlainLogger.info("runtime","CATALOG_UNAVAILABLE",failure.getClass().getSimpleName());
            }finally{if(connection!=null)connection.disconnect();}
            final String finalStatus=status;
            host.runOnUiThread(()->onResult.accept(finalStatus));
        },"Postlain-Runtime-Catalog").start();
    }
}
