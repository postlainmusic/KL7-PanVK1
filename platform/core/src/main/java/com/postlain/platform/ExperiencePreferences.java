package com.postlain.platform;

import com.postlain.kl7gpusystem.lingua.LinguaRuntime;
import com.postlain.kl7gpusystem.prism.PrismTheme;
import java.util.Locale;

public final class ExperiencePreferences {
    public static final int SCHEMA = 1;
    public static final String STORAGE_KEY = "experience_preferences";
    public static final String SYSTEM = "system";
    private final String language;
    private final String themeId;

    public ExperiencePreferences(String language, String themeId) {
        this.language = SYSTEM.equals(language) ? SYSTEM : LinguaRuntime.canonical(language);
        if (!com.postlain.foundation.PortableAppearance.themeIdValid(themeId)) {
            throw new IllegalArgumentException("Invalid theme ID");
        }
        this.themeId = themeId;
    }

    public static ExperiencePreferences load(String stored, String legacyLanguage) {
        kotlin.Pair<String,String> fields =
                com.postlain.foundation.PortablePreferenceCodec.decode(stored,SCHEMA);
        if(fields != null) {
            try { return new ExperiencePreferences(fields.getFirst(),fields.getSecond()); }
            catch(IllegalArgumentException invalid) { /* Recover using legacy locale. */ }
        }
        try { return new ExperiencePreferences(legacyLanguage,PrismTheme.DEFAULT_ID); }
        catch(IllegalArgumentException invalid) {
            return new ExperiencePreferences(LinguaRuntime.DEFAULT,PrismTheme.DEFAULT_ID);
        }
    }
    public String serialize() {
        return com.postlain.foundation.PortablePreferenceCodec.encode(SCHEMA,language,themeId);
    }

    public String language() { return language; }
    public String themeId() { return themeId; }
    public ExperiencePreferences withLanguage(String tag) {
        return new ExperiencePreferences(tag, themeId);
    }
    public ExperiencePreferences withDefaultTheme() {
        return new ExperiencePreferences(language, PrismTheme.DEFAULT_ID);
    }
    public PrismTheme theme() { return PrismTheme.defaults(); }

    public void applyLanguage(LinguaRuntime runtime, String systemLanguage) {
        String requested = language;
        if (SYSTEM.equals(requested)) {
            try {
                requested = LinguaRuntime.canonical(systemLanguage);
            } catch (IllegalArgumentException invalid) {
                requested = LinguaRuntime.DEFAULT;
            }
        }
        String primary = Locale.forLanguageTag(requested).getLanguage();
        runtime.select(com.postlain.foundation.PortableLanguagePolicy.resolveAvailableLocale(
                requested, runtime.hasCatalog(requested), runtime.hasCatalog(primary)));
    }
}
