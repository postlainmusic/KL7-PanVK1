package com.postlain.kl7gpusystem.lingua;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import com.postlain.kl7gpusystem.PostlainModuleManager;
import org.json.JSONObject;
import java.util.Iterator;
import com.postlain.platform.BundledCatalogs;
import com.postlain.platform.ExperiencePreferences;
import java.io.InputStream;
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
        for (String tag : BundledCatalogs.LANGUAGES) load(app, tag);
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
        refreshModuleCatalogs();
        syncPlatformLocale(true);
        resolvePreference();
    }

    /** Installed catalog was authenticated and schema-validated by the package service. */
    void registerVerified(String tag,Map<String,String> messages){
        runtime.register(tag,messages);
        resolvePreference();
    }
    private final Map<String,String> loadedModules=new LinkedHashMap<>();
    public void refreshModuleCatalogs(){
        boolean updated=false;
        for(String tag:new String[]{"en","vi"}){
            String id="lingua-"+tag,version=PostlainModuleManager.moduleVersion(app,id);
            if("bundled".equals(version)||version.equals(loadedModules.get(tag)))continue;
            try{
                JSONObject pack=PostlainModuleManager.dataModule(app,id);
                if(pack==null||pack.length()<8||pack.length()>10000)continue;
                Map<String,String> translations=new LinkedHashMap<>();
                Iterator<String> keys=pack.keys();
                while(keys.hasNext()){
                    String key=keys.next();
                    Object value=pack.get(key);
                    if(!(value instanceof String))throw new IllegalArgumentException("Non-text locale entry");
                    translations.put(key,(String)value);
                }
                runtime.register(tag,translations);
                loadedModules.put(tag,version);
                updated=true;
            }catch(Exception error){
                Log.w("PostlainLingua","Signed modular catalog rejected: "+tag,error);
            }
        }
        if(updated)resolvePreference();
    }
    public void startRemoteUpdate(){updater.start();}
    public void shutdown(){updater.shutdown();}

    private void load(Context context,String tag){
        try(InputStream in=context.getAssets().open("lingua/"+tag+".json")){
            BundledCatalogs.register(runtime, tag, in);
        }catch(Exception e){
            Log.e("PostlainLingua","Bundled "+tag+" catalog rejected: "+e.getClass().getSimpleName());
        }
        try(InputStream in=context.getAssets().open("lingua/system/"+tag+".json")){
            BundledCatalogs.registerSystemMessages(runtime, tag, in);
        }catch(Exception e){
            Log.e("PostlainLingua","Bundled System messages rejected for "+tag+": "+e.getClass().getSimpleName());
        }
    }

    public LinguaRuntime runtime(){return runtime;}
    public String text(String id){return runtime.text(id);}
    public ExperiencePreferences experiencePreferences() {
        return ExperiencePreferences.load(preferences.getString(ExperiencePreferences.STORAGE_KEY, null),
                preferences.getString(KEY, LinguaRuntime.DEFAULT));
    }
    public String preference() { return experiencePreferences().language(); }
    public void resetTheme() { saveExperience(experiencePreferences().withDefaultTheme()); }
    private void saveExperience(ExperiencePreferences value) {
        preferences.edit().putString(ExperiencePreferences.STORAGE_KEY, value.serialize())
                .putString(KEY, value.language()).apply();
    }
    public boolean available(String tag){return runtime.hasCatalog(tag);}
    public String regionalPreference(){return "system";}
    public String regionalLocale(){
        android.os.LocaleList locales=android.content.res.Resources.getSystem().getConfiguration().getLocales();
        if(android.os.Build.VERSION.SDK_INT>=33){
            android.app.LocaleManager manager=app.getSystemService(android.app.LocaleManager.class);
            if(manager!=null) locales=manager.getSystemLocales();
        }
        Locale locale=locales.isEmpty()?Locale.getDefault():locales.get(0);
        return locale.toLanguageTag();
    }
    public void chooseRegion(String tag){
        preferences.edit().remove(REGION).apply();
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
        saveExperience(experiencePreferences().withLanguage(tag));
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
                saveExperience(experiencePreferences().withLanguage(fromSystem));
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
        android.os.LocaleList locales = app.getResources().getConfiguration().getLocales();
        Locale systemLocale = locales.isEmpty() ? Locale.getDefault() : locales.get(0);
        experiencePreferences().applyLanguage(runtime, systemLocale.toLanguageTag());
    }
}
