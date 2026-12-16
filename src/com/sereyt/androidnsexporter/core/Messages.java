package com.sereyt.androidnsexporter.core;

import java.util.Locale;

/**
 * Localization hook for the Android-independent core. The Android application
 * installs a provider that resolves the keys against string resources; JVM
 * tests and uninitialized contexts fall back to the English literal.
 */
public final class Messages {

    public interface Provider {
        String get(String key, Object... args);
    }

    private static volatile Provider provider;

    private Messages() {
    }

    public static void setProvider(Provider newProvider) {
        provider = newProvider;
    }

    public static String get(String key, String fallback, Object... args) {
        Provider current = provider;
        if (current != null) {
            try {
                String localized = current.get(key, args);
                if (localized != null && !localized.isEmpty()) {
                    return localized;
                }
            } catch (Exception ignored) {
                // fall back to the English literal
            }
        }
        if (args == null || args.length == 0) {
            return fallback;
        }
        try {
            return String.format(Locale.getDefault(), fallback, args);
        } catch (Exception ignored) {
            return fallback;
        }
    }
}
