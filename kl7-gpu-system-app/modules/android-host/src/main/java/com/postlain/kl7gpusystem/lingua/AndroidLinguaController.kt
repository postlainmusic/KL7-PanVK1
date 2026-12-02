package com.postlain.kl7gpusystem.lingua

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import org.json.JSONObject
import java.util.Iterator
import com.postlain.platform.BundledCatalogs
import com.postlain.platform.ExperiencePreferences
import java.io.InputStream
import java.util.LinkedHashMap
import java.util.Locale
import java.util.Map

/** Android-only catalog loader and user preference adapter. No global Locale mutation. */
class AndroidLinguaController {
private lateinit var preferences: SharedPreferences
private lateinit var app: Context
private val runtime: LinguaRuntime = LinguaRuntime()
private lateinit var updater: AndroidLinguaPackUpdater
public constructor(context: Context) {
        app=context.getApplicationContext()

        preferences=app.getSharedPreferences("postlain_console",Context.MODE_PRIVATE)

        for (tag in BundledCatalogs.LANGUAGES) load(app, tag)

        if(!runtime.hasCatalog("en")){
            var essentials: MutableMap<String,String> = LinkedHashMap<>()

            essentials.put("nav.home","HOME")

            essentials.put("nav.library","LIBRARY")

            essentials.put("nav.system","SYSTEM")

            essentials.put("language.title","Language & Region")

            runtime.register("en",essentials)

        }
        updater=AndroidLinguaPackUpdater(app,this,preferences)

        updater.loadCached()

        refreshModuleCatalogs()

        syncPlatformLocale(true)

        resolvePreference()

    }


    /** Installed catalog was authenticated and schema-validated by the package service. */fun registerVerified(tag: String, messages: MutableMap<String,String>): Unit {
        runtime.register(tag,messages)

        resolvePreference()

    }
private val loadedModules: MutableMap<String,String> = LinkedHashMap<>()
public fun refreshModuleCatalogs(): Unit {
        var updated: Boolean = false

        for (tag in arrayOf("en","vi")){
            var id: String = "lingua-"+tag,version=CoreModuleCatalog.moduleVersion(app,id)

            if("bundled".equals(version)||version.equals(loadedModules.get(tag)))continue

            try{
                var pack: JSONObject = CoreModuleCatalog.dataModule(app,id)

                if(pack==null||pack.length()<8||pack.length()>10000)continue

                var translations: MutableMap<String,String> = LinkedHashMap<>()

                var keys: Iterator<String> = pack.keys()

                while(keys.hasNext()){
                    var key: String = keys.next()

                    var value: Any = pack.get(key)

                    if(!(value is String))throw IllegalArgumentException("Non-text locale entry")

                    translations.put(key,(value as String))

                }
                runtime.register(tag,translations)

                loadedModules.put(tag,version)

                updated=true

            }catch (error: Exception){
                Log.w("PostlainLingua","Signed modular catalog rejected: "+tag,error)

            }
        }
        if(updated)resolvePreference()

    }
public fun startRemoteUpdate(): Unit {updater.start()
}
public fun shutdown(): Unit {updater.shutdown()
}
private fun load(context: Context, tag: String): Unit {
        try { val in = context.getAssets().open("lingua/"+tag+".json")
 
            BundledCatalogs.register(runtime, tag, in)

        }catch (e: Exception){
            Log.e("PostlainLingua","Bundled "+tag+" catalog rejected: "+e.javaClass.simpleName)

        }
        try { val in = context.getAssets().open("lingua/system/"+tag+".json")
 
            BundledCatalogs.registerSystemMessages(runtime, tag, in)

        }catch (e: Exception){
            Log.e("PostlainLingua","Bundled System messages rejected for "+tag+": "+e.javaClass.simpleName)

        }
    }
public fun runtime(): LinguaRuntime {return runtime
}
public fun text(id: String): String {return runtime.text(id)
}
public fun experiencePreferences(): ExperiencePreferences {
        return ExperiencePreferences.load(preferences.getString(ExperiencePreferences.STORAGE_KEY, null),
                preferences.getString(KEY, LinguaRuntime.DEFAULT))

    }
public fun preference(): String { return experiencePreferences().language()
 }
public fun resetTheme(): Unit { saveExperience(experiencePreferences().withDefaultTheme())
 }
private fun saveExperience(value: ExperiencePreferences): Unit {
        preferences.edit().putString(ExperiencePreferences.STORAGE_KEY, value.serialize())
                .putString(KEY, value.language()).apply()

    }
public fun available(tag: String): Boolean {return runtime.hasCatalog(tag)
}
public fun regionalPreference(): String {return "system"
}
public fun regionalLocale(): String {
        android.os.LocaleList locales=android.content.res.Resources.getSystem().getConfiguration().getLocales()

        if(android.os.Build.VERSION.SDK_INT>=33){
            android.app.LocaleManager manager=app.getSystemService(android.app.LocaleManager::class.java)

            if(manager!=null) locales=manager.getSystemLocales()

        }
        var locale: Locale = locales.isEmpty()?Locale.getDefault():locales.get(0)

        return locale.toLanguageTag()

    }
public fun chooseRegion(tag: String): Unit {
        preferences.edit().remove(REGION).apply()

        runtime.notifyChanged()

    }
public fun formattedNumber(value: Long): String {return numberFormat().format(value)
}
public fun formattedDate(timestampMs: Long): String {return dateFormat().format(java.util.Date(timestampMs))
}
public fun numberFormat(): java.text.NumberFormat {return java.text.NumberFormat.getNumberInstance(Locale.forLanguageTag(regionalLocale()))
}
public fun dateFormat(): java.text.DateFormat {return java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM,Locale.forLanguageTag(regionalLocale()))
}
public fun mediaAudio(): String {return preferences.getString(MEDIA_AUDIO,"auto")
}
public fun mediaSubtitle(): String {return preferences.getString(MEDIA_SUBTITLE,"auto")
}
public fun chooseMediaAudio(tag: String): Unit {chooseMedia(MEDIA_AUDIO,tag)
}
public fun chooseMediaSubtitle(tag: String): Unit {chooseMedia(MEDIA_SUBTITLE,tag)
}
private fun chooseMedia(key: String, tag: String): Unit {
        if(!"auto".equals(tag))tag=LinguaRuntime.canonical(tag)

        preferences.edit().putString(key,tag).apply()

        runtime.notifyChanged()

    }
