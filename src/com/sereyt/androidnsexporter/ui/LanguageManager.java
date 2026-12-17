package com.sereyt.androidnsexporter.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import java.util.Locale;

/** Stores the in-app language and wraps contexts with the chosen locale. */
public final class LanguageManager {

    private static final String PREFS = "ui";
    private static final String KEY_LANGUAGE = "language";

    public static final String AVAR = "av";
    public static final String BELARUSIAN = "be";
    public static final String BULGARIAN = "bg";
    public static final String GERMAN = "de";
    public static final String ENGLISH = "en";
    public static final String KUMYK = "kum";
    public static final String POLISH = "pl";
    public static final String RUSSIAN = "ru";
    public static final String UKRAINIAN = "uk";

    /** Alphabetical by language code (and by English name). */
    private static final String[] CODES = {
            AVAR, BELARUSIAN, BULGARIAN, GERMAN, ENGLISH, KUMYK, POLISH, RUSSIAN, UKRAINIAN
    };
    private static final String[] NAMES = {
            "Авар мацӀ (draft)", "Беларуская", "Български", "Deutsch", "English",
            "Къумукъ тил (draft)", "Polski", "Русский", "Українська"
    };

    private LanguageManager() {
    }

    public static boolean isSupported(String language) {
        if (language == null) {
            return false;
        }
        for (String code : CODES) {
            if (code.equals(language)) {
                return true;
            }
        }
        return false;
    }

    public static String[] getLanguageCodes() {
        return CODES.clone();
    }

    public static String[] getLanguageNames() {
        return NAMES.clone();
    }

    public static String getLanguageName(String language) {
        for (int i = 0; i < CODES.length; i++) {
            if (CODES[i].equals(language)) {
                return NAMES[i];
            }
        }
        return "English";
    }

    public static String getLanguage(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String language = prefs.getString(KEY_LANGUAGE, "");
        return isSupported(language) ? language : "";
    }

    public static void setLanguage(Context context, String language) {
        if (!isSupported(language)) {
            language = ENGLISH;
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LANGUAGE, language)
                .apply();
    }

    public static String getEffectiveLanguage(Context context) {
        String saved = getLanguage(context);
        if (!saved.isEmpty()) {
            return saved;
        }
        Locale locale = context.getResources().getConfiguration().getLocales().get(0);
        String system = locale.getLanguage();
        return isSupported(system) ? system : ENGLISH;
    }

    /**
     * Returns a context whose resources use the chosen language. With no saved
     * preference the system locale is kept, which is the pre-localization
     * behaviour for existing installations.
     */
    public static Context wrap(Context base) {
        String language = getLanguage(base);
        if (!isSupported(language)) {
            return base;
        }
        Locale locale = Locale.forLanguageTag(language);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        config.setLayoutDirection(locale);
        return base.createConfigurationContext(config);
    }
}
