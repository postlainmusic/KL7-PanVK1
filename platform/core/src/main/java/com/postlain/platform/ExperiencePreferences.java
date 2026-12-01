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
        if (stored != null && stored.length() <= 200) {
            String[] fields = stored.split("\n", -1);
            if (fields.length == 3 && Integer.toString(SCHEMA).equals(fields[0])) {
                try {
                    return new ExperiencePreferences(fields[1], fields[2]);
                } catch (IllegalArgumentException invalid) {
                    // Recover with the last legacy language or the default.
                }
            }
        }
        try {
            return new ExperiencePreferences(legacyLanguage, PrismTheme.DEFAULT_ID);
        } catch (IllegalArgumentException invalid) {
            return new ExperiencePreferences(LinguaRuntime.DEFAULT, PrismTheme.DEFAULT_ID);
        }
    }

    public String serialize() {
        return SCHEMA + "\n" + language + "\n" + themeId;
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
        runtime.select(runtime.hasCatalog(requested) || runtime.hasCatalog(primary)
                ? requested : LinguaRuntime.DEFAULT);
    }
}
