package com.postlain.kl7gpusystem.lingua;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Android-only catalog loader and user preference adapter. No global Locale mutation. */
public final class AndroidLinguaController {
    private static final String KEY="interface_language";
    private static final String PLATFORM_SYNC="lingua.platform_locale_initialized";
    private static final String REGION="regional_locale";
    private static final String MEDIA_AUDIO="media_audio_language";
    private static final String MEDIA_SUBTITLE="media_subtitle_language";
    private final SharedPreferences preferences;
    private final Context app;
    private final LinguaRuntime runtime=new LinguaRuntime();
    private final AndroidLinguaPackUpdater updater;

    public AndroidLinguaController(Context context){
        app=context.getApplicationContext();
        preferences=app.getSharedPreferences("postlain_console",Context.MODE_PRIVATE);
        load(app,"en");
        load(app,"vi");
        if(!runtime.hasCatalog("en")){
            Map<String,String> essentials=new LinkedHashMap<>();
            essentials.put("nav.home","HOME");
            essentials.put("nav.cinema","CINEMA");
            essentials.put("nav.library","LIBRARY");
            essentials.put("nav.system","SYSTEM");
            essentials.put("language.title","Language & Region");
            runtime.register("en",essentials);
        }
        updater=new AndroidLinguaPackUpdater(app,this,preferences);
        updater.loadCached();
        syncPlatformLocale(true);
        resolvePreference();
    }

    /** Installed catalog was authenticated and schema-validated by the package service. */
    void registerVerified(String tag,Map<String,String> messages){
        runtime.register(tag,messages);
        resolvePreference();
    }
    public void startRemoteUpdate(){updater.start();}
    public void shutdown(){updater.shutdown();}

    private void load(Context context,String tag){
        try(InputStream in=context.getAssets().open("lingua/"+tag+".json");
            ByteArrayOutputStream data=new ByteArrayOutputStream()){
            byte[] chunk=new byte[4096];int n;
            while((n=in.read(chunk))!=-1){
                if(data.size()+n>256*1024)throw new IllegalArgumentException("Catalog too large");
                data.write(chunk,0,n);
            }
            JSONObject parsed=new JSONObject(new String(data.toByteArray(),StandardCharsets.UTF_8));
            Map<String,String> messages=new LinkedHashMap<>();
            Iterator<String> keys=parsed.keys();
            while(keys.hasNext()){
                String key=keys.next();
                messages.put(key,parsed.getString(key));
            }
            runtime.register(tag,messages);
        }catch(Exception e){
            Log.e("PostlainLingua","Bundled "+tag+" catalog rejected: "+e.getClass().getSimpleName());
        }
    }

    public LinguaRuntime runtime(){return runtime;}
    public String text(String id){return runtime.text(id);}
    public String preference(){
        String value=preferences.getString(KEY,"en");
        return value==null?"en":value;
    }
    public boolean available(String tag){return runtime.hasCatalog(tag);}
    public String regionalPreference(){return preferences.getString(REGION,"system");}
    public String regionalLocale(){
        String choice=regionalPreference();
        String tag="system".equals(choice)?Locale.getDefault().toLanguageTag():choice;
        try{return LinguaRuntime.canonical(tag);}
        catch(IllegalArgumentException invalid){return "en";}
    }
    public void chooseRegion(String tag){
        if(!"system".equals(tag))tag=LinguaRuntime.canonical(tag);
        preferences.edit().putString(REGION,tag).apply();
        runtime.notifyChanged();
    }
    public String formattedNumber(long value){return numberFormat().format(value);}
    public String formattedDate(long timestampMs){return dateFormat().format(new java.util.Date(timestampMs));}
    public java.text.NumberFormat numberFormat(){return java.text.NumberFormat.getNumberInstance(Locale.forLanguageTag(regionalLocale()));}
    public java.text.DateFormat dateFormat(){return java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM,Locale.forLanguageTag(regionalLocale()));}
    public String mediaAudio(){return preferences.getString(MEDIA_AUDIO,"auto");}
    public String mediaSubtitle(){return preferences.getString(MEDIA_SUBTITLE,"auto");}
    public void chooseMediaAudio(String tag){chooseMedia(MEDIA_AUDIO,tag);}
    public void chooseMediaSubtitle(String tag){chooseMedia(MEDIA_SUBTITLE,tag);}
    private void chooseMedia(String key,String tag){
        if(!"auto".equals(tag))tag=LinguaRuntime.canonical(tag);
        preferences.edit().putString(key,tag).apply();
        runtime.notifyChanged();
    }
    public void choose(String tag){
        if(!"system".equals(tag))tag=LinguaRuntime.canonical(tag);
        if(!"system".equals(tag)&&!runtime.hasCatalog(tag))
            throw new IllegalStateException("Missing bundled catalog");
        preferences.edit().putString(KEY,tag).apply();
        if(android.os.Build.VERSION.SDK_INT>=33){
            android.app.LocaleManager manager=app.getSystemService(android.app.LocaleManager.class);
            if(manager!=null)manager.setApplicationLocales("system".equals(tag)?
                new android.os.LocaleList():new android.os.LocaleList(Locale.forLanguageTag(tag)));
        }
        resolvePreference();
    }
    /** The Android 13+ per-app language setting can be changed outside POSTLAIN. */
    public void syncPlatformLocale(boolean initial){
        if(android.os.Build.VERSION.SDK_INT<33)return;
        try{
            android.app.LocaleManager manager=app.getSystemService(android.app.LocaleManager.class);
            if(manager==null)return;
            if(initial&&!preferences.getBoolean(PLATFORM_SYNC,false)){
                String existing=preference();
                if(preferences.contains(KEY)&&!"system".equals(existing))
                    manager.setApplicationLocales(new android.os.LocaleList(Locale.forLanguageTag(existing)));
                preferences.edit().putBoolean(PLATFORM_SYNC,true).apply();
                return;
            }
            android.os.LocaleList selected=manager.getApplicationLocales();
            String fromSystem=selected.isEmpty()?"system":LinguaRuntime.canonical(selected.get(0).toLanguageTag());
            if(!fromSystem.equals(preference())){
                preferences.edit().putString(KEY,fromSystem).apply();
                resolvePreference();
            }
        }catch(RuntimeException failure){Log.w("PostlainLingua","Platform locale sync skipped");}
    }

    public boolean refreshSystemLocale(){
        if(!"system".equals(preference()))return false;
        String before=runtime.selected();
        resolvePreference();
        return !before.equals(runtime.selected());
    }
    private void resolvePreference(){
        String wanted=preference();
        if("system".equals(wanted)){
            try{
                android.os.LocaleList locales=app.getResources().getConfiguration().getLocales();
                wanted=LinguaRuntime.canonical((locales.isEmpty()?Locale.getDefault():locales.get(0)).toLanguageTag());
            }
            catch(IllegalArgumentException ignored){wanted="en";}
        }else{
            try{wanted=LinguaRuntime.canonical(wanted);}
            catch(IllegalArgumentException invalid){wanted="en";}
        }
        String lang=Locale.forLanguageTag(wanted).getLanguage();
        if(!runtime.hasCatalog(wanted)&&!runtime.hasCatalog(lang))wanted="en";
        runtime.select(wanted);
    }
}
