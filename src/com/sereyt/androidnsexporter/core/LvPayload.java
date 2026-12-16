package com.sereyt.androidnsexporter.core;

import com.sereyt.androidnsexporter.data.Profile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Builds the exact LibreView measurement-import payload used by the Go client. */
public final class LvPayload {

    private LvPayload() {
    }

    public static JSONObject build(Profile p, String token,
                                   JSONArray scheduled, JSONArray unscheduled,
                                   JSONArray insulin, JSONArray food) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("UserToken", safe(token));
        root.put("GatewayType", safe(p.lvGatewayType));
        root.put("Domain", safe(p.lvDomain));

        JSONObject deviceData = new JSONObject();

        JSONObject deviceSettings = new JSONObject();
        JSONObject factoryConfig = new JSONObject();
        factoryConfig.put("UOM", safe(p.lvUom));
        deviceSettings.put("factoryConfig", factoryConfig);
        deviceSettings.put("firmwareVersion", safe(p.firmwareVersion));

        JSONObject misc = new JSONObject();
        misc.put("selectedLanguage", safe(p.selectedLanguage));
        misc.put("valueGlucoseTargetRangeLowInMgPerDl", p.targetLow);
        misc.put("valueGlucoseTargetRangeHighInMgPerDl", p.targetHigh);
        misc.put("selectedTimeFormat", safe(p.selectedTimeFormat));
        misc.put("selectedCarbType", safe(p.selectedCarbType));
        deviceSettings.put("miscellaneous", misc);
        deviceData.put("deviceSettings", deviceSettings);

        JSONObject header = new JSONObject();
        JSONObject device = new JSONObject();
        device.put("hardwareDescriptor", safe(p.hardwareDescriptor));
        device.put("osVersion", safe(p.osVersion));
        device.put("modelName", safe(p.modelName));
        device.put("osType", safe(p.osType));
        device.put("uniqueIdentifier", safe(p.uniqueIdentifier));
        device.put("hardwareName", safe(p.hardwareName));
        header.put("device", device);
        deviceData.put("header", header);

        JSONObject log = new JSONObject();
        log.put("capabilities", Transform.capabilities());
        log.put("bloodGlucoseEntries", new JSONArray());
        log.put("genericEntries", new JSONArray());
        log.put("ketoneEntries", new JSONArray());
        log.put("scheduledContinuousGlucoseEntries", scheduled == null ? new JSONArray() : scheduled);
        log.put("insulinEntries", insulin == null ? new JSONArray() : insulin);
        log.put("foodEntries", food == null ? new JSONArray() : food);
        log.put("unscheduledContinuousGlucoseEntries", unscheduled == null ? new JSONArray() : unscheduled);
        deviceData.put("measurementLog", log);

        root.put("DeviceData", deviceData);
        return root;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
