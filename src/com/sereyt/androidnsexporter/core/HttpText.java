package com.sereyt.androidnsexporter.core;

import org.json.JSONObject;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns HTTP error bodies into short, readable text without leaking raw HTML. */
public final class HttpText {

    private HttpText() {
    }

    /** Short message for the UI: JSON message/reason, HTML title or clean text. */
    public static String detail(String body, int maxChars) {
        return shorten(extract(body), maxChars);
    }

    /** Longer, cleaned body for the diagnostic log. */
    public static String excerpt(String body, int maxChars) {
        if (body == null) {
            return "";
        }
        String trimmed = body.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return shorten(collapse(trimmed), maxChars);
        }
        return shorten(collapse(stripHtml(trimmed)), maxChars);
    }

    public static String statusReason(int code) {
        switch (code) {
            case 400: return "Bad Request";
            case 401: return "Unauthorized";
            case 403: return "Forbidden";
            case 404: return "Not Found";
            case 405: return "Method Not Allowed";
            case 408: return "Request Timeout";
            case 409: return "Conflict";
            case 429: return "Too Many Requests";
            case 500: return "Internal Server Error";
            case 502: return "Bad Gateway";
            case 503: return "Service Unavailable";
            case 504: return "Gateway Timeout";
            default: return "HTTP " + code;
        }
    }

    private static String extract(String body) {
        if (body == null) {
            return "";
        }
        String trimmed = body.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        if (trimmed.startsWith("{")) {
            try {
                JSONObject object = new JSONObject(trimmed);
                String[] keys = {"message", "reason", "error_description", "error", "detail"};
                for (String key : keys) {
                    String value = object.optString(key, "");
                    if (!value.trim().isEmpty()) {
                        return collapse(stripHtml(value));
                    }
                }
            } catch (Exception ignored) {
                // not JSON; continue with HTML/plain text
            }
        }
        String title = extractTag(trimmed, "title");
        if (!title.isEmpty()) {
            return collapse(stripHtml(title));
        }
        String heading = extractTag(trimmed, "h1");
        if (!heading.isEmpty()) {
            return collapse(stripHtml(heading));
        }
        return collapse(stripHtml(trimmed));
    }

    private static String extractTag(String html, String tag) {
        Pattern pattern = Pattern.compile("<" + tag + "[^>]*>(.*?)</" + tag + ">",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        Matcher matcher = pattern.matcher(html);
        return matcher.find() ? matcher.group(1) : "";
    }

    private static String stripHtml(String html) {
        String text = html.replaceAll("(?is)<script.*?</script>", " ")
                .replaceAll("(?is)<style.*?</style>", " ")
                .replaceAll("(?s)<[^>]+>", " ");
        // Decode &amp; last so "&amp;lt;" does not turn into "<".
        return text.replace("&nbsp;", " ")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&#x27;", "'")
                .replace("&amp;", "&");
    }

    private static String collapse(String text) {
        return text.replaceAll("\\s+", " ").trim();
    }

    private static String shorten(String text, int maxChars) {
        if (maxChars <= 0 || text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, maxChars).trim() + "…";
    }
}
