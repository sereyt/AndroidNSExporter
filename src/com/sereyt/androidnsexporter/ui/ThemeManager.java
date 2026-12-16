package com.sereyt.androidnsexporter.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

/** Stores and resolves the three-way appearance preference. */
public final class ThemeManager {

    private static final String PREFS = "ui";
    private static final String KEY_THEME = "theme";

    public static final String SYSTEM = "system";
    public static final String LIGHT = "light";
    public static final String DARK = "dark";

    private ThemeManager() {
    }

    public static String getMode(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String mode = prefs.getString(KEY_THEME, SYSTEM);
        if (LIGHT.equals(mode) || DARK.equals(mode)) {
            return mode;
        }
        return SYSTEM;
    }

    public static void setMode(Context context, String mode) {
        if (!LIGHT.equals(mode) && !DARK.equals(mode)) {
            mode = SYSTEM;
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_THEME, mode)
                .apply();
    }

    public static boolean isDark(Context context) {
        String mode = getMode(context);
        if (DARK.equals(mode)) {
            return true;
        }
        if (LIGHT.equals(mode)) {
            return false;
        }
        int uiMode = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }
}
