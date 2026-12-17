package com.sereyt.androidnsexporter.core;

import org.json.JSONObject;

public class GlucoseEntry {
    public String id = "";
    public long timestampMs;
    public long factoryTimestampMs;
    public double sgv;
    public String direction = "";

    /**
     * Port of the Nightscout glucose mapping. `date` is the primary timestamp
     * in modern Nightscout (15+); dateString/created_at are fallbacks.
     */
    public static GlucoseEntry fromJson(JSONObject o) {
        if (o == null) {
            return null;
        }
        Long ts = null;
        if (o.has("date")) {
            ts = TimeUtil.parseTimestamp(o.opt("date"));
        }
        if (ts == null && o.has("dateString")) {
            ts = TimeUtil.parseTimestamp(o.opt("dateString"));
        }
        if (ts == null && o.has("created_at")) {
            ts = TimeUtil.parseTimestamp(o.opt("created_at"));
        }
        if (ts == null || ts <= 0) {
            return null;
        }

        double sgv = o.optDouble("sgv", Double.NaN);
        // Android intentionally ignores non-positive sgv records. The Go
        // reference exports them with lowOutOfRange; documented in README.
        if (Double.isNaN(sgv) || sgv <= 0) {
            return null;
        }

        Long factory = null;
        if (o.has("sysTime")) {
            factory = TimeUtil.parseTimestamp(o.opt("sysTime"));
        }
        if (factory == null || factory <= 0) {
            factory = ts;
        }

        GlucoseEntry e = new GlucoseEntry();
        e.id = o.optString("_id", "");
        e.timestampMs = ts;
        e.factoryTimestampMs = factory;
        e.sgv = sgv;
        e.direction = o.optString("direction", "");
        return e;
    }
}
