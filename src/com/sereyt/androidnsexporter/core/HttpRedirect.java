package com.sereyt.androidnsexporter.core;

import java.net.MalformedURLException;
import java.net.URL;

/** Follows same-host redirects, including the http-to-https upgrade. */
public final class HttpRedirect {

    private HttpRedirect() {
    }

    public static boolean isRedirect(int code) {
        return code == 301 || code == 302 || code == 303
                || code == 307 || code == 308;
    }

    public static String resolve(String currentUrl, String location) {
        if (location == null || location.trim().isEmpty()) {
            return null;
        }
        try {
            URL base = new URL(currentUrl);
            URL next = new URL(base, location.trim());
            String protocol = next.getProtocol();
            if (!("http".equalsIgnoreCase(protocol) || "https".equalsIgnoreCase(protocol))
                    || next.getHost() == null || next.getHost().isEmpty()) {
                return null;
            }
            if (!base.getHost().equalsIgnoreCase(next.getHost())) {
                return null;
            }
            if ("https".equalsIgnoreCase(base.getProtocol())
                    && "http".equalsIgnoreCase(protocol)) {
                return null;
            }
            return next.toString();
        } catch (MalformedURLException e) {
            return null;
        }
    }
}
