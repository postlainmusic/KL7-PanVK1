package com.postlain.kl7gpusystem.lingua

import android.app.LocaleManager
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import android.util.Log
import com.postlain.platform.BundledCatalogs
import com.postlain.platform.ExperiencePreferences
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.LinkedHashMap
import java.util.Locale

/** Android-only catalog loader and locale preference adapter, without global Locale mutation. */
class AndroidLinguaController(context: Context) {
    companion object {
        private const val KEY = "interface_language"
        private const val PLATFORM_SYNC = "lingua.platform_locale_initialized"
        private const val REGION = "regional_locale"
        private const val MEDIA_AUDIO = "media_audio_language"
        private const val MEDIA_SUBTITLE = "media_subtitle_language"
    }

    private val app = context.applicationContext
    private val preferences: SharedPreferences =
        app.getSharedPreferences("postlain_console", Context.MODE_PRIVATE)
    private val runtime = LinguaRuntime()
    private val loadedModules = LinkedHashMap<String, String>()
    private val updater: AndroidLinguaPackUpdater

    init {
        for (tag in BundledCatalogs.LANGUAGES) load(app, tag)
        if (!runtime.hasCatalog("en")) {
            val essentials = linkedMapOf(
                "nav.home" to "HOME",
                "nav.library" to "LIBRARY",
                "nav.system" to "SYSTEM",
                "language.title" to "Language & Region"
            )
            runtime.register("en", essentials)
        }
        updater = AndroidLinguaPackUpdater(app, this, preferences)
        updater.loadCached()
        refreshModuleCatalogs()
        syncPlatformLocale(true)
        resolvePreference()
    }

    fun registerVerified(tag: String, messages: Map<String, String>) {
        runtime.register(tag, messages)
        resolvePreference()
    }