public fun choose(tag: String): Unit {
        if(!"system".equals(tag))tag=LinguaRuntime.canonical(tag)

        if(!"system".equals(tag)&&!runtime.hasCatalog(tag))
            throw IllegalStateException("Missing bundled catalog")

        saveExperience(experiencePreferences().withLanguage(tag))

        if(android.os.Build.VERSION.SDK_INT>=33){
            android.app.LocaleManager manager=app.getSystemService(android.app.LocaleManager::class.java)

            if(manager!=null)manager.setApplicationLocales("system".equals(tag)?
                android.os.LocaleList():android.os.LocaleList(Locale.forLanguageTag(tag)))

        }
        resolvePreference()

    }

    /** The Android 13+ per-app language setting can be changed outside POSTLAIN. */public fun syncPlatformLocale(initial: Boolean): Unit {
        if(android.os.Build.VERSION.SDK_INT<33)return

        try{
            android.app.LocaleManager manager=app.getSystemService(android.app.LocaleManager::class.java)

            if(manager==null)return

            if(initial&&!preferences.getBoolean(PLATFORM_SYNC,false)){
                var existing: String = preference()

                if(preferences.contains(KEY)&&!"system".equals(existing))
                    manager.setApplicationLocales(android.os.LocaleList(Locale.forLanguageTag(existing)))

                preferences.edit().putBoolean(PLATFORM_SYNC,true).apply()

                return

            }
            android.os.LocaleList selected=manager.getApplicationLocales()

            var fromSystem: String = selected.isEmpty()?"system":LinguaRuntime.canonical(selected.get(0).toLanguageTag())

            if(!fromSystem.equals(preference())){
                saveExperience(experiencePreferences().withLanguage(fromSystem))

                resolvePreference()

            }
        }catch (failure: RuntimeException){Log.w("PostlainLingua","Platform locale sync skipped")
}
    }
public fun refreshSystemLocale(): Boolean {
        if(!"system".equals(preference()))return false

        var before: String = runtime.selected()

        resolvePreference()

        return !before.equals(runtime.selected())

    }
private fun resolvePreference(): Unit {
        android.os.LocaleList locales = app.getResources().getConfiguration().getLocales()

        var systemLocale: Locale = locales.isEmpty() ? Locale.getDefault() : locales.get(0)

        experiencePreferences().applyLanguage(runtime, systemLocale.toLanguageTag())

    }
companion object {
private val KEY: String = "interface_language"
private val PLATFORM_SYNC: String = "lingua.platform_locale_initialized"
private val REGION: String = "regional_locale"
private val MEDIA_AUDIO: String = "media_audio_language"
private val MEDIA_SUBTITLE: String = "media_subtitle_language"
}

}

