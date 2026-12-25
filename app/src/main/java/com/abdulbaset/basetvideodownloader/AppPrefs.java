package com.abdulbaset.basetvideodownloader;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

/** Language and theme choices, applied app-wide. */
public final class AppPrefs {

    private static final String PREFS = "bvd_prefs";
    private static final String KEY_LANGUAGE = "app_language";
    private static final String KEY_THEME = "app_theme";

    public static final String LANGUAGE_ARABIC = "ar";
    public static final String LANGUAGE_ENGLISH = "en";

    public static final String THEME_SYSTEM = "system";
    public static final String THEME_LIGHT = "light";
    public static final String THEME_DARK = "dark";

    private AppPrefs() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String language(Context context) {
        return prefs(context).getString(KEY_LANGUAGE, LANGUAGE_ARABIC);
    }

    public static String theme(Context context) {
        return prefs(context).getString(KEY_THEME, THEME_SYSTEM);
    }

    public static void applyLanguage(Context context, String tag) {
        prefs(context).edit().putString(KEY_LANGUAGE, tag).apply();
        applyLocale(tag);
    }

    public static void applyTheme(Context context, String theme) {
        prefs(context).edit().putString(KEY_THEME, theme).apply();
        AppCompatDelegate.setDefaultNightMode(nightModeFor(theme));
    }

    /** Called once when the process starts so the saved choice is in force everywhere. */
    public static void applySaved(Context context) {
        AppCompatDelegate.setDefaultNightMode(nightModeFor(theme(context)));
        applyLocale(language(context));
    }

    private static void applyLocale(String tag) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag));
    }

    private static int nightModeFor(String theme) {
        if (THEME_LIGHT.equals(theme)) return AppCompatDelegate.MODE_NIGHT_NO;
        if (THEME_DARK.equals(theme)) return AppCompatDelegate.MODE_NIGHT_YES;
        return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    }
}
