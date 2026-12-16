package com.sereyt.androidnsexporter.ui;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;

import com.sereyt.androidnsexporter.R;

/**
 * Applies the saved language and light/dark/system choice before the activity
 * creates its content. Activities that stay in the back stack call
 * ensureChrome() in onResume so changes made in Settings propagate.
 */
public abstract class ThemedActivity extends Activity {

    private boolean appliedDark;
    private String appliedLanguage = "";

    @Override
    protected void attachBaseContext(Context newBase) {
        appliedLanguage = LanguageManager.getLanguage(newBase);
        super.attachBaseContext(LanguageManager.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        appliedDark = ThemeManager.isDark(this);
        setTheme(appliedDark ? R.style.AppThemeDark : R.style.AppThemeLight);
        super.onCreate(savedInstanceState);
    }

    protected boolean ensureChrome() {
        boolean languageChanged = !LanguageManager.getLanguage(this).equals(appliedLanguage);
        if (ThemeManager.isDark(this) != appliedDark || languageChanged) {
            recreate();
            return true;
        }
        return false;
    }
}
