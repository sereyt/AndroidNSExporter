package com.sereyt.androidnsexporter;

import android.content.Context;

import com.sereyt.androidnsexporter.core.Messages;
import com.sereyt.androidnsexporter.ui.LanguageManager;

import java.util.HashMap;
import java.util.Map;

/** Resolves core message keys against Android string resources. */
public final class AndroidMessages implements Messages.Provider {

    private final Context context;
    private final Map<String, Integer> ids = new HashMap<>();

    public AndroidMessages(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public String get(String key, Object... args) {
        int id;
        synchronized (ids) {
            Integer cached = ids.get(key);
            if (cached == null) {
                id = context.getResources().getIdentifier(key, "string", context.getPackageName());
                ids.put(key, id);
            } else {
                id = cached;
            }
        }
        if (id == 0) {
            return "";
        }
        try {
            Context localized = LanguageManager.wrap(context);
            return localized.getString(id, args);
        } catch (Exception e) {
            return "";
        }
    }
}