    fun refreshModuleCatalogs() {
        var updated = false
        for (tag in arrayOf("en", "vi")) {
            val id = "lingua-$tag"
            val version = CoreModuleCatalog.moduleVersion(app, id)
            if (version == "bundled" || version == loadedModules[tag]) continue
            try {
                val pack = CoreModuleCatalog.dataModule(app, id) ?: continue
                if (pack.length() !in 8..10_000) continue
                val translations = LinkedHashMap<String, String>()
                val keys = pack.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = pack.get(key)
                    require(value is String) { "Non-text locale entry" }
                    translations[key] = value
                }
                runtime.register(tag, translations)
                loadedModules[tag] = version
                updated = true
            } catch (error: Exception) {
                Log.w("PostlainLingua", "Signed modular catalog rejected: $tag", error)
            }
        }
        if (updated) resolvePreference()
    }

    fun startRemoteUpdate() { updater.start() }
    fun shutdown() { updater.shutdown() }

    private fun load(context: Context, tag: String) {
        try {
            context.assets.open("lingua/$tag.json").use {
                BundledCatalogs.register(runtime, tag, it)
            }
        } catch (error: Exception) {
            Log.e("PostlainLingua", "Bundled $tag catalog rejected: " + error.javaClass.simpleName)
        }
        try {
            context.assets.open("lingua/system/$tag.json").use {
                BundledCatalogs.registerSystemMessages(runtime, tag, it)
            }
        } catch (error: Exception) {
            Log.e("PostlainLingua", "Bundled System messages rejected for $tag: " + error.javaClass.simpleName)
        }
    }

    fun runtime(): LinguaRuntime = runtime
    fun text(id: String): String = runtime.text(id)

    fun experiencePreferences(): ExperiencePreferences =
        ExperiencePreferences.load(
            preferences.getString(ExperiencePreferences.STORAGE_KEY, null),
            preferences.getString(KEY, LinguaRuntime.DEFAULT)
        )

    fun preference(): String = experiencePreferences().language()
    fun resetTheme() { saveExperience(experiencePreferences().withDefaultTheme()) }

    private fun saveExperience(value: ExperiencePreferences) {
        preferences.edit()
            .putString(ExperiencePreferences.STORAGE_KEY, value.serialize())
            .putString(KEY, value.language()).apply()
    }

    fun available(tag: String): Boolean = runtime.hasCatalog(tag)
    fun regionalPreference(): String = "system"
    fun regionalLocale(): String {
        var locales = Resources.getSystem().configuration.locales
        if (Build.VERSION.SDK_INT >= 33) {
            app.getSystemService(LocaleManager::class.java)?.let { locales = it.systemLocales }
        }
        val locale = if (locales.isEmpty) Locale.getDefault() else locales[0]
        return locale.toLanguageTag()
    }

    fun chooseRegion(tag: String) {
        preferences.edit().remove(REGION).apply()
        runtime.notifyChanged()
    }

    fun formattedNumber(value: Long): String = numberFormat().format(value)
    fun formattedDate(timestampMs: Long): String = dateFormat().format(Date(timestampMs))

    fun numberFormat(): NumberFormat =
        NumberFormat.getNumberInstance(Locale.forLanguageTag(regionalLocale()))

    fun dateFormat(): DateFormat =
        DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.forLanguageTag(regionalLocale()))

    fun mediaAudio(): String = preferences.getString(MEDIA_AUDIO, "auto") ?: "auto"
    fun mediaSubtitle(): String = preferences.getString(MEDIA_SUBTITLE, "auto") ?: "auto"

    fun chooseMediaAudio(tag: String) { chooseMedia(MEDIA_AUDIO, tag) }
    fun chooseMediaSubtitle(tag: String) { chooseMedia(MEDIA_SUBTITLE, tag) }

    private fun chooseMedia(key: String, tag: String) {
        val normalized = if (tag == "auto") tag else LinguaRuntime.canonical(tag)
        preferences.edit().putString(key, normalized).apply()
        runtime.notifyChanged()
    }

    fun choose(tag: String) {
        val normalized = if (tag == "system") tag else LinguaRuntime.canonical(tag)
        if (normalized != "system" && !runtime.hasCatalog(normalized))
            throw IllegalStateException("Missing bundled catalog")
        saveExperience(experiencePreferences().withLanguage(normalized))
        if (Build.VERSION.SDK_INT >= 33) {
            app.getSystemService(LocaleManager::class.java)?.applicationLocales =
                if (normalized == "system") LocaleList()
                else LocaleList(Locale.forLanguageTag(normalized))
        }
        resolvePreference()
    }

    /** Android 13+ per-app locale changes may originate outside POSTLAIN. */
    fun syncPlatformLocale(initial: Boolean) {
        if (Build.VERSION.SDK_INT < 33) return
        try {
            val manager = app.getSystemService(LocaleManager::class.java) ?: return
            if (initial && !preferences.getBoolean(PLATFORM_SYNC, false)) {
                val existing = preference()
                if (preferences.contains(KEY) && existing != "system")
                    manager.applicationLocales = LocaleList(Locale.forLanguageTag(existing))
                preferences.edit().putBoolean(PLATFORM_SYNC, true).apply()
                return
            }
            val selected = manager.applicationLocales
            val fromSystem = if (selected.isEmpty) "system"
                else LinguaRuntime.canonical(selected[0].toLanguageTag())
            if (fromSystem != preference()) {
                saveExperience(experiencePreferences().withLanguage(fromSystem))
                resolvePreference()
            }
        } catch (_: RuntimeException) {
            Log.w("PostlainLingua", "Platform locale sync skipped")
        }
    }

    fun refreshSystemLocale(): Boolean {
        if (preference() != "system") return false
        val before = runtime.selected()
        resolvePreference()
        return before != runtime.selected()
    }

    private fun resolvePreference() {
        val locales = app.resources.configuration.locales
        val systemLocale = if (locales.isEmpty) Locale.getDefault() else locales[0]
        experiencePreferences().applyLanguage(runtime, systemLocale.toLanguageTag())
    }
}
