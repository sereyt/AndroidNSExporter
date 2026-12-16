package com.sereyt.androidnsexporter.core;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Random;

/** Nightscout → LibreView measurement mapping, ported from the Go project. */
public final class Transform {

    public static final long RECORD_SCHEDULED = 160000000000L;
    public static final long RECORD_UNSCHEDULED = 260000000000L;
    public static final long RECORD_INSULIN = 360000000000L;
    public static final long RECORD_FOOD = 460000000000L;
    public static final long RECORD_GENERIC = 560000000000L;

    private static final int MIN_SGV = 40;
    private static final int MAX_SGV = 400;

    private Transform() {
    }

    public static JSONObject toScheduled(GlucoseEntry e) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("valueInMgPerDl", e.sgv);
        JSONObject ext = new JSONObject();
        ext.put("factoryTimestamp", TimeUtil.utcIso(e.factoryTimestampMs));
        ext.put("lowOutOfRange", ((int) e.sgv) <= MIN_SGV ? "true" : "false");
        ext.put("highOutOfRange", ((int) e.sgv) >= MAX_SGV ? "true" : "false");
        ext.put("isFirstAfterTimeChange", false);
        ext.put("canMerge", "true");
        o.put("extendedProperties", ext);
        o.put("recordNumber", RECORD_SCHEDULED + e.timestampMs / 1000L);
        o.put("timestamp", TimeUtil.localIso(e.timestampMs));
        return o;
    }

    public static JSONObject toUnscheduled(GlucoseEntry e, Random random) throws JSONException {
        long shiftMs = random.nextInt(3) * 60000L;
        JSONObject o = new JSONObject();
        o.put("valueInMgPerDl", e.sgv);
        JSONObject ext = new JSONObject();
        ext.put("factoryTimestamp", TimeUtil.utcIso(e.factoryTimestampMs));
        ext.put("lowOutOfRange", ((int) e.sgv) <= MIN_SGV ? "true" : "false");
        ext.put("highOutOfRange", ((int) e.sgv) >= MAX_SGV ? "true" : "false");
        ext.put("trendArrow", toLibreDirection(e.direction));
        ext.put("isActionable", true);
        ext.put("isFirstAfterTimeChange", false);
        o.put("extendedProperties", ext);
        o.put("recordNumber", RECORD_UNSCHEDULED + e.timestampMs / 1000L);
        o.put("timestamp", TimeUtil.localIso(e.timestampMs + shiftMs));
        return o;
    }

    public static JSONObject toInsulin(Treatment t) throws JSONException {
        JSONObject o = new JSONObject();
        JSONObject ext = new JSONObject();
        ext.put("factoryTimestamp", TimeUtil.utcIso(t.createdAtMs));
        o.put("extendedProperties", ext);
        o.put("recordNumber", RECORD_INSULIN + t.createdAtMs / 1000L);
        o.put("timestamp", TimeUtil.localIso(t.createdAtMs));
        o.put("units", t.insulin);
        o.put("insulinType", t.isLongActing() ? "LongActing" : "RapidActing");
        return o;
    }

    public static JSONObject toFood(Treatment t) throws JSONException {
        JSONObject o = new JSONObject();
        JSONObject ext = new JSONObject();
        ext.put("factoryTimestamp", TimeUtil.utcIso(t.createdAtMs));
        o.put("extendedProperties", ext);
        o.put("recordNumber", RECORD_FOOD + t.createdAtMs / 1000L);
        o.put("timestamp", TimeUtil.localIso(t.createdAtMs));
        o.put("gramsCarbs", (int) t.carbs);
        o.put("foodType", "Unknown");
        return o;
    }

    public static String toLibreDirection(String nsDirection) {
        if (nsDirection == null) {
            return "Stable";
        }
        switch (nsDirection) {
            case "Flat":
                return "Stable";
            case "FortyFiveDown":
            case "SingleDown":
            case "DoubleDown":
            case "TripleDown":
                return "Falling";
            case "FortyFiveUp":
            case "SingleUp":
            case "DoubleUp":
            case "TripleUp":
                return "Rising";
            default:
                return "Stable";
        }
    }

    public static JSONArray capabilities() {
        JSONArray a = new JSONArray();
        a.put("scheduledContinuousGlucose");
        a.put("unscheduledContinuousGlucose");
        a.put("bloodGlucose");
        a.put("insulin");
        a.put("food");
        a.put("generic-com.abbottdiabetescare.informatics.exercise");
        a.put("generic-com.abbottdiabetescare.informatics.customnote");
        a.put("generic-com.abbottdiabetescare.informatics.ondemandalarm.low");
        a.put("generic-com.abbottdiabetescare.informatics.ondemandalarm.high");
        a.put("generic-com.abbottdiabetescare.informatics.ondemandalarm.projectedlow");
        a.put("generic-com.abbottdiabetescare.informatics.ondemandalarm.projectedhigh");
        a.put("generic-com.abbottdiabetescare.informatics.sensorstart");
        a.put("generic-com.abbottdiabetescare.informatics.error");
        a.put("generic-com.abbottdiabetescare.informatics.isfGlucoseAlarm");
        a.put("generic-com.abbottdiabetescare.informatics.alarmSetting");
        return a;
    }
}
