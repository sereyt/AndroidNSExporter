package com.sereyt.androidnsexporter.core;

import org.json.JSONObject;

import java.util.regex.Pattern;

public class Treatment {
    private static final Pattern LONG_ACTING = Pattern.compile("(?s).*(Lantus|Toujeo).*");

    public String id = "";
    public long createdAtMs;
    public double insulin;
    public double carbs;
    public String insulinInjections = "";
    public String eventType = "";

    /** Returns null when created_at is missing, mirroring the Go client filter. */
    public static Treatment fromJson(JSONObject o) {
        if (o == null) {
            return null;
        }
        Long ts = TimeUtil.parseTimestamp(o.opt("created_at"));
        if (ts == null || ts <= 0) {
            return null;
        }
        Treatment t = new Treatment();
        t.id = o.optString("_id", "");
        t.createdAtMs = ts;
        t.insulin = o.optDouble("insulin", 0);
        t.carbs = o.optDouble("carbs", 0);
        t.eventType = o.optString("eventType", "");
        Object injections = o.opt("insulinInjections");
        if (injections != null && !"null".equals(String.valueOf(injections))) {
            t.insulinInjections = String.valueOf(injections);
        }
        return t;
    }

    /** Same rule as the reference implementation: Lantus/Toujeo in the injection list. */
    public boolean isLongActing() {
        return LONG_ACTING.matcher(insulinInjections).matches();
    }
}
